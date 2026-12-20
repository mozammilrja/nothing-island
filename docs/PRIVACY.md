# Privacy

What the app reads, what it keeps, where, and for how long. Based on the code as of this commit. Security
measures (exported components, PendingIntents, secure screens) are in [SECURITY.md](SECURITY.md); permissions
are explained in [PERMISSIONS.md](PERMISSIONS.md).

## Summary
- No accounts, analytics, crash reporting or ads. Network features are described below.
- Notification content, calendar titles, media metadata and caller details are used in memory to draw the
  island and are not written to disk.
- App settings, widget configuration, forecast cache, fitness data, timers, countdowns, per-app rules and
  diagnostics use private storage. Backup and device transfer are disabled.

## Network
Open-Meteo receives city search terms or the coordinates selected for forecast and air quality requests.
Weather and air quality are cached on the device. The optional Nothing Weather reading is never sent to
Open-Meteo or stored in that cache. Update checks contact GitHub.

When a media app publishes album art as an `http(s)` URI instead of a bitmap, `MediaProvider.loadArt()`
opens that URL with `HttpURLConnection` (5 s timeouts) and decodes the image. That request goes to the server the
media app chose, so that server sees the device's IP address and a normal HTTP request. Nothing from the app is
sent in it. All other art comes from bitmaps or `content://` URIs.

`ACCESS_NETWORK_STATE` (`integrations/src/main/AndroidManifest.xml`) is used only to show "connected / offline"
events (`SystemEventsProvider`); it does not open connections.

## What is read and how it is used
| Source | Read by | Used for | Kept |
|---|---|---|---|
| Notifications (title, text, actions, icons, category, extras) | `IslandNotificationListener` → `NotificationProvider` | Previews, calls, navigation, Live Updates, clock-app timers | Memory only, while the notification exists. Content `PendingIntent`s and actions are held to act on taps |
| Notification custom layouts (navigation apps) | `NotificationProvider.remoteViewTexts` | Turn text for navigation | Memory only |
| Media sessions (token, title, artist, art, position) | `MediaProvider` | Island and music widget | Session content stays in memory. The widget remembers the last player package on disk |
| Call state; caller from the call notification | `TelecomProvider`, `NotificationProvider` | Call island | Memory only |
| Calendar instances (title, begin, end) | `CalendarProvider` | Upcoming meetings | Memory only |
| Battery, Bluetooth headset name and battery, ringer, DND, torch, mic-in-use, network type, screen recording of this app | The other providers | System events | Memory only |
| Window types, bounds, titles, foreground package and status bar node bounds | `IslandAccessibilityService` | Apply shade and fullscreen settings, hide on security screens and avoid the clock | Memory only. Node text is never read |
| Visible city, temperature, high, low and condition in Nothing Weather | `NothingWeatherService` with its own optional Android Accessibility grant | Match current conditions to the selected city in widgets and weather details | Memory only for up to one hour. Disabling the service clears the reading. The launcher can retain the last rendered bitmap until it receives an update |
| Installed apps (labels, icons) | `AppInfo` (`QUERY_ALL_PACKAGES`) | App names and icons; app filter list | Labels in memory; icons in the in-memory LRU |

The quick-reply text typed in `ReplyActivity` is handed to the messaging app's `RemoteInput` and not stored.

When Bluetooth popups and battery levels are enabled, the app can query a paired realme Buds Air6 Pro over
Bluetooth for the left bud, case and right bud percentages. The read also runs on preview. It never starts
pairing or changes headset settings.

## What is stored on the device
All in the app's private data directory.

| Store | File | Contents | Retention |
|---|---|---|---|
| DataStore | `files/datastore/island_settings.preferences_pb` | `IslandSettings` as one JSON string | Until changed, reset (Reset screen) or uninstall |
| Widget DataStore | `files/datastore/widget_studio.preferences_pb` | Styles, selected location and Open-Meteo data including coordinates | The forecast is replaced on refresh and cleared on location change or reset |
| Widget preferences | `shared_prefs/widgets.xml` | Last music app package name | Until another player replaces it, app data is cleared or the app is uninstalled |
| Room `app_rules` | `databases/island.db` | Package name + allowed/blocked flags | Until cleared (Reset screen) or uninstall |
| Room `timers` | same | Label you typed, duration, state, end times, boot count | Until you delete the timer |
| Room `stopwatch`, `laps` | same | Times only | Until reset |
| Room `countdowns` | same | Title you typed, target time | Until you delete it |
| Room `diagnostics` | same | Event kind and a detail of at most 120 chars | Newest 500 kept; older than 7 days pruned daily by `DiagnosticsPruneWorker`; "Clear event log" in Settings → Reset |

Diagnostics currently record only `island_started`, `island_stopped` and `provider_error` with the provider id
and exception class name. No notification, media, call or calendar content is ever written to Room or DataStore.

The timer feature posts its own "Timer finished" notification; that is a normal system notification.

## Logs
Logcat lines use tag `Island` at info level: island mode and hide reason, environment flags, gesture type and
zone name, status bar measurements. Zone names can include an activity id, and activity ids embed package names
or notification keys. No titles or text are logged. A debug-level line for navigation notifications logs the
package and category only when debug logging is enabled for the tag.

## Backups and transfer
`android:allowBackup="false"` and `data_extraction_rules.xml` exclude every domain from cloud backup and device
transfer. Uninstalling removes everything.

## User controls
Privacy mode (redact always), hide content on the lock screen (on by default), show notification content, show on
lock screen, per-app allow/block lists, per-source switches, app lock (system `BiometricPrompt`), clear
diagnostics, reset settings and rules.

## Not implemented
- No export or sharing of diagnostics or settings.
- No in-app privacy policy screen. The release checklist still lists a store privacy policy as to do.
