package com.moneybalancer.app.ui.analyzer

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.moneybalancer.app.R
import com.moneybalancer.app.UiState
import com.moneybalancer.app.logic.MonthPlan
import com.moneybalancer.app.logic.Plan
import com.moneybalancer.app.logic.PlanLine
import com.moneybalancer.app.logic.RUPEES
import com.moneybalancer.app.logic.formatRupees
import com.moneybalancer.app.logic.limits
import com.moneybalancer.app.logic.planMonth
import com.moneybalancer.app.model.Category
import com.moneybalancer.app.model.TxnType
import com.moneybalancer.app.ui.bar.barSpace
import com.moneybalancer.app.ui.components.AmountDialog
import com.moneybalancer.app.ui.components.BigAmount
import com.moneybalancer.app.ui.components.CategoryTile
import com.moneybalancer.app.ui.components.MainButton
import com.moneybalancer.app.ui.components.NameBadge
import com.moneybalancer.app.ui.components.Panel
import com.moneybalancer.app.ui.components.SectionTitle
import com.moneybalancer.app.ui.components.monthName
import com.moneybalancer.app.ui.components.shortDate
import com.moneybalancer.app.ui.components.tabular
import com.moneybalancer.app.ui.feel.LocalFeel
import com.moneybalancer.app.ui.feel.Touch

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun PlanPart(state: UiState, plan: Plan, onPlan: (Plan) -> Unit, onUse: (Map<Category, Long>) -> Unit) {
    val feel = LocalFeel.current
    val next = remember(state.txns, state.routines, state.rounds, plan, state.today) {
        planMonth(state.txns, state.routines, state.rounds, plan, state.today)
    }
    var editsIncome by rememberSaveable { mutableStateOf(false) }
    var editing by rememberSaveable { mutableStateOf<Category?>(null) }
    fun set(category: Category, cents: Long) = onPlan(plan.copy(amounts = plan.amounts + (category to maxOf(0, cents))))
    val limits = next.limits()
    val isUsed = limits.isNotEmpty() && limits.all { (category, cents) -> state.report.budgets.any { it.category == category && it.limitCents == cents } }

    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(16.dp, 0.dp, 16.dp, barSpace)) {
        item {
            Column(Modifier.semantics(mergeDescendants = true) {}) {
                Text(
                    when {
                        next.incomeCents == 0L -> "Planned spending in ${monthName(next.month)}"
                        next.leftCents >= 0 -> "Left over in ${monthName(next.month)}"
                        else -> "Too much planned for ${monthName(next.month)}, by"
                    },
                    style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                // With no income noted, the difference is simply everything planned.
                BigAmount(kotlin.math.abs(next.leftCents), MaterialTheme.typography.displayMedium)
                Text(
                    if (next.incomeCents == 0L) "The fixed payments and the amounts below."
                    else if (next.leftCents >= 0) "What comes in, less the fixed payments and the amounts below."
                    else "Lower some amounts below until something is left.",
                    style = MaterialTheme.typography.bodyLarge,
                )
            }
        }
        if (next.incomeCents > 0) item { MoneyIn(next) { editsIncome = true } }
        item {
            SectionTitle("Fixed payments", trailing = formatRupees(next.fixedCents))
            Panel {
                if (next.fixed.isEmpty()) {
                    Text(
                        "None yet. Routines and Koko rounds show up here by themselves.", Modifier.padding(16.dp),
                        style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                } else Column(Modifier.padding(vertical = 6.dp)) {
                    next.fixed.forEach { payment ->
                        Row(
                            Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            NameBadge(if (payment.isKoko) "Koko" else payment.name, Category.BILLS, 40.dp)
                            Column(Modifier.weight(1f)) {
                                Text(payment.name, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium)
                                Text(
                                    (if (payment.isKoko) "Koko, " else "") + shortDate(payment.date),
                                    style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            Text(formatRupees(payment.amountCents), style = MaterialTheme.typography.bodyLarge.tabular, fontWeight = FontWeight.SemiBold)
                        }
                    }
                }
            }
        }
        item {
            SectionTitle("Day to day", trailing = formatRupees(next.lines.sumOf { it.cents }))
            Panel {
                if (next.lines.isEmpty()) {
                    Text(
                        "Once you have spent something, your usual amounts are filled in here.", Modifier.padding(16.dp),
                        style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Column(Modifier.padding(vertical = 6.dp)) {
                    next.lines.forEach { line ->
                        PlanRow(line, onStep = { up -> feel(Touch.STEP); set(line.category, stepped(line.cents, up)) }) { editing = line.category }
                    }
                }
            }
            val others = Category.of(TxnType.EXPENSE) - next.lines.map { it.category }.toSet()
            if (others.isNotEmpty()) {
                FlowRow(Modifier.padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    others.forEach { Chip(it.label, false, R.drawable.ic_add) { feel(Touch.PICK); editing = it } }
                }
            }
        }
        if (next.incomeCents == 0L) item { MoneyIn(next) { editsIncome = true } }
        item {
            Column(Modifier.padding(top = 20.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                MainButton(
                    if (isUsed) "These are your limits now" else "Use this plan", Modifier.fillMaxWidth(), enabled = !isUsed && limits.isNotEmpty(),
                ) { feel(Touch.SAVED); onUse(limits) }
                Text(
                    "Sets the monthly limits on the Budgets page. Fixed payments are counted in their category's limit.",
                    style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                if (plan != Plan()) TextButton(onClick = { onPlan(Plan()) }) { Text("Go back to my usual amounts") }
            }
        }
    }
    if (editsIncome) AmountDialog(
        "Coming in, in ${monthName(next.month)}", "Money coming in", next.incomeCents.takeIf { it > 0 },
        onSave = { onPlan(plan.copy(incomeCents = it)); editsIncome = false }, onRemove = null, onDismiss = { editsIncome = false },
    )
    editing?.let { category ->
        val line = next.lines.find { it.category == category }
        AmountDialog(
            "${category.label} in ${monthName(next.month)}", "For the whole month", line?.cents?.takeIf { it > 0 },
            onSave = { set(category, it); editing = null },
            onRemove = if (category in plan.amounts) ({ onPlan(plan.copy(amounts = plan.amounts - category)); editing = null }) else null,
            onDismiss = { editing = null },
        )
    }
}

/** A hundred at a time for small amounts, five hundred for larger ones, always landing on a round figure. */
internal fun stepped(cents: Long, up: Boolean): Long {
    val step = if (cents >= if (up) 5_000_00 else 5_001_00) 500_00L else 100_00L
    return if (up) (cents / step + 1) * step else ((cents - 1).coerceAtLeast(0) / step) * step
}

@Composable
private fun PlanRow(line: PlanLine, onStep: (Boolean) -> Unit, onEdit: () -> Unit) = Row(
    Modifier.fillMaxWidth().padding(start = 16.dp, end = 8.dp, top = 6.dp, bottom = 6.dp),
    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp),
) {
    CategoryTile(line.category, size = 40.dp)
    Column(Modifier.weight(1f).padding(start = 8.dp)) {
        Text(line.category.label, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium, maxLines = 1)
        Text(
            if (line.usualCents == 0L) "New" else if (line.cents == line.usualCents) "As usual" else "Usually ${formatRupees(line.usualCents)}",
            style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
    FilledTonalIconButton(onClick = { onStep(false) }, enabled = line.cents > 0) { Icon(painterResource(R.drawable.ic_remove), "Less for ${line.category.label}") }
    Text(
        formatRupees(line.cents).removePrefix(RUPEES), Modifier.widthIn(min = 60.dp).clickable(onClickLabel = "Type an amount", onClick = onEdit).padding(vertical = 12.dp),
        style = MaterialTheme.typography.titleSmall.tabular, textAlign = TextAlign.Center,
    )
    FilledTonalIconButton(onClick = { onStep(true) }) { Icon(painterResource(R.drawable.ic_add), "More for ${line.category.label}") }
}

/** Optional: planning works on spending alone. */
@Composable
private fun MoneyIn(next: MonthPlan, onChange: () -> Unit) {
    Column {
        SectionTitle(if (next.incomeCents > 0) "Money coming in" else "Money coming in, if you like")
        Panel {
            Row(
                Modifier.fillMaxWidth().clickable(onClickLabel = "Change", onClick = onChange).padding(16.dp),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                CategoryTile(Category.SALARY)
                Column(Modifier.weight(1f)) {
                    Text(if (next.incomeCents > 0) formatRupees(next.incomeCents) else "Not set", style = MaterialTheme.typography.titleMedium.tabular)
                    Text(
                        if (next.incomeCents == next.usualIncomeCents && next.incomeCents > 0) "As in the past months" else if (next.incomeCents > 0) "Tap to change it" else "Set it to see what is left over",
                        style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Icon(painterResource(R.drawable.ic_edit), contentDescription = null, Modifier.size(22.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}
