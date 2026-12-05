# M01 / M02 功能实现说明与 PR 记录

## 1. 实现基线与交付状态

| 项 | 当前记录 |
|---|---|
| 仓库 | <https://github.com/xiaomiNotebook/homework> |
| 工作分支 | `member-1` |
| 开始基线 | `4c0ccc2`（`Merge pull request #30 from xiaomiNotebook/member-2`） |
| 目标集成分支 | `develop` |

## 2. Java 实现明细

### 2.1 数据契约与升级

- [Notes.java](../../../src/maintained/src/net/micode/notes/data/Notes.java)
  - 在 `NoteColumns` 中新增 `PINNED`、`PRIORITY`、`DELETED_DATE` 列名契约。
  - 目的：让 Provider 查询、数据库建表、编辑模型和列表投影使用同一组字段名。
- [NotesDatabaseHelper.java](../../../src/maintained/src/net/micode/notes/data/NotesDatabaseHelper.java)
  - 数据库版本升级为 5。
  - 新建 `note` 表时加入三列及默认值。
  - 新增 `upgradeToV5()`，为已有 v4 数据库补充三列。
  - 目的：同时支持新安装与已有数据升级，保证重启后状态可读取。

### 2.2 回收站数据操作

- [DataUtils.java](../../../src/maintained/src/net/micode/notes/tool/DataUtils.java)
  - `moveToTrash()`：筛选普通便签，保存原父目录和删除时间，批量软删除。
  - `restoreFromTrash()`：校验当前回收站状态，恢复原目录；原目录不可用、为回收站或临时文件夹等非法系统位置时回根目录。
  - `permanentDelete()`：提供彻底删除语义并复用既有物理批删。
  - `emptyTrash()`：按回收站和便签类型条件物理删除全部已删便签。
  - `getTrashRetentionDays()`：从默认共享首选项读取保留期限。
  - `deleteExpiredNotes()`：补记旧数据时间并按截止时间物理清理到期便签。
  - `noteExistsInDatabase()`：按 id 和类型判断便签行是否仍存在，允许回收站中的普通便签被只读打开。
  - 目的：把界面操作与 Provider/SQL 细节分离，让编辑页和列表页复用相同删除语义。
- [TrashPolicy.java](../../../src/maintained/src/net/micode/notes/tool/TrashPolicy.java)
  - 新增纯 Java 保留期限策略，集中处理默认天数、非法输入、精确到期边界和剩余天数向上取整。
  - 目的：避免时间规则散落在 SQL、设置和视图代码中，并支持 JVM 单测。

### 2.3 置顶与优先级模型

- [NotePriority.java](../../../src/maintained/src/net/micode/notes/tool/NotePriority.java)
  - 新增低/中/高稳定存储值和 `normalize()`。
  - 目的：防止未知数据库值导致未知显示分支。
- [WorkingNote.java](../../../src/maintained/src/net/micode/notes/model/WorkingNote.java)
  - 新增编辑态 `mPinned`、`mPriority`，并加入 `NOTE_PROJECTION`。
  - 新建便签默认未置顶、中优先级；加载已有便签时读取并归一化。
  - `setPinned()`、`setPriority()` 通过既有 `Note` 变更集持久化。
  - 目的：复用原自动保存机制，不增加独立的数据库写入通道。

### 2.4 编辑页入口

- [NoteEditActivity.java](../../../src/maintained/src/net/micode/notes/ui/NoteEditActivity.java)
  - `deleteCurrentNote()` 改为调用 `moveToTrash()`，删除后仍标记编辑模型已删除，避免退出时重新保存。
  - `initActivityState()` 对回收站中仍存在的普通便签走只读加载，不再被“普通可见便签”判断拦截。
  - `applyTrashReadOnlyState()` 禁用正文、清单条目和背景按钮，并在 `onPause()`/`onBackPressed()`/`saveNote()` 中跳过保存。
  - 回收站详情菜单新增“恢复”和“彻底删除”，分别调用 `DataUtils.restoreFromTrash()` 和 `DataUtils.permanentDelete()`。
  - `onPrepareOptionsMenu()` 动态显示“置顶”或“取消置顶”。
  - `onOptionsItemSelected()` 处理置顶切换、优先级菜单和回收站恢复/彻底删除。
  - `showPrioritySelector()` 提供高/中/低单选对话框。
  - 目的：在既有编辑工作流内提供 M01 单条删除、回收站只读查看和 M02 设置入口。

### 2.5 列表流程、查询与刷新

- [NotesListActivity.java](../../../src/maintained/src/net/micode/notes/ui/NotesListActivity.java)
  - 新增回收站查询条件和 `openTrash()` 页面切换。
  - 列表点击项在回收站状态下也会打开普通便签详情页，支持查看已删除内容。
  - 列表多选删除在普通页面走软删除，在回收站走经确认的物理删除。
  - 新增 `batchRestore()`、`showEmptyTrashConfirm()` 及回收站菜单处理。
  - `onActionItemClicked()` 与 `OnMenuItemClickListener` 复用同一处理函数，修复部分设备上 ActionMode 菜单项不触发恢复/彻底删除的问题。
  - 列表刷新完成后再关闭 ActionMode，并显式隐藏底部分栏，修复删除/恢复/彻底删除后底部操作栏残留。
  - `onStart()` 后台清理到期数据，完成后查询列表。
  - 查询排序改为 `TYPE DESC, PINNED DESC, PRIORITY DESC, MODIFIED_DATE DESC`。
  - 删除、恢复、清空和过期处理后刷新相关小部件并重新查询。
  - 修复操作模式销毁后回收站/通话记录页新建按钮被错误显示的问题，并对操作模式结束做空值保护。
  - 文件夹删除保留原有同步/非同步分支，不纳入不完整的文件夹恢复设计。
- [NoteItemData.java](../../../src/maintained/src/net/micode/notes/ui/NoteItemData.java)
  - 查询投影与游标读取新增置顶、优先级和删除时间，并提供访问方法。
  - 目的：把三个持久化字段传递给列表渲染。
- [NotesListItem.java](../../../src/maintained/src/net/micode/notes/ui/NotesListItem.java)
  - 绑定优先级文字与颜色，置顶时组合显示“置顶 · 优先级”。
  - 回收站项显示本地化数字短日期和剩余天数，避免英文长日期截断期限信息。
  - 每次绑定重置优先级视图，避免复用串色或串文字。

## 3. Android 资源实现明细

| 文件 | 修改内容与目的 |
|---|---|
| [note_item.xml](../../../src/maintained/res/layout/note_item.xml) | 在标题前增加优先级/置顶文本容器，用于状态可视化 |
| [note_edit.xml](../../../src/maintained/res/menu/note_edit.xml) | 增加置顶与优先级菜单入口 |
| [note_edit_trash.xml](../../../src/maintained/res/menu/note_edit_trash.xml) | 新增回收站详情页菜单，提供恢复和彻底删除操作 |
| [note_list.xml](../../../src/maintained/res/menu/note_list.xml) | 增加回收站入口 |
| [note_list_options.xml](../../../src/maintained/res/menu/note_list_options.xml) | 增加恢复和清空回收站操作，复用删除与移动项 |
| [trash_folder.xml](../../../src/maintained/res/menu/trash_folder.xml) | 新增回收站页面菜单，提供清空和搜索 |
| [preferences.xml](../../../src/maintained/res/xml/preferences.xml) | 新增回收站保留期限 `ListPreference`，默认 30 天 |
| [arrays.xml](../../../src/maintained/res/values/arrays.xml) | 定义 7/30/60/90 天显示项和对应存储值 |
| [arrays.xml](../../../src/maintained/res/values-zh-rCN/arrays.xml) | 提供简体中文保留期限显示项 |
| [colors.xml](../../../src/maintained/res/values/colors.xml) | 定义高/中/低优先级文字颜色 |
| [strings.xml](../../../src/maintained/res/values/strings.xml) | 增加回收站、危险操作、置顶优先级和设置项英文/默认文案 |
| [strings.xml](../../../src/maintained/res/values-zh-rCN/strings.xml) | 增加对应简体中文文案 |

## 4. 自动化测试实现

- [TrashPolicyTest.java](../../../src/maintained/src/test/java/net/micode/notes/tool/TrashPolicyTest.java)
  - 覆盖合法档位、非法偏好、刚删除、向上取整、精确到期、过期后归零、旧数据完整保留期和自定义期限。
- [NotePriorityTest.java](../../../src/maintained/src/test/java/net/micode/notes/tool/NotePriorityTest.java)
  - 覆盖三级存储值及未知值回退中优先级。

测试使用项目已有 JUnit 4.13.2 配置，没有为本任务增加第三方依赖。实际执行命令、通过数量和未执行项目见 [04-test-cases.md](04-test-cases.md)。

## 5. 关键取舍

1. **普通便签与文件夹分开处理**：只承诺普通便签可恢复，避免把不完整的多级文件夹恢复行为包装为已完成。
2. **复用回收站系统目录**：不新增第二套删除表，保持 Provider、计数触发器和正文级联关系简单。
3. **启动时清理而非常驻服务**：满足过期处理要求，同时避免新增后台生命周期和权限复杂度。
4. **原目录不可用时回根目录**：恢复结果必须可见，优先保证用户能找回内容。
5. **优先级与排序共同实现**：只保存字段不够，还需要查询排序和列表视觉反馈才能让用户感知状态。
6. **纯 Java 策略类**：时间边界和优先级归一化可在 JVM 上重复验证，不依赖 Android 模拟框架。
