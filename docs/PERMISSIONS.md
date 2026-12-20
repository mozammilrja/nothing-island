# Permissions

| Permission | Required? | Why |
|---|---|---|
| Island overlay accessibility service | Required for the overlay | Draw the island above the status bar and detect shade, fullscreen and security screens from the window list |
| Nothing Weather sync accessibility service | Optional, separate grant | Read five visible conditions fields from `com.nothing.weather` when opened. The reading stays in memory for up to one hour |
| Coarse or fine location | Optional | Find the local forecast and air quality. A manually selected city also works |
| Notification listener | Required for content | Music sessions, calls, timers, navigation, Live Updates, previews |
| `ACCESS_NETWORK_STATE` | Yes (install-time) | Wi-Fi / mobile / offline events; declared by the integrations module |
| `QUERY_ALL_PACKAGES` | Yes | App names and icons for notifications and the app filter list |
| `INTERNET` | Optional use | Album art, update checks and Open-Meteo city search, forecast and air quality |
| `VIBRATE` | Yes | Haptics |
| `POST_NOTIFICATIONS` | Recommended | Timer alarm notification |
| `USE_EXACT_ALARM`, `RECEIVE_BOOT_COMPLETED` | Yes (timer) | Ring on time; re-arm after reboot |
| `REQUEST_IGNORE_BATTERY_OPTIMIZATIONS` | Recommended | Ask to keep the service alive |
| `BLUETOOTH_CONNECT` | Optional | Headset names and battery |
| `READ_PHONE_STATE` | Optional | Call state for dialers without a call notification, missed calls |
| `ANSWER_PHONE_CALLS` | Optional | Answer / end from the island |
| `READ_CALENDAR` | Optional | Upcoming meetings |
| `DETECT_SCREEN_RECORDING` | Optional (API 35+) | Screen-recording indicator |
| `USE_BIOMETRIC` | Optional | App lock via the system prompt |

Every optional permission only enables the feature named; the app works without it.
The app does not request microphone, contacts, SMS, storage or `SYSTEM_ALERT_WINDOW`.
