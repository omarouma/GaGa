"""Prepare Hosting metadata and immutable download files from verified signed outputs."""
import argparse
import hashlib
import json
import pathlib
import re
import shutil
import subprocess
from datetime import datetime, timezone

ROOT = pathlib.Path(__file__).resolve().parents[1]


def prepare(artifacts: pathlib.Path, apksigner: pathlib.Path, include_bundle=False):
    gradle = (ROOT / 'android-native/app/build.gradle.kts').read_text()
    version = re.search(r'versionName\s*=\s*"([0-9.]+)"', gradle).group(1)
    code = int(re.search(r'versionCode\s*=\s*(\d+)', gradle).group(1))
    pin = json.loads((ROOT / 'android-native/ci/direct-apk-signing-public.json').read_text())
    apk = artifacts / f'GaGa-{version}-release.apk'
    aab = artifacts / f'GaGa-{version}-release.aab'
    report = subprocess.check_output(['java', '-jar', str(apksigner), 'verify', '--verbose', '--print-certs', str(apk)], text=True)
    assert re.search(r'Signer #1 certificate SHA-256 digest: ([0-9a-f]+)', report).group(1) == pin['sha256']
    selected = [apk]
    if include_bundle:
        play_pin = json.loads((ROOT / 'android-native/ci/release-signing-public.json').read_text())
        bundle = subprocess.check_output(['jarsigner', '-verify', str(aab)], text=True)
        assert 'jar verified.' in bundle
        cert = subprocess.check_output(['keytool', '-printcert', '-jarfile', str(aab)], text=True)
        assert re.search(r'SHA256: ([0-9A-F:]+)', cert).group(1).replace(':', '').lower() == play_pin['sha256']
        selected.append(aab)
    hashes = {p.name: hashlib.sha256(p.read_bytes()).hexdigest() for p in selected}
    directory = ROOT / 'hosting/public/downloads/releases' / version
    directory.mkdir(parents=True, exist_ok=True)
    # Spark Hosting disallows APK executables. Binaries live in the existing
    # temporary Supabase staging bucket before verified GitHub mirroring.
    sums = ''.join(f'{digest}  {name}\n' for name, digest in hashes.items())
    (directory / 'SHA256SUMS.txt').write_text(sums)
    (directory / 'signature-verification.txt').write_text(report)
    public_base = f'https://github.com/omarouma/GaGa/releases/download/android-{version}/'
    bundle_base = f'https://github.com/omarouma/GaGa/releases/download/bundle-{version}/'
    manifest = json.loads((ROOT / 'hosting/public/app-updates/android.json').read_text())
    assert code >= manifest['latestVersionCode'], 'Refusing version rollback'
    manifest.update(latestVersionName=version, latestVersionCode=code,
                    publishedAt=datetime.now(timezone.utc).isoformat(),
                    releaseNotes=f'GaGa {version}: signed Android update. Update installation requires your confirmation.')
    manifest['channels']['apk'] = dict(versionCode=code, url=public_base + apk.name,
                                       sha256=hashes[apk.name], sizeBytes=apk.stat().st_size)
    manifest.pop('artifacts', None)
    if include_bundle:
        manifest['artifacts'] = {'aab': dict(url=bundle_base + aab.name,
            sha256=hashes[aab.name], sizeBytes=aab.stat().st_size)}
    (ROOT / 'hosting/public/app-updates/android.json').write_text(json.dumps(manifest, indent=2) + '\n')
    firebase = json.loads((ROOT / 'firebase.json').read_text())
    for source in ['/downloads/gaga-latest*', '/downloads/SHA256SUMS.txt', '/download', '/download.html']:
        row = next((item for item in firebase['hosting']['headers'] if item['source'] == source), None)
        if row is None:
            row = dict(source=source, headers=[])
            firebase['hosting']['headers'].append(row)
        row['headers'] = [item for item in row['headers'] if item['key'].lower() != 'cache-control']
        row['headers'].append(dict(key='Cache-Control', value='no-store, max-age=0'))
    targets = {'/downloads/gaga-latest.apk': apk.name, '/downloads/gaga-latest.aab': aab.name,
               '/downloads/SHA256SUMS.txt': 'SHA256SUMS.txt', '/downloads/gaga-latest-consolidated.apk': apk.name}
    if not include_bundle:
        firebase['hosting']['redirects'] = [r for r in firebase['hosting']['redirects'] if r['source'] != '/downloads/gaga-latest.aab']
    elif not any(r['source'] == '/downloads/gaga-latest.aab' for r in firebase['hosting']['redirects']):
        firebase['hosting']['redirects'].append(dict(source='/downloads/gaga-latest.aab', destination=bundle_base + aab.name, type=302))
    for redirect in firebase['hosting']['redirects']:
        if redirect['source'] in targets:
            redirect['destination'] = (bundle_base if redirect['source'].endswith('.aab') else public_base) + targets[redirect['source']]
    (ROOT / 'firebase.json').write_text(json.dumps(firebase, indent=2) + '\n')
    local = dict(firebase['hosting'], public='public')
    (ROOT / 'hosting/firebase.json').write_text(json.dumps({'hosting': local}, indent=2) + '\n')
    for name in ['index.html', 'download.html']:
        path = ROOT / 'hosting/public' / name
        text = path.read_text()
        text = re.sub(r'Version \d+\.\d+\.\d+(?: \(build \d+\))?', f'Version {version} (build {code})', text)
        text = re.sub(r'"softwareVersion":"[0-9.]+"', f'"softwareVersion":"{version}"', text)
        text = re.sub(r'(?:~)?[0-9]+(?:\.[0-9]+)? MB', f'{apk.stat().st_size / 1000000:.1f} MB', text)
        text = text.replace('Want the newest features (GaGa Today shop + hardened wallet)?', 'Includes the latest chat, Today, QR and notification improvements.')
        text = text.replace('Download the all-features build', 'Download the same verified release')
        path.write_text(text)
    print(f'Prepared GaGa {version} ({code}); selected artifacts match their channel signing pins')


if __name__ == '__main__':
    parser = argparse.ArgumentParser()
    parser.add_argument('--artifacts', required=True, type=pathlib.Path)
    parser.add_argument('--apksigner', required=True, type=pathlib.Path)
    parser.add_argument('--include-bundle', action='store_true', help='Phase two: mirror the already staged signed AAB')
    args = parser.parse_args()
    prepare(args.artifacts, args.apksigner, args.include_bundle)
