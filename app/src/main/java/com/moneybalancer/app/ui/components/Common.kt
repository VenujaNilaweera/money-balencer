package com.moneybalancer.app.ui.components

import androidx.annotation.DrawableRes
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import com.moneybalancer.app.R
import com.moneybalancer.app.logic.formatRupees
import com.moneybalancer.app.model.Category
import com.moneybalancer.app.ui.motion.SETTINGS_KEY
import com.moneybalancer.app.ui.motion.opensPage
import com.moneybalancer.app.ui.theme.PillAttention
import com.moneybalancer.app.ui.theme.PillGood
import com.moneybalancer.app.ui.theme.isLargeText
import com.moneybalancer.app.ui.theme.moneyColors
import java.time.YearMonth

/** Digits of equal width, so amounts in a list line up. */
val TextStyle.tabular: TextStyle get() = copy(fontFeatureSettings = "tnum")

@Composable
fun MonthSwitcher(month: YearMonth, onChange: (YearMonth) -> Unit, onSettings: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconButton(onClick = { onChange(month.minusMonths(1)) }) {
            Icon(painterResource(R.drawable.ic_chevron_left), "Previous month")
        }
        Text(
            monthLabel(month),
            Modifier.weight(1f).semantics { heading() },
            style = MaterialTheme.typography.titleMedium,
            textAlign = TextAlign.Center,
        )
        IconButton(
            onClick = { onChange(month.plusMonths(1)) },
            enabled = month < YearMonth.now(),
        ) {
            Icon(painterResource(R.drawable.ic_chevron_right), "Next month")
        }
        IconButton(onClick = onSettings, Modifier.opensPage(SETTINGS_KEY, CircleShape)) { Icon(painterResource(R.drawable.ic_settings), "Settings") }
    }
}

/** The category's symbol. Peach when the category needs attention, mint otherwise. */
@Composable
fun CategoryTile(category: Category, attention: Boolean = false) {
    val scheme = MaterialTheme.colorScheme
    Box(
        Modifier.size(44.dp).background(
            if (attention) moneyColors.attentionPaper else scheme.primaryContainer,
            MaterialTheme.shapes.medium,
        ),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            painterResource(category.icon),
            contentDescription = null, // the category name is always beside it
            tint = if (attention) moneyColors.attentionInk else scheme.onPrimaryContainer,
            modifier = Modifier.size(22.dp),
        )
    }
}

/** A plain white card that holds a list or a group of controls. */
@Composable
fun Panel(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    Surface(
        modifier.fillMaxWidth(),
        color = MaterialTheme.colorScheme.surfaceContainerLowest,
        shape = MaterialTheme.shapes.large,
    ) { Column(content = content) }
}

/** An amount with "Rs." and the cents smaller and quieter, so the rupees are read first. */
@Composable
fun BigAmount(
    cents: Long,
    style: TextStyle,
    modifier: Modifier = Modifier,
    quiet: Color = MaterialTheme.colorScheme.onSurfaceVariant,
) {
    val small = SpanStyle(color = quiet, fontSize = style.fontSize * 0.55f)
    val sign = if (cents < 0) "−" else ""
    val number = formatRupees(cents).removePrefix(sign).removePrefix("Rs. ")
    Text(
        buildAnnotatedString {
            append(sign)
            withStyle(small) { append("Rs. ") }
            append(number.substringBefore('.'))
            if ('.' in number) withStyle(small) { append("." + number.substringAfter('.')) }
        },
        modifier,
        style = style, // standing alone, so digits keep their natural spacing
    )
}

/**
 * A progress bar. [mark] draws a tick at that fraction, such as today's place in the month.
 * The numbers always sit next to it as text.
 */
@Composable
fun Meter(
    fraction: Float,
    color: Color,
    modifier: Modifier = Modifier,
    track: Color = MaterialTheme.colorScheme.surfaceVariant,
    mark: Float? = null,
) {
    val ink = MaterialTheme.colorScheme.onSurface
    Canvas(modifier.fillMaxWidth().height(14.dp)) {
        val bar = 7.dp.toPx()
        val y = (size.height - bar) / 2
        val round = CornerRadius(bar / 2)
        drawRoundRect(track, Offset(0f, y), Size(size.width, bar), round)
        if (fraction > 0f) {
            drawRoundRect(color, Offset(0f, y), Size((size.width * fraction).coerceAtLeast(bar), bar), round)
        }
        if (mark != null) {
            val x = (size.width * mark).coerceIn(1.dp.toPx(), size.width - 1.dp.toPx())
            drawLine(ink, Offset(x, 0f), Offset(x, size.height), 2.dp.toPx())
        }
    }
}

/** A short status in a rounded label, for the main card. */
@Composable
fun StatusPill(text: String, attention: Boolean) {
    val (paper, ink) = if (attention) PillAttention else PillGood
    Text(
        text,
        Modifier.background(paper, CircleShape).padding(horizontal = 10.dp, vertical = 4.dp),
        style = MaterialTheme.typography.labelMedium,
        color = ink,
    )
}

/** A name with its amount beside it, or below it when the text is large. */
@Composable
fun NameAndAmount(name: String, amount: @Composable RowScope.() -> Unit) {
    val title: @Composable (Modifier) -> Unit = {
        Text(name, it, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium)
    }
    val spaced = Arrangement.spacedBy(8.dp)
    if (isLargeText) {
        Column {
            title(Modifier)
            Row(horizontalArrangement = spaced, verticalAlignment = Alignment.CenterVertically, content = amount)
        }
    } else {
        Row(horizontalArrangement = spaced, verticalAlignment = Alignment.CenterVertically) {
            title(Modifier.weight(1f))
            amount()
        }
    }
}

@Composable
fun SectionTitle(text: String, modifier: Modifier = Modifier, trailing: String? = null) {
    Row(modifier.fillMaxWidth().padding(top = 20.dp, bottom = 8.dp)) {
        Text(
            text,
            Modifier.weight(1f).semantics { heading() },
            style = MaterialTheme.typography.titleSmall,
        )
        if (trailing != null) {
            Text(
                trailing,
                style = MaterialTheme.typography.bodyMedium.tabular,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
fun EmptyMessage(@DrawableRes icon: Int, title: String, body: String) {
    Column(
        Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 40.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Icon(
            painterResource(icon),
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(40.dp),
        )
        Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
        Text(
            body,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
    }
}
