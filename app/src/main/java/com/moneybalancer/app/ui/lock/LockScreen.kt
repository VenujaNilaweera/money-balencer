package com.moneybalancer.app.ui.lock

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.unit.dp
import com.moneybalancer.app.R
import com.moneybalancer.app.lock.*
import com.moneybalancer.app.lock.canLock
import com.moneybalancer.app.lock.rememberIdentityCheck
import com.moneybalancer.app.ui.theme.moneyColors

/** Covers the app until the owner is confirmed. Asks by itself each time it comes to the front. */
@Composable
fun LockScreen(onUnlock: () -> Unit) {
    val context = LocalContext.current
    val check = rememberIdentityCheck("Unlock Money Balancer", onUnlock)
    LaunchedEffect(Unit) {
        // With the phone's own lock removed there is nothing left to check against, and removing it
        // needed the PIN, so the app opens instead of shutting its owner out.
        if (canLock(context)) check() else onUnlock()
    }
    Surface(Modifier.fillMaxSize(), color = moneyColors.hero, contentColor = moneyColors.onHero) {
        Column(
            Modifier.safeDrawingPadding().padding(32.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterVertically),
        ) {
            Icon(painterResource(R.drawable.ic_lock), contentDescription = null, Modifier.size(48.dp))
            Text("Money Balancer is locked", style = MaterialTheme.typography.headlineSmall)
            Button(
                onClick = check,
                colors = ButtonDefaults.buttonColors(moneyColors.onHero, moneyColors.hero),
                shape = MaterialTheme.shapes.medium,
                modifier = Modifier.heightIn(min = 54.dp),
            ) {
                Icon(painterResource(R.drawable.ic_fingerprint), contentDescription = null)
                Text("Unlock", Modifier.padding(start = 8.dp))
            }
        }
    }
}
