"""Run the native TV UI on the dedicated API29 x86_64 emulator, not the user's box."""
from pathlib import Path
import json
import os
import shutil
import subprocess
import sys
import time
import hashlib

ROOT = Path(__file__).resolve().parents[1]
DEV = Path(os.environ.get('TV_AIRPLAY_DEV_ROOT', r'E:\lord\android-dev'))
REPORT = ROOT / 'reports/receiver/ui'
ADB = DEV / 'sdk/platform-tools/adb.exe'
ENV = os.environ.copy()
ENV.update(JAVA_HOME=str(DEV/'jdk-17'), ANDROID_HOME=str(DEV/'sdk'),
           ANDROID_USER_HOME=str(DEV/'android-user'), ANDROID_AVD_HOME=str(DEV/'avd'),
           ANDROID_EMULATOR_HOME=str(DEV/'emulator-user'), GRADLE_USER_HOME=str(DEV/'gradle-cache'),
           TEMP=str(DEV/'temp'), TMP=str(DEV/'temp'))
ENV['PATH'] = str(DEV/'jdk-17/bin') + os.pathsep + ENV['PATH']

def main():
    REPORT.mkdir(parents=True, exist_ok=True)
    started = time.time()
    profile = sys.argv[sys.argv.index('--profile')+1] if '--profile' in sys.argv else '1080p'
    assert profile in ['1080p','large-text','720p']
    name = 'instrumentation-' + time.strftime('%H%M%S')
    commands = []
    def command(args, file):
        result = subprocess.run([str(x) for x in args], cwd=ROOT, env=ENV,
            stdout=subprocess.PIPE, stderr=subprocess.STDOUT, timeout=240)
        output = result.stdout.decode('utf-8',errors='replace')
        (REPORT/file).write_text('COMMAND '+subprocess.list2cmdline([str(x) for x in args])+'\n'+output+'\nEXIT '+str(result.returncode), encoding='utf-8')
        commands.append(dict(command=[str(x) for x in args],exitCode=result.returncode,log=file))
        assert result.returncode == 0, file
        return output
    identity = command([ADB,'-s','emulator-5554','emu','avd','name'],name+'-identity.log')
    assert 'tv-airplay-api29' in identity, 'Only the dedicated test emulator is allowed'
    font_scale = command([ADB,'-s','emulator-5554','shell','settings','get','system','font_scale'],name+'-font-scale.log').strip()
    display_size = command([ADB,'-s','emulator-5554','shell','wm','size'],name+'-display.log').strip()
    if '--skip-build' not in sys.argv:
        command([ROOT/'gradlew.bat',':receiver:assembleDebug',':receiver:assembleDebugAndroidTest','-PreceiverAbi=x86_64','--console=plain'],name+'-build.log')
    artifacts = ROOT/'artifacts/ui-emulator'
    artifacts.mkdir(parents=True,exist_ok=True)
    for source in ['receiver/build/outputs/apk/debug/receiver-debug.apk',
                   'receiver/build/outputs/apk/androidTest/debug/receiver-debug-androidTest.apk']:
        target = artifacts/Path(source).name
        shutil.copyfile(ROOT/source,target)
        command([ADB,'-s','emulator-5554','install','-r',target],name+'-'+target.stem+'-install.log')
    result = command([ADB,'-s','emulator-5554','shell','am','instrument','-w','-r','-e','class',
        'dev.imirror.receiver.LivingRoomUiTest','org.tvairplayfree.receiver.test/androidx.test.runner.AndroidJUnitRunner'],name+'.log')
    command([ADB,'-s','emulator-5554','pull','/sdcard/Android/data/org.tvairplayfree.receiver/files/ui-tests',REPORT],name+'-screenshots.log')
    command([ADB,'-s','emulator-5554','logcat','-d','-t','700'],name+'-logcat.log')
    passed = 'OK (1 test)' in result and 'FAILURES!!!' not in result
    fingerprint = hashlib.sha256()
    for path in sorted((ROOT/'receiver/src').rglob('*')):
        if path.is_file():
            fingerprint.update(path.relative_to(ROOT).as_posix().encode())
            fingerprint.update(hashlib.sha256(path.read_bytes()).digest())
    record = dict(passed=passed,apiLevel=29,abi='x86_64',profile=profile,fontScale=font_scale,display=display_size,
        targetBoxTested=False,macMirroringTested=False,elapsedSeconds=round(time.time()-started,2),
        sourceFingerprint=fingerprint.hexdigest(),instrumentationLog=name+'.log',commands=commands)
    for target in ['result.json','result-'+profile+'.json']:
        (REPORT/target).write_text(json.dumps(record,indent=2),encoding='utf-8')
    images = REPORT/('screenshots-'+profile)
    images.mkdir(exist_ok=True)
    for path in (REPORT/'ui-tests').glob('*.png'): shutil.copyfile(path,images/path.name)
    print(result[-3500:])
    assert passed, 'Native UI assertions failed; inspect logs and screenshots'

if __name__ == '__main__': main()
