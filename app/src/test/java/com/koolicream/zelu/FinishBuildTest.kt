package com.koolicream.zelu

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

// The Jan 3 build: Bills' People row sums, where Split shows, the Payments strip's days, and the plain Settings words. Made-up data.
class FinishBuildTest {
    private fun row(id: String, amount: Double, kind: Kind = Kind.EXPENSE, who: String = "Cafe", dir: Dir = Dir.DEBIT, cat: String = "Food") =
        Row(id, "2026-12-20", paiseOf(amount), dir, who, null, "Rs.$amount debited from A/c XX0000", "sms", "Bank 0000", kind, cat, 0)

    @Test fun peopleRowSums() {
        val rows = listOf(row("a#1", 500.0), row("a#2", 500.0, Kind.LENT, "Meera K", cat = "Lent"), row("b#1", 300.0), row("b#2", 300.0, Kind.LENT, "Rahul", cat = "Lent"),
            row("c", 2000.0, Kind.BORROWED, "Priya S", Dir.CREDIT, "Borrowed"))
        val sum = peopleSum(peopleBook(rows, emptyMap(), emptyList(), emptyMap(), emptyMap(), "2027-01-02"))!!
        assertEquals(800.0, sum.toGet, 0.01); assertEquals(2000.0, sum.toGive, 0.01); assertEquals(3, sum.people); assertEquals(2, sum.oweYou); assertEquals(1, sum.youOwe)
        // Everyone square: no row at all.
        assertNull(peopleSum(peopleBook(listOf(row("x", 100.0)), emptyMap(), emptyList(), emptyMap(), emptyMap(), "2027-01-02")))
    }

    @Test fun splitOnEverySpendingPayment() {
        val f = PayFacts()
        fun item(r: Row) = payItems(listOf(r), f).first()
        assertTrue(canSplit(item(row("s", 640.0))))
        assertFalse(canSplit(item(row("t", 640.0, Kind.TRANSFER, cat = "Transfer"))))
        assertFalse(canSplit(item(row("i", 640.0, Kind.INCOME, dir = Dir.CREDIT, cat = "Salary"))))
    }

    @Test fun stripHasOnlyDaysThatCame() {
        val chart = DayChart("2026-12-27", 31, emptyList(), 0, 0.0, true)
        val cols = stripColumns(chart, emptyList(), false, "2027-01-02").filter { !it.future }
        assertEquals("2026-12-27", cols.first().from); assertEquals("2027-01-02", cols.last().from); assertEquals(7, cols.size)
    }

    @Test fun plainSettingsWords() {
        assertEquals("Month starts on the 1st", monthStartWords(MonthCycle.Rule()))
        assertEquals("Month starts on the 2nd last working day", monthStartWords(MonthCycle.Rule(payday = true, fromEnd = true, n = 2)))
        assertEquals("Month starts on the last working day", monthStartWords(MonthCycle.Rule(payday = true, fromEnd = true, n = 1)))
        assertEquals("Month starts on the 25th", monthStartWords(MonthCycle.Rule(payday = true, fixed = true, day = 25)))
        val a = AlertsNow(true, true, 9f, 1, true, 21f, true, 19f, java.util.Calendar.SUNDAY, true)
        assertEquals("2 days before, 9 AM", alertTimeWords("bill", a))
        assertEquals("9 PM", alertTimeWords("daily", a))
        assertEquals("Sunday, 7 PM", alertTimeWords("weekly", a))
    }
}
