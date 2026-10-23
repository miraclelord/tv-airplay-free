# TV AirPlay Free

免费、无广告、开源的 Android TV AirPlay 接收器。通过局域网接收 Apple 设备原生镜像的 H.264 视频和实时音频，安装形式是普通 APK，无需账号、Google Play 服务或 root。

当前版本 **0.3.0-living-room**：基于固定版本的 [iMirror](https://github.com/prat3ik/iMirror/tree/9b52ce6d8bedb80ee557a5114d3cdbee4ab84f00) 改造，视频走 MediaCodec → SurfaceView，AAC/ALAC 音频走 AudioTrack。没有从零重写 AirPlay 协议，也没有完成整个 UxPlay C 核心移植。没有广告、计费、统计、日志上传或 DRM 绕过功能。

## 系统要求与验证范围

| 模块 | 用途 | 最低系统 | 默认 APK ABI |
|---|---|---|---|
| `receiver` | 实际镜像接收器 | Android 10 / API 29 | `armeabi-v7a` |
| `device-probe` | 系统、网络、H.264 样片检测 | Android 4.4 / API 19 | 无必需原生库 |

目标盒子外部型号为腾讯极光 Q0102，检测时系统报告 Q6011、Android 10 / API 29、ARMv7 应用 ABI，使用 `OMX.allwinner.video.decoder.avc`。**检测工具支持 Android 4.4，不代表接收器支持 Android 4.4。** 其他系统版本、ABI 和厂商设备需要单独测试。

用户已确认 **0.2.1** 在目标盒子上显示 Mac 镜像。0.3.0 已通过 ARMv7 编译、272 项接收器主机测试和 API 29 x86_64 模拟器的三组原生 UI 测试；新版盒子音画、物理遥控器及长时间稳定性仍需复测。iPhone/iPad 属于协议兼容目标，尚无本项目真机验收结论。详见[验证状态](docs/VALIDATION.md)。

## 界面与操作

![等待连接界面](docs/images/home.png)

以上为 API 29 模拟器实际截图，不是盒子镜像验收照片。投屏时可按遥控器 **确认 / 向下 / 菜单**，或在接收器画面点击、下拉，打开应用内控制面板：

- 提示分辨率：720p / 1080p / 1440p（实验性），Mac **断开重连**后协商。
- 画面比例：适应、拉伸、裁剪、16:9、4:3，即时调整。
- 接收器音量、独立静音、调试信息、收起面板、结束投屏。

无需系统悬浮窗权限；Mac 画面中的点击不会变成盒子上的操作。完整说明见[安装与使用](docs/USAGE.md)。

## 从源码构建

Windows 已提供固定版本工具安装脚本。需要 Git、Python 3.11+，首次安装和构建需要联网，并接受 Android SDK 的许可条款。建议使用独立工具目录：

```powershell
git clone --branch master https://github.com/miraclelord/tv-airplay-free.git
cd tv-airplay-free
$env:TV_AIRPLAY_DEV_ROOT = 'E:\android-dev'
python scripts/install-environment.py
. ./scripts/env.ps1
./gradlew.bat :receiver:assembleDebug :receiver:lintDebug :receiver:testDebugUnitTest --console=plain
```

输出：`receiver/build/outputs/apk/debug/receiver-debug.apk`。复制到 U 盘即可安装。Git 仓库保存源码及原创测试素材，不保存 APK、Android SDK、私人签名密钥或商业参考软件；不能假定克隆后已有 `apk/` 文件。

[完整构建指南](docs/BUILDING.md)覆盖已有 SDK、Android Studio、检测工具、签名、校验和及 macOS/Linux 的手动配置边界。

## 用 Mac 投屏

1. U 盘安装自己构建的接收器，打开 **TV AirPlay Free**，确认服务正在等待连接。
2. Mac 与盒子使用同一路由器。Mac Wi-Fi、盒子有线可以，但网络需允许组播和设备互访；访客隔离网络不可据此推断可用。
3. Mac“控制中心 → 屏幕镜像”，选择接收器显示的实际名称。
4. 用普通本地视频确认画面和声音。遇到问题打开“诊断与声音自检”，手动导出日志。

实时 AAC/ALAC 路径已接入，缓冲音频 type 103 尚不支持；不承诺受保护内容、精确音画同步、固定帧率或端到端延迟。更多排查见[使用指南](docs/USAGE.md)。

## 开发文档

| 文档 | 内容 |
|---|---|
| [AGENTS.md](AGENTS.md) | AI agents 开发边界、源码入口、必要检查与交付规则 |
| [CONTRIBUTING.md](CONTRIBUTING.md) | 人工贡献、修改与提交约定 |
| [构建指南](docs/BUILDING.md) | 环境安装、Gradle 命令、APK 输出、签名 |
| [使用指南](docs/USAGE.md) | U 盘安装、Mac 镜像、控制面板、检测工具、排查 |
| [架构说明](docs/ARCHITECTURE.md) | 发现、握手、视频、音频、线程和生命周期 |
| [测试指南](docs/TESTING.md) | 主机、原生、模拟器、盒子测试与结果解释 |
| [验证状态](docs/VALIDATION.md) | 已完成检查、已知限制及未验证项目 |
| [阶段一审计](docs/阶段一技术可行性报告.md) | 三个参考项目及 API 19 可行性分析，属于历史阶段记录 |

`reports/` 是各开发者本地生成的证据目录，默认不提交；历史报告中的本机路径和 APK 哈希不是公共下载地址。公开摘要见验证状态文档。

## 许可证与来源

项目采用 [GPL-3.0-only](LICENSE)，第三方文件保留各自条款。参见 [NOTICE.md](NOTICE.md)、[上游原始声明](receiver/UPSTREAM-NOTICE.md)、[修改清单](receiver/UPSTREAM-CHANGES.md)及[运行时依赖声明](receiver/THIRD_PARTY_DEPENDENCIES.md)。原创测试视频、测试音和声明中的原创图形采用 CC0-1.0。

发布修改后的 APK 时，同时提供对应版本的完整源码、构建说明和许可证。商业 AirScreen 仅用于用户兼容性对照，没有提取其代码或素材，也不随本仓库分发。AirPlay 等商标归各自所有者，本项目与 Apple、腾讯无隶属关系。
