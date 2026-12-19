# Island state machine

`Orchestrator.recompute()` evaluates these rules in order; the first match wins.

| # | Condition | Mode | Hide reason |
|---|---|---|---|
| 1 | Island disabled | HIDDEN | DISABLED |
| 2 | Screen off | HIDDEN | SCREEN_OFF |
| 3 | Notification shade open and "Hide when the shade is open" enabled | HIDDEN | SHADE_OPEN |
| 4 | Locked and "show on lock screen" off | HIDDEN | NONE |
| 5 | Security screen in front (PIN, biometric prompt, permission dialog, installer) | SUSPENDED | SECURE_SCREEN |
| 6 | Paused by the user | SUSPENDED | USER_PAUSED |
| 7 | Incoming call | INTERACTIVE | — |
| 8 | Transient activity and either the status bar is visible or "Show over fullscreen apps" is enabled | NOTIFICATION / CHARGING / INTERACTIVE (timer done) / COMPACT | — |
| 9 | Status bar hidden, unless landscape media is allowed and available | HIDDEN | FULLSCREEN |
| 10 | Stack view open with more than two visible activities | EXPANDED (list) | — |
| 11 | An activity is expanded | EXPANDED, or INTERACTIVE when it has buttons or media | — |
| 12 | Nothing to show | ERROR if a dependency is broken, IDLE if "show when idle", else HIDDEN | — |
| 13 | User minimized | MINIMAL | — |
| 14 | 1 / 2 / 3+ persistent activities | COMPACT / DUAL / MULTIPLE | — |

Landscape uses the usual activity list while the status bar is visible. In fullscreen landscape only incoming
calls and, when **Show over fullscreen apps** is enabled, media sessions can appear as persistent activities.

## Transients
- Priority queue ordered by the user's priority order; a higher-priority post preempts the current one, which is re-queued.
- Posting an id that is already showing or queued updates it in place.
- Queue is bounded (24); the lowest-priority item is dropped and counted.
- Each transient has a timeout (notifications use the user's "show for" setting).

## Expansion
- Expanding sets a collapse timer (user setting, default 8 s); any touch postpones it.
- Next / Previous rotate which persistent activity is primary.
- When the expanded activity disappears the island returns to compact.

## Redaction
Content is redacted when locked with "hide content when locked" on, or always in privacy mode; the renderer then
shows only app names for activities marked sensitive.
