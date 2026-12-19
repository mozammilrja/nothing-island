# Product requirements

## Goal
Give Android users a polished, privacy-respecting live activity surface around the punch-hole camera that feels
native on Nothing phones, using only public Android APIs.

## Users
- People who want glanceable music, timers, calls and alerts without pulling down the shade.
- Nothing phone owners who want an island that matches the Nothing design language.

## Core requirements
1. Island anchored to the camera cutout, calibratable by the user.
2. Twelve states: hidden, idle, compact, minimal, expanded, dual, multiple, notification, interactive, charging, error, suspended.
3. An orchestrator that ranks activities by a user-editable priority order, queues transient events, preempts,
   updates in place and shows a secondary activity as a bubble.
4. Integrations: media sessions, notifications (actions, quick reply, app filters, DND), calls, battery and charging,
   Bluetooth audio, native timers and stopwatch, other clock apps' timers, navigation, Android Live Updates,
   downloads, calendar meetings, countdowns, and system events (ringer, DND, flashlight, mic in use, screen recording, lock).
5. Configurable gestures (tap, double tap, long press, four swipes).
6. Spring animation engine with reduced-motion support and a frame cap.
7. Centre the island at the top in landscape. Allow alerts and landscape media controls over fullscreen apps
   when enabled. Hide on security screens and optionally under the shade.
8. Privacy: no network services, no analytics, no storage of notification content, optional redaction and app lock.
9. Full settings app with onboarding, troubleshooting and diagnostics.

## Non-goals
- Root, hidden APIs, bootloader changes, or modifying System UI.
- Inventing data Android does not expose (e.g. charging time estimates, other apps' private state).
- Copying Apple or Nothing proprietary assets.

## Success measures
- Idle CPU ≈ 0 %, idle service memory well under 150 MB PSS.
- No jank in island transitions on the target device.
- Every feature marked in [FEATURE_MATRIX.md](FEATURE_MATRIX.md) with an honest status.
