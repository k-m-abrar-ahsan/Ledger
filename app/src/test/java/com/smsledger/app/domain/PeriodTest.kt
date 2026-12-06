package com.smsledger.app.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId

class PeriodTest {
    private val dhaka = ZoneId.of("Asia/Dhaka")
    private val today = LocalDate.of(2026, 11, 19)

    private fun millis(d: LocalDate) = d.atStartOfDay(dhaka).toInstant().toEpochMilli()

    @Test fun `month bounds cover the whole calendar month`() {
        val (from, to) = Period.Month(YearMonth.of(2026, 2)).bounds(dhaka)
        assertEquals(millis(LocalDate.of(2026, 2, 1)), from)
        assertEquals(millis(LocalDate.of(2026, 3, 1)), to)
    }

    @Test fun `range bounds include the whole end day`() {
        val (from, to) = Period.Range(LocalDate.of(2026, 9, 10), LocalDate.of(2026, 11, 5)).bounds(dhaka)
        assertEquals(millis(LocalDate.of(2026, 9, 10)), from)
        assertEquals(millis(LocalDate.of(2026, 11, 6)), to)
    }

    @Test fun `presets resolve against today`() {
        assertEquals(Period.Month(YearMonth.of(2026, 11)), Period.of(PeriodPreset.THIS_MONTH, today))
        assertEquals(Period.Month(YearMonth.of(2026, 10)), Period.of(PeriodPreset.LAST_MONTH, today))
        assertEquals(
            Period.Range(LocalDate.of(2026, 9, 1), today, PeriodPreset.LAST_3_MONTHS),
            Period.of(PeriodPreset.LAST_3_MONTHS, today),
        )
        assertEquals(Period.Range(LocalDate.of(2026, 6, 1), today, PeriodPreset.LAST_6_MONTHS), Period.of(PeriodPreset.LAST_6_MONTHS, today))
        assertEquals(Period.Range(LocalDate.of(2026, 1, 1), today, PeriodPreset.THIS_YEAR), Period.of(PeriodPreset.THIS_YEAR, today))
        assertEquals(Period.AllTime, Period.of(PeriodPreset.ALL_TIME, today))
    }

    @Test fun `overlap highlights the months a range touches`() {
        val r = Period.Range(LocalDate.of(2026, 9, 20), LocalDate.of(2026, 11, 2))
        assertFalse(r.overlaps(YearMonth.of(2026, 8)))
        assertTrue(r.overlaps(YearMonth.of(2026, 9)))
        assertTrue(r.overlaps(YearMonth.of(2026, 10)))
        assertTrue(r.overlaps(YearMonth.of(2026, 11)))
        assertFalse(r.overlaps(YearMonth.of(2026, 12)))
        assertEquals(YearMonth.of(2026, 11), r.trendEnd(today))
    }

    @Test fun `trend for a past month still ends at the current month`() {
        assertEquals(YearMonth.of(2026, 11), Period.Month(YearMonth.of(2026, 3)).trendEnd(today))
    }

    @Test(expected = IllegalArgumentException::class)
    fun `range end before start is rejected`() {
        Period.Range(LocalDate.of(2026, 5, 2), LocalDate.of(2026, 5, 1))
    }
}
