package com.koolicream.zelu

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Two HDFC card alerts that never say "spent": a card used by UPI, and one charged without a code. Made-up messages only. */
class HdfcCardSmsTest {
    private val bank = "AX-HDFCBK-S"; private val at = Dates.parse("2026-12-18").timeInMillis + 50_000_000L
    private val upi = "Txn Rs.320.00 On HDFC Bank Card 4821 At freshmart@ptys by UPI 635212345678 On 18-12 Not You? Call 18002586161/SMS BLOCK CC 4821 to 7308080808"
    private val noCode = "Rs.450.00 without OTP/PIN HDFC Bank Card x4821 At BOOK CORNER On 18-12-2026. Not you?Block&Reissue:Call 18002586161/SMS BLOCK CC 4821 to 7308080808"
    private fun read(m: String, from: String = bank, ms: Long = at) = Parser.parseSms(m, ms, from)
    private fun row(m: String, from: String = bank, ms: Long = at): Row { val t = read(m, from, ms) ?: throw AssertionError("not read: $m"); val k = Classifier.classify(t, emptyList())
        return Row(t.id, t.date, t.paise, t.direction, t.counterparty, t.ref, t.raw, t.source, t.account, k.kind, k.category, t.ms) }
    /** As the ledger does: one row to an id, then what is told twice. */
    private fun ledger(vararg r: Row) = Reconcile.dedupEchoes(Reconcile.dedupBillers(Reconcile.canonicalizeAccounts(r.associateBy { it.id }.values.toList())))

    @Test fun aCardUsedByUpiIsASpendOnThatCard() {
        val t = read(upi)!!
        assertEquals(320.0, t.amount, 0.0); assertEquals(Dir.DEBIT, t.direction); assertEquals("HDFC CC 4821", t.account); assertEquals("635212345678", t.ref); assertEquals("2026-12-18", t.date)
        assertEquals(upi, t.raw)                                                        // kept in the bank's own words
        assertEquals(Kind.EXPENSE, row(upi).kind)
        assertTrue(!Parser.isNotAPayment(upi, bank)); assertNull(Parser.parseReminder(upi, at, bank))
        for (m in listOf("Txn Rs.1,249 On HDFC Bank Card x4821 At Q12345678@ybl by UPI 635212345679 On 18-12", "ALERT: Txn Rs.20.00 On HDFC Bank Credit Card 4821 At MR TEA STALL by UPI Ref No 635212345670 On 18-12", "Txn INR 75.50 on HDFC Bank RuPay Credit Card XX4821 at bharatpe.900@fbpe by UPI 635212345671 On 18-12-26"))
            assertEquals(m, "HDFC CC 4821", read(m)?.account)
        assertEquals(1249.0, read("Txn Rs.1,249 On HDFC Bank Card x4821 At Q12345678@ybl by UPI 635212345679 On 18-12")!!.amount, 0.0)
    }

    @Test fun aCardChargedWithoutACodeIsASpendOnThatCard() {
        val t = read(noCode)!!
        assertEquals(450.0, t.amount, 0.0); assertEquals(Dir.DEBIT, t.direction); assertEquals("HDFC CC 4821", t.account); assertEquals("2026-12-18", t.date); assertEquals(noCode, t.raw)
        assertTrue(t.counterparty.orEmpty().contains("book corner", true)); assertEquals(Kind.EXPENSE, row(noCode).kind)
        assertEquals("Netflix", read("Rs.649 without OTP/PIN HDFC Bank Card x4821 At NETFLIX On 2026-12-18:09:10:11 Not you?Block&Reissue:Call 18002586161")?.counterparty)
        assertEquals(99.0, read("Rs.99.00 without PIN/OTP on HDFC Bank Card XX4821 At GOOGLE On 18-12-2026")!!.amount, 0.0)
        // The same alert for a debit card is the bank account's.
        assertTrue(!read(noCode.replace("BLOCK CC", "BLOCK DC"))!!.account.contains("CC"))
    }

    @Test fun lookAlikesAreNoSpend() {
        for (m in listOf(
            "Txn Rs.320.00 On HDFC Bank Card 4821 At freshmart@ptys by UPI 635212345678 On 18-12 declined due to insufficient limit",
            "Txn Rs.320.00 On HDFC Bank Card 4821 At freshmart@ptys by UPI 635212345678 On 18-12 has failed. Amount not debited",
            "Declined! Txn Rs.320.00 On HDFC Bank Card 4821 At freshmart@ptys by UPI 635212345678: wrong UPI PIN",
            "Rs.450.00 without OTP/PIN HDFC Bank Card x4821 At BOOK CORNER On 18-12-2026 unsuccessful",
            "Rs.450.00 without OTP/PIN HDFC Bank Card x4821 At NETFLIX will be charged on 20-12-2026",
            "Txn Rs.320.00 On HDFC Bank Card 4821 At freshmart@ptys by UPI 635212345678 is pending",
            "Rs.450.00 without OTP/PIN HDFC Bank Card x4821 At BOOK CORNER On 18-12-2026 was declined. Call 18002586161",
            "Rs.450.00 without OTP/PIN HDFC Bank Card x4821 At BOOK CORNER is not approved. Transaction declined",
            "Pay up to Rs.5000 without OTP/PIN on your HDFC Bank Card x4821 at over 1 lakh shops. T&C apply",
            "Now pay Rs.5,000 without OTP/PIN with HDFC Bank Card x4821 at any shop. Tap and go!",
            "Rs.5000 without OTP/PIN is the new tap limit on HDFC Bank Card x4821",
            "Get 5% cashback on every Txn above Rs.100 On HDFC Bank Card 4821 by UPI. Offer valid till 31-12",
            "Link HDFC Bank Card 4821 to UPI and get Rs.100 cashback on your first Txn by UPI",
            "OTP is 482913 for txn of Rs.320.00 on HDFC Bank Card 4821 at FRESHMART. Do not share it with anyone",
            "HDFC Bank Credit Card XX4821 Statement: Total due: Rs.18,240.00 Min.due: Rs.910.00 Due date: 05-01-2027",
            "Reminder: Rs.18,240.00 is due on HDFC Bank Card 4821. Pay by UPI before 05-01-2027",
        )) assertNull("read as a payment: $m", read(m))
    }

    @Test fun aSpendSentBackIsMoneyComingBack() {
        for (end in listOf("has been reversed", "refunded")) { val r = row("Txn Rs.320.00 On HDFC Bank Card 4821 At freshmart@ptys by UPI 635212345678 On 18-12 $end"); assertEquals(end, Kind.REFUND, r.kind); assertEquals(end, Dir.CREDIT, r.direction) }
        assertEquals(320.0, read("Txn Rs.320.00 On HDFC Bank Card 4821 At SRI SAI M.G. ROAD by UPI 635212345678 On 18-12. Avl Lmt: Rs.45,000")!!.amount, 0.0)
    }

    @Test fun payingTheCardsBillByUpiIsNoSpend() {
        val got = row("DEAR HDFCBANK CARDMEMBER, PAYMENT OF Rs. 18240.00 RECEIVED TOWARDS YOUR CREDIT CARD ENDING WITH 4821 ON 16-12-2026.YOUR AVAILABLE LIMIT IS RS. 181760.00")
        assertEquals(Dir.CREDIT, got.direction); assertTrue(got.kind != Kind.EXPENSE)
        assertTrue(row("Rs.18240.00 debited from a/c **5997 on 16-12-26 for Credit Card payment XX4821 (UPI Ref No 635000000001)").kind != Kind.EXPENSE)
    }

    @Test fun oneSpendToldTwiceCountsOnce() {
        val b = row(upi)
        // The same message again, and the same spend from another sender with the reference.
        assertEquals(1, ledger(b, row(upi, "JD-HDFCBK-S", at + 60_000)).size)
        val withRef = row("Rs.320.00 paid to Fresh Mart from HDFC Bank Credit Card XX4821 on 18-12-26. UPI Ref No 635212345678", "VM-PHONPE", at + 30_000)
        assertEquals("HDFC CC 4821", withRef.account); assertEquals(1, ledger(b, withRef).size)
        // The app's note without a reference: the bank's stays.
        val app = row("Rs.320.00 paid to Fresh Mart from HDFC Bank Credit Card XX4821 on 18-12-26 using PhonePe", "VM-PHONPE", at + 30_000)
        assertEquals(listOf(b.id), ledger(b, app).map { it.id }); assertEquals(listOf(b.id), ledger(app, b).map { it.id })
    }

    @Test fun twoSpendsStayTwo() {
        val a = row(upi); val again = row(upi.replace("635212345678", "635212349999"), ms = at + 120_000)
        assertEquals(2, ledger(a, again).size)
        fun app(ms: Long, card: String = "4821") = row("Rs.320.00 paid to Fresh Mart from HDFC Bank Credit Card XX$card on 18-12-26 using PhonePe", "VM-PHONPE", ms).let { it.copy(id = it.id + ms) }
        assertEquals(2, ledger(a, again, app(at + 10_000), app(at + 130_000)).size)      // two, each told twice
        assertEquals(2, ledger(a, app(at + 3 * 3_600_000L)).size)                        // hours later
        assertEquals(2, ledger(a, app(at + 10_000, "7003")).size)                        // another card
        assertEquals(2, ledger(a, row(noCode.replace("450.00", "320.00"), ms = at + 10_000)).size)   // the bank's own two messages
        assertNotNull(read(noCode))
    }
}
