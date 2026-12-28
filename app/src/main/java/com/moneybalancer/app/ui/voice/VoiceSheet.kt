package com.moneybalancer.app.ui.voice

import android.Manifest
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.moneybalancer.app.R
import com.moneybalancer.app.logic.numberWordsToDigits
import com.moneybalancer.app.ui.components.*
import com.moneybalancer.app.ui.components.rememberPermission
import com.moneybalancer.app.ui.feel.feelsTaps
import com.moneybalancer.app.voice.Speech
import com.moneybalancer.app.voice.listen

/** Listens for one spoken entry, such as "bus fifty rupees", and hands it over as text. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun VoiceSheet(onText: (String) -> Unit, onDismiss: () -> Unit) {
    val context = LocalContext.current
    var attempt by remember { mutableIntStateOf(0) }
    var heard by remember { mutableStateOf("") }
    var problem by remember { mutableStateOf<String?>(null) }
    val permission = rememberPermission(Manifest.permission.RECORD_AUDIO)
    LaunchedEffect(Unit) { if (!permission.isGranted) permission.ask() }

    LaunchedEffect(attempt, permission.isGranted) {
        if (!permission.isGranted) return@LaunchedEffect
        heard = ""
        problem = null
        listen(context).collect { speech ->
            when (speech) {
                is Speech.Partly -> heard = speech.text
                is Speech.Heard -> onText(numberWordsToDigits(speech.text))
                is Speech.Failed -> problem = speech.message
            }
        }
    }

    ModalBottomSheet(modifier = Modifier.feelsTaps(), onDismissRequest = onDismiss) {
        Column(
            Modifier.fillMaxWidth().padding(horizontal = 24.dp).padding(bottom = 24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Box(
                Modifier.size(72.dp).background(MaterialTheme.colorScheme.primaryContainer, CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    painterResource(R.drawable.ic_mic),
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onPrimaryContainer,
                    modifier = Modifier.size(32.dp),
                )
            }
            Text(
                when {
                    !permission.isGranted -> "Allow the microphone to add by voice"
                    problem != null -> "That didn't work"
                    heard.isNotEmpty() -> heard
                    else -> "Listening"
                },
                Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                style = MaterialTheme.typography.headlineSmall,
                textAlign = TextAlign.Center,
            )
            Text(
                when {
                    !permission.isGranted -> "It is used only while this panel is open. Your phone's speech service turns the words into text."
                    else -> problem ?: "Say what and how much, such as “bus fifty rupees”."
                },
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
            if (!permission.isGranted) {
                Button(onClick = permission.ask, shape = MaterialTheme.shapes.medium) {
                    Text(if (permission.isBlocked) "Open phone settings" else "Allow microphone")
                }
            } else if (problem != null) {
                Button(onClick = { attempt++ }, shape = MaterialTheme.shapes.medium) { Text("Try again") }
            }
            TextButton(onClick = onDismiss) { Text("Type it instead") }
        }
    }
}
