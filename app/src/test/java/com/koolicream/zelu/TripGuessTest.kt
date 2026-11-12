package com.koolicream.zelu

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class TripGuessTest {
    private fun row(id: String, date: String, rupees: Long, cat: String) =
        Row(id, date, rupees * 100, Dir.DEBIT, "P$id", null, "", "S", "HDFC", Kind.EXPENSE, cat)

    private val trip = listOf(
        row("f", "2026-11-03", 6200, "Travel"), row("a", "2026-11-03", 400, "Food"), row("b", "2026-11-04", 900, "Food"),
        row("c", "2026-11-04", 3000, "Shopping"), row("d", "2026-11-05", 250, "Food"), row("e", "2026-11-06", 700, "Fuel"),
        row("r", "2026-11-05", 22000, "Rent"),
    )

    @Test fun findsBurstAroundTravel() {
        val t = TripGuess.find(trip, "2026-11-12", emptySet()) { false }!!
        assertEquals("2026-11-03", t.from); assertEquals("2026-11-06", t.to)
        assertEquals(6, t.rows.size)   // rent left out
    }

    @Test fun skipsDismissedSmallOrTagged() {
        assertNull(TripGuess.find(trip, "2026-11-12", setOf("f")) { false })
        assertNull(TripGuess.find(trip.take(3), "2026-11-12", emptySet()) { false })
        assertNull(TripGuess.find(trip, "2026-11-12", emptySet()) { it.id == "b" })
        assertNull(TripGuess.find(trip, "2026-12-30", emptySet()) { false })   // too long ago
    }
}
