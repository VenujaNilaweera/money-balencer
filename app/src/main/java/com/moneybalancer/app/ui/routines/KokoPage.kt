package com.moneybalancer.app.ui.routines

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.moneybalancer.app.R
import com.moneybalancer.app.logic.Receipt
import com.moneybalancer.app.logic.centsToInput
import com.moneybalancer.app.logic.formatRupees
import com.moneybalancer.app.logic.KOKO_DAYS
import com.moneybalancer.app.logic.KokoShot
import com.moneybalancer.app.logic.kokoRounds
import com.moneybalancer.app.logic.parseCents
import com.moneybalancer.app.model.Category
import com.moneybalancer.app.model.KokoRound
import com.moneybalancer.app.model.TxnType
import com.moneybalancer.app.sorter.Suggestion
import com.moneybalancer.app.ui.components.EditPage
import com.moneybalancer.app.ui.components.NameField
import com.moneybalancer.app.ui.components.NameBadge
import com.moneybalancer.app.ui.components.Panel
import com.moneybalancer.app.ui.components.dayLabel
import com.moneybalancer.app.ui.components.tabular
import com.moneybalancer.app.ui.entry.BigAmountField
import com.moneybalancer.app.ui.entry.CategoryPicker
import com.moneybalancer.app.ui.entry.PickDate
import com.moneybalancer.app.ui.feel.LocalFeel
import com.moneybalancer.app.ui.feel.Touch
import com.moneybalancer.app.ui.theme.moneyColors
import java.time.LocalDate

/** One Koko buy: the shop, the full price, and the three dates, which can each be changed. */
@Composable
fun KokoPage(
    /** Empty for a new one. */
    rounds: List<KokoRound>,
    suggest: suspend (String, TxnType?, Receipt?) -> Suggestion,
    onSave: (List<KokoRound>) -> Unit,
    onDelete: (Long) -> Unit,
    onClose: () -> Unit,
    /** Read from a screenshot; it fills in the page once. */
    shot: KokoShot? = null,
    onShotUsed: () -> Unit = {},
    onScreenshot: (Uri) -> Unit = {},
) {
    val isNew = rounds.isEmpty()
    val today = LocalDate.now()
    val firstAmount = if (isNew) "" else centsToInput(rounds.sumOf { it.amountCents })
    val firstDays = if (isNew) List(3) { today.plusDays(it * KOKO_DAYS).toEpochDay() } else rounds.map { it.date.toEpochDay() }
    var amount by rememberSaveable { mutableStateOf(firstAmount) }
    var shop by rememberSaveable { mutableStateOf(rounds.firstOrNull()?.shop.orEmpty()) }
    var chosen by rememberSaveable { mutableStateOf(rounds.firstOrNull()?.category) }
    var days by rememberSaveable(stateSaver = listSaver({ it }, { it })) { mutableStateOf(firstDays) }
    var showErrors by rememberSaveable { mutableStateOf(false) }
    var picking by rememberSaveable { mutableStateOf<Int?>(null) }
    var isFromShot by rememberSaveable { mutableStateOf(false) }
    val gallery = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { it?.let(onScreenshot) }
    val focus = LocalFocusManager.current
    LaunchedEffect(shot) {
        if (shot == null) return@LaunchedEffect
        shot.totalCents?.let { amount = centsToInput(it) }
        shot.shop?.let { shop = it }
        shot.days?.let { found -> days = found.map(LocalDate::toEpochDay) }
        isFromShot = true
        focus.clearFocus()
        onShotUsed()
    }
    val feel = LocalFeel.current
    val suggestion by produceState<Suggestion?>(null, shop) { value = suggest(shop, TxnType.EXPENSE, null) }
    val category = chosen ?: suggestion?.category ?: Category.SHOPPING
    val cents = parseCents(amount)
    val shown = if (isNew) kokoRounds(shop.trim(), cents ?: 0, today, 0, category) else rounds

    EditPage(
        title = if (isNew) "New Koko buy" else shop,
        hasChanges = amount != firstAmount || shop != rounds.firstOrNull()?.shop.orEmpty() || days != firstDays || chosen != rounds.firstOrNull()?.category,
        onClose = onClose,
        onSave = {
            if (cents == null || shop.isBlank()) {
                showErrors = true
                feel(Touch.ERROR)
                focus.clearFocus()
            } else {
                feel(Touch.SAVED)
                onSave(
                    shown.mapIndexed { i, round ->
                        round.copy(
                            shop = shop.trim(), category = category, date = LocalDate.ofEpochDay(days[i]),
                            purchase = if (isNew) System.currentTimeMillis() / 1000 else round.purchase,
                        )
                    }.let { list -> list.map { it.copy(purchase = list[0].purchase) } },
                )
            }
        },
        deleteQuestion = if (isNew) null else "The rounds still to come won't be added. Entries for paid rounds stay.",
        onDelete = { onDelete(rounds.first().purchase) },
    ) {
        if (isNew) {
            Surface(
                onClick = { gallery.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
                shape = MaterialTheme.shapes.large, color = MaterialTheme.colorScheme.surfaceContainerLowest,
            ) {
                Row(
                    Modifier.fillMaxWidth().padding(16.dp), verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    NameBadge("Koko", category)
                    Column(Modifier.weight(1f)) {
                        Text(
                            if (isFromShot) "Read from your screenshot" else "Fill in from a screenshot",
                            style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium,
                        )
                        Text(
                            if (isFromShot) "Check the price and the dates, then save." else "Of the buy's page in the Koko app",
                            style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Icon(painterResource(if (isFromShot) R.drawable.ic_check else R.drawable.ic_image), contentDescription = null)
                }
            }
            BigAmountField(
                amount, { amount = it }, if (showErrors && cents == null) "Enter the full price" else null,
                startsFocused = shot == null && !isFromShot, onNext = { focus.moveFocus(FocusDirection.Down) },
            )
            Text("The full price. Koko splits it in three.", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        } else {
            val left = rounds.filter { !it.isPaid }.sumOf { it.amountCents }
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                KokoRing(rounds.count { it.isPaid }, rounds.size, 88.dp)
                Column {
                    Text("${formatRupees(left)} left", style = MaterialTheme.typography.headlineSmall)
                    Text("${rounds.count { it.isPaid }} of ${rounds.size} rounds paid", style = MaterialTheme.typography.bodyLarge)
                }
            }
        }
        NameField(shop, { shop = it }, "Shop or thing you bought", if (showErrors && shop.isBlank()) "Say where or what" else null)
        Text("Rounds", style = MaterialTheme.typography.titleMedium)
        Panel {
            shown.forEachIndexed { i, round ->
                val date = LocalDate.ofEpochDay(days[i])
                Row(
                    Modifier.fillMaxWidth().clickable(enabled = !round.isPaid, onClickLabel = "Change the date") { picking = i }
                        .heightIn(min = 60.dp).padding(horizontal = 16.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Column(Modifier.weight(1f)) {
                        Text("Round ${round.number}", style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium)
                        Text(
                            when {
                                round.isPaid -> "Paid, ${dayLabel(date)}"
                                date <= today -> "${dayLabel(date)}, added when you save"
                                else -> dayLabel(date)
                            },
                            style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Text(formatRupees(round.amountCents), style = MaterialTheme.typography.bodyLarge.tabular, fontWeight = FontWeight.SemiBold)
                    if (round.isPaid) Icon(painterResource(R.drawable.ic_check), "Paid", Modifier.size(22.dp), tint = moneyColors.good)
                    else Icon(painterResource(R.drawable.ic_calendar_today), contentDescription = null, Modifier.size(20.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
        Text(
            "Each round comes off your balance only on its own date.",
            style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        CategoryPicker(suggestion?.ranked.orEmpty(), TxnType.EXPENSE, category, category.label, null, false) { chosen = it }
    }
    picking?.let { i ->
        PickDate(
            days[i],
            onPick = { day ->
                // A new first date moves the later rounds with it, 30 days apart each.
                val first = LocalDate.ofEpochDay(day)
                days = days.mapIndexed { j, old -> if (j < i) old else first.plusDays((j - i) * KOKO_DAYS).toEpochDay() }
                picking = null
            },
            onDismiss = { picking = null }, lastDay = today.plusYears(1).toEpochDay(),
        )
    }
}
