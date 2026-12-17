package com.alifinance.paymaster.core.common

import java.math.BigDecimal
import java.math.RoundingMode
import java.text.DecimalFormat
import java.text.DecimalFormatSymbols
import java.text.NumberFormat
import java.util.Currency
import java.util.Locale

/**
 * All money is kept as Long minor units. Conversions to and from text go through BigDecimal,
 * so no floating point is ever involved in financial arithmetic.
 */
object Money {
    /** Minor digits for an ISO 4217 code: EGP/USD 2, JPY 0, KWD 3. Unknown codes default to 2. */
    fun fractionDigits(currencyCode: String): Int = runCatching {
        Currency.getInstance(currencyCode).defaultFractionDigits.takeIf { it >= 0 } ?: 2
    }.getOrDefault(2)

    fun toDecimal(minor: Long, currencyCode: String): BigDecimal =
        BigDecimal.valueOf(minor, fractionDigits(currencyCode))

    /**
     * Parses user input such as "1,250.50", "1250,5" or Arabic-Indic digits into minor units.
     * Returns null for empty, invalid, or over-precise input.
     */
    fun parse(input: String, currencyCode: String): Long? {
        val normalized = normalizeDigits(input).trim()
            .replace("\u066C", "") // Arabic thousands separator
            .replace("\u066B", ".") // Arabic decimal separator
            .replace(" ", "")
            .replace("\u00A0", "")
        if (normalized.isEmpty()) return null
        val cleaned = normalizeSeparators(normalized) ?: return null
        val value = cleaned.toBigDecimalOrNull() ?: return null
        val digits = fractionDigits(currencyCode)
        if (value.scale() > digits && value.stripTrailingZeros().scale() > digits) return null
        // BigDecimal.longValueExact exists on every API level; BigInteger.longValueExact needs API 31.
        return runCatching { value.setScale(digits, RoundingMode.UNNECESSARY).movePointRight(digits).longValueExact() }.getOrNull()
    }

    /** Decides which of ',' and '.' is the decimal separator. */
    private fun normalizeSeparators(s: String): String? {
        val lastDot = s.lastIndexOf('.')
        val lastComma = s.lastIndexOf(',')
        val body = when {
            lastDot >= 0 && lastComma >= 0 ->
                if (lastDot > lastComma) s.replace(",", "") else s.replace(".", "").replace(',', '.')
            lastComma >= 0 -> {
                val parts = s.split(',')
                // "1,250" with exactly three trailing digits and one comma reads as a thousands separator.
                if (parts.size == 2 && parts[1].length != 3) s.replace(',', '.') else s.replace(",", "")
            }
            else -> s
        }
        return if (Regex("^-?\\d*\\.?\\d*$").matches(body) && body.any { it.isDigit() }) body else null
    }

    fun normalizeDigits(s: String): String = buildString(s.length) {
        for (ch in s) {
            append(
                when (ch) {
                    in '\u0660'..'\u0669' -> '0' + (ch - '\u0660')
                    in '\u06F0'..'\u06F9' -> '0' + (ch - '\u06F0')
                    else -> ch
                },
            )
        }
    }

    /** Plain editable value without grouping, e.g. 125050 EGP -> "1250.50". */
    fun toInput(minor: Long, currencyCode: String): String =
        toDecimal(minor, currencyCode).toPlainString()

    fun format(minor: Long, currencyCode: String, locale: Locale = Locale.getDefault(), showSign: Boolean = false): String {
        val digits = fractionDigits(currencyCode)
        val nf = NumberFormat.getCurrencyInstance(locale) as DecimalFormat
        runCatching { nf.currency = Currency.getInstance(currencyCode) }
        nf.minimumFractionDigits = digits
        nf.maximumFractionDigits = digits
        val text = nf.format(toDecimal(minor, currencyCode))
        return if (showSign && minor > 0) "+$text" else text
    }

    /** Compact axis label: 1.2K, 3.4M. Uses the currency's own unit, no symbol. */
    fun compact(minor: Long, currencyCode: String, locale: Locale = Locale.getDefault()): String {
        val value = toDecimal(minor, currencyCode)
        val abs = value.abs()
        val df = DecimalFormat("#,##0.#", DecimalFormatSymbols.getInstance(locale))
        return when {
            abs >= BigDecimal(1_000_000) -> df.format(value.divide(BigDecimal(1_000_000))) + "M"
            abs >= BigDecimal(1_000) -> df.format(value.divide(BigDecimal(1_000))) + "K"
            else -> df.format(value)
        }
    }

    /** Integer percentage of part/whole, safe for zero. */
    fun percent(part: Long, whole: Long): Int =
        if (whole <= 0) 0 else BigDecimal(part).multiply(BigDecimal(100)).divide(BigDecimal(whole), 0, RoundingMode.HALF_UP).toInt()

    /** Fraction 0..1 for progress bars (display only). */
    fun progress(part: Long, whole: Long): Float =
        if (whole <= 0) 0f else (part.toDouble() / whole.toDouble()).coerceIn(0.0, 1.0).toFloat()
}
