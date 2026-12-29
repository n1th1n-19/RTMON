# RTMON Build Instructions

---

## Prerequisites

- **Android Studio** with Android SDK — [Download](https://developer.android.com/studio)
- **JDK 17** (bundled with Android Studio, or install separately)
- **Git** (to clone the repo)
- **ADB** (included with Android SDK Platform Tools)

---

## Quick Start

### Option 1: Install Pre-built APK

1. Download the latest `app-release.apk` from [Releases](https://github.com/n1th1n-19/RTMON/releases)
2. Transfer to your Android device
3. Enable "Install from Unknown Sources" if prompted
4. Install and add the widget to your home screen

### Option 2: Build from Source

```bash
git clone https://github.com/n1th1n-19/RTMON.git
cd RTMON/android
./gradlew assembleRelease
```

Output: `android/app/build/outputs/apk/release/app-release.apk`

---

## Environment Setup

### Set ANDROID_HOME

**Windows:**
```bash
setx ANDROID_HOME "C:\Users\YourUsername\AppData\Local\Android\Sdk"
setx PATH "%PATH%;%ANDROID_HOME%\platform-tools"
```

**macOS/Linux:**
```bash
export ANDROID_HOME=$HOME/Library/Android/sdk
export PATH=$PATH:$ANDROID_HOME/platform-tools
```

### Create `android/local.properties`

```bash
# Windows
echo "sdk.dir=C:\\Users\\YourUsername\\AppData\\Local\\Android\\Sdk" > android/local.properties

# macOS/Linux
echo "sdk.dir=/Users/YourUsername/Library/Android/sdk" > android/local.properties
```

### Verify setup

```bash
java --version   # Should be 17
adb version
adb devices
```

---

## Building

### Debug APK

```bash
cd android
./gradlew assembleDebug
```

Output: `android/app/build/outputs/apk/debug/app-debug.apk`

### Release APK

```bash
cd android
./gradlew assembleRelease
```

Output: `android/app/build/outputs/apk/release/app-release.apk`

### Clean build

```bash
cd android
./gradlew clean assembleRelease
```

### Install directly to connected device

```bash
cd android
./gradlew installDebug
```

---

## Adding the Widget

1. Long-press your home screen
2. Tap **Widgets**
3. Find **RTMON** and drag it onto your home screen

---

## Customization

### Update interval

`REFRESH_CHOICES` in `Settings.kt`. Android delays app alarms set closer than 5 seconds ahead, so a lower value has no effect.

### Graph history length

`SIZE` in `History.kt`. 20 readings × 5s = 100 seconds.

### Colors

All colors are in `android/app/src/main/res/values/colors.xml` (light) and `values-night/colors.xml` (dark). They were checked together for contrast and color blindness, so re-check them if you change one. Keep red for warnings only.

### Layout

Each design is one file ending in `Design.kt`, listed in `WidgetStyle.kt`. Run the tests, then look at the pictures in `android/app/build/widget-images/`.

### Widget list previews

The phone's widget list shows `preview_*.webp` from `res/drawable-xxhdpi` and `res/drawable-night-xxhdpi`. After changing a first design or its colors, run the tests and convert the new pictures from `android/app/build/widget-images/preview/` and `preview-night/` to lossless WebP under the same names.

---

## Testing

```bash
cd android
./gradlew testReleaseUnitTest lintRelease
```

---

## Building for Release (Signed)

The build reads the signing key from environment variables, so no password is ever stored in the repo. Without them, a release build is signed with the shared debug key.

### Create a key

Keep it outside the repo, with a backup: if it is lost, everyone has to uninstall and reinstall.

```bash
mkdir -p ~/keys
keytool -genkeypair -v -storetype PKCS12 -keystore ~/keys/rtmon.keystore \
  -alias rtmon -keyalg RSA -keysize 4096 -validity 10000
```

### Build

```bash
cd android
export SIGNING_KEYSTORE_PATH=~/keys/rtmon.keystore SIGNING_KEY_ALIAS=rtmon
read -rs SIGNING_STORE_PASSWORD && export SIGNING_STORE_PASSWORD
./gradlew assembleRelease
```

---

## Troubleshooting

### Gradle build failed

```bash
cd android
./gradlew clean
./gradlew assembleDebug --stacktrace
```

### Missing SDK components

```bash
sdkmanager "platforms;android-34"
sdkmanager "build-tools;34.0.0"
```

### Permission denied (Linux/macOS)

```bash
chmod +x android/gradlew
```

### Stats not updating

Tap the widget or open RTMON, which restarts updates. If it keeps happening, disable battery optimization: Settings → Apps → RTMON → Battery → Unrestricted

View crashes:

```bash
adb logcat *:E | grep rtmon
```

### Widget not appearing

1. Reinstall the APK
2. Restart the device
3. Check `adb shell dumpsys appwidget` for receiver registration

### Theme not switching

Requires Android 10+. The graphs follow at the next refresh, within about 5 seconds.

---

## Debugging

```bash
# Memory usage
adb shell dumpsys meminfo io.github.n1th1n19.rtmon

# CPU usage
adb shell top -m 10 | grep rtmon

# Widget host info
adb shell dumpsys appwidget

# Battery stats
adb shell dumpsys battery

# Uninstall
adb uninstall io.github.n1th1n19.rtmon
```

---

## Key Files

| File | Purpose |
| --- | --- |
| `android/app/src/main/java/io/github/n1th1n19/rtmon/SystemStatsWidget.kt` | Widget updates and alarms |
| `…/rtmon/StatsSampler.kt` | Reads the stats and stores recent history |
| `…/rtmon/Stats.kt`, `History.kt` | Calculations, covered by unit tests |
| `…/rtmon/WidgetRenderer.kt` | Turns a design into an image at the widget's size |
| `…/rtmon/*Design.kt`, `DrawKit.kt` | The designs, and the shapes they share |
| `…/rtmon/WidgetLauncherActivity.kt`, `AppScreens.kt` | The app: navigation, and its screens in Jetpack Compose |
| `…/rtmon/Settings.kt` | Theme and refresh rate |
| `…/rtmon/StylePickerActivity.kt` | Screen for choosing a design |
| `…/rtmon/Circle*.kt` | The round widget: its designs, saved looks and picker |
| `…/rtmon/Panel*.kt`, `Readings.kt` | The extra widgets: what each shows, their drawings, picker and readings |
| `android/app/src/main/res/layout/widget_system_stats.xml` | Widget background and image |
| `android/app/src/main/res/values/colors.xml` | Light theme colors |
| `android/app/src/main/res/values-night/colors.xml` | Dark theme colors |
| `android/app/src/main/res/drawable/widget_background.xml` | Rounded background shape |
| `android/app/src/main/AndroidManifest.xml` | Permissions and receivers |

---

## Version Info

- **Min Android:** 6.0 (API 23)
- **Target Android:** 14 (API 34)
- **Package:** `io.github.n1th1n19.rtmon`
