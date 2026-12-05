# 成员 3 M04 实现细节与交接说明

## 1. 新增文件清单

| 文件 | 类型 | 说明 |
|---|---|---|
| `tool/TodoItem.java` | 新增 | 待办事项数据模型 |
| `tool/TodoPrompt.java` | 新增 | AI 提示词构造 |
| `tool/TodoParser.java` | 新增 | AI 返回 JSON 的解析与异常处理 |
| `tool/MockTodoTransport.java` | 新增 | 模拟 AI 响应 |
| `ui/TodoExtractActivity.java` | 新增 | 提取页面及主要交互逻辑 |
| `res/layout/activity_todo_extract.xml` | 新增 | 提取页面布局 |
| 编辑对话框相关布局资源 | 新增 | 待办事项编辑对话框 |

## 2. 修改文件清单

| 文件 | 改动内容 |
|---|---|
| `ui/NoteEditActivity.java` | 新增菜单入口、页面跳转、结果接收与清单回写 |
| `res/menu/note_edit.xml` | 新增 AI 待办提取菜单项 |
| `AndroidManifest.xml` | 注册 `TodoExtractActivity` |
| `res/values/strings.xml` | 新增英文文案 |
| `res/values-zh-rCN/strings.xml` | 新增中文文案 |

> 以上为主要文件，完整清单以 PR #35 的 Files changed 为准。

## 3. 关键实现点

### 3.1 复用公共 AI 服务

- M04 通过成员 2 的 `AiClient` 调用 AI，自身只实现待办业务的提示词（`TodoPrompt`）与解析（`TodoParser`）。
- `AiClient` 是同步调用，因此请求放在后台任务中执行，避免阻塞 UI 线程。
- 公共服务的响应提取流程要求结果放在 `content` 字段中，因此 `MockTodoTransport` 的模拟响应需按该约定包装，直接返回 `{"todos":[...]}` 不能通过现有流程。

### 3.2 编辑与删除

- 编辑：点击待办事项弹出对话框，预填原有标题、日期、优先级；保存后更新对应事项；取消则不修改原数据；标题为空时校验并提示。
- 删除：没有独立删除按钮，操作为长按待办事项 → 确认对话框 → 确认后删除；取消则保留。

### 3.3 清单生成与回写

- 确认后将待办事项转换为清单文本，返回原 `NoteEditActivity`。
- 若原便签不是清单模式，则切换到清单模式，再由原有保存流程持久化。
- 为避免页面恢复时用旧文本覆盖刚生成的清单，回写时通过 `getWorkingText()` 获取当前工作文本。

## 4. 已知限制

- 提取结果依赖 AI 服务的返回质量，提示词只约束“不得编造”，不能保证 AI 完全遵守，因此保留了用户编辑和删除步骤。
- 功能依赖成员 2 的 AI 服务配置，未配置时只给出错误提示。
- 清单为纯文本转换，不另存待办的日期、优先级等结构化数据。

## 5. 构建与运行

```powershell
cd src\maintained
.\gradlew.bat assembleDebug --console=plain
```

## 6. 提交与 PR 安排

| 项 | 内容 |
|---|---|
| 分支 | `member-3` |
| 功能提交 | `a0a67d9`，`feat(member-3): add AI todo extraction and checklist generation` |
| PR | #35，`【M04】实现 AI 待办事项提取、编辑与清单生成功能` |
| 目标分支 | `develop` |
| 状态 | 等待审核，尚未合并 |

## 7. 入口约定 / 交接说明

| 功能 | 页面 | 菜单文件 | 跳转方式 |
|---|---|---|---|
| M04 AI 待办提取 | 便签编辑页 | `res/menu/note_edit.xml` | 保存当前内容后，显式 Intent 跳转 `TodoExtractActivity`，传便签 ID 与正文 |

约定：

- 入口只新增菜单项，不改既有菜单项。
- 字符串同时添加中英文。
- 页面间只传便签 ID 和正文快照，生成的清单通过 Activity 结果返回。
- AI 请求一律复用公共 AI 服务，不重复实现。
