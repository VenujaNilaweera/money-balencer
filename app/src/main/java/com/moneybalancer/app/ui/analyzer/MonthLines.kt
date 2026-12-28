package com.moneybalancer.app.ui.analyzer

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.moneybalancer.app.logic.MonthLine
import com.moneybalancer.app.logic.formatRupees
import com.moneybalancer.app.ui.components.monthName
import com.moneybalancer.app.ui.components.tabular
import com.moneybalancer.app.ui.feel.LocalFeel
import com.moneybalancer.app.ui.feel.Touch
import com.moneybalancer.app.ui.theme.moneyColors

/** Spending over six months, and money in beside it if any was noted. Tapping a month shows its figures. */
@Composable
internal fun MonthLines(months: List<MonthLine>, modifier: Modifier = Modifier) {
    var chosen by rememberSaveable { mutableIntStateOf(months.lastIndex) }
    val feel = LocalFeel.current
    val scheme = MaterialTheme.colorScheme
    val inColor = moneyColors.good
    val outColor = moneyColors.out
    val month = months[chosen.coerceIn(months.indices)]
    val hasIncome = months.any { it.inCents > 0 }
    val highest = months.maxOf { maxOf(it.inCents, it.outCents) }.coerceAtLeast(1)
    Column(modifier, verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(monthName(month.month), style = MaterialTheme.typography.titleSmall)
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            if (hasIncome) Figure("Came in", month.inCents, inColor, Modifier.weight(1f))
            Figure("Spent", month.outCents, outColor, Modifier.weight(1f))
        }
        Canvas(Modifier.fillMaxWidth().height(120.dp)) {
            val step = size.width / months.size
            val pad = 6.dp.toPx()
            fun point(i: Int, cents: Long) = Offset(step * (i + 0.5f), size.height - pad - (size.height - 2 * pad) * cents / highest)
            drawLine(scheme.outlineVariant, Offset(0f, size.height - 1), Offset(size.width, size.height - 1), 1.dp.toPx())
            drawLine(scheme.surfaceVariant, Offset(step * (chosen + 0.5f), 0f), Offset(step * (chosen + 0.5f), size.height), 2.dp.toPx())
            fun line(color: Color, value: (MonthLine) -> Long) {
                val path = Path()
                months.forEachIndexed { i, m -> point(i, value(m)).let { if (i == 0) path.moveTo(it.x, it.y) else path.lineTo(it.x, it.y) } }
                drawPath(path, color, style = Stroke(2.5.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
                months.forEachIndexed { i, m ->
                    drawCircle(scheme.surfaceContainerLowest, 6.dp.toPx(), point(i, value(m)))
                    drawCircle(color, if (i == chosen) 5.dp.toPx() else 3.5.dp.toPx(), point(i, value(m)))
                }
            }
            if (hasIncome) line(inColor) { it.inCents }
            line(outColor) { it.outCents }
        }
        Row {
            months.forEachIndexed { i, m ->
                val isChosen = i == chosen
                Box(
                    Modifier.weight(1f).clip(CircleShape).background(if (isChosen) moneyColors.hero else Color.Transparent)
                        .selectable(isChosen, role = Role.Tab) { feel(Touch.PICK); chosen = i }.heightIn(min = 40.dp)
                        .semantics { contentDescription = monthName(m.month) },
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        monthName(m.month).take(3), style = MaterialTheme.typography.labelMedium,
                        color = if (isChosen) moneyColors.onHero else scheme.onSurfaceVariant, maxLines = 1, softWrap = false,
                    )
                }
            }
        }
    }
}

@Composable
private fun Figure(label: String, cents: Long, color: Color, modifier: Modifier) = Column(modifier.semantics(mergeDescendants = true) {}) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        Box(Modifier.size(10.dp).background(color, CircleShape))
        Text(label, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
    Text(formatRupees(cents), Modifier.padding(top = 2.dp), style = MaterialTheme.typography.titleMedium.tabular)
}
