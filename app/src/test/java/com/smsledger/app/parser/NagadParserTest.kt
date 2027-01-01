package com.smsledger.app.parser

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDateTime
import java.time.ZoneId

/** Nagad layouts with made-up numbers, keeping the real line breaks and trailing spaces. */
class NagadParserTest {
    private val profile = ParserProfiles.NAGAD
    private val dhaka = ZoneId.of("Asia/Dhaka")

    private fun parsed(body: String): ParsedTransaction {
        val r = SmsParser.parse(profile, body)
        assertTrue("expected Parsed but was $r", r is ParseResult.Parsed)
        return (r as ParseResult.Parsed).transaction
    }

    @Test fun `NPSB received from another wallet`() {
        val t = parsed("Tk 50.00 received from other MFS Ac. 017X****123 via NPSB. \nFrom: TallyPay \nTxn ID: 123A4BCD \nBalance: Tk 1,062.40 \n01/12/2026 10:46")
        assertEquals(Direction.CREDIT, t.direction)
        assertEquals(5_000L, t.amountMinor)
        assertEquals("BDT", t.currency)
        assertEquals("TallyPay", t.merchant)
        assertEquals("123", t.accountSuffix)
        assertEquals(106_240L, t.balanceMinor)
        assertEquals(LocalDateTime.of(2026, 12, 1, 10, 46).atZone(dhaka).toInstant().toEpochMilli(), t.timestamp)
        assertTrue(t.transferLike)
    }

    @Test fun `money received from another Nagad user`() {
        listOf("N/A", "", "rent Jan 2027").forEach { ref ->
            val t = parsed("Money Received.\nAmount: Tk 1,500.50\nSender: 01700000123\nRef: $ref\nTxnID: 12ABCDE3\nBalance: Tk 2,062.40\n01/01/2027 18:20")
            assertEquals(Direction.CREDIT, t.direction)
            assertEquals(TxnKind.ACCOUNT_CREDIT, t.kind)
            assertEquals(150_050L, t.amountMinor)
            assertEquals("BDT", t.currency)
            assertEquals(null, t.merchant)
            assertEquals("0123", t.accountSuffix)
            assertEquals(206_240L, t.balanceMinor)
            assertEquals(LocalDateTime.of(2027, 1, 1, 18, 20).atZone(dhaka).toInstant().toEpochMilli(), t.timestamp)
            assertTrue(t.transferLike)
        }
    }

    @Test fun `payment to merchant`() {
        val t = parsed("Payment to 'MY GP' is Successful.\nAmount: Tk 20\nTxnID: 12ABCD34\nBalance: Tk 42.00\n14/11/2026 17:17")
        assertEquals(Direction.DEBIT, t.direction)
        assertEquals(2_000L, t.amountMinor)
        assertEquals("MY GP", t.merchant)
        assertEquals(4_200L, t.balanceMinor)
        assertEquals(LocalDateTime.of(2026, 11, 14, 17, 17).atZone(dhaka).toInstant().toEpochMilli(), t.timestamp)
        assertFalse(t.transferLike)
    }

    @Test fun `reversals and OTPs are ignored`() {
        listOf(
            "Payment Reversed - Bangla QR.\nMerchant: SAMPLE SHOP\nAmount: Tk 10.00\nTxn ID: 123AB4CD\n26/11/2026 15:12",
            "NEVER share your OTP or PIN with anyone. Nagad will never ask for these.\nYour OTP for Nagad ECOM payment is 123456.\nValidity: 2 minutes.\nHelpline: 16167",
        ).forEach { assertEquals(it, ParseResult.Ignored, SmsParser.parse(profile, it)) }
    }

    @Test fun `sender id matches`() {
        assertEquals(profile, ParserProfiles.forSender("NAGAD"))
        assertEquals(profile, ParserProfiles.forSender("Nagad"))
    }
}
