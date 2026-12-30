package com.moneybalancer.app.ui.analyzer

import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.DateRangePicker
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SelectableDates
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDateRangePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.moneybalancer.app.R
import com.moneybalancer.app.UiState
import com.moneybalancer.app.logic.BudgetState
import com.moneybalancer.app.logic.LookBack
import com.moneybalancer.app.logic.Slice
import com.moneybalancer.app.logic.Span
import com.moneybalancer.app.logic.dearestDays
import com.moneybalancer.app.logic.formatRupees
import com.moneybalancer.app.logic.lookBack
import com.moneybalancer.app.logic.monthInWeeks
import com.moneybalancer.app.model.Category
import com.moneybalancer.app.model.Txn
import com.moneybalancer.app.settings.AppSettings
import com.moneybalancer.app.ui.bar.barSpace
import com.moneybalancer.app.ui.components.BigAmount
import com.moneybalancer.app.ui.components.CategoryTile
import com.moneybalancer.app.ui.components.EmptyMessage
import com.moneybalancer.app.ui.components.EntryBadge
import com.moneybalancer.app.ui.components.Meter
import com.moneybalancer.app.ui.components.NameAndAmount
import com.moneybalancer.app.ui.components.Panel
import com.moneybalancer.app.ui.components.SectionTitle
import com.moneybalancer.app.ui.components.Sheet
import com.moneybalancer.app.ui.components.dayLabel
import com.moneybalancer.app.ui.components.monthName
import com.moneybalancer.app.ui.components.shortDate
import com.moneybalancer.app.ui.components.tabular
import com.moneybalancer.app.ui.feel.LocalFeel
import com.moneybalancer.app.ui.feel.Touch
import com.moneybalancer.app.ui.feel.feelsTaps
import com.moneybalancer.app.ui.theme.colour
import com.moneybalancer.app.ui.theme.moneyColors
import java.time.LocalDate
import java.time.YearMonth
import kotlin.math.abs

private enum class When(val label: String) { THIS_MONTH("This month"), LAST_MONTH("Last month"), THREE_MONTHS("3 months"), PICKED("Dates") }

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun LookBackPart(state: UiState, settings: AppSettings, onOpen: (Txn) -> Unit) {
    val today = state.today
    val feel = LocalFeel.current
    var time by rememberSaveable { mutableStateOf(When.THIS_MONTH) }
    var from by rememberSaveable { mutableLongStateOf(today.minusDays(6).toEpochDay()) }
    var to by rememberSaveable { mutableLongStateOf(today.toEpochDay()) }
    var isPicking by rememberSaveable { mutableStateOf(false) }
    // Names of the unticked ones, so a category that appears later starts out ticked.
    var unticked by rememberSaveable { mutableStateOf(emptyList<String>()) }
    var chosen by rememberSaveable { mutableStateOf<Category?>(null) }
    var opened by rememberSaveable { mutableStateOf<Category?>(null) }
    var monthsAgo by rememberSaveable { mutableIntStateOf(0) }

    val month = YearMonth.from(today)
    val span = when (time) {
        When.THIS_MONTH -> Span(month.atDay(1), today)
        When.LAST_MONTH -> month.minusMonths(1).let { Span(it.atDay(1), it.atEndOfMonth()) }
        When.THREE_MONTHS -> Span(month.minusMonths(2).atDay(1), today)
        When.PICKED -> Span(LocalDate.ofEpochDay(from), LocalDate.ofEpochDay(to))
    }
    val ticked = if (unticked.isEmpty()) null else Category.entries.filter { it.name !in unticked }.toSet()
    val back = remember(state.txns, span, ticked, today) { lookBack(state.txns, span, ticked, today) }
    val weeksOf = back.months[(back.months.lastIndex - monthsAgo).coerceAtLeast(0)].month
    val weeks = remember(state.txns, weeksOf, ticked, today) { monthInWeeks(state.txns, weeksOf, ticked, today) }
    val shown = back.slices.filter { it.category.name !in unticked }

    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(16.dp, 0.dp, 16.dp, barSpace)) {
        item {
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                When.entries.forEach {
                    Chip(if (it == When.PICKED && time == it) "${shortDate(span.from)} to ${shortDate(span.to)}" else it.label, time == it) {
                        feel(Touch.PICK)
                        if (it == When.PICKED) isPicking = true else time = it
                    }
                }
            }
        }
        item { Total(back, span, today, Modifier.padding(top = 8.dp)) }
        if (back.slices.isEmpty()) {
            item { EmptyMessage(R.drawable.ic_bubble_chart, "Nothing spent in these days", "Choose other dates, or add an entry.") }
        } else {
            item {
                Panel(Modifier.padding(top = 16.dp)) {
                    val slice = shown.find { it.category == chosen }
                    Text(
                        if (slice == null) "Bigger bubble, more money. Tap one."
                        else "You spent ${formatRupees(slice.cents)} on ${slice.category.label.lowercase()}",
                        Modifier.padding(start = 16.dp, top = 16.dp, end = 16.dp),
                        style = MaterialTheme.typography.titleSmall,
                    )
                    Bubbles(shown, chosen, Modifier.padding(12.dp)) {
                        feel(Touch.PICK)
                        chosen = if (chosen == it) null else it
                    }
                }
            }
            if (back.findings.isNotEmpty()) {
                item {
                    SectionTitle("Worth knowing")
                    Panel {
                        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            back.findings.forEach { Text(it, style = MaterialTheme.typography.bodyLarge) }
                        }
                    }
                }
            }
            item {
                SectionTitle("Count these", trailing = if (unticked.isEmpty()) null else "${shown.size} of ${back.slices.size}")
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    back.slices.forEach { slice ->
                        val name = slice.category.name
                        val isTicked = name !in unticked
                        Chip(slice.category.label, isTicked, if (isTicked) R.drawable.ic_check else slice.category.icon) {
                            feel(if (isTicked) Touch.UNPICK else Touch.PICK)
                            unticked = if (isTicked) unticked + name else unticked - name
                        }
                    }
                    if (unticked.isNotEmpty()) TextButton(onClick = { feel(Touch.PICK); unticked = emptyList() }) { Text("Tick all") }
                }
            }
            if (shown.isNotEmpty()) {
                item {
                    SectionTitle("Where it went")
                    Panel {
                        Column(Modifier.padding(vertical = 8.dp)) {
                            shown.forEach { slice ->
                                val limit = state.report.budgets.takeIf { time == When.THIS_MONTH && state.report.isCurrentMonth }
                                    ?.find { it.category == slice.category }?.state ?: BudgetState.OK
                                CategoryBar(slice, shown.first().cents, limit) { feel(Touch.TAP); opened = slice.category }
                            }
                        }
                    }
                }
            }
        }
        back.bars?.let { bars ->
            if (state.txns.isNotEmpty()) item {
                val isWeek = span.to == today
                SectionTitle(if (isWeek) "Last 7 days" else "Week by week")
                Panel { SpendChart(bars, if (isWeek) "last week" else "the days before", settings.compareWeeks, settings::compareWeeks) }
            }
        }
        if (state.txns.isNotEmpty()) {
            item {
                SectionTitle("Month by month")
                Panel { MonthLines(back.months, back.months.indexOfFirst { it.month == weeksOf }, Modifier.padding(16.dp)) { monthsAgo = back.months.lastIndex - it } }
            }
            item {
                SectionTitle("The weeks of ${monthName(weeksOf)}")
                Panel { SpendChart(weeks, monthName(weeksOf.minusMonths(1)), settings.compareMonths, settings::compareMonths) }
            }
        }
    }

    if (isPicking) PickSpan(span, today, onPick = { from = it.from.toEpochDay(); to = it.to.toEpochDay(); time = When.PICKED; isPicking = false }) { isPicking = false }
    opened?.let { category ->
        Sheet({ opened = null }) {
            CategoryDetails(state.txns, category, span) { opened = null; onOpen(it) }
        }
    }
}

@Composable
private fun Total(back: LookBack, span: Span, today: LocalDate, modifier: Modifier) = Column(modifier.semantics(mergeDescendants = true) {}) {
    Text("You spent", style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
    BigAmount(back.totalCents, MaterialTheme.typography.displayMedium)
    val before = back.beforeCents ?: return@Column
    val change = back.totalCents - before
    val then = when {
        span.from.dayOfMonth == 1 && span.to == today && YearMonth.from(span.from) == YearMonth.from(today) -> "the same days last month"
        span.from.dayOfMonth == 1 && span.to.dayOfMonth == span.to.lengthOfMonth() && span.days <= 31 -> "the month before"
        else -> "the same number of days before"
    }
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        if (change != 0L) {
            Icon(
                painterResource(if (change > 0) R.drawable.ic_trending_up else R.drawable.ic_trending_down), contentDescription = null,
                Modifier.size(20.dp), tint = if (change > 0) moneyColors.attentionInk else moneyColors.good,
            )
        }
        Text(
            if (change == 0L) "The same as $then" else "${formatRupees(abs(change))} ${if (change > 0) "more" else "less"} than $then",
            style = MaterialTheme.typography.bodyLarge,
        )
    }
}

@Composable
internal fun Chip(label: String, isOn: Boolean, icon: Int? = null, onClick: () -> Unit) = FilterChip(
    selected = isOn, onClick = onClick, label = { Text(label, style = MaterialTheme.typography.labelLarge) },
    leadingIcon = icon?.let { { Icon(painterResource(it), contentDescription = null, Modifier.size(18.dp)) } },
    shape = MaterialTheme.shapes.extraLarge, border = null,
    colors = FilterChipDefaults.filterChipColors(
        containerColor = MaterialTheme.colorScheme.surfaceContainerLowest, labelColor = MaterialTheme.colorScheme.onSurfaceVariant,
        selectedContainerColor = moneyColors.hero, selectedLabelColor = moneyColors.onHero, selectedLeadingIconColor = moneyColors.onHero,
    ),
)

@Composable
private fun CategoryBar(slice: Slice, largestCents: Long, limit: BudgetState, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clickable(onClickLabel = "See the entries", onClick = onClick).padding(horizontal = 16.dp, vertical = 10.dp)
            .semantics(mergeDescendants = true) {},
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        CategoryTile(slice.category, limit)
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            NameAndAmount(slice.category.label) {
                Text(
                    if (slice.percent == 0) "under 1%" else "${slice.percent}%",
                    style = MaterialTheme.typography.bodyMedium.tabular, color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(formatRupees(slice.cents), style = MaterialTheme.typography.bodyLarge.tabular, fontWeight = FontWeight.SemiBold)
            }
            // Length compares categories, so the largest one fills the row.
            Meter((slice.cents.toDouble() / largestCents).toFloat(), slice.category.colour)
        }
    }
}

/** What was bought in a category, and the days that cost the most. */
@Composable
private fun CategoryDetails(txns: List<Txn>, category: Category, span: Span, onOpen: (Txn) -> Unit) {
    val list = txns.filter { it.category == category && it.date in span }.sortedByDescending { it.amountCents }
    LazyColumn(Modifier.fillMaxWidth().navigationBarsPadding(), contentPadding = PaddingValues(bottom = 16.dp)) {
        item {
            Column(Modifier.padding(horizontal = 16.dp)) {
                Text(category.label, Modifier.semantics { heading() }, style = MaterialTheme.typography.headlineSmall)
                Text(
                    "${formatRupees(list.sumOf { it.amountCents })} in ${if (list.size == 1) "1 entry" else "${list.size} entries"}",
                    style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                val dearest = dearestDays(txns, category, span)
                if (list.size > 3) {
                    SectionTitle("Most expensive days")
                    dearest.forEach { (date, cents) ->
                        Row(Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
                            Text(dayLabel(date), Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
                            Text(formatRupees(cents), style = MaterialTheme.typography.bodyLarge.tabular, fontWeight = FontWeight.SemiBold)
                        }
                    }
                }
                SectionTitle("Entries, largest first")
            }
        }
        items(list, key = { it.id }) { txn ->
            Row(
                Modifier.fillMaxWidth().clickable(onClickLabel = "Edit") { onOpen(txn) }.padding(horizontal = 16.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                EntryBadge(txn.note, txn.category, 40.dp)
                Column(Modifier.weight(1f)) {
                    Text(txn.note.ifBlank { category.label }, style = MaterialTheme.typography.bodyLarge, maxLines = 1)
                    Text(dayLabel(txn.date), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Text(formatRupees(txn.amountCents), style = MaterialTheme.typography.bodyLarge.tabular, fontWeight = FontWeight.SemiBold)
            }
        }
    }
}

private const val DAY_MS = 86_400_000L

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun PickSpan(span: Span, today: LocalDate, onPick: (Span) -> Unit, onDismiss: () -> Unit) {
    val picker = rememberDateRangePickerState(
        initialSelectedStartDateMillis = span.from.toEpochDay() * DAY_MS, initialSelectedEndDateMillis = span.to.toEpochDay() * DAY_MS,
        selectableDates = object : SelectableDates {
            override fun isSelectableDate(utcTimeMillis: Long) = utcTimeMillis / DAY_MS <= today.toEpochDay()
            override fun isSelectableYear(year: Int) = year <= today.year
        },
    )
    val start = picker.selectedStartDateMillis
    DatePickerDialog(
        modifier = Modifier.feelsTaps(),
        onDismissRequest = onDismiss,
        confirmButton = {
            TextButton(
                enabled = start != null,
                onClick = {
                    val first = LocalDate.ofEpochDay(start!! / DAY_MS)
                    onPick(Span(first, picker.selectedEndDateMillis?.let { LocalDate.ofEpochDay(it / DAY_MS) } ?: first))
                },
            ) { Text("Show these days") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    ) { DateRangePicker(picker, Modifier.weight(1f), title = { Text("From and to", Modifier.padding(start = 24.dp, top = 16.dp)) }) }
}
