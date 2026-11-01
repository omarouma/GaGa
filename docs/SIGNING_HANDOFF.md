# Signing handoff — the one step that needs your keystore

Everything else in the 2.8.21 release is finished. The build is compiled, the
manifest is validated, the store copy is written and the publishing scripts are
tested. The single remaining step is **signing**, and it cannot be automated
here because the private keystore must never leave your control.

## Why this cannot be done for you

- The repository contains **no keystore**. `git log --all` shows no `.jks`,
  `.keystore` or `.p12` has ever been committed, and none exists on the build
  machine.
- The four CI secrets that would let GitHub Actions sign
  (`GAGA_RELEASE_KEYSTORE_BASE64`, `GAGA_RELEASE_KEY_ALIAS`,
  `GAGA_RELEASE_KEY_PASSWORD`, `GAGA_RELEASE_STORE_PASSWORD`) are **empty**.
  `android-native/ci/release-signing-public.json` says so in its own notes.
- An unsigned APK cannot be installed on Android. Shipping one would give users
  a file that fails at install time.

So the honest state is: **2.8.21 is built and ready, and it needs one signature.**

## The two identities you have

| Identity | SHA-256 | Used for |
|---|---|---|
| **Upload key** (`CN=GaGa Chat, O=GaGa, L=Dhaka, C=BD`) | `DD:6B:6F:16:61:00:E0:DB:29:A3:F5:8A:F7:43:9F:50:65:C0:14:86:32:D7:8C:A5:CD:1D:1A:58:5A:19:AF:13` | Direct website APK (2.8.14, 2.8.20). This is the pin in `android-native/ci/direct-apk-signing-public.json`. |
| **Play / ADI key** (alias `gaga`) | `AB:1B:98:41:77:9B:2B:CF:D6:55:A4:69:04:CA:77:35:35:54:14:F2:B0:84:2D:69:09:81:BF:68:D6:20:20:E9` | Domain ownership proof and the Play upload identity. Pin in `android-native/ci/release-signing-public.json`. |

If you want the 2.8.21 website APK to upgrade over 2.8.20 in place, sign it with
the **upload key**. Signing with any other key forces existing users to uninstall
first.

## Sign and verify in one command

```bash
cd GaGa
GAGA_KEYSTORE=/secure/gaga-upload.jks \
GAGA_STORE_PASSWORD='…' \
GAGA_KEY_ALIAS='gaga' \
GAGA_KEY_PASSWORD='…' \
tools/sign_release.sh 2.8.21 /workspace/release-2.8.21/GaGa-2.8.21-release-unsigned.apk
```

The script:

1. signs with v1 + v2 + v3 schemes,
2. prints the certificate it actually used,
3. compares it against the pin in `direct-apk-signing-public.json`,
4. **exits non-zero if they differ**, so a wrong keystore cannot ship silently.

On success it prints the `sizeBytes` and `sha256` you need for the next step.

## Publish the signed APK

The public download is served from Supabase Storage, because the GitHub
repository is private and GitHub Release assets return 404 to anonymous
visitors. Upload the signed file to the bucket, then update the manifest:

```bash
# 1. upload to Supabase Storage (needs the service-role key, not the anon key)
#    bucket: gaga-app-releases   path: 2.8.21/GaGa-2.8.21-release.apk

# 2. update the website manifest, index.html and download.html atomically
python3 tools/publish_release.py \
  --apk /workspace/release-2.8.21/GaGa-2.8.21-release.apk \
  --version-name 2.8.21 \
  --version-code 76 \
  --release-notes "Group calls, group roles and invite links." \
  --apply
```

`publish_release.py` rewrites `hosting/public/app-updates/android.json`,
`firebase.json`, `index.html` and `download.html` in one pass and is
byte-idempotent, so re-running it with the same inputs changes nothing.

## Then deploy the website

Once `FIREBASE_SERVICE_ACCOUNT` is set as a repository secret, merging to `main`
deploys `hosting/public` automatically via
`.github/workflows/deploy-hosting.yml`. Without the secret you can still deploy
by hand:

```bash
firebase deploy --only hosting --project oumagachat
```

## If you would rather have CI sign

Add these four secrets to `omarouma/GaGa`, then run the
**build-signed-candidate** workflow manually:

| Secret | Value |
|---|---|
| `GAGA_RELEASE_KEYSTORE_BASE64` | `base64 -w0 /secure/gaga-upload.jks` |
| `GAGA_RELEASE_KEY_ALIAS` | `gaga` |
| `GAGA_RELEASE_STORE_PASSWORD` | keystore password |
| `GAGA_RELEASE_KEY_PASSWORD` | key password |

CI will build, sign, verify the certificate against the pin, and upload the
artifact for download. That is the same result as running the script locally,
with the keystore held in GitHub instead of on your laptop.

## Checklist

- [ ] Keystore located and backed up in two places
- [ ] `tools/sign_release.sh` run against 2.8.21
- [ ] Certificate matches `DD:6B:6F:16:…`
- [ ] Signed APK uploaded to `gaga-app-releases/2.8.21/`
- [ ] `publish_release.py --apply` run
- [ ] Website deployed
- [ ] Download link tested on a clean device
