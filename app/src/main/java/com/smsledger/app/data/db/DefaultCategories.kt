package com.smsledger.app.data.db

import android.content.ContentValues
import android.database.sqlite.SQLiteDatabase
import androidx.sqlite.db.SupportSQLiteDatabase
import com.smsledger.app.domain.CategoryKeys

/**
 * Categories seeded on first database creation. All are user-editable later.
 * Luxury defaults follow the spec: on for dining out, entertainment and travel; off for essentials.
 * Savings & Investments is its own group (DPS, FDR, savings certificates, shares).
 */
object DefaultCategories {
    private const val SAVINGS_NAME = "Savings & Investments"
    private val SAVINGS_COLOR = 0xFF3B82F6.toInt()

    data class Seed(val key: String, val name: String, val isLuxury: Boolean, val color: Int, val icon: String, val isSavings: Boolean = false)

    val all: List<Seed> = listOf(
        Seed(CategoryKeys.FOOD, "Food & Dining", true, 0xFFE57373.toInt(), "restaurant"),
        Seed(CategoryKeys.GROCERIES, "Groceries", false, 0xFF81C784.toInt(), "local_grocery_store"),
        Seed(CategoryKeys.TRANSPORT, "Transport", false, 0xFF64B5F6.toInt(), "directions_car"),
        Seed(CategoryKeys.SHOPPING, "Shopping", false, 0xFFBA68C8.toInt(), "shopping_bag"),
        Seed(CategoryKeys.BILLS, "Bills & Utilities", false, 0xFFFFB74D.toInt(), "receipt"),
        Seed(CategoryKeys.RENT, "Rent", false, 0xFFA1887F.toInt(), "home"),
        Seed(CategoryKeys.HEALTH, "Health", false, 0xFF4DB6AC.toInt(), "medical_services"),
        Seed(CategoryKeys.EDUCATION, "Education", false, 0xFF7986CB.toInt(), "school"),
        Seed(CategoryKeys.ENTERTAINMENT, "Entertainment", true, 0xFFF06292.toInt(), "movie"),
        Seed(CategoryKeys.SUBSCRIPTIONS, "Subscriptions", false, 0xFF9575CD.toInt(), "autorenew"),
        Seed(CategoryKeys.TRAVEL, "Travel", true, 0xFF4FC3F7.toInt(), "flight"),
        Seed(CategoryKeys.CASH, "Cash Withdrawal", false, 0xFF90A4AE.toInt(), "atm"),
        Seed(CategoryKeys.FEES, "Fees & Charges", false, 0xFFFF8A65.toInt(), "request_quote"),
        Seed(CategoryKeys.INCOME, "Income", false, 0xFF66BB6A.toInt(), "payments"),
        Seed(CategoryKeys.TRANSFERS, "Transfers", false, 0xFF78909C.toInt(), "swap_horiz"),
        Seed(CategoryKeys.SAVINGS, SAVINGS_NAME, false, SAVINGS_COLOR, "savings", isSavings = true),
        Seed(CategoryKeys.OTHER, "Other", false, 0xFFBDBDBD.toInt(), "category"),
    )

    fun seed(db: SupportSQLiteDatabase) {
        all.forEachIndexed { i, s ->
            val values = ContentValues().apply {
                put("name", s.name)
                put("isLuxury", if (s.isLuxury) 1 else 0)
                put("isSavings", if (s.isSavings) 1 else 0)
                put("colorArgb", s.color)
                put("iconKey", s.icon)
                put("sortOrder", i)
                put("systemKey", s.key)
            }
            db.insert("categories", SQLiteDatabase.CONFLICT_IGNORE, values)
        }
    }

    /**
     * v3 -> v4: add the built-in Savings & Investments category. If the user already made one with that name,
     * adopt it instead of creating a duplicate.
     */
    fun addSavingsCategory(db: SupportSQLiteDatabase) {
        db.execSQL(
            "UPDATE categories SET systemKey = ?, isSavings = 1 WHERE name = ? COLLATE NOCASE AND systemKey IS NULL",
            arrayOf<Any>(CategoryKeys.SAVINGS, SAVINGS_NAME),
        )
        db.execSQL(
            """
            INSERT INTO categories (name, isLuxury, isSavings, colorArgb, iconKey, sortOrder, systemKey)
            SELECT ?, 0, 1, ?, 'savings', (SELECT COALESCE(MAX(sortOrder), 0) + 1 FROM categories), ?
            WHERE NOT EXISTS (SELECT 1 FROM categories WHERE systemKey = ?)
            """.trimIndent(),
            arrayOf<Any>(SAVINGS_NAME, SAVINGS_COLOR, CategoryKeys.SAVINGS, CategoryKeys.SAVINGS),
        )
    }

    /** v2 -> v3: tag existing built-in categories with their key, matched by the original name. */
    fun backfillKeys(db: SupportSQLiteDatabase) {
        all.forEach { s -> db.execSQL("UPDATE categories SET systemKey = ? WHERE name = ?", arrayOf<Any>(s.key, s.name)) }
    }
}
