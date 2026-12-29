# RTMON

A real-time system monitoring widget for any Android phone (6.0 and up). Shows live CPU, RAM, battery, and network stats directly on your home screen — with color-coded graphs and a retro LED Dot-Matrix aesthetic.

![Four screens of the RTMON app: all widgets, the now-playing widgets, the circle widgets, and the readings](assets/screenshots/app.webp)

*Drawn by the app itself, with example readings and an example song.*

---

## Features

- Live CPU, RAM, battery, and network speed — real readings only; shows `--` when a value can't be measured
- Classic design: color-coded line graphs of the last 100 seconds (CPU violet, RAM green, battery blue, network amber), with a break where the screen was off
- Ten designs: Dot Matrix, Digital cluster (a car dashboard), Race odometer (rev counters and number wheels), Rings, Material You (colors from your wallpaper), Bars, Terminal, Glass (see-through), Focus (one big CPU number) and Classic line graphs. All but Terminal and Glass follow light and dark mode
- Circle widgets for one reading, from a single cell up, in ten designs: Dot ring, Ring, Gauge, Segments, Liquid, Pie, Pulse, Icon, Rev counter and Digital dial. Add one from the app. On Android 12+ a long press changes it; on older versions, remove it and add it again
- Twelve more widgets: Battery, Storage, Uptime, Pill, Network (download and upload), Circle row, Heatmap (the last 13 minutes, one dot per reading), Data odometer, Charge bar, Triple rings, CPU cores, and Clock and stats. See [More widgets](#more-widgets)
- Eight now-playing widgets with buttons, from a small pill to a cassette. See [Now playing](#now-playing)
- Resizes from a small 2×1 strip to a full screen, showing what fits
- Red only ever means "needs attention": high CPU or RAM, a low or hot battery (45 °C and up), or storage that is 95% full
- Works with screen readers
- Widgets follow your phone's light or dark mode. The app itself is always dark
- Refreshes every 5, 15 or 60 seconds, paused while the screen is off
- An app that shows every widget with your phone's live readings, ready to add with a tap. It also has readings, details for each one (such as every CPU core, or battery temperature and health), and settings. It has no internet permission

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

**From the app (Android 8+):** open RTMON → tap a widget → **Add to home screen**. On Android 12, if **Allow 5-second refresh** shows under **Readings**, tap it and turn on *Alarms & reminders*.

**Manually:** long-press your home screen → **Widgets** → drag **RTMON** on. On Android 12, then open the RTMON app once to allow the 5-second refresh.

---

## Choose a design

- **All widgets:** open RTMON → **Settings** → **Main widget design**.
- **One widget:** long-press it → **Settings** (Android 12+), or pick when you add it.

---

## More widgets

**From the app (Android 8+):** open RTMON → tap one → **Add to home screen**. **Circles**, **Small**, **Wide** and **Music** at the top show one kind.

**From the home screen:** the widget list has one entry for each size. On Android 12+ a long press changes what it shows; on older versions, choose when you add it.

| Entry | Size | Shows one of |
| --- | --- | --- |
| **RTMON small** | 2×1 | Battery, Storage, Uptime, or a Pill for CPU, RAM, battery or network |
| **RTMON strip** | 4×1 | Network, Circle row, Heatmap for CPU or network, Data odometer, Charge bar |
| **RTMON square** | 2×2 | Triple rings, CPU cores |
| **RTMON clock** | 4×2 | Time and date with the four main stats |

---

## Now playing

Eight players show the current song and have buttons for previous, play or pause, and next. **Music** at the top of the app shows them all.

| Entry | Size | Shows one of |
| --- | --- | --- |
| **RTMON player small** | 2×1 | Player pill (play or pause only) |
| **RTMON player strip** | 4×1 | Player bar, Dot player |
| **RTMON player square** | 2×2 | Album cover, Record, Click wheel |
| **RTMON player large** | 4×2 | Player card, Cassette |

**To see the song,** tap a player in the app → **Allow access to what's playing** → turn on RTMON. Android only shares the current song together with notification access. RTMON doesn't read your notifications and has no internet permission. The code is in [Player.kt](android/app/src/main/java/io/github/n1th1n19/rtmon/Player.kt). Without access, the buttons still work.

**Switch blocked?** Android 13 and up do this for apps that don't come from a store. Try the switch once, then open RTMON's app info → ⋮ → **Allow restricted settings**.

**On the lock screen:** the players are marked for lock screens, but the phone decides whether it shows widgets there. Google has added this to newer Android versions, and each phone maker chooses whether to offer it. Look for widgets in your phone's lock screen settings. On Samsung phones, the LockStar module of Good Lock may be able to add them. The song then shows without unlocking.

---

## What the numbers mean

| Stat | Source | Notes |
| --- | --- | --- |
| **RAM** | `ActivityManager.MemoryInfo` | Used ÷ total — same figure as Android's memory settings |
| **BAT** | `BatteryManager` | Charge level |
| **NET** | `TrafficStats` | Device-wide upload + download bytes/s (Wi-Fi + mobile). Graph scales to the busiest point in the last 100s (min 64 KB/s) |
| **CPU** (Android 7 and below) | `/proc/stat` | True utilisation |
| **CPU** (Android 8+) | `/sys/devices/system/cpu/*/cpufreq` | **Frequency load**: current clock ÷ max clock across cores. Android 8+ blocks `/proc/stat` for normal apps (only root/system apps can read real CPU usage), so this is the closest real signal. Tracks load, but isn't identical to it |
| **Battery details** | `ACTION_BATTERY_CHANGED` | Temperature, voltage and charging state. "Full in" is Android's own estimate (Android 9+), and only shows when the phone gives one |
| **Storage** | `StatFs` | The part of the phone that holds your apps and files, so the total is smaller than the size on the box |
| **CPU cores** | `cpufreq` | Current clock ÷ max clock for each core. An empty bar is a core the phone has switched off |
| **Data used** | `TrafficStats` | Upload + download since the phone last started, Wi-Fi included. It is not your data plan's usage |
| **Uptime** | `SystemClock` | Time since the phone last started, sleep included |

Network speed (and CPU on Android 7 and below) shows `--` for about 5 seconds after the screen turns on — each rate needs two readings.

---

## Customization

All customization is done by editing source files and rebuilding.

**Refresh rate** — `Settings.kt`:

```kotlin
val REFRESH_CHOICES = listOf(5, 15, 60)  // seconds; Android delays anything faster to 5
```

**Graph history** — `History.kt`:

```kotlin
const val SIZE = 20  // 20 points × 5s = 100s
const val TRAIL = 156  // heatmap: 156 points × 5s = 13 minutes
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
| Screen on | Every 5 seconds, the fastest Android allows for app alarms, or 15 or 60 if you choose that in settings. Graphs then cover more time: 20 readings each |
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

**Updates slower than every 5s** — on Android 12, open RTMON → **Readings** and tap **Allow 5-second refresh**

**Clock runs late** — the clock moves with the other readings, so it needs the 5-second refresh. On Android 12, open RTMON → **Readings** and tap **Allow 5-second refresh**

**Stats frozen** — tap the widget or open RTMON, which restarts updates. If it keeps happening, open RTMON → **Settings** → **If updates stop**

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
