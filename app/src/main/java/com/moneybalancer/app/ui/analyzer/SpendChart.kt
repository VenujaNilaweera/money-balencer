package com.moneybalancer.app.ui.analyzer

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.moneybalancer.app.logic.SpendBar
import com.moneybalancer.app.logic.formatRupees
import com.moneybalancer.app.ui.components.tabular
import com.moneybalancer.app.ui.theme.moneyColors
import java.util.Locale

private val TALLEST = 96.dp

/** One bar per day or week. The highest is darker and is named in the line above the chart. */
@Composable
fun SpendChart(bars: List<SpendBar>, modifier: Modifier = Modifier) {
    val highest = bars.maxBy { it.cents }
    Column(modifier, verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(
            if (highest.cents == 0L) "Nothing spent in these days"
            else "Most on ${highest.label}: ${formatRupees(highest.cents)}",
            style = MaterialTheme.typography.titleSmall,
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.Bottom) {
            bars.forEach { bar ->
                Column(
                    Modifier.weight(1f).clearAndSetSemantics {
                        contentDescription = "${bar.label}: ${formatRupees(bar.cents)}"
                    },
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(4.dp, Alignment.Bottom),
                ) {
                    if (bar.cents > 0) {
                        Text(
                            shortAmount(bar.cents),
                            style = MaterialTheme.typography.labelSmall,
                            softWrap = false,
                            overflow = TextOverflow.Visible,
                        )
                    }
                    Box(contentAlignment = Alignment.BottomCenter) {
                        // A day with nothing spent keeps a thin line, so it reads as zero, not as missing.
                        val share = if (highest.cents == 0L) 0f else bar.cents.toFloat() / highest.cents
                        Box(
                            Modifier
                                .fillMaxWidth()
                                .height((TALLEST * share).coerceAtLeast(2.dp))
                                .background(
                                    if (bar === highest) MaterialTheme.colorScheme.primary else moneyColors.quietBar,
                                    RoundedCornerShape(topStart = 6.dp, topEnd = 6.dp),
                                ),
                        )
                    }
                    Text(
                        bar.label,
                        style = MaterialTheme.typography.labelSmall.tabular,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        softWrap = false,
                        overflow = TextOverflow.Visible,
                    )
                }
            }
        }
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
