package com.moneybalancer.app.logic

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

val FIRST_BUTTONS = listOf(QuickButton("Bus", Category.TRANSPORT), QuickButton("Petrol", Category.TRANSPORT), QuickButton("Gym", Category.HEALTH))

/** What a quick button would add right now. The amount is null until it has been used once. */
data class QuickAdd(val button: QuickButton, val note: String, val amountCents: Long?)

private val LocalDate.isWorkday get() = dayOfWeek != DayOfWeek.SATURDAY && dayOfWeek != DayOfWeek.SUNDAY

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

/** The office trips that are usual but not noted today, with their usual fares. Only on a weekday evening. */
fun missingTrips(now: LocalDateTime, txns: List<Txn>): List<Txn> {
    val today = now.toLocalDate()
    if (!today.isWorkday || now.hour < 17) return emptyList()
    val buses = txns.filter { it.category == Category.TRANSPORT && it.note.startsWith("bus", true) }
    val busToday = buses.filter { it.date == today }
    val lastWorkdays = generateSequence(today.minusDays(1)) { it.minusDays(1) }.filter { it.isWorkday }.take(5).toList()
    if (lastWorkdays.count { day -> buses.any { it.date == day } } < 3) return emptyList()
    return listOf(TO_OFFICE to LocalTime.of(7, 30), BUS_HOME to LocalTime.of(17, 30)).mapNotNull { (note, usualTime) ->
        if (busToday.any { it.note.equals(note, true) } || busToday.size >= 2) return@mapNotNull null
        val last = buses.filter { it.note.equals(note, true) }.maxByOrNull { it.id } ?: return@mapNotNull null
        val time = (last.time ?: usualTime).takeIf { it <= now.toLocalTime() } ?: now.toLocalTime()
        Txn(0, last.amountCents, Category.TRANSPORT, note, today, time.truncatedTo(ChronoUnit.MINUTES))
    }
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
