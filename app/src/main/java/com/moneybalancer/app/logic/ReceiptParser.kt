package com.moneybalancer.app.logic

import com.moneybalancer.app.model.Category
import java.io.Serializable
import java.time.DateTimeException
import java.time.LocalDate
import java.time.LocalTime
import kotlin.math.abs

/** One piece of text found in a photo, with its place in the picture. */
data class TextPiece(val text: String, val left: Float, val top: Float, val right: Float, val bottom: Float) {
    val middle get() = (top + bottom) / 2
    val height get() = bottom - top
}

/** What could be read from a bill. Anything not found is null. Serializable, to outlive a restart. */
data class Receipt(
    val cents: Long?,
    /** The printed line the amount came from. */
    val amountLine: String?,
    /** False when no "total" was found and the amount is only the largest one on the bill. */
    val amountIsTotal: Boolean,
    /** False for a whole number such as "3150", which is often handwriting and easily misread. */
    val amountHasCents: Boolean,
    val date: LocalDate?,
    val time: LocalTime?,
    val shop: String?,
    val allText: String,
    /** What the entry is called, such as "Lunch at Lagoon View". Filled in by [named]. */
    val title: String = shop.orEmpty(),
    val category: Category? = null,
) : Serializable

/** "09:5O": a letter O inside a clock time is a misread zero. */
private val O_FOR_ZERO = Regex("(?<=\\d:)[Oo](?=\\d)|(?<=\\d:\\d)[Oo](?![a-zA-Z])")

fun parseReceipt(pieces: List<TextPiece>, today: LocalDate): Receipt {
    val rows = toRows(pieces).map { O_FOR_ZERO.replace(it, "0") }
    val amount = findTotal(rows)
    val dateRow = rows.indexOfFirst { !IGNORED_DATES.containsMatchIn(it) && findDate(it, today) != null }
    return Receipt(
        cents = amount?.cents,
        amountLine = amount?.line,
        amountIsTotal = amount?.isTotal ?: false,
        amountHasCents = amount?.hasCents ?: false,
        date = rows.getOrNull(dateRow)?.let { findDate(it, today) },
        // The time printed with the date is the time of the bill; opening hours may appear elsewhere.
        time = rows.getOrNull(dateRow)?.let(::findTime)
            ?: rows.filter { TIME_WORD.containsMatchIn(it) }.firstNotNullOfOrNull(::findTime)
            ?: rows.getOrNull(dateRow + 1)?.takeIf { dateRow >= 0 }?.let(::findTime),
        shop = findShop(rows),
        allText = rows.joinToString("\n"),
    )
}

/**
 * Joins pieces printed on the same line. Text recognition often returns "TOTAL" and the figure
 * at the far right as separate pieces.
 */
internal fun toRows(pieces: List<TextPiece>): List<String> {
    val rows = mutableListOf<MutableList<TextPiece>>()
    pieces.filter { it.text.isNotBlank() }.sortedBy { it.middle }.forEach { piece ->
        val row = rows.lastOrNull()
        val anchor = row?.first()
        if (anchor != null && piece.middle - anchor.middle < minOf(anchor.height, piece.height) * 0.6f) {
            row += piece
        } else {
            rows += mutableListOf(piece)
        }
    }
    return rows.map { row -> row.sortedBy { it.left }.joinToString(" ") { it.text.trim() } }
}

private class Amount(val cents: Long, val hasCents: Boolean, val line: String, val isTotal: Boolean)

/** Worn print often loses the top of the T. */
private const val TOTAL = "[tl1i][o0]ta[l1i]"
private val IC = RegexOption.IGNORE_CASE

/** Labels of the amount to pay: "NET TOTAL", "Bill Amount", "Total Due", "Balance due", "Net 2,110.00". */
private val STRONG_TOTAL = Regex(
    "\\b(net+|grand|bill|invoice|final)\\s*($TOTAL|amount|payable)|$TOTAL\\s*(due|amount|payable|rounded|after)|rounded\\s*$TOTAL|" +
        "(amount|balance)\\s*(due|payable|to be paid)|^\\W*net\\W+((rs|lkr)\\W*)?\\d",
    IC,
)
/** Also "TotalRs 4,511.62", read without its space. */
private val PLAIN_TOTAL = Regex("\\b$TOTAL(?=\\b|rs|lkr|\\d)", IC)
/** Card slips and toll tickets: "AMOUNT: LKR: 6,000.00", "RS(LKR) : 400.00". */
private val ONLY_AMOUNT = Regex("^\\W*(amount\\W+((rs|lkr)\\W*)*\\d|rs\\W*lkr\\W+\\d)", IC)
/** Rows that look like a total but aren't: "Sub Total", "Gross Total", "Total Items", "CASH 3,000.00". */
private val NOT_THE_TOTAL = Regex(
    "sub\\s*-?\\s*$TOTAL|$TOTAL\\s*(no|number|items?|qty|quantity|pcs|charges|discounts?|savings?|saved|points|tax|vat)\\b|" +
        "^\\W*((rs|lkr|rm)\\W*)?cash\\b|\\b(gross|(?<!be )paid|change|balance(?!\\s*(due|payable|to be paid))|tender(ed)?|discount|savings?|points|card\\s*no)\\b",
    IC,
)
/** 1,250.00 or 850 or Rs.560/-, but not part of a date, a time, a phone number or "10%". */
private val MONEY = Regex("(?<!\\d)(?<!\\d[.,/:-])(\\d{1,3}(?:,\\d{3})+|\\d{1,9})(?:[.,](\\d{2}))?(?![\\d%:]|[.,/-]\\d|\\s*%)")
private val HAS_LETTERS = Regex("[a-z]{3,}", IC)

/** Scanned digits often come back with stray spaces, such as "1,250 .00". */
private fun tidyNumbers(row: String) = row
    .replace(Regex("(?<=\\d)\\s*([.,])\\s*(?=\\d{2,3}(?!\\d))"), "$1")
    .replace(Regex("(?<=\\d)\\.(?=\\d{3}[.,]\\d{2}(?!\\d))"), ",")

private fun moneyIn(row: String): Pair<Long, Boolean>? {
    val all = MONEY.findAll(tidyNumbers(row)).map {
        val whole = it.groupValues[1].replace(",", "").toLong()
        val fraction = it.groupValues[2]
        (whole * 100 + (fraction.toLongOrNull() ?: 0)) to fraction.isNotEmpty()
    }.filter { it.first in 1..MAX_CENTS }.toList()
    return all.lastOrNull { it.second } ?: all.lastOrNull()
}

private val SUBTOTAL = Regex("sub\\s*-?\\s*$TOTAL", IC)
private val CASH = Regex("^\\W*((rs|lkr|rm)\\W*)?cash\\W*((rs|lkr|rm)\\W*)?\\d", IC)
private val CHANGE = Regex("\\bchange\\b", IC)
private val NOTHING = Regex("(?<![\\d.,])0[.,]00\\b")
/** Shops round the total to whole rupees or so, and print both. */
private const val MOST_ROUNDING = 5_00L

/** Cash given minus change is what was really paid, after any rounding. */
private fun paidInCash(rows: List<String>): Amount? {
    val cash = rows.find { CASH.containsMatchIn(it) } ?: return null
    val change = rows.find { CHANGE.containsMatchIn(it) && it != cash } ?: return null
    val given = moneyIn(cash)?.first ?: return null
    val back = moneyIn(change)?.first ?: if (NOTHING.containsMatchIn(change)) 0 else return null
    return (given - back).takeIf { it > 0 }?.let { Amount(it, true, "$cash, ${change.trim()}", true) }
}

private fun findTotal(rows: List<String>): Amount? {
    fun labelled(label: Regex): List<Amount> = rows.mapIndexedNotNull { i, row ->
        if (!label.containsMatchIn(row) || NOT_THE_TOTAL.containsMatchIn(row)) return@mapIndexedNotNull null
        moneyIn(row)?.let { return@mapIndexedNotNull Amount(it.first, it.second, row, true) }
        // The figure may be printed alone underneath its label.
        val next = rows.getOrNull(i + 1)?.takeIf { !HAS_LETTERS.containsMatchIn(it) }
        next?.let(::moneyIn)?.let { Amount(it.first, it.second, "$row $next", true) }
    }

    val paid = paidInCash(rows)
    // The amount to pay is printed below the amounts before discount, so the last one counts.
    val total = labelled(STRONG_TOTAL).lastOrNull()
        ?: labelled(PLAIN_TOTAL).maxByOrNull { it.cents }
        ?: labelled(ONLY_AMOUNT).lastOrNull()
    if (paid != null && (total == null || paid.cents != total.cents && abs(paid.cents - total.cents) < MOST_ROUNDING)) return paid
    return total
        ?: rows.filter { SUBTOTAL.containsMatchIn(it) }.firstNotNullOfOrNull { row -> moneyIn(row)?.let { Amount(it.first, it.second, row, true) } }
        ?: rows.filterNot { NOT_THE_TOTAL.containsMatchIn(it) }
            .mapNotNull { row -> moneyIn(row)?.takeIf { it.second }?.let { Amount(it.first, true, row, false) } }
            .maxByOrNull { it.cents }
        ?: findHandwritten(rows)
}

/** A number on its own or ending in /=, /- or the k and h those are read as: "8000/=", "800/-". */
private val WRITTEN = Regex("(?<![\\d.,/:-])([1-9]\\d{1,2},?\\d{3}|[1-9]\\d{2,3})(?=\\s|$|[/kh=])", IC)
private val PRINTED_NUMBER = Regex("\\b(tel|no|road|date|vehicle|reg)\\b|\\d{3}\\W?\\d{6,7}|\\d{3}\\s\\d{3}\\s\\d{4}|@", IC)

/** On a bill filled in by hand, the amount usually stands there twice: in its row and as the total. */
private fun findHandwritten(rows: List<String>): Amount? {
    val numbers = rows.filterNot { PRINTED_NUMBER.containsMatchIn(it) }.flatMap { row ->
        WRITTEN.findAll(row).mapNotNull { parseCents(it.groupValues[1]) }.map { Amount(it, false, row, false) }
    }
    val times = numbers.groupingBy { it.cents }.eachCount()
    return numbers.maxWithOrNull(compareBy({ times.getValue(it.cents) }, { it.cents }))
}

private val IGNORED_DATES = Regex("\\b(exp|expiry|expires|mfg|mfd|valid|warranty)\\b", IC)
private val YEAR_FIRST = Regex("(?<!\\d)(20\\d{2})\\s?[-/.]\\s?(\\d{1,2})\\s?[-/.]\\s?(\\d{1,2})(?!\\d)")
private val DAY_FIRST = Regex("(?<!\\d)(\\d{1,2})\\s?[-/.]\\s?(\\d{1,2})\\s?[-/.]\\s?(20\\d{2}|\\d{2})(?!\\d)")
/** "2026 12 23 09:25", and the same with the clock stuck to it: "2026/122312:02:58". */
private val YEAR_FIRST_LOOSE =
    Regex("(?<!\\d)(20\\d{2})[-/. ]{1,3}(\\d{2})[-/. ]{0,3}(\\d{2})(?=[\\sT-]?\\d{1,2}[:.]\\d|\\s*$)")
private const val MONTH = "(jan|feb|mar|apr|may|jun|jul|aug|sep|oct|nov|dec)[a-z]*"
private val DAY_MONTH_NAME = Regex("(?<!\\d)(\\d{1,2})(?:st|nd|rd|th)?[\\s/-]*$MONTH[\\s,./-]*(20\\d{2}|\\d{2})(?!\\d)", IC)
private val MONTH_NAME_DAY = Regex("\\b$MONTH[\\s.]*(\\d{1,2})(?:st|nd|rd|th)?[\\s,]+(20\\d{2})(?!\\d)", IC)

/** Bills are mostly read within days of paying, which settles unclear dates. */
private const val FRESH_DAYS = 45L

private val LOOKS_LIKE_DIGIT = mapOf('b' to '6', 'O' to '0', 'o' to '0', 'l' to '1', 'I' to '1', 'S' to '5', 'B' to '8', 'Z' to '2')

/** "202b 12 23" is 2026: letters among digits are misread digits, unless the word has other letters. */
private fun fixDigits(row: String) = row.split(' ').joinToString(" ") { word ->
    val isNumber = word.count { it.isDigit() } >= 2 && word.all { !it.isLetter() || it in LOOKS_LIKE_DIGIT }
    if (isNumber) word.map { LOOKS_LIKE_DIGIT[it] ?: it }.joinToString("") else word
}

internal fun findDate(line: String, today: LocalDate): LocalDate? {
    val row = fixDigits(line)
    val freshFrom = today.minusDays(FRESH_DAYS)
    fun date(year: String, month: Int, day: Int): LocalDate? = try {
        val printed = LocalDate.of(if (year.length == 2) 2000 + year.toInt() else year.toInt(), month, day)
        // A wrong year with a day from the last weeks is a misread digit, not an old bill.
        val latest = printed.withYear(today.year).let { if (it > today) it.minusYears(1) else it }
        if (latest >= freshFrom) latest else printed.takeIf { it <= today && it > today.minusYears(5) }
    } catch (_: DateTimeException) {
        null
    }
    fun monthNumber(name: String) =
        listOf("jan", "feb", "mar", "apr", "may", "jun", "jul", "aug", "sep", "oct", "nov", "dec")
            .indexOf(name.lowercase().take(3)) + 1

    for (pattern in listOf(YEAR_FIRST, YEAR_FIRST_LOOSE)) {
        pattern.find(row)?.destructured?.let { (y, m, d) -> date(y, m.toInt(), d.toInt())?.let { return it } }
    }
    DAY_FIRST.find(row)?.destructured?.let { (a, b, y) ->
        // Most Sri Lankan bills put the day first, but some tills put the month first.
        val dayFirst = date(y, b.toInt(), a.toInt())
        val monthFirst = date(y, a.toInt(), b.toInt())
        val fresh = listOfNotNull(dayFirst, monthFirst).filter { it >= freshFrom }.maxOrNull()
        (fresh ?: dayFirst ?: monthFirst)?.let { return it }
    }
    DAY_MONTH_NAME.find(row)?.destructured?.let { (d, m, y) ->
        date(y, monthNumber(m), d.toInt())?.let { return it }
    }
    MONTH_NAME_DAY.find(row)?.destructured?.let { (m, d, y) ->
        date(y, monthNumber(m), d.toInt())?.let { return it }
    }
    return null
}

private val TIME_WORD = Regex("\\btime\\b", IC)
// " :1:51 AM" has lost its first digit, so it is no time at all.
private val CLOCK_12 = Regex("(?<!\\d)(?<!\\s:(?=\\d:))(1[0-2]|0?[1-9])\\s?[:.]\\s?([0-5]\\d)(?:\\s?[:.]\\s?[0-5]\\d)?\\s*([ap])\\.?\\s?m\\b", IC)
private val CLOCK_FULL = Regex("(?<!\\d)([01]\\d|2[0-3])[:.]([0-5]\\d)[:.][0-5]\\d(?!\\d)")
/** Stuck to a date: "2026/122312:02:58". */
private val CLOCK_STUCK = Regex("20\\d{2}\\D?\\d{2}\\D?\\d{2}([01]\\d|2[0-3])[:.]([0-5]\\d)")
private val CLOCK_24 = Regex("(?<![\\d:])([01]?\\d|2[0-3])\\s?:\\s?([0-5]\\d)(?!\\d)")

internal fun findTime(line: String): LocalTime? {
    val row = fixDigits(line)
    CLOCK_12.find(row)?.destructured?.let { (h, m, half) ->
        return LocalTime.of(h.toInt() % 12 + if (half.lowercase() == "p") 12 else 0, m.toInt())
    }
    return listOf(CLOCK_STUCK, CLOCK_FULL, CLOCK_24).firstNotNullOfOrNull { it.find(row) }
        ?.destructured?.let { (h, m) -> LocalTime.of(h.toInt(), m.toInt()) }
}

private val NOT_A_SHOP = Regex(
    "invoice|rec[ce]?[ei]?ipt|\\bbill\\b|\\btel\\b|phone|hotline|welcome|\\bdate\\b|\\btime\\b|\\bvat\\b|\\breg\\b|www|@|cashier|" +
        "\\bno\\W*\\d|\\b(bill|inv|ref|tax|reg)\\W*no\\b|customer|\\bcopy\\b|thank|approval|quotation|\\bpaid\\b|\\bdealer\\b|" +
        "property of|\\bmerchant\\b|boc\\s?cards|unstoppable|bankers|\\broad\\b|\\bqty\\b|description",
    IC,
)

/** "LANKA I0C": a zero inside a word is a misread letter. */
private val ZERO_FOR_O = Regex("(?<=\\p{L})0|0(?=\\p{L})")

/** Words that say what kind of place it is, so a line with one is its name. */
private val PLACE = Regex(
    "\\b(restaurants?|hotel|cafe|bakery|bakers|kitchen|pizza|burgers?|filling station|service station|super(market)?|food city|" +
        "stores?|pharmacy|hardware|bookshop|textiles?|salon|hospital|shop|centre|center)\\b", IC,
)

/** Rows of a petrol shed's form, not its name. */
private val FUELS = Regex("petrol \\d|diesel|kerosene", IC)

/** Shops with their own spelling, so one or two misread letters don't end up in the entry. */
private val KNOWN_SHOPS = listOf(
    "Domino's Pizza", "Pizza Hut", "McDonald's", "Burger King", "Keells Super", "Keells", "Cargills Food City", "Arpico Supercentre",
    "Glomark", "Laugfs Supermarket", "Lanka Filling Station", "Sarasavi Bookshop", "Healthguard Pharmacy", "Union Chemists",
)

private fun knownShop(name: String): String? {
    fun bare(text: String) = text.lowercase().filter { it.isLetter() }
    val read = bare(name)
    return KNOWN_SHOPS.find { shop -> bare(shop).let { editDistance(it, read) <= it.length / 6 } }
}

private fun editDistance(a: String, b: String): Int {
    var row = IntArray(b.length + 1) { it }
    for (i in a.indices) {
        val next = IntArray(b.length + 1)
        next[0] = i + 1
        for (j in b.indices) next[j + 1] = minOf(next[j] + 1, row[j + 1] + 1, row[j] + if (a[i] == b[j]) 0 else 1)
        row = next
    }
    return row[b.length]
}

private fun findShop(rows: List<String>): String? {
    val names = rows.take(8).map { it.trim(' ', '*', '-', '=', '.', '_', '#') }.map { row ->
        row.takeIf {
            row.count { it.isLetter() } >= 3 && row.count { it.isDigit() } <= 2 && !FUELS.containsMatchIn(row) && row.count { it.isLetter() || it == ' ' } >= row.length * 0.6 &&
                !NOT_A_SHOP.containsMatchIn(row)
        }
    }
    val place = names.indexOfFirst { it != null && PLACE.containsMatchIn(it) }
    val name = when {
        place < 0 -> names.firstNotNullOfOrNull { it }
        // "SEASIDE Family" above "Restaurant": a long name goes over two lines.
        place > 0 && names[place]!!.trim().none { it == ' ' } && names[place - 1] != null -> "${names[place - 1]} ${names[place]}"
        else -> names[place]
    } ?: return null
    // "Domino's Pizza - Wennappuwa": the branch isn't needed.
    val fixed = ZERO_FOR_O.replace(name.substringBefore(" - "), "O").trim()
    knownShop(fixed)?.let { return it }
    return fixed.split(' ').joinToString(" ") { word ->
        if (fixed.none { it.isLowerCase() } || word.length > 3 && word.none { it.isLowerCase() }) {
            word.lowercase().replaceFirstChar(Char::uppercase)
        } else {
            word
        }
    }.take(40)
}
