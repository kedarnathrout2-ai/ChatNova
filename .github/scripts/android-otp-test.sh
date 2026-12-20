#!/usr/bin/env bash
# Phone sign-in check for ChatNova on the CI emulator. Runs once, after the emulator has booted.
#   1. Installs the debug APK, opens the app and taps Get started.
#   2. Types the test phone number (from the TEST_PHONE secret, never printed) into the number box.
#   3. Taps "Send code" ONCE. There are no retries and no loops around that tap.
#   4. Waits up to 25 seconds, then screenshots what the app shows and saves the sign-in related log lines.
# It never types a code, never reads an SMS and never tries to get past a reCAPTCHA or any other check.
# Output goes to otp-out/ (uploaded as an artifact for 1 day). Screen dumps stay in otp-work/ and are not uploaded,
# because they hold the number.
set -uo pipefail

PKG="com.chatnova.app"
ACTIVITY="com.chatnova.app/.MainActivity"
HERE="$(cd "$(dirname "$0")" && pwd)"
ROOT="${GITHUB_WORKSPACE:-$(cd "$HERE/../.." && pwd)}"
OUT="$ROOT/otp-out"
WORK="$ROOT/otp-work"
UI="$WORK/ui-latest.xml"
RESULT="$OUT/result.txt"
FAILED=0
SEND_TAPPED=0

mkdir -p "$OUT" "$WORK"
: > "$RESULT"

SDK="${ANDROID_HOME:-${ANDROID_SDK_ROOT:-/usr/local/lib/android/sdk}}"
ADB="$(command -v adb 2>/dev/null || echo "$SDK/platform-tools/adb")"

note() { echo "$*" | tee -a "$RESULT"; }
fail() { FAILED=1; note "FAIL: $*"; }
adb_() { "$ADB" "$@"; }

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

wait_for_text() {
  local end=$(( $(date +%s) + $2 ))
  while [ "$(date +%s)" -lt "$end" ]; do
    if crashed; then return 2; fi
    if find_ui text "$1" >/dev/null 2>&1; then return 0; fi
    sleep 2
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

# Screens that can show the typed number are saved with the number hidden. The raw picture stays in otp-work/
# (not uploaded). If the number cannot be hidden, no picture is kept.
shot_masked() {
  local raw="$WORK/raw-$1"
  adb_ exec-out screencap -p > "$raw" 2>/dev/null
  if [ ! -s "$raw" ]; then fail "Could not take the screenshot $1."; return; fi
  if dump_ui && python3 "$HERE/mask_screen.py" "$UI" "$raw" "$OUT/$1" >> "$RESULT" 2>&1 && [ -s "$OUT/$1" ]; then
    note "Screenshot saved: $1 (typed number hidden)"
  else
    rm -f "$OUT/$1"
    fail "Could not hide the number in $1, so that picture was not kept."
  fi
}

# Last check before upload: no kept file may contain the test number in any digit form.
scrub_outputs() {
  python3 - "$OUT" <<'PY'
import os, re, sys
number = os.environ.get("TEST_PHONE", "")
root = sys.argv[1]
if not number:
    sys.exit(0)
for dirpath, _, files in os.walk(root):
    for name in files:
        path = os.path.join(dirpath, name)
        if name.endswith(".png"):
            continue
        try:
            with open(path, "r", encoding="utf-8", errors="ignore") as fh:
                digits = re.sub(r"\D", "", fh.read())
        except OSError:
            continue
        if number in digits:
            os.remove(path)
            print(f"Removed {name}: it held the test number.")
PY
}

# Lists the texts on screen with phone-like numbers hidden.
screen_texts() {
  dump_ui || { note "Screen text could not be read."; return; }
  note "Text on screen ($1):"
  python3 "$HERE/ui_texts.py" "$UI" | sed 's/^/  /' | tee -a "$RESULT"
}

save_logs() {
  adb_ logcat -d -v time > "$WORK/logcat-full.txt" 2>/dev/null
  # Sign-in related lines only, with numbers, long tokens and API keys hidden.
  grep -i -E 'FirebaseAuth|PhoneAuth|recaptcha|integrity|GoogleApiManager|SafetyNet|firebase|chatnova|ERROR_|billing|quota|too many|not authorized|unauthorized|invalid app|missing client|operation not allowed' \
    "$WORK/logcat-full.txt" 2>/dev/null \
    | sed -E 's/\+?[0-9]{8,}/[number]/g; s/[0-9]{3,5}( [0-9]{3,5})+/[number]/g; s/AIza[0-9A-Za-z_-]{20,}/[key]/g; s/[A-Za-z0-9_-]{40,}/[long-text]/g' \
    > "$OUT/auth-log-lines.txt" || true
  note "Sign-in related log lines saved: $(wc -l < "$OUT/auth-log-lines.txt" | tr -d ' ')"
  note "Error codes found in the log:"
  grep -o -E 'ERROR_[A-Z_]+|INVALID_APP_CREDENTIAL|MISSING_CLIENT_IDENTIFIER|OPERATION_NOT_ALLOWED|BILLING_NOT_ENABLED|QUOTA_EXCEEDED|TOO_MANY_REQUESTS|APP_NOT_AUTHORIZED' \
    "$OUT/auth-log-lines.txt" 2>/dev/null | sort | uniq -c | tee -a "$RESULT" || true
  adb_ shell dumpsys activity activities 2>/dev/null | grep -i "topResumedActivity\|mResumedActivity" > "$OUT/foreground.txt" 2>/dev/null || true
}

main() {
  note "ChatNova phone sign-in test (one code request)"

  if [ -z "${TEST_PHONE:-}" ] || ! [[ "${TEST_PHONE}" =~ ^[0-9]{10}$ ]]; then
    fail "The test number is not set up. Nothing was sent."
    return
  fi

  adb_ wait-for-device
  local n=0
  until [ "$(adb_ shell getprop sys.boot_completed 2>/dev/null | tr -d '\r')" = "1" ]; do
    n=$((n + 1))
    if [ "$n" -gt 180 ]; then fail "The emulator did not finish starting. Nothing was sent."; return; fi
    sleep 2
  done
  adb_ shell input keyevent 82 >/dev/null 2>&1 || true

  local apk
  apk="$(ls "$ROOT"/app/build/outputs/apk/debug/*.apk 2>/dev/null | head -n 1)"
  if [ -z "$apk" ]; then fail "The debug APK was not found. Nothing was sent."; return; fi

  adb_ logcat -c
  adb_ install -r "$apk" > "$WORK/install.txt" 2>&1
  if ! grep -q "Success" "$WORK/install.txt"; then fail "The debug app could not be installed. Nothing was sent."; return; fi
  note "Debug app installed."

  adb_ shell am start -W -n "$ACTIVITY" > "$WORK/launch.txt" 2>&1
  if ! grep -q "Status: ok" "$WORK/launch.txt"; then fail "The app did not start. Nothing was sent."; return; fi
  sleep 10
  if crashed; then fail "The app crashed at launch. Nothing was sent."; return; fi

  wait_for_text "Get started" 120
  case $? in
    0) ;;
    2) fail "The app crashed on the welcome screen. Nothing was sent."; return ;;
    *) fail "The welcome screen did not appear within 2 minutes. Nothing was sent."; return ;;
  esac
  sleep 2
  shot "01-welcome.png"

  if ! tap_text "Get started"; then fail "The Get started button could not be tapped. Nothing was sent."; return; fi
  wait_for_text "Enter your mobile number" 40
  case $? in
    0) ;;
    2) fail "The app crashed when opening the phone number screen. Nothing was sent."; return ;;
    *) fail "The phone number screen did not appear within 40 seconds. Nothing was sent."; return ;;
  esac

  local coords x y
  coords="$(find_ui class android.widget.EditText)" || { fail "The mobile number box was not found. Nothing was sent."; return; }
  read -r x y _ <<<"$coords"
  adb_ shell input tap "$x" "$y"
  sleep 2
  # The number comes from the secret and is typed straight into the box. It is not printed.
  adb_ shell input text "${TEST_PHONE}"
  sleep 2
  adb_ shell input keyevent 111 >/dev/null 2>&1 || true
  sleep 2
  shot_masked "02-number-typed.png"
  screen_texts "before Send code"

  if crashed; then fail "The app crashed while the number was typed. Nothing was sent."; return; fi

  # The one and only tap on Send code. Nothing below this line taps it again.
  if ! coords="$(find_ui text "Send code")"; then fail "The Send code button was not found. Nothing was sent."; return; fi
  read -r x y _ <<<"$coords"
  SEND_TAPPED=1
  adb_ shell input tap "$x" "$y"
  note "Send code was tapped once. No retry is made."

  local end=$(( $(date +%s) + 25 )) found=0
  while [ "$(date +%s)" -lt "$end" ]; do
    if crashed; then break; fi
    if find_ui text "Enter the code" >/dev/null 2>&1; then found=1; break; fi
    sleep 2
  done
  sleep 3
  if [ "$found" = "1" ]; then
    note "Result: the code screen (Enter the code) appeared."
  else
    note "Result: the code screen did not appear within 25 seconds."
  fi
  if crashed; then fail "The app crashed after Send code was tapped."; fi
  shot_masked "03-after-send-code.png"
  screen_texts "after Send code"
  if [ -z "$(adb_ shell pidof "$PKG" 2>/dev/null | tr -d '\r')" ]; then note "The app is not running any more."; fi
}

main
save_logs
scrub_outputs
note "Send code tapped: ${SEND_TAPPED}"
if [ -n "${GITHUB_STEP_SUMMARY:-}" ]; then
  { echo "### Phone sign-in test"; echo '```'; cat "$RESULT"; echo '```'; } >> "$GITHUB_STEP_SUMMARY"
fi
# Exit 1 only when the test could not run before Send code was tapped. Otherwise the result is in otp-out/.
if [ "$FAILED" = "1" ] && [ "$SEND_TAPPED" = "0" ]; then exit 1; fi
exit 0
