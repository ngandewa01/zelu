package com.koolicream.zelu

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** What 1.5.75 read right and a later, stricter rule lost. Every message here is made up. */
class OldFiltersTest {
    private val ms = 1798468200000L   // 28 Dec 2026
    private fun read(t: String, from: String = "AX-HDFCBK-S"): Txn? =
        if (!Parser.isFinancialSender(from) || Parser.hasSuspiciousLink(t, from)) null else Parser.parseSms(t, ms, from)
    private fun cat(t: Txn) = Classifier.classify(t, emptyList()).category

    private val card = "Spent INR 640 Axis Bank Card no. XX4455 28-12-26 13:01:22 IST ZOMATO Avl Limit: INR 1,18,670."
    private val upi = "Rs.640.00 debited from HDFC Bank A/c XX8352 on 28-12-26 to ZOMATO (UPI Ref No 636200002222)."

    @Test fun aLineAfterAFinishedPaymentDoesNotDropIt() {
        val lines = listOf("You have earned 12 reward points on this transaction.", "Your reward points balance is 1,204.", "Do not disclose your PIN or CVV to anyone.",
            "Never share your OTP, PIN or security code with anyone.", "View your summary in the app.", "Manage your international transactions on the app.",
            "For interest certificate or Form 16A, visit NetBanking.", "Convert it to EMI in the app.", "Reply EMI to split this bill.",
            "If this was not approved by you, call 18000000000.", "If the transaction is not processed by you, call 18000000000.", "Charges may be levied for late payment.",
            "If payment was not successful for the shop, money returns in 3 days.", "Autopay paused? Restart it in the app.")
        val lost = lines.flatMap { l -> listOf(card, upi).map { "$it $l" } }.filter { t -> read(t)?.let { it.amount == 640.0 && it.counterparty == "Zomato" } != true }
        assertEquals(emptyList<String>(), lost)
    }

    @Test fun whoWasPaidIsNotWhatHappened() {
        assertEquals("REWARD POINTS CAFE", read("Rs.355.00 debited from HDFC Bank A/c XX8352 on 28-12-26 to REWARD POINTS CAFE (UPI Ref No 636200003300)")?.counterparty)
        assertEquals("TIMED OUT CAFE", read("Rs.355.00 spent on your SBI Credit Card ending 7788 at TIMED OUT CAFE on 28/12/26. Trxn. not done by you? Report at https://sbicard.com/Dispute", "JM-SBICRD-S")?.counterparty)
    }

    @Test fun whatTheStricterRulesCaughtStaysOut() {
        for (t in listOf("You spent Rs.18,499 at CROMA on 26-12-26 on HDFC Bank Card XX1291. Turn it into 6 easy instalments of Rs.3,199. Reply EMI 1291.",
            "Rs.18,499 spent on HDFC Bank Card XX1291 at CROMA on 26-12-26. Convert it to EMI at 14% now. Reply EMI 1291.",
            "Rs.500.00 debited from A/c XX8352 on 28-12-26 to VPA shop@ybl. The payment was not approved. Ref 636200001111",
            "Secure code 118822 for Rs.6,499.00 at AJIO, HDFC Bank Card XX1291, 28-12-26 13:01. Do not disclose.",
            "500 reward points credited to your HDFC Bank Card XX1291 on 28-12-26, worth Rs.125. Redeem now.",
            "Your mandate of Rs.649.00 for NETFLIX, debited monthly from A/c XX8352, is cancelled on 28-12-26. Ref 636200001112",
            "You have spent Rs.42,300 on your HDFC Bank Card XX1291 this quarter till 28-12-26. Spend Rs.7,700 more to earn a voucher.")) assertNull(t, read(t))
    }

    @Test fun aCardAlertThatEndsWithTheTimeZoneNamesTheShop() =
        assertEquals("SHARMA TEXTILES", read("Alert: You've spent INR 812.00 on your AMEX card ** 31007 at SHARMA TEXTILES on 28 December 2026 at 08:15 PM IST. Call 18000000000 if this was not made by you.", "VM-AMEXIN-S")?.counterparty)

    @Test fun aTollIsNamedAfterItsPlaza() {
        assertEquals("NELAMANGALA TOLL PLAZA", read("Rs.135.00 has been deducted from your ICICI Bank FASTag for toll at NELAMANGALA TOLL PLAZA on 18-10-26. Avl bal Rs.450.00", "VM-ICICIT-S")?.counterparty)
        assertEquals("Khed Shivapur Toll Plaza", read("Dear Customer, Rs.65.00 has been paid from your ICICI Bank FASTag linked to vehicle MH12AB1234 at Khed Shivapur Toll Plaza on 18-10-2026 14:22. Avl Bal: Rs.435.50.", "JD-ICICIT")?.counterparty)
    }

    @Test fun aPlaceNamedAfterACollegeOrHospitalIsWhatItSells() {
        val want = mapOf("COLLEGE ROAD PETROL PUMP" to "Fuel", "COLLEGE CANTEEN" to "Food", "HOSPITAL ROAD CAFE" to "Food", "SCHOOL VIEW RESTAURANT" to "Food",
            "UNIVERSITY CAFE" to "Food", "INSTITUTE OF HAIR SALON" to "Personal care", "SEVA SADAN SCHOOL" to "Education", "CITY HOSPITAL" to "Health",
            "BALAJI MEDICAL AND GENERAL STORES" to "Health", "SCHOOL BOOK DEPOT" to "Education", "COLLEGE OF PHARMACY" to "Education")
        assertEquals(want, want.keys.associateWith { n -> cat(Txn("t", "2026-12-28", 50000, Dir.DEBIT, n, null, "Rs.500.00 debited from A/c XX8352 on 28-12-26 to $n. Ref 636200009999", "AX-HDFCBK-S", "HDFC 8352", 0L)) })
    }

    @Test fun aWebShopIsNotALinkToFollow() {
        for (w in listOf("WWW.FLIPKART.COM", "AMAZON.IN", "irctc.co.in")) for (l in listOf("Not you? Click to block: call 18000000000", "To get your card blocked, call 18000000000", "Please verify in the app if this was not you."))
            assertEquals("$w $l", 1499.0, read("INR 1,499.00 spent on your IndusInd Card XX1234 on 28-12-2026 10:20:11 am at $w. Avl Lmt: INR 60,000.00. $l", "VM-INDUSB-S")?.amount ?: 0.0, 0.0)
        for (t in listOf("Rs.9,999 debited from A/c XX1234 on 28-12-26 for PAN penalty. Update PAN at sbi-pan-update.example.com to reverse. Ref 636200001115",
            "Rs.4,999 debited from A/c XX1234 on 28-12-26 at sbi-refund.example.com/verify. Click to reverse.")) assertNull(t, read(t, "VM-SBIINB-S"))
    }

    @Test fun aBanksOwnSiteIsNoTrap() {
        for (l in listOf("Card blocked? Visit www.hdfcbank.com", "Click hdfcbank.com to block.", "To verify, log in at hdfc.bank.in."))
            assertEquals(l, "Zomato", read("$upi $l")?.counterparty)
        for (l in listOf("Click www.hdfcbank.com.evil.example.in to block.", "Click hdfcbank-help.com to block.", "Click help.xyz/hdfcbank.com to block.")) assertNull(l, read("$upi $l"))
    }

    @Test fun aThirdPartyMandateIsNamedAfterTheCompany() =
        assertEquals("Groww", read("Rs.2083.00 debited from a/c x4412 on 18-10-26 Info: ACH-DR-TP ACH GROWW-NE1234567890. Avl Bal Rs.11,240.75 -Kotak Bank", "VK-KOTAKB-S")?.counterparty)

    private fun row(body: String, from: String = "AX-HDFCBK-S"): Row = read(body, from)!!.let { t ->
        val c = Classifier.classify(t, emptyList()); Row(t.id, t.date, t.paise, t.direction, t.counterparty, t.ref, t.raw, t.source, t.account, c.kind, c.category, t.ms) }

    @Test fun moneyMovedToYourOtherBankIsNotSpentOrEarned() {
        val out = { n: String -> row("Rs.10,000.00 debited from HDFC Bank A/c XX8352 on 28-12-26 by IMPS to $n") }
        val back = { n: String -> row("Dear SBI User, your A/c X1234-credited by Rs.10000.00 on 28Dec26 transfer from $n -SBI", "VM-SBIUPI-S") }
        for ((a, b) in listOf("ASHA R KULKARNI" to "ASHA R KULKARNI", "ASHA R KULKARNI" to "KULKARNI ASHA R", "ASHA KULKARNI" to "MRS ASHA RAMESH KULKARNI"))
            assertEquals("$a / $b", listOf(Kind.TRANSFER, Kind.TRANSFER), Reconcile.detectSelfTransfers(listOf(out(a), back(b))).map { it.kind })
        for ((a, b) in listOf("RAMESH LANDLORD" to "BLUE SKY DESIGNS", "ASHA KULKARNI" to "SUNIL KULKARNI", "ASHA" to "ASHA KULKARNI"))
            assertEquals("$a / $b", listOf(Kind.EXPENSE, Kind.INCOME), Reconcile.detectSelfTransfers(listOf(out(a), back(b))).map { it.kind })
    }

    @Test fun aLineRightAfterHdfcsReferenceDropsNothing() {
        for (gap in listOf("\n", " ")) for (l in listOf("You have earned 12 reward points on this transaction.", "If this was not approved by you, call 18000000000.", "Never share your OTP, PIN or security code with anyone.", "Not You? Call 18000000000"))
            assertEquals(l, "Zomato" to 640.0, read("Sent Rs.640.00${gap}From HDFC Bank A/C *8352${gap}To Zomato${gap}On 28/12/26${gap}Ref 636200000640$gap$l")?.let { it.counterparty to it.amount })
    }

    @Test fun moneyFromYourselfIsAMoveInBothBanks() {
        val out = row("Sent Rs.9100.00 From HDFC Bank A/C *8352 To ASHA KULKARNI On 28/12/26 Ref 636200009100 Not You? Call 18000000000")
        val into = row("Dear Customer, Acct XX777 is credited with Rs 9100.00 on 28-Dec-26 from MRS ASHA RAMESH KULKARNI. UPI:636200009100-ICICI Bank.", "AX-ICICIT-S")
        for (c in listOf(into, into.copy(kind = Kind.TRANSFER, category = "Transfer"))) for (ref in listOf(into.ref, null))
            assertEquals("${c.kind} $ref", listOf(Kind.TRANSFER, Kind.TRANSFER), Reconcile.detectSelfTransfers(listOf(out, c.copy(ref = ref))).map { it.kind })
        val rent = row("Sent Rs.9100.00 From HDFC Bank A/C *8352 To RAMESH LANDLORD On 28/12/26 Ref 636200009111 Not You? Call 18000000000")
        assertEquals(Kind.EXPENSE, Reconcile.detectSelfTransfers(listOf(rent, into.copy(kind = Kind.TRANSFER, category = "Transfer", ref = null)))[0].kind)
    }

    @Test fun aShopsReceiptAndTheBanksDebitAreOnePayment() {
        val bank = row("Sent Rs.599.00\nFrom HDFC Bank A/C *8352\nTo AIRTEL\nOn 28/12/26\nRef 636200000002")
        val second = row("Sent Rs.599.00\nFrom HDFC Bank A/C *8352\nTo AIRTEL\nOn 28/12/26\nRef 636200000003")
        val receipt = row("Your payment of Rs.599 for Airtel mobile 98XXXXXX01 has been received. Txn ID 778899001122.", "AD-AIRTEL-S")
        assertEquals(listOf(bank.id), Reconcile.dedupBillers(listOf(receipt, bank)).map { it.id })
        assertEquals(listOf(bank.id), Reconcile.dedupBillers(listOf(bank, receipt)).map { it.id })
        assertEquals(listOf(bank.id, second.id), Reconcile.dedupBillers(listOf(bank, second, receipt)).map { it.id })
        assertEquals(listOf(receipt.id), Reconcile.dedupBillers(listOf(receipt)).map { it.id })
    }

    @Test fun anEmiSentToAnotherBanksLoanCarriesTheLoansName() =
        assertEquals("UNION Loan 0455", read("Rs.31,200.00 debited from HDFC Bank A/c XX8352 on 28-12-26 to UNION BANK LOAN 0455 (UPI Ref No 636200000012)")?.counterparty)
}
