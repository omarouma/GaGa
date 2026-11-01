# Publishing a GaGa Android release

The version number used to live in five hand-edited places. Forgetting one is
what makes the in-app updater advertise a build the website does not serve, or
makes the download page claim a version the APK is not. `tools/publish_release.py`
removes that class of bug: the release registry is the source of truth and every
consumer is rewritten from it in one pass.

## Surfaces the tool keeps in sync

| File | What it controls |
|---|---|
| `hosting/public/app-updates/android.json` | In-app update banner, notification, download URL, sha256, size |
| `firebase.json` | The four `/downloads/*` redirects to Supabase Storage |
| `hosting/public/index.html` | JSON-LD `softwareVersion` and the "Version X (build N)" line |
| `hosting/public/download.html` | Version line, size, release-notes summary, checksum block |

## The full release sequence

### 1. Bump the app

```bash
cd android-native
# app/build.gradle.kts
#   versionCode = 77
#   versionName = "2.8.22"
```

Add a `CHANGELOG.md` entry.

### 2. Build the bundle and the APK

```bash
export GAGA_RELEASE_STORE_FILE=/secure/gaga-upload.jks
export GAGA_RELEASE_STORE_PASSWORD=…
export GAGA_RELEASE_KEY_ALIAS=…
export GAGA_RELEASE_KEY_PASSWORD=…

./gradlew :app:bundleRelease      # Play upload artefact
./gradlew :app:assembleRelease    # website / in-app updater artefact
```

### 3. Verify the artefacts before publishing anything

```bash
APKSIGNER=$ANDROID_HOME/build-tools/35.0.0/apksigner

$APKSIGNER verify --print-certs app/build/outputs/apk/release/app-release.apk
aapt2 dump badging app/build/outputs/apk/release/app-release.apk | head -3
```

The certificate must be the upload key
`DD:6B:6F:16:61:00:E0:DB:29:A3:F5:8A:F7:43:9F:50:65:C0:14:86:32:D7:8C:A5:CD:1D:1A:58:5A:19:AF:13`.
If it is the debug key (`D8:C4:C3:EE:…`) the build is not releasable.

### 4. Upload the APK to Supabase Storage

Put it at `gaga-app-releases/<version>/GaGa-<version>-release.apk` in the public
`gaga-app-releases` bucket, and write a matching `SHA256SUMS.txt` next to it.

### 5. Publish the metadata

Dry run first — it prints every file it would touch and writes nothing:

```bash
cd ..
python3 tools/publish_release.py \
  --apk ../release-2.8.22/GaGa-2.8.22-release.apk \
  --version-name 2.8.22 --version-code 77 \
  --storage-base https://fcjgbbmfqdkucfpqjxae.supabase.co/storage/v1/object/public/gaga-app-releases/2.8.22 \
  --release-notes "Group calls, group roles and invite links." \
  --apksigner "$APKSIGNER" \
  --allow-cert DD:6B:6F:16:61:00:E0:DB:29:A3:F5:8A:F7:43:9F:50:65:C0:14:86:32:D7:8C:A5:CD:1D:1A:58:5A:19:AF:13
```

Then repeat with `--apply`.

The `--apksigner` + `--allow-cert` pair is optional but recommended: it refuses to
rewrite the site if the APK was signed with the wrong key.

### 6. Deploy

```bash
firebase deploy --only hosting
```

### 7. Verify live

```bash
curl -s https://gagachat.app/app-updates/android.json | python3 -m json.tool
curl -sI https://gagachat.app/downloads/gaga-latest.apk | grep -i location
curl -sL https://gagachat.app/downloads/gaga-latest.apk | sha256sum
```

The last hash must equal `channels.apk.sha256` in the registry. That is the whole
integrity chain: registry → redirect → bytes on disk.

## Idempotency guarantee

Running the tool twice with the same inputs produces byte-identical output. This
is verified against the live 2.8.20 release:

```
unchanged: hosting/public/app-updates/android.json
unchanged: firebase.json
unchanged: hosting/public/index.html
unchanged: hosting/public/download.html
```

## Rolling back

The registry is a plain JSON file under version control. To roll back, revert the
commit that changed `app-updates/android.json` and redeploy hosting. In-app
updaters re-read the registry on the next check and stop offering the bad build.
Never delete the previous version's storage folder — clients already mid-download
need it.
