package com.moneybalancer.app

import java.time.YearMonth
import com.moneybalancer.app.ui.components.monthName
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isSelectable
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeDown
import androidx.compose.ui.test.swipeLeft
import com.moneybalancer.app.logic.tripName
import java.time.LocalDateTime
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Uses the real activity and database, the way a person would. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w393dp-h873dp-440dpi")
class AppFlowTest {
    @get:Rule val rule = createAndroidComposeRule<MainActivity>()

    private fun waitFor(text: String) =
        rule.waitUntil(30_000) { rule.onAllNodes(hasText(text)).fetchSemanticsNodes().isNotEmpty() }

    private fun waitForHome() =
        rule.waitUntil(30_000) { rule.onAllNodes(hasContentDescription("Add entry")).fetchSemanticsNodes().isNotEmpty() }

    private fun tab(name: String) = rule.onNode(hasContentDescription(name) and isSelectable()).performClick()

    private fun openAdd() {
        waitForHome()
        rule.onNodeWithContentDescription("Add entry").performClick()
    }

    /** Types everything on one line, the way a quick note would be. */
    private fun type(line: String) {
        openAdd()
        rule.onNode(hasText("What for?", substring = true)).performTextInput(line)
    }

    private fun openEntry(note: String) {
        // The list, not the sideways pages it is in.
        rule.onAllNodes(SemanticsMatcher.keyIsDefined(SemanticsProperties.VerticalScrollAxisRange)).let { all ->
        // The tabs beside the open one are built as well.
        all[all.fetchSemanticsNodes().indexOfFirst { it.boundsInRoot.width > 0f && it.positionInRoot.x == 0f }]
    }.performScrollToNode(hasText(note))
        rule.onNodeWithText(note).performClick()
    }

    @Test fun addsWithOneLineEditsAndDeletes() {
        type("allowance 5000")
        waitFor("Save in Allowance")
        rule.onNodeWithText("Save in Allowance").performClick()
        waitFor("+Rs.\u00A05,000")

        type("bus to campus 50.50")
        waitFor("Save in Transport")
        rule.onNodeWithText("Save in Transport").performClick()
        waitFor("Rs.\u00A050.50")

        openEntry("bus to campus")
        rule.onNodeWithContentDescription("Amount in rupees").performTextReplacement("100")
        rule.onNodeWithText("Save").performClick()
        waitFor("Rs.\u00A0100")

        rule.activityRule.scenario.recreate()
        waitFor("Rs.\u00A0100")

        openEntry("bus to campus")
        rule.onNodeWithContentDescription("Delete entry").performClick()
        rule.onNodeWithText("Delete").performClick()
        rule.waitUntil(30_000) { rule.onAllNodesWithText("bus to campus").fetchSemanticsNodes().isEmpty() }
    }

    @Test fun anAmountAndOneTapIsEnoughAndCanBeUndone() {
        openAdd()
        rule.onNodeWithContentDescription("Amount in rupees").performTextInput("250")
        rule.onNodeWithText("Food").performClick()
        waitFor("Rs.\u00A0250 saved, Food")
        waitFor("Spent in ${monthName(YearMonth.now())}")
        rule.onNodeWithText("Undo").performClick()
        waitFor("Add your first spending")
    }

    @Test fun aCorrectionIsRememberedAndExplained() {
        type("uber 400")
        waitFor("Save in Transport")
        rule.onNodeWithText("Food").performScrollTo().performClick() // a tap on a category saves
        waitFor("Rs.\u00A0400 saved, uber")
        type("300 Uber")
        waitFor("You used Food for “Uber” last time.")
    }

    @Test fun askingToSaveTooEarlySaysWhatIsMissing() {
        type("zzz")
        rule.onNodeWithText("Food").performScrollTo().performClick()
        rule.onNodeWithText("Enter an amount above zero").assertExists()
        rule.onNodeWithContentDescription("Close").performClick()
        rule.onNodeWithText("Keep editing").performClick()
        rule.onNodeWithText("zzz").assertExists()
        rule.onNodeWithContentDescription("Close").performClick()
        rule.onNodeWithText("Leave").performClick()
        waitFor("Add your first spending")
    }

    @Test fun settingsAreKept() {
        waitForHome()
        rule.onNodeWithContentDescription("Settings").performClick()
        rule.onNodeWithText("Theme").performScrollTo().performClick()
        rule.onNodeWithText("Dark").performClick()
        rule.activityRule.scenario.recreate()
        waitFor("Theme")
        rule.onNodeWithText("Dark").assertExists()
    }

    // At the phone's size, Robolectric never settles with a text field in a dialog, even a plain
    // Material one. The small default screen avoids that.
    @Config(qualifiers = "w320dp-h470dp-mdpi")
    @Test fun setsAndRemovesALimit() {
        waitForHome()
        tab("Budgets")
        rule.onNodeWithText("Food").performClick()
        rule.onNodeWithText("Limit per month").performTextInput("3000")
        rule.onNodeWithText("Save").performClick()
        waitFor("Rs.\u00A03,000 left")
        rule.onNodeWithText("Food").performClick()
        rule.onNodeWithText("Remove").performClick()
        rule.waitUntil(30_000) { rule.onAllNodesWithText("Rs.\u00A03,000 left").fetchSemanticsNodes().isEmpty() }
    }

    /** Pulls the open page down by [part] of the screen and lets go. */
    private fun pull(part: Float) = rule.onRoot().performTouchInput {
        swipeDown(startY = height * 0.3f, endY = height * (0.3f + part), durationMillis = 800)
    }

    @Test fun aPulledPageClosesAndAShortPullSpringsBack() {
        waitForHome()
        rule.onNodeWithContentDescription("Settings").performClick()
        waitFor("Daily reminder")
        pull(0.05f)
        rule.waitForIdle()
        rule.onNodeWithText("Daily reminder").assertIsDisplayed()
        pull(0.5f)
        rule.waitUntil(30_000) { rule.onAllNodesWithText("Daily reminder").fetchSemanticsNodes().isEmpty() }
        rule.onNodeWithContentDescription("Add entry").assertIsDisplayed()
    }

    @Test fun pullingAwayFromUnsavedWorkAsksFirst() {
        openAdd()
        rule.onNodeWithContentDescription("Amount in rupees").performTextInput("250")
        pull(0.5f)
        waitFor("Leave without saving?")
        rule.onNodeWithText("Keep editing").performClick()
        rule.onNodeWithText("250").assertIsDisplayed()

        rule.onNodeWithContentDescription("Close").performClick()
        waitFor("Leave without saving?")
        rule.onNodeWithText("Leave").performClick()
        waitFor("Add your first spending")
    }

    @Test fun swipingSidewaysChangesTheTab() {
        waitForHome()
        rule.onRoot().performTouchInput { swipeLeft() }
        waitFor("Coming off in the next 30 days")
        rule.waitForIdle()
        rule.onNodeWithText("Coming off in the next 30 days").assertIsDisplayed()
    }

    @Test fun aRoutineIsKeptAndListed() {
        waitForHome()
        tab("Routines")
        rule.onNodeWithText("Add a routine").performClick()
        rule.onNodeWithText("Save").performClick()
        waitFor("Enter an amount above zero")
        rule.onNodeWithContentDescription("Amount in rupees").performTextInput("2990")
        rule.onNode(hasText("What is it?", substring = true)).performTextInput("Wi-Fi")
        waitFor("Bills")
        rule.onNodeWithText("Save").performClick()
        waitFor("Next is Wi-Fi, tomorrow.")
    }

    @Test fun aKokoBuyTakesItsFirstRoundNow() {
        waitForHome()
        tab("Routines")
        rule.onNodeWithText("Add a Koko buy").performClick()
        rule.onNodeWithContentDescription("Amount in rupees").performTextInput("9000")
        rule.onNode(hasText("Shop or thing", substring = true)).performTextInput("Nolimit")
        rule.onNodeWithText("Save").performClick()
        waitFor("Rs.\u00A06,000 still to pay")
        tab("Home")
        waitFor("Spent in ${monthName(YearMonth.now())}")
        rule.onAllNodesWithText("Rs.\u00A03,000", substring = true).fetchSemanticsNodes().let { assertTrue(it.isNotEmpty()) }
    }

    @Test fun tappingTransportNamesTheTrip() {
        openAdd()
        rule.onNodeWithContentDescription("Amount in rupees").performTextInput("60")
        rule.onNodeWithText("Transport").performClick()
        waitFor("Rs.\u00A060 saved, " + tripName("Bus", LocalDateTime.now(), emptyList()))
    }
}
