# Activity engine

The orchestrator that decides what the island shows: `core/engine/src/main/kotlin/dev/island/engine/Orchestrator.kt`.
Pure Kotlin (no Android), unit-tested on the JVM. The rule table it evaluates is in
[STATE_MACHINE.md](STATE_MACHINE.md); this page covers the data model, priorities, queueing and duplicate handling.

## Inputs and output
| API | Called by | Purpose |
|---|---|---|
| `setPersistent(source, activities)` | Providers through `ActivitySink` | Replace every long-lived activity of one source |
| `post(activity)` | Providers | Show a one-off (transient) activity |
| `remove(id)` | Providers | Drop a queued or showing transient |
| `setEnvironment(Environment)` | `IslandAccessibilityService` via `IslandRuntime` | Screen, lock, landscape, status bar, shade, secure screen, error |
| `setSettings(EngineSettings)` | `IslandRuntime` (from `IslandSettings.toEngineSettings()` in `app/.../EngineMapping.kt`) | Enabled, idle pill, priority order, disabled types, redaction, lock screen, fullscreen visibility, expand timeout |
| `intent(UserIntent)` | `IslandRuntime.onGesture` | `Expand(id)`, `Collapse`, `Minimize`, `Next`, `Previous`, `ShowStack`, `DismissTransient`, `Touch`, `Pause` |
| `state: StateFlow<IslandUiState>` | Runtime → renderer and app UI | Mode, primary, secondary, stack, expanded, showingStack, queued, locked, redact, hideReason, landscape |

Every input ends in `recompute()`, which rebuilds the whole `IslandUiState` from scratch.

## Activities
`IslandActivity` (`core/model/.../Activity.kt`) is immutable. Providers publish a new copy on every change. Key
fields for the engine: `id` (provider-prefixed, unique), `type: ActivityType`, `priority: PriorityClass`,
`persistent`, `timeoutMs` (default 4.5 s), `sensitive`, `actions`, `media`.

- **Persistent** activities (music, calls, timers, stopwatch, navigation, Live Updates, calendar, countdowns,
  system states like flashlight) are stored per source in insertion order. Only items with `persistent = true`
  are kept; an empty list removes the source.
- **Transient** activities (notification previews, charging, ringer, Bluetooth connect, timer done, unlock) go
  through the queue.

## Priorities
`PriorityClass` default order, most important first: `INCOMING_CALL`, `CRITICAL_ALERT`, `ONGOING_CALL`,
`NAVIGATION`, `TIMER_COMPLETION`, `RECORDING`, `CHARGING`, `MUSIC`, `NOTIFICATION`, `BACKGROUND`.

The user can reorder them (Priority screen). `PriorityOrder` is stored as a comma-separated string;
`PriorityOrder.parse` drops unknown names and appends missing classes in default order, so bad input never
crashes. `rank()` is the index in the order.

- Persistent list order: by rank, then by arrival (stable).
- Primary = first, secondary = second; 2 activities give DUAL, 3+ give MULTIPLE. `Next` / `Previous` set a
  focus id that moves an activity to the front without changing ranks.
- An `INCOMING_CALL` anywhere in the persistent list wins over everything, including transients, as an expanded
  INTERACTIVE island.

## Transient queue
- At most one transient shows at a time (`current`). The rest wait in `queue`, sorted by rank (stable, so arrival
  order holds within a class).
- A post with a better rank than `current` preempts it: the new one shows and the interrupted one goes back into
  the queue.
- Each shown transient arms a timeout of its own `timeoutMs`; then the next one shows. Notifications use the
  user's "show for" seconds; timer-done uses 60 s.
- `DismissTransient` (swipe up by default) skips to the next.
- The queue holds 24 items (`maxQueue`); beyond that the lowest-ranked item is dropped and `droppedCount`
  increments. `postedCount` counts posts. Both are internal counters; no content is kept.
- In fullscreen apps, **Show over fullscreen apps** (`alertsOverFullscreen`) allows transients in either
  orientation and media controls in landscape. Rotation alone leaves the usual activity list available.

## Duplicate handling
| Layer | Rule |
|---|---|
| `Orchestrator.post` | Same id as `current`: replaced in place, timeout re-armed, no re-queue. Unchanged copy: ignored |
| `Orchestrator.post` | Same id already queued: old entry removed, new one queued |
| `Orchestrator.setPersistent` | Identical list for a source: no recompute |
| `Orchestrator.setEnvironment` / `setSettings` | Equal value: no recompute |
| `NotificationProvider` | Per notification key, a hash of title + text; a re-post with the same content (silent update) is not shown again. LRU of 64 keys |
| `NotificationProvider` | Ongoing notifications and group summaries are never previewed; own-app notifications are skipped except the test channel |
| `NotificationProvider` | Media-session notifications are left to `MediaProvider` |
| `TimerProvider` | Posts a timer-done transient once per ringing timer (`ringingShown`) and removes it when the timer leaves RINGING |

## Disabled types
`EngineSettings.disabledTypes` (from the notifications, music, calls, missed calls, navigation and Bluetooth
switches) filters persistent lists, rejects new posts, purges the queue and skips a showing transient. Other
switches (live sources, system activities, battery animations) are applied inside the providers.

## Expansion, stack and minimize
- `Expand(id)` works only for a visible persistent activity; it sets a collapse timer (`expandedTimeoutMs`,
  default 8 s). `Touch` re-arms it. Expanded activities with actions or media become INTERACTIVE.
- `ShowStack` needs 3+ persistent activities; shows the list as EXPANDED with `showingStack`.
- `Minimize` remembers the current ids and shows MINIMAL until an activity with a new id appears.
- Screen off clears expansion and the stack view.

## Threading and time
Not thread-safe by design: the app calls it on the main thread (`IslandRuntime.onMain`), tests on a test
dispatcher. Timeouts are coroutines on the injected scope, so tests control time with `runTest`. The `clock`
constructor argument is currently unused by the class.

## Tests
`core/engine/src/test/kotlin/dev/island/engine/OrchestratorTest.kt` covers idle and hidden idle, compact, dual
ordering, multiple and stack, custom priority, transient timeout, queue order, preemption, in-place update, queue
bound, remove, incoming call, expand and auto-collapse, next, minimize, hide reasons, fullscreen alerts and landscape media,
lock-screen redaction, error state, disabled types, screen off, priority parsing. Settings mapping is covered by
`app/src/test/kotlin/dev/island/EngineMappingTest.kt`.
