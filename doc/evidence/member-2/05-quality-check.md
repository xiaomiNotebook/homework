# M03 AI 智能摘要与重点提炼 — 质量检查

## 1. 构建与测试记录

| 项 | 内容 |
|---|---|
| 日期 | 2026-12-02 |
| 命令 | `./gradlew --offline testDebugUnitTest assembleDebug` |
| 环境 | JDK 21、Gradle 8.11.1、AGP 8.7.3、compileSdk 34 |
| 结果 | `BUILD SUCCESSFUL`，36 个 task 执行，31 条单测通过 |
| 产物 | `build/outputs/apk/debug/micode-notes-debug.apk`（约 1.1 MB） |
| 原始输出位置 | `build/test-results/testDebugUnitTest/TEST-*.xml` |

## 2. 静态质量处理（本人改动范围）

| 检查点 | 处理 |
|---|---|
| 资源命名冲突 | 全部新增资源使用 `summary_*` / `menu_ai_summary` / `activity_note_summary`，未复用 M09/M10 已占用名 |
| 既有菜单改动 | `res/menu/note_edit.xml` 只新增一项，既有 id 与顺序不变 |
| 共享 Activity 改动 | `NoteEditActivity` 只新增一个 `case` 与一个私有方法 |
| 生命周期 | `AsyncTask` 在 `onDestroy` 取消；`ProgressDialog` 在结束与销毁时关闭 |
| 游标管理 | 两处只读查询均在 `finally` 中关闭 Cursor |
| 异常路径 | 配置读取失败回落 mock；传输异常按枚举归一化；解析失败返回空结果而非抛异常 |
| 敏感信息 | 无硬编码密钥、无上传凭据；配置读取自设备私有目录 |
| 第三方依赖 | 未新增依赖，使用 JDK 自带 `HttpURLConnection` |

## 3. 编译告警说明

- JDK 21 编译 `sourceCompatibility 1.8` 产生「源值 8 已过时」告警，属全项目既有配置，与 M03 无关。
- `ProgressDialog`、`AsyncTask` 为已弃用 API，但项目 minSdk 21 且既有代码（GTask、列表页）已使用同类 API；保持一致，未引入 AndroidX 依赖。
- 无新增 error，无新增阻塞级 lint 问题（`lint.abortOnError false` 为项目既有配置）。

## 4. 剩余风险与规避

| 风险 | 影响 | 规避/后续 |
|---|---|---|
| 界面用例仅验证主成功链路 | N2/N5 与异常态未逐一真机执行 | 主链路已在模拟器截图（`picture/`）；其余用例按 `04-test-cases.md` 补充 |
| 模型输出质量依赖服务端 | 不同模型摘要风格有差异 | 已用火山方舟 `doubao-seed-evolving` 真实调用验证；其他服务可用 `ai.properties.example` 配置后复测 |
| 模型可能输出原文没有的事实 | 摘要失真 | 提示词明确禁止编造；解析器限制条数与长度；验收时逐条核对 |
| 摘要页进入后原文被他处修改 | 结果基于快照 | 已知限制，结果页为只读展示，不写回原文 |
| 服务端不可用时用户体验 | 请求失败 | 分类文案提示，不崩溃，可重试 |

## 5. 与原始基线的区分

本报告为维护后代码的检查结果。原始代码基线质量分析由成员 2 主责、成员 3 协作，报告对象为 `src/original` 冻结版本，结果写入 `doc/report-quality/`，不与本节混用。
