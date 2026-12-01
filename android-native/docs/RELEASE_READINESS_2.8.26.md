# GaGa 2.8.26 — Release Readiness Report

**Branch:** `design/gaga-premium-final-ui-2026-12-01` (PR #190, draft)
**Base:** `integration/2.8.26-final`
**Package:** `gagachat.app` · **versionName** `2.8.26` · **versionCode** `81`

## Bottom line

No signed APK or AAB was produced in this environment, and none is claimed. The
sandbox has no JDK, no Android SDK, no Gradle, no committed wrapper, and no
access to the release keystore, so a signed production build is not possible
here. Everything that *can* be verified without a compiler has been verified and
is listed below, together with three real release blockers that were found and
fixed, and the exact commands that produce the signed artifact on CI.

## Verified in this environment

| Gate | Result |
| --- | --- |
| `kotlin_balance.py` (all `.kt`) | 462/462 balanced |
| `icon_import_check.py` (all `.kt`) | 462/462 icon imports complete |
| `test_release_privacy` | 5/5 OK |
| `test_signing_identity` | 10/10 OK |
| `test_play_update_policy` | 2/2 OK |
| `test_release_version_consistency` | 3/3 OK |
| `test_firebase_public_client_config` | 7/7 OK |
| `test_verify_production_release` | 7/7 OK |
| `test_contact_card_migration` | OK |
| `verify_release_privacy.py` | Credential scan passed |
| `hosting/tests/*` (5 suites) | 27 tests OK |
| `firebase/tests/test_firestore_index_config.py` | 2/2 OK |
| `firebase/tests/test_firestore_security_rules.py` | 5/5 OK |

## Not verifiable here

- **Kotlin compile / unit tests / R8.** No JDK or Android SDK.
- **APK/AAB assembly and signing.** Requires the production keystore, which is
  held only in GitHub Actions secrets (`GAGA_RELEASE_KEYSTORE_BASE64`,
  `GAGA_RELEASE_STORE_PASSWORD`, `GAGA_RELEASE_KEY_PASSWORD`).
- **Emulator / device visual pass.** No emulator, no `adb`.
- **Supabase SQL suites** (`supabase/tests/*.sql`). No Postgres, Docker or
  Supabase CLI.
- **Firestore rules emulator test.** Requires the Firebase emulator, which needs
  a JVM.
- **Dispatching CI.** The automation token returns HTTP 403 on
  `actions/workflows/...` — it has no `actions:write` scope, so
  `build-signed-candidate.yml` cannot be started from here.

## Release blockers found and fixed

1. **`RELEASE.md` claimed signing was blocked.** It stated the pin was
   `PENDING_VERIFICATION` and that the identity was "blocked pending independent
   verification". The registry (`ci/signing-identities.json`) actually records a
   single production channel with `status: "verified"`, SHA-256 `dd6b6f16…`,
   byte-verified from the live 2.8.20 APK and registered with Firebase. The doc
   would have stopped a release owner from building at all. Rewritten to state
   the verified pin, both channels, and the two permanently rejected throwaway
   certificates (2.8.22 Kampala `4f23340f…`, 2.8.24 Dubai `1fcdeb9f…`).
2. **`RELEASE.md` said versionCode `80`.** `app/build.gradle.kts` is `81`.
   Corrected.
3. **`RELEASE.md` told the release owner to run `./gradlew`.** Neither `gradlew`
   nor `gradle-wrapper.jar` is committed — only `gradle-wrapper.properties`. The
   documented local build would fail immediately in a fresh clone. Replaced with
   the Gradle 8.11.1 invocation CI actually uses, plus a note on generating the
   wrapper locally.

## Open blocker that needs `workflows` permission to fix

**The build pins `buildToolsVersion = "36.0.0"` but every Android workflow only
installs `build-tools;35.0.0`.**

Both convention plugins set it explicitly:

- `build-logic/convention/src/main/kotlin/AndroidApplicationConventionPlugin.kt:22`
- `build-logic/convention/src/main/kotlin/AndroidLibraryConventionPlugin.kt:21`

All six Android workflows install only `build-tools;35.0.0`:
`build-signed-candidate.yml`, `android-repair.yml`, `android-visual-check.yml`,
`validate-groups.yml`, `gaga-play-ownership-verification.yml`,
`publish-signed-android.yml`.

AGP will normally try to auto-download the missing revision because
`android.builder.sdkDownload` defaults to true and `setup-android` accepts
licenses, so this is a fragility rather than a guaranteed hard failure. If the
download is blocked, rate-limited or the license is not accepted, the compile
stops with `Failed to find Build Tools revision 36.0.0`. It also makes every
Android run slower and non-deterministic.

The one-line fix, per workflow:

```bash
sed -i "s|build-tools;35.0.0'|build-tools;35.0.0 build-tools;36.0.0'|" \
  .github/workflows/build-signed-candidate.yml \
  .github/workflows/android-repair.yml \
  .github/workflows/android-visual-check.yml \
  .github/workflows/validate-groups.yml \
  .github/workflows/gaga-play-ownership-verification.yml \
  .github/workflows/publish-signed-android.yml
```

This cannot be applied from the automation token: pushing a change under
`.github/workflows/` is rejected with *"refusing to allow a GitHub App to create
or update workflow … without `workflows` permission"*. It must be applied by a
human or a token that has the `workflow` scope. Keep `build-tools;35.0.0`
installed as well — the signature-verification steps hardcode
`$ANDROID_HOME/build-tools/35.0.0/apksigner` and `aapt`.

## Deliberately not changed

The public download redirects in `firebase.json` still point at **2.8.20**
(`/downloads/gaga-latest.apk`, `/downloads/SHA256SUMS.txt`,
`/downloads/gaga-latest-consolidated.apk`, `/downloads/releases/2.8.20/…`). This
is correct, not stale: `check_download_targets.py --expect-version 2.8.26` flags
all four, but `RELEASE.md` requires the manifest to stay on the last *published*
version until the new artifact is built, signed, verified, uploaded and
approved. Repointing them now would serve a 404 to every user. They must be
updated as step 6 of the release gates, after upload.

## Path to a signed artifact

Signing only happens in `.github/workflows/build-signed-candidate.yml`, which
verifies the keystore fingerprint against the pin before compiling and refuses
to sign on mismatch.

1. Merge or push the release commit to a branch the workflow triggers on
   (`main`, `codex/gaga-remediation-2.8.26`, …), **or** run it manually from the
   Actions tab with "Run workflow". A token with `actions:write` is required for
   the manual path.
2. The workflow runs `verify_release_privacy.py`, restores and fingerprint-checks
   the keystore, runs `prepare.py`, then:
   `gradle -p android-native :core:model:test :feature:calls:testReleaseUnitTest :app:assembleRelease :app:bundleRelease`.
3. It then verifies the APK certificate with `apksigner`, the AAB certificate
   with `keytool` and `jarsigner`, checks package/version identity with `aapt`,
   and uploads `GaGa-2.8.26-release.apk`, `GaGa-2.8.26-release.aab`,
   `SHA256SUMS.txt` and `signature-verification.txt` as a 7-day artifact.
4. Download the artifact, confirm the SHA-256 sums, then complete the physical
   device and Play internal-track gates in `RELEASE.md`.

A green workflow is a verified *candidate*, not a release. It does not publish,
does not touch the update manifest, and does not prove device compatibility or
Play approval.
