#!/usr/bin/env bash
# Downloads a self-contained JDK 17, Android SDK and Gradle into .toolchain/.
# Safe to re-run. Nothing outside the project folder is touched.
set -euo pipefail
ROOT="$(cd "$(dirname "$0")/.." && pwd)"
TC="$ROOT/.toolchain"
mkdir -p "$TC" && cd "$TC"

ARCH="$(uname -m)"; [ "$ARCH" = "arm64" ] && JARCH=aarch64 || JARCH=x64

if ! ls -d jdk-17* >/dev/null 2>&1; then
  echo "==> JDK 17 (Temurin)"
  curl -fsSL -o jdk.tar.gz "https://api.adoptium.net/v3/binary/latest/17/ga/mac/$JARCH/jdk/hotspot/normal/eclipse"
  tar xzf jdk.tar.gz && rm jdk.tar.gz
fi

if [ ! -d android-sdk/cmdline-tools/latest ]; then
  echo "==> Android command-line tools"
  curl -fsSL -o clt.zip "https://dl.google.com/android/repository/commandlinetools-mac-11076708_latest.zip"
  mkdir -p android-sdk/cmdline-tools
  unzip -q clt.zip -d android-sdk/cmdline-tools && mv android-sdk/cmdline-tools/cmdline-tools android-sdk/cmdline-tools/latest
  rm clt.zip
fi

# shellcheck source=/dev/null
source "$ROOT/scripts/env.sh"

echo "==> SDK packages"
yes | sdkmanager --licenses >/dev/null || true
sdkmanager "platform-tools" "platforms;android-35" "build-tools;35.0.0"

if [ "${WITH_EMULATOR:-0}" = "1" ]; then
  IMG="system-images;android-35;google_apis_playstore;arm64-v8a"
  [ "$ARCH" = "arm64" ] || IMG="system-images;android-35;google_apis_playstore;x86_64"
  echo "==> Emulator + $IMG"
  sdkmanager "emulator" "$IMG"
  echo no | avdmanager create avd -n chat2cal -k "$IMG" -d pixel_8 --force
fi

echo "sdk.dir=$ANDROID_HOME" > "$ROOT/local.properties"
echo "Done. Run: source scripts/env.sh && ./gradlew test"
