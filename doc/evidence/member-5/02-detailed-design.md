# M5 详细设计：从 UTF-8 纯文本导入新便签

> 对应 `01-feature-overview.md` 的设计落地。所有类名、方法名、资源 id 均来自当前 `src/maintained` 源码，未编造。
> 状态：A2 立项评审稿。

## 1. 实际受影响的包 / 类 / 方法

| 文件（相对 `src/maintained/src/net/micode/notes/`） | 改动类型 | 说明 |
|---|---|---|
| `ui/NotesListActivity.java` | 修改 | 新增菜单项处理、文件选择器调用、`onActivityResult` 分支、后台导入 AsyncTask |
| `res/menu/note_list.xml` | 修改 | 在 `menu_export_text` 后新增 `menu_import_text` |
| `res/values/strings.xml` | 修改 | 新增导入相关文案 |
| `tool/NoteTextImporter.java`（新增） | 新增 | 纯 Java 工具类：把 `InputStream` 解码为 UTF-8 字符串、判空、判过大、去 BOM。**不依赖 Android UI**，便于单测 |

> 不改动：`WorkingNote`、`Notes`(数据契约)、`NotesProvider`、`BackupUtils`、gtask 全包、所有 widget。

## 2. 流程

```
用户在列表页点右上角菜单「导入文本」
        │
        ▼
NotesListActivity.onOptionsItemSelected() 命中 R.id.menu_import_text
        │
        ▼
startImportText()  ── 创建 Intent(ACTION_OPEN_DOCUMENT, type="text/*")
        │             ── startActivityForResult(intent, REQUEST_CODE_IMPORT_TEXT)
        ▼
系统文件选择器（用户选文件 / 取消）
        │
        ▼
onActivityResult(REQUEST_CODE_IMPORT_TEXT, resultCode, data)
        │  resultCode != RESULT_OK（用户取消）→ 直接返回，无副作用
        │  resultCode == RESULT_OK
        ▼
从 data.getData() 取 Uri，交给 ImportTextTask（AsyncTask）
        │
        ▼ doInBackground:
   1) contentResolver.openInputStream(uri)  ── 取不到 → 返回 READ_ERROR
   2) NoteTextImporter.readUtf8(inputStream)
        - 去 UTF-8 BOM
        - 按 UTF_8 解码；抛 UnmappableCharacterException / MalformedInputException → 返回 ENCODING_ERROR
        - 空内容 → 返回 EMPTY
        - 超过 512KB → 返回 TOO_LARGE
        - 正常 → 返回 CONTENT_OK + 文本
   3) 若 CONTENT_OK：
        WorkingNote note = WorkingNote.createEmptyNote(this, mCurrentFolderId,
                INVALID_APPWIDGET_ID, TYPE_WIDGET_INVALIDE, ResourceParser.RED);
        note.setWorkingText(text);
        note.saveNote();   // 内容非空才真正落库
        成功 → 返回 IMPORT_OK；失败 → 返回 SAVE_ERROR
        ▼ onPostExecute(result):
   按 result 弹 Toast / 对话框：
     IMPORT_OK      → "导入成功"，并 mNotesListAdapter 刷新（复用 onActivityResult 里的 changeCursor(null) 触发重查）
     EMPTY         → "文件为空，未创建便签"
     ENCODING_ERROR→ "无法按 UTF-8 读取该文件"
     TOO_LARGE     → "文件过大（>512KB），未导入"
     READ_ERROR / SAVE_ERROR → "导入失败，请重试"
```

## 3. 关键设计取舍

- **读取与解码放在纯 Java 工具类 `NoteTextImporter`**，不碰 `Context` / `ContentResolver`。这样单元测试可以直接喂 `ByteArrayInputStream`，不需要 Robolectric 或真机，满足"至少 1 组可重复运行的自动化单测"。
- **写库仍走 `WorkingNote`**，不直接 `ContentResolver.insert`。原因：`WorkingNote.saveNote()` 内部已经处理了"分配新 note id、写 note 表 + data 表、维护 snippet"的完整契约；绕过它会破坏与 gtask 同步、桌面控件的一致性。
- **UTF-8 解码不自动 fallback 到 GBK**。计划明确"只做纯文本、不做编码猜测"；猜错反而把乱码写进数据库更糟。非 UTF-8 走异常分支给提示，是诚实且可测试的行为。
- **UI 入口挂在列表页菜单**，不挂在编辑页。因为"导入"是"从无到有创建一条新便签"，语义上等价于"新建"，放在列表页与"新建便签/导出文本"并列最自然。

## 4. 异常 / 边界处理（对齐验收标准）

| 输入 | 行为 | 返回码 |
|---|---|---|
| 正常 UTF-8 文本 | 创建便签，内容一致 | IMPORT_OK |
| 空文件 / 全空白 | 不创建，提示 | EMPTY |
| 非 UTF-8（GBK / UTF-16 / 二进制） | 不创建，提示 | ENCODING_ERROR |
| 超过 512KB | 不创建，提示 | TOO_LARGE |
| 用户在选择器点取消 | 无任何动作 | （不进任务） |
| 文件读取出错（权限被收回 / 文件不存在） | 提示重试 | READ_ERROR |
| 保存到数据库失败 | 提示重试 | SAVE_ERROR |

## 5. 单元测试方案（`NoteTextImporterTest`）

纯 JUnit4，不依赖 Android 框架。针对 `NoteTextImporter.readUtf8(InputStream)`：

1. `readsNormalUtf8Text()` —— 一段含中文、emoji、换行的 UTF-8 字节 → 解码结果与原文相等。
2. `stripsUtf8Bom()` —— 带 `EF BB BF` 头的内容 → 结果不含 BOM。
3. `returnsEmptyForBlankContent()` —— 空流 / 全空白 → 返回 EMPTY。
4. `returnsEncodingErrorForNonUtf8()` —— 一段 GBK 编码字节 → 返回 ENCODING_ERROR（不抛到外层）。
5. `returnsTooLargeWhenOverLimit()` —— 构造 >512KB 的流 → 返回 TOO_LARGE。

## 6. 与他人维护任务的冲突分析

| 他人任务 | 是否共享文件 | 冲突评估 |
|---|---|---|
| M1 便签复制（成员1） | 可能动列表入口 | M5 只新增菜单项，不改 `createNewNote()`；合并顺序由组长在 12-10 冲突预处理时定 |
| M2 系统分享（成员2） | 编辑页 `NoteEditActivity` | M5 不碰编辑页，无冲突 |
| M3 字数统计（成员3） | 编辑页 | 无冲突 |
| M4 列表排序（成员4） | `note_list` 菜单 / 查询排序 | M5 只读 `mCurrentFolderId`，不改排序键；菜单项 id 不同，合并时无逻辑冲突 |
| M6 阅读字号偏好（成员6） | 编辑控件 | 无冲突 |

**结论：M5 与其他任务无不可控的核心文件冲突。**

## 7. 10 分工作量自评（对齐计划 3.1 维护 10 分制）

| 组成 | 分值 | M5 对应 |
|---|---:|---|
| 可行性与详细设计 | 1 | 本文档已完成范围、流程、异常、冲突分析 |
| 代码实现 | 4 | 1 个新工具类 + 1 个菜单分支 + AsyncTask，约 150–200 行 |
| 自动化单元测试 | 1 | `NoteTextImporterTest` 5 个用例 |
| 手工与回归测试 | 1 | 正常 / 空 / 非 UTF-8 / 取消 / 原导出回归 |
| 触及范围质量处理 | 1 | 只在新增代码内处理异常，不改旧逻辑 |
| 文档与前后证据 | 1 | 01–06 证据包 + 前后截图 |
| PR 评审与集成 | 1 | PR `member-5 → develop`，成员1/4 评审 |
