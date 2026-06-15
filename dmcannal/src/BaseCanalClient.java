import com.alibaba.fastjson.JSONObject;

import java.util.*;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * @ClassName BaseCanalClient
 * @Description
 * @Author 韩东
 * @Date 2025/11/26 10:31
 **/
public class BaseCanalClient {

    /**
     *{
     * 	"before":{
     * 		"schemaName":"juchen",
     * 		"before_data":{
     * 			"tb_text":"6666",
     * 			"tb_name":"5555",
     * 			"tb_id":"5",
     * 			"key":"tb_id"
     * 		        },
     * 		"operation":"UPDATE",
     * 		"tableName":"test"    * 	},
     * 	"after":{
     * 		"after_data":{
     * 			"tb_text":"",
     * 			"tb_name":"5555",
     * 			"tb_id":"5",
     * 			"key":"tb_id"
     * 		}        ,
     * 		"schemaName":"juchen",
     * 		"operation":"UPDATE",
     * 		"tableName":"test",
     * 		"changed_fields":{
     * 			"tb_text":{
     * 				"from":"6666",
     * 				"to":""
     *            }
     *        }
     *    }
     * }
     *
     * @param sql
     * @return
     */
    public static Map<String, JSONObject> convertUpdateSqlToJson(String sql) {
        Map<String, JSONObject> result = new HashMap<>();

        // 提取表名
        String tableName = extractTableName(sql);

        // 提取SET部分
        Map<String, String> setValues = extractSetValues(sql);

        // 提取WHERE条件
        Map<String, String> whereConditions = extractWhereConditions(sql);

        // 构建更改前JSON
        JSONObject beforeJson = new JSONObject();
        String[] split = tableName.split("\\.");

        beforeJson.put("schemaName", split[0].toLowerCase(Locale.ENGLISH));
        beforeJson.put("tableName", split[1]);
        beforeJson.put("operation", "UPDATE");

        JSONObject beforeData = new JSONObject();
        beforeData.putAll(whereConditions);
        beforeJson.put("before_data", beforeData);

        // 构建更改后JSON
        JSONObject afterJson = new JSONObject();

        afterJson.put("schemaName", split[0].toLowerCase(Locale.ENGLISH));
        afterJson.put("tableName", split[1]);
        afterJson.put("operation", "UPDATE");

        JSONObject afterData = new JSONObject();
        // 复制WHERE条件中的所有字段
        afterData.putAll(whereConditions);
        // 用SET值覆盖对应的字段
        afterData.putAll(setValues);
        afterJson.put("after_data", afterData);

        // 构建变更字段信息
        JSONObject changedFields = new JSONObject();
        for (Map.Entry<String, String> entry : setValues.entrySet()) {
            String field = entry.getKey();
            JSONObject change = new JSONObject();
            change.put("from", whereConditions.get(field));
            change.put("to", entry.getValue());
            changedFields.put(field, change);
        }
        afterJson.put("changed_fields", changedFields);

        result.put("before", beforeJson);
        result.put("after", afterJson);

        return result;
    }

    /**
     *{
     * 	"after":{
     * 		"after_data":{
     * 			"tb_text":"6666",
     * 			"tb_name":"uuuuu1",
     * 			"tb_id":"6",
     * 			"key":"tb_id"
     * 		        },
     * 		"schemaName":"juchen",
     * 		"operation":"DELETE",
     * 		"tableName":"test"    * 	}
     * }
     * @param sql
     * @return
     */
    public static Map<String, JSONObject> convertDeleteSqlToJson(String sql) {
        Map<String, JSONObject> result = new HashMap<>();

        // 提取表名
        String tableName = extractTableNameDelete(sql);

        // 提取WHERE条件
        Map<String, String> whereConditions = extractWhereConditions(sql);

        // 构建更改前JSON
        JSONObject afterJson = new JSONObject();

        String[] split = tableName.split("\\.");

        afterJson.put("schemaName", split[0].toLowerCase(Locale.ENGLISH));
        afterJson.put("tableName", split[1]);
        afterJson.put("operation", "DELETE");

        JSONObject afterData = new JSONObject();
        // 复制WHERE条件中的所有字段
        afterData.putAll(whereConditions);
        // 用SET值覆盖对应的字段
        afterJson.put("after_data", afterData);

        result.put("after", afterJson);

        return result;
    }

    /**
     *{
     * 	"data":{
     * 		"tb_text":"yyy",
     * 		"tb_name":"gggg",
     * 		"tb_id":"6",
     * 		"key":"tb_id"
     * 	    },
     * 	"schemaName":"juchen",
     * 	"operation":"INSERT",
     * 	"tableName":"test"
     * }
     * @param sql
     * @return
     */
    public static JSONObject parseInsertSqlToJson(String sql) {
        JSONObject result = new JSONObject();

        try {
            // 提取表名
            String tableName = extractTableNameInsert(sql);
            String[] split = tableName.split("\\.");

            result.put("schemaName", split[0].toLowerCase(Locale.ENGLISH));
            result.put("tableName", split[1]);
            result.put("operation", "INSERT");

            // 提取列名
            List<String> columns = extractColumns(sql);

            // 提取值
            List<String> values = extractValues(sql);

            // 构建数据对象
            JSONObject data = new JSONObject();
            if (columns.size() == values.size()) {
                for (int i = 0; i < columns.size(); i++) {
                    if (i==0){
                        data.put("key", columns.get(i));
                    }
                    data.put(columns.get(i), values.get(i));
                }
            }

            result.put("data", data);

        } catch (Exception e) {
            result.put("error", "解析SQL失败: " + e.getMessage());
        }

        return result;
    }


    private static String extractTableName(String sql) {
        Pattern pattern = Pattern.compile("UPDATE\\s+\"([^\"]+)\"\\.\"([^\"]+)\"", Pattern.CASE_INSENSITIVE);
        Matcher matcher = pattern.matcher(sql);
        if (matcher.find()) {
            return matcher.group(1) + "." + matcher.group(2);
        }
        return "";
    }

    private static String extractTableNameDelete(String sql) {
        Pattern pattern = Pattern.compile("DELETE FROM\\s+\"([^\"]+)\"\\.\"([^\"]+)\"", Pattern.CASE_INSENSITIVE);
        Matcher matcher = pattern.matcher(sql);
        if (matcher.find()) {
            return matcher.group(1) + "." + matcher.group(2);
        }
        return "";
    }

    private static String extractTableNameInsert(String sql) {
        Pattern pattern = Pattern.compile("INSERT\\s+INTO\\s+\"([^\"]+)\"\\.\"([^\"]+)\"", Pattern.CASE_INSENSITIVE);
        Matcher matcher = pattern.matcher(sql);
        if (matcher.find()) {
            return matcher.group(1) + "." + matcher.group(2);
        }
        return "";
    }

    private static Map<String, String> extractSetValues(String sql) {
        Map<String, String> setValues = new HashMap<>();
        Pattern pattern = Pattern.compile("SET\\s+(.+?)\\s+WHERE", Pattern.CASE_INSENSITIVE | Pattern.DOTALL);
        Matcher matcher = pattern.matcher(sql);

        if (matcher.find()) {
            String setClause = matcher.group(1);
            // 解析SET中的每个字段赋值
            Pattern fieldPattern = Pattern.compile("\"([^\"]+)\"\\s*=\\s*'([^']*)'");
            Matcher fieldMatcher = fieldPattern.matcher(setClause);

            while (fieldMatcher.find()) {
                setValues.put(fieldMatcher.group(1), fieldMatcher.group(2));
            }
        }
        return setValues;
    }

    private static Map<String, String> extractWhereConditions(String sql) {
        Map<String, String> whereConditions = new HashMap<>();
        Pattern pattern = Pattern.compile("WHERE\\s+(.+)", Pattern.CASE_INSENSITIVE);
        Matcher matcher = pattern.matcher(sql);

        if (matcher.find()) {
            String whereClause = matcher.group(1).replace(";", "").trim();

            // 处理带引号的字段名
            Pattern quotedFieldPattern = Pattern.compile("\"([^\"]+)\"\\s*=\\s*'([^']*)'");
            Matcher quotedMatcher = quotedFieldPattern.matcher(whereClause);
            int index = 0;
            while (quotedMatcher.find()) {
                if (index==0) {
                    whereConditions.put("key", quotedMatcher.group(1));
                }
                whereConditions.put(quotedMatcher.group(1), quotedMatcher.group(2));
                index++;
            }

            // 处理不带引号的字段名（如ROWID）
//            Pattern unquotedFieldPattern = Pattern.compile("(\\w+)\\s*=\\s*'([^']*)'");
//            Matcher unquotedMatcher = unquotedFieldPattern.matcher(whereClause);
//
//            while (unquotedMatcher.find()) {
//                String fieldName = unquotedMatcher.group(1);
//                // 避免重复添加
//                if (!whereConditions.containsKey(fieldName)) {
//                    whereConditions.put(fieldName, unquotedMatcher.group(2));
//                }
//            }
        }
        return whereConditions;
    }

    private static List<String> extractColumns(String sql) {
        List<String> columns = new ArrayList<>();

        // 匹配列名部分: ("col1", "col2", "col3")
        Pattern pattern = Pattern.compile("\\(\\s*((?:\"[^\"]+\"\\s*,?\\s*)+)\\s*\\)\\s*VALUES", Pattern.CASE_INSENSITIVE);
        Matcher matcher = pattern.matcher(sql);

        if (matcher.find()) {
            String columnsStr = matcher.group(1);
            // 分割列名
            Pattern columnPattern = Pattern.compile("\"([^\"]+)\"");
            Matcher columnMatcher = columnPattern.matcher(columnsStr);

            while (columnMatcher.find()) {
                columns.add(columnMatcher.group(1));
            }
        }

        return columns;
    }

    private static List<String> extractValues(String sql) {
        List<String> values = new ArrayList<>();

        // 匹配VALUES部分: VALUES('val1', 'val2', 'val3')
        Pattern pattern = Pattern.compile("VALUES\\s*\\(\\s*((?:'[^']*'\\s*,?\\s*)+)\\s*\\)", Pattern.CASE_INSENSITIVE);
        Matcher matcher = pattern.matcher(sql);

        if (matcher.find()) {
            String valuesStr = matcher.group(1);
            // 分割值
            Pattern valuePattern = Pattern.compile("'([^']*)'");
            Matcher valueMatcher = valuePattern.matcher(valuesStr);

            while (valueMatcher.find()) {
                values.add(valueMatcher.group(1));
            }
        }

        return values;
    }



}
