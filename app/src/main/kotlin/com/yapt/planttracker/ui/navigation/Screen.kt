package com.yapt.planttracker.ui.navigation

import com.yapt.planttracker.ui.screens.plantdetail.PlantDetailTab
import java.time.LocalDate

sealed class Screen(val route: String) {
    object PlantList : Screen("plant_list?restoreMessage={restoreMessage}") {
        const val CARED_TODAY_DEEP_LINK_ID = -2L

        fun createRoute(restoreMessage: String? = null) =
            if (restoreMessage != null) {
                "plant_list?restoreMessage=$restoreMessage"
            } else {
                "plant_list"
            }
    }
    object AddPlant : Screen("add_plant")

    /** Add Plant opened from Propagate's "New plant" offer: prefilled and linked to [parentId] (#960). */
    object AddPropagatedPlant : Screen("add_propagated_plant/{parentId}") {
        const val PARENT_ARG = "parentId"

        fun createRoute(parentId: Long) = "add_propagated_plant/$parentId"
    }
    object Settings : Screen("settings")

    object EditPlant : Screen("edit_plant/{plantId}") {
        fun createRoute(plantId: Long) = "edit_plant/$plantId"
    }

    object PlantDetail : Screen("plant_detail/{plantId}?tab={tab}") {
        const val TAB_ARG = "tab"

        fun createRoute(plantId: Long, tab: PlantDetailTab? = null) =
            if (tab != null) "plant_detail/$plantId?tab=${tab.name}" else "plant_detail/$plantId"
    }

    object AddCareLog : Screen("add_care_log/{plantId}/{careLogId}") {
        fun createRoute(plantId: Long, careLogId: Long) = "add_care_log/$plantId/$careLogId"
    }

    object Graveyard : Screen("graveyard")

    object HiddenPlants : Screen("hidden_plants")

    object RepottingOverview : Screen("repotting_overview")

    object WateringOverview : Screen("watering_overview")

    object CollectionInsights : Screen("collection_insights")

    object SitterRhythm : Screen("sitter_rhythm")

    object BeforeYouLeave : Screen("before_you_leave")

    /** The plan for a trip nobody waters (product ADR-0091). */
    object TripPlan : Screen("trip_plan")

    object PlanSitterVisit : Screen("plan_sitter_visit?day={day}") {
        const val DAY_ARG = "day"
        const val NO_DAY = -1L

        fun createRoute(day: LocalDate? = null) =
            if (day != null) "plan_sitter_visit?day=${day.toEpochDay()}" else "plan_sitter_visit"
    }

    object Today : Screen("today") {
        /** Deep-link sentinel (alongside [PlantList.CARED_TODAY_DEEP_LINK_ID]): open the Care tab (#923). */
        const val CARE_DEEP_LINK_ID = -3L
    }

    object Calendar : Screen("calendar")
}
