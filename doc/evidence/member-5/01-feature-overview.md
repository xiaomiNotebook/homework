# M5 功能介绍：从 UTF-8 纯文本导入新便签

> 负责人：成员 5（Liuziyu0714）
> 立项依据：`doc/项目六人分工与进度计划.md` 4.2 候选任务表 M5
> 状态：**A2 立项评审稿（2026-12-02）**，待评审会冻结后转正式任务
> 基线：`src/maintained` develop HEAD（标注后代码）

## 1. 用户场景

用户在电脑或其他 App 里写了一段纯文本（例如一份备忘录、一段代码、一封邮件正文），想把它快速变成便签 App 里的一条新便签，而不是手动新建便签再逐字粘贴。

现状：App 只能**导出**便签到 SD 卡（菜单 `menu_export_text` → `BackupUtils.exportToText()`），**没有任何"从文件读入内容创建便签"的入口**。用户无法把外部文本文件搬进便签。

M5 就是补这个"读入"方向的能力：选一个本地 UTF-8 纯文本文件 → 读取其内容 → 在当前文件夹下创建一条新便签。

## 2. 范围（做什么）

- 在便签列表页右上角菜单（`R.menu.note_list`）新增一项 **「导入文本」**，紧跟现有「导出文本」之后。
- 点击后弹出系统文件选择器（`ACTION_OPEN_DOCUMENT` / `Intent.ACTION_GET_CONTENT`），只接受 `text/*` 或 `text/plain`。
- 用户选定文件后：
  - 后台线程读取文件内容（避免主线程 IO）。
  - 按 **UTF-8** 解码为字符串。
  - 复用现有 `WorkingNote.createEmptyNote(...)` + `setWorkingText(...)` + `saveNote()`，在当前 `mCurrentFolderId` 下创建一条新便签。
  - 读成功 → Toast 提示「导入成功」，列表刷新。
- 导入后的便签是**普通文本便签**，与手动新建的便签完全同构（同一个 `text_note` data 行，同样支持后续编辑、提醒、同步）。

## 3. 非目标（明确不做）

- **不做**图片、富文本、Markdown 渲染——只认纯文本。
- **不做**批量导入 / 压缩包（zip/tar）多文件导入。
- **不做**GBK/GB18030 等其他编码的自动探测——只承诺 UTF-8（含 UTF-8 with BOM 去 BOM 处理）；非 UTF-8 文件走"读取失败/无法解码"的异常分支，给明确提示，不猜编码。
- **不做**把文件内容作为附件（attachment）存——内容直接进便签正文（`DataColumns.CONTENT`）。
- **不改动**现有导出（`BackupUtils`）、同步（gtask）、提醒、桌面控件的任何逻辑。
- **不新增读写 SD 卡根目录的权限依赖**——优先走 Storage Access Framework（SAF），由系统文件选择器授权，避免声明 `READ_EXTERNAL_STORAGE`。

## 4. 为什么可行（最小技术验证结论）

已在源码中确认以下关键 API / 路径真实存在且可复用：

| 验证点 | 源码证据 | 结论 |
|---|---|---|
| 创建一条空白便签并写入文本 | `NotesListActivity.setAppInfoFromRawRes()`（第 193–197 行）已有现成流程：`WorkingNote.createEmptyNote(this, folderId, INVALID_APPWIDGET_ID, TYPE_WIDGET_INVALIDE, RED)` → `setWorkingText(sb)` → `saveNote()` | ✅ 复用，无需新造写入逻辑 |
| 便签数据模型 | `WorkingNote.setWorkingText(String)` 写 `DataColumns.CONTENT`；`saveNote()` 在内容非空时真正落库 | ✅ 空内容会被 `isWorthSaving()` 拦截，天然防"空便签" |
| 当前文件夹上下文 | `NotesListActivity.mCurrentFolderId` 已持有，导入便签挂到该文件夹 | ✅ 与新建便签行为一致 |
| 菜单入口 | `R.menu.note_list.xml` 已有 `menu_export_text`，可平行新增 `menu_import_text` | ✅ 低风险挂点 |
| 后台 IO 模式 | `exportNoteToText()` 用 `AsyncTask` 后台跑 IO，主线程弹结果对话框 | ✅ 导入照此模式 |
| 无同等功能 | 全库 grep：无 `ACTION_OPEN_DOCUMENT` / `ACTION_GET_CONTENT` / "import" 相关代码；manifest 无文件选择 intent-filter | ✅ 是新增能力，非重复开发 |

## 5. 风险与边界

| 风险 | 影响 | 应对 |
|---|---|---|
| 选到非 UTF-8 文件（如 GBK 中文 Windows 记事本） | 解码乱码或 `UnmappableCharacterException` | 捕获异常，Toast 提示"文件不是有效的 UTF-8 文本"；不去猜编码 |
| 选到空文件 | 创建出空便签 | `isWorthSaving()` 已拦截空内容；额外在读入后判空，Toast"文件为空，未创建便签" |
| 选到超大文件（几十 MB） | 主线程卡、OOM | 后台线程 + 限制读取上限（如 512KB），超出提示"文件过大" |
| SAF 权限在 Activity 重建后失效 | 旋转屏幕后 `onActivityResult` 拿不到 URI | URI 只在一次导入会话内使用，不持久化；不跨进程缓存 |
| 与 M1/M4 改同一列表入口 | 列表菜单冲突 | M5 只**新增一个菜单项**，不改 `createNewNote()` 与排序逻辑，冲突可控 |

## 6. 验收标准（最低可验收结果，对齐计划 4.2 M5）

1. 选一个正常 UTF-8 文本文件 → 列表出现一条内容完全一致的新便签。
2. 选空文件 → 不创建便签，给出明确提示。
3. 选非 UTF-8 编码文件 → 不创建便签，提示"无法按 UTF-8 读取"。
4. 取消文件选择 → 无任何数据改动。
5. 核心"读取→解码→建便签"逻辑有可重复运行的单元测试（至少覆盖正常、空、非 UTF-8 三类）。
