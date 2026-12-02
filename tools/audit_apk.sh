#!/usr/bin/env bash
set -euo pipefail
tools="${ANDROID_HOME:?}/build-tools/36.0.0"
apk="$1"
"$tools/apksigner" verify --verbose --print-certs "$apk"
manifest=$("$tools/aapt" dump xmltree "$apk" AndroidManifest.xml)
permissions=$("$tools/aapt" dump permissions "$apk")
printf '%s\n' "$permissions"
test "$(printf '%s\n' "$permissions" | wc -l)" -eq 1
for feature in landscape portrait touchscreen; do
    case "$feature" in
        touchscreen) name=android.hardware.touchscreen ;;
        *) name="android.hardware.screen.$feature" ;;
    esac
    test "$(printf '%s\n' "$manifest" | grep -F -c "$name")" -eq 1
    printf '%s\n' "$manifest" | grep -F -A1 "$name" | grep -q 'android:required.*0x0'
done
badging=$("$tools/aapt" dump badging "$apk")
printf '%s\n' "$badging" | grep -F "name='com.spaceforce.shooter' versionCode='1' versionName='1.0.0'"
printf '%s\n' "$badging" | grep -Fx "sdkVersion:'26'"
printf '%s\n' "$badging" | grep -Fx "targetSdkVersion:'36'"
