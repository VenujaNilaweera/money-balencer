package com.moneybalancer.app.ui.home

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.moneybalancer.app.UiState
import com.moneybalancer.app.bank.needsAutostart
import com.moneybalancer.app.bank.openAutostart
import com.moneybalancer.app.logic.formatRupees
import com.moneybalancer.app.logic.likelyRoutine
import com.moneybalancer.app.model.BankMessage
import com.moneybalancer.app.model.Category
import com.moneybalancer.app.model.Draft
import com.moneybalancer.app.model.Guess
import com.moneybalancer.app.model.Routine
import com.moneybalancer.app.model.Txn
import com.moneybalancer.app.model.Warning
import com.moneybalancer.app.model.concern
import com.moneybalancer.app.model.title
import com.moneybalancer.app.settings.AppSettings
import com.moneybalancer.app.ui.components.EntryBadge
import com.moneybalancer.app.ui.components.NameBadge
import com.moneybalancer.app.ui.components.Panel
import com.moneybalancer.app.ui.components.dayLabel
import com.moneybalancer.app.ui.components.shortDate

private const val SHOWN_AT_ONCE = 3

/** What the app noticed by itself. Nothing here is added without a tap. */
@Composable
fun Suggestions(
    state: UiState,
    settings: AppSettings,
    usual: List<Txn>,
    payments: List<Pair<BankMessage, Guess>>,
    /** Opens the form for something that isn't known well enough, or that should be changed. */
    onFill: (Draft) -> Unit,
    onAddMessage: (BankMessage) -> Unit,
    onIgnoreMessage: (BankMessage) -> Unit,
    onNotMine: (BankMessage) -> Unit,
    onAddUsual: (List<Txn>) -> Unit,
    onChooseUsual: () -> Unit,
    onNotToday: (List<Txn>) -> Unit,
    onRoutine: (Routine) -> Unit,
    onNotARoutine: (Routine) -> Unit,
) {
    Column {
        payments.take(SHOWN_AT_ONCE).forEach { (message, guess) ->
            val (entry, isSure) = guess
            message.concern?.let { concern ->
                NoticeCard(
                    badge = { NameBadge(message.place.ifBlank { "?" }, entry.category) }, title = message.title, text = concern,
                    yes = "It's mine", onYes = {
                        when {
                            message.warning == Warning.REFUSED -> onIgnoreMessage(message)
                            isSure -> onAddMessage(message)
                            else -> onFill(guess.toDraft())
                        }
                    },
                    no = "Not mine", onNo = { onNotMine(message) },
                )
                return@forEach
            }
            NoticeCard(
                badge = { EntryBadge(message.place, entry.category) },
                title = message.title,
                text = listOfNotNull(
                    entry.note.ifBlank { message.place }.ifBlank { null },
                    // "Groceries from Keells" already says it.
                    entry.category.label.takeIf { isSure && !entry.note.startsWith(it) }, dayLabel(message.date),
                ).joinToString(", "),
                yes = if (isSure) "Add" else "Say what for",
                onYes = { if (isSure) onAddMessage(message) else onFill(guess.toDraft()) }, no = "Leave it out", onNo = { onIgnoreMessage(message) },
            )
        }
        val more = payments.size - SHOWN_AT_ONCE
        if (more > 0) {
            Text(
                "$more more from your bank after these", Modifier.padding(start = 16.dp, top = 8.dp),
                style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }

        if (usual.isNotEmpty()) {
            NoticeCard(
                badge = { EntryBadge(usual[0].note, usual[0].category) },
                title = "Same as usual today?",
                text = "${usual.joinToString(", ") { it.note.ifBlank { it.category.label } }}. ${formatRupees(usual.sumOf { it.amountCents })}" +
                    if (usual.size > 1) " together." else ".",
                yes = if (usual.size == 1) "Add it" else "Add all", onYes = { onAddUsual(usual) },
                no = "Not today", onNo = { onNotToday(usual) }, other = "Change", onOther = onChooseUsual,
            )
        }

        val repeat = remember(state.txns, state.routines, settings.notRoutines, state.today) {
            likelyRoutine(state.txns, state.routines, settings.notRoutines, state.today)
        }
        if (needsAutostart && settings.messagesOn && !settings.autostartDone) {
            val context = LocalContext.current
            NoticeCard(
                badge = { NameBadge("HNB", Category.BILLS) },
                title = "Notice payments while closed",
                text = "Turn on Autostart for Money Balancer. Your phone then wakes the app when HNB texts you.",
                yes = "Open", onYes = { settings.finishAutostart(); openAutostart(context) }, no = "No", onNo = settings::finishAutostart,
            )
        }
        if (repeat != null) {
            NoticeCard(
                badge = { NameBadge(repeat.name, repeat.category) },
                title = "${repeat.name} comes back every month",
                text = "Make it a routine, and it adds itself on ${shortDate(repeat.nextDate)}.",
                yes = "Make it a routine", onYes = { onRoutine(repeat) }, no = "No", onNo = { onNotARoutine(repeat) },
            )
        }
    }
}

@Composable
private fun NoticeCard(
    badge: @Composable () -> Unit, title: String, text: String,
    yes: String, onYes: () -> Unit, no: String, onNo: () -> Unit, other: String? = null, onOther: () -> Unit = {},
    // Each card brings its own space above, so that nothing is left when there is no card.
) = Panel(Modifier.padding(top = 12.dp)) {
    Column(Modifier.padding(start = 16.dp, end = 12.dp, top = 14.dp, bottom = 8.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            badge()
            Column(Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.titleSmall)
                Text(text, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        FlowRow(Modifier.fillMaxWidth().padding(top = 4.dp), horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End)) {
            if (other != null) TextButton(onClick = onOther) { Text(other) }
            TextButton(onClick = onNo) { Text(no) }
            Button(onClick = onYes) { Text(yes) }
        }
    }
}
