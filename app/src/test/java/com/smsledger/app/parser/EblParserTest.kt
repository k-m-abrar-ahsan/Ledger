package com.smsledger.app.parser

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDateTime
import java.time.ZoneId

/**
 * Samples reproduce real EBL message layouts (including their spacing quirks),
 * with fictional merchants and made-up numbers.
 */
class EblParserTest {
    private val ebl = ParserProfiles.EBL
    private val dhaka = ZoneId.of("Asia/Dhaka")

    private fun parsed(body: String): ParsedTransaction {
        val r = SmsParser.parse(ebl, body)
        assertTrue("expected Parsed but was $r for: $body", r is ParseResult.Parsed)
        return (r as ParseResult.Parsed).transaction
    }

    private fun millis(y: Int, mo: Int, d: Int, h: Int, mi: Int, s: Int) =
        LocalDateTime.of(y, mo, d, h, mi, s).atZone(dhaka).toInstant().toEpochMilli()

    @Test fun `card purchase`() {
        val t = parsed(
            "Purchase txn BDT 240 from SAMPLE CAFE DHAKA .Card 123456**7890 on 17-Nov-26 07:47:10 PM BST." +
                "Your A/C 123**4567 Balance BDT 12345.67. EBL Helpline 16230",
        )
        assertEquals(Direction.DEBIT, t.direction)
        assertEquals(TxnKind.CARD_PURCHASE, t.kind)
        assertEquals(24_000L, t.amountMinor)
        assertEquals("BDT", t.currency)
        assertEquals("SAMPLE CAFE DHAKA", t.merchant)
        assertEquals("7890", t.cardSuffix)
        assertEquals("4567", t.accountSuffix)
        assertEquals(1_234_567L, t.balanceMinor)
        assertEquals(millis(2026, 11, 17, 19, 47, 10), t.timestamp)
        assertFalse(t.transferLike)
    }

    @Test fun `card purchase with truncated merchant and stray characters`() {
        val t = parsed(
            "Purchase txn BDT 999 from FRIED CHICKEN 426 >.Card 123456**7890 on 10-Nov-26 06:09:52 PM BST." +
                "Your A/C 123**4567 Balance BDT 2000.02. EBL Helpline 16230",
        )
        assertEquals("FRIED CHICKEN 426", t.merchant)
        val t2 = parsed(
            "Purchase txn BDT 195 from CORNER SHOP >DHAKA.Card 123456**7890 on 08-Nov-26 07:13:47 AM BST." +
                "Your A/C 123**4567 Balance BDT 2000.02. EBL Helpline 16230",
        )
        assertEquals("CORNER SHOP >DHAKA", t2.merchant)
        assertEquals(millis(2026, 11, 8, 7, 13, 47), t2.timestamp)
    }

    @Test fun `QR payment has no balance`() {
        val t = parsed(
            "QR txn BDT 5400 through EBL Skybanking at BANGLA QR PAYMENT  from Card 123456**7890 on 10-Nov-26 05:30:50 PM BST. EBL Helpline 16230",
        )
        assertEquals(TxnKind.QR_PAYMENT, t.kind)
        assertEquals(Direction.DEBIT, t.direction)
        assertEquals(540_000L, t.amountMinor)
        assertEquals("BANGLA QR PAYMENT", t.merchant)
        assertNull(t.balanceMinor)
    }

    @Test fun `cash withdrawal with amount glued to currency`() {
        val t = parsed(
            "Cash WD BDT1500 from EBL SAMPLE BR. . Card 123456**7890 on 10-Oct-26 09:11:53 AM BST." +
                "Your A/C 123**4567 Balance BDT 13609.02. EBL Helpline 16230",
        )
        assertEquals(TxnKind.CASH_WITHDRAWAL, t.kind)
        assertEquals(150_000L, t.amountMinor)
        assertEquals("EBL SAMPLE BR", t.merchant)
        assertEquals(1_360_902L, t.balanceMinor)
    }

    @Test fun `account credit and debit with upper-case month`() {
        val credit = parsed(
            "AC 123***456 is credited with BDT 13000 as VISA MONEY TRANSFER on 13-NOV-26 08:10:48 PM Balance is BDT 3647.02 Thanks. EBL Helpline 16230",
        )
        assertEquals(Direction.CREDIT, credit.direction)
        assertEquals(TxnKind.ACCOUNT_CREDIT, credit.kind)
        assertEquals(1_300_000L, credit.amountMinor)
        assertEquals("VISA MONEY TRANSFER", credit.merchant)
        assertEquals("456", credit.accountSuffix)
        assertEquals(364_702L, credit.balanceMinor)
        assertEquals(millis(2026, 11, 13, 20, 10, 48), credit.timestamp)
        assertTrue(credit.transferLike)

        val debit = parsed(
            "AC 123***456 is debited with BDT 5000 as REDEMPTION on 20-OCT-26 01:29:43 AM Balance is BDT 1122.02 Thanks. EBL Helpline 16230",
        )
        assertEquals(Direction.DEBIT, debit.direction)
        assertEquals(TxnKind.ACCOUNT_DEBIT, debit.kind)
        assertEquals("REDEMPTION", debit.merchant)
        assertFalse(debit.transferLike)
    }

    @Test fun `wallet and account transfers are flagged as transfer-like`() {
        listOf(
            "EBL Skybanking MFS Transfer-bKash",
            "EBL Skybanking MFS Transfer-Nagad",
            "EBL Account Transfer",
            "NPSB FUND TRANSFER",
            "AC TRANSFER THROUGH EBL CONNECT",
        ).forEach { desc ->
            val t = parsed("AC 123***456 is debited with BDT 150 as $desc on 17-OCT-26 06:21:54 PM Balance is BDT 1952.02 Thanks. EBL Helpline 16230")
            assertTrue(desc, t.transferLike)
            assertEquals(desc, t.merchant)
        }
    }

    @Test fun `security messages and notices are ignored and never stored`() {
        val ignored = listOf(
            "NEVER EVER share your OTP or Card PIN with anyone. EBL will never ask for these. Your Skybanking password has been reset successfully. If this is not you, please call 16230.",
            "Your OTP for EBL Skybanking is 482913. Do not share it with anyone.",
            "Dear Customer, due to system maintenance, EBL ATM, NPSB, CRM and Debit Card services will be unavailable from Friday, 10:00PM to Saturday, 1:00PM. Credit Card transactions will remain available.",
            "Enjoy 20% cashback at partner restaurants this weekend with your EBL card!",
        )
        ignored.forEach { assertEquals(it, ParseResult.Ignored, SmsParser.parse(ebl, it)) }
    }

    @Test fun `unknown transaction-looking messages go to review`() {
        val body = "Your card refund of BDT 450.00 from SAMPLE STORE has been processed."
        assertEquals(ParseResult.Unrecognised, SmsParser.parse(ebl, body))
        // Banks without a profile still get review items for transaction-looking messages.
        assertEquals(ParseResult.Unrecognised, SmsParser.parse(null, "Tk 1,200 debited from A/C XX12 for payment"))
        assertEquals(ParseResult.Ignored, SmsParser.parse(null, "Hello from your bank"))
    }

    @Test fun `sender matching is case-insensitive and trims`() {
        assertEquals(ebl, ParserProfiles.forSender(" ebl "))
        assertNull(ParserProfiles.forSender("BRAC BANK"))
    }

    @Test fun `amount parsing handles separators and decimal conventions`() {
        assertEquals(24_000L, SmsParser.parseAmountMinor("240"))
        assertEquals(3_709_702L, SmsParser.parseAmountMinor("37097.02"))
        assertEquals(12_345_678L, SmsParser.parseAmountMinor("1,23,456.78"))
        assertEquals(100_000_000L, SmsParser.parseAmountMinor("1,000,000"))
        assertEquals(123_456L, SmsParser.parseAmountMinor("1.234,56"))
        assertEquals(1_250L, SmsParser.parseAmountMinor("12.5"))
        assertEquals(150_000L, SmsParser.parseAmountMinor("1,500."))
        assertNull(SmsParser.parseAmountMinor("12a"))
        assertNull(SmsParser.parseAmountMinor(""))
    }
}
