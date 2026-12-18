# Island

A Dynamic-Island-style pill around the front camera of the Nothing Phone (2a) (works on other Android 12+ phones with a centred punch-hole).

- **Idle:** a small black ring around the camera (can be hidden in the app).
- **Notifications:** expands into a card with app, title and text. Tap opens the notification; swipe up dismisses.
- **Music/video:** compact pill with art and moving bars. Tap to expand with previous / play-pause / next. Tap the art or title to open the app; tap outside or swipe up to collapse.
- **Charging:** shows the battery level when you plug in.
- Hides in landscape, in fullscreen apps and while the notification shade is open.

## Build and install over wireless debugging

```bash
export JAVA_HOME=~/Android/jdk ANDROID_HOME=~/Android/sdk
./gradlew assembleDebug
ADB=~/Android/platform-tools/adb
$ADB connect <phone-ip>:5555        # or pair: $ADB pair <ip>:<pair-port> then connect
$ADB install -r app/build/outputs/apk/debug/app-debug.apk
$ADB shell settings put secure enabled_accessibility_services dev.island/dev.island.IslandService
$ADB shell settings put secure accessibility_enabled 1
$ADB shell cmd notification allow_listener dev.island/dev.island.NotifListener
```

Note: `settings put secure enabled_accessibility_services` replaces the list. If you use other accessibility services, append with `:`.
