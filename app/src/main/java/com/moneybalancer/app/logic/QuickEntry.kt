package com.moneybalancer.app.logic

import java.time.LocalDate

/** What one typed line says: "bus 50", "350 lunch yesterday", "Rs. 1.5k shoes". */
data class QuickEntry(
    val cents: Long?,
    val note: String,
    /** Null when the line doesn't mention a day. */
    val date: LocalDate?,
)

private val AMOUNT = Regex(
    "(?<![\\p{L}\\d.,/])(rs\\.?\\s*|lkr\\s*)?(\\d{1,3}(?:,\\d{3})+(?:\\.\\d{1,2})?|\\d{1,9}(?:\\.\\d{1,2})?)(k)?(\\s*/[=-]|\\s*(?:rs|lkr|rupees)\\b\\.?)?(?![\\p{L}\\d]|/\\d)",
    RegexOption.IGNORE_CASE,
)
private val YESTERDAY = Regex("\\b(yesterday|yday)\\b", RegexOption.IGNORE_CASE)
/** Words between an amount and what it was for: "50 to campus" is still 50 rupees. */
private val JOINING = setOf("to", "from", "at", "for", "with", "in", "on", "and", "by", "the")

/** The start of a spoken sentence: "I spent 50 on the bus" is noted as "bus". */
private val LEAD_IN = Regex(
    "^(?:(?:i\\s+)?(?:spent|paid|bought)\\s+)?(?:(?:for|on)\\s+)?(?:the\\s+)?", RegexOption.IGNORE_CASE,
)
private val TODAY = Regex("\\btoday\\b", RegexOption.IGNORE_CASE)

fun parseQuickEntry(line: String, today: LocalDate): QuickEntry {
    val date = when {
        YESTERDAY.containsMatchIn(line) -> today.minusDays(1)
        TODAY.containsMatchIn(line) -> today
        else -> null
    }
    val text = line.replace(YESTERDAY, " ").replace(TODAY, " ")
    val amount = pickAmount(text, AMOUNT.findAll(text).toList())
    val note = if (amount == null) text else text.removeRange(amount.range)
    return QuickEntry(
        cents = amount?.let(::centsOf),
        note = note.replace(Regex("\\s+"), " ").trim(' ', '-', ',', ':', '=').replace(LEAD_IN, ""),
        date = date,
    )
}

/** With several numbers, such as "bus 138 50" or "100 for 2 buns", decides which one is the money. */
private fun pickAmount(text: String, found: List<MatchResult>): MatchResult? {
    fun marked(m: MatchResult) = m.groupValues[1].isNotEmpty() || m.groupValues[4].isNotEmpty()
    fun countsSomething(m: MatchResult) =
        text.substring(m.range.last + 1).trimStart().takeWhile { it.isLetter() }.lowercase()
            .let { it.isNotEmpty() && it !in JOINING }
    val usable = found.filter { centsOf(it) != null }
    return usable.lastOrNull(::marked)
        ?: usable.lastOrNull()?.takeUnless(::countsSomething)
        ?: usable.firstOrNull()
}

private fun centsOf(m: MatchResult): Long? {
    val cents = parseCents(m.groupValues[2]) ?: return null
    return (if (m.groupValues[3].isEmpty()) cents else cents * 1000).takeIf { it <= MAX_CENTS }
}
