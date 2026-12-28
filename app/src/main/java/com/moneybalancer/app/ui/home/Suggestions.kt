package com.moneybalancer.app.ui.home

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.moneybalancer.app.UiState
import com.moneybalancer.app.logic.formatRupees
import com.moneybalancer.app.logic.likelyRoutine
import com.moneybalancer.app.logic.missingTrips
import com.moneybalancer.app.model.BankMessage
import com.moneybalancer.app.model.Category
import com.moneybalancer.app.model.Routine
import com.moneybalancer.app.model.Txn
import com.moneybalancer.app.ui.components.EntryBadge
import com.moneybalancer.app.ui.components.NameBadge
import com.moneybalancer.app.ui.components.Panel
import com.moneybalancer.app.ui.components.dayLabel
import com.moneybalancer.app.ui.components.shortDate
import java.time.LocalDateTime

private const val SHOWN_AT_ONCE = 3

/** What the app noticed by itself. Nothing here is added without a tap. */
@Composable
fun Suggestions(
    state: UiState,
    notRoutines: Set<String>,
    entryOf: suspend (BankMessage) -> Txn,
    onAddMessage: (BankMessage) -> Unit,
    onIgnoreMessage: (BankMessage) -> Unit,
    onAddTrips: (List<Txn>) -> Unit,
    onRoutine: (Routine) -> Unit,
    onNotARoutine: (Routine) -> Unit,
) {
    Column {
        state.inbox.take(SHOWN_AT_ONCE).forEach { message ->
            val entry by produceState<Txn?>(null, message, state.txns) { value = entryOf(message) }
            val amount = formatRupees(message.amountCents)
            NoticeCard(
                badge = { EntryBadge(message.place, entry?.category ?: Category.OTHER_EXPENSE) },
                title = if (message.isMoneyIn) "$amount came in" else "You paid $amount",
                text = listOfNotNull(
                    entry?.note?.ifBlank { null },
                    // "Groceries from Keells" already says it.
                    entry?.category?.label?.takeIf { entry?.note?.startsWith(it) == false }, dayLabel(message.date),
                ).joinToString(", "),
                yes = "Add", onYes = { onAddMessage(message) }, no = "Ignore", onNo = { onIgnoreMessage(message) },
            )
        }
        val more = state.inbox.size - SHOWN_AT_ONCE
        if (more > 0) {
            Text(
                "$more more from your bank after these", Modifier.padding(start = 16.dp, top = 8.dp),
                style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }

        var tripsRefused by rememberSaveable { mutableStateOf("") }
        val trips = remember(state.txns, state.today) { missingTrips(LocalDateTime.now(), state.txns) }
        if (trips.isNotEmpty() && tripsRefused != state.today.toString()) {
            val total = formatRupees(trips.sumOf { it.amountCents })
            NoticeCard(
                badge = { EntryBadge("bus", Category.TRANSPORT) },
                title = if (trips.size == 2) "No bus noted today" else "No “${trips[0].note}” today",
                text = if (trips.size == 2) "Both trips are $total together." else "It is usually $total.",
                yes = if (trips.size == 2) "Add both trips" else "Add it", onYes = { onAddTrips(trips) },
                no = "Not today", onNo = { tripsRefused = state.today.toString() },
            )
        }

        val repeat = remember(state.txns, state.routines, notRoutines, state.today) {
            likelyRoutine(state.txns, state.routines, notRoutines, state.today)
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
    yes: String, onYes: () -> Unit, no: String, onNo: () -> Unit,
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
        Row(Modifier.fillMaxWidth().padding(top = 4.dp), horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End)) {
            TextButton(onClick = onNo) { Text(no) }
            Button(onClick = onYes) { Text(yes) }
        }
    }
}
