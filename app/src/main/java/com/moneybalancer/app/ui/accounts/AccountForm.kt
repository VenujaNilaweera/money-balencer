package com.moneybalancer.app.ui.accounts

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectable
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.moneybalancer.app.logic.centsToInput
import com.moneybalancer.app.logic.parseCents
import com.moneybalancer.app.model.Account
import com.moneybalancer.app.model.AccountUse
import com.moneybalancer.app.ui.entry.BigAmountField
import com.moneybalancer.app.ui.components.EditPage
import com.moneybalancer.app.ui.components.NameField
import com.moneybalancer.app.ui.components.Panel
import com.moneybalancer.app.ui.feel.LocalFeel
import com.moneybalancer.app.ui.feel.Touch
import java.time.LocalDateTime
import java.time.temporal.ChronoUnit

/** Names an account and says what it is for. The balance comes from the bank, but can be put right here. */
@Composable
fun AccountForm(account: Account, onSave: (Account) -> Unit, onRemove: () -> Unit, onClose: () -> Unit) {
    val before = centsToInput(account.balanceCents)
    var name by rememberSaveable { mutableStateOf(account.name) }
    var use by rememberSaveable { mutableStateOf(account.use) }
    var balance by rememberSaveable { mutableStateOf(before) }
    val feel = LocalFeel.current
    val focus = LocalFocusManager.current
    EditPage(
        title = "Account ··${account.digits}",
        hasChanges = name != account.name || use != account.use || balance != before,
        onClose = onClose,
        onSave = {
            feel(Touch.SAVED)
            val named = account.copy(name = name.trim(), use = use)
            onSave(
                if (balance == before || balance.isBlank()) named
                else named.copy(balanceCents = parseCents(balance) ?: 0, balanceAt = LocalDateTime.now().truncatedTo(ChronoUnit.MINUTES)),
            )
        },
        deleteQuestion = "It comes back with HNB's next message about it. Your entries stay.",
        onDelete = onRemove,
    ) {
        BigAmountField(balance, { balance = it }, error = null, startsFocused = false, onNext = { focus.moveFocus(FocusDirection.Down) })
        Text(
            "In it now. HNB's next message brings it up to date by itself.",
            style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        NameField(name, { name = it.take(24) }, "Your name for it", null)
        Text("What is it for?", style = MaterialTheme.typography.titleMedium)
        Panel {
            AccountUse.entries.forEach { choice ->
                Row(
                    Modifier.fillMaxWidth().heightIn(min = 56.dp).selectable(use == choice, role = Role.RadioButton) { feel(Touch.PICK); use = choice }
                        .padding(horizontal = 16.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp),
                ) {
                    Icon(painterResource(choice.icon), contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text(choice.label, Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
                    RadioButton(use == choice, onClick = null)
                }
            }
        }
    }
}
