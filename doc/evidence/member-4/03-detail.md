# M05 / M06 功能详细设计与实现说明

## 1. 功能一：M05 便签历史版本与内容恢复

### 1.1 用户流程

```text
打开已有便签
  → 修改正文
  → 返回 / 切后台 / 点击其他页面（触发 onPause）
  → saveNote()
      → 读取数据库中的旧正文
      → 保存新正文
      → 新正文保存成功后，把旧正文写入 note_history
  → 再次打开便签
  → 点击顶部历史按钮
  → 弹出历史版本列表
  → 选择一个版本
  → 正文恢复，并立即保存
```

### 1.2 实际改动

| 类/文件 | 实际改动 |
|---|---|
| `HistoryUtils.getDbContent()` | 通过 `ContentResolver` 查询 `Notes.CONTENT_DATA_URI`，条件是 `note_id` + `DataConstants.NOTE`，取 `data.content` |
| `HistoryUtils.saveHistory()` | 插入 `note_history`，并按 `modified_date DESC, _id DESC` 只保留最新 10 条 |
| `HistoryUtils.getHistoryCursor()` | 查询某条便签的历史记录，按时间倒序；Cursor 由调用方关闭 |
| `NotesDatabaseHelper` | `DB_VERSION = 5`；`onCreate()` 和 `upgradeToV5()` 创建 `note_history`；`getInstance()` 改为 public |
| `NoteEditActivity.saveNote()` | 先读旧正文，再 `getWorkingText()`，再用 `WorkingNote.getContent()` 作为新正文；保存成功后写历史 |
| `NoteEditActivity.showHistoryDialog()` | 读取历史、展示时间与正文预览、普通/清单模式恢复、恢复后立即保存 |
| `res/layout/note_edit.xml` | 顶部新增历史按钮 `btn_history` |
| `res/values/strings.xml` | 历史按钮 contentDescription 等文案 |

### 1.3 关键实现

旧正文查询不使用 `note.snippet`：

```java
cursor = context.getContentResolver().query(
        Notes.CONTENT_DATA_URI,
        new String[]{DataColumns.CONTENT},
        DataColumns.NOTE_ID + "=? AND " + DataColumns.MIME_TYPE + "=?",
        new String[]{String.valueOf(noteId), DataConstants.NOTE},
        DataColumns.ID + " DESC");
```

保存顺序：

```java
String oldContent = exists ? HistoryUtils.getDbContent(this, noteId) : "";
getWorkingText();
String newContent = mWorkingNote.getContent();
boolean saved = mWorkingNote.saveNote();
if (saved && shouldSaveHistory) {
    HistoryUtils.saveHistory(this, noteId, oldContent);
}
```

这里有两个关键点：

1. 必须在 `getWorkingText()` 之前读旧正文，否则 `WorkingNote` 可能已经被更新。
2. 必须先确认 `mWorkingNote.saveNote()` 成功，再写历史，避免旧正文写入成功但新正文保存失败。

### 1.4 历史恢复

`showHistoryDialog()` 先把 Cursor 内容复制到 `List<String> items` 和 `List<String> contents`，在 `finally` 中关闭 Cursor，再弹窗。

恢复时区分模式：

- 普通模式：`mNoteEditor.setText(restored)`，光标移到末尾；
- 清单模式：`mWorkingNote.setWorkingText(restored)`，再 `switchToListMode(restored)`；
- 最后调用 `saveNote()`，让恢复结果立即落库，同时把恢复前的当前正文写成新的历史快照。

### 1.5 历史保留规则

每次插入后执行：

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

只保留最新 10 条。原来“取第 11 条后 `_id >=` 删除”的写法会删掉最新记录、留下最旧记录，已经修正。

### 1.6 截图

- `doc/evidence/member-4/after/查看历史版本.png`
- `doc/evidence/member-4/after/恢复历史版本.png`
- `doc/evidence/member-4/before/修改前.png`
- `doc/evidence/member-4/after/修改后.png`

---

## 2. 功能二：M06 编辑撤销与重做

### 2.1 用户流程

```text
编辑文本
  → TextWatcher 记录变化
  → 点击撤销：回退到上一版文本
  → 点击重做：恢复被撤销的文本
  → 撤销后输入新内容：清空重做栈
```

### 2.2 实际改动

| 类/文件 | 实际改动 |
|---|---|
| `NoteEditActivity` | 新增 `mUndoStack`、`mRedoStack`、`mLastText`、`mIsUndoRedoAction` |
| `NoteEditActivity.initResources()` | 给 `mNoteEditor` 注册 `TextWatcher`；绑定 `btn_undo`、`btn_redo` |
| `NoteEditActivity.onOptionsItemSelected()` | 新增 `menu_undo`、`menu_redo` 分支 |
| `res/layout/note_edit.xml` | 顶部新增 `btn_undo`、`btn_redo` |
| `res/menu/note_edit.xml` | 新增撤销/重做菜单项 |
| `res/values/strings.xml` | 新增撤销/重做文案 |

### 2.3 核心逻辑

```text
afterTextChanged(s):
  if (!mIsUndoRedoAction && !s.equals(mLastText)):
      mUndoStack.push(mLastText)
      mLastText = s
      mRedoStack.clear()

撤销:
  if (mUndoStack.isEmpty()) 提示没有可撤销
  else:
      mIsUndoRedoAction = true
      mRedoStack.push(mLastText)
      mLastText = mUndoStack.pop()
      mNoteEditor.setText(mLastText)
      mIsUndoRedoAction = false

重做:
  if (mRedoStack.isEmpty()) 提示没有可重做
  else:
      mIsUndoRedoAction = true
      mUndoStack.push(mLastText)
      mLastText = mRedoStack.pop()
      mNoteEditor.setText(mLastText)
      mIsUndoRedoAction = false
```

`mIsUndoRedoAction` 的作用是防止撤销/重做时的 `setText()` 再次触发 TextWatcher，把刚弹出的文本重新压回栈里。

### 2.4 与 M05 的交互

- M05 恢复历史版本时会调用 `saveNote()`，因此恢复动作本身也会形成一条历史快照。
- M06 的撤销/重做栈只作用于 `mNoteEditor` 的文本，不直接操作数据库。
- 清单模式下 M06 的撤销/重做只改变编辑框文本，不会逐条操作清单条目；这是当前实现边界。

### 2.5 截图

- `doc/evidence/member-4/after/修改后点击撤销.png`
- `doc/evidence/member-4/after/修改后.png`

---

## 3. PR、提交与当前状态

- 仓库：`https://github.com/xiaomiNotebook/homework`
- 个人分支：`member-4`
- M05/M06 核心功能及全套文档 PR：`https://github.com/xiaomiNotebook/homework/pull/32` 
- 当前状态：核心功能代码（M05/M06）、测试用例、前后截图、详细设计已全部提交。

---

## 4. 关键取舍

1. **旧正文用 ContentResolver 查 `data.content`，不用 `note.snippet`。**  
   snippet 是摘要，无法还原完整正文。

2. **历史表直连 SQLite，但使用 `NotesDatabaseHelper` 单例。**  
   `note_history` 没有暴露给 ContentProvider，直连是必要的；单例避免多连接和泄漏，不能手动 `db.close()`。

3. **先保存新正文，再写历史。**  
   避免新正文保存失败时留下无效历史；旧正文在保存前已经读入内存。

4. **恢复后立即保存。**  
   用户点“恢复”即完成持久化，不必再次退出页面；恢复前的正文也会进入历史，支持再次恢复。

5. **M06 只做当前编辑会话内的撤销/重做。**  
   不持久化栈，不跨 Activity 恢复，符合 4 分任务边界。
