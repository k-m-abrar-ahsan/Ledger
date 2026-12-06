package com.smsledger.app.domain

/**
 * Which part of the dashboard a category's spending counts toward. Stored on categories as two flags
 * (isLuxury, isSavings) for database compatibility; savings wins if both are set.
 */
enum class SpendGroup {
    ESSENTIAL, LUXURY, SAVINGS;

    val isLuxury: Boolean get() = this == LUXURY
    val isSavings: Boolean get() = this == SAVINGS

    companion object {
        fun of(isLuxury: Boolean?, isSavings: Boolean?): SpendGroup = when {
            isSavings == true -> SAVINGS
            isLuxury == true -> LUXURY
            else -> ESSENTIAL
        }
    }
}
