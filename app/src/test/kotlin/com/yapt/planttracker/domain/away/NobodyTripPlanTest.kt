package com.yapt.planttracker.domain.away

import com.yapt.planttracker.domain.model.AwayPeriod
import com.yapt.planttracker.domain.model.CareLog
import com.yapt.planttracker.domain.model.CareType
import com.yapt.planttracker.domain.model.Plant
import com.yapt.planttracker.domain.model.SitterVisit
import com.yapt.planttracker.domain.model.SitterVisitState
import com.yapt.planttracker.domain.model.WateredBy
import com.yapt.planttracker.domain.schedule.Hemisphere
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneId
import java.util.TimeZone

/**
 * The plan for a trip nobody waters (#1079, product ADR-0091). `L` is the last day at home and
 * `E = L + tripDays` the trip's last day.
 */
class NobodyTripPlanTest {

    private val originalTimeZone: TimeZone = TimeZone.getDefault()
    private val lastDay = LocalDate.of(2026, 7, 15)

    @Before
    fun pinTimeZone() {
        TimeZone.setDefault(TimeZone.getTimeZone("Europe/Berlin"))
    }

    @After
    fun restoreTimeZone() {
        TimeZone.setDefault(originalTimeZone)
    }

    private fun millis(day: LocalDate, hour: Int = 12, minute: Int = 0): Long =
        day.atTime(hour, minute).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()

    private fun plant(id: Long = 1, interval: Int? = 10, name: String = "Plant $id") = Plant(
        id = id,
        name = name,
        wateringIntervalDays = interval,
        pinIntervalToBase = true,
        createdAt = 0L,
        updatedAt = 0L
    )

    private fun water(plantId: Long, day: LocalDate, hour: Int = 12, minute: Int = 0) =
        CareLog(plantId = plantId, careType = CareType.WATER, loggedAt = millis(day, hour, minute))

    private fun plan(
        plants: List<Plant>,
        logs: List<CareLog> = emptyList(),
        tripDays: Int = 14,
        today: LocalDate = lastDay,
        last: LocalDate = lastDay
    ) = NobodyTripPlanner.plan(
        NobodyTripPlanInput(
            plants = plants,
            careLogs = logs,
            today = today,
            trip = AwayPeriod(
                id = 1,
                firstDay = last.plusDays(1),
                lastDay = last.plusDays(tripDays.toLong()),
                wateredBy = WateredBy.NOBODY
            ),
            seasonalAmplitude = 0.0,
            hemisphere = Hemisphere.NORTHERN
        )
    )

    private fun List<NobodyTripPlant>.ids() = map { it.plant.id }

    private fun day(offset: Long): LocalDate = lastDay.plusDays(offset)

    // --- the issue's two examples ---

    @Test
    fun `a 10-day plant due nine days after departure on a 14-day trip is listed for the return`() {
        val plan = plan(listOf(plant()), listOf(water(1, day(-1))), tripDays = 14)

        assertTrue(plan.water.isEmpty())
        assertTrue(plan.checkTheSoil.isEmpty())
        assertTrue(plan.mayRunDry.isEmpty())
        assertEquals(listOf(day(9)), plan.whenBack.map { it.dueDate })
    }

    @Test
    fun `a plant due six days after departure is not listed for a three-day trip`() {
        val plan = plan(listOf(plant()), listOf(water(1, day(-4))), tripDays = 3)

        assertTrue(plan.hold.isEmpty() && plan.water.isEmpty() && plan.checkTheSoil.isEmpty())
        assertTrue(plan.mayRunDry.isEmpty() && plan.whenBack.isEmpty())
    }

    // --- thresholds ---

    @Test
    fun `check the soil needs 70 percent of the interval to have passed`() {
        val enough = plan(listOf(plant()), listOf(water(1, day(-7))))
        val short = plan(listOf(plant()), listOf(water(1, day(-6))))

        assertEquals(listOf(1L), enough.checkTheSoil.ids())
        assertTrue(short.checkTheSoil.isEmpty())
        assertEquals(listOf(day(4)), short.whenBack.map { it.dueDate })
    }

    @Test
    fun `a plant due on the trip's last day is not in check the soil but is listed for the return`() {
        val plan = plan(listOf(plant()), listOf(water(1, day(-7))), tripDays = 3)

        assertTrue(plan.checkTheSoil.isEmpty())
        assertEquals(listOf(day(3)), plan.whenBack.map { it.dueDate })
    }

    @Test
    fun `may run dry starts at one and a half intervals`() {
        val at = plan(listOf(plant()), listOf(water(1, day(-1))), tripDays = 15)
        val under = plan(listOf(plant()), listOf(water(1, day(-1))), tripDays = 14)

        assertEquals(listOf(1L), at.mayRunDry.ids())
        assertTrue(under.mayRunDry.isEmpty())
    }

    @Test
    fun `a plant that may run dry keeps its own group and is tagged there`() {
        val plants = listOf(plant(1, 8), plant(2, 8), plant(3, 8))
        val logs = listOf(water(1, day(-8)), water(2, day(-6)), water(3, day(-1)))

        val plan = plan(plants, logs)

        assertEquals(listOf(1L), plan.water.ids())
        assertEquals(listOf(2L), plan.checkTheSoil.ids())
        assertEquals(listOf(3L), plan.mayRunDry.ids())
        assertTrue((plan.water + plan.checkTheSoil + plan.mayRunDry).all { it.mayRunDry })
    }

    // --- phases and holds ---

    @Test
    fun `before the last day a held plant is under hold and not under water`() {
        val plants = listOf(plant(interval = 21))
        val logs = listOf(water(1, day(-24)))

        val preview = plan(plants, logs, tripDays = 21, today = day(-2))
        val onTheDay = plan(plants, logs, tripDays = 21)

        assertEquals(NobodyTripPhase.PREVIEW, preview.phase)
        assertEquals(listOf(1L), preview.hold.ids())
        assertTrue(preview.water.isEmpty())
        assertEquals(NobodyTripPhase.LAST_DAY, onTheDay.phase)
        assertTrue(onTheDay.hold.isEmpty())
        assertEquals(listOf(1L), onTheDay.water.ids())
    }

    @Test
    fun `during the trip only the return list is built, from real logs, longest overdue first`() {
        val plants = listOf(plant(1), plant(2), plant(3, 60))
        val logs = listOf(water(1, day(-8)), water(2, day(-12)), water(3, day(-1)))

        val plan = plan(plants, logs, today = day(5))

        assertEquals(NobodyTripPhase.AWAY, plan.phase)
        assertTrue(plan.water.isEmpty() && plan.checkTheSoil.isEmpty() && plan.mayRunDry.isEmpty())
        assertEquals(listOf(2L, 1L), plan.whenBack.ids())
        assertEquals(listOf(day(-2), day(2)), plan.whenBack.map { it.dueDate })
    }

    @Test
    fun `before the trip the return list assumes what is due by the last day gets watered then`() {
        val plan = plan(listOf(plant()), listOf(water(1, day(-10))), today = day(-3))

        assertEquals(listOf(day(10)), plan.whenBack.map { it.dueDate })
    }

    @Test
    fun `a one-day trip has no soil check and nothing that may run dry`() {
        val plants = listOf(plant(1, 1), plant(2, 2))
        val logs = listOf(water(1, day(-1)), water(2, day(-1)))

        val plan = plan(plants, logs, tripDays = 1)

        assertTrue(plan.checkTheSoil.isEmpty())
        assertTrue(plan.mayRunDry.isEmpty())
        assertEquals(listOf(1L, 2L), plan.whenBack.ids())
    }

    // --- plant states ---

    @Test
    fun `watered today on the last day is in neither watering list and is counted`() {
        val plan = plan(listOf(plant(interval = 3)), listOf(water(1, day(0))))

        assertTrue(plan.water.isEmpty() && plan.checkTheSoil.isEmpty())
        assertEquals(1, plan.wateredTodayCount)
        assertEquals(listOf(1L), plan.mayRunDry.ids())
        assertEquals(listOf(day(3)), plan.whenBack.map { it.dueDate })
    }

    @Test
    fun `watered today in the preview is not excluded`() {
        val today = day(-2)

        val plan = plan(listOf(plant(interval = 2)), listOf(water(1, today)), today = today)

        assertEquals(listOf(1L), plan.water.ids())
        assertEquals(0, plan.wateredTodayCount)
    }

    @Test
    fun `rescheduled today on the last day is left out, with its real date on return`() {
        val rescheduled = plant(interval = 7).copy(
            wateringDueDateOverride = millis(day(5)),
            wateringDueDateOverrideMadeAt = millis(day(0))
        )

        val plan = plan(listOf(rescheduled), listOf(water(1, day(-7))))

        assertTrue(plan.water.isEmpty() && plan.checkTheSoil.isEmpty())
        assertEquals(listOf(day(5)), plan.whenBack.map { it.dueDate })
    }

    @Test
    fun `rescheduled today to the last day itself, it is not assumed watered on return`() {
        val rescheduled = plant(1).copy(
            wateringDueDateOverride = millis(day(0)),
            wateringDueDateOverrideMadeAt = millis(day(0))
        )
        val logs = listOf(water(1, day(-13)), water(2, day(-20)))

        val plan = plan(listOf(rescheduled, plant(2, 20)), logs)

        assertEquals(listOf(2L), plan.water.ids())
        assertEquals(listOf(1L), plan.whenBack.ids())
        assertEquals(listOf(day(0)), plan.whenBack.map { it.dueDate })
    }

    @Test
    fun `a never watered plant is under water, dated today`() {
        val today = day(-4)

        val plan = plan(listOf(plant()), today = today)

        assertEquals(listOf(today), plan.water.map { it.dueDate })
        assertTrue(plan.hold.isEmpty() && plan.checkTheSoil.isEmpty())
    }

    @Test
    fun `a dormant cadence follows the queue but is never a soil check or dry`() {
        val dormant = plant(interval = 2).copy(
            dormancyStartMonth = 7,
            dormancyEndMonth = 7,
            dormantWateringIntervalDays = 7
        )

        val plan = plan(listOf(dormant), listOf(water(1, day(-8))))

        assertEquals(listOf(1L), plan.water.ids())
        assertFalse(plan.water.single().mayRunDry)
        assertTrue(plan.checkTheSoil.isEmpty() && plan.mayRunDry.isEmpty())
        assertEquals(listOf(day(7)), plan.whenBack.map { it.dueDate })
    }

    @Test
    fun `suspended, unscheduled, hidden and archived plants are listed nowhere`() {
        val plants = listOf(
            plant(1).copy(dormancyStartMonth = 7, dormancyEndMonth = 7),
            plant(2, interval = null),
            plant(3).copy(hiddenAt = 1L),
            plant(4).copy(archivedAt = 1L)
        )

        val plan = plan(plants, plants.map { water(it.id, day(-20)) })

        assertTrue(plan.water.isEmpty() && plan.checkTheSoil.isEmpty())
        assertTrue(plan.mayRunDry.isEmpty() && plan.whenBack.isEmpty())
    }

    @Test
    fun `a liquid fertilizer plant is listed once, for watering`() {
        val liquid = plant().copy(useLiquidFertilizer = true, fertilizingIntervalDays = 10)

        val plan = plan(listOf(liquid), listOf(water(1, day(-10))))

        assertEquals(listOf(1L), plan.water.ids())
    }

    @Test
    fun `a group is ordered by due date, then name, then id`() {
        val plants = listOf(plant(1, name = "b"), plant(2, name = "A"), plant(3, name = "z"), plant(4, name = "a"))
        val logs = listOf(water(1, day(-10)), water(2, day(-10)), water(3, day(-12)), water(4, day(-10)))

        val plan = plan(plants, logs)

        assertEquals(listOf(3L, 2L, 4L, 1L), plan.water.ids())
    }

    // --- DST ---

    @Test
    fun `the soil check counts calendar days across the autumn clock change`() {
        // Berlin falls back on 2026-10-25: watered at 23:30 seven calendar days before L is under seven days of millis.
        val last = LocalDate.of(2026, 10, 28)

        val plan = plan(listOf(plant()), listOf(water(1, last.minusDays(7), 23, 30)), last = last, today = last)

        assertEquals(listOf(last.plusDays(3)), plan.checkTheSoil.map { it.dueDate })
    }

    // --- trip setup rules ---

    private fun trip(id: Long, createdAt: Long, wateredBy: WateredBy, every: Int? = null) = AwayPeriod(
        id = id,
        firstDay = lastDay,
        lastDay = lastDay,
        visitEveryDays = every,
        createdAt = createdAt,
        wateredBy = wateredBy
    )

    @Test
    fun `a new trip takes the choice of the newest one, else nobody`() {
        assertEquals(WateredBy.NOBODY, defaultWateredBy(emptyList()))
        assertEquals(
            WateredBy.SITTER,
            defaultWateredBy(listOf(trip(2, 5, WateredBy.NOBODY), trip(1, 9, WateredBy.SITTER)))
        )
        assertEquals(
            WateredBy.NOBODY,
            defaultWateredBy(listOf(trip(2, 5, WateredBy.NOBODY), trip(1, 5, WateredBy.SITTER)))
        )
    }

    @Test
    fun `editing preselects the trip's own choice, not the one a new trip would get`() {
        val trips = listOf(trip(1, 1, WateredBy.NOBODY), trip(2, 9, WateredBy.SITTER))

        assertEquals(WateredBy.NOBODY, preselectedWateredBy(trips, editingId = 1))
        assertEquals(WateredBy.SITTER, preselectedWateredBy(trips, editingId = null))
    }

    @Test
    fun `a switch to nobody takes only the planned visits from today on`() {
        fun visit(id: Long, offset: Long, state: SitterVisitState) =
            SitterVisit(id = id, awayPeriodId = 1, day = day(offset), state = state)
        val visits = listOf(
            visit(1, -1, SitterVisitState.PLANNED),
            visit(2, 0, SitterVisitState.PLANNED),
            visit(3, 2, SitterVisitState.PLANNED),
            visit(4, 0, SitterVisitState.CONFIRMED),
            visit(5, 3, SitterVisitState.DID_NOT_HAPPEN)
        )

        assertEquals(listOf(2L, 3L), visitsCancelledByNobody(visits, day(0)).map { it.id })
    }

    @Test
    fun `the rhythm step follows a new sitter trip or a first switch back`() {
        assertTrue(opensSitterRhythm(null, WateredBy.SITTER))
        assertFalse(opensSitterRhythm(null, WateredBy.NOBODY))
        assertTrue(opensSitterRhythm(trip(1, 1, WateredBy.NOBODY), WateredBy.SITTER))
        assertFalse(opensSitterRhythm(trip(1, 1, WateredBy.NOBODY, every = 7), WateredBy.SITTER))
        assertFalse(opensSitterRhythm(trip(1, 1, WateredBy.SITTER), WateredBy.SITTER))
    }
}
