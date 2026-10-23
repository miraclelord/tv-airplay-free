"""Package verified source and write the human-readable evidence index."""
import hashlib
import json
from pathlib import Path
import shutil
import xml.etree.ElementTree as ET
import zipfile

ROOT = Path(__file__).resolve().parents[1]


def main():
    reports = ROOT / 'reports'
    checks = json.loads((reports / 'verification.json').read_text(encoding='utf-8'))
    assert len(checks) == 11 and all(x['passed'] for x in checks)
    apk = json.loads((reports / 'apk-structure.json').read_text(encoding='utf-8'))
    actual = hashlib.sha256((ROOT / 'apk/device-probe-debug.apk').read_bytes()).hexdigest()
    assert actual == apk['sha256']
    tests = ROOT / 'device-probe/build/test-results/testDebugUnitTest/TEST-org.tvairplayfree.deviceprobe.ReportTest.xml'
    suite = ET.parse(tests).getroot()
    assert suite.attrib['failures'] == '0' and suite.attrib['errors'] == '0'
    shutil.copyfile(tests, reports / 'unit-tests.xml')
    for suffix in ['txt', 'xml', 'html']:
        shutil.copyfile(ROOT / ('device-probe/build/reports/lint-results-debug.' + suffix),
                        reports / ('lint-results-debug.' + suffix))
    native = ROOT / 'artifacts/native-smoke/armeabi-v7a/libapi19_probe.so'
    native.parent.mkdir(parents=True, exist_ok=True)
    shutil.copyfile(ROOT / 'native-smoke/build/libapi19_probe.so', native)
    native.with_suffix('.so.sha256').write_text(hashlib.sha256(native.read_bytes()).hexdigest() + '  ' + native.name + '\n')
    body = f'''# 阶段一构建与验证结果

## 交付状态

设备检测 APK **已实际编译并完成主机验证**；接收器协议尚未移植，Q0102 与 Apple 发送端尚未接入测试。构建与报告日期：2026-10-23（Asia/Shanghai）。

- APK：`apk/device-probe-debug.apk`，{apk['bytes']:,} 字节（约 {apk['bytes']/1024/1024:.2f} MiB）。
- SHA-256：`{apk['sha256']}`。
- minSdk 19 / targetSdk 28 / compileSdk 35，包名 `org.tvairplayfree.deviceprobe`，版本 0.1.0。
- 普通独立 APK，不是 App Bundle 或 split APK；没有必需 ABI 或打包的 `.so`；DEX 035。
- Android debug 签名，v1 与 v2 均通过校验；可用于 U 盘测试安装。稳定发布签名与公开发布不在阶段一。

## 自动检查

| 检查 | 实际结果 | 证据 |
|---|---|---|
| Gradle clean + assembleDebug | 通过，实际重新编译与打包 | `reports/gradle-build.log` |
| lintDebug | 0 errors，1 warning；NewApi/InlinedApi 未关闭 | `reports/lint-results-debug.txt` |
| 报告单元测试 | {suite.attrib['tests']} 项通过，0 failures / 0 errors / 0 skipped | `reports/unit-tests.xml` |
| API 19 核心 Java 编译 | Report、DeviceCollector、DecodeRunner 对 API 19 android.jar 编译通过 | `reports/api19-java-compile.log` |
| APK 签名 | min-sdk-version 19 验证通过，v1=true，v2=true | `reports/apk-signature.log` |
| APK 结构、样片哈希 | Manifest、DEX、独立 APK、无原生库及样片哈希检查通过 | `reports/apk-structure.json` |
| API 19 ARMv7 JNI | C/C++ 重新编译、链接、ELF32/ARM 与导入符号检查通过 | `reports/native-build.log` |
| API 24 函数负向测试 | API 19 编译 getifaddrs/freeifaddrs 实际退出 1，符合预期 | `reports/getifaddrs-api19-negative.log` |
| 主机 H.264 样片解码 | 三个样片均完成 90 帧、3 秒、无音频 | `reports/host-sample-*.log` |
| ADB 设备清单 | 命令成功，无连接设备；不是设备运行测试成功 | `reports/adb-devices.log` |

Lint 的唯一警告是 Manifest 的 `android:banner` 从 API 21 起有效；API 19 忽略该属性，普通 LAUNCHER 入口保留。没有抑制兼容性错误。仅对本地侧载用途关闭了 OldTargetApi/ExpiredTargetSdkVersion 策略提示。

apksigner 另提示 `META-INF/com/android/build/gradle/app-metadata.properties` 不受 v1 JAR 签名保护；这是构建工具元数据，v1 与 v2 的整体校验结果均通过，不把这条提示隐去。

JNI 库的依赖为 liblog/libm/libdl/libc，无 mediandk、无 libc++_shared；使用 NDK r23c、API 19、armeabi-v7a、NEON=FALSE，`--no-undefined` 链接。产物见 `artifacts/native-smoke/armeabi-v7a/`。**没有在设备上加载此库，也没有编译完整 UxPlay 协议核心。**

JSON 编码测试覆盖特殊字符、控制字符、非有限数、错误位置、未执行状态、自动结果与观看结果的独立性，以及首次运行替换待测记录。

## 已安装环境

位置：`E:\\lord\\android-dev`。

- Android Studio Rabbit 1 / 2026.2.1，官方 Windows ZIP（2026.2.1.8）；官方 SHA-256 校验通过。
- Eclipse Temurin JDK 17.0.20.1+1，独立安装，未修改原有系统 JDK 21。
- Gradle 8.9、AGP 8.7.3、SDK platforms 19 / 35、Build Tools 35.0.0。
- NDK 23.2.8568313 / r23c、CMake 3.22.1、SDK 命令行工具 19.0、platform-tools 37.0.1。
- Gradle/IDE 缓存、临时文件和下载均指定到 E 盘；IDE 工程 Gradle JVM 固定 JDK 17。尚未启动图形 IDE 做交互验证，命令行构建已验证。
- 官方归档 URL、校验值及本地位置：`reports/environment-install.json`；可重装锁文件：`scripts/toolchain-lock.json`；SDK 清单：`reports/sdk-installed.log`。
- 采用官方 ZIP 解压安装。NDK/CMake/命令行工具的本地 package.xml 根据实际 source.properties 注册，便于 sdkmanager 显示和使用。
- 初始 Gradle 下载未使用 Windows 代理，已中止并保留初始日志；专用 Gradle home 配置现有 Windows 代理后，完整构建通过。未修改系统代理或全局 Java。

## 仍未验证

没有连接 Q0102，也没有运行模拟器，因此没有设备安装、启动、Dalvik 验证、遥控器操作、真实 MediaCodec/Surface、存储导出或网络多播测试结果。Android 4.4 兼容性目前的证据限于 API 19 核心编译、Lint、签名/DEX 检查及原生交叉编译，**不能标注真机兼容已通过**。

镜像发现、配对、H.264 网络流、Mac/iPhone/iPad 互操作、音频与断线恢复均未实现/未验证。下一步按 `docs/真机测试清单.md` 安装并反馈报告。
'''
    (ROOT / 'docs/构建与验证结果.md').write_text(body, encoding='utf-8')
    source_paths = []
    for path in ROOT.rglob('*'):
        if not path.is_file():
            continue
        relative = path.relative_to(ROOT)
        if any(part in {'.git', '.gradle', '.idea', 'build', '__pycache__', 'references', 'apk', 'artifacts', 'dist'} for part in relative.parts):
            continue
        if relative.name in {'local.properties', 'environment-install.log'} or path.suffix in {'.pyc', '.keystore', '.jks'}:
            continue
        source_paths.append(relative)
    dist = ROOT / 'dist'
    dist.mkdir(exist_ok=True)
    archive = dist / 'tv-airplay-free-stage1-source.zip'
    with zipfile.ZipFile(archive, 'w', zipfile.ZIP_DEFLATED) as bundle:
        for relative in sorted(source_paths):
            bundle.write(ROOT / relative, relative.as_posix())
    archive.with_suffix('.zip.sha256').write_text(hashlib.sha256(archive.read_bytes()).hexdigest() + '  ' + archive.name + '\n')
    with zipfile.ZipFile(archive) as bundle:
        assert bundle.testzip() is None
        for required in ['README.md', 'LICENSE', 'gradlew.bat', 'gradle/wrapper/gradle-wrapper.jar',
                         'device-probe/src/main/java/org/tvairplayfree/deviceprobe/MainActivity.java',
                         'docs/构建与验证结果.md']:
            assert required in bundle.namelist()
    print('Source archive:', archive, archive.stat().st_size, 'bytes')
    print('APK SHA256:', actual)


if __name__ == '__main__':
    main()
