package com.moneybalancer.app.bank

import com.moneybalancer.app.logic.parseCents
import com.moneybalancer.app.model.BankMessage
import com.moneybalancer.app.model.MessageState
import com.moneybalancer.app.model.Movement
import com.moneybalancer.app.model.Txn
import com.moneybalancer.app.model.TxnType
import java.time.DateTimeException
import java.time.LocalDate
import java.time.LocalTime
import java.util.Locale
import kotlin.math.abs

/** Names HNB sends its messages under. */
private val SENDER = Regex("^\\W*hnb", RegexOption.IGNORE_CASE)

fun isFromBank(sender: String?) = sender != null && SENDER.containsMatchIn(sender)

private fun words(pattern: String) = Regex(pattern, RegexOption.IGNORE_CASE)

/** Some amounts come without a zero in front, such as ".50". */
private const val AMOUNT = "([\\d,]*\\.\\d{2})"

// The formats HNB uses. The first ones were learned from the MIT-licensed Salli project's bank templates.
private val CARD = words("Location:\\s*(.+?),\\s*Amount\\(Approx\\.\\):\\s*$AMOUNT\\s*(\\w{3})")
private val CREDIT_CARD = words("PURCHASE\\s+(?:VISA|MASTER\\w*|AMEX)?\\s*(.+?)\\s+(\\w{3})\\s+$AMOUNT\\s*\\(")
private val ACCOUNT = words("(\\w{3})\\s*$AMOUNT\\s*(credited|debited)\\s*(?:to|from)?\\s*Ac.*?(?:Reason:\\s*(.*?))?\\s*(?:Bal\\b|$)")
private val ATM = words("ATM Withdrawal.*?Amt\\(Approx\\.\\):\\s*$AMOUNT\\s*(\\w{3})(?:.*?Location:\\s*(.*?)\\s*(?:Term ID|Date:|Txn|$))?")

/** The wording for a refused payment isn't known, so any amount and place will do. */
private val REFUSED_AMOUNT = words("\\b([A-Z]{3})\\s*$AMOUNT")
private val REFUSED_PLACE = words("(?:Location\\s*:|\\bat\\b)\\s*(.+?)(?:,|\\.(?:\\s|$)|\\s+on\\s|\\s+for\\s|$)")

private val DIGITS = words("(?:account|Ac No|A/C)\\s*:?\\s*[\\dX*]*(\\d{2})(?!\\d)")
private val BALANCE = words("Bal(?:ance)?\\s*:\\s*(?:LKR\\s*)?$AMOUNT")
private val FEE = words("Fee:\\s*$AMOUNT")

/** What HNB writes under most messages. It warns about codes, so it would look like a code itself. */
private val FOOTER = words("(Protect from scams|\\*?\\s*DO NOT SHARE).*$")
/** Codes, adverts and payments that are still to come. */
private val NOT_A_PAYMENT = words("\\botp\\b|one.?time|will be|due on")
private val REFUSED = words("declined|insufficient|unsuccessful|not successful|rejected|\\bfailed\\b")
private val CASH = words("\\batm\\b|\\bcdm\\b|\\bcrm\\b|cash (withdrawal|deposit)")
private val INTEREST = words("\\bint\\.? ?pd\\b|\\binterest\\b")

private val DAY = Regex("(?<!\\d)(\\d{1,2})[./-](\\d{1,2}|[A-Za-z]{3})[./-](\\d{4}|\\d{2})(?!\\d)")
private val CLOCK = words("(\\d{1,2}):(\\d{2})(?::\\d{2})?\\s*([AP]M)?")
private val MONTHS = listOf("jan", "feb", "mar", "apr", "may", "jun", "jul", "aug", "sep", "oct", "nov", "dec")

/** What a message tells of the user's money, or null for every other kind of message. [received] fills in a missing date. */
fun readBankMessage(whole: String, received: LocalDate): BankMessage? {
    val text = whole.replace(Regex("\\s+"), " ").replace(FOOTER, "")
    if (NOT_A_PAYMENT.containsMatchIn(text)) return null
    val isRefused = REFUSED.containsMatchIn(text)
    var isMoneyIn = false
    var movement = Movement.CARD
    val (place, currency, amount) = ATM.find(text)?.destructured?.let { (amount, currency, place) ->
        movement = Movement.CASH
        Triple(place, currency, amount)
    }
        ?: CARD.find(text)?.destructured?.let { (place, amount, currency) -> Triple(place, currency, amount) }
        ?: CREDIT_CARD.find(text)?.destructured?.let { (place, currency, amount) -> Triple(place, currency, amount) }
        ?: ACCOUNT.find(text)?.destructured?.let { (currency, amount, direction, reason) ->
            isMoneyIn = direction.equals("credited", ignoreCase = true)
            movement = when {
                CASH.containsMatchIn(reason) -> Movement.CASH
                isMoneyIn && INTEREST.containsMatchIn(reason) -> Movement.INTEREST
                else -> Movement.TRANSFER
            }
            Triple(tidyReason(reason), currency, amount)
        }
        ?: REFUSED_AMOUNT.find(text)?.takeIf { isRefused }?.destructured?.let { (currency, amount) ->
            Triple(REFUSED_PLACE.find(text)?.groupValues?.get(1).orEmpty(), currency, amount)
        }
        ?: return null
    if (isRefused) movement = Movement.REFUSED
    val isRupees = currency.equals("LKR", ignoreCase = true)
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
    val country = COUNTRY.find(place)?.groupValues?.get(1)?.uppercase()?.takeIf { it in COUNTRIES }
    val name = when (movement) {
        Movement.INTEREST -> "Interest"
        Movement.CASH -> "" // "Some Other Bank" would look like the user's bank
        else -> tidyPlace(if (country == null) place else place.replace(COUNTRY, ""))
    }
    // Without a clock time, two equal payments on one day differ only in the balance that follows.
    val moment = time ?: text.filterNot(Char::isWhitespace).hashCode()
    val account = DIGITS.find(text)?.groupValues?.get(1)
    val direction = when (movement) {
        Movement.CARD -> "out"
        // Both halves of a move between own accounts have the same time and amount.
        else -> "${movement.name.lowercase()} ${account.orEmpty()} ${if (isMoneyIn) "in" else "out"}"
    }
    return BankMessage(
        key = "$date $moment $cents $direction $name", amountCents = if (isRupees) cents else 0, isMoneyIn, name, date, time,
        movement = movement, account = account, balanceCents = BALANCE.find(text)?.groupValues?.get(1)?.let(::centsOf),
        feeCents = if (movement == Movement.CASH) FEE.find(text)?.groupValues?.get(1)?.let(::centsOf) ?: 0 else 0,
        original = if (isRupees) null else "${currency.uppercase()} $amount",
        isAbroad = !isRupees || country != null && country != "LK" && country != "LKA",
    )
}

/** Unlike an amount that is paid, a balance or a fee can be zero. */
private fun centsOf(amount: String): Long = parseCents(amount) ?: 0

private val COUNTRY = words(",\\s*([A-Z]{2,3})\\s*$")
/** With two letters and with three. */
private val COUNTRIES = Locale.getISOCountries().flatMap { listOf(it, runCatching { Locale("", it).isO3Country }.getOrDefault(it)) }.toSet()

private val WAY = words("^\\s*(?:MB|IB|HNB SOLO|SOLO|CEFT|SLIPS)\\s*:\\s*")
private val BILL = words("Bill ?(?:Pmt|Payment|Pay)\\s*/\\s*([^/]+)")

/** "MB BillPmt/Some Company/0771234567/01" is about the company; the number paid for isn't kept. */
private fun tidyReason(reason: String): String =
    (BILL.find(reason)?.groupValues?.get(1)?.replace(words("\\s+and\\s+cdma\\b"), "") ?: reason.replace(WAY, "")).replace(Regex("[\\dX*]{5,}"), " ")

/** "KEELLS SUPER - NUGEGODA LK" reads better as "Keells Super". */
private fun tidyPlace(place: String) = place.substringBefore(" - ").replace(words("\\s+(LKA?|SRI LANKA)$"), "")
    .replace(Regex("\\s+"), " ").trim(' ', ',', '.', '-', '*', '/', ':').lowercase()
    .split(' ').joinToString(" ") { it.replaceFirstChar(Char::uppercase) }.take(40)

private val BANK_WORDS = setOf(
    "ceft", "slips", "lankaqr", "transfer", "transfers", "trf", "tfr", "fund", "funds", "mobile", "online", "internet", "web", "banking", "bank", "payment", "payments",
    "pay", "payee", "bill", "pos", "card", "debit", "credit", "other", "others", "cash", "cheque", "deposit", "txn", "transaction", "ref", "reference", "hnb", "solo", "from", "the", "and", "for",
)

/** Whether the bank only says how it was paid, such as "CEFT Transfer 0042", and not where. */
fun isVague(place: String) = place.lowercase().split(Regex("[^\\p{L}]+")).none { it.length >= 3 && it !in BANK_WORDS }

/** The entry a message is about, when it is already there: typed in, scanned, or added by a routine. */
fun entryFor(message: BankMessage, txns: List<Txn>): Txn? {
    fun daysApart(txn: Txn) = abs(txn.date.toEpochDay() - message.date.toEpochDay())
    val near = txns.filter { (it.category.type == TxnType.INCOME) == message.isMoneyIn && !it.origin.startsWith("sms:") }
        .filter { daysApart(it) <= if (it.isPlanned) 3 else 1 }
    return near.filter { it.amountCents == message.amountCents }.minByOrNull(::daysApart)
        // A subscription in dollars costs a little more or less each month.
        ?: near.filter { it.isPlanned && isSameName(it.note, message.place) && isAbout(message.amountCents, it.amountCents) }.minByOrNull(::daysApart)
}

/** Marks messages whose payment is already an entry. Each entry answers for one message only. */
fun matched(messages: List<BankMessage>, txns: List<Txn>, known: List<BankMessage>): List<BankMessage> {
    val taken = known.mapNotNull { it.entryId }.toSet()
    val open = txns.filter { it.id !in taken }.toMutableList()
    return messages.map { message ->
        if (!message.isPayment) return@map message
        val entry = entryFor(message, open) ?: return@map message
        open -= entry
        message.copy(state = MessageState.ADDED, entryId = entry.id)
    }
}
