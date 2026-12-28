package com.moneybalancer.app.ui.entry

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SelectableDates
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.moneybalancer.app.ui.feel.feelsTaps
import java.time.LocalDate

private const val DAY_MS = 86_400_000L

/** A small button that shows a value and opens its picker. */
@Composable
internal fun PickerButton(icon: Int, value: String, action: String, onClick: () -> Unit) {
    Surface(
        Modifier.clip(MaterialTheme.shapes.medium).clickable(onClickLabel = action, role = Role.Button, onClick = onClick),
        color = MaterialTheme.colorScheme.surfaceContainerLowest,
    ) {
        Row(
            Modifier.heightIn(min = 48.dp).padding(horizontal = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Icon(
                painterResource(icon), contentDescription = null, Modifier.size(20.dp),
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(value, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium)
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun PickDate(
    epochDay: Long,
    onPick: (Long) -> Unit,
    onDismiss: () -> Unit,
    /** Entries are for what already happened, so the default is today. */
    lastDay: Long = maxOf(LocalDate.now().toEpochDay(), epochDay),
) {
    // The picker works in UTC midnights, which map directly to epoch days.
    val picker = rememberDatePickerState(
        initialSelectedDateMillis = epochDay * DAY_MS,
        selectableDates = object : SelectableDates {
            override fun isSelectableDate(utcTimeMillis: Long) = utcTimeMillis / DAY_MS <= lastDay
            override fun isSelectableYear(year: Int) = year <= LocalDate.ofEpochDay(lastDay).year
        },
    )
    DatePickerDialog(
        modifier = Modifier.feelsTaps(),
        onDismissRequest = onDismiss,
        confirmButton = {
            TextButton(onClick = { onPick(picker.selectedDateMillis?.div(DAY_MS) ?: epochDay) }) {
                Text("Set date")
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    ) { DatePicker(picker) }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun PickTime(minutes: Int, onPick: (Int) -> Unit, onDismiss: () -> Unit) {
    val picker = rememberTimePickerState(
        initialHour = if (minutes == NO_TIME) 12 else minutes / 60,
        initialMinute = if (minutes == NO_TIME) 0 else minutes % 60,
        is24Hour = false,
    )
    AlertDialog(
        modifier = Modifier.feelsTaps(),
        onDismissRequest = onDismiss,
        text = { Column(Modifier.verticalScroll(rememberScrollState())) { TimePicker(picker) } },
        confirmButton = {
            TextButton(onClick = { onPick(picker.hour * 60 + picker.minute) }) { Text("Set time") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}
