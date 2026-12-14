# M5 质量检查与构建验证记录

> 状态：A2 立项评审稿。记录日期 2026-12-02。

## 1. 原始基线可构建验证（A2 硬门槛：项目能构建并运行）

**结论：✅ 通过。** 在本人机器上对 `src/maintained` develop HEAD（标注后代码）执行 `assembleDebug`，成功产出 debug APK。

| 项 | 值 |
|---|---|
| 命令 | `./gradlew assembleDebug` |
| JDK | `Java SE 21.0.10`（`/Library/Java/JavaVirtualMachines/jdk-21.jdk/Contents/Home`） |
| Android SDK | `~/Library/Android/sdk`，platform `android-34`，build-tools `34.0.0` |
| AGP / Gradle | `com.android.application 8.7.3` / Gradle `8.11.1` |
| 结果 | `BUILD SUCCESSFUL in 25s`，31 tasks executed |
| 产物 | `build/outputs/apk/debug/micode-notes-debug.apk`（约 1.07 MB） |

### 踩过的坑（供他人复现构建参考）
1. **本机默认 `JAVA_HOME` 指向 JDK 25**（class file 69），AGP 8.7.3 报 `Unsupported class file major version 69`。必须显式 `export JAVA_HOME=.../jdk-21.jdk/Contents/Home`。
2. **首次构建会自动下载 `build-tools;34.0.0`**。若下载被打断留下空目录 `build-tools/34.0.0/`，Gradle 会反复卡在 "Preparing Install Android SDK Build-Tools 34"。处理：删掉该空目录后重跑，一次性装全。
3. `local.properties`（含 `sdk.dir`）与 `build/` 已被 `.gitignore` 忽略，不进仓库。

### 编译告警（非阻塞，与 M5 无关）
- `source/target version 8` 过时告警（AGP 提示未来将删除）。
- 若干 `已过时 API` 注释。
均为原始项目既有情况，`lint { abortOnError false }` 已配置，不阻塞构建。

## 2. M5 代码改动范围内的静态质量处理（待 A3 实现后回填）

| 检查项 | 工具/命令 | 结果 |
|---|---|---|
| 新增 `NoteTextImporter` 异常处理覆盖 | 人工 + 单测 | 待回填 |
| 解码失败不外抛、不乱码 | `CharsetDecoder` + 单测 | 待回填 |
| 主线程无 IO | 后台 AsyncTask | 待回填 |

## 3. 剩余风险

- 真机/模拟器运行截图待 A3 补（当前只验证到可构建出 APK）。
- 需在基准设备上实际安装 APK 验证原始功能可运行（A2 要求"至少 1 台基准设备或模拟器"），本人尚未执行安装步骤。
