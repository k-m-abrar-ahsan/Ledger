package com.smsledger.app.parser

import com.smsledger.app.domain.CategoryKeys
import com.smsledger.app.domain.MerchantCatalog
import com.smsledger.app.domain.MerchantNormalizer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDateTime
import java.time.ZoneId

/** Agrani and IFIC layouts (including their spacing quirks) with fictional accounts, branches and amounts. */
class AgraniIficParserTest {
    private val dhaka = ZoneId.of("Asia/Dhaka")
    private fun millis(y: Int, mo: Int, d: Int, h: Int, mi: Int, s: Int = 0) =
        LocalDateTime.of(y, mo, d, h, mi, s).atZone(dhaka).toInstant().toEpochMilli()

    private fun parsed(profile: ParserProfile, body: String): ParsedTransaction {
        val r = SmsParser.parse(profile, body)
        assertTrue("expected Parsed but was $r for: $body", r is ParseResult.Parsed)
        return (r as ParseResult.Parsed).transaction
    }

    // ---- Agrani ----

    @Test fun `agrani credit at a branch, with double space before at`() {
        val t = parsed(ParserProfiles.AGRANI, "Tk.16897.50 is credited to your A/C 12**34567  at SAMPLE BR on 26-Oct-2026, 11:36 AM. BAL Tk.999.25. ABL")
        assertEquals(Direction.CREDIT, t.direction)
        assertEquals(TxnKind.ACCOUNT_CREDIT, t.kind)
        assertEquals(1_689_750L, t.amountMinor)
        assertEquals("BDT", t.currency)
        assertEquals("SAMPLE BR", t.merchant)
        assertEquals("4567", t.accountSuffix)
        assertEquals(99_925L, t.balanceMinor)
        assertEquals(millis(2026, 10, 26, 11, 36), t.timestamp)
    }

    @Test fun `agrani older credit without branch, and cleared cheque credit`() {
        val a = parsed(ParserProfiles.AGRANI, "Tk. 124416.00 is credited to your A/C 12**34567 on 19-May-2021, 11:21 AM. BAL Tk. 999.00. AGRANI BANK LTD.")
        assertEquals(12_441_600L, a.amountMinor)
        assertNull(a.merchant)
        val b = parsed(ParserProfiles.AGRANI, "Tk.2517.63 is credited to your A/C 12**34567 on 28-Dec-2020, 05:10 PM by clearing cheque. AGRANI BANK LTD.")
        assertEquals(251_763L, b.amountMinor)
        assertEquals(millis(2020, 12, 28, 17, 10), b.timestamp)
    }

    @Test fun `agrani cheque cashed at the counter is a cash withdrawal`() {
        val t = parsed(ParserProfiles.AGRANI, "Tk. 50000.00 is withdrawn by chq no. 1234567 from your A/C 12**34567 at OTHER BR on 10-Sep-2024, 01:25 PM. BAL Tk. 999.00. ABL")
        assertEquals(Direction.DEBIT, t.direction)
        assertEquals(TxnKind.CASH_WITHDRAWAL, t.kind)
        assertEquals(5_000_000L, t.amountMinor)
        assertEquals("OTHER BR", t.merchant)
    }

    @Test fun `agrani clearing cheque debits, with and without branch and balance`() {
        val a = parsed(ParserProfiles.AGRANI, "Taka 72000.00 is debited by clearing chq 1234567 from your A/C 12**34567 at SAMPLE BR on 16-Aug-2023, 02:32 PM. BAL 999.00 ABL")
        assertEquals(TxnKind.ACCOUNT_DEBIT, a.kind)
        assertEquals("BDT", a.currency)
        assertEquals(7_200_000L, a.amountMinor)
        assertEquals(99_900L, a.balanceMinor)
        val b = parsed(ParserProfiles.AGRANI, "Dear Customer, Taka 13000.00 is debited by clearing chq no. 1234567 from your A/C 12**34567 on 27-Jun-2021, 02:19 PM. ABL")
        assertEquals(1_300_000L, b.amountMinor)
        assertNull(b.balanceMinor)
    }

    @Test fun `agrani pending cheques, balance statements and greetings are ignored`() {
        listOf(
            "Clearing cheque received, Tk. 361000.00 against A/C 12**34567 at SAMPLE BR on 17-Jan-2024, 03:01 PM is sent for collection. ABL",
            "Your current balance is TK.999.00 of your account 12**34567 at Agrani Bank, SAMPLE BR DHAKA as on 30-Sep-2026.Thanks for your trust.",
            "সম্মানিত গ্রাহক,\nসবাইকে ঈদ-উল-আজহা'র শুভেচ্ছা।\nঅগ্রণী ব্যাংক পিএলসি.",
        ).forEach { assertEquals(it, ParseResult.Ignored, SmsParser.parse(ParserProfiles.AGRANI, it)) }
    }

    // ---- IFIC ----

    @Test fun `ific older cash withdrawal and deposit`() {
        val w = parsed(ParserProfiles.IFIC, "Tk.40,000.00 withdrawn(Cash Txn.) from AC# 12345***6789 on 11-JUL-2024  at 11.27 AM. Available Balance:Tk.999.00.IFIC Helpline-16255")
        assertEquals(TxnKind.CASH_WITHDRAWAL, w.kind)
        assertEquals(4_000_000L, w.amountMinor)
        assertEquals("6789", w.accountSuffix)
        assertEquals(99_900L, w.balanceMinor)
        assertEquals(millis(2024, 7, 11, 11, 27), w.timestamp)

        val d = parsed(ParserProfiles.IFIC, "Tk.70,000.00 deposited(Cash Txn.) in AC# 12345***6789 on 12-MAR-2024 at 11.23 AM. Available Balance:Tk.999.00..IFIC Helpline-16255")
        assertEquals(Direction.CREDIT, d.direction)
        assertEquals(7_000_000L, d.amountMinor)
        assertEquals(millis(2024, 3, 12, 11, 23), d.timestamp)
    }

    @Test fun `ific older charge with padded description is a fee`() {
        val t = parsed(ParserProfiles.IFIC, "Tk.150.00 withdrawn(SMS Alert Charge realization       ) from AC# 12345***6789 on 25-DEC-2024  at 6.20 AM. Available Balance:Tk.999.00.IFIC Helpline-16255")
        assertEquals(TxnKind.ACCOUNT_DEBIT, t.kind)
        assertEquals("SMS Alert Charge realization", t.merchant)
        assertEquals(CategoryKeys.FEES, MerchantCatalog.categoryFor(MerchantNormalizer.normalize(t.merchant)))
    }

    @Test fun `ific newer multi-line fees, VAT and tax in both balance styles`() {
        val fee = parsed(ParserProfiles.IFIC, "12-06-2026 7:21:43 AM\nBDT 300.00 A/C Maintenance Fee\nA/C 12345***6789\nBalance: BDT 999.00\nIFIC Helpline-16255")
        assertEquals(Direction.DEBIT, fee.direction)
        assertEquals(30_000L, fee.amountMinor)
        assertEquals("A/C Maintenance Fee", fee.merchant)
        assertEquals(99_900L, fee.balanceMinor)
        assertEquals(millis(2026, 6, 12, 7, 21, 43), fee.timestamp)

        val vat = parsed(ParserProfiles.IFIC, "06-12-2025 9:43:58 AM\nBDT 22.50 Vat on SMS Txn Charge\nBDT 1,935.07 Balance\nA/C 12345***6789\nIFIC Helpline-16255")
        assertEquals(2_250L, vat.amountMinor)
        assertEquals("Vat on SMS Txn Charge", vat.merchant)

        val tax = parsed(ParserProfiles.IFIC, "31-12-2025 7:38:53 AM\nBDT 0.17 Tax on Interest\nBDT 1,591.06 Balance\nA/C 12345***6789\nIFIC Helpline-16255")
        assertEquals(Direction.DEBIT, tax.direction)
        assertEquals(17L, tax.amountMinor)
        assertEquals(CategoryKeys.FEES, MerchantCatalog.categoryFor(MerchantNormalizer.normalize(tax.merchant)))

        val slash = parsed(ParserProfiles.IFIC, "27/06/2025 at 5:45:20 AM\nBDT 300.00 A/C Maintenance Fee\nBDT 2,152.57 Balance\nA/C 12345***6789\nIFIC Helpline-16255")
        assertEquals(millis(2025, 6, 27, 5, 45, 20), slash.timestamp)
    }

    @Test fun `ific interest is income in both styles`() {
        val a = parsed(ParserProfiles.IFIC, "31-12-2025 7:38:53 AM\nBDT 1.16 Interest\nBDT 1,591.23 Balance\nA/C 12345***6789\nIFIC Helpline-16255")
        assertEquals(Direction.CREDIT, a.direction)
        assertEquals(116L, a.amountMinor)
        val b = parsed(ParserProfiles.IFIC, "Dear Sir, Your IFIC A/C 12345***6789 credited ( Interest) by BDT 4.81 on 01/08/2024 at 00:17:04 AM. IFIC Helpline-16255.")
        assertEquals(Direction.CREDIT, b.direction)
        assertEquals(481L, b.amountMinor)
        assertEquals("Interest", b.merchant)
        assertFalse(b.transferLike)
    }

    @Test fun `ific unknown newer-style lines go to review instead of being guessed`() {
        assertEquals(
            ParseResult.Unrecognised,
            SmsParser.parse(ParserProfiles.IFIC, "12-06-2026 7:21:43 AM\nBDT 5000.00 Fund Transfer received\nA/C 12345***6789\nBalance: BDT 999.00"),
        )
    }

    @Test fun `ific statements, notices, OTPs and credentials are ignored`() {
        listOf(
            "Dear Customer, Balance of A/C 12345***6789 as on 30-Jun-26 is BDT 999.00. Download half-yearly statement from https://ific.mobi/stm. For query, dial 16255.",
            "Your last transaction date is 11/07/24 in your A/C 12345***6789. The A/C will be marked as DORMANT if you do not make any transaction within next 1 month.",
            "Dear Customer, OTP for IFIC Digital Account Opening is 123456, OTP will expire in 3 minutes.",
            "Please visit http://example.test to access IFIC Aamar Bank using Login ID: Ab000 and Password: xxxxxx within 72 hours.",
            "Your Request of Cheque Book Issuance, ID 1234567 is completed. Thank you for Banking with IFIC.",
        ).forEach { assertEquals(it, ParseResult.Ignored, SmsParser.parse(ParserProfiles.IFIC, it)) }
    }

    @Test fun `sender ids match case-insensitively`() {
        assertEquals(ParserProfiles.AGRANI, ParserProfiles.forSender("Agrani Bank"))
        assertEquals(ParserProfiles.IFIC, ParserProfiles.forSender("IFIC Bank"))
    }
}
