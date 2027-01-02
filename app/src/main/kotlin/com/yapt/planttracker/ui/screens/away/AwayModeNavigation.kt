package com.yapt.planttracker.ui.screens.away

import java.time.LocalDate

/** Where the Away mode entry points (Settings section, Care banner) lead: the sitter screens and the trip plan. */
data class AwayModeNavigation(
    val onSitterRhythm: () -> Unit = {},
    val onBeforeYouLeave: () -> Unit = {},
    val onPlanVisit: () -> Unit = {},
    val onEditVisit: (day: LocalDate) -> Unit = {},
    val onTripPlan: () -> Unit = {}
)
