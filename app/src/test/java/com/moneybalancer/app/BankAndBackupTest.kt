package com.moneybalancer.app

import com.moneybalancer.app.backup.*
import com.moneybalancer.app.bank.*
import com.moneybalancer.app.logic.kokoRounds
import com.moneybalancer.app.model.*
import com.moneybalancer.app.update.isNewer
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import org.junit.Assert.*
import org.junit.Test

/** The messages here are made up in HNB's format. */
class BankAndBackupTest {
    private val today = LocalDate.of(2026, 12, 28)
    private fun read(text: String) = readBankMessage(text, today)

    @Test fun `payments are read`() {
        val card = read("HNB SMS ALERT:INTERNET, Account:0010***1234,Location:KEELLS SUPER - NUGEGODA, LK,Amount(Approx.):2340.50 LKR,Av.Bal:10000.00 LKR,Date:27.12.26,Time:18:42, Purchase, Location: KEELLS SUPER - NUGEGODA LK, Amount(Approx.): 2,340.50 LKR")
        assertEquals(2_340_50L, card?.amountCents)
        assertEquals("Keells Super", card?.place)
        assertEquals(LocalDate.of(2026, 12, 27) to LocalTime.of(18, 42), card?.date to card?.time)
        val credited = read("LKR 60,000.00 credited to Ac No:0010XXXX1234 on 25/12/26 09:00:12 Reason:SALARY DEC Bal:LKR 75,000.00")
        assertEquals(true, credited?.isMoneyIn)
        assertEquals("Salary Dec", credited?.place)
    }

    @Test fun `equal payments on one day are told apart by the balance`() {
        fun bus(balance: String) = "LKR 50.00 debited to Ac No:0010XXXX1234 on 28/12/26 Reason:PICKME Bal:LKR $balance"
        assertEquals(read(bus("950.00"))?.key, read(bus("950.00") + " ")?.key)
        assertFalse(read(bus("950.00"))?.key == read(bus("900.00"))?.key)
    }

    @Test fun `everything else is left alone`() {
        listOf(
            "Your OTP is 123456 for purchase of LKR 500.00",
            "Your OTP is 123456 for purchase of LKR 500.00. *DO NOT SHARE ACCOUNT DETAILS / OTP*",
            "Get 20% off at Keells with your HNB card this weekend!",
        ).forEach { assertNull(it, read(it)) }
        assertTrue(isFromBank("HNB") && isFromBank("HNB-Alerts"))
        assertFalse(isFromBank("+94771234567") || isFromBank("Dialog") || isFromBank(null))
    }

    @Test fun `one entry answers for one message only`() {
        val bus = Txn(5, 500_00, Category.TRANSPORT, "PickMe", today)
        fun message(key: String) = BankMessage(key, 500_00, false, "Pickme", today, null)
        val first = matched(listOf(message("a"), message("b")), listOf(bus), emptyList())
        assertEquals(listOf(MessageState.ADDED, MessageState.NEW), first.map { it.state })
        assertEquals(MessageState.NEW, matched(listOf(message("c")), listOf(bus), first).single().state)
    }

    private val all = AllData(
        txns = listOf(
            Txn(1, 150_50, Category.FOOD, "Kottu | extra\ncheese \\ yes", today, LocalTime.of(20, 5)),
            Txn(2, 150_50, Category.FOOD, "Tea", today), Txn(3, 150_50, Category.FOOD, "Tea", today),
        ),
        budgets = listOf(Budget(Category.FOOD, 20_000_00)),
        routines = listOf(Routine(4, "Wi-Fi", 3_200_00, Category.BILLS, today, dayOfMonth = 31)),
        rounds = kokoRounds("Softlogic", 10_000_00, today, 99, Category.SHOPPING),
        accounts = listOf(Account("34", "Rainy | day", AccountUse.SAVINGS, 0, LocalDateTime.of(2026, 12, 28, 8, 1)), Account("56", balanceCents = 75_000_25, balanceAt = LocalDateTime.of(2026, 12, 27, 9, 0))),
        comparisons = listOf(Comparison(7, "To | work", 22, listOf(Way("Now", listOf(Cost("Bus\\", 45_00, 2, id = 1))), Way("New way")))),
        sums = listOf(SavedSum(8, "45{Bus} + 60 × 30", "A day")),
        settings = mapOf("plan" to "INCOME 5,FOOD 6", "notRoutines" to "a\nb"),
    )

    @Test fun `a backup reads back the same`() {
        val back = readBackup(writeBackup(all, LocalDateTime.of(2026, 12, 28, 9, 0)).replace("\n", "\r\n")).data
        assertEquals(all.txns.map { it.copy(id = 0) }, back.txns)
        assertEquals(all.budgets, back.budgets)
        assertEquals(all.routines.map { it.copy(id = 0) }, back.routines)
        assertEquals(all.rounds, back.rounds)
        assertEquals(all.accounts, back.accounts)
        assertEquals(all.comparisons, back.comparisons)
        assertEquals(all.sums, back.sums)
        assertEquals(all.settings, back.settings)
    }

    @Test fun `restoring twice adds nothing twice`() {
        assertEquals(0, newIn(all, all).run { txns.size + budgets.size + routines.size + rounds.size + accounts.size + comparisons.size + sums.size })
        // Two equal teas in the file, one in the app: one is missing.
        assertEquals(listOf("Tea"), newIn(all, all.copy(txns = all.txns.dropLast(1))).txns.map { it.note })
    }

    @Test fun `a wrong or broken file says why`() {
        fun reason(text: String) = assertThrows(NotABackup::class.java) { readBackup(text) }.message
        val good = writeBackup(all, LocalDateTime.now())
        assertEquals("This isn't a Money Balancer backup.", reason("Shopping list\nmilk"))
        assertEquals("This backup is cut short. Try an older one.", reason(good.dropLast(10)))
        assertTrue(reason(good.replace("| FOOD | Tea", "| FOOOD | Tea"))!!.contains("damaged"))
    }

    @Test fun `a newer version is told from an older one`() {
        assertTrue(isNewer("1.1.0", "1.0.9") && isNewer("1.10", "1.9.5") && isNewer("2", "1.9"))
        assertFalse(isNewer("1.1.0", "1.1.0") || isNewer("1.0.9", "1.1.0") || isNewer("1.1", "1.1.0"))
    }
}
