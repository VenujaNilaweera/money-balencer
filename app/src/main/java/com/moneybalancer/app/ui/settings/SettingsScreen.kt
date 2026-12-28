package com.moneybalancer.app.ui.settings

import android.Manifest
import android.os.Build
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import androidx.core.app.NotificationManagerCompat
import androidx.lifecycle.compose.LifecycleResumeEffect
import com.moneybalancer.app.MoneyActions
import com.moneybalancer.app.MoneyApp
import com.moneybalancer.app.R
import com.moneybalancer.app.lock.*
import com.moneybalancer.app.lock.canLock
import com.moneybalancer.app.lock.rememberIdentityCheck
import com.moneybalancer.app.model.timeAt
import com.moneybalancer.app.reminder.scheduleReminder
import com.moneybalancer.app.settings.*
import com.moneybalancer.app.settings.AppSettings
import com.moneybalancer.app.settings.FeelChoice
import com.moneybalancer.app.settings.ThemeChoice
import com.moneybalancer.app.ui.components.*
import com.moneybalancer.app.ui.components.Panel
import com.moneybalancer.app.ui.components.Permission
import com.moneybalancer.app.ui.components.SectionTitle
import com.moneybalancer.app.ui.components.openAppInfo
import com.moneybalancer.app.ui.components.rememberPermission
import com.moneybalancer.app.ui.components.timeLabel
import com.moneybalancer.app.ui.entry.PickTime
import com.moneybalancer.app.ui.feel.LocalFeel
import com.moneybalancer.app.ui.feel.Touch
import com.moneybalancer.app.ui.feel.whyStill
import com.moneybalancer.app.ui.motion.PullToClose

private enum class SettingsDialog { TIME, THEME, FEEL }

/** Laid out like the phone's own settings: groups of rows, each with its current value underneath. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(settings: AppSettings, actions: MoneyActions, onClose: () -> Unit) {
    val feel = LocalFeel.current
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
                SectionTitle("App update")
                UpdatePanel(actions)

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

                SectionTitle("Bank messages")
                BankPanel(settings, actions)

                SectionTitle("Backup")
                BackupPanel(settings, actions)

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

                SectionTitle("Look and feel")
                Panel {
                    SettingRow(R.drawable.ic_contrast, "Theme", settings.theme.label) { dialog = SettingsDialog.THEME }
                    val still = if (settings.feel == FeelChoice.OFF) null else whyStill(context)
                    SettingRow(
                        R.drawable.ic_widgets, "Home screen widget",
                        "This month's spending and your quick buttons. Tap to add it, or hold an empty spot on the home screen and pick Widgets.",
                    ) { (context.applicationContext as MoneyApp).widgets.run { if (canAdd) offer() } }
                    SettingRow(R.drawable.ic_mobile_vibrate, "Vibration", still ?: settings.feel.label) { dialog = SettingsDialog.FEEL }
                }

                SectionTitle("About")
                Panel {
                    SettingRow(
                        R.drawable.ic_lock, "Your data",
                        "Entries are kept only on this phone. The app goes online only when you press Check for updates, " +
                            "and sends nothing about you then. Deleting the app deletes the entries, so keep a backup.",
                    )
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
        SettingsDialog.THEME -> ChoiceDialog(
            "Theme", ThemeChoice.entries, { it.label }, settings.theme, { settings.chooseTheme(it); dialog = null }, { dialog = null },
        )
        SettingsDialog.FEEL -> ChoiceDialog(
            "Vibration", FeelChoice.entries, { it.label }, settings.feel,
            { settings.chooseFeel(it); feel(Touch.SAVED); dialog = null }, { dialog = null },
        )
        null -> Unit
    }
}

private val isXiaomi = Build.MANUFACTURER.lowercase() in setOf("xiaomi", "redmi", "poco")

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
