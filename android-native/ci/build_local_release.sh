#!/usr/bin/env bash
# Reproducible local production build for GaGa Android.
#
# Produces, in $OUT_DIR:
#   GaGa-<version>-release-unsigned.apk
#   GaGa-<version>-release-unsigned.aab
#   mapping-<version>.txt.gz          (R8 deobfuscation map — archive, never publish)
#   PRODUCTION-READINESS.txt          (gate report)
#
# Requirements:
#   * JDK 17
#   * Android SDK with platform-tools, platforms;android-36, build-tools;35.0.0
#   * ANDROID_HOME exported
#
# The script never touches signing keys. A Play-ready artifact still requires
# the approved upload keystore held in CI secrets (see ci/configure_signing_secrets.py)
# and Google Play App Signing registration.
#
# Memory note: R8 needs a large heap. The repository default
# (-Xmx1280m) GC-thrashes on a 4 GB box; this script raises the heap for the
# minification step only. Do not lower it below 2 GB.
set -euo pipefail

ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
cd "$ROOT"

VERSION="$(grep -oP 'versionName\s*=\s*"\K[^"]+' app/build.gradle.kts | head -1)"
OUT_DIR="${OUT_DIR:-$ROOT/../gaga-build}"
GRADLE_BIN="${GRADLE_BIN:-gradle}"
JVM_ARGS="${GAGA_BUILD_JVM_ARGS:--Xmx2560m -XX:MaxMetaspaceSize=768m -XX:ReservedCodeCacheSize=128m -Dfile.encoding=UTF-8}"

: "${ANDROID_HOME:?ANDROID_HOME must point at the Android SDK}"

echo "==> GaGa $VERSION — generating public build config"
python3 ci/prepare.py

echo "==> Building release APK + AAB (R8 enabled)"
"$GRADLE_BIN" :app:assembleRelease :app:bundleRelease \
  --no-daemon --no-build-cache \
  -Dorg.gradle.jvmargs="$JVM_ARGS"

mkdir -p "$OUT_DIR"
cp "app/build/outputs/apk/release/app-release-unsigned.apk" \
   "$OUT_DIR/GaGa-$VERSION-release-unsigned.apk"
cp "app/build/outputs/bundle/release/app-release.aab" \
   "$OUT_DIR/GaGa-$VERSION-release-unsigned.aab"
gzip -9 -c "app/build/outputs/mapping/release/mapping.txt" \
   > "$OUT_DIR/mapping-$VERSION.txt.gz"

echo "==> Release gate"
python3 ci/verify_production_release.py --artifacts "$OUT_DIR" --version "$VERSION"
python3 ci/verify_firebase_release_config.py

echo "==> SHA-256"
( cd "$OUT_DIR" && sha256sum "GaGa-$VERSION-release-unsigned.apk" \
    "GaGa-$VERSION-release-unsigned.aab" "mapping-$VERSION.txt.gz" )

echo "==> Done. Artifacts in $OUT_DIR"
echo "    Unsigned artifacts are NOT Play-ready. Sign with the approved"
echo "    upload key in CI before publishing."
