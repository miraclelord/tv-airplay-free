"""Package corresponding source and final evidence, keeping the commercial APK out."""
import collections
import hashlib
import json
from pathlib import Path
import shutil
import xml.etree.ElementTree as ET
import zipfile

ROOT = Path(__file__).resolve().parents[1]


def sha(path):
    return hashlib.sha256(path.read_bytes()).hexdigest()


def main():
    upstream = ROOT / 'references/iMirror'
    if not (upstream / 'app/src/main/AndroidManifest.xml').is_file():
        raise RuntimeError('Missing pinned iMirror reference snapshot; see docs/TESTING.md. Refusing incorrect provenance.')
    reports = ROOT / 'reports/receiver'
    info = json.loads((reports / 'apk-structure.json').read_text(encoding='utf-8'))
    version = info['versionName']
    assert sha(ROOT / 'apk/tv-airplay-free-receiver-debug.apk') == info['sha256']
    versioned_apk = ROOT / f'apk/tv-airplay-free-{version}.apk'
    shutil.copyfile(ROOT / 'apk/tv-airplay-free-receiver-debug.apk', versioned_apk)
    assert sha(versioned_apk) == info['sha256']
    versioned_apk.with_suffix('.apk.sha256').write_text(info['sha256'] + '  ' + versioned_apk.name + '\n', encoding='utf-8')
    checks = json.loads((reports / 'verification.json').read_text(encoding='utf-8'))
    assert all(x['passed'] for x in checks)
    host = json.loads((reports / 'native-alac-host-result.json').read_text(encoding='utf-8'))
    assert host['exactOriginalPcmMatch']
    lint = collections.Counter(x.get('severity') for x in ET.parse(reports / 'lint-results-debug.xml').getroot().findall('issue'))
    assert lint.get('Error', 0) == 0
    provenance = []
    for source in sorted((ROOT / 'receiver/src').rglob('*')):
        if not source.is_file(): continue
        relative = source.relative_to(ROOT / 'receiver/src')
        original = ROOT / 'references/iMirror/app/src' / relative
        status = 'added' if not original.exists() else 'unchanged' if sha(source) == sha(original) else 'modified'
        provenance.append(dict(file='receiver/src/' + relative.as_posix(), status=status,
                               sha256=sha(source), upstreamSha256=sha(original) if original.exists() else None))
    (reports / 'source-provenance.json').write_text(json.dumps(dict(
        upstream='https://github.com/prat3ik/iMirror', commit='9b52ce6d8bedb80ee557a5114d3cdbee4ab84f00',
        modificationDate='2026-10-23', files=provenance), indent=2), encoding='utf-8')
    changes = '''# TV AirPlay Free: modifications to iMirror

Upstream: prat3ik/iMirror commit 9b52ce6d8bedb80ee557a5114d3cdbee4ab84f00. Modification date: 2026-10-23.
Original license and NOTICE are retained in receiver/LICENSE and receiver/UPSTREAM-NOTICE.md.

This receiver is a GPLv3 derivative. Original Apple ALAC/PhairPlay/other third-party terms remain attached to their source.

- Added a receiver module with its own application ID, API 29 target, ARMv7 APK, fixed NDK r23c and CMake; no Cast SDK/ads/billing/analytics.
- Connected the existing H.264 MediaCodec/SurfaceView and AAC-ELD/AAC-LC/ALAC AudioTrack paths; audio on by default, conservative 1080p30 hint.
- Modified RTSP startup so discovery follows a successful bind; added name propagation and actual registered name in the UI.
- Modified video configuration parsing and codec release; 0.2.1 normalizes Annex-B parameter sets, removes SPS emulation prevention for parsing and uses plain codec configuration.
- 0.2.1 preserves the only startup IDR and its reference frames with bounded TCP backpressure, retries codec input without dropping, and terminates prolonged stalls explicitly.
- Added separate RX/codec-input/output/render-submit/Surface callback diagnostics and previous-session counters; Surface availability is volatile and validated.
- Modified audio parameter validation, PCM partial writes, native bounds/input padding, RTP socket fallback and PCM counters.
- Rejects unimplemented type 103 instead of accepting and dropping audio. Protected-content/DRM bypass is not added.
- Added Chinese controls, local bounded diagnostic logs, manual document export, AAC and native ALAC self-tests with exact PCM hash.
- 0.3.0 adds native TV home/settings styling and in-window D-pad/touch controls for persisted resolution, five aspect modes, local gain/mute, debug visibility, collapse and disconnect.
- 0.3.0 makes next-session /info sizing live without restarting the current mirror; old high-resolution preferences migrate. Local gain is multiplied by sender gain and applied only by the playback thread.
- 0.3.0 converts validated AVCC in the reader-owned decrypted buffer, reuses video output info, limits normal logging and stops hidden UI polling.
- 0.3.0 replaces the fixed 96-packet audio queue with a packet-duration budget; adds queue-time/drop diagnostics. TV screen takes focus when shown; overlay subscriptions cancel on unbind.
- Added real API29 x86_64 UI instrumentation, screenshots and source-fingerprint evidence for 1080p, large text and 720p. This is not a target ARMv7/Mac playback test.
- Serialized service commands, reset stream counters after session teardown, kept the screen awake while displaying media.
- Modified RTSP header handling/blank-line parsing and provider-independent RSA test key extraction.
- Updated inherited stale tests for serialized mDNS callbacks and the new default name; added framing, parameter, PCM, avcC and real host TCP regression tests.

Full file-level classification and hashes: reports/receiver/source-provenance.json. Decoder core source under src/main/cpp/alac remains unchanged; the JNI bridge is modified.

## Added or modified files

'''
    changes += ''.join('- `' + x['file'] + '` — ' + x['status'] + '\n' for x in provenance if x['status'] != 'unchanged')
    (ROOT / 'receiver/UPSTREAM-CHANGES.md').write_text(changes, encoding='utf-8')
    ui = [json.loads((reports / ('ui/result-'+profile+'.json')).read_text(encoding='utf-8'))
          for profile in ['1080p','large-text','720p']]
    assert all(record['passed'] for record in ui)
    summary = f'''# Mac 接收器开发与构建结果

版本：{version}；versionCode：{info['versionCode']}；日期：2026-10-23。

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
| 接收器主机测试 | {info['hostTests']['tests']} 项，0 失败、0 错误、0 跳过；覆盖关键帧启动、加密/AVCC、零额外帧复制、比例几何、音量组合、音频预算及实际 TCP /info 更新 |
| 检测工具 | 原有 6 项结果保持通过；同轮构建与 Lint 任务通过，未变更的任务可为 UP-TO-DATE |
| Lint | 0 错误，{lint.get('Warning', 0)} 条警告；保留完整清单，没有关闭 NewApi/InlinedApi |
| 真实 Android UI | 同一条原生 instrumentation 流程在 API29 x86_64 模拟器执行 3 次：1920×1080、1.3 倍字体、1280×720，均通过 |
| UI 范围 | 首页/设置页、返回、确认唤出、焦点约束、音量与静音保存、调试、720p 选择、4:3 选择、点击/下拉、15s 自动隐藏及 Surface 同一性 |
| 实际截图 | `reports/receiver/ui/screenshots-1080p/`、`screenshots-large-text/`、`screenshots-720p/`；小视口通过滚动访问长内容 |
| UI 源码关联 | 三次运行的源码指纹与最终 receiver/src 一致，构建脚本强制核查；x86_64 APK 仅用于 UI 验证，不作为用户交付 APK |
| 签名/二进制 | 独立 APK、v1/v2 验证通过、与旧版证书一致；原生库均为 ARMv7 ELF32，JNI 符号和动态依赖检查通过 |
| 权限/依赖 | 无收费、广告标识、录音和系统悬浮窗权限；运行时仍是固定的 63 个组件，测试 runner 仅在测试 APK 中 |
| ALAC 既有证据 | 本轮没有修改 Apple ALAC C++ 核心；保留先前主机真实解码 {host['decodedPackets']} 包/{host['pcmBytes']:,} 字节、与原创 PCM 哈希完全相同的结果，不将其冒充本轮盒子声音测试 |

辅助测试环境通过官方 SDK Manager 安装 Android Emulator 37.2.12、AOSP API29 x86_64 系统镜像 revision 8，AVD 和缓存放 E 盘，WHPX 可用。使用专用无窗口模拟器，测试完成后已停止。可用 `scripts/verify-ui-emulator.py` 重跑；需先启动命名为 tv-airplay-api29 的专用 AVD。

早期 UI 测试暴露混合输入/隐藏首页焦点的边界，已明确电视遥控器模式、进入投屏时接收焦点并重跑。单元测试编译曾缺少 assertSame 导入，已修正；历史失败日志保留，最终完整检查为准。没有把迭代失败隐藏为成功。

## 交付及兼容范围

- `apk/tv-airplay-free-{version}.apk` 和 `apk/tv-airplay-free-receiver-debug.apk`：{info['bytes']:,} 字节，内容相同。
- SHA-256：`{info['sha256']}`。
- `dist/tv-airplay-free-{version}-source.zip`：完整对应源码、许可证、脚本和证据；不含商业 AirScreen APK、密钥或 Android 工具链。
- GPLv3，继续保留 iMirror 固定提交、Apple ALAC、playfair 和其他依赖署名；逐文件修改见 `receiver/UPSTREAM-CHANGES.md` 及 `source-provenance.json`。

新接收器 minSdk/targetSdk 仍为 29，compileSdk 35，只交付 armeabi-v7a。阶段一检测工具仍支持 API19，不能据此声称接收器兼容 Android4.4。没有从零重写 AirPlay，也未完成整个 UxPlay C 核心移植。

## 真机剩余项目

本轮无目标盒子连接，模拟器没有 Mac 输入，测试画面由 UI 状态显式打开。因此：实际 Mac 音视频连续性、主观同步改善、HDMI 音量/静音、Allwinner 上的缩放/裁剪、物理遥控器、分辨率重连协商、网络抖动下的音质与十分钟稳定性仍需复测。iPhone/iPad、1440p、其他系统、PIN 和开机启动也没有新增验收结论。

性能优化以代码路径和预算测试为依据，没有声称帧率提升百分比或总延迟达标。若更小音频队列产生断音，应以真实日志和听感继续调整。
'''
    (ROOT / 'docs/Mac接收器开发与构建结果.md').write_text(summary, encoding='utf-8')
    notice = ROOT / 'apk/tv-airplay-free-receiver-NOTICES.txt'
    notice.write_text((ROOT / 'receiver/src/main/assets/OPEN_SOURCE_NOTICES.txt').read_text(encoding='utf-8') + '\n\nNDK runtime notices\n' +
                      (ROOT / 'receiver/src/main/assets/NDK-NOTICE.txt').read_text(encoding='utf-8'), encoding='utf-8')
    dist = ROOT / 'dist'
    dist.mkdir(exist_ok=True)
    archive = dist / f'tv-airplay-free-{version}-source.zip'
    exclude = {'.git', '.gradle', '.idea', '.cxx', '.kotlin', '.zig-cache', 'build', '__pycache__', 'references', 'apk', 'dist', 'artifacts'}
    with zipfile.ZipFile(archive, 'w', zipfile.ZIP_DEFLATED) as bundle:
        for file in sorted(ROOT.rglob('*')):
            relative = file.relative_to(ROOT)
            if not file.is_file() or any(x in exclude for x in relative.parts): continue
            if file.name in {'local.properties', 'environment-install.log'} or file.suffix in {'.pyc', '.keystore', '.jks'}: continue
            bundle.write(file, relative.as_posix())
    archive.with_suffix('.zip.sha256').write_text(sha(archive) + '  ' + archive.name + '\n', encoding='utf-8')
    with zipfile.ZipFile(archive) as bundle:
        assert bundle.testzip() is None
        assert 'receiver/src/main/cpp/alac/ALACDecoder.cpp' in bundle.namelist()
        assert 'receiver/src/main/kotlin/dev/imirror/receiver/airplay/handshake/AudioStreamServer.kt' in bundle.namelist()
        assert 'receiver/UPSTREAM-NOTICE.md' in bundle.namelist()
    print('APK SHA256:', info['sha256'])
    print('Source:', archive, archive.stat().st_size, 'bytes')
    print('Unit tests:', info['hostTests']['tests'], '; native host PCM:', host['pcmBytes'])


if __name__ == '__main__':
    main()
