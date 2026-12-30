package com.koolicream.zelu

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

// What Bills knows beside a bill's date and amount: its account, how it goes out, its reminder, and what you changed about it.
class BillSideTest {
    private val today = "2026-12-20"
    private fun b(id: String, due: String, name: String?, amount: Double = 1500.0, source: String = "manual", account: String = "", min: Double? = null, recurring: Boolean = true, raw: String = "") =
        Reminder(id, due, amount, min, name, account, recurring, raw, source)
    private fun row(date: String, amount: Double, who: String?, account: String = "HDFC 5997", raw: String = "", cat: String = "Bills") =
        Row("r$date$who", date, paiseOf(amount), Dir.DEBIT, who, null, raw, "HDFCBK", account, Kind.EXPENSE, cat)
    private fun data(vararg rows: Row, bills: List<Reminder> = emptyList(), x: BillExtras = BillExtras(), mandates: List<Mandate> = emptyList()) =
        BillData(bills, rows.toList(), emptyMap(), today, loans = loansIn(rows.toList(), emptyMap()), mandates = mandates, extras = x)
    private fun mandate(name: String, status: String = "active") = Mandate("k", name, 1.0, "HDFC 5997", status, null, 0L, 0L, "", "")

    @Test fun aBillKeepsItsKeyFromMonthToMonth() {
        assertEquals("man-17", billKey(b("man-17-2026-12", today, "Rent"))); assertEquals("man-17", billKey(b("man-17-2026-12@2027-01-20", today, "Rent"))); assertEquals("man-17", billKey(b("man-17", today, "Rent")))
        assertEquals("plan-ab-c", billKey(b("plan-ab-c-2026-12", today, "Rent", source = "plan"))); assertEquals("repeat-jio fiber", billKey(b("repeat-jio fiber-2027-01", today, "Jio", source = "repeat")))
        assertEquals("card-1291", billKey(b("x9", today, null, source = "S", account = "HDFC CC 1291", min = 9.0))); assertEquals("name-msedcl", billKey(b("x1", today, "MSEDCL", source = "S")))
    }

    @Test fun theAccountIsYoursThenTheMessagesThenTheLastPayments() {
        val gym = b("man-1-2026-12", today, "Cult Gym"); val pay = row("2026-11-20", 1500.0, "CULT GYM PUNE", raw = "Paid by UPI")
        assertEquals("HDFC 5997", paidFrom(gym, data(pay), lastPaymentOf(gym, data(pay))))
        assertEquals(CASH, paidFrom(gym, data(pay, x = BillExtras(from = mapOf("man-1" to CASH))), pay))
        assertEquals("SBI 11", paidFrom(b("s", today, "Jio", source = "S", account = "SBI 11"), data(), null)); assertNull(paidFrom(gym, data(), null))
        // The card's own number is not where its bill is paid from.
        assertNull(paidFrom(b("c", today, null, source = "S", account = "HDFC CC 1291", min = 9.0), data(), null))
        // A far bigger payment to the same name is something else.
        assertNull(lastPaymentOf(gym, data(row("2026-11-20", 90000.0, "Cult Gym"))))
    }

    @Test fun howItIsPaid() {
        val gym = b("man-1", today, "Gym")
        assertEquals("UPI", paidHow(gym, false, "HDFC 5997", row(today, 1.0, "Gym", raw = "UPI/12"))); assertEquals("Card", paidHow(gym, false, null, row(today, 1.0, "Gym", "HDFC CC 1291")))
        assertEquals("Cash", paidHow(gym, false, CASH, null)); assertEquals("Autopay", paidHow(gym, true, "HDFC 5997", null)); assertNull(paidHow(gym, false, "HDFC 5997", null))
        assertEquals("Auto-debit", paidHow(b("loan-x-2026-12-11", today, "HDFC Loan 7781", source = "loan"), true, null, null))
        assertEquals("Bank transfer", paidHow(gym, false, null, row(today, 1.0, "Gym", raw = "NEFT to Gym")))
    }

    @Test fun whatGoesByItself() {
        val jio = b("s", today, "Jio Fiber", source = "S")
        assertTrue(goesByItself(jio, listOf(mandate("JIO FIBER")))); assertFalse(goesByItself(jio, listOf(mandate("Jio Fiber", "ended")))); assertFalse(goesByItself(jio, listOf(mandate(""))))
        assertFalse(goesByItself(b("n", today, "", source = "S"), listOf(mandate(""))))
    }

    @Test fun namesAreThePhonesOwn() {
        assertEquals("HDFC card •• 1291", billName(b("c", today, null, source = "S", account = "HDFC CC 1291", min = 9.0))); assertEquals("Credit card •• 0000", billName(b("c", today, null, source = "S", account = "Credit CC 0000", min = 9.0)))
        assertEquals("Rent", billName(b("man-1", today, "Rent")))
        assertEquals("HDFC", payAccountName("HDFC 5997")); assertEquals("HDFC, Savings •• 5997", payAccountFull("HDFC 5997")); assertEquals("HDFC card, •• 1291", payAccountFull("HDFC CC 1291"))
        assertEquals("Cash in hand", payAccountFull(CASH)); assertEquals(SOME_BANK, payAccountFull(SOME_BANK)); assertEquals("Account ending 76", payAccountName("76"))
    }

    @Test fun remindersFollowYourSwitch() {
        val gym = b("man-1-2026-12", "2026-12-21", "Gym"); val none = BillExtras(); val leads = listOf(3, 1, 0)
        fun due(r: Reminder, x: BillExtras = none, auto: Boolean = false, l: List<Int> = leads) = remindsToday(r, today, remindOn(r, auto, x), x, l) { it == -1 }
        assertTrue(due(gym)); assertFalse(due(gym, auto = true)); assertFalse(due(gym, l = emptyList())); assertFalse(due(gym, BillExtras(remind = mapOf("man-1" to false))))
        // "Remind me" comes the day before even with bill alerts off, or for one that goes by itself.
        assertTrue(due(gym, BillExtras(remind = mapOf("man-1" to true)), auto = true, l = emptyList())); assertTrue(due(gym, BillExtras(nudged = setOf(gym.id)), l = emptyList()))
        assertFalse(due(gym.copy(dueDate = "2026-12-22"))); assertTrue(due(gym.copy(dueDate = "2026-12-19"))); assertFalse(remindOn(gym, false, none, cardSwitch = false))
    }

    @Test fun whatYouChangeAndRemove() {
        val jio = b("s1", "2026-12-26", "Jio Fiber", 1178.0, "S", raw = "bill due"); val nf = b("repeat-netflix-2026-12", "2026-12-05", "Netflix", 649.0, "repeat")
        val x = BillExtras(edits = mapOf("s1" to BillEdit(999.0, 31), "repeat-netflix" to BillEdit(199.0, 7, "once", "2026-12")), gone = setOf("man-9"))
        assertEquals(listOf(999.0 to "2026-12-31", 199.0 to "2026-12-07"), withYourChanges(listOf(jio, nf, b("man-9-2026-12", today, "Old")), x).map { it.amount to it.dueDate })
        assertEquals(emptyList<Reminder>(), withYourChanges(listOf(nf.copy(id = "repeat-netflix-2027-01", dueDate = "2027-01-05")), x))
        assertEquals(listOf(649.0), withYourChanges(listOf(nf.copy(id = "repeat-netflix-2026-11", dueDate = "2026-11-05")), x).map { it.amount })
        assertEquals(BillEdit(999.5, 3, "year", "2026-12"), BillEdit.decode(BillEdit(999.5, 3, "year", "2026-12").encode())); assertNull(BillEdit.decode("rubbish"))
        // The change carries into next month, and a removed bill is in no month.
        val d = data(bills = listOf(jio, b("man-9-2026-12", today, "Old")), x = x)
        assertEquals(listOf("s1"), billsBetween(d, "2026-11-27", "2026-12-31").all.map { it.bill.id }); assertEquals(listOf(999.0 to "2027-01-31"), billsBetween(d, "2027-01-01", "2027-01-31").all.map { it.bill.amount to it.bill.dueDate })
    }

    @Test fun yoursRunOnIntoTheNextPaydayMonth() {
        // On 29 December the next payday month can be February's, past what is written out.
        val rent = b("man-1-2027-01", "2027-01-05", "Rent"); val week = b("man-2-2027-01-25", "2027-01-25", "Tuition", raw = "Added by you · every week"); val yearly = b("man-3-2027-01", "2027-01-09", "Insurance", raw = "Added by you · every year")
        assertEquals(listOf("2027-02-01", "2027-02-05", "2027-02-08"), billsBetween(data(bills = listOf(rent, week, yearly)), "2027-01-29", "2027-02-10").all.map { it.bill.dueDate })
    }
}
