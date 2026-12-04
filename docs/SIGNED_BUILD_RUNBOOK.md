# Producing the signed GaGa release build — runbook

## 1. The signed build already exists

GaGa **2.9.0 (versionCode 82)**, package `gagachat.app`, is signed, published and
verified. It is not waiting on a build.

| Artifact | Bytes | SHA-256 |
|---|---|---|
| `GaGa-2.9.0-release.apk` | 69,706,547 | `2c3854eb7a2d389b3a7c447b2a5937cfd06a3fb3c380229ca06831e58ea2ec3c` |
| `GaGa-2.9.0-release.aab` | 47,690,854 | `741d9c1348fcb2c0a70547b008ac7293d200200cec7feabc299ac0b7d4dc5527` |

Both are live on immutable release paths:

- `https://github.com/omarouma/GaGa/releases/download/android-2.9.0/GaGa-2.9.0-release.apk`
- `https://github.com/omarouma/GaGa/releases/download/bundle-2.9.0/GaGa-2.9.0-release.aab`

Signature, re-checked against the published bytes on 2026-12-04:

- APK: **v3 + v2**, certificate `89194484…5b40`, `CN=GaGa Chat,OU=Mobile,O=GaGa,L=Khartoum,C=SD`
- AAB: **v1 (JAR)**, same certificate, **714 entries** verified
- `pin match: yes` for both

`hosting/public/app-updates/android.json` already advertises these exact URLs,
hashes and sizes, so the update channel and the shipped bytes agree.

## 2. Why this sandbox cannot produce a *new* signed build

Three independent blockers, any one of which is fatal:

1. **The signing key is not here.** A filesystem-wide search for `*.jks`,
   `release.jks`, `keystore.pass`, `*.keystore` and any `gaga-keys/` directory
   returns nothing. `KEYSTORE-BACKUP.md` describes the key as living with the
   release owner, and it is git-ignored. Signing without it is impossible.

2. **The CI secrets are not configured, and cannot be set from here.** Every
   workflow that signs reads `secrets.GAGA_RELEASE_KEYSTORE_BASE64`. The most
   recent `Build approved signed GaGa candidate` run
   (`47230847438`, main, 2026-12-03) fails at step 7 with:

   > `##[error]Approved release-key secrets are not configured. No signing was attempted.`

   `gh secret list` returns **HTTP 403 — Resource not accessible by
   integration**, so this token cannot read or write repository secrets. The
   `build-signed-candidate.yml` workflow has **never** succeeded — all ten of
   its runs fail in under a minute at that same step.

3. **No local Android toolchain, and no room for one.** There is no JDK
   (`java`/`javac` absent). The sandbox has **1.6 GB free** of 8.8 GB, 2 CPUs
   and 3 GB RAM; the build itself requests `-Xmx3072m`–`-Xmx4096m`. An Android
   SDK (cmdline-tools + platform-36 + build-tools 35) plus the Gradle
   dependency cache for Compose/Hilt/Kotlin runs to several GB. A local
   release build is not feasible here, and freeing `release-assets/` (112 MB)
   would not change that.

Note that `android-repair.yml` *does* build the branch successfully — it
degrades to unsigned output when the key is missing (`SIGNING-REQUIRED.txt`)
and still passes. That is why its artifacts are named `-unsigned` and its runs
are green: the branch compiles, it just cannot be signed.

## 3. Path A — rebuild signed in CI (recommended)

The signing key stays in GitHub; it never touches a sandbox.

**Step 1 — set the repository secrets** (Settings → Secrets and variables →
Actions). The workflows read these names:

| Secret | Purpose |
|---|---|
| `GAGA_RELEASE_KEYSTORE_BASE64` | `release.jks`, base64-encoded, single line |
| `GAGA_RELEASE_STORE_PASSWORD` | keystore password |
| `GAGA_RELEASE_KEY_ALIAS` | **`gaga-release`** |
| `GAGA_RELEASE_KEY_PASSWORD` | key password (same as store password) |
| `GAGA_PLAY_UPLOAD_KEYSTORE_BASE64` | Play upload key, for the upload-candidate path |
| `GAGA_PLAY_UPLOAD_STORE_PASSWORD` | Play upload store password |
| `GAGA_PLAY_UPLOAD_KEY_PASSWORD` | Play upload key password |
| `GAGA_ADI_REGISTRATION_SNIPPET` | Play ownership verification only |

```bash
base64 -w0 release.jks    # paste the output as GAGA_RELEASE_KEYSTORE_BASE64
```

**Step 2 — fix the alias mismatch first.** `build-signed-candidate.yml` hard-codes
the alias `gaga` in two places (line 56 `keytool … -alias gaga`, line 65
`GAGA_RELEASE_KEY_ALIAS=gaga`), but the pinned production identity's alias is
**`gaga-release`** — that is what `ci/release-signing-public.json`,
`ci/signing-identities.json` and `KEYSTORE-BACKUP.md` all say, and what
`android-repair.yml` uses via the secret. With the secrets configured but the
alias left as `gaga`, `keytool` finds no such alias, `actual` comes back empty,
and the job aborts with *"Keystore identity does not match the pinned GaGa
release certificate."* Change both to `gaga-release` (or read the secret).
This file is under `.github/workflows/`, which this token cannot push to.

**Step 3 — dispatch the build.**

```bash
gh workflow run build-signed-candidate.yml --repo omarouma/GaGa \
  --ref feat/p0-settings-truth-wallet-hardening
gh run watch --repo omarouma/GaGa
```

It compiles, signs with the pinned key, asserts the certificate against
`ci/release-signing-public.json`, checks `gagachat.app` / versionCode / versionName,
and uploads `GaGa-verified-signed-candidate` (APK + AAB + `SHA256SUMS.txt` +
`signature-verification.txt`).

## 4. Path B — build and sign locally, with the key in hand

On a machine that has the keystore and a JDK 17 + Android SDK:

```bash
python3 android-native/ci/prepare.py
cd android-native
gradle --no-daemon --max-workers=2 \
  '-Dorg.gradle.jvmargs=-Xmx4096m -XX:MaxMetaspaceSize=1536m -Dfile.encoding=UTF-8' \
  :app:assembleRelease :app:bundleRelease
```

Then sign exactly as `android-repair.yml` does — APK with `apksigner` (v2+v3),
AAB with `jarsigner` — using alias `gaga-release`, and verify the result with:

```bash
python3 android-native/ci/verify_artifact_signature.py \
  --artifact app/build/outputs/apk/release/app-release.apk \
  --pin-file android-native/ci/release-signing-public.json
```

## 5. After either path — publish

Publishing is already automated and does not need the key:
`publish-signed-android.yml` downloads the public artifacts, verifies them with
real `apksigner`/`jarsigner`/`aapt`, and mirrors them to the immutable tags. It
triggers when `hosting/public/app-updates/android.json` changes on `main`, or
can be dispatched:

```bash
gh workflow run publish-signed-android.yml --repo omarouma/GaGa --ref main
```

## 6. What is still not done, and is not claimed

- The migrations in `supabase/migrations/` are **not applied** — that needs
  Supabase project access this token does not have. It is the real gate between
  the branch and production behaviour.
- Play Integrity is **implemented server-side but not enforced**: no Android
  client integration, no `com.google.android.play:integrity` dependency, and
  the API is not enabled in the Cloud project.
- The branch's improvements are **not inside the signed 2.9.0 artifacts**. Both
  are versionCode 82; the signed build predates this branch. Shipping the
  improvements signed requires Path A or Path B above, plus a versionCode bump.
- No physical-device QA, no Play internal-track run, no issuer/KYC/BIN contract.

## 7. Post-merge state of `main` (2026-12-04)

PR #208 merged as `eeef4ab`. Workflow outcomes on that commit:

| Workflow | Result | Note |
|---|---|---|
| Release privacy checks | **success** | was **failing** on `main` at `ecf16d2`; the merge fixed it |
| GaGa Android repair validation | **success** | compiles the branch; degrades to unsigned |
| Build approved signed GaGa candidate | failure | pre-existing: signing secret unset |
| Publish verified signed GaGa Android release | failure | pre-existing, see below |

Both failures trace to the same root — the release key is not configured — and
neither was introduced by this branch. The publish workflow already failed on
`main` at `462fb01` before the merge.

### A second blocker on the publish path

`publish-signed-android.yml` fails with:

> `HTTP 422: Cannot upload assets to an immutable release.`
> (`.../releases/468802916/assets?name=signature-verification.txt`)

The `android-2.9.0` release has **immutable releases enabled**, and it currently
holds exactly `GaGa-2.9.0-release.apk` and `SHA256SUMS.txt`. The workflow's
"mirror" step tries to upload `signature-verification.txt`, which is a *new*
asset, and GitHub refuses to add assets to an immutable release.

The verification step that matters — step 4, *"Verify public staged assets and
approved signing identity"* — **passed**: it downloaded the published APK and AAB,
checked their SHA-256s against the manifest, ran real `apksigner` against the
pinned certificate, and ran `jarsigner`/`keytool` against the AAB. So the
published release is confirmed good by GitHub's own tooling; only the mirroring
of an extra text file fails.

Two ways to clear it, both owner-side:

1. Turn off **immutable releases** for the repository, or
2. Change the mirror step to skip assets that are not already present on an
   immutable release (it already refuses to *overwrite*; it should also refuse
   to *add*). This file is under `.github/workflows/`, which this token cannot
   push to.
