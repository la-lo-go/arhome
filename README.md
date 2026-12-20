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
  - **Now playing** card when something plays or is paused: title, progress, play/pause and ±10 s.
  - Brightness of the RayNeo glasses (only when detected) and media volume as plain sliders.
  - **Six tiles**: **Wi-Fi**, **Audio output**, **Bluetooth**, **Timer** (turn off after 20 min – 2 h), **Auto turn-off**
    and **Screensaver**. Hold OK (or press MENU) on a tile to move it: it grows, arrows show where it can go, the other
    tiles dim; OK or BACK drops it. The order is saved.
  - Below, plain rows: quiet mode (glasses), low battery warnings (on/off), app names, edit Home apps,
    **accent colour** (a row of swatches, cyan by default), **use Google TV Home** (hands HOME back to the stock
    launcher; open AR Home from the apps row to switch back), turn off now and system settings.
- **Continue watching**: hold OK on an app on Home; if it publishes anything, a "Continue watching" label appears
  above it and UP opens a row of artwork cards (its "Watch next" entries with episode and progress, then its channels),
  read from Android's TvProvider like other launchers do (no account needed). Artwork is cached on disk. Apps that only publish through Google's
  Engage SDK (Plex) can't be read: Engage data is limited to Google-signed apps.
- **Audio route at a glance**: a Bluetooth or headphones icon appears next to Wi-Fi when sound goes there (nothing when it plays on the glasses/TV).
- **Low battery warning** over any app at 15 % and 5 % (once each, reset when charging; can be switched off). Shown by the accessibility service, so it needs no overlay permission.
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
- Panel de ajustes rápidos, mezcla del panel de casillas de Google TV y lo que funciona en unas gafas:
  - Tarjeta de **lo que suena** (título, progreso, pausa y ±10 s) cuando algo se reproduce o está en pausa.
  - Brillo de las gafas (si se detectan) y volumen como barras sencillas.
  - **Seis casillas**: **Wi-Fi**, **Salida de audio**, **Bluetooth**, **Temporizador** (20 min – 2 h), **Apagado automático**
    y **Salvapantallas**. Mantén OK (o MENÚ) sobre una casilla para moverla: se agranda, unas flechas indican hacia dónde
    puede ir y el resto se oscurece; OK o ATRÁS la suelta. El orden se guarda.
  - Debajo, filas: modo silencioso (gafas), avisos de batería baja (sí/no), nombres de apps, editar apps,
    **color de acento** (fila de colores, cian por defecto), **usar el inicio de Google TV** (para volver, abre AR Home desde
    la fila de apps), apagar ahora y ajustes del sistema.
- **Seguir viendo**: mantén OK sobre una app del inicio; si publica algo, aparece la etiqueta "Seguir viendo" encima y con
  ARRIBA se abre una fila de carátulas (su "Ver a continuación" con capítulo y progreso, y después sus canales), leídas del
  TvProvider de Android como hacen otros launchers (sin cuentas). Las carátulas se guardan en caché. Las apps que solo publican con Engage SDK de
  Google (Plex) no se pueden leer: esos datos solo están disponibles para apps firmadas por Google.
- **Salida de audio de un vistazo**: junto al Wi-Fi aparece un icono de Bluetooth o de auriculares cuando el sonido va por ahí (nada si suena en las gafas/tele).
- **Aviso de batería baja** encima de cualquier app al 15 % y al 5 % (una vez cada uno; se reinicia al cargar; se puede desactivar).
- Mantén pulsado OK en una app del inicio para moverla con ◀ ▶ (como en Google TV) o quitarla.
- En "Todas las apps", mantén pulsado OK para añadir/quitar del inicio o ver la información de la app.

Instalación: igual que arriba (`scripts/install.sh`, `scripts/debloat.sh`, `scripts/restore.sh`).
