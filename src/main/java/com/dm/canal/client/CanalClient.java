package com.dm.canal.client;

public interface CanalClient {
    void subscribe(String schema, String table, CanalMessageListener listener);
    void subscribeAll(CanalMessageListener listener);
    void unsubscribe(String schema, String table);
}
