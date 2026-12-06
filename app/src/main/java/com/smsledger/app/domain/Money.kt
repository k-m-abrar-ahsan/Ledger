package com.smsledger.app.domain

import kotlin.math.abs

/**
 * Amounts are stored as Long minor units (poisha for BDT) to avoid floating point error.
 */
object Money {
    private val symbols = mapOf("BDT" to "৳", "USD" to "$", "EUR" to "€", "GBP" to "£", "INR" to "₹")

    /**
     * Formats with South Asian grouping for BDT/INR (1,23,45,678.00) and western grouping otherwise.
     */
    fun format(minor: Long, currency: String = "BDT"): String {
        val sign = if (minor < 0) "-" else ""
        val absMinor = abs(minor)
        val whole = (absMinor / 100).toString()
        val fraction = (absMinor % 100).toString().padStart(2, '0')
        val grouped = if (currency == "BDT" || currency == "INR") groupSouthAsian(whole) else groupWestern(whole)
        val symbol = symbols[currency] ?: "$currency "
        return "$sign$symbol$grouped.$fraction"
    }

    /** Like [format] but drops ".00" for whole amounts: ৳10,993 instead of ৳10,993.00. */
    fun formatCompact(minor: Long, currency: String = "BDT"): String {
        val full = format(minor, currency)
        return if (minor % 100 == 0L) full.removeSuffix(".00") else full
    }

    /**
     * Parses what a person types ("1,250", "৳ 99.5", "1200.75") into minor units.
     * Returns null for empty, negative or malformed input, or more than two decimals.
     */
    fun parse(text: String): Long? {
        val cleaned = text.trim().removePrefix("৳").replace(",", "").replace(" ", "")
        if (!Regex("""\d{1,13}(\.\d{0,2})?|\.\d{1,2}""").matches(cleaned)) return null
        val parts = cleaned.split(".")
        val whole = parts[0].ifEmpty { "0" }.toLong()
        val fraction = parts.getOrNull(1).orEmpty().padEnd(2, '0').toLong()
        return whole * 100 + fraction
    }

    private fun groupWestern(digits: String): String =
        digits.reversed().chunked(3).joinToString(",").reversed()

    private fun groupSouthAsian(digits: String): String {
        if (digits.length <= 3) return digits
        val last3 = digits.takeLast(3)
        val rest = digits.dropLast(3)
        val restGrouped = rest.reversed().chunked(2).joinToString(",").reversed()
        return "$restGrouped,$last3"
    }
}
