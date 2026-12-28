package com.moneybalancer.app.ui.settings

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.moneybalancer.app.lock.*
import com.moneybalancer.app.settings.*
import com.moneybalancer.app.ui.components.*
import com.moneybalancer.app.ui.feel.LocalFeel
import com.moneybalancer.app.ui.feel.Touch
import com.moneybalancer.app.ui.feel.feelsTaps

@Composable
internal fun SwitchRow(
    icon: Int, title: String, detail: String, isOn: Boolean, enabled: Boolean = true, onChange: (Boolean) -> Unit,
) {
    val feel = LocalFeel.current
    RowContent(
        icon, title, detail, enabled,
        Modifier.toggleable(isOn, enabled = enabled, role = Role.Switch) { feel(if (it) Touch.PICK else Touch.UNPICK); onChange(it) },
    ) { Switch(checked = isOn, onCheckedChange = null, enabled = enabled) }
}

@Composable
internal fun SettingRow(
    icon: Int, title: String, detail: String, enabled: Boolean = true, onClick: (() -> Unit)? = null,
) = RowContent(
    icon, title, detail, enabled,
    if (onClick == null) Modifier.semantics(mergeDescendants = true) {} else Modifier.clickable(enabled, onClick = onClick),
) {}

@Composable
private fun RowContent(
    icon: Int, title: String, detail: String, enabled: Boolean, modifier: Modifier, end: @Composable () -> Unit,
) {
    val fade = if (enabled) 1f else 0.5f
    Row(
        modifier.fillMaxWidth().heightIn(min = 64.dp).padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Icon(
            painterResource(icon), contentDescription = null, Modifier.size(24.dp),
            tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = fade),
        )
        Column(Modifier.weight(1f)) {
            Text(
                title,
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurface.copy(alpha = fade),
            )
            Text(
                detail,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = fade),
            )
        }
        end()
    }
}

/** Asks for one of a few choices. */
@Composable
internal fun <T> ChoiceDialog(title: String, choices: List<T>, label: (T) -> String, selected: T, onPick: (T) -> Unit, onDismiss: () -> Unit) = AlertDialog(
    modifier = Modifier.feelsTaps(),
    onDismissRequest = onDismiss,
    title = { Text(title) },
    text = {
        Column {
            choices.forEach { choice ->
                Row(
                    Modifier.fillMaxWidth().heightIn(min = 48.dp).selectable(selected = selected == choice, role = Role.RadioButton) { onPick(choice) },
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    RadioButton(selected = selected == choice, onClick = null)
                    Text(label(choice), style = MaterialTheme.typography.bodyLarge)
                }
            }
        }
    },
    confirmButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
)
