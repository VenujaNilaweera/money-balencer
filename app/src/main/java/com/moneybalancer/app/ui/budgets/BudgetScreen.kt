package com.moneybalancer.app.ui.budgets

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.moneybalancer.app.UiState
import com.moneybalancer.app.logic.BudgetState
import com.moneybalancer.app.logic.BudgetStatus
import com.moneybalancer.app.logic.MonthReport
import com.moneybalancer.app.logic.formatRupees
import com.moneybalancer.app.model.Category
import com.moneybalancer.app.model.TxnType
import com.moneybalancer.app.ui.bar.barSpace
import com.moneybalancer.app.ui.components.AmountDialog
import com.moneybalancer.app.ui.components.CategoryTile
import com.moneybalancer.app.ui.components.Meter
import com.moneybalancer.app.ui.components.NameAndAmount
import com.moneybalancer.app.ui.components.Panel
import com.moneybalancer.app.ui.components.SectionTitle
import com.moneybalancer.app.ui.components.StatusPill
import com.moneybalancer.app.ui.components.barColor
import com.moneybalancer.app.ui.components.tabular
import com.moneybalancer.app.ui.feel.LocalFeel
import com.moneybalancer.app.ui.feel.Touch

@Composable
fun BudgetScreen(
    state: UiState,
    onSetBudget: (Category, Long?) -> Unit,
    modifier: Modifier = Modifier,
) {
    val budgets = state.report.budgets
    val feel = LocalFeel.current
    val unbudgeted = Category.of(TxnType.EXPENSE) - budgets.map { it.category }.toSet()
    var editing by rememberSaveable { mutableStateOf<Category?>(null) }

    LazyColumn(modifier.fillMaxSize(), contentPadding = PaddingValues(16.dp, 0.dp, 16.dp, barSpace)) {
        item {
            Column(Modifier.padding(bottom = 16.dp)) {
                Text("Monthly limits", style = MaterialTheme.typography.headlineSmall)
                Text(
                    budgetFinding(budgets),
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        if (budgets.isNotEmpty()) {
            item {
                Panel {
                    Column(Modifier.padding(vertical = 6.dp)) {
                        budgets.forEach { budget ->
                            BudgetRow(budget, state.report) { editing = budget.category }
                        }
                    }
                }
            }
        }
        if (budgets.isNotEmpty() && state.report.isCurrentMonth) {
            item {
                Text(
                    "The tick on each bar is today's place in the month.",
                    Modifier.padding(start = 16.dp, top = 8.dp),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        if (unbudgeted.isNotEmpty()) {
            item { SectionTitle("No limit yet") }
            item {
                Panel {
                    Column(Modifier.padding(vertical = 6.dp)) {
                        unbudgeted.forEach { category -> SetLimitRow(category) { editing = category } }
                    }
                }
            }
        }
    }

    editing?.let { category ->
        val current = budgets.find { it.category == category }?.limitCents
        AmountDialog(
            "${category.label} limit", "Limit per month", current,
            onSave = { feel(Touch.SAVED); onSetBudget(category, it); editing = null },
            onRemove = if (current == null) null else ({ onSetBudget(category, null); editing = null }),
            onDismiss = { editing = null },
        )
    }
}

private fun budgetFinding(budgets: List<BudgetStatus>): String {
    if (budgets.isEmpty()) return "Pick a category to set how much you want to spend on it each month."
    fun named(state: BudgetState, one: String, many: String): String? {
        val found = budgets.filter { it.state == state }
        return when (found.size) {
            0 -> null
            1 -> "${found[0].category.label} is $one."
            else -> "${found.size} categories are $many."
        }
    }
    return listOfNotNull(
        named(BudgetState.OVER, "over its limit", "over their limits"),
        named(BudgetState.NEAR, "close to its limit", "close to their limits"),
    ).joinToString(" ").ifEmpty { "Everything is within its limit." }
}

@Composable
private fun SetLimitRow(category: Category, onClick: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .clickable(onClickLabel = "Set limit", onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        CategoryTile(category)
        Text(category.label, Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
        Text(
            "Set limit",
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.primary,
        )
    }
}

@Composable
private fun BudgetRow(budget: BudgetStatus, report: MonthReport, onClick: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    Row(
        Modifier
            .fillMaxWidth()
            .clickable(onClickLabel = "Change limit", onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.Top,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        CategoryTile(budget.category, budget.state)
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            NameAndAmount(budget.category.label) {
                Text(
                    if (budget.state == BudgetState.OVER) "${formatRupees(-budget.leftCents)} over"
                    else "${formatRupees(budget.leftCents)} left",
                    style = MaterialTheme.typography.bodyLarge.tabular,
                    fontWeight = FontWeight.SemiBold,
                )
                StatusPill(budget.state)
            }
            Meter(budget.fraction, budget.state.barColor, mark = report.monthPassed)
            Text(
                "${formatRupees(budget.spentCents)} of ${formatRupees(budget.limitCents)} spent",
                style = MaterialTheme.typography.bodyMedium.tabular,
                color = scheme.onSurfaceVariant,
            )
            budgetHint(budget)?.let {
                Text(it, style = MaterialTheme.typography.bodyMedium.tabular, color = scheme.onSurfaceVariant)
            }
        }
    }
}

/** A daily amount that stays within this limit. */
private fun budgetHint(budget: BudgetStatus): String? =
    budget.perDayCents?.let { "${formatRupees(it)} a day keeps you within it" }
