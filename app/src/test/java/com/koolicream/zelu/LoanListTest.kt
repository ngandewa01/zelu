package com.koolicream.zelu

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Loans found by themselves: from the bank's debits, the lender's own messages, notices and interest. */
class LoanListTest {
    private val today = "2026-12-20"; private var n = 0
    private fun emi(date: String, who: String?, amount: Double, acc: String = "HDFC 0001", raw: String = "ACH D- $who") = Row("l" + n++, date, paiseOf(amount), Dir.DEBIT, who, null, raw, "AX-HDFCBK-S", acc, Kind.EXPENSE, "EMI", 0L)
    private fun monthly(day: String, who: String?, amount: Double, months: List<String> = listOf("2026-10", "2026-11", "2026-12"), acc: String = "HDFC 0001", raw: String = "ACH D- $who") = months.map { emi("$it-$day", who, amount, acc, raw) }
    private fun loans(all: List<Row>, notices: List<Reminder> = emptyList(), left: Set<String> = emptySet(), bills: List<Reminder> = emptyList()): List<FoundLoan> {
        val rows = payingRows(all); val found = loansIn(rows, emptyMap()).filterKeys { it !in left }
        val d = BillData(bills + impliedDues(emptyList(), emptyList(), found, today), rows, emptyMap(), today, loans = found)
        return foundLoans(d, billsBetween(d, "2026-12-01", "2026-12-31"), billsBetween(d, "2027-01-01", "2027-01-31"), all, notices, left)
    }

    @Test fun aBankLoanPaidThisMonth() {
        val l = loans(monthly("06", "UNION Loan 0455", 31200.0)).single()
        assertEquals("Union Bank", l.name); assertEquals("Loan •• 0455", l.sub); assertEquals(31200.0, l.emi!!, 0.0); assertEquals(3, l.seen)
        assertEquals("Paid 6 Dec", loanWord(l, today)); assertEquals("Next 6 Jan, 3 EMIs seen, from HDFC", loanFoot(l, false)); assertEquals("Next 6 Jan, 3 EMIs seen, from HDFC, out of budget", loanFoot(l, true))
    }

    @Test fun aLoansOwnBillIsNoSecondLoan() {
        // Bills hands its bills over with the bank's notices: a bill made from the loan, or saved under the loan's name, is that loan.
        for (name in listOf("UNION Loan 0455", "Union Loan 0455", "Union Bank Of India", "UNION Loan 0455 (2)", "UNION Loan 455")) for (source in listOf("loan", "sms", "fixed")) {
            val bill = Reminder("b", "2026-12-06", 31200.0, null, name, "HDFC 0001", true, "EMI loan", source)
            assertEquals("$name $source", 1, loans(monthly("06", "UNION Loan 0455", 31200.0), listOf(bill)).size)
        }
    }

    @Test fun twoLoansOfOneLenderAreTwo() {
        val l = loans(monthly("05", "Asha Finance India P", 7450.0) + monthly("11", "Asha Finance India P", 3100.0))
        assertEquals(listOf(7450.0, 3100.0), l.map { it.emi }); assertEquals(listOf("Asha Finance India", "Asha Finance India"), l.map { it.name }); assertEquals(2, l.map { it.key }.distinct().size)
    }

    @Test fun oneLoanWhoseEmiChangedIsOne() {
        val l = loans(monthly("05", "Asha Finance", 20000.0, listOf("2026-07", "2026-08", "2026-09")) + monthly("05", "Asha Finance", 25600.0)).single()
        assertEquals(25600.0, l.emi!!, 0.0)
        // A part-payment beside the EMIs is no second loan.
        assertEquals(1, loans(monthly("05", "Asha Finance", 7450.0) + emi("2026-11-20", "Asha Finance", 90000.0)).size)
    }

    @Test fun anEmiThatNamesNobodyIsALoanOfItsBank() {
        val l = loans(monthly("05", null, 21340.0, acc = "ICICI 001", raw = "ICICI Bank Acct XX001 debited; HOME LOAN EMI")).single()
        assertEquals("ICICI" to "Home loan", l.name to l.sub)
    }

    @Test fun knownFromInterestOrANoticeAlone() {
        val interest = Row("i", "2026-11-30", 2399000L, Dir.DEBIT, "UNION Loan 0455", null, "Your Loan A/c *0455 Debited by INT", "VA-UNIONB-S", "UNION Loan 0455", Kind.IGNORE, "Bank charges", 0L)
        loans(listOf(interest)).single().let { assertEquals(LoanNow.UNKNOWN, it.now); assertEquals(null, it.emi); assertEquals("EMI not in your SMS yet", loanFoot(it, false)) }
        val notice = Reminder("s", "2026-12-22", 21340.0, null, "SBI Loan 4481", "SBI", true, "EMI of your SBI Home Loan is due", "VM-SBIINB-S")
        loans(emptyList(), listOf(notice), bills = listOf(notice)).single().let { assertEquals("SBI", it.name); assertEquals("Home loan •• 4481", it.sub); assertEquals("Due 22 Dec", loanWord(it, today)); assertEquals(0, it.seen) }
        // The bank's one loan paid under the bank's name is the one its interest names.
        assertEquals("Loan •• 0455", loans(monthly("06", "Union Bank Of India", 31200.0) + interest).single().sub)
    }

    @Test fun firstEmiAndStoppedLoans() {
        loans(listOf(emi("2026-12-05", "Asha Finance", 7450.0))).single().let { assertEquals("Paid 5 Dec", loanWord(it, today)); assertEquals("1 EMI seen, from HDFC", loanFoot(it, false)) }
        assertEquals(LoanNow.LATE, loans(monthly("14", "Asha Finance", 7450.0, listOf("2026-10", "2026-11"))).single().now)
        assertEquals(LoanNow.QUIET, loans(monthly("14", "Asha Finance", 7450.0, listOf("2026-08", "2026-09"))).single().now)
        assertTrue(loans(monthly("14", "Asha Finance", 7450.0, listOf("2026-03", "2026-04"))).isEmpty())
    }

    @Test fun whatIsNoLoanHasNoCard() {
        assertTrue(loans(monthly("02", "HDFC ERGO GENERAL INSURANCE", 1450.0) + monthly("03", "Motilal Oswal Financial Services", 5000.0)).isEmpty())
        assertTrue(loans(monthly("05", "Netflix", 649.0).map { it.copy(category = "Entertainment") }).isEmpty())
        assertTrue(loans(monthly("05", "Asha Finance", 7450.0), left = setOf("Asha Finance")).isEmpty())
    }

    @Test fun aLenderIsListedAsALoanAmongYourAccounts() {
        val rows = monthly("05", "Asha Finance India P", 7450.0); val stats = AccountBook.loanStats(rows)
        val book = AccountBook.build(emptyMap(), emptyMap(), stats, emptyMap(), emptyMap(), emptyMap())
        assertEquals(listOf("Asha Finance India P" to "loan"), book.map { it.key to it.type })
        // Also where an older version saved it as a savings account.
        val saved = AccountBook.build(emptyMap(), emptyMap(), stats, mapOf("Asha Finance India P" to ("accepted" to "savings")), emptyMap(), emptyMap())
        assertEquals("loan", saved.single().type)
    }
}
