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

    @Test fun banksAreCalledAsPeopleSayThem() {
        val a = PayAccounts(listOf("YES 0000", "BOI 1111", "UNION CC 2222", "HDFC 3333")) { if (" CC" in it) "card" else "savings" }
        assertEquals("Yes Bank", a.short("YES 0000")); assertEquals("Bank of India, Savings •• 1111", a.full("BOI 1111"))
        assertEquals("Union Bank card", a.short("UNION CC 2222")); assertEquals("HDFC", a.short("HDFC 3333")); assertEquals("Kotak", bankSaid("KOTAK")); assertEquals("ICICI", bankSaid("ICICI")); assertEquals("Your bank", bankSaid("Your bank"))
    }

    @Test fun aSplitPaymentLeftOutSaysSo() {
        val r = row("DMart", 435.0, Kind.IGNORE, "Shopping", id = "a#1"); val asha = row("Asha", 435.0, Kind.LENT, "Lent", id = "a#2")
        val i = payItems(listOf(r, asha), PayFacts(setOf("a#1"))).single()
        assertEquals("Split 2 ways", payTagWords(i)); assertEquals("Left out of your totals.", payTagLine(i, null))
        assertNull(payTagLine(payItems(listOf(r.copy(kind = Kind.EXPENSE), asha), PayFacts()).single(), null))
    }

    @Test fun aChangeShowsStraightAwayAsItWillBeRead() {
        val a = row("DMart", 870.0, id = "a"); val b = row("dmart", 100.0, id = "b"); val own = row("DMart", 50.0, cat = "Bills", id = "c"); val rows = listOf(a, b, own)
        assertEquals(listOf("Other", "Other", "Bills"), nowCategory(rows, a, Kind.EXPENSE, "Other").map { it.category })
        assertEquals(listOf("Mart", "dmart", "DMart"), nowNamed(rows, a, "Mart", all = false).map { it.counterparty }); assertEquals(3, nowNamed(rows, a, "Mart", all = true).count { it.counterparty == "Mart" })
        val i = payItems(rows, PayFacts()).first { it.id == "a" }; val split = nowSplit(rows, i, listOf("Asha" to 43500L))
        assertEquals(listOf("a#1", "a#2", "b", "c"), split.map { it.id }); assertEquals(43500L, split[0].paise); assertEquals(Kind.LENT, split[1].kind)
        val now = payItems(split, PayFacts()).first { it.baseId == "a" }; assertEquals(2, now.ways); assertEquals(87000L, now.paise)
        assertEquals(rows, nowSplit(split, now, emptyList()))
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

    @Test fun aTransferYouChoseCanBeChangedBack() {
        val a = PayAccounts(listOf("HDFC 0000", "SBI 1111")); fun item(r: Row) = payItems(listOf(r), PayFacts()).single()
        for (c in listOf("Transfer", "Card bill")) { val i = item(row("Asha Mehta", 8000.0, Kind.TRANSFER, c, dir = Dir.DEBIT)); assertEquals(true, canSort(i)); assertEquals(c, sortWord(i, a)) }
        assertEquals(true, canSort(item(row("Swiggy", 250.0)))); assertEquals("Food", sortWord(item(row("Swiggy", 250.0)), a))
        assertEquals(false, canSort(item(row(null, 60000.0, Kind.TRANSFER, "Self transfer", dir = Dir.DEBIT)))); assertEquals(false, canSort(item(row("Asha Mehta", 1500.0, Kind.TRANSFER, "Transfer", dir = Dir.CREDIT))))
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
