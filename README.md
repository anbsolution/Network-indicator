# Network Indicator

Android app for showing real-time mobile/Wi-Fi download and upload speeds in a compact, draggable top-edge indicator.

Android does not provide third-party apps with a supported API to insert custom live text into the native status bar beside the clock, signal, and battery icons. The app therefore uses an Android `TYPE_APPLICATION_OVERLAY` window positioned just below the status bar and clamped away from the system bars. It is a separate overlay, not native status-bar text. The foreground notification shows the current speeds in the notification shade and an app icon in the status bar.

## Features

- Live download and upload speed on mobile data and Wi-Fi
- Draggable on-screen indicator
- Round circular speed widget by default; tap to expand into a bar, and drag to snap it to the nearest screen edge
- Notification "Stop" action
- Quick Settings tile to start or stop the indicator
- Configurable speed units, refresh interval, and indicator theme
- Choose whether the indicator shows download, upload, or both speeds
- Adjustable circular indicator size and opacity
- ON/OFF indicator switch and adjustable overlay text size
- Live connection type and per-session download/upload totals
- Reset session totals without clearing daily usage history
- Persistent daily download/upload totals that reset at local midnight
- Seven-day chart of tracked download/upload usage
- Export the tracked weekly usage report as CSV
- Rolling download/upload activity chart in the app
- Remembers the floating indicator position
- Foreground notification and battery-optimization settings shortcut
- Foreground notification while monitoring
- Starts when enabled after the required overlay permission is granted
- Designed for Samsung Galaxy A06 5G and other Android devices

## Build

Open this project in Android Studio and run the `app` configuration, or build a debug APK with:

```sh
./gradlew assembleDebug
```

The APK is written to `app/build/outputs/apk/debug/app-debug.apk`. Install it on a connected device with `adb install -r app/build/outputs/apk/debug/app-debug.apk`. GitHub Actions also publishes the debug APK as the `Network-Indicator-debug` workflow artifact.

Requirements:

- Android Studio
- Android SDK 35
- Java 17

## Android permissions

Enable the feature with the in-app switch. Android will request "Display over other apps" permission, which must be allowed in system settings before the overlay can appear. Android 13 and later also request notification permission so the foreground service's ongoing notification can be shown. No usage-access permission is required: speed is sampled from Android's `TrafficStats` counters once per configured interval.

The overlay defaults to the first safe row below the status bar, can be dragged, and stays clear of the status and navigation bars. Its size, theme, and refresh interval are configurable. Network type is checked on each update so disconnects and reconnects are reflected. The notification refreshes less often than the overlay to reduce background work.

For better background reliability, use the app's battery settings shortcut and allow unrestricted background use. Samsung may also require allowing the app under Battery > Background usage limits > Never sleeping apps. Android may still stop background services under system restrictions; turn the indicator on again if it is stopped after a reboot.