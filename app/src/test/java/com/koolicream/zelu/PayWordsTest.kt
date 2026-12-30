package com.koolicream.zelu

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

// How Payments words things: names, the line under them, accounts, tags and dates.
class PayWordsTest {
    private val today = "2026-12-20"
    private fun row(who: String?, amount: Double, kind: Kind = Kind.EXPENSE, cat: String = "Food", id: String = "a", account: String = "HDFC 0000", date: String = today, dir: Dir = if (kind == Kind.INCOME || kind == Kind.REFUND) Dir.CREDIT else Dir.DEBIT) =
        Row(id, date, paiseOf(amount), dir, who, null, "x", "HDFCBK", account, kind, cat, 0)
    private fun one(r: Row, f: PayFacts = PayFacts()) = payItems(listOf(r), f).first()

    @Test fun aRowWithNoNameSaysWhatItIs() {
        assertEquals("Payment", payName(one(row(null, 10.0)))); assertEquals("Card payment", payName(one(row(" ", 10.0, account = "ICICI CC 0000"))))
        assertEquals("Money in", payName(one(row(null, 10.0, Kind.INCOME, "Received")))); assertEquals("DMart", payName(one(row("DMart", 10.0))))
    }

    @Test fun theLineUnderTheNameIsSilentUntilItIsNamed() {
        val a = PayAccounts(listOf("HDFC 0000"))
        assertNull(payMeta(one(row("Q123", 10.0, cat = "Unknown")), a)); assertEquals("Food", payMeta(one(row("Swiggy", 10.0)), a))
        assertEquals("Refund", payMeta(one(row("Myntra", 10.0, Kind.REFUND, "Shopping")), a)); assertEquals("Received", payMeta(one(row("Meera", 10.0, Kind.INCOME, "Received")), a))
    }

    @Test fun accountsShowTheirNumberOnlyWhenTwoReadTheSame() {
        val kind = { _: String -> "savings" }
        val alone = PayAccounts(listOf("HDFC 0000", "SBI 1111"), kind); val twice = PayAccounts(listOf("HDFC 0000", "HDFC 1111"), kind)
        assertEquals("HDFC", alone.short("HDFC 0000")); assertEquals("HDFC 1111", twice.short("HDFC 1111")); assertEquals("HDFC, Savings •• 0000", alone.full("HDFC 0000"))
        assertEquals("Cash", alone.short("cash")); assertEquals("Cash in hand", alone.full("Cash"))
    }

    @Test fun theTagLineSaysWhyItCountsDifferently() {
        assertNull(payTagLine(one(row("Swiggy", 10.0)), null))
        val dup = one(row("Swiggy", 10.0, Kind.IGNORE, "Duplicate"))
        assertEquals("Marked as a duplicate of the 9:12 AM payment. Not counted.", payTagLine(dup, "9:12 AM")); assertEquals("Marked as a duplicate. Not counted.", payTagLine(dup, null))
        val back = payItems(listOf(row("Myntra", 1000.0, cat = "Shopping", id = "p"), row("Myntra", 400.0, Kind.REFUND, "Shopping", id = "r")), PayFacts(refundFor = mapOf("r" to "p"))).first { it.id == "p" }
        assertEquals("Refund of ₹400 linked, so ₹600 counts.", payTagLine(back, null)); assertEquals("Refunded ₹400", payTagWords(back))
    }

    @Test fun aDuplicateStillSaysWhatItWasFor() {
        val rows = listOf(row("Swiggy", 384.0, id = "a"), row("Swiggy", 384.0, Kind.IGNORE, "Duplicate", id = "b"), row("Alone", 5.0, Kind.IGNORE, "Duplicate", id = "c"))
        val i = payItems(rows, PayFacts()); val a = PayAccounts(listOf("HDFC 0000"))
        assertEquals("Food", payMeta(i.first { it.id == "b" }, a)); assertEquals("", payMeta(i.first { it.id == "c" }, a))
    }

    @Test fun aMoveSaysWhereItWentUntilYouNameIt() {
        val rows = listOf(row(null, 60000.0, Kind.TRANSFER, "Self transfer", id = "o", account = "SBI 1111"), row("Rent money", 60000.0, Kind.TRANSFER, "Self transfer", id = "i", account = "HDFC 0000", dir = Dir.CREDIT))
        val a = PayAccounts(listOf("HDFC 0000", "SBI 1111"))
        assertEquals("Moved to HDFC", payName(payItems(rows, PayFacts()).single(), a)); assertEquals("SBI to HDFC", payMeta(payItems(rows, PayFacts()).single(), a))
        assertEquals("Rent money", payName(payItems(listOf(rows[0].copy(counterparty = "Rent money"), rows[1]), PayFacts(titled = setOf("o"))).single(), a))
    }

    @Test fun ordinals() = assertEquals("1st 2nd 3rd 4th 11th 12th 13th 21st 102nd 111th", listOf(1, 2, 3, 4, 11, 12, 13, 21, 102, 111).joinToString(" ") { nth(it) })

    @Test fun howItWasPaid() {
        assertEquals("NEFT", payHow("Rs 10 sent by NEFT ref 1")); assertEquals("Auto-debit", payHow("ACH debit of Rs 10")); assertNull(payHow("Paid at the neftune shop"))
    }

    @Test fun datesAndMonths() {
        assertEquals("Today", payLast(today, today)); assertEquals("Yesterday", payLast("2026-12-19", today)); assertEquals("3 Nov", payLast("2026-11-03", today)); assertEquals("3 Nov ’25", payLast("2025-11-03", today))
        assertEquals("March", payMonth("2026-03", today)); assertEquals("March 2025", payMonth("2025-03", today))
    }

    @Test fun aHiddenMessageShowsNoAmount() {
        assertEquals("$HOME_MASK sent. Avl bal $HOME_MASK, ref 6350", withoutAmounts("Rs.1,870.50 sent. Avl bal INR 20,000, ref 6350")); assertEquals("$HOME_MASK paid", withoutAmounts("₹50 paid"))
    }
}
