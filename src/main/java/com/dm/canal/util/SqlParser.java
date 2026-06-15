package com.dm.canal.util;

import com.alibaba.fastjson.JSONObject;
import com.dm.canal.model.CanalMessage;
import com.dm.canal.model.OperationType;

import java.util.*;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public class SqlParser {

    public static CanalMessage parseUpdate(String sql, String xid, String timestamp, int ssn) {
        CanalMessage msg = new CanalMessage();
        msg.setXid(xid);
        msg.setOperation(OperationType.UPDATE);
        msg.setTimestamp(timestamp);
        msg.setSsn(ssn);

        String tableName = extractTableName(sql, "UPDATE\\s+\"([^\"]+)\"\\.\"([^\"]+)\"");
        if (tableName == null) return null;

        String[] split = tableName.split("\\.");
        msg.setSchemaName(split[0].toLowerCase(Locale.ENGLISH));
        msg.setTableName(split[1]);

        Map<String, String> setValues = extractSetValues(sql);
        Map<String, String> whereConditions = extractWhereConditions(sql);

        msg.getBefore().putAll(whereConditions);
        msg.getAfter().putAll(whereConditions);
        msg.getAfter().putAll(setValues);

        for (Map.Entry<String, String> entry : setValues.entrySet()) {
            CanalMessage.ChangedField cf = new CanalMessage.ChangedField(
                    whereConditions.get(entry.getKey()),
                    entry.getValue()
            );
            msg.getChangedFields().put(entry.getKey(), cf);
        }

        return msg;
    }

    public static CanalMessage parseDelete(String sql, String xid, String timestamp, int ssn) {
        CanalMessage msg = new CanalMessage();
        msg.setXid(xid);
        msg.setOperation(OperationType.DELETE);
        msg.setTimestamp(timestamp);
        msg.setSsn(ssn);

        String tableName = extractTableName(sql, "DELETE FROM\\s+\"([^\"]+)\"\\.\"([^\"]+)\"");
        if (tableName == null) return null;

        String[] split = tableName.split("\\.");
        msg.setSchemaName(split[0].toLowerCase(Locale.ENGLISH));
        msg.setTableName(split[1]);

        Map<String, String> whereConditions = extractWhereConditions(sql);
        msg.getBefore().putAll(whereConditions);

        return msg;
    }

    public static CanalMessage parseInsert(String sql, String xid, String timestamp, int ssn) {
        CanalMessage msg = new CanalMessage();
        msg.setXid(xid);
        msg.setOperation(OperationType.INSERT);
        msg.setTimestamp(timestamp);
        msg.setSsn(ssn);

        String tableName = extractTableName(sql, "INSERT\\s+INTO\\s+\"([^\"]+)\"\\.\"([^\"]+)\"");
        if (tableName == null) return null;

        String[] split = tableName.split("\\.");
        msg.setSchemaName(split[0].toLowerCase(Locale.ENGLISH));
        msg.setTableName(split[1]);

        List<String> columns = extractColumns(sql);
        List<String> values = extractValues(sql);

        for (int i = 0; i < columns.size() && i < values.size(); i++) {
            msg.getAfter().put(columns.get(i), values.get(i));
        }

        return msg;
    }

    private static String extractTableName(String sql, String regex) {
        Pattern pattern = Pattern.compile(regex, Pattern.CASE_INSENSITIVE);
        Matcher matcher = pattern.matcher(sql);
        if (matcher.find()) {
            return matcher.group(1) + "." + matcher.group(2);
        }
        return null;
    }

    private static Map<String, String> extractSetValues(String sql) {
        Map<String, String> setValues = new LinkedHashMap<>();
        Pattern pattern = Pattern.compile("SET\\s+(.+?)\\s+WHERE", Pattern.CASE_INSENSITIVE | Pattern.DOTALL);
        Matcher matcher = pattern.matcher(sql);
        if (matcher.find()) {
            Pattern fieldPattern = Pattern.compile("\"([^\"]+)\"\\s*=\\s*'([^']*)'");
            Matcher fieldMatcher = fieldPattern.matcher(matcher.group(1));
            while (fieldMatcher.find()) {
                setValues.put(fieldMatcher.group(1), fieldMatcher.group(2));
            }
        }
        return setValues;
    }

    public static Map<String, String> extractWhereConditions(String sql) {
        Map<String, String> whereConditions = new LinkedHashMap<>();
        Pattern pattern = Pattern.compile("WHERE\\s+(.+)", Pattern.CASE_INSENSITIVE);
        Matcher matcher = pattern.matcher(sql);
        if (matcher.find()) {
            String whereClause = matcher.group(1).replace(";", "").trim();
            Pattern quotedFieldPattern = Pattern.compile("\"([^\"]+)\"\\s*=\\s*'([^']*)'");
            Matcher quotedMatcher = quotedFieldPattern.matcher(whereClause);
            int index = 0;
            while (quotedMatcher.find()) {
                if (index == 0) {
                    whereConditions.put("key", quotedMatcher.group(1));
                }
                whereConditions.put(quotedMatcher.group(1), quotedMatcher.group(2));
                index++;
            }
        }
        return whereConditions;
    }

    private static List<String> extractColumns(String sql) {
        List<String> columns = new ArrayList<>();
        Pattern pattern = Pattern.compile("\\(\\s*((?:\"[^\"]+\"\\s*,?\\s*)+)\\s*\\)\\s*VALUES", Pattern.CASE_INSENSITIVE);
        Matcher matcher = pattern.matcher(sql);
        if (matcher.find()) {
            Pattern columnPattern = Pattern.compile("\"([^\"]+)\"");
            Matcher columnMatcher = columnPattern.matcher(matcher.group(1));
            while (columnMatcher.find()) {
                columns.add(columnMatcher.group(1));
            }
        }
        return columns;
    }

    private static List<String> extractValues(String sql) {
        List<String> values = new ArrayList<>();
        Pattern pattern = Pattern.compile("VALUES\\s*\\(\\s*((?:'[^']*'\\s*,?\\s*)+)\\s*\\)", Pattern.CASE_INSENSITIVE);
        Matcher matcher = pattern.matcher(sql);
        if (matcher.find()) {
            Pattern valuePattern = Pattern.compile("'([^']*)'");
            Matcher valueMatcher = valuePattern.matcher(matcher.group(1));
            while (valueMatcher.find()) {
                values.add(valueMatcher.group(1));
            }
        }
        return values;
    }
}
