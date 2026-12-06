package com.smsledger.app.parser

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Pubali layouts with made-up branches, accounts and amounts. */
class PubaliParserTest {
    private val profile = ParserProfiles.PUBALI

    private fun parsed(body: String): ParsedTransaction {
        val r = SmsParser.parse(profile, body)
        assertTrue("expected Parsed but was $r for: $body", r is ParseResult.Parsed)
        return (r as ParseResult.Parsed).transaction
    }

    @Test fun `debit through a branch, account with spaced mask`() {
        val t = parsed("BDT 1000 has been debited from your account *** 123 through SAMPLE branch on 06-02-2024. A/C Bal: Cr 12345.6")
        assertEquals(Direction.DEBIT, t.direction)
        assertEquals(TxnKind.ACCOUNT_DEBIT, t.kind)
        assertEquals(100_000L, t.amountMinor)
        assertEquals("BDT", t.currency)
        assertEquals("SAMPLE branch", t.merchant)
        assertEquals("123", t.accountSuffix)
        assertEquals(1_234_560L, t.balanceMinor)
        // Date-only messages: the SMS arrival time is used instead.
        assertNull(t.timestamp)
        assertFalse(t.transferLike)
    }

    @Test fun `credit with multi-word branch and compact mask`() {
        val t = parsed("BDT 60000 has been credited to your account ***123 through SAMPLE COURT branch on 07-09-2023. A/C Bal: Cr 99999.9")
        assertEquals(Direction.CREDIT, t.direction)
        assertEquals(TxnKind.ACCOUNT_CREDIT, t.kind)
        assertEquals(6_000_000L, t.amountMinor)
        assertEquals("SAMPLE COURT branch", t.merchant)
        assertEquals("123", t.accountSuffix)
    }

    @Test fun `six-figure amounts and overdrawn balances`() {
        val t = parsed("BDT 150000 has been debited from your account *** 123 through SAMPLE branch on 17-01-2024. A/C Bal: Dr 500.0")
        assertEquals(15_000_000L, t.amountMinor)
        assertEquals(-50_000L, t.balanceMinor)
    }

    @Test fun `cheque placed for collection is pending and not counted`() {
        assertEquals(
            ParseResult.Ignored,
            SmsParser.parse(profile, "BDT 72000 has been placed for collection against your account ***123 through SAMPLE branch on 16-08-2023."),
        )
    }

    @Test fun `greetings, promotions and notices are ignored`() {
        listOf(
            "Dear Customer, you are requested to use Pubali PI Banking App. Enjoy easy Fund Transfer, Bill Payment, Mobile Recharge and more at your Fingertips.",
            "Dear Customer, Please submit your latest Proof of Submission of Tax Return to your branch to avoid higher deduction of tax on your interest income. Thank you.",
            "Please collect your Cheque Book (000-000-0000000) from the Branch",
            "PUBALI BANK LIMITED\n\nঈদ মোবারক\nআপনাকে এবং আপনার পরিবারের সকল সদস্যকে শুভেচ্ছা।",
        ).forEach { assertEquals(it, ParseResult.Ignored, SmsParser.parse(profile, it)) }
    }

    @Test fun `both capitalisations of the sender id use this profile`() {
        assertEquals(profile, ParserProfiles.forSender("PUBALI BANK"))
        assertEquals(profile, ParserProfiles.forSender("Pubali Bank"))
    }
}
