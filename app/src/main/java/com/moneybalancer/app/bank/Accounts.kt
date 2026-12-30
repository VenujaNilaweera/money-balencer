package com.moneybalancer.app.bank

import com.moneybalancer.app.model.Account
import com.moneybalancer.app.model.AccountUse
import com.moneybalancer.app.model.BankMessage
import com.moneybalancer.app.model.MessageState
import com.moneybalancer.app.model.Movement
import com.moneybalancer.app.model.Txn
import com.moneybalancer.app.model.TxnType
import java.time.LocalTime
import java.time.YearMonth
import kotlin.math.abs

/** What the bank told, with the accounts as they are after it. */
class Told(val messages: List<BankMessage>, val accounts: List<Account>)

private val SALARY = Regex("salary|payroll|\\bwages?\\b|\\bpaysheet\\b", RegexOption.IGNORE_CASE)

/** Brings the balances up to date from [messages], which must be in the order they came. Accounts not known yet are added. */
fun followed(messages: List<BankMessage>, accounts: List<Account>): Told {
    val now = accounts.associateByTo(LinkedHashMap()) { it.digits }
    val told = messages.map { message ->
        val digits = message.account ?: return@map message
        val after = message.balanceCents ?: return@map message
        val at = message.date.atTime(message.time ?: LocalTime.MAX.withNano(0))
        val before = now[digits]
        if (before != null && at < before.balanceAt) return@map message
        now[digits] = (before ?: Account(digits, balanceCents = after, balanceAt = at)).copy(balanceCents = after, balanceAt = at).let {
            when {
                it.use != AccountUse.OTHER -> it
                message.movement == Movement.CASH && !message.isMoneyIn || message.movement == Movement.CARD -> it.copy(use = AccountUse.CARD)
                message.isMoneyIn && SALARY.containsMatchIn(message.place) -> it.copy(use = AccountUse.SALARY)
                else -> it
            }
        }
        // For a payment in dollars, what is gone from the account is what it cost.
        val gone = (before?.balanceCents ?: 0) - after
        if (message.amountCents == 0L && message.original != null && message.isPayment && gone > 0) message.copy(amountCents = gone) else message
    }
    return Told(told, now.values.toList())
}

private const val SAME_MOVE_MINUTES = 2

/**
 * Finds money that only moved between the user's own accounts: it left one and came into another at the
 * same time. Returns every message of [new], and those of [before] that turn out to be the other half.
 */
fun withOwnMoves(new: List<BankMessage>, before: List<BankMessage>): List<BankMessage> {
    val halves = (before + new).filter { it.movement == Movement.TRANSFER && it.account != null && it.time != null }
    val others = HashMap<String, BankMessage>()
    halves.filter { !it.isMoneyIn }.forEach { out ->
        val into = halves.find {
            it.isMoneyIn && it.key !in others && it.amountCents == out.amountCents && it.account != out.account &&
                abs(it.date.atTime(it.time).minuteOfAll - out.date.atTime(out.time).minuteOfAll) <= SAME_MOVE_MINUTES
        } ?: return@forEach
        others[out.key] = into
        others[into.key] = out
    }
    return (before.filter { it.key in others } + new).map { message ->
        val other = others[message.key] ?: return@map message
        message.copy(movement = Movement.OWN, place = other.account!!, state = MessageState.NOTED, entryId = null, warning = null)
    }
}

private val java.time.LocalDateTime.minuteOfAll get() = toLocalDate().toEpochDay() * 24 * 60 + hour * 60 + minute

/** Cash taken out in a month, and how much of it is noted as spent so far. */
data class CashOut(val takenCents: Long, val notedCents: Long) {
    val leftCents get() = maxOf(0, takenCents - notedCents)
}

/** Null when no cash was taken out. Whatever the bank didn't report itself was paid in cash. */
fun cashOut(month: YearMonth, messages: List<BankMessage>, txns: List<Txn>): CashOut? {
    val taken = messages.filter { it.movement == Movement.CASH && !it.isMoneyIn && YearMonth.from(it.date) == month }
    if (taken.isEmpty()) return null
    val first = taken.minOf { it.date }
    val byBank = messages.mapNotNull { it.entryId }.toSet()
    val noted = txns.filter {
        it.category.type == TxnType.EXPENSE && it.id !in byBank && it.origin.isEmpty() && it.date >= first && YearMonth.from(it.date) == month
    }
    return CashOut(taken.sumOf { it.amountCents }, noted.sumOf { it.amountCents })
}
