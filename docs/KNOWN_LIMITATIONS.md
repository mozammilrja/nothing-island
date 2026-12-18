# Known limitations

- **Accessibility service required.** Android offers no public way for a normal overlay to sit above the status bar
  and take touches. Google Play restricts accessibility-service use to qualifying purposes; distribution outside
  Play (or a Play policy declaration) may be needed.
- **Restricted settings on sideloaded installs** (Android 13+): users must allow them in App info first.
- **Force-stop unbinds the service** until it is toggled off and on.
- **Content depends on other apps.** Navigation, Live Updates, downloads and other clock apps' timers appear only if
  those apps post suitable notifications. Media needs a media session.
- **Charging**: watts only when the device reports current and voltage; no time-to-full estimate.
- **Bluetooth battery** only for headsets that report it.
- **Screen recording** detection only covers recording of this app (Android 15+ API).
- **Microphone in use** shows that recording happens, not which app.
- **Secure screens** are detected by package and window title; unusual OEM security UIs may not be recognised.
- **Alarms after update**: Android clears alarms when an app is updated; a timer running during an update keeps its
  state but won't ring until the app re-arms it (on boot or the next timer action).
- **The camera cutout** is read from `DisplayCutout`; devices that misreport it need manual calibration.

- Navigation only reaches the island through the navigation app's notification. If that app's notifications are
  blocked (Google Maps was blocked on the test phone), nothing can be shown; the Navigation screen detects this and
  links to the app's notification settings. Screen content of other apps is never read.

- Android does not let other apps hide the status bar's clock and icons. Instead, expanded island cards start at
  the top edge and span the screen (minus the margin setting), so they cover the status bar while open.
