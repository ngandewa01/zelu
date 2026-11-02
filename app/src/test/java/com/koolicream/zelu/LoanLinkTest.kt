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

    @org.junit.Test fun sameEmiWithoutLoanNumberJoinsTheLoan() {
        fun row(cp: String, paise: Long, acct: String = "Union 4521") =
            Row("x", "2026-09-12", paise, Dir.DEBIT, cp, null, "", "UNIONB", acct, Kind.EXPENSE, "EMI", 0L)
        val loans = mapOf("Union Loan 0126" to setOf(7289400L), "HDFC Loan 448" to setOf(973100L))
        org.junit.Assert.assertEquals("Union Loan 0126", LoanLink.sameEmi(row("Union Bank Of India", 7289400L), loans))
        org.junit.Assert.assertNull(LoanLink.sameEmi(row("Union Bank Of India", 7000000L), loans))
        org.junit.Assert.assertNull(LoanLink.sameEmi(row("Kisetsu Saison", 7289400L, "ICICI 1111"), loans))
    }

    @org.junit.Test fun sameBankEmiIsAskedNotAssumed() {
        val r = Row("y", "2026-09-12", 7000000L, Dir.DEBIT, "Union Bank Of India", null, "", "UNIONB", "Union 4521", Kind.EXPENSE, "EMI", 0L)
        org.junit.Assert.assertEquals(listOf("Union Loan 0126"), LoanLink.maybeLoans(r, listOf("Union Loan 0126", "HDFC Loan 448", "Zepto")))
        org.junit.Assert.assertEquals(emptyList<String>(), LoanLink.maybeLoans(r.copy(category = "Shopping"), listOf("Union Loan 0126")))
    }
}
