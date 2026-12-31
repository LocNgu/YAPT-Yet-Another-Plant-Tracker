package com.yapt.planttracker.ui.screens.away

import com.yapt.planttracker.domain.away.NobodyTripPhase
import com.yapt.planttracker.domain.model.WateredBy
import com.yapt.planttracker.util.MainDispatcherRule
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.time.LocalDate

/** The trip plan for a trip nobody waters (#1079, product ADR-0094). */
@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
class TripPlanViewModelTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private lateinit var fixture: SitterFlowFixture

    @Before
    fun setUp() {
        fixture = SitterFlowFixture()
    }

    @After
    fun tearDown() = fixture.close()

    private fun TestScope.viewModel(
        dayChange: Flow<LocalDate> = flowOf(fixture.today)
    ): TripPlanViewModel {
        val vm = TripPlanViewModel(
            fixture.awayRepo,
            fixture.plantRepo,
            fixture.careLogRepo,
            fixture.useCase,
            seasonalAmplitude = flowOf(0.0),
            dayChange = dayChange
        )
        backgroundScope.launch(mainDispatcherRule.testDispatcher) { vm.uiState.collect {} }
        return vm
    }

    private fun TripPlanViewModel.ready() = uiState.value as TripPlanUiState.Ready

    private suspend fun addNobodyTrip(startsIn: Long, days: Long = 14) = fixture.addTrip(
        fixture.today.plusDays(startsIn),
        fixture.today.plusDays(startsIn + days - 1),
        wateredBy = WateredBy.NOBODY
    )

    @Test
    fun `without a trip there is no plan`() = runTest {
        assertEquals(TripPlanUiState.NotAvailable, viewModel().uiState.value)
    }

    @Test
    fun `a sitter trip has no trip plan`() = runTest {
        fixture.addTrip(fixture.today.plusDays(1), fixture.today.plusDays(10))

        assertEquals(TripPlanUiState.NotAvailable, viewModel().uiState.value)
    }

    @Test
    fun `on the last day one tap logs exactly the ticked plants`() = runTest {
        val today = fixture.today
        addNobodyTrip(startsIn = 1)
        val due = fixture.addPlant("Due", interval = 10, lastWatered = today.minusDays(10))
        val soil = fixture.addPlant("Soil", interval = 10, lastWatered = today.minusDays(7))
        val vm = viewModel()
        val events = mutableListOf<BeforeYouLeaveEvent>()
        backgroundScope.launch(mainDispatcherRule.testDispatcher) { vm.events.collect { events += it } }
        assertEquals(NobodyTripPhase.LAST_DAY, vm.ready().phase)
        assertEquals(listOf(true), vm.ready().water.map { it.ticked })
        assertEquals(listOf(false), vm.ready().checkTheSoil.map { it.ticked })

        vm.logTicked().join()

        assertEquals(2, fixture.waterLogs(due.id).size)
        assertEquals(1, fixture.waterLogs(soil.id).size)
        assertEquals(listOf(BeforeYouLeaveEvent.Logged(logged = 1, skipped = 0)), events)
        assertTrue(vm.ready().water.isEmpty())
        assertEquals(1, vm.ready().wateredTodayCount)
    }

    @Test
    fun `a preview cannot tick or log`() = runTest {
        val today = fixture.today
        addNobodyTrip(startsIn = 5)
        val due = fixture.addPlant("Due", interval = 10, lastWatered = today.minusDays(10))
        val vm = viewModel()

        vm.toggle(due.id)
        vm.logTicked().join()

        assertEquals(NobodyTripPhase.PREVIEW, vm.ready().phase)
        assertEquals(listOf("Due"), vm.ready().water.map { it.plant.name })
        assertTrue(vm.ready().tickedPlants.isEmpty())
        assertEquals(1, fixture.waterLogs(due.id).size)
    }

    @Test
    fun `once the last day is over nothing is logged and only the return list is left`() = runTest {
        val today = fixture.today
        addNobodyTrip(startsIn = 1)
        val due = fixture.addPlant("Due", interval = 10, lastWatered = today.minusDays(10))
        val days = MutableSharedFlow<LocalDate>(replay = 1)
        days.emit(today)
        val vm = viewModel(days)
        assertEquals(1, vm.ready().tickedPlants.size)

        days.emit(today.plusDays(1))
        vm.logTicked().join()

        assertEquals(NobodyTripPhase.AWAY, vm.ready().phase)
        assertTrue(vm.ready().water.isEmpty())
        assertEquals(listOf("Due"), vm.ready().whenBack.map { it.plant.name })
        assertEquals(1, fixture.waterLogs(due.id).size)
    }
}
