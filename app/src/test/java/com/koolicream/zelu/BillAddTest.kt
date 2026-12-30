package com.koolicream.zelu

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

// Adding a bill: its first day due, the keypad, and the bar's pieces.
class BillAddTest {
    @Test fun firstDue() {
        assertEquals("2026-12-20", nextDue(20, false, "2026-12-20"))
        assertEquals("2026-12-29", nextDue(29, false, "2026-12-20"))
        assertEquals("2027-01-05", nextDue(5, false, "2026-12-20"))
        assertEquals("the 31st of a short month is its last day", "2026-02-28", nextDue(31, false, "2026-02-10"))
        assertEquals("Sunday today", "2026-12-20", nextDue(7, true, "2026-12-20"))
        assertEquals("Saturday", "2026-12-26", nextDue(6, true, "2026-12-20"))
    }

    @Test fun keypad() {
        assertEquals("1500", listOf("1", "5", "00").fold("") { t, k -> typedAmount(t, k) })
        assertEquals("no zeros in front", "", typedAmount("", "00"))
        assertEquals("15", typedAmount("150", "<")); assertEquals("", typedAmount("", "<"))
        assertEquals("seven digits at most", "1234567", typedAmount("1234567", "8"))
    }

    @Test fun picks() {
        assertEquals(listOf(7, 3, 4, 3, 3, 3), BILL_PICKS.map { it.second.size })
        assertEquals("House help", BILL_PICKS[0].second[3].name); assertEquals(8, BILL_TOP_PICKS.size)
    }

    @Test fun barAsInTheMock() {
        val sums = listOf(1200, 649, 3980, 999, 32400, 905, 4000, 1500, 18240, 2140, 1178, 1860, 3500)
        val mock = listOf(11.1f, 8.2f, 20.3f, 10.1f, 57.8f, 9.7f, 20.3f, 12.4f, 43.4f, 14.9f, 11.0f, 13.8f, 19.0f)
        val got = barWidths(sums.map { barWeight(it.toDouble()) }, 288f, 3f, 6f)
        got.zip(mock).forEach { (a, b) -> assertEquals(b, a, 0.11f) }
        val many = barWidths(List(60) { 10f }, 288f, 3f, 6f); assertTrue(many.all { it == many[0] && it >= 1f })
    }
}
