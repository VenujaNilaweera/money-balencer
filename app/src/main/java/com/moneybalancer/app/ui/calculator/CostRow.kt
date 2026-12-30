package com.moneybalancer.app.ui.calculator

import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.moneybalancer.app.R
import com.moneybalancer.app.logic.MOST_TIMES
import com.moneybalancer.app.logic.aMonth
import com.moneybalancer.app.logic.centsToInput
import com.moneybalancer.app.logic.cleanAmountInput
import com.moneybalancer.app.logic.formatRupees
import com.moneybalancer.app.logic.parseCents
import com.moneybalancer.app.model.Category
import com.moneybalancer.app.model.Cost
import com.moneybalancer.app.model.Every
import com.moneybalancer.app.model.Petrol
import com.moneybalancer.app.ui.components.Choices
import com.moneybalancer.app.ui.components.EntryBadge
import com.moneybalancer.app.ui.components.tabular
import com.moneybalancer.app.ui.feel.LocalFeel
import com.moneybalancer.app.ui.feel.Touch
import com.moneybalancer.app.ui.theme.isLargeText

/** One cost. Tapped, its fields open right under it, and the total follows every key. */
@Composable
fun CostRow(
    cost: Cost,
    days: Int,
    isOpen: Boolean,
    onOpen: () -> Unit,
    onChange: (Cost) -> Unit,
    onRemove: () -> Unit,
    /** Lets the closed row be dragged. */
    drag: Modifier,
) = Column(Modifier.fillMaxWidth().animateContentSize()) {
    Row(
        Modifier.fillMaxWidth().heightIn(min = 60.dp).clickable(onClickLabel = if (isOpen) "Close" else "Change", onClick = onOpen).then(drag)
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        EntryBadge(cost.name, Category.TRANSPORT, 40.dp)
        val month: @Composable () -> Unit = { Text(formatRupees(cost.aMonth(days)), style = MaterialTheme.typography.bodyLarge.tabular, maxLines = 1) }
        Column(Modifier.weight(1f)) {
            Text(cost.name.ifBlank { "No name yet" }, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium)
            Text(cost.inWords, style = MaterialTheme.typography.bodyMedium.tabular, color = MaterialTheme.colorScheme.onSurfaceVariant)
            if (isLargeText) month()
        }
        if (!isLargeText) month()
        Icon(painterResource(R.drawable.ic_drag_indicator), null, Modifier.size(20.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
    }
    if (isOpen) Fields(cost, onChange, onRemove, onDone = onOpen)
}

private val Cost.inWords: String get() {
    val often = when (every) { Every.DAY -> "a day"; Every.WEEK -> "a week"; Every.MONTH -> "a month" }
    return when {
        petrol != null && cents == 0L -> "Fill in the ride"
        petrol != null -> "${plain(petrol.km)} km, ${formatRupees(cents)} a day"
        times > 1 -> "${formatRupees(cents)} × $times $often"
        else -> "${formatRupees(cents)} $often"
    }
}

@Composable
private fun Fields(cost: Cost, onChange: (Cost) -> Unit, onRemove: () -> Unit, onDone: () -> Unit) =
    Column(Modifier.padding(start = 16.dp, end = 16.dp, bottom = 8.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Field("Name", cost.name, KeyboardType.Text) { onChange(cost.copy(name = it.take(40))) }
        if (cost.petrol != null) {
            val petrol = cost.petrol
            fun ride(new: Petrol) = onChange(cost.copy(petrol = new, cents = new.cents))
            NumberField("Km a day, there and back", plain(petrol.km)) { ride(petrol.copy(km = it.toDoubleOrNull() ?: 0.0)) }
            NumberField("Km on one litre", plain(petrol.kmPerLitre)) { ride(petrol.copy(kmPerLitre = it.toDoubleOrNull() ?: 0.0)) }
            NumberField("Price of a litre", if (petrol.litreCents == 0L) "" else centsToInput(petrol.litreCents), isMoney = true) { ride(petrol.copy(litreCents = parseCents(it) ?: 0)) }
        } else {
            NumberField("Price", if (cost.cents == 0L) "" else centsToInput(cost.cents), isMoney = true) { onChange(cost.copy(cents = parseCents(it) ?: 0)) }
            Stepper("How many times", cost.times, 1..MOST_TIMES, Modifier.fillMaxWidth()) { onChange(cost.copy(times = it)) }
            Choices(listOf("Daily", "Weekly", "Monthly"), cost.every.ordinal, Modifier.fillMaxWidth()) { onChange(cost.copy(every = Every.entries[it])) }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            TextButton(onClick = onRemove) { Text("Remove", color = MaterialTheme.colorScheme.error) }
            TextButton(onClick = onDone) { Text("Done") }
        }
    }

/** 40 rather than 40.0, and nothing while it isn't known. */
private fun plain(number: Double) = when {
    number == 0.0 -> ""
    number % 1.0 == 0.0 -> "${number.toLong()}"
    else -> "$number"
}

/** What is typed stays as typed, such as "12." on the way to 12.5. */
@Composable
private fun NumberField(label: String, start: String, isMoney: Boolean = false, onChange: (String) -> Unit) {
    var text by rememberSaveable { mutableStateOf(start) }
    Field(label, text, KeyboardType.Decimal, isMoney) { typed -> cleanAmountInput(typed)?.let { text = it; onChange(it) } }
}

@Composable
private fun Field(label: String, text: String, keyboard: KeyboardType, isMoney: Boolean = false, onChange: (String) -> Unit) = OutlinedTextField(
    value = text, onValueChange = onChange, label = { Text(label) }, singleLine = true, shape = MaterialTheme.shapes.medium,
    prefix = if (isMoney) ({ Text("Rs. ") }) else null,
    keyboardOptions = KeyboardOptions(KeyboardCapitalization.Sentences, keyboardType = keyboard, imeAction = ImeAction.Next), modifier = Modifier.fillMaxWidth(),
)

/** A number with a minus and a plus. */
@Composable
fun Stepper(label: String, value: Int, range: IntRange, modifier: Modifier = Modifier, onChange: (Int) -> Unit) {
    val feel = LocalFeel.current
    Row(modifier, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(label, Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
        FilledTonalIconButton(onClick = { feel(Touch.STEP); onChange(value - 1) }, enabled = value > range.first) { Icon(painterResource(R.drawable.ic_remove), "Less") }
        Text("$value", Modifier.widthIn(min = 36.dp), style = MaterialTheme.typography.titleMedium.tabular, textAlign = TextAlign.Center)
        FilledTonalIconButton(onClick = { feel(Touch.STEP); onChange(value + 1) }, enabled = value < range.last) { Icon(painterResource(R.drawable.ic_add), "More") }
    }
}
