package com.smsledger.app.parser

import java.time.ZoneId

/**
 * Bundled bank profiles. Each one is built from real (anonymised) messages from that bank;
 * see the matching unit test for the samples it must handle.
 */
object ParserProfiles {
    private const val AMOUNT = """(?<amount>\d[\d,]*(?:\.\d+)?)"""
    private const val MASKED = """[\dXx*]+"""
    private const val EBL_DATE = """(?<date>\d{1,2}-[A-Za-z]{3}-\d{2} \d{1,2}:\d{2}:\d{2} [AaPp][Mm])"""
    private val transferWords = Regex("""(?i)TRANSFER|NPSB|BEFTN|RTGS|\bMFS\b|bKash|Nagad|Upay|Rocket""")

    /** Eastern Bank PLC (Bangladesh). Sender id "EBL". */
    val EBL = ParserProfile(
        id = "ebl-bd",
        senderIds = setOf("EBL"),
        defaultCurrency = "BDT",
        zone = ZoneId.of("Asia/Dhaka"),
        datePatterns = listOf("d-MMM-yy hh:mm:ss a", "d-MMM-yy h:mm:ss a"),
        rules = listOf(
            // Purchase txn BDT 240 from SHOP NAME DHAKA .Card 123456**7890 on 17-Nov-26 07:47:10 PM BST.Your A/C 123**4567 Balance BDT 1234.56. EBL Helpline 16230
            ParserRule(
                id = "ebl-card-purchase",
                regex = Regex(
                    """^Purchase txn (?<currency>BDT)\s*$AMOUNT from (?<merchant>.+?)\s*\.\s*Card (?<card>$MASKED) on $EBL_DATE""" +
                        """(?:\s*BST)?\.?\s*(?:Your A/C (?<account>$MASKED) Balance BDT\s*(?<balance>[\d,]+(?:\.\d+)?))?""",
                    RegexOption.IGNORE_CASE,
                ),
                kind = TxnKind.CARD_PURCHASE,
                direction = Direction.DEBIT,
            ),
            // QR txn BDT 5400 through EBL Skybanking at BANGLA QR PAYMENT  from Card 123456**7890 on 10-Nov-26 05:30:50 PM BST.
            ParserRule(
                id = "ebl-qr",
                regex = Regex(
                    """^QR txn (?<currency>BDT)\s*$AMOUNT through .+? at (?<merchant>.+?)\s+from Card (?<card>$MASKED) on $EBL_DATE""",
                    RegexOption.IGNORE_CASE,
                ),
                kind = TxnKind.QR_PAYMENT,
                direction = Direction.DEBIT,
            ),
            // Cash WD BDT1500 from EBL BRANCH NAME. . Card 123456**7890 on 10-Oct-26 09:11:53 AM BST.Your A/C 123**4567 Balance BDT 1234.56.
            ParserRule(
                id = "ebl-cash-withdrawal",
                regex = Regex(
                    """^Cash WD (?<currency>BDT)\s*$AMOUNT from (?<merchant>.+?)[\s.]*Card (?<card>$MASKED) on $EBL_DATE""" +
                        """(?:\s*BST)?\.?\s*(?:Your A/C (?<account>$MASKED) Balance BDT\s*(?<balance>[\d,]+(?:\.\d+)?))?""",
                    RegexOption.IGNORE_CASE,
                ),
                kind = TxnKind.CASH_WITHDRAWAL,
                direction = Direction.DEBIT,
            ),
            // AC 123***456 is debited with BDT 1000 as EBL Account Transfer on 13-NOV-26 06:13:18 PM Balance is BDT 1234.56 Thanks.
            ParserRule(
                id = "ebl-account-movement",
                regex = Regex(
                    """^AC (?<account>$MASKED) is (?<dir>debited|credited) with (?<currency>BDT)\s*$AMOUNT as (?<merchant>.+?) on $EBL_DATE""" +
                        """(?:\s*Balance is BDT\s*(?<balance>[\d,]+(?:\.\d+)?))?""",
                    RegexOption.IGNORE_CASE,
                ),
                kind = TxnKind.ACCOUNT_DEBIT,
                direction = null,
                transferLike = { it != null && transferWords.containsMatchIn(it) },
            ),
        ),
    )

    /** Balance, Txn ID and date lines after a TallyPay amount line; colons after the labels are optional. */
    private const val TALLYPAY_TAIL =
        """(?:\s*A/c balance:?\s*Tk\s*(?<balance>[\d,]+(?:\.\d+)?))?(?:\s*Txn ID:?\s*\S+)?""" +
            """(?:\s*(?<date>\d{1,2} [A-Za-z]{3} \d{4} \d{1,2}:\d{2} [AaPp][Mm]))?"""

    /**
     * TallyPay wallet (Bangladesh). Sender id "TallyPay". Only incoming formats have been seen so far:
     * Tk 1.00 payment received from 01XXXXXXXXX.\nA/c balance Tk 12.00\nTxn ID ABC123\n16 Nov 2026 03:13 PM
     * Tk 50.00 Tally Transfer received from 01XXXXXXXXX.\n\nA/c balance Tk 62.00\n\nTxn ID ...\n\n15 Nov 2026 10:33 AM
     * Tk 300.00 received from 017***1234 via TallyPay QR payment.\n\nA/c balance: Tk 62.00\n\nTxn ID: ...\n\n04 Dec 2026 08:39 PM
     * Tk 1,000.00 received.\n\nA/c balance Tk 62.00\n\nTxn ID ...\n\n01 Dec 2026 01:49 PM
     */
    val TALLYPAY = ParserProfile(
        id = "tallypay-bd",
        senderIds = setOf("TallyPay"),
        defaultCurrency = "BDT",
        zone = ZoneId.of("Asia/Dhaka"),
        datePatterns = listOf("d MMM yyyy hh:mm a", "d MMM yyyy h:mm a"),
        rules = listOf(
            ParserRule(
                id = "tallypay-received",
                regex = Regex(
                    """^(?<currency>Tk)\s*$AMOUNT (?<merchant>payment|Tally Transfer) received from (?<account>\+?\d+)\.?$TALLYPAY_TAIL""",
                    RegexOption.IGNORE_CASE,
                ),
                kind = TxnKind.ACCOUNT_CREDIT,
                direction = Direction.CREDIT,
                transferLike = { it != null && it.contains("transfer", ignoreCase = true) },
            ),
            ParserRule(
                id = "tallypay-qr-received",
                regex = Regex(
                    """^(?<currency>Tk)\s*$AMOUNT received from (?<account>\+?[\dXx*]+) via (?<merchant>TallyPay QR payment)\.?$TALLYPAY_TAIL""",
                    RegexOption.IGNORE_CASE,
                ),
                kind = TxnKind.ACCOUNT_CREDIT,
                direction = Direction.CREDIT,
            ),
            // No sender in the message, so it can't be told apart from a transfer; review can recategorise it.
            ParserRule(
                id = "tallypay-received-plain",
                regex = Regex("""^(?<currency>Tk)\s*$AMOUNT received\.?$TALLYPAY_TAIL""", RegexOption.IGNORE_CASE),
                kind = TxnKind.ACCOUNT_CREDIT,
                direction = Direction.CREDIT,
            ),
        ),
    )

    private const val NAGAD_TAIL =
        """(?:\s*Txn\s?ID:?\s*\S+)?(?:\s*Balance:?\s*Tk\s*(?<balance>[\d,]+(?:\.\d+)?))?""" +
            """(?:\s*(?<date>\d{1,2}/\d{1,2}/\d{4} \d{1,2}:\d{2}))?"""

    /**
     * Nagad wallet (Bangladesh). Sender id "NAGAD". Lines can end with a trailing space.
     * Tk 50.00 received from other MFS Ac. 017X****123 via NPSB. \nFrom: TallyPay \nTxn ID: ... \nBalance: Tk 62.00 \n01/12/2026 10:46
     * Money Received.\nAmount: Tk 500.00\nSender: 01XXXXXXXXX\nRef: N/A\nTxnID: ...\nBalance: Tk 62.00\n01/01/2027 18:20
     * Payment to 'MY GP' is Successful.\nAmount: Tk 20\nTxnID: ...\nBalance: Tk 62.00\n14/11/2026 17:17
     */
    val NAGAD = ParserProfile(
        id = "nagad-bd",
        senderIds = setOf("NAGAD"),
        defaultCurrency = "BDT",
        zone = ZoneId.of("Asia/Dhaka"),
        datePatterns = listOf("dd/MM/yyyy HH:mm", "d/M/yyyy H:mm"),
        rules = listOf(
            ParserRule(
                id = "nagad-npsb-received",
                regex = Regex(
                    """^(?<currency>Tk)\s*$AMOUNT received from other MFS Ac\.?\s*(?<account>[\dXx*]+) via NPSB\.?""" +
                        """(?:\s*From:[ \t]*(?<merchant>[^\n]*[^\s]))?$NAGAD_TAIL""",
                    RegexOption.IGNORE_CASE,
                ),
                kind = TxnKind.ACCOUNT_CREDIT,
                direction = Direction.CREDIT,
                // Wallet-to-wallet over NPSB: often the user's own money moving between apps.
                transferLike = { true },
            ),
            // Send money from another Nagad user. The sender is only a phone number, so no merchant is set and
            // the full number is not kept; it may be the user's own wallet, so review asks.
            ParserRule(
                id = "nagad-money-received",
                regex = Regex(
                    """^Money Received\.?\s*Amount:\s*(?<currency>Tk)\s*$AMOUNT\s*Sender:\s*(?<account>\+?[\dXx*]+)""" +
                        """(?:\s*Ref:[^\n]*)?$NAGAD_TAIL""",
                    RegexOption.IGNORE_CASE,
                ),
                kind = TxnKind.ACCOUNT_CREDIT,
                direction = Direction.CREDIT,
                transferLike = { true },
            ),
            ParserRule(
                id = "nagad-payment",
                regex = Regex(
                    """^Payment to '(?<merchant>[^']+)' is Successful\.?\s*Amount:\s*(?<currency>Tk)\s*$AMOUNT$NAGAD_TAIL""",
                    RegexOption.IGNORE_CASE,
                ),
                kind = TxnKind.ACCOUNT_DEBIT,
                direction = Direction.DEBIT,
            ),
        ),
        // Bangla QR payments that get reversed never sent a payment SMS, so counting the reversal would
        // offset spending that was never recorded. Dropping both sides keeps totals right.
        ignore = listOf(Regex("""(?i)^Payment Reversed""")),
    )

    /**
     * Pubali Bank PLC (Bangladesh). Seen under sender ids "PUBALI BANK" and "Pubali Bank" (matched case-insensitively).
     * BDT 1000 has been debited from your account *** 357 through SAMPLE branch on 06-02-2024. A/C Bal: Cr 12345.6
     * BDT 60000 has been credited to your account ***357 through SAMPLE COURT branch on 07-09-2023. A/C Bal: Cr 12345.6
     * Messages carry only a date, so the SMS arrival time is used as the transaction time.
     */
    val PUBALI = ParserProfile(
        id = "pubali-bd",
        senderIds = setOf("PUBALI BANK"),
        defaultCurrency = "BDT",
        zone = ZoneId.of("Asia/Dhaka"),
        datePatterns = emptyList(),
        rules = listOf(
            ParserRule(
                id = "pubali-account-movement",
                regex = Regex(
                    """^(?<currency>BDT)\s*$AMOUNT has been (?<dir>debited|credited) (?:from|to) your account (?<account>[\dXx*][\dXx* ]*?) """ +
                        """through (?<merchant>.+? branch) on \d{1,2}-\d{1,2}-\d{4}\.?""" +
                        """(?:\s*A/C Bal:\s*(?<baldir>Cr|Dr)?\.?\s*(?<balance>[\d,]+(?:\.\d+)?))?""",
                    RegexOption.IGNORE_CASE,
                ),
                kind = TxnKind.ACCOUNT_DEBIT,
                direction = null,
            ),
        ),
        // A cheque "placed for collection" is pending; the credit message follows when it clears. Counting both would double it.
        ignore = listOf(Regex("""(?i)placed for collection""")),
    )

    private const val NUM = """[\d,]+(?:\.\d+)?"""
    private const val AGRANI_DATE = """(?<date>\d{1,2}-[A-Za-z]{3}-\d{4}, \d{1,2}:\d{2} [AaPp][Mm])"""
    private const val AGRANI_BRANCH = """(?:at (?<merchant>.+? BR)\s+)?"""

    /**
     * Agrani Bank PLC (Bangladesh). Sender id "AGRANI BANK".
     * Tk.1234.50 is credited to your A/C 12**34567  at SAMPLE BR on 26-Oct-2026, 11:36 AM. BAL Tk.999.00. ABL
     * Tk. 5000.00 is withdrawn by chq no. 1234567 from your A/C 12**34567 at SAMPLE BR on 10-Sep-2024, 01:25 PM. BAL Tk. 999.00. ABL
     * Taka 7200.00 is debited by clearing chq 1234567 from your A/C 12**34567 at SAMPLE BR on 16-Aug-2023, 02:32 PM. BAL 999.00 ABL
     */
    val AGRANI = ParserProfile(
        id = "agrani-bd",
        senderIds = setOf("AGRANI BANK"),
        defaultCurrency = "BDT",
        zone = ZoneId.of("Asia/Dhaka"),
        datePatterns = listOf("d-MMM-yyyy, hh:mm a", "d-MMM-yyyy, h:mm a"),
        rules = listOf(
            ParserRule(
                id = "agrani-credit",
                regex = Regex(
                    """^(?<currency>Tk)\.?\s*$AMOUNT is credited to your A/C (?<account>$MASKED)\s+$AGRANI_BRANCH""" +
                        """on $AGRANI_DATE(?: by clearing cheque)?\.?(?:\s*BAL\s*Tk\.?\s*(?<balance>$NUM))?""",
                    RegexOption.IGNORE_CASE,
                ),
                kind = TxnKind.ACCOUNT_CREDIT,
                direction = Direction.CREDIT,
            ),
            // Cheque cashed at the counter.
            ParserRule(
                id = "agrani-cheque-withdrawal",
                regex = Regex(
                    """^(?<currency>Tk)\.?\s*$AMOUNT is withdrawn by chq(?: no)?\.?\s*\S+ from your A/C (?<account>$MASKED)\s+""" +
                        """${AGRANI_BRANCH}on $AGRANI_DATE\.?(?:\s*BAL\s*Tk\.?\s*(?<balance>$NUM))?""",
                    RegexOption.IGNORE_CASE,
                ),
                kind = TxnKind.CASH_WITHDRAWAL,
                direction = Direction.DEBIT,
            ),
            // Cheque paid to someone else through clearing.
            ParserRule(
                id = "agrani-clearing-debit",
                regex = Regex(
                    """^(?:Dear Customer,\s*)?(?<currency>Taka)\s*$AMOUNT is debited by clearing chq(?: no)?\.?\s*\S+ from your A/C (?<account>$MASKED)\s+""" +
                        """${AGRANI_BRANCH}on $AGRANI_DATE\.?(?:\s*BAL\s*(?:Tk\.?\s*)?(?<balance>$NUM))?""",
                    RegexOption.IGNORE_CASE,
                ),
                kind = TxnKind.ACCOUNT_DEBIT,
                direction = Direction.DEBIT,
            ),
        ),
        ignore = listOf(
            // A deposited cheque is pending until the "credited" message arrives.
            Regex("""(?i)sent for collection"""),
            Regex("""(?i)^Your current balance is"""),
        ),
    )

    private const val IFIC_NEW_DATE = """(?<date>\d{1,2}[-/]\d{1,2}[-/]\d{4}(?: at)? \d{1,2}:\d{2}:\d{2} [AaPp][Mm])"""

    /**
     * IFIC Bank PLC (Bangladesh). Sender id "IFIC BANK". Two generations of messages:
     * Tk.40,000.00 withdrawn(Cash Txn.) from AC# 12345***6789 on 11-JUL-2024  at 11.27 AM. Available Balance:Tk.999.00.IFIC Helpline-16255
     * Tk.41,000.00 deposited(Cash Txn.) in AC# 12345***6789 on 10-JUL-2024  at 12.03 PM. Available Balance:Tk.999.00.IFIC Helpline-16255
     * 12-06-2026 7:21:43 AM\nBDT 300.00 A/C Maintenance Fee\nA/C 12345***6789\nBalance: BDT 999.00\nIFIC Helpline-16255
     * Dear Sir, Your IFIC A/C 12345***6789 credited ( Interest) by BDT 4.81 on 01/08/2024 at 00:17:04 AM. IFIC Helpline-16255.
     * The newer multi-line style is only read for the kinds seen so far (fees, VAT, charges, tax, interest);
     * anything else in that style goes to review rather than being guessed.
     */
    val IFIC = ParserProfile(
        id = "ific-bd",
        senderIds = setOf("IFIC BANK"),
        defaultCurrency = "BDT",
        zone = ZoneId.of("Asia/Dhaka"),
        datePatterns = listOf(
            "d-MMM-yyyy 'at' h.mm a",
            "dd-MM-yyyy h:mm:ss a",
            "dd/MM/yyyy 'at' h:mm:ss a",
            "dd/MM/yyyy h:mm:ss a",
        ),
        rules = listOf(
            ParserRule(
                id = "ific-cash-withdrawal",
                regex = Regex(
                    """^(?<currency>Tk)\.?\s*$AMOUNT withdrawn\(\s*(?<merchant>Cash Txn\.?)\s*\) from AC#\s*(?<account>$MASKED) on """ +
                        """(?<date>\d{1,2}-[A-Za-z]{3}-\d{4}\s+at\s+\d{1,2}\.\d{2} [AaPp][Mm])""" +
                        """(?:\.?\s*Available Balance:\s*Tk\.?\s*(?<balance>$NUM))?""",
                    RegexOption.IGNORE_CASE,
                ),
                kind = TxnKind.CASH_WITHDRAWAL,
                direction = Direction.DEBIT,
            ),
            ParserRule(
                id = "ific-withdrawn",
                regex = Regex(
                    """^(?<currency>Tk)\.?\s*$AMOUNT withdrawn\(\s*(?<merchant>[^)]+?)\s*\) from AC#\s*(?<account>$MASKED) on """ +
                        """(?<date>\d{1,2}-[A-Za-z]{3}-\d{4}\s+at\s+\d{1,2}\.\d{2} [AaPp][Mm])""" +
                        """(?:\.?\s*Available Balance:\s*Tk\.?\s*(?<balance>$NUM))?""",
                    RegexOption.IGNORE_CASE,
                ),
                kind = TxnKind.ACCOUNT_DEBIT,
                direction = Direction.DEBIT,
            ),
            ParserRule(
                id = "ific-deposited",
                regex = Regex(
                    """^(?<currency>Tk)\.?\s*$AMOUNT deposited\(\s*(?<merchant>[^)]+?)\s*\) in AC#\s*(?<account>$MASKED) on """ +
                        """(?<date>\d{1,2}-[A-Za-z]{3}-\d{4}\s+at\s+\d{1,2}\.\d{2} [AaPp][Mm])""" +
                        """(?:\.?\s*Available Balance:\s*Tk\.?\s*(?<balance>$NUM))?""",
                    RegexOption.IGNORE_CASE,
                ),
                kind = TxnKind.ACCOUNT_CREDIT,
                direction = Direction.CREDIT,
            ),
            ParserRule(
                id = "ific-new-charge",
                regex = Regex(
                    """^$IFIC_NEW_DATE\s+(?<currency>BDT)\s*$AMOUNT (?<merchant>[^\n]*?\b(?:Fee|Charge|Vat|Tax|Duty)\b[^\n]*?)\s*(?:\n|$)""" +
                        """(?:[\s\S]*?Balance:\s*BDT\s*(?<balance>$NUM))?""",
                    RegexOption.IGNORE_CASE,
                ),
                kind = TxnKind.ACCOUNT_DEBIT,
                direction = Direction.DEBIT,
            ),
            ParserRule(
                id = "ific-new-interest",
                regex = Regex(
                    """^$IFIC_NEW_DATE\s+(?<currency>BDT)\s*$AMOUNT (?<merchant>Interest)\s*(?:\n|$)""" +
                        """(?:[\s\S]*?Balance:\s*BDT\s*(?<balance>$NUM))?""",
                    RegexOption.IGNORE_CASE,
                ),
                kind = TxnKind.ACCOUNT_CREDIT,
                direction = Direction.CREDIT,
            ),
            ParserRule(
                id = "ific-credited",
                regex = Regex(
                    """^(?:Dear \w+,\s*)?Your IFIC A/C (?<account>$MASKED) credited\s*\(\s*(?<merchant>[^)]+?)\s*\) by (?<currency>BDT)\s*$AMOUNT on """ +
                        """(?<date>\d{1,2}/\d{1,2}/\d{4} at \d{1,2}:\d{2}:\d{2} [AaPp][Mm])""",
                    RegexOption.IGNORE_CASE,
                ),
                kind = TxnKind.ACCOUNT_CREDIT,
                direction = Direction.CREDIT,
            ),
        ),
        ignore = listOf(Regex("""(?i)^Dear Customer, Balance of A/C""")),
    )

    val all: List<ParserProfile> = listOf(EBL, TALLYPAY, NAGAD, PUBALI, AGRANI, IFIC)

    fun forSender(sender: String): ParserProfile? = all.firstOrNull { it.matchesSender(sender) }
}
