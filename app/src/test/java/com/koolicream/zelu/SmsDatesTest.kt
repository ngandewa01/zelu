package com.koolicream.zelu

import org.junit.Assert.assertEquals
import org.junit.Test

// Dates written without a year: a bill due "05 Jan" sent in December, and a payment "on 31-Dec" read just after midnight.
class SmsDatesTest {
    @Test
    fun aDueDateWithNoYearIsAhead() {
        val dec28 = 1798439400000L // 28 Dec 2026, 12:00 IST
        val r = Parser.parseReminder("Your HDFC Bank Credit Card ending 1208 statement: Total due Rs.14,200, min due Rs.710, payable by 05 Jan.", dec28, "AX-HDFCBK-S")
        assertEquals("2027-01-05", r?.dueDate)
    }

    @Test
    fun aPaymentOnThe31stReadOnNewYearsDayStaysInDecember() {
        val jan1 = 1798741800000L + 10 * 60_000L // 1 Jan 2027, 00:10 IST
        val t = Parser.parseSms("ICICI Bank Acct XX880 debited for Rs 640.00 on 31-Dec; ZOMATO credited. UPI:636500001111. Call 18002662 for dispute.", jan1, "AD-ICICIT-S")
        assertEquals("2026-12-31", t?.date)
    }

    @Test
    fun anElectricityBillIsNamedForItsBiller() {
        val dec28 = 1798439400000L
        val r = Parser.parseReminder("Your MSEDCL electricity bill of Rs 1,640.00 is due on 31-Dec-2026. Pay on time to avoid late fee.", dec28, "VM-MSEDCL-S")
        assertEquals("MSEDCL", r?.counterparty)
        val s = Parser.parseReminder("Society maintenance of Rs 3,500 for Jan is due on 05-01-2027.", dec28, "VM-SOCIET-S")
        assertEquals("Society maintenance", s?.counterparty)
    }
}
