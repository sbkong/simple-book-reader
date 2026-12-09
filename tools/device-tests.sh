#!/usr/bin/env bash
# Runs the device tests on the real tablet when it is connected and unlocked, and otherwise on the
# virtual tablet, which is started once and then left running so the next run does not wait for it.
#
#   tools/device-tests.sh              every module
#   tools/device-tests.sh app data     only these (app, data, engine-pdf, engine-epub, engine-ink)
#   tools/device-tests.sh --virtual    the virtual tablet even when the real one is there
#   tools/device-tests.sh --stop       turn the virtual tablet off
#
# The app is installed over the one on the device and never uninstalled: uninstalling it would
# take the library with it. Only the test packages are removed afterwards.
set -u
cd "$(dirname "$0")/.."

SDK="${ANDROID_HOME:-$LOCALAPPDATA/Android/Sdk}"
ADB="$SDK/platform-tools/adb"
EMULATOR="$SDK/emulator/emulator"
AVD_HOME="$HOME/.android/avd/gradle-managed"
# The emulator is a Windows program here and wants a Windows path.
command -v cygpath >/dev/null && AVD_HOME_NATIVE="$(cygpath -w "$AVD_HOME")" || AVD_HOME_NATIVE="$AVD_HOME"
AVD="dev35_aosp_atd_x86_64_Pixel_Tablet"
export MSYS_NO_PATHCONV=1

virtual_serial() { "$ADB" devices | awk '$1 ~ /^emulator-/ && $2 == "device" { print $1; exit }'; }
real_serial() { "$ADB" devices | awk 'NR > 1 && $1 !~ /^emulator-/ && $2 == "device" { print $1; exit }'; }

# The real tablet can be used when waking it shows the app area, not the lock screen.
unlocked() {
    "$ADB" -s "$1" shell "input keyevent KEYCODE_WAKEUP; wm dismiss-keyguard" >/dev/null 2>&1
    sleep 1
    ! "$ADB" -s "$1" shell dumpsys window 2>/dev/null | grep -q "mDreamingLockscreen=true\|isKeyguardShowing=true"
}

start_virtual() {
    local serial
    serial="$(virtual_serial)"
    if [ -z "$serial" ]; then
        if [ ! -d "$AVD_HOME/$AVD.avd" ]; then
            echo "The virtual tablet has not been downloaded yet. Run once: ./gradlew :data:tabletDebugAndroidTest" >&2
            exit 1
        fi
        echo "Starting the virtual tablet (it stays on afterwards)..." >&2
        ANDROID_AVD_HOME="$AVD_HOME_NATIVE" nohup "$EMULATOR" -avd "$AVD" -no-window -no-audio -no-boot-anim \
            -no-snapshot-save >/dev/null 2>&1 &
        disown
        for _ in $(seq 1 90); do
            serial="$(virtual_serial)"
            [ -n "$serial" ] && [ "$("$ADB" -s "$serial" shell getprop sys.boot_completed 2>/dev/null | tr -d '\r')" = "1" ] && break
            sleep 2
        done
    fi
    [ -n "$serial" ] || { echo "The virtual tablet did not start." >&2; exit 1; }
    echo "$serial"
}

if [ "${1:-}" = "--stop" ]; then
    serial="$(virtual_serial)"
    [ -n "$serial" ] && "$ADB" -s "$serial" emu kill
    exit 0
fi

force_virtual=""
if [ "${1:-}" = "--virtual" ]; then force_virtual=1; shift; fi
modules=("$@")
[ ${#modules[@]} -eq 0 ] && modules=(data engine-pdf engine-epub engine-ink app)

serial=""
if [ -z "$force_virtual" ]; then
    serial="$(real_serial)"
    if [ -n "$serial" ] && ! unlocked "$serial"; then
        echo "The tablet is locked, so the virtual tablet is used." >&2
        serial=""
    fi
fi
[ -n "$serial" ] || serial="$(start_virtual)" || exit 1
echo "Device: $serial"

tasks=()
for module in "${modules[@]}"; do
    tasks+=(":$module:assembleDebugAndroidTest")
    [ "$module" = "app" ] && tasks+=(":app:assembleDebug")
done
./gradlew "${tasks[@]}" -q || exit 1

failed=0
for module in "${modules[@]}"; do
    package="com.irochi.simplebookreader.${module//-/.}.test"
    runner="androidx.test.runner.AndroidJUnitRunner"
    if [ "$module" = "app" ]; then
        package="com.irochi.simplebookreader.test"
        runner="com.irochi.simplebookreader.app.HiltTestRunner"
        "$ADB" -s "$serial" install -r -t app/build/outputs/apk/debug/app-debug.apk >/dev/null || exit 1
    fi
    "$ADB" -s "$serial" install -r -t "$module/build/outputs/apk/androidTest/debug/$module-debug-androidTest.apk" >/dev/null || exit 1
    echo "== $module"
    result="$("$ADB" -s "$serial" shell am instrument -w "$package/$runner")"
    echo "$result" | grep -v "^\s*at " | tail -6
    echo "$result" | grep -q "^OK (" || failed=1
    "$ADB" -s "$serial" uninstall "$package" >/dev/null
done
exit $failed
