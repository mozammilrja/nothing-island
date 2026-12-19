# Provider SDK

Providers turn Android signals into `IslandActivity` objects. The contract is two small interfaces in
`integrations/src/main/kotlin/dev/island/integrations/Api.kt`. This is an in-repo interface, not a published
library: there is no plugin loading, no versioning and no way for other apps to add providers.

## The interfaces
```kotlin
interface ActivitySink {
    fun setPersistent(source: String, activities: List<IslandActivity>)  // replace all of one source
    fun post(activity: IslandActivity)                                    // one-off, queued by priority
    fun remove(id: String)                                                // drop a queued/showing one-off
}

interface ActivityProvider {
    val id: String
    fun start(sink: ActivitySink)
    fun stop()
    fun onAction(activityId: String, actionId: String, input: String? = null): ActionResult = ActionResult.NotHandled
    fun openIntent(activityId: String): PendingIntent? = null
    fun owns(activityId: String) = activityId.startsWith("$id:")
}

sealed interface ActionResult { Done; NotHandled; NeedsInput(activityId, actionId, label); Launch(intent) }
```
The sink is implemented in `IslandRuntime`; calls from any thread are moved to the main thread and passed to the
`Orchestrator` (see [ACTIVITY_ENGINE.md](ACTIVITY_ENGINE.md)).

## Existing providers
| Class | `id` | Persistent sources | Posts (transient) | Signals | Permissions |
|---|---|---|---|---|---|
| `NotificationProvider` | `notif` | `notif-calls`, `notif-nav`, `notif-live` | Notification previews | `IslandNotificationListener` callbacks | Notification access |
| `MediaProvider` | `media` | `media` | - | `MediaSessionManager` sessions | Notification access |
| `TelecomProvider` | `tel` | `tel` (only when no call notification) | Missed calls | `TelephonyCallback` | `READ_PHONE_STATE`, `ANSWER_PHONE_CALLS` (optional) |
| `BatteryProvider` | `battery` | - | Charging, unplugged, full, low, saver | Battery broadcasts | none |
| `BluetoothProvider` | `bt` | - | Headset connect/disconnect, output change | ACL broadcasts, `AudioDeviceCallback` | `BLUETOOTH_CONNECT` (optional) |
| `SystemEventsProvider` | `sys` | `sys` (flashlight, mic in use, screen recording) | Ringer, DND, unlock, network | Broadcasts, torch, audio recording, network, screen-recording callbacks | `ACCESS_NETWORK_STATE`, `DETECT_SCREEN_RECORDING` |
| `CalendarProvider` | `cal` | `cal` (meetings, countdowns) | - | `CalendarContract.Instances`, Room countdowns | `READ_CALENDAR` (optional) |
| `TimerProvider` (`feature:timer`) | `timer` | `timer` (timers, stopwatch) | Timer done | `TimerRepository` (Room) | `USE_EXACT_ALARM`, `POST_NOTIFICATIONS` |

All are Hilt `@Singleton`s with an `@Inject constructor`, and each reads `SettingsRepository.settings` itself to
honour its own switches.

## Rules
- **Ids.** Every activity id starts with `"<provider id>:"` (for example `media:com.spotify.music:42`,
  `timer:t:3`). `IslandRuntime` routes taps and actions to the first provider whose `owns()` returns true. Choose
  an id that is not a prefix of another provider's id. Source names for `setPersistent` are free-form.
- **Main thread.** Register callbacks on the main looper or post results to it. Do IO on `Dispatchers.IO` or an
  executor and publish afterwards.
- **Persistent vs post.** Long-lived state: `setPersistent(source, list)` with `persistent = true`; send the
  full list each time and an empty list to clear. Events: `post()` with `persistent = false` and a `timeoutMs`.
  Re-posting the same id updates it in place.
- **Priority.** Pick the `PriorityClass` that matches the user-facing category; the user can reorder classes.
- **Privacy.** Keep content in memory only. Set `sensitive = true` for anything that should be redacted on the
  lock screen. Never log or write titles or text. See [PRIVACY.md](PRIVACY.md).
- **Images.** Put bitmaps and drawables into `ImageStore` (`putImage`, `putIcon`) and pass the key as
  `imageKey` / `iconKey`. Use `AppInfo(context, images)` for app labels and icons.
- **Public APIs only.** No reflection, hidden APIs or root. Guard version-specific calls with
  `Build.VERSION.SDK_INT` or AndroidX compat helpers; minSdk is 31.
- **Permissions.** Check at runtime and degrade quietly when missing. Declare permissions the provider uses in
  `integrations/src/main/AndroidManifest.xml` (or the feature module's manifest).
- **stop()** must unregister everything and clear its persistent sources.

## Actions
Buttons are `ActivityAction(id, label, style, glyph, needsInput)` on the activity. A tap reaches
`onAction(activityId, actionId)`:
- Do the work and return `Done`, or return `Launch(pendingIntent)` to let the host open a screen.
- Return `NeedsInput` to open the quick-reply dialog; the text comes back through a second `onAction` call
  with `input` set.
- Media zones arrive as action ids `media:play`, `media:prev`, `media:next`, `seek:<0..1>`.
  `MediaSessions` assigns a stable activity id to each live session token, including multiple sessions from
  one package. Pass that id through on every targeted action. An expired id cannot control a different session.

`openIntent(activityId)` is what a plain tap opens (gesture `OPEN_APP`). If it returns null the runtime falls back
to launching `packageName`, then to expanding.

## Adding a provider
1. Create `integrations/src/main/kotlin/dev/island/integrations/FooProvider.kt` (or in a feature module that
   depends on `:integrations`): `@Singleton class FooProvider @Inject constructor(@ApplicationContext ...,
   settingsRepo: SettingsRepository, images: ImageStore) : ActivityProvider` with a unique `id`.
2. Inject it into `IslandRuntime` and add it to the `providers` list (`app/src/main/kotlin/dev/island/IslandRuntime.kt`).
   That is the only registration; there is no service loader.
3. If it needs a user switch, add a field with a default to `IslandSettings` (`core/model/.../Settings.kt`), a row
   in a settings screen, and, if the switch should hide a whole `ActivityType`, a line in
   `IslandSettings.toEngineSettings()` (`app/.../EngineMapping.kt`) plus a case in `EngineMappingTest`.
4. If it uses a new `ActivityType`, decide how it renders: `IslandRenderer.compactSide()` (compact width),
   `expandedExtra()` and `drawExpanded()`. Without changes it uses the default compact width and `drawGeneric`.
   A new `Glyph` must also be drawn in `Glyphs.draw()` (the `when` is exhaustive, so the build fails otherwise).
5. Add a sample to `IslandGalleryTest` if it has a new layout, update [FEATURE_MATRIX.md](FEATURE_MATRIX.md) and
   [PERMISSIONS.md](PERMISSIONS.md).

## Not implemented
- No unit tests for any provider (`integrations` has test dependencies but no tests).
- No external or third-party provider API.
