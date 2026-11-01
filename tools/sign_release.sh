#!/usr/bin/env bash
# Sign a GaGa release artifact with the project keystore and prove the result.
#
# This is the only step that cannot run in CI or in an unattended sandbox: it
# needs the private keystore, which must never be committed. Run it on a machine
# that holds the keystore, then publish the signed artifact.
#
# Usage:
#   GAGA_KEYSTORE=/secure/gaga-upload.jks \
#   GAGA_STORE_PASSWORD=... \
#   GAGA_KEY_ALIAS=gaga \
#   GAGA_KEY_PASSWORD=... \
#   tools/sign_release.sh 2.8.21 release-2.8.21/GaGa-2.8.21-release-unsigned.apk
#
# The script refuses to produce an artifact whose certificate does not match the
# expected pin, so a wrong keystore fails loudly instead of shipping quietly.
set -euo pipefail

VERSION="${1:?usage: sign_release.sh <version> <unsigned.apk>}"
APK="${2:?usage: sign_release.sh <version> <unsigned.apk>}"

: "${GAGA_KEYSTORE:?set GAGA_KEYSTORE to the keystore path}"
: "${GAGA_STORE_PASSWORD:?set GAGA_STORE_PASSWORD}"
: "${GAGA_KEY_ALIAS:?set GAGA_KEY_ALIAS}"
: "${GAGA_KEY_PASSWORD:?set GAGA_KEY_PASSWORD}"

ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
APKSIGNER="${APKSIGNER:-$(command -v apksigner || true)}"
if [ -z "$APKSIGNER" ]; then
  for candidate in "${ANDROID_HOME:-}" "${ANDROID_SDK_ROOT:-}" /opt/android-sdk; do
    [ -n "$candidate" ] || continue
    found=$(ls "$candidate"/build-tools/*/apksigner 2>/dev/null | sort -V | tail -1 || true)
    [ -n "$found" ] && APKSIGNER="$found" && break
  done
fi
[ -n "$APKSIGNER" ] || { echo "error: apksigner not found; set APKSIGNER" >&2; exit 1; }

[ -f "$APK" ] || { echo "error: $APK not found" >&2; exit 1; }

OUT="$(dirname "$APK")/GaGa-${VERSION}-release.apk"
PIN_FILE="$ROOT/android-native/ci/direct-apk-signing-public.json"
EXPECTED="$(python3 -c "import json;print(json.load(open('$PIN_FILE'))['sha256'])")"

echo "==> signing $APK"
"$APKSIGNER" sign \
  --ks "$GAGA_KEYSTORE" \
  --ks-key-alias "$GAGA_KEY_ALIAS" \
  --ks-pass "pass:$GAGA_STORE_PASSWORD" \
  --key-pass "pass:$GAGA_KEY_PASSWORD" \
  --v1-signing-enabled true \
  --v2-signing-enabled true \
  --v3-signing-enabled true \
  --out "$OUT" \
  "$APK"

echo "==> verifying"
"$APKSIGNER" verify --verbose --print-certs "$OUT" | sed -n '1,12p'

ACTUAL="$("$APKSIGNER" verify --print-certs "$OUT" \
  | sed -n 's/^Signer #1 certificate SHA-256 digest: //p' | head -1 | tr -d ':' | tr 'A-F' 'a-f')"

if [ "$ACTUAL" != "$EXPECTED" ]; then
  echo "error: certificate mismatch" >&2
  echo "  expected $EXPECTED (from $(basename "$PIN_FILE"))" >&2
  echo "  actual   $ACTUAL" >&2
  echo "The keystore does not match the published direct-download identity." >&2
  echo "If this is an intentional rotation, update the pin in a reviewed PR." >&2
  exit 1
fi
echo "==> certificate matches the published pin"

SIZE="$(stat -c%s "$OUT")"
SHA="$(sha256sum "$OUT" | cut -d' ' -f1)"
echo
echo "signed artifact: $OUT"
echo "sizeBytes: $SIZE"
echo "sha256:    $SHA"
echo
echo "Next: upload to the public bucket, then update the manifest:"
echo "  python3 tools/publish_release.py --apk '$OUT' --version-name $VERSION \\"
echo "      --version-code <code> --apply"
