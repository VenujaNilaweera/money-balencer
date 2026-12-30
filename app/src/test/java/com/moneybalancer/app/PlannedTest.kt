package com.moneybalancer.app

import com.moneybalancer.app.logic.*
import com.moneybalancer.app.model.*
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.YearMonth
import org.junit.Assert.*
import org.junit.Test

class PlannedTest {
    private val today = LocalDate.of(2026, 12, 28) // a Monday
    private fun day(text: String) = LocalDate.parse(text)
    private fun spent(cents: Long, note: String, date: LocalDate, category: Category = Category.TRANSPORT, time: String? = null, id: Long = 0) =
        Txn(id, cents, category, note, date, time?.let(LocalTime::parse))

    @Test fun `a missed routine is booked once for every date`() {
        val wifi = Routine(1, "Wi-Fi", 3_200_00, Category.BILLS, day("2026-10-31"))
        val due = whatIsDue(listOf(wifi), emptyList(), emptyList(), today)
        assertEquals(listOf(day("2026-10-31"), day("2026-11-30")), due.txns.map { it.date })
        assertEquals(day("2026-12-31"), due.routines.single().nextDate) // back to the 31st after a short month
        assertTrue(whatIsDue(due.routines, emptyList(), due.txns, today).isEmpty)
    }

    @Test fun `a routine that was already paid by hand or by card isn't booked again`() {
        val gym = Routine(2, "Gym", 4_000_00, Category.HEALTH, today)
        fun booked(txn: Txn) = whatIsDue(listOf(gym), emptyList(), listOf(txn), today).txns.size
        assertEquals(0, booked(spent(4_000_00, "Gym fee", today.minusDays(1))))
        assertEquals(0, booked(spent(4_000_00, "Power World", today).copy(origin = "sms:x")))
        assertEquals(1, booked(spent(4_000_00, "Shoes", today)))
        assertEquals(1, booked(spent(4_000_00, "Gym", today.minusMonths(1))))
    }

    @Test fun `koko comes off only on its dates`() {
        val rounds = kokoRounds("Softlogic", 10_000_00, day("2026-11-28"), 7, Category.SHOPPING)
        assertEquals(10_000_00, rounds.sumOf { it.amountCents })
        assertEquals(listOf(3_333_34L, 3_333_33L, 3_333_33L), rounds.map { it.amountCents })
        val due = whatIsDue(emptyList(), rounds, emptyList(), today)
        assertEquals(listOf("Softlogic, Koko 1 of 3", "Softlogic, Koko 2 of 3"), due.txns.map { it.note })
        assertEquals(listOf(day("2027-01-27")), upcoming(emptyList(), rounds, today, day("2027-02-28")).map { it.date })
    }

    @Test fun `money for coming bills is kept out of the daily amount`() {
        val txns = listOf(Txn(1, 21_000_00, Category.STARTING_BALANCE, "", today.minusDays(3)))
        val wifi = Routine(1, "Wi-Fi", 7_000_00, Category.BILLS, today.plusDays(2))
        fun daily(routines: List<Routine>, list: List<Txn> = txns) =
            buildMonthReport(list, emptyList(), YearMonth.from(today), today, routines).daily!!
        assertEquals(3_000_00, daily(emptyList()).perDayCents)
        assertEquals(2_000_00, daily(listOf(wifi)).perDayCents)
        assertEquals(7_000_00, daily(listOf(wifi)).setAsideCents)
        // Once booked, it is no longer set aside, and it doesn't use up the day's own amount.
        val booked = txns + Txn(2, 7_000_00, Category.BILLS, "Wi-Fi", today, origin = "routine:1:$today")
        assertEquals(2_000_00, daily(emptyList(), booked).perDayCents)
        assertEquals(0, daily(emptyList(), booked).spentTodayCents)
        assertEquals(0, daily(listOf(wifi.copy(amountCents = 90_000_00))).perDayCents)
    }

    @Test fun `the bus is named by the time of day`() {
        fun name(at: String, txns: List<Txn> = emptyList()) = tripName("Bus", LocalDateTime.parse(at), txns)
        assertEquals("Bus to office", name("2026-12-28T07:40"))
        assertEquals("Bus home", name("2026-12-28T17:40"))
        assertEquals("Bus", name("2026-12-27T07:40"))
        // Someone who goes to the gym by bus every morning is believed over the clock.
        val gym = (1L..3L).map { spent(60_00, "Bus to gym", day("2026-12-2${it}"), time = "07:30", id = it) }
        assertEquals("Bus to gym", name("2026-12-28T07:40", gym))
    }

    @Test fun `trips missing in the evening are offered with the usual fare`() {
        val workdays = listOf("2026-12-21", "2026-12-22", "2026-12-23", "2026-12-24", "2026-12-25").map(::day)
        val usual = workdays.flatMapIndexed { i, date ->
            listOf(
                spent(80_00, "Bus to office", date, time = "07:35", id = 2L * i + 1),
                spent(100_00, "Bus home", date, time = "17:30", id = 2L * i + 2),
            )
        }
        val evening = today.atTime(20, 0)
        assertEquals(listOf("Bus to office" to 80_00L, "Bus home" to 100_00L), usualToday(evening, usual).map { it.note to it.amountCents })
        assertEquals(listOf("Bus home"), usualToday(evening, usual + spent(80_00, "Bus to office", today, id = 50)).map { it.note })
        assertTrue(usualToday(today.atTime(7, 50), usual).isEmpty())
        assertTrue(usualToday(today.minusDays(1).atTime(20, 0), usual).isEmpty()) // Sunday
        assertTrue(usualToday(evening, usual.take(2)).isEmpty())
    }

    @Test fun `anything bought on most days is offered once it is late`() {
        var id = 100L
        val workdays = listOf("2026-12-21", "2026-12-22", "2026-12-23", "2026-12-24", "2026-12-25").map(::day)
        val lunch = workdays.take(4).mapIndexed { i, d -> spent(if (i == 1) 900_00 else 350_00, "", d, Category.FOOD, time = "12:${30 + i}", id = ++id) }
        val teas = workdays.takeLast(3).flatMap { d -> listOf("10:00", "16:00").map { spent(60_00, "Tea", d, Category.FOOD, time = it, id = ++id) } }
        val once = listOf(spent(5_000_00, "Shoes", workdays[4], Category.SHOPPING, time = "11:00", id = ++id))
        val all = lunch + teas + once
        fun asked(at: String, more: List<Txn> = emptyList(), waiting: List<BankMessage> = emptyList()) =
            usualToday(LocalDateTime.parse("2026-12-28T$at"), all + more, waiting).map { "${it.note.ifBlank { it.category.label }} ${it.amountCents / 100} ${it.time}" }
        assertEquals(listOf("Tea 60 10:00"), asked("10:45"))
        assertEquals(listOf("Tea 60 10:00", "Food 350 12:32", "Tea 60 16:00"), asked("20:00"))
        // Noted in the evening, one tea still answers for one tea.
        assertEquals(2, asked("20:00", listOf(spent(60_00, "Tea", today, Category.FOOD, time = "19:55", id = 900))).size)
        // Lunch under another name at another price, or paid by card and not added yet.
        assertFalse(asked("20:00", listOf(spent(700_00, "Kottu", today, Category.FOOD, time = "13:00", id = 901))).any { "Food" in it })
        assertFalse(asked("20:00", waiting = listOf(BankMessage("k", 350_00, false, "Cafe", today, null))).any { "Food" in it })
        // What the bank or a routine adds comes by itself.
        assertTrue(usualToday(today.atTime(20, 0), all.map { it.copy(origin = "sms:x${it.id}") }).isEmpty())
    }

    @Test fun `a payment that comes back every month is noticed`() {
        val same = listOf("2026-10-05", "2026-11-04", "2026-12-06").mapIndexed { i, d ->
            spent(6_300_00L + i * 100_00, "Claude", day(d), Category.BILLS, id = i + 1L)
        }
        val found = likelyRoutine(same, emptyList(), emptySet(), today)!!
        assertEquals("Claude" to day("2027-01-06"), found.name to found.nextDate)
        assertNull(likelyRoutine(same, listOf(found), emptySet(), today))
        assertNull(likelyRoutine(same, emptyList(), setOf("claude"), today))
        assertNull(likelyRoutine(same + spent(6_300_00, "Claude", day("2026-12-20"), Category.BILLS), emptyList(), emptySet(), today))
    }

    @Test fun `next month's plan starts from real spending`() {
        val txns = listOf("2026-10", "2026-11").flatMap { m ->
            listOf(
                Txn(0, 60_000_00, Category.SALARY, "", day("$m-01")),
                spent(12_000_00, "Lunch", day("$m-10"), Category.FOOD),
                spent(3_200_00, "Wi-Fi", day("$m-12"), Category.BILLS),
            )
        }
        val wifi = Routine(1, "Wi-Fi", 3_200_00, Category.BILLS, day("2027-01-12"))
        val koko = kokoRounds("Shoes", 9_000_00, day("2026-12-05"), 1, Category.SHOPPING)
        val plan = planMonth(txns, listOf(wifi), koko.map { it.copy(isPaid = it.number == 1) }, Plan(), today)
        assertEquals(60_000_00, plan.incomeCents)
        assertEquals(3_200_00L + 3_000_00, plan.fixedCents)
        assertEquals(listOf(Category.FOOD to 12_000_00L), plan.lines.map { it.category to it.cents }) // Wi-Fi isn't counted twice
        assertEquals(60_000_00L - 6_200_00 - 12_000_00, plan.leftCents)
        assertEquals(mapOf(Category.FOOD to 12_000_00L, Category.BILLS to 3_200_00L, Category.SHOPPING to 3_000_00L), plan.limits())
        val changed = Plan(50_000_00, mapOf(Category.FOOD to 10_000_00L))
        assertEquals(changed, Plan.read(changed.write()))
    }

    @Test fun `looking back compares like with like`() {
        assertEquals(Span(day("2026-11-01"), day("2026-11-28")), Span(day("2026-12-01"), today).before)
        assertEquals(Span(day("2026-11-01"), day("2026-11-30")), Span(day("2026-12-01"), day("2026-12-31")).before)
        assertEquals(Span(day("2026-07-01"), day("2026-09-30")), Span(day("2026-10-01"), day("2026-12-31")).before)
        assertEquals(Span(day("2026-12-05"), day("2026-12-09")), Span(day("2026-12-10"), day("2026-12-14")).before)
        val txns = listOf(
            spent(1_000_00, "Lunch", day("2026-12-03"), Category.FOOD), spent(3_000_00, "Bus", day("2026-12-04")),
            spent(2_500_00, "Lunch", day("2026-11-03"), Category.FOOD), spent(9_000_00, "Late", day("2026-11-30"), Category.FOOD),
        )
        val span = Span(day("2026-12-01"), today)
        val all = lookBack(txns, span, null, today)
        assertEquals(4_000_00L to 2_500_00L, all.totalCents to all.beforeCents)
        val bus = lookBack(txns, span, setOf(Category.TRANSPORT), today)
        assertEquals(3_000_00L to 0L, bus.totalCents to bus.beforeCents)
        assertEquals(2, bus.slices.size) // the unticked one stays, to be ticked again
        assertEquals(listOf("Transport went up by Rs.\u00A03,000.", "Food went down by Rs.\u00A01,500."), all.findings.take(2))
    }

    @Test fun `bubbles touch but never overlap`() {
        val slices = Category.of(TxnType.EXPENSE).mapIndexed { i, c -> Slice(c, 10_000_00L / (i + 1), 0, 0) }
        val bubbles = packBubbles(slices)
        assertEquals(slices.size, bubbles.size)
        for (a in bubbles) for (b in bubbles) if (a !== b) {
            assertTrue(kotlin.math.hypot(a.x - b.x, a.y - b.y) >= (a.radius + b.radius) * 0.998f)
        }
    }
}
