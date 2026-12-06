package com.smsledger.app.domain

enum class TransactionType { INCOME, EXPENSE, TRANSFER }

enum class TransactionSource { SMS, MANUAL }

/** How far back to import a bank's SMS history when it is first tracked. */
enum class BackfillRange(val months: Int?) {
    MONTHS_3(3), MONTHS_6(6), MONTHS_12(12), ALL(null)
}

enum class BillingCycle(val days: Int) { WEEKLY(7), MONTHLY(30), QUARTERLY(90), YEARLY(365) }

enum class SubscriptionStatus { ACTIVE, PAUSED, POSSIBLY_CANCELLED }

/** What the user said a transfer-like counterparty is (remembered per destination). */
enum class TransferClass { OWN_ACCOUNT, PERSON, OTHER }

enum class UnparsedStatus { PENDING, FIXED, IGNORED }
