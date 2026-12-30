package com.moneybalancer.app.ui.home

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.moneybalancer.app.R
import com.moneybalancer.app.logic.formatRupees
import com.moneybalancer.app.logic.parseCents
import com.moneybalancer.app.logic.usualKey
import com.moneybalancer.app.model.BankMessage
import com.moneybalancer.app.model.Category
import com.moneybalancer.app.model.Draft
import com.moneybalancer.app.model.Guess
import com.moneybalancer.app.model.Txn
import com.moneybalancer.app.model.date
import com.moneybalancer.app.model.title
import com.moneybalancer.app.model.toDraft
import com.moneybalancer.app.ui.components.EntryBadge
import com.moneybalancer.app.ui.components.MainButton
import com.moneybalancer.app.ui.components.dayLabel
import com.moneybalancer.app.ui.components.timeLabel
import com.moneybalancer.app.ui.feel.LocalFeel
import com.moneybalancer.app.ui.feel.Touch
import com.moneybalancer.app.ui.feel.feelsTaps

/** Something that waits for a yes or no when the app is opened. */
sealed interface Waiting {
    /** Tells it from the others, so one that was put away stays away until the app is opened again. */
    val key: String

    data class Unfinished(val draft: Draft) : Waiting { override val key get() = "draft" }
    data class Payment(val message: BankMessage, val guess: Guess) : Waiting { override val key get() = message.key }
    data class Usual(val entries: List<Txn>) : Waiting { override val key get() = "usual" }
}

class WaitingAnswers(
    /** Opens the form with this filled in. */
    val fill: (Draft) -> Unit,
    val dropDraft: () -> Unit,
    val addPayment: (BankMessage) -> Unit,
    val leavePayment: (BankMessage) -> Unit,
    /** Adds the ticked ones; the others were not bought today. */
    val addUsual: (ticked: List<Txn>, others: List<Txn>) -> Unit,
)

/** Asks about one thing at a time. Pulled down, it is asked again the next time the app is opened. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WaitingSheet(first: Waiting, more: Int, answers: WaitingAnswers, onPutAway: () -> Unit) {
    ModalBottomSheet(onDismissRequest = onPutAway, modifier = Modifier.feelsTaps(), sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Column(
            Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp).padding(bottom = 16.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            key(first.key) {
                when (first) {
                    is Waiting.Unfinished -> UnfinishedQuestion(first.draft, answers)
                    is Waiting.Payment -> PaymentQuestion(first.message, first.guess, answers)
                    is Waiting.Usual -> UsualQuestion(first.entries, answers)
                }
            }
            if (more > 0) {
                Text(
                    "$more more after this", Modifier.align(Alignment.CenterHorizontally),
                    style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
private fun PaymentQuestion(message: BankMessage, guess: Guess, answers: WaitingAnswers) {
    val moment = listOfNotNull(dayLabel(message.date), message.time?.let(::timeLabel)).joinToString(", ")
    val name = guess.entry.note.ifBlank { message.place }
    Question(message.title, listOf(name, moment).filter { it.isNotBlank() }.joinToString("\n"), message.place, guess.entry.category)
    if (guess.isSure) MainButton("Add to ${guess.entry.category.label}", Modifier.fillMaxWidth()) { answers.addPayment(message) }
    else MainButton("Say what it was for", Modifier.fillMaxWidth()) { answers.fill(guess.toDraft()) }
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center) {
        if (guess.isSure) TextButton(onClick = { answers.fill(guess.toDraft()) }) { Text("Change") }
        TextButton(onClick = { answers.leavePayment(message) }) { Text("Leave it out") }
    }
}

@Composable
private fun UnfinishedQuestion(draft: Draft, answers: WaitingAnswers) {
    val amount = parseCents(draft.amount)?.let(::formatRupees)
    Question(
        "Finish this entry?",
        listOfNotNull(listOfNotNull(amount, draft.text.ifBlank { draft.place }.ifBlank { null }).joinToString(", "), dayLabel(draft.date)).joinToString("\n"),
        draft.text, draft.category,
    )
    MainButton("Go on", Modifier.fillMaxWidth()) { answers.fill(draft) }
    TextButton(onClick = answers.dropDraft, Modifier.fillMaxWidth()) { Text("Leave it out") }
}

@Composable
private fun UsualQuestion(entries: List<Txn>, answers: WaitingAnswers) {
    var unticked by remember { mutableStateOf(emptySet<String>()) }
    val (ticked, others) = entries.partition { it.usualKey !in unticked }
    val feel = LocalFeel.current
    Title("Same as usual today?")
    entries.forEach { entry ->
        val isTicked = entry.usualKey !in unticked
        Row(verticalAlignment = Alignment.CenterVertically) {
            Row(
                Modifier.weight(1f).heightIn(min = 60.dp).toggleable(isTicked, role = Role.Checkbox) {
                    feel(if (it) Touch.PICK else Touch.UNPICK)
                    unticked = if (it) unticked - entry.usualKey else unticked + entry.usualKey
                },
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Checkbox(isTicked, onCheckedChange = null)
                EntryBadge(entry.note, entry.category, 40.dp)
                Column(Modifier.weight(1f)) {
                    Text(entry.note.ifBlank { entry.category.label }, style = MaterialTheme.typography.bodyLarge)
                    Text(
                        listOfNotNull(formatRupees(entry.amountCents), entry.time?.let(::timeLabel)).joinToString(", "),
                        style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            IconButton(onClick = { answers.fill(entry.toDraft()) }) {
                Icon(painterResource(R.drawable.ic_edit), "Change ${entry.note.ifBlank { entry.category.label }}", Modifier.size(20.dp))
            }
        }
    }
    if (ticked.isNotEmpty()) {
        MainButton("Add ${formatRupees(ticked.sumOf { it.amountCents })}", Modifier.fillMaxWidth().padding(top = 8.dp)) { answers.addUsual(ticked, others) }
    }
    TextButton(onClick = { answers.addUsual(emptyList(), entries) }, Modifier.fillMaxWidth()) { Text("Not today") }
}

@Composable
private fun Question(title: String, detail: String, name: String, category: Category?) = Row(
    Modifier.fillMaxWidth().padding(bottom = 16.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp),
) {
    EntryBadge(name, category ?: Category.OTHER_EXPENSE, 52.dp)
    Column(Modifier.weight(1f)) {
        Title(title)
        Text(detail, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun Title(text: String) = Text(text, Modifier.semantics { heading() }, style = MaterialTheme.typography.headlineSmall)
