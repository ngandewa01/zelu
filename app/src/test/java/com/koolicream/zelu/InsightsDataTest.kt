package com.koolicream.zelu

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

// The figures behind the Insights screen. Made-up payments throughout.
class InsightsDataTest {
    private var n = 0
    private fun pay(date: String, amount: Number, category: String = "Food", shop: String? = "Shop", kind: Kind = Kind.EXPENSE, id: String = "r${n++}") =
        Row(id, date, Math.round(amount.toDouble() * 100), if (kind == Kind.REFUND || kind == Kind.INCOME) Dir.CREDIT else Dir.DEBIT, shop, null, "", "BANK", "Bank 0000", kind, category, 0L)

    // Payday months, as in the mock: December runs 27 Nov to 29 Dec, and today is 20 December, its 24th day.
    private val sep = Span("2026-08-27", "2026-09-26", "2026-09"); private val oct = Span("2026-09-27", "2026-10-26", "2026-10")
    private val nov = Span("2026-10-27", "2026-11-26", "2026-11"); private val dec = Span("2026-11-27", "2026-12-29", "2026-12")
    private val today = "2026-12-20"

    @Test fun categoriesAreBiggestFirstAndUnnamedStandsApart() {
        val s = InsightsData.spending(listOf(pay("2026-12-01", 300), pay("2026-12-02", 500, "Groceries", "Mart"), pay("2026-12-03", 100, "Unknown", "9800000000@upi"),
            pay("2026-12-04", 100, shop = "Cafe"), pay("2026-11-26", 999)), dec, null)
        assertEquals(listOf("Groceries", "Food"), s.cats.map { it.name })
        assertEquals(1000.0, s.total, 0.001); assertEquals(100.0, s.unnamed, 0.001); assertEquals(1, s.unnamedPayments); assertEquals(4, s.payments)
        assertEquals("40%", InsightsData.percent(s.cats[1].share))
        assertEquals(listOf("Shop", "Cafe"), s.cats[1].shops.map { it.name })
    }

    @Test fun theTotalIsTheOneHomeShows() {
        val rows = listOf(pay("2026-12-01", 300.50), pay("2026-12-02", 120, kind = Kind.REFUND), pay("2026-12-02", 80, "Refund", kind = Kind.REFUND),
            pay("2026-12-03", 40_000, "Salary", kind = Kind.INCOME), pay("2026-12-04", 700, kind = Kind.TRANSFER), pay("2026-12-05", 90, kind = Kind.IGNORE), pay("2026-12-06", 60, "Unknown"))
        val s = InsightsData.spending(rows, dec, null)
        assertEquals(Analytics.summarize(rows).spent, s.total, 0.001)
        assertEquals(Analytics.byCategory(rows).toMap().minus("Unknown"), s.cats.associate { it.name to it.spent })
    }

    @Test fun aCategoryRefundedInFullLeavesTheMap() =
        assertTrue(InsightsData.spending(listOf(pay("2026-12-01", 300), pay("2026-12-02", 300, kind = Kind.REFUND)), dec, null).cats.isEmpty())

    @Test fun percentNeverSaysZeroForRealSpending() {
        assertEquals("<1%", InsightsData.percent(0.004)); assertEquals("0%", InsightsData.percent(0.0)); assertEquals("22%", InsightsData.percent(0.2153))
    }

    @Test fun aCategoryOpensIntoSixShopsAndTheRest() {
        val s = InsightsData.spending((1..9).map { pay("2026-12-01", 100 * it, shop = "Shop $it") }, dec, null)
        val (top, rest) = InsightsData.shopTiles(s.cats.single())
        assertEquals(6, top.size); assertEquals(listOf("Shop 3", "Shop 2", "Shop 1"), rest.map { it.name })
    }

    // ---- usual ----

    @Test fun aRunningMonthIsComparedWithTheSameDays() {
        // 24 days of each month: 27 Oct + 23 days is 19 Nov, so what was spent on 20 Nov is not compared yet.
        val rows = listOf(pay("2026-08-27", 600), pay("2026-09-27", 900), pay("2026-10-27", 1200), pay("2026-11-19", 300), pay("2026-11-20", 5000), pay("2026-12-01", 2000))
        assertEquals((600.0 + 900 + 1500) / 3, InsightsData.usualFor(rows, listOf(sep, oct, nov, dec), today)!!.getValue("Food"), 0.001)
        // Once the month is over, all of every month counts.
        assertEquals((600.0 + 900 + 6500) / 3, InsightsData.usualFor(rows, listOf(sep, oct, nov, dec), "2027-01-05")!!.getValue("Food"), 0.001)
    }

    @Test fun aHalfRecordedFirstMonthIsNotUsual() {
        val rows = listOf(pay("2026-11-15", 100), pay("2026-12-01", 2000))
        assertNull(InsightsData.usualFor(rows, listOf(nov, dec), today))
        assertNull(InsightsData.usualFor(emptyList(), listOf(nov, dec), today))
        assertNull(InsightsData.usualFor(rows, listOf(dec), today))
    }

    @Test fun movedNeedsThreeHundredRupeesAndTwelvePercent() {
        val usual = mapOf("Food" to 1000.0, "Rent" to 10_000.0, "Health" to 3180.0, "Transport" to 7134.0)
        fun cat(c: String, v: Int) = InsightsData.spending(listOf(pay("2026-12-01", v, c)), dec, usual).cats.single()
        assertFalse(cat("Food", 1299).moved); assertTrue(cat("Food", 1300).moved)
        assertFalse(cat("Rent", 11_100).moved); assertTrue(cat("Rent", 11_200).moved)
        assertEquals(500.0, cat("Gifts", 500).change, 0.001)   // nothing usual: all of it is new
        val s = InsightsData.spending(listOf(pay("2026-12-01", 5360, "Health"), pay("2026-12-01", 4604, "Transport"), pay("2026-12-01", 1010)), dec, usual)
        assertEquals("Health", s.riser!!.name); assertEquals(2180.0, s.riser!!.changeShown, 0.001)
        assertEquals("Transport", s.faller!!.name); assertEquals(2530.0, s.faller!!.changeShown, 0.001)
    }

    @Test fun nothingToCompareMeansNothingMoved() {
        val s = InsightsData.spending(listOf(pay("2026-12-01", 5000)), dec, null)
        assertNull(s.riser); assertNull(s.faller); assertNull(s.cats.single().usual)
    }

    @Test fun severalMonthsAreComparedWithAsManyBefore() {
        val rows = listOf(pay("2026-08-28", 400), pay("2026-10-01", 600), pay("2026-10-20", 5000), pay("2026-12-01", 900))
        // October is cut at its 24th day (20 Oct) while December runs.
        val (by, span) = InsightsData.beforeFor(rows, listOf(nov, dec), listOf(sep, oct), "2026-12-19")!!
        assertEquals(Span("2026-08-27", "2026-10-19"), span); assertEquals(1000.0, by.getValue("Food"), 0.001)
        assertNull(InsightsData.beforeFor(rows.drop(1), listOf(nov, dec), listOf(sep, oct), today))
        assertNull(InsightsData.beforeFor(rows, listOf(nov, dec), listOf(oct), today))
    }

    // ---- six months ----

    @Test fun theRunningMonthHeadsForItsOwnPace() {
        val rows = listOf(pay("2026-08-27", 3000), pay("2026-10-01", 6000), pay("2026-10-30", 9000), pay("2026-12-01", 7357))
        val t = InsightsData.trend(rows, "Food", listOf(sep, oct, nov, dec), today)!!
        assertEquals(6000.0, t.usual, 0.001)
        assertEquals(7357.0 / 24 * 33, t.current!!.heading, 0.001)   // 24 of 33 days gone: about ₹10,100, as the mock says
        assertEquals(nov, t.peak.month)
        assertEquals(7357.0 / 24 * 33 * 1.06, t.top, 0.001)
    }

    @Test fun monthsBeforeTheFirstPaymentDontPullUsualDown() {
        val t = InsightsData.trend(listOf(pay("2026-10-30", 9000), pay("2026-12-01", 100)), "Food", listOf(sep, oct, nov, dec), today)!!
        assertEquals(9000.0, t.usual, 0.001)
        assertNull(InsightsData.trend(listOf(pay("2026-12-01", 100)), "Food", listOf(sep, oct, nov, dec), today))
    }

    // ---- the calendar ----

    // The mock's December, day by day from 27 Nov, and the shade it gives each day.
    private val spent = listOf(2140, 980, 1460, 1720, 720, 1180, 1640, 860, 1460, 1520, 940, 1180, 1260, 610, 1390, 1080, 1250, 2860, 3420, 2240, 3880, 2610, 3090, 2690)
    private val shades = listOf(3, 1, 2, 3, 1, 1, 3, 1, 2, 3, 1, 1, 2, 1, 2, 1, 2, 4, 4, 3, 4, 3, 4, 4)

    @Test fun theDayShadesAreTheMocks() {
        val days = InsightsData.calendar(spent.mapIndexed { i, v -> pay(Dates.shiftDays(dec.from, i), v) }, dec, today)
        assertEquals(42, days.size)                                   // six whole weeks, 23 Nov to 3 Jan
        assertEquals(4, days.indexOfFirst { it.date != null })        // 27 Nov is a Friday
        val inMonth = days.filter { it.date != null }
        assertEquals(33, inMonth.size); assertEquals("27", inMonth.first().number); assertEquals("29", inMonth.last().number)
        assertEquals(shades, inMonth.take(24).map { it.shade })
        assertTrue(inMonth[23].today); assertFalse(inMonth[23].future)
        assertTrue(inMonth.drop(24).all { it.future && it.shade == 0 })
    }

    @Test fun aCalendarMonthFillsWholeWeeksToo() {
        val feb = InsightsData.calendar(emptyList(), Span("2027-02-01", "2027-02-28"), today)
        assertEquals(28, feb.size); assertTrue(feb.all { it.date != null && it.shade == 0 })
    }

    @Test fun aDayRefundedPastZeroHasNoShade() {
        val days = InsightsData.calendar(listOf(pay("2026-12-01", 100), pay("2026-12-02", 250, kind = Kind.REFUND)), dec, today)
        assertEquals(0, days.first { it.date == "2026-12-02" }.shade); assertEquals(1, days.first { it.date == "2026-12-01" }.payments)
    }

    @Test fun longPeriodsShareOneScale() {
        val rows = InsightsData.monthRows(listOf(pay("2026-11-01", 10), pay("2026-11-02", 20), pay("2026-12-01", 30), pay("2026-12-02", 5000)), listOf(nov, dec), today)
        assertEquals(listOf(dec, nov), rows.map { it.first })
        assertEquals(33, rows[0].second.size)
        assertEquals(1, rows[1].second.first { it.date == "2026-11-01" }.shade); assertEquals(3, rows[0].second.first { it.date == "2026-12-02" }.shade)
    }

    // ---- events ----

    @Test fun anEventCostsWhatItsPageSays() {
        val rows = listOf(pay("2026-12-18", 2000, id = "a"), pay("2026-12-19", 1000, "Shopping", id = "b"), pay("2026-12-19", 109, kind = Kind.REFUND, id = "c"),
            pay("2026-12-19", 400, kind = Kind.LENT, id = "d#1"), pay("2026-12-19", 50, kind = Kind.IGNORE, id = "e"), pay("2026-12-19", 77, id = "x"))
        val e = InsightsData.events(rows, today) { r -> if (r.id == "x") null else "Birthday party" }.single()
        assertEquals(2891.0, e.spent, 0.001); assertEquals(2, e.payments); assertEquals("18–19 Dec", e.dates); assertEquals(2, e.days)
    }

    @Test fun eventsOfThePeriodAreTheDearestFirst() {
        val rows = listOf(pay("2026-10-18", 5000, shop = "Dussehra"), pay("2026-11-25", 100, shop = "Trip"), pay("2026-11-28", 100, shop = "Trip"), pay("2026-12-18", 900, shop = "Party"))
        val all = InsightsData.events(rows, today) { it.counterparty }
        assertEquals(listOf("Party", "Trip", "Dussehra"), all.map { it.name })
        assertEquals(listOf("Party", "Trip"), InsightsData.eventsIn(all, dec).map { it.name })
        assertEquals("25–28 Nov", all[1].dates); assertEquals("18 Oct", all[2].dates)
    }

    @Test fun anEventAcrossTwoMonthsNamesBoth() =
        assertEquals("28 Nov – 3 Dec", InsightsData.events(listOf(pay("2026-11-28", 1), pay("2026-12-03", 1)), today) { "Trip" }.single().dates)
}
