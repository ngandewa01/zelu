package com.koolicream.zelu

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** A ticked bill paid in cash can be added to spending, and is never counted beside the bank's own message about it. Names and amounts are made up. */
class BillSpendTest {
    private val today = "2026-12-20"
    private fun at(d: String, h: Int = 12) = Dates.parse(d).timeInMillis + h * 3_600_000L
    private fun bill(name: String?, amount: Double, id: String = "man-ab-2026-12", due: String = "2026-12-15", source: String = "manual", raw: String = "Added by you", min: Double? = null, account: String = "") =
        Reminder(id, due, amount, min, name, account, true, raw, source)
    private fun line(b: Reminder, pay: Row? = null) = BillLine(b, BillPart.LATE, pay = pay)
    private fun pay(id: String, who: String?, amount: Double, date: String = today, h: Int = 12, kind: Kind = Kind.EXPENSE, cat: String = "Family", source: String = "HDFCBK") =
        Row(id, date, paiseOf(amount), Dir.DEBIT, who, null, "", source, "HDFC 0001", kind, cat, at(date, h))
    private val help = bill("House help", 4000.0)
    private fun mine(b: Reminder = help, h: Int = 10) = billSpendRow(b, "Bills", "Cash", "Added by you", today, at(today, h))
    private fun offers(b: Reminder, rows: List<Row> = emptyList(), used: Set<String> = emptySet(), out: Boolean = false) = offersBillSpend(line(b), rows, used, today, out)

    @Test fun aBillPaidInCashIsOffered() = assertTrue(offers(help))
    @Test fun oneWithItsPaymentAlreadyThereIsNot() {
        assertFalse("to its name", offers(help, listOf(pay("a", "House help", 3900.0, "2026-12-18"))))
        assertFalse("by its exact amount", offers(help, listOf(pay("a", "Sunita K", 4000.0))))
        assertFalse("the list knows it", offersBillSpend(line(help, pay("a", "x", 1.0)), emptyList(), emptySet(), today, false))
        assertFalse("added before", offers(help, listOf(mine())))
    }
    @Test fun aPaymentOfAnotherBillIsNotTakenForIt() = assertTrue(offers(help, listOf(pay("a", "Sunita K", 4000.0)), used = setOf("a")))
    @Test fun cardsInvestmentsAndLeftOutEmisAreNotSpending() {
        assertFalse(offers(bill("HDFC card", 14200.0, min = 710.0, account = "HDFC CC 1291", source = "HDFCBK")))
        assertFalse(offers(bill("CRED", 14200.0, source = "CRED")))
        assertFalse(offers(bill("Axis fund", 5000.0), listOf(pay("a", "Axis fund", 5000.0, "2026-11-15", kind = Kind.INVEST, cat = "Investment"))))
        assertTrue(offers(bill("Home loan EMI", 25600.0))); assertFalse(offers(bill("Home loan EMI", 25600.0), out = true))
    }
    @Test fun itTakesTheCategoryOfItsLastPayment() {
        assertEquals("Family", billSpendCategory(help, listOf(pay("a", "House help", 4000.0, "2026-11-15"))))
        assertEquals("Bills", billSpendCategory(bill("Zzqx", 500.0), emptyList()))
        assertEquals("EMI", billSpendCategory(bill("Home loan EMI", 25600.0), emptyList()))
        assertNull(billSpendCategory(bill("CRED", 500.0, source = "CRED"), emptyList()))
    }

    @Test fun theBanksOwnMessageTakesItsPlace() {
        val byAmount = pay("b", "Sunita K", 4000.0, "2026-12-22"); val byName = pay("c", "House help", 4100.0, today, h = 15)
        assertEquals(listOf("b"), withoutBillTwins(listOf(mine(), byAmount)).map { it.id })
        assertEquals(listOf("c"), withoutBillTwins(listOf(byName, mine())).map { it.id })
    }
    @Test fun otherPaymentsLeaveItAlone() {
        val rows = listOf(mine(), pay("early", "Sunita K", 4000.0, today, h = 8), pay("late", "Sunita K", 4000.0, "2026-12-27"), pay("other", "Big Bazaar", 3999.0), pay("hand", "Someone", 4000.0, source = "manual"),
            pay("move", "Self", 4000.0, kind = Kind.TRANSFER))
        assertEquals(rows, withoutBillTwins(rows))
    }
    @Test fun eachMessageTakesThePlaceOfOne() {
        val cook = bill("Cook", 4000.0, id = "man-cd-2026-12")
        assertEquals(2, withoutBillTwins(listOf(mine(), mine(cook, 11), pay("b", "Sunita K", 4000.0, "2026-12-21"))).size)
    }
    @Test fun aBillHasOnePaymentHoweverOftenItIsAdded() {
        assertEquals(mine(h = 9).id, mine(h = 11).id); assertFalse('#' in billSpendId("a#b"))
    }

    @Test fun safeToSpendIsTheSameBeforeAndAfterItIsAdded() {
        fun safe(rows: List<Row>, spent: Double): SafeToSpend {
            val f = BillFacts(listOf(DatedBill(help)), rows, mapOf(help.id to true), today, mapOf(help.id to today))
            return safeToSpend(60000.0, spent, billsThisMonth(f, "2026-12-01", "2026-12-31"), rows, "2026-12-01", "2026-12-31", today)!!
        }
        val before = safe(emptyList(), 30000.0); val after = safe(listOf(mine()), 34000.0)
        assertEquals(before.rest, after.rest, 0.0); assertEquals(before.perDay, after.perDay); assertEquals(4000.0, before.ticked, 0.0); assertEquals(0.0, after.ticked, 0.0)
    }

    /** A whole month as in the safe-to-spend tests: every kind of bill ticked, added by hand, and the bank's message then coming late or not at all. */
    @Test fun aMonthNeverCountsABillTwice() {
        val month = listOf(help, bill("Rent", 16000.0, "man-r", "2026-12-05"), bill("Jio Fiber", 999.0, "man-j", "2026-12-18"), bill("Electricity", 1840.0, "man-e", "2026-12-20"), bill("Netflix", 649.0, "man-n", "2026-12-22"), bill("Cook", 4000.0, "man-c", "2026-12-18"))
        val other = listOf(pay("shop", "Croma", 31200.0, "2026-12-07", cat = "Shopping"), pay("food", "Swiggy", 486.0, "2026-12-19", cat = "Food"))
        fun spent(rows: List<Row>) = rows.filter { it.kind == Kind.EXPENSE }.sumOf { it.amount }
        fun safe(b: Reminder, rows: List<Row>) = BillFacts(month.map { DatedBill(it) }, rows, mapOf(b.id to true), today, mapOf(b.id to today))
            .let { safeToSpend(90000.0, spent(rows), billsThisMonth(it, "2026-12-01", "2026-12-31"), rows, "2026-12-01", "2026-12-31", today)!! }
        for (b in month) {
            val ticked = safe(b, other); val added = withoutBillTwins(other + mine(b))
            assertEquals("${b.counterparty} added once", spent(other) + b.amount, spent(added), 0.001)
            assertEquals("${b.counterparty}: what is left doesn't move", ticked.rest, safe(b, added).rest, 0.001)
            for (late in 0..5) for ((who, sum) in listOf(b.counterparty!! to b.amount, "Sunita K" to b.amount, b.counterparty!! to b.amount + 40)) {
                val m = pay("bank", who, sum, Dates.shiftDays(today, late), h = 13); val all = withoutBillTwins(added + m)
                assertEquals("${b.counterparty} as $who $late days late counts once", spent(other) + sum, spent(all), 0.001)
                assertEquals("the bank's own one stays", 1, all.count { it.id == "bank" }); assertEquals(0, all.count { it.id == billSpendId(b.id) })
                // Read again and again, or added again from the page, it stays one.
                assertEquals(all.map { it.id }, withoutBillTwins(all + mine(b)).map { it.id })
            }
        }
    }
}
