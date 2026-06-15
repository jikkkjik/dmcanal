package com.dm.canal.model;

public enum OperationType {
    INSERT,
    UPDATE,
    DELETE;

    public static OperationType fromString(String op) {
        if (op == null) return null;
        switch (op.toUpperCase()) {
            case "INSERT": return INSERT;
            case "UPDATE": return UPDATE;
            case "DELETE": return DELETE;
            default: return null;
        }
    }
}
