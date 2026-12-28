package com.moneybalancer.app.logic

private val SMALL = listOf(
    "zero", "one", "two", "three", "four", "five", "six", "seven", "eight", "nine", "ten", "eleven", "twelve",
    "thirteen", "fourteen", "fifteen", "sixteen", "seventeen", "eighteen", "nineteen",
).withIndex().associate { it.value to it.index.toLong() }

private val TENS = listOf("twenty", "thirty", "forty", "fifty", "sixty", "seventy", "eighty", "ninety")
    .withIndex().associate { it.value to (it.index + 2) * 10L }

private val LARGE = mapOf("hundred" to 100L, "thousand" to 1_000L, "lakh" to 100_000L)

/** Turns "bus one hundred and fifty rupees" into "bus 150 rupees". Digits are left as they are. */
fun numberWordsToDigits(text: String): String {
    val words = text.replace(Regex("(?<=\\p{L})-(?=\\p{L})"), " ").split(Regex("\\s+")).filter { it.isNotEmpty() }
    val out = mutableListOf<String>()
    var i = 0
    while (i < words.size) {
        val end = endOfNumber(words, i)
        if (end == i) {
            out += words[i++]
        } else {
            out += valueOf(words.subList(i, end)).toString()
            i = end
        }
    }
    return out.joinToString(" ")
}

private fun isNumberWord(w: String) = w in SMALL || w in TENS || w in LARGE

/** Where the run of number words starting at [start] stops; [start] itself when there is none. */
private fun endOfNumber(words: List<String>, start: Int): Int {
    fun word(i: Int) = words.getOrNull(i)?.lowercase().orEmpty()
    // "a hundred" is a number, "a bun" is not. A figure can also lead: "2 thousand".
    val first = if (word(start) == "a" || word(start).toLongOrNull() != null) {
        if (word(start + 1) in LARGE) start + 1 else return start
    } else start
    var end = first
    while (isNumberWord(word(end)) || (end > first && word(end) == "and" && isNumberWord(word(end + 1)))) end++
    return end
}

private fun valueOf(run: List<String>): Long {
    var total = 0L // finished thousands and lakhs
    var part = 0L // the number being built, below a thousand
    run.map { it.lowercase() }.forEach { w ->
        val small = SMALL[w] ?: TENS[w]
        when {
            w == "and" -> Unit
            w == "a" -> part = 1
            w.toLongOrNull() != null -> part = w.toLong()
            // "one fifty" is said for 150.
            small != null -> part = if (part in 1..9 && small >= 10) part * 100 + small else part + small
            w == "hundred" -> part = maxOf(part, 1) * 100
            else -> {
                total += maxOf(part, 1) * LARGE.getValue(w)
                part = 0
            }
        }
    }
    return total + part
}
