package com.koolicream.zelu

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class LoanLinkTest {
    private val due = Reminder("rem-1", "2026-04-05", 9731.0, null, "HDFC Loan 543", "HDFC", true, "", "AX-HDFCBK-S", false)
    private fun row(date: String, amt: Long) = Row("r", date, amt * 100, Dir.DEBIT, "Hdfc Ltd", null, "", "AX-HDFCBK-S", "HDFC 5997", Kind.EXPENSE, "Bills")

    @Test fun sameAmountNearDate() = assertEquals("HDFC Loan 543", LoanLink.loanFor(row("2026-04-05", 9731), listOf(due)))
    @Test fun otherAmount() = assertNull(LoanLink.loanFor(row("2026-04-05", 9000), listOf(due)))
    @Test fun farDate() = assertNull(LoanLink.loanFor(row("2026-04-20", 9731), listOf(due)))
}
