package com.moneybalancer.app.ui.home

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.moneybalancer.app.R
import com.moneybalancer.app.UiState
import com.moneybalancer.app.bank.cashOut
import com.moneybalancer.app.logic.BudgetState
import com.moneybalancer.app.logic.DailyLimit
import com.moneybalancer.app.logic.MonthReport
import com.moneybalancer.app.logic.formatRupees
import com.moneybalancer.app.model.Account
import com.moneybalancer.app.model.Txn
import com.moneybalancer.app.model.TxnType
import com.moneybalancer.app.ui.accounts.AccountsPanel
import com.moneybalancer.app.ui.bar.barSpace
import com.moneybalancer.app.ui.components.BigAmount
import com.moneybalancer.app.ui.components.EmptyMessage
import com.moneybalancer.app.ui.components.EntryBadge
import com.moneybalancer.app.ui.components.Meter
import com.moneybalancer.app.ui.components.Panel
import com.moneybalancer.app.ui.components.SectionTitle
import com.moneybalancer.app.ui.components.barColor
import com.moneybalancer.app.ui.components.dayLabel
import com.moneybalancer.app.ui.components.monthLabel
import com.moneybalancer.app.ui.components.monthName
import com.moneybalancer.app.ui.components.tabular
import com.moneybalancer.app.ui.components.timeLabel
import com.moneybalancer.app.ui.motion.entryKey
import com.moneybalancer.app.ui.motion.opensPage
import com.moneybalancer.app.ui.theme.isLargeText
import com.moneybalancer.app.ui.theme.moneyColors
import java.time.YearMonth

@Composable
fun HomeScreen(
    state: UiState,
    onOpen: (Txn) -> Unit,
    modifier: Modifier = Modifier,
    /** Shown under the main card of this month. */
    quick: @Composable () -> Unit = {},
    /** Shown under those, once there are entries. */
    notice: @Composable () -> Unit = {},
    onAccount: (Account) -> Unit = {},
) {
    val report = state.report
    LazyColumn(modifier.fillMaxSize(), contentPadding = PaddingValues(16.dp, 0.dp, 16.dp, barSpace)) {
        item { HeroCard(state) }
        if (report.isCurrentMonth) item { Column(Modifier.padding(top = 12.dp)) { quick() } }
        if ((state.txns.isNotEmpty() || state.inbox.isNotEmpty()) && report.isCurrentMonth) item { notice() }
        if (state.accounts.isNotEmpty() && report.isCurrentMonth) item {
            val cash = remember(state.messages, state.txns, state.month) { cashOut(state.month, state.messages, state.txns) }
            AccountsPanel(state.accounts, cash, monthName(state.month), onAccount)
        }
        if (report.incomeCents > 0 || report.spentCents > 0) {
            item { Column(Modifier.padding(top = 12.dp)) { MonthCard(state) } }
        }
        if (report.days.isEmpty()) {
            item {
                if (state.txns.isNotEmpty()) {
                    EmptyMessage(
                        R.drawable.ic_receipt_long,
                        "Nothing in ${monthLabel(state.month)}",
                        "Entries dated in this month show up here.",
                    )
                } else {
                    EmptyMessage(
                        R.drawable.ic_receipt_long,
                        "Add your first spending",
                        "Tap the orange button, type the amount and pick a category. Or scan the bill.",
                    )
                }
            }
        }
        items(report.days, key = { it.date }) { day ->
            val spent = day.txns.filter { it.category.type == TxnType.EXPENSE }.sumOf { it.amountCents }
            Column {
                SectionTitle(
                    dayLabel(day.date),
                    trailing = if (spent > 0) "${formatRupees(spent)} spent" else null,
                )
                Panel { day.txns.forEach { txn -> TxnRow(txn, onClick = { onOpen(txn) }) } }
            }
        }
    }
}

/** What the month has cost so far, on the deep green card. */
@Composable
private fun HeroCard(state: UiState) {
    val report = state.report
    val month = monthName(state.month)
    Surface(
        Modifier.fillMaxWidth(),
        color = moneyColors.hero,
        contentColor = moneyColors.onHero,
        shape = RoundedCornerShape(24.dp),
    ) {
        Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
            Column(Modifier.semantics(mergeDescendants = true) {}) {
                Text("Spent in $month", style = MaterialTheme.typography.bodyLarge)
                BigAmount(report.spentCents, MaterialTheme.typography.displayMedium, quiet = moneyColors.onHeroQuiet)
                comparison(report, state.month)?.let {
                    Text(it, style = MaterialTheme.typography.bodyMedium, color = moneyColors.onHeroQuiet)
                }
            }
            val figures: @Composable (Modifier) -> Unit = { each ->
                if (report.isCurrentMonth) HeroFigure("Today", formatRupees(report.spentTodayCents), each)
                HeroFigure("Daily average", formatRupees(report.averageDayCents), each)
            }
            if (isLargeText) Column(verticalArrangement = Arrangement.spacedBy(8.dp)) { figures(Modifier) }
            else Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) { figures(Modifier.weight(1f)) }
            report.daily?.let { DailyLeft(it) }
        }
    }
}

/** Against the same day of the month before, or against the whole of it once a month is over. */
private fun comparison(report: MonthReport, month: YearMonth): String? {
    val before = report.previousByNowCents ?: return null
    val previous = monthName(month.minusMonths(1))
    val time = if (report.isCurrentMonth) "at this time in $previous" else "in $previous"
    val difference = report.spentCents - before
    return when {
        difference > 0 -> "${formatRupees(difference)} more than $time"
        difference < 0 -> "${formatRupees(-difference)} less than $time"
        else -> "The same as $time"
    }
}

/** Only for those who also note the money they have: what is left of it for today. */
@Composable
private fun DailyLeft(daily: DailyLimit) {
    val left = daily.leftTodayCents
    val state = when {
        left < 0 -> BudgetState.OVER
        daily.spentTodayCents * 10 >= daily.perDayCents * 8 -> BudgetState.NEAR
        else -> BudgetState.OK
    }
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(
            if (left >= 0) "${formatRupees(left)} left for today" else "${formatRupees(-left)} over for today",
            style = MaterialTheme.typography.bodyMedium.tabular,
        )
        val used = if (daily.perDayCents == 0L) 1f
        else (daily.spentTodayCents.toDouble() / daily.perDayCents).coerceIn(0.0, 1.0).toFloat()
        Meter(
            used,
            if (state == BudgetState.OK) moneyColors.onHeroBar else state.barColor,
            track = moneyColors.onHero.copy(alpha = 0.12f),
        )
    }
}

@Composable
private fun HeroFigure(label: String, amount: String, modifier: Modifier) {
    Column(modifier.semantics(mergeDescendants = true) {}) {
        Text(label, style = MaterialTheme.typography.bodyMedium, color = moneyColors.onHeroQuiet)
        Text(amount, style = MaterialTheme.typography.titleMedium.tabular)
    }
}

@Composable
private fun MonthCard(state: UiState) {
    val report = state.report
    Panel {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
            if (report.byCategory.isNotEmpty()) {
                Text("Where it went", style = MaterialTheme.typography.titleSmall)
                MonthRing(report.byCategory)
            }
            // Income is optional, so it is mentioned only once there is some.
            if (report.incomeCents > 0) Row(Modifier.semantics(mergeDescendants = true) {}) {
                Text(
                    "Came in", Modifier.weight(1f),
                    style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(formatRupees(report.incomeCents), style = MaterialTheme.typography.bodyMedium.tabular, fontWeight = FontWeight.SemiBold)
            }
        }
    }
}

@Composable
private fun TxnRow(txn: Txn, onClick: () -> Unit) {
    val isIncome = txn.category.type == TxnType.INCOME
    // The note says it best; the category is already shown by the tile.
    val title = txn.note.ifEmpty { txn.category.label }
    val detail = listOfNotNull(
        txn.category.label.takeIf { txn.note.isNotEmpty() },
        txn.time?.let(::timeLabel),
        when {
            txn.isPlanned -> "added by itself"
            txn.origin.startsWith("sms:") -> "from your bank"
            else -> null
        },
    ).joinToString(", ")
    Row(
        Modifier
            .fillMaxWidth()
            .opensPage(entryKey(txn.id), MaterialTheme.shapes.medium)
            .background(MaterialTheme.colorScheme.surfaceContainerLowest)
            .clickable(onClickLabel = "Edit", onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        EntryBadge(txn.note, txn.category)
        Column(Modifier.weight(1f)) {
            Text(
                title,
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (detail.isNotEmpty()) {
                Text(
                    detail,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        Text(
            if (isIncome) "+" + formatRupees(txn.amountCents) else formatRupees(txn.amountCents),
            style = MaterialTheme.typography.bodyLarge.tabular,
            fontWeight = FontWeight.SemiBold,
            color = if (isIncome) moneyColors.good else MaterialTheme.colorScheme.onSurface,
        )
    }
}
