# AR Home

A small, ad-free launcher for Google TV, optimized for AR glasses. Works on any Google TV / Android TV device.

![Home](docs/home.png)

## Features

- Your favorite apps on one row.
- Clock, Wi-Fi and battery with charging status (only on devices with a battery, like the RayNeo Pocket TV pack).
- Quick settings: brightness of RayNeo glasses, volume, Wi-Fi, audio output, Bluetooth, sleep timer, auto turn-off and screensaver.
- Now playing controls.
- Low battery warning.

![Quick settings](docs/panel.png)

## Install

Download `arhome.apk` from [Releases](../../releases).

### With adb (recommended)

Enable network debugging on the device, then:

```bash
./scripts/install.sh <device-ip>:5555 arhome.apk
```

This installs the app, makes the Home button open AR Home and grants the optional permissions. Nothing else to do.

### Without a computer

1. Install the APK with a file manager.
2. Open AR Home once.
3. Go to **Settings → System → Accessibility → AR Home** and turn it on.

Step 3 is what makes the Home button open AR Home. Google TV ignores the "default home app" setting, so AR Home uses an accessibility service that only listens for the Home key; it doesn't read the screen. You only do this once: it stays on after updates.

If the option is greyed out, Android blocked it for sideloaded apps. Use adb instead.

Glasses brightness, auto turn-off and Turn off now need the extra permissions that the adb script grants.

### Remove ads (optional)

```bash
./scripts/debloat.sh <device-ip>:5555    # suspends ad and background apps
./scripts/restore.sh <device-ip>:5555    # undo
```

## Build

Needs JDK 17 and Android SDK build-tools 34.

```bash
./build.sh    # -> build/arhome.apk
```

## License

MIT
