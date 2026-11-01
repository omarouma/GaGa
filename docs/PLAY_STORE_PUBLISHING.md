# Publishing GaGa to Google Play

This is the complete path from "AAB on disk" to "searchable on the Play Store in
every country". It assumes the Play Console account exists and the app
`gagachat.app` has been created.

## 0. Preconditions

| Item | Status |
|---|---|
| Signed AAB | `release-2.8.21/GaGa-2.8.21-release.aab` (unsigned — needs your upload keystore) |
| `targetSdk` | 36 — satisfies Play's current target-API requirement |
| `minSdk` | 26 (Android 8.0) — covers ~98% of active devices |
| ABIs | `arm64-v8a`, `armeabi-v7a` — every real Android phone |
| Permissions | camera/mic/foreground-service only; the 2.8.19 media-projection and phone-call regressions are gone |
| Privacy policy URL | `https://gagachat.app/privacy` |
| Account deletion URL | `https://gagachat.app/delete-account` |
| Terms URL | `https://gagachat.app/terms` |

## 1. Finish the domain ownership proof first

Play Console will not let you publish while the `gagachat.app` ADI claim is
pending. See `docs/ADI_OWNERSHIP_PROOF.md`. Do this before anything else — it is
the single blocker.

## 2. Build a signed AAB with your upload key

```bash
cd android-native
export GAGA_RELEASE_STORE_FILE=/secure/gaga-upload.jks
export GAGA_RELEASE_STORE_PASSWORD=…
export GAGA_RELEASE_KEY_ALIAS=…
export GAGA_RELEASE_KEY_PASSWORD=…
./gradlew :app:bundleRelease
```

Verify:

```bash
$ANDROID_HOME/build-tools/35.0.0/apksigner verify --print-certs \
  app/build/outputs/apk/release/app-release.apk | grep SHA-256
# must be DD:6B:6F:16:…
```

Keep `mapping.txt` (R8 output). Play needs it to de-obfuscate crash reports;
upload it under **App bundle explorer → Deobfuscation file**.

## 3. Create the store listing

Under **Grow → Store presence → Main store listing**, paste the copy from
`android-native/play/store-listing.md`. That file is rendered from
`android-native/play/listing.json`, which is validated by
`python3 android-native/play/validate_listing.py`. Do not retype the copy here:
the two used to disagree, and one version claimed "HD voice" and "live
location", neither of which the build guarantees.

- **App name** — `GaGa Chat: Messages & Calls` (27/30 chars)
- **Short description** — `Chat, call, share photos and keep everyday plans organized with GaGa Today.` (75/80)
- **Full description** — 1648/4000 chars, in `listing.json`. Lead with what it
  does, then features, then privacy. Do not use "best", "#1", or competitor
  names; Play rejects superlatives and impersonation.
- **App icon** — 512×512 PNG, 32-bit, no alpha. Use `hosting/public/assets/logo-512.png`
  after flattening alpha.
- **Feature graphic** — 1024×500 PNG/JPG, no alpha, no device frames.
- **Phone screenshots** — at least 4, 16:9 or 9:16, min 320px, max 3840px.
  Capture: chat list, a conversation, an active video call, and the group call grid.
- **Category** — Communication. **Tags** — Messaging, Calling.

## 4. Complete the declarations

Play will not publish without these, and each is a rejection risk if answered
carelessly:

- **Data safety form** — use the answer key in `docs/PLAY_DATA_SAFETY.md`. It is
  derived from the merged 2.8.21 manifest and the dependency graph, and it
  records the two facts that are easy to get wrong: Firebase Analytics is *not*
  bundled (so no advertising ID), and Crashlytics *is* (so crash logs are
  collected and shared with Google).
- **Content rating questionnaire** — messaging apps typically land at
  "Everyone" or "Teen" depending on user-generated content and moderation.
- **Target audience** — 13+ (or 18+ if you do not moderate content).
- **Ads declaration** — "No ads".
- **News app** — No.
- **COVID / health** — No.
- **Financial features** — GaGa has a wallet/coins feature. If coins are
  purchasable with real money, you must declare "Financial features" and comply
  with Play's payments policy. If coins are purely earned in-app and never
  bought, declare that explicitly. **This is the most likely rejection point.**
- **Government app** — No.
- **Foreground service permissions** — camera, microphone and
  `MANAGE_OWN_CALLS` need a written justification in the declaration form.

## 5. Set up Play App Signing

Play re-signs your AAB with a Google-held key. That key's SHA-256 is what
actually signs the app users install — and it must be in `assetlinks.json` for
App Links to work.

1. **Release → Setup → App signing**
2. Choose **Use Play App Signing** (default for new apps).
3. After the first upload, copy the **App signing key certificate SHA-256**.
4. Add it to `hosting/public/.well-known/assetlinks.json`.
5. `firebase deploy --only hosting`.

> The `assetlinks.json` in this repo currently lists 16 fingerprints, which is
> more than necessary. Once you have the Play App Signing certificate, prune the
> list to exactly three: the Play App Signing cert, the upload key
> (`DD:6B:6F:16:…`), and the ADI key (`AB:1B:98:41:…`). Extra entries are
> harmless functionally but make the file hard to audit.

## 6. Roll out in stages

1. **Internal testing** — up to 100 testers by email. Upload the AAB, add
   yourself, install from the opt-in link, and smoke-test: sign-up, 1:1 message,
   1:1 call, group message, group call, invite link, push notification,
   update banner.
2. **Closed testing** — 20+ testers for 14 days. Google requires a closed test
   before production for **new personal developer accounts** created after
   Nov 2023. Do not skip this; it is a hard gate.
3. **Production** — staged rollout at 5% → 20% → 50% → 100%, watching
   Android vitals (crash rate, ANR rate) at each step.

## 7. Country availability

Under **Release → Production → Countries/regions**, select **all countries**.
Nothing in GaGa is region-restricted, and the app has no hard dependency on a
service that is blocked anywhere. Two caveats worth knowing:

- **China** — Google Play is not available, so the listing is moot there.
- **Huawei devices without Google Mobile Services** — FCM push will not work.
  In-app messaging and calls still function while the app is open, but
  background notifications require GMS. Document this in the listing if you
  expect significant Huawei traffic.

## 8. Post-launch

- Add the Play listing URL to `hosting/public/index.html` (`sameAs` and a
  "Get it on Google Play" badge) and to `app-updates/android.json`
  `channels.play`.
- Set `channels.play.versionCode` so the in-app updater prefers Play over the
  direct APK for Play-installed users.
- Watch **Android vitals** daily for the first week.
- Keep the direct APK channel alive for users who cannot use Play.

## Checklist

- [ ] ADI domain claim approved
- [ ] Signed AAB uploaded with upload key
- [ ] `mapping.txt` uploaded
- [ ] Store listing complete (icon, feature graphic, 4+ screenshots)
- [ ] Data safety form submitted
- [ ] Content rating questionnaire completed
- [ ] Financial features declaration (wallet/coins) resolved
- [ ] Play App Signing cert added to `assetlinks.json` and deployed
- [ ] Internal test passed
- [ ] Closed test 14 days (if required)
- [ ] Production staged rollout started
- [ ] All countries selected
