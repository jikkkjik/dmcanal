# dmcannal

基于达梦 LogMNR API 的 CDC 工具，实时捕获 INSERT/UPDATE/DELETE 事件并推送。

## 项目本质

- 无 Maven/Gradle 外部依赖管理（除 fastjson 从 Maven Central）。`com.dameng.logmnr.jar` 是达梦私有 JNI 库，位于 `lib/` 且以 `<scope>system</scope>` 引入
- 达梦数据库需开启 `ARCH_INI=1` 和 `RLOG_APPEND_LOGIC=1/2/3` 才能工作

## 构建与运行

```bash
mvn clean package -q                          # 构建 fat JAR
java -jar target/dmcannal-1.0.0-jar-with-dependencies.jar   # 启动
Ctrl+C 优雅停止
```

## 架构

- **入口**: `Main.java` → 读配置 → 启动 `CanalServer` + 注册 Shutdown Hook
- **核心**: `CanalServer` — `initLogmnr`/`createConnect` 只做一次，轮询循环: `addLogFile` → `startLogmnr` → `getData` → 分发 → `endLogmnr(option=1)`
- **输出双通道**: `sink/ConsoleSink` (stdout) + `sink/HttpSink` (POST JSON) + `client/SimpleCanalClient` (同 JVM 回调)
- **嵌入式使用**: 创建 `CanalServer` → `server.getClient().subscribe(schema, table, listener)` → `server.start()`

## LogMNR API 关键处理

| 场景 | 处理 |
|---|---|
| `rollBack=1` | 跳过，不下发 |
| `csf=1` (SQL 片段) | 按 `ssn+xid` 缓冲，`csf=0` 时拼接完整 |
| 归档文件切换 | 每轮对比最新文件，变化时 `endLogmnr(option=0)` + `addLogFile(新文件, 3)` |
| `closeConnect` | `stop()` 时调用（原代码遗漏） |
| 异常 | 每轮独立 try-catch，网络异常重试 3 次 |

## 配置

所有配置在 `src/main/resources/canal.properties`，关键项：

```properties
canal.db.host / port / user / password       # 达梦连接
canal.db.archDir                              # 归档日志目录
canal.poll.intervalMs / batchSize             # 轮询参数
canal.sink.http.enabled / url                 # HTTP Webhook
```

## 注意事项

- `lib/com.dameng.logmnr.jar` 不发布到 Maven Central，需从达梦安装目录 `$DM_HOME/jar/logmnr.jar` 手动复制
- 默认凭据和路径硬编码在 `canal.properties`，生产环境必须改
- 无测试、无 CI
- 旧项目代码在 `dmcannal/` 子目录，新代码在根目录 `src/`
