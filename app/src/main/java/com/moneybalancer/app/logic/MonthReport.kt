package com.moneybalancer.app.logic

import com.moneybalancer.app.model.Budget
import com.moneybalancer.app.model.Category
import com.moneybalancer.app.model.Txn
import com.moneybalancer.app.model.TxnType
import java.time.LocalDate
import java.time.LocalTime
import java.time.YearMonth
import java.time.format.TextStyle
import java.util.Locale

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
data class DailyLimit(val perDayCents: Long, val spentTodayCents: Long, val lastDay: LocalDate) {
    val leftTodayCents get() = perDayCents - spentTodayCents
}

data class SpendBar(val label: String, val cents: Long)

data class DayGroup(val date: LocalDate, val txns: List<Txn>)

data class MonthReport(
    /** All money in minus all money out, up to now or to the end of a past month. */
    val balanceCents: Long,
    val incomeCents: Long,
    val spentCents: Long,
    val previousSpentCents: Long,
    val days: List<DayGroup>,
    val byCategory: List<CategorySpend>,
    val budgets: List<BudgetStatus>,
    /** Null for past months, and when there is no money left to share out. */
    val daily: DailyLimit?,
    /** The last seven days for the current month; each week for a past one. */
    val spendBars: List<SpendBar>,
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

    return MonthReport(
        balanceCents = balance,
        incomeCents = inMonth
            .filter { it.category.type == TxnType.INCOME && it.category != Category.STARTING_BALANCE }
            .sumOf { it.amountCents },
        spentCents = spent,
        previousSpentCents = txns
            .filter { it.category.type == TxnType.EXPENSE && YearMonth.from(it.date) == previous }
            .sumOf { it.amountCents },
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
        daily = if (isCurrent) dailyLimit(txns, balance, today) else null,
        spendBars = if (isCurrent) lastSevenDays(txns, today) else weeksOf(expenses, month),
        monthPassed = if (isCurrent) today.dayOfMonth.toFloat() / month.lengthOfMonth() else null,
    )
}

private fun List<Txn>.spentOn(date: LocalDate) =
    filter { it.date == date && it.category.type == TxnType.EXPENSE }.sumOf { it.amountCents }

private fun dailyLimit(txns: List<Txn>, balance: Long, today: LocalDate): DailyLimit? {
    val spentToday = txns.spentOn(today)
    val hadThisMorning = balance + spentToday
    if (hadThisMorning <= 0) return null
    // To the end of the month, but always at least a week ahead: otherwise the last days of a
    // month would invite spending everything and leave nothing for the next one.
    val lastDay = maxOf(today.withDayOfMonth(today.lengthOfMonth()), today.plusDays(6))
    val days = lastDay.toEpochDay() - today.toEpochDay() + 1
    // Whole rupees, rounded down, so following the figure never overspends.
    return DailyLimit(hadThisMorning / days / 100 * 100, spentToday, lastDay)
}

private fun lastSevenDays(txns: List<Txn>, today: LocalDate) = (6L downTo 0L).map { ago ->
    val date = today.minusDays(ago)
    SpendBar(date.dayOfWeek.getDisplayName(TextStyle.SHORT, Locale.ENGLISH), txns.spentOn(date))
}

private fun weeksOf(expenses: List<Txn>, month: YearMonth) =
    (1..month.lengthOfMonth()).chunked(7).map { days ->
        SpendBar(
            if (days.size == 1) "${days[0]}" else "${days.first()}–${days.last()}",
            expenses.filter { it.date.dayOfMonth in days }.sumOf { it.amountCents },
        )
    }
