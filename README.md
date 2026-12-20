# AR Home

A small, ad-free launcher for Google TV, optimized for AR glasses. Works on any Google TV / Android TV device.

![Home](docs/home.png)

## Features

- Your favorite apps on one row.
- Clock, weather, Wi-Fi and battery with charging status (battery only on devices that have one, like the RayNeo Pocket TV pack). Each item can be hidden, and the bar can go at the top, at the bottom or be hidden.
- Apps at the top, centre or bottom of the screen.
- Quick settings: brightness of RayNeo glasses, volume, Wi-Fi, audio output, Bluetooth, sleep timer, auto turn-off and screensaver.
- Now playing controls.
- Low battery warning.
- Backgrounds: black, the selected app's colour, a custom colour, Bing's photo of the day, a painting of the day from the Art Institute of Chicago (left/right for others, hold OK to keep one), or a photo from the device.
- Custom accent colour.

![Continue watching](docs/cw.png)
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

1. Install the APK with a file manager and open AR Home.
2. It asks if you want to use it as your Home screen. Choose **Use AR Home**.
3. In Accessibility, scroll down to **Services**, open **AR Home: Home button** and turn it on.

Google TV ignores the "default home app" setting, so AR Home uses an accessibility service that only listens for the Home key. Android shows a generic warning when you turn it on; AR Home doesn't read the screen or what you type. You only do this once: it stays on after updates. If you skip it, the same option is in quick settings.

Glasses brightness, auto turn-off and Turn off now need the extra permissions that the adb script grants.

### Remove ads (optional)

```bash
./scripts/debloat.sh <device-ip>:5555    # suspends ad and background apps
./scripts/restore.sh <device-ip>:5555    # undo
```

## Online services

All optional and off unless you pick them: the weather uses ipwho.is (approximate location from your IP, once a day) and Open-Meteo; the daily backgrounds use Bing and the Art Institute of Chicago API. None of them needs an account or key.

## Build

Needs JDK 17 and Android SDK build-tools 34.

```bash
./build.sh    # -> build/arhome.apk
```

## License

MIT
