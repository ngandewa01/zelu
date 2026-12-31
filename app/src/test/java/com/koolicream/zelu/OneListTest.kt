package com.koolicream.zelu

import org.junit.Assert.assertEquals
import org.junit.Test

/** Home, Payments and Bills call one bank, and one card, by one name. */
class OneListTest {
    private fun card(account: String) = billName(Reminder("c", "2026-12-23", 100.0, 9.0, null, account, false, "", "S"))
    private fun row(account: String) = Row("r", "2026-12-20", 100L, Dir.DEBIT, "A", null, "", "sms", account, Kind.EXPENSE, "Food", 0L)
    @Test fun oneBankOneName() {
        for ((code, said) in listOf("YES" to "Yes Bank", "BOI" to "Bank of India", "HDFC" to "HDFC", "ICICI" to "ICICI", "SBI" to "SBI", "UNION" to "Union Bank")) {
            assertEquals(said, bankSaid(code)); assertEquals(said, payAccountName("$code 1234")); assertEquals(said, PayAccounts(listOf("$code 1234")).short("$code 1234"))
            assertEquals("$said 1234", accountSaid("$code 1234"))
            assertEquals("$said card", payAccountName("$code CC 1234")); assertEquals("$said card", PayAccounts(listOf("$code CC 1234")).short("$code CC 1234"))
            assertEquals("$said card", payMethod(row("$code CC 1234"))); assertEquals(said, payMethod(row("$code 1234")))
            assertEquals("$said card •• 1234", card("$code CC 1234")); assertEquals("$said card 1234", accountSaid("$code CC 1234"))
        }
    }
}
