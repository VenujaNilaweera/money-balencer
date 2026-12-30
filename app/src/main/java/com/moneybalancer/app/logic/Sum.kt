package com.moneybalancer.app.logic

import java.math.BigDecimal
import java.math.MathContext
import java.math.RoundingMode

/** A number or a sign in a sum. */
sealed interface Part {
    /** [name] is what the number stands for, such as "Bus home"; empty when it was typed. */
    data class Number(val digits: String, val name: String = "") : Part
    data class Sign(val sign: Char) : Part
}

sealed interface Answer {
    data object None : Answer
    data object DividedByZero : Answer
    data class Number(val value: BigDecimal) : Answer
}

private const val MOST_DIGITS = 12
private const val MOST_PARTS = 60
private const val OPERATORS = "+−×÷"
private val EXACT = MathContext(24, RoundingMode.HALF_UP)

/** What is on the calculator's display. Every key gives a new one that makes sense, whatever is pressed. */
data class Sum(val parts: List<Part> = emptyList()) {
    private val last get() = parts.lastOrNull()
    private val open get() = parts.count { it == Part.Sign('(') } - parts.count { it == Part.Sign(')') }
    /** Whether the last part is a value, so that an operator can follow. */
    private val endsWithValue get() = last is Part.Number || last == Part.Sign(')') || last == Part.Sign('%')
    val hasOperator get() = finished().let { done -> done.indices.any { it > 0 && done[it].isOperator } }

    fun press(key: Char): Sum {
        val last = last
        return when {
            parts.size >= MOST_PARTS && !(last is Part.Number && key.isDigit()) -> this
            key.isDigit() -> when {
                last is Part.Number && last.name.isEmpty() -> when {
                    last.digits == "0" -> replaceLast(Part.Number("$key"))
                    last.digits.count { it.isDigit() } >= MOST_DIGITS -> this
                    else -> replaceLast(Part.Number(last.digits + key))
                }
                endsWithValue -> plus(Part.Sign('×'), Part.Number("$key"))
                else -> plus(Part.Number("$key"))
            }
            key == '.' -> when {
                last is Part.Number && last.name.isEmpty() -> if ('.' in last.digits) this else replaceLast(Part.Number(last.digits + "."))
                endsWithValue -> plus(Part.Sign('×'), Part.Number("0."))
                else -> plus(Part.Number("0."))
            }
            key in OPERATORS -> when {
                endsWithValue -> plus(Part.Sign(key))
                // Below zero: allowed where a number may start.
                last == null || last == Part.Sign('(') -> if (key == '−') plus(Part.Sign(key)) else this
                parts.size == 1 || parts[parts.lastIndex - 1] == Part.Sign('(') -> this
                else -> replaceLast(Part.Sign(key))
            }
            key == '%' -> if (endsWithValue && last != Part.Sign('%')) plus(Part.Sign('%')) else this
            key == '(' -> when {
                !endsWithValue -> plus(Part.Sign('('))
                open > 0 -> plus(Part.Sign(')'))
                else -> plus(Part.Sign('×'), Part.Sign('('))
            }
            else -> this
        }
    }

    /** One of the user's own values. After another value it is added to it. */
    fun put(name: String, cents: Long): Sum {
        if (parts.size >= MOST_PARTS) return this
        val number = Part.Number(centsToInput(cents), name.filterNot { it in "{}\n" })
        return if (endsWithValue) plus(Part.Sign('+'), number) else plus(number)
    }

    /** Everything so far, [times] times: 45 + 60 becomes (45 + 60) × 30. */
    fun times(times: Int): Sum {
        val whole = finished()
        if (whole.isEmpty()) return this
        val needsBrackets = whole.any { it == Part.Sign('+') || it == Part.Sign('−') }
        return Sum((if (needsBrackets) listOf(Part.Sign('(')) + whole + Part.Sign(')') else whole) + Part.Sign('×') + Part.Number("$times"))
    }

    fun back(): Sum {
        val last = last
        return if (last is Part.Number && last.name.isEmpty() && last.digits.length > 1) replaceLast(Part.Number(last.digits.dropLast(1)))
        else Sum(parts.dropLast(1))
    }

    /** Without an operator that waits for its number, and with its brackets closed. */
    private fun finished(): List<Part> {
        val whole = parts.dropLastWhile { it is Part.Sign && (it.isOperator || it.sign == '(') }
        val open = whole.count { it == Part.Sign('(') } - whole.count { it == Part.Sign(')') }
        return whole + List(open) { Part.Sign(')') }
    }

    /** Also while it is still being typed. */
    val answer: Answer get() = finished().let { whole ->
        if (whole.isEmpty()) Answer.None
        else try {
            Answer.Number(Solver(whole).solve())
        } catch (_: ArithmeticException) {
            Answer.DividedByZero
        }
    }

    /** To save it and read it back with [of]: "45{Bus} + 60 × 30". */
    fun toText() = Sum(finished()).parts.joinToString(" ") { part ->
        when (part) {
            is Part.Number -> if (part.name.isEmpty()) part.digits else "${part.digits}{${part.name}}"
            is Part.Sign -> "${part.sign}"
        }
    }

    private fun plus(vararg more: Part) = Sum(parts + more)
    private fun replaceLast(part: Part) = Sum(parts.dropLast(1) + part)

    companion object {
        private val PART = Regex("([0-9.]+)(?:\\{([^}]*)\\})?|([+−×÷%()])")

        fun of(text: String) = Sum(PART.findAll(text).map { found ->
            if (found.groupValues[3].isNotEmpty()) Part.Sign(found.groupValues[3].single())
            else Part.Number(found.groupValues[1], found.groupValues[2])
        }.toList())

        /** To go on calculating with an answer. */
        fun of(value: BigDecimal): Sum {
            val digits = value.abs().setScale(8, RoundingMode.HALF_UP).stripTrailingZeros().toPlainString()
            return Sum(listOfNotNull(if (value.signum() < 0) Part.Sign('−') else null, Part.Number(digits)))
        }
    }
}

private val Part.isOperator get() = this is Part.Sign && sign in OPERATORS

/** Multiplies and divides before it adds, as taught at school. "200 + 10%" is 220, as on every phone. */
private class Solver(private val parts: List<Part>) {
    private var at = 0
    private fun sign() = (parts.getOrNull(at) as? Part.Sign)?.sign
    private fun take(vararg signs: Char): Char? = sign()?.takeIf { it in signs }?.also { at++ }

    fun solve(): BigDecimal {
        var sum = term().value
        while (true) {
            val sign = take('+', '−') ?: return sum
            val next = term()
            val by = if (next.isPercent) sum.multiply(next.value, EXACT) else next.value
            sum = if (sign == '+') sum.add(by, EXACT) else sum.subtract(by, EXACT)
        }
    }

    private class Term(val value: BigDecimal, val isPercent: Boolean)

    private fun term(): Term {
        val isBelowZero = take('−') != null
        var term = factor()
        while (true) {
            val sign = take('×', '÷') ?: break
            val next = factor().value
            term = Term(if (sign == '×') term.value.multiply(next, EXACT) else term.value.divide(next, EXACT), isPercent = false)
        }
        return if (isBelowZero) Term(term.value.negate(), term.isPercent) else term
    }

    private fun factor(): Term {
        val value = if (take('(') != null) solve().also { take(')') } else BigDecimal((parts[at++] as Part.Number).digits.trimEnd('.'))
        return if (take('%') != null) Term(value.movePointLeft(2), isPercent = true) else Term(value, isPercent = false)
    }
}

/** 1,350 or 1,350.5: two decimals at most, and more only for something below one. */
fun formatNumber(value: BigDecimal): String {
    val rounded = (if (value.abs() < BigDecimal.ONE) value.round(MathContext(3, RoundingMode.HALF_UP)).setScale(6, RoundingMode.HALF_UP) else value.setScale(2, RoundingMode.HALF_UP))
        .stripTrailingZeros()
    return (if (rounded.signum() < 0) "−" else "") + groupDigits(rounded.abs().toPlainString())
}

/** Adds the commas to digits as they are typed. */
fun groupDigits(digits: String): String {
    val whole = digits.substringBefore('.').reversed().chunked(3).joinToString(",").reversed()
    return if ('.' in digits) whole + "." + digits.substringAfter('.') else whole
}
