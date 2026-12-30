package com.moneybalancer.app.ui.calculator

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.moneybalancer.app.R
import com.moneybalancer.app.logic.Answer
import com.moneybalancer.app.logic.DAYS_A_MONTH
import com.moneybalancer.app.logic.Part
import com.moneybalancer.app.logic.Sum
import com.moneybalancer.app.logic.Value
import com.moneybalancer.app.logic.WORKDAYS_A_MONTH
import com.moneybalancer.app.logic.formatNumber
import com.moneybalancer.app.logic.groupDigits
import com.moneybalancer.app.model.SavedSum
import com.moneybalancer.app.ui.analyzer.Chip
import com.moneybalancer.app.ui.bar.barSpace
import com.moneybalancer.app.ui.components.NameField
import com.moneybalancer.app.ui.components.Panel
import com.moneybalancer.app.ui.components.SectionTitle
import com.moneybalancer.app.ui.components.tabular
import com.moneybalancer.app.ui.feel.LocalFeel
import com.moneybalancer.app.ui.feel.Touch
import com.moneybalancer.app.ui.feel.feelsTaps
import com.moneybalancer.app.ui.theme.moneyColors

private object Display

/** A calculator that knows the user's own prices and keeps every sum. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SumPart(values: List<Value>, sums: List<SavedSum>, onSave: (SavedSum) -> Unit, onDelete: (SavedSum) -> Unit) {
    val feel = LocalFeel.current
    var text by rememberSaveable { mutableStateOf("") }
    // Kept as pressed; the text of a sum leaves out an operator that still waits for its number.
    var sum by remember { mutableStateOf(Sum.of(text)) }
    /** After "=". The next digit starts a new sum, and the next operator goes on from the answer. */
    var isDone by rememberSaveable { mutableStateOf(false) }
    var naming by remember { mutableStateOf<SavedSum?>(null) }
    val board = remember { DragBoard() }

    fun show(new: Sum) { sum = new; text = new.toText(); isDone = false }
    fun answer() = (sum.answer as? Answer.Number)?.value
    fun goOn() = answer()?.let { Sum.of(it) } ?: Sum()
    fun press(key: Char) {
        when (key) {
            'C' -> { feel(Touch.UNPICK); show(Sum()) }
            '⌫' -> { feel(Touch.UNPICK); show(sum.back()) }
            '=' -> when {
                isDone || sum.parts.isEmpty() -> feel(Touch.TAP)
                answer() == null -> feel(Touch.ERROR)
                else -> {
                    if (sum.hasOperator) {
                        feel(Touch.SAVED)
                        if (sums.firstOrNull()?.text != sum.toText()) onSave(SavedSum(System.currentTimeMillis(), sum.toText()))
                    } else feel(Touch.TAP)
                    isDone = true
                }
            }
            else -> {
                feel(if (key.isDigit() || key == '.') Touch.TAP else Touch.PICK)
                show((if (!isDone) sum else if (key in "+−×÷%") goOn() else Sum()).press(key))
            }
        }
    }
    fun put(value: Value) { feel(Touch.PICK); show((if (isDone) Sum() else sum).put(value.name, value.cents)) }

    Box(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(bottom = barSpace), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Screen(sum, isDone, isOver = board.over == Display, Modifier.padding(horizontal = 16.dp).dropPlace(board, Display))
            Tray("Tap a value, or hold and drag it up", values, board, onTap = { put(it) }, onDrop = { value, _ -> put(value) })
            FlowRow(Modifier.padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(DAYS_A_MONTH to "× $DAYS_A_MONTH days", WORKDAYS_A_MONTH to "× $WORKDAYS_A_MONTH workdays", 12 to "× 12 months").forEach { (times, label) ->
                    Chip(label, isOn = false) { feel(Touch.PICK); show((if (isDone) goOn() else sum).times(times)) }
                }
            }
            Keys(Modifier.padding(horizontal = 16.dp), { press(it) })
            if (sums.isNotEmpty()) Column(Modifier.padding(horizontal = 16.dp)) {
                SectionTitle("Saved")
                Panel { sums.forEach { saved -> SavedRow(saved, onUse = { feel(Touch.PICK); show(Sum.of(saved.text)); isDone = true }, onName = { naming = saved }) } }
            }
        }
        Dragged(board)
    }
    naming?.let { saved ->
        NameDialog(
            saved, onSave = { feel(Touch.SAVED); onSave(saved.copy(name = it)); naming = null },
            onDelete = { feel(Touch.DELETE); onDelete(saved); naming = null }, onDismiss = { naming = null },
        )
    }
}

/** The sum with the names of its numbers, and what it comes to. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Screen(sum: Sum, isDone: Boolean, isOver: Boolean, modifier: Modifier) = Surface(
    modifier.fillMaxWidth(), color = MaterialTheme.colorScheme.surfaceContainerLowest, shape = MaterialTheme.shapes.large,
    border = if (isOver) BorderStroke(2.dp, moneyColors.action) else null,
) {
    Column(Modifier.heightIn(min = 124.dp).padding(horizontal = 16.dp, vertical = 12.dp), verticalArrangement = Arrangement.SpaceBetween) {
        val quiet = MaterialTheme.colorScheme.onSurfaceVariant
        FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.End), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            sum.parts.forEach { part ->
                when (part) {
                    is Part.Number -> Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(groupDigits(part.digits), style = MaterialTheme.typography.titleLarge.tabular)
                        if (part.name.isNotEmpty()) Text(part.name, style = MaterialTheme.typography.labelMedium, color = quiet, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    is Part.Sign -> Text("${part.sign}", style = MaterialTheme.typography.titleLarge, color = quiet)
                }
            }
        }
        val answer = sum.answer
        Text(
            when {
                answer == Answer.DividedByZero -> "Can't divide by zero"
                answer is Answer.Number && (isDone || sum.hasOperator) -> "= ${formatNumber(answer.value)}"
                sum.parts.isEmpty() -> "0"
                else -> ""
            },
            Modifier.fillMaxWidth().semantics { if (isDone) liveRegion = LiveRegionMode.Polite },
            style = if (answer == Answer.DividedByZero) MaterialTheme.typography.titleMedium else MaterialTheme.typography.headlineLarge.tabular,
            color = if (isDone || sum.parts.isEmpty()) MaterialTheme.colorScheme.onSurface else quiet, textAlign = TextAlign.End,
            fontWeight = if (isDone) FontWeight.SemiBold else null,
        )
    }
}

private val KEYS = listOf("C(%÷", "789×", "456−", "123+", "0.⌫=")
private val SPOKEN = mapOf(
    'C' to "Clear", '(' to "Bracket", '%' to "Percent", '÷' to "Divided by", '×' to "Times", '−' to "Minus", '+' to "Plus", '.' to "Point", '⌫' to "Delete the last one", '=' to "Equals",
)

@Composable
private fun Keys(modifier: Modifier, onPress: (Char) -> Unit) = Column(modifier, verticalArrangement = Arrangement.spacedBy(8.dp)) {
    val scheme = MaterialTheme.colorScheme
    KEYS.forEach { row ->
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            row.forEach { key ->
                val (paper, ink) = when {
                    key == '=' -> moneyColors.action to moneyColors.onAction
                    key.isDigit() || key in ".⌫" -> scheme.surfaceContainerLowest to scheme.onSurface
                    else -> scheme.primaryContainer to scheme.onPrimaryContainer
                }
                Surface(onClick = { onPress(key) }, Modifier.weight(1f).semantics { SPOKEN[key]?.let { contentDescription = it } }, shape = MaterialTheme.shapes.large, color = paper, contentColor = ink) {
                    Box(Modifier.heightIn(min = 56.dp), contentAlignment = Alignment.Center) {
                        if (key == '⌫') Icon(painterResource(R.drawable.ic_backspace), null)
                        else Text(if (key == '(') "( )" else "$key", if (key in SPOKEN) Modifier.clearAndSetSemantics {} else Modifier, style = MaterialTheme.typography.titleLarge)
                    }
                }
            }
        }
    }
}

@Composable
private fun SavedRow(saved: SavedSum, onUse: () -> Unit, onName: () -> Unit) {
    val sum = remember(saved.text) { Sum.of(saved.text) }
    val words = remember(sum) {
        sum.parts.joinToString(" ") { if (it is Part.Number) it.name.ifEmpty { groupDigits(it.digits) } else "${(it as Part.Sign).sign}" }
    }
    Row(
        Modifier.fillMaxWidth().clickable(onClickLabel = "Use again", onClick = onUse).padding(start = 16.dp, end = 4.dp, top = 6.dp, bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text((sum.answer as? Answer.Number)?.let { formatNumber(it.value) } ?: "", style = MaterialTheme.typography.titleMedium.tabular)
            Text(if (saved.name.isBlank()) words else "${saved.name}: $words", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
        IconButton(onClick = onName) { Icon(painterResource(R.drawable.ic_edit), "Name or delete this sum") }
    }
}

/** With a name, a sum becomes one of the user's values. */
@Composable
private fun NameDialog(saved: SavedSum, onSave: (String) -> Unit, onDelete: () -> Unit, onDismiss: () -> Unit) {
    var name by rememberSaveable { mutableStateOf(saved.name) }
    AlertDialog(
        modifier = Modifier.feelsTaps(),
        onDismissRequest = onDismiss,
        title = { Text("Name this sum") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text("With a name it joins your values, to tap or drag.")
                NameField(name, { name = it }, "Name", error = null)
            }
        },
        confirmButton = { TextButton(onClick = { onSave(name.trim()) }) { Text("Save") } },
        dismissButton = {
            Row {
                TextButton(onClick = onDelete) { Text("Delete", color = MaterialTheme.colorScheme.error) }
                TextButton(onClick = onDismiss) { Text("Cancel") }
            }
        },
    )
}
