package com.koolicream.zelu

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

/** A frozen account or card: what came before it stays, what comes after counts nowhere, and nothing is lost on the way back. */
class FrozenTest {
    private val h = "HDFC CC 1357"; private val s = "SBI 3690"; private var n = 0
    private val at = FrozenAt("2026-12-10", 1_000_000L); private val froze = mapOf(h to at)
    private fun row(date: String, account: String = h, kind: Kind = Kind.EXPENSE, ms: Long = 0, cat: String = "Shopping", amount: Double = 100.0, who: String = "Shop") =
        Row("r${n++}", date, paiseOf(amount), if (kind == Kind.INCOME || kind == Kind.REFUND) Dir.CREDIT else Dir.DEBIT, who, null, "", "S", account, kind, cat, ms)
    private fun counted(rows: List<Row>, f: Map<String, FrozenAt> = froze, back: Map<String, String> = emptyMap()) = withoutFrozen(rows, f, back).rows.filter { it.kind != Kind.IGNORE }.map { it.id }

    @Test fun beforeStaysAndAfterDoesntCount() {
        val old = row("2026-12-09"); val new = row("2026-12-11"); val other = row("2026-12-11", s)
        assertEquals(listOf(old.id, other.id), counted(listOf(old, new, other)))
        assertEquals("it stays in the list", 3, withoutFrozen(listOf(old, new, other), froze).rows.size)
    }

    @Test fun onTheDayItselfTheMomentDecides() {
        val morning = row("2026-12-10", ms = 900_000L); val evening = row("2026-12-10", ms = 1_100_000L); val typed = row("2026-12-10")
        assertEquals(listOf(morning.id, typed.id), counted(listOf(morning, evening, typed)))
        // One you add later for a day before the freeze still counts.
        assertEquals(1, counted(listOf(row("2026-12-08", ms = 9_000_000L))).size)
    }

    @Test fun everyLabelOfTheCardIsFrozenAndNoOtherCard() {
        val rows = listOf(row("2026-12-11", h), row("2026-12-11", "CC 1357"), row("2026-12-11", "ICICI CC 1357"), row("2026-12-11", "HDFC CC 2468"), row("2026-12-11", "HDFC 1357"), row("2026-12-11", ""))
        assertEquals(rows.drop(2).map { it.id }, counted(rows)); assertNull(frozenSince("", froze)); assertNull(frozenSince("HDFC 1357", froze)); assertEquals(at, frozenSince("CC 1357", froze))
    }

    @Test fun moneyInStopsTooAndMovesStayAsTheyAre() {
        val pay = row("2026-12-11", s, Kind.INCOME, cat = "Salary"); val lent = row("2026-12-11", s, Kind.LENT); val move = row("2026-12-11", s, Kind.TRANSFER)
        val w = withoutFrozen(listOf(pay, lent, move), mapOf(s to at)); assertEquals(listOf(Kind.IGNORE, Kind.IGNORE, Kind.TRANSFER), w.rows.map { it.kind }); assertEquals(mapOf(pay.id to Kind.INCOME, lent.id to Kind.LENT), w.was)
    }

    @Test fun moneyBackForWhatCountsStillCounts() {
        val old = row("2026-12-05"); val new = row("2026-12-12"); val back1 = row("2026-12-13", kind = Kind.REFUND, cat = "Shopping"); val back2 = row("2026-12-14", kind = Kind.REFUND, cat = "Shopping"); val loose = row("2026-12-14", kind = Kind.REFUND, cat = "Refund")
        val links = mapOf(back1.id to old.id, back2.id to new.id); val rows = listOf(old, new, back1, back2, loose)
        assertEquals("else the month would read as more than was spent", listOf(old.id, back1.id), counted(rows, back = links))
        val spent = withoutFrozen(rows, froze, links).rows.filter { it.kind == Kind.EXPENSE || Analytics.isPairedRefund(it) }.sumOf { if (it.direction == Dir.DEBIT) it.paise else -it.paise }; assertEquals(0L, spent)
    }

    @Test fun thawingBringsEverythingBackAsItWas() {
        val rows = listOf(row("2026-12-11"), row("2026-12-12", s, Kind.INVEST), row("2026-12-13", kind = Kind.IGNORE)); val both = froze + (s to at); val w = withoutFrozen(rows, both)
        assertTrue(w.rows.all { it.kind == Kind.IGNORE }); assertEquals("one you left out yourself isn't the freeze's", 2, w.was.size); assertEquals(rows, w.rows.thawed(w.was)); assertEquals(rows, withoutFrozen(rows, emptyMap()).rows)
        assertSame(rows, withoutFrozen(rows, emptyMap()).rows)
    }

    @Test fun aBillPaidFromAFrozenAccountIsStillPaid() {
        val bill = Reminder("rent", "2026-12-12", 100.0, null, "Asha Rao", "", true, "", "sms"); val paid = row("2026-12-12", s, amount = 100.0, who = "Asha Rao", cat = "Rent"); val w = withoutFrozen(listOf(paid), mapOf(s to at))
        assertNull(Reconcile.paidBy(bill, payingRows(w.rows))); assertEquals(paid, Reconcile.paidBy(bill, payingRows(w.rows.thawed(w.was))))
    }

    @Test fun itIsKeptAsText() {
        assertEquals(at, FrozenAt.of(at.toString())); assertEquals(FrozenAt("2026-12-10", 0), FrozenAt.of("2026-12-10")); assertNull(FrozenAt.of("")); assertNull(FrozenAt.of("yes"))
        assertEquals("Frozen today", frozenWords(at, "2026-12-10")); assertEquals("Frozen since 10 Dec", frozenWords(at, "2026-12-20")); assertEquals("Frozen since 10 Dec 2026", frozenWords(at, "2027-01-02"))
    }
}
