package com.moneybalancer.app.logic

import java.io.Serializable
import java.time.DateTimeException
import java.time.LocalDate
import java.time.temporal.ChronoUnit.DAYS
import kotlin.math.abs

/** What a screenshot of a Koko buy says. Anything not found is null. The user checks it before it is saved. */
data class KokoShot(
    val shop: String?,
    val totalCents: Long?,
    /** The dates of the three rounds, or null when the picture shows none. */
    val days: List<LocalDate>?,
) : Serializable {
    val isEmpty get() = totalCents == null && days == null
}

private val IC = RegexOption.IGNORE_CASE
private val PARTS = Regex("inst[ao]l?l?ments?|pay in 3|3 (?:interest.free )?(?:payments|parts)", IC)
private val KOKO = Regex("\\bk[o0]k[o0]\\b", IC)

/** Whether a picture shows a Koko plan. A shop's bill that was only paid with Koko has no later dates on it. */
fun showsKoko(pieces: List<TextPiece>, today: LocalDate): Boolean {
    val text = toRows(pieces).joinToString("\n")
    if (!KOKO.containsMatchIn(text) && !PARTS.containsMatchIn(text)) return false
    val days = daysIn(text, today)
    return days.any { it > today } || PARTS.containsMatchIn(text) && days.isNotEmpty()
}

/**
 * Finds the shop, the full price and the three dates. Koko's screens may change, so this doesn't look
 * for places on the screen but for what is always true: three equal parts, thirty days apart.
 */
fun readKoko(pieces: List<TextPiece>, today: LocalDate): KokoShot {
    val rows = toRows(pieces)
    return KokoShot(shopIn(pieces), totalIn(rows), roundDays(rows, today))
}

// Amounts

private val MONEY = Regex("(?:(rs\\.?|lkr)\\s*)?(?<![\\d.,])(\\d{1,3}(?:,\\d{3})+(?:\\.\\d{2})?|\\d+\\.\\d{2}|\\d{3,7})(?![\\d,]|\\.\\d|\\s*%)", IC)
private val OF_PART = Regex("inst[ao]l?l?ments?|\\bdue\\b|pay now|today|next|upcoming|\\bpaid\\b|[1-3](?:st|nd|rd)\\b|[1-3]\\s*(?:/|of)\\s*3|x\\s*3|3\\s*x|month", IC)
private val OF_WHOLE = Regex("total|order (?:amount|value)|purchase (?:amount|value)|full (?:price|amount)|bill", IC)
/** What Koko lets someone spend is not what this buy costs. */
private val NOT_OF_BUY = Regex("\\b(?:limit|available|balance|(?:late )?fees?|rewards?|saved|off)\\b", IC)
/** Parts are rounded, so three of them can miss the whole by a few cents, or by a rupee or two. */
private const val ROUNDING = 3_00L

private class Money(val cents: Long, val row: String)

private fun totalIn(rows: List<String>): Long? {
    val all = rows.flatMapIndexed { i, row ->
        // A label often stands on the line above its amount.
        val near = if (MONEY.replace(row, "").any { it.isLetter() }) row else "${rows.getOrElse(i - 1) { "" }} $row"
        MONEY.findAll(withoutDays(row)).mapNotNull { m ->
            // A bare number is an order number as likely as money.
            val isMoney = m.groupValues[1].isNotEmpty() || '.' in m.groupValues[2] || ',' in m.groupValues[2]
            parseCents(m.groupValues[2])?.takeIf { isMoney && it > 0 }?.let { Money(it, near) }
        }
    }.filterNot { NOT_OF_BUY.containsMatchIn(it.row) }
    fun isThirdOf(part: Money, whole: Money) = abs(part.cents * 3 - whole.cents) <= ROUNDING
    // A price together with its third can hardly be a coincidence.
    all.filter { whole -> all.any { isThirdOf(it, whole) } }.maxByOrNull { it.cents }?.let { return it.cents }
    // Otherwise the parts are added up, as one of them may be a cent smaller.
    val parts = all.map { it.cents }.let { list -> list.firstNotNullOfOrNull { a -> list.filter { abs(it - a) <= 2 }.takeIf { it.size >= 3 } } }
    val part = all.groupBy { it.cents }.filter { it.value.size >= 2 }.keys.maxOrNull()
        ?: all.firstOrNull { OF_PART.containsMatchIn(it.row) && !OF_WHOLE.containsMatchIn(it.row) }?.cents
    val whole = all.filter { OF_WHOLE.containsMatchIn(it.row) }.maxOfOrNull { it.cents }
    return whole ?: parts?.take(3)?.sum() ?: part?.let { it * 3 } ?: all.maxOfOrNull { it.cents }
}

// Dates

private const val NAMES = "jan|feb|mar|apr|may|jun|jul|aug|sep|oct|nov|dec"
private val MONTH_NAMES = NAMES.split('|')
private val DAY_FIRST = Regex("(?<!\\d)(\\d{1,2})(?:st|nd|rd|th)?[\\s,.-]*($NAMES)[a-z]*[\\s,.'-]*(20\\d{2})?(?!\\d)", IC)
private val MONTH_FIRST = Regex("\\b($NAMES)[a-z]*[\\s,.-]*(\\d{1,2})(?:st|nd|rd|th)?(?!\\d)(?:[\\s,.'-]*(20\\d{2}))?", IC)
private val YEAR_FIRST = Regex("(?<!\\d)(20\\d{2})[-/.](\\d{1,2})[-/.](\\d{1,2})(?!\\d)")
private val NUMBERS = Regex("(?<!\\d)(\\d{1,2})[-/.](\\d{1,2})[-/.](20\\d{2}|\\d{2})(?!\\d)")
private val IN_DAYS = Regex("\\bin (\\d{1,2}) days?\\b", IC)
private val TODAY = Regex("\\btoday\\b|\\bpay now\\b", IC)

private fun withoutDays(row: String) =
    listOf(DAY_FIRST, MONTH_FIRST, YEAR_FIRST, NUMBERS, IN_DAYS).fold(row) { text, kind -> kind.replace(text, " ") }

/** Every date in the text, in the order it is written. */
private fun daysIn(text: String, today: LocalDate): List<LocalDate> = text.lines().flatMap { daysInLine(it, today) }

private fun daysInLine(text: String, today: LocalDate): List<LocalDate> {
    fun day(year: String, month: Int, day: String): LocalDate? = try {
        if (year.isEmpty()) {
            // Without a year, the nearest one is meant.
            (-1L..1L).map { LocalDate.of(today.year, month, day.toInt()).plusYears(it) }.minBy { abs(DAYS.between(today, it)) }
        } else {
            LocalDate.of(if (year.length == 2) 2000 + year.toInt() else year.toInt(), month, day.toInt())
        }
    } catch (_: DateTimeException) {
        null
    }
    fun month(name: String) = MONTH_NAMES.indexOf(name.lowercase()) + 1
    val found = sortedMapOf<Int, LocalDate>()
    var rest = text
    // Each kind takes its dates out of the text, so none is read twice in another way.
    fun take(kind: Regex, read: (List<String>) -> LocalDate?) {
        rest = kind.replace(rest) { m ->
            read(m.groupValues.drop(1))?.takeIf { abs(DAYS.between(today, it)) < 200 }?.let { found[m.range.first] = it }
            " ".repeat(m.value.length)
        }
    }
    take(YEAR_FIRST) { (y, m, d) -> day(y, m.toInt(), d) }
    take(NUMBERS) { (d, m, y) -> day(y, m.toInt(), d) }
    // "Dec 10 Jan 9" also holds "10 Jan". A line keeps to one way of writing, the one it starts with.
    fun takeDayFirst() = take(DAY_FIRST) { (d, m, y) -> day(y, month(m), d) }
    fun takeMonthFirst() = take(MONTH_FIRST) { (m, d, y) -> day(y, month(m), d) }
    fun start(kind: Regex) = kind.find(rest)?.range?.first ?: Int.MAX_VALUE
    if (start(MONTH_FIRST) < start(DAY_FIRST)) { takeMonthFirst(); takeDayFirst() } else { takeDayFirst(); takeMonthFirst() }
    take(IN_DAYS) { (n) -> today.plusDays(n.toLong()) }
    take(TODAY) { today }
    return found.values.toList()
}

private val WHICH = Regex("\\b([1-3])\\s*(?:/|of)\\s*3\\b|\\b([1-3])(?:st|nd|rd)\\b(?!\\s*(?:$NAMES))", IC)

private fun roundDays(rows: List<String>, today: LocalDate): List<LocalDate>? {
    val days = daysIn(rows.joinToString("\n"), today).distinct().sorted()
    if (days.isEmpty()) return null
    // A round can be put off by up to two weeks, so the gaps aren't always thirty days.
    fun isNext(a: LocalDate, b: LocalDate) = DAYS.between(a, b) in 14..46
    for (a in days) for (b in days) if (isNext(a, b)) for (c in days) if (isNext(b, c)) return listOf(a, b, c)
    fun from(day: LocalDate, round: Int) = (1..3).map { day.plusDays((it - round) * KOKO_DAYS) }
    // "2 of 3" next to a date says which round it is.
    rows.forEachIndexed { i, row ->
        val round = WHICH.find(row)?.let { m -> m.groupValues.drop(1).first { it.isNotEmpty() }.toInt() } ?: return@forEachIndexed
        val day = daysIn(row, today).firstOrNull() ?: rows.getOrNull(i + 1)?.let { daysIn(it, today).firstOrNull() }
        if (day != null) return from(day, round)
    }
    for (a in days) for (b in days) if (isNext(a, b)) {
        return if (a <= today) listOf(a, b, b.plusDays(KOKO_DAYS)) else listOf(a.minusDays(KOKO_DAYS), a, b)
    }
    val first = days.lastOrNull { it <= today }
    return if (first != null) from(first, 1) else from(days.first(), if (DAYS.between(today, days.first()) <= KOKO_DAYS) 2 else 3)
}

// The shop

private val SHOP_LABEL = Regex("^(?:store|shop|merchant|paid to|purchased? (?:at|from)|bought (?:at|from)|from)\\b[\\s:]*(.*)", IC)
private val NOT_A_SHOP = Regex(
    "k[o0]k[o0]|inst[ao]l?l?ment|payment|\\bpaid\\b|\\bpay\\b|\\bdue\\b|order|total|upcoming|purchase|detail|amount|summary|schedule|status|" +
        "completed|pending|active|\\bcard\\b|visa|master|history|home|profile|today|next|\\blimit|balance|available|success|thank|help|back|\\bview\\b|" +
        "\\bfee|interest|\\bdays?\\b|round|reschedule|receipt|download|\\bdone\\b|\\b(?:lkr|rs)\\b|\\b(?:lte|vo ?lte|[45]g|am|pm|kb/s)\\b",
    IC,
)

private fun shopIn(pieces: List<TextPiece>): String? {
    val lines = pieces.sortedBy { it.middle }
    fun canBeName(text: String) = text.count { it.isLetter() } >= 3 && !NOT_A_SHOP.containsMatchIn(text) && withoutDays(text) == text
    fun tidy(text: String) = text.trim(' ', ':', '-', '|', '>', '.').take(40).ifBlank { null }
    lines.forEach { line ->
        val named = SHOP_LABEL.find(line.text.trim())?.groupValues?.get(1) ?: return@forEach
        if (canBeName(named)) return tidy(named)
        if (named.isBlank()) {
            // Beside the label, or else under it.
            val near = lines.filter { it !== line && canBeName(it.text) }
            (near.find { abs(it.middle - line.middle) < line.height * 0.6f } ?: near.find { it.top >= line.middle && it.top - line.bottom < line.height * 2.5f })
                ?.let { return tidy(it.text) }
        }
    }
    // The name of the shop is the largest thing on the page that isn't a label or an amount.
    return lines.filter { canBeName(it.text) }.maxByOrNull { it.height }?.let { tidy(it.text) }
}
