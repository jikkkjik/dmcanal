package com.dm.canal.sink;

import com.dm.canal.model.CanalMessage;

public class ConsoleSink implements CanalSink {

    private static final String SEPARATOR = "----------------------------------------";

    @Override
    public void onEvent(CanalMessage msg) {
        System.out.println("事务ID: " + msg.getXid());
        System.out.println("SQL操作: " + msg.getOperation());
        System.out.println("schema: " + msg.getSchemaName());
        System.out.println("表名: " + msg.getTableName());
        System.out.println("变更时间: " + msg.getTimestamp());

        if (msg.getBefore() != null && !msg.getBefore().isEmpty()) {
            System.out.println("变更前数据: " + msg.getBefore());
        }
        if (msg.getAfter() != null && !msg.getAfter().isEmpty()) {
            System.out.println("变更后数据: " + msg.getAfter());
        }
        if (msg.getChangedFields() != null && !msg.getChangedFields().isEmpty()) {
            System.out.println("变更字段: " + msg.getChangedFields());
        }

        System.out.println(SEPARATOR);
    }
}
