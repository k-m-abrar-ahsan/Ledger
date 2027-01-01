package com.smsledger.app.data.db

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import com.smsledger.app.domain.BackfillRange
import com.smsledger.app.domain.BillingCycle
import com.smsledger.app.domain.SubscriptionStatus
import com.smsledger.app.domain.TransactionSource
import com.smsledger.app.domain.TransactionType
import com.smsledger.app.domain.TransferClass
import com.smsledger.app.domain.UnparsedStatus
import com.smsledger.app.parser.TxnKind

@Entity(tableName = "banks", indices = [Index(value = ["senderId"], unique = true)])
data class BankEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    /** SMS sender address exactly as it appears in the inbox. */
    val senderId: String,
    val displayName: String,
    val colorArgb: Int,
    val isTracked: Boolean = true,
    val backfillRange: BackfillRange = BackfillRange.ALL,
    val createdAt: Long = System.currentTimeMillis(),
    /** When the inbox history was last imported; null means it still needs a backfill. */
    @ColumnInfo(defaultValue = "NULL") val lastImportAt: Long? = null,
)

@Entity(tableName = "categories", indices = [Index(value = ["name"], unique = true)])
data class CategoryEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val isLuxury: Boolean = false,
    val colorArgb: Int,
    val iconKey: String,
    val sortOrder: Int = 0,
    /** Savings and investments (DPS, FDR, shares...). Takes precedence over [isLuxury]; see [com.smsledger.app.domain.SpendGroup]. */
    @ColumnInfo(defaultValue = "0") val isSavings: Boolean = false,
    /** Set for built-in categories (see [CategoryKeys]); null for categories the user created. */
    @ColumnInfo(defaultValue = "NULL") val systemKey: String? = null,
)

@Entity(
    tableName = "transactions",
    foreignKeys = [
        ForeignKey(BankEntity::class, ["id"], ["bankId"], onDelete = ForeignKey.CASCADE),
        ForeignKey(CategoryEntity::class, ["id"], ["categoryId"], onDelete = ForeignKey.SET_NULL),
    ],
    indices = [
        Index("bankId"), Index("timestamp"), Index("categoryId"), Index("merchantClean"),
        Index(value = ["smsHash"], unique = true),
    ],
)
data class TransactionEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val bankId: Long,
    val type: TransactionType,
    val amountMinor: Long,
    val currency: String = "BDT",
    val timestamp: Long,
    val merchantRaw: String? = null,
    val merchantClean: String? = null,
    val categoryId: Long? = null,
    val source: TransactionSource,
    /** Hash of (sender, timestamp, body); null for manual entries. Unique so re-imports are idempotent. */
    val smsHash: String? = null,
    val accountSuffix: String? = null,
    val balanceMinor: Long? = null,
    val notes: String? = null,
    val isRecurring: Boolean = false,
    val isRefund: Boolean = false,
    val needsReview: Boolean = false,
    /** Refund -> original charge, or transfer leg -> matching leg in the other bank. */
    val linkedTransactionId: Long? = null,
    /** Message kind from the parser (card purchase, QR, cash withdrawal, account movement). */
    @ColumnInfo(defaultValue = "NULL") val kind: TxnKind? = null,
)

/**
 * A transaction the user has checked and marked safe. Kept apart from [TransactionEntity] so the mark survives
 * SMS rebuilds and manual edits, which replace transaction rows.
 */
@Entity(tableName = "safe_marks")
data class SafeMarkEntity(
    /** The transaction's smsHash, or "manual:<id>" for manual entries (see SAFE_KEY in Daos.kt). */
    @PrimaryKey val txKey: String,
)

/** Bank SMS from a tracked sender that no parser rule matched. Kept on-device for the review queue. */
@Entity(
    tableName = "unparsed_sms",
    foreignKeys = [ForeignKey(BankEntity::class, ["id"], ["bankId"], onDelete = ForeignKey.CASCADE)],
    indices = [Index("bankId"), Index(value = ["smsHash"], unique = true)],
)
data class UnparsedSmsEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val bankId: Long,
    val body: String,
    val timestamp: Long,
    val smsHash: String,
    val status: UnparsedStatus = UnparsedStatus.PENDING,
)

/** User correction: this clean merchant always maps to this category. Highest priority. */
@Entity(
    tableName = "merchant_rules",
    foreignKeys = [ForeignKey(CategoryEntity::class, ["id"], ["categoryId"], onDelete = ForeignKey.CASCADE)],
    indices = [Index(value = ["merchantClean"], unique = true), Index("categoryId")],
)
data class MerchantRuleEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val merchantClean: String,
    val categoryId: Long,
)

/** Raw merchant pattern -> clean display name. User-created aliases override bundled ones. */
@Entity(tableName = "merchant_aliases", indices = [Index(value = ["pattern"], unique = true)])
data class MerchantAliasEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val pattern: String,
    val cleanName: String,
    val isUserDefined: Boolean = true,
)

/** Cached online lookup result per clean merchant; looked up at most once unless refreshed. */
@Entity(
    tableName = "lookup_cache",
    foreignKeys = [ForeignKey(CategoryEntity::class, ["id"], ["categoryId"], onDelete = ForeignKey.SET_NULL)],
    indices = [Index("categoryId")],
)
data class LookupCacheEntity(
    @PrimaryKey val merchantClean: String,
    val categoryId: Long?,
    val provider: String,
    /** Provider type labels only (e.g. "restaurant"), never anything from the SMS. */
    val rawTypes: String?,
    val fetchedAt: Long,
)

/** Remembered answer for a transfer destination (account suffix or counterparty name). */
@Entity(tableName = "transfer_rules", indices = [Index(value = ["counterpartyKey"], unique = true)])
data class TransferRuleEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val counterpartyKey: String,
    val classification: TransferClass,
)

@Entity(
    tableName = "subscriptions",
    foreignKeys = [
        ForeignKey(BankEntity::class, ["id"], ["bankId"], onDelete = ForeignKey.SET_NULL),
        ForeignKey(CategoryEntity::class, ["id"], ["categoryId"], onDelete = ForeignKey.SET_NULL),
    ],
    indices = [Index("bankId"), Index("categoryId"), Index("merchantClean")],
)
data class SubscriptionEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val merchantClean: String?,
    val amountMinor: Long,
    val currency: String = "BDT",
    val cycle: BillingCycle,
    /** Epoch day of the next expected charge. */
    val nextExpectedEpochDay: Long,
    val bankId: Long?,
    val categoryId: Long?,
    val status: SubscriptionStatus = SubscriptionStatus.ACTIVE,
    val trialEndsEpochDay: Long? = null,
    /** Comma-separated days before renewal to remind, e.g. "3,1". */
    val remindDaysBefore: String = "3,1",
    val notes: String? = null,
    val createdAt: Long = System.currentTimeMillis(),
)

/** Subscription candidates the user dismissed; never suggested again. */
@Entity(tableName = "dismissed_subscription_candidates")
data class DismissedCandidateEntity(
    @PrimaryKey val merchantClean: String,
    val dismissedAt: Long = System.currentTimeMillis(),
)
