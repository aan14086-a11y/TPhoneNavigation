#!/usr/bin/env bash
# Disposable GitHub-hosted AVD only. The test never selects a USB device.
set -euo pipefail
[[ "${GITHUB_ACTIONS:-}" == true && "${RUNNER_ENVIRONMENT:-}" == github-hosted ]]
export PATH="$ANDROID_HOME/cmdline-tools/latest/bin:$ANDROID_HOME/platform-tools:$ANDROID_HOME/emulator:$PATH"
export ANDROID_SERIAL=emulator-5554
export ANDROID_AVD_HOME="$RUNNER_TEMP/navigation-avd"
mkdir -p "$ANDROID_AVD_HOME" evidence
sudo chown "$(id -un)" /dev/kvm
image='system-images;android-35;google_apis;x86_64'
sdkmanager "$image" "emulator" > "$RUNNER_TEMP/sdk.log"
avdmanager create avd --name navigation --package "$image" --device pixel_6 --force <<< "no"
start_avd() {
    emulator -avd navigation -port 5554 -accel on -gpu swiftshader -no-window -no-snapshot \
        -no-boot-anim -no-audio -no-metrics -camera-back none -camera-front none \
        -cores 2 -memory 3072 > "$RUNNER_TEMP/emulator-$1.log" 2>&1 &
    emu=$!
    for n in {1..120}; do
        kill -0 "$emu" || exit 1
        if [[ "$(adb shell getprop sys.boot_completed 2>/dev/null | tr -d '\r')" == "1" ]]; then break; fi
        sleep 2
    done
    [[ "$(adb shell getprop ro.kernel.qemu | tr -d '\r')" == 1 ]]
    [[ "$(adb shell getprop ro.build.version.sdk | tr -d '\r')" == 35 ]]
    [[ "$(adb shell getprop sys.boot_completed | tr -d '\r')" == 1 ]]
}

cleanup() {
    tail -10 "$RUNNER_TEMP"/emulator-*.log || true
    if [[ -n "${emu:-}" ]]; then kill "$emu" || true; fi
}
trap cleanup EXIT
start_avd first
adb shell input keyevent 82
adb shell settings put global window_animation_scale 0
adb shell settings put global transition_animation_scale 0
adb shell settings put global animator_duration_scale 0
adb shell cmd overlay enable-exclusive --user 0 --category com.android.internal.systemui.navbar.threebutton
adb shell wm size 720x1600
adb shell wm density 320
adb install TPhoneNavigation.apk
sleep 4
python3 ci/check.py

# Power off this disposable guest and cold-start the same userdata disk.
# No snapshots, no app launch, no further grants or settings changes.
adb shell sync
adb -s emulator-5554 emu kill
wait "$emu" || true
unset emu
sleep 3
start_avd second
sleep 4
python3 ci/check.py --cold-boot
