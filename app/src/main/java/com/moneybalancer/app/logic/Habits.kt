package com.moneybalancer.app.logic

import com.moneybalancer.app.model.BankMessage
import com.moneybalancer.app.model.Category
import com.moneybalancer.app.model.Routine
import com.moneybalancer.app.model.Txn
import com.moneybalancer.app.model.TxnType
import com.moneybalancer.app.model.minuteOfDay
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.temporal.ChronoUnit
import kotlin.math.abs

const val TO_OFFICE = "Bus to office"
const val BUS_HOME = "Bus home"

/** A button that adds something bought often. */
data class QuickButton(val name: String, val category: Category)

val FIRST_BUTTONS = listOf(QuickButton("Bus", Category.TRANSPORT), QuickButton("Petrol", Category.TRANSPORT))

/** What a quick button would add right now. The amount is null until it has been used once. */
data class QuickAdd(val button: QuickButton, val note: String, val amountCents: Long?)

internal val LocalDate.isWorkday get() = dayOfWeek != DayOfWeek.SATURDAY && dayOfWeek != DayOfWeek.SUNDAY

fun quickAdd(button: QuickButton, now: LocalDateTime, txns: List<Txn>): QuickAdd {
    val note = tripName(button.name, now, txns)
    val alike = txns.filter { it.category == button.category }.sortedByDescending { it.id }
    val last = alike.find { it.note.equals(note, true) } ?: alike.find { it.note.startsWith(button.name, true) }
    return QuickAdd(button, note, last?.amountCents)
}

/**
 * "Bus" on a weekday morning is the bus to the office, in the evening the bus home. Once there are
 * a few trips to learn from, the name used most around this time counts instead.
 */
fun tripName(name: String, now: LocalDateTime, txns: List<Txn>): String {
    if (!name.equals("bus", ignoreCase = true)) return name
    val isWorkday = now.toLocalDate().isWorkday
    val alike = txns.filter { txn ->
        txn.note.startsWith("bus", true) && txn.time != null && txn.date.isWorkday == isWorkday &&
            abs(txn.time.minuteOfDay - now.toLocalTime().minuteOfDay) <= 90
    }.sortedByDescending { it.id }.take(12)
    val usual = alike.groupingBy { it.note }.eachCount().maxByOrNull { it.value }
    return when {
        usual != null && usual.value >= 3 -> usual.key
        !isWorkday -> "Bus"
        now.hour in 4..11 -> TO_OFFICE
        now.hour in 14..22 -> BUS_HOME
        else -> "Bus"
    }
}

/** What an entry is called: its note, or its category when only that was tapped. */
private val Txn.reason get() = note.trim().ifBlank { category.label }.lowercase()

/** Tells one usual expense of a day from the others, also after the app was closed. */
val Txn.usualKey get() = "$date ${time?.minuteOfDay ?: ""} $reason"

private const val DAYS_LOOKED_AT = 5
private const val DAYS_TO_BE_USUAL = 3
/** Two teas further apart than this are two habits. */
private const val ONE_OCCASION_MINUTES = 120
/** It is asked for only once it is late, since most people note it themselves. */
private const val LATE_MINUTES = 30
private const val MOST_ASKED = 6

/**
 * What is bought on most days at about this time for about the same amount, but isn't noted today:
 * the bus, lunch, a tea. Workdays are compared with workdays and weekends with weekends.
 */
fun usualToday(now: LocalDateTime, txns: List<Txn>, waiting: List<BankMessage> = emptyList()): List<Txn> {
    val today = now.toLocalDate()
    val minute = now.toLocalTime().minuteOfDay
    val lastDays = generateSequence(today.minusDays(1)) { it.minusDays(1) }.filter { it.isWorkday == today.isWorkday }.take(DAYS_LOOKED_AT).toSet()
    val habits = txns
        // What the bank reports comes by itself, and so do routines.
        .filter { it.category.type == TxnType.EXPENSE && it.origin.isEmpty() && it.date in lastDays }
        .groupBy { it.reason to it.category }.values
        .flatMap { occasions(it) }
        .mapNotNull { usualOf(it, today) }

    // Every entry of today answers for one habit: first by its name, then by what it cost or when it was.
    val open = habits.toMutableList()
    val others = txns.filter { it.date == today && it.category.type == TxnType.EXPENSE && !it.isPlanned }.filter { entry ->
        val same = open.filter { it.reason == entry.reason }.minByOrNull { minutesApart(it, entry) ?: 0 }
        same == null || !open.remove(same)
    }
    others.forEach { entry ->
        open.filter { it.category == entry.category && (it.amountCents == entry.amountCents || (minutesApart(it, entry) ?: 0) <= 90) }
            .minByOrNull { minutesApart(it, entry) ?: 0 }?.let { open.remove(it) }
    }
    waiting.filter { it.date == today && !it.isMoneyIn }.forEach { payment -> open.find { it.amountCents == payment.amountCents }?.let { open.remove(it) } }

    return open.filter { (it.time?.minuteOfDay ?: EVENING) + LATE_MINUTES <= minute }
        .sortedBy { it.time ?: LocalTime.MAX }.take(MOST_ASKED)
}

/** Something without a time is asked for in the evening. */
private const val EVENING = 18 * 60

private fun minutesApart(a: Txn, b: Txn): Int? = if (a.time == null || b.time == null) null else abs(a.time.minuteOfDay - b.time.minuteOfDay)

/** Splits entries of one name into those of the morning, the afternoon and so on. */
private fun occasions(same: List<Txn>): List<List<Txn>> {
    val (timed, untimed) = same.partition { it.time != null }
    val groups = mutableListOf<MutableList<Txn>>()
    timed.sortedBy { it.time }.forEach { txn ->
        val last = groups.lastOrNull()
        if (last != null && minutesApart(last.last(), txn)!! <= ONE_OCCASION_MINUTES) last += txn else groups += mutableListOf(txn)
    }
    if (untimed.isNotEmpty()) (groups.maxByOrNull { it.size } ?: mutableListOf<Txn>().also { groups += it }) += untimed
    return groups
}

/** Today's entry for a habit, or null when these entries aren't one. */
private fun usualOf(entries: List<Txn>, today: LocalDate): Txn? {
    val latest = entries.maxBy { it.date.toEpochDay() * 24 * 60 + (it.time?.minuteOfDay ?: 0) }
    val commonest = entries.groupingBy { it.amountCents }.eachCount().maxBy { it.value }.key
    // A new fare counts at once if it is close to the old one; a single feast doesn't.
    val cents = listOf(latest.amountCents, commonest).find { amount ->
        entries.filter { abs(it.amountCents - amount) <= amount / 5 }.distinctBy { it.date }.size >= DAYS_TO_BE_USUAL
    } ?: return null
    val times = entries.mapNotNull { it.time }.sorted()
    return Txn(0, cents, latest.category, latest.note.trim(), today, times.getOrNull(times.size / 2)?.truncatedTo(ChronoUnit.MINUTES))
}

/** Something paid in each of the last three months around the same day, for about the same amount. */
fun likelyRoutine(txns: List<Txn>, routines: List<Routine>, dismissed: Set<String>, today: LocalDate): Routine? {
    val known = routines.map { it.name.lowercase() }.toSet() + dismissed
    return txns.filter { it.category.type == TxnType.EXPENSE && !it.isPlanned && it.note.isNotBlank() && it.date > today.minusMonths(4) }
        .groupBy { it.note.trim().lowercase() }
        .filterKeys { it !in known }
        .values.mapNotNull { same ->
            val perMonth = same.groupBy { it.date.withDayOfMonth(1) }
            // Paid several times a month, it is a habit such as lunch, not a bill.
            if (perMonth.size < 3 || perMonth.values.any { it.size > 1 }) return@mapNotNull null
            val latest = same.maxBy { it.date }
            val isSteady = same.all { abs(it.amountCents - latest.amountCents) <= latest.amountCents / 5 } &&
                same.all { dayDistance(it.date.dayOfMonth, latest.date.dayOfMonth) <= 5 }
            if (!isSteady) return@mapNotNull null
            var routine = Routine(name = latest.note.trim(), amountCents = latest.amountCents, category = latest.category, nextDate = latest.date).movedOn()
            while (routine.nextDate <= today) routine = routine.movedOn()
            routine
        }.maxByOrNull { it.amountCents }
}

/** The 30th and the 2nd are three days apart. */
private fun dayDistance(a: Int, b: Int) = abs(a - b).let { minOf(it, 31 - it) }
