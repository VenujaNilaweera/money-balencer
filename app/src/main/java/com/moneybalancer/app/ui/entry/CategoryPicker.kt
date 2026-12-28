package com.moneybalancer.app.ui.entry

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.moneybalancer.app.R
import com.moneybalancer.app.model.*
import com.moneybalancer.app.model.Category
import com.moneybalancer.app.model.TxnType
import com.moneybalancer.app.ui.theme.*
import com.moneybalancer.app.ui.theme.isLargeText
import com.moneybalancer.app.ui.theme.moneyColors

/** Large tiles, the likeliest category first. The rest open with "More". */
@Composable
fun CategoryPicker(
    /** Likeliest first; may be empty while that is still being worked out. */
    ranked: List<Category>,
    type: TxnType,
    selected: Category?,
    title: String,
    detail: String?,
    isError: Boolean,
    onPick: (Category) -> Unit,
) {
    var showAll by rememberSaveable { mutableStateOf(false) }
    val perRow = if (isLargeText) 2 else 3
    val likely = ranked.filter { it.type == type }
    // The chosen one always stays in view, in front.
    val ordered = (listOfNotNull(selected?.takeIf { it.type == type && it !in likely.take(5) }) + likely + Category.of(type)).distinct()
    val shown = if (showAll || ordered.size <= 6) ordered else ordered.take(5)

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Column(Modifier.semantics(mergeDescendants = true) { liveRegion = LiveRegionMode.Polite }) {
            Text(
                title,
                style = MaterialTheme.typography.titleMedium,
                color = if (isError) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface,
            )
            if (detail != null) {
                Text(
                    detail,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        val more = if (shown.size < ordered.size) listOf(null) else emptyList()
        (shown + more).chunked(perRow).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                row.forEach { category ->
                    if (category == null) {
                        Tile(R.drawable.ic_more_horiz, "More", false, Modifier.weight(1f)) { showAll = true }
                    } else {
                        Tile(category.icon, category.label, category == selected, Modifier.weight(1f)) { onPick(category) }
                    }
                }
                repeat(perRow - row.size) { Spacer(Modifier.weight(1f)) }
            }
        }
    }
}

@Composable
private fun Tile(icon: Int, label: String, isSelected: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    Surface(
        selected = isSelected,
        onClick = onClick,
        modifier = modifier,
        color = if (isSelected) moneyColors.hero else scheme.surfaceContainerLowest,
        contentColor = if (isSelected) moneyColors.onHero else scheme.onSurface,
        shape = MaterialTheme.shapes.medium,
    ) {
        Column(
            Modifier.heightIn(min = 72.dp).padding(horizontal = 4.dp, vertical = 10.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(4.dp, Alignment.CenterVertically),
        ) {
            Icon(
                painterResource(icon), contentDescription = null, Modifier.size(24.dp),
                tint = if (isSelected) moneyColors.onHero else scheme.primary,
            )
            Text(label, style = MaterialTheme.typography.labelLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}
