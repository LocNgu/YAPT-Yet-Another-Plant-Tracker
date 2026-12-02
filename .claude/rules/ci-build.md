---
description: Build toolchain, Detekt, CI job graph, Robolectric test application, and cloud/session build setup
paths:
  - "**/*.gradle.kts"
  - "gradle.properties"
  - "gradle/**/*"
  - "version.properties"
  - ".github/**/*"
  - "config/detekt/**/*"
  - "scripts/**/*"
  - "app/src/main/kotlin/com/yapt/planttracker/YaptApplication.kt"
  - "app/src/test/kotlin/com/yapt/planttracker/TestYaptApplication*.kt"
  - "app/src/test/resources/**/*"
---

# CI / Build rules

## Toolchain (AGP 9.4.1 / Gradle 9.9.1 / Kotlin plugins 2.4.21 / KSP 2.3.14)
- Compose BOM 2026.11.01 · compileSdk 37.1 · targetSdk 35 · minSdk 26.
- **Kotlin and KSP versions needn't match.** KSP has its own release line (the `<kotlin>-<ksp>` scheme is legacy), so a Dependabot PR with different numbers isn't self-evidently broken; validate through CI. The KotlinX/MockK ↔ Kotlin stdlib coupling noted in `.github/dependabot.yml` is real.
- **AGP 9 compiles Kotlin itself.** Never re-add `org.jetbrains.kotlin.android` (AGP 9 errors). Compose/serialization plugins stay at 2.4.21. Use `kotlin { compilerOptions { jvmTarget.set(JVM_17) } }`.
- **`gradle-wrapper.properties` is the only Gradle version source** (#726). CI uses `gradle-version: wrapper`; never hardcode one there. Dependabot's `gradle` ecosystem bumps the wrapper too (`gradle-wrapper` PRs, e.g. #949, #1037); validate through CI like any toolchain bump.
- `android.onlyEnableUnitTestForTheTestedBuildType=false` keeps `testReleaseUnitTest` for `release-build`, so `./gradlew test` runs both suites (#496).
- Release build: `isMinifyEnabled`/`isShrinkResources` on; ProGuard keeps WorkManager workers and Room DAOs (reflection) (#4).

## Detekt (#85, #463)
- Detekt runs in the `test` job's single `detekt testDebugUnitTest lintDebug --continue` step and fails PRs on new violations. Config `config/detekt/detekt.yml` (`buildUponDefaultConfig`, `maxLineLength` 120). `FunctionNaming`/`MagicNumber` exclude `ui/`, `test/` and `androidTest/`.
- `config/detekt/baseline.xml` freezes old smells. Regenerate it (`./gradlew detektBaseline`) only when deliberately accepting debt. Use `autoCorrect = true` locally only; CI never auto-corrects.
- Common splits: `TooManyFunctions` (move helpers to a sibling file) and `LongParameterList` (bundle callbacks in a data class).

## CI job graph (#84, #87, #941, #951, #952)
- `test` (one Gradle call: `detekt testDebugUnitTest lintDebug --continue`; the failure summary names each failed task) and `instrumented` (emulator tests; shard 0 also uploads `debug-apk-<sha>`) run in parallel after `changes`. There is no `build` job (technical ADR-0040).
- **`instrumented` is a 2-shard matrix** (`Instrumented Tests (shard N)`, `fail-fast: false`, technical ADR-0041). Each shard boots its own emulator and passes `numShards`/`shardIndex` as `android.testInstrumentationRunnerArguments`; `AndroidJUnitRunner` splits test methods by name hash. A test that fails only when sharded is a test-isolation bug: fix it, never pin or skip it. Its concurrency group and results artifact carry `-shard-<N>`.
- **APKs build while the emulator boots:** `scripts/ci-background-build.sh start assembleDebug assembleDebugAndroidTest` runs before the emulator runner, whose one-line `script` runs `ci-background-build.sh wait && gradle connectedDebugAndroidTest …`. `wait` prints the build log and fails the job if the build failed. The runner runs each `script` line as its own command, so keep that one line.
- PRs are path-filtered by the `changes` job (#953); docs-only PRs skip the Android jobs.
  - `test` (`Unit Tests & Lint`) runs when any of `app/**` (incl. `proguard-rules.pro` and `schemas/`), root `*.gradle.kts`, `gradle.properties`, `version.properties`, `gradle/**`, `gradlew`, `gradlew.bat`, `config/detekt/**` or `.github/workflows/**` changes.
  - `instrumented` runs for the narrower set that changes the debug or androidTest APKs: `app/src/{androidTest,main,debug}/**`, `app/schemas/**`, `app/build.gradle.kts`, `build.gradle.kts`, `settings.gradle.kts`, `gradle.properties`, `version.properties`, `gradle/**`, `gradlew`, `gradlew.bat`, `.github/workflows/android.yml` and `scripts/ci-background-build.sh` (a PR that skips it has no debug APK). Deliberately not in `instrumented`: `app/proguard-rules.pro` (release minify only), `config/detekt/**` (Detekt gate only), `app/src/test/**`.
  - When you add a build input outside these lists, add it to the right filter.
- Each `instrumented` shard has its own job-level concurrency group (per PR number, else per ref, plus the shard) that cancels stacked runs of that shard.
- `android.yml` triggers on PRs and on pushes to `develop` and `main`. A `develop` push runs `test` and `instrumented` unfiltered (never the release jobs). Only a `main` push also runs `release-build` (`testReleaseUnitTest` + `lintRelease` + `assembleRelease`, in parallel with the tests; the only job with the signing secrets) and `publish` (`needs: [test, instrumented, release-build]`, default `needs` semantics with no `always()`; the only job with `contents: write`), which creates the signed-APK GitHub Release idempotently from the `release-apk-<sha>` artifact. The workflow default is `permissions: contents: read`. CI's `assembleRelease` passes `-x lintVitalRelease -x lintVitalAnalyzeRelease` because `lintRelease` just ran; a local `assembleRelease` keeps the check. If `publish` fails, re-run it or create the release by hand from the artifact. Workflow-level concurrency groups only `develop` pushes (`android-develop`, newer merge cancels the older run); every other run has a unique `android-<run_id>` group.
- **Dialog guard (#1059, technical ADR-0047):** the emulator runner's one-line script runs `scripts/ci-clear-system-dialogs.sh` between `ci-background-build.sh wait` and `connectedDebugAndroidTest`. It polls the focused window every 2 s, force-stops the package of a "not responding" dialog (then HOME and a best-effort `CLOSE_SYSTEM_DIALOGS`), logs `focus ok: …` / `cleared <pkg>`, and fails once with `::error::` after 60 s (`CLEAR_DIALOGS_TIMEOUT_S`) naming the focus holder. It covers a launcher ANR at boot, which a heavy background build can cause and which fails `pressBack()` tests with `RootViewWithoutFocusException`. The script is in the `instrumented` paths-filter.
- Keep job ids `test` and `instrumented`: setup-gradle's cache keys include the job id. They also include a hash of the matrix values, so each `instrumented` shard has its own cache entry; a shard with no entry of its own falls back to another `instrumented` entry.
- **Gradle cache:** `setup-gradle` writes it only on the default branch, so `develop` runs are the sole writer. PR, release-PR and `main` runs restore it read-only (look for `Entries: N restored` in the job summary; a PR run before the first `develop` run saves one is still cold).
- **Build cache** (`org.gradle.caching=true`) is on, and every `Test` task is non-cacheable (`outputs.cacheIf { false }` in `app/build.gradle.kts`) because tests depend on the date and clock. App-module compile tasks still miss across commits (`versionCode` is the commit count, in `BuildConfig`) (technical ADR-0039).

## Robolectric runs `TestYaptApplication` (#757)
- **What it is:** the production application with `launchAppStartWork()` (the `onCreate` coroutine: default reminder time + `SeasonalGraduationFixup`) overridden to a no-op. That override is the only reason `YaptApplication` and the method are `open`.
- **Why:** Robolectric builds an application per test method, but the Room DB and the DataStore delegate are process-wide. The fire-and-forget launch raced test fixtures and rewrote `wateringBaseIntervalDays`.
- **Two routes select it; the class name is load-bearing.**
  - Robolectric resolves `Test` + the manifest application's simple name before the manifest class.
  - `app/src/test/resources/robolectric.properties` registers it explicitly (the same file also holds `sdk=35`, below).
  - Rename the class and you silently lose the first route, so keep the file in step.
- **Rules:**
  - New app-start work goes inside `launchAppStartWork()` and gets its own direct test.
  - Never `@Config(application = YaptApplication::class)`.
  - A test needing app-start behaviour calls the underlying function.
  - `TestYaptApplicationTest` guards which application is instantiated.

## Robolectric SDK and offline jar (#1064, technical ADR-0046, technical ADR-0048)
- **One SDK:** `robolectric.properties` sets `sdk=35` (the app's targetSdk), so every Robolectric class runs on API 35 and the suite needs a single `android-all-instrumented` jar. Classes carry no `@Config(sdk = …)` pin.
- **Offline:** the `robolectricAndroidAll` configuration and the `syncRobolectricAndroidAll` task in `app/build.gradle.kts` supply the jar; every `Test` task gets `robolectric.offline` and `robolectric.dependency.dir`; stays non-cacheable (technical ADR-0039).
- **Failure modes:** a jar Gradle can't download fails the build at `syncRobolectricAndroidAll`; a jar Robolectric wants but the directory lacks fails the test with `Path is not a file: …/android-all-instrumented-<ver>.jar`. Neither falls back to Maven Central.
- **Bump checklist (Robolectric upgrade, e.g. #1048):** change `org.robolectric:robolectric` and `robolectricAndroidAllVersion` together (the API 35 `android-all-instrumented` version of the new release; a failing run names the exact jar), run a full `testDebugUnitTest`, and check `app/build/robolectric-android-all` holds that jar. `.github/dependabot.yml` ignores `android-all-instrumented` `>= 16` (API 36+ needs JDK 21; #1066 tried API 37 and failed 517 tests), so only same-API rebuilds of the jar are proposed.
- **A targetSdk bump** moves `sdk=` in `robolectric.properties` and the jar together; going past API 35 needs JDK 21 in all CI jobs first.
- **A class on another SDK** pins `@Config(sdk = …)` and must add that jar to `robolectricAndroidAll`, or it fails loudly.

## Pre-push gate and fast iteration (#684, #807)
- **Before every push that opens or updates a PR, fix rounds included:** `./gradlew detekt lintDebug compileDebugKotlin compileDebugUnitTestKotlin compileDebugAndroidTestKotlin` must pass. `AGENTS.md` and `.claude/agents/implementer.md` carry the same gate verbatim (this file doesn't load for Kotlin-only changes).
- **While iterating:** use targeted runs (`--tests "…SpecificClassTest"`, or `compileDebugKotlin` alone) with `-q`/`--console=plain` and grep for `FAILED`/`error:`/`Exception`. These supplement the full gate; they never replace it.
- **Network exception:** if the gate fails *only* because an external service (e.g. Maven Central) is down after one retry, report the command and error in the handoff/PR body. A failure caused by the change never qualifies.

## Diagnosing a failed CI check (#684)
- Read the check run's annotations first (`get_check_run`/`get_job_logs` annotations). They usually name the failing test and line.
- Use the raw log only when annotations don't localize the failure (e.g. a hung job). Save it to a file and grep it for `FAILED`, `Exception`, `AssertionError`, `waitUntil` or `Timed out`; never read it inline.

## Cloud / in-session builds (#419, #544, #548)
- **Setup:** enablement is environment config — allowlist `dl.google.com` and run `scripts/cloud-setup.sh` as setup. It uses `/opt/android-sdk` when writable (else the user SDK dir; `ANDROID_HOME`/`ANDROID_SDK_ROOT` override), installs the SDK, and seeds the wrapper dist from the pre-installed Gradle.
- **Platform package:** derived from `compileSdk`'s major (never hardcode it).
  - From API 37 there is **no bare `platforms;android-<major>`**, only `android-37.0`, `-37.1`, ….
  - `compileSdk` uses AGP 9's block form `release(37) { minorApiLevel = 1 }` because Compose 1.13's AAR metadata demands 37.1+; the script reads that form and installs the exact `android-<major>.<minor>`.
  - With a bare integer `compileSdk`, the script prefers a bare id, else the lowest minor, and falls back to `--channel=3` (install included) only when stable has nothing.
  - If nothing resolves it warns and continues (AGP downloads missing components); don't restore a hard failure.
  - `CMDLINE_TOOLS_BUILD` must stay new enough to see the compileSdk platform (#544).
- **Gradle major must match the wrapper's** (AGP 9 needs Gradle 9); the script refuses to seed a different major. On a Gradle 8 image, allowlist `services.gradle.org`, `downloads.gradle.org` and `release-assets.githubusercontent.com` instead.
- CI remains the authoritative gate; instrumented tests need CI's emulator.
