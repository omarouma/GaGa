# GaGa 2.8.26 — Source Review & Production Build

## Scope

This document records the review of the latest GaGa Android source (branch
`integration/2.8.26-final`, candidate **2.8.26 / versionCode 81**) for
development and improvement opportunities, separates genuinely implemented
features from decorative or stubbed UI, and describes the production release
build produced from that source.

The review is based on the actual source tree, not on screenshots or release
notes. Every claim below is backed by a file path that can be inspected.

## Method

- Enumerated all 13 feature modules and 7 core modules (462 Kotlin sources,
  70 JVM test files).
- Searched the entire main source set for `TODO`, `FIXME`, `HACK`,
  `NotImplementedError`, `TODO()` — **zero matches**.
- Searched for placeholder/stub/"coming soon"/"not implemented" markers and
  classified each hit: all remaining hits are either Compose `placeholder`
  parameters (text-field hints) or deliberate `ComingSoonRow` entries in the
  Business/Plans settings sections, which are visually labelled and do not
  pretend to work.
- Traced the call path for each high-risk feature (calls, E2EE, screen share,
  notifications, media upload, wallet) from UI → ViewModel → repository →
  network DTO → backend contract.

## Verified real implementations

| Area | Evidence | Status |
|---|---|---|
| 1:1 and group calling | `feature/calls/.../call/LiveKitCallManager.kt` — full room lifecycle, reconnect policy, audio-device listener, foreground service, peer refresh, talk-time accounting | Real |
| LiveKit token issuance | `core/network/.../rest/SupabaseRestApi.kt:587` `getLiveKitToken()` → `livekit-token` Edge Function | Real |
| Screen sharing | `feature/calls/.../call/ScreenShareController.kt` — MediaProjection params, dedicated notification channel `gaga_screen_share`, stop callback | Real |
| Call E2EE | `feature/calls/.../call/CallE2ee.kt` + `buildRoomOptions(...)` wiring `E2EEOptions` | Real (hardened in this change) |
| Message send/receive | `feature/chat` repository + Room outbox (`sync/outbox`) with offline queue and duplicate-send protection | Real |
| Attachments | Photo, camera, video, audio, document, location, contact, poll, scheduling entry points in composer | Real |
| Voice notes | Recording amplitude samples, cancel/send, seek, playback speed | Real |
| Message actions | Reply, react, edit, forward, copy, delete, delete-for-me, save, save-to-device, translate, message info, multi-select | Real |
| Document scanner | ML Kit Document Scanner launcher, multi-page JPEG+PDF, cache copy, sequential on-device OCR | Real |
| Translation | Consent-gated cloud translation via authenticated Edge Function, chunking (4,500 chars), stale-response cancellation, 25 s timeout | Real |
| Group roles | `feature/groups` role model and permission checks | Real |
| Wallet | `feature/wallet` repository backed by live tables | Real |
| Notifications | Reply receiver, per-conversation mute, FCM | Real |

## Improvement implemented in this change: call E2EE key handling

### The weakness

The previous `CallE2ee` derived the encryption key as
`SHA-256("gaga-call-e2ee-v1:" + callId)`. The salt is compiled into the APK, so
anyone who reverse-engineers the app and learns a call id can derive the key.
The file's own KDoc admitted this was "a shared-secret scheme rather than a full
key exchange" and named the fix: have the `livekit-token` Edge Function return a
random per-call key.

### The change

1. **`CallE2ee` now prefers a server-issued key.** New API:
   - `enum class KeySource { SERVER, DERIVED, NONE }`
   - `data class Setup(options: E2EEOptions?, source: KeySource)`
   - `setupFor(callId, serverKey)` — uses a validated 256-bit server key when
     present (`SERVER`), otherwise falls back to the derived key (`DERIVED`),
     otherwise returns `NONE`.
   - `normaliseServerKey(key)` — accepts only 64 hex characters, trims and
     lowercases, rejects malformed input so a bad backend response cannot
     silently weaken a call.
2. **`LiveKitTokenResponse` gained `@SerialName("e2ee_key") e2eeKey: String?`.**
   The field is optional, so old servers keep working via the derived fallback.
3. **`LiveKitCallManager` passes `token.e2eeKey` into `CallE2ee.setupFor(...)`**
   and reports `isEncrypted` from `source != NONE && room.e2eeManager != null`,
   so the shield badge reflects real encryption rather than merely "options
   were non-null".
4. **Unit tests** in `feature/calls/src/test/.../CallE2eeTest.kt` pin key
   validation, rejection of malformed keys, derivation stability and the
   no-key path.

### Backend follow-up (required to activate the strong path)

The `livekit-token` Edge Function must generate a random 32-byte key per call
and return it as `e2ee_key` (lowercase hex) in the JSON response. Until it does,
clients transparently use the derived fallback, so this change is backward
compatible and safe to ship now. The Edge Function change is deliberately kept
out of this Android release because it is a separate deployable.

## Remaining gaps (honest list)

These are not implemented and are **not** represented by fake controls:

- Individual message pinning (only conversation pinning exists).
- General disappearing messages / retention policy (only view-once media and
  expiring live location exist).
- Stickers and GIFs (emoji only).
- Voice-message transcription.
- Fully browsable shared-media lists for every attachment category.
- Per-chat notification duration, sound and vibration customization.
- Bengali OCR (bundled ML Kit Latin/Chinese models do not support it).
- Business/Plans settings sections are explicitly marked "Coming soon".

Each of these needs a backend contract (persistence, access control, realtime
sync, retention) before UI is added. Shipping a control without the backend is
the failure mode this review is designed to prevent.

## Production build

- Toolchain: JDK 17, Android SDK platform 36, build-tools 36.0.0, Gradle 8.11.1,
  AGP 8.10.1.
- Release config: R8 minify + resource shrinking, v1/v2/v3 signing enabled.
- Artifacts: `app-release.apk` (unsigned unless a keystore is supplied) and
  `app-release.aab`.
- Gate: `ci/verify_play_upload.py` checks single signer, pinned SHA-256,
  package `gagachat.app`, versionCode > 76, versionName `2.8.26`, targetSdk ≥ 35,
  not debuggable, not testOnly.

### Signing constraint

The canonical production identity is
`SHA-256 dd6b6f16…af13 / SHA-1 cd2f9de5…edf9`
(`ci/signing-identities.json`, `ci/release-signing-public.json`). Its **private
key is not present in this build environment**. A Play-publishable artifact
therefore requires the owner to supply `gaga-release.jks` (or set the
`GAGA_RELEASE_STORE_FILE`, `GAGA_RELEASE_STORE_PASSWORD`,
`GAGA_RELEASE_KEY_ALIAS`, `GAGA_RELEASE_KEY_PASSWORD` secrets) and rebuild.
Signing with a new key here would produce a different identity, which Android
rejects as an in-place update and which `signing-identities.json` records as a
rejected candidate. That substitution is intentionally not made.
