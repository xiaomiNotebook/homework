# M05 / M06 详细设计

## 1. 设计范围

本设计覆盖成员 4 的维护包：

| 编号 | 功能 | 分值 | 目标 |
|---|---|---:|---|
| M05 | 便签历史版本与内容恢复 | 6 | 修改并保存时保留旧正文，可查看并恢复，每条最多 10 个版本 |
| M06 | 编辑撤销与重做 | 4 | 编辑过程中撤销/重做，撤销后输入新内容时清空重做栈 |

不在本设计范围内：富文本、图片、账号、云同步、AI 摘要、标签等。

## 2. 总体结构

```text
NoteEditActivity
├── saveNote()
│   ├── HistoryUtils.getDbContent()      读取数据库中的旧正文
│   ├── getWorkingText()                 把界面文本同步到 WorkingNote
│   ├── WorkingNote.saveNote()           写入新正文
│   └── HistoryUtils.saveHistory()       新正文保存成功后写入旧正文快照
├── showHistoryDialog()
│   └── HistoryUtils.getHistoryCursor()  读取 note_history 并弹窗
└── M06 撤销/重做
    ├── TextWatcher                      记录文本变化
    ├── Stack<String> mUndoStack         撤销栈
    ├── Stack<String> mRedoStack         重做栈
    └── 顶部按钮 / 菜单                  触发撤销、重做

HistoryUtils
├── getDbContent()       ContentResolver 查询 data.content
├── saveHistory()        insert + 只保留最新 10 条
└── getHistoryCursor()   查询 note_history，调用方关闭 Cursor

NotesDatabaseHelper
├── DB_VERSION = 5
├── onCreate()           创建 note_history
└── upgradeToV5()        从 v4 升级时创建 note_history
```

## 3. 数据库设计

### 3.1 表结构

`note_history` 定义在 `NotesDatabaseHelper` 中：

| 字段 | 类型 | 说明 |
|---|---|---|
| `_id` | INTEGER PRIMARY KEY AUTOINCREMENT | 历史记录主键 |
| `note_id` | INTEGER | 对应 `note` 表的便签 ID |
| `content` | TEXT | 旧版本完整正文 |
| `modified_date` | INTEGER | 快照写入时间，毫秒时间戳 |

数据库版本从 4 升到 5，`onCreate()` 和 `upgradeToV5()` 都使用 `CREATE TABLE IF NOT EXISTS`，避免重复建表。

### 3.2 为什么不用 `note.snippet`

`note.snippet` 是 `data` 表触发器维护的摘要，可能被截断、替换换行，不能还原完整便签。历史快照必须保存 `data.content`。

### 3.3 保留策略

每次写入后执行：

```sql
DELETE FROM note_history
WHERE note_id = ?
  AND _id NOT IN (
      SELECT _id FROM note_history
      WHERE note_id = ?
      ORDER BY modified_date DESC, _id DESC
      LIMIT 10
  )
```

只保留最新 10 条，并按 `modified_date DESC, _id DESC` 处理同一毫秒内的先后关系。

## 4. M05：历史版本与恢复

### 4.1 保存流程

`NoteEditActivity.saveNote()` 的顺序是设计的核心：

1. 记录 `exists` 和 `noteId`。
2. 如果便签已入库，调用 `HistoryUtils.getDbContent(this, noteId)`，在 `getWorkingText()` 之前读取数据库旧正文。
3. 调用 `getWorkingText()`，把普通编辑框或清单列表中的内容同步到 `WorkingNote`。
4. 用 `mWorkingNote.getContent()` 作为新正文。不能直接用 `mNoteEditor.getText()`，因为清单模式下编辑框是空的。
5. 比较旧正文和新正文；只有内容确实变化才标记 `shouldSaveHistory`。
6. 调用 `mWorkingNote.saveNote()` 写入新正文。
7. **保存成功后**才调用 `HistoryUtils.saveHistory(noteId, oldContent)`，避免出现“历史写入成功但新正文没保存”的幽灵记录。

### 4.2 读取旧正文

`HistoryUtils.getDbContent()` 通过 ContentResolver 查询：

```text
Uri:       Notes.CONTENT_DATA_URI
Projection: data.content
Selection:  data.note_id = ? AND data.mime_type = ?
Args:       noteId, DataConstants.NOTE
Sort:       data._id DESC
```

`DataConstants.NOTE` 的实际值是 `vnd.android.cursor.item/text_note`（下划线），不能写成 `text.note`。Cursor 在 `finally` 中关闭。

### 4.3 查看与恢复

`showHistoryDialog()`：

1. 未入库的新便签提示“请先保存便签内容”。
2. 查询 `note_history`，按时间倒序复制到 `items` 和 `contents`，然后立即关闭 Cursor。
3. 列表项显示“版本时间 + 正文前 24 字预览”。
4. 点击某个版本后：
   - 普通模式：`mNoteEditor.setText(restored)`，光标移到末尾；
   - 清单模式：`mWorkingNote.setWorkingText(restored)` 后调用 `switchToListMode(restored)`；
   - 调用 `saveNote()` 立即持久化恢复结果。恢复前的当前正文会作为一条新的历史快照写入，因此恢复操作本身也可撤回。

### 4.4 异常与边界

| 场景 | 处理 |
|---|---|
| 新建便签 | `existInDatabase()` 为 false，不写历史 |
| 旧正文为空 | `TextUtils.isEmpty(oldContent)`，不写历史 |
| 旧正文和新正文相同 | 不写历史 |
| `data` 中没有正文行 | `getDbContent()` 返回空串，跳过历史 |
| 普通模式 / 清单模式 | 统一用 `WorkingNote.getContent()` 作为新正文 |
| 历史表插入失败 | `insert()` 返回 -1，记录 `M05_DEBUG` 日志，不崩溃 |
| 历史超过 10 条 | SQL 只保留最新 10 条 |
| 数据库连接 | 使用 `NotesDatabaseHelper` 单例，不关闭 db，只关闭 Cursor |

## 5. M06：撤销与重做

### 5.1 数据结构

| 成员 | 作用 |
|---|---|
| `mUndoStack` | 保存可撤销的历史文本 |
| `mRedoStack` | 保存可重做的文本 |
| `mLastText` | 当前文本的快照，避免 TextWatcher 重复入栈 |
| `mIsUndoRedoAction` | 标记当前 `setText()` 是撤销/重做触发的，避免再次入栈 |

### 5.2 文本变化记录

在 `initResources()` 中给 `mNoteEditor` 注册 `TextWatcher`：

```text
afterTextChanged(s)
  ├── 如果是撤销/重做触发的 setText：忽略
  ├── 如果 currentText != mLastText：
  │     ├── mUndoStack.push(mLastText)
  │     ├── mLastText = currentText
  │     └── mRedoStack.clear()
```

“撤销后重新输入会清空重做栈”就是通过 `mRedoStack.clear()` 实现的。

### 5.3 撤销

```text
点击撤销按钮 / 菜单撤销
  ├── mUndoStack 为空：Toast“没有可撤销的操作”
  └── 非空：
        ├── mIsUndoRedoAction = true
        ├── mRedoStack.push(mLastText)
        ├── mLastText = mUndoStack.pop()
        ├── mNoteEditor.setText(mLastText)
        ├── 光标移到末尾
        └── mIsUndoRedoAction = false
```

### 5.4 重做

与撤销对称：

```text
mUndoStack.push(mLastText)
mLastText = mRedoStack.pop()
mNoteEditor.setText(mLastText)
```

### 5.5 入口

- 顶部 `btn_undo`、`btn_redo` 按钮；
- 编辑页菜单 `menu_undo`、`menu_redo`；
- 两者共用同一套栈和逻辑。

### 5.6 已知限制

- 撤销栈没有设置上限，长时间编辑大量文本时可能持续占用内存；建议后续加 `MAX_UNDO = 50/100`，超出时移除栈底。
- 撤销/重做栈只存在于当前 Activity，内存，旋转屏幕或退出页面后不保留。当前设计目标是“本次编辑过程内”的撤销，符合 M06 的范围。
- 清单模式下撤销/重做只作用于 `mNoteEditor` 的文本，不会逐条操作清单条目；这是当前实现的边界。

## 6. 影响范围

| 文件 | 修改内容 |
|---|---|
| `data/NotesDatabaseHelper.java` | DB_VERSION 5、`note_history` 表、v4→v5 升级、`getInstance()` 改为 public |
| `tool/HistoryUtils.java` | 旧正文查询、历史写入、10 条保留、历史查询 |
| `ui/NoteEditActivity.java` | `saveNote()` 快照逻辑、历史弹窗、撤销/重做栈与按钮/菜单 |
| `res/layout/note_edit.xml` | 新增 `btn_history`、`btn_undo`、`btn_redo` |
| `res/menu/note_edit.xml` | 新增撤销/重做菜单项 |
| `res/values/strings.xml` | 新增按钮/提示文案 |

## 7. 验收对应

| 验收项 | 设计对应 |
|---|---|
| 修改保存时生成旧版本快照 | `saveNote()` 先读旧正文，保存成功后写历史 |
| 查看历史版本 | `showHistoryDialog()` 查询 `note_history` |
| 恢复历史版本 | 普通/清单模式分别恢复，并立即 `saveNote()` |
| 每条最多 10 个版本 | `saveHistory()` 的 `NOT IN ... LIMIT 10` |
| 撤销/重做 | `mUndoStack` / `mRedoStack` + TextWatcher |
| 撤销后输入清空重做 | `mRedoStack.clear()` |
| 不破坏原保存机制 | 历史写入放在 `WorkingNote.saveNote()` 成功之后 |
