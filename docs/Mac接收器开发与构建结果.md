# Mac 接收器开发与构建结果

> 原开发机阶段交付记录。以下 APK、详细报告及源码 ZIP 不随 Git 仓库分发；公开使用入口见[构建指南](BUILDING.md)、[使用指南](USAGE.md)与[验证状态](VALIDATION.md)。新机器签名可能不同，字节级 APK 可复现未验证。

版本：0.3.0-living-room；versionCode：300；日期：2026-10-23。

## 本轮交付

0.3.0 客厅版已完成本地实现、ARMv7 编译和自动验证。用户已确认旧版 0.2.1 在目标盒子恢复画面，照片显示 AAC-ELD 音频流及 PCM 输出；本版尚未在该盒子与 Mac 上复测，不能用模拟器结果代替音画验收。

- 投屏时确认/向下/菜单键、点击或下拉唤出应用内控制面板，无需系统悬浮窗权限。
- 720p/1080p/1440p 提示分辨率，下次由 Mac 重连协商；五种本地画面比例即时应用，保留原 Surface。
- 本地音量、静音、调试开关即时生效且持久化；发送端音量不能取消本地静音。收起、自动隐藏和结束投屏。
- 新版待机页：设备名与服务状态、网络地址、三步连接引导、原生卡片和明确遥控器焦点。设置页返回先回首页。
- 减少视频完整缓冲复制、复用输出信息、降低隐藏 UI 和常规日志刷新开销。
- 音频队列按协商的包时长限制约 250ms 积压，并公开队列毫秒/丢包计数；这不是端到端延迟保证。

操作说明：`docs/客厅版操作说明-0.3.0.md`。设计依据及原生 TV 限定：`design-system/tv-airplay-free/MASTER.md`。

## 实际验证

| 检查 | 结果 |
|---|---|
| ARMv7 干净构建 | assembleDebug / lintDebug / testDebugUnitTest 成功，真实命令与退出码见 `reports/receiver/build-final.log`、`verification.json` |
| 接收器主机测试 | 272 项，0 失败、0 错误、0 跳过；覆盖关键帧启动、加密/AVCC、零额外帧复制、比例几何、音量组合、音频预算及实际 TCP /info 更新 |
| 检测工具 | 原有 6 项结果保持通过；同轮构建与 Lint 任务通过，未变更的任务可为 UP-TO-DATE |
| Lint | 0 错误，53 条警告；保留完整清单，没有关闭 NewApi/InlinedApi |
| 真实 Android UI | 同一条原生 instrumentation 流程在 API29 x86_64 模拟器执行 3 次：1920×1080、1.3 倍字体、1280×720，均通过 |
| UI 范围 | 首页/设置页、返回、确认唤出、焦点约束、音量与静音保存、调试、720p 选择、4:3 选择、点击/下拉、15s 自动隐藏及 Surface 同一性 |
| 实际截图 | `reports/receiver/ui/screenshots-1080p/`、`screenshots-large-text/`、`screenshots-720p/`；小视口通过滚动访问长内容 |
| UI 源码关联 | 三次运行的源码指纹与最终 receiver/src 一致，构建脚本强制核查；x86_64 APK 仅用于 UI 验证，不作为用户交付 APK |
| 签名/二进制 | 独立 APK、v1/v2 验证通过、与旧版证书一致；原生库均为 ARMv7 ELF32，JNI 符号和动态依赖检查通过 |
| 权限/依赖 | 无收费、广告标识、录音和系统悬浮窗权限；运行时仍是固定的 63 个组件，测试 runner 仅在测试 APK 中 |
| ALAC 既有证据 | 本轮没有修改 Apple ALAC C++ 核心；保留先前主机真实解码 22 包/352,800 字节、与原创 PCM 哈希完全相同的结果，不将其冒充本轮盒子声音测试 |

辅助测试环境通过官方 SDK Manager 安装 Android Emulator 37.2.12、AOSP API29 x86_64 系统镜像 revision 8，AVD 和缓存放 E 盘，WHPX 可用。使用专用无窗口模拟器，测试完成后已停止。可用 `scripts/verify-ui-emulator.py` 重跑；需先启动命名为 tv-airplay-api29 的专用 AVD。

早期 UI 测试暴露混合输入/隐藏首页焦点的边界，已明确电视遥控器模式、进入投屏时接收焦点并重跑。单元测试编译曾缺少 assertSame 导入，已修正；历史失败日志保留，最终完整检查为准。没有把迭代失败隐藏为成功。

## 交付及兼容范围

- `apk/tv-airplay-free-0.3.0-living-room.apk` 和 `apk/tv-airplay-free-receiver-debug.apk`：20,267,161 字节，内容相同。
- SHA-256：`af1043b58d8afa42924c538175b3faf44f91e8bc2c5c69655316732345cc65e4`。
- `dist/tv-airplay-free-0.3.0-living-room-source.zip`：完整对应源码、许可证、脚本和证据；不含商业 AirScreen APK、密钥或 Android 工具链。
- GPLv3，继续保留 iMirror 固定提交、Apple ALAC、playfair 和其他依赖署名；逐文件修改见 `receiver/UPSTREAM-CHANGES.md` 及 `source-provenance.json`。

新接收器 minSdk/targetSdk 仍为 29，compileSdk 35，只交付 armeabi-v7a。阶段一检测工具仍支持 API19，不能据此声称接收器兼容 Android4.4。没有从零重写 AirPlay，也未完成整个 UxPlay C 核心移植。

## 真机剩余项目

本轮无目标盒子连接，模拟器没有 Mac 输入，测试画面由 UI 状态显式打开。因此：实际 Mac 音视频连续性、主观同步改善、HDMI 音量/静音、Allwinner 上的缩放/裁剪、物理遥控器、分辨率重连协商、网络抖动下的音质与十分钟稳定性仍需复测。iPhone/iPad、1440p、其他系统、PIN 和开机启动也没有新增验收结论。

性能优化以代码路径和预算测试为依据，没有声称帧率提升百分比或总延迟达标。若更小音频队列产生断音，应以真实日志和听感继续调整。
