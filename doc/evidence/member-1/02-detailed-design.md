# M01 / M02 详细设计

## 1. 现有架构与设计约束

应用以 `NotesProvider` 暴露 `content://micode_notes/note` 和 `content://micode_notes/data`。`note` 表同时保存便签与文件夹，`data` 表保存正文等数据。数据库触发器负责文件夹便签数、摘要和物理删除时的 `data` 级联清理。

因此，本设计把“删除到回收站”实现为 `note.parent_id` 的位置变化，而不是立即删除 `note` 行。只有彻底删除、清空和到期清理才物理删除行，并由既有触发器删除对应正文。

回收站沿用系统文件夹 `Notes.ID_TRASH_FOLER = -3`。本次只让 `TYPE_NOTE` 便签进入可恢复流程；文件夹不进入该闭环，避免原触发器只移动直接子级、却没有保存完整恢复元数据而造成“看似恢复成功、实际子项丢失”的问题。

## 2. 数据设计

### 2.1 新增字段

字段契约位于 [Notes.java](../../../src/maintained/src/net/micode/notes/data/Notes.java)，建表和升级位于 [NotesDatabaseHelper.java](../../../src/maintained/src/net/micode/notes/data/NotesDatabaseHelper.java)。

| 字段 | 类型与默认值 | 含义 |
|---|---|---|
| `pinned` | `INTEGER NOT NULL DEFAULT 0` | 0 未置顶，1 已置顶 |
| `priority` | `INTEGER NOT NULL DEFAULT 1` | 0 低、1 中、2 高 |
| `deleted_date` | `INTEGER NOT NULL DEFAULT 0` | 删除时刻的毫秒时间戳；0 表示未删除或旧版回收站数据 |

新安装直接创建包含三列的版本 5 数据库；版本 4 数据库通过 `upgradeToV5()` 依次添加三列，既有数据获得默认值。

### 2.2 删除与恢复元数据

- `parent_id = -3`：便签当前位于回收站。
- `origin_parent_id`：软删除前记录原父文件夹。
- `deleted_date`：计算到期时间和展示删除日期。
- `local_modified = 1`：沿用本地变更标记。
- 恢复时清除 `deleted_date`，但根据 `origin_parent_id` 决定恢复位置。
- 软删除和恢复均不更新正文、背景色、提醒、小部件、置顶或优先级字段。

### 2.3 时间与优先级规则

[TrashPolicy.java](../../../src/maintained/src/net/micode/notes/tool/TrashPolicy.java) 是纯 Java 策略类：

- 到期时刻：`deletedDate + normalizeRetentionDays(retentionDays) * DAY_IN_MILLIS`。
- `deleted_date <= cutoff` 的回收站便签被物理清理。
- 剩余天数采用向上取整；刚删除显示完整期限，到期及到期后显示 0。
- `deleted_date = 0` 不直接视为过期，由数据层先补记当前时间。
- 非正数、空字符串和不可解析的保留天数回退到 30。

[NotePriority.java](../../../src/maintained/src/net/micode/notes/tool/NotePriority.java) 集中定义三级存储值；低和高原样保留，其他值统一归一化为中优先级。

## 3. M01 核心流程

### 3.1 删除便签

1. 列表页 `batchDelete()` 或编辑页 `deleteCurrentNote()` 收集便签 ID。
2. 调用 [DataUtils.java](../../../src/maintained/src/net/micode/notes/tool/DataUtils.java) 的 `moveToTrash()`。
3. 数据层逐条查询 `parent_id` 和 `type`，跳过无效 ID、不存在的行、非普通便签及已经在回收站的便签。
4. 使用 `applyBatch()` 写入回收站位置、原父文件夹、删除时间和本地修改标记。
5. 既有数据库触发器更新原文件夹与回收站的便签计数；没有物理删除，因此正文仍保留。
6. 列表操作结束后刷新关联小部件、退出多选模式并重新查询当前列表。

普通删除不再根据是否配置同步账号切换为物理删除，确保两个模式下行为一致。

### 3.2 打开回收站与展示

1. 根列表菜单的“回收站”调用 `openTrash()`。
2. 当前文件夹设为 `-3`，页面状态设为 `TRASH_FOLDER`，隐藏新建按钮并显示回收站标题。
3. 查询使用 `TRASH_SELECTION`，只取 `parent_id = -3 AND type = TYPE_NOTE` 的行。
4. 点击回收站中的普通便签时，列表页进入详情页；详情页用 `noteExistsInDatabase()` 判断已删除行仍存在，并以只读模式加载。
5. 只读模式禁用正文、清单条目和背景按钮，跳过自动保存；详情菜单提供恢复和彻底删除，避免用户误修改回收站内容。
6. [NotesListItem.java](../../../src/maintained/src/net/micode/notes/ui/NotesListItem.java) 对有效删除时间显示“删除于本地化数字短日期 · 剩余 N 天”，避免英文长月份日期挤占剩余期限；其他状态仍显示相对修改时间。

### 3.3 单条与批量恢复

1. 在回收站长按一条便签进入多选；选择一条或多条后点击“恢复”。
2. `batchRestore()` 在后台调用 `restoreFromTrash()`。
3. 数据层只处理当前确在回收站的 `TYPE_NOTE` 行。
4. 原父文件夹为根目录、通话记录目录或仍可见的用户文件夹时，返回原位置。
5. 原父文件夹为回收站、非法系统位置、已不存在或自身仍在回收站时，返回根目录。
6. 更新 `parent_id`、`deleted_date = 0` 和 `local_modified = 1`，然后刷新小部件和列表。

### 3.4 彻底删除与清空

- **彻底删除**：回收站多选菜单的删除标题切换为“彻底删除”；确认后调用 `permanentDelete()`，最终由 `batchDeleteNotes()` 物理删除所选行。
- **清空回收站**：回收站选项菜单或多选菜单均可进入；确认后调用 `emptyTrash()`，只删除 `parent_id = -3` 且 `type = TYPE_NOTE` 的行。
- 两类操作都先收集关联小部件，物理删除后发送刷新广播并重新查询。
- `note` 行删除后，既有 `delete_data_on_delete` 触发器删除对应 `data` 正文，避免孤儿数据。

### 3.5 到期清理

1. `NotesListActivity.onStart()` 创建后台任务，不阻塞主线程数据库操作。
2. 先收集回收站关联的小部件。
3. `deleteExpiredNotes()` 把旧版回收站中 `deleted_date = 0` 的普通便签补记为当前时间。
4. 按当前保留期限计算 `cutoff = now - retentionDays * DAY_IN_MILLIS`。
5. 只物理删除回收站内 `deleted_date > 0 AND deleted_date <= cutoff` 的普通便签。
6. 后台任务完成后刷新小部件，再执行列表查询，避免已到期项短暂出现。

改变保留期限不会重写各便签的删除时间；下次启动列表时按新期限重新计算边界。


## 4. M02 核心流程

### 4.1 设置与持久化

1. 普通便签编辑页菜单提供“置顶/取消置顶”和“设置优先级”。
2. 置顶菜单标题在 `onPrepareOptionsMenu()` 中根据 `WorkingNote.isPinned()` 动态切换。
3. 优先级通过单选对话框设置高、中、低，选项映射到 `WorkingNote.PRIORITY_HIGH/MEDIUM/LOW`。
4. `setPinned()` 和 `setPriority()` 把变化写入内部 `Note` 变更集。
5. 沿用编辑页 `onPause()`/返回流程的 `saveNote()`，通过 Provider 写入 `note` 表。
6. 下次加载时，`WorkingNote.NOTE_PROJECTION` 读取两列并恢复内存状态。

### 4.2 查询排序与显示

列表查询排序键为：

`TYPE DESC, PINNED DESC, PRIORITY DESC, MODIFIED_DATE DESC`

其中 `TYPE DESC` 保留系统入口/文件夹在便签之前的原有结构；后三项依次实现置顶优先、优先级降序和同级修改时间倒序。

[NoteItemData.java](../../../src/maintained/src/net/micode/notes/ui/NoteItemData.java) 的查询投影新增三列，并向列表项提供 `isPinned()`、`getPriority()` 和 `getDeletedDate()`。列表项每次绑定先隐藏优先级视图，再按当前数据设置文字、颜色和可见性，避免 `ListView` 复用时串用上一项状态。

## 5. 类关系与职责

| 类 | 职责 | 主要协作者 |
|---|---|---|
| `NotesListActivity` | 页面状态、菜单、确认框、后台任务、查询和刷新 | `DataUtils`、`NotesListAdapter` |
| `NoteEditActivity` | 单条删除、置顶与优先级入口 | `WorkingNote`、`DataUtils` |
| `DataUtils` | 软删除、恢复、物理删除、清空、到期清理和偏好读取 | `ContentResolver`、`TrashPolicy` |
| `WorkingNote` | 编辑态读取、变更缓冲和保存 | `Note`、`NotePriority` |
| `NoteItemData` | 将数据库游标映射为列表项状态 | `Cursor` |
| `NotesListItem` | 删除日期、剩余期限、置顶和优先级渲染 | `TrashPolicy`、`NotePriority` |
| `NotesDatabaseHelper` | 新装建表与 v4→v5 升级 | `SQLiteDatabase` |
| `TrashPolicy` | 保留期限解析、到期和剩余天数计算 | 无 Android 依赖 |
| `NotePriority` | 三级优先级值与非法值归一化 | 无 Android 依赖 |

## 6. 异常与边界处理

| 场景 | 处理 |
|---|---|
| ID 集合为 null 或空 | 视为无需操作，正常返回 |
| ID 非正数、记录不存在、非便签、已在回收站 | 软删除时跳过，不构造错误更新 |
| 待恢复记录不是回收站普通便签 | 跳过 |
| 原文件夹已删除或仍在回收站 | 恢复到根目录，避免不可见孤儿便签 |
| 旧回收站数据没有删除时间 | 补记本次启动时间并给完整保留期 |
| 保留期限缺失或非法 | 使用默认 30 天 |
| 已到精确到期边界 | 到期清理包含等号；剩余天数为 0 |
| 优先级字段含未知值 | 读取和显示时归一化为中优先级 |
| 列表视图复用 | 每次绑定显式重置优先级视图 |
| 小部件集合为空或类型无效 | 不发送无效更新广播 |
| 批量 Provider 操作抛出远程/应用异常 | 记录错误并返回 false，由调用方记录操作失败 |
| 物理删除正文 | 依赖既有 SQLite 触发器级联，不另写重复删除逻辑 |

## 7. 影响范围

代码改动只位于 `src/maintained`：数据契约与升级、数据工具、编辑模型、编辑页、列表页、列表项及相关菜单/布局/字符串/颜色/数组/偏好资源。没有修改 `NotesProvider` 的公共 URI 和既有同步协议，也没有修改 `src/original`。
