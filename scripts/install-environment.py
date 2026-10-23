"""Install the pinned Windows toolchain from upstream archives (no system PATH edits)."""
import concurrent.futures
import hashlib
import json
import os
from pathlib import Path
import shutil
import subprocess
import sys
import time
import urllib.request
import xml.etree.ElementTree as ET
import zipfile

ROOT = Path(os.environ.get('TV_AIRPLAY_DEV_ROOT', r'E:\lord\android-dev'))
PROJECT = Path(__file__).resolve().parents[1]
DOWNLOADS = ROOT / 'downloads'
SDK = ROOT / 'sdk'
for folder in [ROOT, DOWNLOADS, SDK, ROOT / 'gradle-cache', ROOT / 'temp', PROJECT / 'reports']:
    folder.mkdir(parents=True, exist_ok=True)


def read_url(url):
    return urllib.request.urlopen(urllib.request.Request(url, headers={'User-Agent': 'TVAirPlayFree-Stage1/1.0'}), timeout=90)


def digest(path, algorithm):
    with path.open('rb') as stream:
        return hashlib.file_digest(stream, algorithm).hexdigest()


def install(spec):
    name, url, expected, algorithm, dest, strip = spec
    archive = DOWNLOADS / (name + '.zip')
    marker = dest / '.tv-airplay-install.json'
    if marker.exists() and expected in [json.loads(marker.read_text())['checksum'], json.loads(marker.read_text()).get('archiveSha256')]:
        print('ALREADY INSTALLED', name, flush=True)
        return json.loads(marker.read_text())
    for attempt in range(3):
        try:
            if not archive.exists() or digest(archive, algorithm) != expected:
                partial = archive.with_suffix('.partial')
                print('DOWNLOADING', name, url, flush=True)
                with read_url(url) as response, partial.open('wb') as output:
                    shutil.copyfileobj(response, output, 2 * 1024 * 1024)
                if digest(partial, algorithm) != expected:
                    raise ValueError('Checksum mismatch: ' + name)
                partial.replace(archive)
            print('EXTRACTING', name, flush=True)
            dest.mkdir(parents=True, exist_ok=True)
            with zipfile.ZipFile(archive) as bundle:
                for member in bundle.infolist():
                    parts = Path(member.filename).parts[strip:]
                    if not parts:
                        continue
                    target = dest.joinpath(*parts).resolve()
                    if not target.is_relative_to(dest.resolve()):
                        raise ValueError('Archive path outside destination')
                    if member.is_dir():
                        target.mkdir(parents=True, exist_ok=True)
                    else:
                        target.parent.mkdir(parents=True, exist_ok=True)
                        with bundle.open(member) as src, target.open('wb') as out:
                            shutil.copyfileobj(src, out)
            result = dict(name=name, url=url, checksum=expected, algorithm=algorithm,
                          archiveSha256=digest(archive, 'sha256'), destination=str(dest))
            marker.write_text(json.dumps(result, indent=2), encoding='utf-8')
            print('INSTALLED', name, flush=True)
            return result
        except Exception as error:
            print('RETRY', name, repr(error), flush=True)
            if attempt == 2:
                raise
            time.sleep(2)


def main():
    pinned = PROJECT / 'scripts' / 'toolchain-lock.json'
    if pinned.exists():
        specs = [(x['name'], x['url'], x['sha256'], 'sha256', ROOT / x['installPath'], x['stripComponents'])
                 for x in json.loads(pinned.read_text(encoding='utf-8'))]
    else:
        raise RuntimeError('Missing scripts/toolchain-lock.json; refusing unpinned installation')
    install_specs(specs)


def resolve_upstream_specs():
    """Maintainer helper only; main() uses the checked-in lock, never latest packages."""
    metadata = read_url('https://dl.google.com/android/repository/repository2-1.xml').read()
    (DOWNLOADS / 'repository2-1.xml').write_bytes(metadata)
    tree = ET.fromstring(metadata)
    wanted = {
        'cmdline-tools;19.0': ('commandline-tools-19.0', SDK / 'cmdline-tools' / '19.0'),
        'platform-tools': ('platform-tools', SDK / 'platform-tools'),
        'platforms;android-19': ('platform-19', SDK / 'platforms' / 'android-19'),
        'platforms;android-35': ('platform-35', SDK / 'platforms' / 'android-35'),
        'build-tools;35.0.0': ('build-tools-35', SDK / 'build-tools' / '35.0.0'),
        'ndk;23.2.8568313': ('ndk-r23c', SDK / 'ndk' / '23.2.8568313'),
        'cmake;3.22.1': ('cmake-3.22.1', SDK / 'cmake' / '3.22.1'),
    }
    specs = []
    for package in tree:
        key = package.attrib.get('path')
        if key not in wanted:
            continue
        # Prefer the ordinary API 35 platform over an extension SDK.
        for archive in package.findall('archives/archive'):
            if archive.findtext('host-os') not in [None, 'windows']:
                continue
            entry = archive.find('complete')
            filename = entry.findtext('url')
            if key == 'platforms;android-35' and filename != 'platform-35_r02.zip':
                continue
            name, dest = wanted[key]
            specs.append((name, 'https://dl.google.com/android/repository/' + filename,
                          entry.findtext('checksum'), 'sha1', dest, 0 if key.startswith('cmake;') else 1))
    if len(specs) != len(wanted):
        raise RuntimeError('Could not resolve every pinned SDK package')
    jdk = json.load(read_url('https://api.adoptium.net/v3/assets/latest/17/hotspot?architecture=x64&image_type=jdk&os=windows'))[0]['binary']['package']
    specs.append(('jdk-17', jdk['link'], jdk['checksum'], 'sha256', ROOT / 'jdk-17', 1))
    gradle_url = 'https://services.gradle.org/distributions/gradle-8.9-bin.zip'
    gradle_hash = read_url(gradle_url + '.sha256').read().decode().strip()
    specs.append(('gradle-8.9', gradle_url, gradle_hash, 'sha256', ROOT / 'gradle-8.9', 1))
    specs.append(('android-studio-2026.2.1.8',
                  'https://edgedl.me.gvt1.com/android/studio/ide-zips/2026.2.1.8/android-studio-rabbit1-windows.zip',
                  '6e83e7ce3e0a76c4e8e78d98eb5ef538cbc9fb386c745bda425fc0bacb9de6d4',
                  'sha256', ROOT / 'android-studio', 1))
    return specs


def install_specs(specs):
    results, failures = [], []
    with concurrent.futures.ThreadPoolExecutor(max_workers=4) as executor:
        pending = {executor.submit(install, s): s[0] for s in specs}
        for future in concurrent.futures.as_completed(pending):
            try:
                results.append(future.result())
            except Exception as error:
                failures.append({'name': pending[future], 'error': repr(error)})
    manifest = dict(installed=results, failures=failures)
    (PROJECT / 'reports' / 'environment-install.json').write_text(json.dumps(manifest, indent=2), encoding='utf-8')
    if failures:
        raise RuntimeError(str(failures))
    # Manual extraction does not register generic packages with legacy sdkmanager.
    # Describe the verified installed files using their actual source.properties.
    register_generic_packages()
    # All IDE configuration/cache/temp files belong on E:, including first launch.
    config = ROOT / 'studio.properties'
    config.write_text('\n'.join([
        'idea.config.path=' + (ROOT / 'studio-config').as_posix(),
        'idea.system.path=' + (ROOT / 'studio-cache').as_posix(),
        'idea.plugins.path=' + (ROOT / 'studio-plugins').as_posix(),
        'idea.log.path=' + (ROOT / 'studio-logs').as_posix(),
    ]) + '\n', encoding='utf-8')
    # Recent Studio bundles a newer JBR than Gradle 8.9 supports: pin project Gradle to JDK 17.
    (PROJECT / '.gradle').mkdir(exist_ok=True)
    (PROJECT / '.gradle' / 'config.properties').write_text('java.home=' + (ROOT / 'jdk-17').as_posix() + '\n')
    (PROJECT / '.idea').mkdir(exist_ok=True)
    (PROJECT / '.idea' / 'gradle.xml').write_text(
        '<project version="4"><component name="GradleSettings"><option name="linkedExternalProjectsSettings">'
        '<GradleProjectSettings><option name="externalProjectPath" value="$PROJECT_DIR$" />'
        '<option name="gradleJvm" value="#GRADLE_LOCAL_JAVA_HOME" />'
        '</GradleProjectSettings></option></component></project>\n', encoding='utf-8')
    env = os.environ.copy()
    env.update(JAVA_HOME=str(ROOT / 'jdk-17'), ANDROID_HOME=str(SDK),
               ANDROID_USER_HOME=str(ROOT / 'android-user'), GRADLE_USER_HOME=str(ROOT / 'gradle-cache'),
               TEMP=str(ROOT / 'temp'), TMP=str(ROOT / 'temp'))
    env['PATH'] = str(ROOT / 'jdk-17' / 'bin') + os.pathsep + env['PATH']
    # Respect the user's existing Windows proxy only within this Gradle home.
    import urllib.parse
    proxy_lines = ['# Existing Windows proxy, scoped to TV AirPlay Free Gradle home.']
    for scheme, value in urllib.request.getproxies().items():
        if scheme in ['http', 'https']:
            proxy = urllib.parse.urlsplit(value)
            if proxy.username or proxy.password:
                raise RuntimeError('Authenticated proxy must be configured locally; credentials are not written')
            proxy_lines += ['systemProp.' + scheme + '.proxyHost=' + proxy.hostname,
                            'systemProp.' + scheme + '.proxyPort=' + str(proxy.port or 80)]
    proxy_lines += ['systemProp.http.nonProxyHosts=localhost|127.*', 'systemProp.https.nonProxyHosts=localhost|127.*']
    (ROOT / 'gradle-cache' / 'gradle.properties').write_text('\n'.join(proxy_lines) + '\n')
    manager = SDK / 'cmdline-tools' / '19.0' / 'bin' / 'sdkmanager.bat'
    with (PROJECT / 'reports' / 'sdk-licenses.log').open('w', encoding='utf-8') as log:
        result = subprocess.run([str(manager), '--sdk_root=' + str(SDK), '--licenses'],
                                input='y\n' * 100, text=True, stdout=log, stderr=subprocess.STDOUT, env=env)
        if result.returncode:
            raise RuntimeError('sdkmanager licenses failed; see reports/sdk-licenses.log')
    with (PROJECT / 'reports' / 'sdk-installed.log').open('w', encoding='utf-8') as log:
        result = subprocess.run([str(manager), '--sdk_root=' + str(SDK), '--list_installed'],
                                stdout=log, stderr=subprocess.STDOUT, env=env)
        if result.returncode:
            raise RuntimeError('sdkmanager inventory failed')
    print('ENVIRONMENT READY', ROOT, flush=True)


def register_generic_packages():
    import re
    for relative in ['ndk/23.2.8568313', 'cmake/3.22.1', 'cmdline-tools/19.0']:
        directory = SDK / relative
        properties = (directory / 'source.properties').read_text(encoding='utf-8')
        revision = re.search(r'Pkg.Revision\s*=\s*([\d.]+)', properties).group(1).split('.')
        description = re.search(r'Pkg.Desc\s*=\s*(.+)', properties).group(1).strip()
        document = ET.Element('common:repository', {
            'xmlns:common': 'http://schemas.android.com/repository/android/common/02',
            'xmlns:generic': 'http://schemas.android.com/repository/android/generic/02',
            'xmlns:xsi': 'http://www.w3.org/2001/XMLSchema-instance'})
        package = ET.SubElement(document, 'localPackage', {'path': relative.replace('/', ';'), 'obsolete': 'false'})
        ET.SubElement(package, 'type-details', {'xsi:type': 'generic:genericDetailsType'})
        rev = ET.SubElement(package, 'revision')
        for i, tag in enumerate(['major', 'minor', 'micro']):
            ET.SubElement(rev, tag).text = revision[i] if i < len(revision) else '0'
        ET.SubElement(package, 'display-name').text = description
        ET.ElementTree(document).write(directory / 'package.xml', encoding='utf-8', xml_declaration=True)


if __name__ == '__main__':
    main()
