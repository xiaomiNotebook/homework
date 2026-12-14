# M03 AI 智能摘要与重点提炼 —— 代码说明


## 配置说明（使用时请务必替换成自己的api，不然ai功能运行不了！！）

配置文件：`assets/ai.properties`。提交到仓库时 `ai.api.key` 必须是占位符 `<<YOUR_API_KEY>>`。

```properties
ai.mock=false
ai.endpoint=https://ark.cn-beijing.volces.com/api/v3/chat/completions
ai.api.key=<<YOUR_API_KEY>>
ai.model=doubao-seed-evolving
ai.timeout.ms=60000
```

| 字段              | 说明                                               |
| --------------- | ------------------------------------------------ |
| `ai.mock`       | `false` 真实调用；`true` 本地模拟，不外发数据                   |
| `ai.endpoint`   | OpenAI 兼容的 `/chat/completions` 完整地址（示例为火山方舟华北地域） |
| `ai.api.key`    | 以 `Authorization: Bearer <key>` 发送；**不要提交真实值**   |
| `ai.model`      | 模型 ID；`doubao-seed-evolving` 为深度思考模型，无需日期后缀      |
| `ai.timeout.ms` | 连接/读取超时，深度思考模型建议 60000                           |

**用法**：把 `ai.api.key` 换成自己的 Key → Android Studio 点 Run → 打开便签走「AI 摘要」。  
改 assets 文件必须重新 Run（重新打包 APK）才生效。

> 火山方舟实测：该模型支持 `/api/v3/chat/completions`，返回的 `content` 是最终答案、  
> `reasoning_content` 是思考过程；`AiClient` 只取 `content`，不受思考内容干扰。

---
## 代码文件清单

### 新增 · tool 层

| 文件                         | 职责                                                    |
| -------------------------- | ----------------------------------------------------- |
| `AiClient.java`            | 公共请求服务：组装请求 → 调传输层 → 归一化响应与错误                         |
| `AiConfig.java`            | 配置数据类（endpoint / apiKey / model / timeout / mockMode） |
| `AiSettings.java`          | 配置读取：assets 内置 > 设备私有目录 > mock                        |
| `HttpAiTransport.java`     | 基于 `HttpURLConnection` 的 POST 传输，无第三方依赖               |
| `MockAiTransport.java`     | 离线模拟传输，供单测和无密钥演示                                      |
| `SummaryPrompts.java`      | 摘要提示词构造，约束模型只输出指定 JSON                                |
| `SummaryParser.java`       | 把模型 JSON 解析为三段结果并做长度/条数收敛                             |
| `AiSummaryController.java` | 摘要业务编排：提示词 + 公共 AI 服务 + 解析器                           |
| `Json.java`                | 极简 JSON 转义/读取工具（无 Gson 依赖）                            |

### 新增 · 界面与资源

| 文件                                     | 职责                           |
| -------------------------------------- | ---------------------------- |
| `ui/NoteSummaryActivity.java`          | 摘要结果页：确认、加载、展示、复制/另存/重生成     |
| `res/layout/activity_note_summary.xml` | 结果页布局（卡片式：渐变头 + 三色卡片 + 胶囊按钮） |
| `res/drawable/summary_*.xml`           | 头部渐变、卡片背景、三色竖条、按钮状态样式        |
| `res/color/summary_btn_*_text.xml`     | 按钮文字状态色（含禁用态）                |
| `assets/ai.properties`                 | 内置配置（提交时用占位符，本地填真 Key）       |

### 修改 · 既有文件（仅追加，未改动原有逻辑）

| 文件                                                       | 改动                                                                                |
| -------------------------------------------------------- | --------------------------------------------------------------------------------- |
| `ui/NoteEditActivity.java`                               | 菜单新增 `case R.id.menu_ai_summary` → `openAiSummary()`（先 `saveNote()`，只传 noteId 跳转） |
| `res/menu/note_edit.xml`                                 | 新增菜单项 `menu_ai_summary`（未复用/改动既有 ID）                                              |
| `res/values/strings.xml`、`res/values-zh-rCN/strings.xml` | 新增 AI 摘要相关中英文文案                                                                   |
| `res/values/colors.xml`                                  | 追加 `summary_*` 配色                                                                 |
| `build.gradle`                                           | 增加 `assets.srcDirs = ['assets']`                                                  |
| `AndroidManifest.xml`                                    | 注册 `.ui.NoteSummaryActivity`                                                      |

---

## 核心类说明

### AiClient（公共 AI 服务，可直接复用）

- 统一请求 `AiRequest(systemPrompt, userContent)`、统一响应 `AiResponse(error, text, detail)`
- 传输层通过 `AiTransport` 接口注入，默认按配置自动选 HTTP 或 Mock
- `call()` 校验顺序：正文为空 → 未配置 → 传输 → 解析 → 空响应
- 错误归一化到 8 类：`EMPTY_CONTENT`、`NOT_CONFIGURED`、`TIMEOUT`、`NETWORK`、  
  `HTTP_ERROR`、`INVALID_JSON`、`EMPTY_RESPONSE`、`TRANSPORT_ERROR`
- 响应提取兼容两种形态：OpenAI 风格的任意层级 `content` 字段；或直接返回含 `summary` 的业务 JSON

### AiSummaryController（摘要业务编排）

```
summarize(config, noteContent) → Result(error, detail, Summary)
```

组合 `SummaryPrompts` + `AiClient` + `SummaryParser`，是 UI 唯一需要调用的业务入口。

### SummaryParser（结果收敛）

- 剥离模型常见的 ` ```json ... ``` ` 代码围栏
- 解析 `summary`（字符串）、`keyPoints`（数组）、`keywords`（数组）
- 长度上限：摘要 160 字、重点 80 字/条、关键词 24 字/个
- 条数上限：重点 5 条、关键词 8 个；缺字段/空值一律回退为空集合，不把模型自由文本透传到界面
- 任何输入都返回非 null 结果（可能为空），由调用方决定是否报「摘要结果为空」

### AiSettings（配置优先级）

1. `assets/ai.properties`（打包进 APK，**改文件后点 Run 即生效，无需 adb push**）
2. 应用私有目录 `files/ai.properties`（兼容旧的 adb push 流程）
3. 都没有，或 Key 仍是占位符 → `AiConfig.mock()`

---

## 如何复用：

公共 AI 服务是 `AiClient`，与摘要业务无关。换一套提示词即可复用：

```java
AiConfig config = AiSettings.load(context);
AiClient client = new AiClient();
AiClient.AiResponse response = client.call(config,
        new AiClient.AiRequest(MY_TODO_SYSTEM_PROMPT, noteContent));
if (response.isSuccess()) {
    String modelText = response.text;   // 再写自己的 Parser 解析
}
```

要点：

- 网络层、超时、Bearer 认证、错误分类都已封装，无需再造一套
- 自己的业务解析请仿照 `SummaryParser` 写成纯 Java 类，便于单测
- 别忘了在提示词里约束「只依据原文、输出严格 JSON」

---

## 单元测试

`src/test/java/net/micode/notes/tool/`，共 **19 条新增用例**，全部不依赖真实网络与密钥：

| 测试类                       | 用例数 | 覆盖                      |
| ------------------------- | --- | ----------------------- |
| `JsonTest`                | 5   | JSON 转义、字符串/数组读取        |
| `AiClientTest`            | 6   | 空正文、未配置、mock、成功、各类错误归一化 |
| `AiSummaryControllerTest` | 4   | 完整链路、空结果、错误透传           |
| `SummaryParserTest`       | 4   | 正常解析、代码围栏、缺字段、超长收敛      |

验证命令：

```bash
./gradlew testDebugUnitTest assembleDebug
```

（当前环境命令行验证结果：31 条用例全过，含 M09/M10 回归 12 条；BUILD SUCCESSFUL）

---

## 安全说明

- 真实 API Key **不写死在代码里**，运行时从配置读取
- 仓库中的 `assets/ai.properties` 只保留占位符；`doc/evidence/member-2/ai.properties`（含真 Key）已被 `.gitignore` 排除
- 用户主动点击「继续」后才发送正文，取消不外发
- 结果不覆盖原便签；支持复制、另存为新便签
- 若 Key 曾提交或出现在公开渠道，请在服务端轮换后再使用
