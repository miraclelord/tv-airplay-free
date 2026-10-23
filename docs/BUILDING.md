# 编译与开发环境

本指南以 Windows x64 为已验证环境。仓库包含完整应用源码、Gradle Wrapper、原创测试素材和第三方声明；正常编译不需要下载 `references/` 中的审计快照，不需要盒子、Mac、FFmpeg、Zig 或模拟器。

## 固定版本

| 工具 | 版本 |
|---|---|
| JDK | 17，安装脚本固定 Temurin 发行包与 SHA-256 |
| Gradle / Android Gradle Plugin | Wrapper 8.9 / 8.7.3 |
| Kotlin | 1.9.23 |
| Android 平台 / Build Tools | compileSdk 35 / 35.0.0 |
| NDK / CMake | 23.2.8568313（r23c）/ 3.22.1 |
| SDK Command-line Tools | 19.0 |
| Python | 3.11+，用于安装/验证脚本，主要流程只用标准库 |

接收器 minSdk/targetSdk 均为 29，检测工具为 19/28；SDK API 19 还用于独立原生兼容检查。ARMv7 构建显式设置 `ANDROID_ARM_NEON=FALSE`。安装脚本另提供 Android Studio 2026.2.1.8，IDE 不是命令行编译的必需条件。

## Windows：从零安装

先安装 Git 和 Python 3.11+，确认 `git --version`、`python --version` 可用。以下命令在 PowerShell 执行：

```powershell
git clone --branch master https://github.com/miraclelord/tv-airplay-free.git
cd tv-airplay-free
$env:TV_AIRPLAY_DEV_ROOT = 'E:\android-dev'
python scripts/install-environment.py
if ($LASTEXITCODE -ne 0) { throw '工具链安装失败，请查看 reports' }
. ./scripts/env.ps1
./gradlew.bat --version
./gradlew.bat :receiver:assembleDebug :receiver:lintDebug :receiver:testDebugUnitTest --console=plain
if ($LASTEXITCODE -ne 0) { throw 'Gradle 检查失败' }
```

安装脚本从 `scripts/toolchain-lock.json` 下载固定的官方工具包并验证 SHA-256，包含 Android Studio、JDK、SDK、NDK、CMake、Gradle。它会执行 SDK 许可接受流程，使用前应阅读并同意对应条款。下载和首次 Gradle 依赖解析需要可用的 GitHub、Google/Android、Maven Central 网络，预留数十 GB 空间。

安装器写入专用目录、项目 `.idea/`、`.gradle/` 和 `reports/`，不修改全局系统 Java。它会设置专用 Gradle 缓存的本机代理配置；不要将这些文件提交。推荐全新独立目录，已有同名工具目录先自行检查，不把它指向其他项目的共享配置目录。每次新 PowerShell 会话重新设置 `TV_AIRPLAY_DEV_ROOT` 并点加载 `env.ps1`；该脚本默认路径 `E:\lord\android-dev` 仅为原开发机布局。

普通 Gradle 构建可通过环境变量 `ANDROID_HOME` 找到 SDK，不需要提交 `local.properties`。若本机已有该文件，它会优先指定 SDK 路径，换目录后应更新或移除失效项。

## 已有 Android SDK / Android Studio

可跳过自动安装器，手动准备上表的 JDK/SDK 组件。Windows 示例（`sdkmanager.bat` 的位置按本机调整）：

```powershell
$env:JAVA_HOME = 'D:\tools\jdk-17'
$env:ANDROID_HOME = 'D:\Android\Sdk'
$env:PATH = "$env:JAVA_HOME\bin;$env:PATH"
& "$env:ANDROID_HOME\cmdline-tools\19.0\bin\sdkmanager.bat" --licenses
& "$env:ANDROID_HOME\cmdline-tools\19.0\bin\sdkmanager.bat" 'platform-tools' 'platforms;android-35' 'platforms;android-19' 'build-tools;35.0.0' 'ndk;23.2.8568313' 'cmake;3.22.1'
./gradlew.bat :receiver:assembleDebug :receiver:lintDebug :receiver:testDebugUnitTest --console=plain
```

不要在自定义目录布局上点加载 `env.ps1`，它假设 `DevRoot/jdk-17`、`DevRoot/sdk` 等目录结构。Windows 的 Python 全套验证脚本同样使用这一结构，直接 Gradle 命令则没有该限制。

Android Studio 打开仓库根目录，Gradle JVM 选择 **JDK 17**，不要无意使用更高版本的内置 JBR。安装器已为其专用 JDK 配置项目。采用安装器布局时可执行：

```powershell
powershell -NoProfile -ExecutionPolicy Bypass -File scripts/open-studio.ps1
```

## 构建产物与校验

| 命令/模块 | APK 输出 |
|---|---|
| `:receiver:assembleDebug` | `receiver/build/outputs/apk/debug/receiver-debug.apk` |
| `:device-probe:assembleDebug` | `device-probe/build/outputs/apk/debug/device-probe-debug.apk` |

生成检测工具并检查：

```powershell
./gradlew.bat :device-probe:assembleDebug :device-probe:lintDebug :device-probe:testDebugUnitTest --console=plain
```

安装器目录布局下，可运行完整接收器主机验证。脚本干净编译两模块，检查接收器 Manifest、独立 APK、v1/v2 签名、ARMv7 ELF/JNI 和依赖声明，并自动建立输出目录：

```powershell
python scripts/verify-receiver.py
```

输出副本 `apk/tv-airplay-free-receiver-debug.apk` 和 SHA-256 文本，详细结果在 `reports/receiver/`。首次克隆没有历史 UI 证据时，UI 检查显示未执行；完整 UI 发布检查另用 `--require-ui-evidence`，见[测试指南](TESTING.md)。`--inspect-existing-build` 仅供已有完整本地构建证据时使用，不适合首次构建或修改源码后跳过编译。

也可以手动计算哈希并验证签名：

```powershell
Get-FileHash -Algorithm SHA256 receiver/build/outputs/apk/debug/receiver-debug.apk
& "$env:ANDROID_HOME\build-tools\35.0.0\apksigner.bat" verify --verbose --print-certs receiver/build/outputs/apk/debug/receiver-debug.apk
```

构建生成的是可 U 盘安装的单 APK，不是 AAB。默认 ARMv7；x86_64 构建仅作模拟器 UI 验证，不是盒子安装包。硬件是 ARMv8 并不自动表示盒子提供 arm64 用户空间。不要为了安装到 API 19 只修改接收器的 minSdk。

## 签名与重新安装

debug 构建由本地 Android debug keystore 签名，自动开启 v1/v2。私钥在 Android 用户目录，不在 Git 中。不同电脑生成的证书可能不同，覆盖安装会提示签名冲突；可使用原维护者保留的相同私钥构建，或先卸载旧应用再安装（设置与本地日志会丢失）。不要为了方便把私钥上传。

`assembleRelease` 没有配置生产签名，不应当作可直接安装的正式发行物。维护者发布时私下配置并备份签名密钥，发布对应源码提交、署名及 APK 哈希。字节级可复现 APK 尚未验证，签名、路径和构建时间都可能影响哈希；文档历史哈希不代表其他电脑的 APK 应完全相同。

## macOS / Linux

仅 Windows 完整脚本流程做过实际验证。其他系统可用各自平台的官方 SDK Command-line Tools、JDK 17、上表 NDK/CMake，设置 `ANDROID_HOME`、`JAVA_HOME`，然后运行：

```sh
./gradlew :receiver:assembleDebug :receiver:lintDebug :receiver:testDebugUnitTest --console=plain
./gradlew :device-probe:assembleDebug :device-probe:lintDebug :device-probe:testDebugUnitTest --console=plain
```

这些是基于 Gradle 的预期构建入口，尚无本项目 macOS/Linux 主机构建验收。不要在这些系统执行 Windows 安装器、`.ps1` 或依赖 `.exe/.bat` 的完整验证脚本。

## 常见构建问题

- Gradle JVM 不兼容：检查 `./gradlew.bat --version` 是否确实使用 JDK 17，Studio 的 JVM 另行检查。
- SDK 找不到：检查 `ANDROID_HOME` 与未提交的 `local.properties`；SDK/NDK 版本按上表安装。
- 下载失败：检查网络及本机代理；代理保存在用户 Gradle 配置，不写入仓库。不要关闭 TLS 校验。
- `apk/` 或 `reports/` 不存在：它们是生成目录，Git 默认不保留；最新脚本应自动创建。
- 模拟器测试后盒子安装失败：重新执行默认 ARMv7 干净构建，不交付 `-PreceiverAbi=x86_64` 的输出。
