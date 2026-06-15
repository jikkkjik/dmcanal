# dmcannal

达梦数据库 CDC 工具，基于达梦 LogMNR（Log Miner）JNI 接口，实时捕获数据库变更事件，并通过多种方式推送给下游服务。功能类似 MySQL Canal，专为达梦数据库（DM8）设计。

## 功能特性

- **实时变更捕获**：基于 LogMNR 解析归档日志，捕获 INSERT / UPDATE / DELETE
- **事务完整性**：自动跳过回滚数据（`rollBack=1`），处理长 SQL 截断（`csf` 拼接）
- **双模输出**：
  - **嵌入式**：同 JVM 注册监听器，通过回调接收事件
  - **HTTP Webhook**：POST JSON 到指定 URL，语言无关
- **自动文件轮转**：自动检测新的归档日志文件并切换
- **优雅关闭**：Shutdown Hook 保证资源释放（`closeConnect`、`deinitLogmnr`）
- **配置外置**：所有参数通过 `canal.properties` 管理，无需改代码

## 系统要求

- JDK 8+
- Maven 3.6+（仅构建时需要）
- 达梦数据库 DM8，已开启归档（`ARCH_INI=1`）和逻辑日志记录（`RLOG_APPEND_LOGIC=1/2/3`）
- `lib/com.dameng.logmnr.jar`（达梦 LogMNR JNI 库，需从达梦安装目录 `jar/logmnr.jar` 获取）

## 快速开始

### 1. 获取 logmnr.jar

从达梦数据库安装目录下复制 `logmnr.jar` 到项目 `lib/` 目录：

```bash
cp $DM_HOME/jar/logmnr.jar lib/com.dameng.logmnr.jar
```

### 2. 修改配置

编辑 `src/main/resources/canal.properties`：

```properties
# 达梦数据库连接
canal.db.host=127.0.0.1
canal.db.port=5237
canal.db.user=SYSDBA
canal.db.password=your_password

# 归档日志目录
canal.db.archDir=/home/dm8/arch/

# 轮询间隔（毫秒）
canal.poll.intervalMs=3000
# 每次获取记录数
canal.poll.batchSize=100

# LogMNR 并行解析线程数（2-16）
canal.logmnr.parallelNum=16

# HTTP Webhook 推送（启用后会 POST JSON 到该地址）
canal.sink.http.enabled=false
canal.sink.http.url=http://your-service:8080/canal/event
```

### 3. 构建

```bash
mvn clean package
```

输出 fat JAR：`target/dmcannal-1.0.0-jar-with-dependencies.jar`

### 4. 运行

```bash
java -jar target/dmcannal-1.0.0-jar-with-dependencies.jar
```

按 `Ctrl+C` 优雅停止。

## 使用方式

### 方式一：独立服务 + HTTP Webhook

```bash
# 1. 配置 canal.sink.http.enabled=true 和 canal.sink.http.url
# 2. 启动
java -jar target/dmcannal-1.0.0-jar-with-dependencies.jar
```

dmcannal 会将变更事件 POST 到配置的 URL。事件格式见下文。

### 方式二：嵌入到 Java 项目

```xml
<dependency>
    <groupId>com.dm</groupId>
    <artifactId>dmcannal</artifactId>
    <version>1.0.0</version>
</dependency>
```

```java
CanalConfig config = new CanalConfig();
CanalServer server = new CanalServer(config);

// 订阅所有变更
server.getClient().subscribeAll(msg -> {
    System.out.println("收到变更: " + msg.toJson());
});

// 订阅指定表
server.getClient().subscribe("SYSDBA", "test", msg -> {
    System.out.println("test 表变更: " + msg.getOperation());
});

server.start();
```

## 事件格式

### INSERT

```json
{
  "xid": "0x0000000000042E2F",
  "operation": "INSERT",
  "schemaName": "SYSDBA",
  "tableName": "test",
  "timestamp": "2025-12-01 10:06:43.04",
  "ssn": 0,
  "rolledBack": false,
  "data": {
    "key": "id",
    "id": "6",
    "name": "hello",
    "text": "world"
  }
}
```

### UPDATE

```json
{
  "operation": "UPDATE",
  "schemaName": "SYSDBA",
  "tableName": "test",
  "before": {
    "before_data": {
      "key": "id",
      "id": "3",
      "name": "old_name"
    }
  },
  "after": {
    "after_data": {
      "key": "id",
      "id": "3",
      "name": "new_name"
    },
    "changed_fields": {
      "name": {
        "from": "old_name",
        "to": "new_name"
      }
    }
  }
}
```

### DELETE

```json
{
  "operation": "DELETE",
  "schemaName": "SYSDBA",
  "tableName": "test",
  "before": {
    "before_data": {
      "key": "id",
      "id": "5",
      "name": "deleted_name"
    }
  }
}
```

## 项目结构

```
src/main/java/com/dm/canal/
├── Main.java                # 启动入口 + Shutdown Hook
├── CanalServer.java         # 核心引擎，管理 LogMNR 生命周期
├── config/
│   └── CanalConfig.java     # 配置加载（canal.properties）
├── model/
│   ├── CanalMessage.java    # 事件消息模型
│   └── OperationType.java   # INSERT / UPDATE / DELETE 枚举
├── sink/
│   ├── CanalSink.java       # 输出接口
│   ├── ConsoleSink.java     # 控制台输出
│   └── HttpSink.java        # HTTP Webhook 推送
├── client/
│   ├── CanalClient.java     # 嵌入式客户端接口
│   ├── CanalMessageListener.java  # 消息监听器
│   └── SimpleCanalClient.java     # 默认实现
└── util/
    └── SqlParser.java       # SQL Redo 解析
```

## LogMNR API 问题修复记录

| 问题 | 原代码 | 修复 |
|---|---|---|
| 缺少 `closeConnect` | 从未调用，连接泄漏 | `stop()` 中调用 `closeConnect(connId)` |
| SQL 截断 (`csf` 标志) | 忽略，长 SQL 静默丢失 | `csf==1` 时按 `ssn` 缓冲拼接 |
| 回滚数据 (`rollBack`) | 不检查，回滚事务也下发 | `rollBack==1` 直接跳过 |
| 轮询效率 | 每轮 `init → connect → ... → deinit` | `init/connect` 做一次，循环只 `start → get → end` |
| 归档文件轮转 | 无处理 | 每轮检测最新文件，变化时 `endLogmnr(0)` + `addLogFile` |
| 异常处理 | 单 catch 包整个循环，异常即挂 | 每轮独立 try-catch，异常打日志继续 |
| 优雅关闭 | 无 | `Runtime.addShutdownHook` + `server.stop()` |

## License

MIT
