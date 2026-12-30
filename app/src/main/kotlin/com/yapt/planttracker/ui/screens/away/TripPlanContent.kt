package com.yapt.planttracker.ui.screens.away

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.yapt.planttracker.R
import com.yapt.planttracker.domain.away.NobodyTripPhase
import com.yapt.planttracker.ui.components.CareGroupHeader
import com.yapt.planttracker.ui.components.PlantDueRow

/** One collapsible group before leaving. [tickable] rows have a checkbox; the others only open the plant. */
private data class TripPlanSection(
    @StringRes val title: Int,
    val hint: String?,
    val rows: List<TripPlanRow>,
    val tickable: Boolean = false,
    /** The "May run dry" section says it in its header, so only the other groups tag their rows. */
    val tagsDryRows: Boolean = true
)

private class TripPlanRowActions(
    val dryTag: String,
    val onToggle: (Long) -> Unit,
    val onOpenPlant: (Long) -> Unit
)

@Composable
internal fun TripPlanContent(
    state: TripPlanUiState.Ready,
    onToggle: (plantId: Long) -> Unit,
    onLog: () -> Unit,
    onOpenPlant: (plantId: Long) -> Unit = {},
    contentPadding: PaddingValues = PaddingValues()
) {
    val onLastDay = state.phase == NobodyTripPhase.LAST_DAY
    Column(modifier = Modifier.fillMaxSize().padding(contentPadding)) {
        TripPlanList(state, onToggle, onOpenPlant, Modifier.weight(1f))
        if (onLastDay && (state.water.isNotEmpty() || state.checkTheSoil.isNotEmpty())) {
            val tickedCount = state.tickedPlants.size
            Button(
                onClick = onLog,
                enabled = tickedCount > 0,
                modifier = Modifier.fillMaxWidth().padding(16.dp)
            ) { Text(pluralStringResource(R.plurals.before_leave_log_action, tickedCount, tickedCount)) }
        }
    }
}

@Composable
private fun TripPlanList(
    state: TripPlanUiState.Ready,
    onToggle: (plantId: Long) -> Unit,
    onOpenPlant: (plantId: Long) -> Unit,
    modifier: Modifier = Modifier
) {
    var collapsed by rememberSaveable { mutableStateOf(emptySet<Int>()) }
    val beforeLeaving = state.phase != NobodyTripPhase.AWAY
    val sections = if (beforeLeaving) beforeLeavingSections(state) else emptyList()
    val actions = TripPlanRowActions(stringResource(R.string.trip_plan_may_run_dry), onToggle, onOpenPlant)
    val preview = stringResource(R.string.trip_plan_preview, awayDayText(state.lastDayAtHome, state.today))
    val nothingBack = stringResource(R.string.trip_plan_nothing_back, awayDayText(state.lastDay, state.today))

    LazyColumn(
        modifier = modifier,
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        if (beforeLeaving) {
            partHeading(R.string.trip_plan_before_heading)
            if (state.phase == NobodyTripPhase.PREVIEW) item(key = "preview") { BodyText(preview) }
            if (state.hold.isEmpty() && state.water.isEmpty() && state.checkTheSoil.isEmpty()) {
                item(key = "nothing-before") { BodyText(stringResource(R.string.trip_plan_nothing_before)) }
            }
            sections.forEach { section ->
                tripPlanSection(
                    section = section,
                    collapsed = section.title in collapsed,
                    onToggleSection = { collapsed = collapsed.toggledSection(section.title) },
                    actions = actions
                )
            }
            wateredTodayLine(state.wateredTodayCount)
        }
        partHeading(R.string.trip_plan_back_heading)
        if (state.whenBack.isEmpty()) {
            item(key = "nothing-back") { BodyText(nothingBack) }
        }
        items(state.whenBack, key = { "back-${it.plant.id}" }) { row ->
            PlantDueRow(plant = row.plant, dueDate = row.dueDate, onOpen = { onOpenPlant(row.plant.id) })
        }
    }
}

private fun Set<Int>.toggledSection(key: Int): Set<Int> = if (key in this) this - key else this + key

@Composable
private fun beforeLeavingSections(state: TripPlanUiState.Ready): List<TripPlanSection> {
    val onLastDay = state.phase == NobodyTripPhase.LAST_DAY
    val lastDay = awayDayText(state.lastDayAtHome, state.today)
    return listOf(
        TripPlanSection(
            title = R.string.before_leave_hold_title,
            hint = stringResource(R.string.before_leave_hold_hint, lastDay),
            rows = state.hold
        ),
        TripPlanSection(
            title = if (onLastDay) R.string.before_leave_water_today else R.string.trip_plan_water_by_last_day,
            hint = null,
            rows = state.water,
            tickable = onLastDay
        ),
        TripPlanSection(
            title = R.string.before_leave_check_soil,
            hint = stringResource(R.string.trip_plan_check_soil_hint),
            rows = state.checkTheSoil,
            tickable = onLastDay
        ),
        TripPlanSection(
            title = R.string.trip_plan_may_run_dry,
            hint = stringResource(R.string.trip_plan_may_run_dry_hint),
            rows = state.mayRunDry,
            tagsDryRows = false
        )
    )
}

@Composable
private fun BodyText(text: String) {
    Text(text = text, style = MaterialTheme.typography.bodyMedium)
}

private fun LazyListScope.partHeading(@StringRes title: Int) {
    item(key = "part-$title") {
        Text(
            text = stringResource(title),
            style = MaterialTheme.typography.titleLarge,
            modifier = Modifier.padding(top = 8.dp).semantics { heading() }
        )
    }
}

private fun LazyListScope.wateredTodayLine(count: Int) {
    if (count == 0) return
    item(key = "watered-today") {
        BodyText(pluralStringResource(R.plurals.before_leave_watered_today, count, count))
    }
}

private fun LazyListScope.tripPlanSection(
    section: TripPlanSection,
    collapsed: Boolean,
    onToggleSection: () -> Unit,
    actions: TripPlanRowActions
) {
    if (section.rows.isEmpty()) return
    item(key = "header-${section.title}") {
        Column {
            CareGroupHeader(
                title = stringResource(section.title),
                plantCount = section.rows.size,
                collapsed = collapsed,
                onToggle = onToggleSection
            )
            section.hint?.let {
                Text(
                    text = it,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
    if (collapsed) return
    items(section.rows, key = { "${section.title}-${it.plant.id}" }) { row ->
        PlantDueRow(
            plant = row.plant,
            dueDate = row.dueDate,
            checked = if (section.tickable) row.ticked else null,
            onCheckedChange = { actions.onToggle(row.plant.id) },
            onOpen = { actions.onOpenPlant(row.plant.id) },
            tag = actions.dryTag.takeIf { section.tagsDryRows && row.mayRunDry }
        )
    }
}
