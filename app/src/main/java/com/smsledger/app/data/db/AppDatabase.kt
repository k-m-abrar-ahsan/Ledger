package com.smsledger.app.data.db

import android.content.Context
import androidx.room.AutoMigration
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.AutoMigrationSpec
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [
        BankEntity::class,
        CategoryEntity::class,
        TransactionEntity::class,
        UnparsedSmsEntity::class,
        MerchantRuleEntity::class,
        MerchantAliasEntity::class,
        LookupCacheEntity::class,
        TransferRuleEntity::class,
        SubscriptionEntity::class,
        DismissedCandidateEntity::class,
        SafeMarkEntity::class,
    ],
    version = 5,
    exportSchema = true,
    autoMigrations = [
        AutoMigration(from = 1, to = 2),
        AutoMigration(from = 2, to = 3, spec = AppDatabase.CategoryKeysMigration::class),
        AutoMigration(from = 3, to = 4, spec = AppDatabase.SavingsGroupMigration::class),
        AutoMigration(from = 4, to = 5),
    ],
)
abstract class AppDatabase : RoomDatabase() {
    /** Adds categories.systemKey, then tags the existing built-in categories so renaming them is safe. */
    class CategoryKeysMigration : AutoMigrationSpec {
        override fun onPostMigrate(db: SupportSQLiteDatabase) = DefaultCategories.backfillKeys(db)
    }

    /** Adds categories.isSavings and the built-in Savings & Investments category. */
    class SavingsGroupMigration : AutoMigrationSpec {
        override fun onPostMigrate(db: SupportSQLiteDatabase) = DefaultCategories.addSavingsCategory(db)
    }

    abstract fun bankDao(): BankDao
    abstract fun categoryDao(): CategoryDao
    abstract fun transactionDao(): TransactionDao
    abstract fun unparsedDao(): UnparsedDao
    abstract fun ruleDao(): RuleDao

    companion object {
        const val NAME = "smsledger.db"

        val seedCallback = object : Callback() {
            override fun onCreate(db: SupportSQLiteDatabase) {
                DefaultCategories.seed(db)
            }
        }

        fun build(context: Context): AppDatabase =
            Room.databaseBuilder(context, AppDatabase::class.java, NAME)
                .addCallback(seedCallback)
                .build()
    }
}
