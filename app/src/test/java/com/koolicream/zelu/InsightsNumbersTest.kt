package com.koolicream.zelu

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** The Insights screen's numbers for a whole period, in calendar months. Today is 20 Dec 2026. */
class InsightsNumbersTest {
    private val today = "2026-12-20"
    private var n = 0
    private fun pay(date: String, amount: Double, cat: String = "Food", shop: String = "Shop") = Row("r" + n++, date, Math.round(amount * 100), Dir.DEBIT, shop, null, "", "sms", "Bank", Kind.EXPENSE, cat, 0L)
    /** ₹1,000 of food on the 5th of every month since January, and ₹900 of shopping this month. */
    private val rows = (1..12).map { pay("2026-%02d-05".format(it), 1000.0) } + pay("2026-12-10", 900.0, "Shopping", "Mall")
    private fun of(p: HomePeriod, r: List<Row> = rows, sms: Boolean = true, event: (Row) -> String? = { null }) =
        InsightsNumbers.of(InsightsInput(r, r, p, HomeNumbers(spendByDay(r), 0.0, today, r.minOfOrNull { it.date }, sms), null, today, event, sms))

    @Test fun thisMonth() {
        val x = of(HomePeriod())
        assertEquals("December", x.name); assertEquals(Span("2026-12-01", "2026-12-31", "2026-12"), x.span)
        assertEquals("vs usual", x.against?.short); assertEquals("Usual", x.against?.long)
        assertEquals("Shopping", x.spending.riser?.name)
        assertEquals("December", x.desk?.title); assertEquals("1 Dec – 31 Dec", x.desk?.range); assertEquals("Nov", x.desk?.prev); assertNull(x.desk?.next)
        assertEquals(35, x.desk?.days?.size); assertTrue(x.lines.isEmpty()); assertFalse(x.empty)
        assertEquals(listOf("2026-07", "2026-08", "2026-09", "2026-10", "2026-11", "2026-12"), x.sixMonths.map { it.month })
    }

    @Test fun anEarlierMonth() {
        val x = of(HomePeriod("m", 1))
        assertEquals("November", x.name); assertEquals("Dec", x.desk?.next); assertEquals("Oct", x.desk?.prev); assertEquals("2026-11", x.sixMonths.last().month)
    }

    /** The first months still show six bars: the later months stand beside them. */
    @Test fun theFirstMonthHasSixBarsToo() { assertEquals("2026-06", of(HomePeriod("m", 11)).sixMonths.last().month); assertNull(of(HomePeriod("m", 11)).desk?.prev) }

    @Test fun threeMonths() {
        val x = of(HomePeriod("3"))
        assertEquals("Last 3 months", x.name); assertNull(x.desk); assertEquals(listOf("Dec", "Nov", "Oct"), x.lines.map { it.label })
        assertEquals("vs Jul – Sep", x.against?.short); assertEquals("Jul – Sep", x.against?.long); assertEquals("1 Oct – 31 Dec", x.aside)
    }

    @Test fun nothingToCompareAYearWith() { val x = of(HomePeriod("12")); assertNull(x.against); assertNull(x.spending.riser); assertEquals(12, x.lines.size) }
    @Test fun allTime() { val x = of(HomePeriod("all")); assertEquals("Since you started", x.name); assertNull(x.against); assertEquals(12, x.lines.size) }

    @Test fun ownDates() {
        val short = of(HomePeriod("cus", 0, "2026-10-10", "2026-11-12"))
        assertEquals("10 Oct – 12 Nov", short.name); assertEquals("10 Oct – 12 Nov", short.desk?.title); assertEquals("Earlier", short.desk?.prev); assertEquals("Later", short.desk?.next)
        assertNull(short.against); assertFalse(short.desk!!.wholeMonth); assertEquals(1000.0, short.spending.total, 0.0)
        val long = of(HomePeriod("cus", 0, "2026-08-10", "2026-11-12")); assertNull(long.desk); assertEquals(4, long.lines.size); assertEquals(3000.0, long.spending.total, 0.0)
    }

    @Test fun nothingSpent() { val x = of(HomePeriod(), emptyList(), sms = false); assertTrue(x.empty); assertTrue(x.young) }

    @Test fun firstTwoWeeksByHand() {
        val r = listOf(pay("2026-12-18", 50.0)); assertTrue(of(HomePeriod(), r, sms = false).young); assertFalse(of(HomePeriod(), r, sms = true).young)
        assertFalse(of(HomePeriod(), r + pay("2026-12-02", 50.0), sms = false).young); assertNull(of(HomePeriod(), r, sms = false).against)
    }

    @Test fun eventsOnTheCalendarAndTheMonths() {
        val x = of(HomePeriod()) { if (it.date == "2026-12-10" || it.date == "2026-12-05") "Party" else null }
        assertEquals("Party", x.desk?.days?.first { it.day.date == "2026-12-07" }?.event); assertNull(x.desk?.days?.first { it.day.date == "2026-12-11" }?.event)
        assertEquals("5–10 Dec", x.events.single().dates); assertEquals(1900.0, x.events.single().spent, 0.0)
        assertTrue(of(HomePeriod("3")) { if (it.date == "2026-11-05") "Fair" else null }.lines.first { it.month == "2026-11" }.event)
        assertNotNull(x.events.single().rows.firstOrNull { it.category == "Shopping" })
    }

    @Test fun iconOfAnEvent() {
        fun ev(name: String, cat: String) = InsightsData.Event(name, today, today, 1.0, 1, cat)
        assertEquals(LineIcons.CAT_TRANSPORT, InsightsNumbers.eventIcon(ev("Weekend trip", "Food"))); assertEquals(LineIcons.CAT_FOOD, InsightsNumbers.eventIcon(ev("Birthday party", "Food")))
    }

    @Test fun whatTheMapShows() {
        val r = rows + pay("2026-12-11", 50.0, "Unknown", "XYZ") + (1..8).map { pay("2026-12-12", 10.0 * it, "Shopping", "Stall $it") }
        val x = of(HomePeriod(), r); val all = MapEntries.all(x.spending)
        assertEquals(listOf("Shopping", "Food", "Not named"), all.map { it.name }); assertTrue(all.last().un); assertEquals("1 payment", all.last().line); assertNotNull(all.first().rise)
        val shops = MapEntries.shops(x.spending.cats.first(), setOf("stall 8"))
        assertEquals(7, shops.size); assertEquals("1 visit", shops[0].line); assertEquals("1 payment", shops[1].line); assertEquals("3 more shops", shops.last().name); assertEquals(60.0, shops.last().value, 0.0)
    }
}
