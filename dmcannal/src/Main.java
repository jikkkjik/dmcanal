import com.dameng.logmnr.LogmnrDll;
import com.dameng.logmnr.LogmnrRecord;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.attribute.FileTime;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;

//TIP 要<b>运行</b>代码，请按 <shortcut actionId="Run"/> 或
// 点击装订区域中的 <icon src="AllIcons.Actions.Execute"/> 图标。
public class Main {
    public static void main(String[] args) {
        try {
            // 定义格式
            DateTimeFormatter formatter = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss.SSS");

            // 获取当前时间并格式化
            LocalDateTime now = LocalDateTime.now();
            String formattedTime = now.format(formatter);

            //System.out.println(formattedTime);
            String startTime= formattedTime;
            String xid = null;
            long time = System.currentTimeMillis() /1000;
//            PrintStream ps = new PrintStream("/home/tangzonglian/result.txt");
//            System.setOut(ps);

//            FileOutputStream fos = new FileOutputStream("/home/tangzonglian/result.txt");
//            PrintStream ps = new PrintStream(fos, true, StandardCharsets.UTF_8.name());
//            System.setOut(ps);


            while (true) {
                // 1. 初始化环境
                LogmnrDll.initLogmnr();
                // 2. 创建连接 (替换为你的数据库连接信息)
                long connId = LogmnrDll.createConnect("127.0.0.1", 5237, "SYSDBA", "J8,09fs,");

                // 获取当前目录路径
                Path currentDir = Paths.get("/home/dm8/arch/");

                // 使用 Files.list() 遍历目录文件，按创建时间排序
                Optional<Path> latestFile = Files.list(currentDir)
                        .filter(Files::isRegularFile)  // 只保留普通文件，排除目录
                        .max(Comparator.comparing(path -> {
                            try {
                                return Files.getLastModifiedTime(path);
                            } catch (IOException e) {
                                return FileTime.fromMillis(0);
                            }
                        }));
                String fileName = null;
                if (latestFile.isPresent()) {
                    fileName = latestFile.get().getFileName().toString();
                    System.out.println("最新文件: " + fileName);
                } else {
                    System.out.println("目录中没有文件");
                }


                // 3. 添加需要分析的归档日志文件 (替换为实际路径)
                LogmnrDll.addLogFile(connId, "/home/dm8/arch/"+fileName, 3);
                // 可以多次调用addLogFile添加多个日志文件[citation:1]

                // 4. (可选) 设置分析属性，如并发线程数
                LogmnrDll.setAttr(connId, LogmnrDll.LOGMNR_ATTR_PARALLEL_NUM, 16);

                // 5. 开始分析
                LogmnrDll.startLogmnr(connId, -1, startTime, null);


                // 6. 流式获取分析结果
                int batchSize = 100;
                LogmnrRecord[] records;
                //do {
                    records = LogmnrDll.getData(connId, batchSize);
                    for (LogmnrRecord record : records) {
                        if (!(record.getOperation().equals("DELETE")||(record.getOperation().equals("INSERT")|| record.getOperation().equals("UPDATE")))) continue;
                        if (record.getXid().equals(xid))continue;
                        if ((record.getOperation().equals("DELETE")||(record.getOperation().equals("INSERT")|| record.getOperation().equals("UPDATE"))))   xid= record.getXid();
                        //if (record.getOperation().equals("COMMIT"))   xid= record.getXid();

                        // 处理每一条变更记录
                        System.out.println("事务ID: " + record.getXid());
                        System.out.println("SQL操作: " + record.getOperation());
                        if ((record.getOperation().equals("DELETE")||(record.getOperation().equals("INSERT")|| record.getOperation().equals("UPDATE")))){
//                            byte[] bytes = record.getSqlRedo().getBytes("GBK");
//                            String newString = new String(bytes, StandardCharsets.UTF_8);
                            String newString = record.getSqlRedo(); //convertGBKToUTF8(record.getSqlRedo());//fixLogmnrChineseText(record.getSqlRedo());
                            System.out.println("重做SQL: " + newString);
                        }
                        System.out.println("ssn: " + record.getSsn());
                        System.out.println("表名: " + record.getTableName());
                        System.out.println("对象 ID 号: " + record.getDataObj());
                        System.out.println("变更时间: " + record.getTimestamp());
                        startTime = record.getTimestamp();
                        time = System.currentTimeMillis() /1000;
                        System.out.println("----------------------------------------");
                    }
                //} while (records.length >= batchSize); // 循环直到获取最后一批数据[citation:1]

                // 7. 清理资源
                LogmnrDll.endLogmnr(connId, 1);
                LogmnrDll.deinitLogmnr();
                Thread.sleep(3000);
                System.out.println(". " + ((System.currentTimeMillis() /1000)-time));
            }
        } catch (Exception e) {
            e.printStackTrace();
        }
    }
    /**
     * 修复常见的中文乱码问题
     */
    public static String fixChineseGarbled(String garbledText) {
        if (garbledText == null) return null;

        List<EncodingConversion> conversions = new ArrayList<>();

        // 添加常见的编码转换组合
        conversions.add(new EncodingConversion("GBK", "UTF-8"));
        conversions.add(new EncodingConversion("ISO-8859-1", "UTF-8"));
        conversions.add(new EncodingConversion("GB2312", "UTF-8"));
        conversions.add(new EncodingConversion("Windows-1252", "UTF-8"));
        conversions.add(new EncodingConversion("ISO-8859-1", "GBK"));
        conversions.add(new EncodingConversion("UTF-8", "GBK"));


        for (EncodingConversion conversion : conversions) {
            try {
                String result = convertEncoding(garbledText, conversion.source, conversion.target);
                if (isValidChineseText(result)) {
                    return result;
                }
            } catch (Exception e) {
                // 忽略转换异常，继续尝试
            }
        }

        return garbledText;
    }

    /**
     * 编码转换
     */
    public static String convertEncoding(String text, String sourceEncoding, String targetEncoding) {
        try {
            byte[] bytes = text.getBytes(sourceEncoding);
            return new String(bytes, targetEncoding);
        } catch (Exception e) {
            throw new RuntimeException("编码转换失败: " + e.getMessage());
        }
    }

    /**
     * 验证是否为有效的中文文本
     */
    public static boolean isValidChineseText(String text) {
        if (text == null || text.trim().isEmpty()) {
            return false;
        }

        // 检查是否包含中文字符
        boolean hasChinese = text.matches(".*[\\u4e00-\\u9fa5].*");

        // 检查是否包含不可见字符或控制字符
        boolean hasInvalidChars = text.matches(".*[\\x00-\\x1F\\x7F].*");

        return hasChinese && !hasInvalidChars;
    }

    /**
     * 诊断文本编码问题
     */
    public static void diagnoseEncoding(String text) {
        System.out.println("原始文本: " + text);
        System.out.println("长度: " + text.length());

        // 显示字节表示
        try {
            byte[] utf8Bytes = text.getBytes(StandardCharsets.UTF_8);
            byte[] gbkBytes = text.getBytes("GBK");
            byte[] isoBytes = text.getBytes("ISO-8859-1");

            System.out.println("UTF-8字节: " + bytesToHex(utf8Bytes));
            System.out.println("GBK字节: " + bytesToHex(gbkBytes));
            System.out.println("ISO-8859-1字节: " + bytesToHex(isoBytes));
        } catch (Exception e) {
            e.printStackTrace();
        }
    }

    /**
     * 字节数组转十六进制字符串
     */
    private static String bytesToHex(byte[] bytes) {
        StringBuilder sb = new StringBuilder();
        for (byte b : bytes) {
            sb.append(String.format("%02X ", b));
        }
        return sb.toString();
    }

    static class EncodingConversion {
        String source;
        String target;

        EncodingConversion(String source, String target) {
            this.source = source;
            this.target = target;
        }
    }


    // 处理从LogmnrRecord获取的可能被截断的数据
    public static String fixLogmnrChineseText(String rawText) {
        try {
            // 假设原始编码是GBK，但可能被截断
            byte[] rawBytes = rawText.getBytes("ISO-8859-1"); // 先按单字节编码获取原始字节

            // 修复截断的GBK字节序列
            byte[] fixedBytes = fixGBKBytes(rawBytes);

            // 转换为UTF-8
            String gbkString = new String(fixedBytes, "GBK");
            return new String(gbkString.getBytes("UTF-8"), "UTF-8");
        } catch (UnsupportedEncodingException e) {
            return rawText; // 转换失败，返回原始文本
        }
    }

    private static byte[] fixGBKBytes(byte[] rawBytes) {
        if (rawBytes.length % 2 != 0) {
            // 如果是奇数长度，去掉最后一个字节
            byte[] fixed = new byte[rawBytes.length - 1];
            System.arraycopy(rawBytes, 0, fixed, 0, fixed.length);
            return fixed;
        }
        return rawBytes;
    }

    // 或者更简洁的写法
    public static String convertGBKToUTF8(String gbkString) {
        try {
            return new String(gbkString.getBytes("GBK"));
        } catch (UnsupportedEncodingException e) {
            throw new RuntimeException("编码转换失败", e);
        }
    }
}