package com.yapt.planttracker.ui.screens.away

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasScrollToNodeAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isToggleable
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.yapt.planttracker.domain.away.NobodyTripPhase
import com.yapt.planttracker.domain.model.Plant
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.time.LocalDate

@RunWith(AndroidJUnit4::class)
class TripPlanContentTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    private val today = LocalDate.now()
    private val toggled = mutableListOf<Long>()
    private val opened = mutableListOf<Long>()
    private var logCalls = 0

    private fun row(id: Long, name: String, ticked: Boolean = false, mayRunDry: Boolean = false) = TripPlanRow(
        plant = Plant(id = id, name = name, createdAt = 0L, updatedAt = 0L),
        dueDate = today,
        mayRunDry = mayRunDry,
        ticked = ticked
    )

    private fun state(
        phase: NobodyTripPhase,
        water: List<TripPlanRow> = listOf(row(1, "Basil", ticked = true)),
        check: List<TripPlanRow> = listOf(row(2, "Cactus")),
        dry: List<TripPlanRow> = emptyList(),
        whenBack: List<TripPlanRow> = emptyList()
    ) = TripPlanUiState.Ready(
        today = today,
        phase = phase,
        lastDayAtHome = today.plusDays(if (phase == NobodyTripPhase.PREVIEW) 3 else 0),
        lastDay = today.plusDays(10),
        water = water,
        checkTheSoil = check,
        mayRunDry = dry,
        whenBack = whenBack
    )

    private fun setContent(state: TripPlanUiState.Ready) {
        composeTestRule.setContent {
            TripPlanContent(
                state,
                onToggle = { toggled += it },
                onLog = { logCalls++ },
                onOpenPlant = { opened += it }
            )
        }
    }

    private fun scrollTo(text: String) =
        composeTestRule.onNode(hasScrollToNodeAction()).performScrollToNode(hasText(text, substring = true))

    @Test
    fun onTheLastDayWaterIsTickedAndLoggable() {
        setContent(state(NobodyTripPhase.LAST_DAY))

        composeTestRule.onNodeWithText("Water today · 1").assertIsDisplayed()
        composeTestRule.onNode(isToggleable() and hasContentDescription("Basil")).assertIsOn()
        composeTestRule.onNode(isToggleable() and hasContentDescription("Cactus")).assertIsOff()
        composeTestRule.onNodeWithText("Water only if the soil is dry.").assertIsDisplayed()
        composeTestRule.onNodeWithText("Log 1 as watered").performClick()

        assertEquals(1, logCalls)
    }

    @Test
    fun aPreviewIsReadOnlyAndSaysWhenLoggingOpens() {
        setContent(state(NobodyTripPhase.PREVIEW))

        composeTestRule.onNodeWithText("on your last day at home", substring = true).assertIsDisplayed()
        composeTestRule.onNodeWithText("Water by your last day · 1").assertIsDisplayed()
        composeTestRule.onNode(isToggleable()).assertDoesNotExist()
        composeTestRule.onNodeWithText("as watered", substring = true).assertDoesNotExist()
        composeTestRule.onNodeWithText("Basil").performClick()

        assertEquals(listOf(1L), opened)
    }

    @Test
    fun aPlantThatMayRunDryIsTaggedInAnotherGroupButNotUnderItsOwnHeader() {
        setContent(
            state(
                NobodyTripPhase.LAST_DAY,
                water = listOf(row(1, "Basil", ticked = true, mayRunDry = true)),
                check = emptyList(),
                dry = listOf(row(3, "Fern", mayRunDry = true))
            )
        )

        composeTestRule.onNode(hasText("Basil") and hasText("May run dry")).assertIsDisplayed()
        scrollTo("Fern")
        composeTestRule.onNodeWithText("May run dry · 1").assertIsDisplayed()
        composeTestRule.onNode(hasText("Fern") and hasText("May run dry")).assertDoesNotExist()
    }

    @Test
    fun emptyListsSaySo() {
        setContent(state(NobodyTripPhase.LAST_DAY, water = emptyList(), check = emptyList()))

        composeTestRule.onNodeWithText("Nothing to water before you leave.").assertIsDisplayed()
        composeTestRule.onNodeWithText("Nothing is due by", substring = true).assertIsDisplayed()
        composeTestRule.onNodeWithText("as watered", substring = true).assertDoesNotExist()
    }

    @Test
    fun duringTheTripOnlyTheReturnListShows() {
        setContent(
            state(NobodyTripPhase.AWAY, water = emptyList(), check = emptyList(), whenBack = listOf(row(1, "Basil")))
        )

        composeTestRule.onNodeWithText("When you're back").assertIsDisplayed()
        composeTestRule.onNodeWithText("Before you leave").assertDoesNotExist()
        composeTestRule.onNodeWithText("Basil").assertIsDisplayed()
        composeTestRule.onNode(isToggleable()).assertDoesNotExist()
    }
}
