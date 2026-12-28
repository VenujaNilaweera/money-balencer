package com.moneybalancer.app.ui.home

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.moneybalancer.app.logic.CategorySpend
import com.moneybalancer.app.ui.components.tabular
import com.moneybalancer.app.ui.theme.isLargeText
import com.moneybalancer.app.ui.theme.moneyColors
import kotlin.math.asin

private class Slice(val label: String, val cents: Long, val colour: Color)

/**
 * Where the month's money went. The whole ring is what came in, so the empty part is what is left;
 * when more went out than came in, the ring is full and shows spending only.
 */
@Composable
fun MonthRing(incomeCents: Long, spending: List<CategorySpend>, modifier: Modifier = Modifier) {
    val spentCents = spending.sumOf { it.cents }
    val whole = maxOf(incomeCents, spentCents).coerceAtLeast(1)
    val slices = slicesOf(spending)
    val centre = if (incomeCents > 0) "${percentOf(spentCents, incomeCents)}%" else "–"
    val caption = if (incomeCents > 0) "spent" else "no income"

    val ring: @Composable () -> Unit = {
        Box(
            Modifier.size(136.dp).clearAndSetSemantics {
                contentDescription =
                    if (incomeCents > 0) "$centre of the money that came in is spent" else "No income this month"
            },
            contentAlignment = Alignment.Center,
        ) {
            Ring(slices.map { it.colour to it.cents.toFloat() / whole })
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(centre, style = MaterialTheme.typography.headlineSmall)
                Text(
                    caption,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
    val legend: @Composable (Modifier) -> Unit = { legendModifier ->
        Column(legendModifier, verticalArrangement = Arrangement.spacedBy(6.dp)) {
            slices.forEach { LegendRow(it, percentOf(it.cents, whole)) }
        }
    }

    // Large text needs the full width for the names.
    if (isLargeText) {
        Column(
            modifier.fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            ring()
            legend(Modifier.fillMaxWidth())
        }
    } else {
        Row(
            modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(20.dp),
        ) {
            ring()
            legend(Modifier.weight(1f))
        }
    }
}

/** The four largest categories, and the rest together. */
@Composable
private fun slicesOf(spending: List<CategorySpend>): List<Slice> {
    val colours = moneyColors.ring
    val named = spending.take(colours.size).mapIndexed { i, it -> Slice(it.category.label, it.cents, colours[i]) }
    val rest = spending.drop(colours.size).sumOf { it.cents }
    return if (rest == 0L) named
    else named + Slice("Everything else", rest, MaterialTheme.colorScheme.outline)
}

private fun percentOf(part: Long, whole: Long) = ((part * 100 + whole / 2) / whole).toInt()

@Composable
private fun LegendRow(slice: Slice, percent: Int) {
    Row(
        Modifier.semantics(mergeDescendants = true) {},
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Box(Modifier.size(10.dp).background(slice.colour, CircleShape))
        Text(slice.label, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
        Text(
            if (percent == 0) "<1%" else "$percent%",
            style = MaterialTheme.typography.bodyMedium.tabular,
            fontWeight = FontWeight.SemiBold,
        )
    }
}

/** Draws separate, round-ended arcs over a faint full circle. Shares are fractions of the circle. */
@Composable
private fun Ring(shares: List<Pair<Color, Float>>) {
    val track = MaterialTheme.colorScheme.surfaceVariant
    Canvas(Modifier.fillMaxSize()) {
        val width = 14.dp.toPx()
        val radius = (size.minDimension - width) / 2
        val corner = Offset((size.width - 2 * radius) / 2, (size.height - 2 * radius) / 2)
        val box = Size(2 * radius, 2 * radius)
        drawArc(track, 0f, 360f, false, corner, box, style = Stroke(width))

        // Round ends stick out past the arc, so each arc gives up that much, plus a small gap.
        val end = Math.toDegrees(asin(width / 2 / radius).toDouble()).toFloat()
        val lost = 2 * end + 4f
        var start = -90f
        sweepsOf(shares.map { it.second }, smallest = lost + 1f).forEachIndexed { i, sweep ->
            drawArc(
                shares[i].first, start + lost / 2, sweep - lost, false, corner, box,
                style = Stroke(width, cap = StrokeCap.Round),
            )
            start += sweep
        }
    }
}

/** Degrees for each share. A tiny share is drawn at [smallest] so it can still be seen. */
internal fun sweepsOf(shares: List<Float>, smallest: Float): List<Float> {
    val total = shares.sum() * 360f
    val raised = shares.map { maxOf(it * 360f, smallest) }
    val room = maxOf(total, minOf(360f, smallest * shares.size))
    val excess = raised.sum() - room
    if (excess <= 0f) return raised
    // Take what the small ones gained from the larger ones, in proportion to their spare size.
    val spare = raised.sumOf { (it - smallest).toDouble() }.toFloat()
    return if (spare <= 0f) raised else raised.map { it - excess * (it - smallest) / spare }
}
