#!/usr/bin/env bash
# Source this to use the project-contained toolchain:  source scripts/env.sh
# Nothing is installed system-wide; everything lives in .toolchain/ (git-ignored).
ROOT="$(cd "$(dirname "${BASH_SOURCE[0]:-$0}")/.." && pwd)"
TC="$ROOT/.toolchain"
export JAVA_HOME="$(ls -d "$TC"/jdk-17*/Contents/Home 2>/dev/null | head -1)"
export ANDROID_HOME="$TC/android-sdk"
export ANDROID_SDK_ROOT="$ANDROID_HOME"
export GRADLE_USER_HOME="$TC/gradle-home"
export ANDROID_USER_HOME="$TC/android-user-home"
export PATH="$JAVA_HOME/bin:$ANDROID_HOME/cmdline-tools/latest/bin:$ANDROID_HOME/platform-tools:$ANDROID_HOME/emulator:$PATH"
