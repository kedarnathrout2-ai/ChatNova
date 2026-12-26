#!/usr/bin/env bash
# Emulator smoke test for ChatNova. Runs on the CI emulator after it has booted.
#   1. Installs the debug APK and opens the app.
#   2. Fails if the app crashes at launch (or at any point during the test).
#   3. Screenshots the sign-in chooser (Continue with Google / Continue with email), then opens the
#      "Use phone number" page and screenshots it. Nothing is typed and no phone number or code is used.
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

# True when Android logged a crash or an "isn't responding" error for the ChatNova process.
crashed() { adb_ logcat -d 2>/dev/null | grep -q -E "Process: ${PKG}[, ]|ANR in ${PKG}"; }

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

# Taps "Wait" on a system "... isn't responding" dialog. On a slow emulator the home screen launcher
# can freeze and its dialog covers the app; this is not a ChatNova problem, so the test waits it out.
# A dialog for ChatNova itself is not dismissed: the caller treats it as a failure.
# Returns 0 when a launcher dialog was dismissed, 1 when there was nothing to dismiss.
dismiss_other_dialog() {
  grep -q "isn't responding" "$UI" 2>/dev/null || return 1
  if grep -q "ChatNova" "$UI" 2>/dev/null; then return 1; fi
  local coords x y
  coords="$(python3 "$HERE/ui_find.py" "$UI" text "Wait")" || return 1
  read -r x y _ <<<"$coords"
  adb_ shell input tap "$x" "$y"
  return 0
}

# wait_for_text TEXT SECONDS: 0 when found, 1 on timeout, 2 when the app crashed or stopped responding.
wait_for_text() {
  local end=$(( $(date +%s) + $2 ))
  while [ "$(date +%s)" -lt "$end" ]; do
    if crashed; then return 2; fi
    if dump_ui; then
      if grep -q "ChatNova" "$UI" && grep -q "isn't responding" "$UI"; then return 2; fi
      if dismiss_other_dialog; then
        note "Dismissed a system 'isn't responding' dialog that covered the screen."
        sleep 2
        continue
      fi
      if python3 "$HERE/ui_find.py" "$UI" text "$1" >/dev/null 2>&1; then return 0; fi
    fi
    sleep 3
  done
  return 1
}

# tap_text TEXT: taps the control with exactly this text. A launcher "isn't responding" dialog can come
# back between the wait and the tap, so this retries and dismisses it again each time.
tap_text() {
  local coords x y i
  for i in 1 2 3 4 5 6 7 8; do
    if dump_ui; then
      if dismiss_other_dialog; then
        note "Dismissed a system 'isn't responding' dialog before tapping $1."
        sleep 2
        continue
      fi
      if coords="$(python3 "$HERE/ui_find.py" "$UI" text "$1")"; then
        read -r x y _ <<<"$coords"
        adb_ shell input tap "$x" "$y"
        return 0
      fi
    fi
    sleep 3
  done
  return 1
}

shot() {
  adb_ exec-out screencap -p > "$OUT/$1"
  if [ -s "$OUT/$1" ]; then note "Screenshot saved: $1"; else fail "Could not take the screenshot $1."; fi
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

  # The first screen is the welcome page. Its "Get started" button leads to the sign-in chooser.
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
  wait_for_text "Continue with Google" 40
  case $? in
    0) ;;
    2) fail "The app crashed when opening the sign-in chooser."; return ;;
    *) fail "The sign-in chooser did not appear within 40 seconds."; return ;;
  esac
  sleep 2
  shot "02-chooser.png"
  note "Sign-in chooser shown with Continue with Google."

  if wait_for_text "Continue with email" 20; then
    note "Continue with email button found."
  else
    fail "The Continue with email button was not found."
  fi

  if tap_text "Use phone number"; then
    sleep 3
    shot "03-phone-page.png"
    note "Phone page opened from Use phone number."
  else
    fail "The Use phone number button could not be tapped."
  fi

  if crashed; then fail "The app crashed during the test."; return; fi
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
