package com.koolicream.zelu

import org.junit.Assert.assertEquals
import org.junit.Test

// How far back Bills' month arrows go.
class BillMonthsBackTest {
    @Test fun monthsApartCountsAcrossYears() {
        assertEquals(10, billMonthsApart("2026-03", "2027-01"))
        assertEquals(0, billMonthsApart("2027-01", "2027-01"))
        assertEquals(25, billMonthsApart("2024-12", "2027-01"))
    }

    @Test fun backToTheFirstMonthWithAnythingInIt() {
        assertEquals(-6, billsOldest(sequenceOf("2026-12-14", "2026-07-03", "2026-09-30"), "2027-01"))
        assertEquals(-1, billsOldest(sequenceOf("2027-01-02"), "2027-01"))   // one month back always
        assertEquals(-1, billsOldest(emptySequence(), "2027-01"))
        assertEquals(-24, billsOldest(sequenceOf("2019-05-01"), "2027-01")) // two years at most
        assertEquals(-3, billsOldest(sequenceOf("", "bad", "2026-10-01"), "2027-01"))
    }
}
