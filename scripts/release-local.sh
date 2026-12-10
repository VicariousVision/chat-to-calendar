#!/usr/bin/env bash
# Builds a signed release APK on this Mac, using the key in ~/.android-signing and
# the password in the macOS Keychain. The normal route is CI (push a v* tag); this is
# for checking a release build before tagging.
set -euo pipefail
ROOT="$(cd "$(dirname "$0")/.." && pwd)"
# shellcheck source=/dev/null
source "$ROOT/scripts/env.sh"

export SIGNING_STORE_FILE="${SIGNING_STORE_FILE:-$HOME/.android-signing/chat-to-calendar-release.jks}"
export SIGNING_KEY_ALIAS="${SIGNING_KEY_ALIAS:-chattocalendar}"
SIGNING_STORE_PASSWORD="$(security find-generic-password -a chattocalendar -s chat-to-calendar-release-keystore -w)"
export SIGNING_STORE_PASSWORD
export SIGNING_KEY_PASSWORD="$SIGNING_STORE_PASSWORD"

cd "$ROOT"
./gradlew assembleRelease -PphoneAbisOnly=true "$@"
APK="app/build/outputs/apk/release/app-release.apk"
"$ANDROID_HOME/build-tools/35.0.0/apksigner" verify --print-certs "$APK" | grep -E "SHA-256|Signer #1 certificate DN"
echo "Signed APK: $ROOT/$APK"
