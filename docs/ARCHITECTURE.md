# 架构与源码地图

主接收器从 iMirror `9b52ce6d8bedb80ee557a5114d3cdbee4ab84f00` 派生，使用 Kotlin/Java Android 接口与 C/C++ JNI。固定上游、许可证和修改说明见根 NOTICE 及 `receiver/UPSTREAM-*`。完整 UxPlay C 协议核心未移植；阶段一的 API 19 移植研究保留为历史分析，不代表当前接收器的最低版本。

## 模块

| 目录 | 职责 |
|---|---|
| `receiver/` | API 29 接收器、协议、服务、UI、JNI、单元和 Android UI 测试 |
| `device-probe/` | API 19 起的系统/网络/MediaCodec 枚举、本地解码测试、TXT/JSON 报告 |
| `native-smoke/` | 独立 API 19 ARMv7 JNI 编译/符号检查，不链接进接收器或检测 APK |
| `native-tests/` | 在主机编译相同 Apple ALAC 核心，逐字节对照原创 PCM |
| `scripts/` | 工具链锁定、构建、验证、素材生成及本地交付脚本 |
| `third-party-licenses/` | 原始和运行时依赖许可证、NDK 声明 |
| `design-system/` | 原生电视布局、配色、焦点与交互规范 |

## 会话与数据流

```mermaid
flowchart LR
  Sender[Mac / Apple 发送端] --> Discovery[mDNS 服务发现]
  Sender --> RTSP[RTSP 握手与会话]
  RTSP --> Video[镜像 TCP / 解密 / H.264 分帧]
  Video --> Queue[有界队列与背压]
  Queue --> Codec[Java MediaCodec]
  Codec --> Surface[SurfaceView]
  RTSP --> Audio[实时音频 / 参数校验 / 解密]
  Audio --> Decode[AAC MediaCodec / ALAC JNI]
  Decode --> Track[AudioTrack 与本地增益]
  UI[原生控件与设置] --> RTSP
  UI --> Surface
  UI --> Track
```

`MirrorService` 管理接收生命周期和串行命令，`AirPlayReceiver` 组合发现、RTSP、音视频服务器。监听 socket 绑定成功后才发布服务，UI 显示实际注册名。`RtspHandler` 处理能力查询、连接和会话；未实现能力不能只靠声明位开启。type 103 缓冲音频当前明确拒绝。

镜像 SETUP 后，RTSP 控制连接连续 15 秒没有收到数据时结束会话。正常连接时 Mac 会定期发送 `/feedback`，静止画面也可保持连接。整场镜像的 TEARDOWN 回复后关闭旧控制连接，单条流的 TEARDOWN 保留其余流。会话清理释放媒体与相关 socket，mDNS 持续发布。

相关源文件位于 `receiver/src/main/kotlin/dev/imirror/receiver/`。发布 applicationId 为 `org.tvairplayfree.receiver`，源码 namespace 保留 `dev.imirror.receiver`；JNI 中存在对应导出名，修改包名必须同步验证原生符号。

## 视频

`handshake/MirrorStreamServer.kt` 收取并解密镜像包，检查包大小及分帧，将配置和帧交给解码器。`MirrorCrypto.kt` 的 AVCC → Annex B 路径先校验后转换；只有读取器独占的解密缓冲可以原地修改，其他调用保留复制语义。

视频有界队列保持编码顺序，以 TCP 背压保护启动 IDR 和后续参考链。丢失唯一 IDR 后即使继续收到帧也可能长期黑屏，因此不能随意采用“队列满丢最老编码帧”的策略。输入忙时重试同一帧，持续阻塞需明确结束，不静默丢失。

`VideoDecoder.kt` 使用系统 MediaCodec 与 Surface，规范化 SPS/PPS、处理输出格式与释放。Allwinner 黑屏修复还涉及保守 codec 配置、SPS 解析去转义和首帧队列，详见[修复记录](黑屏排查与修复-0.2.1.md)。不能无真机证据重新加入优先级/低延迟提示。

本地比例通过 `VideoViewport` 与 `StreamingScreen` 调整，保留同一 Surface，不重启解码器。提示分辨率更新下次 `/info`；发送端重连后决定实际编码尺寸。输入帧率、codec 输出、渲染提交、Surface 回调分别统计，均不能代替目视验收。

## 音频

实时流由 `AudioStreamServer` 接收和校验。AAC 使用系统 MediaCodec，ALAC 通过 JNI 调用保留原始许可的 Apple 核心，PCM 交给 AudioTrack。原生桥负责输入边界和 bit reader padding；核心位于 `src/main/cpp/alac`，主机测试不等于 Android JNI 或扬声器测试。

编码包队列按采样率和每包采样数计算约 250 ms 的积压预算，上限/下限受包数限制，溢出时丢最旧包。预算不是总延迟，过小可能在抖动下断音。实际音画同步仍需真机衡量。

AudioTrack 增益在播放线程更新，发送增益与本地增益相乘；本地静音独立保存，不能被发送端音量事件取消。PCM 部分写入需继续处理，累计字节不证明实际出声。

## UI、设置与生命周期

`MainActivity` 管导航，`HomeFragment` 显示服务状态/网络/连接引导，`StreamingScreen` 持有视频 Surface 和可选 HUD，`StreamControls` 是窗口内面板，不使用系统悬浮窗。遥控器焦点必须留在当前可见控件，进入投屏时明确请求焦点，返回与大字体/滚动都需回归。

DataStore 设置由 `SettingsRepository` 管理，包含旧版高分辨率设置迁移。比例、增益和调试可即时应用，分辨率影响下一次协商；服务启停不能由普通展示设置引发。UI 解绑取消观察任务，隐藏时停止轮询，避免重复订阅/高频日志。

服务停止和异常退出释放网络、编解码、AudioTrack、Surface 关联、线程/协程和组播锁；CancellationException 继续传播。背景/回调共享字段要有明确线程可见性，解密缓冲所有权不能跨异步消费者随意复用。

诊断保留本地限量日志及上次会话计数，用户手动通过 SAF 导出。禁止加入会话秘密或原始媒体转储，禁止自动上传。普通镜像握手组件的复用不表示支持受保护内容。
