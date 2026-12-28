package com.moneybalancer.app.ui.settings

import android.Manifest
import android.content.Context
import android.os.Build
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.core.app.NotificationManagerCompat
import androidx.lifecycle.compose.LifecycleResumeEffect
import com.moneybalancer.app.R
import com.moneybalancer.app.lock.*
import com.moneybalancer.app.lock.canLock
import com.moneybalancer.app.lock.rememberIdentityCheck
import com.moneybalancer.app.model.timeAt
import com.moneybalancer.app.reminder.scheduleReminder
import com.moneybalancer.app.settings.*
import com.moneybalancer.app.settings.AppSettings
import com.moneybalancer.app.settings.ThemeChoice
import com.moneybalancer.app.ui.components.*
import com.moneybalancer.app.ui.components.Panel
import com.moneybalancer.app.ui.components.Permission
import com.moneybalancer.app.ui.components.SectionTitle
import com.moneybalancer.app.ui.components.openAppInfo
import com.moneybalancer.app.ui.components.rememberPermission
import com.moneybalancer.app.ui.components.timeLabel
import com.moneybalancer.app.ui.entry.PickTime
import com.moneybalancer.app.ui.motion.PullToClose

private enum class SettingsDialog { TIME, THEME }

/** Laid out like the phone's own settings: groups of rows, each with its current value underneath. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(settings: AppSettings, onClose: () -> Unit) {
    val context = LocalContext.current
    var dialog by rememberSaveable { mutableStateOf<SettingsDialog?>(null) }
    val notifications = rememberNotificationAccess()
    val hasPhoneLock = rememberCanLock()
    val switchLock = rememberIdentityCheck(
        if (settings.lockOn) "Turn off the app lock" else "Turn on the app lock",
    ) { settings.turnLock(!settings.lockOn) }

    PullToClose(onClose = onClose) {
        Scaffold(
            topBar = {
                TopAppBar(
                    title = { Text("Settings") },
                    navigationIcon = {
                        IconButton(onClick = onClose) { Icon(painterResource(R.drawable.ic_chevron_left), "Back") }
                    },
                    colors = TopAppBarDefaults.topAppBarColors(
                        scrolledContainerColor = MaterialTheme.colorScheme.background,
                    ),
                )
            },
        ) { padding ->
            Column(
                Modifier.padding(padding).verticalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp).padding(bottom = 24.dp),
            ) {
                SectionTitle("Reminder")
                Panel {
                    SwitchRow(
                        R.drawable.ic_notifications,
                        "Daily reminder",
                        if (settings.reminderOn && !notifications.isGranted) "Notifications are off for this app. Tap to allow."
                        else "A nudge to note the day's spending",
                        isOn = settings.reminderOn && notifications.isGranted,
                    ) { on ->
                        settings.turnReminder(on)
                        scheduleReminder(context, settings)
                        if (on && !notifications.isGranted) notifications.ask()
                    }
                    SettingRow(
                        R.drawable.ic_schedule, "Time", "Around ${timeLabel(timeAt(settings.reminderAt))}",
                        enabled = settings.reminderOn,
                    ) { dialog = SettingsDialog.TIME }
                    if (isXiaomi) {
                        SettingRow(
                            R.drawable.ic_smartphone, "Reminder not arriving?",
                            "Turn on Autostart for this app. Redmi phones stop alarms without it.",
                        ) { openAppInfo(context) }
                    }
                }

                SectionTitle("Security")
                Panel {
                    SwitchRow(
                        R.drawable.ic_fingerprint,
                        "App lock",
                        if (hasPhoneLock) "Open with your fingerprint or the phone's PIN. Also hides the app in recent apps and blocks screenshots."
                        else "Set a screen lock in your phone's settings first",
                        isOn = settings.lockOn,
                        enabled = hasPhoneLock,
                    ) { switchLock() }
                }

                SectionTitle("Permissions")
                Panel {
                    PermissionRow(R.drawable.ic_photo_camera, "Camera", Manifest.permission.CAMERA, "scan bills")
                    PermissionRow(R.drawable.ic_mic, "Microphone", Manifest.permission.RECORD_AUDIO, "add by voice")
                }

                SectionTitle("Display")
                Panel {
                    SettingRow(R.drawable.ic_contrast, "Theme", settings.theme.label) { dialog = SettingsDialog.THEME }
                }

                SectionTitle("About")
                Panel {
                    SettingRow(
                        R.drawable.ic_lock, "Your data",
                        "Entries are kept only on this phone, and this app has no internet access. " +
                            "Deleting the app deletes them.",
                    )
                    SettingRow(R.drawable.ic_info, "Version", versionOf(context))
                }
            }
        }
    }

    when (dialog) {
        SettingsDialog.TIME -> PickTime(
            minutes = settings.reminderAt,
            onPick = { settings.remindAt(it); scheduleReminder(context, settings); dialog = null },
            onDismiss = { dialog = null },
        )
        SettingsDialog.THEME -> AlertDialog(
            onDismissRequest = { dialog = null },
            title = { Text("Theme") },
            text = {
                Column {
                    ThemeChoice.entries.forEach { choice ->
                        Row(
                            Modifier.fillMaxWidth().heightIn(min = 48.dp).selectable(
                                selected = settings.theme == choice,
                                role = Role.RadioButton,
                            ) { settings.chooseTheme(choice); dialog = null },
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            RadioButton(selected = settings.theme == choice, onClick = null)
                            Text(choice.label, style = MaterialTheme.typography.bodyLarge)
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { dialog = null }) { Text("Cancel") } },
        )
        null -> Unit
    }
}

private val isXiaomi = Build.MANUFACTURER.lowercase() in setOf("xiaomi", "redmi", "poco")

private fun versionOf(context: Context) =
    context.packageManager.getPackageInfo(context.packageName, 0).versionName.orEmpty()

/** Notifications need a permission only from Android 13; before that they can still be switched off. */
@Composable
fun rememberNotificationAccess(): Permission {
    val context = LocalContext.current
    if (Build.VERSION.SDK_INT >= 33) return rememberPermission(Manifest.permission.POST_NOTIFICATIONS)
    fun check() = NotificationManagerCompat.from(context).areNotificationsEnabled()
    var isOn by remember { mutableStateOf(check()) }
    LifecycleResumeEffect(Unit) {
        isOn = check()
        onPauseOrDispose {}
    }
    return Permission(isOn, isBlocked = !isOn) { openAppInfo(context) }
}

/** Checked again on return, as the phone's screen lock may have been set up meanwhile. */
@Composable
fun rememberCanLock(): Boolean {
    val context = LocalContext.current
    var can by remember { mutableStateOf(canLock(context)) }
    LifecycleResumeEffect(Unit) {
        can = canLock(context)
        onPauseOrDispose {}
    }
    return can
}

@Composable
private fun PermissionRow(icon: Int, title: String, permission: String, use: String) {
    val context = LocalContext.current
    val state = rememberPermission(permission)
    SettingRow(icon, title, if (state.isGranted) "Allowed, to $use" else "Not allowed. Needed to $use.") {
        if (state.isGranted) openAppInfo(context) else state.ask()
    }
}

@Composable
private fun SwitchRow(
    icon: Int, title: String, detail: String, isOn: Boolean, enabled: Boolean = true, onChange: (Boolean) -> Unit,
) {
    RowContent(
        icon, title, detail, enabled,
        Modifier.toggleable(isOn, enabled = enabled, role = Role.Switch, onValueChange = onChange),
    ) { Switch(checked = isOn, onCheckedChange = null, enabled = enabled) }
}

@Composable
private fun SettingRow(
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
