#!/bin/bash
# Debloat for the RayNeo/SEI Pocket TV (Google TV, Android 14). Works on most Google TV devices.
# Some vendor firmwares (SEI) block `pm disable-user` and `pm uninstall --user 0`, so this uses
# `pm suspend`: the app can't open or show UI (ads, promos) and it survives reboots.
# Fully reversible with restore.sh.
#   usage: ./debloat.sh <device-ip[:port]>
set -u
D=${1:?device ip}
A="adb -s $D"
adb connect "$D" >/dev/null 2>&1

SUSPEND=(
  com.google.android.youtube.tvmusic          # YouTube Music
  com.google.android.play.games               # Play Games
  com.netflix.ninja                           # Netflix (preinstalled)
  com.netflix.tokenmanager
  com.nes.browser                             # vendor browser
  com.google.android.marvin.talkback          # TalkBack
  com.google.android.apps.tv.dreamx           # "Ambient" screensaver with recommendations
  com.nes.skywayclient                        # vendor "Skyway" client: boot advertisement
  com.nes.leanbacklauncher.partnercustomizer  # promo channels for the stock launcher
  com.google.android.tvsetup.partnercustomizer
  android.autoinstalls.config.google.gtvpai   # partner auto-installs
  com.nes.bugreportsender
  com.google.android.feedback
  com.android.tv.feedbackconsent
  com.utsmta.app                              # factory test app
  com.google.android.syncadapters.calendar
)
for p in "${SUSPEND[@]}"; do
  $A shell pm list packages | grep -q "package:$p$" || continue
  $A shell pm suspend "$p" >/dev/null && $A shell am force-stop "$p" && echo "suspended $p"
done
# Screensaver off: the Google one shows recommendations; the screen simply sleeps instead
$A shell settings put secure screensaver_enabled 0
$A shell settings put secure screensaver_activate_on_sleep 0
# Snappier UI
for k in window_animation_scale transition_animation_scale animator_duration_scale; do $A shell settings put global $k 0.5; done
