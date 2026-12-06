package com.smsledger.app.domain

data class Bank(
    val id: Long,
    val senderId: String,
    val displayName: String,
    val colorArgb: Int,
    val isTracked: Boolean,
    val backfillRange: BackfillRange,
)

/** A distinct SMS sender found in the inbox, offered to the user during bank selection. */
data class SenderSummary(
    val address: String,
    val messageCount: Int,
    val sampleLine: String,
    val lastTimestamp: Long,
)

data class MonthTotals(val incomeMinor: Long, val expenseMinor: Long, val transferMinor: Long) {
    val netMinor: Long get() = incomeMinor - expenseMinor

    companion object {
        val ZERO = MonthTotals(0, 0, 0)
    }
}
