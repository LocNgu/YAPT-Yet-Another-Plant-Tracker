# Technical ADR-0048: Robolectric SDK follows targetSdk (API 35)

**Status**: accepted

**Date**: 2026-12-02

## Context

Technical ADR-0046 pinned the Robolectric suite to API 33 and supplied one `android-all-instrumented` jar offline. It kept
API 33 only because 67 test classes already carried `@Config(sdk = [33])`; no reason for API 33 itself was recorded.

The app's targetSdk is 35 and the CI emulator runs API 35. The app's only SDK checks are `VERSION_CODES.Q` and
`TIRAMISU`, so running on API 35 loses no coverage of those branches. Dependabot PR #1066 tried the API 37 jar and failed
517 tests; API 36+ jars also need Java 21 while CI runs JDK 17. Robolectric 4.18.1 maps API 35 to Android 15, build
`14663667-2`, which runs on Java 17.

## Decision

- `sdk=` in `app/src/test/resources/robolectric.properties` follows targetSdk (35).
- The jar is that API's `android-all-instrumented` build for the current Robolectric
  (`15-robolectric-14663667-2-i7`).
- The redundant per-class `sdk = [33]` pins are removed; classes that need another qualifier keep `@Config` for that only.
- Dependabot ignores `org.robolectric:android-all-instrumented` `>= 16`.
- A targetSdk bump moves `sdk=` and the jar together. Going past API 35 first needs JDK 21 in all CI jobs.

Everything else in ADR-0046 stays: the offline Gradle-resolved jar, no fallback repository, non-cacheable tests.

## Consequences

- Unit tests exercise the same API level the app targets and the CI emulator runs.
- Raising targetSdk beyond 35 is a deliberate multi-step change (JDK 21, `sdk=`, jar) rather than a Dependabot bump.
- ADR-0046's API 33 clause is superseded; the rest of it remains in force.
