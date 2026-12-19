# Release checklist

- [x] `./gradlew test` passes
- [x] Device tests pass (`am instrument` for app, data and uitest)
- [x] Release build minified with R8; settings serialization survives (keep rules in `app/proguard-rules.pro`)
- [x] Release APK and AAB built (unsigned)
- [ ] Sign with the release key (`apksigner sign --ks <keystore> app-release-unsigned.apk`); never commit the keystore
- [ ] Bump `versionCode` / `versionName` in `app/build.gradle.kts`
- [ ] Smoke test onboarding, grants, idle island, notification, timer ring, two players, shade and fullscreen settings in both orientations
- [ ] Check light and dark themes on every screen
- [ ] Update FEATURE_MATRIX.md and PROGRESS.md
- [ ] Store listing: accessibility-service disclosure, privacy policy (no data collected), "not affiliated with Nothing" note
