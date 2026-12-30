package com.koolicream.zelu

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

// The Bills screen's lists and sums, on the approved mock's own sample: Sunday 20 December, a month from 27 Nov to 29 Dec.
class BillMonthTest {
    private val today = "2026-12-20"; private val from = "2026-11-27"; private val to = "2026-12-29"
    private fun b(id: String, due: String, amount: Double, name: String? = id, source: String = "manual", account: String = "", min: Double? = null, recurring: Boolean = false, done: Boolean = false) =
        Reminder(id, due, amount, min, name, account, recurring, "", source, done)
    private fun row(id: String, date: String, amount: Double, who: String?, cat: String = "Bills", kind: Kind = Kind.EXPENSE, account: String = "HDFC 5997") =
        Row(id, date, paiseOf(amount), Dir.DEBIT, who, null, "", "HDFCBK", account, kind, cat)
    private fun facts(bills: List<Reminder>, marks: Map<String, Boolean> = emptyMap(), rows: List<Row> = emptyList(), markedOn: Map<String, String> = emptyMap(), asked: Map<String, String> = emptyMap()) =
        BillFacts(bills.map { DatedBill(it) }, rows, marks, today, markedOn, asked)
    private fun BillMonth.ids(p: BillPart) = of(p).map { it.bill.id }

    private val open = listOf(b("help", "2026-12-15", 4000.0), b("gym", "2026-12-20", 1500.0), b("card", "2026-12-23", 18240.0, null, "S", "HDFC CC 1291", 910.0),
        b("elec", "2026-12-24", 2140.0), b("fibre", "2026-12-26", 1178.0), b("milk", "2026-12-28", 1860.0), b("society", "2026-12-29", 3500.0))
    private val gone = listOf(b("music", "2026-12-01", 1200.0), b("netflix", "2026-12-05", 649.0), b("card2", "2026-12-07", 3980.0, null, "S", "ICICI CC 0937", 200.0),
        b("airtel", "2026-12-09", 999.0), b("loan", "2026-12-11", 32400.0), b("gas", "2026-12-14", 905.0))

    @Test fun theMocksOwnMonth() {
        val m = billsThisMonth(facts(open + gone, gone.associate { it.id to true }), from, to)
        assertEquals(32418.0, m.leftSum, 0.0); assertEquals(40133.0, m.paidSum, 0.0); assertEquals(7, m.left.size); assertEquals(13, m.all.size)
        assertEquals(listOf("help"), m.ids(BillPart.LATE)); assertEquals(listOf("gym"), m.ids(BillPart.TODAY))
        assertEquals(listOf("card", "elec", "fibre"), m.ids(BillPart.WEEK)); assertEquals(listOf("milk", "society"), m.ids(BillPart.LATER))
        assertEquals(listOf("help", "gym", "card"), m.all.filter { it.urgent(today) }.map { it.bill.id })
    }

    @Test fun billsOnOneDayPutTheBiggerFirst() =
        assertEquals(listOf("big", "small"), billsThisMonth(facts(listOf(b("small", today, 10.0), b("big", today, 90.0))), from, to).all.map { it.bill.id })

    @Test fun notYetMovesALateBillDownForTodayOnly() {
        val late = listOf(b("help", "2026-12-15", 4000.0))
        val m = billsThisMonth(facts(late, asked = mapOf("help" to today)), from, to)
        assertEquals(listOf("help"), m.ids(BillPart.LATER)); assertTrue(m.all.none { it.urgent(today) }); assertEquals(4000.0, m.leftSum, 0.0)
        assertEquals(listOf("help"), billsThisMonth(facts(late, asked = mapOf("help" to "2026-12-19")), from, to).ids(BillPart.LATE))
    }

    @Test fun aLateBillFromLastMonthStaysUntilPaidThenStaysInThisMonthsPaid() {
        val old = listOf(b("rent", "2026-11-25", 15000.0))
        assertEquals(listOf("rent"), billsThisMonth(facts(old), from, to).ids(BillPart.LATE))
        val paid = facts(old, mapOf("rent" to true), markedOn = mapOf("rent" to today))
        assertEquals(15000.0, billsThisMonth(paid, from, to).paidSum, 0.0); assertTrue(billsPastMonth(paid, "2026-10-28", "2026-11-26").all.isEmpty())
        // Let go after 30 days: gone from the list, and never counted as paid.
        assertTrue(billsThisMonth(facts(listOf(b("x", "2026-11-10", 1.0))), from, to).all.isEmpty())
    }

    @Test fun nextMonthsBillsAreNotInThisOne() = assertTrue(billsThisMonth(facts(listOf(b("x", "2026-12-30", 1.0))), from, to).all.isEmpty())

    @Test fun anOldStatementReplacedByANewOneIsNeitherOwedNorPaid() {
        val old = b("old", "2026-12-03", 9000.0, null, "S", "HDFC CC 1291", 450.0); val new = open[2]
        val m = billsThisMonth(facts(listOf(old, new)), from, to)
        assertEquals(listOf("card"), m.all.map { it.bill.id }); assertEquals(0.0, m.paidSum, 0.0)
        // Really paid, it is shown as paid.
        val pay = row("p", "2026-12-01", 9000.0, null, "Card bill", Kind.TRANSFER)
        assertEquals("2026-12-01", billsThisMonth(facts(listOf(old, new), rows = listOf(pay)).let { BillFacts(listOf(DatedBill(old.copy(done = true)), DatedBill(new)), listOf(pay), emptyMap(), today) }, from, to).paid.single().paidOn)
    }

    @Test fun shoppingNeverTicksTheCardBill() {
        val shop = listOf(row("g", "2026-12-20", 18240.0, "Croma", "Shopping"), row("h", "2026-12-19", 5000.0, "DMart", "Groceries"), row("c", "2026-12-20", 18240.0, "Croma", "Shopping", account = "HDFC CC 1291"))
        assertEquals(BillPart.WEEK, billsThisMonth(facts(listOf(open[2]), rows = shop), from, to).all.single().part)
    }

    @Test fun aPaidDayIsThePaymentsOrTheDayYouTickedNeverTheDueDate() {
        val bill = listOf(b("jio", "2026-12-15", 299.0, "Jio"))
        assertEquals("2026-12-13", billsThisMonth(facts(bill, rows = listOf(row("p", "2026-12-13", 299.0, "JIO"))), from, to).paid.single().paidOn)
        assertEquals("2026-12-18", billsThisMonth(facts(bill, mapOf("jio" to true), markedOn = mapOf("jio" to "2026-12-18")), from, to).paid.single().paidOn)
        assertNull(billsThisMonth(facts(bill, mapOf("jio" to true)), from, to).paid.single().paidOn)
    }

    @Test fun aMonthGoneByCountsOnlyWhatWasPaid() {
        val f = facts(listOf(b("a", "2026-11-05", 100.0), b("c", "2026-11-20", 40.0), b("r", "2026-11-21", 7.0, source = "repeat"), b("next", "2026-12-01", 9.0)), mapOf("a" to true))
        val m = billsPastMonth(f, "2026-10-28", "2026-11-26")
        assertEquals(100.0, m.paidSum, 0.0); assertEquals(listOf("a", "c"), m.all.map { it.bill.id }); assertEquals(listOf("c"), m.left.map { it.bill.id })
    }

    // ---- where the bills come from ----
    private fun item(id: String, name: String, amount: Double, day: Int, payee: String = "", every: Int = 1, months: Set<Int> = emptySet()) = FixedItem(id, name, amount, every, months, day, payee)
    private val emis = listOf("2026-09-11", "2026-10-11", "2026-11-11", "2026-12-11").mapIndexed { i, d -> row("e$i", d, 32400.0, "HDFC Loan 7781", "EMI") }
    private fun src(bills: List<Reminder> = emptyList(), rows: List<Row> = emptyList(), plan: List<FixedItem> = emptyList(), ticked: Set<String> = emptySet(), mandates: List<Mandate> = emptyList()) =
        BillSources(bills, rows, plan, emptyList(), ticked, loansIn(rows, emptyMap()), mandates)

    @Test fun anEmiAlreadyTakenIsInThisMonthsPaid() {
        val m = billsThisMonth(BillFacts(src(rows = emis).upTo(from, to), emis, emptyMap(), today), from, to)
        assertEquals(32400.0, m.paidSum, 0.0); assertEquals("2026-12-11", m.paid.single().paidOn)
    }

    @Test fun theNextMonthRepeatsPlanLoanAutopayAndRecurringBillsOnce() {
        val md = Mandate("k", "Netflix", 649.0, "HDFC 5997", "active", "2026-12-05", 0L, 0L, "", "")
        val sms = listOf(b("jio", "2026-12-26", 1178.0, "Jio Fiber", "S", recurring = true), b("man-1-2027-01", "2027-01-15", 4000.0, "House help"), b("nf", "2026-12-05", 649.0, "Netflix", "S", recurring = true))
        val next = src(sms, emis, listOf(item("r", "Rent", 15000.0, 1), item("p", "Prime Video", 1499.0, 2, every = 12, months = setOf(1)), item("s", "School", 5.0, 3, every = 3, months = setOf(2, 5, 8, 11))), mandates = listOf(md)).next("2026-12-30", "2027-01-28")
        assertEquals(listOf("Rent" to "2027-01-01", "Prime Video" to "2027-01-02", "Netflix" to "2027-01-05", "HDFC Loan 7781" to "2027-01-11", "House help" to "2027-01-15", "Jio Fiber" to "2027-01-26"),
            billsNextMonth(next, emptySet(), "2026-12-30", "2027-01-28").all.map { it.bill.counterparty to it.bill.dueDate })
        assertTrue(src(sms, mandates = listOf(md.copy(status = "ended"))).next("2026-12-30", "2027-01-28").none { it.counterparty == "Netflix" })
    }

    @Test fun rentPaidEarlyIsNoLongerToCome() {
        val rows = listOf(row("d", "2026-12-01", 15000.0, "SHARMA"), row("j", "2026-12-31", 15000.0, "SHARMA"))
        assertTrue(src(rows = rows, plan = listOf(item("r", "Rent", 15000.0, 1, "Sharma"))).next("2026-12-30", "2027-01-28").isEmpty())
    }

    @Test fun aMonthThatStartsBeforeTheFirstStillHasTheBillsOfItsSecondHalf() {
        // Payday month 30 Dec to 28 Jan, on 31 December: rent on the 5th is January's.
        assertEquals(listOf("2027-01-05"), src(plan = listOf(item("r", "Rent", 15000.0, 5))).upTo("2026-12-30", "2027-01-28").map { it.bill.dueDate })
    }

    @Test fun aTickOnThePlanCounts() {
        val i = item("r", "Rent", 15000.0, 5)
        assertTrue(src(plan = listOf(i), ticked = setOf("r|2026-12")).upTo(from, to).single().bill.done)
        assertTrue(scheduledDues(emptyList(), emptyList(), today, listOf(i), emptySet(), emptyList(), setOf("r|2026-12")).single().done)
    }

    @Test fun twoBillsThatShareAWordAreTwoBills() {
        assertEquals(2, scheduledDues(listOf(b("a", "2026-12-15", 4000.0, "House help")), emptyList(), today, listOf(item("r", "House rent", 15000.0, 17)), emptySet(), emptyList()).size)
        assertEquals(2, scheduledDues(emptyList(), emptyList(), today, listOf(item("r", "Music class", 1200.0, 3), item("q", "Music app", 1100.0, 5)), emptySet(), emptyList()).size)
        assertEquals(1, scheduledDues(listOf(b("a", "2026-12-15", 399.0, "Jio")), emptyList(), today, listOf(item("r", "Jio fiber", 1178.0, 17)), emptySet(), emptyList()).size)
        assertTrue(!alreadyListed(listOf(b("a", today, 9000.0, "HDFC Loan 7781")), b("c", today, 9100.0, "HDFC Loan 4432")))
        assertTrue(alreadyListed(listOf(b("a", today, 9000.0, "HDFC Loan 7781")), b("c", today, 9100.0, "Hdfc loan 7781")))
        assertTrue(alreadyListed(listOf(b("a", today, 600.0, "Netflix.com")), b("c", today, 649.0, "NETFLIX")))
    }

    // ---- six months of one bill ----
    @Test fun historyIsWhatWasPaidEachMonth() {
        val months = listOf("2026-10", "2026-11", "2026-12")
        val rows = listOf(row("a", "2026-10-20", 1960.0, "MSEDCL Pune"), row("b", "2026-12-02", 2140.0, "MSEDCL"), row("c", "2026-11-09", 90000.0, "MSEDCL"))
        assertEquals(listOf(1960.0, 0.0, 2140.0), billHistory(b("e", today, 2100.0, "MSEDCL"), months, rows, emptyMap()))
        assertEquals(listOf(4000.0, 0.0, 0.0), billHistory(b("man-17-2026-12", today, 4000.0, "House help"), months, emptyList(), mapOf("man-17-2026-10" to true, "man-17-2026-11" to false)))
        assertEquals(listOf(32400.0, 32400.0, 32400.0), billHistory(b("l", today, 32400.0, "HDFC Loan 7781"), months, emis, emptyMap(), emis))
    }

    // ---- the one list every screen calls ----
    private fun data(bills: List<Reminder>, marks: Map<String, Boolean> = emptyMap(), rows: List<Row> = emptyList(), asked: Map<String, String> = emptyMap()) =
        BillData(bills, rows, marks, today, loans = loansIn(rows, emptyMap()), askedOn = asked)

    @Test fun everyScreenGetsTheSameAnswer() {
        val d = data(open + gone, gone.associate { it.id to true })
        val m = billsBetween(d, from, to)
        assertEquals(13, m.all.size); assertEquals(2, m.needYou); assertEquals(32418.0, m.leftSum, 0.0)
        assertEquals(mapOf(BillStanding.PAID to 6, BillStanding.LATE to 1, BillStanding.DUE to 6), m.all.groupingBy { it.state(today) }.eachCount())
        assertEquals(1, billsBetween(data(open, asked = mapOf("help" to today)), from, to).needYou)
        // The mock's January: every monthly bill again needs its own source; a dated one is simply there, and nothing is late.
        val next = billsBetween(data(listOf(b("p", "2027-01-02", 1499.0))), "2026-12-30", "2027-01-28")
        assertEquals(listOf(BillStanding.DUE), next.all.map { it.state(today) }); assertEquals(0, next.needYou)
        assertEquals(BillStanding.LATE, billsBetween(data(listOf(b("n", "2026-11-05", 9.0))), "2026-10-28", "2026-11-26").all.single().state(today))
    }

    @Test fun oneMonthsPaymentDoesNotMoveTheMonthBefore() {
        // Added by hand and ticked in both months; only December's payment is known. November's stays in November.
        val loan = listOf(b("l11", "2026-11-11", 32400.0, "Home loan"), b("l12", "2026-12-11", 32400.0, "Home loan"))
        val d = data(loan, rows = listOf(row("r", "2026-12-11", 32400.0, "Home loan EMI", "EMI"))).copy(marks = mapOf("l11" to true, "l12" to true))
        assertEquals(listOf("l11"), billsBetween(d, "2026-10-29", "2026-11-26").paid.map { it.bill.id })
        assertEquals(listOf("l12"), billsBetween(d, from, to).paid.map { it.bill.id })
        // One really paid late still counts in the month it was paid.
        val late = data(loan.take(1), rows = listOf(row("r", "2026-12-02", 32400.0, "Home loan EMI", "EMI"))).copy(marks = mapOf("l11" to true))
        assertTrue(billsBetween(late, "2026-10-29", "2026-11-26").all.isEmpty()); assertEquals(1, billsBetween(late, from, to).paid.size)
    }

    @Test fun severalMonthsAndTheLateOnesFromBefore() {
        val d = data(listOf(b("old", "2026-11-25", 5.0), b("a", "2026-12-24", 7.0)), rows = emis)
        val m = billsBetween(d, from, to)
        assertEquals(listOf("old", "loan-HDFC Loan 7781-2026-12-11", "a"), m.all.map { it.bill.id }); assertEquals(2, m.dueBetween(from, to).all.size)
        assertEquals(4, billsBetween(d, "2026-09-01", to).paid.size)
    }

    @Test fun iconsFollowTheMock() {
        fun i(n: String?, account: String = "", raw: String = "") = billIcon(b("x", today, 1.0, n, account = account).copy(raw = raw))
        assertEquals(listOf("gym", "user", "Bills", "wifi", "drop", "build", "phone", "flame", "play", "music", "tv", "home", "shield", "school", "Bills"),
            listOf("Gym membership", "House help", "Electricity", "Jio fiber", "Milk, monthly", "Society maintenance", "Airtel postpaid", "Cooking gas", "Netflix", "Music class", "Prime Video", "Rent", "LIC policy 4410", "School fees", "Something else").map { i(it) })
        assertEquals("card", i(null, "HDFC CC 1291")); assertEquals("bank", i("HDFC Loan 7781", raw = "EMI loan")); assertEquals("Bills", i(null))
    }

    @Test fun aCardsNextBillIsAnEstimateUntilItsStatementComes() {
        val jan = "2026-12-30" to "2027-01-28"
        val nov = b("s1", "2026-11-23", 9000.0, null, "S", "HDFC CC 1291", 450.0); val dec = b("s2", "2026-12-23", 18240.0, null, "S", "HDFC CC 1291", 910.0)
        val m = billsBetween(data(listOf(nov, dec)), jan.first, jan.second)
        val e = m.all.single()
        assertEquals("2027-01-23", e.bill.dueDate); assertEquals(18240.0, e.bill.amount, 0.0); assertTrue(e.estimate); assertEquals(18240.0, m.leftSum, 0.0)
        assertEquals(BillPart.LATER, e.part); assertEquals(BillStanding.DUE, e.state(today)); assertEquals(0, m.needYou)
        // The real one takes its place, whatever day it is due.
        val real = billsBetween(data(listOf(nov, dec, b("s3", "2027-01-20", 4320.0, null, "S", "HDFC CC 1291", 200.0))), jan.first, jan.second).all.single()
        assertEquals("s3", real.bill.id); assertTrue(!real.estimate)
        // No statement yet, or none for over two months: no guess. A tick can't make one paid.
        assertEquals(0, billsBetween(data(emptyList()), jan.first, jan.second).all.size)
        assertEquals(0, billsBetween(data(listOf(b("old", "2026-09-23", 9000.0, null, "S", "HDFC CC 1291", 450.0))), jan.first, jan.second).all.size)
        assertTrue(billsBetween(data(listOf(dec), marks = mapOf(e.bill.id to true)), jan.first, jan.second).all.single().let { it.estimate && !it.paid })
    }

    @Test fun anEstimateNeverCountsInTheMonthUnderWay() {
        // November's statement is the last one, and December's hasn't come: nothing is guessed for December, asked for whole or from tomorrow.
        val d = data(listOf(b("s1", "2026-11-23", 9000.0, null, "S", "HDFC CC 1291", 450.0)), marks = mapOf("s1" to true))
        assertTrue(billsBetween(d, from, to).all.none { it.estimate })
        val end = MonthCycle.range(MonthCycle.monthOf(today)).second
        assertEquals(0, billsBetween(d, "2026-12-21", end).all.size)
        // What reminders look at: from 30 days ago to a week from now.
        assertTrue(billsBetween(d, "2026-11-20", "2026-12-27").all.none { it.estimate })
    }

    @Test fun aPaymentThatDoesNotCountMovesNoBill() {
        val nov = "2026-10-28" to "2026-11-26"
        val bill = b("n", "2026-11-24", 2140.0, "Electricity"); val ticked = mapOf("n" to true)
        fun paid(kind: Kind) = listOf(row("p", "2026-12-04", 2140.0, "Electricity", kind = kind))
        // Paid on 4 December it belongs to December; the same payment marked "don't count" leaves it where it is due.
        assertEquals(1, billsBetween(data(listOf(bill), ticked, paid(Kind.EXPENSE)), from, to).paid.size)
        val d = data(listOf(bill), ticked, paid(Kind.IGNORE))
        assertEquals(0, billsBetween(d, from, to).all.size)
        assertEquals("n", billsBetween(d, nov.first, nov.second).paid.single().bill.id); assertNull(billsBetween(d, nov.first, nov.second).paid.single().paidOn)
        // Nor does it pay one, or a plan's.
        assertEquals(BillPart.LATE, billsBetween(data(listOf(b("e", "2026-12-15", 2140.0, "Electricity")), rows = listOf(row("q", "2026-12-15", 2140.0, "Electricity", kind = Kind.IGNORE))), from, to).all.single().part)
        val plan = BillData(emptyList(), listOf(row("r", "2026-12-03", 15000.0, "Landlord", kind = Kind.IGNORE)), emptyMap(), today, plan = listOf(item("rent", "Rent", 15000.0, 5, "Landlord")))
        assertTrue(billsBetween(plan, from, to).all.none { it.paid })
    }

    @Test fun aLoanKeptOutOfSpendingIsStillABill() {
        fun emi(date: String, kind: Kind) = row("l$date$kind", date, 32400.0, "HDFC Loan 7781", "EMI", kind)
        val out = listOf(emi("2026-11-11", Kind.IGNORE), emi("2026-12-11", Kind.IGNORE))
        assertEquals(1, billsBetween(data(emptyList(), rows = out), from, to).paid.size)
        // A second copy marked "don't count" adds no EMI and doesn't move the next one.
        val twice = listOf(emi("2026-11-11", Kind.EXPENSE), emi("2026-12-11", Kind.EXPENSE), emi("2026-12-14", Kind.IGNORE)); val d = data(emptyList(), rows = twice).copy(loans = loansIn(payingRows(twice), emptyMap()))
        assertEquals(1, billsBetween(d, from, to).paid.size)
        assertEquals("2027-01-11", billsBetween(d, "2026-12-30", "2027-01-28").all.single().bill.dueDate)
    }

    @Test fun aRemovedBillDoesNotComeBackByItself() {
        val gym = b("man-17-2026-12", today, 1500.0, "Gym membership", recurring = true); val jan = "2026-12-30" to "2027-01-28"
        val auto = Mandate("m", "Gym membership", 1500.0, "HDFC 5997", "active", "2027-01-20", 0L, 0L, "", "")
        val d = BillData(listOf(gym), emptyList(), emptyMap(), today, spotted = listOf(item("s", "Gym membership", 1500.0, 20, "Gym membership"), item("t", "Tuition", 900.0, 22, "Tuition")), mandates = listOf(auto))
        assertEquals(listOf("Gym membership", "Tuition"), billsBetween(d, from, to).left.map { it.bill.counterparty })
        val r = d.copy(extras = BillExtras(gone = setOf("man-17")))
        assertEquals(listOf("Tuition"), billsBetween(r, from, to).left.map { it.bill.counterparty })
        assertTrue(billsBetween(r, jan.first, jan.second).all.none { it.bill.counterparty == "Gym membership" })
        // On the phone the removed one isn't even read, so its payments make a bill of their own: that one stays away too.
        val again = d.copy(bills = listOf(b("repeat-Gym membership-2026-12", today, 1500.0, "Gym membership", "repeat")), extras = BillExtras(gone = setOf("man-17"), goneNames = setOf("Gym membership")))
        assertEquals(listOf("Tuition"), billsBetween(again, from, to).left.map { it.bill.counterparty })
    }
}
