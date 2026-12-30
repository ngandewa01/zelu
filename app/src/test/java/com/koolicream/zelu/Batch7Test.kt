package com.koolicream.zelu

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

// Bills: what counts as paid, and what kind of bill a reminder is.
class Batch7Test {
    private fun pay(id: String, date: String, amt: Double, to: String) =
        Row(id, date, Math.round(amt * 100), Dir.DEBIT, to, null, "", "AX-HDFCBK-S", "HDFC 5997", Kind.EXPENSE, "Rent")
    private val rent = FixedItem("r", "Rent", 18000.0, 1, emptySet(), 1, payee = "Sharma")

    @Test fun rentPaidADayEarlyPaysTheNextMonth() {
        val rows = listOf(pay("d", "2026-12-01", 18000.0, "SHARMA"), pay("j", "2026-12-31", 18000.0, "SHARMA"))
        assertEquals("j", FixedPlan.paidBy(rent, "2027-01", rows)?.id)
        assertEquals("d", FixedPlan.paidBy(rent, "2026-12", rows)?.id)
        // The only December payment pays December, not January.
        assertNull(FixedPlan.paidBy(rent, "2027-01", listOf(pay("j", "2026-12-31", 18000.0, "SHARMA"))))
    }

    @Test fun jioIsNotJioMart() {
        val jio = FixedItem("j", "Jio", 399.0, 1, emptySet(), 5, payee = "Jio")
        assertNull(FixedPlan.paidBy(jio, "2026-12", listOf(pay("m", "2026-12-04", 450.0, "JioMart"))))
        assertNotNull(FixedPlan.paidBy(jio, "2026-12", listOf(pay("p", "2026-12-04", 399.0, "Jio Prepaid"))))
    }

    @Test fun anInsurancePremiumIsNotALoanEmi() {
        val lic = Reminder("l", "2026-12-30", 2400.0, null, "LIC policy 4410", "", true, "premium of Rs 2,400.00 under policy XX4410 is due", "VM-LICIND-S")
        assertEquals(DueType.AUTOPAY, dueType(lic))
        val emi = Reminder("e", "2027-01-05", 14849.0, null, "HDFC Loan 7781", "HDFC", true, "EMI of Rs 14,849 for loan 7781 will be debited", "AX-HDFCBK-S")
        assertEquals(DueType.EMI, dueType(emi))
    }
}
