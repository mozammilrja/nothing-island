#!/usr/bin/env bash
# Runs IslandGalleryTest on the connected device/emulator, pulls the PNGs and builds gallery/index.html.
# Usage: scripts/gallery.sh [output-dir] [label]   (default output: build/gallery/<label>, label = device model)
set -euo pipefail
cd "$(dirname "$0")/.."
: "${JAVA_HOME:=/home/l041/Android/jdk}"; export JAVA_HOME
label="${2:-$(adb shell getprop ro.product.model | tr -d '\r' | tr ' ' '_')-api$(adb shell getprop ro.build.version.sdk | tr -d '\r')}"
out="${1:-build/gallery/$label}"
[ -n "${SKIP_BUILD:-}" ] || ./gradlew -q :core:overlay:assembleDebugAndroidTest
adb install -r -t core/overlay/build/outputs/apk/androidTest/debug/overlay-debug-androidTest.apk >/dev/null
set +e
adb shell am instrument -w -e class dev.island.overlay.IslandGalleryTest dev.island.overlay.test/androidx.test.runner.AndroidJUnitRunner | tee /tmp/gallery-instrument.txt
set -e
rm -rf "$out"; mkdir -p "$out"
adb exec-out run-as dev.island.overlay.test tar c -C files gallery | tar x -C "$out" --strip-components=1
# Other phone shapes (IslandGalleryTest.renderDeviceProfiles), one folder per profile.
adb exec-out run-as dev.island.overlay.test tar c -C files devices 2>/dev/null | tar x -C "$out" || true
python3 scripts/gallery_html.py "$out" "$label"
echo "Gallery: $out/index.html"
