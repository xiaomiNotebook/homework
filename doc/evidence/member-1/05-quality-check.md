# M01 / M02 静态检查、问题修复与剩余风险

## 1. 检查结论

| 检查 | 最终结果 | 说明 |
|---|---|---|
| JVM 单元测试 | 通过 | 全量 39 个，失败/错误/跳过均为 0；本次新增 8 个 |
| Debug Java 编译与 APK 打包 | 通过 | `assembleDebug` 成功，APK 已在 API 24 模拟器安装 |
| `lintDebug` 任务 | 任务完成，但报告不洁净 | 9 Error、1 Fatal、219 Warning，共 229 条；不能写成“Lint 0 错误” |
| `git diff --check` | 通过 | 未发现空白错误；Git 仅提示部分文件未来可能 LF→CRLF |
| 最终安装与启动冒烟 | 通过 | 数据保留，置顶/优先级可读取，删除与恢复可执行 |
| 实际到期清理 | 通过 | 用 SQLite 构造到期和旧版数据后验证了物理删除、正文级联和时间补记 |
| 中文实际运行图片核对 | 完成 | 七张 JPG 已按功能重命名并逐张核对；入口、排序、期限与确认文案的可见证据见 [06-before-after.md](06-before-after.md) |

最终构建命令及逐用例结果见 [04-test-cases.md](04-test-cases.md)。

## 2. 构建环境处理

项目请求 Build Tools 34.0.0，本机已安装 35.0.0、36.1.0、37.0.0；最初还缺少 `ANDROID_HOME`/`ANDROID_SDK_ROOT`。本轮采用以下方式完成本地验证：

1. 两个 SDK 环境变量均指向 `C:\Users\Chuix\AppData\Local\Android\Sdk`。
2. 使用临时文件 `C:\Users\Chuix\AppData\Local\Temp\trae-member1-buildtools.gradle`，仅对本次 Gradle 调用指定已安装的 Build Tools 35.0.0。
3. 没有修改受版本控制的 `build.gradle`、`gradle.properties` 或本机 SDK 配置，也没有把临时脚本加入交付目录。

最终构建使用 JDK 21 编译 Java 8 源码，输出 3 个“source/target 8 已过时”警告；这是工具链兼容性警告，未导致编译失败。本任务不借此升级项目语言级别或 SDK 版本。

## 3. Lint 结果与归因边界

报告文件：

- [lint-results-debug.html](../../../src/maintained/build/reports/lint-results-debug.html)
- [lint-results-debug.xml](../../../src/maintained/build/reports/lint-results-debug.xml)
- [lint-results-debug.txt](../../../src/maintained/build/reports/lint-results-debug.txt)

### 3.1 当前高严重度问题

| 类别 | 数量 | 当前定位 |
|---|---:|---|
| `WrongConstant` | 1 Error | `NoteEditActivity.java:591` 原有的 `-View.VISIBLE` 瑕疵 |
| `AppLinkUrlError` | 1 Error | `AndroidManifest.xml:56` 的 intent-filter URL |
| `Orientation` | 1 Error | 原有布局方向声明问题 |
| `MissingTranslation` | 6 Error | `file_path`、`file_name_txt_format`、`format_folder_files_count`、`menu_undo`、`menu_redo`、`preferences_last_sync_time_format` 等原有键 |
| `ExpiredTargetSdkVersion` | 1 Fatal | 项目仍使用 `targetSdk 25`，不满足当前 Google Play 目标版本要求 |

这些高严重度位置不是本次新增的回收站或优先级实现。它们仍属于当前工作树报告，必须作为存量质量债务保留，不因构建成功而忽略。

项目的 Lint 配置允许报告存在问题时不中止构建，因此 `BUILD SUCCESSFUL` 只表示任务执行和 APK 构建完成，不表示静态检查为零问题。本轮没有保存基线 Lint 报告，故不对 219 条 Warning 做“全部为存量”的绝对归因；评审时可再做基线对比和分模块清理。

## 4. 本轮发现并修复的问题

1. **列表页编译依赖不完整**：补齐 `openTrash()`、`updateWidgets(...)` 调用实现，使回收站入口和小部件刷新闭环可编译、可执行。
2. **列表项缺少策略类导入**：补充 `NotePriority`、`TrashPolicy` 导入，消除编译错误。
3. **文件夹删除后的刷新缺口**：保留原文件夹删除语义，同时恢复关联小部件刷新和列表查询，避免本任务改动造成回归。
4. **非法恢复位置边界**：恢复原目录时明确把 `ID_TEMPARAY_FOLDER` 等非法系统位置回退到根目录，避免便签恢复后不可见。
5. **回收站英文状态被截断**：实测发现长月份日期挤压剩余天数，改用本地化数字短日期；模拟器截图完整显示删除日期和 `30 days remaining`，新增中文实际运行图完整显示“删除于 2026/12/5 · 剩余 30 天”。
6. **视图复用状态串用**：列表项每次绑定先重置优先级视图，再设置当前文字、颜色和可见性。
7. **操作结束后的页面状态**：删除、恢复、清空后结束多选、刷新小部件并重新查询，回收站/通话记录页不错误显示新建按钮。
8. **验收反馈：回收站内容不可查看、恢复/彻底删除不执行**：列表页补 `TRASH_FOLDER` 点击分支；详情页对已存在的回收站便签只读加载；ActionMode 统一走共享点击处理，并在列表刷新后结束模式、隐藏底部分栏。
9. **底部 ActionMode 残留**：API 24 上 `onDestroyActionMode()` 后系统分栏仍可能可见，因此列表数据刷新完成后主动 finish，并按系统资源 id 隐藏 `split_action_bar`。

## 5. 剩余风险与后续建议

| 风险 | 当前控制 | 后续建议 |
|---|---|---|
| v4→v5 实际升级未在设备上演化验证 | 新装建库和 `upgradeToV5()` 均已实现，v5 数据重启读取通过 | 准备真实 v4 数据库，升级后核对行数、正文、三列默认值 |
| 到期清理依赖列表页 `onStart()` | 启动异步任务完成后才查询，已验证真实到期清理 | 若需求改为“到期即刻消失”，另评估系统调度，而非假装当前有定时服务 |
| 文件夹不属于可恢复删除范围 | 明确限定 `TYPE_NOTE`，避免不完整的子项恢复 | 若扩展文件夹恢复，先设计完整父子元数据和事务策略 |
| 云同步语义未扩展 | 本地字段写入沿用 Provider，未宣称云端回收站 | 联调同步账号、冲突和服务端删除语义 |
| 小部件只验证应用内路径 | 操作后收集 ID 并发送既有刷新广播 | 在 API 24 与目标真机 Launcher 上做端到端验证 |
| Lint 存量债务较多 | 如实保留报告和分类，不用 `abortOnError=false` 掩盖结论 | 单独安排 Manifest、布局、翻译、targetSdk 和警告清理 |
| 设备覆盖有限 | API 24 模拟器覆盖主要流程 | 补 minSdk 21、较新 Android 版本及至少一台真机 |
| 截图基线不完整 | 已核对七张中文实际运行 after 图片并按功能重命名；不伪造 before 图，不用静态菜单截图替代操作结果 | 如需严格前后图片对，在同一设备和数据条件下补拍基线画面 |

## 6. 交付前版本控制检查

- 代码修改均位于 `src/maintained`；说明和截图位于 `doc/evidence/member-1`。
- `.idea/`、`other/` 是工作树中已有的未跟踪内容，本轮未修改、未纳入交付清单。
- 没有把 APK、构建缓存、本机 SDK 路径或临时 init 脚本作为源码改动提交。
- 本轮未创建提交、未推送、未创建 PR；真实 PR 状态见 [03-detail.md](03-detail.md)。
