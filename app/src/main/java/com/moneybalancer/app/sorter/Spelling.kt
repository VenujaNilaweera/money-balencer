package com.moneybalancer.app.sorter

import kotlin.math.abs

/** Corrects one-letter slips toward words the app knows, such as "luch" and "startng balance". */
class Spelling(notes: Collection<String>, private val isEnglishWord: (String) -> Boolean) {
    private val timesUsed = notes.flatMap(::wordsIn).groupingBy { it }.eachCount()

    fun correct(text: String): String = WORD.replace(text.lowercase()) { match ->
        val word = match.value
        if (word in timesUsed || isEnglishWord(word)) return@replace word
        timesUsed.keys.filter { isLikelySlip(word, it) }
            .maxWithOrNull(compareBy({ it[0] == word[0] }, { timesUsed[it] }))
            ?: word
    }
}

private val WORD = Regex("\\p{L}+")

internal fun wordsIn(text: String): List<String> = WORD.findAll(text.lowercase()).map { it.value }.toList()

/** Short words have many neighbours, so there only a dropped, doubled or swapped letter counts. */
private fun isLikelySlip(typed: String, known: String): Boolean = when {
    typed.length < 3 || known.length < 3 || !isOneSlipApart(typed, known) -> false
    typed.length >= 5 -> true
    typed.length < known.length -> true
    typed.length > known.length -> typed.zipWithNext().any { (a, b) -> a == b }
    else -> typed.toList().sorted() == known.toList().sorted()
}

/** True for one wrong, missing, extra or swapped letter. */
internal fun isOneSlipApart(a: String, b: String): Boolean {
    if (a == b || abs(a.length - b.length) > 1) return false
    val start = a.commonPrefixWith(b).length
    val restA = a.substring(start)
    val restB = b.substring(start)
    return when {
        restA.length > restB.length -> restA.drop(1) == restB
        restA.length < restB.length -> restA == restB.drop(1)
        restA.drop(1) == restB.drop(1) -> true
        else -> restA.length >= 2 && restA[0] == restB[1] && restA[1] == restB[0] && restA.drop(2) == restB.drop(2)
    }
}
