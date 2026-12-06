package com.smsledger.app.data

import com.smsledger.app.data.sms.InboxRow
import com.smsledger.app.data.sms.SenderGrouping
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Synthetic inbox rows only: no real bank message formats are assumed here. */
class SenderGroupingTest {
    @Test fun `groups by sender with counts and newest sample, sorted by count`() {
        val rows = sequenceOf(
            InboxRow("BANK A", "newest from A", 300),
            InboxRow("Friend", "hi", 290),
            InboxRow("BANK A", "older from A", 200),
            InboxRow("BANK B", "only B", 150),
            InboxRow("BANK A", "oldest from A", 100),
            InboxRow("BANK B", "older B", 50),
        )
        val result = SenderGrouping.group(rows)

        assertEquals(listOf("BANK A", "BANK B", "Friend"), result.map { it.address })
        assertEquals(3, result[0].messageCount)
        assertEquals("newest from A", result[0].sampleLine)
        assertEquals(300L, result[0].lastTimestamp)
        assertEquals(2, result[1].messageCount)
    }

    @Test fun `skips blank addresses and trims whitespace`() {
        val rows = sequenceOf(InboxRow(null, "x", 1), InboxRow("  ", "y", 2), InboxRow(" BANK ", "z", 3), InboxRow("BANK", "w", 4))
        val result = SenderGrouping.group(rows)
        assertEquals(1, result.size)
        assertEquals("BANK", result[0].address)
        assertEquals(2, result[0].messageCount)
    }

    @Test fun `differently capitalised ids of one bank merge into one sender`() {
        val rows = sequenceOf(
            InboxRow("Some Bank", "newest", 300),
            InboxRow("SOME BANK", "older", 200),
            InboxRow("SOME BANK", "oldest", 100),
        )
        val result = SenderGrouping.group(rows)
        assertEquals(1, result.size)
        assertEquals("Some Bank", result[0].address)
        assertEquals(3, result[0].messageCount)
        assertEquals("newest", result[0].sampleLine)
    }

    @Test fun `sample line is single line and truncated`() {
        assertEquals("a b c", SenderGrouping.sampleLine("a\n b\t\tc "))
        val long = "x".repeat(200)
        val sample = SenderGrouping.sampleLine(long)
        assertEquals(90, sample.length)
        assertTrue(sample.endsWith("…"))
        assertEquals("", SenderGrouping.sampleLine(null))
    }

    @Test fun `detects personal phone numbers but not bank ids or short codes`() {
        assertTrue(SenderGrouping.isLikelyPersonalNumber("+8801712345678"))
        assertTrue(SenderGrouping.isLikelyPersonalNumber("01712-345678"))
        assertFalse(SenderGrouping.isLikelyPersonalNumber("16216"))
        assertFalse(SenderGrouping.isLikelyPersonalNumber("BRAC BANK"))
        assertFalse(SenderGrouping.isLikelyPersonalNumber("Bank123"))
        assertFalse(SenderGrouping.isLikelyPersonalNumber(""))
    }
}
