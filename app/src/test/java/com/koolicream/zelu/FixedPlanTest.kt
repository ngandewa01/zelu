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
    }

    @Test fun yearAheadShowsTheQuarterMonths() {
        val y = FixedPlan.yearAhead(listOf(emi, fees), "2026-11").toMap()
        assertEquals(32000.0, y["2026-11"]!!, 0.01)
        assertEquals(62000.0, y["2027-01"]!!, 0.01)
    }
}
