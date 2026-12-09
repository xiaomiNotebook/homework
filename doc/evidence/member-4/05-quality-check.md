# M05 / M06 质量检查记录

## 1. 检查环境

| 项目 | 内容 |
|---|---|
| 系统 | Windows 11 |
| JDK | Java 21.0.10 |
| Gradle | 8.11.1（项目自带 wrapper） |
| Android Gradle Plugin | 8.7.3 |
| compileSdk / targetSdk | 34 / 25 |
| 手工测试设备 | 雷电模拟器 Android 7.1（见 `04-test-cases.md`） |

## 2. 检查结果总览

| 检查项 | 命令/方法 | 结果 |
|---|---|---|
| 空白字符错误 | `git diff --check` | 通过，无输出 |
| 调试源码编译 | `gradlew compileDebugJavaWithJavac --rerun-tasks` | **BUILD SUCCESSFUL** |
| 错误 MIME 残留 | 搜索 `text.note` | 未发现；代码使用 `DataConstants.NOTE` |
| 手动关闭数据库 | 搜索 `db.close(` | `HistoryUtils` 中未发现 |
| 历史保留 SQL | 内存 SQLite 插入 12 条后执行清理 | 只保留最新 10 条，其他便签不受影响 |
| 历史手工测试 | `04-test-cases.md` | M05 4 项、M06 6 项，全部通过 |
| 自动化单元测试 | `gradlew testDebugUnitTest` | **任务启动失败**，见 2.1；不是断言失败 |
| Android Lint | 未单独执行 | 构建配置 `abortOnError false`，本次未生成 lint 报告 |

### 2.1 单元测试任务说明

执行：

```bash
gradlew testDebugUnitTest --no-daemon
```

失败信息：

```text
ClassNotFoundException: worker.org.gradle.process.internal.worker.GradleWorkerMain
Process 'Gradle Test Executor 1' finished with non-zero exit value 1
```

这是当前 Gradle/JDK 环境下测试 Worker 无法启动，不是 M05/M06 的测试断言失败。项目现有 `src/test` 下是 M03、M09、M10 等测试（如 `AiClientTest`、`NoteStatsCalculatorTest`），**没有覆盖 M05/M06 的自动化测试**。因此本次 M05/M06 的质量结论主要依据强制编译通过和手工测试通过。

## 3. 已修复的质量问题

| 问题 | 严重程度 | 原问题 | 修复 |
|---|---|---|---|
| MIME 写错 | 高 | `getDbContent()` 使用 `vnd.android.cursor.item/text.note`，实际应为 `text_note`，旧正文永远查不到 | 改用 `DataConstants.NOTE`，通过 ContentResolver 查询 `data.content` |
| 历史清理方向反了 | 高 | 用 `_id >= 第11条` 删除，反而删掉最新记录、保留最旧记录 | 改为 `NOT IN (... ORDER BY modified_date DESC, _id DESC LIMIT 10)` |
| 数据库连接泄漏 | 中 | `getHistoryCursor()` 返回 Cursor 后不关闭 db/helper，出现 `SQLiteConnection object was leaked` | 使用 `NotesDatabaseHelper` 单例，不关闭 db；Cursor 在调用方 `finally` 关闭 |
| 旧内容读取时机 | 中 | `saveNote()` 先 `getWorkingText()`，再查旧内容，状态容易混淆 | 先查旧正文，再同步界面内容；新正文保存成功后再写历史 |
| 清单模式新正文错误 | 中 | 用 `mNoteEditor.getText()` 作为新正文，清单模式下为空 | 改用 `mWorkingNote.getContent()` |
| 历史弹窗 Cursor 泄漏 | 中 | Cursor 在异常路径下可能不关闭 | `showHistoryDialog()` 用 `try/finally` 关闭 |
| 恢复逻辑不完整 | 低 | 只 `setText`，清单模式不刷新，恢复后不立即落库 | 普通/清单分支处理，并调用 `saveNote()` |
| 历史写入时机 | 低 | 新正文保存前就写历史，可能产生幽灵记录 | 改为 `mWorkingNote.saveNote()` 成功后再写 |

## 4. 剩余风险与已知限制

| 编号 | 风险/限制 | 影响 | 建议 |
|---|---|---|---|
| R1 | M06 的 `mUndoStack` 没有上限 | 长时间编辑大量文本时内存持续增长 | 增加 `MAX_UNDO = 50/100`，超出时移除栈底 |
| R2 | `note_history` 没有外键和索引 | 删除便签后可能留下孤儿历史；按 note_id 查询在小数据量下影响不大 | 增加 `note_id` 索引；删除便签时清理历史，或加 `ON DELETE CASCADE` |
| R3 | `getDbContent()` 捕获异常后返回空串 | 查询失败时历史会静默跳过，只留下日志 | 保持 `M05_DEBUG`/`Log.e`，必要时在 UI 提示 |
| R4 | 没有 M05/M06 自动化单元测试 | 回归保障不足 | 为历史 SQL、10 条上限、M06 栈行为补充 JVM 单测 |
| R5 | 当前 `testDebugUnitTest` 无法启动 | 不能在本机通过 Gradle 跑现有单测 | 用 Android Studio 内置 JDK 17 或修复 Gradle Test Worker 后重跑 |
| R6 | 清单模式恢复分支未单独做手工用例 | 历史恢复在清单模式下存在未覆盖路径 | 补一条“清单模式恢复历史版本”的手工测试 |
| R7 | 历史表只在 DB v5 创建 | 如果某台设备已经是 v5 但没有该表，不会再次触发 onCreate/onUpgrade | 确认表存在；若后续改表结构，DB_VERSION 升到 6 |

## 5. 手工测试结论

来自 `04-test-cases.md`：

- M05：首次保存、修改快照、历史查看、数据回滚 4 项全部通过。
- M06：基础撤销、连续撤销、撤销底线、基础重做、重做打断、原功能回归 6 项全部通过。
- 截图证据：`before/修改前.png`、`after/修改后.png`、`after/修改后点击撤销.png`、`after/查看历史版本.png`、`after/恢复历史版本.png`。
