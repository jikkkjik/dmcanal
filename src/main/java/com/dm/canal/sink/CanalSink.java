package com.dm.canal.sink;

import com.dm.canal.model.CanalMessage;

public interface CanalSink {
    default void start() {}
    default void stop() {}
    void onEvent(CanalMessage message);
}
