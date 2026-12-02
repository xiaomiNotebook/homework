# 成员 2 M03 实现细节与交接说明

## 1. 新增文件清单

| 文件 | 类型 | 说明 |
|---|---|---|
| `tool/Json.java` | 新增 | 极简 JSON 工具（纯 Java） |
| `tool/AiConfig.java` | 新增 | AI 运行期配置对象（纯 Java） |
| `tool/AiClient.java` | 新增 | 公共 AI 请求服务，统一请求/响应/错误分类 |
| `tool/HttpAiTransport.java` | 新增 | HttpURLConnection 传输层，无第三方依赖 |
| `tool/MockAiTransport.java` | 新增 | 离线模拟传输层 |
| `tool/SummaryPrompts.java` | 新增 | 摘要提示词 |
| `tool/SummaryParser.java` | 新增 | 摘要结果解析器 |
| `tool/AiSummaryController.java` | 新增 | 摘要业务编排 |
| `tool/AiSettings.java` | 新增 | 应用私有配置读取 |
| `ui/NoteSummaryActivity.java` | 新增 | 摘要结果页 |
| `res/layout/activity_note_summary.xml` | 新增 | 结果页布局 |
| `src/test/.../JsonTest.java` | 新增 | 5 条单测 |
| `src/test/.../AiClientTest.java` | 新增 | 6 条单测 |
| `src/test/.../AiSummaryControllerTest.java` | 新增 | 4 条单测 |
| `src/test/.../SummaryParserTest.java` | 新增 | 4 条单测 |

## 2. 修改文件清单

| 文件 | 改动内容 | 风险控制 |
|---|---|---|
| `res/menu/note_edit.xml` | 新增 `menu_ai_summary` 一项 | 只加一项，既有项顺序/id/文案不变 |
| `NoteEditActivity.java` | 新增 `case` 与 `openAiSummary()` | 只新增分支和方法，不改动既有逻辑 |
| `AndroidManifest.xml` | 注册 `NoteSummaryActivity` | 只新增节点，不改其他 Activity 属性 |
| `res/values/strings.xml` | 新增 `menu_ai_summary` 与 `summary_*` | 只新增键，不改既有键 |
| `res/values-zh-rCN/strings.xml` | 对应中文文案 | 同上 |

> 编辑页顶部已有的 `btn_overflow_menu` 可见入口由 M10 落地，M03 直接复用，未重复添加图标，避免资源冲突。

## 3. 关键实现点

### 3.1 公共 AI 服务

- `AiClient.call()` 校验顺序：正文为空 → 未配置且非 mock → 传输 → 提取 content → 空响应。
- 传输层通过接口注入：未注入时按配置自动选择 `MockAiTransport` 或 `HttpAiTransport`。
- 响应兼容两种协议：任意层级的 `content` 字符串字段，或直接返回含 `summary` 的业务 JSON。
- HTTP 传输设置连接/读取超时、Bearer 认证、响应长度上限，HTTP 非 2xx 归一化为 `HTTP_ERROR`。

### 3.2 配置与安全

- 配置文件：`context.getFilesDir()/ai.properties`，模板见同目录 `ai.properties.example`。
- 未配置、读取失败或 `endpoint` 为空 → mock 模式，界面提示「演示模式：未发送任何数据」。
- 密钥不进代码、不进仓库；`.gitignore` 已忽略 `build/` 与 `local.properties`，配置本身位于设备私有目录。

### 3.3 摘要解析

- 提示词严格要求只输出指定 JSON，禁止编造正文没有的事实、日期或结论。
- `SummaryParser` 剥离 Markdown 代码围栏后读取三个字段；缺字段按空处理，不抛异常。
- 三段长度与条数收敛，避免模型异常输出撑破界面。

### 3.4 已知限制

- 不解析富文本或清单结构，按纯文本摘要（与便签正文存储方式一致）。
- 结果页进入时读取一次正文快照；摘要过程中原便签若在别处被修改，本次结果仍基于进入时的快照。
- mock 模式的摘要为本地构造的示例文本，仅用于演示与测试，不代表真实模型能力。
- 未在 `call_note_edit.xml`（通话记录便签菜单）挂载入口，初期只支持普通便签。

## 4. 构建与测试

```powershell
cd D:\xiaomi\homework\src\maintained
.\gradlew.bat --offline testDebugUnitTest assembleDebug
```

- 本次执行结果：`BUILD SUCCESSFUL`，6 个测试类共 31 条用例全部通过（M03 新增 19 条，M09/M10 既有 12 条）。
- 产物：`build/outputs/apk/debug/micode-notes-debug.apk`
- 环境：JDK 21、Gradle 8.11.1（wrapper）、AGP 8.7.3；`compileSdk 34`。

## 5. 提交与 PR 安排

| 分支 | 内容 | 目标 | 说明 |
|---|---|---|---|
| `member-2` | M03 代码、资源、单测与本证据包 | `develop` | 由成员 3 复核（计划文档规定成员 3 评审成员 2 PR） |

建议提交拆分：

```text
feat(m03): 新增公共 AI 请求服务与摘要逻辑
feat(m03): 新增摘要结果页并在编辑页挂载入口
test(m03): 增加 JSON、AI 服务与摘要解析单元测试
docs(m03): 补充 M03 证据包与配置模板
```

## 6. 交接说明（供成员 3 复用）

- 公共 AI 请求格式见 `AiClient.AiRequest`：`systemPrompt` + `userContent`。
- 统一响应见 `AiClient.AiResponse`：`error` 枚举 + `text` + `detail`。
- M04 只需替换提示词与解析器；配置读取继续用 `AiSettings.load(context)`。
- 需避开的命名：`menu_ai_summary`、`summary_*`、`activity_note_summary`、`NoteSummaryActivity` 已由 M03 占用；既有 M09/M10 命名见 `doc/README.md` 第 5 节。
