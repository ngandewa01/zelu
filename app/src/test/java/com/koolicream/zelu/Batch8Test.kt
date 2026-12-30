package com.koolicream.zelu

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Batch 8: the Payments page's words and figures. */
class Batch8Test {
    @Test fun aPaymentWithPaiseKeepsThem() {
        assertEquals("₹60.50", moneyExact(60.5))
        assertEquals("₹2,499", moneyExact(2499.0))
    }

    @Test fun anAccountReadsAsPeopleSayIt() {
        assertEquals("HDFC card ••4821", accountLabel("HDFC CC 4821"))
        assertEquals("SBI ••0123", accountLabel("SBI 0123"))
        assertEquals("Cash", accountLabel("Cash"))
    }

    @Test fun bankWordsAreNotOfferedAsNames() {
        assertTrue(Parser.isBankWord("Reissue", "AX-HDFCBK"))
        assertTrue(Parser.isBankWord("Hdfc", "AX-HDFCBK"))
        assertFalse(Parser.isBankWord("BigBasket", "AX-HDFCBK"))
    }
}
