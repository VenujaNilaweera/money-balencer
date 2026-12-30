package com.moneybalancer.app

import android.content.Context
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.click
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeUp
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import com.moneybalancer.app.logic.QuickButton
import com.moneybalancer.app.model.Category
import com.moneybalancer.app.settings.AppSettings
import com.moneybalancer.app.ui.components.Sheet
import com.moneybalancer.app.ui.feel.FeelsTouch
import com.moneybalancer.app.ui.feel.LocalFeel
import com.moneybalancer.app.ui.feel.SHORTEST_BUZZ
import com.moneybalancer.app.ui.feel.Touch
import com.moneybalancer.app.ui.feel.buzzes
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class FeelTest {
    @get:Rule val rule = createComposeRule()

    @Test fun everyBuzzIsLongEnoughToBeFelt() = Touch.entries.forEach { touch ->
        listOf(0.6f, 1f).forEach { scale ->
            assertTrue("$touch", buzzes(touch, scale).filterIndexed { i, _ -> i % 2 == 1 }.all { it >= SHORTEST_BUZZ })
        }
    }

    @Test fun everyTapIsFeltOnceAndScrollingIsQuiet() {
        val felt = mutableListOf<Touch>()
        val feel: (Touch) -> Unit = { felt += it }
        rule.setContent {
            FeelsTouch(feel) {
                Column(Modifier.verticalScroll(rememberScrollState())) {
                    val own = LocalFeel.current
                    Text("plain", Modifier.clickable {})
                    Text("own", Modifier.clickable { own(Touch.SAVED) })
                    Text("nothing here")
                    Text("tall", Modifier.height(4000.dp))
                }
            }
        }
        rule.onNodeWithText("plain").performClick()
        assertEquals(listOf(Touch.TAP), felt)
        rule.onNodeWithText("own").performClick()
        assertEquals(listOf(Touch.TAP, Touch.SAVED), felt)
        rule.onNodeWithText("nothing here").performClick()
        rule.onRoot().performTouchInput { swipeUp() }
        assertEquals(listOf(Touch.TAP, Touch.SAVED), felt)
    }

    @Test fun aTapOutsideClosesASheetAndOneInsideIsFelt() {
        val felt = mutableListOf<Touch>()
        val feel: (Touch) -> Unit = { felt += it }
        var closed = 0
        rule.setContent { FeelsTouch(feel) { Sheet({ closed++ }) { Text("inside", Modifier.clickable {}) } } }
        rule.onNodeWithText("inside").performClick()
        assertEquals(listOf(Touch.TAP) to 0, felt to closed)
        rule.onNodeWithContentDescription("Close sheet").performTouchInput { click(Offset(centerX, 40f)) }
        rule.waitForIdle()
        assertEquals(1, closed)
    }

    @Test fun gymLeavesTheQuickButtonsOnce() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val gym = QuickButton("Gym", Category.HEALTH)
        val tea = QuickButton("Tea", Category.FOOD)
        val prefs = context.getSharedPreferences("settings", Context.MODE_PRIVATE)
        AppSettings(context).chooseButtons(listOf(tea, gym))
        prefs.edit().remove("gymMoved").commit()
        assertEquals(listOf(tea), AppSettings(context).quickButtons)
        // Someone who puts it back keeps it.
        AppSettings(context).chooseButtons(listOf(tea, gym))
        assertEquals(listOf(tea, gym), AppSettings(context).quickButtons)
    }
}
