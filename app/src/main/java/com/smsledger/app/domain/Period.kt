package com.smsledger.app.domain

import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId

/** Presets offered in the period picker. Resolved against "today" each time they are applied. */
enum class PeriodPreset { THIS_MONTH, LAST_MONTH, LAST_3_MONTHS, LAST_6_MONTHS, THIS_YEAR, ALL_TIME }

/** The time span every screen reports on: a calendar month, a date range, or everything. */
sealed interface Period {
    /** [from, to) epoch millis in [zone]. */
    fun bounds(zone: ZoneId): Pair<Long, Long>

    /** Last month the trend chart should show for this period. */
    fun trendEnd(today: LocalDate = LocalDate.now()): YearMonth

    /** True when any part of [month] falls inside this period (used to highlight trend bars). */
    fun overlaps(month: YearMonth): Boolean

    data class Month(val month: YearMonth) : Period {
        override fun bounds(zone: ZoneId) =
            month.atDay(1).atStartOfDay(zone).toInstant().toEpochMilli() to
                month.plusMonths(1).atDay(1).atStartOfDay(zone).toInstant().toEpochMilli()

        override fun trendEnd(today: LocalDate) = maxOf(month, YearMonth.from(today))
        override fun overlaps(month: YearMonth) = month == this.month
    }

    /** Inclusive date range. [preset] remembers how it was chosen, for its label. */
    data class Range(val start: LocalDate, val endInclusive: LocalDate, val preset: PeriodPreset? = null) : Period {
        init {
            require(!endInclusive.isBefore(start)) { "Range end before start" }
        }

        override fun bounds(zone: ZoneId) =
            start.atStartOfDay(zone).toInstant().toEpochMilli() to
                endInclusive.plusDays(1).atStartOfDay(zone).toInstant().toEpochMilli()

        override fun trendEnd(today: LocalDate) = YearMonth.from(endInclusive)
        override fun overlaps(month: YearMonth) =
            !month.atEndOfMonth().isBefore(start) && !month.atDay(1).isAfter(endInclusive)
    }

    data object AllTime : Period {
        override fun bounds(zone: ZoneId) = 0L to Long.MAX_VALUE
        override fun trendEnd(today: LocalDate) = YearMonth.from(today)
        override fun overlaps(month: YearMonth) = true
    }

    companion object {
        fun of(preset: PeriodPreset, today: LocalDate = LocalDate.now()): Period {
            val thisMonth = YearMonth.from(today)
            return when (preset) {
                PeriodPreset.THIS_MONTH -> Month(thisMonth)
                PeriodPreset.LAST_MONTH -> Month(thisMonth.minusMonths(1))
                PeriodPreset.LAST_3_MONTHS -> Range(thisMonth.minusMonths(2).atDay(1), today, preset)
                PeriodPreset.LAST_6_MONTHS -> Range(thisMonth.minusMonths(5).atDay(1), today, preset)
                PeriodPreset.THIS_YEAR -> Range(today.withDayOfYear(1), today, preset)
                PeriodPreset.ALL_TIME -> AllTime
            }
        }
    }
}
