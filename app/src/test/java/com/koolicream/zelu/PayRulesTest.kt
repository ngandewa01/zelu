package com.koolicream.zelu

import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

// What Payments lists, what each payment counts for, the chips, search, filters, days and the day strip.
class PayRulesTest {
    private val today = "2026-12-20"
    private var n = 0
    private fun row(who: String?, amount: Double, kind: Kind = Kind.EXPENSE, cat: String = "Food", date: String = today, time: String = "10:00", id: String = "r" + n++,
                    dir: Dir = if (kind == Kind.INCOME || kind == Kind.REFUND || kind == Kind.BORROWED) Dir.CREDIT else Dir.DEBIT, account: String = "HDFC 0000", raw: String = "Paid at $time") =
        Row(id, date, paiseOf(amount), dir, who, null, raw, "HDFCBK", account, kind, cat, 0)
    private fun items(vararg r: Row, facts: PayFacts = PayFacts()) = payItems(r.toList(), facts)
    private fun names(l: List<PayItem>) = l.map { it.row.counterparty }

    // ---- what is listed and what it counts for ----
    @Test fun theTopSaysWhatHomeSays() {
        val rows = listOf(row("Swiggy", 384.0), row("DMart", 870.5), row("Meera", 2400.0, Kind.INCOME, "Received"), row("Myntra", 200.0, Kind.REFUND, "Shopping"),
            row("Amazon", 99.0, Kind.REFUND, "Refund"), row("Ravi", 500.0, Kind.LENT, "Lent"), row("Fund", 5000.0, Kind.INVEST, "Investment"),
            row(null, 700.0, Kind.TRANSFER, "Self transfer"), row("Paytm", 40.0, Kind.IGNORE, "Wallet"))
        val t = payTotals(payItems(rows, PayFacts())); val home = Analytics.summarize(rows)
        assertEquals(paiseOf(home.spent), t.spent); assertEquals(paiseOf(home.income), t.into)
        assertEquals("moves and Zelu's own hidden rows aside", 7, t.count)
    }

    @Test fun aLoanInstalmentIsLeftOutWhenHomeLeavesItOut() {
        val r = arrayOf(row("Home loan", 20000.0, cat = "EMI"), row("Swiggy", 100.0))
        assertEquals(2010000, payTotals(items(*r)).spent)
        val off = items(*r, facts = PayFacts(leaveOutEmi = true))
        assertEquals(10000, payTotals(off).spent)
        assertEquals(PayTag.OUT_OF_BUDGET, off.first { it.row.category == "EMI" }.tag)
    }

    @Test fun switchedOffDuplicateAndBudgetedOutStayListedWithTheirMark() {
        val l = items(row("Off", 10.0, Kind.IGNORE, "Food", id = "off"), row("Twice", 20.0, Kind.IGNORE, "Duplicate"), row("Rent", 30.0, Kind.IGNORE, "Rent"), row("Hidden", 40.0, Kind.IGNORE, "Ignore"),
            facts = PayFacts(notCounted = setOf("off"), categoriesOff = setOf("Rent")))
        assertEquals(mapOf("Off" to PayTag.NOT_COUNTED, "Twice" to PayTag.DUPLICATE, "Rent" to PayTag.OUT_OF_BUDGET), l.associate { it.row.counterparty to it.tag })
        assertTrue(l.none { it.counts })
    }

    @Test fun moneyLentAndInvestedIsShownButNotCounted() {
        for (k in listOf(Kind.LENT, Kind.INVEST, Kind.BORROWED)) items(row("X", 10.0, k, "Y")).single().let { assertEquals(PayTag.NOT_COUNTED, it.tag); assertFalse(it.counts) }
    }

    @Test fun aLinkedRefundMarksBothPayments() {
        val l = items(row("Myntra", 1000.0, cat = "Shopping", id = "buy", date = "2026-12-10"), row("Myntra", 400.0, Kind.REFUND, "Shopping", id = "back"), facts = PayFacts(refundFor = mapOf("back" to "buy")))
        assertEquals(PayTag.REFUNDED, l.first { it.id == "buy" }.tag); assertEquals(40000, l.first { it.id == "buy" }.refunded)
        assertEquals(PayTag.REFUND_LINKED, l.first { it.id == "back" }.tag)
        assertEquals(60000, payTotals(l).spent); assertEquals(0, payTotals(l).into)
    }

    @Test fun aSplitWithPeopleIsOnePaymentOfTheWholeAmount() {
        val i = items(row("Dinner", 400.0, id = "a#1"), row("Ravi", 300.0, Kind.LENT, "Lent", id = "a#2"), row("Asha", 300.0, Kind.LENT, "Lent", id = "a#3")).single()
        assertEquals("Dinner", i.row.counterparty); assertEquals(100000, i.paise); assertEquals(40000, i.out); assertEquals(3, i.ways); assertEquals(PayTag.SPLIT, i.tag); assertEquals("a", i.baseId)
    }

    @Test fun aSplitIntoCategoriesStaysAsItsParts() {
        val l = items(row("DMart", 400.0, id = "a#1", cat = "Groceries"), row("DMart", 300.0, id = "a#2", cat = "Shopping"))
        assertEquals(2, l.size); assertTrue(l.all { it.tag == PayTag.PART && it.partOf == 70000L })
    }

    @Test fun aMoveBetweenYourAccountsIsOneLine() {
        val out = row(null, 5000.0, Kind.TRANSFER, "Self transfer", account = "SBI 0000"); val into = row(null, 5000.0, Kind.TRANSFER, "Self transfer", dir = Dir.CREDIT, time = "10:02")
        val i = items(out, into).single()
        assertEquals("SBI 0000", i.from); assertEquals("HDFC 0000", i.to); assertEquals(PayType.MOVE, i.type); assertNull(i.tag); assertEquals(0, payTotals(listOf(i)).count)
    }

    @Test fun movesOfOtherAmountsDaysOrTheSameAccountStayApart() {
        val out = row(null, 5000.0, Kind.TRANSFER, "Self transfer", account = "SBI 0000")
        assertEquals(2, items(out, row(null, 5001.0, Kind.TRANSFER, "Self transfer", dir = Dir.CREDIT)).size)
        assertEquals(2, items(out, row(null, 5000.0, Kind.TRANSFER, "Self transfer", dir = Dir.CREDIT, date = "2026-12-18")).size)
        assertEquals(2, items(out, row(null, 5000.0, Kind.TRANSFER, "Self transfer", dir = Dir.CREDIT, account = "SBI 0000")).size)
        assertEquals("one arrival answers one departure", 2, items(out, out.copy(id = "again"), row(null, 5000.0, Kind.TRANSFER, "Self transfer", dir = Dir.CREDIT)).size)
    }

    @Test fun onlySpendingNothingCouldSortIsUnnamed() {
        assertTrue(items(row("Q1234", 10.0, cat = "Unknown")).single().unnamed)
        assertFalse(items(row("Q1234", 10.0, Kind.INCOME, "Unknown")).single().unnamed)
    }

    // ---- chips, search, filters ----
    private fun sample() = items(row("Swiggy", 384.0, time = "10:58"), row("Big Bazaar", 1590.0, cat = "Groceries", time = "09:00"), row("Q55", 60.5, cat = "Unknown", time = "08:00", account = "SBI 0000"),
        row("Meera K", 2400.0, Kind.INCOME, "Received", date = "2026-12-19"), row("Zomato", 40.0, Kind.REFUND, "Food", date = "2026-12-18"))

    @Test fun chipsAreTheCategoriesSpentOnBiggestFirstThenMoneyIn() {
        assertEquals(listOf("Groceries", "Food", MONEY_IN), payChips(sample()))
        assertEquals(emptyList<String>(), payChips(items(row("Q", 1.0, cat = "Unknown"))))
    }

    @Test fun aChipKeepsItsOwnPayments() {
        assertEquals(listOf("Swiggy", "Zomato"), names(payPicked(sample(), PayPick("Food"))))
        assertEquals(listOf("Meera K", "Zomato"), names(payPicked(sample(), PayPick(MONEY_IN))))
        assertEquals("a chip's total is its payments' total", 34400L, payTotals(payPicked(sample(), PayPick("Food"))).spent)
    }

    @Test fun searchFindsNamesCategoriesAccountsNotesAndAmounts() {
        fun find(q: String) = names(payPicked(sample(), PayPick(query = q)) { if (it == sample().first().baseId) "Office" else null })
        assertEquals(listOf("Swiggy"), find(" SWIG ")); assertEquals(listOf("Big Bazaar"), find("groc")); assertEquals(listOf("Q55"), find("sbi"))
        assertEquals(listOf("Big Bazaar"), find("1,59")); assertEquals(listOf("Q55"), find("₹60.5")); assertEquals(emptyList<String>(), find("0.5")); assertEquals(emptyList<String>(), find("nothing"))
    }

    @Test fun wordsMadeOnceFindTheSamePayments() {
        val note = { id: String -> if (id == sample().first().baseId) "Office" else null }; val words = searchWords(sample(), note)
        for (q in listOf("swig", "groc", "sbi", "office", "1,59", "₹60.5", "cash", "nothing", "a", "food")) assertEquals(q, names(payPicked(sample(), PayPick(query = q), note = note)), names(payPicked(sample(), PayPick(query = q), words = words)))
    }

    @Test fun searchFindsANoteAndASplitsWholeAmount() {
        val l = items(row("Dinner", 400.0, id = "a#1"), row("Ravi", 600.0, Kind.LENT, "Lent", id = "a#2"))
        assertEquals(1, payPicked(l, PayPick(query = "office")) { if (it == "a") "Office party" else null }.size)
        assertEquals(1, payPicked(l, PayPick(query = "1000")).size); assertEquals(1, payPicked(l, PayPick(query = "400")).size)
    }

    @Test fun filtersNarrowTogether() {
        assertEquals(listOf("Q55"), names(payPicked(sample(), PayPick(unnamedOnly = true))))
        assertEquals(listOf("Q55"), names(payPicked(sample(), PayPick(accounts = setOf("SBI 0000")))))
        assertEquals(emptyList<String>(), names(payPicked(sample(), PayPick("Food", accounts = setOf("SBI 0000")))))
        assertEquals(listOf("Meera K", "Big Bazaar", "Swiggy", "Q55", "Zomato"), names(payPicked(sample(), PayPick(largestFirst = true))))
        assertFalse(PayPick(largestFirst = true).narrows); assertEquals(3, PayPick(largestFirst = true, unnamedOnly = true, accounts = setOf("a")).words)
    }

    @Test fun peopleAreThoseYouLendToBorrowFromSplitWithOrGroup() {
        val rows = listOf(row("Ravi", 1.0, Kind.LENT, "Lent"), row("ravi ", 2.0), row("Asha", 3.0), row("Swiggy", 4.0), row("Office", 5.0, id = "s#1"), row("Dev", 6.0, Kind.LENT, "Lent", id = "s#2"))
        val people = knownPeople(rows, listOf(listOf("Asha")))
        assertEquals(setOf("ravi", "asha", "dev"), people)
        assertEquals(setOf("Ravi", "ravi ", "Asha", "Office"), names(payPicked(payItems(rows, PayFacts()), PayPick(peopleOnly = true), people)).toSet())
    }

    // ---- days ----
    @Test fun aDayShowsItsSpendingElseItsMoneyIn() {
        val d = payDays(sample())
        assertEquals(listOf("2026-12-20", "2026-12-19", "2026-12-18"), d.map { it.date })
        assertEquals(203450L, d[0].spent); assertEquals(0L, d[1].spent); assertEquals(240000L, d[1].into); assertEquals("a refund alone never reads as minus spending", 0L, d[2].spent)
    }

    @Test fun dayNames() {
        assertEquals("Today", payDayName(today, today)); assertEquals("Yesterday", payDayName("2026-12-19", today))
        assertEquals("Wed 16 Dec", payDayName("2026-12-16", today)); assertEquals("Wed 31 Dec 2025", payDayName("2025-12-31", today))
        assertEquals("Yest.", payDayShort("2026-12-19", today)); assertEquals("18 Dec", payDayShort("2026-12-18", today))
    }

    @Test fun theBarsAreMeasuredAgainstTheDaysInView() {
        val week = listOf(300.0, 900.0, 0.0, 1200.0, 450.0, 640.0, 210.0).map { it to 1f }
        assertEquals(1200.0, stripTop(week), 0.0)
        assertEquals("a big day in view is the full bar", 73000.0, stripTop(week.drop(1) + (73000.0 to 1f)), 0.0)
        assertEquals("one out of view counts for nothing", 1200.0, stripTop(week + (73000.0 to 0f)), 0.0)
        assertEquals(0.0, stripTop(listOf(0.0 to 1f)), 0.0); assertEquals(0.0, stripTop(emptyList()), 0.0)
        // Sliding in, the scale only goes up, and never by a jump: a hundredth of the bar changes it by a few percent.
        var last = stripTop(week)
        for (i in 1..100) { val now = stripTop(week + (73000.0 to i / 100f)); assertTrue(now >= last && now / last < 1.05); last = now }
        assertEquals(73000.0, last, 0.01)
        // The same while the first day leaves at the other side.
        last = stripTop(listOf(9000.0 to 1f, 300.0 to 1f, 200.0 to 1f))
        for (i in 99 downTo 0) { val now = stripTop(listOf(9000.0 to i / 100f, 300.0 to 1f, 200.0 to 1f)); assertTrue(now <= last && last / now < 1.05); last = now }
        assertEquals(300.0, last, 0.01)
    }

    @Test fun moreIsAlwaysTallerAndNoneIsLeast() {
        assertEquals(72f, stripBar(1200.0, 1200.0)); assertEquals(36f, stripBar(600.0, 1200.0)); assertEquals(10f, stripBar(0.0, 1200.0)); assertEquals(10f, stripBar(0.0, 0.0))
        var last = 10f; for (v in 1..200) { val h = stripBar(v * 10.0, 2000.0); assertTrue("$v", h > last); last = h }
        assertTrue(stripBar(1.0, 100000.0) >= 14f)
    }

    @Test fun theStripHasEveryDayAndFollowsWhatIsPicked() {
        val s = stripDays("2026-12-17", "2026-12-22", sample(), false, today)
        assertEquals(6, s.size); assertEquals(0L, s[1].paise); assertEquals(listOf(false, false, false, false, true, true), s.map { it.future })
        assertEquals(240000L, stripDays("2026-12-17", today, payPicked(sample(), PayPick(MONEY_IN)), true, today)[2].paise)
        assertTrue(stripDays("2026-12-01", "2026-12-03", emptyList(), false, today).all { it.paise == 0L })
    }
}
