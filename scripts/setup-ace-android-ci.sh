#!/usr/bin/env bash
# SPDX-License-Identifier: GPL-3.0-or-later
# Shared runner setup for independent native compilation and final APK packaging.
set -euo pipefail
: "${ANDROID_HOME:?Android SDK not installed}"
: "${NDK_VERSION:?NDK version must be pinned}"
sdkmanager="$ANDROID_HOME/cmdline-tools/latest/bin/sdkmanager"
ndk="$ANDROID_HOME/ndk/$NDK_VERSION"
install_sdk() {
    # sdkmanager's status matters, not the SIGPIPE from yes when it stops prompting.
    (set +o pipefail; yes | "$sdkmanager" "$@" >/dev/null)
}
[[ -d "$ndk" ]] || install_sdk "ndk;$NDK_VERSION"
test -d "$ndk"
echo "ANDROID_NDK=$ndk" >> "$GITHUB_ENV"
[[ -f "$ANDROID_HOME/platforms/android-37.0/android.jar" ]] ||
    install_sdk "platforms;android-37.0"
test -f "$ANDROID_HOME/platforms/android-37.0/android.jar"
# HID test JVMs use API 36; install it explicitly instead of assuming the runner image.
[[ -f "$ANDROID_HOME/platforms/android-36/android.jar" ]] ||
    install_sdk "platforms;android-36"
test -f "$ANDROID_HOME/platforms/android-36/android.jar"
command -v ninja >/dev/null || { sudo apt-get update -q && sudo apt-get install -y -q ninja-build; }
