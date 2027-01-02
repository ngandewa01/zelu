package com.koolicream.zelu

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** How the Bills page is laid out: the order of the tickets, what each is called, the groups of paid bills, old cards and loans. */
class BillPageRulesTest {
    private val today = "2026-12-20"; private var n = 0
    private fun b(name: String, due: String = "2026-12-24", amount: Double = 100.0, account: String = "", min: Double? = null, source: String = "manual") = Reminder("b${n++}", due, amount, min, name, account, true, if (source == "loan") "EMI loan" else "", source)
    private fun card(account: String, due: String = "2026-12-23") = b("Credit card", due, 900.0, account, 100.0, "sms")
    private fun line(name: String, part: BillPart, due: String) = BillLine(b(name, due), part, if (part == BillPart.PAID) due else null)

    @Test fun ticketsGoFromLateToLater() {
        val asked = BillLine(b("Maid", "2026-12-15"), BillPart.LATER, asked = true)
        val m = BillMonth(listOf(line("Rent", BillPart.LATER, "2026-12-29"), line("Gym", BillPart.TODAY, today), asked, line("Water", BillPart.LATE, "2026-12-18"), line("Milk", BillPart.LATE, "2026-12-16"), line("Netflix", BillPart.PAID, "2026-12-05"), line("Power", BillPart.WEEK, "2026-12-24")))
        // One you said "Not yet" to stands with the later ones, not in front.
        assertEquals(listOf("Milk", "Water", "Gym", "Power", "Maid", "Rent"), ticketOrder(m.left).map { it.bill.counterparty })
        assertEquals(6, m.left.size); assertTrue(m.left.size >= ROW_FROM)
    }

    @Test fun aMonthIsAllPaidOnlyWhenItHadBills() {
        assertTrue(BillMonth(listOf(line("Rent", BillPart.PAID, "2026-12-01"))).allPaid)
        assertFalse(BillMonth(listOf(line("Rent", BillPart.PAID, "2026-12-01"), line("Gym", BillPart.WEEK, "2026-12-22"))).allPaid); assertFalse(BillMonth(emptyList()).allPaid)
    }

    @Test fun aCardsTicketIsItsBillAndALoansItsEmi() {
        fun names(vararg r: Reminder) = ticketNames(r.toList()).let { t -> r.map { t[it.id] } }
        assertEquals(listOf("HDFC card bill", "ICICI card bill", "Rent"), names(card("HDFC CC 1357"), card("ICICI CC 8642"), b("Rent")))
        assertEquals("two cards of one bank keep their digits", listOf("HDFC card ••\u00A01357 bill", "HDFC card ••\u00A02468 bill"), names(card("HDFC CC 1357"), card("HDFC CC 2468")))
        assertEquals("two bills of one card are one card", listOf("HDFC card bill", "HDFC card bill"), names(card("HDFC CC 1357"), card("HDFC CC 1357", "2027-01-23")))
        assertEquals(listOf("Asha Finance EMI", "HDFC Loan 9753", "Home Loan"), names(b("Asha Finance", source = "loan"), b("HDFC Loan 9753", source = "loan"), b("Home loan", source = "loan")).map { it!!.replace("Home loan", "Home Loan") })
    }

    @Test fun everyPaidBillIsInOneGroup() {
        val names = mapOf("House help" to PaidGroup.HOME, "Electricity" to PaidGroup.HOME, "Cooking gas" to PaidGroup.HOME, "Milk, monthly" to PaidGroup.HOME, "Society maintenance" to PaidGroup.HOME, "Rent" to PaidGroup.HOME, "Newspaper" to PaidGroup.HOME, "Water" to PaidGroup.HOME,
            "Jio fiber" to PaidGroup.PHONE, "Airtel postpaid" to PaidGroup.PHONE, "Netflix" to PaidGroup.PHONE, "Spotify" to PaidGroup.PHONE, "Google One" to PaidGroup.PHONE,
            "Gym membership" to PaidGroup.CLASSES, "Music class" to PaidGroup.CLASSES, "School fees" to PaidGroup.CLASSES, "LIC premium" to PaidGroup.COVER, "SIP Nifty" to PaidGroup.COVER, "Zorvex" to PaidGroup.OTHER)
        names.forEach { (k, g) -> assertEquals(k, g, paidGroup(b(k))) }
        val all = names.keys.map { b(it) } + card("HDFC CC 1357") + b("Asha Finance", source = "loan"); val groups = paidGroups(all) { it }
        assertEquals(PaidGroup.entries.toList(), groups.map { it.first }); assertEquals(all.map { it.id }.sorted(), groups.flatMap { it.second }.map { it.id }.sorted())
        assertEquals(all.sumOf { it.amount }, groups.sumOf { g -> g.second.sumOf { it.amount } }, 0.001)
        assertEquals(listOf(PaidGroup.HOME), paidGroups(listOf(b("Rent"))) { it }.map { it.first }); assertTrue(paidGroups(emptyList<Reminder>()) { it }.isEmpty())
    }

    @Test fun dueWordsOnTheListOfAll() {
        assertEquals(listOf("5 days late", "1 day late", "Today", "Mon 21 Dec", "Tue 29 Dec"), listOf("2026-12-15", "2026-12-19", today, "2026-12-21", "2026-12-29").map { dueWord(it, today) })
    }

    @Test fun aCardNotUsedForLongSaysSince() {
        fun c(used: String?) = CreditCard("SBI CC 5791", setOf("SBI CC 5791"), "SBI card", "5791", "", 0.0, 0, emptyList(), 0.0, null, null, false, used)
        assertTrue(isOldCard(c("2026-03-11"), null, today)); assertFalse(isOldCard(c("2026-12-01"), null, today)); assertFalse(isOldCard(c(null), null, today))
        assertEquals("Not used since March", oldCardWords("2026-03-11", today)); assertEquals("Not used since March 2025", oldCardWords("2025-03-11", today))
    }

    private fun loan(now: LoanNow, due: String? = null, paid: String? = null, seen: Int = 5, emi: Double? = 5300.0, sub: String = "Loan") = FoundLoan("k${n++}", "Asha Finance", sub, "A", emi, now, due, paid, seen, "HDFC 0001", emptyList(), null, 0, "Asha Finance")
    @Test fun whatALoansCardSays() {
        assertEquals(LoanDue("Due Tue 22 Dec", true, false), loanDue(loan(LoanNow.DUE, "2026-12-22"), today)); assertEquals("Due today", loanDue(loan(LoanNow.SOON, today), today).words)
        assertEquals(LoanDue("2 days late", true, true), loanDue(loan(LoanNow.LATE, "2026-12-18"), today))
        assertEquals("Next Mon 11 Jan", loanDue(loan(LoanNow.PAID, "2027-01-11", "2026-12-11"), today).words); assertEquals("Paid, next Fri 22 Jan", loanDue(loan(LoanNow.PAID, "2027-01-22", today), today).words)
        assertEquals("Paid 11 Dec", loanDue(loan(LoanNow.PAID, null, "2026-12-11"), today).words); assertEquals("Paid today", loanDue(loan(LoanNow.PAID, null, today), today).words); assertEquals("Paid", loanDue(loan(LoanNow.PAID), today).words)
        assertEquals("Last EMI 5 Oct", loanDue(loan(LoanNow.QUIET, null, "2026-10-05"), today).words); assertEquals("", loanDue(loan(LoanNow.UNKNOWN), today).words)
        assertEquals("Loan, 5 EMIs seen", loanSeen(loan(LoanNow.DUE, today))); assertEquals("Loan •• 0455, 1 EMI seen", loanSeen(loan(LoanNow.DUE, today, seen = 1, sub = "Loan •• 0455"))); assertEquals("Loan, EMI not in your SMS yet", loanSeen(loan(LoanNow.UNKNOWN, seen = 0, sub = "EMI")))
    }

    @Test fun loansStandWithThoseToPayFirst() {
        val l = listOf(loan(LoanNow.PAID, "2027-01-11"), loan(LoanNow.QUIET), loan(LoanNow.DUE, "2026-12-28"), loan(LoanNow.PAID, "2027-01-05"), loan(LoanNow.SOON, "2026-12-22"), loan(LoanNow.LATE, "2026-12-18"))
        assertEquals(listOf("2026-12-18", "2026-12-22", "2026-12-28", "2027-01-05", "2027-01-11", null), loansInOrder(l).map { it.due })
    }

    @Test fun whatTheLoansTakeTogether() {
        val a = loan(LoanNow.DUE, today); val paid = loan(LoanNow.PAID, today, emi = 7450.0)
        assertEquals("₹12,750 a month together", loansTogether(listOf(a, paid), ::money)); assertEquals("₹5,300 a month", loansTogether(listOf(a), ::money))
        assertEquals("one that went quiet takes nothing", "₹5,300 a month", loansTogether(listOf(a, loan(LoanNow.QUIET)), ::money))
        assertEquals("₹5,300 a month, 1 not known yet", loansTogether(listOf(a, loan(LoanNow.UNKNOWN, emi = null)), ::money)); assertEquals("EMIs not in your SMS yet", loansTogether(listOf(loan(LoanNow.UNKNOWN, emi = null)), ::money)); assertEquals("No EMI lately", loansTogether(listOf(loan(LoanNow.QUIET)), ::money))
    }
}
