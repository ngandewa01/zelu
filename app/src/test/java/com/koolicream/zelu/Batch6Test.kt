package com.koolicream.zelu

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

// Smaller message-reading bugs: names, amounts and dates that came out wrong.
class Batch6Test {
    private val dec28 = 1798425000000L // 2026-12-28 about 11:00 IST

    @Test fun licReminderNamedLic() {
        val r = Parser.parseReminder("Dear Policyholder, premium of Rs 2,400.00 under policy XX4410 is due on 30/12/2026. Pay to keep the policy in force. LIC", dec28, "VM-LICIND-S")
        assertNotNull(r)
        assertTrue("name ${r!!.counterparty}", r.counterparty?.contains("LIC", ignoreCase = true) == true)
        assertTrue("account ${r.account}", !r.account.contains("4410") || r.account.contains("policy", ignoreCase = true))
    }

    @Test fun axisCardSpendNamesTheShop() {
        val t = Parser.parseSms("Spent INR 940.00 Axis Bank Card no. XX5566 14-12-26 12:10:10 IST SHOPPERS STOP Avl Limit: INR 88,000.00 Not you? SMS BLOCK 5566 to 910000000000", dec28, "BP-AXISBK-S")
        assertEquals("SHOPPERS STOP", t?.counterparty?.uppercase())
    }

    @Test fun autoPayInLakh() {
        val m = Parser.parseMandate("UPI AutoPay mandate for Rs.1.5 lakh towards ZERODHA COIN is scheduled on 05/01/27 from HDFC Bank A/c XX5997.", dec28, "AX-HDFCBK-S")
        assertEquals(150000.0, m?.amount ?: 0.0, 0.01)
    }

    @Test fun longShopNameKept() {
        val t = Parser.parseSms("Sent Rs.1,200.00\nFrom HDFC Bank A/C *5997\nTo SHREE VENKATESHWARA PROVISION STORES AND GENERAL MERCHANTS PVT LTD\nOn 28/12/26\nRef 636211119999", dec28, "AX-HDFCBK-S")
        assertTrue("name ${t?.counterparty}", t?.counterparty?.uppercase()?.startsWith("SHREE VENKATESHWARA") == true)
    }

    @Test fun incomeFromAFirmNamedReminder() {
        val t = Parser.parseSms("Rs.12,000.00 credited to HDFC Bank A/c XX5997 on 28-12-26 by NEFT from REMINDER MEDIA PVT LTD", dec28, "AX-HDFCBK-S")
        assertEquals(12000.0, t?.amount ?: 0.0, 0.01)
    }

    @Test fun ipoHoldIsNotASpend() {
        assertNull(Parser.parseSms("Rs.14,850.00 is blocked in A/c XX5997 for IPO application of SAMPLE TECH. Amount is debited only on allotment.", dec28, "AX-HDFCBK-S"))
        assertNull(Parser.parseSms("Rs.14,850.00 blocked for IPO SAMPLE TECH is released in your A/c XX5997. No amount was debited.", dec28, "AX-HDFCBK-S"))
    }

    @Test fun oldStatementWithNoYearKeepsItsYear() {
        val oct25 = 1761379200000L // 2025-10-25
        val r = Parser.parseReminder("Your HDFC Bank Credit Card ending 1208 statement: Total due Rs.14,200, min due Rs.710, payable by 05 Nov.", oct25, "AX-HDFCBK-S")
        assertEquals("2025-11-05", r?.dueDate)
    }

    @Test fun laterSpendOnTheSameDayLowersTheLimit() {
        val t1 = 1798346400000L; val t2 = t1 + 3_600_000L
        val rows = listOf(
            Row("a", "2026-12-27", 100000, Dir.DEBIT, "AMAZON", null, "INR 1,000.00 spent using ICICI Bank Card XX7003 on 27-Dec-26 on AMAZON. Avl Limit: INR 50,000.00.", "AX-ICICIT-S", "ICICI CC 7003", Kind.EXPENSE, "Shopping", t1),
            Row("b", "2026-12-27", 500000, Dir.DEBIT, "CROMA", null, "INR 5,000.00 spent using ICICI Bank Card XX7003 on 27-Dec-26 on CROMA.", "AX-ICICIT-S", "ICICI CC 7003", Kind.EXPENSE, "Shopping", t2),
        )
        assertEquals(5000.0, Analytics.cardUsedSince(rows, "ICICI CC 7003", 50000.0 to t1), 0.01)
    }
}
