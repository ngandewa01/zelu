package com.koolicream.zelu

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** Pay stands only on a bill whose UPI ID a payment of yours has told. Made-up names and IDs only. */
class UpiPayTest {
    private var n = 0
    private fun row(who: String, date: String, raw: String, source: String = "AX-HDFCBK-S", dir: Dir = Dir.DEBIT) = Row("r${n++}", date, 150000, dir, who, null, raw, source, "HDFC 0001", Kind.EXPENSE, "Health", 0)
    private fun bill(name: String = "Fit Zone", source: String = "repeat", min: Double? = null, account: String = "", raw: String = "") = Reminder("b", "2026-12-20", 1500.0, min, name, account, true, raw, source)
    private val sent = "Rs.1500.00 debited from A/c XX0001 on 20-11-26 to VPA fitzone@example UPI Ref 000000000000."

    @Test fun theIdTheMoneyWentTo() {
        assertEquals("fitzone@example", paidToId(sent)); assertEquals("asha.rao-1@example", paidToId("Sent Rs.200 from A/c XX0001 to asha.rao-1@example on 01-12-26"))
        assertEquals("two IDs: the one it went to", "fitzone@example", paidToId("Rs 1500 paid from me@example to VPA fitzone@example. Ref 0"))
        assertNull("two IDs and no word on which", paidToId("UPI txn me@example fitzone@example Rs 1500")); assertNull("your own", paidToId("Rs 1500 debited from VPA me@example. Ref 0"))
        assertNull("no email address", paidToId("Paid to Fit Zone. Help: care@fitzone.com")); assertNull(paidToId("Paid Rs 1500 at FIT ZONE")); assertNull(paidToId(""))
    }

    @Test fun theNewestPaymentThatNamesOneSpeaks() {
        val old = row("Fit Zone", "2026-10-20", sent.replace("fitzone@", "oldzone@")); val new = row("FIT ZONE", "2026-11-20", sent); val card = row("Fit Zone", "2026-12-01", "Spent Rs 1500 on card at FIT ZONE")
        assertEquals(PayTo("fitzone@example", "2026-11-20"), payTo(bill(), false, "HDFC 0001", card, listOf(old, new, card)))
    }

    @Test fun neverSomeoneElses() {
        val other = row("Fit Zone Pune", "2026-12-02", sent.replace("fitzone@", "other@")); val mine = row("Fit Zone", "2026-11-20", "Paid Rs 1500 to Fit Zone")
        assertNull(payTo(bill(), false, "HDFC 0001", mine, listOf(mine, other)))
        assertNull("money that came in", payTo(bill(), false, "HDFC 0001", mine, listOf(mine, row("Fit Zone", "2026-12-02", sent, dir = Dir.CREDIT))))
        assertNull("one you typed in", payTo(bill(), false, "HDFC 0001", mine, listOf(mine, row("Fit Zone", "2026-12-02", sent, source = "manual"))))
    }

    @Test fun neverFromTheBillsOwnMessage() {
        // Anyone can send "your bill is due, pay at x@y": without a payment of yours behind it, there is no Pay.
        assertNull(payTo(bill(raw = "Your gym bill of Rs 1500 is due. Pay to thief@example"), false, null, null, emptyList()))
        val paid = row("Fit Zone", "2026-11-20", "Paid Rs 1500 to Fit Zone"); assertNull(payTo(bill(raw = "Pay to thief@example"), false, "HDFC 0001", paid, listOf(paid)))
    }

    @Test fun noneOnAutopayCashCardsAndLoans() {
        val r = row("Fit Zone", "2026-11-20", sent); val l = listOf(r)
        assertNull(payTo(bill(), true, "HDFC 0001", r, l)); assertNull(payTo(bill(), false, CASH, r, l)); assertNull(payTo(bill(source = "loan", raw = "EMI loan"), false, "HDFC 0001", r, l))
        assertNull(payTo(bill(min = 100.0, account = "HDFC CC 1357"), false, "HDFC 0001", r, l))
        assertEquals("A tap copies the UPI ID and opens the app. Paste it there and type ₹1,500.", payHelp("₹1,500"))
    }
}
