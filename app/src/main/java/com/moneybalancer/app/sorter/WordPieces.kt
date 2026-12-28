package com.moneybalancer.app.sorter

import java.text.Normalizer

/** Cuts text into the word pieces the language model was trained on: "kottu" is "ko", "##ttu". */
class WordPieces(vocabulary: List<String>) {
    private val ids = vocabulary.withIndex().associate { it.value to it.index.toLong() }

    fun isWholeWord(word: String) = word in ids

    fun idsOf(text: String): LongArray {
        val plain = Normalizer.normalize(text.lowercase(), Normalizer.Form.NFD).replace(ACCENTS, "")
        val pieces = WORDS.findAll(plain).flatMap { piecesOf(it.value) }.take(MOST_PIECES).toList()
        return (listOf(START) + pieces + END).toLongArray()
    }

    private fun piecesOf(word: String): List<Long> {
        val found = mutableListOf<Long>()
        var from = 0
        while (from < word.length) {
            val prefix = if (from == 0) "" else "##"
            val to = (word.length downTo from + 1).find { prefix + word.substring(from, it) in ids }
                ?: return listOf(UNKNOWN)
            found += ids.getValue(prefix + word.substring(from, to))
            from = to
        }
        return found
    }

    private companion object {
        const val UNKNOWN = 100L
        const val START = 101L
        const val END = 102L
        const val MOST_PIECES = 60
        val ACCENTS = Regex("\\p{Mn}+")
        val WORDS = Regex("[\\p{L}\\p{N}]+|[^\\s\\p{L}\\p{N}]")
    }
}
