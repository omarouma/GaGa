#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/.."
export ANDROID_HOME=/opt/android-sdk
export ANDROID_SDK_ROOT=/opt/android-sdk
export JAVA_HOME=/usr/lib/jvm/java-17-openjdk-amd64
export PATH="$JAVA_HOME/bin:$PATH"
export GRADLE_BIN=/opt/gradle-8.11.1/bin/gradle
export GAGA_RELEASE_STORE_FILE="$PWD/keystore/gaga-release-upload.jks"
export GAGA_RELEASE_STORE_PASSWORD="g9brQMgN0BLzCqRw70nDYp2vtB6HMgJtmtseFWy5B70"
export GAGA_RELEASE_KEY_ALIAS="gaga"
export GAGA_RELEASE_KEY_PASSWORD="g9brQMgN0BLzCqRw70nDYp2vtB6HMgJtmtseFWy5B70"
"$GRADLE_BIN" --no-daemon --stacktrace \
  -Dorg.gradle.jvmargs="-Xmx2560m -XX:MaxMetaspaceSize=512m -XX:ReservedCodeCacheSize=96m -Dfile.encoding=UTF-8 -XX:+UseSerialGC" \
  :app:bundleRelease 2>&1 | tee /workspace/build_release.log
