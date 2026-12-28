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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.moneybalancer.app.R
import com.moneybalancer.app.UiState
import com.moneybalancer.app.logic.DailyLimit
import com.moneybalancer.app.logic.MonthReport
import com.moneybalancer.app.logic.formatRupees
import com.moneybalancer.app.model.Txn
import com.moneybalancer.app.model.TxnType
import com.moneybalancer.app.ui.components.BigAmount
import com.moneybalancer.app.ui.components.CategoryTile
import com.moneybalancer.app.ui.components.EmptyMessage
import com.moneybalancer.app.ui.components.Meter
import com.moneybalancer.app.ui.components.Panel
import com.moneybalancer.app.ui.components.SectionTitle
import com.moneybalancer.app.ui.components.StatusPill
import com.moneybalancer.app.ui.components.dayLabel
import com.moneybalancer.app.ui.components.monthLabel
import com.moneybalancer.app.ui.components.monthName
import com.moneybalancer.app.ui.components.shortDate
import com.moneybalancer.app.ui.components.tabular
import com.moneybalancer.app.ui.components.timeLabel
import com.moneybalancer.app.ui.motion.entryKey
import com.moneybalancer.app.ui.motion.opensPage
import com.moneybalancer.app.ui.theme.moneyColors
import kotlin.math.abs

@Composable
fun HomeScreen(
    state: UiState,
    onOpen: (Txn) -> Unit,
    modifier: Modifier = Modifier,
    /** Shown under the main card of this month, once there are entries. */
    notice: @Composable () -> Unit = {},
) {
    val report = state.report
    LazyColumn(modifier.fillMaxSize(), contentPadding = PaddingValues(16.dp, 0.dp, 16.dp, 24.dp)) {
        item { HeroCard(state) }
        if (state.txns.isNotEmpty() && report.isCurrentMonth) item { notice() }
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
                        "Start with what you have",
                        "Add an entry called “starting balance” with the money you have now. " +
                            "Then add spending as it happens, or scan the bill.",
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

/** The one figure that matters most right now, on the deep green card. */
@Composable
private fun HeroCard(state: UiState) {
    val report = state.report
    val daily = report.daily
    Surface(
        Modifier.fillMaxWidth(),
        color = moneyColors.hero,
        contentColor = moneyColors.onHero,
        shape = RoundedCornerShape(24.dp),
    ) {
        Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            // Said in words: a minus sign in front of the big figure looks like a stray line.
            val isShort = report.balanceCents < 0
            when {
                daily != null -> DailyFigure(daily)
                isShort && report.isCurrentMonth -> HeroFigure("Spent more than you added, by", -report.balanceCents)
                isShort -> HeroFigure("Spent more than you had, by the end of ${monthName(state.month)}", -report.balanceCents)
                report.isCurrentMonth -> HeroFigure("You have", report.balanceCents)
                else -> HeroFigure("You had, at the end of ${monthName(state.month)}", report.balanceCents)
            }
            if (daily != null) {
                Text(
                    "You have ${formatRupees(report.balanceCents)} to last until ${shortDate(daily.lastDay)}.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = moneyColors.onHeroQuiet,
                )
            } else if (isShort && report.isCurrentMonth) {
                Text(
                    "Add the money you have now as “starting balance” to see what is left.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = moneyColors.onHeroQuiet,
                )
            }
        }
    }
}

@Composable
private fun DailyFigure(daily: DailyLimit) {
    val left = daily.leftTodayCents
    HeroFigure(
        if (left >= 0) "Left to spend today" else "Over today's amount by",
        abs(left),
        pill = { StatusPill(if (left >= 0) "On track" else "Over", attention = left < 0) },
    )
    val used = if (daily.perDayCents == 0L) 1f
    else (daily.spentTodayCents.toDouble() / daily.perDayCents).coerceIn(0.0, 1.0).toFloat()
    Meter(
        used,
        if (used < 0.8f) moneyColors.onHeroBar else moneyColors.attention,
        track = moneyColors.onHero.copy(alpha = 0.12f),
    )
    Text(
        "${formatRupees(daily.spentTodayCents)} spent of ${formatRupees(daily.perDayCents)} a day",
        style = MaterialTheme.typography.bodyMedium.tabular,
    )
}

@Composable
private fun HeroFigure(label: String, cents: Long, pill: @Composable () -> Unit = {}) {
    Column(Modifier.semantics(mergeDescendants = true) {}) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(label, Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
            pill()
        }
        BigAmount(cents, MaterialTheme.typography.displayMedium, quiet = moneyColors.onHeroQuiet)
    }
}

@Composable
private fun MonthCard(state: UiState) {
    val report = state.report
    Panel {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
            Text(monthFinding(report, monthName(state.month)), style = MaterialTheme.typography.titleSmall)
            if (report.byCategory.isNotEmpty()) MonthRing(report.incomeCents, report.byCategory)
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                MonthFigure("Came in", report.incomeCents, Modifier.weight(1f))
                MonthFigure("Went out", report.spentCents, Modifier.weight(1f))
            }
        }
    }
}

@Composable
private fun MonthFigure(label: String, cents: Long, modifier: Modifier) {
    Column(
        modifier
            .background(MaterialTheme.colorScheme.background, MaterialTheme.shapes.medium)
            .padding(horizontal = 12.dp, vertical = 10.dp)
            .semantics(mergeDescendants = true) {},
    ) {
        Text(
            label,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(formatRupees(cents), style = MaterialTheme.typography.titleMedium.tabular)
    }
}

/** The month in one sentence. */
private fun monthFinding(report: MonthReport, month: String): String {
    val left = report.incomeCents - report.spentCents
    return when {
        report.incomeCents == 0L -> "No income in $month"
        left > 0 -> "${formatRupees(left)} more came in than went out"
        left < 0 -> "${formatRupees(-left)} more went out than came in"
        else -> "What came in and went out are equal"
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
        CategoryTile(txn.category)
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
