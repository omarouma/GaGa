# GaGa Chat — whole-app production review (2.8.20)

**Baseline:** `omarouma/GaGa` @ `12bc7b1` (tag `android-2.8.20`), package
`gagachat.app`, version **2.8.20 / versionCode 75** (compileSdk 36, targetSdk 36,
minSdk 26).

**Method:** static review of the native Android project (28 Gradle build scripts,
433 Kotlin files), the Supabase backend (10 Edge Functions, 68 SQL migrations),
the release/qualification documents, and the published 2.8.20 artifact itself
(downloaded from the live `/downloads/gaga-latest.apk` redirect and inspected
with `androguard` + a DEX string scan). No physical device or Play Console
access was available in this environment.

This report records the state of the app at 2.8.20, the defects confirmed and
addressed in this pass, and the blockers that remain outside the reach of a
code-only review.

---

## 1. Verdict

The app is **feature-complete and internally consistent** for the 2.8.x release
line. It is a local-first native client (Room cache + outbox + optimistic
messaging) on top of Supabase and Firebase, with LiveKit for calling. The 2.8
"Momentum" redesign is applied through shared components, so the primary
surfaces render with a single green design system.

It is **not yet a "publish to everyone today" candidate**, but the remaining
gaps are *operational* (device QA, Play Console publication, live migration
reconciliation, credential rotation), not missing features.

## 2. Published artifact verification

The shipped 2.8.20 APK was downloaded and verified end to end:

| Check | Result |
| --- | --- |
| HTTP status | `200` |
| Size | 31,046,276 bytes (matches `android.json` `sizeBytes`) |
| SHA-256 | `fa67ccedf78027115e2c037fca4cd3360cbaf5544633532598f29c2db7866d5c` (matches manifest) |
| Package | `gagachat.app` |
| Version | 2.8.20 / versionCode 75 |
| min / target SDK | 26 / 36 |
| Signature | v2 + v3, certificate `dd6b6f16…19af13` |
| Debuggable | no (`android:debuggable` absent) |
| `allowBackup` | `false` |
| Secret strings in DEX | none (`service_role`, `BEGIN PRIVATE KEY`, `sb_secret` — 0 hits) |

The live `/download` page reports "Version 2.8.20 (build 75)", and
`firebase.json` redirects `/downloads/gaga-latest.apk` to the same Supabase
storage object whose hash is recorded in `hosting/public/app-updates/android.json`.

## 3. Manifest and permission hygiene

The merged manifest of the shipped APK was inspected. The previously declared
`FOREGROUND_SERVICE_MEDIA_PROJECTION` and `FOREGROUND_SERVICE_PHONE_CALL`
permissions, and the LiveKit `ScreenCaptureService`, carry `tools:node="remove"`
and are **absent from the shipped binary**. This closes the apparent Play-policy
concern raised by their presence in source: they are not requested at runtime.

`GagaFirebaseMessagingService` is declared `exported="false"` and
`directBootAware="true"` with a `MESSAGING_EVENT` intent filter, which is the
correct shape for FCM delivery.

## 4. Backend review

- **Supabase**: 10 Edge Functions (`chain-wallet`, `create-call`,
  `delete-account-secure`, `firebase-token`, `friend-event-push`, `link-preview`,
  `livekit-token`, `send-fcm-push`, `translate-message`, `view-once-photo`).
  RLS is enabled across user-owned tables; the `delete_own_account` RPC is
  granted to `authenticated` only and revoked from `public`/`anon`.
- **Firebase**: FCM HTTP v1, Analytics and Crashlytics are wired through
  `ci/backend-public.json`; the Admin service-account credential is supplied as
  project secrets and is not present in any repository file or artifact.
- **LiveKit**: room tokens are minted server-side by `livekit-token`; the client
  never holds the API secret.

### 4.1 Account deletion (#148)

`delete-account-secure` removes Supabase Storage media through the
`gaga_deletion_media` RPC and finalizes the Supabase account with
`delete_own_account`. It does **not** yet remove Firebase Auth, Firestore, RTDB
or Firebase Storage state. This is tracked as a P0 code gap; see the companion
change set that adds idempotent cross-provider cleanup and a durable deletion
tombstone.

### 4.2 Notifications (#135)

`PushHandler` correctly gates on session, recipient policy, preview and sound
settings, and default-denies unaddressed personal/unknown events. It does **not**
yet honor per-conversation mute, and `NotificationHelper.showMessage` uses a
single global `BigTextStyle` group rather than `MessagingStyle` with inline
reply. See the companion change set.

## 5. Documentation drift (fixed in this pass)

The following were stale and have been corrected:

- Root `README.md` reported 2.8.14 / versionCode 69 → now 2.8.20 / 75.
- `android-native/CHANGELOG.md` stopped at 2.8.17 → added 2.8.18, 2.8.19, 2.8.20.
- `android-native/play/store-listing.md` targeted 2.8.19 / 74 → now 2.8.20 / 75.

## 6. Remaining work outside a code-only review

These require credentials or hardware and cannot be completed from this
environment:

1. **Play Console publication.** `android.json` still reports
   `channels.play.versionCode: 0`; the app is not on a Play track.
2. **Play upload-key pin reconciliation.** `ci/release-signing-public.json` pins
   `a51b9841…20e9`, which does not match the direct-APK certificate
   `dd6b6f16…19af13`. The two identities are intentionally independent, but the
   Play identity must be confirmed once the Play app exists.
3. **GitHub Actions release secrets.** `GAGA_RELEASE_*` secrets are empty, so the
   signed-release workflow cannot run unattended.
4. **Physical-device QA.** Incoming-call audio, OEM background push, real
   mailbox delivery and data preservation across a hardware update are unverified.
5. **Live Supabase migration reconciliation.** The live project has more applied
   migrations than the repository records; drift must be reconciled before the
   next schema change.
6. **Firebase Admin key rotation.** The previously exposed key should be rotated
   and the project secrets updated.
7. **Google sign-in activation.** The feature is staged behind
   `GoogleCredentialSignIn.enabled = false`; enabling it requires a verified
   OAuth client and a deliberate release decision.
