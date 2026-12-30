package com.koolicream.zelu

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

// The payment page and the shop page: how it was paid, what can be linked, equal shares, visits and months.
class PayLinksTest {
    private val today = "2026-12-20"
    private var n = 0
    private fun row(who: String?, amount: Double, date: String = today, time: String = "10:00", kind: Kind = Kind.EXPENSE, cat: String = "Food", id: String = "r" + n++, account: String = "HDFC 0000", raw: String = "Paid at $time", source: String = "HDFCBK") =
        Row(id, date, paiseOf(amount), if (kind == Kind.INCOME || kind == Kind.REFUND) Dir.CREDIT else Dir.DEBIT, who, null, raw, source, account, kind, cat, 0)
    private fun ids(l: List<Row>) = l.map { it.id }

    @Test fun howItWasPaid() {
        assertEquals("HDFC card", payMethod(row("A", 1.0, account = "HDFC CC 0000"))); assertEquals("UPI", payMethod(row("A", 1.0, raw = "sent via UPI")))
        assertEquals("Cash", payMethod(row("A", 1.0, account = "Cash"))); assertEquals("Cash", payMethod(row("A", 1.0, account = "", source = "manual")))
        assertEquals("SBI", payMethod(row("A", 1.0, account = "SBI 0000"))); assertEquals("", payMethod(row("A", 1.0, account = "")))
    }

    @Test fun theUpiIdInAMessage() {
        assertEquals("chai.stall-1@okaxis", upiIdIn("Rs 30 debited from A/c XX0000 to VPA chai.stall-1@okaxis. UPI Ref 000000000000."))
        assertNull(upiIdIn("Questions? Write to help@samplebank.com")); assertNull(upiIdIn("Paid at 10:00"))
    }

    @Test fun refundsComeWithinThirtyDaysAndAreNoLargerThanThePayment() {
        val t = row("Myntra", 1000.0, "2026-11-10")
        val rows = listOf(t, row("Myntra", 1000.0, "2026-11-20", kind = Kind.REFUND, cat = "Refund", id = "same"), row("Asha", 900.0, "2026-11-12", kind = Kind.INCOME, id = "other"), row("Myntra", 1001.0, "2026-11-20", kind = Kind.INCOME),
            row("Myntra", 500.0, "2026-11-09", kind = Kind.REFUND), row("Myntra", 500.0, "2026-12-11", kind = Kind.REFUND), row("Office", 800.0, "2026-11-20", kind = Kind.INCOME, cat = "Salary"), row("Myntra", 300.0, "2026-12-10", kind = Kind.REFUND, id = "last"), row("Myntra", 200.0, "2026-11-20", kind = Kind.REFUND, id = "taken"))
        assertEquals(listOf("same", "last", "other"), ids(refundChoices(t, rows, setOf("taken"))))
    }

    @Test fun aRefundLooksBackForWhatItPaysBack() {
        val r = row("Myntra", 400.0, kind = Kind.REFUND)
        val rows = listOf(r, row("Myntra", 1000.0, "2026-12-01", id = "a"), row("Ajio", 400.0, "2026-12-10", id = "b"), row("Myntra", 399.0, "2026-12-10"), row("Myntra", 500.0, "2026-11-01"), row("Myntra", 500.0, "2026-12-21"))
        assertEquals(listOf("a", "b"), ids(purchaseChoices(r, rows)))
    }

    @Test fun duplicatesAreTheSameAmountTheSameWayWithinThreeDays() {
        val t = row("Swiggy", 384.0)
        val rows = listOf(t, row("UPI payment", 384.0, id = "b"), row("SWIGGY", 384.0, "2026-12-17", id = "a"), row("Swiggy", 384.0, "2026-12-16"), row("Swiggy", 385.0), row("Swiggy", 384.0, kind = Kind.INCOME), row("Swiggy", 384.0, kind = Kind.IGNORE, cat = "Duplicate"))
        assertEquals(listOf("a", "b"), ids(duplicateChoices(t, rows)))
    }

    @Test fun aTwinIsTheSameShopAndAmountUpToTenMinutesEarlier() {
        val t = row("Swiggy", 384.0, time = "19:42"); val before = row("swiggy", 384.0, time = "19:35")
        assertEquals(before to 7, likelyTwin(t, listOf(t, before))); assertNull("only the later one asks", likelyTwin(before, listOf(t, before)))
        assertNull(likelyTwin(t, listOf(t, row("Swiggy", 384.0, time = "19:31")))); assertNull(likelyTwin(t, listOf(t, row("Swiggy", 384.0, "2026-12-19", "19:40"))))
        assertNull(likelyTwin(row(null, 1.0), listOf(row(null, 1.0))))
    }

    @Test fun equalSharesAreWholeRupeesAndYoursTakesTheRest() {
        assertEquals(33400L to listOf(33300L, 33300L), equalShares(100000, 2))
        assertEquals("every paisa is somebody's", 100050L, equalShares(100050, 3).let { (y, o) -> y + o.sum() })
        assertEquals(34L to listOf(33L, 33L), equalShares(100, 2)); assertEquals(500L to emptyList<Long>(), equalShares(500, 0))
    }

    @Test fun yourShareIsWhatTheOthersLeave() { assertEquals(40000L, yourShare(100000, listOf(30000, 30000))); assertEquals(0L, yourShare(100, listOf(100))); assertNull(yourShare(100, listOf(101))) }

    private fun visits(vararg r: Row, facts: PayFacts = PayFacts()) = payItems(r.toList(), facts)

    @Test fun aShopCardCountsVisitsTheMonthAndTheTotal() {
        val l = visits(row("Swiggy", 100.0, "2026-10-05"), row("SWIGGY", 200.0, "2026-12-02"), row("Swiggy", 300.0, id = "now"), row("Swiggy", 300.0, kind = Kind.IGNORE, cat = "Duplicate", time = "10:01"), row("Zomato", 50.0), row("Swiggy", 20.0, kind = Kind.INCOME))
        val i = l.first { it.id == "now" }; val c = shopCard(i, sameShop(i, l), today)
        assertEquals(3, c.nth); assertEquals(3, c.visits); assertEquals(2, c.inMonth); assertEquals(60000L, c.total)
        assertEquals(listOf(0L, 0L, 0L, 10000L, 0L, 50000L), c.months.map { it.paise }); assertEquals("2026-12", c.months.last().month)
    }

    @Test fun anOldPaymentsBarsEndWithItsOwnMonth() {
        val l = visits(row("Swiggy", 100.0, "2026-03-05", id = "old"), row("Swiggy", 100.0)); val i = l.first { it.id == "old" }
        shopCard(i, l, today).let { assertEquals(1, it.nth); assertEquals("2026-03", it.months.last().month); assertEquals(6, it.months.size) }
    }

    @Test fun aPaymentWithNoNameHasNoOtherVisits() { val l = visits(row(null, 1.0), row(null, 1.0)); assertEquals(1, sameShop(l[0], l).size) }

    @Test fun whatCameBackIsTakenOffTheShopsTotalOnce() {
        val l = visits(row("Myntra", 1000.0, "2026-11-10", id = "buy"), row("Myntra", 400.0, kind = Kind.REFUND, cat = "Food", id = "back"), facts = PayFacts(refundFor = mapOf("back" to "buy")))
        val i = l.first { it.id == "buy" }; assertEquals(60000L, shopCard(i, sameShop(i, l), today).total)
    }

    @Test fun theShopPagesBarsStartAtTheFirstVisitAndStopAtTwelve() {
        assertEquals(listOf("2026-10", "2026-11", "2026-12"), shopMonths(visits(row("A", 1.0, "2026-10-05"), row("A", 1.0)), today).map { it.month })
        assertEquals("2026-01", shopMonths(visits(row("A", 1.0, "2024-10-05"), row("A", 1.0)), today).first().month)
        assertEquals("a shop left long ago ends with its last visit", "2026-02", shopMonths(visits(row("A", 1.0, "2026-02-05")), today).single().month)
        assertEquals(emptyList<ShopMonth>(), shopMonths(emptyList(), today))
    }
}
