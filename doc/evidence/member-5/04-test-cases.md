# M5 测试用例：从 UTF-8 纯文本导入新便签

> 状态：A2 立项评审稿（测试方案）；执行结果栏待代码完成后（A3，12-09）回填。
> 被测对象：`tool/NoteTextImporter.readUtf8(InputStream)` + `NotesListActivity` 导入交互流程。

## 1. 自动化单元测试（JUnit4，纯 Java，可重复运行）

目标类 `net.micode.notes.tool.NoteTextImporter`（新增，不依赖 Android UI）。

| 编号 | 用例 | 输入 | 预期 | 覆盖点 |
|---|---|---|---|---|
| UT1 | 正常 UTF-8 文本 | `ByteArrayInputStream`，内容为含中文/emoji/换行的 UTF-8 字节 | 返回 `CONTENT_OK`，字符串与原文逐字节相等 | 正常路径 |
| UT2 | 带 UTF-8 BOM | 字节以 `EF BB BF` 开头 + 正常文本 | 返回 `CONTENT_OK`，结果串**不含** BOM 字符 `\uFEFF` | BOM 边界 |
| UT3 | 空文件 | 空流（0 字节） | 返回 `EMPTY` | 空内容 |
| UT4 | 全空白 | 流内容为 `\n\n   \r\n` | 返回 `EMPTY`（trim 后为空） | 空白边界 |
| UT5 | 非 UTF-8 编码 | 一段 GBK 编码的中文字节 | 返回 `ENCODING_ERROR`，**不向外抛异常** | 编码异常路径 |
| UT6 | 超大文件 | 构造 512KB+1 字节的流 | 返回 `TOO_LARGE` | 大小上限 |
| UT7 | 恰好上限 | 构造正好 512KB 的合法 UTF-8 流 | 返回 `CONTENT_OK`（不越界） | 上限边界 |

> 设计说明：解码用 `CharsetDecoder` 而非 `new String(bytes, UTF_8)`，以便在解码失败时拿到 `MalformedInputException` / `UnmappableCharacterException` 并转成 `ENCODING_ERROR`，而不是替换字符（U+FFFD）悄悄落库。

## 2. 手工测试（真机或模拟器，对齐 A3 三类用例）

### 2.1 正常路径
| 编号 | 操作 | 预期 |
|---|---|---|
| MT1 | 准备一个正常 UTF-8 `.txt`（如含一段中文备忘），列表页菜单 →「导入文本」→ 选中该文件 | 列表顶部出现一条新便签，正文与文件内容完全一致，位于当前文件夹 |
| MT2 | 导入后点开该便签 → 编辑几个字 → 返回 | 能正常编辑、保存，与手动新建便签行为无差别 |

### 2.2 边界 / 异常路径
| 编号 | 操作 | 预期 |
|---|---|---|
| MT3 | 导入一个空 `.txt` | 不创建便签，Toast「文件为空，未创建便签」 |
| MT4 | 用 Windows 记事本另存为 ANSI(GBK) 的中文 `.txt`，导入 | 不创建便签，Toast「无法按 UTF-8 读取该文件」 |
| MT5 | 在文件选择器里直接取消（不选文件） | 列表无任何变化，无 Toast 错误 |
| MT6 | 选一个二进制文件（如 `.png` 改后缀为 `.txt`） | 走编码异常分支，提示无法读取，不创建乱码便签 |
| MT7 | 在导入过程中旋转屏幕（若设备开启配置变更） | 不崩溃；本次导入会话结束，列表保持一致（不持久化 URI） |

### 2.3 原功能回归（确保没改坏现有功能）
| 编号 | 操作 | 预期 |
|---|---|---|
| RT1 | 现有「导出文本」：菜单 → 导出 | 仍按原逻辑导出到 SD 卡，弹窗位置/文件名与改动前一致 |
| RT2 | 「新建便签」按钮与菜单「新建便签」 | 仍能正常创建空白便签 |
| RT3 | 同步入口（若已配账号）/ 未配账号时进设置 | `menu_sync` 行为不变 |
| RT4 | 首次启动引导便签 | `setAppInfoFromRawRes()` 的导入介绍文本逻辑不受影响 |
| RT5 | 列表滑动、长按多选删除/移动、文件夹进入 | 列表交互无回归 |

## 3. 通过标准

- UT1–UT7 全部通过，可在 CI / 本地 `gradlew testDebugUnitTest` 重复运行。
- MT1–MT7、RT1–RT5 全部符合预期，逐项在 A3 证据中回填「通过/失败 + 截图编号」。
- 任何一项失败 → 阻塞 PR 合入 `develop`。
