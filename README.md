# Network Indicator

Android app for showing real-time mobile/Wi-Fi download and upload speeds in a small draggable floating indicator.

## Features

- Live download and upload speed on mobile data and Wi-Fi
- Draggable on-screen indicator
- Notification "Stop" action
- Configurable speed units, refresh interval, and indicator theme
- Live connection type and per-session download/upload totals
- Rolling download activity chart in the app
- Remembers the floating indicator position
- Foreground notification and battery-optimization settings shortcut
- Foreground notification while monitoring
- Starts after Android overlay permission is granted
- Designed for Samsung Galaxy A06 5G and other Android devices

## Build

Open this project in Android Studio and run the `app` configuration.

Requirements:

- Android Studio
- Android SDK 35
- Java 17

## Android permissions

The app requires notification and "Display over other apps" permissions. Overlay permission is Android-protected and must be enabled manually in system settings.

Android shows the app icon in the status bar; live speed text appears in the ongoing notification and its expanded notification shade. For better background reliability, use the app's battery settings shortcut and allow unrestricted background use. Samsung may also require allowing the app under Battery > Background usage limits > Never sleeping apps. Android may still stop background services under system restrictions; start the indicator again after reboot if needed.