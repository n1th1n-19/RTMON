# 2026-12-29 — A real app

## Changes
- The app now opens on live readings for CPU, memory, battery and network, with a plain line at the top that says if anything needs attention
- Tap a reading for details: every CPU core, memory used and free, battery temperature, voltage and health, download and upload
- Settings: light or dark app, widget updates every 5, 15 or 60 seconds, and the main widget's design
- A first-run screen, one **Add a widget** page, and help for phones that stop widgets to save battery
- The screens use Jetpack Compose, which makes the download about 2 MB instead of 0.8 MB

# 2026-12-29 — Widget list previews and app icon

## Changes
- The phone's widget list now shows what each widget looks like, in light and dark. Before, it showed the app icon, which was nearly invisible on a dark background
- New app icon: an R inside a ring of LED dots, on a solid background, with themed icons on Android 13+

# 2026-12-29 — Twelve more widgets

## Changes
- New widgets: Battery, Storage, Uptime, Pill, Network, Circle row, Heatmap, Data odometer, Charge bar, Triple rings, CPU cores, and Clock and stats
- **Add another widget** in the app shows them all; the home screen's widget list has one entry for each size
- Red now also marks a battery at 45 °C or more and storage that is 95% full
- With a clock on the home screen, one refresh lands just after each new minute

# 2026-12-29 — Circle widgets

## Changes
- New round widget that shows CPU, RAM, battery or network, in ten designs
- **Add a circle widget** in the app lets you choose the reading and the design first

# 2026-12-29 — Four more designs

## Changes
- New designs: Bars, Terminal, Glass and Focus, which makes ten

# 2026-12-29 — Open-source LED font

## Changes
- LED numbers now use Doto (SIL Open Font License). The old LED Dot-Matrix font was only free for personal use, so it is gone from the app and the repo

# 2026-12-29 — Race odometer

## Changes
- New design: Race odometer, with rev counters, a redline, number wheels and shift lights
- Added a second cut-down Saira font (11 KB, SIL Open Font License) for it

# 2026-12-28 — Five widget designs

## Changes
- New designs: Dot Matrix (the default), Digital cluster, Rings and Material You. The line graphs are now called Classic
- **Choose a design** in the app sets all widgets; on Android 12+ a long press on a widget changes just that one
- New widgets start at 4×2 and resize down to 2×1
- Added a cut-down Saira font (4 KB, SIL Open Font License) for Digital cluster

# 2026-12-28 — Widget fixes, new app ID

**Uninstall the old RTMON before installing this version.** The app ID is new, so Android would otherwise keep both.

## Changes
- App ID and package are now `io.github.n1th1n19.rtmon`
- Refresh is 5 seconds, the fastest Android allows for app alarms; the graph covers 100 seconds
- Android 13+ no longer asks for *Alarms & reminders* (`USE_EXACT_ALARM`)
- Opening the app or tapping the widget restarts updates, for example after a force stop
- Numbers use the LED font on every launcher, because the widget draws them itself
- New light and dark colors with enough contrast; red only marks high CPU or RAM and low battery
- Graphs show a break where the screen was off, and the newest reading is at the right edge
- The widget is drawn at its real size, with a layout for wide, short sizes
- Screen readers say the readings, such as "CPU 48 percent"
- `SystemStatsWidget.kt` split into sampling, calculations, history and drawing, with unit tests that run in CI
- Removed leftover Expo and React Native settings, the network state permission, `core-ktx` and a duplicate font

# 2026-10-21 00:20 — Widget shows real data

## Changes
- `SystemStatsWidget.kt` — CPU reads `/proc/stat` where allowed, else cpufreq frequency load; shows `--` when unavailable instead of a fake 0
- `SystemStatsWidget.kt` — Refresh via chained one-shot exact alarm (setRepeating was clamped to 60s); falls back to inexact when exact alarms not granted; re-arms while screen off
- `SystemStatsWidget.kt` — Sample once per tick for all widget instances; counter baselines persisted in prefs with elapsedRealtime + staleness check; negative deltas (reboot) dropped
- `SystemStatsWidget.kt` — Network graph stores raw bytes/s and scales to the visible window (64 KB/s floor) instead of an ever-growing max; network gets its own amber color
- `SystemStatsWidget.kt` — Removed dead pre-Lollipop battery branch; invalid capacity shows `--`
- `WidgetLauncherActivity.kt` — Requests exact-alarm permission on Android 12+ when missing
- `AndroidManifest.xml` — Replaced unobtainable `BATTERY_STATS` with `SCHEDULE_EXACT_ALARM`; dropped unused `ACTION_UPDATE_STATS` filter
- `widget_system_stats.xml` — Placeholder values `00%`/`0M` → `--`
- `README.md`, `INSTRUCTIONS.md` — Updated refresh/CPU docs

# 2026-03-28 00:00 — Remove Expo/React Native, convert to pure Android project

## Changes
- `android/settings.gradle` — Rewrote to standard Android `pluginManagement` + `dependencyResolutionManagement` blocks; removed all Node/RN/Expo references
- `android/build.gradle` — Rewrote to use `plugins {}` block with AGP 8.3.2 and Kotlin 1.9.23; removed React Native Gradle plugin and npm-resolved repositories
- `android/app/build.gradle` — Rewrote to plain Android app build; removed `com.facebook.react` plugin, `getRNVersion()`, `react {}` block, and all RN/Expo dependencies; added `androidx.appcompat:appcompat:1.6.1` and `androidx.core:core-ktx:1.12.0`
- `android/gradle.properties` — Stripped to four essential properties; removed all RN/Expo/Hermes/GIF/webp flags
- `android/app/src/main/AndroidManifest.xml` — Removed `MainApplication`, Expo meta-data, `MainActivity`, `DevSettingsActivity`, deep-link queries block, and unused permissions (INTERNET, READ/WRITE_EXTERNAL_STORAGE, SYSTEM_ALERT_WINDOW, VIBRATE); kept only widget-required permissions
- `android/app/src/main/res/values/styles.xml` — Simplified to minimal `AppTheme`; removed `ResetEditText` and `Theme.App.SplashScreen`
- `android/app/src/main/res/values/colors.xml` — Removed `splashscreen_background`, `colorPrimary`, `colorPrimaryDark`; kept widget colors only
- `.gitignore` — Removed Node/Expo entries; kept Android build artifacts and `personal/`
- `README.md` — Removed EAS Build option and `npm install` step from build instructions
- `INSTRUCTIONS.md` — Rewrote entirely; removed Node.js, npm, Expo CLI prerequisites and all Expo-specific commands; now Gradle-only

## Deleted Files
- `App.tsx` — Empty Expo entry point, not needed
- `package.json` — Node dependencies, not needed
- `package-lock.json` — npm lockfile, not needed
- `tsconfig.json` — TypeScript config for RN layer, not needed
- `app.json` — Expo project config, not needed
- `eas.json` — EAS Build profiles, not needed
- `android/react-settings-plugin/` — Expo Gradle plugin stub, not needed
- `android/app/src/debug/AndroidManifest.xml` — RN dev-mode manifest, not needed
- `android/app/src/main/java/com/nothing/systemwidget/MainActivity.kt` — React Native activity, not needed
- `android/app/src/main/java/com/nothing/systemwidget/MainApplication.kt` — React Native application class, not needed
- `android/app/src/main/res/drawable/rn_edit_text_material.xml` — RN UI drawable, not needed
- `android/app/src/main/res/drawable/splashscreen.xml` — Expo splash screen drawable, not needed
- `node_modules/` — npm packages, not needed
