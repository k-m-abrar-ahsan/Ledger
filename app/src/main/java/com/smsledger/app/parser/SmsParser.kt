package com.smsledger.app.parser

import java.math.BigDecimal
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.time.format.DateTimeFormatterBuilder
import java.util.Locale

/** Runs a [ParserProfile] against a message body. Pure and side-effect free. */
object SmsParser {
    /** Security messages are never stored, whichever bank sent them. */
    private val sensitive = Regex("""(?i)\b(OTP|one[- ]time (pass(word|code)?|PIN)|verification code|password|PIN)\b""")

    /** A currency amount plus a money-movement word: worth keeping for review if no rule matched. */
    private val currencyAmount = Regex("""(?i)(BDT|Tk\.?|৳)\s*[\d,]+(\.\d+)?""")
    private val movementWord = Regex("""(?i)\b(debited|credited|txn|transaction|withdrawal|withdrawn|WD|purchase|payment|paid|received|transfer(red)?|deposit(ed)?|refund(ed)?|reversal|reversed)\b""")

    private val formatterCache = HashMap<String, DateTimeFormatter>()

    fun parse(profile: ParserProfile?, body: String): ParseResult {
        val text = body.trim()
        if (profile != null) {
            if (profile.ignore.any { it.containsMatchIn(text) }) return ParseResult.Ignored
            // Rules first: some banks append "never share your PIN" to real transaction messages.
            // A parsed transaction keeps only structured fields, never the body.
            for (rule in profile.rules) {
                val m = rule.regex.find(text) ?: continue
                return toParsed(profile, rule, m)?.let { ParseResult.Parsed(it) } ?: continue
            }
        }
        // Unmatched messages may be stored for review, so anything security-related is dropped here.
        if (sensitive.containsMatchIn(text)) return ParseResult.Ignored
        return if (currencyAmount.containsMatchIn(text) && movementWord.containsMatchIn(text)) {
            ParseResult.Unrecognised
        } else {
            ParseResult.Ignored
        }
    }

    private fun toParsed(profile: ParserProfile, rule: ParserRule, m: MatchResult): ParsedTransaction? {
        fun g(name: String): String? = runCatching { m.groups[name]?.value }.getOrNull()?.trim()?.takeIf { it.isNotEmpty() }

        val amount = g("amount")?.let { parseAmountMinor(it) } ?: return null
        val direction = rule.direction ?: when (g("dir")?.lowercase()) {
            "debited" -> Direction.DEBIT
            "credited" -> Direction.CREDIT
            else -> return null
        }
        val merchant = g("merchant")?.let { cleanMerchant(it) }
        val kind = when (rule.kind) {
            TxnKind.ACCOUNT_DEBIT, TxnKind.ACCOUNT_CREDIT ->
                if (direction == Direction.DEBIT) TxnKind.ACCOUNT_DEBIT else TxnKind.ACCOUNT_CREDIT
            else -> rule.kind
        }
        return ParsedTransaction(
            direction = direction,
            kind = kind,
            amountMinor = amount,
            currency = g("currency")?.let { normaliseCurrency(it) } ?: profile.defaultCurrency,
            timestamp = g("date")?.let { parseDate(profile, it) },
            merchant = merchant,
            accountSuffix = g("account")?.let { digitSuffix(it) },
            cardSuffix = g("card")?.let { digitSuffix(it) },
            // "Dr" before a balance means the account is overdrawn.
            balanceMinor = g("balance")?.let { parseAmountMinor(it) }?.let { if (g("baldir").equals("Dr", ignoreCase = true)) -it else it },
            transferLike = rule.transferLike(merchant),
        )
    }

    /**
     * Parses "1,23,456.78", "37097.02", "1500", "1.234,56" into minor units.
     * Thousands separators are dropped; the last separator followed by 1–2 digits is the decimal point.
     */
    fun parseAmountMinor(raw: String): Long? {
        val s = raw.trim().trimEnd('.', ',')
        if (s.isEmpty() || s.any { !it.isDigit() && it != ',' && it != '.' }) return null
        val lastSep = s.indexOfLast { it == ',' || it == '.' }
        val decimals = if (lastSep >= 0) s.length - lastSep - 1 else 0
        val normalised = if (lastSep >= 0 && decimals in 1..2) {
            s.substring(0, lastSep).filter { it.isDigit() } + "." + s.substring(lastSep + 1)
        } else {
            s.filter { it.isDigit() }
        }
        return runCatching { BigDecimal(normalised).movePointRight(2).setScale(0, java.math.RoundingMode.HALF_UP).longValueExact() }.getOrNull()
    }

    fun parseDate(profile: ParserProfile, raw: String): Long? {
        val text = raw.trim().replace(Regex("\\s+"), " ")
        for (pattern in profile.datePatterns) {
            val formatter = formatterCache.getOrPut(pattern) {
                DateTimeFormatterBuilder().parseCaseInsensitive().appendPattern(pattern).toFormatter(Locale.ENGLISH)
            }
            val parsed = runCatching { LocalDateTime.parse(text, formatter) }.getOrNull() ?: continue
            return parsed.atZone(profile.zone).toInstant().toEpochMilli()
        }
        return null
    }

    /** Last (up to 4) digits of an account, card or phone token, e.g. "123**4567" -> "4567". Full numbers are never kept. */
    fun digitSuffix(token: String): String? = Regex("""(\d+)\D*$""").find(token)?.groupValues?.get(1)?.takeLast(4)

    /** Light tidy-up only; full merchant cleaning and aliases arrive with categorisation. */
    fun cleanMerchant(raw: String): String? =
        raw.replace(Regex("\\s+"), " ").trim().trim('.', '>', '-', ',', ' ').takeIf { it.isNotEmpty() }

    private fun normaliseCurrency(raw: String): String = when (raw.trim().trimEnd('.').uppercase()) {
        "TK", "TAKA", "৳" -> "BDT"
        else -> raw.trim().uppercase()
    }
}
