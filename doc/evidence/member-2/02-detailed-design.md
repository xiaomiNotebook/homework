# M03 AI 智能摘要与重点提炼 — 详细设计

## 1. 总体结构

```text
NoteEditActivity (menu_ai_summary)
        │  saveNote() 后只传 noteId
        ▼
NoteSummaryActivity ── AiSettings ──> ai.properties（应用私有目录）
        │                              └─ 无配置 → AiConfig.mock()
        │  用户确认后才调用
        ▼
AiSummaryController ── SummaryPrompts ──> AiClient ──> AiTransport
        │                                   │            ├─ HttpAiTransport（真实服务）
        │                                   │            └─ MockAiTransport（演示/测试）
        ▼                                   ▼
SummaryParser <── 响应 text <──────── 统一响应/错误分类
        │
        ▼
结果页只读展示 + 复制 / 另存为新便签 / 重新生成
```

## 2. 实际受影响文件

### 新增（tool 层，纯 Java）

| 文件 | 职责 |
|---|---|
| `src/net/micode/notes/tool/Json.java` | 极简 JSON：转义、读字符串字段、读字符串数组字段 |
| `src/net/micode/notes/tool/AiConfig.java` | 配置对象，endpoint/key/model/timeout/mock，来自运行期 |
| `src/net/micode/notes/tool/AiClient.java` | 公共请求服务：AiRequest/AiResponse、错误分类、传输层接口 |
| `src/net/micode/notes/tool/HttpAiTransport.java` | HttpURLConnection POST，超时、HTTP 错误、协议提取 |
| `src/net/micode/notes/tool/MockAiTransport.java` | 离线模拟响应，不访问网络 |
| `src/net/micode/notes/tool/SummaryPrompts.java` | 摘要系统提示词与用户提示词构造 |
| `src/net/micode/notes/tool/SummaryParser.java` | 摘要/重点/关键词解析与裁剪 |
| `src/net/micode/notes/tool/AiSummaryController.java` | 业务编排：提示词 → 服务 → 解析器 |
| `src/net/micode/notes/tool/AiSettings.java` | 从应用私有目录读取配置，失败回落 mock |

### 新增（界面与资源）

| 文件 | 职责 |
|---|---|
| `src/net/micode/notes/ui/NoteSummaryActivity.java` | 结果页：确认、异步调用、展示、复制、另存 |
| `res/layout/activity_note_summary.xml` | 结果页布局 |
| `res/menu/note_edit.xml`（修改） | 新增一项 `menu_ai_summary`，不动既有项 |
| `res/values/strings.xml`、`res/values-zh-rCN/strings.xml`（修改） | 新增 `summary_*` 与 `menu_ai_summary` 文案 |
| `AndroidManifest.xml`（修改） | 注册 `.ui.NoteSummaryActivity` |
| `src/net/micode/notes/ui/NoteEditActivity.java`（修改） | 新增 `case R.id.menu_ai_summary` 与 `openAiSummary()` |

### 新增（测试）

- `src/test/java/net/micode/notes/tool/JsonTest.java`
- `src/test/java/net/micode/notes/tool/AiClientTest.java`
- `src/test/java/net/micode/notes/tool/AiSummaryControllerTest.java`
- `src/test/java/net/micode/notes/tool/SummaryParserTest.java`

## 3. 关键流程

1. 用户在编辑页点「AI 摘要」→ `saveNote()` 保证落盘最新正文 → 若便签 id ≤ 0（空新便签未入库）提示并返回 → 显式 `Intent` 只带 `noteId` 跳转。
2. 结果页 `onCreate` 只读查询正文；为空则显示「该便签暂无内容」，不弹出确认框。
3. 弹出确认框说明正文将发送至模型服务；点「取消」不发起任何请求。
4. 点「继续」→ `ProgressDialog` → `AsyncTask` 后台调用 `AiSummaryController.summarize(config, content)`。
5. 成功：解析结果渲染到三个 TextView，启用底部按钮；失败：按 `AiClient.Error` 分类显示确定文案，按钮保持禁用。
6. 「复制结果」写入剪贴板；「另存为新便签」读取原 noteId 的 parent_id，用 `WorkingNote.createEmptyNote` 创建并保存独立新便签；「重新生成」再次走同一流程。

## 4. 数据与控制不变量

- 便签正文只读：M03 全程不调用任何修改原文的方法。
- 用户主动触发：菜单点击 + 结果页二次确认，缺一不可。
- 配置安全：`ai.properties` 位于 `getFilesDir()`，不提交仓库；不存在或读失败 → `AiConfig.mock()`，不访问网络。
- 响应归一化：`AiClient` 统一返回 `EMPTY_CONTENT` / `NOT_CONFIGURED` / `TIMEOUT` / `NETWORK` / `HTTP_ERROR` / `INVALID_JSON` / `EMPTY_RESPONSE` / `TRANSPORT_ERROR`，界面按枚举映射文案。
- 解析收敛：摘要最多 160 字、重点最多 5 条、关键词最多 8 个；模型返回的 Markdown 代码围栏会被剥离。
- 生命周期：`onDestroy` 取消 `AsyncTask` 并关闭对话框，避免页面退出后回调更新 UI。

## 5. 成员 3 复用约定

成员 3 的 M04 只需：

1. 准备自己的系统提示词，构造 `new AiRequest(prompt, content)`；
2. 复用 `new AiClient().call(config, request)` 或继承同一 `AiConfig`；
3. 用自己的解析器处理返回的 `response.text`，无需再写网络层。
