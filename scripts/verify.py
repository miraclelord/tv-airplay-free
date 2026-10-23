"""Compile and verify stage one; every subprocess exit is retained in JSON and logs."""
import hashlib
import json
import os
from pathlib import Path
import shutil
import subprocess
import time
import zipfile

ROOT = Path(__file__).resolve().parents[1]
DEV = Path(os.environ.get('TV_AIRPLAY_DEV_ROOT', r'E:\lord\android-dev'))
SDK = DEV / 'sdk'
REPORTS = ROOT / 'reports'
ENV = os.environ.copy()
ENV.update(JAVA_HOME=str(DEV / 'jdk-17'), ANDROID_HOME=str(SDK),
           ANDROID_USER_HOME=str(DEV / 'android-user'), GRADLE_USER_HOME=str(DEV / 'gradle-cache'),
           TEMP=str(DEV / 'temp'), TMP=str(DEV / 'temp'))
ENV['PATH'] = str(DEV / 'jdk-17/bin') + os.pathsep + ENV['PATH']
RESULTS = []


def run(name, command, expect_failure=False):
    started = time.time()
    log = REPORTS / (name + '.log')
    with log.open('w', encoding='utf-8') as stream:
        stream.write('COMMAND ' + subprocess.list2cmdline([str(x) for x in command]) + '\n')
        stream.flush()
        result = subprocess.run([str(x) for x in command], cwd=ROOT, env=ENV,
                                stdout=stream, stderr=subprocess.STDOUT)
        stream.write('\nEXIT: ' + str(result.returncode) + '\n')
    passed = (result.returncode != 0) if expect_failure else (result.returncode == 0)
    RESULTS.append(dict(check=name, command=[str(x) for x in command], exitCode=result.returncode,
                        expectedFailure=expect_failure, passed=passed,
                        elapsedSeconds=round(time.time() - started, 2), log=str(log.relative_to(ROOT))))
    (REPORTS / 'verification.json').write_text(json.dumps(RESULTS, indent=2), encoding='utf-8')
    print(name, 'PASS' if passed else 'FAIL', 'exit', result.returncode, flush=True)
    if not passed:
        raise RuntimeError('Verification failed: ' + name + '; see ' + str(log))


def main():
    REPORTS.mkdir(exist_ok=True)
    (ROOT / 'apk').mkdir(exist_ok=True)
    assert (ROOT / 'device-probe/build').resolve().is_relative_to(ROOT)
    run('gradle-build', [ROOT / 'gradlew.bat', ':device-probe:clean', ':device-probe:assembleDebug', ':device-probe:lintDebug',
                         ':device-probe:testDebugUnitTest', '--console=plain'])
    apk = ROOT / 'apk/device-probe-debug.apk'
    shutil.copyfile(ROOT / 'device-probe/build/outputs/apk/debug/device-probe-debug.apk', apk)
    checksum = hashlib.sha256(apk.read_bytes()).hexdigest()
    apk.with_suffix('.apk.sha256').write_text(checksum + '  ' + apk.name + '\n', encoding='utf-8')
    run('apk-badging', [SDK / 'build-tools/35.0.0/aapt.exe', 'dump', 'badging', apk])
    run('apk-signature', [SDK / 'build-tools/35.0.0/apksigner.bat', 'verify', '--verbose', '--print-certs',
                          '--min-sdk-version', '19', apk])
    badging = (REPORTS / 'apk-badging.log').read_text(encoding='utf-8')
    signatures = (REPORTS / 'apk-signature.log').read_text(encoding='utf-8')
    assert "sdkVersion:'19'" in badging and "targetSdkVersion:'28'" in badging
    assert 'Verified using v1 scheme (JAR signing): true' in signatures
    with zipfile.ZipFile(apk) as bundle:
        dex = bundle.read('classes.dex')
        assert dex[:8] == b'dex\n035\0', repr(dex[:8])
        assert not any(x.startswith('lib/') and x.endswith('.so') for x in bundle.namelist())
        assert not any(x.startswith('AndroidManifest') and '/' in x for x in bundle.namelist())
        samples = json.loads((ROOT / 'device-probe/src/main/assets/samples.json').read_text(encoding='utf-8'))
        for sample in samples:
            assert hashlib.sha256(bundle.read('assets/' + sample['asset'])).hexdigest() == sample['sha256']
    (REPORTS / 'apk-structure.json').write_text(json.dumps(dict(
        sha256=checksum, bytes=apk.stat().st_size, dexVersion='035', minSdk=19, targetSdk=28,
        requiredNativeAbis=[], standaloneApk=True, embeddedSampleHashesVerified=True), indent=2), encoding='utf-8')
    ndk = SDK / 'ndk/23.2.8568313'
    binaries = ndk / 'toolchains/llvm/prebuilt/windows-x86_64/bin'
    run('native-build', [r'C:\Windows\System32\WindowsPowerShell\v1.0\powershell.exe', '-NoProfile',
                         '-ExecutionPolicy', 'Bypass', '-File', ROOT / 'scripts/verify-native.ps1'])
    elf = (REPORTS / 'native-build.log').read_text(encoding='utf-8', errors='replace')
    assert 'Class:                             ELF32' in elf and 'Machine:                           ARM' in elf
    assert '[libmediandk.so]' not in elf and '[libc++_shared.so]' not in elf
    assert 'Tag_Advanced_SIMD_arch' not in elf
    native = ROOT / 'native-smoke/build'
    fixture = native / 'getifaddrs-api-check.c'
    fixture.write_text('#include <ifaddrs.h>\nint main(void) { struct ifaddrs *p=0; int r=getifaddrs(&p); freeifaddrs(p); return r; }\n')
    run('getifaddrs-api19-negative', [binaries / 'clang.exe', '--target=armv7a-linux-androideabi19',
         '--sysroot=' + str(ndk / 'toolchains/llvm/prebuilt/windows-x86_64/sysroot'),
         '-Werror=implicit-function-declaration', fixture, '-o', native / 'getifaddrs-api-check'], expect_failure=True)
    source = ROOT / 'device-probe/src/main/java/org/tvairplayfree/deviceprobe'
    classes = ROOT / 'device-probe/build/api19-compile'
    classes.mkdir(exist_ok=True, parents=True)
    run('api19-java-compile', [DEV / 'jdk-17/bin/javac.exe', '-source', '7', '-target', '7',
        '-encoding', 'UTF-8', '-bootclasspath', SDK / 'platforms/android-19/android.jar', '-d', classes]
        + [source / (name + '.java') for name in ['Report', 'DeviceCollector', 'DecodeRunner']])
    for name in ['480p-baseline.mp4', '720p-main.mp4', '1080p-high.mp4']:
        run('host-sample-' + name[:-4], [DEV / 'host-tools/ffmpeg.exe', '-hide_banner', '-i',
              ROOT / 'device-probe/src/main/assets' / name, '-f', 'null', '-'])
    run('adb-devices', [SDK / 'platform-tools/adb.exe', 'devices', '-l'])
    run('java-version', [DEV / 'jdk-17/bin/java.exe', '-version'])
    print('Stage-one build and host checks complete. Device runtime is NOT verified.', flush=True)


if __name__ == '__main__':
    main()
