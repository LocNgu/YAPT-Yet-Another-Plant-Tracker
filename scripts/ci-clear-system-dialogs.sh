#!/usr/bin/env bash
# CI helper for the `instrumented` job (#1059, technical ADR-0047).
#
# Runs from the emulator runner's script, after the background build finished and before
# `connectedDebugAndroidTest`. A heavy background build can make the launcher miss its ANR
# deadline at boot; the "Application Not Responding" dialog then holds window focus, and every
# test that calls pressBack() fails with RootViewWithoutFocusException. This waits for a normal
# window to have focus and clears a "not responding" dialog if one shows up.
#
#   ci-clear-system-dialogs.sh        poll the focused window every 2 s, up to $CLEAR_DIALOGS_TIMEOUT_S (60)
#
# Exit 0 once a normal window has focus. Exit 1 on timeout (naming the focus holder) or when
# adb/dumpsys is unavailable, so a stuck dialog fails the job once instead of failing many tests.
set -euo pipefail

# classify_focus <dumpsys window text>: prints one of
#   none           no mCurrentFocus line, or it is null (briefly normal after boot)
#   ok:<window>    a normal window has focus
#   anr:<pkg>      a "not responding" dialog has focus
#   anr:           the same, but the package could not be parsed
classify_focus() {
  local line window pkg
  line="$(printf '%s\n' "$1" | grep -m1 'mCurrentFocus' || true)"
  window="${line#*mCurrentFocus=}"
  if [ -z "$line" ] || [ "$window" = "null" ]; then
    echo "none"
    return
  fi
  if [[ "$window" =~ Application\ Not\ Responding:\ ([A-Za-z0-9_.:]+) ]]; then
    pkg="${BASH_REMATCH[1]}"
  elif [[ "$window" =~ ([A-Za-z0-9_.:]+)\ isn\'t\ responding ]]; then
    pkg="${BASH_REMATCH[1]}"
  elif [[ "$window" == *"Not Responding"* || "$window" == *"isn't responding"* ]]; then
    pkg=""
  else
    echo "ok:$window"
    return
  fi
  echo "anr:${pkg%%:*}"
}

focus_text() {
  adb shell dumpsys window | tr -d '\r' | grep -E "mCurrentFocus|mFocusedApp" || true
}

clear_dialog() {
  local pkg="$1"
  if [ -n "$pkg" ]; then
    echo "force-stopping $pkg"
    adb shell am force-stop "$pkg" || true
  else
    echo "no package in the dialog title, falling back to HOME and CLOSE_SYSTEM_DIALOGS"
  fi
  adb shell input keyevent KEYCODE_HOME || true
  adb shell am broadcast -a android.intent.action.CLOSE_SYSTEM_DIALOGS > /dev/null 2>&1 || true
  [ -z "$pkg" ] || echo "cleared $pkg"
}

main() {
  local timeout="${CLEAR_DIALOGS_TIMEOUT_S:-60}"
  local deadline=$((SECONDS + timeout))
  local text result

  if ! command -v adb > /dev/null 2>&1; then
    echo "::error::adb is not available; cannot check for system dialogs."
    exit 1
  fi

  while true; do
    if ! text="$(adb shell dumpsys window 2>&1)" || [ -z "$text" ]; then
      echo "::error::adb shell dumpsys window failed: ${text:-no output}"
      exit 1
    fi
    result="$(classify_focus "$text")"
    case "$result" in
      ok:*)
        echo "focus ok: ${result#ok:}"
        exit 0
        ;;
      anr:*)
        echo "system dialog has focus: $(printf '%s\n' "$text" | grep -m1 'mCurrentFocus' | tr -d '\r')"
        clear_dialog "${result#anr:}"
        ;;
      none)
        echo "no focused window yet"
        ;;
    esac
    if [ "$SECONDS" -ge "$deadline" ]; then
      echo "::error::No normal window had focus after ${timeout}s. Last focus: $(focus_text | tr '\n' ' ')"
      exit 1
    fi
    sleep 2
  done
}

if [ "${BASH_SOURCE[0]}" = "$0" ]; then
  main "$@"
fi
