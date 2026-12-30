package com.moneybalancer.app.ui.analyzer

import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Checkbox
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.moneybalancer.app.logic.BarPart
import com.moneybalancer.app.logic.SpendBar
import com.moneybalancer.app.logic.SpendBars
import com.moneybalancer.app.logic.formatRupees
import com.moneybalancer.app.model.Category
import com.moneybalancer.app.ui.components.NameAndAmount
import com.moneybalancer.app.ui.components.tabular
import com.moneybalancer.app.ui.feel.LocalFeel
import com.moneybalancer.app.ui.feel.Touch
import com.moneybalancer.app.ui.theme.colour
import com.moneybalancer.app.ui.theme.isLargeText
import com.moneybalancer.app.ui.theme.moneyColors
import java.util.Locale
import kotlin.math.abs

private val TALLEST = 120.dp
/** How strongly the period before is drawn, next to the one looked at. */
private const val FADED = 0.6f

/**
 * One bar per day or week, split into the colours of the categories. With the tick on, the same days
 * of [beforeName] stand faded to the left of each bar. Tapping a bar shows what it is made of.
 */
@Composable
fun SpendChart(chart: SpendBars, beforeName: String, isComparing: Boolean, onCompare: (Boolean) -> Unit, modifier: Modifier = Modifier) {
    val feel = LocalFeel.current
    var chosen by remember(chart) { mutableStateOf<Int?>(null) }
    // Goes from 0 to 1 as the bars make room for those of the time before.
    val room by animateFloatAsState(if (isComparing) 1f else 0f, label = "room")
    val most = chart.bars.maxOf { it.cents }
    val mostEver by animateFloatAsState((if (isComparing) maxOf(most, chart.bars.maxOf { it.beforeCents }) else most).coerceAtLeast(1) / 100f, label = "most")
    val bar = chosen?.let { chart.bars[it] }
    Column(modifier.padding(16.dp).animateContentSize(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(headline(chart, bar, beforeName, isComparing), style = MaterialTheme.typography.titleSmall)
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.Bottom) {
            chart.bars.forEachIndexed { i, one ->
                val isChosen = chosen == i
                Column(
                    // The name turning dark answers the tap; a ripple would need a clip, which cuts long names.
                    Modifier.weight(1f)
                        .toggleable(isChosen, remember { MutableInteractionSource() }, indication = null, role = Role.Button) { feel(if (it) Touch.PICK else Touch.UNPICK); chosen = if (it) i else null }
                        .semantics {
                            contentDescription = "${one.label}: ${formatRupees(one.cents)}" +
                                if (isComparing) ", $beforeName ${formatRupees(one.beforeCents)}" else ""
                        },
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Bars(one, room, mostEver, hasAmount = !(isComparing && isLargeText))
                    Box(Modifier.fillMaxWidth().background(if (isChosen) moneyColors.hero else Color.Transparent, CircleShape), contentAlignment = Alignment.Center) {
                        Text(
                            one.label, Modifier.clearAndSetSemantics {}.wrapContentWidth(unbounded = true).padding(vertical = 4.dp),
                            style = MaterialTheme.typography.labelSmall.tabular, softWrap = false,
                            color = if (isChosen) moneyColors.onHero else MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }
        Row(
            Modifier.fillMaxWidth().heightIn(min = 48.dp).clip(MaterialTheme.shapes.small)
                .toggleable(isComparing, role = Role.Checkbox) { feel(if (it) Touch.PICK else Touch.UNPICK); onCompare(it) },
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Checkbox(isComparing, onCheckedChange = null)
            Text("Compare with $beforeName", style = MaterialTheme.typography.bodyLarge)
        }
        if (bar == null) Names(if (isComparing) chart.categories else chart.categories.filter { c -> chart.bars.any { b -> b.parts.any { it.category == c } } })
        else MadeOf(bar, chart.categories, beforeName, isComparing)
    }
}

private fun headline(chart: SpendBars, bar: SpendBar?, beforeName: String, isComparing: Boolean): String {
    val most = chart.bars.maxBy { it.cents }
    val change = chart.cents - chart.beforeCents
    return when {
        bar != null -> "${bar.label}: ${formatRupees(bar.cents)}"
        isComparing && chart.bars.all { it.beforeCents == 0L } -> "Nothing noted for $beforeName"
        isComparing && change == 0L -> "The same as $beforeName by now"
        isComparing -> "${formatRupees(abs(change))} ${if (change > 0) "more" else "less"} than $beforeName" +
            // A month that isn't over is held against as many days.
            if (chart.beforeCents < chart.bars.sumOf { it.beforeCents }) " by this day" else ""
        most.cents == 0L -> "Nothing spent in these days"
        else -> "Most on ${most.label}: ${formatRupees(most.cents)}"
    }
}

/** The bar of these days, with its amount, and the faded one to its left as far as there is [room]. */
@Composable
private fun Bars(bar: SpendBar, room: Float, mostRupees: Float, hasAmount: Boolean) {
    val style = MaterialTheme.typography.labelSmall
    val label = with(LocalDensity.current) { style.lineHeight.toDp() } + 4.dp
    val colours = (bar.parts + bar.before).associate { it.category to it.category.colour }
    val empty = MaterialTheme.colorScheme.outlineVariant
    fun share(cents: Long) = (cents / 100f / mostRupees).coerceIn(0f, 1f)
    Box(Modifier.fillMaxWidth().height(TALLEST + label), contentAlignment = Alignment.TopCenter) {
        Canvas(Modifier.fillMaxWidth().height(TALLEST).align(Alignment.BottomCenter)) {
            val gap = 2.dp.toPx() * room
            val old = (size.width - gap) / 2 * room
            if (room > 0f) stack(bar.before, 0f, old, share(bar.beforeCents), colours, FADED * room, empty)
            stack(bar.parts, old + gap, size.width - old - gap, share(bar.cents), colours, 1f, empty)
        }
        if (bar.cents > 0 && hasAmount) {
            // Above its own bar, which moves to the right half: over the faded one it would read as that one's.
            Text(
                shortAmount(bar.cents),
                Modifier.clearAndSetSemantics {}.fillMaxWidth(1f - room / 2).align(Alignment.TopEnd).wrapContentWidth(unbounded = true)
                    .graphicsLayer { translationY = TALLEST.toPx() * (1 - share(bar.cents)) },
                style = style, softWrap = false,
            )
        }
    }
}

/** Parts on top of each other from the bottom up, rounded at the top and with a thin gap between them. */
private fun DrawScope.stack(parts: List<BarPart>, left: Float, width: Float, share: Float, colours: Map<Category, Color>, alpha: Float, empty: Color) {
    if (width <= 0f) return
    val total = parts.sumOf { it.cents }
    // A day with nothing spent keeps a thin line, so it reads as zero, not as missing.
    if (total == 0L) return drawRect(empty, Offset(left, size.height - 2.dp.toPx()), Size(width, 2.dp.toPx()), alpha)
    val height = (size.height * share).coerceAtLeast(3.dp.toPx())
    val corner = CornerRadius(minOf(6.dp.toPx(), height, width / 2))
    val shape = Path().apply { addRoundRect(RoundRect(Rect(left, size.height - height, left + width, size.height), topLeft = corner, topRight = corner)) }
    val gap = 1.5.dp.toPx()
    clipPath(shape) {
        var bottom = size.height
        parts.forEachIndexed { i, part ->
            val tall = height * part.cents / total
            // Too thin for a gap: the sliver keeps its colour instead.
            val space = if (i < parts.lastIndex && tall > gap * 2) gap else 0f
            drawRect(colours.getValue(part.category), Offset(left, bottom - tall + space), Size(width, tall - space), alpha)
            bottom -= tall
        }
    }
}

@Composable
private fun Dot(category: Category) = Box(Modifier.size(10.dp).background(category.colour, CircleShape))

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Names(categories: List<Category>) = FlowRow(horizontalArrangement = Arrangement.spacedBy(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
    categories.forEach {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Dot(it)
            Text(it.label, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

/** The categories of one bar with their amounts, and what they were before. */
@Composable
private fun MadeOf(bar: SpendBar, order: List<Category>, beforeName: String, isComparing: Boolean) {
    val now = bar.parts.associate { it.category to it.cents }
    val before = if (isComparing) bar.before.associate { it.category to it.cents } else emptyMap()
    val quiet = MaterialTheme.colorScheme.onSurfaceVariant
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        order.filter { it in now || it in before }.forEach { category ->
            Row(Modifier.semantics(mergeDescendants = true) {}, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Dot(category)
                Column {
                    NameAndAmount(category.label) {
                        Text(formatRupees(now[category] ?: 0), style = MaterialTheme.typography.bodyLarge.tabular, fontWeight = FontWeight.SemiBold)
                    }
                    if (isComparing) {
                        Text(
                            "${formatRupees(before[category] ?: 0)} ${if (beforeName.first().isUpperCase()) "in $beforeName" else beforeName}",
                            style = MaterialTheme.typography.bodyMedium.tabular, color = quiet,
                        )
                    }
                }
            }
        }
        if (now.isEmpty() && before.isEmpty()) Text("Nothing spent", style = MaterialTheme.typography.bodyMedium, color = quiet)
    }
}

/** 850, 1.4k, 12k: short enough to sit above a bar. */
internal fun shortAmount(cents: Long): String {
    val rupees = cents / 100.0
    return when {
        rupees < 999.5 -> String.format(Locale.ENGLISH, "%.0f", rupees)
        rupees < 9_950 -> String.format(Locale.ENGLISH, "%.1fk", rupees / 1000).replace(".0k", "k")
        else -> String.format(Locale.ENGLISH, "%.0fk", rupees / 1000)
    }
}
