# GaGa Chat — Google Play listing (2.8.21, versionCode 76)

> **Source of truth:** `android-native/play/listing.json`.
> This file is the human-readable view of that JSON. Edit the JSON, then run
> `python3 android-native/play/validate_listing.py` before touching the Play
> Console. The validator enforces Play's character limits and blocks
> superlatives and claims the build cannot back up.

**Status:** ready to paste. Do not publish until the ADI claim is approved, the
signed AAB is uploaded, real screenshots exist, and the Data safety answers in
`docs/PLAY_DATA_SAFETY.md` have been confirmed against the live build.

## App name (27/30)

GaGa Chat: Messages & Calls

## Short description (75/80)

Chat, call, share photos and keep everyday plans organized with GaGa Today.

## Full description (1648/4000)

GaGa Chat brings everyday conversations and the tools for organizing your day into one app.

CHAT AND CONNECT
• Send text messages and voice notes.
• Share photos, videos and documents.
• Talk in one-to-one and group conversations.
• Reply, react, forward and search across your chats.
• Find people you know and connect with a QR code.

VOICE AND VIDEO CALLS
• Make voice or video calls over Wi-Fi or mobile data.
• Start a group call and see everyone in a video grid.
• Manage microphone, speaker and camera from the call screen.
• Review missed-call history and control ringtone and notification settings.

GROUPS AND ROLES
• Create groups for friends, family or a team.
• Invite people with a shareable invite link you can revoke at any time.
• Give members a role, promote or demote them, and transfer ownership.

GAGA TODAY
• See tasks, reminders and upcoming events in one workspace.
• Create a task or reminder without losing your place in a conversation.
• Turn a message into a task, event, reminder or shared-expense plan, and confirm each suggestion before GaGa creates it.

YOUR EXPERIENCE
• Choose light or dark appearance and adjust layout and text size.
• Set Android notification channels for message and group sounds.
• Control in-app message sound, call ringtone and vibration.
• Manage privacy settings, message requests and blocked users.

GaGa is actively developed. Some features shown in previews may not be available to everyone, and call or upload quality depends on your connection and device settings.

Your privacy matters. Read how GaGa handles your data at https://gagachat.app/privacy

Website: https://gagachat.app/

## What's new (328/500)

• Start group voice and video calls from any group, with a video grid that shows every participant.
• Invite people to a group with a shareable link, and revoke it whenever you like.
• Give group members roles, promote or demote them, and transfer group ownership.
• Reliability fixes for calls, media uploads and notifications.

## Console fields

| Field | Value |
|---|---|
| App or game | App |
| Default language | English (United States) |
| Category | Communication |
| Tags | Messaging, Calling |
| Pricing | Free |
| Contains ads | No |
| Contact email | support@gagachat.app |
| Website | https://gagachat.app/ |
| Privacy policy | https://gagachat.app/privacy |

## Copy rules this listing follows

- No superlatives ("best", "#1") and no competitor names — Play rejects both.
- No "end-to-end encryption" claim: GaGa does not implement E2EE.
- No "HD voice/video" claim: quality is connection-dependent.
- No payment-service wording: the wallet is an in-app ledger, not a money
  transfer product.
- Group calls, roles and invite links are described because 2.8.21 ships them.

## Still required before upload

- [ ] ADI domain claim approved (`docs/ADI_OWNERSHIP_PROOF.md`)
- [ ] Signed AAB uploaded with the upload key
- [ ] `mapping-2.8.21.txt` uploaded as the deobfuscation file
- [ ] 4–8 real screenshots from the signed 2.8.21 build
- [ ] `icon-512.png` (no alpha) and `feature-graphic-1024x500.png` uploaded
- [ ] Data safety form submitted (`docs/PLAY_DATA_SAFETY.md`)
- [ ] Content rating questionnaire completed
- [ ] Financial features declaration resolved (wallet/coins)
- [ ] Play App Signing certificate added to `assetlinks.json`
- [ ] Closed test for 14 days if the account is a new personal account
