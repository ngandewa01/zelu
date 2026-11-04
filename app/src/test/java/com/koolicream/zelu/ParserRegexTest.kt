package com.koolicream.zelu

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Test

// Edge cases in the parser's patterns: each of these was misread before its pattern was tightened.
class ParserRegexTest {
    // 15 March 2026, 12:00 India time.
    private val received = 1773556200000L

    @Test fun aWordEndingInRsIsNotTheRupeeSign() {
        // "years 3" once read as "Rs 3": the figure after a word ending in "rs" is not an amount.
        assertEquals(500.0, Parser.firstAmount("Valid for 2 years 3 months. Rs.500 debited from A/c XX1234.")!!, 0.001)
        assertEquals(1200.0, Parser.firstAmount("Dear customers 2026 offer: INR 1,200 paid")!!, 0.001)
        // A glued "Rs" after a figure, and the sign at the very start, still count.
        assertEquals(75.0, Parser.firstAmount("Rs75 debited")!!, 0.001)
        assertEquals(80.0, Parser.firstAmount("debited (Rs.80) on 10-03-26")!!, 0.001)
    }

    @Test fun aCommaAfterTheCurrencyIsNotAnAmount() {
        // "INR, " once matched as the amount "," (no number at all), hiding the real figure after it.
        assertEquals(20.0, Parser.firstAmount("Charges in INR, Rs.20 debited from A/c XX1234")!!, 0.001)
    }

    @Test fun aMonthWrittenInFullCapitalsIsADate() {
        val t = Parser.parseSms("Rs.500.00 debited from A/c XX1234 on 11-MARCH-2026 to ACME STORES.", received, "AD-HDFCBK")
        assertNotNull(t)
        assertEquals("2026-03-11", t!!.date)
    }

    @Test fun aDataBundleIsNotSwiggy() {
        // Swiggy's company is Bundl Technologies; the word "bundle" is not Swiggy.
        val t = Parser.parseSms("Rs.299.00 debited from A/c XX1234 on 10-03-26 for Netflix bundle.", received, "AD-HDFCBK")
        assertNotNull(t)
        assertNotEquals("Swiggy", t!!.counterparty)
        val s = Parser.parseSms("Rs.450.00 debited from A/c XX1234 on 10-03-26 to BUNDL TECHNOLOGIES.", received, "AD-HDFCBK")
        assertEquals("Swiggy", s!!.counterparty)
    }

    @Test fun aWordContainingMinIsNotAMinimumDue() {
        val r = Parser.parseReminder("Society admin: Rs.250 is due on 20-03-26 for your maintenance.", received, "VM-HDFCBK")
        assertNotNull(r)
        assertEquals(null, r!!.minAmount)
        assertEquals(250.0, r.amount, 0.001)
    }

    @Test fun aCurrencyBeforeDrIsStillAReminderAmount() {
        val r = Parser.parseReminder("Total amount due: INR Dr. 13028.96 on your card XX1234. Payment due on 20-03-26.", received, "VM-HDFCBK")
        assertNotNull(r)
        assertEquals(13028.96, r!!.amount, 0.001)
    }

    @Test fun aReferenceWrittenInFullIsRead() {
        val body = "Rs.1,500.00 debited from A/c XX1234 on 10-03-26 to ACME STORES. Reference No 629112345678."
        val t = Parser.parseSms(body, received, "AD-HDFCBK")!!
        assertEquals("629112345678", t.ref)
        // The ID is made the way it always was, so a payment saved before keeps its ID (and your decisions on it).
        assertEquals(false, t.id.startsWith("ref-"))
        val upi = Parser.parseSms("Rs.200.00 debited from A/c XX1234 on 10-03-26 to ACME. UPI Ref No 629112345679.", received, "AD-HDFCBK")!!
        assertEquals("ref-629112345679", upi.id)
    }
}
