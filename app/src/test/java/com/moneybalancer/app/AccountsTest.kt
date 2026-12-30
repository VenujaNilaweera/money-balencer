package com.moneybalancer.app

import com.moneybalancer.app.bank.*
import com.moneybalancer.app.model.*
import java.time.LocalDate
import java.time.LocalTime
import java.time.YearMonth
import org.junit.Assert.*
import org.junit.Test

private const val FOOTER = " Protect from scams *DO NOT SHARE ACCOUNT DETAILS / OTP* Hotline 0112462462"

/** Everything here is made up; only the wording is HNB's. */
class AccountsTest {
    private val today = LocalDate.of(2026, 12, 28)
    private fun read(text: String) = readBankMessage(text, today)!!

    private fun card(place: String, amount: String, balance: String, date: String = "28.12.26", currency: String = "LKR") = read(
        "HNB SMS ALERT:INTERNET, Account:0000***4412,Location:$place,Amount(Approx.):$amount $currency,Av.Bal:$balance LKR,Date:$date,Time:17:20, Hot Line:0112462462",
    )
    private fun moved(amount: String, way: String, account: String, reason: String, balance: String, at: String = "28/12/26 06:40:15") =
        read("LKR $amount $way Ac No:00000XXXXX$account on $at Reason:$reason Bal:LKR $balance$FOOTER")
    private val atm = "HNB ATM Withdrawal e-Receipt\nAmt(Approx.):  2000.00 LKR\nA/C: 0000***4412\nTxn Fee: 30.00LKR\nLocation: Some Bank   , LKA\nTerm ID: 99\n" +
        "Date: 28.12.26 Time:09:12\nTxn No: 1234\nAvl Bal: 118.20 LKR\nHotline:0112462462"

    @Test fun `the warning about codes under a message doesn't hide it`() {
        val interest = moved(".60", "credited to", "31", "00000XXXXX31:Int.Pd:25-11-2026 to 26-12-2026", "612.30", "26/12/26 21:10:05")
        assertEquals(60L, interest.amountCents)
        assertEquals(Movement.INTEREST to "Interest", interest.movement to interest.place)
        assertEquals(LocalDate.of(2026, 12, 26) to LocalTime.of(21, 10), interest.date to interest.time)
        assertEquals("31" to 612_30L, interest.account to interest.balanceCents)
        val bill = moved("1,590.00", "debited to", "27", "MB BillPmt/Dialog Broadband and CDMA/0770000000/01", "24,180.10")
        assertEquals("Dialog Broadband", bill.place)
        assertEquals(Movement.TRANSFER, bill.movement)
        assertFalse("the phone number isn't kept", "0770000000" in bill.toString())
        assertEquals("Lunch", moved("500.00", "debited to", "27", "MB:lunch", "10.00").place)
        assertTrue(isVague(moved("500.00", "debited to", "27", "MB:v", "10.00").place))
    }

    @Test fun `cash from an ATM isn't spent, but its fee is`() {
        val cash = read(atm)
        assertEquals(Movement.CASH to 2_000_00L, cash.movement to cash.amountCents)
        assertEquals(30_00L to 118_20L, cash.feeCents to cash.balanceCents)
        assertEquals("12", cash.account)
        assertEquals(LocalTime.of(9, 12), cash.time)
        assertFalse(cash.isPayment)
        val entries = listOf(
            Txn(1, 300_00, Category.FOOD, "Lunch", today), Txn(2, 500_00, Category.FOOD, "Paid by card", today), Txn(3, 90_00, Category.FOOD, "Before", today.minusDays(3)),
        )
        val byCard = card("SHOP, LK", "500.00", "1.00").copy(state = MessageState.ADDED, entryId = 2)
        assertEquals(CashOut(2_000_00, 300_00), cashOut(YearMonth.of(2026, 12), listOf(cash, byCard), entries))
        assertNull(cashOut(YearMonth.of(2026, 11), listOf(cash), entries))
    }

    @Test fun `accounts and their balances come from the messages`() {
        val messages = listOf(
            moved("60,000.00", "credited to", "47", "DEC SALARY", "61,000.00", "25/12/26 09:00:00"),
            card("KEELLS SUPER - NUGEGODA, LK", "550.00", "731.20"),
            moved("500.00", "debited to", "47", "MB:v", "60,500.00"), moved("500.00", "credited to", "12", "v", "1,231.20"),
        )
        val accounts = followed(messages, emptyList()).accounts.associateBy { it.digits }
        assertEquals(setOf("47", "12"), accounts.keys)
        assertEquals(60_500_00L to AccountUse.SALARY, accounts["47"]?.balanceCents to accounts["47"]?.use)
        assertEquals("the message from 17:20 is the newest", 731_20L to AccountUse.CARD, accounts["12"]?.balanceCents to accounts["12"]?.use)
        // Read again in another order, nothing goes back, and a name stays.
        val named = accounts.values.map { it.copy(name = "Mine") }
        assertEquals(named, followed(messages.take(2), named).accounts)
    }

    @Test fun `money between own accounts is neither spent nor earned`() {
        val out = moved("500.00", "debited to", "31", "MB:v", "42.10")
        val into = moved("500.00", "credited to", "47", "v", "2,310.60")
        val stranger = moved("500.00", "debited to", "31", "MB:rent", "42.10", "28/12/26 12:30:00")
        val all = withOwnMoves(listOf(out, into, stranger), emptyList())
        assertEquals(listOf(Movement.OWN, Movement.OWN, Movement.TRANSFER), all.map { it.movement })
        assertEquals(listOf("47", "31"), all.take(2).map { it.place })
        assertTrue(all.take(2).none { it.state == MessageState.NEW })
        // The halves come one after the other, and the first was added meanwhile.
        val late = withOwnMoves(listOf(into), listOf(out.copy(state = MessageState.ADDED, entryId = 7)))
        assertEquals(listOf(out.key, into.key), late.map { it.key })
        assertTrue(late.all { it.movement == Movement.OWN && it.entryId == null })
    }

    @Test fun `a price in dollars is what is gone from the account`() {
        val paid = card("OPENAI *CHATGPT SUBSCR, US", "20.00", "3,700.00", currency = "USD")
        assertEquals("USD 20.00" to 0L, paid.original to paid.amountCents)
        assertTrue(paid.isAbroad)
        assertEquals("Openai *chatgpt Subscr", paid.place)
        val account = Account("12", balanceCents = 10_000_00, balanceAt = today.atStartOfDay())
        assertEquals(6_300_00L, followed(listOf(paid), listOf(account)).messages.single().amountCents)
        assertEquals("nothing to compare with", 0L, followed(listOf(paid), emptyList()).messages.single().amountCents)
    }

    @Test fun `payments that may not be wanted are questioned`() {
        val accounts = listOf(Account("31", "Rainy day", AccountUse.SAVINGS, 0, today.atStartOfDay()))
        fun warn(message: BankMessage, before: List<BankMessage> = emptyList(), routines: List<Routine> = emptyList()) = warningFor(message, before, routines, accounts)
        val claude = card("ANTHROPIC, US", "6,100.00", "1.00")
        assertEquals(Warning.SUBSCRIPTION, warn(claude))
        assertNull("it's a routine", warn(claude, routines = listOf(Routine(1, "Claude", 6_000_00, Category.BILLS, today))))
        assertNull("said yes to before", warn(claude, listOf(claude.copy(state = MessageState.ADDED))))
        assertEquals(Warning.ABROAD, warn(card("SOME SHOP, SG", "900.00", "1.00")))
        assertNull(warn(card("KEELLS SUPER - NUGEGODA, LK", "900.00", "1.00")))
        assertEquals(Warning.SAVINGS, warn(moved("900.00", "debited to", "31", "MB:x", "1.00")))
        assertNull(warn(moved("900.00", "debited to", "47", "MB:x", "1.00")))
        assertNull(warn(moved("900.00", "credited to", "31", "x", "1.00")))
        val app = card("SOME FITNESS APP, LK", "1,500.00", "1.00")
        assertEquals(Warning.REPEATS, warn(app, listOf(card("SOME FITNESS APP, LK", "1,450.00", "9.00", "28.11.26").copy(state = MessageState.NOTED))))
        assertNull("visited often", warn(app, listOf("28.11.26", "20.12.26").map { card("SOME FITNESS APP, LK", "1,450.00", "9.00", it).copy(state = MessageState.NOTED) }))
        listOf(
            "Transaction declined. Purchase Location: NETFLIX.COM, NL, Amount(Approx.): 1,900.00 LKR",
            "Your transaction of LKR 1,900.00 at NETFLIX.COM was declined due to insufficient balance.$FOOTER",
        ).map(::read).forEach {
            assertEquals(it.toString(), Warning.REFUSED, warn(it))
            assertTrue(it.toString(), it.place.startsWith("Netflix.com"))
        }
    }

    @Test fun `a routine answers for its payment even when the price moved a little`() {
        val booked = Txn(4, 6_100_00, Category.BILLS, "Claude", today, origin = "routine:1")
        fun state(amount: String) = matched(listOf(card("CLAUDE.AI SUBSCRIPTION, US", amount, "1.00")), listOf(booked), emptyList()).single().state
        assertEquals(MessageState.ADDED, state("6,212.40"))
        assertEquals(MessageState.NEW, state("30,000.00"))
    }
}
