---
description: "Logging care — shared adaptive WATER observation, same-day duplicate guard, reason prompt, post-watering reminder"
paths:
  - "app/src/main/kotlin/com/yapt/planttracker/domain/usecase/**/*"
  - "app/src/main/kotlin/com/yapt/planttracker/ui/screens/addcarelog/**/*"
  - "app/src/main/kotlin/com/yapt/planttracker/domain/model/WateringReason*.kt"
  - "app/src/main/kotlin/com/yapt/planttracker/data/repository/CareLogRepository*.kt"
  - "app/src/main/kotlin/com/yapt/planttracker/data/db/CareLogDao*.kt"
  - "app/src/main/kotlin/com/yapt/planttracker/ui/components/ReasonBottomSheets.kt"
  - "app/src/main/kotlin/com/yapt/planttracker/ui/screens/plantdetail/WateringReasonGate.kt"
  - "app/src/test/**/usecase/**/*"
  - "app/src/test/**/addcarelog/**/*"
  - "app/src/androidTest/**/WateringReason*.kt"
---

# Care logging

## Shared adaptive WATER observation (#780, technical ADR-0030; sole call site per technical ADR-0037)
- `AdaptiveWateringObservation` is the one adaptive WATER path, and `QuickLogUseCase` is the **only** `observe()` call site (technical ADR-0037). Add Care Log is edit-only and calls just `feedbackForLog()`, the write-time dormancy and away feedback strip, on every save; it gets a `dataStore` only for the seasonal strength the away rule needs, has no `wateringAdjustmentRepository`, no suggestion on `Event.Saved` and no `NavGraph` handoff. Dormancy, bootstrap, confidence and adjustment writes live in the shared class; callers supply only their clocks (`rules/watering-transparency.md`).
- **Away mode exclusion (#897, product ADR-0065):** `AdaptiveWateringObservation` takes an optional `AwayPeriodRepository` (`QuickLogUseCase` and `AddCareLogViewModel` pass it; the default `null` means no trips). One `GapExclusion(dormancy, away, awayPeriods)` is computed per gap. The gap is excluded when `AwayPeriods.excludesGap(spansTrip, gapRanLong, feedback)` holds (product ADR-0093): it overlaps a trip and is either long (`CareSchedule.isWateringGapLongFor`, season of `loggedAt`, pre-observation plant) or not answered `TOO_LATE`. So an early "The plant needed it" or tick learns exactly as without a trip. An excluded gap is observed with `frozen = true` and `suppressConfidenceTransition = true` and **no feedback**: the base doesn't move, a `null` confidence stays `null`, and one `AWAY_EXCLUDED` row (`before == after`) is written. The trigger precedence is `DORMANCY_EXCLUDED` > `AWAY_EXCLUDED` > `FROZEN_POST_REPOT` > `WATER_NOT_ATTRIBUTED` > the feedback triggers. The dormancy exit decrement stays dormancy-only, so an away gap never writes `DORMANCY_EXIT`. When the history bootstrap wins, the triggering observation still gets its `AWAY_EXCLUDED` row (or `DORMANCY_EXCLUDED` when both apply), and the bootstrap drops away-spanning gaps anywhere in history. `feedbackForLog()` strips feedback for excluded gaps too, which covers Add Care Log edits that move a log into a trip; an edit keeping the calendar day of a stored `TOO_LATE` passes `isStoredAnswer = true` and keeps it without re-judging the trip rule (dormancy still applies). `QuickLogUseCase` passes it a fresh plant row so it judges the same interval as `observe()`. Away mode writes no plant row, so this adds no caller-snapshot write (#872).
- **Column-specific writes only (#872, technical ADR-0036 point 3):** quick-log callers pass a possibly stale `Plant` snapshot from outside Plant Detail's `plantEditMutex`, so nothing on the observation path writes a full row. `persistAdaptiveState` writes `updateWateringConfidenceAndBase` when the base moves, else `updateWateringConfidence`; the bootstrap writes `applyWateringBootstrap` (model columns + `wateringResetAt = NULL`); the override clear writes `updateWateringDueDateOverride(id, null, null, …)` (override and its made-at together). The backdated branch (override kept) observes a fresh `getPlantById()` read, not the snapshot. Tests: `QuickLogUseCaseStaleSnapshotTest` (real Room, a concurrent writer before or inside the call); mock-based tests use `stubPlantColumnWrites`/`assertPlantWrite`/`verifyNoPlantRowWrite` (`PlantColumnWrites.kt`).
- The gap is measured from the new log's **chronological predecessor** (`getLastWateringBefore`, #673), never the globally newest pair. No predecessor means no observation, which includes a log backdated before every existing watering. There is no gap-source parameter and no first-watering configured fallback.

## Same-day duplicates
- **Only WATER and FERTILIZE** are rejected on a day that already has one. REPOT, PRUNE and PROPAGATE are unguarded (#960, product ADR-0073: any number of propagations per day). CHECK and MIST are never written, so they aren't guarded.
- `CareLogRepository.hasLogOfTypeOnDay(plantId, careType, dayTimestampMs, excludeLogId)` is the single query (DAO `countLogsOfTypeOnDay`).
- `QuickLogUseCase.isDuplicateGuarded()` covers every quick-log surface; `AddCareLogViewModel` has its own equivalent guard for edits (excluding the edited row).
- Check *before* a paired liquid-fertilizer WATER insert, not just against the sibling insert in the same call (#509).

## PROPAGATE (#960, product ADR-0073)
- Log-only: no interval, reminder or Care/Calendar/notification surface, and not in the bulk bar. Created only through `QuickLogUseCase.quickLog(plant, PROPAGATE, loggedAt)` (Plant Detail's Propagate tab).
- **Confidence drop, not a reset.** `maybeApplyPropagateConfidenceDrop()` (create path only, after `addLog`) re-reads the plant fresh and calls `WateringLifecycleReset.applyPropagateConfidenceDrop()`: `confidence = max(c - PROPAGATE_CONFIDENCE_PENALTY(2), 0)`, `null` stays `null`, nothing is written when it is already 0. It happens at most once per plant per calendar day: `hasLogOfTypeOnDay(plantId, PROPAGATE, loggedAt, excludeLogId = newLogId)` true means another PROPAGATE log already covers that day, so no drop and no row. It writes only the confidence column (`PlantRepository.updateWateringConfidence`, technical ADR-0036) and one `PROPAGATE_CONFIDENCE_DROP` row (`before == after`) only when the value changed. Base interval, due date, `wateringResetAt` and `wateringFreezeUntil` are untouched; any freeze window is ignored. Editing or deleting the log never re-applies or reverses it.
- Technical ADR-0023 (`applyRepotReset`) is deliberately not used. Same day: PROPAGATE then REPOT ends as a lone REPOT (both rows kept if the drop changed anything); REPOT then PROPAGATE drops nothing (confidence is already 0). A PROPAGATE log never clears a repot plan; only REPOT does (`rules/repotting.md`).

## Sitter visit waterings (#899, product ADR-0065)
- `QuickLogUseCase.logSitterVisitWaterings(plants, visitDay)` is the confirm step's write: one transaction, `quickWaterWithReasonInternal(plant, reason = null, loggedAt, schedulePostWateringReminder = false)` per plant, never `onWaterLogged`, so there is no reason prompt and no post-watering reminder (the owner isn't there). The log is dated `min(noon of visitDay, nowProvider())` and the same-day duplicate guard applies per plant. Unanswered, so a gap touching a trip is `AWAY_EXCLUDED`.
- **Slice 5 (#900)** reuses the same call for the after-the-trip prompt on Care and for Settings (`ConfirmVisitViewModel`): ticked plants only, logs dated on the visit day, duplicates skipped and reported (`PlanVisitEvent.Confirmed(logged, skipped)`), no reason prompt, no post-watering reminder, every observation `AWAY_EXCLUDED`. "The visit didn't happen" writes no log. Details: `rules/away-mode.md`.
- **Before you leave** uses the unchanged `bulkLog(plants, WATER)` (Plant List's path; the owner is home, feedback `null`).

## Post-watering reminder (#519, product ADR-0036)
Every successful **current-day** WATER insert debounces one alert to 30 minutes after the latest watering. Backdated, edited and duplicate-suppressed logs don't schedule. Details: `rules/notifications.md`.

## Off-schedule watering asks why (#586, product ADR-0030; #649, product ADR-0033)
- **When to ask:** "on schedule" reuses `GAP_AGREEMENT_TOLERANCE` (`PlantCareStatus.isWateringOnSchedule`); never add a second notion of "close enough". Off schedule, the Water action shows `WateringReasonBottomSheet`, whose direction comes from `isWateringGapLong` and decides both the wording and the options.
- **Answers map to `CareLog.wateringFeedback`, by direction:**

  | Direction | Prompt | Answer → feedback |
  |---|---|---|
  | Early | "Why now?" | "The plant needed it" (`PLANT_NEEDED_IT`) → `TOO_LATE` (shortens) |
  | Late | "Why was it late?" | "Soil was still moist" (`SOIL_STILL_MOIST`) → `TOO_SOON` (lengthens) |
  | Either | — | "Just my timing" / "Forgot, or no time" (`JUST_MY_TIMING`) → `null` (excluded) |

- **Gates skip a gap no answer could count** (dormancy product ADR-0044; a long gap over a trip, product ADR-0093), so no surface can miss a clause: Plant List and Calendar read the one derived `PlantCareStatus.skipsWateringReasonPrompt`, while Plant Detail and Care's "Log watering" picker both run the one pure `evaluateWateringGate()` (`WateringReasonGate.kt`) against the *picked* date and its own predecessor (`isChosenDateAwaySpanning` combined with `isChosenDateGapLong`; Plant Detail reads `PlantDetailViewModel.awayPeriods()` next to `previousWateringBefore`, Care reads `QuickLogUseCase.wateringGateFacts()`: predecessor, trips, amplitude), so a backdated pick is judged on the gap it really closes. Every other prompt decision is unchanged.
- **"Soil was already too dry" tick (#838, product ADR-0067):** the "Log watering" picker (`LogWateringDatePickerDialog`, via `CareDatePickerBody`) shows it only when `isSoilTooDryOptionVisible()` (`WateringReasonGate.kt`) says so for the *currently picked* date: not `isChosenDateGapLong`, not dormancy-spanning (a trip doesn't hide it, product ADR-0093). It is re-evaluated live off the DB (`soilTooDryVisibleFor`), and the tick reaches `onConfirm` only if it is still visible for the confirmed date. `evaluateWateringGate()` is the one pure decision (`Log(reason)` or `AskReason`) used by Plant Detail's `requestWater`/`requestLiquidFertilize` and by Care: a visible tick logs `WateringReason.PLANT_NEEDED_IT` (-> `TOO_LATE`) straight away, skipping "Why now?"; unticked behaves as before. Non-watering pickers (Repot, Prune, Add photo) pass no `soilTooDryVisibleFor` and never show it. Plant List, Calendar, the notification action and Add Care Log don't get it.
- **A late gap never shortens:** one retrospective observation can't tell when the plant went dry, so "The plant needed it" is never offered late. `JUST_RIGHT` is never written for new logs.
- "Asked and declined" is **derived inside `computeAdaptiveInterval()`** from timing, never persisted or passed in.
- **Reschedule is model-neutral** (#738, product ADR-0039): it writes only `wateringDueDateOverride`, asks nothing, and all learning comes from the next real watering. The override is always written with `wateringDueDateOverrideMadeAt` (now) in one statement (`updateWateringDueDateOverride(id, override, madeAt, updatedAt)`), cleared with it (WATER log via `clearWateringOverrideIfActive`, revert, `VisitProjection`), and an undo of a revert restores the captured stamp, never now (#1019, product ADR-0083).
