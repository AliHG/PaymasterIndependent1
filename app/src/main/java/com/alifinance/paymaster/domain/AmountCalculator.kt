package com.alifinance.paymaster.domain

import java.math.BigDecimal
import java.math.MathContext
import java.math.RoundingMode

/**
 * Evaluates what the amount keypad builds: decimal numbers joined by + − × ÷, with the usual
 * precedence (× and ÷ before + and −). Exact decimal arithmetic; division keeps 12 digits.
 * Returns null for anything that is not a complete expression, or for division by zero.
 */
object AmountCalculator {
    const val PLUS = '+'
    const val MINUS = '−'
    const val TIMES = '×'
    const val DIVIDE = '÷'
    val operators = setOf(PLUS, MINUS, TIMES, DIVIDE)

    fun evaluate(expression: String): BigDecimal? {
        val tokens = tokenize(expression.replace(',', '.').replace('٫', '.').replace(" ", "")) ?: return null
        if (tokens.isEmpty() || tokens.size % 2 == 0) return null
        // First pass: × and ÷.
        val terms = mutableListOf<BigDecimal>()
        val adds = mutableListOf<Char>()
        var acc = tokens[0] as BigDecimal
        var i = 1
        while (i < tokens.size) {
            val op = tokens[i] as Char
            val n = tokens[i + 1] as BigDecimal
            when (op) {
                TIMES -> acc = acc.multiply(n)
                DIVIDE -> {
                    if (n.signum() == 0) return null
                    acc = acc.divide(n, MathContext(34, RoundingMode.HALF_UP)).setScale(12, RoundingMode.HALF_UP).stripTrailingZeros()
                }
                else -> { terms += acc; adds += op; acc = n }
            }
            i += 2
        }
        terms += acc
        var result = terms[0]
        adds.forEachIndexed { k, op -> result = if (op == PLUS) result.add(terms[k + 1]) else result.subtract(terms[k + 1]) }
        return result.stripTrailingZeros()
    }

    /** True when the text has an operator after its first character, i.e. needs evaluating. */
    fun isExpression(text: String): Boolean = text.drop(1).any { it in operators }

    /** Applies one keypad key to the current text and returns the new text. */
    fun press(text: String, key: Char): String = when {
        key == '.' -> {
            val current = text.takeLastWhile { it !in operators }
            when {
                current.contains('.') -> text
                current.isEmpty() -> text + "0."
                else -> "$text."
            }
        }
        key in operators -> when {
            text.isEmpty() -> if (key == MINUS) text else text
            text.last() in operators -> text.dropLast(1) + key
            text.last() == '.' -> text.dropLast(1) + key
            else -> text + key
        }
        key.isDigit() -> {
            val current = text.takeLastWhile { it !in operators }
            if (current == "0") text.dropLast(1) + key else text + key
        }
        else -> text
    }

    fun backspace(text: String): String = text.dropLast(1)

    /** Plain number text for [value], without exponent notation. */
    fun format(value: BigDecimal): String = value.stripTrailingZeros().toPlainString()

    private fun tokenize(s: String): List<Any>? {
        val out = mutableListOf<Any>()
        val num = StringBuilder()
        fun flush(): Boolean {
            if (num.isEmpty()) return false
            out += num.toString().toBigDecimalOrNull() ?: return false
            num.clear()
            return true
        }
        for ((idx, c) in s.withIndex()) {
            when {
                c.isDigit() || c == '.' -> num.append(c)
                c == '-' && idx == 0 -> num.append(c)
                c in operators || c == '-' || c == '*' || c == '/' -> {
                    if (!flush()) return null
                    out += when (c) { '-' -> MINUS; '*' -> TIMES; '/' -> DIVIDE; else -> c }
                }
                else -> return null
            }
        }
        if (!flush()) return null
        return out
    }
}
