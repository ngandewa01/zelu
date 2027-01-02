package com.koolicream.zelu

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

// Payments search, as old Zelu read it: amounts over, under and between, with words of the name, category and note.
class PaySearchTest {
    private var n = 0
    private fun row(who: String, amount: Double, cat: String = "Food", id: String = "s" + n++) =
        Row(id, "2026-12-20", paiseOf(amount), Dir.DEBIT, who, null, "Paid at 10:00", "HDFCBK", "HDFC 0000", Kind.EXPENSE, cat, 0)
    private val rows = listOf(row("Swiggy", 384.0), row("DMart", 870.5, "Groceries"), row("Zomato", 1200.0, id = "z"), row("Uber", 99.0, "Transport"),
        row("Croma", 15499.0, "Shopping"), row("Chai Point", 500.0), row("Apollo", 1000.0, "Health"))
    private val notes = mapOf("z" to "Birthday dinner")
    private fun found(q: String) = payPicked(payItems(rows, PayFacts()), PayPick(query = q)) { notes[it] }.map { it.row.counterparty.orEmpty() }.sorted()

    @Test fun overAndAboveLeaveTheAmountItselfOut() {
        assertEquals(listOf("Apollo", "Croma", "DMart", "Zomato"), found("over 500"))
        assertEquals(found("over 500"), found("above ₹500"))
        assertEquals(found("over 500"), found("> 500"))
        assertEquals(listOf("Croma"), found("more than 2k"))
    }

    @Test fun underAndBelow() {
        assertEquals(listOf("Uber"), found("under 100"))
        assertEquals(listOf("Swiggy", "Uber"), found("below rs 400"))
        assertEquals(listOf("Swiggy", "Uber"), found("<400"))
    }

    @Test fun aRangeCountsBothEnds() {
        assertEquals(listOf("Apollo", "Chai Point", "DMart"), found("500-1000"))
        assertEquals(found("500-1000"), found("between 500 and 1,000"))
        assertEquals(found("500-1000"), found("1000 to 500"))
    }

    @Test fun wordsAndAmountsTogether() {
        assertEquals(listOf("Zomato"), found("food over 1000"))
        assertEquals(listOf("Chai Point", "Swiggy"), found("food under 1000"))
        assertEquals(listOf("Zomato"), found("birthday"))
        assertEquals(listOf("Zomato"), found("zomato dinner"))
        assertEquals(listOf("Apollo"), found("health and over 500"))
    }

    @Test fun aPlainNumberStillFindsAmountsThatStartSo() {
        assertEquals(listOf("Swiggy"), found("384"))
        assertEquals(listOf("Apollo", "Croma", "Zomato"), found("1"))
    }

    @Test fun whatIsSaidOverTheResults() {
        assertEquals("Over ₹500", payQuery("over 500").said)
        assertEquals("Under ₹100", payQuery("food under 100").said)
        assertEquals("₹500 to ₹1,000", payQuery("500-1000").said)
        assertNull(payQuery("swiggy").said)
        assertEquals(listOf("food"), payQuery("food over 500").words)
    }
}
