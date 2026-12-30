package com.moneybalancer.app

import android.app.Notification
import android.app.NotificationManager
import android.os.Looper
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.lifecycle.Lifecycle
import androidx.test.core.app.ApplicationProvider
import com.moneybalancer.app.bank.isVague
import com.moneybalancer.app.bank.readBankMessage
import com.moneybalancer.app.model.*
import com.moneybalancer.app.model.Account
import com.moneybalancer.app.model.AccountUse
import com.moneybalancer.app.model.Movement
import com.moneybalancer.app.model.Txn
import java.time.LocalDate
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

/** What waits for an answer: payments the bank told about, a half-typed entry, and what is usual. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w393dp-h873dp-440dpi")
class WaitingTest {
    @get:Rule val rule = createAndroidComposeRule<MainActivity>()
    private val app get() = ApplicationProvider.getApplicationContext<MoneyApp>()
    private val today = LocalDate.now()

    private fun waitFor(text: String) =
        rule.waitUntil(30_000) { rule.onAllNodes(hasText(text, substring = true)).fetchSemanticsNodes().isNotEmpty() }

    private fun card(place: String, amount: String) =
        readBankMessage("HNB SMS ALERT: Purchase, Location: $place, LK, Amount(Approx.): $amount LKR, Av.Bal:10000.00 LKR", today)!!

    private fun transfer(amount: String) = readBankMessage("LKR $amount debited to Ac No:0010XXXX1234 Reason:CEFT TRANSFER 0042 Bal:LKR 1,000.00", today)!!
    private fun txns() = runBlocking { app.dao.txns().first() }
    /** Lets the app's own work, which runs on this thread too, go on in between. */
    private fun until(isDone: () -> Boolean) = rule.waitUntil(30_000) { shadowOf(Looper.getMainLooper()).idle(); isDone() }
    /** The bank's messages are handled beside the app, which may be busy with something else. */
    private fun work(block: suspend CoroutineScope.() -> Unit) {
        val job = CoroutineScope(Dispatchers.Default).launch(block = block)
        until { job.isCompleted }
    }
    private fun leave() {
        rule.waitForIdle()
        rule.activityRule.scenario.moveToState(Lifecycle.State.CREATED)
    }
    private fun comeBack() = rule.activityRule.scenario.moveToState(Lifecycle.State.RESUMED)
    private fun notice(message: BankMessage) =
        shadowOf(app.getSystemService(NotificationManager::class.java)).getNotification("bank${message.key}", 1)

    @Test fun aKnownShopNeedsOneTap() {
        waitFor("Add your first spending")
        leave()
        val message = card("KEELLS SUPER", "2,340.50")
        work { app.bookkeeper.take(listOf(message)) }
        val shown = notice(message)!!
        assertEquals("You paid Rs.\u00A02,340.50", shown.extras.getString(Notification.EXTRA_TITLE))
        assertEquals(listOf("Add", "Change", "Leave it"), shown.actions.map { "${it.title}" })
        assertEquals(NotificationManager.IMPORTANCE_HIGH, app.getSystemService(NotificationManager::class.java).getNotificationChannel(shown.channelId).importance)
        comeBack()
        waitFor("Add to Groceries")
        rule.onNodeWithText("Add to Groceries").performClick()
        until { txns().isNotEmpty() }
        assertEquals("Groceries from Keells Super", txns().single().note)
        assertNull(notice(message))
    }

    @Test fun anUnknownOneOpensTheFormFilledInAndIsAskedAgain() {
        waitFor("Add your first spending")
        leave()
        val message = transfer("1,500.00")
        work { app.bookkeeper.take(listOf(message)) }
        assertEquals(listOf("Say what for", "Leave it"), notice(message)!!.actions.map { "${it.title}" })
        comeBack()
        waitFor("Say what it was for")
        rule.onNodeWithText("Say what it was for").performClick()
        waitFor("Your bank says: Ceft Transfer 0042")
        rule.onNode(hasText("What was it for?")).performTextInput("Dinner with Kasun")

        // Minimised, and then the phone ends the app: the words are kept, the payment isn't asked twice.
        leave()
        assertEquals("1500" to "Dinner with Kasun", app.settings.draft!!.let { it.amount to it.text })
        comeBack()
        rule.onNodeWithText("Food").performScrollTo().performClick()
        until { txns().isNotEmpty() }
        txns().single().run { assertEquals(listOf(1_500_00L, "Dinner with Kasun", Category.FOOD), listOf(amountCents, note, category)) }
        assertNull(app.settings.draft)
        until { runBlocking { app.dao.bankMessages().first() }.single().state == MessageState.ADDED }
    }

    @Test fun aHalfTypedEntryIsOfferedAgain() {
        waitFor("Add your first spending")
        app.settings.keepDraft(Draft("850", "Kottu", epochDay = today.toEpochDay(), minutes = 19 * 60))
        waitFor("Finish this entry?")
        // Pulled away, it comes back only the next time.
        rule.runOnUiThread { rule.activity.onBackPressedDispatcher.onBackPressed() }
        leave(); comeBack()
        waitFor("Finish this entry?")
        rule.onNodeWithText("Go on").performClick()
        waitFor("Add entry")
        rule.onNodeWithText("Food").performScrollTo().performClick()
        until { txns().isNotEmpty() }
        assertEquals("Kottu", txns().single().note)
        assertNull(app.settings.draft)
    }

    @Test fun leavingAPaymentOutEndsTheQuestion() {
        waitFor("Add your first spending")
        work { app.bookkeeper.take(listOf(card("NOLIMIT", "4,500.00"))) } // open: no notification, it asks here
        waitFor("You paid Rs.\u00A04,500")
        rule.onAllNodesWithText("Leave it out").onLast().performClick()
        rule.waitUntil(30_000) { rule.onAllNodesWithText("You paid", substring = true).fetchSemanticsNodes().isEmpty() }
        assertTrue(txns().isEmpty())
    }

    @Test fun aPlaceCalledTheSameTwiceIsKnown() = runBlocking {
        fun paid(amount: String) = card("LMN TRADERS", amount)
        repeat(2) { i ->
            val message = paid("${i + 1}50.00")
            app.dao.addMessages(listOf(message))
            app.dao.addFromMessage(message.key, app.bookkeeper.guess(message).entry.copy(category = Category.FUN, note = "Badminton"))
        }
        val guess = app.bookkeeper.guess(paid("350.00"))
        assertEquals(Triple("Badminton", Category.FUN, true), Triple(guess.entry.note, guess.entry.category, guess.isSure))
    }

    @Test fun bankWordsAreNoReason() {
        assertTrue(listOf("", "Ceft Transfer 0042", "Mobile Banking", "Slips-ref 12").all(::isVague))
        assertFalse(listOf("Keells Super", "Salary Dec", "Pickme").any(::isVague))
    }

    @Test fun aDraftReadsBackTheSame() {
        val draft = Draft("12.50", "a  b", TxnType.EXPENSE, Category.FUN, today.toEpochDay(), 65, "sms:x y", "Shop", isTyped = true)
        assertEquals(draft, Draft.read(draft.write()))
        assertEquals(draft.copy(category = null, minutes = null), Draft.read(draft.copy(category = null, minutes = null).write()))
        assertNull(Draft.read("nonsense"))
    }

    private fun moved(way: String, account: String, balance: String) =
        readBankMessage("LKR 500.00 $way Ac No:00000XXXXX$account on ${today.format(DateTimeFormatter.ofPattern("dd/MM/yy"))} 06:40:15 Reason:MB:v Bal:LKR $balance *DO NOT SHARE ACCOUNT DETAILS / OTP*", today)!!

    @Test fun movingMoneyBetweenOwnAccountsAsksNothing() {
        waitFor("Add your first spending")
        val accounts = listOf(Account("31", "Rainy day", AccountUse.SAVINGS, 1_000_00, today.minusDays(1).atStartOfDay()), Account("47", balanceCents = 0, balanceAt = today.minusDays(1).atStartOfDay()))
        runBlocking { app.dao.saveAccounts(accounts) }
        leave()
        val out = moved("debited to", "31", "500.00")
        val into = moved("credited to", "47", "500.00")
        work {
            // The second message comes while the first one is still waiting for it.
            val first = launch { app.bookkeeper.take(listOf(out)) }
            delay(1_000)
            app.bookkeeper.take(listOf(into))
            first.join()
        }
        assertNull(notice(out)); assertNull(notice(into))
        assertEquals(emptyList<Txn>(), txns())
        val stored = runBlocking { app.dao.bankMessages().first() }
        assertTrue(stored.toString(), stored.size == 2 && stored.all { it.movement == Movement.OWN && it.state == MessageState.NOTED && it.warning == null })
        assertEquals(listOf(500_00L, 500_00L), runBlocking { app.dao.accounts().first() }.map { it.balanceCents })
        comeBack()
        waitFor("My money")
        rule.onNodeWithText("Rainy day").performScrollTo().performClick()
        waitFor("To Account ··47")
    }

    @Test fun aSubscriptionIsFlagged() {
        waitFor("Add your first spending")
        leave()
        val message = card("NETFLIX.COM", "1,900.00")
        work { app.bookkeeper.take(listOf(message)) }
        val shown = notice(message)!!
        assertEquals("Netflix.com took Rs.\u00A01,900", shown.extras.getString(Notification.EXTRA_TITLE))
        assertEquals(listOf("It's mine", "Call HNB"), shown.actions.map { "${it.title}" })
        comeBack()
        waitFor("Mine, every month")
        rule.onNodeWithText("Mine, every month").performClick()
        waitFor("New routine")
        until { txns().isNotEmpty() }
        rule.onNodeWithText("Save").performClick()
        until { runBlocking { app.dao.routines().first() }.isNotEmpty() }
        runBlocking { app.dao.routines().first() }.single().run { assertEquals(listOf(1_900_00L, today.plusMonths(1)), listOf(amountCents, nextDate)) }
    }

    @Test fun cashAndWhatCameBeforeAreNotedWithoutAsking() {
        waitFor("Add your first spending")
        leave()
        val old = card("NETFLIX.COM", "1,900.00")
        work { app.bookkeeper.lookBack(listOf(old), System.currentTimeMillis()) }
        val cash = readBankMessage("HNB ATM Withdrawal e-Receipt\nAmt(Approx.): 2000.00 LKR\nA/C: 0000***4412\nTxn Fee: 30.00LKR\nLocation: Some Bank , LKA\nTerm ID: 9\nAvl Bal: 118.20 LKR", today)!!
        work { app.bookkeeper.take(listOf(cash)) }
        assertNull(notice(old)); assertNull(notice(cash))
        assertEquals(listOf("ATM fee" to 30_00L), txns().map { it.note to it.amountCents })
        assertTrue(runBlocking { app.dao.bankMessages().first() }.all { it.state == MessageState.NOTED })
    }
}
