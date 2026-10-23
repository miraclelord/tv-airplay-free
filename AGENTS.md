# AI agents 开发指南

本文件适用于整个仓库。开始前先读 README、docs/ARCHITECTURE.md、docs/BUILDING.md、docs/TESTING.md 和当前任务涉及的源码。按用户授权范围完成实现与适当验证；不要只给计划。更具体的用户要求优先。

## 项目事实与边界

- `receiver`：0.3.0-living-room，applicationId `org.tvairplayfree.receiver`，minSdk/targetSdk 29，compileSdk 35，默认 ARMv7。namespace `dev.imirror.receiver` 与 JNI 导出符号相关，不可仅重命名 Kotlin 包。
- `device-probe`：独立检测 APK，minSdk 19、targetSdk 28，Java 7 源码兼容，无必需原生库。禁止把它的兼容性结论扩展到接收器。
- 实测盒子系统为 API 29，外部型号 Q0102、系统型号 Q6011；MacBook Pro M1，macOS 版本由用户报告为 27.0.1。0.2.1 镜像画面由用户确认；0.3.0 的盒子音画复测尚未完成。
- 协议复用 iMirror 固定提交 `9b52ce6d8bedb80ee557a5114d3cdbee4ab84f00`，不是完整 UxPlay C 移植。先评估成熟实现，避免无依据重写协议。
- 免费、无广告、无统计/上传、无 DRM 绕过。不要添加计费、广告标识、录音、系统悬浮窗或无关权限/SDK。
- 保留 GPLv3、原始文件头、Apple ALAC 等第三方条款；更新 NOTICE、依赖声明及修改清单。商业参考 APK 不可提交或打包。

## 关键源码入口与约束

路径均相对 `receiver/src/main/kotlin/dev/imirror/receiver/`：

| 入口 | 修改时注意 |
|---|---|
| `service/MirrorService.kt`、`airplay/AirPlayReceiver.kt` | 服务命令串行化；绑定成功后再发布发现；退出释放 socket、codec、AudioTrack、组播锁及协程 |
| `airplay/RtspHandler.kt` | 能力声明与真实功能一致；分辨率只影响下次 `/info` 协商；未实现 type 103 明确拒绝 |
| `airplay/handshake/MirrorStreamServer.kt` | 有界视频队列及 TCP 背压，保留启动 IDR 和参考链；不能随意丢编码帧追求低延迟 |
| `airplay/handshake/MirrorCrypto.kt` | 原地转换只用于当前读取器独占缓冲；先完整校验 AVCC，再修改；共享调用用复制版本 |
| `airplay/VideoDecoder.kt` | MediaCodec 与 Surface 生命周期、输入重试、SPS/PPS 规范化；保持已修复的 Allwinner 黑屏路径 |
| `airplay/handshake/AudioStreamServer.kt` | 包长度/采样率校验、PCM 部分写入、播放线程独占 AudioTrack；队列预算不是总延迟 |
| `airplay/PlaybackGain.kt` | 发送端增益 × 接收器本地增益；本地静音不能被发送端覆盖 |
| `ui/StreamingScreen.kt`、`ui/StreamControls.kt` | 缩放保留同一 Surface；焦点留在可见控件；遥控器/触控、返回及自动隐藏；隐藏时停止轮询 |
| `settings/SettingsRepository.kt` | 保留旧配置迁移；处理保存失败；不得吞掉 CancellationException |

`receiver/src/main/cpp/` 保存 JNI、playfair 与 Apple ALAC。修改原生边界必须检查长度、整数溢出、所有权、padding 和释放。不得用 API 21 的原生 MediaCodec 证明 API 19 兼容。`native-smoke` 仅是单独的 API 19 链接验证。

界面使用原生 View/XML，设计规范见 `design-system/tv-airplay-free/MASTER.md`。电视优先，控件可用方向键和确认键完整访问；不引入高频重绘、重模糊、外部字体下载或提高最低 API 的 UI 框架。

## 构建与检查

固定 JDK 17、Gradle Wrapper 8.9、AGP 8.7.3、Kotlin 1.9.23、NDK 23.2.8568313、CMake 3.22.1。Windows 工具目录由 `TV_AIRPLAY_DEV_ROOT` 指定，不修改系统 Java。

```powershell
. ./scripts/env.ps1
./gradlew.bat :receiver:assembleDebug :receiver:lintDebug :receiver:testDebugUnitTest --console=plain
./gradlew.bat :device-probe:assembleDebug :device-probe:lintDebug :device-probe:testDebugUnitTest --console=plain
```

- 修改哪个模块就运行其检查。API 兼容问题不得靠关闭 NewApi/InlinedApi 或只改 minSdk 处理。
- 视频队列、加密/分帧、SPS、音频参数/增益等行为变化需有针对性回归测试；测试不能只复制实现。
- 交付 ARMv7 APK 前运行 `python scripts/verify-receiver.py`；该脚本会干净构建、检查签名/Manifest/ELF，并输出 `reports/receiver/`。模拟器另按 docs/TESTING.md 执行；完整 UI 门槛用 `--require-ui-evidence`，不能把缺少证据写成通过。
- x86_64 只用于模拟器 UI：`-PreceiverAbi=x86_64`。之后必须重新生成默认 ARMv7 APK，不能把测试 ABI 的输出交付盒子。
- 仅改文档可检查链接、命令和源码事实，不必为文字改动重复所有媒体测试。若修复构建脚本，验证新克隆缺少 `apk/`、`reports/` 时仍能工作。
- 日志保留真实命令、退出码与作用范围。UP-TO-DATE、未执行、失败均如实报告。模拟器 UI、主机解码、用户看见画面、用户听见声音是不同层次的证据。

## 交付与仓库卫生

- 不记录或提交会话密钥、配对秘密、媒体内容、私人签名密钥、令牌、用户设备日志、商业 APK、工具链和缓存。需要分享诊断时先检查 IP/SSID 等信息。
- `reports/`、`apk/`、`dist/`、`artifacts/`、`references/` 默认忽略；公共验证摘要写入 docs/VALIDATION.md，截图必须注明设备及测试范围。
- 不声称未测平台可用、硬件加速已证实、音画同步已改善或性能提升百分比。RX/渲染提交/Surface 回调/PCM 计数均不等于用户观感。
- 提交前检查 diff、许可证、忽略规则及新增文件大小。未经用户授权不推送、不发布；获授权后正常推送，保留远程历史，禁止无授权 force push。
- 完成说明列出修改、实际执行检查、产物位置及剩余真机项目。不要把历史证据当成本轮新测试。
