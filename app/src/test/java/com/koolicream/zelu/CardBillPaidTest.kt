package com.koolicream.zelu

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** A card's bill paid from the bank account is no new spend, also when the message never says "payment" or "bill". Made-up messages only. */
class CardBillPaidTest {
    private val at = Dates.parse("2026-12-16").timeInMillis + 50_000_000L
    private fun row(m: String, from: String = "AX-HDFCBK-S", ms: Long = at): Row { val t = Parser.parseSms(m, ms, from) ?: throw AssertionError("not read: $m"); val k = Classifier.classify(t, emptyList())
        return Row(t.id, t.date, t.paise, t.direction, t.counterparty, t.ref, t.raw, t.source, t.account, k.kind, k.category, t.ms) }
    private fun spent(vararg r: Row) = Analytics.summarize(Reconcile.detectSelfTransfers(Reconcile.walletSpends(Reconcile.dedupEchoes(Reconcile.dedupBillers(Reconcile.canonicalizeAccounts(r.toList())))))).spent
    private val paid = "Rs.18240.00 debited from a/c **5997 on 16-12-26 towards HDFC Bank Credit Card XX4821 (UPI Ref No 635000000001)"

    @Test fun moneySentToACardIsItsBill() {
        for (m in listOf(paid,
            "Rs.5000.00 debited from HDFC Bank A/c XX5997 on 16-12-26 to your ICICI Bank Credit Card XX7003. Ref 635000000002",
            "INR 9,870.00 debited from A/c XX5997 on 16-12-26 towards Axis Bank Credit Card no. XX4455",
            "Rs.4000 debited from a/c XX5997 on 16-12-26 for Credit Card ending 8877",
            "Rs.4000 debited from a/c XX5997 on 16-12-26 towards SBI Credit Card ending with 5544",
        )) row(m).let { assertEquals(m, Kind.TRANSFER to "Card bill", it.kind to it.category); assertTrue(m, !it.account.contains("CC")) }
    }

    @Test fun itCountsNeitherAloneNorWithTheCardsOwnMessage() {
        val card = row("DEAR HDFCBANK CARDMEMBER, PAYMENT OF Rs. 18240.00 RECEIVED TOWARDS YOUR CREDIT CARD ENDING WITH 4821 ON 16-12-2026.YOUR AVAILABLE LIMIT IS RS. 181760.00", ms = at + 60_000)
        assertEquals(0.0, spent(row(paid)), 0.0); assertEquals(0.0, spent(row(paid), card), 0.0)
        // As the wording Zelu already knew.
        val known = row(paid.replace("towards HDFC Bank Credit Card XX4821", "for Credit Card payment XX4821"))
        assertEquals(row(paid).kind to row(paid).category, known.kind to known.category)
    }

    @Test fun lookAlikesStillCount() {
        for (m in listOf(
            "Rs.899.00 spent on your SBI Credit Card ending 5544 at AMAZON on 16/12/26",
            "Rs.320.00 paid to Fresh Mart from HDFC Bank Credit Card XX4821 on 16-12-26. UPI Ref No 635000000003",
            "Rs.320.00 paid to Swiggy using HDFC Credit Card XX4821 on 16-12-26",
            "Txn Rs.320.00 On HDFC Bank Card 4821 At freshmart@ptys by UPI 635000000004 On 16-12 Not You? Call 18002586161/SMS BLOCK CC 4821 to 7308080808",
            "Rs.590.00 debited from a/c XX5997 on 16-12-26 towards annual fee of HDFC Bank Credit Card XX4821",
            "Rs.590.00 debited from a/c XX5997 on 16-12-26 towards HDFC Bank Credit Card XX4821 annual fee",
            "Rs.450.00 debited from a/c **5997 on 16-12-26 to VPA creditcardcafe@ybl (UPI Ref No 635000000005)",
        )) assertEquals(m, Kind.EXPENSE, row(m).kind)
        // A person and a loan's EMI are never a card bill.
        for (m in listOf("Rs.4821.00 debited from a/c **5997 on 16-12-26 to RAMESH KUMAR A/c XX4821 (UPI Ref No 635000000006)", "Sent Rs.4000.00 From HDFC Bank A/C *5997 To ANITA RAO On 16/12/26 Ref 635000000007",
            "Rs.15000.00 debited from HDFC Bank A/c XX5997 on 16-12-26 towards EMI for Loan A/c XX4821", "Rs.2500.00 debited from a/c XX5997 on 16-12-26 towards EMI of loan on Credit Card XX4821"))
            assertTrue(m, row(m).category != "Card bill")
    }
}
