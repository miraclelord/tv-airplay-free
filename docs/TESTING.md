# 测试与结果解释

所有命令在仓库根目录执行。Windows 固定工具布局和环境变量见[构建指南](BUILDING.md)。`reports/` 和 `artifacts/` 为本地输出，不随 Git 分发；已有结果不代表当前源码已重新执行。

## 日常主机检查

```powershell
. ./scripts/env.ps1
./gradlew.bat :receiver:assembleDebug :receiver:lintDebug :receiver:testDebugUnitTest --console=plain
./gradlew.bat :device-probe:assembleDebug :device-probe:lintDebug :device-probe:testDebugUnitTest --console=plain
```

JUnit XML 在各模块 `build/test-results/testDebugUnitTest/`，Lint 在 `build/reports/lint-results-debug.*`。Robolectric 和纯单元测试是主机检查，不能冒充盒子运行。任务 UP-TO-DATE 表示复用结果，不能写成本轮重新跑了全部测试。

Windows 安装器布局下，接收器完整主机交付检查：

```powershell
python scripts/verify-receiver.py
```

会先 `:receiver:clean`，再编译、Lint、单元测试、导出依赖，并检查 APK/签名/ARMv7 ELF/JNI/权限。真实命令、退出码、耗时和摘要写入 `reports/receiver/verification.json`、日志及 `apk-structure.json`。没有三组本地 UI 证据时，明确记录 UI 未验证；有完整证据时核对其源码指纹，不接受过期报告。APK 输出也不会被误写为已完成 Mac 音画测试。

## 真实 Android 模拟器 UI

此流程测试原生控件、遥控器、触摸和 Surface 保持，不测试 Mac 输入和实际视频。脚本仅允许名为 `tv-airplay-api29`、serial 为 `emulator-5554` 的专用 AVD，避免误安装用户盒子；测试会重置该 AVD 中应用设置。

Windows 主机需支持并启用硬件加速虚拟化。先安装镜像、创建专用 AVD：

```powershell
. ./scripts/env.ps1
$manager = "$env:ANDROID_HOME\cmdline-tools\19.0\bin\sdkmanager.bat"
& $manager 'emulator' 'system-images;android-29;default;x86_64'
'no' | & "$env:ANDROID_HOME\cmdline-tools\19.0\bin\avdmanager.bat" create avd --name tv-airplay-api29 --package 'system-images;android-29;default;x86_64'
```

在单独终端启动模拟器（下面命令持续运行，测试用另一终端）：

```powershell
. ./scripts/env.ps1
& "$env:ANDROID_HOME\emulator\emulator.exe" -avd tv-airplay-api29 -port 5554 -no-window -no-audio -no-snapshot -gpu swiftshader_indirect
```

此前实际验证环境为 Emulator 37.2.12、API29 x86_64 镜像 revision 8；以上 SDK Manager 可能取得不同的工具/镜像修订，重跑时应记录实际版本。等待开机，确认身份和尺寸；每个 profile 都需主动设置显示配置，`--profile` 参数仅是结果标签：

```powershell
. ./scripts/env.ps1
$adb = "$env:ANDROID_HOME\platform-tools\adb.exe"
& $adb -s emulator-5554 wait-for-device
& $adb -s emulator-5554 emu avd name
& $adb -s emulator-5554 shell getprop sys.boot_completed
# 确认返回 1，且 AVD 名为 tv-airplay-api29 后再继续。
& $adb -s emulator-5554 shell wm size 1920x1080
& $adb -s emulator-5554 shell wm density 320
& $adb -s emulator-5554 shell settings put system font_scale 1.0
python scripts/verify-ui-emulator.py --profile 1080p

& $adb -s emulator-5554 shell settings put system font_scale 1.3
python scripts/verify-ui-emulator.py --profile large-text

& $adb -s emulator-5554 shell settings put system font_scale 1.0
& $adb -s emulator-5554 shell wm size 1280x720
python scripts/verify-ui-emulator.py --profile 720p
```

脚本构建 x86_64 应用与测试 APK，安装到专用 AVD，实际执行 `LivingRoomUiTest`，检查 instrumentation 的断言结果，而非只检查 adb 返回 0。结果、命令、截图及 `receiver/src` 源码指纹写入 `reports/receiver/ui/`。三次流程覆盖首页/设置/返回、遥控器唤出、焦点、音量/静音/调试保存、分辨率/比例、点击/下拉、自动隐藏和 Surface 同一性。空白 Surface 由测试主动打开，不代表媒体播放通过。

不要在最终交付前停留于 x86_64 输出。完整发布检查会干净重建 ARMv7，并要求三个 UI 结果与源码一致：

```powershell
python scripts/verify-receiver.py --require-ui-evidence
```

修改 `receiver/src` 后必须重新跑 UI 再使用该严格门槛；仅有一组、旧指纹或失败报告均不能当作通过。`--skip-build` 只供确认测试 APK 与源码一致时使用。停止模拟器前先检查其 AVD 身份，再对该 serial 执行 `adb emu kill`。

## 独立原生与检测工具检查

```powershell
powershell -NoProfile -ExecutionPolicy Bypass -File scripts/verify-native.ps1
```

以上编译 API19/ARMv7 最小 JNI 库，检查 ELF、动态符号、NEON 属性，不能证明 AirPlay 核心兼容 API19。

`python scripts/verify.py` 是阶段一完整流程：检测 APK 构建、DEX/v1 签名、API19 Java 编译、原生/负向 API 检查及样片主机解码。还需要在 `TV_AIRPLAY_DEV_ROOT/host-tools/ffmpeg.exe` 准备 FFmpeg，不由基本安装器安装。负向 API 测试预期编译失败，脚本将预期失败与普通失败区分。

`python scripts/test-native-alac.py` 额外需要 `TV_AIRPLAY_DEV_ROOT/host-tools/zig-0.14.1/zig.exe`。它在 Windows 编译相同 Apple ALAC 核心，解码随源码的原创包，与原 PCM 哈希逐字节对比；不需要重新生成素材，也不代表 Android JNI/扬声器已测。FFmpeg、Zig 仅为可选主机开发工具，不打进 APK；基础克隆编译不依赖它们。

## 参考快照与本地交付脚本

普通构建不需要参考源码。若运行需要逐文件来源分类的本地交付脚本，必须先取得固定 iMirror 快照并核对完整提交号：

```powershell
git clone https://github.com/prat3ik/iMirror.git references/iMirror
git -C references/iMirror checkout --detach 9b52ce6d8bedb80ee557a5114d3cdbee4ab84f00
git -C references/iMirror rev-parse HEAD
```

`package-receiver.py` 依赖主机、原生及 UI 报告，会更新历史交付说明并将本地详细报告打包；缺少快照时禁止生成虚假“全部新增”来源记录。它不是公共发布所需步骤，报告可能含本机路径/IP，不能未经检查公开分发。公共源码包优先从已审核 Git 提交执行 `git archive`。

## 盒子与 Mac 验收

每次媒体/性能改动至少记录版本、API/ABI、解码器、发送端系统、网络和测试时长，并完成：

1. U 盘安装、启动、发现、首次连接、断开重连；重启应用后再次发现。
2. 桌面变化、窗口拖动及普通视频，分别确认画面与声音；运行 AAC/ALAC 自检确认听感。
3. 720p/1080p 重连协商和实际尺寸；1440p 单独作为实验性记录。
4. 五种比例、遥控器焦点/确认/返回、音量/静音、调试显隐、15 秒隐藏和设置保存。
5. HDMI/电视音量、画面裁剪、网络短暂中断、抖动、恢复及至少十分钟连续播放。
6. 音画偏差和端到端延迟需专门测量，不能由队列或 FPS 计数推断；iPhone/iPad 需另行验收。
7. 保持镜像并关闭 Mac 的 Wi-Fi，观察盒子是否在控制连接静默约 15 秒后返回等待页。重新加入 Wi-Fi 后只发起一次镜像，确认无需遥控器退出旧画面。再验证桌面静止超过 15 秒时仍能继续镜像。

采用 PASS / FAIL / NOT_RUN / UNKNOWN，区分自动输出与用户观察。发布摘要需明确测试设备和范围，不能虚构结果；当前状态见[验证状态](VALIDATION.md)。
