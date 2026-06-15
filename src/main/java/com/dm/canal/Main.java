package com.dm.canal;

import com.dm.canal.config.CanalConfig;
import com.dm.canal.model.CanalMessage;

public class Main {

    public static void main(String[] args) {
        CanalConfig config;
        try {
            config = new CanalConfig();
        } catch (Exception e) {
            System.err.println("Failed to load config: " + e.getMessage());
            System.exit(1);
            return;
        }

        CanalServer server = new CanalServer(config);

        Runtime.getRuntime().addShutdownHook(new Thread(() -> {
            System.out.println("\n[Main] Shutting down...");
            server.stop();
        }));

        server.start();
        System.out.println("[Main] dmcannal started. Press Ctrl+C to stop.");
    }
}
