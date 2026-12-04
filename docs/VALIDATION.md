# 当前验证状态

本页记录公开可读的验证摘要，详细构建/设备日志为开发者本地生成文件，默认不进 Git。日期：2026-10-23。当前源码版本：0.3.0-living-room / versionCode 300。

## 已有证据

| 检查 | 结果与边界 |
|---|---|
| 实际盒子检测 | 用户照片：SkyworthDigitalRT / Q6011 / sun50iw9p1，Android10 API29，应用 ABI armeabi-v7a；480p/720p/1080p 本地 H.264 样片均可播放 |
| 0.2.1 镜像 | 用户确认 Mac 镜像已有画面；截图显示 AAC-ELD 流和 PCM 输出，不能单凭计数判定听感或同步 |
| 0.3.0 ARMv7 构建 | 实际执行 assembleDebug、lintDebug、testDebugUnitTest 与 APK/ELF 检查，通过；没有把改 minSdk 当成兼容证明 |
| 接收器主机单元测试 | 272 项，0 失败/错误/跳过；包括加密、分帧、启动 IDR、TCP 回归、几何比例、增益及队列预算 |
| 检测工具测试 | 原有 6 项结果通过；同轮任务部分为 UP-TO-DATE，没有宣称所有检查均重新执行 |
| 原生 UI | API29 x86_64 专用模拟器，同一 instrumentation 流程实际执行 3 次，1080p / 1.3 倍字体 / 720p 均通过；大字体/小视口部分内容通过滚动访问 |
| APK | 旧本地产物签名 v1/v2、独立安装属性、ARMv7 ELF32/JNI 验证通过；不包含录音、计费、广告标识或系统悬浮窗权限 |
| ALAC 主机 | 同一 Apple 核心实际解码 22 包 / 352800 字节，与原创 PCM SHA-256 完全一致；此为既有主机结果，不是新版盒子声音验收 |

UI 截图见[首页](images/home.png)和[面板](images/controls.png)，均由真实模拟器采集。流媒体页面通过测试显式打开，没有接入 Mac 媒体。

原开发机 0.3.0 APK 历史 SHA-256：`af1043b58d8afa42924c538175b3faf44f91e8bc2c5c69655316732345cc65e4`，20,267,161 字节。这是本地交付记录，不是 GitHub 下载承诺，也不是跨机器可复现哈希。当前公共仓库未保存 APK/私人密钥。

## 本次公开仓库整理的回归

为核对新用户的构建路径，从待提交 Git 索引导出一个干净源码副本，初始没有 `local.properties`、`reports/`、`apk/`、参考快照或构建缓存目录。共享使用已安装的 Windows 工具链与外部 Gradle 下载缓存，不声称重新下载验证了所有官方工具包。

- 实际运行 `python scripts/verify-receiver.py`：退出 0，106 个 Gradle 任务中 105 执行、1 个 UP-TO-DATE，接收器 272 项测试通过，Lint 无错误，签名/Manifest/ARMv7 ELF/JNI 检查通过。输出目录自动创建。
- 实际运行 `python scripts/verify.py`：11 个阶段一检查全部符合预期，检测工具 45 个 Gradle 任务全部执行、6 项测试通过。API19 Java/最小 JNI、DEX/v1 签名与三样片主机解码通过；getifaddrs 负向编译按预期退出 1。
- 对同一副本使用 `--inspect-existing-build --require-ui-evidence`：按预期因缺失 UI 证据而退出 1；普通主机验证仍将 UI 状态写为 `NOT_RUN`，没有虚构模拟器通过。
- 文档本地链接、Python 语法、Git 输出排除规则已检查。此前模拟器与盒子证据沿用上表范围；本次没有重新执行 Android UI 或 Mac/盒子音画测试。

本轮只调整文档、Git 分发规则及脚本的新克隆适配，没有修改接收器媒体运行代码。完整本地日志在 `artifacts/public-source-check/`，不上传到公共 Git。

## 镜像断线与重连回归（2026-12-04）

- 主机 TCP 回归覆盖控制连接静默超时、定期 `/feedback` 保持会话、单条流的 TEARDOWN 以及整场结束后第一次重连。测试使用模拟发送端和真实 TCP socket。
- `python scripts/verify-receiver.py --require-ui-evidence` 退出 0。Gradle 106 项任务中 63 项执行、43 项 UP-TO-DATE。接收器 274 项主机测试全部通过，Lint 0 错误、53 条警告。最终 APK 通过 Manifest、ARMv7 ELF/JNI 和 v1/v2 签名检查。
- API 29 x86_64 专用模拟器的 1080p、1.3 倍字体、720p 三组原生 UI 测试通过。真机 Mac 离开 Wi-Fi 后的画面退出、首次重连与音画仍待验收。

## 未验证及限制

- 0.3.0 尚未在目标盒子上完成 Mac 音视频连续性、听感、同步、性能及物理遥控器复测。
- iPhone/iPad、1440p、其他厂商/系统/ABI、PIN、开机启动及 macOS/Linux 主机构建没有本项目新增验收结论。
- API19 只适用于检测工具与最小 JNI 验证；接收器最低 API29。
- 缓冲音频 type103 未实现，受保护内容不支持，音画精确同步及固定帧率/延迟无保证。
- 视频减少复制、UI/日志降频和音频队列预算有源码与主机测试依据，尚无同条件真机性能增益数据。较小音频队列在网络抖动时可能断音。
- 正常构建可复现流程，不等于已验证字节级 APK 可复现；新机器的 debug 证书也可能不同。

重新验证时遵循[测试指南](TESTING.md)，记录真实命令、退出码、版本及未执行项目。历史阶段报告保留用于追溯，其中 `reports/`、`apk/`、`dist/` 路径均指原开发机本地产物；以本页和当前指南确定公共仓库的实际使用方式。
