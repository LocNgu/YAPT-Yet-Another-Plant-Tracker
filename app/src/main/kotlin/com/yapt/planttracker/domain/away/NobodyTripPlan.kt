package com.yapt.planttracker.domain.away

import com.yapt.planttracker.domain.model.AwayPeriod
import com.yapt.planttracker.domain.model.CareLog
import com.yapt.planttracker.domain.model.CareType
import com.yapt.planttracker.domain.model.Plant
import com.yapt.planttracker.domain.model.SitterVisit
import com.yapt.planttracker.domain.model.SitterVisitState
import com.yapt.planttracker.domain.model.WateredBy
import com.yapt.planttracker.domain.schedule.Hemisphere
import com.yapt.planttracker.util.toLocalDate
import java.time.LocalDate
import java.time.temporal.ChronoUnit

/** A new trip starts with the choice of the trip created last, else nobody (product ADR-0091). */
fun defaultWateredBy(trips: List<AwayPeriod>): WateredBy =
    trips.maxWithOrNull(compareBy({ it.createdAt }, { it.id }))?.wateredBy ?: WateredBy.NOBODY

/** The date sheet's preselection: the edited trip's own choice, else [defaultWateredBy] for a new trip. */
fun preselectedWateredBy(trips: List<AwayPeriod>, editingId: Long?): WateredBy =
    trips.firstOrNull { it.id == editingId }?.wateredBy ?: defaultWateredBy(trips)

/** The visits a switch to nobody deletes: still planned, from [today] on. Older and answered ones are records. */
fun visitsCancelledByNobody(visits: List<SitterVisit>, today: LocalDate): List<SitterVisit> =
    visits.filter { it.state == SitterVisitState.PLANNED && it.day >= today }

/**
 * Whether saving a trip with [wateredBy] goes on to the sitter rhythm step: for a new sitter trip ([previous]
 * null), and for one switched back from nobody that never had a rhythm.
 */
fun opensSitterRhythm(previous: AwayPeriod?, wateredBy: WateredBy): Boolean =
    wateredBy == WateredBy.SITTER &&
        (previous == null || (previous.wateredBy == WateredBy.NOBODY && previous.visitEveryDays == null))

data class NobodyTripPlanInput(
    val plants: List<Plant>,
    val careLogs: List<CareLog>,
    val today: LocalDate,
    val trip: AwayPeriod,
    val seasonalAmplitude: Double,
    val hemisphere: Hemisphere
)

enum class NobodyTripPhase {
    /** Before the last day at home: everything is read-only. */
    PREVIEW,

    /** The last day at home: the waterings can be ticked and logged. */
    LAST_DAY,

    /** From the trip's first day: only what will need water on return. */
    AWAY
}

data class NobodyTripPlant(val plant: Plant, val dueDate: LocalDate, val mayRunDry: Boolean = false)

data class NobodyTripPlan(
    val phase: NobodyTripPhase,
    val lastDayAtHome: LocalDate,
    val hold: List<NobodyTripPlant> = emptyList(),
    val water: List<NobodyTripPlant> = emptyList(),
    val checkTheSoil: List<NobodyTripPlant> = emptyList(),
    /** Only the plants in no other list before leaving; one that is in another carries the flag there. */
    val mayRunDry: List<NobodyTripPlant> = emptyList(),
    val whenBack: List<NobodyTripPlant> = emptyList(),
    /** Visible plants watered today, on the last day at home only. */
    val wateredTodayCount: Int = 0
)

private val dueOrder = compareBy<NobodyTripPlant>({ it.dueDate }, { it.plant.name.lowercase() }, { it.plant.id })

/**
 * The plan for a trip nobody waters (product ADR-0091). Pure. Due dates come from [SitterDueDates] and
 * [VisitProjector], the hold list from [TripWateringShifts] and the thresholds from the sitter flow's own rules.
 * Until the trip starts, everything is evaluated as of the last day at home.
 */
object NobodyTripPlanner {

    fun plan(input: NobodyTripPlanInput): NobodyTripPlan {
        val lastDay = SitterRhythm.lastDayAtHome(input.trip.firstDay)
        if (input.today >= input.trip.firstDay) {
            return NobodyTripPlan(NobodyTripPhase.AWAY, lastDay, whenBack = dueWhileAway(input))
        }
        return beforeLeaving(input, lastDay)
    }

    private fun dueWhileAway(input: NobodyTripPlanInput): List<NobodyTripPlant> = SitterDueDates.wateringsDueBy(
        plants = input.plants.filter { it.isVisible },
        careLogs = input.careLogs,
        today = input.today,
        horizonEnd = input.trip.lastDay,
        seasonalAmplitude = input.seasonalAmplitude,
        hemisphere = input.hemisphere
    )
        .filter { it.dueDate <= input.trip.lastDay }
        .map { NobodyTripPlant(it.plant, it.dueDate) }

    private fun beforeLeaving(input: NobodyTripPlanInput, lastDay: LocalDate): NobodyTripPlan {
        val onLastDay = input.today >= lastDay
        val visible = input.plants.filter { it.isVisible }
        val logs = input.careLogs.filter { it.loggedAt <= SitterDueDates.endOfDayMillis(lastDay) }
        val dues = SitterDueDates.wateringsDueBy(
            plants = visible,
            careLogs = logs,
            today = lastDay,
            horizonEnd = input.trip.lastDay.plusDays(VisitProjector.NOT_LISTED_HORIZON_DAYS),
            seasonalAmplitude = input.seasonalAmplitude,
            hemisphere = input.hemisphere
        )
        val lastWatered = logs.filter { it.careType == CareType.WATER }
            .groupBy { it.plantId }
            .mapValues { (_, waterLogs) -> waterLogs.maxOf { it.loggedAt }.toLocalDate() }
        val intervals = SitterRhythm
            .usualIntervals(visible, lastDay, input.seasonalAmplitude, input.hemisphere)
            .associate { it.plant.id to it.usualIntervalDays }
        val daysAlone = ChronoUnit.DAYS.between(lastDay, input.trip.lastDay).toInt()
        val dryIds = intervals.filterValues { SitterRhythm.isLongerThanUsual(daysAlone, it) }.keys

        val hold = holds(input)
        val heldIds = hold.mapTo(HashSet()) { it.plant.id }
        val wateredToday = if (onLastDay) input.careLogs.plantsWateredOn(input.today) else emptySet()
        val open = dues.filter { due ->
            due.plant.id !in heldIds &&
                due.plant.id !in wateredToday &&
                !(onLastDay && due.plant.isRescheduledToday(input))
        }
        fun row(due: WateringDue, date: LocalDate = due.dueDate) =
            NobodyTripPlant(due.plant, date, due.plant.id in dryIds)

        // A never-watered plant is simply due now, so its row says today, not the last day at home.
        val water = open.filter { it.dueDate <= lastDay }
            .map { row(it, if (it.plant.id !in lastWatered && it.dueDate == lastDay) input.today else it.dueDate) }
            .sortedWith(dueOrder)
        val check = open
            .filter { it.needsSoilCheck(lastDay, input.trip.lastDay, lastWatered, intervals) }
            .map { row(it) }
        val listed = heldIds + (water + check).map { it.plant.id }

        return NobodyTripPlan(
            phase = if (onLastDay) NobodyTripPhase.LAST_DAY else NobodyTripPhase.PREVIEW,
            lastDayAtHome = lastDay,
            hold = hold,
            water = water,
            checkTheSoil = check,
            mayRunDry = dues.filter { it.plant.id in dryIds && it.plant.id !in listed }.map { row(it) },
            whenBack = dueOnReturn(input, lastDay, if (onLastDay) dues.rescheduledToday(input) else emptyList()),
            wateredTodayCount = if (onLastDay) visible.count { it.id in wateredToday } else 0
        )
    }

    /** Due inside the trip, after the last day at home, with mostly dry soil by then. Normal cadence only. */
    private fun WateringDue.needsSoilCheck(
        lastDayAtHome: LocalDate,
        tripLastDay: LocalDate,
        lastWatered: Map<Long, LocalDate>,
        intervals: Map<Long, Int>
    ): Boolean {
        val watered = lastWatered[plant.id]
        val interval = intervals[plant.id]
        return watered != null && interval != null && dueDate > lastDayAtHome && dueDate < tripLastDay &&
            TripWateringShifts.isMostlyDry(ChronoUnit.DAYS.between(watered, lastDayAtHome), interval)
    }

    // A held plant lasts the whole trip, so it can never also be one that may run dry.
    private fun holds(input: NobodyTripPlanInput): List<NobodyTripPlant> =
        TripWateringShifts.holds(
            TripShiftInput(
                plants = input.plants,
                careLogs = input.careLogs,
                tripFirstDay = input.trip.firstDay,
                tripLastDay = input.trip.lastDay,
                seasonalAmplitude = input.seasonalAmplitude,
                hemisphere = input.hemisphere
            ),
            input.today
        ).map { NobodyTripPlant(it.plant, it.dueDate) }

    private fun Plant.isRescheduledToday(input: NobodyTripPlanInput): Boolean =
        isRescheduledOn(input.today, input.careLogs, input.seasonalAmplitude, input.hemisphere)

    private fun List<WateringDue>.rescheduledToday(input: NobodyTripPlanInput): List<WateringDue> =
        filter { it.plant.isRescheduledToday(input) }

    /**
     * Everything due by the last day, assuming what is due by the last day at home gets watered then. The
     * [leftDry] plants are not offered for watering (rescheduled today), so they keep their real due date.
     */
    private fun dueOnReturn(
        input: NobodyTripPlanInput,
        lastDay: LocalDate,
        leftDry: List<WateringDue>
    ): List<NobodyTripPlant> {
        val leftDryIds = leftDry.mapTo(HashSet()) { it.plant.id }
        val projected = VisitProjector.project(
            VisitProjectionInput(
                plants = input.plants.filter { it.id !in leftDryIds },
                careLogs = input.careLogs,
                trip = input.trip,
                visits = emptyList(),
                visitDay = input.trip.lastDay,
                gapDays = 1,
                today = lastDay,
                seasonalAmplitude = input.seasonalAmplitude,
                hemisphere = input.hemisphere
            )
        ).listed.map { NobodyTripPlant(it.plant, it.dueDate) }
        val unwatered = leftDry
            .filter { it.dueDate <= input.trip.lastDay }
            .map { NobodyTripPlant(it.plant, it.dueDate) }
        return (projected + unwatered).sortedWith(dueOrder)
    }
}
