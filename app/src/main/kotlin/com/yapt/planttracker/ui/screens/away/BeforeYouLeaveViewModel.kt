package com.yapt.planttracker.ui.screens.away

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.yapt.planttracker.data.repository.AwayPeriodRepository
import com.yapt.planttracker.data.repository.CareLogRepository
import com.yapt.planttracker.data.repository.PlantRepository
import com.yapt.planttracker.domain.away.AwayTripStatus
import com.yapt.planttracker.domain.away.BeforeYouLeave
import com.yapt.planttracker.domain.away.BeforeYouLeaveInput
import com.yapt.planttracker.domain.away.SitterRhythm
import com.yapt.planttracker.domain.away.WateringDue
import com.yapt.planttracker.domain.away.awayTripStatus
import com.yapt.planttracker.domain.away.canOpenBeforeYouLeave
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

data class BeforeYouLeaveRow(val plant: Plant, val dueDate: LocalDate, val ticked: Boolean)

/** A plant to hold for the last day at home: read-only, so it has no tick. */
data class BeforeYouLeaveHoldRow(val plant: Plant, val dueDate: LocalDate)

sealed interface BeforeYouLeaveUiState {
    data object Loading : BeforeYouLeaveUiState

    /** No trip, a trip more than `AWAY_BANNER_LEAD_DAYS` days out, or a trip that has started. */
    data object NotAvailable : BeforeYouLeaveUiState

    /**
     * The days before the last day at home (product ADR-0076): only the plants to hold until [lastDayAtHome],
     * read-only. Nothing here can be ticked or logged.
     */
    data class LeadIn(
        val today: LocalDate,
        val lastDayAtHome: LocalDate,
        val holds: List<BeforeYouLeaveHoldRow>
    ) : BeforeYouLeaveUiState

    data class Ready(
        val today: LocalDate,
        val firstVisit: LocalDate,
        val waterToday: List<BeforeYouLeaveRow>,
        val checkTheSoil: List<BeforeYouLeaveRow>,
        val canWaitCount: Int,
        /** Plants already watered today, in neither list (#1018). */
        val wateredTodayCount: Int
    ) : BeforeYouLeaveUiState {
        val tickedPlants: List<Plant>
            get() = (waterToday + checkTheSoil).filter { it.ticked }.map { it.plant }
    }
}

sealed interface BeforeYouLeaveEvent {
    /** [skipped] plants already had a watering today (the same-day duplicate guard). */
    data class Logged(val logged: Int, val skipped: Int) : BeforeYouLeaveEvent
}

/**
 * Before you leave (product ADR-0065, product ADR-0076) is available from `AWAY_BANNER_LEAD_DAYS` days before a trip
 * until the day before it starts ([canOpenBeforeYouLeave], dates only). Before the last day at home it is the
 * read-only [BeforeYouLeaveUiState.LeadIn] hold list ([BeforeYouLeave.holds]); nothing in it writes anything.
 *
 * On the last day at home, [BeforeYouLeaveUiState.Ready]: the plants due strictly before halfway to the first visit
 * (ticked) and those due from halfway up to it (unticked), from [BeforeYouLeave.plan]. Check the soil also lists
 * plants that would otherwise come due during the trip and are about 70% through their interval. One tap logs the
 * ticked ones through [QuickLogUseCase.bulkLog], Plant List's bulk path: no reason prompt, and the duplicate-day
 * guard applies. The logs carry no feedback: an off-schedule one stays out of learning like "Just my timing", and
 * an on-schedule one is an ordinary nudge (product ADR-0076).
 */
@Suppress("LongParameterList")
class BeforeYouLeaveViewModel(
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

    val uiState: StateFlow<BeforeYouLeaveUiState> = combine(
        combine(
            repository.observeAll(),
            plantRepository.getAllPlants(),
            careLogRepository.getAllLogs(),
            seasonalAmplitude,
            dayChange
        ) { trips, plants, logs, amplitude, today -> Inputs(trips, plants, logs, amplitude, today) },
        ticks
    ) { inputs, overrides -> stateOf(inputs, overrides, hemisphere()) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), BeforeYouLeaveUiState.Loading)

    fun toggle(plantId: Long) {
        val ready = uiState.value as? BeforeYouLeaveUiState.Ready ?: return
        val current = (ready.waterToday + ready.checkTheSoil).firstOrNull { it.plant.id == plantId } ?: return
        ticks.update { it + (plantId to !current.ticked) }
    }

    /** Logs today's watering for the ticked plants in one bulk call. */
    fun logTicked(): Job = viewModelScope.launch {
        logLock.withLock {
            val ready = uiState.value as? BeforeYouLeaveUiState.Ready ?: return@withLock
            val plants = ready.tickedPlants
            if (plants.isEmpty()) return@withLock
            val result = quickLogUseCase.bulkLog(plants, CareType.WATER)
            ticks.value = emptyMap()
            _events.tryEmit(BeforeYouLeaveEvent.Logged(result.loggedCount, result.skippedCount))
        }
    }

    private fun stateOf(
        inputs: Inputs,
        overrides: Map<Long, Boolean>,
        hemisphere: Hemisphere
    ): BeforeYouLeaveUiState {
        val status = awayTripStatus(inputs.trips, inputs.today)
        val trip = (status as? AwayTripStatus.Upcoming)?.trip
        // A trip nobody waters has its own plan (product ADR-0094); this screen speaks of the sitter.
        if (trip == null || trip.wateredBy == WateredBy.NOBODY || !status.canOpenBeforeYouLeave(inputs.today)) {
            return BeforeYouLeaveUiState.NotAvailable
        }
        val input = BeforeYouLeaveInput(
            plants = inputs.plants,
            careLogs = inputs.logs,
            today = inputs.today,
            visitEveryDays = trip.visitEveryDays,
            seasonalAmplitude = inputs.amplitude,
            hemisphere = hemisphere,
            tripFirstDay = trip.firstDay,
            tripLastDay = trip.lastDay
        )
        val lastDayAtHome = SitterRhythm.lastDayAtHome(trip.firstDay)
        return if (inputs.today < lastDayAtHome) leadIn(input, lastDayAtHome) else ready(input, overrides)
    }

    private fun leadIn(input: BeforeYouLeaveInput, lastDayAtHome: LocalDate) = BeforeYouLeaveUiState.LeadIn(
        today = input.today,
        lastDayAtHome = lastDayAtHome,
        holds = BeforeYouLeave.holds(input).map { BeforeYouLeaveHoldRow(it.plant, it.dueDate) }
    )

    private fun ready(input: BeforeYouLeaveInput, overrides: Map<Long, Boolean>): BeforeYouLeaveUiState.Ready {
        val plan = BeforeYouLeave.plan(input)
        fun rows(dues: List<WateringDue>, default: Boolean) =
            dues.map { BeforeYouLeaveRow(it.plant, it.dueDate, overrides[it.plant.id] ?: default) }
        return BeforeYouLeaveUiState.Ready(
            today = input.today,
            firstVisit = plan.firstVisit,
            waterToday = rows(plan.waterToday, default = true),
            checkTheSoil = rows(plan.checkTheSoil, default = false),
            canWaitCount = plan.canWaitCount,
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
        override fun <T : ViewModel> create(modelClass: Class<T>): T = BeforeYouLeaveViewModel(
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
