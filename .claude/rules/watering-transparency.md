---
description: 'Watering explanation sheet ("How the next watering is calculated", formerly "Why this date?"), watering_adjustments table, interval-suggestion apply/dismiss write path, ask-before-changing-intervals toggle'
paths:
  - "app/src/main/kotlin/com/yapt/planttracker/domain/schedule/WateringExplanation.kt"
  - "app/src/main/kotlin/com/yapt/planttracker/data/entity/WateringAdjustmentEntity.kt"
  - "app/src/main/kotlin/com/yapt/planttracker/data/db/WateringAdjustmentDao.kt"
  - "app/src/main/kotlin/com/yapt/planttracker/data/repository/WateringAdjustmentRepository.kt"
  - "app/src/main/kotlin/com/yapt/planttracker/domain/model/WateringAdjustment.kt"
  - "app/src/main/kotlin/com/yapt/planttracker/ui/screens/plantdetail/WateringExplanationSheet.kt"
  - "app/src/main/kotlin/com/yapt/planttracker/ui/screens/plantdetail/PlantDetailIntervalActions.kt"
  - "app/src/main/kotlin/com/yapt/planttracker/domain/usecase/QuickLogUseCase.kt"
  - "app/src/main/kotlin/com/yapt/planttracker/domain/usecase/WateringLifecycleReset.kt"
  - "app/src/test/**/WateringExplanation*.kt"
  - "app/src/test/**/*WateringAdjustment*.kt"
  - "app/src/test/**/QuickLogUseCaseInterval*.kt"
  - "app/src/test/**/MigrationTest11To12.kt"
---

# Watering transparency (#572, product ADR-0028)

Current behaviour only; the fix history is in the cited issues and `git log`.

## Two clocks for a (possibly backdated) watering (#654, #679, #716, #767)
A quick-water can be backdated (`loggedAt`). Keep the two clocks apart:
- **Observation clock = `loggedAt`:** the observed gap, the season used to de-seasonalize that gap (`deseasonalizedObservedIntervalDays(atDate = loggedAt's day)`), the freeze-window check, `Plant.updatedAt`, `WateringAdjustment.triggeredAt`.
- **Display clock = today:** any *effective* interval the user reads. `QuickLogUseCase.computeSuggestion()` takes `now` (observation) and `displayNow` (default `nowProvider()`) and uses `displayNow` for both `effectiveIntervalForDisplay()` calls. It is `internal` so JVM tests can pin the clocks separately; it is the only suggestion path (edit-only Add Care Log observes nothing, technical ADR-0037). Otherwise a backdated log could show a spurious dialog, or silently persist a base whose today-effective value moved, bypassing the ask toggle.
- `WateringLifecycleReset.maybeBootstrap()` likewise takes `displayNow` **only** for the `seasonFn()` conversion of the written `wateringIntervalDays`. `triggeredAt`/`updatedAt` keep the historical `now`.
- **Override clearing (#679):** a WATER insert clears an active `wateringDueDateOverride` only when its `loggedAt` is at or after the previous newest watering (no prior watering counts as `Long.MIN_VALUE`, so a first watering always clears). Backfilling an old watering never discards a newer reschedule.

## Season row uses the plant's strength (#700, product ADR-0084)
`WateringExplanationBuilder.build()` takes the *global* amplitude and resolves it with `Plant.effectiveWateringAmplitude()`. The multiplier and band use the plant's own amplitude, and the row is hidden whenever that is 0 (Pin, or a global Off with no custom strength). A global Off with a plant on Custom Strong therefore shows the row.

## Interval-suggestion write path — one choke point (#631, #644, #718, #767, technical ADR-0027)
`QuickLogUseCase.applyWateringIntervalSuggestion(plant, originalSuggestion, newInterval, suggestedBaseInterval: Double?)` is the **only** write path for the product ADR-0006 dialog's Apply. Plant Detail (`PlantDetailIntervalActions.applySuggestedInterval()` and the silent-apply branch), Calendar and Plant List all call it — never add a per-screen copy. Math tests live in `QuickLogUseCaseIntervalApplyTest`; each VM keeps only a delegation test.
- `newInterval` is **effective-space** (what the field shows). The dialog fields are pre-filled from the effective value (`pendingWateringSuggestion.effectiveIntervalDays` / `QuickWaterSuggestion.suggestedIntervalEffective`), the same number the "Suggested: N days" sentence shows.
- Writes `wateringIntervalDays = newInterval` directly, through the column-specific `PlantRepository.updateWateringModel()` (interval, base, confidence, `updatedAt` only; #872), so no caller's stale snapshot can revert another column. The base is written only when the plant's effective amplitude (`Plant.effectiveWateringAmplitude`) is non-zero; pinned or effective-Off plants keep `newInterval` as a literal and leave the stored base untouched.
- Base value: if `suggestedBaseInterval` is non-null (the field is untouched), persist the model's unrounded base verbatim. `null` means the user retyped the field (callers pass it via `takeIf { field == suggested }`); then derive `SeasonalWatering.deseasonalize(newInterval)` **on the Apply day**. Re-deriving a base from a rounded value amplifies the ±0.5-day rounding by 1/season (#718).
- Apply reads `nowProvider()` once and uses it for the seasonal inverse, `Plant.updatedAt` and `DIALOG_EDIT.triggeredAt`.
- The effective `newInterval` is converted down to base-space **once** (`newIntervalBaseSpace`) and reused for the base write, `confidenceAfterDialogEdit()`'s tolerance check and the row below.
- The `DIALOG_EDIT` row's `afterIntervalDays` is **base-space** (the model's accounting); it intentionally differs from the effective `wateringIntervalDays`. With seasonal watering on and the plant unpinned, `wateringIntervalDays` and `wateringBaseIntervalDays` legitimately diverge.
- Silent apply (ask toggle off) converts the raw suggestion through `effectiveWateringIntervalDaysForDisplay()` from the precise base before calling the choke point, so it commits the number the dialog would have shown.
- **Dismissal (#674):** `QuickLogUseCase.recordWateringSuggestionDismissal(plant)` is the shared confidence bump (written via `updateWateringConfidence()` only, #872) + `DIALOG_DISMISSAL` row (`before == after`, base-space via `currentAdaptiveBaseIntervalDays()`, guarded on `wateringIntervalDays != null`). All three dismiss call sites delegate to it.

## `watering_adjustments` table (product ADR-0028)
A dedicated table, not a `CareLog` replay: dismissals, manual edits and silent applies change confidence/base without any `CareLog` row.
- A row is written **every time** the model evaluates, including no-ops (`before == after`) — except same-day `MANUAL_EDIT` edits, which merge (below).
- Triggers (`WateringAdjustmentTrigger`):
  - `WATER_TOO_SOON`/`WATER_TOO_LATE`/`WATER_JUST_RIGHT`/`WATER_NEUTRAL` come from the WATER observation path.
  - `WATER_NOT_ATTRIBUTED` is an off-schedule watering the user declined to attribute. It wins via `AdaptiveInterval.excludedFromBaseLearning` and is distinct from on-schedule `WATER_NEUTRAL`.
  - `FROZEN_POST_REPOT` is an observation excluded by the REPOT freeze window. It is not a declined attribution.
  - `DIALOG_DISMISSAL` and `DIALOG_EDIT` come from the suggestion dialog.
  - `MANUAL_EDIT` comes from `AddEditPlantViewModel.saveEdit()` and `PlantDetailViewModel.setWateringInterval()`, both through `WateringAdjustmentRepository.recordManualEdit()` (#799, product ADR-0082): if the plant's newest row is a same-local-day `MANUAL_EDIT` it is updated in place (original `before` kept, new `after`/`triggeredAt`; net-zero stays as "unchanged"), otherwise a row is inserted. One Room `@Transaction` in `WateringAdjustmentDao`. Never call `addAdjustment` for `MANUAL_EDIT`.
  - `REPOT_RESET`/`ROOM_CHANGE_RESET` are lifecycle resets that change confidence only (`before == after`).
  - `PROPAGATE_CONFIDENCE_DROP` is a new PROPAGATE log lowering confidence by 2 (`before == after`; `rules/care-logging.md`). Written only when the confidence changed.
  - `HISTORY_BOOTSTRAP` is the one-time cold start from watering history.
  - `CHECK_STILL_MOIST` is **historical only** (product ADR-0039). It is never written now, but old rows still render read-only in Recent adjustments.
- `getRecentForPlant(plantId, limit)` is `ORDER BY triggeredAt DESC LIMIT :limit`; Plant Detail uses `RECENT_ADJUSTMENTS_LIMIT = 5`.
- A reschedule writes no row. `recordReschedule()` writes only the override, through the column-specific `PlantDao.updateWateringDueDateOverride()` (a statement that can't touch other columns), with `updatedAt` from the injected clock.
- Schema: `MIGRATION_11_12` (DB 12). Backup v13 adds `BackupRoot.wateringAdjustments` (default empty) and `BackupSettings.askBeforeChangingIntervals` (default true); see `rules/backup.md`.

## "Ask before changing intervals" (`SettingsKeys.ASK_BEFORE_CHANGING_INTERVALS`, default `true`)
- A plain settings key, not a feature flag, so it survives turning developer mode off; the row lives on the main Settings screen. Consulted via `PlantDetailViewModel.shouldShowIntervalDialog()`.
- **On:** the product ADR-0006 `AlertDialog`. **Off:** `applySuggestionOrPrompt()` calls the choke point directly (logged as `DIALOG_EDIT`) and emits `Event.SilentIntervalApplied(beforeIntervalDays, beforeBaseIntervalDays, afterIntervalDays)`. The snackbar's Undo calls `undoSilentIntervalApply(before…)`, which restores the captured prior values as-is (never recomputed) and writes no new row.
- Calendar/Plant List have no silent path: they always show the dialog.
- Add Care Log produces no suggestion: it is edit-only and its `savedStateHandle` handoff and `handleSuggestedWateringInterval()` were deleted (technical ADR-0037, superseding technical ADR-0006). The quick-log surfaces are the only source of the suggestion.

## The sheet (`WateringExplanationSheet.kt`)
- **Name (#1038, product ADR-0090):** the button and the sheet title read "How the next watering is calculated" (`why_this_date_button` / `watering_explanation_title`; resource names, test tags and class names keep "why this date"). Older ADRs and docs call it the "Why this date?" sheet.
- Entry points (#927, product ADR-0068), all setting `showWateringExplanationSheet`, which is screen-level so it works from any tab:
  - the explanation `TextButton` (`testTag("why_this_date_button")`) in the Water tab's interval card, after the confidence row and above More options (never inside More options), shown whenever `computedNextWateringDueAt != null`. It is the card's **only** explanation link;
  - the Water tab's "Adjusted for winter · base 8 days" line (`WateringSeasonalAdjustmentLine`, only while a seasonal adjustment shows);
  - the hero 💧 line (`WateringHeroLine`, any tab).
  The last two are `Role.Button`s (click label `why_this_date_button`) only while `computedNextWateringDueAt != null`, otherwise plain text; the hero's `DORMANT_SUSPENDED` "💧 Dormant" form is always plain text.
- Content comes from pure `WateringExplanationBuilder.build()`. It takes `nextWateringDueAt`/`lastWateredAt`/`rescheduleDeltaDays` from `PlantCareStatus` and calls the same `CareSchedule.effectiveWateringIntervalDaysForDisplay()` the schedule uses, so the sheet can't drift from the due date. `PlantDetailViewModel.wateringExplanation` combines `plant`, `careStatus`, the water-log count, `seasonalAmplitudeValue` and `recentWateringAdjustments`. Base and confidence are always populated.
- **Season row:** only when `seasonalAmplitude != 0.0 && !plant.pinIntervalToBase` (never "× 1.00"). `SeasonBand` (`SLOWER_GROWTH`/`FASTER_GROWTH`/`TRANSITIONAL`) buckets the outer/middle thirds of `[1-amplitude, 1+amplitude]`, one string per band.
- **Confidence outside the sheet (#510):** only the Water tab's `WateringConfidenceRow` (`WateringConfidenceRow.kt`, `WATERING_CONFIDENCE_ROW_TEST_TAG`), directly under the interval card's slider (first in its `extra` slot). It uses `WateringConfidenceLevel.fromScoreOrNull()` (`null` = never adapted → no row, never a false "Still learning"); the level label carries `cd_watering_confidence_level` ("Confidence: …"), the bars are decorative. It is display only, not an entry point (#1038): the explanation button right below it is. Plant cards and the insights card show no confidence.
- **Confidence:** `WateringConfidenceLevel` (`STILL_LEARNING`/`GETTING_THERE`/`DIALED_IN` = confidence 0-1/2-3/4-5). The label `Text` is the accessible content; `ConfidenceDots` are decorative. Tests assert the label, never the dot count (#420).
- **Recent adjustments:** `relativeDateText()` date, `WateringAdjustmentTrigger.labelRes()`, and `before → after` (or "unchanged").
- **Reschedule delta row (#630):** display-only mirror of the Water tab's chip (same `watering_reschedule_delta_days` plural, no tap target).
- Textual only; it does not embed `SeasonalWateringCurveChart`.
- **Away mode (#897, product ADR-0065):** `AWAY_EXCLUDED` ("away — not counted") appears in Recent adjustments through `labelRes()` (`adjustment_trigger_away_excluded`). It is `before == after`, like `DORMANCY_EXCLUDED`; the sheet has no other away-specific content. Tests: `EnumResourcesAwayTest`, `WateringExplanationSheetTest`.
- **Dormancy (#763, product ADR-0044):**
  - `DORMANT_SUSPENDED` shows "schedule suspended" in place of the due date and hides the effective-interval and reschedule rows. Base, season, last-watered, confidence and Recent adjustments stay; `DORMANCY_EXCLUDED`/`DORMANCY_EXIT` use their existing labels.
  - A configured dormancy window makes the sheet fully expanded with a bounded inner scroll.
  - With an opted-in dormant cadence (#785, product ADR-0046), the sheet shows the active due date plus "Dormant schedule · Every N weeks", labels the model detail "growing-season schedule", and hides the season row.
