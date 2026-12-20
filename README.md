# AR Home

A small, ad-free launcher for Google TV, optimized for AR glasses. Works on any Google TV / Android TV device.

![Home](docs/home.png)

## Features

- Your favorite apps on one row, with All apps one press below.
- Clock with the weather, plus Wi-Fi and battery. Pick what shows and where.
- Quick settings made for glasses: brightness, Wi-Fi, audio output, sleep timer and more.
- Now playing controls and a low battery warning.
- Backgrounds: none, app colour, a custom colour, Bing's photo of the day or a painting of the day.

![Quick settings](docs/panel.png)
![All apps](docs/apps.png)
![Customize](docs/customize.png)
![Painting of the day](docs/background.jpg)
![Continue watching](docs/cw.png)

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

No account or key needed. Weather: Open-Meteo, with the location from ipwho.is or a city you pick. Daily backgrounds: Bing and the Art Institute of Chicago.

## Build

Needs JDK 17 and Android SDK build-tools 34.

```bash
./build.sh    # -> build/arhome.apk
```

## License

MIT
