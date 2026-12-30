package com.moneybalancer.app.bank

import com.moneybalancer.app.logic.parseCents
import com.moneybalancer.app.model.BankMessage
import com.moneybalancer.app.model.MessageState
import com.moneybalancer.app.model.Txn
import com.moneybalancer.app.model.TxnType
import java.time.DateTimeException
import java.time.LocalDate
import java.time.LocalTime
import kotlin.math.abs

/** Names HNB sends its messages under. */
private val SENDER = Regex("^\\W*hnb", RegexOption.IGNORE_CASE)

fun isFromBank(sender: String?) = sender != null && SENDER.containsMatchIn(sender)

private const val AMOUNT = "([\\d,]+\\.\\d{2})"

// The formats HNB uses. Learned from the MIT-licensed Salli project's bank templates.
private val CARD = Regex("Purchase.*?Location:\\s*(.+?),\\s*Amount\\(Approx\\.\\):\\s*$AMOUNT\\s*(\\w{3})", RegexOption.IGNORE_CASE)
private val CREDIT_CARD = Regex("PURCHASE\\s+(?:VISA|MASTER\\w*|AMEX)?\\s*(.+?)\\s+(\\w{3})\\s+$AMOUNT\\s*\\(", RegexOption.IGNORE_CASE)
private val ACCOUNT = Regex("(\\w{3})\\s*$AMOUNT\\s*(credited|debited)\\s*(?:to|from)?\\s*Ac.*?(?:Reason:\\s*(.*?))?\\s*(?:Bal\\b|$)", RegexOption.IGNORE_CASE)

/** Codes, adverts, refused payments, and cash from an ATM, which is moved but not spent. */
private val NOT_A_PAYMENT = Regex("\\botp\\b|one.?time|declined|insufficient|withdrawal|\\batm\\b|\\bcdm\\b|will be|due on", RegexOption.IGNORE_CASE)

private val DAY = Regex("(?<!\\d)(\\d{1,2})[./-](\\d{1,2}|[A-Za-z]{3})[./-](\\d{4}|\\d{2})(?!\\d)")
private val CLOCK = Regex("(\\d{1,2}):(\\d{2})(?::\\d{2})?\\s*([AP]M)?", RegexOption.IGNORE_CASE)
private val MONTHS = listOf("jan", "feb", "mar", "apr", "may", "jun", "jul", "aug", "sep", "oct", "nov", "dec")

/** The payment a message tells of, or null for every other kind of message. [received] fills in a missing date. */
fun readBankMessage(text: String, received: LocalDate): BankMessage? {
    if (NOT_A_PAYMENT.containsMatchIn(text)) return null
    var isMoneyIn = false
    val (place, currency, amount) = CARD.find(text)?.destructured?.let { (place, amount, currency) -> Triple(place, currency, amount) }
        ?: CREDIT_CARD.find(text)?.destructured?.let { (place, currency, amount) -> Triple(place, currency, amount) }
        ?: ACCOUNT.find(text)?.destructured?.let { (currency, amount, direction, reason) ->
            isMoneyIn = direction.equals("credited", ignoreCase = true)
            Triple(reason, currency, amount)
        }
        ?: return null
    // The rate the bank will use isn't in the message, so an amount in dollars can't be booked from it.
    if (!currency.equals("LKR", ignoreCase = true)) return null
    val cents = parseCents(amount) ?: return null
    val date = DAY.find(text)?.destructured?.let { (d, m, y) ->
        val month = m.toIntOrNull() ?: (MONTHS.indexOf(m.lowercase()) + 1)
        try {
            LocalDate.of(if (y.length == 2) 2000 + y.toInt() else y.toInt(), month, d.toInt())
        } catch (_: DateTimeException) {
            null
        }
    } ?: received
    val time = CLOCK.findAll(text).lastOrNull()?.destructured?.let { (h, m, half) ->
        val hour = if (half.isEmpty()) h.toInt() else h.toInt() % 12 + if (half.equals("PM", true)) 12 else 0
        if (hour < 24 && m.toInt() < 60) LocalTime.of(hour, m.toInt()) else null
    }
    val name = tidyPlace(place)
    // Without a clock time, two equal payments on one day differ only in the balance that follows.
    val moment = time ?: text.filterNot(Char::isWhitespace).hashCode()
    return BankMessage("$date $moment $cents ${if (isMoneyIn) "in" else "out"} $name", cents, isMoneyIn, name, date, time)
}

/** "KEELLS SUPER - NUGEGODA LK" reads better as "Keells Super". */
private fun tidyPlace(place: String) = place.substringBefore(" - ").replace(Regex("\\s+(LKA?|SRI LANKA)$", RegexOption.IGNORE_CASE), "")
    .replace(Regex("\\s+"), " ").trim(' ', ',', '.', '-', '*').lowercase()
    .split(' ').joinToString(" ") { it.replaceFirstChar(Char::uppercase) }.take(40)

private val BANK_WORDS = setOf(
    "ceft", "slips", "lankaqr", "transfer", "transfers", "trf", "tfr", "fund", "funds", "mobile", "online", "internet", "web", "banking", "bank", "payment", "payments",
    "pay", "payee", "bill", "pos", "card", "debit", "credit", "other", "others", "cash", "cheque", "deposit", "txn", "transaction", "ref", "reference", "hnb", "solo", "from", "the", "and", "for",
)

/** Whether the bank only says how it was paid, such as "CEFT Transfer 0042", and not where. */
fun isVague(place: String) = place.lowercase().split(Regex("[^\\p{L}]+")).none { it.length >= 3 && it !in BANK_WORDS }

/** The entry a message is about, when it is already there: typed in, scanned, or added by a routine. */
fun entryFor(message: BankMessage, txns: List<Txn>): Txn? = txns
    .filter { it.amountCents == message.amountCents && (it.category.type == TxnType.INCOME) == message.isMoneyIn && !it.origin.startsWith("sms:") }
    .filter { abs(it.date.toEpochDay() - message.date.toEpochDay()) <= if (it.isPlanned) 3 else 1 }
    .minByOrNull { abs(it.date.toEpochDay() - message.date.toEpochDay()) }

/** Marks messages whose payment is already an entry. Each entry answers for one message only. */
fun matched(messages: List<BankMessage>, txns: List<Txn>, known: List<BankMessage>): List<BankMessage> {
    val taken = known.mapNotNull { it.entryId }.toSet()
    val open = txns.filter { it.id !in taken }.toMutableList()
    return messages.map { message ->
        val entry = entryFor(message, open) ?: return@map message
        open -= entry
        message.copy(state = MessageState.ADDED, entryId = entry.id)
    }
}
