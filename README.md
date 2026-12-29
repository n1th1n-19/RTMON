# RTMON

A real-time system monitoring widget for any Android phone (6.0 and up). Shows live CPU, RAM, battery, and network stats directly on your home screen — with color-coded graphs and a retro LED Dot-Matrix aesthetic.

![RTMON widget screenshot](assets/screenshots/shots.jpg)

---

## Features

- Live CPU, RAM, battery, and network speed — real readings only; shows `--` when a value can't be measured
- Classic design: color-coded line graphs of the last 100 seconds (CPU violet, RAM green, battery blue, network amber), with a break where the screen was off
- Ten designs: Dot Matrix, Digital cluster (a car dashboard), Race odometer (rev counters and number wheels), Rings, Material You (colors from your wallpaper), Bars, Terminal, Glass (see-through), Focus (one big CPU number) and Classic line graphs. All but Terminal and Glass follow light and dark mode
- Circle widgets for one reading, from a single cell up, in ten designs: Dot ring, Ring, Gauge, Segments, Liquid, Pie, Pulse, Icon, Rev counter and Digital dial. Add one with **Add a circle widget** in the app. On Android 12+ a long press changes it; on older versions, remove it and add it again
- Resizes from a small 2×1 strip to a full screen, showing what fits
- Red only ever means "needs attention": high CPU or RAM, or low battery
- Works with screen readers
- Automatic light and dark theme support
- 5-second refresh, paused while the screen is off
- Tiny companion screen: one-tap **Add widget**

---

## Install

**Pre-built APK** — grab `app-release.apk` from the [latest release](https://github.com/n1th1n-19/RTMON/releases/latest) and sideload it.

> **Upgrading from v1.1.0 or older?** Uninstall the old RTMON first, then install this one and add the widget again. The app has a new ID (`io.github.n1th1n19.rtmon`), so Android treats it as a different app and would otherwise keep both. This is a one-time step.

**Build from source** — requires Android Studio and JDK 17:

```bash
git clone https://github.com/n1th1n-19/RTMON.git
cd RTMON/android
./gradlew assembleRelease
```

APK output: `app/build/outputs/apk/release/app-release.apk`

---

## Add to Home Screen

**From the app (Android 8+):** open RTMON → **Add widget to home screen** → **Add to home screen**. On Android 12, if the **Allow 5-second refresh** button shows, tap it and turn on *Alarms & reminders*.

**Manually:** long-press your home screen → **Widgets** → drag **RTMON** on. On Android 12, then open the RTMON app once to allow the 5-second refresh.

---

## Choose a design

- **All widgets:** open RTMON → **Choose a design**.
- **One widget:** long-press it → **Settings** (Android 12+), or pick when you add it.

---

## What the numbers mean

| Stat | Source | Notes |
| --- | --- | --- |
| **RAM** | `ActivityManager.MemoryInfo` | Used ÷ total — same figure as Android's memory settings |
| **BAT** | `BatteryManager` | Charge level |
| **NET** | `TrafficStats` | Device-wide upload + download bytes/s (Wi-Fi + mobile). Graph scales to the busiest point in the last 100s (min 64 KB/s) |
| **CPU** (Android 7 and below) | `/proc/stat` | True utilisation |
| **CPU** (Android 8+) | `/sys/devices/system/cpu/*/cpufreq` | **Frequency load**: current clock ÷ max clock across cores. Android 8+ blocks `/proc/stat` for normal apps (only root/system apps can read real CPU usage), so this is the closest real signal. Tracks load, but isn't identical to it |

Network speed (and CPU on Android 7 and below) shows `--` for about 5 seconds after the screen turns on — each rate needs two readings.

---

## Customization

All customization is done by editing source files and rebuilding.

**Refresh rate** — `SystemStatsWidget.kt`:

```kotlin
const val REFRESH_MS = 5_000L  // Android delays anything faster to 5 seconds
```

**Graph history** — `History.kt`:

```kotlin
const val SIZE = 20  // 20 points × 5s = 100s
```

**Colors** — `res/values/colors.xml` (light) and `res/values-night/colors.xml` (dark):

```xml
<color name="widget_background">#E8E8E8</color>
<color name="widget_ink">#111111</color>
<color name="stat_cpu">#6A4CE2</color>
```

---

## Refresh & battery

| Condition | Refresh |
| --- | --- |
| Screen on | Every 5 seconds, the fastest Android allows for app alarms |
| Screen on, Android 12 without *Alarms & reminders* | Slower and uneven (Android batches inexact alarms) |
| Screen off | Paused — alarms never wake the device |

---

## Releasing

- **New version:** Actions → *Build and release APK* → **Run workflow** (on `main`) → pick `patch` / `minor` / `major`. Tags the next version (e.g. `v1.0.1`), builds a signed APK and publishes it as the latest release.
- **Every merge to `main`:** publishes a pre-release dev build (`vX.Y.Z-dev.<n>`).
- **Pull requests:** tested, built and linted, not released.
- `versionCode` is the commit count on `main`, so every build installs as an upgrade.
- Signing needs repo secrets `SIGNING_KEYSTORE_BASE64`, `SIGNING_STORE_PASSWORD`, `SIGNING_KEY_ALIAS` (PKCS12 keystore — key password = store password). The release fails rather than ship a debug-signed APK if they're missing.

---

## Troubleshooting

**CPU shows `--`** — the device exposes neither `/proc/stat` nor cpufreq to apps

**CPU stuck at 50% on the emulator** — expected: emulator vCPUs report a fixed fake clock (1 of 2 kHz). Real phones report real clocks

**Updates slower than every 5s** — on Android 12, open RTMON and tap **Allow 5-second refresh**

**Stats frozen** — tap the widget or open RTMON, which restarts updates. If it keeps happening, disable battery optimization: Settings → Apps → RTMON → Battery → Unrestricted

**"App not installed" when updating** — uninstall the old version first (see the note under Install)

**Widget missing** — reinstall the APK, then re-add the widget

**Build failed** — clean and retry:

```bash
cd android
./gradlew clean assembleRelease
```

---

## Limitations

- Android only
- Network speed is device-wide, not per-app
- CPU on Android 8+ is frequency load, not true utilisation (see [What the numbers mean](#what-the-numbers-mean))
- Dark/light auto-switching requires Android 10+

---

## Roadmap

See [ROADMAP.md](ROADMAP.md).

---

## License

MIT — see [LICENSE](LICENSE). The LED numbers are a cut-down [Doto](https://github.com/oliverlalan/Doto) with a smaller full stop, under the [SIL Open Font License](licenses/Doto-OFL.txt). The fonts in Digital cluster and Race odometer are cut-down versions of [Saira](https://github.com/Omnibus-Type/Saira), under the [SIL Open Font License](licenses/Saira-OFL.txt).
