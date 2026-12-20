# AR Home

A minimal, ad-free home screen for **Google TV**, designed for **AR glasses** — built and tested on the
**RayNeo Pocket TV Pro** with **RayNeo GT MAX** glasses, but it works on any Google TV / Android TV device.

*[Español más abajo](#español)*

## Features

- **Only your apps**: a single row of app banners you choose (empty by default — press **+** to pick them).
- **AR-friendly design**: pure black background (black is transparent on birdbath optics), no white slabs
  (light banners are shown "smart-inverted"), off-white text, content kept away from the soft edges,
  subtle brand-coloured glow behind the focused app.
- **Status**: clock, Wi-Fi and battery with charging indicator. On the Pocket TV the real pack battery is read
  from the vendor MCU (`Settings.Global battery` / `battery_discharging`), because Android reports a fake 50 %.
- **Quick settings panel** (the status button, top right), a mix of Google TV's tile panel and what works on glasses:
  - Brightness of the RayNeo glasses (only when detected) and media volume as sliders at the top.
  - A 3×3 grid of tiles that fits without scrolling and stays in the sharp centre of the image:
    **Wi-Fi**, **Audio output** (switch output, pair headphones), **Timer** (turn off after 20 min – 2 h), **Bluetooth**,
    **Quiet mode** (glasses), **Screensaver** (press = start now), **Turn off**, **More** and **Settings**.
  - Tiles with ••• have more options: hold OK (or press MENU).
  - **More**: show/hide app names, edit Home apps, **accent colour** (cyan by default, a few presets, or *Dynamic*: takes the colour of the app you select), screensaver options, **auto turn-off**, **use Google TV Home**
    (hands HOME back to the stock launcher; open AR Home from the apps row to switch back).
- **Audio route at a glance**: a Bluetooth or headphones icon appears next to Wi-Fi when sound goes there (nothing when it plays on the glasses/TV).
- **Low battery warning** over any app at 15 %, 10 % and 5 % (once each, reset when charging). Shown by the accessibility service, so it needs no overlay permission.
- **Reorder like Google TV**: hold OK on an app → move it with ◀ ▶, remove it or open its app info.
- **All apps**: hold OK on any app → open, add to / remove from Home, app info.
- English and Spanish.

## Why an accessibility service?

Google TV ignores the "default home app" setting and some vendor firmwares (e.g. SEI) block
`pm disable-user` on the stock launcher. AR Home includes a tiny accessibility service that only listens
for the **Home** key and for the stock launcher coming to the foreground, and opens AR Home instead.
It reads no screen content.

## Install

Requires `adb` and network debugging enabled on the device.

```bash
./build.sh                                   # needs JDK 17 + Android SDK build-tools 34 / platform 34
./scripts/install.sh 192.168.1.50:5555       # installs + enables the Home-button service + optional grants
./scripts/debloat.sh 192.168.1.50:5555       # optional, reversible
./scripts/restore.sh 192.168.1.50:5555 --remove-arhome   # undo everything
```

Optional grants done by `install.sh`:
- `WRITE_SECURE_SETTINGS` – control the RayNeo glasses, and re-enable the Home service if Android drops it.
- Device admin (force-lock only) – *Turn off now* and the turn-off timer.
- `WRITE_SETTINGS` (appops) – *Turn off when idle* and the screensaver delay.

Scripted setup: `adb shell am start -n com.arhome.launcher/.HomeActivity --es set_pins "com.plexapp.android,org.jellyfin.androidtv"`

## Debloat notes

`pm suspend` is used instead of disabling (blocked on some firmwares): suspended apps can't open or show
anything and it persists across reboots. `restore.sh` reverts it. The stock launcher is never touched.

---

## Español

Pantalla de inicio minimalista y sin anuncios para **Google TV**, pensada para **gafas de realidad aumentada**
(probada en **RayNeo Pocket TV Pro** + **RayNeo GT MAX**), pero válida para cualquier Google TV.

- Solo tus apps, en una fila (vacía al principio: pulsa **+** para elegirlas).
- Diseño para gafas: fondo negro (transparente en las gafas), sin bloques blancos, textos legibles.
- Hora, Wi-Fi y batería real del pack (con indicador de carga).
- Panel de ajustes rápidos, mezcla del panel de casillas de Google TV y lo que funciona en unas gafas: brillo de las gafas
  (si se detectan) y volumen arriba, y una cuadrícula de 3×3 casillas que cabe sin desplazarse: **Wi-Fi**, **Salida de audio**, **Temporizador** (20 min – 2 h),
  **Bluetooth**, **Modo silencioso**, **Salvapantallas** (pulsar = verlo ya), **Apagar**, **Más** y **Ajustes**.
  Las casillas con ••• tienen más opciones: mantén pulsado OK (o MENÚ). En **Más**: nombres de apps, editar apps, **color de acento** (cian por defecto, varios colores o *Dinámico*, que toma el color de la app seleccionada), salvapantallas,
  **apagado automático** y **usar el inicio de Google TV** (para volver, abre AR Home desde la fila de apps).
- **Salida de audio de un vistazo**: junto al Wi-Fi aparece un icono de Bluetooth o de auriculares cuando el sonido va por ahí (nada si suena en las gafas/tele).
- **Aviso de batería baja** encima de cualquier app al 15 %, 10 % y 5 % (una vez cada uno; se reinicia al cargar).
- Mantén pulsado OK en una app del inicio para moverla con ◀ ▶ (como en Google TV) o quitarla.
- En "Todas las apps", mantén pulsado OK para añadir/quitar del inicio o ver la información de la app.

Instalación: igual que arriba (`scripts/install.sh`, `scripts/debloat.sh`, `scripts/restore.sh`).
