# GaGa Premium Frontend Rebuild — December 2026

## Objective

Deliver a cohesive, premium visual redesign across the existing native Android application while preserving its Kotlin/Jetpack Compose architecture, navigation contracts, ViewModels, repositories, Firebase/Supabase integrations, LiveKit calling, notification handling, and existing user data.

This is a UI implementation workstream. Do not replace the app with a web app, Flutter, a demo shell, or a parallel prototype.

## Working rules

- Base all work on the current `main` branch; the old premium design branch is not the source of truth.
- Work only on `feature/premium-frontend-rebuild-dec-2026` until review.
- Do not change backend contracts, authentication, database schemas, push delivery, call signaling, wallet ledger semantics, app identity, signing configuration, or release versioning as part of visual work.
- Preserve every existing route and callback unless a navigation change is explicitly required by the approved design.
- No fake data in production UI, no decorative controls without actions, and no new permissions for visual effects.
- Keep Today and all Today-related screens/features out of the initial release.
- Use the shared design tokens in `core/ui/theme`; avoid screen-local hard-coded colors, spacing, and shapes.
- Preserve English/Bangla localization, dynamic text scaling, compact layout support, dark mode, edge-to-edge behavior, and TalkBack semantics.
- All tappable controls must have at least 48dp targets; text/background contrast must meet WCAG AA (4.5:1 for normal text).

## Product information architecture

The launch product areas remain Chat, Groups, Calls, Wallet, and Security & Privacy.

- Wallet is a full product surface opened from the signed-in user's Profile and from relevant chat payment actions. Do not remove its dedicated route or transaction flows. The profile is its primary discovery/entry point.
- Security & Privacy is accessible from the account/profile settings hub.
- Keep profile, contacts, people discovery, settings, and contextual destinations reachable without adding clutter to the primary navigation.
- Keep existing deep links and notification destinations valid.
- Do not reintroduce Today.

## Visual direction

- Premium, calm, modern communication product; not a clone of WhatsApp or WeChat.
- Brand anchor: GaGa jade/green. Use restrained supporting hues for calls, wallet, and security.
- Use a clear surface hierarchy, subtle tonal separation, consistent 12–24dp corner radii, restrained elevation, and predictable spacing.
- Typography should establish hierarchy without shrinking body copy or compromising accessibility.
- Motion should be purposeful and short; respect system animation/transition settings.
- Light and dark themes must be designed as equal first-class experiences.

## Screen workstreams

### 1. Chat and inbox
- Refine inbox header, search, filters, conversation rows, unread/pinned states, empty/loading/error states.
- Refine conversation header with stable profile and voice/video actions.
- Improve message bubble rhythm, timestamps, delivery/read states, reply/forward/selection affordances, reactions, media/file previews, location/contact cards, and voice-note playback.
- Redesign composer and attachment sheet while preserving current send, upload, retry, schedule, edit, and recording behavior.
- Preserve keyboard/IME behavior, long-history scrolling, and media viewer routing.

### 2. Groups
- Consistent group list and discovery cards.
- Group details, member list, admin roles, permissions, announcements, polls, events, shared media/files, and group-call entry points.
- Clearly distinguish destructive admin actions and require existing confirmations.

### 3. Calls
- Premium incoming, outgoing, connecting, active, minimized/PiP, and ended call surfaces.
- Clear microphone, camera, speaker, Bluetooth, flip-camera, participant, and end-call controls according to actual call capabilities.
- Group call participant layout, speaking state, network state, and screen-sharing state.
- Do not visually advertise unsupported controls.

### 4. Profile and Wallet
- Redesign the signed-in user's profile as the main account hub.
- Make Wallet prominent inside Profile, with a clear entry to the existing wallet route.
- Wallet visual hierarchy: total/coin balance, asset list, Send/Receive/Add/Exchange entry points only where supported, recent activity, transaction detail/receipt, and clear asset/network/status labels.
- Keep the existing GaGa Coins ledger separate from any external asset or blockchain functionality. Never imply an external deposit, withdrawal, custody, or exchange capability unless the backend actually supports it.
- Keep chat-to-chat payment entry points connected to the existing wallet flow.

### 5. Security & Privacy
- Clear account protection, app lock, session/device controls, privacy settings, blocked users, and notification privacy.
- Use explicit status, explanatory copy, and confirmation for sensitive actions.
- Keep security controls accessible from Profile/settings.

## Shared component system

Audit and extend the existing `core/ui` components rather than creating competing systems. Standardize:
- App bars and section headers
- Search fields and filter chips
- List rows and avatars/presence
- Primary, secondary, icon, and destructive buttons
- Cards, status labels, dividers, and empty states
- Bottom sheets, dialogs, snackbars, and loading/error states
- Message bubbles, media cards, and call controls

## Implementation sequence

1. Capture baseline screenshots and inspect current Compose screen implementations.
2. Finalize shared tokens/components in `core/ui` without breaking existing theme settings.
3. Redesign Profile and its Wallet entry, then Wallet presentation.
4. Redesign Chats inbox and conversation surfaces.
5. Redesign Groups.
6. Redesign Calls.
7. Redesign Security & Privacy settings.
8. Run module unit tests and Android lint/compile tasks; fix regressions.
9. Build an unsigned/debug QA APK from this branch and install/test on real Android devices.
10. Complete visual QA at narrow/wide widths, small/large font scales, light/dark themes, Bangla/English, keyboard-visible states, and TalkBack.
11. Only after visual and functional acceptance, merge and begin release-signed build work.

## Acceptance gates

- All five product areas are visually coherent and navigable.
- Wallet is discoverable from Profile and chat payment actions.
- Existing backend behavior and stored data remain unchanged.
- No Today UI or Today-related launch feature is present.
- No dead buttons, placeholder screens, fake financial balances, or unsupported payment claims.
- No regression in login, chat send/receive, media, group operations, calls, push notifications, profile, wallet ledger, or security settings.
- Build/test results are recorded. A successful source commit is not evidence of a successful Android build.
- The first deliverable is a complete installable QA build; production signing is a separate gate.

## Current repository baseline

- Repository: `omarouma/GaGa`
- Base branch: `main`
- App stack: native Android, Kotlin, Jetpack Compose, modular Gradle project
- Shared theme source: `android-native/core/ui/src/main/kotlin/app/gagachat/core/ui/theme`
- Primary navigation: `android-native/app/src/main/kotlin/app/gagachat/navigation/MainNavHost.kt`
- Existing feature modules: chat, home, groups, calls, profile, settings, wallet, contacts, people, onboarding, auth
