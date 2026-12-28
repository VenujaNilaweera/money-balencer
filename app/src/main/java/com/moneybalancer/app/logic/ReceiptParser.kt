package com.moneybalancer.app.logic

import java.io.Serializable
import java.time.DateTimeException
import java.time.LocalDate
import java.time.LocalTime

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
    val date: LocalDate?,
    val time: LocalTime?,
    val shop: String?,
    val allText: String,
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

private class Amount(val cents: Long, val line: String, val isTotal: Boolean)

private const val TOTAL = "t[o0]ta[l1i]"
private val IC = RegexOption.IGNORE_CASE

/** Labels of the amount to pay: "NET TOTAL", "Bill Amount", "Total Due", "Balance due", "Net 2,110.00". */
private val STRONG_TOTAL = Regex(
    "\\b(net+|grand|bill|invoice|final)\\s*($TOTAL|amount|payable)|$TOTAL\\s*(due|amount|payable)|" +
        "(amount|balance)\\s*(due|payable|to be paid)|^\\W*net\\W+((rs|lkr)\\W*)?\\d",
    IC,
)
private val PLAIN_TOTAL = Regex("\\b$TOTAL\\b", IC)
/** Rows that look like a total but aren't: "Sub Total", "Gross Total", "Total Items", "CASH 3,000.00". */
private val NOT_THE_TOTAL = Regex(
    "sub\\s*-?\\s*$TOTAL|$TOTAL\\s*(no|number|items?|qty|quantity|pcs|discounts?|savings?|saved|points|tax|vat)\\b|" +
        "^\\W*cash\\b|\\b(gross|(?<!be )paid|change|balance(?!\\s*(due|payable|to be paid))|tender(ed)?|discount|savings?|points|card\\s*no)\\b",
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

private fun findTotal(rows: List<String>): Amount? {
    fun labelled(label: Regex): List<Amount> = rows.mapIndexedNotNull { i, row ->
        if (!label.containsMatchIn(row) || NOT_THE_TOTAL.containsMatchIn(row)) return@mapIndexedNotNull null
        moneyIn(row)?.let { return@mapIndexedNotNull Amount(it.first, row, true) }
        // The figure may be printed alone underneath its label.
        val next = rows.getOrNull(i + 1)?.takeIf { !HAS_LETTERS.containsMatchIn(it) }
        next?.let(::moneyIn)?.let { Amount(it.first, "$row $next", true) }
    }

    // The amount to pay is printed below the amounts before discount, so the last one counts.
    return labelled(STRONG_TOTAL).lastOrNull()
        ?: labelled(PLAIN_TOTAL).maxByOrNull { it.cents }
        ?: rows.filterNot { NOT_THE_TOTAL.containsMatchIn(it) }
            .mapNotNull { row -> moneyIn(row)?.takeIf { it.second }?.let { Amount(it.first, row, false) } }
            .maxByOrNull { it.cents }
}

private val IGNORED_DATES = Regex("\\b(exp|expiry|expires|mfg|mfd|valid|warranty)\\b", IC)
private val YEAR_FIRST = Regex("(?<!\\d)(20\\d{2})\\s?[-/.]\\s?(\\d{1,2})\\s?[-/.]\\s?(\\d{1,2})(?!\\d)")
private val DAY_FIRST = Regex("(?<!\\d)(\\d{1,2})\\s?[-/.]\\s?(\\d{1,2})\\s?[-/.]\\s?(20\\d{2}|\\d{2})(?!\\d)")
private const val MONTH = "(jan|feb|mar|apr|may|jun|jul|aug|sep|oct|nov|dec)[a-z]*"
private val DAY_MONTH_NAME = Regex("(?<!\\d)(\\d{1,2})(?:st|nd|rd|th)?[\\s/-]*$MONTH[\\s,./-]*(20\\d{2}|\\d{2})(?!\\d)", IC)
private val MONTH_NAME_DAY = Regex("\\b$MONTH[\\s.]*(\\d{1,2})(?:st|nd|rd|th)?[\\s,]+(20\\d{2})(?!\\d)", IC)

internal fun findDate(row: String, today: LocalDate): LocalDate? {
    fun date(year: String, month: Int, day: Int): LocalDate? = try {
        LocalDate.of(if (year.length == 2) 2000 + year.toInt() else year.toInt(), month, day)
            .takeIf { it <= today && it > today.minusYears(5) }
    } catch (_: DateTimeException) {
        null
    }
    fun monthNumber(name: String) =
        listOf("jan", "feb", "mar", "apr", "may", "jun", "jul", "aug", "sep", "oct", "nov", "dec")
            .indexOf(name.lowercase().take(3)) + 1

    YEAR_FIRST.find(row)?.destructured?.let { (y, m, d) ->
        date(y, m.toInt(), d.toInt())?.let { return it }
    }
    DAY_FIRST.find(row)?.destructured?.let { (a, b, y) ->
        // Sri Lankan bills put the day first; try month first only when that can't be right.
        (date(y, b.toInt(), a.toInt()) ?: date(y, a.toInt(), b.toInt()))?.let { return it }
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
private val CLOCK_12 = Regex("(?<!\\d)(1[0-2]|0?[1-9])\\s?[:.]\\s?([0-5]\\d)(?:\\s?[:.]\\s?[0-5]\\d)?\\s*([ap])\\.?\\s?m\\b", IC)
private val CLOCK_24 = Regex("(?<![\\d:])([01]?\\d|2[0-3])\\s?:\\s?([0-5]\\d)(?!\\d)")

internal fun findTime(row: String): LocalTime? {
    CLOCK_12.find(row)?.destructured?.let { (h, m, half) ->
        return LocalTime.of(h.toInt() % 12 + if (half.lowercase() == "p") 12 else 0, m.toInt())
    }
    return CLOCK_24.find(row)?.destructured?.let { (h, m) -> LocalTime.of(h.toInt(), m.toInt()) }
}

private val NOT_A_SHOP = Regex(
    "invoice|receipt|\\bbill\\b|\\btel\\b|phone|hotline|welcome|\\bdate\\b|\\btime\\b|\\bvat\\b|\\breg\\b|www|@|cashier|" +
        "\\bno\\W*\\d|\\b(bill|inv|ref|tax|reg)\\W*no\\b|customer|\\bcopy\\b|thank",
    IC,
)

/** "LANKA I0C": a zero inside a word is a misread letter. */
private val ZERO_FOR_O = Regex("(?<=\\p{L})0|0(?=\\p{L})")

private fun findShop(rows: List<String>): String? = rows.take(6)
    .map { it.trim(' ', '*', '-', '=', '.', '_', '#') }
    .firstOrNull { row ->
        row.count { it.isLetter() } >= 3 &&
            row.count { it.isLetter() || it == ' ' } >= row.length * 0.6 &&
            !NOT_A_SHOP.containsMatchIn(row)
    }
    ?.replace(ZERO_FOR_O, "O")
    ?.let { row ->
        if (row.any { it.isLowerCase() }) row
        else row.lowercase().split(' ').joinToString(" ") { w -> w.replaceFirstChar(Char::uppercase) }
    }
    ?.take(40)
