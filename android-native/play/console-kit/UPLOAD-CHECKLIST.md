# GaGa 2.9.0 — Google Play Console upload checklist

Everything in this folder is what you upload or paste into Play Console.
Work top to bottom; step 1 is the one that can block everything else.

---

## 0. What is in this folder

| File | Where it goes in Play Console |
|---|---|
| `GaGa-2.9.0-release.aab` | Production → Create new release → Upload |
| `upload_certificate.pem` | Setup → App signing → Upload key certificate (only if you request an upload-key reset) |
| `icon-512.png` | Store listing → App icon (512×512, 32-bit PNG) |
| `feature-graphic-1024x500.png` | Store listing → Feature graphic (1024×500) |
| `screenshots/` | Store listing → Phone screenshots (2–8 images) |
| `store-listing.md` | Copy/paste source for name, short + full description, What's new |
| `DATA-SAFETY.md` | App content → Data safety |
| `CONTENT-RATING.md` | App content → Content rating questionnaire |
| `KEYSTORE-BACKUP.md` | Not uploaded — read it and back the keystore up today |

Release facts: package `gagachat.app`, versionName `2.9.0`, versionCode `82`,
minSdk 26 (Android 8.0), targetSdk 36, ABIs arm64-v8a + armeabi-v7a.

---

## 1. Decide the signing path FIRST (blocking)

The 2.9.0 build is signed with a **new** keystore:

```
alias      gaga-release
SHA-256    89:19:44:84:E9:93:21:40:24:C8:6A:F4:22:C9:71:53:AB:C4:75:D7:68:B8:1C:11:B1:E2:FF:CA:CA:01:5B:40
SHA-1      FE:C7:D8:1D:74:38:AB:E6:3D:A2:B3:70:3B:70:AA:59:22:0B:95:61
```

The previously published 2.8.20 build was signed with a different key
(SHA-256 `DD:6B:6F:16:...`).

**If `gagachat.app` already exists on Play:**
1. Play Console → your app → **Setup → App signing**.
2. If Play App Signing is on, click **Request upload key reset** and follow the
   prompts (upload `upload_certificate.pem` when asked). This keeps Google's
   app-signing key, so existing installs still update. Allowed once per app per
   12 months.
3. Wait for Google's confirmation email (usually under 48 h), then upload the AAB.

**If `gagachat.app` has never been published:** skip to step 2 — the new key is
fine, and Play App Signing will adopt it.

**If you still have the original 2.8.20 keystore:** the simplest path is to
re-sign this build with it instead. Tell me and I will rebuild.

---

## 2. Register the new SHA-1 with Firebase (blocking for Google Sign-In)

Without this, Google Sign-In on 2.9.0 fails with `DEVELOPER_ERROR (10)`.

1. Firebase console → project **oumagachat** → ⚙ Project settings → **Your apps**
   → the Android app with package `gagachat.app`.
2. **Add fingerprint** → paste `FE:C7:D8:1D:74:38:AB:E6:3D:A2:B3:70:3B:70:AA:59:22:0B:95:61`.
3. Download the refreshed `google-services.json`.
4. Also add the same SHA-1 under Google Cloud console → APIs & Services →
   Credentials → the Android OAuth client for `gagachat.app`.
5. Rebuild is only needed if you want the refreshed `google-services.json`
   baked in; the fingerprint alone is enough for sign-in to start working.

The old SHA-1 `CD:2F:9D:E5:...` stays registered so 2.8.x keeps working.

---

## 3. Create the app (skip if it already exists)

- App name: **GaGa Chat: Messages & Calls**
- Default language: English (United States)
- App or game: **App**
- Free or paid: **Free**
- Declarations: accept the Developer Program Policies and US export laws.

---

## 4. Store listing

From `store-listing.md`:

- **App name** (30 char max): `GaGa Chat: Messages & Calls`
- **Short description** (80 char max) — copy the line marked "Short description".
- **Full description** (4000 char max) — copy the block marked "Full description".
- **App icon**: `icon-512.png`
- **Feature graphic**: `feature-graphic-1024x500.png`
- **Phone screenshots**: 2–8 images, 320–3840 px, 16:9 to 9:16. See
  `screenshots/README.md` — these must be captured from the real release build.
- **Category**: Communication
- **Contact email**: your verified Play contact email
- **Website**: https://gagachat.app
- **Privacy policy**: https://gagachat.app/privacy

---

## 5. App content (all required before review)

| Section | Answer |
|---|---|
| Privacy policy | https://gagachat.app/privacy |
| App access | Provide a working test account + password in the "All functionality is restricted" flow |
| Ads | **No ads** |
| Content rating | Complete the questionnaire — see `CONTENT-RATING.md` |
| Target audience | 18+ (or 13+ if you prefer; the app has user-generated content and calls) |
| News app | No |
| COVID-19 apps | No |
| Data safety | See `DATA-SAFETY.md` |
| Government app | No |
| Financial features | **None** — do not declare wallet/money transfer |
| Health | No |
| Account deletion | https://gagachat.app/delete-account |

---

## 6. Upload the release

1. **Production → Create new release**.
2. Upload `GaGa-2.9.0-release.aab`.
3. Release name: `2.9.0 (82)`.
4. Release notes: paste the "What's new" block from `store-listing.md`
   (Play allows 500 characters per language).
5. **Save → Review release → Start rollout to Production**.

If Play warns "This APK or App Bundle is signed with the wrong key", go back to
step 1 — the upload-key reset has not completed yet.

---

## 7. After the rollout starts

- Watch **Production → Release overview** for the review status (first review of
  a new app can take several days).
- Keep the staged rollout at 20% for 24 h, then raise it.
- The website download (https://gagachat.app/download) serves the direct APK.
  Deploy the updated hosting with:

  ```bash
  cd gaga
  firebase deploy --only hosting --project oumagachat
  ```

  and upload the APK to Supabase Storage at
  `gaga-app-releases/2.9.0/GaGa-2.9.0-release.apk` so the redirect resolves.

---

## 8. Pre-flight numbers to sanity-check in the console

```
versionCode            82
versionName            2.9.0
minSdk                 26
targetSdk              36
APK SHA-256            2c3854eb7a2d389b3a7c447b2a5937cfd06a3fb3c380229ca06831e58ea2ec3c
AAB SHA-256            741d9c1348fcb2c0a70547b008ac7293d200200cec7feabc299ac0b7d4dc5527
```
