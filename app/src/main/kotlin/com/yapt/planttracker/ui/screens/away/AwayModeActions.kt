package com.yapt.planttracker.ui.screens.away

import com.yapt.planttracker.domain.away.opensSitterRhythm
import com.yapt.planttracker.domain.model.WateredBy
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import java.time.LocalDate

internal data class AwayModeActions(
    val onSave: (firstDay: LocalDate, lastDay: LocalDate, editingId: Long?, wateredBy: WateredBy) -> Unit,
    val onCancelTrip: () -> Unit,
    val onImBack: () -> Unit,
    val onDeleteVisit: (visitId: Long) -> Unit = {}
)

internal fun awayModeActions(
    state: AwayModeUiState,
    viewModel: AwayModeViewModel,
    scope: CoroutineScope,
    onSitterRhythm: () -> Unit
) = AwayModeActions(
    onSave = { first, last, editingId, wateredBy ->
        val previous = state.periods.firstOrNull { it.id == editingId }
        val saved = viewModel.saveTrip(first, last, editingId, wateredBy)
        // The rhythm step follows the save, once it is stored, so the screen never opens on "no trip".
        if (opensSitterRhythm(previous, wateredBy)) {
            scope.launch {
                saved.join()
                onSitterRhythm()
            }
        }
    },
    onCancelTrip = { viewModel.cancelTrip() },
    onImBack = { viewModel.imBack() },
    onDeleteVisit = { id -> viewModel.deleteVisit(id) }
)
