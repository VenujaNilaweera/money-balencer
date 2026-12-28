package com.moneybalancer.app.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import com.moneybalancer.app.R
import com.moneybalancer.app.ui.feel.LocalFeel
import com.moneybalancer.app.ui.feel.Touch
import com.moneybalancer.app.ui.feel.feelsTaps
import com.moneybalancer.app.ui.motion.PullToClose
import com.moneybalancer.app.ui.theme.moneyColors

/** The orange button that finishes a page. */
@Composable
fun MainButton(label: String, modifier: Modifier = Modifier, enabled: Boolean = true, onClick: () -> Unit) = Button(
    onClick = onClick, enabled = enabled, shape = MaterialTheme.shapes.large,
    colors = ButtonDefaults.buttonColors(containerColor = moneyColors.action, contentColor = moneyColors.onAction),
    modifier = modifier.heightIn(min = 54.dp),
) { Text(label, style = MaterialTheme.typography.titleSmall) }

/** A page with fields, a save button under them, and a way to delete. Asks before losing changes. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EditPage(
    title: String,
    hasChanges: Boolean,
    onClose: () -> Unit,
    onSave: () -> Unit,
    /** The question before deleting, or null when there is nothing to delete yet. */
    deleteQuestion: String? = null,
    onDelete: () -> Unit = {},
    content: @Composable ColumnScope.() -> Unit,
) {
    val feel = LocalFeel.current
    var asksDelete by rememberSaveable { mutableStateOf(false) }
    var asksLeave by rememberSaveable { mutableStateOf(false) }
    fun close() { if (hasChanges) asksLeave = true else onClose() }
    PullToClose(asksFirst = hasChanges, onClose = { close() }) {
        Scaffold(
            topBar = {
                TopAppBar(
                    title = { Text(title) },
                    navigationIcon = { IconButton(onClick = { close() }) { Icon(painterResource(R.drawable.ic_close), "Close") } },
                    actions = {
                        if (deleteQuestion != null) {
                            IconButton(onClick = { asksDelete = true }) { Icon(painterResource(R.drawable.ic_delete), "Delete") }
                        }
                    },
                    colors = TopAppBarDefaults.topAppBarColors(scrolledContainerColor = MaterialTheme.colorScheme.background),
                )
            },
            bottomBar = {
                MainButton(
                    "Save",
                    Modifier.fillMaxWidth().navigationBarsPadding().imePadding().padding(horizontal = 16.dp, vertical = 10.dp), onClick = onSave,
                )
            },
        ) { padding ->
            Column(
                Modifier.padding(padding).verticalScroll(rememberScrollState()).padding(horizontal = 16.dp).padding(bottom = 16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
                content = content,
            )
        }
    }
    if (asksDelete && deleteQuestion != null) AlertDialog(
        modifier = Modifier.feelsTaps(),
        onDismissRequest = { asksDelete = false },
        title = { Text("Delete this?") },
        text = { Text(deleteQuestion) },
        confirmButton = {
            TextButton(onClick = { feel(Touch.DELETE); onDelete() }) { Text("Delete", color = MaterialTheme.colorScheme.error) }
        },
        dismissButton = { TextButton(onClick = { asksDelete = false }) { Text("Keep") } },
    )
    if (asksLeave) AlertDialog(
        modifier = Modifier.feelsTaps(),
        onDismissRequest = { asksLeave = false },
        title = { Text("Leave without saving?") },
        text = { Text("What you entered here will be lost.") },
        confirmButton = { TextButton(onClick = onClose) { Text("Leave") } },
        dismissButton = { TextButton(onClick = { asksLeave = false }) { Text("Keep editing") } },
    )
}

@Composable
fun NameField(text: String, onChange: (String) -> Unit, label: String, error: String?) = OutlinedTextField(
    value = text, onValueChange = { onChange(it.take(60)) }, label = { Text(label) }, singleLine = true,
    isError = error != null, supportingText = error?.let { { Text(it) } }, shape = MaterialTheme.shapes.medium,
    colors = OutlinedTextFieldDefaults.colors(
        focusedContainerColor = MaterialTheme.colorScheme.surfaceContainerLowest,
        unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainerLowest,
        errorContainerColor = MaterialTheme.colorScheme.surfaceContainerLowest,
    ),
    modifier = Modifier.fillMaxWidth(),
)
