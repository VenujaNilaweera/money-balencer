package com.moneybalancer.app.logic

import com.moneybalancer.app.model.Category
import com.moneybalancer.app.model.KokoRound
import com.moneybalancer.app.model.Routine
import com.moneybalancer.app.model.Txn
import java.time.LocalDate
import kotlin.math.abs

/** What has to be written down now: new entries, and the routines and rounds they came from. */
data class Due(val txns: List<Txn>, val routines: List<Routine>, val rounds: List<KokoRound>) {
    val isEmpty get() = routines.isEmpty() && rounds.isEmpty()
}

/** Something that will come off the balance on [date]. */
data class Upcoming(val name: String, val amountCents: Long, val date: LocalDate, val isKoko: Boolean)

/** An entry from this many days around the due date counts as the same payment. */
private const val SAME_PAYMENT_DAYS = 3L

/**
 * Books every routine and Koko round whose date has come. A routine that was missed for several
 * months, with the phone off or the app unopened, gets one entry for each date.
 *
 * A payment that is already there, typed in or read from the bank's message, isn't added twice.
 */
fun whatIsDue(routines: List<Routine>, rounds: List<KokoRound>, txns: List<Txn>, today: LocalDate): Due {
    val new = mutableListOf<Txn>()
    fun add(txn: Txn) {
        val isKnown = txns.any {
            it.origin == txn.origin || !it.isPlanned && it.amountCents == txn.amountCents && it.category.type == txn.category.type &&
                abs(it.date.toEpochDay() - txn.date.toEpochDay()) <= SAME_PAYMENT_DAYS &&
                // The bank names the company, not "Wi-Fi", but it is exact about the amount.
                (it.origin.startsWith("sms:") || sharesAWord(it.note, txn.note))
        }
        if (!isKnown) new += txn
    }
    val moved = routines.filter { it.nextDate <= today }.map { routine ->
        var next = routine
        while (next.nextDate <= today) {
            add(Txn(0, next.amountCents, next.category, next.name, next.nextDate, origin = "routine:${routine.id}:${next.nextDate}"))
            next = next.movedOn()
        }
        next
    }
    val paid = rounds.filter { !it.isPaid && it.date <= today }.map { round ->
        add(
            Txn(
                0, round.amountCents, round.category, "${round.shop}, Koko ${round.number} of ${rounds.count { it.purchase == round.purchase }}",
                round.date, origin = "koko:${round.purchase}:${round.number}",
            ),
        )
        round.copy(isPaid = true)
    }
    return Due(new, moved, paid)
}

private fun sharesAWord(a: String, b: String): Boolean {
    fun words(text: String) = text.lowercase().split(Regex("[^\\p{L}\\d]+")).filter { it.length >= 3 }.toSet()
    return words(a).any { it in words(b) }
}

/** Everything planned after [today] through [until], each repeat of a routine on its own. */
fun upcoming(routines: List<Routine>, rounds: List<KokoRound>, today: LocalDate, until: LocalDate): List<Upcoming> {
    val repeats = routines.flatMap { routine ->
        generateSequence(routine) { it.movedOn() }.takeWhile { it.nextDate <= until }
            .map { Upcoming(it.name, it.amountCents, it.nextDate, false) }
    }
    val koko = rounds.filter { !it.isPaid && it.date <= until }.map { Upcoming(it.shop, it.amountCents, it.date, true) }
    return (repeats + koko).filter { it.date > today }.sortedBy { it.date }
}

/** Koko takes the first part at once, the others after 30 and 60 days. */
const val KOKO_DAYS = 30L

/** Three equal parts; the first one takes the cents that don't divide. */
fun kokoRounds(shop: String, totalCents: Long, first: LocalDate, purchase: Long, category: Category): List<KokoRound> {
    val part = totalCents / 3
    return (0..2).map { i ->
        KokoRound(
            purchase = purchase, shop = shop, category = category, number = i + 1,
            amountCents = if (i == 0) totalCents - 2 * part else part, date = first.plusDays(i * KOKO_DAYS),
        )
    }
}
