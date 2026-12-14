# M03 AI 智能摘要与重点提炼 — 修改前后截图索引

## 1. 拍摄条件

| 项 | 约定值 |
|---|---|
| 设备/模拟器 | Android 模拟器（Pixel 风格，API 36） |
| 分辨率 | 截图像素 408 × 896（竖屏） |
| 系统版本 | Android（状态栏显示 5G，时间 12/2/2026 7:14–7:56） |
| 主题 | 应用默认 Holo.Light；摘要页为 M03 新增蓝紫渐变头卡片式布局 |
| 数据场景 | 同一条长文本便签「引言」（上帝类/God Class 主题），确保前后内容一致 |
| 界面位置 | 便签原文页 → 摘要确认框 → 摘要结果页 → 另存的新便签 |
| 配置 | 火山方舟 OpenAI 兼容 Chat API，`doubao-seed-evolving` 真实调用，非演示模式 |

## 2. 截图清单（已上传）

所有截图位于 `doc/evidence/member-2/after/`，与 GitHub 提交保持一致。

| 编号 | 阶段 | 文件名 | 画面内容 | 状态 |
|---|---|---|---|---|
| S1 | before | `after/ai-summary-original-note-1.png` | 修改前/输入的原始便签「引言」：上帝类的特征、产生原因、缺乏设计规划等长文本正文 | 已上传 |
| S2 | after | `after/ai-summary-running-2.png` | 点击「AI 摘要」后的确认框：「Send note to AI service?」，说明正文将发送至模型服务且不会覆盖原文；底部 Copy / Save as note / Regenerate 三按钮动态禁用 | 已上传 |
| S3 | after | `after/ai-summary-result-3.png` | 摘要结果页：蓝色渐变头 + 三张卡片（Summary / Key points / Keywords），真实模型返回的上帝类摘要、5 条重点、关键词标签，底部三个操作按钮 | 已上传 |
| S4 | after | `after/ai-summary-saved-note-4.png` | 点击「另存为新便签」后的新便签「AI summary」：三段结构化结果已存为独立便签，原始「引言」便签不受影响 | 已上传 |

> 截图文件名使用 ASCII 英文命名，避免中文、空格与括号在 GitHub Markdown 渲染时造成路径解析失败。

### 截图预览

![S1 原始便签](after/ai-summary-original-note-1.png)

![S2 摘要确认框](after/ai-summary-running-2.png)

![S3 摘要结果](after/ai-summary-result-3.png)

![S4 另存新便签](after/ai-summary-saved-note-4.png)

## 3. 流程与差异说明

**操作链路**：原始便签 S1 → 编辑页菜单选「AI 摘要」→ 确认框 S2 → 点击「继续」→ 真实模型返回结果 S3 → 点击「另存为新便签」→ 新便签 S4。

**修改前**：便签正文只能阅读/编辑，没有内容理解能力，长文本需人工提炼。

**修改后**：菜单新增「AI 摘要」入口；用户主动确认后才发送正文；得到结构化的摘要 / 重点 / 关键词三段结果，可复制或另存为独立新便签；**原便签内容不变**（S1 与 S4 是两条独立便签）。

**安全边界**：未配置服务时进入演示模式并明确提示，不外发数据；本组截图使用真实配置，已验证火山方舟 `doubao-seed-evolving` 返回可被 `SummaryParser` 正确解析。

## 4. 截图证据对应的验收点

| 验收点 | 对应截图 | 结论 |
|---|---|---|
| 用户主动确认后才发送 | S2 | 确认框明确说明数据去向与不覆盖原文 |
| 真实模型调用成功（非演示模式） | S3 | 摘要页无「演示模式」提示，内容为真实生成 |
| 三段结构化输出 | S3 | Summary / Key points / Keywords 均正确渲染 |
| 关键信息保留、无编造 | S1 → S3 | 摘要与重点均来自原文「上帝类」内容 |
| 另存为新便签、不覆盖原文 | S4 | 生成独立新便签，原文仍存在 |
| 新 UI 正常渲染 | S3 | 蓝紫渐变头 + 三色强调卡片 + 胶囊按钮 |

## 5. 说明

- 演示模式提示、超时/无效 JSON 等异常态可由 `AiClient` / `SummaryParser` 的 19 条单元测试覆盖（见 `04-test-cases.md`），本次真机截图聚焦主成功链路。
- 关键实现代码视图未单独截图，代码本体位于 `src/maintained/src/net/micode/notes/tool/` 与 `src/maintained/src/net/micode/notes/ui/NoteSummaryActivity.java`，README_AI_SUMMARY.md 有完整说明。
