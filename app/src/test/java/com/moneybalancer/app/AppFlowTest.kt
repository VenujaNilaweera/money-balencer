package com.moneybalancer.app

import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasText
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

    private fun openAdd() {
        waitFor("Add entry")
        rule.onNodeWithText("Add entry").performClick()
    }

    /** Types everything on one line, the way a quick note would be. */
    private fun type(line: String) {
        openAdd()
        rule.onNode(hasText("What for?", substring = true)).performTextInput(line)
    }

    private fun openEntry(note: String) {
        // The list, not the sideways pages it is in.
        rule.onNode(SemanticsMatcher.keyIsDefined(SemanticsProperties.VerticalScrollAxisRange)).performScrollToNode(hasText(note))
        rule.onNodeWithText(note).performClick()
    }

    @Test fun addsWithOneLineEditsAndDeletes() {
        type("allowance 5000")
        waitFor("Save in Allowance")
        rule.onNodeWithText("Save in Allowance").performClick()
        waitFor("+Rs. 5,000")

        type("bus to campus 50.50")
        waitFor("Save in Transport")
        rule.onNodeWithText("Save in Transport").performClick()
        waitFor("Rs. 4,949.50 more came in than went out")

        openEntry("bus to campus")
        rule.onNodeWithContentDescription("Amount in rupees").performTextReplacement("100")
        rule.onNodeWithText("Save").performClick()
        waitFor("Rs. 4,900 more came in than went out")

        rule.activityRule.scenario.recreate()
        waitFor("Rs. 4,900 more came in than went out")

        openEntry("bus to campus")
        rule.onNodeWithContentDescription("Delete entry").performClick()
        rule.onNodeWithText("Delete").performClick()
        rule.waitUntil(30_000) { rule.onAllNodesWithText("bus to campus").fetchSemanticsNodes().isEmpty() }
    }

    @Test fun anAmountAndOneTapIsEnoughAndCanBeUndone() {
        openAdd()
        rule.onNodeWithContentDescription("Amount in rupees").performTextInput("250")
        rule.onNodeWithText("Food").performClick()
        waitFor("Rs. 250 saved in Food")
        waitFor("Spent more than you added, by")
        rule.onNodeWithText("Undo").performClick()
        waitFor("Start with what you have")
    }

    @Test fun aCorrectionIsRememberedAndExplained() {
        type("uber 400")
        waitFor("Save in Transport")
        rule.onNodeWithText("Food").performScrollTo().performClick() // a tap on a category saves
        waitFor("Rs. 400 saved in Food")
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
        waitFor("Start with what you have")
    }

    @Test fun settingsAreKept() {
        waitFor("Add entry")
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
        waitFor("Budgets")
        rule.onNodeWithText("Budgets").performClick()
        rule.onNodeWithText("Food").performClick()
        rule.onNodeWithText("Limit per month").performTextInput("3000")
        rule.onNodeWithText("Save limit").performClick()
        waitFor("Rs. 3,000 left")
        rule.onNodeWithText("Food").performClick()
        rule.onNodeWithText("Remove").performClick()
        rule.waitUntil(30_000) { rule.onAllNodesWithText("Rs. 3,000 left").fetchSemanticsNodes().isEmpty() }
    }

    /** Pulls the open page down by [part] of the screen and lets go. */
    private fun pull(part: Float) = rule.onRoot().performTouchInput {
        swipeDown(startY = height * 0.3f, endY = height * (0.3f + part), durationMillis = 800)
    }

    @Test fun aPulledPageClosesAndAShortPullSpringsBack() {
        waitFor("Add entry")
        rule.onNodeWithContentDescription("Settings").performClick()
        waitFor("Daily reminder")
        pull(0.05f)
        rule.waitForIdle()
        rule.onNodeWithText("Daily reminder").assertIsDisplayed()
        pull(0.5f)
        rule.waitUntil(30_000) { rule.onAllNodesWithText("Daily reminder").fetchSemanticsNodes().isEmpty() }
        rule.onNodeWithText("Add entry").assertIsDisplayed()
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
        waitFor("Start with what you have")
    }

    @Test fun swipingSidewaysChangesTheTab() {
        waitFor("Add entry")
        rule.onRoot().performTouchInput { swipeLeft() }
        waitFor("Monthly limits")
        rule.waitForIdle()
        rule.onNodeWithText("Monthly limits").assertIsDisplayed()
    }
}
