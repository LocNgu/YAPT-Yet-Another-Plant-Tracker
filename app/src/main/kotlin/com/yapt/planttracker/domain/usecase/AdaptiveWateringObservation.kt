package com.yapt.planttracker.domain.usecase

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import com.yapt.planttracker.data.repository.AwayPeriodRepository
import com.yapt.planttracker.data.repository.CareLogRepository
import com.yapt.planttracker.data.repository.PlantRepository
import com.yapt.planttracker.data.repository.WateringAdjustmentRepository
import com.yapt.planttracker.domain.away.AwayPeriods
import com.yapt.planttracker.domain.model.AwayPeriod
import com.yapt.planttracker.domain.model.CareLog
import com.yapt.planttracker.domain.model.Plant
import com.yapt.planttracker.domain.model.WateringAdjustment
import com.yapt.planttracker.domain.model.WateringAdjustmentTrigger
import com.yapt.planttracker.domain.model.WateringFeedback
import com.yapt.planttracker.domain.schedule.CareSchedule
import com.yapt.planttracker.domain.schedule.DormancyWindow
import com.yapt.planttracker.domain.schedule.SeasonalWatering
import com.yapt.planttracker.domain.schedule.effectiveWateringAmplitude
import com.yapt.planttracker.domain.schedule.seasonalAmplitudeOnce
import com.yapt.planttracker.util.toLocalDate
import java.time.LocalDate
import kotlin.math.roundToInt

/**
 * The one adaptive-observation write path (#780). [QuickLogUseCase] is the only [observe] call site;
 * edit-only Add Care Log no longer observes and uses just [feedbackForLog] (#884, technical
 * ADR-0037). Dormancy, bootstrap, confidence, adjustment rows and state persistence live here once.
 */
@Suppress("TooManyFunctions", "LongParameterList")
internal class AdaptiveWateringObservation(
    private val plantRepository: PlantRepository,
    private val careLogRepository: CareLogRepository,
    private val dataStore: DataStore<Preferences>?,
    private val wateringAdjustmentRepository: WateringAdjustmentRepository?,
    private val awayPeriodRepository: AwayPeriodRepository? = null
) {
    data class Suggestion(
        val intervalDays: Int,
        val effectiveIntervalDays: Int,
        val baseIntervalDays: Double,
        val currentEffectiveIntervalDays: Int
    )

    /**
     * Which exclusions apply to one observed gap. Dormancy (product ADR-0044) and away (Away mode,
     * #897, product ADR-0065) behave the same for base and confidence; they differ in their trigger
     * label (dormancy wins), in the exit decrement (dormancy only), and in that an early "the plant
     * needed it" lifts the away exclusion (product ADR-0093). [awayPeriods] travels along so the
     * history bootstrap can drop away-spanning gaps anywhere in history, whatever their answer.
     */
    private data class GapExclusion(
        val dormancy: Boolean,
        val away: Boolean,
        val awayPeriods: List<AwayPeriod>
    ) {
        val any: Boolean get() = dormancy || away
    }

    private suspend fun gapExclusion(
        plant: Plant,
        feedback: WateringFeedback?,
        previous: Long,
        loggedAt: Long
    ): GapExclusion {
        val awayPeriods = awayPeriodRepository?.getAll().orEmpty()
        return GapExclusion(
            dormancy = spansDormancy(plant, previous, loggedAt),
            away = isExcludedByTrip(plant, feedback, previous, loggedAt, awayPeriods),
            awayPeriods = awayPeriods
        )
    }

    /** [plant] must be the pre-observation row, so this judges the interval the reason gate asked about. */
    private suspend fun isExcludedByTrip(
        plant: Plant,
        feedback: WateringFeedback?,
        previous: Long,
        loggedAt: Long,
        awayPeriods: List<AwayPeriod>
    ): Boolean {
        if (!AwayPeriods.spansAway(awayPeriods, previous, loggedAt)) return false
        val amplitude = dataStore?.seasonalAmplitudeOnce() ?: 0.0
        return AwayPeriods.excludesGap(
            spansTrip = true,
            gapRanLong = CareSchedule.isWateringGapLongFor(plant, previous, loggedAt, amplitude),
            feedback = feedback
        )
    }

    /**
     * Suppress feedback to `null` when the gap from [loggedAt]'s own chronological predecessor
     * overlaps [plant]'s dormancy window (#699/#761, product ADR-0044 — #776, P2-c), or an away trip
     * excludes it (#897, product ADR-0065 and ADR-0093, through [AwayPeriods.excludesGap]). The quick-log
     * surfaces already gate their reason prompt on this condition, but this is defense in depth: a
     * persisted [WateringFeedback] on a dormancy-spanning log would still enter a later
     * [CareSchedule.correctionStreak] window even though this observation's own base and confidence
     * transitions are excluded. The Add Care Log form's feedback chip is static, so this write-time
     * gate is its only opportunity to prevent that stale feedback.
     *
     * Run the gate before every log write, including edits and re-saves (#776, P2). Editing a WATER
     * log into a spanning position must clear selected feedback, and re-saving an older dormant log
     * must strip feedback it already carries. [excludeLogId] prevents the row being edited from
     * becoming its own predecessor while its old date is still on file.
     *
     * This lookup runs before the insert, while [observe] runs after it. Both use
     * [CareLogRepository.getLastWateringBefore]; the inserted log cannot be its own strictly earlier
     * predecessor. This preserves the quick path's original two-query ordering (#776, P2-c).
     *
     * [isStoredAnswer] is for an edit that keeps both the calendar day and an already accepted "the plant
     * needed it": the trip rule isn't applied again, because the interval may since have shortened
     * because of that very log, which would now read as long. Dormancy is still checked.
     */
    @Suppress("ReturnCount")
    suspend fun feedbackForLog(
        plant: Plant,
        feedback: WateringFeedback?,
        loggedAt: Long,
        excludeLogId: Long? = null,
        isStoredAnswer: Boolean = false
    ): WateringFeedback? {
        if (feedback == null) return null
        val previous = careLogRepository.getLastWateringBefore(plant.id, loggedAt, excludeLogId)?.loggedAt
            ?: return feedback
        val exclusion = gapExclusion(plant, feedback, previous, loggedAt)
        return feedback.takeUnless { exclusion.dormancy || (exclusion.away && !isStoredAnswer) }
    }

    /**
     * [feedback] may be `null` (#570, product ADR-0027) — a silent gap-only observation, capped at
     * [CareSchedule.NEUTRAL_OBSERVATION_GAIN].
     *
     * Gates on a **live-to-live, effective-space** comparison (#716) — the pre-observation model's
     * base run through today's season versus the post-observation model's base run through the same
     * today, never the stale `plant.wateringIntervalDays` literal that used to stand in for
     * "current". That literal is only rewritten on a manual edit, suggestion apply, bootstrap, or
     * one-time fixup, while the true effective value moves as the seasonal curve crosses rounding
     * thresholds. Comparing a live number against that stale one flagged pure calendar drift as a
     * model change and attributed it to whichever watering happened to be logged. A base that moves
     * but still rounds to the same effective value today is intentionally persisted silently.
     *
     * **Two separate clocks, on purpose (#716 review round 1).** [loggedAt] is the just-inserted
     * log's observation time (possibly backdated) and drives the gap, model input, freeze check,
     * [WateringAdjustment.triggeredAt], and [Plant.updatedAt]. [displayNow] drives only the
     * [WateringSuggestionGate.evaluate] call: the suggested and current values are what the user reads
     * **today**, regardless of the date the log claims to have happened. Evaluating them at a
     * backdated [loggedAt] could show a spurious dialog for a number that would not change today or,
     * worse, silently apply a real display change without asking. The caller defaults this
     * clock to its `nowProvider`. The history bootstrap
     * has its own always-real display clock (#679), documented at [maybeApplyHistoryBootstrap].
     *
     * The gap is measured from [loggedAt]'s chronological predecessor
     * ([CareLogRepository.getLastWateringBefore], strictly earlier), never the two globally newest
     * waterings: a backdated log may be older than both of those rows (#654 round-2 review fix,
     * technical ADR-0033). The same predecessor drives the dormancy check, so gap and dormancy can no
     * longer disagree (#776, P2-d/P1-4). Without a predecessor the observation is skipped — including
     * a log backdated before every existing watering, which has later waterings but no earlier one.
     */
    @Suppress("ReturnCount")
    suspend fun observe(
        plant: Plant,
        feedback: WateringFeedback?,
        loggedAt: Long,
        displayNow: Long
    ): Suggestion? {
        val current = plant.wateringIntervalDays ?: return null
        val previous = careLogRepository.getLastWateringBefore(plant.id, loggedAt)?.loggedAt ?: return null
        val exclusion = gapExclusion(plant, feedback, previous, loggedAt)
        val actual = CareSchedule.daysBetween(previous, loggedAt)
        if (actual <= 0 && !exclusion.any) return null
        val observationFeedback = feedback.takeUnless { exclusion.any }
        val result = adapt(plant, observationFeedback, actual, current, loggedAt, exclusion) ?: return null
        // The one gate (#968): PlantDetailViewModel.pendingWateringSuggestion calls the same function.
        val gate = WateringSuggestionGate.evaluate(
            plant = plant,
            suggestedIntervalDays = result.intervalDays,
            suggestedBaseIntervalDays = result.baseIntervalDays,
            nowDate = displayNow.toLocalDate(),
            seasonalAmplitude = dataStore?.seasonalAmplitudeOnce() ?: 0.0
        )
        persistAdaptiveState(plant, result, !gate.differs, loggedAt)
        return if (gate.differs) {
            Suggestion(
                result.intervalDays,
                gate.suggestedEffectiveIntervalDays,
                result.baseIntervalDays,
                gate.currentEffectiveIntervalDays ?: current
            )
        } else {
            null
        }
    }

    private fun spansDormancy(plant: Plant, previous: Long, loggedAt: Long): Boolean =
        DormancyWindow.spansDormancy(plant.dormancyStartMonth, plant.dormancyEndMonth, previous, loggedAt)

    /**
     * Applies the multiplicative, confidence-weighted model (#568, technical ADR-0021). The
     * resulting confidence is persisted by [observe] immediately, independent of whether the
     * caller later shows or applies a suggestion. A `null` [feedback] is a silent gap-only
     * observation, capped at [CareSchedule.NEUTRAL_OBSERVATION_GAIN].
     *
     * [exclusion] is computed *before* the bootstrap early return (#776, P1-3). When this
     * WATER log unlocks the #571 cold-start or post-reset history bootstrap, the bootstrap has
     * already committed its new interval, so this function returns `null` rather than running an
     * incremental correction or surfacing a suggestion dialog on top of that value. The bootstrap
     * itself excludes dormant gaps from its median and gap count through
     * [CareSchedule.bootstrapBaseInterval] (#776, P1-a). Computing [exclusion] first preserves
     * the separate DORMANCY_EXCLUDED provenance row for the triggering observation, even when the
     * bootstrap wins. It does not add a dormancy exit decrement to a wholesale bootstrap result;
     * [recordExcludedForBootstrap] explains that precedence.
     *
     * [loggedAt] is the same value that drove the duplicate-day check and [CareLog] write in the
     * caller. It also anchors the freeze-window check and every adjustment timestamp here, so a
     * backdated observation cannot be evaluated against the entry day's wall clock while claiming
     * to have happened earlier (#654, #776 P1). Only the bootstrap's display-space conversion uses
     * a separate real-wall-clock date (#679).
     *
     * A gap spanning dormancy is excluded from base learning through the same `frozen` mechanism as
     * a REPOT freeze, but its adjustment trigger is DORMANCY_EXCLUDED rather than
     * FROZEN_POST_REPOT. A gap excluded by an away trip (#897, product ADR-0065 and ADR-0093) takes the
     * identical path with an AWAY_EXCLUDED label, ranked below dormancy and above the REPOT freeze, and never
     * triggers the exit decrement. It **also suppresses the confidence transition** (#776, P1-b): a short gap
     * entirely within the dormant window can satisfy `gapAgrees()` and would otherwise raise
     * confidence despite testing nothing about the schedule. `frozen` alone does not suppress that
     * transition. The pure function must also leave an uninitialised confidence `null`, rather than
     * burning `null → 0` and disabling a future cold-start bootstrap (#776, P1-1).
     *
     * If this spanning gap ends outside dormancy, [applyDormancyExitDecrement] applies a separate
     * one-point confidence decrease after the suppressed transition and writes DORMANCY_EXIT as a
     * second adjustment. It acts only when the result's confidence is non-null and this dormancy
     * cycle has not recorded an exit already. Backdated inserts between existing waterings must not
     * decrement the same cycle twice (#776, P1-2).
     */
    @Suppress("LongParameterList", "ReturnCount")
    private suspend fun adapt(
        plant: Plant,
        feedback: WateringFeedback?,
        actual: Int,
        current: Int,
        loggedAt: Long,
        exclusion: GapExclusion
    ): CareSchedule.AdaptiveInterval? {
        val currentBase = currentAdaptiveBaseIntervalDays(plant, current)
        if (maybeApplyHistoryBootstrap(plant, feedback, loggedAt, exclusion.awayPeriods)) {
            recordExcludedForBootstrap(plant, loggedAt, currentBase, exclusion)
            return null
        }
        val recentFeedback = careLogRepository.getRecentWaterings(plant.id, limit = RECENT_WATERINGS_WINDOW)
            .map { it.wateringFeedback }
        val frozenPostRepot = WateringLifecycleReset.isFrozen(plant.wateringFreezeUntil, loggedAt)
        val dormancyExited = exclusion.dormancy && !DormancyWindow.isDormant(
            loggedAt.toLocalDate().monthValue, plant.dormancyStartMonth, plant.dormancyEndMonth
        )
        val result = CareSchedule.computeAdaptiveInterval(
            feedback = feedback,
            observedIntervalDays = deseasonalizedObservedIntervalDays(actual, plant, loggedAt),
            currentBaseIntervalDays = currentBase,
            currentConfidence = plant.wateringConfidence,
            recentFeedback = recentFeedback,
            frozen = frozenPostRepot || exclusion.any,
            suppressConfidenceTransition = exclusion.any
        )
        wateringAdjustmentRepository?.addAdjustment(
            WateringAdjustment(
                plantId = plant.id,
                triggeredAt = loggedAt,
                trigger = adjustmentTriggerFor(
                    feedback,
                    result.excludedFromBaseLearning,
                    frozenPostRepot,
                    exclusion
                ),
                beforeIntervalDays = currentBase.roundToInt(),
                afterIntervalDays = result.intervalDays
            )
        )
        return applyDormancyExitDecrement(plant, loggedAt, currentBase, dormancyExited, result)
    }

    /**
     * Tail of [adapt]: `null` confidence means there is nothing to decrement from (#776, P1-1),
     * and an exit already recorded for this dormancy cycle is a no-op (#776, P1-2). Confidence is
     * floored at zero. The DORMANCY_EXIT adjustment is separate from the DORMANCY_EXCLUDED row:
     * the base did not move, while confidence moved for an independent reason.
     */
    @Suppress("ReturnCount")
    private suspend fun applyDormancyExitDecrement(
        plant: Plant,
        loggedAt: Long,
        currentBase: Double,
        dormancyExited: Boolean,
        result: CareSchedule.AdaptiveInterval
    ): CareSchedule.AdaptiveInterval {
        if (!dormancyExited) return result
        val confidence = result.confidence ?: return result
        if (alreadyRecordedDormancyExit(plant, loggedAt)) return result
        wateringAdjustmentRepository?.addAdjustment(
            WateringAdjustment(
                plantId = plant.id,
                triggeredAt = loggedAt,
                trigger = WateringAdjustmentTrigger.DORMANCY_EXIT,
                beforeIntervalDays = currentBase.roundToInt(),
                afterIntervalDays = currentBase.roundToInt()
            )
        )
        return result.copy(confidence = (confidence - 1).coerceAtLeast(0))
    }

    /**
     * #699/#761 (product ADR-0044 — #776, P1-2): whether a
     * [WateringAdjustmentTrigger.DORMANCY_EXIT] has already been recorded for the same dormancy
     * cycle [loggedAt] belongs to, so a backdated watering inserted *between* two already-existing
     * waterings cannot re-decrement confidence for a cycle another observation already exited.
     * Two [WateringAdjustment] rows share a cycle when [DormancyWindow.spansDormancy] finds **no**
     * dormant month between them — the same uninterrupted wakeful stretch. Reusing this predicate
     * avoids inventing separate cycle-identity bookkeeping. A row from a different earlier or later
     * cycle has a full dormant window between it and [loggedAt], so it does not suppress this one.
     * The comparison uses the observation date, never the wall-clock entry date (#776, P1).
     */
    private suspend fun alreadyRecordedDormancyExit(plant: Plant, loggedAt: Long): Boolean =
        wateringAdjustmentRepository?.getByTrigger(plant.id, WateringAdjustmentTrigger.DORMANCY_EXIT)?.any {
            !DormancyWindow.spansDormancy(
                plant.dormancyStartMonth,
                plant.dormancyEndMonth,
                minOf(it.triggeredAt, loggedAt),
                maxOf(it.triggeredAt, loggedAt)
            )
        } ?: false

    /**
     * #699/#761 (product ADR-0044 — #776, P1-3): before this fix, the bootstrap returned early
     * before `dormancySpanning` was computed, so its triggering observation got only a
     * [WateringAdjustmentTrigger.HISTORY_BOOTSTRAP] row and silently lost the dormancy provenance
     * shown by "Why this date?" for other spanning observations. This DORMANCY_EXCLUDED row has
     * `before == after`: the bootstrap's own median/gapCount already filters the dormant gap, so
     * this row is transparency only.
     *
     * **Deliberately no [WateringAdjustmentTrigger.DORMANCY_EXIT] row or extra decrement when
     * bootstrap wins.** Bootstrapped confidence is a wholesale re-derivation (`gapCount / 3`, capped
     * at 5), not an incremental step off the prior confidence. There is no principled minus one to
     * layer onto it. An exit row would also falsely claim normal per-step exit evaluation occurred.
     * This precedence was resolved by design in #779 and tested in #776.
     *
     * The same holds for an away-excluded observation (#897, product ADR-0065): its provenance row is
     * AWAY_EXCLUDED, with `before == after` and no exit row. When a gap spans both dormancy and an
     * away trip, one DORMANCY_EXCLUDED row records it (dormancy wins the label).
     */
    private suspend fun recordExcludedForBootstrap(
        plant: Plant,
        loggedAt: Long,
        currentBase: Double,
        exclusion: GapExclusion
    ) {
        val trigger = when {
            exclusion.dormancy -> WateringAdjustmentTrigger.DORMANCY_EXCLUDED
            exclusion.away -> WateringAdjustmentTrigger.AWAY_EXCLUDED
            else -> return
        }
        wateringAdjustmentRepository?.addAdjustment(
            WateringAdjustment(
                plantId = plant.id,
                triggeredAt = loggedAt,
                trigger = trigger,
                beforeIntervalDays = currentBase.roundToInt(),
                afterIntervalDays = currentBase.roundToInt()
            )
        )
    }

    /**
     * The #571 cold-start opportunity on every WATER observation: a never-adapted plant
     * ([Plant.wateringConfidence] is `null`, using whole history) or a pending post-reset plant
     * ([Plant.wateringResetAt] is non-null, using history at or after the freeze boundary). Returns
     * false when neither applies or fewer than [CareSchedule.MIN_BOOTSTRAP_GAPS] eligible gaps exist.
     *
     * [feedback] is passed to [WateringLifecycleReset.BootstrapRequest] so a late "Soil was still
     * moist" observation ([WateringFeedback.TOO_SOON]) cannot make the median bootstrap shorten
     * the interval, contrary to product ADR-0033's guarantee (#649 follow-up). That request floors
     * the bootstrapped base at the plant's prior interval for this feedback. The former Add Care Log
     * copy omitted [feedback] here; sharing the path closes that narrow cold-start/post-reset gap.
     *
     * [awayPeriods] (#897, product ADR-0065) lets the bootstrap drop away-spanning gaps anywhere in
     * history, the way the plant's dormancy months already do.
     *
     * [loggedAt] may be backdated. [WateringLifecycleReset.maybeBootstrap] gets a separate, always
     * real-wall-clock `displayNow` for converting the new base to today's effective interval (#679).
     * The adjustment's `triggeredAt` and [Plant.updatedAt] still use [loggedAt]. The quick caller's
     * injectable `nowProvider` deliberately does not control this bootstrap display clock.
     */
    private suspend fun maybeApplyHistoryBootstrap(
        plant: Plant,
        feedback: WateringFeedback?,
        loggedAt: Long,
        awayPeriods: List<AwayPeriod>
    ): Boolean {
        val boundaryMs = when {
            plant.wateringConfidence == null -> Long.MIN_VALUE
            plant.wateringResetAt != null -> plant.wateringFreezeUntil ?: plant.wateringResetAt
            else -> return false
        }
        val request = WateringLifecycleReset.BootstrapRequest(
            plant = plant,
            waterLogTimestampsMs = careLogRepository.getWaterLogTimestampsAscending(plant.id),
            boundaryMs = boundaryMs,
            seasonFn = seasonFnFor(plant),
            feedback = feedback,
            isGapExcluded = { earlier, later -> AwayPeriods.spansAway(awayPeriods, earlier, later) }
        )
        return WateringLifecycleReset.maybeBootstrap(
            request,
            plantRepository,
            wateringAdjustmentRepository,
            loggedAt,
            displayNow = System.currentTimeMillis()
        )
    }

    /**
     * The season function used by [WateringLifecycleReset.maybeBootstrap] and
     * [CareSchedule.bootstrapBaseInterval] to de-seasonalize each historical gap. It returns
     * `{ 1.0 }` when the plant's effective amplitude is 0 (pinned, custom Off or global Off, #700), matching the live
     * observation's [deseasonalizedObservedIntervalDays] and [currentAdaptiveBaseIntervalDays].
     */
    @Suppress("ReturnCount")
    private suspend fun seasonFnFor(plant: Plant): (LocalDate) -> Double {
        val amplitude = plant.effectiveWateringAmplitude(dataStore?.seasonalAmplitudeOnce() ?: 0.0)
        if (amplitude == 0.0) return { 1.0 }
        val hemisphere = SeasonalWatering.currentHemisphere()
        return { date -> SeasonalWatering.season(date, amplitude, hemisphere) }
    }

    /**
     * Precedence: DORMANCY_EXCLUDED > AWAY_EXCLUDED > FROZEN_POST_REPOT > WATER_NOT_ATTRIBUTED > the
     * feedback triggers (#897, product ADR-0065). Dormancy takes priority over a REPOT freeze when both
     * apply: it is the more specific, user-declared cause, and an away trip is likewise a declared
     * cause the user was never asked to attribute. A frozen observation is not labelled WATER_NOT_ATTRIBUTED, since the
     * user was never asked to attribute it; these triggers explain distinct exclusions (#571,
     * #699/#761, technical ADR-0023 and product ADR-0044).
     */
    private fun adjustmentTriggerFor(
        feedback: WateringFeedback?,
        excludedFromBaseLearning: Boolean,
        frozenPostRepot: Boolean,
        exclusion: GapExclusion
    ): WateringAdjustmentTrigger = when {
        exclusion.dormancy -> WateringAdjustmentTrigger.DORMANCY_EXCLUDED
        exclusion.away -> WateringAdjustmentTrigger.AWAY_EXCLUDED
        frozenPostRepot -> WateringAdjustmentTrigger.FROZEN_POST_REPOT
        excludedFromBaseLearning -> WateringAdjustmentTrigger.WATER_NOT_ATTRIBUTED
        feedback == WateringFeedback.TOO_SOON -> WateringAdjustmentTrigger.WATER_TOO_SOON
        feedback == WateringFeedback.TOO_LATE -> WateringAdjustmentTrigger.WATER_TOO_LATE
        feedback == WateringFeedback.JUST_RIGHT -> WateringAdjustmentTrigger.WATER_JUST_RIGHT
        else -> WateringAdjustmentTrigger.WATER_NEUTRAL
    }

    /**
     * Confidence is committed for every qualifying observation. A new precise seasonal base is
     * committed here only when today's effective display value is unchanged; a visible change is
     * left for the user's suggestion Apply path (#717/#718, technical ADR-0027). Use [loggedAt] for
     * [Plant.updatedAt] too: the form used to stamp this one update with entry-time wall clock while
     * all other adaptive observation writes used the logged date (#780 follow-up to #776, P1).
     *
     * Column-specific (#872): [plant] may be a quick-log caller's stale snapshot, so the write names only
     * the columns this observation owns — confidence always, the base only when it actually moves — and
     * can't revert a concurrent write to any other column (or to the base, when it leaves it alone).
     */
    private suspend fun persistAdaptiveState(
        plant: Plant,
        result: CareSchedule.AdaptiveInterval,
        persistBase: Boolean,
        loggedAt: Long
    ) {
        val seasonAdjustable = plant.effectiveWateringAmplitude(dataStore?.seasonalAmplitudeOnce() ?: 0.0) != 0.0
        val newBase = result.baseIntervalDays.takeIf { persistBase && seasonAdjustable }
            ?: plant.wateringBaseIntervalDays
        if (newBase != plant.wateringBaseIntervalDays) {
            plantRepository.updateWateringConfidenceAndBase(plant.id, result.confidence, newBase, loggedAt)
        } else if (result.confidence != plant.wateringConfidence) {
            plantRepository.updateWateringConfidence(plant.id, result.confidence, loggedAt)
        }
    }

    /**
     * The watering-model input for `currentBaseIntervalDays` (#572, amending technical ADR-0021):
     * season-neutral, reading [Plant.wateringBaseIntervalDays] instead of the raw, possibly stale
     * [configuredIntervalDays] whenever amplitude is on and the plant is not pinned. Previously the
     * model could use a value that changed only on manual edits while [CareSchedule.computeStatus]
     * used the seasonally adjusted base for the actual due date. Pinned and amplitude-Off plants
     * continue to use [configuredIntervalDays] verbatim.
     */
    @Suppress("ReturnCount")
    suspend fun currentAdaptiveBaseIntervalDays(plant: Plant, configuredIntervalDays: Int): Double {
        if (plant.effectiveWateringAmplitude(dataStore?.seasonalAmplitudeOnce() ?: 0.0) == 0.0) {
            return configuredIntervalDays.toDouble()
        }
        return plant.wateringBaseIntervalDays ?: configuredIntervalDays.toDouble()
    }

    /**
     * "Interaction with Part 1" (#569): `observedBase = observedGap / season(dateOfGap)`, so a
     * seasonal correction is not baked into [Plant.wateringConfidence] as a permanent change in
     * thirst. A no-op when [dataStore] is null or the plant's effective amplitude is 0 — the due-date
     * math never applies the curve to a pinned plant, so its observed gaps are already flat.
     * [loggedAt] is the observation day, possibly backdated (#654); using wall-clock today here
     * would de-seasonalize the wrong month while the log and adjustment claim an earlier date.
     */
    @Suppress("ReturnCount")
    private suspend fun deseasonalizedObservedIntervalDays(actual: Int, plant: Plant, loggedAt: Long): Int {
        val amplitude = plant.effectiveWateringAmplitude(dataStore?.seasonalAmplitudeOnce() ?: 0.0)
        if (amplitude == 0.0) return actual
        return SeasonalWatering.deseasonalizeToDays(
            actual,
            loggedAt.toLocalDate(),
            amplitude,
            SeasonalWatering.currentHemisphere()
        )
    }

    private companion object {
        const val RECENT_WATERINGS_WINDOW = 3
    }
}
