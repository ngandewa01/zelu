package com.koolicream.zelu

import org.junit.Assert.assertEquals
import org.junit.Test

// The days Settings > Export to Excel offers, and what goes in the file.
class ExportRangeTest {
    private fun row(id: String, date: String, kind: Kind = Kind.EXPENSE) = Row(id, date, paiseOf(100.0), Dir.DEBIT, "Shop", null, "Paid", "HDFCBK", "HDFC 0000", kind, "Food", 0)

    @Test fun theFourReadyRanges() {
        MonthCycle::class.java.getDeclaredMethod("setRule", MonthCycle.Rule::class.java).apply { isAccessible = true }.invoke(MonthCycle, MonthCycle.Rule())
        val r = exportChoices("2027-01-02", "2025-11-14")
        assertEquals(listOf("This month", "Last month", "This year", "All"), r.map { it.label })
        assertEquals("2027-01-01" to "2027-01-02", r[0].from to r[0].to)
        assertEquals("2026-12-01" to "2026-12-31", r[1].from to r[1].to)
        assertEquals("1 Dec 2026 – 31 Dec 2026", r[1].sub)
        assertEquals("2027-01-01" to "2027-01-02", r[2].from to r[2].to)
        assertEquals("2025-11-14" to "2027-01-02", r[3].from to r[3].to)
        assertEquals("Since 14 Nov 2025", r[3].sub)
    }

    @Test fun bothEndsCountAndHiddenRowsStayOut() {
        val rows = listOf(row("a", "2026-12-01"), row("b", "2026-12-31"), row("c", "2027-01-01"), row("d", "2026-12-15", Kind.IGNORE), row("e", "2026-11-30"))
        assertEquals(listOf("a", "b"), exportRows(rows, "2026-12-01", "2026-12-31").map { it.id })
        assertEquals(emptyList<Row>(), exportRows(rows, "2027-01-05", "2027-01-01"))
    }
}
