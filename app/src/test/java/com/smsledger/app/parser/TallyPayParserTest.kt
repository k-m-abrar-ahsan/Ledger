package com.smsledger.app.parser

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDateTime
import java.time.ZoneId

/** TallyPay layouts with made-up numbers, keeping the real line breaks and spacing. */
class TallyPayParserTest {
    private val profile = ParserProfiles.TALLYPAY

    private fun parsed(body: String): ParsedTransaction {
        val r = SmsParser.parse(profile, body)
        assertTrue("expected Parsed but was $r", r is ParseResult.Parsed)
        return (r as ParseResult.Parsed).transaction
    }

    @Test fun `payment received`() {
        val t = parsed("Tk 1.00 payment received from 01700000001.\nA/c balance Tk 12.00\nTxn ID ABC123XYZ\n16 Nov 2026 03:13 PM\n\nHelp 16216")
        assertEquals(Direction.CREDIT, t.direction)
        assertEquals(100L, t.amountMinor)
        assertEquals("BDT", t.currency)
        assertEquals("payment", t.merchant)
        assertEquals("0001", t.accountSuffix)
        assertEquals(1_200L, t.balanceMinor)
        assertEquals(LocalDateTime.of(2026, 11, 16, 15, 13).atZone(ZoneId.of("Asia/Dhaka")).toInstant().toEpochMilli(), t.timestamp)
        assertFalse(t.transferLike)
    }

    @Test fun `tally transfer received with blank lines`() {
        val t = parsed("Tk 50.00 Tally Transfer received from 01300000002.\n\nA/c balance Tk 62.00\n\nTxn ID 12345XOEIA\n\n15 Nov 2026 10:33 AM\n\n\n\nHelp 16216")
        assertEquals(5_000L, t.amountMinor)
        assertEquals("Tally Transfer", t.merchant)
        assertTrue(t.transferLike)
        assertEquals(LocalDateTime.of(2026, 11, 15, 10, 33).atZone(ZoneId.of("Asia/Dhaka")).toInstant().toEpochMilli(), t.timestamp)
    }

    @Test fun `QR payment received with colon labels`() {
        val t = parsed("Tk 300.00 received from 017***1234 via TallyPay QR payment.\n\nA/c balance: Tk 1,362.50\n\nTxn ID: AB1CDEFG2\n\n04 Dec 2026 08:39 PM\n\n\n\nHelpline 16216")
        assertEquals(Direction.CREDIT, t.direction)
        assertEquals(30_000L, t.amountMinor)
        assertEquals("TallyPay QR payment", t.merchant)
        assertEquals("1234", t.accountSuffix)
        assertEquals(136_250L, t.balanceMinor)
        assertEquals(LocalDateTime.of(2026, 12, 4, 20, 39).atZone(ZoneId.of("Asia/Dhaka")).toInstant().toEpochMilli(), t.timestamp)
        assertFalse(t.transferLike)
    }

    @Test fun `plain received without sender`() {
        val t = parsed("Tk 1,000.00 received.\n\nA/c balance Tk 1,062.00\n\nTxn ID 12ABC3DEF\n\n01 Dec 2026 01:49 PM")
        assertEquals(100_000L, t.amountMinor)
        assertEquals(null, t.accountSuffix)
        assertEquals(106_200L, t.balanceMinor)
        assertEquals(LocalDateTime.of(2026, 12, 1, 13, 49).atZone(ZoneId.of("Asia/Dhaka")).toInstant().toEpochMilli(), t.timestamp)
    }

    @Test fun `account notices are ignored`() {
        listOf(
            "Sorry! eKYC verification for 01700000001 was unsuccessful. Please try again or contact help center. Help 16216",
            "Congratulations! Your TallyPay account is opened for 01700000001. A/c Name: TEST USER, A/c Type: Micro_merchant. Helpline 16216",
            "hi",
        ).forEach { assertEquals(it, ParseResult.Ignored, SmsParser.parse(profile, it)) }
    }
}
