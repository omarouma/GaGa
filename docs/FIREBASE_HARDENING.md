# Firebase project hardening — project `oumagachat`

The repository side of Firebase is already correct: the rules tests pass
(7/7), the database rules default-deny, and no private key is tracked in git.
What remains are **project-level settings** that can only be changed in the
Firebase and Google Cloud consoles. This document lists each one, why it
matters, and the exact value to use.

Project facts:

| Field | Value |
|---|---|
| Project ID | `oumagachat` |
| Project number | `545448312835` |
| Android package | `gagachat.app` |
| App ID | `1:545448312835:android:d71f67bf2c8f96f4cd8e36` |
| Web API key | `AIzaSyDae1gz_UQ0jHMyekzLkHpBJaauha_xgQM` |
| RTDB URL | `https://oumagachat-default-rtdb.asia-southeast1.firebasedatabase.app` |
| Storage bucket | `oumagachat.firebasestorage.app` |

## 1. Restrict the Android API key

The API key is embedded in every APK — that is expected and not a secret. What
makes it dangerous is leaving it unrestricted, because then anyone can use it
from any app or server against your project.

**Google Cloud Console → APIs & Services → Credentials → the Android key →
Application restrictions → Android apps.** Add two entries:

| Package name | SHA-1 |
|---|---|
| `gagachat.app` | `cd2f9de5f1932c836d79573726e1033de44bedf9` (upload key, direct APK) |
| `gagachat.app` | the Play App Signing SHA-1 shown in Play Console → App integrity |

Then under **API restrictions**, limit the key to only the APIs GaGa uses:

- Firebase Installations API
- Firebase Cloud Messaging API
- Identity Toolkit API (Firebase Auth)
- Token Service API

Do **not** leave "Don't restrict key" selected. If the key is used by a web
surface, create a *separate* browser key restricted by HTTP referrer instead of
loosening this one.

## 2. Turn on App Check

App Check stops clients that are not your real app from calling Firebase. GaGa
uses Firebase for Auth, FCM and the RTDB mirror, so attestation protects all
three.

1. **Firebase Console → App Check → Apps → `gagachat.app`**
2. Provider: **Play Integrity** for Play-installed builds, with the **debug**
   provider enabled only for debug builds.
3. Register the app, then set enforcement to **Enforced** for:
   - Cloud Firestore
   - Realtime Database
   - Cloud Storage
   - Firebase Auth (after a soak period)
4. Roll out in monitor mode first and watch the App Check metrics for a day
   before enforcing, so a missing token does not lock users out.

## 3. Provision Cloud Storage (requires Blaze)

`storage.rules` is ready, but the project is on the **Spark plan**, so no
storage bucket exists and the rules cannot be deployed. GaGa stores chat media
in Supabase, so this is not blocking the app — it only matters if you move media
to Firebase.

If you enable Blaze:

```bash
firebase deploy --only storage --project oumagachat
```

Set a budget alert before enabling billing. A messaging app with media uploads
can generate egress cost quickly.

## 4. Realtime Database rules

`database.rules.json` denies by default at the root and only opens
`presence/$uid` and `status/$uid` to the authenticated owner. `typing`,
`signaling` and `receipts` are explicitly closed. Deploy with:

```bash
firebase deploy --only database --project oumagachat
```

Verify with the emulator before deploying:

```bash
firebase emulators:exec --only database "python3 -m unittest discover -s firebase/tests"
```

## 5. Rotate the Admin SDK key

See `docs/FIREBASE_ADMIN_KEY_REVOCATION.md`. The key is **still active** as of
2026-11-01. Rotate in the order given there: create new → update the Supabase
edge-function secret → deploy → delete old.

## 6. Email and auth settings

- **Authentication → Sign-in method → Email/Password**: enabled.
- **Authentication → Settings → Authorized domains**: `gagachat.app`,
  `oumagachat.firebaseapp.com`, `oumagachat.web.app`.
- **Email templates**: set the sender name to "GaGa Chat" and add the
  `gagachat.app` domain to the authorized senders so verification mail does not
  land in spam.
- **Password policy**: minimum 8 characters, require a number.

## Checklist

- [ ] Android API key restricted to package + SHA-1 and limited APIs
- [ ] App Check registered with Play Integrity
- [ ] App Check enforced on Firestore, RTDB, Storage
- [ ] RTDB rules deployed and emulator-tested
- [ ] Storage provisioned on Blaze (only if media moves to Firebase)
- [ ] Admin SDK key rotated and old key deleted
- [ ] Authorized domains and email templates set
