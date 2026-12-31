package com.koolicream.zelu

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** One loan gives one bill a month, one policy one premium, and two policies stay two. All names, numbers and amounts are made up. */
class OneBillTest {
    private val today = "2026-12-31"; private val from = "2026-12-30"; private val to = "2027-01-27"
    private val bank = "AX-HDFCBK-S"; private val union = "VA-UNIONB-S"
    private fun at(d: String) = Dates.parse(d).timeInMillis + 60_000_000L
    private fun dmy(d: String) = d.substring(8, 10) + "/" + d.substring(5, 7) + "/" + d.substring(2, 4)

    private fun pay(d: String, amount: Double, who: String, cat: String = "Insurance", n: Int = 0, acct: String = "HDFC 0001") =
        Row("p$d$who$amount$n", d, paiseOf(amount), Dir.DEBIT, who, null, "INR $amount debited ACH D- $who", bank, acct, Kind.EXPENSE, cat, at(d))
    private fun months(day: Int, amount: Double, who: String, cat: String = "Insurance", vararg ym: String) = ym.map { pay("$it-" + day.toString().padStart(2, '0'), amount, who, cat) }
    private val last4 = arrayOf("2026-09", "2026-10", "2026-11", "2026-12")

    /** What Ingest and Storage make of the messages. */
    private fun sms(vararg m: Pair<String, String>, sender: String = bank): List<Reminder> {
        val map = LinkedHashMap<String, Reminder>()
        for ((d, text) in m) {
            val man = Parser.parseMandate(text, at(d), sender)
            val r = if (man != null) Reminder("mand-" + man.key + "-" + man.nextDate, man.nextDate ?: continue, man.amount!!, null, man.merchant, man.account, true, man.raw, man.source)
                else Parser.parseReminder(text, at(d), sender) ?: error("not read: $text")
            val own = secondMandate(r, map); map.putIfAbsent(own.id, own)
        }
        return map.values.toList()
    }
    private fun data(sms: List<Reminder>, rows: List<Row>, x: BillExtras = BillExtras(), marks: Map<String, Boolean> = emptyMap()): BillData {
        val loans = loansIn(rows, emptyMap()); val spotted = FixedPlan.suggestions(rows, emptyList(), emptySet(), today.take(7)).map { it.item }
        val bills = scheduledDues(sms, rows, today, emptyList(), emptySet(), impliedDues(emptyList(), emptyList(), loans, today))
        return BillData(bills, rows, marks, today, emptyList(), spotted, emptySet(), loans, extras = x)
    }
    private fun list(sms: List<Reminder>, rows: List<Row>, marks: Map<String, Boolean> = emptyMap(), a: String = from, z: String = to) = billsBetween(data(sms, rows, marks = marks), a, z).all
    private fun show(l: List<BillLine>) = l.map { "${it.bill.counterparty} ${it.bill.amount.toInt()} ${it.bill.dueDate} ${it.part}" }
    private fun mandate(due: String, amount: String, who: String, umn: String) = "E-Mandate! Rs.$amount will be deducted on ${dmy(due)}, 00:00:00 For $who mandate UMN $umn@okbank Maintain Balance -HDFC Bank"

    // ---- a loan ----

    private val loan = "UNION Loan 0455"
    private val older = months(11, 24000.0, loan, "EMI", "2026-07", "2026-08", "2026-09")
    private fun due(d: String, amount: String) = "Dear Customer, Installment of Rs.$amount in your Loan A/c *0455 is due on ${dmy(d)}. Please keep sufficient balance. -Union Bank of India"

    @Test fun aLoanWhoseEmiAndDayChangedIsOneBill() {
        val rows = older + months(5, 25600.0, loan, "EMI", "2026-10", "2026-11", "2026-12")
        val told = sms("2026-12-28" to due("2027-01-05", "25600.00"), "2026-12-29" to due("2027-01-11", "24000.00"), sender = union)
        for (s in listOf(emptyList(), told.take(1), told.drop(1), told)) assertEquals(show(list(s, rows)).toString(), 1, list(s, rows).size)
    }

    @Test fun theBanksOwnNoticeOfTheEmiIsTheSameBill() {
        val rows = months(5, 25600.0, loan, "EMI", *last4)
        val s = sms("2026-12-30" to "Upcoming debit: Rs.25,600.00 will be debited from HDFC Bank A/c XX0001 on 05-01-27 for NACH mandate UMRN HDFC7010101234567") +
            sms("2026-12-30" to due("2027-01-05", "25600.00"), sender = union)
        val l = list(s, rows); assertEquals(show(l).toString(), listOf(loan), l.map { it.bill.counterparty })
    }

    @Test fun theLendersNoticeIsPaidFromTheBankThatPays() {
        val d = data(sms("2026-12-30" to due("2027-01-05", "25600.00"), sender = union), months(5, 25600.0, loan, "EMI", *last4))
        val b = billsBetween(d, from, to).all.single().bill
        assertEquals("HDFC 0001", paidFrom(b, d, lastPaymentOf(b, d)))
    }

    @Test fun anInterestMessageMakesNoBill() {
        val t = "Your Loan A/c *0455 Debited for Rs:23990.00 on 31-12-2026 23:10:11 by INT Avl Bal Rs:12855.00 -Union Bank of India"
        assertEquals(null, Parser.parseReminder(t, at(today), union))
    }

    @Test fun anEmiOfAnotherAmountStillPaysTheMonthsBill() {
        val rows = months(5, 25600.0, loan, "EMI", *last4) + pay("2027-01-04", 25990.0, loan, "EMI")
        val d = data(sms("2026-12-28" to due("2027-01-05", "25600.00"), sender = union), rows).copy(today = "2027-01-06")
        val l = billsBetween(d, from, to).all
        assertEquals(show(l).toString(), listOf(BillPart.PAID), l.map { it.part })
    }

    @Test fun twoLoansOfOneBankStayTwoAndEveryMonthKeepsItsOwn() {
        val rows = months(5, 25600.0, loan, "EMI", *last4) + months(5, 25600.0, "UNION Loan 0777", "EMI", *last4)
        assertEquals(show(list(emptyList(), rows)).toString(), 2, list(emptyList(), rows).size)
        for (m in 1..3) assertEquals(2, list(emptyList(), rows, a = "2027-0$m-01", z = "2027-0$m-28").size)
        assertEquals(2, list(emptyList(), rows, a = "2026-11-01", z = "2026-11-30").size)
    }

    // ---- insurance ----

    @Test fun oneInsurerUnderSeveralSpellingsIsOneBill() {
        // The bank cut the name short until November, then wrote it whole.
        val rows = months(2, 1450.0, "SURAKSHA GENERAL INSUR", "Insurance", "2026-09", "2026-10", "2026-11") + months(4, 1450.0, "Suraksha General Insurance Co", "Insurance", "2026-12")
        val s = sms("2026-12-30" to mandate("2027-01-02", "1450.00", "SURAKSHA GENERAL INSURANCE COMPANY LIMITED", "aa11bb22cc33"),
            "2026-12-31" to "Dear Customer, UPI Mandate of Rs.1450.00 towards SURAKSHA GENERAL INSURANCE COMPANY LIMITED is scheduled on 02-01-2027. -HDFC Bank")
        for (x in listOf(emptyList(), s, s.take(1), s.drop(1))) assertEquals(show(list(x, rows)).toString(), 1, list(x, rows).size)
    }

    @Test fun twoPoliciesOfDifferentAmountsStayTwoEvenOnOneDay() {
        val s = sms("2026-12-30" to mandate("2027-01-02", "1450.00", "SURAKSHA GENERAL INSURANCE", "aa11bb22cc33"), "2026-12-30" to mandate("2027-01-02", "990.00", "SURAKSHA GENERAL INSURANCE", "dd44ee55ff66"))
        assertEquals(show(list(s, emptyList())).toString(), listOf(1450, 990), list(s, emptyList()).map { it.bill.amount.toInt() })
        // The same two, one of them told by its payments alone.
        val rows = months(2, 990.0, "Suraksha General Insurance", "Insurance", *last4)
        assertEquals(show(list(s.take(1), rows)).toString(), 2, list(s.take(1), rows).size)
        assertEquals(show(list(s, rows)).toString(), 2, list(s, rows).size)
    }

    @Test fun twoPoliciesOfTheSameAmountStayTwoByTheirNumbers() {
        val byMandate = sms("2026-12-30" to mandate("2027-01-02", "1450.00", "SURAKSHA GENERAL INSURANCE", "aa11bb22cc33"), "2026-12-30" to mandate("2027-01-02", "1450.00", "SURAKSHA GENERAL INSURANCE", "dd44ee55ff66"))
        val byUpi = sms("2026-12-30" to "Dear Customer, UPI Mandate of Rs.1450.00 towards SURAKSHA GENERAL INSURANCE is scheduled on 02-01-2027 UMN aa11bb22cc33@okbank. -HDFC Bank",
            "2026-12-30" to "Dear Customer, UPI Mandate of Rs.1450.00 towards SURAKSHA GENERAL INSURANCE is scheduled on 02-01-2027 UMN dd44ee55ff66@okbank. -HDFC Bank")
        val byPolicy = sms("2026-12-20" to "Your HDFC Life policy no 11112222 renewal premium of Rs.1450 is due on 02/01/27. Pay now", "2026-12-20" to "Your HDFC Life policy no 33334444 renewal premium of Rs.1450 is due on 02/01/27. Pay now")
        for (s in listOf(byMandate, byUpi, byPolicy)) {
            assertEquals(show(list(s, emptyList())).toString(), 2, list(s, emptyList()).size)
            assertEquals("a month later", 2, list(s, emptyList(), a = "2027-01-28", z = "2027-02-27").size)
            assertEquals("told again", 2, list(s + s.map { it.copy(id = it.id + "x") }, emptyList()).size)
        }
    }

    @Test fun twoPoliciesPaidOnTwoDaysStayTwo() {
        val a = "Suraksha General Insurance"; val b = "Suraksha General Insurance Company"
        val rows = months(2, 1450.0, a, "Insurance", *last4) + months(6, 1450.0, b, "Insurance", *last4)
        assertEquals(show(list(emptyList(), rows)).toString(), 2, list(emptyList(), rows).size)
    }

    @Test fun twoInsurersOfOneGroupAreTwo() {
        val rows = months(2, 1450.0, "HDFC Ergo General Insurance", "Insurance", *last4) + months(3, 1450.0, "HDFC Life Insurance", "Insurance", *last4)
        assertEquals(2, list(emptyList(), rows).size)
    }

    @Test fun twoSipsOfOneAmountStayTwo() {
        val rows = months(5, 5000.0, "Asha Mutual Fund", "Investment", *last4) + months(9, 5000.0, "Asha Mutual Fund SIP", "Investment", *last4)
        assertEquals(2, list(emptyList(), rows).size)
    }

    // ---- a finance company ----

    private val lender = "Asha Finance India P"
    private val nach = sms("2026-12-30" to "Upcoming debit: Rs.7,450.00 will be debited from HDFC Bank A/c XX0001 on 05-01-27 towards ACH D- ASHA FINANCE INDIA P")

    @Test fun aFinanceCompanysAutopayIsAnEmi() {
        assertEquals(lender, nach.single().counterparty)
        val rows = months(5, 7450.0, lender, "EMI", *last4)
        for (l in listOf(list(nach, emptyList()), list(nach, rows), list(emptyList(), rows))) assertEquals(show(l).toString(), listOf(DueType.EMI), l.map { dueType(it.bill) })
        val m = billsBetween(data(nach, rows), from, to)
        assertEquals(0.0, safeToSpend(30000.0, 0.0, m, rows, from, to, today, leaveOutEmis = true)!!.bills, 0.0)
        assertEquals(7450.0, safeToSpend(30000.0, 0.0, m, rows, from, to, today)!!.bills, 0.0)
    }

    @Test fun yourWordOnAnEmiWinsBothWays() {
        fun type(who: String, cat: String, said: Boolean?) = billsBetween(data(emptyList(), months(5, 7450.0, who, cat, *last4), BillExtras(emi = if (said == null) emptyMap() else mapOf(who.lowercase() to said))), from, to).all.single().let { dueType(it.bill) }
        assertEquals(DueType.EMI, type(lender, "EMI", null)); assertEquals(DueType.BILL, type(lender, "Bills", null))
        assertEquals(DueType.BILL, type(lender, "Bills", false)); assertEquals(DueType.EMI, type("Sunrise Traders", "EMI", null)); assertEquals(DueType.EMI, type("Sunrise Traders", "Bills", true))
        assertEquals(DueType.BILL, type("Asha Health Insurance", "Insurance", null))
    }

    // ---- a payment service ----

    @Test fun aPaymentServicesNameMakesNoMonthlyBill() {
        val who = "Bharat Connect Utilities"
        assertTrue(list(emptyList(), listOf(pay("2026-12-07", 2650.0, who, "Bills"))).isEmpty())
        assertTrue("three billers through one service", list(emptyList(), listOf(pay("2026-10-07", 2650.0, who, "Bills"), pay("2026-11-08", 2480.0, who, "Bills"), pay("2026-12-07", 2710.0, who, "Bills"))).isEmpty())
        assertEquals("the very same amount each month is one", 1, list(emptyList(), months(7, 799.0, who, "Bills", *last4)).size)
    }

    @Test fun aTickOnTheRepeatedTellingIsKept() {
        val rows = older + months(5, 25600.0, loan, "EMI", "2026-10", "2026-11", "2026-12")
        val s = sms("2026-12-28" to due("2027-01-05", "25600.00"), "2026-12-29" to due("2027-01-11", "24000.00"), sender = union)
        for (r in s) { val l = list(s, rows, mapOf(r.id to true)); assertEquals(show(l).toString(), listOf(BillPart.PAID), l.map { it.part }); assertTrue(l.single().ticked) }
    }
}
