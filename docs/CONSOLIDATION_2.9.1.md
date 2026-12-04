# GaGa 2.9.1 — consolidation, review and rebuild

**Date:** 2026-12-05
**Baseline:** `main@1a81d33` (2.9.1 / versionCode 83)
**Supplied artifact:** `GaGa-2.9.1-release.apk` (52,054,259 bytes)
**Integration branch:** `integration/2.9.1-consolidation`

This pass does what the backlog and the review pass left open: it takes the
supplied 2.9.1 binary, verifies it against the repository's own signing pins,
folds every still-relevant open workstream into a single branch, records why the
remaining ones are closed, and rebuilds the application from that branch.

## 1. The supplied APK

The binary was checked with `ci/verify_artifact_signature.py`, the same
JDK-free verifier CI uses, and with `pyaxmlparser` for the manifest identity.

| Property | Value |
| --- | --- |
| Package | `gagachat.app` |
| versionName / versionCode | `2.9.1` / `83` |
| minSdk / targetSdk | 26 / 36 |
| Signature schemes | v2 + v3 |
| Certificate SHA-256 | `c8c02d08…4a1d91` |
| Certificate subject | `CN=GaGa Chat, OU=Mobile, O=GaGa, L=Khartoum, C=SD` |
| Pin match against `ci/release-signing-public.json` | **yes** |
| SHA-256 of the file | `10a9fa2b1250b04a97bf14eff1b68d815469883b371a7beac6eb257a3d291e2b` |
| Native ABIs | `arm64-v8a`, `armeabi-v7a` |
| Permissions | 28, all declared in the manifest |

So the supplied APK is genuinely the 2.9.1 release built from this source line
with the rotated upload key — not a re-signed or third-party binary. It is the
correct baseline to build on.

## 2. What was consolidated into `main`

The repository had twenty-two open pull requests. Four carried work that was
still missing from `main`. Five were already fully contained in `main` (their
heads are ancestors of it), two were byte-identical duplicates of each other,
one was superseded by a newer PR containing a strict superset of its changes,
and the remaining ten are 2.8.x-era branches between 300 and 500 commits behind
`main` whose features were re-implemented during the 2.9.x line. Merging all
twenty-two would have replayed dead history, reverted the 2.9.x work and
re-introduced conflicts, so each was classified on evidence:

| PR | Branch | Verdict |
| --- | --- | --- |
| #213 | `feat/2.9.1-premium-frontend-fixes` | **merged** — premium Profile/Wallet entry, localized copy (en/bn/zh), call panel, composer hierarchy, group header wrapping, wallet a11y |
| #209 | `feat/play-integrity-android-client` | **merged** — Play Integrity Android client, off by default, plus the wallet send-guard and its regression tests |
| #207 | `fix/wallet-funding-action-label-dec-2026` | **merged** — honest "Top up" label |
| #166 | `fix/gaga-media-release-sync-20261025` | **merged** — album partial-upload correctness, opt-in Wi-Fi-only uploads |
| #162 | `fix/2.8.17-media-sending` | closed — identical tree to #166 |
| #163 | `fix/wallet-confirmation-20261023` | closed — superseded by #209, which contains the same guard and a stronger test |
| #183, #169, #168, #167, #165 | release/2.8.x chains | closed — zero commits ahead of `main` |
| #153 | `fix/gaga-firebase-session-revocation-20261021` | closed — already in `main`: `supabase/functions/firebase-token/index.ts` validates `session_id` through `gaga_session_active` (lines 66–76) |
| #158 | `feature/notifications-v3` | closed — already in `main`: `NotificationHelper`/`PushHandler` implement grouping, mute and inline actions |
| #154, #149 | Firestore/Firebase chat provisioners | closed — never enabled, and `main` no longer carries the `mirror-chat-authoritative` function; the Supabase-authoritative model won |
| #144 | `fix/gaga-supabase-drift-audit-20261020` | closed — drift guard and wallet-ledger migration are in `main`; the branch is 370 commits behind and its workflow files predate the current CI |
| #157, #150, #139, #138, #137, #136, #107, #106 | 2.8.7–2.8.15 release/UI chains | closed — stale, 369–496 commits behind; their fixes were re-landed during 2.8.16–2.9.1 (signing identity was superseded again by the 2026-12-04 rotation) |

The media merge had one conflict in `SettingsCenterScreens.kt`: the older branch
predates the Settings Truth work, so its rows lack the `key = "<key>"` argument
that `check_settings_truth.py` requires. The Settings Truth side was kept and
the branch's behavioural change (default for `network.wifiOnlyUploads`) was
preserved in `SettingsCenterPreferences.kt`.

## 3. Defects found in the CI workflows

Running the open PRs surfaced a failure that was **not** caused by any of them:
the `build` job of `android-repair` dies in `Validate Firebase public
configuration` on `main` itself, before compiling a single line.

```text
assert firebase['project_id'] == 'oumagachat'
assert firebase['gcm_defaultSenderId'] == '545448312835'
```

Those are the identifiers of the *old* Firebase project. PR #210 moved the
Android client to `oumaga-chat-app` / `685284450078` and updated
`ci/backend-public.json`, but left the workflow's literal assertions behind, so
every build since that migration has failed at this step.

Two more latent failures were found in the same sweep:

- `build-signed-candidate.yml` and `build-play-upload-candidate.yml` hardcoded
  the keystore alias `gaga`. The 2026-12-04 key rotation renamed the alias to
  `gaga-release`, so both candidate workflows would abort with "Alias <gaga>
  does not exist".
- `build-play-upload-candidate.yml` hardcoded `GaGa-2.8.26-release.apk` in three
  places and never exported `GAGA_VERSION`, so it could not produce a 2.9.1
  artifact at all.

All three are fixed in `outputs/ci-workflow-fixes.patch`. The fixes remove the
literals rather than updating them: the expected Firebase identity is now
derived from `backend-public.json` (`google_app_id` → sender id, storage bucket
→ project id) and the signing alias and fingerprint are read from
`release-signing-public.json`. That way the next project migration or key
rotation cannot silently break the gate again.

**These changes could not be pushed.** The installation token has `contents`
write but no `workflows` permission, and GitHub rejects any push that touches
`.github/workflows/**`:

```text
! [remote rejected] refusing to allow a GitHub App to create or update
  workflow `.github/workflows/android-repair.yml` without `workflows` permission
```

The patch is therefore delivered as an artifact for a human to apply, exactly as
the previous review pass had to do. Until it is applied, the `build` check on
`main` will stay red for a reason that has nothing to do with the app code.

## 4. Rebuild

The application was rebuilt from `integration/2.9.1-consolidation` with JDK 17,
AGP 8.7.3, Gradle 8.11.1, Kotlin 2.0.21, `compileSdk`/`targetSdk` 36 and
build-tools 35.0.0, using `ci/prepare.py` to generate the public backend
configuration. versionName/versionCode are unchanged at **2.9.1 / 83** — this is
the same release with the consolidated fixes, not a new version.

See the build log and the artifact verification block at the end of this
document for the exact result of that run.

## 5. What is still genuinely outstanding

These are product/credential decisions, not code that can be merged:

- **Workflow permission.** Apply `outputs/ci-workflow-fixes.patch` with a token
  that has `workflows` write.
- **Play Integrity enforcement.** The client and server halves now both exist,
  but all five feature flags remain `false` until the Play Integrity API is
  enabled in the Cloud project and linked to the Play listing.
- **Virtual card.** Rails only. No issuer, KYC, BIN or licensing contract exists;
  the flags stay off.
- **Supabase migrations.** The December 2026 migrations are still unapplied; the
  live migration history must be reconciled first.
- **Physical-device QA.** App Lock, Recents preview, FLAG_SECURE, wallet states,
  calls, push and media remain untested on hardware.
