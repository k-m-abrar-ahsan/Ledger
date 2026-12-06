package com.smsledger.app.domain

/**
 * Stable keys for the built-in categories. The app's own logic (merchant table, transfers, cash, income)
 * refers to categories by key, so the user can rename any of them freely.
 */
object CategoryKeys {
    const val FOOD = "FOOD"
    const val GROCERIES = "GROCERIES"
    const val TRANSPORT = "TRANSPORT"
    const val SHOPPING = "SHOPPING"
    const val BILLS = "BILLS"
    const val RENT = "RENT"
    const val HEALTH = "HEALTH"
    const val EDUCATION = "EDUCATION"
    const val ENTERTAINMENT = "ENTERTAINMENT"
    const val SUBSCRIPTIONS = "SUBSCRIPTIONS"
    const val TRAVEL = "TRAVEL"
    const val CASH = "CASH"
    const val FEES = "FEES"
    const val INCOME = "INCOME"
    const val TRANSFERS = "TRANSFERS"
    const val OTHER = "OTHER"
    const val SAVINGS = "SAVINGS"
}
