package com.moneybalancer.app.ui.accounts

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.moneybalancer.app.R
import com.moneybalancer.app.bank.CashOut
import com.moneybalancer.app.logic.formatRupees
import com.moneybalancer.app.model.Account
import com.moneybalancer.app.model.AccountUse
import com.moneybalancer.app.ui.components.NameAndAmount
import com.moneybalancer.app.ui.components.Panel
import com.moneybalancer.app.ui.components.RoundIcon
import com.moneybalancer.app.ui.components.tabular
import com.moneybalancer.app.ui.motion.accountKey
import com.moneybalancer.app.ui.motion.opensPage
import com.moneybalancer.app.ui.theme.isLargeText

val AccountUse.icon
    get() = when (this) {
        AccountUse.SAVINGS -> R.drawable.ic_savings
        AccountUse.SALARY -> R.drawable.ic_work
        AccountUse.CARD -> R.drawable.ic_credit_card
        AccountUse.OTHER -> R.drawable.ic_account_balance_wallet
    }

/** The savings first and the card last, so that the order doesn't change with the balances. */
fun List<Account>.inOrder() = sortedWith(compareBy({ it.use }, { it.title }))

/** The money in the bank right now, account by account. */
@Composable
fun AccountsPanel(accounts: List<Account>, cash: CashOut?, monthName: String, onOpen: (Account) -> Unit) = Panel(Modifier.padding(top = 12.dp)) {
    Column(Modifier.padding(top = 16.dp, bottom = 6.dp)) {
        Column(Modifier.padding(horizontal = 16.dp).padding(bottom = 6.dp).semantics { heading() }) {
            NameAndAmount("My money") {
                Text(formatRupees(accounts.sumOf { it.balanceCents }), style = MaterialTheme.typography.titleLarge.tabular)
            }
        }
        accounts.inOrder().forEach { AccountRow(it) { onOpen(it) } }
        if (cash != null) {
            Column(Modifier.padding(horizontal = 16.dp, vertical = 10.dp).semantics(mergeDescendants = true) {}) {
                NameAndAmount("Cash out in $monthName") {
                    Text(formatRupees(cash.takenCents), style = MaterialTheme.typography.bodyLarge.tabular, fontWeight = FontWeight.SemiBold)
                }
                if (cash.leftCents > 0) {
                    Text(
                        "${formatRupees(cash.leftCents)} of it isn't noted as spent yet",
                        style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}

@Composable
private fun AccountRow(account: Account, onClick: () -> Unit) = Row(
    Modifier
        .fillMaxWidth()
        .opensPage(accountKey(account.digits), MaterialTheme.shapes.medium)
        .background(MaterialTheme.colorScheme.surfaceContainerLowest)
        .clickable(onClickLabel = "Open", onClick = onClick)
        .padding(horizontal = 16.dp, vertical = 8.dp),
    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp),
) {
    val balance = @Composable {
        Text(formatRupees(account.balanceCents), style = MaterialTheme.typography.bodyLarge.tabular, fontWeight = FontWeight.SemiBold)
    }
    RoundIcon(account.use.icon)
    Column(Modifier.weight(1f)) {
        Text(account.title, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
        val detail = when {
            account.name.isBlank() -> "Tap to name it"
            account.use == AccountUse.OTHER || account.use.short.equals(account.name, ignoreCase = true) -> null
            else -> account.use.short
        }
        if (detail != null) Text(detail, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        // Beside it, large letters would leave no room for the name.
        if (isLargeText) balance()
    }
    if (!isLargeText) balance()
}

private val AccountUse.short
    get() = when (this) {
        AccountUse.SAVINGS -> "Savings"
        AccountUse.SALARY -> "Salary"
        AccountUse.CARD -> "Card"
        AccountUse.OTHER -> ""
    }
