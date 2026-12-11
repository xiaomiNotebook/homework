# UML 图交付说明

## 建模基线

- **原始系统（UML-01～08）**：`src/original`，官方基线提交 `81a66024fe48eaa2206b854430856fe3875ff3ba`。
- **维护后系统（UML-09～18）**：`src/maintained` 当前工作树，核对日期为 2026-12-07。
- 维护图仅表示当前源码中实际存在的能力；当前源码没有 M04 待办提取相关类，因此未将其画入维护图。

## 目录与统一规范

```text
UML/
├── src/                  # 可编辑 PlantUML 源文件
│   └── _uml-style.puml   # 全部图共用的字体、配色和样式
├── png/                  # PNG 导出文件
└── svg/                  # SVG 导出文件
```

文件命名为 `UML-两位编号-版本-类型-主题`，三种格式的主文件名一致。图内使用中文标题与说明，类名和方法名保留源码英文原名。

- 字体：Microsoft YaHei；默认字号 14，标题字号 22；PNG dpi 120。
- 新增：填充 `#E8F5E9`，边框 `#2E7D32`。
- 修改：填充 `#FFF3E0`，边框 `#EF6C00`。
- 未改动：填充 `#ECEFF1`，边框 `#546E7A`。
- 原始图不使用维护状态色；UML-09～18 均带统一图例，顺序图参与者使用相同状态色。
- 顺序图只覆盖保存、提醒、同步、回收站、AI、文本导入、历史恢复等跨层、持久化或异步关键流程，其余维护点由类图表达。

## 图目录

| 编号 | 内容 | 可编辑源文件 | 导出文件 |
|---|---|---|---|
| UML-01 | 原始系统用例图 | [PUML](src/UML-01-original-use-case.puml) | [PNG](png/UML-01-original-use-case.png) · [SVG](svg/UML-01-original-use-case.svg) |
| UML-02 | 原始系统包图 | [PUML](src/UML-02-original-package.puml) | [PNG](png/UML-02-original-package.png) · [SVG](svg/UML-02-original-package.svg) |
| UML-19 | 维护后系统用例图 | [PUML](src/UML-19-maintained-use-case.puml) | [PNG](png/UML-19-maintained-use-case.png) · [SVG](svg/UML-19-maintained-use-case.svg) |
| UML-03 | 原始类图：便签列表、编辑与持久化 | [PUML](src/UML-03-original-class-note-core.puml) | [PNG](png/UML-03-original-class-note-core.png) · [SVG](svg/UML-03-original-class-note-core.svg) |
| UML-04 | 原始类图：Google Tasks 同步 | [PUML](src/UML-04-original-class-sync.puml) | [PNG](png/UML-04-original-class-sync.png) · [SVG](svg/UML-04-original-class-sync.svg) |
| UML-05 | 原始类图：桌面小部件与提醒 | [PUML](src/UML-05-original-class-widget-reminder.puml) | [PNG](png/UML-05-original-class-widget-reminder.png) · [SVG](svg/UML-05-original-class-widget-reminder.svg) |
| UML-06 | 原始顺序图：编辑并保存便签 | [PUML](src/UML-06-original-sequence-edit-save.puml) | [PNG](png/UML-06-original-sequence-edit-save.png) · [SVG](svg/UML-06-original-sequence-edit-save.svg) |
| UML-07 | 原始顺序图：Google Tasks 同步 | [PUML](src/UML-07-original-sequence-sync.puml) | [PNG](png/UML-07-original-sequence-sync.png) · [SVG](svg/UML-07-original-sequence-sync.svg) |
| UML-08 | 原始顺序图：设置、触发与开机恢复提醒 | [PUML](src/UML-08-original-sequence-reminder.puml) | [PNG](png/UML-08-original-sequence-reminder.png) · [SVG](svg/UML-08-original-sequence-reminder.svg) |
| UML-09 | 维护后包图 | [PUML](src/UML-09-maintained-package.puml) | [PNG](png/UML-09-maintained-package.png) · [SVG](svg/UML-09-maintained-package.svg) |
| UML-10 | 维护后类图：M01 回收站与 M02 置顶优先级 | [PUML](src/UML-10-maintained-class-trash-priority.puml) | [PNG](png/UML-10-maintained-class-trash-priority.png) · [SVG](svg/UML-10-maintained-class-trash-priority.svg) |
| UML-11 | 维护后类图：M03 AI 智能摘要 | [PUML](src/UML-11-maintained-class-ai-summary.puml) | [PNG](png/UML-11-maintained-class-ai-summary.png) · [SVG](svg/UML-11-maintained-class-ai-summary.svg) |
| UML-12 | 维护后类图：M05 历史版本与 M06 撤销重做 | [PUML](src/UML-12-maintained-class-history-editing.puml) | [PNG](png/UML-12-maintained-class-history-editing.png) · [SVG](svg/UML-12-maintained-class-history-editing.svg) |
| UML-13 | 维护后类图：文本导入、M07 模板中心与 M08 Markdown 导出 | [PUML](src/UML-13-maintained-class-content-interchange.puml) | [PNG](png/UML-13-maintained-class-content-interchange.png) · [SVG](svg/UML-13-maintained-class-content-interchange.svg) |
| UML-14 | 维护后类图：M09 使用统计与 M10 沉浸阅读 | [PUML](src/UML-14-maintained-class-stats-reading.puml) | [PNG](png/UML-14-maintained-class-stats-reading.png) · [SVG](svg/UML-14-maintained-class-stats-reading.svg) |
| UML-15 | 维护后顺序图：M01 回收站生命周期 | [PUML](src/UML-15-maintained-sequence-trash.puml) | [PNG](png/UML-15-maintained-sequence-trash.png) · [SVG](svg/UML-15-maintained-sequence-trash.svg) |
| UML-16 | 维护后顺序图：M03 AI 智能摘要 | [PUML](src/UML-16-maintained-sequence-ai-summary.puml) | [PNG](png/UML-16-maintained-sequence-ai-summary.png) · [SVG](svg/UML-16-maintained-sequence-ai-summary.svg) |
| UML-17 | 维护后顺序图：UTF-8 文本导入新便签 | [PUML](src/UML-17-maintained-sequence-text-import.puml) | [PNG](png/UML-17-maintained-sequence-text-import.png) · [SVG](svg/UML-17-maintained-sequence-text-import.svg) |
| UML-18 | 维护后顺序图：M05 历史快照与版本恢复 | [PUML](src/UML-18-maintained-sequence-history-restore.puml) | [PNG](png/UML-18-maintained-sequence-history-restore.png) · [SVG](svg/UML-18-maintained-sequence-history-restore.svg) |

## 可复现导出

本次使用 Java 与 PlantUML 1.2024.8。将 `<plantuml-jar>` 替换为本机 PlantUML JAR 的完整路径，在 `doc/UML/src` 下执行：

```powershell
java -jar "<plantuml-jar>" -charset UTF-8 -checkonly "UML-*.puml"
java -jar "<plantuml-jar>" -charset UTF-8 -tpng -o "../png" "UML-*.puml"
java -jar "<plantuml-jar>" -charset UTF-8 -tsvg -o "../svg" "UML-*.puml"
```

`_uml-style.puml` 是公共包含文件，不单独导出。修改任一图源后，应重新执行语法检查及两种格式的导出。
