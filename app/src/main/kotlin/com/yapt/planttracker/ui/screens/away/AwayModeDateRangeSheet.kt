package com.yapt.planttracker.ui.screens.away

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.DateRangePicker
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDateRangePickerState
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.yapt.planttracker.R
import com.yapt.planttracker.domain.away.AwayPeriodValidation
import com.yapt.planttracker.domain.away.AwayPeriods
import com.yapt.planttracker.domain.away.defaultWateredBy
import com.yapt.planttracker.domain.model.WateredBy
import com.yapt.planttracker.ui.util.labelRes
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset

internal const val AWAY_DATE_RANGE_SHEET_TEST_TAG = "away_mode_date_range_sheet"

/**
 * Material3's date pickers hand dates back as UTC-midnight-encoded millis, not as instants in the local
 * zone, so a plain `toLocalDate()` would land a day off west or east of UTC (same trap as `CareDatePicker.kt`).
 */
internal fun LocalDate.toDatePickerMillis(): Long = atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()

internal fun Long.datePickerMillisToLocalDate(): LocalDate =
    Instant.ofEpochMilli(this).atZone(ZoneOffset.UTC).toLocalDate()

/**
 * Plan or edit a trip. [editingId] is the trip being edited (null when planning); [initialRange] preselects
 * the picker. The picker accepts any date so each invalid range can say why it is invalid (slice 1's
 * [AwayPeriods.validate]); Save stays disabled until the range is valid.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun AwayModeDateRangeSheet(
    state: AwayModeUiState,
    editingId: Long?,
    initialRange: Pair<LocalDate, LocalDate>?,
    onDismiss: () -> Unit,
    onSave: (firstDay: LocalDate, lastDay: LocalDate, wateredBy: WateredBy) -> Unit
) {
    var wateredBy by rememberSaveable {
        mutableStateOf(
            state.periods.firstOrNull { it.id == editingId }?.wateredBy ?: defaultWateredBy(state.periods)
        )
    }
    val pickerState = rememberDateRangePickerState(
        initialSelectedStartDateMillis = initialRange?.first?.toDatePickerMillis(),
        initialSelectedEndDateMillis = initialRange?.second?.toDatePickerMillis(),
        initialDisplayedMonthMillis = (initialRange?.first ?: state.today).toDatePickerMillis()
    )
    val firstDay = pickerState.selectedStartDateMillis?.datePickerMillisToLocalDate()
    val lastDay = pickerState.selectedEndDateMillis?.datePickerMillisToLocalDate() ?: firstDay
    val validation = if (firstDay != null && lastDay != null) {
        AwayPeriods.validate(firstDay, lastDay, state.today, state.periods, editingId)
    } else {
        null
    }
    val context = LocalContext.current

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        modifier = Modifier.testTag(AWAY_DATE_RANGE_SHEET_TEST_TAG)
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            DateRangePicker(state = pickerState, modifier = Modifier.weight(1f))
            WateredByChoice(selected = wateredBy, onSelect = { wateredBy = it })
            if (validation != null && validation != AwayPeriodValidation.Valid) {
                Text(
                    text = context.awayValidationText(validation, state.today),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.error,
                    modifier = Modifier
                        .padding(horizontal = 24.dp, vertical = 8.dp)
                        .semantics { liveRegion = LiveRegionMode.Polite }
                )
            }
            SheetActions(
                canSave = validation == AwayPeriodValidation.Valid,
                onDismiss = onDismiss,
                onSave = { if (firstDay != null && lastDay != null) onSave(firstDay, lastDay, wateredBy) }
            )
        }
    }
}

@Composable
private fun SheetActions(canSave: Boolean, onDismiss: () -> Unit, onSave: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 16.dp, end = 16.dp, bottom = 16.dp),
        horizontalArrangement = Arrangement.End
    ) {
        TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) }
        Spacer(Modifier.width(8.dp))
        TextButton(
            onClick = {
                onSave()
                onDismiss()
            },
            enabled = canSave
        ) { Text(stringResource(R.string.away_sheet_save)) }
    }
}

@Composable
private fun WateredByChoice(selected: WateredBy, onSelect: (WateredBy) -> Unit) {
    Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp).selectableGroup()) {
        Text(
            text = stringResource(R.string.away_watered_by_title),
            style = MaterialTheme.typography.titleSmall,
            modifier = Modifier.padding(horizontal = 8.dp).semantics { heading() }
        )
        Row(modifier = Modifier.fillMaxWidth()) {
            WateredBy.entries.forEach { option ->
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .selectable(
                            selected = option == selected,
                            role = Role.RadioButton,
                            onClick = { onSelect(option) }
                        )
                        .padding(horizontal = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    RadioButton(selected = option == selected, onClick = null)
                    Spacer(Modifier.width(8.dp))
                    Text(stringResource(option.labelRes()), style = MaterialTheme.typography.bodyLarge)
                }
            }
        }
    }
}
