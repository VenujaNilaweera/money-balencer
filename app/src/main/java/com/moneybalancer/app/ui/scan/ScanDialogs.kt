package com.moneybalancer.app.ui.scan

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.moneybalancer.app.ui.feel.feelsTaps

@Composable
fun ReadingDialog(isKoko: Boolean = false, onCancel: () -> Unit) {
    AlertDialog(
        modifier = Modifier.feelsTaps(),
        onDismissRequest = onCancel,
        title = { Text(if (isKoko) "Reading your screenshot" else "Reading your picture") },
        text = { LinearProgressIndicator(Modifier.fillMaxWidth()) },
        confirmButton = { TextButton(onClick = onCancel) { Text("Cancel") } },
    )
}

/** [reason] is set when the reader itself failed, which is not the photo's fault. */
@Composable
fun ScanFailedDialog(reason: String?, isKoko: Boolean = false, onRetry: () -> Unit, onType: () -> Unit, onDismiss: () -> Unit) {
    AlertDialog(
        modifier = Modifier.feelsTaps(),
        onDismissRequest = onDismiss,
        title = { Text(if (reason != null) "The reader stopped" else if (isKoko) "No payments found" else "No text found") },
        text = {
            Text(
                if (reason == null && isKoko) "Take the screenshot on the page in the Koko app that shows the price and the three payments."
                else if (reason == null) "Try again closer, with the whole bill flat and in focus."
                else "Something went wrong in the app, not with your photo ($reason). Try again, or type it in.",
            )
        },
        confirmButton = { TextButton(onClick = onRetry) { Text(if (isKoko) "OK" else "Try again") } },
        dismissButton = if (isKoko) null else { { TextButton(onClick = onType) { Text("Type it instead") } } },
    )
}
