package com.koolicream.zelu

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

// The split screen's sums and the collected view (approved split mock). Made-up names; account numbers are zeros.
class SplitMathTest {
    private val today = "2027-01-02"
    private fun row(id: String, amount: Double, who: String?, kind: Kind = Kind.EXPENSE, cat: String = "Food", ms: Long = 0) =
        Row(id, today, paiseOf(amount), Dir.DEBIT, who, null, "Rs.$amount debited from A/c XX0000", "HDFCBK", "Bank 0000", kind, cat, ms)
    /** Barbeque Nation ₹1,864 split four ways: yours first, then the others' shares lent. */
    private fun bbq(id: String = "bbq") = listOf(row("$id#1", 466.0, "Barbeque Nation")) +
        listOf("Meera K", "Rahul", "Priya S").mapIndexed { n, p -> row("$id#${n + 2}", 466.0, p, Kind.LENT, "Lent") }

    @Test fun equallyTheOthersPayWholeRupeesAndYouTakeTheRest() {
        assertEquals(listOf(46600L, 46600L, 46600L, 46600L), equalParts(186400, 4))
        val odd = equalParts(100050, 3)
        assertEquals(100050L, odd.sum()); assertEquals(33300L, odd[1]); assertEquals(33300L, odd[2])
        assertEquals(listOf(186400L), equalParts(186400, 1))
    }

    @Test fun sharesAreSplitByWeightAndAlwaysAddUp() {
        val p = shareParts(186400, listOf(1, 2, 1, 1))!!
        assertEquals(186400L, p.sum()); assertEquals(74500L, p[1]); assertEquals(37200L, p[2])
        assertNull("no shares at all", shareParts(186400, listOf(0, 0)))
        assertEquals(listOf(186400L, 0L), shareParts(186400, listOf(1, 0)))
    }

    @Test fun amountsCountDownAndSaveWaitsForZero() {
        val typed = listOf(46600L, 50000L, 46600L, 30000L)
        assertEquals(13200L, leftToAssign(186400, typed)); assertFalse(canSaveSplit(186400, typed))
        assertTrue(canSaveSplit(186400, listOf(46600L, 50000L, 46600L, 43200L)))
        assertEquals(-100L, leftToAssign(186400, listOf(186500L, 0L)))
        assertFalse("only you have a part", canSaveSplit(186400, listOf(186400L, 0L)))
        assertFalse("nobody else", canSaveSplit(186400, listOf(186400L)))
    }

    @Test fun aSavedSplitOpensInTheModeItWasMadeIn() {
        assertEquals(SplitMode.EQUAL, modeOf(186400, listOf(46600L, 46600L, 46600L)))
        assertEquals(SplitMode.AMOUNTS, modeOf(186400, listOf(50000L, 46600L, 43200L)))
        assertEquals(SplitMode.EQUAL, modeOf(186400, emptyList()))
    }

    @Test fun boxesReadRupeesAndPaise() {
        assertEquals("466", rupeesText(46600)); assertEquals("466.50", rupeesText(46650)); assertEquals("", rupeesText(0))
        assertEquals(46650L, paiseOfText("466.5")); assertEquals(0L, paiseOfText("")); assertEquals(0L, paiseOfText("."))
    }

    @Test fun collectedShowsWhoPaidAndWhoIsWaited() {
        val rows = bbq()
        val log = listOf(Storage.RepayEntry("meera k", 466.0, today, 1_000L, split = "bbq"), Storage.RepayEntry("rahul", 466.0, today, 2_000L, split = "bbq"))
        val book = peopleBook(rows, mapOf("meera k" to 466.0, "rahul" to 466.0), log, emptyMap(), emptyMap(), today)
        val got = collectedOf(book, rows, "bbq")!!
        assertEquals(1398.0, got.total, 0.01); assertEquals(932.0, got.back, 0.01); assertEquals(2, got.paidCount); assertEquals(466.0, got.yours, 0.01)
        assertEquals(listOf("Priya S"), got.waiting.map { it.name })
        assertEquals(1_000L, got.owed[0].paidMs); assertEquals(0L, got.owed[2].paidMs)
        assertEquals("Waiting on Priya S", waitingWords(got.waiting.map { it.name }))
        assertNull("a payment not split with people", collectedOf(book, rows + row("x", 10.0, "Chai"), "x"))
    }

    @Test fun aRepaymentForOnePaymentSettlesThatShareFirst() {
        // Meera owes for an older dinner too; what she paid from this payment's page settles this one.
        val older = listOf(row("old#1", 300.0, "Cafe"), row("old#2", 300.0, "Meera K", Kind.LENT, "Lent").copy(date = "2026-12-01"))
        val rows = older + bbq()
        val log = listOf(Storage.RepayEntry("meera k", 466.0, today, 5_000L, split = "bbq"))
        val book = peopleBook(rows, mapOf("meera k" to 466.0), log, emptyMap(), emptyMap(), today)
        assertTrue(collectedOf(book, rows, "bbq")!!.owed[0].paid)
        assertEquals(300.0, book.open["old#2"]!!, 0.01)
        // Without the payment named, the oldest share goes first, as the People page always did.
        val plain = peopleBook(rows, mapOf("meera k" to 466.0), listOf(Storage.RepayEntry("meera k", 466.0, today, 5_000L)), emptyMap(), emptyMap(), today)
        assertEquals(0.0, plain.open["old#2"]!!, 0.01); assertFalse(collectedOf(plain, rows, "bbq")!!.owed[0].paid)
    }

    @Test fun theWordsUnderEachPerson() {
        val now = 10_000_000_000L
        assertEquals("2 min", agoWords(now - 2 * 60_000, now, "26 Dec")); assertEquals("1 hour", agoWords(now - 61 * 60_000, now, "26 Dec"))
        assertEquals("3 days", agoWords(now - 3 * 86_400_000L, now, "26 Dec")); assertEquals("26 Dec", agoWords(now - 9 * 86_400_000L, now, "26 Dec"))
        val m: (Double) -> String = { money(it) }
        assertEquals("Paid 2 min ago", owedLine(SplitOwed("m", "Meera K", 466.0, 0.0, now - 120_000, today), now, 0, "2 Jan", today, m))
        assertEquals("Paid today", owedLine(SplitOwed("m", "Meera K", 466.0, 0.0, 0, today), now, 0, "2 Jan", today, m))
        assertEquals("Paid ₹200 of ₹466", owedLine(SplitOwed("p", "Priya S", 466.0, 266.0, 0, null), now, now - 3_600_000, "2 Jan", today, m))
        assertEquals("Pending, 1 hour", owedLine(SplitOwed("p", "Priya S", 466.0, 466.0, 0, null), now, now - 3_600_000, "2 Jan", today, m))
        assertEquals("Pending since 20 Dec", owedLine(SplitOwed("p", "Priya S", 466.0, 466.0, 0, null), now, now - 13 * 86_400_000L, "20 Dec", today, m))
        assertEquals("Waiting on Rahul and Priya S", waitingWords(listOf("Rahul", "Priya S"))); assertEquals("Waiting on 3 people", waitingWords(listOf("a", "b", "c")))
        assertNull(waitingWords(emptyList()))
    }

    @Test fun theReminderNamesThePaymentAndTheShare() {
        assertEquals("Hi Priya, a reminder for your ₹466 share of Barbeque Nation today. Thanks!", splitRemindText("Priya S", "Barbeque Nation", "today", "₹466"))
        assertEquals("Hi Rahul, a reminder for your ₹466 share of Barbeque Nation on 26 Dec. Thanks!", splitRemindText("Rahul", "Barbeque Nation", "26 Dec", "₹466"))
    }
}
