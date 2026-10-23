"""Produce the Mac receiver APK with actual build/test, binary and dependency evidence."""
import hashlib
import json
import os
import re
from pathlib import Path
import shutil
import subprocess
import sys
import time
import xml.etree.ElementTree as ET
import zipfile

ROOT = Path(__file__).resolve().parents[1]
DEV = Path(os.environ.get('TV_AIRPLAY_DEV_ROOT', r'E:\lord\android-dev'))
REPORTS = ROOT / 'reports/receiver'
ENV = os.environ.copy()
ENV.update(JAVA_HOME=str(DEV / 'jdk-17'), ANDROID_HOME=str(DEV / 'sdk'),
           ANDROID_USER_HOME=str(DEV / 'android-user'), GRADLE_USER_HOME=str(DEV / 'gradle-cache'),
           TEMP=str(DEV / 'temp'), TMP=str(DEV / 'temp'))
ENV['PATH'] = str(DEV / 'jdk-17/bin') + os.pathsep + ENV['PATH']
checks = []


def run(name, command):
    start = time.time()
    with (REPORTS / (name + '.log')).open('w', encoding='utf-8') as log:
        log.write('COMMAND ' + subprocess.list2cmdline([str(x) for x in command]) + '\n'); log.flush()
        result = subprocess.run([str(x) for x in command], cwd=ROOT, env=ENV, stdout=log, stderr=subprocess.STDOUT)
        log.write('\nEXIT: ' + str(result.returncode) + '\n')
    checks.append(dict(check=name, command=[str(x) for x in command], exitCode=result.returncode,
                       elapsedSeconds=round(time.time() - start, 2), passed=result.returncode == 0))
    (REPORTS / 'verification.json').write_text(json.dumps(checks, indent=2), encoding='utf-8')
    print(name, result.returncode, flush=True)
    assert result.returncode == 0, name + ' failed; inspect its log'


def main():
    REPORTS.mkdir(parents=True, exist_ok=True)
    (ROOT / 'apk').mkdir(exist_ok=True)
    assert (ROOT / 'receiver/build').resolve().is_relative_to(ROOT)
    if '--inspect-existing-build' in sys.argv:
        previous = json.loads((REPORTS / 'verification.json').read_text(encoding='utf-8'))
        built = next(x for x in previous if x['check'] == 'build-final' and x['passed'])
        assert 'BUILD SUCCESSFUL' in (REPORTS / 'build-final.log').read_text(encoding='utf-8', errors='replace')
        checks.append(built)
    else:
        run('build-final', [ROOT / 'gradlew.bat', ':receiver:clean', ':receiver:assembleDebug',
            ':receiver:lintDebug', ':receiver:testDebugUnitTest', ':receiver:exportRuntimeManifest',
            ':device-probe:assembleDebug', ':device-probe:lintDebug', ':device-probe:testDebugUnitTest', '--console=plain'])
    suites = [ET.parse(p).getroot() for p in (ROOT / 'receiver/build/test-results/testDebugUnitTest').glob('TEST-*.xml')]
    summary = {name: sum(int(s.attrib.get(name, 0)) for s in suites) for name in ['tests', 'failures', 'errors', 'skipped']}
    assert summary['tests'] > 240 and summary['failures'] == summary['errors'] == summary['skipped'] == 0
    (REPORTS / 'unit-test-summary.json').write_text(json.dumps(summary, indent=2), encoding='utf-8')
    for suffix in ['txt', 'xml', 'html']:
        shutil.copyfile(ROOT / ('receiver/build/reports/lint-results-debug.' + suffix), REPORTS / ('lint-results-debug.' + suffix))
    lint = ET.parse(REPORTS / 'lint-results-debug.xml').getroot()
    assert not any(x.get('severity') in ['Error', 'Fatal'] for x in lint.findall('issue'))
    test_reports = REPORTS / 'unit-tests'
    test_reports.mkdir(exist_ok=True)
    for p in (ROOT / 'receiver/build/test-results/testDebugUnitTest').glob('TEST-*.xml'):
        shutil.copyfile(p, test_reports / p.name)
    apk = ROOT / 'apk/tv-airplay-free-receiver-debug.apk'
    shutil.copyfile(ROOT / 'receiver/build/outputs/apk/debug/receiver-debug.apk', apk)
    digest = hashlib.sha256(apk.read_bytes()).hexdigest()
    apk.with_suffix('.apk.sha256').write_text(digest + '  ' + apk.name + '\n', encoding='utf-8')
    tools = DEV / 'sdk/build-tools/35.0.0'
    run('apk-badging', [tools / 'aapt.exe', 'dump', 'badging', apk])
    run('apk-signature', [tools / 'apksigner.bat', 'verify', '--verbose', '--print-certs', '--min-sdk-version', '29', apk])
    # API 29 verification uses v2; additionally verify v1 explicitly. This does NOT change APK minSdk 29.
    run('apk-signature-all-schemes', [tools / 'apksigner.bat', 'verify', '--verbose', '--min-sdk-version', '19', apk])
    run('apk-manifest', [tools / 'aapt.exe', 'dump', 'xmltree', apk, 'AndroidManifest.xml'])
    badging = (REPORTS / 'apk-badging.log').read_text(encoding='utf-8')
    version = re.search(r"versionName='([^']+)'", badging).group(1)
    version_code = int(re.search(r"versionCode='(\d+)'", badging).group(1))
    assert "name='org.tvairplayfree.receiver'" in badging and "sdkVersion:'29'" in badging
    assert "native-code: 'armeabi-v7a'" in badging
    manifest = (REPORTS / 'apk-manifest.log').read_text(encoding='utf-8')
    assert 'isSplitRequired' not in manifest
    for forbidden in ['com.android.vending.BILLING', 'com.google.android.gms.permission.AD_ID', 'android.permission.RECORD_AUDIO', 'android.permission.SYSTEM_ALERT_WINDOW']:
        assert forbidden not in manifest
    binary_folder = REPORTS / 'native-binaries'
    binary_folder.mkdir(exist_ok=True)
    readelf = DEV / 'sdk/ndk/23.2.8568313/toolchains/llvm/prebuilt/windows-x86_64/bin/llvm-readelf.exe'
    natives = []
    with zipfile.ZipFile(apk) as archive:
        names = archive.namelist()
        assert 'assets/OPEN_SOURCE_NOTICES.txt' in names
        assert 'assets/audio-self-test/tone-alac.packets' in names
        assert 'assets/audio-self-test/tone-aac.m4a' in names
        assert archive.getinfo('assets/audio-self-test/tone-aac.m4a').compress_type == zipfile.ZIP_STORED
        for name in names:
            if name.startswith('lib/') and name.endswith('.so'):
                assert name.split('/')[1] == 'armeabi-v7a'
                target = binary_folder / Path(name).name
                target.write_bytes(archive.read(name))
                run('elf-' + target.stem, [readelf, '--file-header', '--dynamic', '--dyn-syms', target])
                elf = (REPORTS / ('elf-' + target.stem + '.log')).read_text(encoding='utf-8')
                assert 'ELF32' in elf and 'ARM' in elf and 'libmediandk.so' not in elf
                if target.name == 'libalac.so': assert 'Java_dev_imirror_receiver_airplay_handshake_AlacDecoder_nativeDecode' in elf
                if target.name == 'libplayfair.so': assert 'Java_dev_imirror_receiver_airplay_handshake_FairPlay_nativePlayfairDecrypt' in elf
                natives.append(name)
    assert any(n.endswith('/libalac.so') for n in natives) and any(n.endswith('/libplayfair.so') for n in natives)
    signatures = (REPORTS / 'apk-signature-all-schemes.log').read_text(encoding='utf-8')
    assert 'Verified using v1 scheme (JAR signing): true' in signatures
    previous_apk = ROOT / 'apk/tv-airplay-free-0.2.0-mac-preview.apk'
    if previous_apk.exists():
        run('previous-apk-signature', [tools / 'apksigner.bat', 'verify', '--print-certs', previous_apk])
        certificate = r'Signer #1 certificate SHA-256 digest: ([0-9a-f]+)'
        before = re.search(certificate, (REPORTS / 'previous-apk-signature.log').read_text()).group(1)
        after = re.search(certificate, (REPORTS / 'apk-signature.log').read_text()).group(1)
        assert before == after, 'Upgrade requires the same signing certificate'
    run('adb-devices', [DEV / 'sdk/platform-tools/adb.exe', 'devices', '-l'])
    ui_runs = []
    ui_profiles = ['1080p', 'large-text', '720p']
    have_ui_evidence = all((REPORTS / ('ui/result-' + p + '.json')).is_file() for p in ui_profiles)
    require_ui_evidence = '--require-ui-evidence' in sys.argv
    if require_ui_evidence and not have_ui_evidence:
        raise RuntimeError('Missing UI evidence: run all three emulator profiles; see docs/TESTING.md')
    if have_ui_evidence:
        fingerprint = hashlib.sha256()
        for path in sorted((ROOT / 'receiver/src').rglob('*')):
            if path.is_file():
                fingerprint.update(path.relative_to(ROOT).as_posix().encode())
                fingerprint.update(hashlib.sha256(path.read_bytes()).digest())
        for profile in ui_profiles:
            record = json.loads((REPORTS / ('ui/result-' + profile + '.json')).read_text(encoding='utf-8'))
            assert record['passed'] and record['sourceFingerprint'] == fingerprint.hexdigest(), 'UI evidence must match delivered source'
            ui_runs.append(record)
        checks.append(dict(check='native-ui-source-evidence',passed=True,profiles=[x['profile'] for x in ui_runs],sourceFingerprint=fingerprint.hexdigest()))
        (REPORTS / 'verification.json').write_text(json.dumps(checks,indent=2),encoding='utf-8')
    else:
        print('UI checks NOT RUN: no complete local emulator evidence; use --require-ui-evidence for the UI gate.', flush=True)
    (REPORTS / 'apk-structure.json').write_text(json.dumps(dict(
        sha256=digest, bytes=apk.stat().st_size, versionName=version, versionCode=version_code,
        minSdk=29, targetSdk=29, compileSdk=35,
        standaloneApk=True, nativeLibraries=natives, signatureV1=True, signatureV2=True,
        androidRuntimeVerified=False, macScreenAndSoundVerified=False,
        uiEmulatorRuntimeVerified=bool(ui_runs), uiEmulatorProfiles=[x['profile'] for x in ui_runs],
        uiEvidenceStatus='PASS' if ui_runs else 'NOT_RUN',
        previousVersionVideoUserConfirmed='0.2.1-video-fix',
        hostTests=summary), indent=2), encoding='utf-8')
    print('Receiver verified on host; real Mac/Android streaming remains unverified.', flush=True)


if __name__ == '__main__':
    main()
