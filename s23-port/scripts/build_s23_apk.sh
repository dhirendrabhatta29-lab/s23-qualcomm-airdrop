#!/usr/bin/env bash
set -euo pipefail

export ANDROID_HOME="$HOME/android-sdk"
export ANDROID_SDK_ROOT="$ANDROID_HOME"
export JAVA_HOME="$(dirname "$(dirname "$(readlink -f "$(command -v javac)")")")"

# Fetch Gradle 8.11.1 if missing
GRADLE_DIR="$HOME/s23-airdrop-build/toolchains/gradle-8.11.1"
if [ ! -x "$GRADLE_DIR/bin/gradle" ]; then
  mkdir -p "$HOME/s23-airdrop-build/toolchains"
  curl -fSL -o /tmp/gradle-8.11.1-bin.zip "https://services.gradle.org/distributions/gradle-8.11.1-bin.zip"
  python3 -m zipfile -e /tmp/gradle-8.11.1-bin.zip "$HOME/s23-airdrop-build/toolchains/"
  chmod +x "$GRADLE_DIR/bin/gradle"
  rm -f /tmp/gradle-8.11.1-bin.zip
fi

# Copy android-app to WSL ext4 for fast build
APP_DIR="$HOME/s23-airdrop-build/android-app"
rm -rf "$APP_DIR"
cp -a /mnt/c/Users/dhire/OneDrive/Desktop/Airdrop/qualcomm-airdrop/android-app "$APP_DIR"

# Ensure android-35 or fall back to android-36
if [ ! -d "$ANDROID_HOME/platforms/android-35" ] && [ -d "$ANDROID_HOME/platforms/android-36" ]; then
  sed -i 's/compileSdk = 35/compileSdk = 36/' "$APP_DIR/app/build.gradle.kts"
fi

printf 'sdk.dir=%s\n' "$ANDROID_HOME" > "$APP_DIR/local.properties"

cd "$APP_DIR"
"$GRADLE_DIR/bin/gradle" --no-daemon assembleRelease

mkdir -p /mnt/c/Users/dhire/OneDrive/Desktop/Airdrop/work-s23/out
cp "$APP_DIR/app/build/outputs/apk/release/app-release.apk" /mnt/c/Users/dhire/OneDrive/Desktop/Airdrop/work-s23/out/s23-airdrop-release.apk
ls -lh /mnt/c/Users/dhire/OneDrive/Desktop/Airdrop/work-s23/out/s23-airdrop-release.apk
echo "APK_BUILD_OK"
