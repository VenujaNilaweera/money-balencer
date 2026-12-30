package com.moneybalancer.app.ui.calculator

import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.moneybalancer.app.R
import com.moneybalancer.app.logic.Value
import com.moneybalancer.app.logic.formatRupees
import com.moneybalancer.app.model.Category
import com.moneybalancer.app.model.Every
import com.moneybalancer.app.ui.components.EntryBadge
import com.moneybalancer.app.ui.components.tabular

val PETROL = Value("Petrol", 0, Category.TRANSPORT, isPetrol = true)

/** The user's own values in a row: a tap or a drag puts one to use. */
@Composable
fun Tray(
    title: String,
    values: List<Value>,
    board: DragBoard,
    onTap: (Value) -> Unit,
    onDrop: (Value, Any) -> Unit,
    modifier: Modifier = Modifier,
    /** For a value that isn't there yet. */
    onType: (() -> Unit)? = null,
) = Column(modifier, verticalArrangement = Arrangement.spacedBy(6.dp)) {
    Text(title, Modifier.padding(horizontal = 16.dp), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    Row(Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        if (onType != null) Surface(onClick = onType, shape = MaterialTheme.shapes.medium, color = MaterialTheme.colorScheme.primaryContainer) {
            Row(Modifier.heightIn(min = 56.dp).padding(horizontal = 14.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(painterResource(R.drawable.ic_add), null, Modifier.size(20.dp))
                Text("Type one", style = MaterialTheme.typography.labelLarge)
            }
        }
        values.forEach { value ->
            key(value.name.lowercase(), value.every) {
                ValueChip(value, Modifier.clip(MaterialTheme.shapes.medium).clickable { onTap(value) }.holdToDrag(board, value) { onDrop(value, it) })
            }
        }
    }
}

@Composable
fun ValueChip(value: Value, modifier: Modifier = Modifier, color: Color = MaterialTheme.colorScheme.surfaceContainerLowest, elevation: Dp = 0.dp) =
    Surface(modifier, shape = MaterialTheme.shapes.medium, color = color, shadowElevation = elevation) {
        Row(Modifier.heightIn(min = 56.dp).padding(start = 10.dp, end = 14.dp, top = 6.dp, bottom = 6.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            EntryBadge(value.name, value.category, 32.dp)
            Column {
                Text(value.name.ifBlank { "No name" }, Modifier.widthIn(max = 180.dp), style = MaterialTheme.typography.labelLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(
                    if (value.isPetrol && value.cents == 0L) "By the km" else formatRupees(value.cents) + if (value.every == Every.MONTH) " a month" else "",
                    style = MaterialTheme.typography.bodyMedium.tabular, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1,
                )
            }
        }
    }
