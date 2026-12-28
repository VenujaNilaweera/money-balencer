package com.moneybalancer.app.ui.entry

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.unit.dp
import com.moneybalancer.app.R
import com.moneybalancer.app.logic.Receipt
import com.moneybalancer.app.logic.formatRupees
import com.moneybalancer.app.model.Txn
import com.moneybalancer.app.ui.theme.moneyColors

/** Says where the filled-in values came from and what still needs a look. */
@Composable
internal fun ReceiptNotes(receipt: Receipt, twin: Txn?) {
    val lines = buildList {
        if (twin != null) {
            add("You already added ${formatRupees(twin.amountCents)} for “${twin.note.ifBlank { twin.category.label }}” on that day. Is this the same payment?")
        }
        when {
            receipt.cents == null -> add("The amount couldn't be read. Type it in above.")
            receipt.amountIsTotal && receipt.amountHasCents -> add("The amount is from the line “${receipt.amountLine}”.")
            receipt.amountHasCents -> add("No total was found, so this is the largest amount on the bill. Check it.")
            else -> add("The amount looks handwritten. Check it.")
        }
        when {
            receipt.date == null && receipt.time == null -> add("No date or time was found. Today is filled in.")
            receipt.date == null -> add("No date was found. Today is filled in.")
            receipt.time == null -> add("No time was found.")
        }
    }
    val needsCare = twin != null || !receipt.amountHasCents || !receipt.amountIsTotal || receipt.date == null
    Surface(
        Modifier.fillMaxWidth(),
        color = if (needsCare) moneyColors.attentionPaper else MaterialTheme.colorScheme.primaryContainer,
        contentColor = if (needsCare) moneyColors.attentionInk else MaterialTheme.colorScheme.onPrimaryContainer,
        shape = MaterialTheme.shapes.medium,
    ) {
        Row(Modifier.padding(12.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Icon(
                painterResource(if (needsCare) R.drawable.ic_warning else R.drawable.ic_receipt_long),
                contentDescription = null,
                modifier = Modifier.size(20.dp),
            )
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                lines.forEach { Text(it, style = MaterialTheme.typography.bodyMedium) }
            }
        }
    }
}
