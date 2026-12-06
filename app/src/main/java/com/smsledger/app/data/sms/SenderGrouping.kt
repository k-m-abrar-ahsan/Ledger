package com.smsledger.app.data.sms

import com.smsledger.app.domain.SenderSummary

/** One inbox row as read from the SMS provider. Never persisted. */
data class InboxRow(val address: String?, val body: String?, val timestamp: Long)

/** Pure helpers for turning inbox rows into a sender list. Kept free of Android types for unit tests. */
object SenderGrouping {
    private const val SAMPLE_MAX = 90

    /**
     * Groups rows by sender address. Rows must arrive newest first so the sample line
     * is the latest message. Only the sample body of each sender is kept in memory.
     */
    fun group(rows: Sequence<InboxRow>): List<SenderSummary> {
        data class Acc(var count: Int, val sample: String, val last: Long)

        // Banks sometimes send under differently capitalised ids ("PUBALI BANK" and "Pubali Bank"); treat them as one sender.
        val bySender = LinkedHashMap<String, Acc>()
        val displayName = HashMap<String, String>()
        for (row in rows) {
            val address = row.address?.trim().orEmpty()
            if (address.isEmpty()) continue
            val key = address.uppercase()
            val acc = bySender[key]
            if (acc == null) {
                bySender[key] = Acc(1, sampleLine(row.body), row.timestamp)
                displayName[key] = address
            } else {
                acc.count++
            }
        }
        return bySender.map { (key, acc) -> SenderSummary(displayName.getValue(key), acc.count, acc.sample, acc.last) }
            .sortedWith(compareByDescending<SenderSummary> { it.messageCount }.thenBy { it.address.lowercase() })
    }

    fun sampleLine(body: String?): String {
        val oneLine = body.orEmpty().replace(Regex("\\s+"), " ").trim()
        return if (oneLine.length <= SAMPLE_MAX) oneLine else oneLine.take(SAMPLE_MAX - 1) + "…"
    }

    /**
     * True for senders that look like a personal phone number rather than a bank sender ID
     * (alphanumeric names such as "BRAC BANK", or short codes such as "16216").
     */
    fun isLikelyPersonalNumber(address: String): Boolean {
        val compact = address.filterNot { it == ' ' || it == '-' }
        val digits = compact.removePrefix("+")
        return digits.isNotEmpty() && digits.all { it.isDigit() } && digits.length >= 10
    }
}
