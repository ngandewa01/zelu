package com.koolicream.zelu

import org.junit.Assert.assertEquals
import org.junit.Test

/** Digits of one width belong to the amounts of a sentence only. */
class LookTextTest {
    private fun even(text: String) = evenAmounts(text).let { a -> assertEquals(text, a.text); a.spanStyles.filter { it.item.fontFeatureSettings == "tnum" }.map { a.text.substring(it.start, it.end) } }

    @Test fun onlyTheAmountsAreEven() {
        assertEquals(listOf("₹17,820", "₹14,180", "₹3,640"), even("₹17,820 left in your plan, minus ₹14,180 for 2 bills due before payday, leaves ₹3,640 for 6 days."))
        assertEquals(listOf("₹18,240"), even("₹18,240 due Wed 23 Dec"))
        assertEquals(listOf("+₹2.4K", "₹1.25L", "−₹99.50"), even("+₹2.4K and ₹1.25L, then −₹99.50."))
    }

    @Test fun datesCountsAndHiddenAmountsStayPlain() {
        assertEquals(emptyList<String>(), even("27 Nov – 26 Dec, 13 bills, 22%"))
        assertEquals(emptyList<String>(), even("₹•••• a day safe till payday"))
        assertEquals(emptyList<String>(), even(""))
    }

    @Test fun aStyledSentenceKeepsItsStyles() {
        val a = evenAmounts(androidx.compose.ui.text.buildAnnotatedString { pushStyle(androidx.compose.ui.text.SpanStyle(fontWeight = androidx.compose.ui.text.font.FontWeight.SemiBold)); append("₹606"); pop(); append(" a day") })
        assertEquals(2, a.spanStyles.size); assertEquals("₹606 a day", a.text)
    }
}
