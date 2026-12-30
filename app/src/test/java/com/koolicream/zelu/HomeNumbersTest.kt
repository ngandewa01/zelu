package com.koolicream.zelu

import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

// Home's period, total, chart, pace line and Recent card. Months here are calendar months; the last test uses a payday.
class HomeNumbersTest {
    private val today = "2026-12-20"
    private fun setRule(r: MonthCycle.Rule) { MonthCycle::class.java.getDeclaredMethod("setRule", MonthCycle.Rule::class.java).apply { isAccessible = true }.invoke(MonthCycle, r) }
    @Before fun calendar() = setRule(MonthCycle.Rule())
    @After fun back() = setRule(MonthCycle.Rule())

    private fun row(date: String, amount: Double, kind: Kind = Kind.EXPENSE, cat: String = "Food", time: String = "", who: String = "Shop") =
        Row("$date$amount$who$time", date, paiseOf(amount), if (kind == Kind.EXPENSE) Dir.DEBIT else Dir.CREDIT, who, null, time, "X", "HDFC 1", kind, cat, 0L)
    private val rows = listOf(row("2026-12-01", 100.0), row("2026-12-19", 400.0), row("2026-12-20", 50.0), row("2026-12-20", 30.0, Kind.REFUND), row("2026-11-10", 900.0), row("2026-10-05", 600.0), row("2025-12-30", 1000.0))
    private fun numbers(r: List<Row> = rows, plan: Double = 3100.0, sms: Boolean = true) = HomeNumbers(spendByDay(r), plan, today, r.minOfOrNull { it.date }, sms)

    @Test fun thisMonthRunsToTodayAndItsTotalIsTheChartsLastPoint() {
        val v = numbers().view(HomePeriod()); val c = v.chart as DayChart
        assertEquals("Spent in December", v.title); assertEquals("1 Dec – 31 Dec", v.range); assertEquals(520.0, v.total, 0.0)
        assertEquals(20, c.elapsed); assertEquals(31, c.length); assertTrue(c.running); assertEquals(520.0, c.upTo(19), 0.0); assertEquals(20.0, c.days[19], 0.0)
        assertEquals(100.0, c.allowance, 0.0); assertNull(v.pace); assertNull(v.pastMonth); assertTrue(v.canPrev); assertFalse(v.canNext)
    }

    @Test fun aFinishedMonthSaysHowItWentAgainstThePlan() {
        val v = numbers().view(HomePeriod("m", 1)); val p = v.pace as PaceNote.AgainstPlan
        assertEquals("November", v.pastMonth); assertEquals(900.0, v.total, 0.0); assertEquals(30.0, p.average, 0.0); assertEquals(73.0, p.difference, 0.0); assertTrue(v.canNext)
        assertFalse((v.chart as DayChart).running)
    }

    @Test fun anotherYearIsNamed() {
        assertEquals("Spent in December 2025", numbers().view(HomePeriod("m", 12)).title)
        assertFalse(numbers().view(HomePeriod("m", 12)).canPrev)
    }

    @Test fun lastThreeMonthsHaveAPointEach() {
        val v = numbers().view(HomePeriod("3")); val c = v.chart as MonthChart
        assertEquals("Spent in last 3 months", v.title); assertEquals(listOf(600.0, 900.0, 520.0), c.points.map { it.total }); assertEquals(listOf("Oct", "Nov", "Dec"), c.points.map { it.label })
        assertTrue(c.points.last().running); assertEquals(2020.0, v.total, 0.0); assertEquals(PaceNote.PerMonth(800.0), v.pace)
        val back = numbers().step(HomePeriod("3"), -1); assertEquals(1, back.off); assertEquals("Spent Jul – Sep", numbers().view(back).title)
    }

    @Test fun allTimeStartsAtTheFirstPayment() {
        val v = numbers().view(HomePeriod("all")); val c = v.chart as MonthChart
        assertEquals("Spent since you started", v.title); assertEquals(13, c.points.size); assertEquals("Dec ’25", c.points[0].label); assertEquals(3020.0, v.total, 0.0); assertFalse(v.canPrev)
    }

    @Test fun shortCustomDatesShowDaysAndLongOnesMonths() {
        val a = numbers().view(HomePeriod("cus", 0, "2026-11-01", "2026-11-30")); assertTrue(a.chart is DayChart); assertEquals(900.0, a.total, 0.0); assertEquals("Spent 1 Nov – 30 Nov", a.title)
        assertEquals(3100.0, (a.chart as DayChart).plan, 0.0)
        val b = numbers().view(HomePeriod("cus", 0, "2026-10-06", "2026-12-15")); val c = b.chart as MonthChart
        assertEquals(1000.0, b.total, 0.0); assertEquals(listOf(true, false, false), c.points.map { it.part })
    }

    @Test fun customDatesStepByTheirOwnLengthAndStopAtToday() {
        val n = numbers(); val p = HomePeriod("cus", 0, "2026-12-01", "2026-12-10")
        assertEquals("2026-11-21" to "2026-11-30", n.step(p, -1).let { it.from to it.to })
        assertEquals("2026-12-11" to today, n.step(p, 1).let { it.from to it.to })
        assertEquals("2026-12-11" to today, n.step(n.step(p, 1), 1).let { it.from to it.to })
    }

    @Test fun wrongCustomDatesAreExplained() {
        val n = numbers()
        assertEquals("Pick both dates.", n.customError("", today)); assertEquals("The From date needs to come before the To date.", n.customError(today, "2026-12-01"))
        assertEquals("Zelu has payments from 1 Dec 2025 to 20 Dec.", n.customError("2025-01-01", "2025-02-01")); assertNull(n.customError("2025-01-01", today))
        assertEquals("2025-12-01", n.custom("2025-01-01", "2027-01-01").from); assertEquals(today, n.custom("2025-01-01", "2027-01-01").to)
    }

    @Test fun withoutSmsTheDaysBeforeTheFirstPaymentAreUnknown() {
        val n = numbers(listOf(row("2026-12-18", 1700.0), row("2026-12-19", 1070.0)), sms = false)
        assertEquals(17, (n.view(HomePeriod()).chart as DayChart).from); assertTrue(n.onlyThisMonth); assertFalse(n.view(HomePeriod()).canPrev)
        assertEquals(19, (numbers(emptyList(), sms = false).view(HomePeriod()).chart as DayChart).from)
        assertEquals(0, (numbers(emptyList()).view(HomePeriod()).chart as DayChart).from)
    }

    @Test fun aMonthWithoutAPlanSaysOnlyTheAverage() = assertEquals(PaceNote.PerDay(30.0), numbers(plan = 0.0).view(HomePeriod("m", 1)).pace)

    @Test fun aPeriodSurvivesBeingSaved() {
        val p = HomePeriod("cus", 0, "2026-10-06", "2026-12-15"); assertEquals(p, HomePeriod.decode(p.encode())); assertNull(HomePeriod.decode("")); assertNull(HomePeriod.decode("x|0||"))
        assertNotNull(HomePeriod.decode("12|2||"))
    }

    @Test fun recentNamesTheDayAndTheQuietHours() {
        val l = recentLines(listOf(row(today, 1.0, time = "at 13:05:00"), row(today, 2.0, time = "at 10:58:00"), row("2026-12-19", 3.0, time = "at 19:45:00"), row("2026-12-16", 4.0)), today, 4)
        assertEquals("1:05 PM", (l[0] as RecentLine.Pay).time); assertEquals(RecentLine.Quiet(2), l[1]); assertEquals(RecentLine.Day("Yesterday"), l[3]); assertEquals(RecentLine.Day("16 Dec"), l[5]); assertEquals(7, l.size)
    }
    @Test fun recentNamesTheDayWhenNothingHappenedToday() = assertEquals(RecentLine.Day("Yesterday"), recentLines(listOf(row("2026-12-19", 3.0)), today)[0])

    @Test fun lettersAndShortMoneyReadAsInTheMock() {
        assertEquals("AP", tileLetters("Apollo Pharmacy")); assertEquals("D", tileLetters("DMart")); assertEquals("?", tileLetters("9876")); assertEquals("SS", tileLetters("Sri Sai Vegetables"))
        assertEquals("₹60K", chartMoney(60000.0)); assertEquals("₹1.5K", chartMoney(1500.0)); assertEquals("₹1.25L", chartMoney(125000.0)); assertEquals("₹1L", chartMoney(100000.0)); assertEquals("₹12.5L", chartMoney(1250000.0)); assertEquals("₹850", chartMoney(850.0))
    }

    @Test fun aPaydayMonthRunsPaydayToPayday() {
        setRule(MonthCycle.Rule(payday = true, fixed = true, day = 27))
        val c = numbers().view(HomePeriod()).chart as DayChart
        assertEquals("2026-11-27", c.start); assertEquals("2026-12-26", c.end); assertEquals(24, c.elapsed); assertEquals("Fri 27 Nov", homeDay(c.dateAt(0)))
    }
}

/** The keypad of the Add sheet and the account a typed payment goes under. */
class AddSheetTest {
    private fun type(keys: String) = keys.fold("") { v, k -> addKey(v, k) }
    @Test fun keypadAddsSums() { assertEquals("120+80", type("120+80")); assertEquals(200.0, AmountCalc.eval(type("120+80")), 0.0) }
    @Test fun doubleZeroNeedsADigitFirst() { assertEquals("", type("o")); assertEquals("500", type("5o")); assertEquals("5+", type("5+o")) }
    @Test fun lastDigitGoes() = assertEquals("12", type("123<"))

    private fun row(acc: String, id: String) = Row(id, "2026-12-20", 100L, Dir.DEBIT, "Shop", null, "", "X", acc, Kind.EXPENSE, "Food", 0L)
    @Test fun upiAndCardGoToTheOnesUsedMost() {
        val rows = listOf(row("HDFC 5997", "1"), row("HDFC 5997", "2"), row("SBI 0011", "3"), row("ICICI CC 0937", "4"), row("Cash", "5"), row("Cash", "6"), row("Cash", "7"))
        assertEquals("HDFC 5997", accountFor("UPI", rows, emptySet(), "Cash")); assertEquals("ICICI CC 0937", accountFor("Card", rows, emptySet(), "Cash"))
        assertEquals("Cash", accountFor("Cash", rows, emptySet(), "Cash"))
    }
    @Test fun withNoAccountKnownNoneIsMadeUp() {
        assertEquals("manual", accountFor("UPI", emptyList(), emptySet(), "Cash")); assertEquals("SBI 0011", accountFor("UPI", emptyList(), setOf("SBI 0011"), "Cash"))
    }
}
