package com.moneybalancer.app.ui.settings

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.LifecycleResumeEffect
import com.moneybalancer.app.MoneyActions
import com.moneybalancer.app.R
import com.moneybalancer.app.bank.Inbox
import com.moneybalancer.app.bank.MESSAGE_PERMISSIONS
import com.moneybalancer.app.settings.AppSettings
import com.moneybalancer.app.ui.components.Panel
import com.moneybalancer.app.ui.components.openAppInfo

/** Reading HNB's payment messages, off until the user turns it on. */
@Composable
internal fun BankPanel(settings: AppSettings, actions: MoneyActions) {
    val context = LocalContext.current
    var isAllowed by remember { mutableStateOf(Inbox(context).isAllowed) }
    var wasRefused by remember { mutableStateOf(false) }
    LifecycleResumeEffect(Unit) {
        isAllowed = Inbox(context).isAllowed
        onPauseOrDispose {}
    }
    val question = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { answers ->
        isAllowed = answers.values.all { it }
        wasRefused = !isAllowed
        if (isAllowed) actions.turnMessages(true)
    }
    val isOn = settings.messagesOn && isAllowed
    Panel {
        SwitchRow(
            R.drawable.ic_sms, "Read HNB messages",
            if (isOn) "New payments show up on Home. Only messages from HNB are read, and they stay on this phone."
            else "Adds card payments and money in from HNB's text messages",
            isOn = isOn,
        ) { on -> if (!on || isAllowed) actions.turnMessages(on) else question.launch(MESSAGE_PERMISSIONS) }
        if (wasRefused && !isAllowed) {
            SettingRow(
                R.drawable.ic_info, "Android didn't allow it",
                "Open the app's page, tap the three dots, choose “Allow restricted settings”, then allow SMS under Permissions.",
            ) { openAppInfo(context) }
        }
        SwitchRow(
            R.drawable.ic_check, "Add without asking",
            "You get a notice with Undo each time.", isOn = isOn && settings.messagesAddThemselves, enabled = isOn,
            onChange = settings::addMessagesThemselves,
        )
    }
}
