package com.moneybalancer.app.ui.home

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import com.moneybalancer.app.R
import com.moneybalancer.app.lock.*
import com.moneybalancer.app.lock.rememberIdentityCheck
import com.moneybalancer.app.model.timeAt
import com.moneybalancer.app.settings.*
import com.moneybalancer.app.settings.AppSettings
import com.moneybalancer.app.ui.components.*
import com.moneybalancer.app.ui.components.Panel
import com.moneybalancer.app.ui.components.timeLabel
import com.moneybalancer.app.ui.settings.*
import com.moneybalancer.app.ui.settings.rememberCanLock
import com.moneybalancer.app.ui.settings.rememberNotificationAccess

/** Offers the reminder and the lock once there is something to protect. Gone when both are settled. */
@Composable
fun SetupCard(settings: AppSettings) {
    if (settings.setupDone) return
    val notifications = rememberNotificationAccess()
    val offerReminder = settings.reminderOn && !notifications.isGranted
    val offerLock = !settings.lockOn && rememberCanLock()
    if (!offerReminder && !offerLock) return
    val turnLockOn = rememberIdentityCheck("Turn on the app lock") { settings.turnLock(true) }

    Panel(Modifier.padding(top = 12.dp)) {
        Column(Modifier.padding(start = 16.dp, end = 4.dp, top = 4.dp, bottom = 8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Finish setting up", Modifier.weight(1f), style = MaterialTheme.typography.titleSmall)
                IconButton(onClick = settings::finishSetup) {
                    Icon(painterResource(R.drawable.ic_close), "Not now", Modifier.size(20.dp))
                }
            }
            if (offerReminder) {
                Offer(R.drawable.ic_notifications, "Remind me around ${timeLabel(timeAt(settings.reminderAt))}", "Allow", notifications.ask)
            }
            if (offerLock) Offer(R.drawable.ic_fingerprint, "Lock with fingerprint", "Turn on", turnLockOn)
        }
    }
}

@Composable
private fun Offer(icon: Int, text: String, action: String, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().heightIn(min = 48.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Icon(painterResource(icon), null, Modifier.size(22.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(text, Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
        TextButton(onClick = onClick) { Text(action) }
    }
}
