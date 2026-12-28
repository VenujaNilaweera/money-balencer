package com.moneybalancer.app.ui.components

import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import com.moneybalancer.app.logic.centsToInput
import com.moneybalancer.app.logic.cleanAmountInput
import com.moneybalancer.app.logic.parseCents
import com.moneybalancer.app.ui.feel.LocalFeel
import com.moneybalancer.app.ui.feel.Touch
import com.moneybalancer.app.ui.feel.feelsTaps

/** Asks for one amount. */
@Composable
fun AmountDialog(
    title: String,
    label: String,
    currentCents: Long?,
    onSave: (Long) -> Unit,
    /** Null when there is nothing to remove. */
    onRemove: (() -> Unit)?,
    onDismiss: () -> Unit,
) {
    var text by rememberSaveable { mutableStateOf(currentCents?.let(::centsToInput) ?: "") }
    var showError by rememberSaveable { mutableStateOf(false) }
    val feel = LocalFeel.current
    AlertDialog(
        modifier = Modifier.feelsTaps(),
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            OutlinedTextField(
                value = text,
                onValueChange = { typed -> cleanAmountInput(typed)?.let { text = it; showError = false } },
                label = { Text(label) },
                prefix = { Text("Rs. ") },
                isError = showError,
                supportingText = if (showError) ({ Text("Enter an amount above zero") }) else null,
                singleLine = true,
                shape = MaterialTheme.shapes.medium,
                textStyle = MaterialTheme.typography.titleLarge,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                modifier = Modifier.fillMaxWidth(),
            )
        },
        confirmButton = {
            TextButton(onClick = {
                val cents = parseCents(text)
                if (cents == null) {
                    showError = true
                    feel(Touch.ERROR)
                } else onSave(cents)
            }) { Text("Save") }
        },
        dismissButton = {
            Row {
                if (onRemove != null) TextButton(onClick = onRemove) { Text("Remove") }
                TextButton(onClick = onDismiss) { Text("Cancel") }
            }
        },
    )
}
