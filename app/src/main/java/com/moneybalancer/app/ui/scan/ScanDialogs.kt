package com.moneybalancer.app.ui.scan

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier

@Composable
fun ReadingDialog(onCancel: () -> Unit) {
    AlertDialog(
        onDismissRequest = onCancel,
        title = { Text("Reading your bill") },
        text = { LinearProgressIndicator(Modifier.fillMaxWidth()) },
        confirmButton = { TextButton(onClick = onCancel) { Text("Cancel") } },
    )
}

/** [reason] is set when the reader itself failed, which is not the photo's fault. */
@Composable
fun ScanFailedDialog(reason: String?, onRetry: () -> Unit, onType: () -> Unit, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (reason == null) "No text found" else "The reader stopped") },
        text = { 
            Text(
                if (reason == null) "Try again closer, with the whole bill flat and in focus."
                else "Something went wrong in the app, not with your photo ($reason). Try again, or type it in.",
            )
         },
        confirmButton = { TextButton(onClick = onRetry) { Text("Try again") } },
        dismissButton = { TextButton(onClick = onType) { Text("Type it instead") } },
    )
}
