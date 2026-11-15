# Production build report — GaGa 2.8.20 (versionCode 75)

This report records a **real, executed** production build of the Android client
from the `feat/wallet-financial-foundation` branch tip, together with the
verification gates that were run against the produced artifacts.

## Toolchain used

| Component | Version |
|-----------|---------|
| JDK | OpenJDK 17.0.21 (Debian) |
| Gradle | 8.11.1 |
| Android SDK platform | android-36 (compileSdk 36) |
| Build tools | 35.0.0 |
| R8 | AGP default, `android.enableR8.fullMode=false`, `android.r8.maxWorkers=1` |

Build host was a constrained sandbox (4 GB RAM, 8.8 GB disk). Two environment
adjustments were required and are **not** committed as product changes:

1. **R8 heap.** The repository default `-Xmx1280m` caused R8 to GC-thrash for
   over an hour without finishing. Raising the build JVM to `-Xmx2560m` with a
   `768m` metaspace cap completed R8 in ~6 minutes. `ci/build_local_release.sh`
   encodes this.
2. **Disk headroom.** ~2 GB of unused toolchains/caches were removed from the
   build host before the build; no repository content was deleted.

## Artifacts

| File | Size | SHA-256 |
|------|------|---------|
| `GaGa-2.8.20-release-unsigned.apk` | 50 MB | `2fd03aaa10d52b0e24bbbf56ea087bd744cae0bc82a0a36bf1ab4756f07ca6ec` |
| `GaGa-2.8.20-release-unsigned.aab` | 38 MB | `51daa1513a0f6e4ec2629a545bf224811c0ba72932ca9c930973483a24e3b34f` |
| `mapping-2.8.20.txt.gz` | 8.9 MB | (R8 deobfuscation map — archive privately) |

APK manifest facts (`aapt2 dump badging`):

```
package: name='gagachat.app' versionCode='75' versionName='2.8.20'
compileSdkVersion='36'  minSdkVersion:'26'  targetSdkVersion:'36'
```

## Verification gates executed

| Gate | Result |
|------|--------|
| `ci/verify_production_release.py` | PASS — unsigned APK + AAB present; correctly reports **NOT Play-ready** |
| `ci/verify_firebase_release_config.py` | PASS — `PUBLIC_CLIENT_CONFIG_VALIDATED` (project `oumagachat`, package `gagachat.app`) |
| Secret scan of `classes*.dex` | PASS — no `service_role`, no `sk_live_*`, no stray API keys |
| `apksigner verify` (test-signed copy) | PASS — v2 + v3 signature schemes |

## Test-signed APK (internal QA only)

For device testing a copy was signed with a **throwaway QA key**:

- `GaGa-2.8.20-release-testsigned.apk`
- Signer: `CN=GaGa Test Release, OU=QA, O=GaGa, L=Dhaka, C=BD`, RSA-4096
- Certificate SHA-256: `2c472bc4f779d61dbe77c88086076ce7825302a07571623799026e9a948c2b10`

> This key is **not** the GaGa upload key. The pinned production certificate
> (`a51b9841…`) is held in CI secrets and was deliberately not used. An APK
> signed with the QA key cannot be published to Play and cannot upgrade an
> existing install signed with the production key.

## What is still required before a Play release

1. Sign the APK/AAB with the approved upload keystore
   (`ci/configure_signing_secrets.py` + `ci/release-signing-public.json` pin).
2. Run the signed-artifact gate in strict mode:
   `python3 ci/verify_production_release.py --strict --version 2.8.20`.
3. Google Play App Signing registration / upload-key verification.
4. Device smoke test: cold start, FCM token registration, incoming-call
   notification, and a wallet screen render.
5. Play pre-launch report review.

## Reproducing

```bash
export ANDROID_HOME=/path/to/android-sdk
export JAVA_HOME=/path/to/jdk-17
cd android-native
./ci/build_local_release.sh
```

Outputs land in `../gaga-build` (override with `OUT_DIR=...`).

## Relationship to the wallet work

The financial-ledger changes in this branch are **server-side SQL only**
(`supabase/migrations/20261115090000_financial_ledger_foundation.sql`). They do
not alter the Android binary, so this build is byte-comparable to a build of
`main` apart from build metadata. The client-side wallet read model over
`financial_account_summary` is the next roadmap step (PR 06).
