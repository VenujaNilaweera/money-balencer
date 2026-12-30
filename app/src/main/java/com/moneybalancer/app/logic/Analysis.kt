package com.moneybalancer.app.logic

import com.moneybalancer.app.model.Category
import com.moneybalancer.app.model.KokoRound
import com.moneybalancer.app.model.Routine
import com.moneybalancer.app.model.Txn
import com.moneybalancer.app.model.TxnType
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.TextStyle
import java.util.Locale
import kotlin.math.abs
import kotlin.math.sqrt

/** The days looked at, both included. */
data class Span(val from: LocalDate, val to: LocalDate) {
    val days get() = (to.toEpochDay() - from.toEpochDay() + 1).toInt()
    operator fun contains(date: LocalDate) = date in from..to

    /**
     * What it is compared with. A month so far is held against the same days of the month before,
     * not all of it, and a whole month against a whole month.
     */
    val before: Span
        get() = when {
            from.dayOfMonth == 1 && YearMonth.from(from) == YearMonth.from(to) -> {
                val month = YearMonth.from(from).minusMonths(1)
                val last = if (to.dayOfMonth == to.lengthOfMonth()) month.lengthOfMonth() else minOf(to.dayOfMonth, month.lengthOfMonth())
                Span(month.atDay(1), month.atDay(last))
            }
            from.dayOfMonth == 1 && to.dayOfMonth == to.lengthOfMonth() -> {
                val months = (to.year - from.year) * 12L + to.monthValue - from.monthValue + 1
                Span(from.minusMonths(months), from.minusDays(1))
            }
            else -> Span(from.minusDays(days.toLong()), from.minusDays(1))
        }
}

data class Slice(val category: Category, val cents: Long, val percent: Int, val beforeCents: Long)
/** What went on one kind of spending within a bar. */
data class BarPart(val category: Category, val cents: Long)

/** One bar: a day, or a few days together, with the same days of the period before. Both are split by category. */
data class SpendBar(val label: String, val parts: List<BarPart>, val before: List<BarPart>) {
    val cents get() = parts.sumOf { it.cents }
    val beforeCents get() = before.sumOf { it.cents }
}

data class SpendBars(
    val bars: List<SpendBar>,
    /** What the period before had cost by the same day, so a month so far isn't held against a whole one. */
    val beforeCents: Long,
    /** Every category in the bars, the one with the most money first. Bars are stacked in this order. */
    val categories: List<Category>,
) {
    val cents get() = bars.sumOf { it.cents }
}

data class MonthLine(val month: YearMonth, val inCents: Long, val outCents: Long)

data class LookBack(
    val totalCents: Long,
    /** Null when there is nothing before the span to compare with. */
    val beforeCents: Long?,
    /** Every category with spending, most first, ticked or not. */
    val slices: List<Slice>,
    /** The last seven days when the span ends today, otherwise its weeks. Null for whole months and long spans. */
    val bars: SpendBars?,
    val months: List<MonthLine>,
    val findings: List<String>,
)

/** Only [ticked] categories count in the totals and findings; null means all of them. */
fun lookBack(txns: List<Txn>, span: Span, ticked: Set<Category>?, today: LocalDate): LookBack {
    fun counts(txn: Txn) = txn.category.type == TxnType.EXPENSE && (ticked == null || txn.category in ticked)
    val spent = txns.filter { it.category.type == TxnType.EXPENSE }
    val now = spent.filter { it.date in span }
    val before = spent.filter { it.date in span.before }
    val hasBefore = spent.any { it.date < span.from }
    val total = now.filter(::counts).sumOf { it.amountCents }
    val beforeBy = before.groupBy { it.category }.mapValues { (_, list) -> list.sumOf { it.amountCents } }
    val slices = now.groupBy { it.category }.map { (category, list) ->
        val cents = list.sumOf { it.amountCents }
        val share = if (total > 0 && (ticked == null || category in ticked)) ((cents * 100 + total / 2) / total).toInt() else 0
        Slice(category, cents, share, beforeBy[category] ?: 0)
    }.sortedByDescending { it.cents }
    val last = YearMonth.from(span.to)
    return LookBack(
        totalCents = total,
        beforeCents = before.filter(::counts).sumOf { it.amountCents }.takeIf { hasBefore },
        slices = slices,
        bars = when {
            span.to == today -> lastSevenDays(spent.filter(::counts), today)
            // [monthInWeeks] shows a month.
            span.days > 31 || span.from.dayOfMonth == 1 && span.to == YearMonth.from(span.from).atEndOfMonth() -> null
            else -> weeksOf(spent.filter(::counts), span)
        },
        months = (5L downTo 0L).map { ago ->
            val month = last.minusMonths(ago)
            val inMonth = txns.filter { YearMonth.from(it.date) == month }
            MonthLine(
                month,
                inMonth.filter { it.category.type == TxnType.INCOME && it.category != Category.STARTING_BALANCE }.sumOf { it.amountCents },
                inMonth.filter(::counts).sumOf { it.amountCents },
            )
        },
        findings = findings(now.filter(::counts), before.filter(::counts), span, hasBefore, today),
    )
}

/** Next to each day stands the same weekday of the week before. */
private fun lastSevenDays(spent: List<Txn>, today: LocalDate) = barsOf(
    spent, today,
    (6L downTo 0L).map { ago ->
        val date = today.minusDays(ago)
        Triple(date.dayOfWeek.getDisplayName(TextStyle.SHORT, Locale.ENGLISH), listOf(date), listOf(date.minusDays(7)))
    },
)

private fun weeksOf(spent: List<Txn>, span: Span): SpendBars {
    val before = span.before
    return barsOf(
        spent, span.to,
        (0L until span.days).chunked(7).map { days ->
            val dates = days.map(span.from::plusDays)
            Triple(weekLabel(dates), dates, days.map(before.from::plusDays).filter { it <= before.to })
        },
    )
}

/**
 * All of [month] in weeks from the 1st on, each next to the same days of the month before.
 * Only [ticked] categories count; null means all of them.
 */
fun monthInWeeks(txns: List<Txn>, month: YearMonth, ticked: Set<Category>?, today: LocalDate): SpendBars {
    val old = month.minusMonths(1)
    return barsOf(
        txns.filter { it.category.type == TxnType.EXPENSE && (ticked == null || it.category in ticked) }, today,
        (1..month.lengthOfMonth()).chunked(7).map { days ->
            val dates = days.map(month::atDay)
            // The last days of a longer month before count with its last week.
            val last = if (days.last() == month.lengthOfMonth()) old.lengthOfMonth() else minOf(days.last(), old.lengthOfMonth())
            Triple(weekLabel(dates), dates, (days.first()..last).map(old::atDay))
        },
    )
}

private fun weekLabel(days: List<LocalDate>) =
    if (days.size == 1) "${days[0].dayOfMonth}" else "${days.first().dayOfMonth}–${days.last().dayOfMonth}"

private fun barsOf(spent: List<Txn>, until: LocalDate, columns: List<Triple<String, List<LocalDate>, List<LocalDate>>>): SpendBars {
    val byDate = spent.groupBy { it.date }
    fun on(days: List<LocalDate>) = days.flatMap { byDate[it].orEmpty() }.groupBy { it.category }.mapValues { (_, l) -> l.sumOf { it.amountCents } }
    val sums = columns.map { (label, days, before) -> Triple(label, on(days), on(before)) }
    fun total(of: (Triple<String, Map<Category, Long>, Map<Category, Long>>) -> Map<Category, Long>, category: Category) = sums.sumOf { of(it)[category] ?: 0 }
    val order = sums.flatMap { it.second.keys + it.third.keys }.distinct()
        .sortedWith(compareByDescending<Category> { c -> total({ it.second }, c) }.thenByDescending { c -> total({ it.third }, c) })
    fun parts(of: Map<Category, Long>) = order.mapNotNull { c -> of[c]?.let { BarPart(c, it) } }
    val now = columns.flatMap { it.second }
    val before = columns.flatMap { it.third }
    // A period that is still running is compared by as many days as have passed.
    val passed = now.count { it <= until }
    val fair = if (passed == now.size) before else before.sorted().take(passed)
    return SpendBars(sums.map { (label, a, b) -> SpendBar(label, parts(a), parts(b)) }, on(fair).values.sum(), order)
}

/** Up to three plain sentences, the most useful first. Small differences aren't worth a sentence. */
private fun findings(now: List<Txn>, before: List<Txn>, span: Span, hasBefore: Boolean, today: LocalDate): List<String> = buildList {
    if (now.isEmpty()) return@buildList
    val total = now.sumOf { it.amountCents }
    if (hasBefore && before.isNotEmpty()) {
        val old = before.groupBy { it.category }.mapValues { (_, l) -> l.sumOf { it.amountCents } }
        val new = now.groupBy { it.category }.mapValues { (_, l) -> l.sumOf { it.amountCents } }
        val changes = (old.keys + new.keys).map { it to (new[it] ?: 0) - (old[it] ?: 0) }
            .filter { abs(it.second) >= maxOf(200_00L, total / 20) }
        changes.maxByOrNull { it.second }?.takeIf { it.second > 0 }?.let { (c, by) -> add("${c.label} went up by ${formatRupees(roundRupees(by))}.") }
        changes.minByOrNull { it.second }?.takeIf { it.second < 0 }?.let { (c, by) -> add("${c.label} went down by ${formatRupees(roundRupees(-by))}.") }
    }
    if (span.days >= 21) {
        val until = minOf(span.to, today)
        val own = now.filterNot { it.isPlanned }
        val perDay = DayOfWeek.entries.mapNotNull { day ->
            val times = generateSequence(span.from) { it.plusDays(1) }.takeWhile { it <= until }.count { it.dayOfWeek == day }
            if (times < 3) null else day to own.filter { it.date.dayOfWeek == day }.sumOf { it.amountCents } / times
        }
        val average = perDay.map { it.second }.average()
        perDay.maxByOrNull { it.second }?.takeIf { average > 0 && it.second > average * 1.4 }?.let { (day, cents) ->
            add("${day.getDisplayName(TextStyle.FULL, Locale.ENGLISH)}s cost you the most, about ${formatRupees(roundRupees(cents))} each.")
        }
    }
    val biggest = now.maxBy { it.amountCents }
    if (now.size >= 4 && biggest.amountCents * 100 >= total * 15) {
        add("The biggest single payment was ${formatRupees(biggest.amountCents)} for ${biggest.note.ifBlank { biggest.category.label }}.")
    }
}.take(3)

internal fun roundRupees(cents: Long) = (cents + 50) / 100 * 100

/** The days with the most spending on [category], most first. */
fun dearestDays(txns: List<Txn>, category: Category, span: Span): List<Pair<LocalDate, Long>> =
    txns.filter { it.category == category && it.date in span }.groupBy { it.date }
        .map { (date, list) -> date to list.sumOf { it.amountCents } }.sortedByDescending { it.second }.take(3)

/** A circle in a packed chart. Its area, not its width, stands for the money. */
data class Bubble(val slice: Slice, val x: Float, val y: Float, val radius: Float)

/**
 * Places circles so they touch but don't overlap: the largest in the middle, each next one in the
 * free spot closest to the middle. Coordinates are around 0,0, in the units of [radius].
 */
fun packBubbles(slices: List<Slice>): List<Bubble> {
    val placed = mutableListOf<Bubble>()
    val largest = slices.maxOfOrNull { it.cents } ?: return placed
    for (slice in slices.sortedByDescending { it.cents }) {
        // Too small to see or tap otherwise; the figures are always there to read.
        val radius = maxOf(sqrt(slice.cents.toDouble() / largest).toFloat(), 0.3f)
        fun isFree(x: Float, y: Float) = placed.all { (it.x - x).let { d -> d * d } + (it.y - y).let { d -> d * d } >= (it.radius + radius).let { d -> d * d } * 0.999f }
        if (placed.isEmpty()) {
            placed += Bubble(slice, 0f, 0f, radius)
            continue
        }
        val spots = buildList {
            for (i in placed.indices) {
                val a = placed[i]
                for (step in 0 until 24) {
                    val angle = step * Math.PI.toFloat() / 12
                    add((a.x + (a.radius + radius) * kotlin.math.cos(angle)) to (a.y + (a.radius + radius) * kotlin.math.sin(angle)))
                }
                for (j in i + 1 until placed.size) addAll(touching(a, placed[j], radius))
            }
        }
        // A little wider than tall, like the space on a phone's screen.
        val (x, y) = spots.filter { isFree(it.first, it.second) }.minBy { (x, y) -> x * x + y * y * 1.5f }
        placed += Bubble(slice, x, y, radius)
    }
    return placed
}

/** The two places where a circle of [radius] touches both [a] and [b]. */
private fun touching(a: Bubble, b: Bubble, radius: Float): List<Pair<Float, Float>> {
    val ra = a.radius + radius
    val rb = b.radius + radius
    val dx = b.x - a.x
    val dy = b.y - a.y
    val apart = sqrt(dx * dx + dy * dy)
    if (apart > ra + rb || apart == 0f) return emptyList()
    val along = (ra * ra - rb * rb + apart * apart) / (2 * apart)
    val aside = sqrt(maxOf(0f, ra * ra - along * along))
    val x = a.x + along * dx / apart
    val y = a.y + along * dy / apart
    return listOf(x + aside * dy / apart to y - aside * dx / apart, x - aside * dy / apart to y + aside * dx / apart)
}

/** What the user changed in next month's plan. Everything else comes from the entries. */
data class Plan(val incomeCents: Long? = null, val amounts: Map<Category, Long> = emptyMap()) {
    fun write() = (listOfNotNull(incomeCents?.let { "INCOME $it" }) + amounts.map { "${it.key.name} ${it.value}" }).joinToString(",")

    companion object {
        fun read(text: String): Plan {
            val parts = text.split(',').mapNotNull { part ->
                part.substringAfter(' ', "").toLongOrNull()?.takeIf { it >= 0 }?.let { part.substringBefore(' ') to it }
            }.toMap()
            return Plan(parts["INCOME"], parts.mapNotNull { (name, cents) -> Category.entries.find { it.name == name }?.let { it to cents } }.toMap())
        }
    }
}

data class PlanLine(
    val category: Category,
    /** Day-to-day spending, without what is booked by itself. */
    val cents: Long,
    val usualCents: Long,
)

data class MonthPlan(
    val month: YearMonth,
    val incomeCents: Long,
    val usualIncomeCents: Long,
    /** Routines and Koko rounds that fall in the month. */
    val fixed: List<Upcoming>,
    val lines: List<PlanLine>,
    /** Fixed amounts by category, since a monthly limit covers both. */
    val fixedBy: Map<Category, Long>,
) {
    val fixedCents get() = fixed.sumOf { it.amountCents }
    val leftCents get() = incomeCents - fixedCents - lines.sumOf { it.cents }
}

/** Next month from real spending: the average of up to three past months, changed where [plan] says so. */
fun planMonth(txns: List<Txn>, routines: List<Routine>, rounds: List<KokoRound>, plan: Plan, today: LocalDate): MonthPlan {
    val month = YearMonth.from(today).plusMonths(1)
    val names = routines.map { it.name.trim().lowercase() }.toSet()
    val own = txns.filterNot { it.isPlanned || it.note.trim().lowercase() in names }
    val first = txns.filter { it.category != Category.STARTING_BALANCE }.minOfOrNull { it.date }
    // Past months that were noted from about their start; before that there is nothing better than the days so far.
    val past = (1L..3L).map { YearMonth.from(today).minusMonths(it) }.filter { first != null && it.atDay(7) >= first }
    fun usual(which: (Txn) -> Boolean): Long {
        val chosen = own.filter(which)
        if (past.isNotEmpty()) return chosen.filter { YearMonth.from(it.date) in past }.sumOf { it.amountCents } / past.size
        val start = first ?: return 0
        val days = (today.toEpochDay() - maxOf(start, today.withDayOfMonth(1)).toEpochDay() + 1).coerceAtLeast(1)
        return chosen.filter { YearMonth.from(it.date) == YearMonth.from(today) }.sumOf { it.amountCents } * month.lengthOfMonth() / days
    }
    /** What began only this month has no past to go by. */
    fun soFar(which: (Txn) -> Boolean) = own.filter { YearMonth.from(it.date) == YearMonth.from(today) && which(it) }.sumOf { it.amountCents }
    fun tidy(cents: Long) = (cents + 50_00) / 100_00 * 100_00 // to the nearest hundred rupees
    val income = txns.filter { it.category.type == TxnType.INCOME && it.category != Category.STARTING_BALANCE }
    val before = income.filter { YearMonth.from(it.date) in past }.sumOf { it.amountCents }
    // Money such as a salary comes once, so the days so far aren't scaled up to a month.
    val usualIncome = if (before > 0) before / past.size
    else income.filter { YearMonth.from(it.date) == YearMonth.from(today) }.sumOf { it.amountCents }
    val lines = Category.of(TxnType.EXPENSE).mapNotNull { category ->
        val usual = tidy(usual { it.category == category }).takeIf { it > 0 } ?: tidy(soFar { it.category == category })
        val cents = plan.amounts[category] ?: usual
        if (usual == 0L && category !in plan.amounts) null else PlanLine(category, cents, usual)
    }.sortedByDescending { it.usualCents }
    val inMonth = upcoming(routines, rounds, month.atDay(1).minusDays(1), month.atEndOfMonth())
    val fixedBy = HashMap<Category, Long>()
    routines.forEach { r ->
        generateSequence(r) { it.movedOn() }.dropWhile { it.nextDate < month.atDay(1) }.takeWhile { it.nextDate <= month.atEndOfMonth() }
            .forEach { fixedBy.merge(r.category, it.amountCents, Long::plus) }
    }
    rounds.filter { !it.isPaid && YearMonth.from(it.date) == month }.forEach { fixedBy.merge(it.category, it.amountCents, Long::plus) }
    return MonthPlan(month, plan.incomeCents ?: tidy(usualIncome), tidy(usualIncome), inMonth, lines, fixedBy)
}

/** The limits a plan stands for: day-to-day money and what is booked by itself, together. */
fun MonthPlan.limits(): Map<Category, Long> =
    (lines.associate { it.category to it.cents }.toList() + fixedBy.toList())
        .groupBy({ it.first }, { it.second }).mapValues { it.value.sum() }.filterValues { it > 0 }
