package com.dm.canal;

import com.dameng.logmnr.LogmnrDll;
import com.dameng.logmnr.LogmnrRecord;
import com.dm.canal.client.CanalMessageListener;
import com.dm.canal.client.SimpleCanalClient;
import com.dm.canal.config.CanalConfig;
import com.dm.canal.model.CanalMessage;
import com.dm.canal.model.OperationType;
import com.dm.canal.sink.CanalSink;
import com.dm.canal.sink.ConsoleSink;
import com.dm.canal.sink.HttpSink;
import com.dm.canal.util.SqlParser;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.attribute.FileTime;
import java.util.*;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.atomic.AtomicBoolean;

public class CanalServer {

    private final CanalConfig config;
    private final AtomicBoolean running = new AtomicBoolean(false);
    private final List<CanalSink> sinks = new CopyOnWriteArrayList<>();
    private final SimpleCanalClient client = new SimpleCanalClient();
    private Thread pollThread;
    private long connId;
    private String lastTimestamp;
    private String currentFileName;

    public CanalServer(CanalConfig config) {
        this.config = config;
        addSink(new ConsoleSink());
        if (config.isHttpSinkEnabled()) {
            addSink(new HttpSink(config));
        }
        addSink(client);
    }

    public void addSink(CanalSink sink) {
        sinks.add(sink);
    }

    public SimpleCanalClient getClient() {
        return client;
    }

    public void start() {
        if (running.get()) {
            System.out.println("[CanalServer] Already running");
            return;
        }
        running.set(true);

        try {
            int ret = LogmnrDll.initLogmnr();
            if (ret < 0) {
                throw new RuntimeException("initLogmnr failed, code=" + ret);
            }
            System.out.println("[CanalServer] Logmnr initialized");

            connId = LogmnrDll.createConnect(
                    config.getDbHost(), config.getDbPort(),
                    config.getDbUser(), config.getDbPassword()
            );
            if (connId < 0) {
                throw new RuntimeException("createConnect failed, connId=" + connId);
            }
            System.out.println("[CanalServer] Connected to " + config.getDbHost() + ":" + config.getDbPort());

            LogmnrDll.setAttr(connId, LogmnrDll.LOGMNR_ATTR_PARALLEL_NUM, config.getParallelNum());
            System.out.println("[CanalServer] Parallel num set to " + config.getParallelNum());

            String dir = config.getArchDir();
            Path dirPath = Paths.get(dir);
            if (!Files.isDirectory(dirPath)) {
                System.err.println("[CanalServer] WARNING: arch dir not found: " + dir);
            }

            currentFileName = findLatestArchFile(dirPath);
            if (currentFileName != null) {
                System.out.println("[CanalServer] Initial arch file: " + currentFileName);
                addLogFileWithRetry(currentFileName, 3);
            }

            initSinks();

            pollThread = new Thread(this::pollLoop, "canal-poll");
            pollThread.setDaemon(true);
            pollThread.start();
            System.out.println("[CanalServer] Polling started, interval=" + config.getPollIntervalMs() + "ms");

        } catch (Exception e) {
            running.set(false);
            System.err.println("[CanalServer] Failed to start: " + e.getMessage());
            e.printStackTrace();
            cleanup();
        }
    }

    public void stop() {
        if (!running.getAndSet(false)) return;
        System.out.println("[CanalServer] Stopping...");

        if (pollThread != null) {
            try {
                pollThread.join(config.getPollIntervalMs() + 2000);
            } catch (InterruptedException ignored) {
            }
        }

        stopSinks();
        cleanup();
        System.out.println("[CanalServer] Stopped");
    }

    private void cleanup() {
        try {
            LogmnrDll.endLogmnr(connId, 1);
        } catch (Exception e) {
            System.err.println("[CanalServer] endLogmnr error: " + e.getMessage());
        }
        try {
            LogmnrDll.closeConnect(connId);
        } catch (Exception e) {
            System.err.println("[CanalServer] closeConnect error: " + e.getMessage());
        }
        try {
            LogmnrDll.deinitLogmnr();
        } catch (Exception e) {
            System.err.println("[CanalServer] deinitLogmnr error: " + e.getMessage());
        }
    }

    private void pollLoop() {
        Path dirPath = Paths.get(config.getArchDir());
        Map<String, StringBuilder> sqlBuffers = new HashMap<>();
        int emptyCount = 0;

        while (running.get()) {
            try {
                checkAndSwitchArchFile(dirPath);

                int ret = LogmnrDll.startLogmnr(connId, -1, lastTimestamp, null);
                if (ret < 0) {
                    System.err.println("[CanalServer] startLogmnr failed, code=" + ret + ", will retry");
                    Thread.sleep(config.getPollIntervalMs());
                    continue;
                }

                LogmnrRecord[] records = LogmnrDll.getData(connId, config.getBatchSize());

                if (records == null || records.length == 0) {
                    emptyCount++;
                    if (emptyCount % 10 == 0) {
                        System.out.println("[CanalServer] No new records, elapsed="
                                + (emptyCount * config.getPollIntervalMs() / 1000) + "s");
                    }
                } else {
                    emptyCount = 0;
                    for (LogmnrRecord record : records) {
                        processRecord(record, sqlBuffers);
                    }
                }

                LogmnrDll.endLogmnr(connId, 1);

                Thread.sleep(config.getPollIntervalMs());

            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                break;
            } catch (Exception e) {
                System.err.println("[CanalServer] Poll cycle error: " + e.getMessage());
                e.printStackTrace();
                try {
                    Thread.sleep(config.getPollIntervalMs());
                } catch (InterruptedException ie) {
                    Thread.currentThread().interrupt();
                    break;
                }
            }
        }
    }

    private void processRecord(LogmnrRecord record, Map<String, StringBuilder> sqlBuffers) {
        if (record.getRollBack() == 1) return;

        String operation = record.getOperation();
        int csf = record.getCsf();
        int ssn = record.getSsn();
        String sqlRedo = record.getSqlRedo();

        if (csf == 1) {
            sqlBuffers.computeIfAbsent(ssn + "_" + record.getXid(), k -> new StringBuilder())
                    .append(sqlRedo);
            return;
        }

        String fullSql;
        String bufferKey = ssn + "_" + record.getXid();
        if (sqlBuffers.containsKey(bufferKey)) {
            fullSql = sqlBuffers.remove(bufferKey).append(sqlRedo).toString();
        } else {
            fullSql = sqlRedo;
        }

        if (fullSql == null || fullSql.trim().isEmpty()) return;

        OperationType opType = OperationType.fromString(operation);
        if (opType == null) return;

        CanalMessage msg = null;
        try {
            switch (opType) {
                case INSERT:
                    msg = SqlParser.parseInsert(fullSql, record.getXid(),
                            record.getTimestamp(), ssn);
                    break;
                case UPDATE:
                    msg = SqlParser.parseUpdate(fullSql, record.getXid(),
                            record.getTimestamp(), ssn);
                    break;
                case DELETE:
                    msg = SqlParser.parseDelete(fullSql, record.getXid(),
                            record.getTimestamp(), ssn);
                    break;
            }
        } catch (Exception e) {
            System.err.println("[CanalServer] SQL parse error: " + e.getMessage()
                    + " | sql=" + fullSql.substring(0, Math.min(200, fullSql.length())));
        }

        if (msg != null) {
            msg.setRolledBack(false);
            lastTimestamp = record.getTimestamp();
            dispatch(msg);
        }
    }

    private void dispatch(CanalMessage message) {
        for (CanalSink sink : sinks) {
            try {
                sink.onEvent(message);
            } catch (Exception e) {
                System.err.println("[CanalServer] Sink error (" + sink.getClass().getSimpleName()
                        + "): " + e.getMessage());
            }
        }
    }

    private void checkAndSwitchArchFile(Path dirPath) {
        try {
            if (!Files.isDirectory(dirPath)) return;

            String latest = findLatestArchFile(dirPath);
            if (latest == null) return;

            if (currentFileName == null) {
                currentFileName = latest;
                addLogFileWithRetry(latest, 3);
                return;
            }

            if (!latest.equals(currentFileName)) {
                System.out.println("[CanalServer] Arch file changed: "
                        + currentFileName + " -> " + latest);
                LogmnrDll.endLogmnr(connId, 0);
                currentFileName = latest;
                addLogFileWithRetry(latest, 3);
            }
        } catch (Exception e) {
            System.err.println("[CanalServer] checkAndSwitchArchFile error: " + e.getMessage());
        }
    }

    private void addLogFileWithRetry(String fileName, int option) {
        String fullPath = config.getArchDir() + "/" + fileName;
        int retries = 3;
        while (retries-- > 0) {
            try {
                int ret = LogmnrDll.addLogFile(connId, fullPath, option);
                if (ret == 0) return;
                System.err.println("[CanalServer] addLogFile failed, code=" + ret + ", retries left=" + retries);
                Thread.sleep(1000);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                return;
            } catch (Exception e) {
                System.err.println("[CanalServer] addLogFile exception: " + e.getMessage()
                        + ", retries left=" + retries);
                try { Thread.sleep(1000); } catch (InterruptedException ie) {
                    Thread.currentThread().interrupt();
                    return;
                }
            }
        }
        System.err.println("[CanalServer] addLogFile exhausted retries for: " + fullPath);
    }

    private String findLatestArchFile(Path dirPath) {
        try {
            Optional<Path> latest = Files.list(dirPath)
                    .filter(Files::isRegularFile)
                    .max(Comparator.comparing(path -> {
                        try {
                            return Files.getLastModifiedTime(path);
                        } catch (IOException e) {
                            return FileTime.fromMillis(0);
                        }
                    }));
            return latest.map(p -> p.getFileName().toString()).orElse(null);
        } catch (IOException e) {
            System.err.println("[CanalServer] Failed to list arch dir: " + e.getMessage());
            return null;
        }
    }

    private void initSinks() {
        for (CanalSink sink : sinks) {
            try { sink.start(); } catch (Exception e) {
                System.err.println("[CanalServer] Sink start error (" + sink.getClass().getSimpleName()
                        + "): " + e.getMessage());
            }
        }
    }

    private void stopSinks() {
        for (CanalSink sink : sinks) {
            try { sink.stop(); } catch (Exception e) {
                System.err.println("[CanalServer] Sink stop error (" + sink.getClass().getSimpleName()
                        + "): " + e.getMessage());
            }
        }
    }
}
