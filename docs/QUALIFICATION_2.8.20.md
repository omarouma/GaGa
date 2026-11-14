# GaGa 2.8.20 qualification results

The 2.8.20 signed Android release was verified against the published artifact and
the recorded update manifest. Package `gagachat.app`, version **2.8.20 /
versionCode 75**, minSdk 26 / targetSdk 36 / compileSdk 36.

## Artifact integrity

- The live `/downloads/gaga-latest.apk` redirect resolves to the Supabase storage
  object for 2.8.20 and returns HTTP 200.
- Downloaded size **31,046,276 bytes**, matching `sizeBytes` in
  `hosting/public/app-updates/android.json`.
- SHA-256 **`fa67ccedf78027115e2c037fca4cd3360cbaf5544633532598f29c2db7866d5c`**,
  matching the recorded hash.
- Signature scheme **v2 + v3**, certificate `dd6b6f16…19af13`.
- `android:debuggable` absent; `android:allowBackup="false"`.
- DEX scan for `service_role`, `BEGIN PRIVATE KEY` and `sb_secret` returned zero
  hits.

## Manifest

- `FOREGROUND_SERVICE_MEDIA_PROJECTION`, `FOREGROUND_SERVICE_PHONE_CALL` and the
  LiveKit `ScreenCaptureService` are removed from the merged manifest via
  `tools:node="remove"` and are not present in the shipped APK.
- `GagaFirebaseMessagingService` is `exported="false"`, `directBootAware="true"`.

## Test suites

- Hosting Python suite: 18 passed (+17 subtests).
- `android-native/ci` Python suite: 21 passed (after `ci/prepare.py` generates the
  git-ignored `google-services.json` and `local.properties`).
- Firebase Python suite: 7 passed.
- Edge-function Node suites: `delete-account-secure` deletion tests pass.

## Not verified in this environment

No connected physical Android device or local emulator is available in this
workspace. Actual incoming-call audio, OEM background push delivery, real-mailbox
receipt, Google sign-in with a live OAuth client, and preservation of local and
account data across a hardware update remain unverified. A matching APK
certificate cannot substitute for those observations. Google Play publication
remains separate and is not part of this qualification.
