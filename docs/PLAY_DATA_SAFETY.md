# Play Console — Data safety answers for GaGa 2.8.21

This is the answer key for the **Data safety** section of the Play Console,
derived from the actual 2.8.21 build rather than from intent. Every claim below
was checked against the merged manifest and the dependency graph, so the form
and the app agree.

Re-verify with:

```bash
A=$ANDROID_HOME/build-tools/35.0.0/aapt2
$A dump permissions release-2.8.21/GaGa-2.8.21-release-unsigned.apk
grep -n "firebase" android-native/app/build.gradle.kts
```

## What the build actually does

| Signal | Finding |
|---|---|
| Firebase Analytics | **Not included.** `app/build.gradle.kts` deliberately omits it, so no `AD_ID` permission and no background event collection. |
| Firebase Crashlytics | **Included.** Crash stack traces and device/app state are sent to Google. |
| Firebase Messaging (FCM) | Included — a push token is issued and stored. |
| Supabase | Primary backend: auth, messages, media, groups, calls. |
| LiveKit | WebRTC SFU for audio/video; media is relayed, not recorded. |
| Advertising SDKs | **None.** No AdMob, no Meta Audience Network, no mediation. |
| Third-party analytics | **None.** No AppsFlyer, Sentry, Mixpanel or Amplitude. |

## Declarations to submit

### Data collected and shared

| Category | Collected | Shared | Purpose | Notes |
|---|---|---|---|---|
| **Personal info → Email address** | Yes | Yes (Supabase, Firebase) | Account management, app functionality | Required to sign up. |
| **Personal info → Phone number** | Yes (optional) | Yes (Supabase) | Account management | Only if the user adds one. |
| **Personal info → Name** | Yes | Yes (Supabase) | App functionality | Display name. |
| **Contacts** | Yes (optional) | No | App functionality | Read only when the user taps "find friends" or picks a contact. Never uploaded in bulk. |
| **Messages → In-app messages** | Yes | Yes (Supabase) | App functionality | Text, voice notes, media. |
| **Photos and videos** | Yes | Yes (Supabase storage) | App functionality | Only files the user chooses to send. |
| **Audio → Voice recordings** | Yes | Yes (Supabase) | App functionality | Voice notes and call audio (relayed, not stored). |
| **Location → Approximate & precise** | Yes (optional) | Yes (Supabase) | App functionality | Only when the user shares a location in a chat. Not collected in the background. |
| **App activity → Other in-app actions** | Yes | Yes (Supabase) | App functionality | Membership, roles, call participation. |
| **App info and performance → Crash logs** | Yes | Yes (Crashlytics / Google) | Analytics (diagnostics) | Stack traces, device model, OS version. |
| **Device or other IDs** | Yes | Yes (Firebase) | App functionality | FCM registration token. **No advertising ID.** |

### Security practices

- **Data is encrypted in transit** — Yes. All traffic is HTTPS/TLS (Supabase,
  Firebase, LiveKit).
- **Data is encrypted at rest** — Yes for the managed backends (Supabase and
  Firebase encrypt at rest). Do not claim client-side encryption: GaGa does not
  implement E2EE.
- **You can request that data be deleted** — Yes.
  `https://gagachat.app/delete-account` and in-app **Settings → Delete account**.
- **Committed to the Play Families policy** — No (the app is not directed at
  children).
- **Independent security review** — No. Do not tick this.

### Data types explicitly NOT collected

Advertising ID, precise background location, health data, financial info
(card/bank numbers), web browsing history, installed-app list, SMS/call log.

> **Wallet caveat.** GaGa has an in-app coin ledger. Coins are earned and spent
> inside the app; no card or bank data is collected and no real-money transfer
> occurs. If that ever changes, this form and the **Financial features**
> declaration must be updated together.

## Content rating questionnaire

| Question | Answer |
|---|---|
| Category | Communication |
| Violence, blood, sexuality, nudity, profanity | No |
| Controlled substances | No |
| Gambling / simulated gambling | No |
| User-generated content shared with other users | **Yes** — messages, photos, voice notes |
| Users can interact online | **Yes** |
| Users can share their location | **Yes** |
| Digital purchases | No (coins are not sold for money) |
| Expected rating | **Teen / PEGI 12** because of unmoderated user-generated content and user interaction |

Because UGC is possible, Play expects a moderation and reporting story. GaGa
ships block, report and message-request controls; state that in the review notes.

## Target audience and content

- **Age groups:** 13+ only. Do not select any group under 13.
- **Appeals to children:** No.
- **Ads:** No ads.

## Permissions justification (App content → Sensitive permissions)

| Permission | Justification to paste |
|---|---|
| `CAMERA` | Take photos and videos to send in chats, and enable the front camera during video calls. |
| `RECORD_AUDIO` | Record voice messages and transmit microphone audio during voice and video calls. |
| `ACCESS_FINE_LOCATION` / `ACCESS_COARSE_LOCATION` | Share the user's current location in a chat when the user explicitly chooses to. Never used in the background. |
| `READ_CONTACTS` | Let the user find people they already know. Contacts are matched on-device and are not uploaded in bulk. |
| `MANAGE_OWN_CALLS` | Integrate GaGa calls with the Android telecom framework so calls ring and appear in the system call UI. |
| `FOREGROUND_SERVICE_CAMERA` / `FOREGROUND_SERVICE_MICROPHONE` | Keep an active call running while the app is in the background. |
| `POST_NOTIFICATIONS` | Show message and incoming-call notifications. |
| `USE_FULL_SCREEN_INTENT` | Show the incoming-call screen over the lock screen. |
| `REQUEST_IGNORE_BATTERY_OPTIMIZATIONS` | Ask the user to exempt GaGa so incoming calls are not delayed by Doze. |
| `USE_BIOMETRIC` / `USE_FINGERPRINT` | Available for an optional app lock. Declared by the AndroidX security stack. |

## Financial features declaration

Answer **"My app does not provide financial features"** *only if* coins cannot
be bought with real money and no transfer of value occurs. Confirm this with the
owner before submitting. If coins are ever purchasable, the app must declare
financial features and use Play Billing for the purchase.

## Review notes to give the reviewer

```
GaGa is a messaging and calling app. Sign in with any email address; no phone
number is required. Two accounts are needed to exercise chat and calls — the
reviewer may create a second account with a different email.

Group calls: create a group, add a second account, then tap the call button.
Group invites: open a group → Invite → copy link, then open it on the second
account.

The wallet shows an in-app coin ledger only. No payment is collected and no
money can be withdrawn.
```
