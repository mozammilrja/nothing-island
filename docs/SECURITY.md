# Security and privacy

- **No network services.** No analytics, crash reporting or servers. `INTERNET` is used only to fetch album art URLs given by media apps.
- **Notification content** is processed in memory to draw the island. It is never written to disk or logs.
  Diagnostics store only event kinds and short technical details (e.g. a provider name).
- **Stored data**: settings, timers, stopwatch, countdowns, per-app rules (package names only), diagnostics.
  Backups and device transfer are disabled (`allowBackup=false`, data extraction rules exclude everything).
- **Accessibility service**: window events only. It reads window types and bounds, the foreground package name, and the
  bounds (never the text) of the status bar's views so the island doesn't cover the clock or icons. The only action it
  performs is opening the notification shade when the user swipes down on the resting island.
- **Security screens**: the island hides over permission dialogs, package installers, credential manager and
  biometric/bouncer windows so it can't be used to obscure or imitate them.
- **App lock** uses the system `BiometricPrompt` (biometric or device credential); the app never draws its own
  authentication UI.
- **PendingIntents** are created `FLAG_IMMUTABLE`; activity launches from the island happen only on a user tap.
- **Exported components**: launcher activity and the boot receiver only; services are protected by system bind permissions.
- **Release builds** are minified with R8.
