package com.koolicream.zelu

import org.junit.Assert.assertEquals
import org.junit.Test

// Payments asks by itself about one payment told in two messages, and stops once it is answered.
class PayTwinsTest {
    private val dup = "Rs.450.00 debited from A/c XX0000 to VPA annapurnamess@upi on 28-12-26."
    private fun row(id: String, raw: String = dup, date: String = "2026-12-28", kind: Kind = Kind.EXPENSE) =
        Row(id, date, paiseOf(450.0), Dir.DEBIT, "Annapurna Mess", null, raw, "VM-BANKSM", "Your bank 0000", kind, "Food", 0)

    @Test fun twoMessagesOfOnePaymentAreAskedAbout() {
        val rows = listOf(row("dupA"), row("dupB"), row("other", "Rs.450.00 debited from A/c XX0000 to VPA annapurnamess@upi on 27-12-26.", "2026-12-27"))
        assertEquals(listOf("dupA" to "dupB"), payTwins(rows, emptySet()).map { it.first.id to it.second.id })
    }

    @Test fun answeredOrLeftOutTheyAreNotAskedAgain() {
        assertEquals(0, payTwins(listOf(row("dupA"), row("dupB")), setOf("dupA|dupB")).size)
        assertEquals(0, payTwins(listOf(row("dupA"), row("dupB", kind = Kind.IGNORE)), emptySet()).size)
        assertEquals(0, payTwins(listOf(row("x#1"), row("x#2")), emptySet()).size)
    }
}
