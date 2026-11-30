#!/usr/bin/env bash
# Boots an Android emulator on the GitHub runner (KVM), installs the debug build, launches it
# against the live site, runs the instrumented smoke tests, and saves screenshots + logcat.
# Usage: emulator-smoke.sh <dir with the downloaded test-apks artifact>
set -euo pipefail

apks_dir="$1"
out="emulator-out"
mkdir -p "$out"
sdk="$ANDROID_HOME"
export PATH="$sdk/platform-tools:$sdk/emulator:$sdk/cmdline-tools/latest/bin:$PATH"
pkg="com.watchwhatwhere.app.debug"
image="system-images;android-36;google_apis;x86_64"

app_apk=$(find "$apks_dir" -name 'app-debug.apk' | head -1)
test_apk=$(find "$apks_dir" -name 'app-debug-androidTest.apk' | head -1)
[[ -f "$app_apk" ]] || { echo "::error::app-debug.apk not found in $apks_dir"; exit 1; }

# Hardware acceleration for the emulator.
echo 'KERNEL=="kvm", GROUP="kvm", MODE="0666", OPTIONS+="static_node=kvm"' | sudo tee /etc/udev/rules.d/99-kvm4all.rules > /dev/null
sudo udevadm control --reload-rules
sudo udevadm trigger --name-match=kvm

yes | sdkmanager --licenses > /dev/null || true
sdkmanager --install emulator platform-tools "$image" > /dev/null
echo no | avdmanager create avd -n smoke -k "$image" -d pixel_7 --force > /dev/null

emulator -avd smoke -no-window -no-audio -no-boot-anim -no-snapshot -gpu swiftshader_indirect \
  -camera-back none -camera-front none -memory 4096 > "$out/emulator.log" 2>&1 &

adb wait-for-device
booted=""
for _ in $(seq 1 120); do
  if [[ "$(adb shell getprop sys.boot_completed 2>/dev/null | tr -d '\r')" == "1" ]]; then booted=1; break; fi
  sleep 5
done
[[ -n "$booted" ]] || { echo "::error::Emulator did not boot"; exit 1; }
adb shell settings put global window_animation_scale 0
adb shell settings put global transition_animation_scale 0
adb shell settings put global animator_duration_scale 0
adb shell input keyevent 82 || true

adb install -r "$app_apk"
adb logcat -c

shot() { adb exec-out screencap -p > "$out/$1.png" || true; }

# 1) Cold start against the live site.
adb shell am start -W -n "$pkg/com.watchwhatwhere.app.MainActivity" | tee "$out/start.txt"
sleep 20
shot 01-home

fail=0
if ! adb shell pidof "$pkg" > /dev/null; then
  echo "::error::The app is not running 20 s after launch"
  fail=1
fi

# 2) Instrumented smoke tests (browse, search, title, offline cache).
if [[ -f "$test_apk" ]]; then
  adb install -r -t "$test_apk"
  set +e
  adb shell am instrument -w -r -e clearPackageData false \
    "$pkg.test/androidx.test.runner.AndroidJUnitRunner" | tee "$out/instrument.txt"
  set -e
  if grep -qE "FAILURES!!!|Process crashed|INSTRUMENTATION_FAILED|shortMsg=" "$out/instrument.txt"; then
    echo "::error::Instrumented smoke tests failed (see instrument.txt)"
    fail=1
  elif ! grep -q "^OK (" "$out/instrument.txt"; then
    echo "::warning::No instrumented test results"
  fi
  adb pull "/sdcard/Android/data/$pkg/files/screenshots" "$out/" > /dev/null 2>&1 || true
fi

adb logcat -d > "$out/logcat.txt" || true
if grep -q "FATAL EXCEPTION" "$out/logcat.txt"; then
  echo "::error::The app crashed (FATAL EXCEPTION in logcat.txt)"
  grep -A 30 "FATAL EXCEPTION" "$out/logcat.txt" | head -60
  fail=1
fi

adb emu kill > /dev/null 2>&1 || true
exit "$fail"
