package com.dm.canal.client;

import com.dm.canal.model.CanalMessage;

@FunctionalInterface
public interface CanalMessageListener {
    void onMessage(CanalMessage message);
}
