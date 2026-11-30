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

export ANDROID_AVD_HOME="$HOME/.android/avd"
mkdir -p "$ANDROID_AVD_HOME"
yes | sdkmanager --licenses > /dev/null 2>&1 || true
sdkmanager --install emulator platform-tools "$image" | grep -v '^\[' || true
image_dir="$sdk/system-images/android-36/google_apis/x86_64"
[[ -d "$image_dir" ]] || { echo "::error::System image not installed: $image_dir"; exit 1; }
echo no | avdmanager create avd -n smoke -k "$image" --force
# A common phone size (360 x 800 dp at 320 dpi), so the screenshots look like a real phone.
cat >> "$ANDROID_AVD_HOME/smoke.avd/config.ini" <<'INI'
hw.lcd.width=720
hw.lcd.height=1600
hw.lcd.density=320
INI
emulator -list-avds

emulator -avd smoke -no-window -no-audio -no-boot-anim -no-snapshot -gpu swiftshader_indirect \
  -camera-back none -camera-front none -memory 4096 > "$out/emulator.log" 2>&1 &
emu_pid=$!

timeout 300 adb wait-for-device || { echo "::error::No emulator device after 5 minutes"; tail -40 "$out/emulator.log"; exit 1; }
booted=""
for _ in $(seq 1 120); do
  kill -0 "$emu_pid" 2>/dev/null || { echo "::error::The emulator exited"; tail -40 "$out/emulator.log"; exit 1; }
  if [[ "$(timeout 10 adb shell getprop sys.boot_completed 2>/dev/null | tr -d '\r')" == "1" ]]; then booted=1; break; fi
  sleep 5
done
[[ -n "$booted" ]] || { echo "::error::Emulator did not boot in 10 minutes"; tail -40 "$out/emulator.log"; exit 1; }
adb shell settings put global window_animation_scale 0
adb shell settings put global transition_animation_scale 0
adb shell settings put global animator_duration_scale 0
adb shell input keyevent 82 || true

adb install -r "$app_apk"
adb logcat -c

shot() { adb exec-out screencap -p > "$out/$1.png" || true; }

# 1) Cold start against the live site.
timeout 120 adb shell am start -W -n "$pkg/com.watchwhatwhere.app.MainActivity" | tee "$out/start.txt"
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
  timeout 1200 adb shell am instrument -w -r -e clearPackageData false \
    "$pkg.test/androidx.test.runner.AndroidJUnitRunner" | tee "$out/instrument.txt"
  set -e
  # The offline test turns the network off; make sure it is back on whatever happened.
  adb shell cmd connectivity airplane-mode disable > /dev/null 2>&1 || true
  adb shell svc wifi enable > /dev/null 2>&1 || true
  adb shell svc data enable > /dev/null 2>&1 || true
  if grep -qE "FAILURES!!!|Process crashed|INSTRUMENTATION_FAILED|shortMsg=" "$out/instrument.txt"; then
    echo "::error::Instrumented smoke tests failed (see instrument.txt)"
    fail=1
  elif ! grep -q "^OK (" "$out/instrument.txt"; then
    echo "::warning::No instrumented test results"
  fi
  # Screenshots the tests saved (SmokeDevice.screenshot): <app external files>/screenshots.
  shots="/sdcard/Android/data/$pkg/files/screenshots"
  adb pull "$shots" "$out/" || true
  if ! ls "$out/screenshots/"*.png > /dev/null 2>&1; then
    # Fallback: read the folder as the (debuggable) app itself.
    mkdir -p "$out/screenshots"
    adb exec-out run-as "$pkg" sh -c "cd $shots && tar cf - *.png" | tar xf - -C "$out/screenshots/" || true
  fi
  echo "Screenshots: $(ls "$out/screenshots" 2>/dev/null | tr '\n' ' ')"
fi

adb logcat -d > "$out/logcat.txt" || true
if grep -q "FATAL EXCEPTION" "$out/logcat.txt"; then
  echo "::error::The app crashed (FATAL EXCEPTION in logcat.txt)"
  grep -A 30 "FATAL EXCEPTION" "$out/logcat.txt" | head -60
  fail=1
fi

adb emu kill > /dev/null 2>&1 || true
exit "$fail"
