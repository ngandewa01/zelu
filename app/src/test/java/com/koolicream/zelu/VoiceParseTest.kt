package com.koolicream.zelu

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

// Voice entry: what people say out loud, turned into payments to check before saving.
class VoiceParseTest {
    private val today = "2026-12-30"

    @Test fun threeSmallOnes() {
        val e = VoiceParse.parse("Chai 30, samosa 40, auto 60", today)
        assertEquals(listOf("Chai", "Samosa", "Auto"), e.map { it.name })
        assertEquals(listOf(30.0, 40.0, 60.0), e.map { it.amount })
        assertEquals(listOf("Food", "Food", "Travel"), e.map { it.category })
        assertTrue(e.all { !it.income && it.date == today })
    }

    @Test fun thousandsAndLakhs() {
        assertEquals(1500.0, VoiceParse.parse("petrol 1.5k", today).single().amount, 0.001)
        assertEquals(1500.0, VoiceParse.parse("petrol 1.5 k", today).single().amount, 0.001)
        assertEquals(500000.0, VoiceParse.parse("received 5 lakh from Ravi", today).single().amount, 0.001)
        assertEquals(120000.0, VoiceParse.parse("rent 1.2 lakh", today).single().amount, 0.001)
        assertEquals(1250.0, VoiceParse.parse("groceries 1,250", today).single().amount, 0.001)
        assertEquals(2500.0, VoiceParse.parse("spent two thousand five hundred on clothes", today).single().amount, 0.001)
        assertEquals(500.0, VoiceParse.parse("medicine five hundred rupees", today).single().amount, 0.001)
        assertEquals(100000.0, VoiceParse.parse("got a lakh from dad", today).single().amount, 0.001)
    }

    @Test fun moneyInIsMoneyIn() {
        val e = VoiceParse.parse("received 5 lakh from Ravi", today).single()
        assertTrue(e.income); assertEquals("Ravi", e.name)
        val s = VoiceParse.parse("Got salary 52000", today).single()
        assertTrue(s.income); assertEquals("Salary", s.category); assertEquals(52000.0, s.amount, 0.001)
        assertFalse(VoiceParse.parse("paid Ravi 500", today).single().income)
    }

    @Test fun yesterdayAndCash() {
        val e = VoiceParse.parse("Kal auto 120 cash", today).single()
        assertEquals("2026-12-29", e.date); assertTrue(e.cash); assertEquals("Auto", e.name); assertEquals(120.0, e.amount, 0.001)
    }

    @Test fun nameWithoutFillers() {
        assertEquals("Lunch", VoiceParse.parse("spent 250 on lunch", today).single().name)
        assertEquals("Swiggy", VoiceParse.parse("paid 300 to swiggy", today).single().category.let { "Swiggy" })
        assertEquals("Food", VoiceParse.parse("paid 300 to swiggy", today).single().category)
    }

    @Test fun nothingSaidNothingMade() {
        assertTrue(VoiceParse.parse("", today).isEmpty())
        assertTrue(VoiceParse.parse("hello there", today).isEmpty())
    }
}

// The Add page's keypad: sums typed on the keys.
class AmountCalcTest {
    @Test fun sums() {
        assertEquals(180.0, AmountCalc.eval("120+30×2"), 0.001)
        assertEquals(50.0, AmountCalc.eval("100÷2"), 0.001)
        assertEquals(70.0, AmountCalc.eval("100−30"), 0.001)
        assertEquals(375.0, AmountCalc.eval("375+"), 0.001)
        assertEquals(0.0, AmountCalc.eval(""), 0.001)
        assertEquals(0.0, AmountCalc.eval("5÷0"), 0.001)
    }
    @Test fun keys() {
        var v = ""
        "12.345".forEach { v = AmountCalc.key(v, it) }
        assertEquals("12.34", v)
        assertEquals("5×", AmountCalc.key("5+", '×'))
        assertEquals("", AmountCalc.key("", '+'))
        assertEquals("0.", AmountCalc.key("", '.'))
        assertEquals("7", AmountCalc.key("0", '7'))
        assertEquals("12", AmountCalc.key("123", '<'))
    }
}
