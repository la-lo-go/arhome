# AR Home

A small, ad-free launcher for Google TV, made for AR glasses. Built on a RayNeo Pocket TV Pro with RayNeo GT MAX glasses, but it should work on any Google TV / Android TV box.

![Home](docs/home.png)

## What it does

- One row with the apps you pick. Nothing else.
- Black background, which is transparent on the glasses.
- Clock, Wi-Fi and the real battery of the pack, with a charging indicator.
- Quick settings panel: brightness, volume, Wi-Fi, audio output, Bluetooth, sleep timer, auto turn-off, screensaver. Tiles can be reordered.
- Now playing controls when something is playing.
- Continue watching: hold OK on an app and press up to see what it publishes to Android TV (Jellyfin, VLC, YouTube…).
- Low battery warning at 15 % and 5 %.
- English and Spanish.

![Continue watching](docs/cw.png)
![Quick settings](docs/panel.png)

## Install

Needs `adb`, JDK 17 and Android SDK build-tools 34.

```bash
./build.sh
./scripts/install.sh <device-ip>:5555
./scripts/debloat.sh <device-ip>:5555    # optional
./scripts/restore.sh <device-ip>:5555    # undo
```

## Notes

- Google TV ignores the default home app setting, so AR Home uses a small accessibility service that only listens for the Home key. It doesn't read the screen.
- `debloat.sh` suspends apps with `pm suspend` instead of disabling them. `restore.sh` reverts it.
- Plex isn't in Continue watching: the current app only publishes through Google's Engage SDK, which third-party launchers can't read.

## Español

Launcher sencillo y sin anuncios para Google TV, pensado para gafas AR. Probado en el RayNeo Pocket TV Pro con las RayNeo GT MAX.

Muestra solo las apps que elijas, la hora, el Wi-Fi y la batería del pack. Tiene un panel de ajustes rápidos y, manteniendo OK sobre una app y pulsando arriba, lo que tienes a medias. Se instala con los mismos comandos de arriba.
