# GaGa signing identities

GaGa uses **two independent signing identities**. They are not interchangeable, and
confusing them is the most common source of "the signature does not match" failures
in this repository.

| Channel | Certificate SHA-256 | Pin file |
| --- | --- | --- |
| Google Play / CI release build | `a51b9841779b2bcfd655a46904ca7735355414f2b0842d690981bf68d62020e9` | `ci/release-signing-public.json` |
| Direct APK download (`/download`) | `dd6b6f166100e0db29a3f58af7439f5065c0148632d78ca5cd1d1a585a19af13` | `ci/direct-apk-signing-public.json` |

Both use alias `gaga`, RSA 3072, package `gagachat.app`.

## Release identity (Play / CI) — `a51b9841…`

This is the identity that signs the APK/AAB published through Google Play, and the
one `publish-signed-android.yml` verifies before compiling. It has been in use since
GaGa 2.8.15 (versionCode 70) and is valid to 2054.

> **Pin history.** `ci/release-signing-public.json` was originally pinned to
> `dd6b6f16…`, a certificate whose keystore was never configured in CI: all four
> `GAGA_RELEASE_*` secrets are empty, so no CI-signed artifact has ever carried it.
> The pin was corrected to `a51b9841…` so that verification checks the certificate
> that actually signs the shipped release. Rotating the pin is a release-identity
> decision: change it only together with a real keystore rotation, and never to make
> a failing verification pass.

## Direct APK identity — `dd6b6f16…`

The standalone APK served from the website is signed separately from the Play
release. This identity was authorised by the owner on 14 October 2026 and is
preserved for direct-download releases. It is **not** the Play upload key and does
not affect the Play App Signing certificate.

Older direct APKs signed with a different certificate cannot update in place. Back up
local-only drafts, uninstall once and reinstall. Server-side account data survives an
Android uninstall, but local-only data can be lost.

## Private material and CI

The keystores and passwords are supplied separately in the private signing backup.
Never commit a JKS, a keystore, or credentials to git.

CI reads the keystore through `ci/configure_signing_secrets.py`, which expects these
GitHub Actions encrypted secrets:

- `GAGA_RELEASE_KEYSTORE_BASE64` — base64 of the keystore file
- `GAGA_RELEASE_STORE_PASSWORD` — keystore password
- `GAGA_RELEASE_KEY_ALIAS` — `gaga`
- `GAGA_RELEASE_KEY_PASSWORD` — key password

At build time `app/build.gradle.kts` maps these onto the Gradle properties
`GAGA_RELEASE_STORE_FILE`, `GAGA_RELEASE_STORE_PASSWORD`, `GAGA_RELEASE_KEY_ALIAS`
and `GAGA_RELEASE_KEY_PASSWORD` (each also readable from the environment). If no
store file is resolvable the release variant is built **unsigned** rather than
silently signed with a throwaway key.

Until those secrets are populated, CI produces unsigned artifacts and the release
verification step is skipped. A locally produced APK signed with any other key is a
development artifact and must never be published.
