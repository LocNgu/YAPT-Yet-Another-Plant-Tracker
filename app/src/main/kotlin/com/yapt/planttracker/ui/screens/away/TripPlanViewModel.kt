package com.yapt.planttracker.ui.screens.away

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.yapt.planttracker.data.repository.AwayPeriodRepository
import com.yapt.planttracker.data.repository.CareLogRepository
import com.yapt.planttracker.data.repository.PlantRepository
import com.yapt.planttracker.domain.away.AwayPeriods
import com.yapt.planttracker.domain.away.NobodyTripPhase
import com.yapt.planttracker.domain.away.NobodyTripPlanInput
import com.yapt.planttracker.domain.away.NobodyTripPlanner
import com.yapt.planttracker.domain.away.NobodyTripPlant
import com.yapt.planttracker.domain.model.AwayPeriod
import com.yapt.planttracker.domain.model.CareLog
import com.yapt.planttracker.domain.model.CareType
import com.yapt.planttracker.domain.model.Plant
import com.yapt.planttracker.domain.model.WateredBy
import com.yapt.planttracker.domain.schedule.Hemisphere
import com.yapt.planttracker.domain.schedule.SeasonalWatering
import com.yapt.planttracker.domain.schedule.seasonalAmplitudeFlow
import com.yapt.planttracker.domain.usecase.QuickLogUseCase
import com.yapt.planttracker.util.dayChangeTicker
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.time.LocalDate

/** [ticked] only matters in the Water and Check the soil lists on the last day at home. */
data class TripPlanRow(
    val plant: Plant,
    val dueDate: LocalDate,
    val mayRunDry: Boolean = false,
    val ticked: Boolean = false
)

sealed interface TripPlanUiState {
    data object Loading : TripPlanUiState

    /** No current or upcoming trip that nobody waters. */
    data object NotAvailable : TripPlanUiState

    data class Ready(
        val today: LocalDate,
        val phase: NobodyTripPhase,
        val lastDayAtHome: LocalDate,
        val lastDay: LocalDate,
        val hold: List<TripPlanRow> = emptyList(),
        val water: List<TripPlanRow> = emptyList(),
        val checkTheSoil: List<TripPlanRow> = emptyList(),
        val mayRunDry: List<TripPlanRow> = emptyList(),
        val whenBack: List<TripPlanRow> = emptyList(),
        val wateredTodayCount: Int = 0
    ) : TripPlanUiState {
        val tickedPlants: List<Plant>
            get() = if (phase == NobodyTripPhase.LAST_DAY) {
                (water + checkTheSoil).filter { it.ticked }.map { it.plant }
            } else {
                emptyList()
            }
    }
}

/**
 * The plan for a trip nobody waters (product ADR-0094), from [NobodyTripPlanner]. Only the last day at home can
 * log anything, in one tap through [QuickLogUseCase.bulkLog].
 */
@Suppress("LongParameterList")
class TripPlanViewModel(
    repository: AwayPeriodRepository,
    plantRepository: PlantRepository,
    careLogRepository: CareLogRepository,
    private val quickLogUseCase: QuickLogUseCase,
    seasonalAmplitude: Flow<Double>,
    dayChange: Flow<LocalDate> = dayChangeTicker(),
    hemisphere: () -> Hemisphere = SeasonalWatering::currentHemisphere
) : ViewModel() {

    private data class Inputs(
        val trips: List<AwayPeriod>,
        val plants: List<Plant>,
        val logs: List<CareLog>,
        val amplitude: Double,
        val today: LocalDate
    )

    private val ticks = MutableStateFlow<Map<Long, Boolean>>(emptyMap())
    private val _events = MutableSharedFlow<BeforeYouLeaveEvent>(extraBufferCapacity = 1)
    val events: SharedFlow<BeforeYouLeaveEvent> = _events.asSharedFlow()
    private val logLock = Mutex()

    val uiState: StateFlow<TripPlanUiState> = combine(
        combine(
            repository.observeAll(),
            plantRepository.getAllPlants(),
            careLogRepository.getAllLogs(),
            seasonalAmplitude,
            dayChange
        ) { trips, plants, logs, amplitude, today -> Inputs(trips, plants, logs, amplitude, today) },
        ticks
    ) { inputs, overrides -> stateOf(inputs, overrides, hemisphere()) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), TripPlanUiState.Loading)

    fun toggle(plantId: Long) {
        val ready = (uiState.value as? TripPlanUiState.Ready)
            ?.takeIf { it.phase == NobodyTripPhase.LAST_DAY } ?: return
        val current = (ready.water + ready.checkTheSoil).firstOrNull { it.plant.id == plantId } ?: return
        ticks.update { it + (plantId to !current.ticked) }
    }

    /** Logs today's watering for the ticked plants; does nothing unless it is still the last day at home. */
    fun logTicked(): Job = viewModelScope.launch {
        logLock.withLock {
            val ready = uiState.value as? TripPlanUiState.Ready ?: return@withLock
            val plants = ready.tickedPlants
            if (plants.isEmpty()) return@withLock
            val result = quickLogUseCase.bulkLog(plants, CareType.WATER)
            ticks.value = emptyMap()
            _events.tryEmit(BeforeYouLeaveEvent.Logged(result.loggedCount, result.skippedCount))
        }
    }

    private fun stateOf(inputs: Inputs, overrides: Map<Long, Boolean>, hemisphere: Hemisphere): TripPlanUiState {
        val trip = AwayPeriods.currentOrUpcoming(inputs.trips, inputs.today)
            ?.takeIf { it.wateredBy == WateredBy.NOBODY }
            ?: return TripPlanUiState.NotAvailable
        val plan = NobodyTripPlanner.plan(
            NobodyTripPlanInput(
                plants = inputs.plants,
                careLogs = inputs.logs,
                today = inputs.today,
                trip = trip,
                seasonalAmplitude = inputs.amplitude,
                hemisphere = hemisphere
            )
        )
        fun rows(plants: List<NobodyTripPlant>, tickedByDefault: Boolean = false) = plants.map {
            TripPlanRow(it.plant, it.dueDate, it.mayRunDry, overrides[it.plant.id] ?: tickedByDefault)
        }
        return TripPlanUiState.Ready(
            today = inputs.today,
            phase = plan.phase,
            lastDayAtHome = plan.lastDayAtHome,
            lastDay = trip.lastDay,
            hold = rows(plan.hold),
            water = rows(plan.water, tickedByDefault = true),
            checkTheSoil = rows(plan.checkTheSoil),
            mayRunDry = rows(plan.mayRunDry),
            whenBack = rows(plan.whenBack),
            wateredTodayCount = plan.wateredTodayCount
        )
    }

    class Factory(
        private val repository: AwayPeriodRepository,
        private val plantRepository: PlantRepository,
        private val careLogRepository: CareLogRepository,
        private val quickLogUseCase: QuickLogUseCase,
        private val dataStore: DataStore<Preferences>
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T = TripPlanViewModel(
            repository,
            plantRepository,
            careLogRepository,
            quickLogUseCase,
            dataStore.seasonalAmplitudeFlow()
        ) as T
    }

    private companion object {
        const val STOP_TIMEOUT_MS = 5000L
    }
}
