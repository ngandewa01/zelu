package com.koolicream.zelu

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

// The rules that used to live inside the old screens: what state a bill is in, what is safe to spend a day, who owes whom,
// and what a loan's EMI is.
class HomeRulesTest {
    private val today = "2026-12-20"
    private fun bill(id: String, due: String, amount: Double, name: String = "Gym", account: String = "", done: Boolean = false, recurring: Boolean = false) =
        Reminder(id, due, amount, null, name, account, recurring, "", "manual", done)
    private fun row(id: String, date: String, amount: Double, who: String? = "Shop", kind: Kind = Kind.EXPENSE, dir: Dir = Dir.DEBIT, cat: String = "Food", account: String = "HDFC 1234", ms: Long = 0) =
        Row(id, date, paiseOf(amount), dir, who, null, "", "HDFCBK", account, kind, cat, ms)

    // ---- bill status ----
    private fun st(b: Reminder, marks: Map<String, Boolean> = emptyMap(), auto: Set<String> = emptySet()) = billStatus(b, marks, auto, today)

    @Test fun aBillGoesFromLaterToSoonToTodayToLate() {
        assertEquals(BillStatus.LATER, st(bill("a", "2026-12-24", 500.0)))
        assertEquals(BillStatus.SOON, st(bill("a", "2026-12-23", 500.0)))
        assertEquals(BillStatus.SOON, st(bill("a", "2026-12-21", 500.0)))
        assertEquals(BillStatus.TODAY, st(bill("a", today, 500.0)))
        assertEquals(BillStatus.LATE, st(bill("a", "2026-12-19", 500.0)))
    }

    @Test fun aBillIsPaidWhenTickedMatchedOrStoredAsDone() {
        assertEquals(BillStatus.PAID, st(bill("a", today, 500.0), mapOf("a" to true)))
        assertEquals(BillStatus.PAID, st(bill("a", today, 500.0), auto = setOf("a")))
        assertEquals(BillStatus.PAID, st(bill("a", today, 500.0, done = true)))
    }

    @Test fun yourOwnTickWinsOverAMatch() {
        assertEquals(BillStatus.LATE, st(bill("a", "2026-12-10", 500.0, done = true), mapOf("a" to false), setOf("a")))
    }

    @Test fun aBillMoreThanThirtyDaysLateIsLetGoButNeverCalledPaid() {
        assertEquals(BillStatus.LATE, st(bill("a", "2026-11-20", 500.0)))
        assertEquals(BillStatus.LET_GO, st(bill("a", "2026-11-19", 500.0)))
        assertEquals(BillStatus.LATE, st(bill("a", "2026-10-01", 500.0), mapOf("a" to false)))
    }

    @Test fun theCountOnBillsIsLateAndDueToday() {
        val bills = listOf(bill("late", "2026-12-18", 1.0), bill("today", today, 1.0), bill("soon", "2026-12-22", 1.0), bill("paid", today, 1.0), bill("old", "2026-10-01", 1.0))
        assertEquals(2, billsNeedingYou(bills, mapOf("paid" to true), emptySet(), today))
    }

    @Test fun aPaymentToTheSameNameSettlesABill() {
        val b = bill("a", "2026-12-18", 999.0, "Jio Fiber")
        assertEquals(setOf("a"), autoSettledReminders(listOf(b), listOf(row("p", "2026-12-17", 999.0, "JIO FIBER"))))
        assertEquals(emptySet<String>(), autoSettledReminders(listOf(b), listOf(row("p", "2026-12-17", 899.0, "JIO FIBER"))))
        assertEquals(emptySet<String>(), autoSettledReminders(listOf(b), listOf(row("p", "2026-12-01", 999.0, "JIO FIBER"))))
    }

    // ---- safe to spend ----
    private val from = "2026-11-27"; private val to = "2026-12-29"
    /** The line as Home works it out: the month's bill list, then the money. [on] is the day it is read. */
    private fun safe(plan: Double, spent: Double, bills: List<Reminder>, marks: Map<String, Boolean> = emptyMap(), rows: List<Row> = emptyList(),
                     markedOn: Map<String, String> = emptyMap(), on: String = today, out: Boolean = false): SafeToSpend? =
        safeToSpend(plan, spent, billsThisMonth(BillFacts(bills.map { DatedBill(it) }, rows, marks, on, markedOn), from, to), rows, from, to, on, out)
    /** The same, with "spent" added up from the payments themselves on top of [spent]. */
    private fun live(bills: List<Reminder>, marks: Map<String, Boolean> = emptyMap(), rows: List<Row> = emptyList(), markedOn: Map<String, String> = emptyMap(), on: String = today) =
        safe(60000.0, 42180.0 + rows.filter { it.kind == Kind.EXPENSE && it.date in from..to }.sumOf { it.amount }, bills, marks, rows, markedOn, on)!!

    @Test fun theMocksOwnNumbers() {
        val bills = listOf(6000.0, 3500.0, 2140.0, 1299.0, 905.0, 334.0).mapIndexed { i, a -> bill("b$i", "2026-12-2${i + 1}", a) }
        val s = safe(60000.0, 42180.0, bills)!!
        assertEquals(17820.0, s.left, 0.0); assertEquals(14178.0, s.bills, 0.0); assertEquals(6, s.billCount)
        assertEquals(9, s.days); assertEquals(3642.0, s.rest, 0.0); assertEquals(404L, s.perDay); assertFalse(s.short)
    }

    @Test fun cardBillsPaidBillsAndLaterMonthsAreLeftOut() {
        val bills = listOf(bill("card", "2026-12-23", 8000.0, "HDFC Card", "HDFC CC 1291"), bill("paid", "2026-12-22", 700.0, "Water"), bill("next", "2027-01-02", 900.0), bill("gym", "2026-12-28", 1500.0))
        val s = safe(60000.0, 40000.0, bills, rows = listOf(row("w", "2026-12-20", 700.0, "Water")))!!
        assertEquals(1500.0, s.bills, 0.0); assertEquals(1, s.billCount)
    }

    @Test fun aLateBillStillHasToBePaidFromWhatIsLeft() {
        assertEquals(1500.0, safe(60000.0, 0.0, listOf(bill("a", "2026-12-15", 1500.0)))!!.bills, 0.0)
    }

    @Test fun emisAreLeftOutOnlyWhenTheyAreLeftOutOfSpending() {
        val b = listOf(bill("e", "2026-12-25", 12000.0, "Home Loan EMI"))
        assertEquals(12000.0, safe(60000.0, 0.0, b)!!.bills, 0.0)
        assertEquals(0.0, safe(60000.0, 0.0, b, out = true)!!.bills, 0.0)
    }

    @Test fun billsBiggerThanWhatIsLeftSaysHowShort() {
        val s = safe(60000.0, 55000.0, listOf(bill("a", "2026-12-25", 7000.0)))!!
        assertTrue(s.short); assertEquals(-2000.0, s.rest, 0.0); assertEquals(0L, s.perDay)
    }

    @Test fun theLastDayOfTheMonthStillCountsAsOne() {
        assertEquals(1, safe(60000.0, 59000.0, emptyList(), on = "2026-12-29")!!.days)
    }

    @Test fun noPlanMeansNoFigure() = assertNull(safe(0.0, 500.0, emptyList()))

    // A tick moves no money: the figure never goes up because of it (the mock keeps a bill paid today in the sum).
    private val help = bill("help", "2026-12-15", 4000.0, "House help"); private val gym = bill("gym", "2026-12-20", 1500.0, "Gym")
    private val ticked = mapOf("help" to true); private val onDay = mapOf("help" to today)

    @Test fun tickingACashBillKeepsItsMoneyHeldBack() {
        val before = live(listOf(help, gym)); val after = live(listOf(help, gym), ticked, markedOn = onDay)
        assertEquals(before.perDay, after.perDay); assertEquals(5500.0, after.bills, 0.0); assertEquals(2, after.billCount); assertEquals(4000.0, after.ticked, 0.0)
        assertEquals(before.perDay, live(listOf(help, gym)).perDay)                      // the tick taken back
    }

    @Test fun theDayAfterATickTheMoneyIsStillHeldBack() {
        val next = "2026-12-21"
        assertEquals(live(listOf(help, gym), on = next).perDay, live(listOf(help, gym), ticked, markedOn = onDay, on = next).perDay)
        assertEquals(live(listOf(help, gym), on = to).rest, live(listOf(help, gym), ticked, markedOn = onDay, on = to).rest, 0.0)
    }

    @Test fun aTickWithNoDayKeptFromAnOlderZeluIsHeldBackToo() =
        assertEquals(live(listOf(help)).perDay, live(listOf(help), ticked).perDay)

    @Test fun thePaymentTakesTheTickedBillsPlaceAndIsNeverCountedTwice() {
        val before = live(listOf(help, gym)).rest
        for (r in listOf(row("a", today, 4000.0, "House help"), row("b", "2026-12-22", 4000.0, "Sunita K"), row("c", "2026-12-19", 4000.0, null), row("d", "2026-12-21", 4200.0, "House help"))) {
            val s = live(listOf(help, gym), ticked, listOf(r), onDay, "2026-12-22")
            assertEquals(r.id, 1500.0, s.bills, 0.0); assertEquals(r.id, 0.0, s.ticked, 0.0)
            assertEquals(r.id, before - (r.amount - 4000.0), s.rest, 0.0)
        }
    }

    @Test fun aPaymentLongBeforeOrOfAnotherAmountIsNotTheTickedBills() {
        for (r in listOf(row("a", "2026-12-12", 4000.0, "Shop"), row("b", today, 3999.0, "Shop"), row("c", "2026-12-28", 4000.0, "Shop")))
            assertEquals(r.id, 4000.0, live(listOf(help), ticked, listOf(r), onDay, "2026-12-28").bills, 0.0)
    }

    @Test fun aBillTickedDaysAfterItWasPaidToAnotherNameIsCountedOnce() {
        val paid = row("a", "2026-12-15", 4000.0, "Sunita K")
        val s = live(listOf(help, gym), ticked, listOf(paid), onDay)
        assertEquals(1500.0, s.bills, 0.0); assertEquals(0.0, s.ticked, 0.0); assertEquals(live(listOf(help, gym)).rest, s.rest, 0.0)
        assertEquals(1500.0, live(listOf(help, gym), ticked, listOf(paid.copy(date = "2026-12-13")), onDay).bills, 0.0)       // a week before
        assertEquals(5500.0, live(listOf(help, gym), ticked, listOf(paid.copy(date = "2026-12-12")), onDay).bills, 0.0)       // longer ago
        // Two that fit: Zelu can't know which, so the money stays held back. One beside the tick is the likelier.
        val other = row("b", "2026-12-16", 4000.0, "Shop")
        assertEquals(5500.0, live(listOf(help, gym), ticked, listOf(paid, other), onDay).bills, 0.0)
        assertEquals(1500.0, live(listOf(help, gym), ticked, listOf(paid, other, row("c", today, 4000.0, "Shop")), onDay).bills, 0.0)
        // One of the two pays another bill by name: the other is the ticked bill's.
        val cook = bill("cook", "2026-12-16", 4000.0, "Cook")
        assertEquals(0.0, live(listOf(help, cook), ticked, listOf(paid, other.copy(counterparty = "Cook")), onDay).bills, 0.0)
    }

    @Test fun onePaymentStandsForOneTickedBill() {
        val two = listOf(help, bill("cook", "2026-12-16", 4000.0, "Cook")); val marks = mapOf("help" to true, "cook" to true); val days = mapOf("help" to today, "cook" to today)
        assertEquals(4000.0, live(two, marks, listOf(row("a", today, 4000.0, "Sunita K")), days).bills, 0.0)
        // A payment that pays another bill by name is that bill's.
        assertEquals(4000.0, live(two, ticked, listOf(row("a", "2026-12-17", 4000.0, "Cook")), onDay).bills, 0.0)
    }

    @Test fun aBillPaidByMessageFromTheStartMovesFromBillsToSpent() {
        val before = live(listOf(help, gym)); val after = live(listOf(help, gym), rows = listOf(row("g", today, 1500.0, "Gym")))
        assertEquals(before.rest, after.rest, 0.0); assertEquals(4000.0, after.bills, 0.0)
        assertEquals(after.rest, live(listOf(help, gym), mapOf("gym" to true), listOf(row("g", today, 1500.0, "Gym")), mapOf("gym" to today)).rest, 0.0)   // ticked as well
    }

    @Test fun lateBillsAndOnesPaidFromLastMonth() {
        val old = bill("old", "2026-11-25", 900.0, "Water"); val rent = bill("rent", "2026-12-01", 15000.0, "Rent")
        assertEquals(live(listOf(old)).rest, live(listOf(old), mapOf("old" to true), markedOn = mapOf("old" to today)).rest, 0.0)
        assertEquals(900.0, live(listOf(old)).bills, 0.0)
        assertEquals(0.0, live(listOf(rent), mapOf("rent" to true), markedOn = mapOf("rent" to "2026-11-26")).bills, 0.0)       // ticked before this month began
        assertEquals(0.0, live(listOf(rent), rows = listOf(row("r", "2026-11-26", 15000.0, "Rent"))).bills, 0.0)
    }

    @Test fun noTickInAnyOrderEverRaisesTheFigure() {
        val bills = listOf(help, gym, bill("old", "2026-11-25", 900.0, "Water"), bill("milk", "2026-12-28", 1860.0, "Milk"), bill("card", "2026-12-23", 18240.0, "HDFC Card", "HDFC CC 1291"))
        for (on in listOf(today, "2026-12-21", "2026-12-29")) for (mask in 0 until 32) {
            val ids = bills.filterIndexed { i, _ -> mask shr i and 1 == 1 }.map { it.id }
            // On the 29th Zelu has let go of Water, 34 days late: a tick then takes its money, never gives any.
            assertTrue("$on $ids", live(bills, ids.associateWith { true }, markedOn = ids.associateWith { on }, on = on).rest <= live(bills, on = on).rest)
        }
    }

    @Test fun takingATickBackLeavesTheBankMessageToDecide() {
        val m = billsThisMonth(BillFacts(listOf(DatedBill(help)), emptyList(), ticked, today, onDay), from, to).paid.single()
        assertNull(notPaidMark(m, today, emptyList()))
        val r = row("a", "2026-12-16", 4000.0, "House help"); val seen = billsThisMonth(BillFacts(listOf(DatedBill(help)), listOf(r), ticked, today, onDay), from, to).paid.single()
        assertEquals(false, notPaidMark(seen, today, listOf(r)))                                    // "no" against a payment Zelu saw
        assertEquals(0.0, live(listOf(help), rows = listOf(r)).bills, 0.0)               // unticked, then the message came: paid, counted once
        assertEquals(BillStatus.PAID, st(help, emptyMap(), setOf("help")))
    }

    // Two Airtel bills of ₹999 from one bank, a day apart, and one payment: Zelu's rules call both paid.
    @Test fun notPaidSticksOnABillTickedByAnotherBillsPayment() {
        val rows = listOf(row("p", "2026-12-17", 999.0, "Airtel postpaid"))
        val two = listOf(bill("post", "2026-12-18", 999.0, "Airtel postpaid", "HDFC 1234"), bill("fiber", "2026-12-19", 999.0, "Airtel fiber", "HDFC 1234")).map { it.copy(source = "sms") }
        fun month(marks: Map<String, Boolean>) = billsThisMonth(BillFacts(two.map { DatedBill(it.copy(done = marks[it.id] ?: (Reconcile.paidBy(it, rows) != null))) }, rows, marks, today, emptyMap()), from, to)   // done as Storage.loadReminders sets it
        for (before in listOf(emptyMap(), mapOf("fiber" to true))) {
            val line = month(before).all.first { it.bill.id == "fiber" }; assertTrue(line.paid)
            val said = notPaidMark(line, today, rows)
            val after = month(if (said == null) before - "fiber" else before + ("fiber" to said))
            assertFalse("$before", after.all.first { it.bill.id == "fiber" }.paid)
            assertTrue(after.all.first { it.bill.id == "post" }.paid)
        }
    }

    // ---- people ----
    @Test fun whatPeopleOweCountsRepaymentsAndJoinsSpellings() {
        val rows = listOf(row("1", today, 500.0, "Ravi", Kind.LENT), row("2", today, 300.0, "ravi ", Kind.LENT), row("3", today, 1000.0, "Meera", Kind.BORROWED, Dir.CREDIT))
        val p = personBalances(rows, mapOf("ravi" to 200.0, "b:meera" to 1000.0)).associateBy { it.name.lowercase().trim() }
        assertEquals(600.0, p.getValue("ravi").lentLeft, 0.0); assertEquals(600.0, p.getValue("ravi").net, 0.0)
        assertEquals(0.0, p.getValue("meera").borrowedLeft, 0.0)
    }

    @Test fun aRepaymentNeverMakesABalanceNegative() =
        assertEquals(0.0, personBalances(listOf(row("1", today, 500.0, "Ravi", Kind.LENT)), mapOf("ravi" to 900.0)).first().lentLeft, 0.0)

    // ---- loans ----
    private val emis = listOf("2026-09-05" to 12000.0, "2026-10-05" to 12000.0, "2026-11-05" to 12350.0, "2026-08-05" to 90000.0).mapIndexed { i, (d, a) -> row("e$i", d, a, "HDFC Loan 4321", cat = "EMI") }

    @Test fun theUsualEmiIsTheMiddleOfTheLastThree() { assertEquals(12000.0, usualEmiOf(emis), 0.0); assertEquals(0.0, usualEmiOf(emptyList()), 0.0) }
    @Test fun theNextEmiIsAMonthAfterTheLast() = assertEquals("2026-12-05", nextEmiDate(emis))
    @Test fun loansComeFromEmisAndFromAccountsYouMarked() {
        val rows = emis + row("x", today, 200.0) + row("k", today, 900.0, "Someone", account = "Kisetsu 77")
        assertEquals(setOf("HDFC Loan 4321", "Kisetsu 77"), loansIn(rows, mapOf("Kisetsu 77" to "loan", "HDFC 1234" to "savings")).keys)
    }

    // ---- bank cards ----
    private fun at(s: String) = java.text.SimpleDateFormat("yyyy-MM-dd HH:mm", java.util.Locale.US).apply { timeZone = Dates.IST }.parse(s)!!.time

    @Test fun theBanksOwnFigureStandsUntilSomethingIsPaid() {
        val t = at("2026-12-20 13:05")
        val c = bankCards(mapOf("HDFC 1234" to (5000.0 to t)), emptySet(), emptyMap(), emptySet(), listOf(row("p", today, 900.0, ms = t - 60_000)), "Cash", today).single()
        assertEquals(5000.0, c.balance!!, 0.0); assertEquals("Updated 1:05 PM", c.foot); assertFalse(c.about); assertEquals("Savings •• 1234", c.sub); assertEquals("HDFC", c.name)
    }

    @Test fun homeTheAccountsPageAndLinkedAccountsShowOneBalance() {
        val t = at("2026-12-01 13:05"); val bal = mapOf("HDFC 1234" to (148210.0 to t))
        val rows = listOf(row("p", today, 45374.0, ms = at("2026-12-20 09:00")), row("old", "2026-11-30", 700.0, ms = at("2026-11-30 09:00")))
        val c = bankCards(bal, emptySet(), emptyMap(), emptySet(), rows, "Cash", today).single()
        assertEquals(102836.0, c.balance!!, 0.0); assertTrue(c.about); assertEquals("Bank said ₹1,48,210 on 1 Dec", c.foot.replace('\u00a0', ' '))
        assertEquals(10283600L, passbook(rows, "HDFC 1234", bal["HDFC 1234"], false, today).now)
        val acct = AccountBook.Acct("HDFC 1234", "savings", AccountBook.Stat(2, today, 45374.0, ""), emptyList(), 148210.0, null, false)
        assertEquals("₹1,02,836" to "about now", accountSums(listOf(acct), rows, bal, emptySet(), emptyMap(), today)["HDFC 1234"])
        assertEquals("₹1,48,210" to "Bank, 1 Dec", accountSums(listOf(acct), rows.drop(1), bal, emptySet(), emptyMap(), today)["HDFC 1234"])
    }

    @Test fun moreSpentThanThereWasStaysAtTheBanksWordEverywhere() {
        val t = at("2026-12-01 13:05"); val bal = mapOf("HDFC 1234" to (500.0 to t)); val rows = listOf(row("p", today, 900.0, ms = at("2026-12-20 09:00")))
        val c = bankCards(bal, emptySet(), emptyMap(), emptySet(), rows, "Cash", today).single()
        assertEquals(500.0, c.balance!!, 0.0); assertFalse(c.about); assertEquals("Updated Tue 1 Dec", c.foot)
    }

    @Test fun aTypedBalanceMovesWithWhatYouAddAndSaysSo() {
        val t = at("2026-12-18 10:00"); val bal = mapOf("SBI" to (9000.0 to t))
        assertEquals("Balance you entered, 18 Dec", bankCards(bal, setOf(t), emptyMap(), emptySet(), emptyList(), "Cash", today).single().foot)
        val c = bankCards(bal, setOf(t), emptyMap(), emptySet(), listOf(row("p", today, 400.0, account = "SBI", ms = t + 1)), "Cash", today).single()
        assertEquals(8600.0, c.balance!!, 0.0); assertEquals("Counted from your entries", c.foot)
    }

    @Test fun cardsLoansHiddenAccountsAndBareCashStayOut() {
        val t = at("2026-12-19 10:00")
        val c = bankCards(mapOf("HDFC CC 1291" to (1.0 to t), "SBI Loan 777" to (1.0 to t), "ICICI 9" to (1.0 to t), "Axis 5" to (70.0 to t)), emptySet(), mapOf("Axis 5" to "savings"),
            setOf("ICICI 9"), listOf(row("c", today, 10.0, account = "Cash"), row("m", today, 10.0, account = "manual")), "Cash", today)
        assertEquals(listOf("Axis 5"), c.map { it.key }); assertEquals("Updated yesterday", c[0].foot)
    }

    @Test fun theFullestComesFirstAndAnUnknownBalanceLast() {
        val t = at("2026-12-15 10:00")
        val c = bankCards(mapOf("A 1" to (10.0 to t), "B 2" to (900.0 to t)), emptySet(), emptyMap(), emptySet(), listOf(row("p", today, 5.0, account = "C 3")), "Cash", today)
        assertEquals(listOf("B 2", "A 1", "C 3"), c.map { it.key }); assertNull(c[2].balance); assertEquals("Updated Tue 15 Dec", c[0].foot)
    }
}
