package com.moneybalancer.app.ui.summary

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.moneybalancer.app.R
import com.moneybalancer.app.UiState
import com.moneybalancer.app.logic.BudgetState
import com.moneybalancer.app.logic.CategorySpend
import com.moneybalancer.app.logic.formatRupees
import com.moneybalancer.app.ui.components.BigAmount
import com.moneybalancer.app.ui.components.CategoryTile
import com.moneybalancer.app.ui.components.EmptyMessage
import com.moneybalancer.app.ui.components.Meter
import com.moneybalancer.app.ui.components.NameAndAmount
import com.moneybalancer.app.ui.components.Panel
import com.moneybalancer.app.ui.components.SectionTitle
import com.moneybalancer.app.ui.components.monthLabel
import com.moneybalancer.app.ui.components.tabular
import com.moneybalancer.app.ui.theme.moneyColors

@Composable
fun SummaryScreen(state: UiState, modifier: Modifier = Modifier) {
    val report = state.report
    val top = report.byCategory.firstOrNull()
    LazyColumn(modifier.fillMaxSize(), contentPadding = PaddingValues(16.dp, 0.dp, 16.dp, 24.dp)) {
        item {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Column(Modifier.semantics(mergeDescendants = true) {}) {
                    Text(
                        "You spent",
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    BigAmount(report.spentCents, MaterialTheme.typography.displayMedium)
                }
                if (top != null) {
                    Text(
                        if (report.byCategory.size == 1) "All of it went on ${top.category.label.lowercase()}."
                        else "${top.category.label} took the most, at ${top.percent}%.",
                        style = MaterialTheme.typography.bodyLarge,
                    )
                }
                if (report.previousSpentCents > 0) {
                    Text(
                        "In all of ${monthLabel(state.month.minusMonths(1))} you spent " +
                            "${formatRupees(report.previousSpentCents)}.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
        if (top == null) {
            item {
                EmptyMessage(
                    R.drawable.ic_bar_chart,
                    "No spending in ${monthLabel(state.month)}",
                    "Once you add expenses, you'll see which categories take the most.",
                )
            }
        } else {
            item {
                SectionTitle(if (report.isCurrentMonth) "Last 7 days" else "Week by week")
                Panel { SpendChart(report.spendBars, Modifier.padding(16.dp)) }
            }
            item { SectionTitle("Where it went") }
            item {
                Panel(Modifier) {
                    Column(Modifier.padding(vertical = 8.dp)) {
                        report.byCategory.forEach { spend ->
                            val limit = report.budgets.find { it.category == spend.category }
                            CategoryBar(spend, top.cents, limit?.state ?: BudgetState.OK)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CategoryBar(spend: CategorySpend, largestCents: Long, limit: BudgetState) {
    Row(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 10.dp)
            .semantics(mergeDescendants = true) {},
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        CategoryTile(spend.category, attention = limit != BudgetState.OK)
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            NameAndAmount(spend.category.label) {
                Text(
                    if (spend.percent == 0) "under 1%" else "${spend.percent}%",
                    style = MaterialTheme.typography.bodyMedium.tabular,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(
                    formatRupees(spend.cents),
                    style = MaterialTheme.typography.bodyLarge.tabular,
                    fontWeight = FontWeight.SemiBold,
                )
            }
            // Length compares categories, so the largest one fills the row.
            Meter(
                (spend.cents.toDouble() / largestCents).toFloat(),
                if (limit == BudgetState.OK) moneyColors.quietBar else moneyColors.attention,
            )
            if (limit != BudgetState.OK) {
                Text(
                    if (limit == BudgetState.OVER) "Over its limit" else "Close to its limit",
                    style = MaterialTheme.typography.bodyMedium,
                    color = moneyColors.attentionInk,
                )
            }
        }
    }
}
