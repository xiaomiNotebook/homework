# 成员 3 M04 详细设计

## 1. 总体结构

功能采用“页面与工具类分离”的方式实现，AI 请求复用成员 2 的公共服务。

```
界面层
   ├─ NoteEditActivity（入口、传参、接收并回写清单）
   └─ TodoExtractActivity（提取页面、编辑、删除、生成清单）
            │
工具层
   ├─ TodoPrompt（构造提示词）
   ├─ TodoParser（解析 AI 返回的 JSON）
   ├─ TodoItem（待办事项模型）
   └─ MockTodoTransport（模拟 AI 响应，用于测试）
            │
公共 AI 服务（成员 2 实现，M04 复用）
   └─ AiClient / AiSettings / 传输层
```

这样划分的原因：

- 提示词、解析、数据模型与界面分开，便于单独检查和调整。
- AI 请求复用公共服务，避免重复开发网络请求模块。
- 清单沿用便签原有机制，不另建数据存储。

## 2. 类设计

| 类 | 职责 |
|---|---|
| `TodoItem` | 单条待办事项，字段为 title、date、priority |
| `TodoPrompt` | 构造待办提取提示词 |
| `TodoParser` | 解析和校验 AI 返回的 JSON，用 Result / Error 封装结果 |
| `MockTodoTransport` | 提供模拟 AI 响应，用于功能测试 |
| `TodoExtractActivity` | 后台调用 AI、展示结果、编辑、删除、生成清单 |
| `NoteEditActivity` | 提供入口，传递便签 ID 和正文，接收清单并回写 |

### 2.1 TodoPrompt

要求 AI：识别便签正文中明确的待办事项；提取标题、日期和优先级；不得编造日期或优先级；按指定 JSON 结构返回。

### 2.2 TodoParser

解析时区分以下情况，使页面能给出对应提示：

- 返回内容为空
- JSON 格式无效
- 缺少 `todos` 字段
- `todos` 不是数组
- 数组中存在无效事项
- 正常返回空数组

### 2.3 TodoExtractActivity

- 在后台线程执行 AI 请求，不阻塞界面。
- 显示加载状态，防止重复发起请求。
- 页面销毁时取消正在执行的任务。
- 没有有效待办事项时，限制清单生成。

## 3. 数据设计

### 3.1 AI 返回格式

```json
{
  "todos": [
    { "title": "完成课程作业", "date": "2026-12-05", "priority": "高" },
    { "title": "整理会议纪要", "date": "", "priority": "中" }
  ]
}
```

- `todos`：待办事项数组。
- `title`：必填。
- `date`、`priority`：没有明确信息时可为空。

## 4. 关键时序

```
编辑菜单点击“AI 待办提取”
  → 保存当前编辑内容，检查正文是否为空
  → startActivityForResult(TodoExtractActivity)，传便签 ID 与正文
  → 后台线程调用 AiClient
  → TodoParser 解析返回 JSON
  → 展示列表；用户可编辑、长按删除
  → 确认生成：转换为清单文本，setResult 返回
  → NoteEditActivity 接收，切换到清单模式，走原有保存流程
```

## 5. 异常处理

| 异常情况 | 处理方式 |
|---|---|
| 便签正文为空 | 提示用户，不发起 AI 请求 |
| AI 服务未配置 | 显示对应错误提示 |
| 请求超时 | 显示超时提示 |
| 网络异常 | 显示网络错误提示 |
| HTTP 请求失败 | 显示请求失败提示 |
| AI 返回内容为空 | 提示没有有效返回内容 |
| JSON 格式错误 | 显示解析错误提示 |
| 未提取到待办事项 | 显示空结果状态 |
| 用户删除全部事项 | 不允许生成空清单 |
| 用户输入空标题 | 提示标题不能为空，不保存本次编辑 |

## 6. 与原有系统的关系

- AI 请求：复用成员 2 的公共 AI 服务。
- 便签内容：通过 `NoteEditActivity` 传递和接收。
- 清单展示与持久化：使用便签原有清单模式和保存机制。
- 不新增待办事项数据库表。
