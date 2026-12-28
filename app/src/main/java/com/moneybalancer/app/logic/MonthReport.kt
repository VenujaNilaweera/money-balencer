package com.moneybalancer.app.logic

import com.moneybalancer.app.model.Budget
import com.moneybalancer.app.model.Category
import com.moneybalancer.app.model.KokoRound
import com.moneybalancer.app.model.Routine
import com.moneybalancer.app.model.Txn
import com.moneybalancer.app.model.TxnType
import java.time.LocalDate
import java.time.LocalTime
import java.time.YearMonth

private val newestFirst = compareByDescending<Txn> { it.date }
    .thenByDescending { it.time ?: LocalTime.MIN }
    .thenByDescending { it.id }

data class CategorySpend(val category: Category, val cents: Long, val percent: Int)

enum class BudgetState { OK, NEAR, OVER }

data class BudgetStatus(
    val category: Category,
    val limitCents: Long,
    val spentCents: Long,
    /** What can go on this each day to stay within the limit. Null for past months or when over. */
    val perDayCents: Long?,
) {
    val leftCents get() = limitCents - spentCents
    val fraction get() = (spentCents.toDouble() / limitCents).coerceIn(0.0, 1.0).toFloat()
    val state
        get() = when {
            spentCents > limitCents -> BudgetState.OVER
            spentCents * 10 >= limitCents * 8 -> BudgetState.NEAR
            else -> BudgetState.OK
        }
}

/** How much can go out each day so the money in hand lasts through [lastDay]. */
data class DailyLimit(
    val perDayCents: Long,
    /** Without what was planned beforehand, such as a bill that was booked today. */
    val spentTodayCents: Long,
    val lastDay: LocalDate,
    /** Kept back for routines and Koko rounds that come before [lastDay] ends. */
    val setAsideCents: Long = 0,
) {
    val leftTodayCents get() = perDayCents - spentTodayCents
}

data class DayGroup(val date: LocalDate, val txns: List<Txn>)

data class MonthReport(
    /** All money in minus all money out, up to now or to the end of a past month. */
    val balanceCents: Long,
    val incomeCents: Long,
    val spentCents: Long,
    val previousSpentCents: Long,
    val spentTodayCents: Long,
    /** Spent on an average day of this month so far, or of a past month. */
    val averageDayCents: Long,
    /** What the month before had cost by the same day. Null when that month was not noted from its start. */
    val previousByNowCents: Long?,
    val days: List<DayGroup>,
    val byCategory: List<CategorySpend>,
    val budgets: List<BudgetStatus>,
    /** Null for past months, and when there is no money left to share out. */
    val daily: DailyLimit?,
    /** How far through the month today is, 0 to 1. Null for past months. */
    val monthPassed: Float?,
) {
    val isCurrentMonth get() = monthPassed != null
}

fun buildMonthReport(
    txns: List<Txn>,
    budgets: List<Budget>,
    month: YearMonth,
    today: LocalDate,
    routines: List<Routine> = emptyList(),
    rounds: List<KokoRound> = emptyList(),
): MonthReport {
    val isCurrent = month == YearMonth.from(today)
    val daysLeft = month.lengthOfMonth() - today.dayOfMonth + 1 // today included
    val balance = txns
        .filter { isCurrent || YearMonth.from(it.date) <= month }
        .sumOf { it.signedCents }
    val inMonth = txns.filter { YearMonth.from(it.date) == month }
    val expenses = inMonth.filter { it.category.type == TxnType.EXPENSE }
    val spent = expenses.sumOf { it.amountCents }
    val perCategory = expenses.groupBy { it.category }
        .mapValues { (_, list) -> list.sumOf { it.amountCents } }
    val previous = month.minusMonths(1)
    val previousExpenses = txns.filter { it.category.type == TxnType.EXPENSE && YearMonth.from(it.date) == previous }
    val first = txns.minOfOrNull { it.date }
    val lastDay = if (isCurrent) today else month.atEndOfMonth()
    // Days before the very first entry were not spent-nothing days; nobody was writing yet.
    val firstDay = maxOf(month.atDay(1), first ?: month.atDay(1))
    val daysNoted = (lastDay.toEpochDay() - firstDay.toEpochDay() + 1).coerceAtLeast(1)

    return MonthReport(
        balanceCents = balance,
        incomeCents = inMonth
            .filter { it.category.type == TxnType.INCOME && it.category != Category.STARTING_BALANCE }
            .sumOf { it.amountCents },
        spentCents = spent,
        previousSpentCents = previousExpenses.sumOf { it.amountCents },
        spentTodayCents = if (isCurrent) expenses.spentOn(today) else 0,
        averageDayCents = spent / daysNoted / 100 * 100,
        previousByNowCents = previousExpenses
            .filter { !isCurrent || it.date.dayOfMonth <= today.dayOfMonth }
            .sumOf { it.amountCents }
            .takeIf { it > 0 && first != null && first <= previous.atDay(7) },
        days = inMonth
            .sortedWith(newestFirst)
            .groupBy { it.date }
            .map { (date, list) -> DayGroup(date, list) },
        byCategory = perCategory
            .map { (category, cents) ->
                CategorySpend(category, cents, ((cents * 100 + spent / 2) / spent).toInt())
            }
            .sortedWith(compareByDescending<CategorySpend> { it.cents }.thenBy { it.category }),
        budgets = budgets
            .sortedBy { it.category }
            .map {
                val spentOnIt = perCategory[it.category] ?: 0
                BudgetStatus(
                    it.category, it.limitCents, spentOnIt,
                    perDayCents = if (isCurrent) {
                        val before = spentOnIt - expenses.filter { t -> t.category == it.category }.spentOn(today)
                        ((it.limitCents - before) / daysLeft / 100 * 100)
                            .takeIf { day -> day > 0 && spentOnIt < it.limitCents }
                    } else null,
                )
            },
        daily = if (isCurrent) dailyLimit(txns, balance, today, routines, rounds) else null,
        monthPassed = if (isCurrent) today.dayOfMonth.toFloat() / month.lengthOfMonth() else null,
    )
}

internal fun List<Txn>.spentOn(date: LocalDate) =
    filter { it.date == date && it.category.type == TxnType.EXPENSE }.sumOf { it.amountCents }

private fun dailyLimit(txns: List<Txn>, balance: Long, today: LocalDate, routines: List<Routine>, rounds: List<KokoRound>): DailyLimit? {
    val spentToday = txns.filterNot { it.isPlanned }.spentOn(today)
    val hadThisMorning = balance + spentToday
    if (hadThisMorning <= 0) return null
    // To the end of the month, but always at least a week ahead: otherwise the last days of a
    // month would invite spending everything and leave nothing for the next one.
    val lastDay = maxOf(today.withDayOfMonth(today.lengthOfMonth()), today.plusDays(6))
    val days = lastDay.toEpochDay() - today.toEpochDay() + 1
    val setAside = upcoming(routines, rounds, today, lastDay).sumOf { it.amountCents }
    // Whole rupees, rounded down, so following the figure never overspends.
    return DailyLimit(maxOf(0, hadThisMorning - setAside) / days / 100 * 100, spentToday, lastDay, setAside)
}
