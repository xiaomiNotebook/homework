# M01 / M02 测试用例与结果

## 1. 自动化测试

### 1.1 执行命令

在 `src/maintained` 下执行：

```powershell
$env:ANDROID_HOME='C:\Users\Chuix\AppData\Local\Android\Sdk'
$env:ANDROID_SDK_ROOT=$env:ANDROID_HOME
.\gradlew.bat -I 'C:\Users\Chuix\AppData\Local\Temp\trae-member1-buildtools.gradle' testDebugUnitTest assembleDebug lintDebug
```

最终结果：`BUILD SUCCESSFUL`，单元测试无失败、无错误、无跳过。Build Tools 临时配置的原因见 [05-quality-check.md](05-quality-check.md)。

### 1.2 全量 JVM 测试结果

| 测试类 | 用例数 | 失败 | 错误 | 跳过 |
|---|---:|---:|---:|---:|
| `AiClientTest` | 6 | 0 | 0 | 0 |
| `AiSummaryControllerTest` | 4 | 0 | 0 | 0 |
| `JsonTest` | 5 | 0 | 0 | 0 |
| `NoteStatsCalculatorTest` | 7 | 0 | 0 | 0 |
| `ReadingPrefsTest` | 5 | 0 | 0 | 0 |
| `SummaryParserTest` | 4 | 0 | 0 | 0 |
| **`TrashPolicyTest`（本次新增）** | **6** | **0** | **0** | **0** |
| **`NotePriorityTest`（本次新增）** | **2** | **0** | **0** | **0** |
| **合计** | **39** | **0** | **0** | **0** |

本次新增 8 个用例覆盖：

1. 7/30/60/90 天合法档位及默认值。
2. 空字符串、不可解析值、非正数等非法偏好回退。
3. 刚删除时显示完整期限，剩余天数向上取整。
4. 精确到期边界包含等号，过期后剩余天数归零。
5. 旧版 `deleted_date=0` 数据补记后获得完整保留期。
6. 自定义保留期限参与到期判断。
7. 高/中/低存储值保持稳定。
8. 未知优先级回退中优先级。

结果文件：

- [TrashPolicyTest XML](../../../src/maintained/build/test-results/testDebugUnitTest/TEST-net.micode.notes.tool.TrashPolicyTest.xml)
- [NotePriorityTest XML](../../../src/maintained/build/test-results/testDebugUnitTest/TEST-net.micode.notes.tool.NotePriorityTest.xml)

## 2. 设备测试条件

| 项 | 条件 |
|---|---|
| AVD | `Medium_Phone_2`，设备名 `emulator-5554` |
| 系统 | Android 7.0，API 24 |
| 屏幕 | 1080 × 2400 截图；竖屏 |
| 应用语言 | 新增菜单以英文显示；原应用部分按钮保留中文文案 |
| 初始数据 | 清除应用数据后安装，保留系统介绍便签 |
| 操作方式 | ADB 点击/输入、`uiautomator dump` 状态核对、`screencap` 原图 |
| 数据库边界 | 停止应用后通过 `run-as net.micode.notes sqlite3 databases/note.db` 构造测试时间，再启动应用触发清理 |

主要测试数据：

| 名称 | 属性与用途 |
|---|---|
| Alpha | 置顶、高优先级；用于排序、删除、恢复、取消置顶和重启验证 |
| Charlie | 高优先级、未置顶；用于同级排序、批量操作和彻底删除 |
| Welcome | 系统介绍便签，中优先级；用于默认优先级与 7 天设置验证 |
| Bravo | 低优先级；用于排序、批量操作和清空验证 |
| Delta / Echo | 分别构造为已到期待删除数据和 `deleted_date=0` 旧版数据 |

## 3. 手工与设备用例结果

| 编号 | 操作与检查点 | 实际结果 | 结论 |
|---|---|---|---|
| M01-01 | 编辑页删除 Alpha，确认普通删除提示 | Alpha 从根列表消失并进入回收站，没有立即物理丢失 | 通过 |
| M01-02 | 根列表选择 Charlie、Bravo 两条并删除 | 确认框显示“selected 2 notes”，两条均进入回收站 | 通过 |
| M01-03 | 打开回收站检查日期和期限 | 默认显示删除日期与 30 天剩余；最终构建完整显示 `Deleted on 12/4/2026 · 30 days remaining` | 通过 |
| M01-04 | 单选 Alpha 恢复，重启后打开正文 | 正文与删除前一致，仍显示 `Pinned · High`，删除期限标记消失 | 通过 |
| M01-05 | 在回收站同时选择 Charlie、Bravo 并恢复 | 回收站清空，两条均回到根列表并保持原优先级 | 通过 |
| M01-06 | 对 Charlie 执行彻底删除，先取消再重新确认 | 取消后高/低两条记录仍在；确认后 Charlie 消失，Bravo 保留；出现不可撤销提示 | 通过 |
| M01-07 | 从回收站菜单执行清空并重启 | 出现不可撤销确认；确认后和重启后回收站均为空，根列表其他便签保留 | 通过 |
| M01-08 | 设置保留期限为 7 天，再删除 Welcome | 设置摘要变为 7 天，回收站显示 `7 days remaining`；随后恢复 Welcome 并重置为 30 天 | 通过 |
| M01-09 | 构造 Delta 到期、Echo 旧版时间，启动列表页 | Delta 的 `note` 行和正文被清除；Echo 保留并补记当前毫秒时间 | 通过 |
| M02-01 | 新建便签并设置高/中/低优先级和置顶 | 编辑器菜单可用；列表显示 High、Medium、Low 和 Pinned 组合标签 | 通过 |
| M02-02 | 比较四条便签顺序 | 顺序为 Alpha（置顶/高）→ Charlie（高）→ Welcome（中）→ Bravo（低） | 通过 |
| M02-03 | 对已置顶 Alpha 执行取消置顶，再重新置顶 | 菜单出现 Unpin；取消后标签由 `Pinned · High` 变为 `High`，重新置顶后恢复 | 通过 |
| M02-04 | 强制停止并重启应用 | 置顶、三级优先级和排序保持 | 通过 |
| REG-01 | 新建、输入正文、自动保存、返回列表和重启 | 测试便签可创建并显示正文摘要，原介绍便签仍可打开和保存 | 通过 |
| REG-02 | 安装最终 APK 并保留既有数据，执行启动冒烟 | 安装成功；Alpha 的置顶/高优先级和 Welcome 内容仍在，随后删除/恢复 Alpha 成功 | 通过 |
| REG-03 | 删除 Welcome 到回收站，再点击回收站中的 Welcome | 详情页打开并显示 `Welcome to use MIUI notes!`；`uiautomator dump` 显示 `note_edit_view` 文本存在且 `enabled=false`，背景按钮 `enabled=false` | 通过 |
| REG-04 | 在回收站详情页执行恢复 | 详情页返回后，Welcome 回到普通根列表，回收站不再显示该项；底部 ActionMode 栏未残留 | 通过 |
| REG-05 | 重新删除 Welcome，在回收站列表选择并执行彻底删除 | 确认后 Welcome 从回收站消失，回收站为空；底部 ActionMode 栏关闭 | 通过 |

截图索引见 [06-before-after.md](06-before-after.md)。

## 4. 到期与旧版数据的实际数据库证据

测试前：

| `_id` | 内容 | `parent_id` | 构造后的 `deleted_date` |
|---:|---|---:|---:|
| 3 | Delta expiry | -3 | 1（必然已超过 30 天截止点） |
| 4 | Echo legacy | -3 | 0（模拟旧版回收站数据） |

启动 `NotesListActivity` 后：

```text
4|-3|1796412162694
4|1
```

第一行表示只剩 Echo，其删除时间已由 0 补记为 `1796412162694`；第二行是 `data` 表按便签 ID 统计的正文行，只剩 Echo 的 1 行。Delta 的 `note` 行及正文均不存在，验证了到期物理删除和既有触发器的正文级联。随后通过界面清空 Echo，未把测试探针留在回收站。

## 5. 回归结果与未执行范围

本轮已回归的既有能力包括：新建、正文输入、自动保存、列表展示、打开编辑、介绍便签保留、强制停止后的数据读取。39 个全量 JVM 测试也覆盖了项目已有的 AI/JSON/统计/阅读偏好等纯 Java 逻辑。

以下项目**未执行，不记为通过**：

1. 真实 Android 手机及 API 24 以外系统版本。
2. 从真实 v4 数据库升级到 v5 的设备迁移测试；本轮验证了全新建库和 v5 数据保留，升级代码仍需专项验证。
3. 云同步/GTask、账号切换及冲突处理。
4. 桌面 Launcher 中小部件的实际刷新，仅核对了应用内广播调用路径。
5. 文件夹增删改、搜索、导出、分享、AI 摘要等外围功能的完整设备回归。
6. 大量便签、超长正文、低存储空间、进程被系统回收等压力场景。
7. 全语言与无障碍检查；本轮仅检查了模拟器当前的中英混合界面，并核对了用户补充的七张中文实际运行图片。
