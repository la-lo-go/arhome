#!/bin/bash
# Install AR Home and grant what it needs.   usage: ./install.sh <device-ip[:port]> [path/to/arhome.apk]
set -eu
D=${1:?device ip}
APK=${2:-build/arhome.apk}
A="adb -s $D"
adb connect "$D" >/dev/null 2>&1 || true
$A install -r "$APK"
# Home button -> AR Home (Google TV ignores the "default home" setting)
$A shell settings put secure enabled_accessibility_services com.arhome.launcher/com.arhome.launcher.HomeKeyService
$A shell settings put secure accessibility_enabled 1
# Optional: control RayNeo glasses (brightness, volume, eye protection) + self-repair of the Home service
$A shell pm grant com.arhome.launcher android.permission.WRITE_SECURE_SETTINGS
# Optional: "Turn off when idle" (system screen-off timeout)
$A shell appops set com.arhome.launcher WRITE_SETTINGS allow || true
$A shell pm grant com.arhome.launcher android.permission.READ_TV_LISTINGS || true      # Watch next / channels
$A shell cmd notification allow_listener com.arhome.launcher/com.arhome.launcher.MediaListener || true   # now playing
# Optional: "Turn off now" and the turn-off timer
$A shell dpm set-active-admin com.arhome.launcher/.AdminReceiver || true
$A shell am start -n com.arhome.launcher/.HomeActivity
