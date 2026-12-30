package com.moneybalancer.app

import com.moneybalancer.app.logic.Answer
import com.moneybalancer.app.logic.Sum
import com.moneybalancer.app.logic.aMonth
import com.moneybalancer.app.logic.formatNumber
import com.moneybalancer.app.logic.lastPetrol
import com.moneybalancer.app.logic.normalDay
import com.moneybalancer.app.logic.verdict
import com.moneybalancer.app.logic.with
import com.moneybalancer.app.logic.yourValues
import com.moneybalancer.app.model.Category
import com.moneybalancer.app.model.Comparison
import com.moneybalancer.app.model.Cost
import com.moneybalancer.app.model.Every
import com.moneybalancer.app.model.Petrol
import com.moneybalancer.app.model.Routine
import com.moneybalancer.app.model.SavedSum
import com.moneybalancer.app.model.Txn
import com.moneybalancer.app.model.Way
import com.moneybalancer.app.model.waysFromText
import com.moneybalancer.app.model.waysToText
import java.time.LocalDate
import java.time.LocalTime
import kotlin.random.Random
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class CalculatorTest {
    private fun type(keys: String) = keys.fold(Sum()) { sum, key -> sum.press(key) }
    private fun Sum.shows() = when (val a = answer) { is Answer.Number -> formatNumber(a.value); Answer.DividedByZero -> "÷0"; Answer.None -> "" }
    private fun shows(keys: String) = type(keys).shows()

    @Test fun `sums come out as on a phone`() {
        assertEquals("1,845", shows("45+60×30"))
        assertEquals("3,150", shows("(45+60(×30"))
        assertEquals("0.3", shows(".1+.2"))
        assertEquals("33.33", shows("100÷3"))
        assertEquals("1", type("1÷3×3").shows())
        assertEquals("220", shows("200+10%"))
        assertEquals("180", shows("200−10%"))
        assertEquals("20", shows("200×10%"))
        assertEquals("−5", shows("5−10"))
        assertEquals("−2", shows("−5+3"))
        assertEquals("÷0", shows("5÷0"))
        assertEquals("÷0", shows("5÷(3−3"))
        assertEquals("0.00333", shows("1÷300"))
        assertEquals("999,999,999,999", shows("9999999999999"))
    }

    @Test fun `an unfinished sum shows what there is`() {
        assertEquals("", shows(""))
        assertEquals("45", shows("45+"))
        assertEquals("45", shows("45+("))
        assertEquals("105", shows("(45+60"))
        assertEquals("45", shows("45."))
    }

    @Test fun `a key that makes no sense changes nothing`() {
        assertEquals("", type("×÷+%").toText())
        assertEquals("45 × 2", type("45+×2").toText())
        assertEquals("1.25", type("1.2.5").toText())
        assertEquals("7", type("007").toText())
        assertEquals("10% × 5".replace("10%", "10 %"), type("10%5").toText())
    }

    @Test fun `random keys never break it`() {
        val random = Random(7)
        repeat(20_000) {
            var sum = Sum()
            repeat(random.nextInt(1, 30)) {
                sum = when (random.nextInt(12)) {
                    0 -> sum.back()
                    1 -> sum.put("Bus {home}", random.nextLong(1, 100_000))
                    2 -> sum.times(30)
                    else -> sum.press("0123456789.+−×÷%(".random(random))
                }
                val again = Sum.of(sum.toText())
                assertEquals(sum.toText(), again.toText())
                assertEquals(sum.shows(), again.shows())
            }
        }
    }

    @Test fun `values add up and a month multiplies all of them`() {
        val day = Sum().put("Bus to office", 45_00).put("Bus home", 60_50)
        assertEquals("45{Bus to office} + 60.50{Bus home}", day.toText())
        assertEquals("3,165", day.times(30).shows())
        assertEquals("3,150", type("105").times(30).shows())
        assertEquals("3,150", type("45+60+").times(30).shows())
        // After "=", the answer is what goes on.
        assertEquals("(−5)".trim('(', ')'), Sum.of((type("5−10").answer as Answer.Number).value).shows())
    }

    @Test fun `back takes a digit, or a whole value`() {
        assertEquals("4", type("45").back().toText())
        assertEquals("", Sum().put("Bus", 45_00).back().toText())
        assertEquals("4", type("4+").back().toText())
    }

    private val today = LocalDate.of(2026, 7, 8) // a Wednesday
    private var id = 0L
    private fun ride(rupees: Int, note: String, daysAgo: Long, time: String? = null, category: Category = Category.TRANSPORT) =
        Txn(++id, rupees * 100L, category, note, today.minusDays(daysAgo), time?.let(LocalTime::parse))

    @Test fun `two days are enough for a normal day`() {
        val day = normalDay(
            listOf(
                ride(40, "Bus to office", 1, "07:10"), ride(30, "Bus to office", 1, "07:50"), ride(100, "Train home", 1, "17:30"),
                ride(40, "Bus to office", 0, "07:12"), ride(30, "Bus to office", 0, "07:55"),
                ride(900, "Petrol", 0), ride(5_000, "Train season", 1), ride(400, "Lunch", 0, category = Category.FOOD), ride(800, "Taxi", 3),
            ).filter { it.note != "Taxi" }, today,
        )!!
        assertEquals(2, day.days)
        assertEquals(listOf("Bus to office" to 70_00L, "Train home" to 100_00L), day.costs.map { it.name to it.cents * it.times })
        assertEquals(170_00L, day.cents)
    }

    @Test fun `two buses for the same price are one bus twice, and a rare taxi is left out`() {
        val rides = (0L..2).flatMap { listOf(ride(50, "Bus", it), ride(50, "bus", it)) } + ride(900, "Taxi", 1)
        assertEquals(listOf(Cost("Bus", 50_00, 2, id = 1)), normalDay(rides, today)!!.costs.map { it.copy(name = "Bus") })
        assertNull(normalDay(listOf(ride(400, "Lunch", 0, category = Category.FOOD)), today))
        // The weekend trip counts only until there is a workday.
        assertEquals(70_00L, normalDay(listOf(ride(70, "Bus", 3)), today)!!.cents)
        assertEquals(50_00L, normalDay(listOf(ride(70, "Bus", 3), ride(50, "Bus", 1)), today)!!.cents)
    }

    @Test fun `what each way costs a month`() {
        val now = Way("Now", listOf(Cost("Bus", 50_00, 4)))
        val bike = Way("Bike", listOf(Cost("Petrol", 0, petrol = Petrol(20.0, 40.0, 300_00)), Cost("Season", 2_000_00, every = Every.MONTH), Cost("Parking", 120_00, every = Every.WEEK)))
            .let { way -> way.copy(costs = way.costs.map { it.petrol?.let { p -> it.copy(cents = p.cents) } ?: it }) }
        assertEquals(6_000_00L, now.aMonth(30))
        assertEquals(150_00L * 30 + 2_000_00 + 520_00, bike.aMonth(30))
        val both = Comparison(1, "Work", 30, listOf(now, bike))
        both.verdict()!!.run { assertEquals("Now", cheapest.name); assertEquals(true, isFirst); assertEquals(1_020_00L, cents) }
        // With fewer days the season is worth less.
        assertEquals(1_420_00L, both.copy(days = 22).verdict()!!.cents)
        val third = both.copy(ways = both.ways + Way("Walk and train", listOf(Cost("Train", 30_00, 2))) + Way("Empty"))
        third.verdict()!!.run { assertEquals("Walk and train", cheapest.name); assertEquals("Now", other.name); assertEquals(4_200_00L, cents) }
        assertNull(both.copy(ways = listOf(now, Way("New way"))).verdict())
        assertEquals(Petrol(20.0, 40.0, 300_00), lastPetrol(listOf(both)))
        assertEquals(0L, Petrol(20.0, 0.0, 300_00).cents)
    }

    @Test fun `the same thing twice is counted twice`() {
        val way = Way("Now").with(Cost("Bus", 50_00, id = 1)).with(Cost("bus", 50_00, id = 2)).with(Cost("Bus", 60_00, id = 3))
        assertEquals(listOf(50_00L to 2, 60_00L to 1), way.costs.map { it.cents to it.times })
    }

    @Test fun `own values are usual prices, transport first`() {
        val txns = listOf(ride(400, "Lunch", 1, category = Category.FOOD), ride(400, "lunch", 2, category = Category.FOOD), ride(950, "Lunch", 0, category = Category.FOOD), ride(45, "Bus home", 1), ride(10, "Old bus", 90))
        val routines = listOf(Routine(1, "Wi-Fi", 3_000_00, Category.BILLS, today), Routine(2, "Train season", 6_000_00, Category.TRANSPORT, today, everyMonths = 3))
        val values = yourValues(txns, routines, listOf(SavedSum(1, "45 + 60 × 2", "My day"), SavedSum(2, "1 + 1")), today)
        assertEquals(listOf("Train season" to 2_000_00L, "Bus home" to 45_00L, "My day" to 165_00L, "Wi-Fi" to 3_000_00L, "Lunch" to 400_00L), values.map { it.name to it.cents })
        assertEquals(Every.MONTH, values.first().every)
    }

    @Test fun `ways are read back as they were written`() {
        val ways = listOf(
            Way("Now", listOf(Cost("Bus | 1", 45_50, 2, Every.DAY, id = 1), Cost("", 0, id = 2))), Way(""),
            Way("Bike", listOf(Cost("Petrol", 150_00, petrol = Petrol(20.5, 40.0, 300_00), id = 3), Cost("Season", 2_000_00, every = Every.MONTH, id = 4))),
        )
        assertEquals(ways, waysFromText(waysToText(ways)))
        assertEquals(emptyList<Way>(), waysFromText(waysToText(emptyList())))
        assertEquals("a b", waysFromText(waysToText(listOf(Way("a\tb")))).single().name)
    }
}
