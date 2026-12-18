# Architecture

```
            ┌──────────────── app ────────────────┐
            │ IslandAccessibilityService           │  hosts the overlay window, environment detection, haptics,
            │   └─ IslandRenderer (core:overlay)   │  launches PendingIntents
            │ IslandNotificationListener           │  forwards notifications
            │ IslandRuntime (singleton)            │  owns Orchestrator + providers, maps gestures
            │ MainActivity + Compose screens       │
            └──────────────┬──────────────────────┘
                           │ ActivitySink (setPersistent / post / remove)
     ┌─────────────────────┼───────────────────────────────┐
 integrations           feature:timer                 core:engine
 Media, Notification,   TimerRepository (Room,        Orchestrator → StateFlow<IslandUiState>
 Telecom, Battery, BT,  exact alarms), TimerProvider
 SystemEvents, Calendar
     └──────── core:data (DataStore settings, Room) ── core:model ──┘
```

## Data flow
1. **Providers** turn Android signals into `IslandActivity` objects. Long-lived ones (music, calls, timers, live
   updates) are published as *persistent* lists per source; one-off events (a notification, charging, ringer) are
   *posted* as transients with a timeout.
2. **Orchestrator** (pure Kotlin, single-threaded on the main thread) merges persistent activities and the transient
   queue with the `Environment` (screen, lock, landscape, status bar, shade, secure screen, error) and the
   `EngineSettings`, and emits an `IslandUiState`. See [STATE_MACHINE.md](STATE_MACHINE.md).
3. **IslandRenderer** draws the state, springs between shapes and reports the window rectangle it needs; the service
   resizes the overlay window to that rectangle and makes it untouchable when idle so it never blocks the status bar.
4. **Gestures** go back through `IslandRuntime.onGesture`, which follows the user's gesture settings and routes
   button zones (`action:<id>`, `media:*`, `seek:<f>`, `stack:<id>`) to the provider that owns the activity
   (ids are prefixed with the provider id).

## Why an accessibility overlay
`TYPE_APPLICATION_OVERLAY` windows sit below the status bar: a proof of concept on the target device showed taps
on the camera area opening the notification shade. `TYPE_ACCESSIBILITY_OVERLAY` is the only public window type
drawn above the status bar that can take touches. The service declares only window-change events and reads the
window list (types and bounds) and the foreground package; it never reads or stores screen text.

## Threading
Main thread: orchestrator, renderer, providers' callbacks (others are posted to it). IO: Room, DataStore, image loading.
The renderer only schedules frames while something animates; static states cost no CPU.

## Persistence
- DataStore: one JSON document of `IslandSettings` (unknown keys ignored, defaults for new fields).
- Room (`island.db`, schema exported to `core/data/schemas`): app rules, timers, stopwatch and laps, countdowns,
  content-free diagnostic events (max 500, pruned after 7 days by a WorkManager job).

## Dependency injection
Hilt. Providers, repositories and the runtime are singletons; screens use `AppViewModel` and `TimerViewModel`.
