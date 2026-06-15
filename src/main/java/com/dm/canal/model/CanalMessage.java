package com.dm.canal.model;

import com.alibaba.fastjson.JSONObject;

import java.util.LinkedHashMap;
import java.util.Map;

public class CanalMessage {

    private String xid;
    private OperationType operation;
    private String schemaName;
    private String tableName;
    private String timestamp;
    private int ssn;
    private boolean rolledBack;

    private Map<String, String> before = new LinkedHashMap<>();
    private Map<String, String> after = new LinkedHashMap<>();
    private Map<String, ChangedField> changedFields = new LinkedHashMap<>();

    public String getXid() { return xid; }
    public void setXid(String xid) { this.xid = xid; }

    public OperationType getOperation() { return operation; }
    public void setOperation(OperationType operation) { this.operation = operation; }

    public String getSchemaName() { return schemaName; }
    public void setSchemaName(String schemaName) { this.schemaName = schemaName; }

    public String getTableName() { return tableName; }
    public void setTableName(String tableName) { this.tableName = tableName; }

    public String getTimestamp() { return timestamp; }
    public void setTimestamp(String timestamp) { this.timestamp = timestamp; }

    public int getSsn() { return ssn; }
    public void setSsn(int ssn) { this.ssn = ssn; }

    public boolean isRolledBack() { return rolledBack; }
    public void setRolledBack(boolean rolledBack) { this.rolledBack = rolledBack; }

    public Map<String, String> getBefore() { return before; }
    public void setBefore(Map<String, String> before) { this.before = before; }

    public Map<String, String> getAfter() { return after; }
    public void setAfter(Map<String, String> after) { this.after = after; }

    public Map<String, ChangedField> getChangedFields() { return changedFields; }
    public void setChangedFields(Map<String, ChangedField> changedFields) { this.changedFields = changedFields; }

    public String toJson() {
        JSONObject json = new JSONObject(true);
        json.put("xid", xid);
        json.put("operation", operation != null ? operation.name() : null);
        json.put("schemaName", schemaName);
        json.put("tableName", tableName);
        json.put("timestamp", timestamp);
        json.put("ssn", ssn);
        json.put("rolledBack", rolledBack);

        if (operation == OperationType.DELETE || operation == OperationType.UPDATE) {
            JSONObject beforeJson = new JSONObject(true);
            beforeJson.put("schemaName", schemaName);
            beforeJson.put("tableName", tableName);
            beforeJson.put("operation", operation.name());
            JSONObject beforeData = new JSONObject(true);
            beforeData.putAll(before);
            beforeJson.put("before_data", beforeData);
            json.put("before", beforeJson);
        }

        JSONObject afterJson = new JSONObject(true);
        afterJson.put("schemaName", schemaName);
        afterJson.put("tableName", tableName);
        afterJson.put("operation", operation.name());

        if (operation == OperationType.INSERT) {
            JSONObject data = new JSONObject(true);
            data.putAll(after);
            json.put("data", data);
        } else {
            JSONObject afterData = new JSONObject(true);
            afterData.putAll(after);
            afterJson.put("after_data", afterData);
            json.put("after", afterJson);

            if (operation == OperationType.UPDATE && !changedFields.isEmpty()) {
                JSONObject cf = new JSONObject(true);
                for (Map.Entry<String, ChangedField> e : changedFields.entrySet()) {
                    JSONObject change = new JSONObject(true);
                    change.put("from", e.getValue().from);
                    change.put("to", e.getValue().to);
                    cf.put(e.getKey(), change);
                }
                afterJson.put("changed_fields", cf);
            }
        }

        return json.toJSONString();
    }

    public static class ChangedField {
        private String from;
        private String to;

        public ChangedField() {}
        public ChangedField(String from, String to) {
            this.from = from;
            this.to = to;
        }

        public String getFrom() { return from; }
        public void setFrom(String from) { this.from = from; }

        public String getTo() { return to; }
        public void setTo(String to) { this.to = to; }
    }
}
