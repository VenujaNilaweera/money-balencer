package com.moneybalancer.app

import com.moneybalancer.app.logic.BarPart
import com.moneybalancer.app.logic.BudgetState
import com.moneybalancer.app.logic.DailyLimit
import com.moneybalancer.app.logic.Span
import com.moneybalancer.app.logic.SpendBar
import com.moneybalancer.app.logic.lookBack
import com.moneybalancer.app.logic.buildMonthReport
import com.moneybalancer.app.logic.centsToInput
import com.moneybalancer.app.logic.cleanAmountInput
import com.moneybalancer.app.logic.formatRupees
import com.moneybalancer.app.logic.monthInWeeks
import com.moneybalancer.app.logic.parseCents
import com.moneybalancer.app.model.Budget
import com.moneybalancer.app.model.Category
import com.moneybalancer.app.model.Txn
import java.time.LocalDate
import java.time.YearMonth
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MoneyTest {
    @Test fun formatsRupees() {
        assertEquals("Rs.\u00A00", formatRupees(0))
        assertEquals("Rs.\u00A00.05", formatRupees(5))
        assertEquals("Rs.\u00A0999", formatRupees(99_900))
        assertEquals("Rs.\u00A01,250.50", formatRupees(125_050))
        assertEquals("Rs.\u00A01,000,000", formatRupees(100_000_000))
        assertEquals("−Rs.\u00A01,250", formatRupees(-125_000))
    }

    @Test fun readsTypedAmounts() {
        assertEquals(125_050L, parseCents("1250.5"))
        assertEquals(125_050L, parseCents("1,250.50"))
        assertEquals(50L, parseCents(".5"))
        assertEquals(700L, parseCents("7."))
        listOf("", ".", "0", "0.00", "abc", "-5", "1.234", "1.2.3").forEach { assertNull(it, parseCents(it)) }
        assertNull(cleanAmountInput("12a"))
        listOf(1L, 50L, 125_050L, 99_999_999_999L).forEach { assertEquals(it, parseCents(centsToInput(it))) }
    }

    @Test fun reportsOneMonth() {
        val dec = LocalDate.of(2026, 12, 10)
        val txns = listOf(
            Txn(1, 1_000_00, Category.STARTING_BALANCE, date = dec.minusMonths(1)),
            Txn(2, 300_00, Category.FOOD, date = dec.minusMonths(1)),
            Txn(3, 5_000_00, Category.ALLOWANCE, date = dec),
            Txn(4, 750_00, Category.FOOD, date = dec),
            Txn(5, 250_00, Category.TRANSPORT, date = dec.plusDays(1)),
            Txn(6, 90_00, Category.STARTING_BALANCE, date = dec),
        )
        val budgets = listOf(
            Budget(Category.FOOD, 700_00),
            Budget(Category.TRANSPORT, 300_00),
            Budget(Category.HEALTH, 100_00),
        )
        val r = buildMonthReport(txns, budgets, YearMonth.of(2026, 12), LocalDate.of(2026, 12, 28))
        assertEquals(1_000_00L - 300_00 + 5_000_00 - 750_00 - 250_00 + 90_00, r.balanceCents)
        assertEquals("starting balance is not income", 5_000_00L, r.incomeCents)
        assertEquals(1_000_00L, r.spentCents)
        assertEquals(300_00L, r.previousSpentCents)
        assertNull("the first entry came too late in November to compare", r.previousByNowCents)
        val earlier = txns + Txn(7, 40_00, Category.FUN, date = LocalDate.of(2026, 11, 1)) + Txn(8, 60_00, Category.FUN, date = LocalDate.of(2026, 11, 30))
        val compared = buildMonthReport(earlier, budgets, YearMonth.of(2026, 12), LocalDate.of(2026, 12, 28))
        assertEquals("only up to 28 November", 340_00L, compared.previousByNowCents)
        assertEquals("1,000 over 28 days, in whole rupees", 35_00L, r.averageDayCents)
        assertEquals(0L, r.spentTodayCents)
        assertEquals(listOf(Category.FOOD to 75, Category.TRANSPORT to 25), r.byCategory.map { it.category to it.percent })
        assertEquals(listOf(dec.plusDays(1), dec), r.days.map { it.date })
        assertEquals(
            mapOf(
                Category.FOOD to BudgetState.OVER,
                Category.TRANSPORT to BudgetState.NEAR,
                Category.HEALTH to BudgetState.OK,
            ),
            r.budgets.associate { it.category to it.state },
        )
    }

    @Test fun sharesMoneyOutOverTheDaysLeft() {
        val today = LocalDate.of(2026, 12, 28) // lasts to 3 January, seven days
        val txns = listOf(
            Txn(1, 4_100_00, Category.ALLOWANCE, date = today.minusDays(9)),
            Txn(2, 250_50, Category.FOOD, date = today),
            Txn(3, 90_00, Category.FUN, date = today.minusDays(6)),
        )
        fun report(list: List<Txn>, month: YearMonth) = buildMonthReport(list, emptyList(), month, today)
        val now = report(txns, YearMonth.of(2026, 12))
        // (4100 - 90) / 7 = 572.86, rounded down to whole rupees.
        assertEquals(DailyLimit(572_00, 250_50, LocalDate.of(2027, 1, 3)), now.daily)
        assertEquals(321_50L, now.daily!!.leftTodayCents)
        assertEquals(250_50L, now.spentTodayCents)
        assertEquals("340.50 over the ten days since the first entry", 34_00L, now.averageDayCents)
        assertNull("nothing was noted in November", now.previousByNowCents)
        val bars = lookBack(txns, Span(LocalDate.of(2026, 12, 1), today), null, today).bars!!.bars
        assertEquals(7, bars.size)
        assertEquals(SpendBar("Mon", listOf(BarPart(Category.FOOD, 250_50)), emptyList()), bars.last())
        assertEquals(SpendBar("Tue", listOf(BarPart(Category.FUN, 90_00)), emptyList()), bars.first())

        assertNull("nothing to share out", report(txns.drop(1), YearMonth.of(2026, 12)).daily)
        val past = report(txns, YearMonth.of(2026, 11))
        assertNull(past.daily)
        assertEquals("nothing had come in by the end of November", 0L, past.balanceCents)
        assertEquals(listOf("1–7", "8–14", "15–21", "22–28", "29–30"), monthInWeeks(txns, YearMonth.of(2026, 11), null, today).bars.map { it.label })
    }

    @Test fun barsAreSplitByCategoryAndHeldAgainstTheSameDaysBefore() {
        val today = LocalDate.of(2026, 12, 16) // a Wednesday
        var id = 0L
        fun spent(rupees: Long, category: Category, date: String) = Txn(++id, rupees * 100, category, date = LocalDate.parse(date))
        val txns = listOf(
            spent(300, Category.FOOD, "2026-12-16"), spent(100, Category.TRANSPORT, "2026-12-16"), spent(50, Category.FOOD, "2026-12-16"),
            spent(700, Category.TRANSPORT, "2026-12-09"), spent(40, Category.FOOD, "2026-12-02"),
            spent(1000, Category.BILLS, "2026-11-16"), spent(2000, Category.BILLS, "2026-11-17"), spent(5, Category.FUN, "2026-11-30"),
            Txn(99, 9_999_00, Category.SALARY, date = today),
        )
        val week = lookBack(txns, Span(LocalDate.of(2026, 12, 1), today), null, today).bars!!
        assertEquals(SpendBar("Wed", listOf(BarPart(Category.FOOD, 350_00), BarPart(Category.TRANSPORT, 100_00)), listOf(BarPart(Category.TRANSPORT, 700_00))), week.bars.last())
        assertEquals(450_00L to 700_00L, week.cents to week.beforeCents)
        assertEquals(listOf(Category.FOOD, Category.TRANSPORT), week.categories)

        val month = monthInWeeks(txns, YearMonth.of(2026, 12), null, today)
        assertEquals(listOf("1–7", "8–14", "15–21", "22–28", "29–31"), month.bars.map { it.label })
        assertEquals(listOf(40_00L, 700_00L, 450_00L, 0L, 0L), month.bars.map { it.cents })
        assertEquals("all of November is drawn", listOf(0L, 0L, 3_000_00L, 0L, 5_00L), month.bars.map { it.beforeCents })
        assertEquals("but only its first 16 days are held against 16 days", 1_000_00L, month.beforeCents)
        assertEquals("a month that is over, against all of the one before", 0L, monthInWeeks(txns, YearMonth.of(2026, 11), null, today).beforeCents)
        assertEquals(40_00L + 350_00, monthInWeeks(txns, YearMonth.of(2026, 12), setOf(Category.FOOD), today).cents)

        // February is shorter than January, March longer than February: no day is lost and none is made up.
        val ends = listOf(spent(1, Category.FOOD, "2026-01-31"), spent(2, Category.FOOD, "2026-02-28"))
        assertEquals(listOf(0L, 0L, 0L, 1_00L), monthInWeeks(ends, YearMonth.of(2026, 2), null, today).bars.map { it.beforeCents })
        assertEquals(listOf(0L, 0L, 0L, 2_00L, 0L), monthInWeeks(ends, YearMonth.of(2026, 3), null, today).bars.map { it.beforeCents })
    }

    @Test fun aLimitIsSharedOutOverTheMonth() {
        val today = LocalDate.of(2026, 12, 22) // ten days left
        val txns = listOf(
            Txn(1, 500_00, Category.FOOD, date = today.minusDays(3)),
            Txn(2, 200_00, Category.FOOD, date = today),
        )
        val r = buildMonthReport(txns, listOf(Budget(Category.FOOD, 1_500_00)), YearMonth.of(2026, 12), today)
        assertEquals(100_00L, r.budgets.single().perDayCents)
    }

    @Test fun reportsAnEmptyMonth() {
        val r = buildMonthReport(emptyList(), emptyList(), YearMonth.of(2026, 1), LocalDate.of(2026, 12, 28))
        assertEquals(0L, r.balanceCents)
        assertTrue(r.byCategory.isEmpty() && r.days.isEmpty())
    }
}
