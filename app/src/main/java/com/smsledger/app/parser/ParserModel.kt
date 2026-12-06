package com.smsledger.app.parser

import java.time.ZoneId

enum class Direction { DEBIT, CREDIT }

/** What kind of bank event a message describes. Stored on the transaction for display and later rules. */
enum class TxnKind { CARD_PURCHASE, QR_PAYMENT, CASH_WITHDRAWAL, ACCOUNT_DEBIT, ACCOUNT_CREDIT }

data class ParsedTransaction(
    val direction: Direction,
    val kind: TxnKind,
    val amountMinor: Long,
    val currency: String,
    /** Time stated in the message, or null to fall back to the SMS timestamp. */
    val timestamp: Long?,
    val merchant: String?,
    val accountSuffix: String?,
    val cardSuffix: String?,
    val balanceMinor: Long?,
    /** Looks like money moving between accounts or wallets; confirmed as transfer or not in M4. */
    val transferLike: Boolean,
)

sealed interface ParseResult {
    data class Parsed(val transaction: ParsedTransaction) : ParseResult

    /** Not a transaction (OTP, promotion, notice). Never stored. */
    data object Ignored : ParseResult

    /** Looks like a transaction but no rule matched. Kept on-device for the review queue. */
    data object Unrecognised : ParseResult
}

/**
 * One message template. The regex uses named groups:
 * amount (required), currency, merchant, account, card, date, balance, dir ("debited"/"credited").
 */
data class ParserRule(
    val id: String,
    val regex: Regex,
    val kind: TxnKind,
    /** Fixed direction, or null to read it from the `dir` group. */
    val direction: Direction?,
    val transferLike: (merchant: String?) -> Boolean = { false },
)

/** A bank's parsing profile. Adding a bank or format means adding data here, not changing the engine. */
data class ParserProfile(
    val id: String,
    val senderIds: Set<String>,
    val defaultCurrency: String,
    val zone: ZoneId,
    /** java.time patterns tried in order, case-insensitively, in English. */
    val datePatterns: List<String>,
    val rules: List<ParserRule>,
    /** Messages matching any of these are dropped before rules run. */
    val ignore: List<Regex> = emptyList(),
) {
    fun matchesSender(sender: String) = senderIds.any { it.equals(sender.trim(), ignoreCase = true) }
}
