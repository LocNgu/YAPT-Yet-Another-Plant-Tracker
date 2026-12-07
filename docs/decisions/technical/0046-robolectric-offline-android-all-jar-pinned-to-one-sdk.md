# Technical ADR-0046: Robolectric runs offline from a Gradle-resolved android-all jar pinned to one SDK

**Status**: accepted — API 33 clause superseded by [ADR-0048](0048-robolectric-sdk-follows-targetsdk-api-35.md)

**Date**: 2026-11-28

## Context

Robolectric 4.17 downloads the `android-all-instrumented` framework jar for each SDK level into `~/.m2` the first
time a test needs it. CI caches the Gradle user home (technical ADR-0039), not `~/.m2`, so every run downloaded the
jars again from Maven Central. On 2026-11-28 Maven Central began answering those downloads with HTTP 429, and the
three Robolectric classes without `@Config` failed in `classMethod` on every PR.

The suite also needed two jars: 67 classes pin `@Config(sdk = [33])`, while the three unpinned classes ran on the
default SDK (`targetSdk` 35). Nothing stopped a new class from adding a third.

Alternatives considered: caching `~/.m2/repository/org/robolectric` with `actions/cache` in both unit-test jobs
(smaller, but CI only, and the first run after a key change still downloads at test time), and removing the
download without pinning the SDK (would need one jar per SDK in use).

## Decision

- `robolectric.properties` sets `sdk=33`, so every Robolectric class defaults to API 33 and one jar covers the suite.
  The existing `@Config(sdk = [33])` annotations stay.
- Gradle resolves `org.robolectric:android-all-instrumented:<robolectricAndroidAllVersion>` (a `val` next to the
  Robolectric dependency) through a dedicated non-transitive configuration and a `Sync` task copies it to
  `app/build/robolectric-android-all`. Every `Test` task (so `testDebugUnitTest` and `testReleaseUnitTest`) depends
  on that task and receives `robolectric.offline=true` and `robolectric.dependency.dir` as JVM arguments from a
  `CommandLineArgumentProvider`. The jar rides Gradle's dependency cache and download retries, and the setup behaves
  the same locally, in cloud sessions and in CI.
- There is no fallback repository: a stale or missing jar fails loudly, either in Gradle resolution or as a
  Robolectric `Path is not a file` error, and never reaches the network at test time.
- Test tasks stay non-cacheable (technical ADR-0039) and the CI job graph is unchanged (technical ADR-0040).

## Consequences

- A Robolectric upgrade must change the library version and `robolectricAndroidAllVersion` together; Dependabot
  cannot bump the `val`, so a comment and `.claude/rules/ci-build.md` carry the checklist.
- A class that needs another SDK pins `@Config(sdk = …)` and must add that jar to the offline configuration.
- Unit tests no longer depend on Maven Central at test time; the first build still downloads the jar through Gradle.
