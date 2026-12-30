package com.moneybalancer.app.logic

import com.moneybalancer.app.model.Category
import com.moneybalancer.app.model.Comparison
import com.moneybalancer.app.model.Cost
import com.moneybalancer.app.model.Every
import com.moneybalancer.app.model.Petrol
import com.moneybalancer.app.model.Routine
import com.moneybalancer.app.model.SavedSum
import com.moneybalancer.app.model.Txn
import com.moneybalancer.app.model.TxnType
import com.moneybalancer.app.model.Way
import com.moneybalancer.app.model.minuteOfDay
import java.math.RoundingMode
import java.time.LocalDate
import kotlin.math.roundToLong

const val DAYS_A_MONTH = 30
const val WORKDAYS_A_MONTH = 22

/** What it comes to in a month with [days] days that count. */
fun Cost.aMonth(days: Int): Long = when (every) {
    Every.DAY -> cents * times * days
    Every.WEEK -> (cents * times * 52 / 12.0).roundToLong()
    Every.MONTH -> cents * times
}

fun Way.aMonth(days: Int): Long = costs.sumOf { it.aMonth(days) }

/** The cheapest way, and what it saves against [other]: the first way, or the next cheapest when it is the first. */
data class Verdict(val cheapest: Way, val other: Way, val cents: Long, val isFirst: Boolean)

/** Null until two ways have a cost. */
fun Comparison.verdict(): Verdict? {
    val known = ways.filter { it.aMonth(days) > 0 }.sortedBy { it.aMonth(days) }
    if (known.size < 2) return null
    val cheapest = known.first()
    val first = ways.first()
    val other = if (first === cheapest || first !in known) known[1] else first
    return Verdict(cheapest, other, other.aMonth(days) - cheapest.aMonth(days), first === cheapest)
}

/** A price of the user's own, ready to be put into a comparison or a sum. */
data class Value(val name: String, val cents: Long, val category: Category, val every: Every = Every.DAY, val isPetrol: Boolean = false)

private const val VALUES_LOOK_BACK = 60L
private const val MOST_VALUES = 12

/** The sums that were given a name, the prices paid most often, transport first, and what comes back every month. */
fun yourValues(txns: List<Txn>, routines: List<Routine>, sums: List<SavedSum>, today: LocalDate): List<Value> {
    val named = sums.filter { it.name.isNotBlank() }.mapNotNull { sum ->
        val cents = (Sum.of(sum.text).answer as? Answer.Number)?.value?.movePointRight(2)?.setScale(0, RoundingMode.HALF_UP)?.toLong()
        cents?.takeIf { it in 1..MAX_CENTS }?.let { Value(sum.name, it, Category.OTHER_EXPENSE) }
    }
    val monthly = routines.sortedBy { it.category != Category.TRANSPORT }
        .map { Value(it.name, it.amountCents / it.everyMonths, it.category, Every.MONTH) }
    val paid = txns.filter { it.category.type == TxnType.EXPENSE && it.note.isNotBlank() && it.date > today.minusDays(VALUES_LOOK_BACK) }
        .groupBy { it.note.trim().lowercase() }.values
        .sortedWith(compareBy<List<Txn>> { it.first().category != Category.TRANSPORT }.thenByDescending { it.size })
        .map { same ->
            val latest = same.sortedWith(compareByDescending<Txn> { it.date }.thenByDescending { it.id }).take(10)
            // The usual price; of two that are as usual, the one paid last.
            val usual = latest.groupingBy { it.amountCents }.eachCount().maxBy { it.value }.key
            Value(latest.first().note.trim(), usual, latest.first().category)
        }
    val all = (named + monthly + paid).distinctBy { it.name.lowercase() }
    return (all.filter { it.category == Category.TRANSPORT } + all.filter { it.category != Category.TRANSPORT }).take(MOST_VALUES)
}

/** What getting around costs on a normal day, and how many [days] that was worked out from. */
data class NormalDay(val costs: List<Cost>, val days: Int) {
    val cents get() = costs.sumOf { it.cents * it.times }
}

private val NOT_DAILY = Regex("season|petrol|fuel|diesel|service|repair", RegexOption.IGNORE_CASE)

/** Works with a day or two already. Weekends are left out as soon as there is a workday to go by. */
fun normalDay(txns: List<Txn>, today: LocalDate): NormalDay? {
    val rides = txns.filter {
        it.category == Category.TRANSPORT && it.date <= today && it.date > today.minusDays(45) && !NOT_DAILY.containsMatchIn(it.note)
    }
    val some = rides.filter { it.date.isWorkday }.ifEmpty { rides }
    if (some.isEmpty()) return null
    val dates = some.map { it.date }.distinct().sortedDescending().take(10)
    val costs = some.filter { it.date in dates }.groupBy { it.note.trim().ifBlank { it.category.label }.lowercase() }.values
        .map { same -> same to same.map { it.date }.distinct().size }
        // A taxi on one day of ten isn't part of a normal one.
        .filter { (_, on) -> on * 2 >= dates.size }
        .sortedBy { (same, _) -> same.minOf { it.time?.minuteOfDay ?: (24 * 60) } }
        .mapIndexed { i, (same, on) ->
            val name = same.maxBy { it.id }.note.trim().ifBlank { Category.TRANSPORT.label }
            val price = same.first().amountCents
            if (same.all { it.amountCents == price } && same.size % on == 0) Cost(name, price, same.size / on, id = i + 1)
            // Different fares: what they come to on a day, in whole rupees.
            else Cost(name, (same.sumOf { it.amountCents } / 100.0 / on).roundToLong() * 100, id = i + 1)
        }
    return NormalDay(costs, dates.size)
}

/** Adds [cost], or counts it once more when the same thing is there already: bus and bus is two buses. */
fun Way.with(cost: Cost): Way {
    val same = costs.indexOfFirst { cost.petrol == null && it.petrol == null && it.name.equals(cost.name, true) && it.cents == cost.cents && it.every == cost.every }
    return if (same < 0 || cost.name.isBlank()) copy(costs = costs + cost)
    else copy(costs = costs.mapIndexed { i, old -> if (i == same) old.copy(times = minOf(old.times + cost.times, MOST_TIMES)) else old })
}

const val MOST_TIMES = 20

/** The petrol that was filled in last, so the price and the bike don't have to be typed again. */
fun lastPetrol(comparisons: List<Comparison>): Petrol =
    comparisons.sortedByDescending { it.id }.flatMap { it.ways }.flatMap { it.costs }.mapNotNull { it.petrol }.find { it.cents > 0 } ?: Petrol()
