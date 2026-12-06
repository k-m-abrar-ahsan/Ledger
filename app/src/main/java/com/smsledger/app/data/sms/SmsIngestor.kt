package com.smsledger.app.data.sms

import androidx.room.withTransaction
import com.smsledger.app.data.db.AppDatabase
import com.smsledger.app.data.db.BankEntity
import com.smsledger.app.data.db.TransactionEntity
import com.smsledger.app.data.db.UnparsedSmsEntity
import com.smsledger.app.data.repo.Categorizer
import com.smsledger.app.domain.MerchantNormalizer
import com.smsledger.app.domain.TransactionSource
import com.smsledger.app.domain.TransactionType
import com.smsledger.app.parser.Direction
import com.smsledger.app.parser.ParseResult
import com.smsledger.app.parser.ParserProfiles
import com.smsledger.app.parser.SmsParser
import java.security.MessageDigest
import javax.inject.Inject
import javax.inject.Singleton

data class IngestStats(val added: Int = 0, val duplicates: Int = 0, val unparsed: Int = 0, val ignored: Int = 0) {
    operator fun plus(o: IngestStats) = IngestStats(added + o.added, duplicates + o.duplicates, unparsed + o.unparsed, ignored + o.ignored)
}

/**
 * Parses messages from one tracked bank, categorises them and stores the results.
 * Idempotent thanks to the SMS hash.
 */
@Singleton
class SmsIngestor @Inject constructor(
    private val db: AppDatabase,
    private val categorizer: Categorizer,
) {

    suspend fun ingest(bank: BankEntity, messages: List<RawSms>): IngestStats {
        if (messages.isEmpty()) return IngestStats()
        val profile = ParserProfiles.forSender(bank.senderId)
        val ctx = categorizer.context()
        val transactions = ArrayList<TransactionEntity>()
        val unparsed = ArrayList<UnparsedSmsEntity>()
        var ignored = 0

        for (sms in messages) {
            val hash = smsHash(sms)
            when (val result = SmsParser.parse(profile, sms.body)) {
                is ParseResult.Parsed -> {
                    val p = result.transaction
                    transactions += ctx.apply(
                        TransactionEntity(
                            bankId = bank.id,
                            type = if (p.direction == Direction.CREDIT) TransactionType.INCOME else TransactionType.EXPENSE,
                            amountMinor = p.amountMinor,
                            currency = p.currency,
                            timestamp = p.timestamp ?: sms.timestamp,
                            merchantRaw = p.merchant,
                            merchantClean = MerchantNormalizer.normalize(p.merchant),
                            source = TransactionSource.SMS,
                            smsHash = hash,
                            accountSuffix = p.accountSuffix ?: p.cardSuffix,
                            balanceMinor = p.balanceMinor,
                            needsReview = p.transferLike,
                            kind = p.kind,
                        ),
                    )
                }
                ParseResult.Unrecognised -> unparsed += UnparsedSmsEntity(bankId = bank.id, body = sms.body, timestamp = sms.timestamp, smsHash = hash)
                ParseResult.Ignored -> ignored++
            }
        }

        return db.withTransaction {
            val ids = db.transactionDao().insertIgnoringDuplicates(transactions)
            if (transactions.isNotEmpty()) db.unparsedDao().deleteByHashes(transactions.mapNotNull { it.smsHash })
            val uIds = db.unparsedDao().insertIgnoringDuplicates(unparsed)
            val added = ids.count { it > 0 }
            IngestStats(
                added = added,
                duplicates = (ids.size - added) + uIds.count { it <= 0 },
                unparsed = uIds.count { it > 0 },
                ignored = ignored,
            )
        }
    }

    companion object {
        fun smsHash(sms: RawSms): String {
            val digest = MessageDigest.getInstance("SHA-256").digest("${sms.sender}|${sms.timestamp}|${sms.body}".toByteArray())
            return digest.joinToString("") { "%02x".format(it) }
        }
    }
}
