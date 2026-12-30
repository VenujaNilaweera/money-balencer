package com.moneybalancer.app.ui.entry

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.error
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import com.moneybalancer.app.R
import com.moneybalancer.app.logic.Receipt
import com.moneybalancer.app.logic.centsToInput
import com.moneybalancer.app.logic.isTitle
import com.moneybalancer.app.logic.named
import com.moneybalancer.app.logic.parseCents
import com.moneybalancer.app.logic.parseQuickEntry
import com.moneybalancer.app.model.Category
import com.moneybalancer.app.model.Draft
import com.moneybalancer.app.model.Txn
import com.moneybalancer.app.model.TxnType
import com.moneybalancer.app.model.date
import com.moneybalancer.app.model.minuteOfDay
import com.moneybalancer.app.model.timeAt
import com.moneybalancer.app.sorter.Suggestion
import com.moneybalancer.app.ui.components.Choices
import com.moneybalancer.app.ui.components.MainButton
import com.moneybalancer.app.ui.components.dayLabel
import com.moneybalancer.app.ui.components.timeLabel
import com.moneybalancer.app.ui.feel.LocalFeel
import com.moneybalancer.app.ui.feel.Touch
import com.moneybalancer.app.ui.feel.feelsTaps
import com.moneybalancer.app.ui.motion.PullToClose
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.YearMonth

/** Stands for "no time" where a saved number is needed. */
internal const val NO_TIME = -1

/**
 * One screen for three jobs. For a new entry, tapping a category saves at once; when editing
 * [existing] or checking a [receipt], everything can be looked over first and Save finishes.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EntryScreen(
    existing: Txn?,
    receipt: Receipt?,
    /** An entry that looks like the same payment as [receipt], such as from its card slip. */
    twin: Txn?,
    /** Text to start a new entry with, such as what was said. */
    startText: String,
    /** The category of a new entry that began from a quick button. */
    startCategory: Category?,
    /** What the form is filled in with: a payment from the bank, a usual expense, or what was typed last time. */
    start: Draft?,
    /** The month on show. A new entry in a past month starts on its last day. */
    month: YearMonth,
    suggest: suspend (String, TxnType?, Receipt?) -> Suggestion,
    /** What a bus trip at this time is called. */
    tripName: (LocalDateTime) -> String,
    onScan: () -> Unit,
    onSpeak: () -> Unit,
    /** The app was left with something typed here that isn't saved. */
    onLeave: (Draft) -> Unit,
    /** Whether closing it now would lose something. */
    onTyping: (Boolean) -> Unit,
    onSave: (Txn) -> Unit,
    onDelete: (Txn) -> Unit,
    onClose: () -> Unit,
) {
    val isNew = existing == null && receipt == null
    val firstDate = existing?.date ?: receipt?.date ?: start?.date
        ?: LocalDate.now().let { if (month < YearMonth.from(it)) month.atEndOfMonth() else it }
    val firstNote = existing?.note ?: receipt?.title ?: start?.text.orEmpty()

    var amount by rememberSaveable {
        mutableStateOf((existing?.amountCents ?: receipt?.cents)?.let(::centsToInput) ?: start?.amount.orEmpty())
    }
    // Once the amount is typed in its own field, numbers in the note are just part of the note.
    var amountTyped by rememberSaveable { mutableStateOf(!isNew || !start?.amount.isNullOrEmpty()) }
    var text by rememberSaveable { mutableStateOf(firstNote) }
    var epochDay by rememberSaveable { mutableStateOf(firstDate.toEpochDay()) }
    var minutes by rememberSaveable {
        val time = when {
            existing != null -> existing.time
            receipt != null -> receipt.time
            start != null -> start.minutes?.let(::timeAt)
            else -> LocalTime.now().takeIf { firstDate == LocalDate.now() }
        }
        mutableStateOf(time?.minuteOfDay ?: NO_TIME)
    }
    var dateChosen by rememberSaveable { mutableStateOf(start != null) }
    var timeChosen by rememberSaveable { mutableStateOf(!isNew || start != null) }
    var showErrors by rememberSaveable { mutableStateOf(false) }
    var dialog by rememberSaveable { mutableStateOf<EntryDialog?>(null) }

    val line = parseQuickEntry(text, LocalDate.now())
    val note = if (isNew && !amountTyped) line.note else text.trim()

    // What the user picked themselves; null leaves the decision to the suggestion.
    var chosenType by rememberSaveable { mutableStateOf((existing?.category ?: start?.category ?: startCategory)?.type ?: start?.type) }
    var chosenCategory by rememberSaveable { mutableStateOf(existing?.category ?: start?.category ?: startCategory) }
    // Null until the first answer, which takes a moment while the model loads.
    val suggestion by produceState<Suggestion?>(null, note, chosenType) {
        value = suggest(note, chosenType, receipt)
    }
    val category = chosenCategory ?: suggestion?.category
    val type = chosenType ?: category?.type ?: TxnType.EXPENSE

    fun onText(typed: String) {
        text = typed.take(200)
        if (!isNew) return
        val read = parseQuickEntry(text, LocalDate.now())
        if (!amountTyped) amount = read.cents?.let(::centsToInput) ?: ""
        if (!dateChosen) {
            val date = read.date ?: firstDate
            if (!timeChosen && date.toEpochDay() != epochDay) {
                minutes = if (date == LocalDate.now()) LocalTime.now().minuteOfDay else NO_TIME
            }
            epochDay = date.toEpochDay()
        }
    }
    LaunchedEffect(startText) { if (startText.isNotEmpty()) onText(startText) }

    val focus = LocalFocusManager.current
    val feel = LocalFeel.current
    fun draft() = Draft(
        amount, text, chosenType, chosenCategory, epochDay, minutes.takeIf { it != NO_TIME }, start?.origin.orEmpty(), start?.place.orEmpty(), isTyped = true,
    )
    val hasChanges = when {
        isNew && start != null -> start.isTyped || draft() != start.copy(isTyped = true)
        isNew -> amount.isNotEmpty() || text.isNotBlank()
        receipt != null -> true // the photo is gone, so closing would mean scanning again
        else -> amount != centsToInput(existing!!.amountCents) || note != existing.note ||
            category != existing.category || epochDay != existing.date.toEpochDay() ||
            minutes != (existing.time?.minuteOfDay ?: NO_TIME)
    }
    LaunchedEffect(hasChanges) { onTyping(hasChanges) }
    LifecycleEventEffect(Lifecycle.Event.ON_STOP) { if (existing == null && hasChanges) onLeave(draft()) }
    fun close() {
        if (hasChanges) dialog = EntryDialog.DISCARD else onClose()
    }

    fun save(category: Category?) {
        val cents = parseCents(amount)
        if (cents == null || category == null) {
            showErrors = true
            feel(Touch.ERROR)
            if (cents != null) focus.clearFocus() // puts the keyboard away, so the categories can be seen
            return
        }
        val date = LocalDate.ofEpochDay(epochDay)
        val time = minutes.takeIf { it != NO_TIME }?.let(::timeAt)
        // An amount and a tap on Transport is enough: the time says which trip it was.
        val name = if (isNew && note.isBlank() && category == Category.TRANSPORT && time != null) tripName(date.atTime(time)) else note
        onSave(
            Txn(
                id = existing?.id ?: 0,
                amountCents = cents,
                category = category,
                note = name,
                date = date,
                time = time,
                origin = existing?.origin ?: start?.origin.orEmpty(),
            ),
        )
    }

    // On its side, a phone has no room for both the keyboard and a bar at the bottom.
    val isShort = LocalConfiguration.current.screenHeightDp < 480
    val saveLabel = if (isNew && category != null) "Save in ${category.label}" else "Save"
    PullToClose(asksFirst = hasChanges, onClose = { close() }) {
        Scaffold(
            topBar = {
                TopAppBar(
                    title = {
                        Text(
                            when {
                                existing != null -> "Edit entry"
                                receipt != null -> "Check the bill"
                                else -> "Add entry"
                            },
                        )
                    },
                    navigationIcon = {
                        IconButton(onClick = { close() }) { Icon(painterResource(R.drawable.ic_close), "Close") }
                    },
                    actions = {
                        if (isNew) {
                            IconButton(onClick = onSpeak) { Icon(painterResource(R.drawable.ic_mic), "Say it") }
                            IconButton(onClick = onScan) { Icon(painterResource(R.drawable.ic_photo_camera), "Scan a bill") }
                        }
                        if (isShort) TextButton(onClick = { save(category) }) { Text("Save") }
                        if (existing != null) {
                            IconButton(onClick = { dialog = EntryDialog.DELETE }) {
                                Icon(painterResource(R.drawable.ic_delete), "Delete entry")
                            }
                        }
                    },
                    colors = TopAppBarDefaults.topAppBarColors(
                        scrolledContainerColor = MaterialTheme.colorScheme.background,
                    ),
                )
            },
            bottomBar = {
                // A new entry is saved by tapping its category; the button is for a category already filled in.
                if (!isShort && (!isNew || category != null)) {
                    MainButton(
                        saveLabel,
                        Modifier.fillMaxWidth().navigationBarsPadding().imePadding().padding(horizontal = 16.dp, vertical = 10.dp),
                    ) { save(category) }
                } else {
                    Spacer(Modifier.navigationBarsPadding().imePadding())
                }
            },
        ) { padding ->
            Column(
                Modifier
                    .padding(padding)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp)
                    .padding(bottom = 16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                BigAmountField(
                    text = amount,
                    onChange = { amount = it; amountTyped = it.isNotEmpty() },
                    error = if (showErrors && parseCents(amount) == null) "Enter an amount above zero" else null,
                    startsFocused = isNew && start == null && (startText.isEmpty() || startCategory != null),
                    onNext = { focus.moveFocus(FocusDirection.Down) },
                )
                if (receipt != null) ReceiptNotes(receipt, twin)
                if (start?.messageKey != null) BankNote(start.place)
                OutlinedTextField(
                    value = text,
                    onValueChange = { onText(it) },
                    label = { Text(if (isNew && start == null) "What for? You can type “bus 50” here" else "What was it for?") },
                    singleLine = true,
                    shape = MaterialTheme.shapes.medium,
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedContainerColor = MaterialTheme.colorScheme.surfaceContainerLowest,
                        unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainerLowest,
                    ),
                    keyboardOptions = KeyboardOptions(
                        capitalization = KeyboardCapitalization.Sentences,
                        imeAction = ImeAction.Done,
                    ),
                    keyboardActions = KeyboardActions { if (isNew) save(category) else focus.clearFocus() },
                    modifier = Modifier.fillMaxWidth(),
                )
                Choices(listOf("Money out", "Money in"), type.ordinal, Modifier.fillMaxWidth()) {
                    chosenType = TxnType.entries[it]
                    if (chosenCategory?.type != chosenType) chosenCategory = null
                }
                CategoryPicker(
                    ranked = suggestion?.ranked.orEmpty(),
                    type = type,
                    selected = category,
                    title = when {
                        category != null && !isNew -> category.label
                        category != null -> "Looks like ${category.label}"
                        isNew -> "Tap a category to save"
                        else -> "Which category?"
                    },
                    detail = when {
                        chosenCategory != null && chosenCategory == start?.category && start?.isTyped == false -> null // the app's guess
                        chosenCategory != null ->
                            "Your choice. It will be remembered for this note.".takeIf { existing == null && note.isNotEmpty() }
                        category != null -> suggestion?.why
                        showErrors -> "Choose a category to save this entry"
                        note.isNotEmpty() && suggestion != null -> "Not sure about this one. The likeliest come first."
                        else -> null
                    },
                    isError = showErrors && category == null,
                    onPick = {
                        chosenCategory = it
                        chosenType = it.type
                        if (isNew) save(it) else feel(Touch.PICK)
                    },
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    PickerButton(R.drawable.ic_calendar_today, dayLabel(LocalDate.ofEpochDay(epochDay)), "Change the date") {
                        dialog = EntryDialog.DATE
                    }
                    PickerButton(
                        R.drawable.ic_schedule,
                        if (minutes == NO_TIME) "No time" else timeLabel(timeAt(minutes)),
                        "Change the time",
                    ) { dialog = EntryDialog.TIME }
                }
            }
        }
    }

    when (dialog) {
        EntryDialog.DATE -> PickDate(
            epochDay = epochDay,
            onPick = {
                // The current time only makes sense for something entered as it happens.
                if (!timeChosen && it != epochDay) minutes = NO_TIME
                epochDay = it
                dateChosen = true
                dialog = null
            },
            onDismiss = { dialog = null },
        )
        EntryDialog.TIME -> PickTime(
            minutes = minutes,
            onPick = {
                minutes = it
                timeChosen = true
                dialog = null
                // Breakfast becomes lunch, unless the name was changed by hand.
                if (receipt != null && receipt.isTitle(text)) text = receipt.copy(time = timeAt(it)).named(receipt.category).title
            },
            onDismiss = { dialog = null },
        )
        EntryDialog.DELETE -> AlertDialog(
            modifier = Modifier.feelsTaps(),
            onDismissRequest = { dialog = null },
            title = { Text("Delete this entry?") },
            text = { Text("It will no longer count toward your balance. This can't be undone.") },
            confirmButton = {
                TextButton(onClick = { existing?.let(onDelete) }) {
                    Text("Delete", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = { TextButton(onClick = { dialog = null }) { Text("Keep") } },
        )
        EntryDialog.DISCARD -> AlertDialog(
            modifier = Modifier.feelsTaps(),
            onDismissRequest = { dialog = null },
            title = { Text("Leave without saving?") },
            text = { Text("What you entered here will be lost.") },
            confirmButton = { TextButton(onClick = onClose) { Text("Leave") } },
            dismissButton = { TextButton(onClick = { dialog = null }) { Text("Keep editing") } },
        )
        null -> Unit
    }
}

/** Says which payment this is, since the bank's name for a shop can be cryptic. */
@Composable
private fun BankNote(place: String) = Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
    Icon(painterResource(R.drawable.ic_sms), null, Modifier.size(20.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
    Text(
        if (place.isBlank()) "From your bank's message" else "Your bank says: $place",
        style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}

private enum class EntryDialog { DATE, TIME, DELETE, DISCARD }
