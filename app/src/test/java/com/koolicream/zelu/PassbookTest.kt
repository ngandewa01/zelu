package com.koolicream.zelu

import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

// The balance after each payment on a bank account's page: the bank's own figures, what Zelu works out between and after them, and
// where it says nothing because the sums can't be trusted. Every name and amount is made up.
class PassbookTest {
    private val today = "2026-12-20"; private val me = "HDFC 0000"; private val other = "SBI 1111"
    private var n = 0
    private fun ms(date: String, time: String): Long { val (h, m) = time.split(":").map { it.toInt() }; return Dates.parse(date).timeInMillis + (h * 3600 + m * 60) * 1000L }
    private fun pay(date: String, time: String, amount: Double, bal: Double? = null, into: Boolean = false, who: String? = "Shop", kind: Kind = if (into) Kind.INCOME else Kind.EXPENSE, cat: String = if (into) "Received" else "Food",
                    account: String = me, id: String = "p" + n++, source: String = "AX-HDFCBK-S", raw: String = "Rs.$amount ${if (into) "credited to" else "debited from"} a/c XX0000" + (bal?.let { ". Avl Bal Rs.%.2f".format(java.util.Locale.US, it) } ?: "")) =
        Row(id, date, paiseOf(amount), if (into) Dir.CREDIT else Dir.DEBIT, who, null, raw, source, account, kind, cat, ms(date, time))
    private fun book(rows: List<Row>, said: Pair<Double, Long>? = null, typed: Boolean = false, account: String = me) = passbook(rows.shuffled(java.util.Random(7)), account, said, typed, today)
    private fun said(v: Double, date: String, time: String) = v to ms(date, time)
    /** Newest first: "900" from the bank, "~900" worked out, "-" not told. */
    private fun Passbook.line() = entries.joinToString(" ") { e -> e.after?.let { (if (e.bankSaid) "" else "~") + (if (it % 100 == 0L) "${it / 100}" else "${it / 100.0}") } ?: "-" }
    private fun Passbook.unseen() = entries.filter { it.unseen != 0L }.associate { it.date to it.unseen / 100 }
    private val say = { p: Long -> moneyExact(p / 100.0) }

    @After fun calendarMonths() { setRule(MonthCycle.Rule()) }
    private fun setRule(r: MonthCycle.Rule) { MonthCycle::class.java.getDeclaredMethod("setRule", MonthCycle.Rule::class.java).apply { isAccessible = true }.invoke(MonthCycle, r) }

    // ---- the bank's own figures ----
    @Test fun aBalanceInTheMessageIsShownAsTheBankGaveIt() {
        val b = book(listOf(pay("2026-12-18", "10:00", 100.0, 900.0), pay("2026-12-19", "10:00", 200.0, 700.0), pay("2026-12-20", "9:00", 50.5, 649.5)), said(649.5, "2026-12-20", "9:00"))
        assertEquals("649.5 700 900", b.line()); assertEquals(BookNow.SAID, b.state); assertEquals(64950L, b.now); assertEquals(0, b.gaps); assertFalse(b.word!!.typed)
        assertEquals("From your bank’s SMS at 9:00 AM", bookSource(b, today, say).replace('\u00a0', ' '))
    }

    @Test fun betweenTwoFiguresThatAgreeItIsWorkedOutAndSaysSo() {
        val b = book(listOf(pay("2026-12-15", "10:00", 100.0, 1000.0), pay("2026-12-16", "10:00", 200.0), pay("2026-12-17", "10:00", 300.0, into = true), pay("2026-12-18", "10:00", 100.0, 1000.0)))
        assertEquals("1000 ~1100 ~800 1000", b.line()); assertEquals(0, b.gaps)
        assertFalse("never passed off as the bank's", b.entries[1].bankSaid)
    }

    @Test fun afterTheLastFigureItIsCountedOn() {
        val b = book(listOf(pay("2026-12-15", "10:00", 100.0, 1000.0), pay("2026-12-16", "10:00", 200.0), pay("2026-12-19", "10:00", 500.0, into = true)))
        assertEquals("~1300 ~800 1000", b.line()); assertEquals(BookNow.COUNTED, b.state); assertEquals(130000L, b.now)
        assertEquals(50000L, b.cameIn); assertEquals(20000L, b.wentOut); assertEquals(2, b.since)
        assertEquals("Counted from ₹1,000, your bank’s last word on 15 Dec", bookSource(b, today, say).replace('\u00a0', ' '))
    }

    @Test fun beforeTheFirstFigureItIsCountedBackButNotForEver() {
        val b = book(listOf(pay("2026-08-01", "10:00", 100.0), pay("2026-11-30", "10:00", 100.0), pay("2026-12-15", "10:00", 100.0, 1000.0)))
        assertEquals("more than three months back is left out", "1000 ~1100 -", b.line())
        // Below nothing: something is missing, so it stops there.
        val c = book(listOf(pay("2026-12-01", "10:00", 100.0), pay("2026-12-02", "10:00", 5000.0, into = true), pay("2026-12-15", "10:00", 100.0, 1000.0)))
        assertEquals("1000 ~1100 -", c.line())
    }

    // ---- money Zelu never saw ----
    @Test fun aMissedPaymentIsToldAndTheBalancesAroundItAreLeftOut() {
        val b = book(listOf(pay("2026-12-15", "10:00", 100.0, 1000.0), pay("2026-12-16", "10:00", 200.0), pay("2026-12-18", "10:00", 100.0, 200.0), pay("2026-12-19", "10:00", 50.0, 150.0)))
        assertEquals("150 200 - 1000", b.line()); assertEquals(1, b.gaps); assertEquals(mapOf("2026-12-18" to -500L), b.unseen())
        assertEquals("₹500 went out around here without an SMS", bookGapWords(-50000, say)); assertEquals("₹17.70 came in around here without an SMS", bookGapWords(1770, say))
    }

    @Test fun missedMoneyInIsToldToo() {
        val b = book(listOf(pay("2026-12-15", "10:00", 100.0, 1000.0), pay("2026-12-18", "10:00", 100.0, 5900.0)))
        assertEquals("5900 1000", b.line()); assertEquals(mapOf("2026-12-18" to 5000L), b.unseen())
    }

    @Test fun twoGapsAreTwo() {
        val b = book(listOf(pay("2026-12-01", "10:00", 100.0, 1000.0), pay("2026-12-05", "10:00", 100.0, 800.0), pay("2026-12-10", "10:00", 100.0, 700.0), pay("2026-12-15", "10:00", 100.0, 300.0)))
        assertEquals(mapOf("2026-12-15" to -300L, "2026-12-05" to -100L), b.unseen()); assertEquals(2, b.gaps)
    }

    @Test fun paiseTheBankRoundsAreNoGap() {
        val b = book(listOf(pay("2026-12-15", "10:00", 100.0, 1000.0), pay("2026-12-16", "10:00", 99.5, 900.0), pay("2026-12-17", "10:00", 100.0, 800.0)))
        assertEquals(0, b.gaps); assertEquals("800 900 1000", b.line())
    }

    @Test fun messagesInTheWrongOrderArePutRight() {
        // Paid 100, then 200, but the second message came first.
        val b = book(listOf(pay("2026-12-15", "10:00", 50.0, 1000.0), pay("2026-12-16", "10:00", 200.0, 700.0), pay("2026-12-16", "10:01", 100.0, 900.0), pay("2026-12-17", "10:00", 100.0, 600.0)))
        assertEquals(0, b.gaps); assertEquals("600 700 900 1000", b.line())
        // The same at the very start, and as the newest two: the last balance is the one after both.
        val c = book(listOf(pay("2026-12-16", "10:00", 200.0, 700.0), pay("2026-12-16", "10:01", 100.0, 900.0), pay("2026-12-16", "11:00", 100.0, 600.0)))
        assertEquals(0, c.gaps); assertEquals("600 700 900", c.line())
        val d = book(listOf(pay("2026-12-19", "10:00", 50.0, 1000.0), pay("2026-12-20", "10:00", 200.0, 700.0), pay("2026-12-20", "10:01", 100.0, 900.0)), said(900.0, "2026-12-20", "10:01"))
        assertEquals("700 900 1000", d.line()); assertEquals(70000L, d.now); assertEquals(BookNow.SAID, d.state)
    }

    @Test fun aFigureThatIsOffForAMomentIsNoGap() {
        // The bank's balance leaves out money it still holds; two payments later it agrees again.
        val b = book(listOf(pay("2026-12-15", "10:00", 50.0, 1000.0), pay("2026-12-16", "10:00", 100.0, 400.0), pay("2026-12-16", "11:00", 100.0), pay("2026-12-16", "12:00", 100.0, 700.0)))
        assertEquals(0, b.gaps); assertEquals("nothing is worked out from it", "700 - 400 1000", b.line())
    }

    @Test fun aGapThatStaysIsNotTakenForAWrongOrder() {
        val b = book(listOf(pay("2026-12-15", "10:00", 50.0, 1000.0), pay("2026-12-16", "10:00", 100.0, 600.0), pay("2026-12-16", "12:00", 100.0, 500.0), pay("2026-12-16", "13:00", 100.0, 400.0)))
        assertEquals(mapOf("2026-12-16" to -300L), b.unseen())
    }

    @Test fun aBalanceMessageWithoutAPaymentCounts() {
        val b = book(listOf(pay("2026-12-10", "10:00", 100.0, 1000.0), pay("2026-12-12", "10:00", 100.0)), said(900.0, "2026-12-19", "6:00"))
        assertEquals("~900 1000", b.line()); assertEquals(BookNow.SAID, b.state); assertEquals(90000L, b.now); assertNull(b.word!!.entry)
        assertEquals("From your bank’s SMS yesterday", bookSource(b, today, say))
        // One that doesn't fit: the payment before it is left without a balance, and the difference is told at the bank's word.
        val c = book(listOf(pay("2026-12-10", "10:00", 100.0, 1000.0), pay("2026-12-12", "10:00", 100.0)), said(650.0, "2026-12-19", "6:00"))
        assertEquals("- 1000", c.line()); assertEquals(-25000L, c.word!!.unseen); assertEquals(1, c.gaps)
    }

    @Test fun onlyOneBalanceMessageCountsBackFromIt() {
        val b = book(listOf(pay("2026-12-10", "10:00", 100.0), pay("2026-12-12", "10:00", 100.0)), said(900.0, "2026-12-13", "6:00"))
        assertEquals("~900 ~1000", b.line())
    }

    // ---- an old balance ----
    @Test fun anOldBalanceSaysHowOld() {
        val b = book(listOf(pay("2026-11-02", "18:24", 6500.0, 86410.0, into = true), pay("2026-11-10", "7:02", 436.0), pay("2026-11-30", "6:10", 540.0, into = true), pay("2026-12-15", "10:59", 18.0)), said(86410.0, "2026-11-02", "18:24"))
        assertEquals("~86496 ~86514 ~85974 86410", b.line())
        assertEquals("Counted from ₹86,410, your bank’s last word on 2 Nov, 48 days ago", bookSource(b, today, say).replace('\u00a0', ' '))
        val quiet = book(listOf(pay("2026-11-24", "9:41", 800.0, 41905.0)))
        assertEquals("From your bank’s SMS on 24 Nov, 26 days ago", bookSource(quiet, today, say).replace('\u00a0', ' '))
    }

    @Test fun whenMoreWentOutThanWasThereItDoesNotGuess() {
        val b = book(listOf(pay("2026-12-01", "10:00", 100.0, 1000.0), pay("2026-12-05", "10:00", 800.0), pay("2026-12-10", "10:00", 700.0), pay("2026-12-11", "10:00", 5000.0, into = true)))
        assertEquals(BookNow.LOST, b.state); assertEquals("the figure stays the bank's last", 100000L, b.now); assertEquals("- - - 1000", b.line())
        assertTrue(bookSource(b, today, say).endsWith("so some money in is missing."))
        assertNull(bookBars(b, today).last().point)
    }

    // ---- a balance you typed ----
    @Test fun aTypedBalanceIsNeverTheBanks() {
        val rows = listOf(pay("2026-12-06", "16:00", 2400.0, source = "manual"), pay("2026-12-14", "9:15", 1840.0, source = "manual"), pay("2026-12-16", "11:30", 2850.0, into = true, source = "manual"), pay("2026-12-19", "17:10", 3200.0, source = "manual"))
        val b = book(rows, said(52000.0, "2026-12-12", "8:00"), typed = true)
        assertEquals("~49810 ~53010 ~50160 -", b.line()); assertTrue(b.word!!.typed); assertTrue(b.entries.none { it.bankSaid })
        assertEquals("Counted from the ₹52,000 you typed on 12 Dec", bookSource(b, today, say).replace('\u00a0', ' '))
        assertEquals("You typed this at 8:00 AM", bookSource(book(rows.take(1), said(500.0, today, "8:00"), typed = true), today, say).replace('\u00a0', ' '))
    }

    @Test fun whatYouTypeOverTheBanksFigureIsACorrectionNotAGap() {
        val rows = listOf(pay("2026-12-10", "10:00", 100.0, 1000.0), pay("2026-12-12", "10:00", 100.0))
        val b = book(rows, said(700.0, "2026-12-15", "8:00"), typed = true)
        assertEquals("the payment between is unsure", "- 1000", b.line()); assertEquals(0, b.gaps); assertEquals(70000L, b.now)
        assertEquals("and sure again when it agrees", "~900 1000", book(rows, said(900.0, "2026-12-15", "8:00"), typed = true).line())
    }

    @Test fun aForgottenPaymentAddedLaterIsNotTakenOffTheBanksFigure() {
        val late = Row("m1", "2026-12-10", paiseOf(300.0), Dir.DEBIT, "Tailor", null, "Added by you", "manual", me, Kind.EXPENSE, "Shopping", ms("2026-12-20", "11:00"))
        val b = book(listOf(pay("2026-12-18", "10:00", 100.0, 900.0), late))
        assertEquals(BookNow.SAID, b.state); assertEquals(90000L, b.now)
        // On top of a balance you typed it counts, as Home says it does.
        assertEquals(20000L, book(listOf(late), said(500.0, "2026-12-19", "8:00"), typed = true).now)
    }

    // ---- none ----
    @Test fun withNoBalanceThereIsNone() {
        val b = book(listOf(pay("2026-12-17", "19:55", 300.0), pay("2026-12-09", "8:20", 180.0)))
        assertEquals("- -", b.line()); assertEquals(BookNow.NONE, b.state); assertNull(b.now); assertNull(b.word); assertTrue(b.days("2026-01-01").isEmpty()); assertTrue(bookBars(b, today).all { it.point == null })
        assertTrue(bookSource(b, today, say).startsWith("Your bank hasn’t sent a balance yet"))
        val e = book(emptyList()); assertTrue(e.entries.isEmpty()); assertTrue(bookMonths(e, today).isEmpty())
        assertEquals("a balance alone is fine", 50000L, book(emptyList(), said(500.0, "2026-12-19", "8:00")).now)
    }

    // ---- what moves money, and what doesn't ----
    @Test fun movesBetweenYourAccountsCountAndSayWhereTo() {
        val go = pay("2026-12-16", "10:00", 400.0, who = null, kind = Kind.TRANSFER, cat = "Transfer"); val come = pay("2026-12-16", "10:01", 400.0, 5400.0, into = true, who = null, kind = Kind.TRANSFER, cat = "Transfer", account = other)
        val rows = listOf(pay("2026-12-15", "10:00", 100.0, 1000.0), go, come, pay("2026-12-17", "10:00", 100.0, 500.0))
        val b = book(rows); assertEquals("500 ~600 1000", b.line()); assertEquals(0, b.gaps); assertEquals(other, b.entries[1].other)
        val o = book(rows, account = other); assertEquals("5400", o.line()); assertEquals(me, o.entries[0].other); assertTrue(o.entries[0].into)
    }

    @Test fun aMoveOnlyTheOtherBankToldIsSeenFromThisSide() {
        val go = pay("2026-12-16", "10:00", 400.0, 99.0, who = me, kind = Kind.TRANSFER, cat = "Transfer", account = other)
        val b = book(listOf(pay("2026-12-15", "10:00", 100.0, 1000.0), go, pay("2026-12-17", "10:00", 100.0, 1300.0)))
        assertEquals("the other bank's balance is not this one's", "1300 ~1400 1000", b.line()); assertEquals(0, b.gaps); assertTrue(b.entries[1].into)
        // With this account's own message too, it is there once.
        assertEquals(1, bookEntries(listOf(go, pay("2026-12-16", "10:02", 400.0, 1400.0, into = true, who = null, kind = Kind.TRANSFER, cat = "Transfer")), me).size)
    }

    @Test fun aSplitPaymentLeftTheBankOnce() {
        val raw = "Rs.900 debited from a/c XX0000. Avl Bal Rs.100.00"
        val b = book(listOf(pay("2026-12-15", "10:00", 100.0, 1000.0), pay("2026-12-16", "10:00", 300.0, id = "s#0", raw = raw), pay("2026-12-16", "10:00", 600.0, id = "s#1", raw = raw, kind = Kind.LENT, cat = "Lent")))
        assertEquals("100 1000", b.line()); assertEquals(90000L, b.entries[0].paise); assertEquals("s#0", b.entries[0].id)
    }

    @Test fun aDuplicateMovesNoMoneyAndOneYouLeftOutDoes() {
        val twice = pay("2026-12-16", "10:05", 200.0, kind = Kind.IGNORE, cat = DUPLICATE); val off = pay("2026-12-17", "10:00", 50.0, kind = Kind.IGNORE, cat = "Food")
        val b = book(listOf(pay("2026-12-15", "10:00", 100.0, 1000.0), pay("2026-12-16", "10:00", 200.0), twice, off, pay("2026-12-18", "10:00", 100.0, 650.0)))
        assertEquals(0, b.gaps); assertEquals("650 ~750 ~800 ~800 1000", b.line()); assertTrue(b.entries[2].twice)
        assertEquals(paiseOf(450.0), bookMonths(b, today).first().out)
    }

    @Test fun aLoansFigureIsNotThisAccountsMoney() {
        val b = book(listOf(pay("2026-12-15", "10:00", 100.0, 1000.0), pay("2026-12-16", "10:00", 500.0, into = true, raw = "Your Loan A/c *0455 Credited for Rs:500.00. Avl Bal Rs:32855")))
        assertEquals("~1500 1000", b.line())
    }

    @Test fun theSameMessageSeenTwiceIsOneFigure() {
        val b = book(listOf(pay("2026-12-15", "10:00", 100.0, 1000.0), pay("2026-12-16", "10:00", 100.0, 900.0)), said(900.0, "2026-12-16", "10:00"))
        assertEquals("900 1000", b.line()); assertEquals(b.entries[0], b.word!!.entry)
    }

    // ---- months, bars, days ----
    @Test fun aMonthOpensWithWhatTheOneBeforeLeft() {
        val b = book(listOf(pay("2026-10-20", "10:00", 100.0, 1000.0), pay("2026-12-02", "10:00", 200.0), pay("2026-12-05", "10:00", 100.0, 700.0)))
        val m = bookMonths(b, today); assertEquals(listOf("2026-12", "2026-11", "2026-10"), m.map { it.month })
        assertEquals(100000L, m[0].opened!!.paise); assertTrue("the bank's own", m[0].opened!!.sure); assertEquals(30000L, m[0].out); assertTrue(m[1].entries.isEmpty()); assertNull(m[1].opened)
        assertEquals(110000L, m[2].opened!!.paise); assertFalse(m[2].opened!!.sure)
        // The months of a search are only those with something in them.
        assertEquals(listOf("2026-10"), bookMonths(b, today, bookPicked(b.entries, BookFilter.ALL, "1", { e, _ -> e.date < "2026-11" })).map { it.month })
    }

    @Test fun aMonthThatStartsWithAGapOpensWithTheOldFigure() {
        val b = book(listOf(pay("2026-11-20", "10:00", 100.0, 1000.0), pay("2026-12-02", "10:00", 100.0, 400.0)))
        val m = bookMonths(b, today)[0]; assertEquals(-50000L, m.entries[0].unseen); assertEquals(100000L, m.opened!!.paise)
    }

    @Test fun monthsFollowThePayday() {
        setRule(MonthCycle.Rule(payday = true, fixed = true, day = 27))
        val b = book(listOf(pay("2026-11-28", "10:00", 100.0, 1000.0), pay("2026-11-20", "10:00", 100.0)))
        val m = bookMonths(b, today); assertEquals(listOf("2026-12", "2026-11"), m.map { it.month }); assertEquals("2026-11-28", m[0].entries.single().date); assertEquals("2026-11-27", m[0].from)
    }

    @Test fun theYearsBarsKnowWhatTheyDontKnow() {
        val b = book(listOf(pay("2026-09-20", "10:00", 100.0, 1000.0), pay("2026-10-10", "10:00", 200.0), pay("2026-12-05", "10:00", 100.0)))
        val bars = bookBars(b, today); assertEquals(12, bars.size); assertEquals("2026-01", bars[0].month); assertNull(bars[7].point)
        assertEquals(100000L, bars[8].point!!.paise); assertTrue(bars[8].point!!.sure); assertEquals(80000L, bars[9].point!!.paise); assertFalse(bars[9].point!!.sure); assertEquals(70000L, bars[11].point!!.paise)
        val gap = book(listOf(pay("2026-09-20", "10:00", 100.0, 1000.0), pay("2026-10-10", "10:00", 200.0), pay("2026-12-05", "10:00", 100.0, 100.0)))
        assertNull("not in a stretch that doesn't add up", bookBars(gap, today)[9].point)
    }

    @Test fun theLineIsSolidOnlyWhereTheBankHasSpoken() {
        val b = book(listOf(pay("2026-12-01", "10:00", 100.0), pay("2026-12-05", "10:00", 100.0, 1000.0), pay("2026-12-08", "10:00", 100.0), pay("2026-12-10", "10:00", 100.0, 800.0), pay("2026-12-12", "10:00", 300.0)))
        val d = b.days("2026-11-01").associateBy { it.date }
        assertEquals("it starts at the first day known", "2026-12-01", d.keys.first()); assertEquals("2026-12-20", d.keys.last())
        assertFalse(d["2026-12-02"]!!.known); assertTrue(d["2026-12-05"]!!.known); assertTrue(d["2026-12-09"]!!.known); assertEquals(90000L, d["2026-12-09"]!!.paise); assertFalse(d["2026-12-12"]!!.known); assertEquals(50000L, d["2026-12-20"]!!.paise)
        assertTrue(d["2026-12-05"]!!.sure); assertFalse(d["2026-12-08"]!!.sure); assertEquals("2026-12-12", d["2026-12-12"]!!.entry!!.date)
        assertEquals("cut at the start asked for", 6, b.days("2026-12-15").size)
        val gap = book(listOf(pay("2026-12-01", "10:00", 100.0, 1000.0), pay("2026-12-05", "10:00", 100.0), pay("2026-12-10", "10:00", 100.0, 100.0)))
        assertNull(gap.days("2026-12-01").first { it.date == "2026-12-07" }.paise)
    }

    @Test fun filtersKeepTheBalances() {
        val b = book(listOf(pay("2026-12-15", "10:00", 100.0, 1000.0), pay("2026-12-16", "10:00", 200.0, into = true), pay("2026-12-17", "10:00", 100.0, 1100.0, cat = "Unknown")))
        fun f(x: BookFilter) = bookPicked(b.entries, x, "") { _, _ -> true }
        assertEquals(2, f(BookFilter.OUT).size); assertEquals(120000L, f(BookFilter.IN).single().after); assertEquals("2026-12-17", f(BookFilter.TO_NAME).single().date); assertEquals(3, f(BookFilter.ALL).size)
    }

    @Test fun aLongBusyYearIsQuickAndAddsUp() {
        // 3,000 payments, every seventh with the bank's figure.
        var bal = 50_000_00L; val r = java.util.Random(3); val rows = (0 until 3000).map { i ->
            val into = bal < 5_000_00L || r.nextInt(6) == 0; val a = 1_00L + r.nextInt(3000_00); bal += if (into) a else -a
            pay(Dates.shiftDays("2026-01-01", i / 9), "%d:%02d".format(8 + i % 9, 5), a / 100.0, if (i % 7 == 0) bal / 100.0 else null, into) }
        val t = System.nanoTime(); val b = book(rows); assertTrue("under two seconds", System.nanoTime() - t < 2_000_000_000L)
        assertEquals(0, b.gaps); assertEquals(bal, b.now); assertTrue(b.entries.all { it.after != null })
    }
}
