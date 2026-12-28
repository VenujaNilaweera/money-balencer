package com.moneybalancer.app.logic

import kotlin.math.abs

const val MAX_CENTS = 99_999_999_999L // Rs. 999,999,999.99

/** Before every amount. The space doesn't break, so "Rs." is never left alone at the end of a line. */
const val RUPEES = "Rs.\u00A0"

/** Rs. 1,250 or Rs. 1,250.50; cents are shown only when there are some. */
fun formatRupees(cents: Long): String {
    val a = abs(cents)
    val whole = (a / 100).toString().reversed().chunked(3).joinToString(",").reversed()
    val fraction = if (a % 100 == 0L) "" else "." + (a % 100).toString().padStart(2, '0')
    return (if (cents < 0) "−" else "") + RUPEES + whole + fraction
}

/** Plain text for editing an amount, such as 1250.50. */
fun centsToInput(cents: Long): String =
    if (cents % 100 == 0L) "${cents / 100}"
    else "${cents / 100}.${(cents % 100).toString().padStart(2, '0')}"

/** Drops thousands commas and spaces; returns null when the rest can't be part of an amount. */
fun cleanAmountInput(text: String): String? {
    val t = text.filterNot { it == ',' || it.isWhitespace() }
    return t.takeIf { it.matches(Regex("[0-9]{0,9}(\\.[0-9]{0,2})?")) }
}

/** Cents for typed text, or null when it isn't an amount above zero. */
fun parseCents(text: String): Long? {
    val t = cleanAmountInput(text) ?: return null
    val whole = t.substringBefore('.').ifEmpty { "0" }.toLong()
    val fraction = t.substringAfter('.', "").padEnd(2, '0').toLong()
    return (whole * 100 + fraction).takeIf { it in 1..MAX_CENTS }
}
