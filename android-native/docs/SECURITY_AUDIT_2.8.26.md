# GaGa 2.8.26 — Security & Release-Readiness Audit

**Branch:** `design/gaga-premium-final-ui-2026-12-01` (PR #190, draft)
**Package:** `gagachat.app` · versionCode `81` · versionName `2.8.26`
**Scope:** static gates, merged release manifest, credential handling, logging,
network policy, backup policy, R8 keep rules. No penetration testing was
performed and no live backend was attacked.

## Static gates — all pass

| Gate | Result |
| --- | --- |
| `test_release_privacy` | OK, 5 tests |
| `test_signing_identity` | OK, 10 tests |
| `test_play_update_policy` | OK, 2 tests |
| `test_release_version_consistency` | OK, 3 tests |
| `test_firebase_public_client_config` | OK, 7 tests |
| `test_contact_card_migration` | OK |
| `test_verify_production_release` | OK, 7 tests |
| `verify_release_privacy.py` | Credential scan passed |
| `hosting/tests/*` (5 suites) | OK |
| `firebase/tests/test_firestore_index_config.py` | OK |
| `firebase/tests/test_firestore_security_rules.py` | OK |

Invocation note: the gates are standalone modules under `ci/`, not a `ci.tests`
package. Run them as `PYTHONPATH=ci:. python3 -m unittest ci.<name>`.

## Merged release manifest

- `android:debuggable` and `android:testOnly` are **absent** — correct for release.
- `android:allowBackup="false"`, with `dataExtractionRules` and
  `fullBackupContent` both excluding `gaga_secure_session.xml`, `gaga.db`
  (plus `-shm`/`-wal`) and `media_cache`. Tokens and message history cannot
  leave the device through Google backup or device-to-device transfer.
- `android:networkSecurityConfig` sets `cleartextTrafficPermitted="false"` with
  system trust anchors only. No user-added CA is trusted, so traffic cannot be
  intercepted by a user-installed certificate.
- Every app-owned component is `exported="false"`: `ScreenCaptureService`,
  `GagaFirebaseMessagingService`, `NotificationReplyReceiver`,
  `ActiveCallService`, `InitializationProvider`, `FileProvider`.
- `MainActivity` is `exported="true"`, which is required for `MAIN`/`LAUNCHER`.
  It also carries the `gagachat://` custom-scheme filter and an `autoVerify`
  https App Link for `gagachat.app`. Deep-link arguments must therefore be
  treated as untrusted input; the existing code resolves ids through the
  repository rather than trusting the URI.
- Third-party exported components are all framework/library defaults
  (`FirebaseInstanceIdReceiver`, `ProfileInstallReceiver`, `SystemJobService`,
  `RevocationBoundService`, `DiagnosticsReceiver`, Firebase Auth
  `GenericIdpActivity`/`RecaptchaActivity`). None is app-authored.
- `FileProvider` exposes only four app-private paths (`profile_qr/`,
  `chat_camera/`, `documents/`, `updates/`) — never the filesystem root.

## Credential handling

- Session tokens live in `EncryptedSharedPreferences` with a hardware-backed
  `MasterKey` (AES256-GCM), key names encrypted with AES256-SIV and values with
  AES256-GCM. A corrupted or invalidated store is deleted and rebuilt rather
  than crashing (`SessionStore.resetStore()`).
- No `service_role` key, private key, or signing material exists anywhere in the
  tracked tree. `verify_release_privacy.py` confirms this.
- The Supabase **anon** JWT and the Firebase client API key in
  `ci/backend-public.json` / `local.properties` are public-by-design identifiers;
  access control is enforced by Postgres RLS and Firestore rules, whose suites
  pass above. They are not secrets.
- No hardcoded test credentials, auth bypass, or `allowAll` path was found. The
  only matches were an `androidTest` fixture contact and a hex character set.

## Logging

- `AndroidAppLogger` gates `d`/`i`/`w` behind `BuildConfig.DEBUG`, so they are
  no-ops in release. `e` is always emitted but callers pass non-sensitive
  metadata, and `redact()` masks identifiers to their first four characters.
- `proguard-rules.pro` additionally strips `Log.v` and `Log.d` via
  `-assumenosideeffects`, so even accidental direct calls are removed from the
  release bytecode.
- `CrashReporter` writes only build/device metadata plus the stack trace. It does
  not serialise session state, message bodies, or tokens.

## R8 / resource shrinking

Verified against the built release APK:

- `drawable/ic_call_status`, `string/default_web_client_id` and
  `raw/gaga_message` all survive with flags `0x0` (not stripped). These are the
  three `getIdentifier` lookups that the resource shrinker cannot see.
- `mapping.txt` retains 98 `$$serializer` classes unobfuscated, plus 9,475
  LiveKit and 8,129 kotlinx.serialization entries.
- `proguard-rules.pro` keeps LiveKit/WebRTC (`io.livekit.**`,
  `livekit.org.webrtc.**`, `org.webrtc.**`), Firebase, Ktor, Room database
  subclasses, and Kotlin serialization metadata.

## Residual risks and follow-ups

1. **`/workspace/sign-release.sh` only warns on a certificate fingerprint
   mismatch.** It should `exit 1` instead. The CI workflow already aborts, so
   this is a local-tooling weakness, but it is the kind of gap that lets a
   throwaway key produce a file named "signed".
2. **A third throwaway certificate was found** on pre-existing artifacts:
   SHA-256 `1b7c2dc7…`, not the pinned `dd6b6f16…`, despite copying the
   production DN. Recorded in `/workspace/QUARANTINE_IMPOSTOR_ARTIFACTS.txt`.
3. **`READ_CONTACTS`, `ACCESS_FINE_LOCATION`, `CAMERA`, `RECORD_AUDIO`** are
   broad permissions. Each must have a Play Console declaration and an in-app
   rationale; this cannot be verified from the repo alone.
4. **No instrumented/device security testing** was possible — no emulator, AVD
   or adb device in this sandbox. Root-detection, tamper-resistance and
   screenshot-protection behaviour are unverified.
5. **No dependency-vulnerability scan** was run. A CVE sweep of the resolved
   Gradle graph is still outstanding.
