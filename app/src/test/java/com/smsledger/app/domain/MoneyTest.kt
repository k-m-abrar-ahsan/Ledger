package com.smsledger.app.domain

import org.junit.Assert.assertEquals
import org.junit.Test

class MoneyTest {
    @Test fun `formats BDT with south asian grouping`() {
        assertEquals("৳0.00", Money.format(0))
        assertEquals("৳999.05", Money.format(99_905))
        assertEquals("৳1,000.00", Money.format(100_000))
        assertEquals("৳1,23,456.78", Money.format(12_345_678))
        assertEquals("৳12,34,56,789.00", Money.format(12_345_678_900))
    }

    @Test fun `formats negatives`() {
        assertEquals("-৳1,500.50", Money.format(-150_050))
    }

    @Test fun `compact format drops whole-number decimals only`() {
        assertEquals("৳10,993", Money.formatCompact(1_099_300))
        assertEquals("৳240.50", Money.formatCompact(24_050))
        assertEquals("৳0", Money.formatCompact(0))
    }

    @Test fun `formats other currencies with western grouping`() {
        assertEquals("$1,234,567.89", Money.format(123_456_789, "USD"))
        assertEquals("SGD 12.00", Money.format(1_200, "SGD"))
    }

    @Test fun `parses typed amounts into poisha`() {
        assertEquals(125_000L, Money.parse("1,250"))
        assertEquals(9_950L, Money.parse("৳ 99.5"))
        assertEquals(120_075L, Money.parse("1200.75"))
        assertEquals(50L, Money.parse(".5"))
        assertEquals(null, Money.parse(""))
        assertEquals(null, Money.parse("12.345"))
        assertEquals(null, Money.parse("-5"))
        assertEquals(null, Money.parse("1.2.3"))
    }
}
