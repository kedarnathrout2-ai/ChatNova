#!/usr/bin/env bash
# Emulator smoke test for ChatNova. Runs on the CI emulator after it has booted.
#   1. Installs the debug APK and opens the app.
#   2. Fails if the app crashes at launch (or at any point during the test).
#   3. Screenshots the welcome screen, then types 5 test digits into the number box and screenshots
#      (the Send code button should be off), then 5 more digits and screenshots (the button should be on).
# It never taps "Send code", never types a code and never sends an SMS.
# Output goes to smoke-out/ in the workspace: screenshots, UI dumps, logcat and result.txt.
set -uo pipefail

PKG="com.chatnova.app"
ACTIVITY="com.chatnova.app/.MainActivity"
HERE="$(cd "$(dirname "$0")" && pwd)"
ROOT="${GITHUB_WORKSPACE:-$(cd "$HERE/../.." && pwd)}"
OUT="$ROOT/smoke-out"
UI="$OUT/ui-latest.xml"
RESULT="$OUT/result.txt"
FAILED=0

mkdir -p "$OUT"
: > "$RESULT"

SDK="${ANDROID_HOME:-${ANDROID_SDK_ROOT:-/usr/local/lib/android/sdk}}"
ADB="$(command -v adb 2>/dev/null || echo "$SDK/platform-tools/adb")"

note() { echo "$*" | tee -a "$RESULT"; }
fail() { FAILED=1; note "FAIL: $*"; }

adb_() { "$ADB" "$@"; }

# True when Android logged a crash for the ChatNova process in the current log buffer.
crashed() { adb_ logcat -d 2>/dev/null | grep -q "Process: ${PKG}[, ]"; }

dump_ui() {
  adb_ shell uiautomator dump /sdcard/chatnova-ui.xml >/dev/null 2>&1 || return 1
  adb_ pull /sdcard/chatnova-ui.xml "$UI" >/dev/null 2>&1 || return 1
  return 0
}

# find_ui MODE VALUE prints "x y enabled clickable" for the first matching control.
find_ui() {
  dump_ui || return 1
  python3 "$HERE/ui_find.py" "$UI" "$1" "$2"
}

# wait_for_text TEXT SECONDS: 0 when found, 1 on timeout, 2 when the app crashed.
wait_for_text() {
  local end=$(( $(date +%s) + $2 ))
  while [ "$(date +%s)" -lt "$end" ]; do
    if crashed; then return 2; fi
    if find_ui text "$1" >/dev/null 2>&1; then return 0; fi
    sleep 3
  done
  return 1
}

tap_text() {
  local coords x y
  coords="$(find_ui text "$1")" || return 1
  read -r x y _ <<<"$coords"
  adb_ shell input tap "$x" "$y"
}

shot() {
  adb_ exec-out screencap -p > "$OUT/$1"
  if [ -s "$OUT/$1" ]; then note "Screenshot saved: $1"; else fail "Could not take the screenshot $1."; fi
}

# Scrolls the white form up so the Send code button is above the keyboard when the keyboard is open.
scroll_form_up() {
  local size w h
  size="$(adb_ shell wm size 2>/dev/null | tr -d '\r' | grep -m1 -o '[0-9][0-9]*x[0-9][0-9]*')"
  w="${size%x*}"; h="${size#*x}"
  if [ -z "$w" ] || [ -z "$h" ]; then w=1080; h=2400; fi
  for _ in 1 2; do
    adb_ shell input swipe "$((w / 2))" "$((h * 55 / 100))" "$((w / 2))" "$((h * 20 / 100))" 300
    sleep 1
  done
}

# Records whether the Send code button is enabled (the accessibility state of the control on screen).
report_send_button() {
  local coords
  if coords="$(find_ui text "Send code")"; then
    note "$1: Send code button enabled=$(echo "$coords" | awk '{print $3}') clickable=$(echo "$coords" | awk '{print $4}')"
  else
    note "$1: Send code button not found on screen"
  fi
}

save_logs() {
  adb_ logcat -d -v time > "$OUT/logcat-full.txt" 2>/dev/null
  grep -E "FATAL EXCEPTION|AndroidRuntime|Process: ${PKG}" "$OUT/logcat-full.txt" > "$OUT/crash-lines.txt" 2>/dev/null || true
  adb_ shell dumpsys activity activities 2>/dev/null | grep -i "mResumedActivity\|topResumedActivity" > "$OUT/foreground.txt" 2>/dev/null || true
}

main() {
  note "ChatNova emulator smoke test"

  adb_ wait-for-device
  local n=0
  until [ "$(adb_ shell getprop sys.boot_completed 2>/dev/null | tr -d '\r')" = "1" ]; do
    n=$((n + 1))
    if [ "$n" -gt 180 ]; then fail "The emulator did not finish starting."; return; fi
    sleep 2
  done
  adb_ shell input keyevent 82 >/dev/null 2>&1 || true

  local apk
  apk="$(ls "$ROOT"/app/build/outputs/apk/debug/*.apk 2>/dev/null | head -n 1)"
  if [ -z "$apk" ]; then fail "The debug APK was not found."; return; fi

  adb_ logcat -c
  adb_ install -r "$apk" > "$OUT/install.txt" 2>&1
  if ! grep -q "Success" "$OUT/install.txt"; then fail "The debug app could not be installed on the test phone."; return; fi
  note "Debug app installed."

  adb_ shell am start -W -n "$ACTIVITY" > "$OUT/launch.txt" 2>&1
  if ! grep -q "Status: ok" "$OUT/launch.txt"; then fail "The app did not start."; return; fi
  sleep 10
  if crashed; then fail "The app crashed at launch."; return; fi

  wait_for_text "Get started" 120
  case $? in
    0) ;;
    2) fail "The app crashed on the welcome screen."; return ;;
    *) fail "The welcome screen did not appear within 2 minutes."; return ;;
  esac
  sleep 2
  shot "01-welcome.png"
  note "Welcome screen shown, app did not crash at launch."

  if ! tap_text "Get started"; then fail "The Get started button could not be tapped."; return; fi
  wait_for_text "Enter your mobile number" 40
  case $? in
    0) ;;
    2) fail "The app crashed when opening the phone number screen."; return ;;
    *) fail "The phone number screen did not appear within 40 seconds."; return ;;
  esac

  local coords x y
  coords="$(find_ui class android.widget.EditText)" || { fail "The mobile number box was not found."; return; }
  read -r x y _ <<<"$coords"
  adb_ shell input tap "$x" "$y"
  sleep 2
  adb_ shell input text 98765
  sleep 2
  report_send_button "After 5 digits"
  shot "02-phone-5-digits.png"

  adb_ shell input text 43210
  sleep 2
  scroll_form_up
  sleep 1
  report_send_button "After 10 digits"
  shot "03-phone-10-digits.png"

  if crashed; then fail "The app crashed while the number was typed."; return; fi
  if [ -z "$(adb_ shell pidof "$PKG" 2>/dev/null | tr -d '\r')" ]; then fail "The app closed during the test."; return; fi
  note "The app stayed open through the whole test and did not crash."
}

main
save_logs
if [ -n "${GITHUB_STEP_SUMMARY:-}" ]; then
  { echo "### Emulator smoke test"; echo '```'; cat "$RESULT"; echo '```'; } >> "$GITHUB_STEP_SUMMARY"
fi
if [ -s "$OUT/crash-lines.txt" ] && grep -q "Process: ${PKG}" "$OUT/crash-lines.txt"; then
  FAILED=1
  note "FAIL: the log holds a crash for the ChatNova app."
fi
exit "$FAILED"
