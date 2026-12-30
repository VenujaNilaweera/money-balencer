package com.moneybalancer.app

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.click
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.isSelectable
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeUp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.SavedStateHandle
import androidx.test.core.app.ApplicationProvider
import com.github.takahirom.roborazzi.captureRoboImage
import com.moneybalancer.app.logic.KokoShot
import com.moneybalancer.app.logic.Receipt
import com.moneybalancer.app.logic.buildMonthReport
import com.moneybalancer.app.logic.usualToday
import com.moneybalancer.app.model.Account
import com.moneybalancer.app.model.AccountUse
import com.moneybalancer.app.model.BankMessage
import com.moneybalancer.app.model.Budget
import com.moneybalancer.app.model.Category
import com.moneybalancer.app.model.Category.*
import com.moneybalancer.app.model.Comparison
import com.moneybalancer.app.model.Cost
import com.moneybalancer.app.model.KokoRound
import com.moneybalancer.app.model.MessageState
import com.moneybalancer.app.model.Movement
import com.moneybalancer.app.model.Routine
import com.moneybalancer.app.model.SavedSum
import com.moneybalancer.app.model.Txn
import com.moneybalancer.app.model.TxnType
import com.moneybalancer.app.model.Warning
import com.moneybalancer.app.model.Way
import com.moneybalancer.app.ui.MoneyAppUi
import com.moneybalancer.app.ui.components.NameBadge
import com.moneybalancer.app.ui.components.monthName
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
        txn(7_500.0, BILLS, "Boarding", 11, "10:00"),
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

    private val routines = listOf(
        Routine(1, "Wi-Fi", 2_990_00, BILLS, today.plusDays(2)),
        Routine(2, "Claude", 6_100_00, BILLS, today.plusDays(9)),
        Routine(3, "Train season", 1_850_00, TRANSPORT, today.plusDays(4)),
    )
    private val rounds = listOf(1, 2, 3).map {
        KokoRound(it.toLong(), 7, "Nolimit", SHOPPING, it, 3_000_00, today.plusMonths(it - 1L).minusDays(3), it == 1)
    }

    private fun full() = state().copy(
        routines = routines, rounds = rounds,
        inbox = listOf(BankMessage("k", 1_250_00, false, "KEELLS SUPER", today, LocalTime.of(18, 5))),
    )

    @Composable private fun App(state: UiState, scan: Scan = Scan.None, opening: Int = 0) {
        val app = ApplicationProvider.getApplicationContext<MoneyApp>()
        val model = remember { MoneyViewModel(app, SavedStateHandle()) }
        val actions = remember {
            object : MoneyActions by model {
                override suspend fun suggest(note: String, type: TxnType?, receipt: Receipt?) =
                    if (receipt != null) app.sorter.suggestForBill(receipt.shop, receipt.allText.lines(), state.txns)
                    else app.sorter.suggest(note, type, state.txns)
            }
        }
        MoneyTheme {
            Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
                MoneyAppUi(state, scan, added = null, app.settings, actions, opening = opening)
            }
        }
    }

    private fun tab(name: String) = rule.onNode(hasContentDescription(name) and isSelectable()).performClick()
    private val list get() = rule.onAllNodes(SemanticsMatcher.keyIsDefined(SemanticsProperties.VerticalScrollAxisRange)).let { all ->
        // The tabs beside the open one are built as well, some of them later. The id stays when their number changes.
        val open = all.fetchSemanticsNodes().first { it.boundsInRoot.width > 0f && it.positionInRoot.x == 0f }.id
        rule.onNode(SemanticsMatcher("is the open list") { it.id == open })
    }

    private fun waitFor(text: String) = rule.waitUntil(30_000) {
        rule.onAllNodes(hasText(text, substring = true)).fetchSemanticsNodes().isNotEmpty()
    }

    private fun shoot(name: String) = rule.onRoot().captureRoboImage("build/screens/$name.png")

    private fun allTabs(prefix: String) {
        rule.setContent { App(full()) }
        shoot("$prefix-home")
        tab("Routines"); shoot("$prefix-routines")
        tab("Analyzer"); shoot("$prefix-analyzer")
        rule.onNodeWithContentDescription("Groceries, ", substring = true).performClick(); shoot("$prefix-analyzer-tapped")
        list.performTouchInput { swipeUp() }; shoot("$prefix-analyzer-2")
        rule.onNodeWithText("Plan ahead").performClick(); shoot("$prefix-plan")
        tab("Budgets"); shoot("$prefix-budgets")
    }

    /** Nine invented weeks, for the charts. */
    private fun weeks() = state(
        (0L..62).flatMap { ago ->
            listOfNotNull(
                txn(180.0 + ago * 37 % 260, FOOD, "Lunch", ago, "12:30"),
                if (ago % 7 < 5) txn(240.0, TRANSPORT, "Bus", ago, "07:30") else null,
                if (ago % 5 == 2L) txn(900.0 + ago * 71 % 800, GROCERIES, "Keells", ago, "18:30") else null,
                if (ago % 9 == 4L) txn(650.0 + ago * 13 % 500, FUN, "Movie", ago, "19:00") else null,
                if (ago % 30 == 10L) txn(2_990.0, BILLS, "Wi-Fi", ago, "09:00") else null,
            )
        } + txn(1_190.0, PHONE, "Dialog data card", 3, "08:05"),
    )

    /** The Analyzer's bars, on their own and next to the time before. */
    private fun charts(prefix: String) {
        rule.setContent { App(weeks()) }
        tab("Analyzer"); shoot("$prefix")
        fun show(text: String) {
            list.performScrollToNode(hasText(text, substring = true))
            // Out from under the tab bar.
            list.performTouchInput { down(center); repeat(8) { moveBy(Offset(0f, -height / 20f)) }; advanceEventTime(300); up() }
            rule.waitForIdle()
        }
        val monthTick = "Compare with ${monthName(YearMonth.now().minusMonths(1))}"
        show("Compare with last week"); shoot("$prefix-week")
        rule.onNodeWithText("Compare with last week").performClick(); rule.waitForIdle(); shoot("$prefix-week-compared")
        show(monthTick); rule.onNodeWithText(monthTick).performClick(); rule.waitForIdle(); shoot("$prefix-month-compared")
        rule.onAllNodes(hasContentDescription("8–14: ", substring = true)).onLast().performClick()
        show(monthTick); shoot("$prefix-month-tapped")
    }

    @Test fun chartsLight() = charts("charts")
    @Test @Config(qualifiers = "+night") fun chartsDark() = charts("charts-dark")
    @Test @Config(fontScale = 1.6f, qualifiers = "w360dp-h740dp-xhdpi") fun chartsBig() = charts("charts-big")

    /** Two days of an invented way to work. */
    private fun travels() = full().copy(
        txns = txns.filter { it.category != TRANSPORT } + (1L..2).flatMap {
            listOf(txn(60.0, TRANSPORT, "Bus to office", it, "07:10"), txn(45.0, TRANSPORT, "Bus to office", it, "07:50"), txn(50.0, TRANSPORT, "Bus home", it, "17:20"), txn(80.0, TRANSPORT, "Train home", it, "17:50"))
        },
        sums = listOf(SavedSum(3, "105{Bus to office} + 130{Way home} × 22"), SavedSum(2, "4200 ÷ 3", "Trip, each")),
        comparisons = listOf(Comparison(5, "Weekend trips", 8, listOf(Way("Bus", listOf(Cost("Bus", 90_00, 2, id = 1))), Way("Taxi", listOf(Cost("Taxi", 700_00, 1, id = 2)))))),
    )

    private fun calculator(prefix: String) {
        rule.setContent { App(travels()) }
        tab("Calculator"); shoot("$prefix-list")
        rule.onNodeWithText("Compare ways to travel").performClick(); rule.waitForIdle(); shoot("$prefix-new")
        fun chip(name: String) = rule.onAllNodesWithText(name).onLast()
        chip("Train season").performTouchInput { click() }
        rule.waitForIdle()
        // Held, dragged over the second way and let go there.
        rule.onAllNodesWithText("By the km")[0].performTouchInput { down(center); advanceEventTime(700); moveBy(Offset(10f, -40f)); moveBy(Offset(60f, -300f)) }
        rule.waitForIdle(); shoot("$prefix-dragging")
        rule.onAllNodesWithText("By the km")[0].performTouchInput { moveBy(Offset(0f, -60f)); up() }
        rule.waitForIdle(); shoot("$prefix-petrol")
        rule.onNodeWithText("Km a day, there and back").performScrollTo().performTextInput("24")
        rule.onNodeWithText("Km on one litre").performScrollTo().performTextInput("45")
        rule.onNodeWithText("Price of a litre").performScrollTo().performTextInput("300")
        rule.waitForIdle(); shoot("$prefix-filled")
        rule.onNodeWithText("Done").performScrollTo().performClick()
        rule.onNodeWithText("Days a month").performScrollTo(); rule.waitForIdle(); shoot("$prefix-result")
        rule.onNodeWithText("New way saves you").performScrollTo(); rule.waitForIdle(); shoot("$prefix-top")
        rule.onNodeWithContentDescription("Close").performClick()
        rule.onAllNodesWithText("Calculator").onLast().performClick(); rule.waitForIdle()
        rule.onNode(hasText("Bus to office") and hasClickAction()).performClick()
        rule.onNode(hasText("Bus home") and hasClickAction()).performScrollTo().performClick()
        rule.onNodeWithText("× 30 days").performClick()
        rule.onNodeWithContentDescription("Equals").performClick(); rule.waitForIdle(); shoot("$prefix-sum")
    }

    @Test fun calculatorLight() = calculator("calc")
    @Test @Config(qualifiers = "+night") fun calculatorDark() = calculator("calc-dark")
    @Test @Config(fontScale = 1.6f, qualifiers = "w360dp-h740dp-xhdpi") fun calculatorBig() = calculator("calc-big")

    @Test fun light() = allTabs("light")

    @Test @Config(qualifiers = "+night") fun dark() = allTabs("dark")

    @Test @Config(fontScale = 1.6f, qualifiers = "w360dp-h740dp-xhdpi") fun smallPhoneBigText() = allTabs("big")

    /** Someone who notes spending only, which is the usual way. */
    @Test fun spendingOnly() {
        val spending = txns.filter { it.category.type == TxnType.EXPENSE } + txn(9_200.0, FOOD, "Meals", 57, "12:00")
        rule.setContent { App(state(spending)) }
        shoot("spending-home")
        list.performTouchInput { swipeUp() }; shoot("spending-home-2")
        tab("Analyzer"); rule.onNodeWithText("Plan ahead").performClick(); shoot("spending-plan")
        repeat(2) { rule.onRoot().performTouchInput { swipeUp() } }; shoot("spending-plan-2")
        tab("Budgets"); shoot("spending-budgets")
    }

    @Test fun empty() { rule.setContent { App(state(emptyList())) }; shoot("empty-home") }

    @Test fun pastMonth() {
        rule.setContent { App(YearMonth.now().minusMonths(1).let { UiState(it, buildMonthReport(txns, budgets, it, today), txns) }) }
        shoot("past-home")
    }

    @Test fun newEntry() {
        rule.setContent { App(state()) }
        rule.onNodeWithContentDescription("Add entry").performClick()
        shoot("add-empty")
        rule.onNodeWithContentDescription("Amount in rupees").performTextInput("1450")
        shoot("add-amount")
        rule.onNode(hasText("What for?", substring = true)).performTextInput("momos with friends")
        waitFor("Looks like")
        shoot("add-typed")
    }

    @Test fun edit() {
        rule.setContent { App(state()) }
        list.performScrollToNode(hasText("Bus to campus"))
        rule.onNodeWithText("Bus to campus").performClick()
        shoot("edit")
    }

    /** Frames of a tile stretching into its page, then of a finger pulling the page back down. */
    @Test fun stretching() {
        rule.setContent { App(state()) }
        list.performScrollToNode(hasText("Bus to campus"))
        rule.waitForIdle()
        rule.mainClock.autoAdvance = false
        rule.onNodeWithText("Bus to campus").performClick()
        rule.mainClock.advanceTimeBy(80)
        for (frame in 1..7) { rule.mainClock.advanceTimeBy(48); shoot("stretch-$frame") }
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

    /** Halfway between two tabs, where the pill is stretched. */
    @Test fun barMidway() {
        rule.setContent { App(full()) }
        rule.waitForIdle()
        rule.mainClock.autoAdvance = false
        rule.onRoot().performTouchInput { down(Offset(width * 0.9f, height * 0.6f)) }
        repeat(5) { rule.onRoot().performTouchInput { moveBy(Offset(-width * 0.1f, 0f)) }; rule.mainClock.advanceTimeBy(32) }
        shoot("bar-midway")
        rule.onRoot().performTouchInput { up() }
        rule.mainClock.autoAdvance = true
    }

    @Test fun routineAndKoko() {
        rule.setContent { App(full()) }
        tab("Routines")
        rule.onNodeWithText("Wi-Fi").performClick(); shoot("routine")
        rule.onNodeWithContentDescription("Close").performClick()
        rule.onNodeWithText("Nolimit").performClick(); shoot("koko")
        rule.onNodeWithContentDescription("Close").performClick()
        rule.onNodeWithText("Add a Koko buy").performClick(); shoot("koko-new")
    }

    @Test fun kokoFromScreenshot() {
        val shot = KokoShot("Harbour Clothing", 8_970_00, listOf(0L, 30L, 60L).map(today::plusDays))
        rule.setContent { App(full(), Scan.Koko(shot)) }
        waitFor("Read from your screenshot")
        shoot("koko-read")
    }

    /** A page whose tile isn't on the screen comes up from the bottom edge. */
    @Test fun slidingUp() {
        var scan by mutableStateOf<Scan>(Scan.None)
        rule.setContent { App(full(), scan) }
        rule.mainClock.advanceTimeBy(1_000) // by now the hidden tabs are built too
        rule.waitForIdle()
        rule.mainClock.autoAdvance = false
        scan = Scan.Koko(KokoShot("Harbour Clothing", 8_970_00, null))
        rule.mainClock.advanceTimeBy(80)
        for (frame in 1..3) { rule.mainClock.advanceTimeBy(64); shoot("slide-$frame") }
        rule.mainClock.autoAdvance = true
    }

    @Test fun badges() {
        val names = listOf(
            "Koko", "Claude", "ChatGPT", "Gemini", "Netflix", "Spotify", "YouTube", "Prime Video", "Canva", "Adobe", "OneDrive", "Microsoft 365",
            "Notion", "LinkedIn", "Duolingo", "Dropbox", "Telegram", "PayPal", "Uber", "Uber Eats", "PickMe", "Daraz", "Dialog", "SLT Mobitel", "Hutch",
            "Airtel", "KFC", "Pizza Hut", "Domino's", "McDonald's", "BOC", "HNB", "Keells", "Cargills", "Gym", "Wi-Fi", "Phone bill", "Train season", "Petrol", "Bus",
        )
        rule.setContent {
            MoneyTheme {
                Surface(Modifier.fillMaxSize()) {
                    Column {
                        names.chunked(5).forEach { row ->
                            Row { row.forEach { name -> Column(Modifier.width(80.dp).padding(6.dp)) { NameBadge(name, BILLS); Text(name, maxLines = 1) } } }
                        }
                    }
                }
            }
        }
        shoot("badges")
    }

    @Test fun settingsLight() {
        rule.setContent { App(state()) }
        rule.onNodeWithContentDescription("Settings").performClick()
        shoot("settings")
        rule.onNodeWithText("Restore a backup").performScrollTo(); shoot("settings-2")
    }

    @Test @Config(qualifiers = "+night") fun settingsAndAddDark() {
        rule.setContent { App(state()) }
        rule.onNodeWithContentDescription("Settings").performClick()
        shoot("settings-dark")
        rule.onNodeWithContentDescription("Back").performClick()
        rule.onNodeWithContentDescription("Add entry").performClick()
        shoot("add-dark")
    }

    /** What is asked when the app is opened: a known shop, an unknown one, and the usual things. */
    private fun questions(prefix: String) {
        val at = LocalTime.of(0, 1)
        // The same three things on each of the last two weeks' days, so that the test works on any day.
        val usual = (1L..14).flatMap { ago ->
            listOf(txn(50.0, TRANSPORT, "Bus to office", ago, "00:01"), txn(350.0, FOOD, "Lunch", ago, null), txn(60.0, FOOD, "Tea", ago, "00:01"))
        }.map { if (it.time != null) it.copy(time = at) else it }
        var state by mutableStateOf(full().copy(inbox = listOf(
            BankMessage("a", 2_340_50, false, "Keells Super", today, LocalTime.of(18, 42)), BankMessage("b", 1_500_00, false, "Ceft Transfer", today, null),
        )))
        rule.setContent { App(state, opening = 1) }
        fun sheet(name: String) = rule.onAllNodes(isRoot()).onLast().captureRoboImage("build/screens/$prefix-$name.png")
        waitFor("Add to Groceries"); sheet("known")
        rule.onAllNodesWithText("Change").onLast().performClick(); waitFor("Your bank says"); shoot("$prefix-payment-form")
        rule.onNodeWithContentDescription("Close").performClick()
        state = state.copy(inbox = state.inbox.drop(1)); waitFor("Say what it was for"); sheet("unknown")
        state = state(usual)
        waitFor("Not today"); sheet("usual"); 
        ApplicationProvider.getApplicationContext<MoneyApp>().settings.usualSeen(usualToday(java.time.LocalDateTime.now(), usual))
        rule.waitForIdle(); shoot("$prefix-usual-card")
    }

    @Test fun questionsLight() = questions("ask")
    @Test @Config(qualifiers = "+night") fun questionsDark() = questions("ask-dark")
    @Test @Config(fontScale = 1.6f, qualifiers = "w360dp-h740dp-xhdpi") fun questionsBig() = questions("ask-big")

    /** Invented accounts, with money that moved between them. */
    private fun withAccounts(): UiState {
        val at = today.atTime(9, 12)
        fun move(kind: Movement, cents: Long, isIn: Boolean, place: String, account: String, daysAgo: Long, state: MessageState = MessageState.NOTED, fee: Long = 0) =
            BankMessage("$kind$cents$isIn$place$account$daysAgo", cents, isIn, place, today.minusDays(daysAgo), LocalTime.of(9, 12), state, movement = kind, account = account, feeCents = fee)
        return state().copy(
            accounts = listOf(
                Account("31", "Rainy day", AccountUse.SAVINGS, 40_000_00, at), Account("47", "Salary", AccountUse.SALARY, 22_350_75, at),
                Account("12", "Everyday", AccountUse.CARD, 1_420_50, at), Account("77", balanceCents = 300_00, balanceAt = at),
            ),
            messages = listOf(
                move(Movement.CASH, 2_000_00, false, "", "12", 0, fee = 30_00), move(Movement.OWN, 5_000_00, true, "47", "12", 0),
                move(Movement.CARD, 1_250_00, false, "Keells Super", "12", 1, MessageState.ADDED), move(Movement.TRANSFER, 1_590_00, false, "Dialog Broadband", "12", 1),
                move(Movement.INTEREST, 4_12, true, "Interest", "12", 2), move(Movement.REFUSED, 1_900_00, false, "Netflix.com", "12", 2, MessageState.IGNORED),
            ),
        )
    }

    private fun accounts(prefix: String) {
        rule.setContent { App(withAccounts()) }
        waitFor("Spent in"); list.performScrollToNode(hasText("Cash out in", substring = true)); shoot("$prefix-home")
        rule.onNodeWithText("Everyday").performClick(); waitFor("Cash out"); shoot("$prefix-page")
        rule.onNodeWithContentDescription("Change this account").performClick()
        waitFor("What is it for?"); shoot("$prefix-change")
    }

    @Test fun accountsLight() = accounts("accounts")
    @Test @Config(qualifiers = "+night") fun accountsDark() = accounts("accounts-dark")
    @Test @Config(fontScale = 1.6f, qualifiers = "w360dp-h740dp-xhdpi") fun accountsBig() = accounts("accounts-big")

    private fun warnings(prefix: String) {
        fun message(place: String, warning: Warning) = BankMessage(place, 6_100_00, false, place, today, LocalTime.of(2, 14), account = "12", warning = warning)
        var state by mutableStateOf(withAccounts().copy(inbox = listOf(message("Netflix.com", Warning.SUBSCRIPTION), message("Some Shop", Warning.REFUSED))))
        rule.setContent { App(state, opening = 1) }
        fun sheet(name: String) = rule.onAllNodes(isRoot()).onLast().captureRoboImage("build/screens/$prefix-$name.png")
        waitFor("It's mine"); sheet("question")
        rule.onAllNodesWithText("Not mine").onLast().performClick(); waitFor("Tell HNB now"); sheet("not-mine")
        rule.onNode(hasText("Close") and hasAnyAncestor(isDialog())).performClick()
        state = state.copy(inbox = state.inbox.drop(1)); waitFor("Some Shop tried"); sheet("refused")
    }

    @Test fun warningsLight() = warnings("warning")
    @Test @Config(fontScale = 1.6f, qualifiers = "w360dp-h740dp-xhdpi") fun warningsBig() = warnings("warning-big")

    @Test fun lockScreen() { rule.setContent { MoneyTheme { LockScreen {} } }; shoot("lock") }

    @Test fun cameraPermission() { rule.setContent { MoneyTheme { CameraScreen({ File("") }, {}, {}) } }; shoot("camera-ask") }

    private val bill = Receipt(
        1_400_00, "NET TOTAL 1,400.00", true, true, today.minusDays(1), LocalTime.of(18, 42), "Cargills Food City", "",
    )

    @Test fun scanned() { rule.setContent { App(state(), Scan.Read(bill)) }; waitFor("usually Groceries"); shoot("scan-good") }

    @Test @Config(qualifiers = "+night") fun scannedUnsure() {
        rule.setContent {
            App(state(), Scan.Read(bill.copy(amountIsTotal = false, date = null, time = null, shop = null, allText = "pen book")))
        }
        shoot("scan-unsure-dark")
    }
}
