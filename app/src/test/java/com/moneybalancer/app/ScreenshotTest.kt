package com.moneybalancer.app

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTouchInput
import androidx.test.core.app.ApplicationProvider
import com.github.takahirom.roborazzi.captureRoboImage
import com.moneybalancer.app.logic.Receipt
import com.moneybalancer.app.logic.buildMonthReport
import com.moneybalancer.app.model.Budget
import com.moneybalancer.app.model.Category
import com.moneybalancer.app.model.Category.*
import com.moneybalancer.app.model.Txn
import com.moneybalancer.app.ui.MoneyAppUi
import com.moneybalancer.app.ui.lock.LockScreen
import com.moneybalancer.app.ui.scan.CameraScreen
import com.moneybalancer.app.ui.theme.MoneyTheme
import java.io.File
import java.time.LocalDate
import java.time.LocalTime
import java.time.YearMonth
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Draws each screen, at the size of a Redmi Note 11, to app/build/screens to be looked at. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w393dp-h873dp-440dpi")
class ScreenshotTest {
    @get:Rule val rule = createComposeRule()

    private val today = LocalDate.now()
    private var id = 0L
    private fun txn(rupees: Double, category: Category, note: String, daysAgo: Long, time: String?) =
        Txn(++id, (rupees * 100).toLong(), category, note, today.minusDays(daysAgo), time?.let(LocalTime::parse))

    private val txns = listOf(
        txn(12_000.0, STARTING_BALANCE, "", 40, null),
        txn(18_400.0, FOOD, "Meals", 33, "12:00"),
        txn(25_000.0, ALLOWANCE, "From home", 12, "09:00"),
        txn(7_500.0, RENT, "Boarding", 11, "10:00"),
        txn(1_450.0, EDUCATION, "Lab manual", 6, "14:20"),
        txn(2_640.0, GROCERIES, "Keells", 3, "18:42"),
        txn(1_190.0, PHONE, "Dialog data card", 3, "08:05"),
        txn(850.0, FOOD, "Chicken kottu", 1, "19:30"),
        txn(1_200.0, FUN, "Movie with friends", 1, "15:00"),
        txn(420.0, FOOD, "Lunch at canteen", 0, "12:40"),
        txn(72.5, TRANSPORT, "Bus to campus", 0, "07:55"),
    )
    private val budgets = listOf(
        Budget(FOOD, 6_000_00), Budget(GROCERIES, 3_000_00), Budget(FUN, 1_000_00), Budget(TRANSPORT, 1_500_00),
    )
    private fun state(list: List<Txn> = txns) = YearMonth.now().let {
        UiState(it, buildMonthReport(list, if (list.isEmpty()) emptyList() else budgets, it, today), list)
    }

    @Composable private fun App(state: UiState, scan: Scan = Scan.None) {
        val app = ApplicationProvider.getApplicationContext<MoneyApp>()
        MoneyTheme {
            Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
                MoneyAppUi(
                    state = state, scan = scan, added = null, settings = app.settings,
                    suggest = { note, type, receipt ->
                        if (receipt != null) app.sorter.suggestForBill(receipt.shop, receipt.allText.lines(), state.txns)
                        else app.sorter.suggest(note, type, state.txns)
                    },
                    photoFile = { File("") }, addRequested = false, onAddHandled = {}, onPhoto = {}, onEndScan = {},
                    onAddedSeen = {}, onMonth = {}, onSave = {}, onDelete = {}, onSetBudget = { _, _ -> },
                )
            }
        }
    }

    private fun waitFor(text: String) = rule.waitUntil(30_000) {
        rule.onAllNodes(hasText(text, substring = true)).fetchSemanticsNodes().isNotEmpty()
    }

    private fun shoot(name: String) = rule.onRoot().captureRoboImage("build/screens/$name.png")

    private fun allTabs(prefix: String) {
        rule.setContent { App(state()) }
        shoot("$prefix-home")
        rule.onNodeWithText("Budgets").performClick(); shoot("$prefix-budgets")
        rule.onNodeWithText("Summary").performClick(); shoot("$prefix-summary")
    }

    @Test fun light() = allTabs("light")

    @Test @Config(qualifiers = "+night") fun dark() = allTabs("dark")

    @Test @Config(fontScale = 1.6f, qualifiers = "w360dp-h740dp-xhdpi") fun smallPhoneBigText() = allTabs("big")

    @Test fun empty() { rule.setContent { App(state(emptyList())) }; shoot("empty-home") }

    @Test fun pastMonth() {
        rule.setContent { App(YearMonth.now().minusMonths(1).let { UiState(it, buildMonthReport(txns, budgets, it, today), txns) }) }
        shoot("past-home")
        rule.onNodeWithText("Summary").performClick(); shoot("past-summary")
    }

    @Test fun newEntry() {
        rule.setContent { App(state()) }
        rule.onNodeWithText("Add entry").performClick()
        shoot("add-empty")
        rule.onNodeWithContentDescription("Amount in rupees").performTextInput("1450")
        shoot("add-amount")
        rule.onNode(hasText("What for?", substring = true)).performTextInput("momos with friends")
        waitFor("Looks like")
        shoot("add-typed")
    }

    @Test fun edit() {
        rule.setContent { App(state()) }
        rule.onNode(SemanticsMatcher.keyIsDefined(SemanticsProperties.VerticalScrollAxisRange)).performScrollToNode(hasText("Bus to campus"))
        rule.onNodeWithText("Bus to campus").performClick()
        shoot("edit")
    }

    /** Frames of a tile stretching into its page, then of a finger pulling the page back down. */
    @Test fun stretching() {
        rule.setContent { App(state()) }
        rule.onNode(SemanticsMatcher.keyIsDefined(SemanticsProperties.VerticalScrollAxisRange)).performScrollToNode(hasText("Bus to campus"))
        rule.waitForIdle()
        rule.mainClock.autoAdvance = false
        rule.onNodeWithText("Bus to campus").performClick()
        rule.mainClock.advanceTimeBy(80)
        for (frame in 1..5) { rule.mainClock.advanceTimeBy(32); shoot("stretch-$frame") }
        rule.mainClock.advanceTimeBy(1_000)
        rule.onRoot().performTouchInput { down(Offset(centerX, height * 0.3f)) }
        for (step in 1..4) {
            rule.onRoot().performTouchInput { moveBy(Offset(0f, height * 0.1f)) }
            rule.mainClock.advanceTimeBy(160)
            shoot("pull-$step")
        }
        rule.onRoot().performTouchInput { up() }
        rule.mainClock.autoAdvance = true
    }

    @Test fun settingsLight() {
        rule.setContent { App(state()) }
        rule.onNodeWithContentDescription("Settings").performClick()
        shoot("settings")
    }

    @Test @Config(qualifiers = "+night") fun settingsAndAddDark() {
        rule.setContent { App(state()) }
        rule.onNodeWithContentDescription("Settings").performClick()
        shoot("settings-dark")
        rule.onNodeWithContentDescription("Back").performClick()
        rule.onNodeWithText("Add entry").performClick()
        shoot("add-dark")
    }

    @Test fun lockScreen() { rule.setContent { MoneyTheme { LockScreen {} } }; shoot("lock") }

    @Test fun cameraPermission() { rule.setContent { MoneyTheme { CameraScreen({ File("") }, {}, {}) } }; shoot("camera-ask") }

    private val bill = Receipt(
        1_400_00, "NET TOTAL 1,400.00", true, today.minusDays(1), LocalTime.of(18, 42), "Cargills Food City", "",
    )

    @Test fun scanned() { rule.setContent { App(state(), Scan.Read(bill)) }; waitFor("usually Groceries"); shoot("scan-good") }

    @Test @Config(qualifiers = "+night") fun scannedUnsure() {
        rule.setContent {
            App(state(), Scan.Read(bill.copy(amountIsTotal = false, date = null, time = null, shop = null, allText = "pen book")))
        }
        shoot("scan-unsure-dark")
    }
}
