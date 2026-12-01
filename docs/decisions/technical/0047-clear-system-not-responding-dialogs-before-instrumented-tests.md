# Technical ADR-0047: The instrumented job clears "not responding" dialogs before the tests start

**Status**: accepted

**Date**: 2026-11-28

## Context

Technical ADR-0041 builds the debug and androidTest APKs in the background while the emulator boots. When that
build is heavy (a change to a Gradle file invalidates the cache, which PR runs cannot write, so it took 4m59s and
5m36s instead of about 2m42s on `develop`), the emulator's launcher can miss its ANR deadline at boot. The
"Application Not Responding" dialog then holds window focus, and every test that calls `pressBack()` fails with
`RootViewWithoutFocusException` (#1059). Shortening the build (fewer workers) would only shrink the trigger and
reopen ADR-0041's overlap trade-off; the same dialog can appear for any slow process at boot.

## Decision

- A new `scripts/ci-clear-system-dialogs.sh` runs in the emulator runner's one-line script, between
  `ci-background-build.sh wait` and `connectedDebugAndroidTest`. It polls `dumpsys window` for the focused window
  every 2 s.
- A normal window with focus logs `focus ok: <window>` and exits 0 at once. A missing or `null` focus keeps polling.
- A "not responding" window is cleared by `am force-stop <pkg>` (Android drops a dead process's error dialogs), then
  HOME, then a best-effort `CLOSE_SYSTEM_DIALOGS` broadcast; an unparseable package falls back to HOME and the
  broadcast. Each clearance logs `cleared <pkg>`.
- After 60 s (`CLEAR_DIALOGS_TIMEOUT_S`) or on an adb/dumpsys failure the script fails with `::error::` naming the
  window that holds focus, so the job fails once in the guard rather than as many 10 s test timeouts.
- `hide_error_dialogs` is not used: its effect on API 35 without a reboot is unverified.

## Consequences

- A launcher ANR at boot no longer fails the shard, and the job graph, shard count and build overlap of ADR-0041
  are unchanged.
- The guard adds one `dumpsys` call (about a second) to each shard when nothing is wrong.
- The script is in the `instrumented` paths-filter, so editing it runs the job.
- If the guard fires often, `hide_error_dialogs` or a longer boot settle can be added later.
