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
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.moneybalancer.app.R
import com.moneybalancer.app.UiState
import com.moneybalancer.app.logic.BudgetState
import com.moneybalancer.app.logic.BudgetStatus
import com.moneybalancer.app.logic.MonthReport
import com.moneybalancer.app.logic.centsToInput
import com.moneybalancer.app.logic.cleanAmountInput
import com.moneybalancer.app.logic.formatRupees
import com.moneybalancer.app.logic.parseCents
import com.moneybalancer.app.model.Category
import com.moneybalancer.app.model.TxnType
import com.moneybalancer.app.ui.components.CategoryTile
import com.moneybalancer.app.ui.components.Meter
import com.moneybalancer.app.ui.components.NameAndAmount
import com.moneybalancer.app.ui.components.Panel
import com.moneybalancer.app.ui.components.SectionTitle
import com.moneybalancer.app.ui.components.tabular
import com.moneybalancer.app.ui.theme.moneyColors

@Composable
fun BudgetScreen(
    state: UiState,
    onSetBudget: (Category, Long?) -> Unit,
    modifier: Modifier = Modifier,
) {
    val budgets = state.report.budgets
    val unbudgeted = Category.of(TxnType.EXPENSE) - budgets.map { it.category }.toSet()
    var editing by rememberSaveable { mutableStateOf<Category?>(null) }

    LazyColumn(modifier.fillMaxSize(), contentPadding = PaddingValues(16.dp, 0.dp, 16.dp, 24.dp)) {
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
        BudgetDialog(
            category = category,
            currentCents = budgets.find { it.category == category }?.limitCents,
            onSave = { onSetBudget(category, it); editing = null },
            onRemove = { onSetBudget(category, null); editing = null },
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
    val fill = when (budget.state) {
        BudgetState.OK -> moneyColors.good
        else -> moneyColors.attention
    }
    val textColor = when (budget.state) {
        BudgetState.OK -> scheme.onSurface
        else -> moneyColors.attentionInk
    }
    val icon = when (budget.state) {
        BudgetState.OK -> null
        BudgetState.NEAR -> R.drawable.ic_warning
        BudgetState.OVER -> R.drawable.ic_error
    }
    Row(
        Modifier
            .fillMaxWidth()
            .clickable(onClickLabel = "Change limit", onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.Top,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        CategoryTile(budget.category, attention = budget.state != BudgetState.OK)
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            NameAndAmount(budget.category.label) {
                if (icon != null) {
                    Icon(
                        painterResource(icon),
                        if (budget.state == BudgetState.OVER) "Over the limit" else "Close to the limit",
                        Modifier.size(18.dp),
                        tint = textColor,
                    )
                }
                Text(
                    if (budget.state == BudgetState.OVER) "${formatRupees(-budget.leftCents)} over"
                    else "${formatRupees(budget.leftCents)} left",
                    style = MaterialTheme.typography.bodyLarge.tabular,
                    fontWeight = FontWeight.SemiBold,
                    color = textColor,
                )
            }
            Meter(budget.fraction, fill, mark = report.monthPassed)
            Text(
                "${formatRupees(budget.spentCents)} of ${formatRupees(budget.limitCents)} spent",
                style = MaterialTheme.typography.bodyMedium.tabular,
                color = scheme.onSurfaceVariant,
            )
            budgetHint(budget, report)?.let {
                Text(it, style = MaterialTheme.typography.bodyMedium.tabular, color = scheme.onSurfaceVariant)
            }
        }
    }
}

/** A daily amount for this limit, unless there isn't enough money in hand to spend it. */
private fun budgetHint(budget: BudgetStatus, report: MonthReport): String? {
    val perDay = budget.perDayCents ?: return null
    val daily = report.daily ?: return null
    return when {
        budget.leftCents > report.balanceCents -> "You have only ${formatRupees(report.balanceCents)} in all"
        perDay > daily.perDayCents -> null
        else -> "${formatRupees(perDay)} a day keeps you within it"
    }
}

@Composable
private fun BudgetDialog(
    category: Category,
    currentCents: Long?,
    onSave: (Long) -> Unit,
    onRemove: () -> Unit,
    onDismiss: () -> Unit,
) {
    var text by rememberSaveable { mutableStateOf(currentCents?.let(::centsToInput) ?: "") }
    var showError by rememberSaveable { mutableStateOf(false) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("${category.label} limit") },
        text = {
            AmountField(
                text = text,
                onChange = { text = it; showError = false },
                label = "Limit per month",
                error = if (showError) "Enter an amount above zero" else null,
            )
        },
        confirmButton = {
            TextButton(onClick = {
                val cents = parseCents(text)
                if (cents == null) showError = true else onSave(cents)
            }) { Text("Save limit") }
        },
        dismissButton = {
            Row {
                if (currentCents != null) TextButton(onClick = onRemove) { Text("Remove") }
                TextButton(onClick = onDismiss) { Text("Cancel") }
            }
        },
    )
}

@Composable
private fun AmountField(text: String, onChange: (String) -> Unit, label: String, error: String?) {
    OutlinedTextField(
        value = text,
        onValueChange = { typed -> cleanAmountInput(typed)?.let(onChange) },
        label = { Text(label) },
        prefix = { Text("Rs. ") },
        isError = error != null,
        supportingText = error?.let { { Text(it) } },
        singleLine = true,
        shape = MaterialTheme.shapes.medium,
        textStyle = MaterialTheme.typography.titleLarge,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
        modifier = Modifier.fillMaxWidth(),
    )
}
