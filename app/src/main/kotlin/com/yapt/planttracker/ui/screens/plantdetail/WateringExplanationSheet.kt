package com.yapt.planttracker.ui.screens.plantdetail

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.yapt.planttracker.R
import com.yapt.planttracker.domain.model.WateringAdjustment
import com.yapt.planttracker.domain.model.WateringScheduleMode
import com.yapt.planttracker.domain.schedule.DormancyWindow
import com.yapt.planttracker.domain.schedule.WateringExplanation
import com.yapt.planttracker.ui.util.labelRes
import com.yapt.planttracker.ui.util.relativeDateText
import com.yapt.planttracker.util.DateUtils

/**
 * "How the next watering is calculated", formerly "Why this date?" (#572, #1038) — every row is a
 * stored value or a single multiplication from [WateringExplanation], never re-derived here.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WateringExplanationSheet(explanation: WateringExplanation, onDismiss: () -> Unit) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = explanation.hasDormancyWindow)
    ) {
        val scrollModifier = if (explanation.hasDormancyWindow) {
            Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState())
        } else {
            Modifier
        }
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .then(scrollModifier)
                .testTag("watering_explanation_sheet")
                .padding(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 24.dp)
        ) {
            Text(stringResource(R.string.watering_explanation_title), style = MaterialTheme.typography.titleMedium)
            Spacer(Modifier.height(16.dp))

            WateringExplanationIntervalRows(explanation)
            if (explanation.hasNormalWateringSchedule) {
                WateringExplanationAdaptiveSection(explanation)
            }
        }
    }
}

@Composable
private fun WateringExplanationIntervalRows(explanation: WateringExplanation) {
    ExplanationRow(
        label = stringResource(R.string.watering_explanation_next_watering),
        value = if (explanation.wateringScheduleMode == WateringScheduleMode.DORMANT_SUSPENDED) {
            stringResource(R.string.watering_explanation_dormant)
        } else {
            explanation.nextWateringDueAt?.let { DateUtils.formatDate(it) } ?: "—"
        }
    )

    if (explanation.wateringScheduleMode == WateringScheduleMode.DORMANT_CADENCE) {
        val weeks = DormancyWindow.wateringIntervalWeeks(explanation.dormantWateringIntervalDays) ?: return
        ExplanationRow(
            label = stringResource(R.string.watering_explanation_dormant_schedule),
            value = pluralStringResource(R.plurals.dormant_watering_every_weeks, weeks, weeks)
        )
        if (explanation.hasNormalWateringSchedule) {
            Text(
                text = stringResource(R.string.watering_explanation_growing_season_schedule),
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 12.dp)
            )
        }
    }

    explanation.rescheduleDeltaDays?.takeUnless {
        explanation.wateringScheduleMode == WateringScheduleMode.DORMANT_SUSPENDED
    }?.let { delta ->
        ExplanationRow(
            label = pluralStringResource(R.plurals.watering_reschedule_delta_days, delta, delta),
            value = ""
        )
    }

    if (explanation.hasNormalWateringSchedule) WateringExplanationNormalSchedule(explanation)

    HorizontalDivider(modifier = Modifier.padding(vertical = 12.dp))

    if (explanation.wateringScheduleMode != WateringScheduleMode.DORMANT_SUSPENDED &&
        explanation.wateringScheduleMode != WateringScheduleMode.DORMANT_CADENCE
    ) {
        ExplanationRow(
            label = pluralStringResource(
                R.plurals.watering_explanation_effective_interval,
                explanation.effectiveIntervalDays,
                explanation.effectiveIntervalDays
            ),
            value = ""
        )
    }

    ExplanationRow(
        label = stringResource(R.string.watering_explanation_last_watered),
        value = explanation.lastWateredAt?.let { relativeDateText(it) }
            ?: stringResource(R.string.water_label_never_watered)
    )
}

@Composable
private fun WateringExplanationNormalSchedule(explanation: WateringExplanation) {
    ExplanationRow(
        label = stringResource(R.string.watering_explanation_base_interval),
        value = pluralStringResource(
            R.plurals.insight_interval_days,
            explanation.baseIntervalDays,
            explanation.baseIntervalDays
        ),
        caption = pluralStringResource(
            R.plurals.watering_explanation_learned_from,
            explanation.waterLogCount,
            explanation.waterLogCount
        )
    )
    explanation.season?.let { season ->
        ExplanationRow(
            label = stringResource(season.band.labelRes()),
            value = stringResource(R.string.watering_explanation_multiplier, season.multiplier)
        )
    }
}

@Composable
private fun WateringExplanationAdaptiveSection(explanation: WateringExplanation) {
    Spacer(Modifier.height(8.dp))
    Text(
        text = stringResource(R.string.watering_explanation_confidence),
        style = MaterialTheme.typography.bodyMedium
    )
    Row(
        modifier = Modifier.testTag("watering_confidence_row"),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        ConfidenceDots(filled = explanation.confidenceScore)
        Text(
            text = stringResource(explanation.confidenceLevel.labelRes()),
            style = MaterialTheme.typography.bodyMedium
        )
    }

    Spacer(Modifier.height(16.dp))
    Text(
        text = stringResource(R.string.watering_explanation_recent_adjustments),
        style = MaterialTheme.typography.titleSmall
    )
    Spacer(Modifier.height(4.dp))
    if (explanation.recentAdjustments.isEmpty()) {
        Text(
            text = stringResource(R.string.watering_explanation_no_adjustments),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    } else {
        explanation.recentAdjustments.forEach { adjustment -> AdjustmentRow(adjustment) }
    }
}

@Composable
private fun ExplanationRow(label: String, value: String, caption: String? = null) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.Top
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(text = label, style = MaterialTheme.typography.bodyMedium)
            caption?.let {
                Text(
                    text = it,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
        if (value.isNotEmpty()) {
            Text(text = value, style = MaterialTheme.typography.bodyMedium)
        }
    }
}

@Composable
private fun AdjustmentRow(adjustment: WateringAdjustment) {
    val change = if (adjustment.beforeIntervalDays == adjustment.afterIntervalDays) {
        stringResource(R.string.watering_explanation_adjustment_unchanged)
    } else {
        stringResource(
            R.string.watering_explanation_adjustment_change,
            adjustment.beforeIntervalDays,
            adjustment.afterIntervalDays
        )
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Column {
            Text(text = relativeDateText(adjustment.triggeredAt), style = MaterialTheme.typography.bodySmall)
            Text(text = stringResource(adjustment.trigger.labelRes()), style = MaterialTheme.typography.bodyMedium)
        }
        Text(text = change, style = MaterialTheme.typography.bodyMedium)
    }
}

private const val CONFIDENCE_DOT_COUNT = 5

/** Decorative dots — [filled] carries no accessible content of its own; the caller's label Text does (#420). */
@Composable
private fun ConfidenceDots(filled: Int) {
    val filledColor = MaterialTheme.colorScheme.primary
    val emptyColor = MaterialTheme.colorScheme.outlineVariant
    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        repeat(CONFIDENCE_DOT_COUNT) { index ->
            val color = if (index < filled) filledColor else emptyColor
            Box(
                modifier = Modifier
                    .size(10.dp)
                    .background(color, CircleShape)
            )
        }
    }
}
