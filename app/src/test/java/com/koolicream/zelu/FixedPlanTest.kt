package com.koolicream.zelu

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class FixedPlanTest {
    private val emi = FixedItem("1", "Home loan EMI", 32000.0, 1, emptySet(), 5, "HDFC Loan")
    private val fees = FixedItem("2", "School fees", 30000.0, 3, setOf(4, 7, 10, 1), 10, "Samriddhi")

    @Test fun quarterlyIsAThirdEachMonth() = assertEquals(42000.0, FixedPlan.setAside(listOf(emi, fees)), 0.01)

    @Test fun quarterMonthsFromApril() = assertEquals(setOf(4, 7, 10, 1), FixedPlan.monthsFrom(3, 4))

    @Test fun dueOnlyInItsMonths() {
        assertEquals(true, FixedPlan.dueIn(fees, "2026-10"))
        assertEquals(false, FixedPlan.dueIn(fees, "2026-11"))
        assertEquals("2027-01", FixedPlan.nextDue(fees, "2026-11"))
    }

    @Test fun paidByAPaymentToItsPayee() {
        val pay = Row("p", "2026-11-05", 3200000L, Dir.DEBIT, "HDFC Loan 448", null, "", "HDFCBK", "HDFC 5997", Kind.EXPENSE, "EMI", 0L)
        assertNotNull(FixedPlan.paidBy(emi, "2026-11", listOf(pay)))
        assertNull(FixedPlan.paidBy(emi, "2026-12", listOf(pay)))
        // A small payment to the same payee is not the planned bill.
        val tea = pay.copy(id = "t", paise = 20000L)
        assertNull(FixedPlan.paidBy(emi, "2026-11", listOf(tea)))
    }

    @Test fun yearAheadShowsTheQuarterMonths() {
        val y = FixedPlan.yearAhead(listOf(emi, fees), "2026-11").toMap()
        assertEquals(32000.0, y["2026-11"]!!, 0.01)
        assertEquals(62000.0, y["2027-01"]!!, 0.01)
    }

    private fun pay(date: String, rupees: Double, payee: String) =
        Row("r$date$payee", date, Math.round(rupees * 100), Dir.DEBIT, payee, null, "", "HDFCBK", "HDFC 5997", Kind.EXPENSE, "Domestic help", 0L)

    @Test fun monthlyMaidIsOffered() {
        val rows = listOf(pay("2026-07-01", 1700.0, "Sunita"), pay("2026-08-02", 1700.0, "Sunita"), pay("2026-09-01", 1700.0, "Sunita"),
            pay("2026-10-03", 1750.0, "Sunita"), pay("2026-11-01", 1700.0, "Sunita"))
        val s = FixedPlan.suggestions(rows, emptyList(), emptySet(), "2026-11")
        assertEquals(1, s.size)
        assertEquals(1, s[0].item.every)
        assertEquals(1700.0, s[0].item.amount, 0.01)
        assertEquals(5, s[0].times)
    }

    @Test fun quarterlyFeesAreOffered() {
        val rows = listOf(pay("2026-04-10", 30000.0, "Samriddhi"), pay("2026-07-11", 30000.0, "Samriddhi"), pay("2026-10-09", 30000.0, "Samriddhi"))
        val s = FixedPlan.suggestions(rows, emptyList(), emptySet(), "2026-11").single()
        assertEquals(3, s.item.every)
        assertEquals(setOf(4, 7, 10, 1), s.item.months)
    }

    @Test fun notOfferedWhenPaidOftenSaidNoOrPlanned() {
        val swiggy = (1..4).flatMap { m -> listOf(pay("2026-0$m-03", 300.0, "Swiggy"), pay("2026-0$m-20", 450.0, "Swiggy")) }
        assertEquals(0, FixedPlan.suggestions(swiggy, emptyList(), emptySet(), "2026-04").size)
        val maid = listOf(pay("2026-09-01", 1700.0, "Sunita"), pay("2026-10-01", 1700.0, "Sunita"), pay("2026-11-01", 1700.0, "Sunita"))
        assertEquals(0, FixedPlan.suggestions(maid, emptyList(), setOf("sunita"), "2026-11").size)
        val planned = listOf(FixedItem("x", "Maid", 1700.0, 1, emptySet(), 1, "Sunita"))
        assertEquals(0, FixedPlan.suggestions(maid, planned, emptySet(), "2026-11").size)
    }

    @Test fun differentAmountsAreNotFixed() {
        val rows = listOf(pay("2026-09-05", 500.0, "Kirana"), pay("2026-10-05", 1500.0, "Kirana"), pay("2026-11-05", 900.0, "Kirana"))
        assertEquals(0, FixedPlan.suggestions(rows, emptyList(), emptySet(), "2026-11").size)
    }

    @Test fun yearlyDueTwiceCountsTwice() {
        val fees = FixedItem("y", "School fees", 85000.0, 12, setOf(5, 11), 10, "")
        assertEquals(85000.0 * 2 / 12, FixedPlan.share(fees), 0.01)
    }
}
