package com.koolicream.zelu

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** Shops whose name the bank cut off after a few letters. */
class CutShopTest {
    private fun read(t: String) = Parser.parseSms(t, 1798456080000L, "AX-HDFCBK-S")!!.let { it to Classifier.classify(it, emptyList()) }

    @Test fun aCutNameOfAKnownShopIsThatShop() {
        val (t, c) = read("Txn Rs.744.00 On HDFC Bank Card 4821 At Blin by UPI 635212345678 On 28-12 Not You? Call 18000000000")
        assertEquals("Blinkit", t.counterparty); assertEquals("Groceries", c.category)
        val (b, d) = read("Txn Rs.166.96 On HDFC Bank Card 4821 At Burge by UPI 635212345679 On 28-12 Not You? Call 18000000000")
        assertEquals("Burge", b.counterparty); assertEquals("Food", d.category)
    }

    @Test fun aPersonOrAWholeWordIsNoCutName() {
        for (n in listOf("Life", "Star", "Apollo", "Ravi", "Zep", "Amar", "Blinks", "Burgers", null, "Blin 2")) assertNull(n, Brands.cutShop(n))
        val (t, c) = read("Sent Rs.500.00 From HDFC Bank A/C *0001 To Swig On 28/12/26 Ref 636200000777 Not You? Call 18002586161")
        assertEquals("Swig", t.counterparty); assertEquals("Unknown", c.category)
    }

    @Test fun googlesPaymentCompanyIsGooglePay() =
        assertEquals("Google Pay", read("Sent Rs.299.00 From HDFC Bank A/C *0001 To GOOGLE INDIA DIGITAL SERVICES On 28/12/26 Ref 636200000778 Not You? Call 18002586161").first.counterparty)
}
