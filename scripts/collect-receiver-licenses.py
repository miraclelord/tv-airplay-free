"""Retain resolved runtime provenance and embed license texts/attributions in the APK."""
import concurrent.futures
import hashlib
import html
import io
import json
from pathlib import Path
import re
import urllib.request
import xml.etree.ElementTree as ET
import zipfile

ROOT = Path(__file__).resolve().parents[1]


def main():
    artifacts = json.loads((ROOT / 'reports/receiver/runtime-artifacts.json').read_text(encoding='utf-8'))
    destination = ROOT / 'third-party-licenses/receiver-runtime'
    destination.mkdir(exist_ok=True)
    urls = {
        'BouncyCastle-license.txt': 'https://raw.githubusercontent.com/bcgit/bc-java/r1rv78/LICENSE.html',
        'dd-plist-MIT.txt': 'https://repo.maven.apache.org/maven2/com/googlecode/plist/dd-plist/1.28/dd-plist-1.28-sources.jar',
        'Timber-Apache-2.0.txt': 'https://raw.githubusercontent.com/JakeWharton/timber/5.0.1/LICENSE.txt',
        'Kotlin-Apache-2.0.txt': 'https://raw.githubusercontent.com/JetBrains/kotlin/v1.9.23/license/LICENSE.txt',
        'Kotlin-NOTICE.txt': 'https://raw.githubusercontent.com/JetBrains/kotlin/v1.9.23/license/NOTICE.txt',
    }
    def fetch(item):
        name, url = item
        path = destination / name
        if path.exists(): return
        try:
            raw = urllib.request.urlopen(url, timeout=30).read()
            if url.endswith('.jar'):
                with zipfile.ZipFile(io.BytesIO(raw)) as archive:
                    name_in_jar = next(n for n in archive.namelist() if n.endswith('NSObject.java'))
                    data = archive.read(name_in_jar).decode('utf-8').split('package ')[0]
                    assert 'Permission is hereby granted' in data
                    data = 'Source: ' + url + ' / ' + name_in_jar + '\n\n' + data
            else: data = raw.decode('utf-8')
            if url.endswith('.html'): data = html.unescape(re.sub('<[^>]+>', '', data))
            path.write_text(data, encoding='utf-8')
        except Exception as error:
            raise RuntimeError(name + ': ' + str(error))
    with concurrent.futures.ThreadPoolExecutor(max_workers=5) as executor:
        for _ in executor.map(fetch, urls.items()): pass
    rows = []
    for item in artifacts:
        source = Path(item['file'])
        assert not re.search(r'(?i)firebase|crashlytics|admob|billingclient|play-services|analytics', item['component'])
        license_names, licenses = [], []
        for pom in source.parents[1].glob('*/*.pom'):
            tree = ET.parse(pom).getroot()
            ns = {'m': 'http://maven.apache.org/POM/4.0.0'}
            for node in tree.findall('m:licenses/m:license', ns):
                licenses.append({'name': node.findtext('m:name', namespaces=ns), 'url': node.findtext('m:url', namespaces=ns)})
        with zipfile.ZipFile(source) as archive:
            for name in archive.namelist():
                if re.search(r'(?i)(?:^|/)(?:LICENSE|NOTICE|COPYING)(?:[._-].*)?$', name) and not name.endswith('.class'):
                    data = archive.read(name)
                    if len(data) > 150000: continue
                    target = destination / (hashlib.sha256(data).hexdigest()[:16] + '-' + Path(name).name)
                    target.write_bytes(data)
                    license_names.append(target.name)
        rows.append(dict(component=item['component'], sha256=hashlib.sha256(source.read_bytes()).hexdigest(),
                         pomLicenses=licenses, bundledLicenseFiles=license_names))
    (ROOT / 'reports/receiver/runtime-license-manifest.json').write_text(json.dumps(rows, indent=2), encoding='utf-8')
    lines = ['# Receiver runtime dependencies\n', '| Component | Declared license |\n|---|---|\n']
    for row in rows:
        names = ', '.join(x['name'] or x['url'] or '' for x in row['pomLicenses']) or 'See original POM/source; upstream attribution retained'
        lines.append('| ' + row['component'] + ' | ' + names + ' |\n')
    (ROOT / 'receiver/THIRD_PARTY_DEPENDENCIES.md').write_text(''.join(lines), encoding='utf-8')
    texts = ['TV AirPlay Free receiver 0.2.0-mac-preview\nDerived from iMirror 9b52ce6d8bedb80ee557a5114d3cdbee4ab84f00 (GPLv3).\n'
             'Modified components: TV AirPlay Free contributors, 2026. No ads, billing, analytics or DRM bypass.\n'
             'Original sine-wave self-test assets: CC0-1.0.\n\n',
             (ROOT / 'receiver/UPSTREAM-NOTICE.md').read_text(encoding='utf-8'),
             '\n\nRESOLVED RUNTIME COMPONENTS\n', ''.join(lines), '\n\nGPLv3\n',
             (ROOT / 'LICENSE').read_text(encoding='utf-8')]
    for path in sorted(destination.iterdir()):
        if path.is_file(): texts.extend(['\n\n' + path.name + '\n', path.read_text(encoding='utf-8', errors='replace')])
    texts.extend(['\n\nApple ALAC original copyright header\n',
                  (ROOT / 'third-party-licenses/Apple-ALAC-Apache-2.0.txt').read_text(encoding='utf-8')])
    (ROOT / 'receiver/src/main/assets/OPEN_SOURCE_NOTICES.txt').write_text(''.join(texts), encoding='utf-8')
    print('Runtime components:', len(rows), '; license files:', len(list(destination.iterdir())))


if __name__ == '__main__':
    main()
