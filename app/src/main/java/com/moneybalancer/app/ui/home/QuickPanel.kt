package com.moneybalancer.app.ui.home

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.moneybalancer.app.R
import com.moneybalancer.app.logic.QuickAdd
import com.moneybalancer.app.logic.QuickButton
import com.moneybalancer.app.logic.formatRupees
import com.moneybalancer.app.logic.quickAdd
import com.moneybalancer.app.model.Category
import com.moneybalancer.app.model.Txn
import com.moneybalancer.app.model.TxnType
import com.moneybalancer.app.ui.components.EntryBadge
import com.moneybalancer.app.ui.components.NameBadge
import com.moneybalancer.app.ui.components.Panel
import com.moneybalancer.app.ui.components.tabular
import com.moneybalancer.app.ui.entry.CategoryPicker
import com.moneybalancer.app.ui.feel.LocalFeel
import com.moneybalancer.app.ui.feel.Touch
import com.moneybalancer.app.ui.feel.feelsTaps
import com.moneybalancer.app.ui.motion.SCAN_KEY
import com.moneybalancer.app.ui.motion.opensPage
import com.moneybalancer.app.ui.theme.isLargeText
import java.time.LocalDateTime
import java.time.temporal.ChronoUnit

/** Everything that adds an entry without filling in a form: the camera, the voice, and one-tap buttons. */
@Composable
fun QuickPanel(
    buttons: List<QuickButton>,
    txns: List<Txn>,
    onScan: () -> Unit,
    onSpeak: () -> Unit,
    onAdd: (Txn) -> Unit,
    /** Opens a form with this filled in: the first time, or to change the amount. */
    onFill: (QuickAdd) -> Unit,
    onButtons: (List<QuickButton>) -> Unit,
) {
    var isEditing by rememberSaveable { mutableStateOf(false) }
    // Bus names depend on the time, so they are worked out again whenever the entries change or Home reopens.
    val now = remember(txns) { LocalDateTime.now().truncatedTo(ChronoUnit.MINUTES) }
    val offers = remember(buttons, txns) { buttons.map { quickAdd(it, now, txns) } }
    Panel {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                WideButton(R.drawable.ic_photo_camera, if (isLargeText) "Scan" else "Scan a bill", Modifier.opensPage(SCAN_KEY, MaterialTheme.shapes.medium), onScan)
                WideButton(R.drawable.ic_mic, "Say it", Modifier, onSpeak)
            }
            val perRow = if (isLargeText) 2 else (offers.size + 1).coerceIn(2, 4)
            (offers + null).chunked(perRow).forEach { row ->
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    row.forEach { offer ->
                        if (offer == null) EditButton { isEditing = true }
                        else QuickTile(offer, onFill = { onFill(offer) }) {
                            val cents = offer.amountCents
                            if (cents == null) onFill(offer)
                            else LocalDateTime.now().truncatedTo(ChronoUnit.MINUTES).let {
                                onAdd(Txn(0, cents, offer.button.category, offer.note, it.toLocalDate(), it.toLocalTime()))
                            }
                        }
                    }
                    repeat(perRow - row.size) { Spacer(Modifier.weight(1f)) }
                }
            }
        }
    }
    if (isEditing) EditButtons(buttons, onButtons) { isEditing = false }
}

@Composable
private fun RowScope.WideButton(icon: Int, label: String, modifier: Modifier, onClick: () -> Unit) {
    val feel = LocalFeel.current
    Surface(
        onClick = { feel(Touch.TAP); onClick() },
        modifier = modifier.weight(1f),
        color = MaterialTheme.colorScheme.primaryContainer,
        contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
        shape = MaterialTheme.shapes.medium,
    ) {
        Row(
            Modifier.heightIn(min = 52.dp).padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
        ) {
            Icon(painterResource(icon), contentDescription = null, Modifier.size(22.dp))
            Text(label, style = MaterialTheme.typography.labelLarge)
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun RowScope.QuickTile(offer: QuickAdd, onFill: () -> Unit, onClick: () -> Unit) {
    val amount = offer.amountCents?.let(::formatRupees)
    val feel = LocalFeel.current
    Column(
        Modifier.weight(1f).clip(MaterialTheme.shapes.medium)
            .combinedClickable(
                onClickLabel = if (amount == null) "Set the amount" else "Add ${offer.note}, $amount",
                onLongClickLabel = "Add with another amount",
                onLongClick = onFill,
                onClick = { feel(Touch.TAP); onClick() },
            )
            .padding(vertical = 8.dp).semantics(mergeDescendants = true) {},
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        EntryBadge(offer.button.name, offer.button.category)
        TileText(offer.note, amount ?: "Set amount")
    }
}

@Composable
private fun RowScope.EditButton(onClick: () -> Unit) = Column(
    Modifier.weight(1f).clip(MaterialTheme.shapes.medium).combinedClickable(onClick = onClick, onClickLabel = "Change these buttons")
        .padding(vertical = 8.dp).semantics(mergeDescendants = true) {},
    horizontalAlignment = Alignment.CenterHorizontally,
    verticalArrangement = Arrangement.spacedBy(4.dp),
) {
    Box(
        Modifier.size(44.dp).background(MaterialTheme.colorScheme.surfaceVariant, CircleShape),
        contentAlignment = Alignment.Center,
    ) { Icon(painterResource(R.drawable.ic_edit), contentDescription = null, Modifier.size(22.dp)) }
    TileText("Change", "buttons")
}

@Composable
private fun TileText(title: String, detail: String) = Column(horizontalAlignment = Alignment.CenterHorizontally) {
    Text(title, style = MaterialTheme.typography.labelMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
    Text(
        detail, style = MaterialTheme.typography.labelSmall.tabular, color = MaterialTheme.colorScheme.onSurfaceVariant,
        maxLines = 1, overflow = TextOverflow.Ellipsis,
    )
}

@Composable
private fun EditButtons(buttons: List<QuickButton>, onChange: (List<QuickButton>) -> Unit, onClose: () -> Unit) {
    var name by rememberSaveable { mutableStateOf("") }
    var category by rememberSaveable { mutableStateOf<Category?>(null) }
    AlertDialog(
        modifier = Modifier.feelsTaps(),
        onDismissRequest = onClose,
        title = { Text("Quick buttons") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                Text("One tap adds it with the last amount. Hold a button to use another amount.", Modifier.padding(bottom = 8.dp))
                buttons.forEach { button ->
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        EntryBadge(button.name, button.category, 36.dp)
                        Text(button.name, Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
                        IconButton(onClick = { onChange(buttons - button) }) {
                            Icon(painterResource(R.drawable.ic_close), "Remove ${button.name}")
                        }
                    }
                }
                OutlinedTextField(
                    name, { name = it.take(20) }, Modifier.fillMaxWidth().padding(vertical = 12.dp),
                    label = { Text("New button, such as Tea") }, singleLine = true, shape = MaterialTheme.shapes.medium,
                    leadingIcon = if (name.isBlank()) null else {
                        { NameBadge(name, category ?: Category.OTHER_EXPENSE, 28.dp) }
                    },
                )
                if (name.isNotBlank()) {
                    CategoryPicker(emptyList(), TxnType.EXPENSE, category, "Which category?", null, false) {
                        category = it
                        onChange(buttons.filterNot { b -> b.name.equals(name.trim(), true) } + QuickButton(name.trim(), it))
                        name = ""
                        category = null
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onClose) { Text("Done") } },
    )
}
