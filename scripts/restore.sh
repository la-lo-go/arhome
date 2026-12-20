#!/bin/bash
# Undo debloat.sh and (optionally) remove AR Home.   usage: ./restore.sh <device-ip[:port]> [--remove-arhome]
set -u
D=${1:?device ip}
A="adb -s $D"
adb connect "$D" >/dev/null 2>&1
for p in com.google.android.youtube.tvmusic com.google.android.play.games com.netflix.ninja com.netflix.tokenmanager \
         com.nes.browser com.google.android.marvin.talkback com.google.android.apps.tv.dreamx com.nes.skywayclient \
         com.nes.leanbacklauncher.partnercustomizer com.google.android.tvsetup.partnercustomizer \
         android.autoinstalls.config.google.gtvpai com.nes.bugreportsender com.google.android.feedback \
         com.android.tv.feedbackconsent com.utsmta.app com.google.android.syncadapters.calendar; do
  $A shell pm unsuspend "$p" >/dev/null 2>&1 && echo "restored $p"
done
$A shell settings put secure screensaver_enabled 1
for k in window_animation_scale transition_animation_scale animator_duration_scale; do $A shell settings put global $k 1; done
if [ "${2:-}" = "--remove-arhome" ]; then
  $A shell settings delete secure enabled_accessibility_services
  $A shell dpm remove-active-admin com.arhome.launcher/.AdminReceiver
  $A uninstall com.arhome.launcher
fi
