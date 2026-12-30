package com.moneybalancer.app.ui.settings

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import android.text.format.Formatter
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.moneybalancer.app.MoneyActions
import com.moneybalancer.app.R
import com.moneybalancer.app.ui.components.MainButton
import com.moneybalancer.app.ui.components.Meter
import com.moneybalancer.app.ui.components.Panel
import com.moneybalancer.app.ui.feel.LocalFeel
import com.moneybalancer.app.ui.feel.Touch
import com.moneybalancer.app.ui.theme.moneyColors
import com.moneybalancer.app.update.Release
import com.moneybalancer.app.update.UpdateService
import com.moneybalancer.app.update.UpdateState
import java.io.File
import kotlinx.coroutines.launch

/** Looks for a new version when asked, downloads it, and hands it to Android to install. */
@Composable
internal fun UpdatePanel(actions: MoneyActions) {
    val updater = actions.updater
    val state by updater.state.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    val feel = LocalFeel.current
    fun install(file: File) = scope.launch {
        actions.backUpBeforeUpdate()
        context.startActivity(updater.install(file))
    }
    // The progress is shown in a notification. Without the permission it downloads all the same.
    var waiting by remember { mutableStateOf<Release?>(null) }
    val askToNotify = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        waiting?.let { UpdateService.start(context, it) }
        waiting = null
    }
    fun download(release: Release) {
        val mayNotify = Build.VERSION.SDK_INT < 33 ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
        if (mayNotify) UpdateService.start(context, release)
        else {
            waiting = release
            askToNotify.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }
    val askToInstall = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) {
        val now = updater.state.value
        if (updater.mayInstall && now is UpdateState.Ready) install(now.file)
    }

    Panel {
        val isBusy = state is UpdateState.Checking || state is UpdateState.Downloading
        SettingRow(
            R.drawable.ic_system_update_alt, "Check for updates",
            when (val now = state) {
                UpdateState.Idle -> "You have version ${updater.installed}"
                UpdateState.Checking -> "Looking on GitHub…"
                UpdateState.UpToDate -> "Version ${updater.installed} is the newest"
                is UpdateState.Failed -> now.reason
                else -> "You have version ${updater.installed}"
            },
            enabled = !isBusy,
        ) { feel(Touch.TAP); scope.launch { updater.check() } }

        val release = when (val now = state) {
            is UpdateState.Found -> now.release
            is UpdateState.Downloading -> now.release
            is UpdateState.Ready -> now.release
            is UpdateState.Failed -> now.release ?: return@Panel
            else -> return@Panel
        }
        Column(Modifier.padding(start = 16.dp, end = 16.dp, bottom = 16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text("Version ${release.version} is here", style = MaterialTheme.typography.titleMedium)
            if (release.notes.isNotEmpty()) Text(release.notes, style = MaterialTheme.typography.bodyMedium)
            when (val now = state) {
                is UpdateState.Found -> MainButton("Download, ${Formatter.formatShortFileSize(context, release.download.bytes)}", Modifier.fillMaxWidth()) { download(release) }
                is UpdateState.Failed -> MainButton("Try again", Modifier.fillMaxWidth()) { download(release) }
                is UpdateState.Downloading -> {
                    Text(
                        when {
                            now.isWaiting -> "${now.percent}%, waiting for the internet"
                            now.percent == 100 -> "Getting it ready"
                            else -> "${now.percent}% downloaded"
                        },
                        Modifier.semantics { liveRegion = LiveRegionMode.Polite }, style = MaterialTheme.typography.titleSmall,
                    )
                    Meter(now.percent / 100f, moneyColors.good)
                    Text(
                        "You can leave the app. It goes on, and a notification shows how far it is.",
                        style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    TextButton(onClick = { UpdateService.stop(context) }) { Text("Stop") }
                }
                is UpdateState.Ready -> {
                    MainButton("Install", Modifier.fillMaxWidth()) {
                        feel(Touch.TAP)
                        if (updater.mayInstall) install(now.file) else askToInstall.launch(updater.askToInstall())
                    }
                    Text(
                        if (updater.mayInstall) "Your entries stay. A backup is made first."
                        else "Android asks once whether this app may install updates. Turn it on, then come back.",
                        style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                else -> Unit
            }
        }
    }
}
