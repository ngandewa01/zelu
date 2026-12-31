package com.koolicream.zelu

import org.junit.Assert.assertEquals
import org.junit.Test

class SaidNamesTest {
    @Test fun banksAsPeopleSayThem() {
        assertEquals(listOf("Yes Bank", "Bank of India", "HDFC", "SBI", "Kotak", "ICICI", "HDFC savings"), listOf("YES", "BOI", "HDFC", "SBI", "KOTAK", "ICICI", "HDFC savings").map(::bankSaid))
    }

    @Test fun accountsKeepTheirNumber() {
        assertEquals("Yes Bank 1234", accountSaid("YES 1234")); assertEquals("HDFC card 9065", accountSaid("HDFC CC 9065")); assertEquals("Yes Bank card 9065", accountSaid("YES CC 9065"))
        assertEquals("Account ending 76", accountSaid("76")); assertEquals("HDFC savings", accountSaid("HDFC savings")); assertEquals("Cash", accountSaid("Cash"))
    }

    @Test fun cardsNameTheirBankInFull() {
        assertEquals(listOf("Standard Chartered card", "South Indian Bank card", "City Union Bank card", "J&K Bank card", "CSB Bank card", "slice card", "Amex card", "OneCard", "HSBC card", "IOB card"),
            listOf("SCB", "SIB", "CUB", "JKB", "CSB", "NESFB", "AMEX", "ONECARD", "HSBC", "IOB").map(::cardSaid))
    }

    @Test fun theMocksEightComeFirst() {
        val c = spendCategories()
        assertEquals(listOf("Food", "Groceries", "Transport", "Shopping", "Bills", "Health", "Family", "Other"), c.take(8).map(::catName)); assertEquals(c.size, c.distinct().size)
    }

    @Test fun aBankCardSaysTheBanksName() {
        val c = bankCards(mapOf("YES 1234" to (100.0 to 1_797_000_000_000)), emptySet(), emptyMap(), emptySet(), emptyList(), "Cash", "2026-12-20").single()
        assertEquals("Yes Bank", c.name); assertEquals("Savings •• 1234", c.sub); assertEquals("YB", c.letters); assertEquals("YES 1234", c.key)
    }
}
