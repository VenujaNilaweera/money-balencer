package com.moneybalancer.app.ui.routines

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.platform.LocalFocusManager
import com.moneybalancer.app.R
import com.moneybalancer.app.logic.Receipt
import com.moneybalancer.app.logic.centsToInput
import com.moneybalancer.app.logic.parseCents
import com.moneybalancer.app.model.Category
import com.moneybalancer.app.model.Routine
import com.moneybalancer.app.model.TxnType
import com.moneybalancer.app.sorter.Suggestion
import com.moneybalancer.app.ui.components.Choices
import com.moneybalancer.app.ui.components.EditPage
import com.moneybalancer.app.ui.components.NameField
import com.moneybalancer.app.ui.components.dayLabel
import com.moneybalancer.app.ui.entry.BigAmountField
import com.moneybalancer.app.ui.entry.CategoryPicker
import com.moneybalancer.app.ui.entry.PickDate
import com.moneybalancer.app.ui.entry.PickerButton
import com.moneybalancer.app.ui.feel.LocalFeel
import com.moneybalancer.app.ui.feel.Touch
import java.time.LocalDate

private val CYCLES = listOf(1 to "Month", 3 to "3 months", 12 to "Year")

@Composable
fun RoutinePage(
    /** With id 0, a new one that is partly filled in. An amount of 0 means it isn't known yet. */
    routine: Routine,
    suggest: suspend (String, TxnType?, Receipt?) -> Suggestion,
    onSave: (Routine) -> Unit,
    onDelete: (Routine) -> Unit,
    onClose: () -> Unit,
    startCategory: Category?,
) {
    val isNew = routine.id == 0L
    val firstAmount = if (routine.amountCents > 0) centsToInput(routine.amountCents) else ""
    var amount by rememberSaveable { mutableStateOf(firstAmount) }
    var name by rememberSaveable { mutableStateOf(routine.name) }
    var chosen by rememberSaveable { mutableStateOf(startCategory) }
    var day by rememberSaveable { mutableLongStateOf(routine.nextDate.toEpochDay()) }
    var months by rememberSaveable { mutableIntStateOf(routine.everyMonths) }
    var showErrors by rememberSaveable { mutableStateOf(false) }
    var isPicking by rememberSaveable { mutableStateOf(false) }
    val focus = LocalFocusManager.current
    val feel = LocalFeel.current
    val suggestion by produceState<Suggestion?>(null, name) { value = suggest(name, TxnType.EXPENSE, null) }
    val category = chosen ?: suggestion?.category
    val date = LocalDate.ofEpochDay(day)
    val cents = parseCents(amount)

    EditPage(
        title = if (isNew) "New routine" else "Change routine",
        hasChanges = amount != firstAmount || name != routine.name || day != routine.nextDate.toEpochDay() ||
            months != routine.everyMonths || chosen != startCategory,
        onClose = onClose,
        onSave = {
            if (cents == null || name.isBlank() || category == null) {
                showErrors = true
                feel(Touch.ERROR)
                focus.clearFocus()
            } else {
                feel(Touch.SAVED)
                onSave(
                    routine.copy(
                        name = name.trim(), amountCents = cents, category = category, nextDate = date, everyMonths = months,
                        // Only a new date changes the day; the 31st may be standing on the 30th for now.
                        dayOfMonth = if (date == routine.nextDate) routine.dayOfMonth else date.dayOfMonth,
                    ),
                )
            }
        },
        deleteQuestion = if (isNew) null else "It won't be added any more. Entries it already made stay.",
        onDelete = { onDelete(routine) },
    ) {
        BigAmountField(
            amount, { amount = it }, if (showErrors && cents == null) "Enter an amount above zero" else null,
            startsFocused = isNew && firstAmount.isEmpty(), onNext = { focus.moveFocus(FocusDirection.Down) },
        )
        NameField(name, { name = it }, "What is it? Such as Wi-Fi", if (showErrors && name.isBlank()) "Give it a name" else null)
        Text("How often", style = MaterialTheme.typography.titleMedium)
        Choices(CYCLES.map { it.second }, CYCLES.indexOfFirst { it.first == months }, Modifier.fillMaxWidth()) { months = CYCLES[it].first }
        Text("Next payment", style = MaterialTheme.typography.titleMedium)
        PickerButton(R.drawable.ic_calendar_today, dayLabel(date), "Change the date") { isPicking = true }
        Text(
            if (date <= LocalDate.now()) "This is added as soon as you save, and then again on every next date."
            else "On this day it is added to your entries by itself. You get a notice the day before.",
            style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        CategoryPicker(
            ranked = suggestion?.ranked.orEmpty(), type = TxnType.EXPENSE, selected = category,
            title = category?.label ?: "Which category?",
            detail = if (showErrors && category == null) "Choose a category" else null,
            isError = showErrors && category == null, onPick = { chosen = it },
        )
    }
    if (isPicking) PickDate(day, { day = it; isPicking = false }, { isPicking = false }, lastDay = LocalDate.now().plusYears(2).toEpochDay())
}
