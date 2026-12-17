package com.zenith.app.data.util

import java.math.RoundingMode
import kotlin.math.abs
import kotlin.math.floor

enum class NumberFormatStyle(val label: String, val example: String) {
    INDIAN("Indian (1,00,000)", "1,00,000"),
    INTERNATIONAL("International (100,000)", "100,000");

    companion object {
        fun fromName(raw: String?): NumberFormatStyle {
            return entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: INTERNATIONAL
        }
    }
}

/**
 * Formats monetary amounts cleanly in either Indian Lakh/Crore grouping (`1,00,000`)
 * or standard International grouping (`100,000`), and maps Zenith currency symbols to ISO codes.
 */
object AmountFormatter {

    fun formatNumber(
        amount: Double,
        decimalPlaces: Int = 0,
        style: NumberFormatStyle = NumberFormatStyle.INTERNATIONAL
    ): String {
        val safeVal = if (amount.isNaN() || amount.isInfinite()) 0.0 else abs(amount)
        val clampedDecimals = decimalPlaces.coerceIn(0, 2)
        val (intPart, fracPart) = splitFixedParts(safeVal, clampedDecimals)

        val groupedInt = when (style) {
            NumberFormatStyle.INTERNATIONAL -> groupInternational(intPart)
            NumberFormatStyle.INDIAN -> groupIndian(intPart)
        }
        return if (amount < 0.0) "-$groupedInt$fracPart" else "$groupedInt$fracPart"
    }

    private fun splitFixedParts(safeVal: Double, decimals: Int): Pair<String, String> {
        if (safeVal < 1_000_000_000_000.0) {
            if (decimals == 0 && safeVal == floor(safeVal)) {
                return safeVal.toLong().toString() to ""
            }
            if (decimals == 1) {
                val scaled = safeVal * 10.0
                if (scaled == floor(scaled)) {
                    val v = scaled.toLong()
                    return (v / 10L).toString() to ".${v % 10L}"
                }
            } else if (decimals == 2) {
                val scaled = safeVal * 100.0
                if (scaled == floor(scaled)) {
                    val v = scaled.toLong()
                    val cents = (v % 100L).toInt()
                    val frac = if (cents < 10) ".0$cents" else ".$cents"
                    return (v / 100L).toString() to frac
                }
            }
        }
        val rawFixed = safeVal.toBigDecimal()
            .setScale(decimals, RoundingMode.HALF_UP)
            .toPlainString()
        val dotIdx = rawFixed.indexOf('.')
        return if (dotIdx >= 0) {
            rawFixed.substring(0, dotIdx) to rawFixed.substring(dotIdx)
        } else {
            rawFixed to ""
        }
    }

    fun formatCurrency(
        amount: Double,
        currencySymbol: String,
        decimalPlaces: Int = 0,
        style: NumberFormatStyle = NumberFormatStyle.INTERNATIONAL,
        prefixPositive: String = ""
    ): String {
        val formatted = formatNumber(abs(amount), decimalPlaces, style)
        val sign = when {
            amount < 0 -> "-"
            prefixPositive.isNotEmpty() -> prefixPositive
            else -> ""
        }
        return "$sign$currencySymbol$formatted"
    }

    fun currencyCodeForSymbol(symbol: String): String {
        return when (symbol.trim()) {
            "₹" -> "INR"
            "€" -> "EUR"
            "£" -> "GBP"
            "¥" -> "JPY"
            else -> "USD"
        }
    }

    private fun groupInternational(intDigits: String): String {
        if (intDigits.length <= 3) return intDigits
        val sb = StringBuilder(intDigits.length + intDigits.length / 3)
        var count = 0
        for (i in intDigits.length - 1 downTo 0) {
            if (count > 0 && count % 3 == 0) {
                sb.append(',')
            }
            sb.append(intDigits[i])
            count++
        }
        return sb.reverse().toString()
    }

    private fun groupIndian(intDigits: String): String {
        if (intDigits.length <= 3) return intDigits
        val lastThree = intDigits.takeLast(3)
        val prefix = intDigits.dropLast(3)
        val sb = StringBuilder(prefix.length + prefix.length / 2 + 4)
        sb.append(lastThree.reversed()).append(',')
        var count = 0
        for (i in prefix.length - 1 downTo 0) {
            if (count > 0 && count % 2 == 0) {
                sb.append(',')
            }
            sb.append(prefix[i])
            count++
        }
        return sb.reverse().toString()
    }
}
