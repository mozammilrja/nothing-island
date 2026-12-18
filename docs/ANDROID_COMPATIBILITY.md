# Android compatibility

- **minSdk 31 (Android 12)**, targetSdk 37. Built against `android-37.2`.
- Verified on Nothing Phone (2a), Nothing OS on Android 17.

## Overlay type — deviation from the original spec
The spec asked for a `TYPE_APPLICATION_OVERLAY` window. On the target device such a window is placed under the
status bar, and a tap on the camera area opens the notification shade instead of reaching the island. With the
user's approval the app uses a `TYPE_ACCESSIBILITY_OVERLAY` from an accessibility service, which is the only public
window type that is drawn above the status bar and receives touches there. Consequences:
- The user must enable the accessibility service (and, for sideloaded installs on Android 13+, allow restricted settings).
- The service is configured for window events only and does not read screen content.
- Google Play has policies for accessibility-service use; see [KNOWN_LIMITATIONS.md](KNOWN_LIMITATIONS.md).

## Version-specific behaviour
| API | Behaviour |
|---|---|
| 31+ | API-33 parcelable getters go through `BundleCompat` / `IntentCompat`. Core island, notifications, media, battery, Bluetooth (BLUETOOTH_CONNECT), TelephonyCallback |
| 33+ | POST_NOTIFICATIONS needed for timer alarms |
| 34+ | Exact alarms: `USE_EXACT_ALARM` declared for the timer use case; PendingIntent background start uses `MODE_BACKGROUND_ACTIVITY_START_ALLOWED` (31–33 send without that option) |
| 35+ | Screen-recording callback (own app only) |
| 36+ | Live Updates (promoted ongoing, MetricStyle) parsed; PendingIntent background start uses `MODE_BACKGROUND_ACTIVITY_START_ALLOW_ALWAYS` |

## OEM notes
- Nothing OS filters `Log.d`; the app logs state changes with `Log.i` under the tag `Island` (no content).
- Some OEMs kill background services; the setup flow asks for unrestricted battery use.
- After a force-stop Android does not re-bind the accessibility service until it is toggled off and on.
