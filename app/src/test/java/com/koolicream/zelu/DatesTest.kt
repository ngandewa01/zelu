package com.koolicream.zelu

import org.junit.Assert.assertEquals
import org.junit.Test
import java.util.Calendar

// Counting days by arithmetic gives what the calendar gives.
class DatesTest {
    private fun viaCalendar(s: String, n: Int): String = Dates.parse(s).let { c -> c.add(Calendar.DAY_OF_MONTH, n); Dates.fmtMs(c.timeInMillis) }

    @Test fun shiftsAsTheCalendarDoes() {
        val r = java.util.Random(7); var d = "1999-12-25"
        repeat(12000) { val n = r.nextInt(900) - 450; assertEquals("$d $n", viaCalendar(d, n), Dates.shiftDays(d, n)); assertEquals("$d $n", n, Dates.daysBetween(d, Dates.shiftDays(d, n))); d = Dates.shiftDays(d, 1) }
        assertEquals("2024-02-29", Dates.shiftDays("2024-02-28", 1)); assertEquals("2027-01-01", Dates.shiftDays("2026-12-31", 1)); assertEquals("2026-12-31", Dates.shiftDays("2027-01-01", -1))
    }

    @Test fun oddDatesStillGoThroughTheCalendar() {
        assertEquals("2026-03-04", Dates.shiftDays("2026-02-31", 1)); assertEquals("2026-01-06", Dates.shiftDays("2026-1-5", 1)); assertEquals(1, Dates.daysBetween("2026-1-5", "2026-01-06"))
    }
}
