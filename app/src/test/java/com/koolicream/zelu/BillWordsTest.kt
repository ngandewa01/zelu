package com.koolicream.zelu

import org.junit.Assert.assertEquals
import org.junit.Test

// The Bills screen's words, against the approved mock's own (design/mock/final.html, 20 December).
class BillWordsTest {
    private val today = "2026-12-20"
    private fun b(due: String, amount: Double, min: Double? = null, account: String = "", raw: String = "", source: String = "manual", recurring: Boolean = false) =
        Reminder("x", due, amount, min, "Bill", account, recurring, raw, source)
    private fun chit(b: Reminder, name: String, from: String?, auto: Boolean = false, hand: Boolean = false, reminded: Boolean = false, payable: Boolean = false) =
        chitText(BillLine(b, BillPart.LATER), today, name, from, auto, hand, reminded, payable, ::money)
    private fun ChitText.flat() = listOf(title, sub, acts.joinToString("/") { it.label }, stub, stubLabel)

    @Test fun theMocksTickets() {
        assertEquals(listOf("Did you pay House help?", "Due 15 Dec", "Yes, it’s paid/Not yet", "₹4,000", "5 days late"), chit(b("2026-12-15", 4000.0), "House help", "Cash").flat())
        assertEquals(listOf("Gym membership", "From Your bank", "Mark paid/Pay", "₹1,500", "today"), chit(b(today, 1500.0), "Gym membership", "Your bank", payable = true).flat())
        assertEquals(listOf("Credit card •• 0000", "₹18,240 due Wed 23 Dec, minimum ₹910", "Remind me/Paid", "3", "days"), chit(b("2026-12-23", 18240.0, 910.0), "Credit card •• 0000", "Your bank").flat())
        assertEquals(listOf("Electricity", "From Salary account", "Mark paid", "₹2,140", "Thu 24"), chit(b("2026-12-24", 2140.0), "Electricity", "Salary account").flat())
        assertEquals(listOf("Jio fiber", "Autopay from Your bank", "Mark paid", "₹1,178", "Sat 26"), chit(b("2026-12-26", 1178.0), "Jio fiber", "Your bank", auto = true).flat())
    }

    @Test fun ticketsTheSampleDoesNotShow() {
        val late = chit(b("2026-12-19", 500.0), "Water", "Your bank"); assertEquals(listOf("Water", "Not marked paid", "Mark paid", "₹500", "1 day late"), late.flat()); assertEquals(true, late.warn)
        assertEquals("Did you pay Rent?", chit(b("2026-12-19", 500.0), "Rent", "Your bank", hand = true).title)
        assertEquals(listOf("1", "day"), chit(b("2026-12-21", 9.0, 1.0), "Card", null).let { listOf(it.stub, it.stubLabel) })
        assertEquals(listOf("₹9", "today"), chit(b(today, 9.0, 1.0), "Card", null).let { listOf(it.stub, it.stubLabel) })
        assertEquals(listOf("Rent", "Due Tue 29 Dec", "Mark paid", "₹9", "Tue 29"), chit(b("2026-12-29", 9.0), "Rent", null).flat())
        assertEquals("Mark paid", chit(b("2026-12-21", 9.0), "Maid", "Cash").acts.joinToString("/") { it.label })
        assertEquals("Reminder set/Paid", chit(b("2026-12-23", 9.0, 1.0), "Card", null, reminded = true).acts.joinToString("/") { it.label })
        assertEquals("₹•••• due Wed 23 Dec, minimum ₹••••", chitText(BillLine(b("2026-12-23", 9.0, 1.0), BillPart.WEEK), today, "Card", null, false, false, false, false) { "₹••••" }.sub)
    }

    @Test fun payOnlyWhereTheUpiIdIsKnown() {
        fun acts(auto: Boolean = false, from: String? = "HDFC", day: String = "2026-12-24", min: Double? = null) = chit(b(day, 500.0, min), "Rent", from, auto = auto, payable = true).acts.map { it.label }
        assertEquals(listOf("Mark paid", "Pay"), acts()); assertEquals(listOf("Mark paid"), acts(auto = true)); assertEquals(listOf("Mark paid"), acts(from = "Cash"))
        assertEquals("a card's bill has none", listOf("Remind me", "Paid"), acts(min = 100.0)); assertEquals(listOf("Mark paid", "Pay"), acts(day = "2026-12-15"))
    }

    @Test fun theTopLines() {
        fun l(d: String, a: Double, p: Boolean) = BillLine(b(d, a), if (p) BillPart.PAID else BillPart.WEEK, if (p) d else null)
        val m = BillMonth(listOf(l("2026-12-24", 32418.0, false), l("2026-12-02", 40133.0, true)))
        assertEquals(BillHead("Left to pay in December", 32418.0, "₹40,133 paid, 1 bill left"), headOfThisMonth(m, "2026-12", ::money))
        assertEquals("₹40,133 paid, nothing left", headOfThisMonth(BillMonth(m.paid), "2026-12", ::money).sub); assertEquals("", headOfThisMonth(BillMonth(emptyList()), "2026-12", ::money).sub)
        assertEquals(BillHead("Paid in December", 40133.0, "1 bill"), headOfPastMonth(m, "2026-12"))
        assertEquals(BillHead("Due in January", 7.0, "1 bill, first on Sat 2 Jan"), headOfNextMonth(BillMonth(listOf(l("2027-01-02", 7.0, false))), "2027-01"))
    }

    @Test fun paidAndPageLines() {
        assertEquals("11 Dec, out of budget", paidLine(BillLine(b("2026-12-11", 1.0), BillPart.PAID, "2026-12-11"), true))
        assertEquals("Due 11 Dec", paidLine(BillLine(b("2026-12-11", 1.0), BillPart.PAID), false))
        assertEquals("Paid 8 Dec", pageWhen(BillLine(b("2026-12-09", 1.0), BillPart.PAID, "2026-12-08"), today)); assertEquals("Due tomorrow", pageWhen(BillLine(b("2026-12-21", 1.0), BillPart.WEEK), today))
        assertEquals("Not marked paid, due 15 Dec", pageWhen(BillLine(b("2026-12-15", 1.0), BillPart.LATE), today))
        assertEquals("Every month on the 29th", repeatWords(b("2026-12-29", 1.0, recurring = true))); assertEquals("Every year, 2 Jan", repeatWords(b("2027-01-02", 1.0, raw = "Added by you · every year", recurring = true)))
        assertEquals("Every week", repeatWords(b(today, 1.0, raw = "Added by you · every week", recurring = true))); assertEquals("Once", repeatWords(b(today, 1.0)))
        assertEquals("Every 3 months on the 5th", repeatWords(b("2027-01-05", 1.0, raw = "plan:3", source = "plan"))); assertEquals("Every month on the 20th", repeatWords(b(today, 1.0, source = "S"), 4))
        assertEquals("2026-12-22", remindDay("2026-12-23", today)); assertEquals("2026-12-21", remindDay(today, today))
    }
}
