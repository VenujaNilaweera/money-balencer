package com.moneybalancer.app.ui.accounts

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.moneybalancer.app.R
import com.moneybalancer.app.logic.formatRupees
import com.moneybalancer.app.model.Account
import com.moneybalancer.app.model.BankMessage
import com.moneybalancer.app.model.Category
import com.moneybalancer.app.model.MessageState
import com.moneybalancer.app.model.Movement
import com.moneybalancer.app.model.amount
import com.moneybalancer.app.ui.components.BigAmount
import com.moneybalancer.app.ui.components.EmptyMessage
import com.moneybalancer.app.ui.components.EntryBadge
import com.moneybalancer.app.ui.components.Panel
import com.moneybalancer.app.ui.components.RoundIcon
import com.moneybalancer.app.ui.components.SectionTitle
import com.moneybalancer.app.ui.components.dayLabel
import com.moneybalancer.app.ui.components.tabular
import com.moneybalancer.app.ui.components.timeLabel
import com.moneybalancer.app.ui.motion.PullToClose
import com.moneybalancer.app.ui.theme.isLargeText
import com.moneybalancer.app.ui.theme.moneyColors

/** What is in one account, and everything that came and went. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AccountPage(
    account: Account,
    accounts: List<Account>,
    /** Everything the bank told, about any account. */
    messages: List<BankMessage>,
    onChange: () -> Unit,
    /** A payment was tapped, to add it or to see its entry. */
    onOpen: (BankMessage) -> Unit,
    onClose: () -> Unit,
) {
    val days = remember(messages, account.digits) {
        messages.filter { it.account == account.digits }
            .sortedWith(compareByDescending<BankMessage> { it.date }.thenByDescending { it.time }).groupBy { it.date }.toList()
    }
    PullToClose(onClose = onClose) {
        Scaffold(
            topBar = {
                TopAppBar(
                    title = { Text(account.title, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                    navigationIcon = { IconButton(onClick = onClose) { Icon(painterResource(R.drawable.ic_close), "Close") } },
                    actions = { IconButton(onClick = onChange) { Icon(painterResource(R.drawable.ic_edit), "Change this account") } },
                    colors = TopAppBarDefaults.topAppBarColors(scrolledContainerColor = MaterialTheme.colorScheme.background),
                )
            },
        ) { padding ->
            LazyColumn(Modifier.padding(padding), contentPadding = PaddingValues(16.dp, 0.dp, 16.dp, 24.dp)) {
                item {
                    Column(Modifier.padding(vertical = 8.dp).semantics(mergeDescendants = true) {}) {
                        BigAmount(account.balanceCents, MaterialTheme.typography.displayMedium)
                        Text(
                            "As of ${dayLabel(account.balanceAt.toLocalDate()).replaceFirstChar(Char::lowercase)}, ${timeLabel(account.balanceAt.toLocalTime())}",
                            style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                if (days.isEmpty()) item {
                    EmptyMessage(R.drawable.ic_swap_horiz, "Nothing has moved yet", "What comes in and goes out shows up here with HNB's next message.")
                }
                items(days, key = { (date, _) -> date }) { (date, moves) ->
                    Column {
                        SectionTitle(dayLabel(date))
                        Panel { moves.forEach { MoveRow(it, accounts) { onOpen(it) } } }
                    }
                }
            }
        }
    }
}

@Composable
private fun MoveRow(move: BankMessage, accounts: List<Account>, onOpen: () -> Unit) {
    val other = accounts.find { it.digits == move.place }?.title ?: "account ··${move.place}"
    val title = when (move.movement) {
        Movement.OWN -> if (move.isMoneyIn) "From $other" else "To $other"
        Movement.CASH -> if (move.isMoneyIn) "Cash put in" else "Cash out"
        else -> move.place.ifBlank { if (move.isMoneyIn) "Came in" else "Transfer" }
    }
    val detail = listOfNotNull(
        move.time?.let(::timeLabel),
        when {
            move.movement == Movement.OWN -> "moved"
            move.feeCents > 0 -> "and ${formatRupees(move.feeCents)} fee"
            move.movement == Movement.REFUSED -> "refused by HNB"
            !move.isPayment || move.state == MessageState.ADDED -> null
            else -> "tap to add it"
        },
    ).joinToString(", ")
    val amount = @Composable {
        Text(
            if (move.isMoneyIn) "+" + move.amount else move.amount, style = MaterialTheme.typography.bodyLarge.tabular, fontWeight = FontWeight.SemiBold,
            color = when {
                move.movement == Movement.REFUSED -> MaterialTheme.colorScheme.onSurfaceVariant
                move.isMoneyIn && move.movement != Movement.OWN -> moneyColors.good
                else -> MaterialTheme.colorScheme.onSurface
            },
        )
    }
    Row(
        Modifier.fillMaxWidth().then(if (move.isPayment) Modifier.clickable(onClick = onOpen) else Modifier.semantics(mergeDescendants = true) {})
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        when (move.movement) {
            Movement.OWN -> RoundIcon(R.drawable.ic_swap_horiz)
            Movement.CASH -> RoundIcon(R.drawable.ic_payments)
            Movement.INTEREST -> RoundIcon(R.drawable.ic_trending_up)
            Movement.REFUSED -> RoundIcon(R.drawable.ic_warning)
            else -> EntryBadge(move.place, if (move.isMoneyIn) Category.OTHER_INCOME else Category.OTHER_EXPENSE)
        }
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (detail.isNotEmpty()) Text(detail, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            if (isLargeText) amount()
        }
        if (!isLargeText) amount()
    }
}
