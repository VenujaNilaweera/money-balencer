package com.moneybalancer.app.ui.routines

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.moneybalancer.app.R
import com.moneybalancer.app.UiState
import com.moneybalancer.app.logic.formatRupees
import com.moneybalancer.app.logic.upcoming
import com.moneybalancer.app.model.Category
import com.moneybalancer.app.model.KokoRound
import com.moneybalancer.app.model.Routine
import com.moneybalancer.app.ui.bar.barSpace
import com.moneybalancer.app.ui.components.BigAmount
import com.moneybalancer.app.ui.components.NameAndAmount
import com.moneybalancer.app.ui.components.NameBadge
import com.moneybalancer.app.ui.components.Panel
import com.moneybalancer.app.ui.components.SectionTitle
import com.moneybalancer.app.ui.components.shortDate
import com.moneybalancer.app.ui.components.tabular
import com.moneybalancer.app.ui.motion.ADD_KOKO_KEY
import com.moneybalancer.app.ui.motion.ADD_ROUTINE_KEY
import com.moneybalancer.app.ui.motion.kokoKey
import com.moneybalancer.app.ui.motion.opensPage
import com.moneybalancer.app.ui.motion.routineKey
import com.moneybalancer.app.ui.theme.moneyColors
import java.time.LocalDate
import java.time.temporal.ChronoUnit

/** Common ones to start from, so only the amount and the date are left to fill in. */
private val STARTERS = listOf(
    "Gym" to Category.HEALTH, "Wi-Fi" to Category.BILLS, "Phone bill" to Category.PHONE,
    "Claude" to Category.BILLS, "Train season" to Category.TRANSPORT, "Netflix" to Category.FUN,
)

/** Payments that come back, and what is still owed to Koko. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun RoutinesScreen(
    state: UiState,
    onOpenRoutine: (Routine) -> Unit,
    onNewRoutine: (String, Category?) -> Unit,
    onOpenKoko: (Long) -> Unit,
    onNewKoko: () -> Unit,
) {
    val coming = upcoming(state.routines, state.rounds, state.today, state.today.plusDays(30))
    val buys = state.rounds.groupBy { it.purchase }.values.map { it.sortedBy(KokoRound::number) }
    val open = buys.filter { rounds -> rounds.any { !it.isPaid } }.sortedBy { rounds -> rounds.first { !it.isPaid }.date }
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(16.dp, 0.dp, 16.dp, barSpace)) {
        item {
            Column(Modifier.semantics(mergeDescendants = true) {}) {
                Text(
                    "Coming off in the next 30 days", style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                BigAmount(coming.sumOf { it.amountCents }, MaterialTheme.typography.displayMedium)
                Text(
                    coming.firstOrNull()?.let { "Next is ${it.name}, ${fromNow(it.date, state.today)}." }
                        ?: "Add what you pay every month. Each one then goes into your entries on its date, by itself.",
                    style = MaterialTheme.typography.bodyLarge,
                )
            }
        }
        item { SectionTitle("Routines") }
        item {
            Panel {
                state.routines.forEach { RoutineRow(it, state.today) { onOpenRoutine(it) } }
                AddRow("Add a routine", Modifier.opensPage(ADD_ROUTINE_KEY, MaterialTheme.shapes.medium)) { onNewRoutine("", null) }
            }
        }
        val names = state.routines.map { it.name.lowercase() }
        val starters = STARTERS.filter { (name, _) -> names.none { it.contains(name.lowercase().substringBefore(' ')) } }
        if (state.routines.size < 8 && starters.isNotEmpty()) {
            item {
                FlowRow(
                    Modifier.padding(top = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    starters.forEach { (name, category) -> Starter(name, category) { onNewRoutine(name, category) } }
                }
            }
        }
        item {
            val owed = open.flatten().filter { !it.isPaid }.sumOf { it.amountCents }
            SectionTitle("Koko", trailing = if (owed > 0) "${formatRupees(owed)} still to pay" else null)
        }
        item {
            Panel {
                open.forEach { KokoRow(it, state.today) { onOpenKoko(it.first().purchase) } }
                AddRow("Add a Koko buy", Modifier.opensPage(ADD_KOKO_KEY, MaterialTheme.shapes.medium), { NameBadge("Koko", Category.SHOPPING) }, onNewKoko)
            }
        }
        val done = buys.size - open.size
        if (done > 0) {
            item {
                Text(
                    if (done == 1) "1 Koko buy is fully paid." else "$done Koko buys are fully paid.",
                    Modifier.padding(start = 16.dp, top = 8.dp), style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

/** "tomorrow", "in 5 days, on 2 Jan". */
internal fun fromNow(date: LocalDate, today: LocalDate): String = when (val days = ChronoUnit.DAYS.between(today, date)) {
    0L -> "today"
    1L -> "tomorrow"
    in 2..30 -> "in $days days, on ${shortDate(date)}"
    else -> "on ${shortDate(date)}"
}

@Composable
private fun RoutineRow(routine: Routine, today: LocalDate, onClick: () -> Unit) = PayRow(
    Modifier.opensPage(routineKey(routine.id), MaterialTheme.shapes.medium), onClick,
    badge = { NameBadge(routine.name, routine.category) },
    name = routine.name, cents = routine.amountCents,
    detail = when (routine.everyMonths) {
        1 -> ""
        12 -> "Every year, "
        else -> "Every ${routine.everyMonths} months, "
    } + fromNow(routine.nextDate, today),
)

@Composable
private fun KokoRow(rounds: List<KokoRound>, today: LocalDate, onClick: () -> Unit) {
    val next = rounds.first { !it.isPaid }
    val left = rounds.filter { !it.isPaid }.sumOf { it.amountCents }
    PayRow(
        Modifier.opensPage(kokoKey(next.purchase), MaterialTheme.shapes.medium), onClick,
        badge = { KokoRing(rounds.count { it.isPaid }, rounds.size) },
        name = next.shop, cents = next.amountCents,
        detail = "Round ${next.number} of ${rounds.size}, ${shortDate(next.date)}. ${formatRupees(left)} left.",
    )
}

@Composable
private fun PayRow(modifier: Modifier, onClick: () -> Unit, badge: @Composable () -> Unit, name: String, cents: Long, detail: String) = Row(
    modifier.fillMaxWidth().background(MaterialTheme.colorScheme.surfaceContainerLowest).clickable(onClickLabel = "Change", onClick = onClick)
        .padding(horizontal = 16.dp, vertical = 10.dp),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(12.dp),
) {
    badge()
    Column(Modifier.weight(1f)) {
        NameAndAmount(name) {
            Text(formatRupees(cents), style = MaterialTheme.typography.bodyLarge.tabular, fontWeight = FontWeight.SemiBold)
        }
        Text(detail.replaceFirstChar(Char::uppercase), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

/** Koko's logo in a ring with one arc per round; the paid ones are filled. */
@Composable
internal fun KokoRing(paid: Int, all: Int, size: Dp = 44.dp) {
    val full = moneyColors.good
    val empty = MaterialTheme.colorScheme.surfaceVariant
    Box(Modifier.size(size), contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) {
            val width = this.size.minDimension * 0.12f
            val box = Size(this.size.width - width, this.size.height - width)
            val part = 360f / all
            repeat(all) { i ->
                drawArc(
                    if (i < paid) full else empty, -90f + i * part + 12f, part - 24f, false,
                    Offset(width / 2, width / 2), box, style = Stroke(width, cap = StrokeCap.Round),
                )
            }
        }
        NameBadge("Koko", Category.SHOPPING, size * 0.72f)
    }
}

@Composable
private fun AddRow(
    label: String, modifier: Modifier,
    badge: @Composable () -> Unit = { Icon(painterResource(R.drawable.ic_add), contentDescription = null, tint = MaterialTheme.colorScheme.primary) },
    onClick: () -> Unit,
) = Row(
    modifier.fillMaxWidth().background(MaterialTheme.colorScheme.surfaceContainerLowest).clickable(onClick = onClick)
        .heightIn(min = 60.dp).padding(horizontal = 16.dp, vertical = 8.dp),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(12.dp),
) {
    Box(Modifier.size(44.dp), contentAlignment = Alignment.Center) {
        badge()
    }
    Text(label, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
}

@Composable
private fun Starter(name: String, category: Category, onClick: () -> Unit) = Surface(
    onClick, shape = MaterialTheme.shapes.extraLarge, color = MaterialTheme.colorScheme.surfaceContainerLowest,
) {
    Row(
        Modifier.heightIn(min = 48.dp).padding(start = 8.dp, end = 16.dp), verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        NameBadge(name, category, 32.dp)
        Text(name, style = MaterialTheme.typography.labelLarge)
    }
}
