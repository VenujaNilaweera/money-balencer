package com.moneybalancer.app.ui.calculator

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.moneybalancer.app.R
import com.moneybalancer.app.UiState
import com.moneybalancer.app.logic.NormalDay
import com.moneybalancer.app.logic.aMonth
import com.moneybalancer.app.logic.formatRupees
import com.moneybalancer.app.logic.normalDay
import com.moneybalancer.app.logic.verdict
import com.moneybalancer.app.logic.yourValues
import com.moneybalancer.app.model.Comparison
import com.moneybalancer.app.model.SavedSum
import com.moneybalancer.app.ui.bar.barSpace
import com.moneybalancer.app.ui.components.Choices
import com.moneybalancer.app.ui.components.EmptyMessage
import com.moneybalancer.app.ui.components.MainButton
import com.moneybalancer.app.ui.components.SectionTitle
import com.moneybalancer.app.ui.motion.COMPARE_KEY
import com.moneybalancer.app.ui.motion.comparisonKey
import com.moneybalancer.app.ui.motion.opensPage

@Composable
fun CalculatorScreen(
    state: UiState,
    onOpen: (Comparison) -> Unit,
    /** Starts a new one, with what a normal day costs or empty. */
    onNew: (withNormalDay: Boolean) -> Unit,
    onSave: (SavedSum) -> Unit,
    onDelete: (SavedSum) -> Unit,
) {
    var part by rememberSaveable { mutableIntStateOf(0) }
    Column(Modifier.fillMaxSize()) {
        Choices(listOf("Compare", "Calculator"), part, Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp)) { part = it }
        if (part == 0) {
            val day = remember(state.txns, state.today) { normalDay(state.txns, state.today) }
            Comparisons(state.comparisons, day, onOpen, onNew)
        } else {
            val values = remember(state.txns, state.routines, state.sums, state.today) { yourValues(state.txns, state.routines, state.sums, state.today) }
            SumPart(values, state.sums, onSave, onDelete)
        }
    }
}

@Composable
private fun Comparisons(all: List<Comparison>, day: NormalDay?, onOpen: (Comparison) -> Unit, onNew: (Boolean) -> Unit) =
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(16.dp, 0.dp, 16.dp, barSpace), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        if (all.isEmpty()) item {
            EmptyMessage(R.drawable.ic_swap_horiz, "Which way costs less?", "Put ways to travel next to each other, such as the bus and the bike with a train season, and see what each costs a month.")
        }
        item {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                MainButton("Compare ways to travel", Modifier.fillMaxWidth().opensPage(COMPARE_KEY, MaterialTheme.shapes.large)) { onNew(true) }
                if (day != null) {
                    Text(
                        "Starts with your normal day, ${formatRupees(day.cents)}, from ${if (day.days == 1) "1 day" else "${day.days} days"} you entered",
                        Modifier.padding(top = 8.dp), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    TextButton(onClick = { onNew(false) }) { Text("Start with an empty one") }
                }
            }
        }
        if (all.isNotEmpty()) item { SectionTitle("Saved") }
        items(all, key = { it.id }) { ComparisonCard(it) { onOpen(it) } }
    }

@Composable
private fun ComparisonCard(comparison: Comparison, onOpen: () -> Unit) = Surface(
    onClick = onOpen, Modifier.fillMaxWidth().opensPage(comparisonKey(comparison.id), MaterialTheme.shapes.large),
    shape = MaterialTheme.shapes.large, color = MaterialTheme.colorScheme.surfaceContainerLowest,
) {
    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(comparison.name.ifBlank { "No name" }, style = MaterialTheme.typography.titleMedium)
        val verdict = comparison.verdict()
        Text(
            when {
                verdict == null -> comparison.ways.maxBy { it.aMonth(comparison.days) }.let { "${it.title}, ${formatRupees(it.aMonth(comparison.days))} a month" }
                verdict.cents == 0L -> "${verdict.cheapest.title} and ${verdict.other.title} cost the same"
                verdict.isFirst -> "${verdict.cheapest.title} is cheapest, by ${formatRupees(verdict.cents)} a month"
                else -> "${verdict.cheapest.title} saves ${formatRupees(verdict.cents)} a month"
            },
            style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}
