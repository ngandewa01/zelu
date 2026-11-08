package com.koolicream.zelu

import org.junit.Assert.assertEquals
import org.junit.Test
import java.util.Calendar

class EstimateTest {
    private fun pay(date: String, rupees: Double, cat: String = "Food") =
        Row("e$date$rupees", date, Math.round(rupees * 100), Dir.DEBIT, "Shop", null, "", "HDFCBK", "HDFC 5997", Kind.EXPENSE, cat, 0L)

    @Test fun latestWeekCountsMost() {
        // Saturdays 2026-11-07, 10-31, 10-24, 10-17 (today is Sun 2026-11-08).
        val rows = listOf(pay("2026-11-07", 4100.0), pay("2026-10-31", 3200.0), pay("2026-10-24", 2900.0), pay("2026-10-17", 4200.0))
        val sat = Analytics.weekdayUsual(rows, "2026-11-08")[Calendar.SATURDAY]!!
        assertEquals(4100 * 0.4 + 3200 * 0.3 + 2900 * 0.2 + 4200 * 0.1, sat, 0.01)
    }

    @Test fun emiAndRentAreLeftOut() {
        val rows = listOf(pay("2026-11-07", 500.0), pay("2026-11-07", 32000.0, "EMI"), pay("2026-11-07", 20000.0, "Rent"))
        assertEquals(500.0, Analytics.weekdayUsual(rows, "2026-11-08")[Calendar.SATURDAY]!!, 0.01)
    }

    @Test fun shortHistoryIsNotDraggedDown() {
        // Only one week of history: that week is the usual, not 40% of it.
        val rows = listOf(pay("2026-11-07", 1000.0))
        assertEquals(1000.0, Analytics.weekdayUsual(rows, "2026-11-08")[Calendar.SATURDAY]!!, 0.01)
    }

    @Test fun daysLeftCountsEachWeekday() {
        val left = Analytics.daysLeftByWeekday("2026-11", "2026-11-08").toMap()
        assertEquals(22, left.values.sum())                 // 9..30 Nov
        assertEquals(4, left[Calendar.MONDAY])              // 9, 16, 23, 30
        assertEquals(3, left[Calendar.SUNDAY])              // 15, 22, 29
    }
}
