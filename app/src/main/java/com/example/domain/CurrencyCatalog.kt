package com.example.domain

import java.text.DecimalFormat
import java.text.DecimalFormatSymbols
import java.util.Locale
import kotlin.math.pow
import kotlin.math.roundToLong

data class CurrencyInfo(
    val code: String,
    val symbol: String,
    val name: String,
    val decimalDigits: Int,
    val usdPerUnit: Double
)

object CurrencyCatalog {
    val supported: List<CurrencyInfo> = listOf(
        CurrencyInfo("USD", "$", "US Dollar", 2, 1.0),
        CurrencyInfo("EUR", "€", "Euro", 2, 1.085),
        CurrencyInfo("GBP", "£", "British Pound", 2, 1.275),
        CurrencyInfo("JPY", "¥", "Japanese Yen", 0, 0.0067),
        CurrencyInfo("CAD", "CA$", "Canadian Dollar", 2, 0.725),
        CurrencyInfo("AUD", "A$", "Australian Dollar", 2, 0.655),
        CurrencyInfo("CHF", "CHF", "Swiss Franc", 2, 1.135),
        CurrencyInfo("KRW", "₩", "South Korean Won", 0, 0.00074),
        CurrencyInfo("THB", "฿", "Thai Baht", 2, 0.029),
        CurrencyInfo("SGD", "S$", "Singapore Dollar", 2, 0.748),
        CurrencyInfo("MXN", "MX$", "Mexican Peso", 2, 0.052),
        CurrencyInfo("INR", "₹", "Indian Rupee", 2, 0.0118),
        CurrencyInfo("VND", "₫", "Vietnamese Dong", 0, 0.0000395),
        CurrencyInfo("NZD", "NZ$", "New Zealand Dollar", 2, 0.595),
        CurrencyInfo("NOK", "kr", "Norwegian Krone", 2, 0.092),
        CurrencyInfo("SEK", "kr", "Swedish Krona", 2, 0.094),
        CurrencyInfo("BRL", "R$", "Brazilian Real", 2, 0.175),
        CurrencyInfo("TRY", "₺", "Turkish Lira", 2, 0.029),
        CurrencyInfo("IDR", "Rp", "Indonesian Rupiah", 0, 0.000063),
        CurrencyInfo("AED", "AED", "UAE Dirham", 2, 0.2723)
    )

    private val byCode: Map<String, CurrencyInfo> = supported.associateBy { it.code }

    fun getOrDefault(code: String): CurrencyInfo =
        byCode[code.uppercase(Locale.US)] ?: CurrencyInfo(
            code = code.uppercase(Locale.US).ifBlank { "USD" },
            symbol = code.uppercase(Locale.US).ifBlank { "$" },
            name = code.uppercase(Locale.US),
            decimalDigits = 2,
            usdPerUnit = 1.0
        )

    /**
     * Returns the exchange rate to convert 1 major unit of [fromCode] into [toCode].
     * Uses [customRates] (keyed by [fromCode] -> rate to trip base [toCode]) when present.
     */
    fun getRateToBase(
        fromCode: String,
        toCode: String,
        customRates: Map<String, Double> = emptyMap()
    ): Double {
        val from = fromCode.uppercase(Locale.US)
        val to = toCode.uppercase(Locale.US)
        if (from == to) return 1.0
        customRates[from]?.takeIf { it > 0.0 }?.let { return it }
        val fromUsd = getOrDefault(from).usdPerUnit
        val toUsd = getOrDefault(to).usdPerUnit
        if (toUsd <= 0.0) return 1.0
        return (fromUsd / toUsd)
    }

    fun convertMinorToBaseMinor(
        amountMinor: Long,
        fromCode: String,
        toCode: String,
        rateToBase: Double
    ): Long {
        if (amountMinor <= 0L) return 0L
        val fromDigits = getOrDefault(fromCode).decimalDigits
        val toDigits = getOrDefault(toCode).decimalDigits
        if (fromCode.equals(toCode, ignoreCase = true) && rateToBase == 1.0) {
            return amountMinor
        }
        val majorFrom = amountMinor.toDouble() / 10.0.pow(fromDigits)
        val majorTo = majorFrom * rateToBase
        return (majorTo * 10.0.pow(toDigits)).roundToLong().coerceAtLeast(0L)
    }

    fun parseMajorToMinor(input: String, currencyCode: String): Long? {
        val cleaned = input.trim().replace(",", "")
        if (cleaned.isEmpty()) return null
        val value = cleaned.toDoubleOrNull() ?: return null
        if (value <= 0.0 || value.isNaN() || value.isInfinite()) return null
        val digits = getOrDefault(currencyCode).decimalDigits
        return (value * 10.0.pow(digits)).roundToLong()
    }

    fun minorToEditableMajor(minor: Long, currencyCode: String): String {
        val digits = getOrDefault(currencyCode).decimalDigits
        if (digits == 0) return minor.toString()
        val major = minor.toDouble() / 10.0.pow(digits)
        return String.format(Locale.US, "%.${digits}f", major)
    }

    fun formatMinor(
        minor: Long,
        currencyCode: String,
        includeSign: Boolean = false
    ): String {
        val info = getOrDefault(currencyCode)
        val isNegative = minor < 0L
        val absMinor = kotlin.math.abs(minor)
        val major = absMinor.toDouble() / 10.0.pow(info.decimalDigits)
        val symbols = DecimalFormatSymbols(Locale.US)
        val pattern = if (info.decimalDigits == 0) "#,##0" else "#,##0.${"0".repeat(info.decimalDigits)}"
        val formatted = DecimalFormat(pattern, symbols).format(major)
        val prefix = when {
            isNegative -> "-"
            includeSign && minor > 0L -> "+"
            else -> ""
        }
        val needsSpace = info.symbol.length > 1 && info.symbol.all { it.isLetter() }
        return if (needsSpace) "$prefix${info.symbol} $formatted" else "$prefix${info.symbol}$formatted"
    }

    fun formatRate(rate: Double): String {
        return when {
            rate >= 100.0 -> String.format(Locale.US, "%.2f", rate)
            rate >= 1.0 -> String.format(Locale.US, "%.4f", rate)
            rate >= 0.01 -> String.format(Locale.US, "%.4f", rate)
            else -> String.format(Locale.US, "%.6f", rate)
        }
    }
}
