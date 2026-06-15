package com.dm.canal.config;

import java.io.IOException;
import java.io.InputStream;
import java.util.Properties;

public class CanalConfig {

    private final String dbHost;
    private final int dbPort;
    private final String dbUser;
    private final String dbPassword;
    private final String archDir;
    private final long pollIntervalMs;
    private final int batchSize;
    private final boolean httpSinkEnabled;
    private final String httpSinkUrl;
    private final int httpSinkTimeoutMs;
    private final int parallelNum;

    public CanalConfig() {
        Properties props = new Properties();
        try (InputStream in = getClass().getClassLoader().getResourceAsStream("canal.properties")) {
            if (in == null) {
                throw new RuntimeException("canal.properties not found in classpath");
            }
            props.load(in);
        } catch (IOException e) {
            throw new RuntimeException("Failed to load canal.properties", e);
        }

        this.dbHost = getRequired(props, "canal.db.host");
        this.dbPort = Integer.parseInt(getRequired(props, "canal.db.port"));
        this.dbUser = getRequired(props, "canal.db.user");
        this.dbPassword = getRequired(props, "canal.db.password");
        this.archDir = getRequired(props, "canal.db.archDir");
        this.pollIntervalMs = Long.parseLong(props.getProperty("canal.poll.intervalMs", "3000"));
        this.batchSize = Integer.parseInt(props.getProperty("canal.poll.batchSize", "100"));
        this.httpSinkEnabled = Boolean.parseBoolean(props.getProperty("canal.sink.http.enabled", "false"));
        this.httpSinkUrl = props.getProperty("canal.sink.http.url", "");
        this.httpSinkTimeoutMs = Integer.parseInt(props.getProperty("canal.sink.http.timeoutMs", "5000"));
        this.parallelNum = Integer.parseInt(props.getProperty("canal.logmnr.parallelNum", "16"));
    }

    private static String getRequired(Properties props, String key) {
        String val = props.getProperty(key);
        if (val == null || val.trim().isEmpty()) {
            throw new RuntimeException("Missing required config: " + key);
        }
        return val.trim();
    }

    public String getDbHost() { return dbHost; }
    public int getDbPort() { return dbPort; }
    public String getDbUser() { return dbUser; }
    public String getDbPassword() { return dbPassword; }
    public String getArchDir() { return archDir; }
    public long getPollIntervalMs() { return pollIntervalMs; }
    public int getBatchSize() { return batchSize; }
    public boolean isHttpSinkEnabled() { return httpSinkEnabled; }
    public String getHttpSinkUrl() { return httpSinkUrl; }
    public int getHttpSinkTimeoutMs() { return httpSinkTimeoutMs; }
    public int getParallelNum() { return parallelNum; }
}
