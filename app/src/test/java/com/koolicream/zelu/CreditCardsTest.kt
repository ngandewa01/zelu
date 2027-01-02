package com.koolicream.zelu

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** The cards at the top of Bills: which there are, what each was used for, its bill, and the two limits kept apart. Made-up cards only. */
class CreditCardsTest {
    private val from = "2026-12-01"; private val to = "2026-12-31"; private val today = "2026-12-20"
    private val h = "HDFC CC 1291"; private val i = "ICICI CC 7003"
    private var n = 0
    private fun row(date: String, a: Double, acc: String, cat: String = "Shopping", kind: Kind = Kind.EXPENSE, dir: Dir = Dir.DEBIT) = Row("r${n++}", date, paiseOf(a), dir, "Shop", null, "", "S", acc, kind, cat)
    private fun bill(acc: String, due: String, a: Double, min: Double? = 100.0, done: Boolean = false) = Reminder("$acc-$due", due, a, min, null, acc, false, "", "S", done)
    private fun cards(rows: List<Row> = emptyList(), bills: List<Reminder> = emptyList(), limits: Map<String, Pair<Double, Long>> = emptyMap(), types: Map<String, String> = emptyMap(), out: Set<String> = emptySet(), typed: Set<String> = emptySet()) =
        creditCards(rows, rows.filter { it.kind == Kind.EXPENSE || Analytics.isPairedRefund(it) }, bills, limits, typed, types, out, emptyMap(), from, to)
    private fun ms(d: String) = Dates.parse(d).timeInMillis

    @Test fun aCardWithOnlyPaymentsOnlyABillOrOnlyALimitIsThere() {
        assertEquals(listOf(h), cards(listOf(row("2026-12-05", 100.0, h))).map { it.key })
        assertEquals(listOf(h), cards(bills = listOf(bill(h, "2026-12-23", 900.0))).map { it.key })
        assertEquals(listOf(h), cards(limits = mapOf("$h#total" to (50000.0 to 1L))).map { it.key })
        assertEquals(listOf(h), cards(types = mapOf(h to "card")).map { it.key })
        // One not used for a year is still yours.
        assertEquals(0.0, cards(listOf(row("2025-11-05", 100.0, h))).single().spent, 0.0)
    }

    @Test fun whatIsNoCreditCardStaysOut() {
        val rows = listOf("HDFC 8352", "HDFC DC 4421", "UNION Loan 0455", "HDFC FASTag", "Cash", "").map { row("2026-12-05", 10.0, it) }
        assertTrue(cards(rows).isEmpty())
        assertTrue(cards(listOf(row("2026-12-05", 10.0, h)), out = setOf(h)).isEmpty())                       // hidden, removed or joined
        assertTrue(cards(listOf(row("2026-12-05", 10.0, h)), types = mapOf(h to "savings")).isEmpty())       // you said it isn't one
        assertEquals("HDFC 1208", cards(listOf(row("2026-12-05", 10.0, "HDFC 1208")), types = mapOf("HDFC 1208" to "card")).single().key)
        // A bill for the savings account that pays is no card.
        assertTrue(cards(listOf(row("2026-12-05", 10.0, "HDFC 8352")), listOf(bill("HDFC 8352", "2026-12-23", 900.0))).isEmpty())
        assertEquals("Amex card •• 1005", cards(listOf(row("2026-12-05", 10.0, "AMEX 41005"))).single().fullName)
    }

    @Test fun oneCardUnderSeveralLabelsIsOneCard() {
        val c = cards(listOf(row("2026-12-05", 100.0, h), row("2026-12-06", 50.0, "CC 1291"), row("2026-12-07", 25.0, "HDFC CC")))
        assertEquals(1, c.size); assertEquals(175.0, c[0].spent, 0.0); assertEquals("HDFC card •• 1291", c[0].fullName)
    }

    @Test fun twoBanksCardsWithTheSameEndingStayTwo() {
        val c = cards(listOf(row("2026-12-05", 100.0, h), row("2026-12-06", 50.0, "ICICI CC 1291"), row("2026-12-06", 7.0, "CC 1291"), row("2026-12-06", 3.0, "HDFC CC 4821"), row("2026-12-06", 2.0, "HDFC CC")))
        assertEquals(mapOf(h to 100.0, "ICICI CC 1291" to 50.0, "CC 1291" to 7.0, "HDFC CC 4821" to 3.0, "HDFC CC" to 2.0), c.associate { it.key to it.spent })
        assertFalse(c.first { it.key == h }.owns("ICICI CC 1291"))
    }

    @Test fun spentIsThisMonthsAndTakesItsRefundsOff() {
        val c = cards(listOf(row("2026-12-05", 1000.0, h), row("2026-12-06", 500.0, h, "Food"), row("2026-11-30", 900.0, h), row("2026-12-08", 200.0, h, "Shopping", Kind.REFUND, Dir.CREDIT),
            row("2026-12-09", 5000.0, h, "Card bill", Kind.TRANSFER, Dir.CREDIT), row("2026-12-10", 80.0, i))).first { it.key == h }
        assertEquals(1300.0, c.spent, 0.0); assertEquals(2, c.payments); assertEquals(900.0, c.usual, 0.0)
        assertEquals(listOf("Shopping" to 800.0, "Food" to 500.0), c.cats.map { it.name to it.spent }); assertEquals(1.0, c.cats.sumOf { it.share }, 1e-9)
        // More came back than went out: nothing spent, never less than nothing.
        assertEquals(0.0, cards(listOf(row("2026-12-08", 200.0, h, "Shopping", Kind.REFUND, Dir.CREDIT))).single().spent, 0.0)
    }

    @Test fun allCardsTogetherAreNeverMoreThanTheMonth() {
        val rows = listOf(row("2026-12-05", 100.0, h), row("2026-12-05", 40.0, "CC 1291"), row("2026-12-05", 60.0, i), row("2026-12-05", 30.0, "HDFC 8352"), row("2026-12-05", 5.0, "ICICI CC"))
        assertEquals(205.0, cards(rows).sumOf { it.spent }, 0.0)
    }

    @Test fun theBanksLimitIsOnlyWhatTheBankSaid() {
        fun words(c: CreditCard) = bankLimitWords(c) { money(it) }
        assertEquals("Not known" to "No message from the bank has said\u00A0it", words(cards(listOf(row("2026-12-05", 10.0, h))).single()))
        val free = cards(limits = mapOf(h to (81760.0 to ms("2026-12-18")))).single()
        assertNull(free.limitTotal); assertEquals("₹81,760 free" to "The whole limit isn’t in its messages", words(free))
        assertEquals("₹81,760 free" to "As you typed it. The whole limit isn’t known", words(cards(limits = mapOf(h to (81760.0 to 1L)), typed = setOf(h)).single()))
        val both = cards(listOf(row("2026-12-19", 760.0, h)), limits = mapOf(h to (81760.0 to ms("2026-12-18")), "$h#total" to (100000.0 to 1L))).single()
        assertEquals("₹1,00,000" to "₹81,000 free", words(both))                                           // spent since the bank last said it
        assertEquals("₹1,00,000" to "How much is free isn’t in its messages", words(cards(limits = mapOf("$h#total" to (100000.0 to 1L))).single()))
    }

    // ---- its bill ----

    private fun data(bills: List<Reminder>, rows: List<Row> = emptyList(), marks: Map<String, Boolean> = emptyMap()) = BillData(bills, rows, marks, Dates.today())
    private fun billFor(bills: List<Reminder>, rows: List<Row> = emptyList(), marks: Map<String, Boolean> = emptyMap(), acc: String = h): CardBill? {
        val d = data(bills, rows, marks); val card = cards(rows, bills).first { it.owns(acc) }
        return billOf(card, billsFace(d, 0, false, { true }), billsFace(d, 1, false, { true }), bills, marks, autoSettledReminders(bills, rows), m0.second, mapOf("$h-${day(m1, 4)}" to Dates.today()))
    }
    private val m0 = MonthCycle.range(Dates.todayMonth()); private val m1 = MonthCycle.range(Dates.shiftMonth(Dates.todayMonth(), 1))
    private fun day(m: Pair<String, String>, n: Int) = Dates.shiftDays(m.first, n)

    @Test fun aBillDueNextMonthShowsOnItsCardNow() {
        val b = billFor(listOf(bill(h, day(m1, 4), 18240.0)))!!
        assertEquals(1, b.off); assertFalse(b.paid); assertEquals(18240.0, b.face.bill.amount, 0.0)
        val ticked = billFor(listOf(bill(h, day(m1, 4), 18240.0)), marks = mapOf("$h-${day(m1, 4)}" to true))!!
        assertTrue(ticked.paid); assertTrue(ticked.face.line.paid)
        // Once stored, the tick is on the bill itself, and Bills leaves it out of next month: the card still says it was paid.
        val stored = billFor(listOf(bill(h, day(m1, 4), 18240.0, done = true)), marks = mapOf("$h-${day(m1, 4)}" to true))!!
        assertTrue(stored.paid); assertTrue(cardBillWords(stored, Dates.today()) { money(it) }.startsWith("Bill of ₹18,240 paid "))
    }

    @Test fun theNewestStatementCountsAndAGuessNever() {
        assertEquals(500.0, billFor(listOf(bill(h, day(m0, 5), 900.0), bill(h, day(m1, 4), 500.0)))!!.face.bill.amount, 0.0)
        // Only this month's statement: next month's guess at the same amount is not a bill.
        assertEquals(0, billFor(listOf(bill(h, day(m0, 26), 900.0)))!!.off)
        assertNull(billFor(listOf(bill(i, day(m0, 26), 900.0)), listOf(row(m0.first, 10.0, h))))
    }

    @Test fun cardsWithABillToPayComeFirstTheSoonestInFront() {
        val bills = listOf(bill(h, day(m1, 4), 1.0), bill(i, day(m0, 27), 2.0)); val rows = listOf(row(m0.first, 9999.0, "AXIS CC 4455"), row(m0.first, 5.0, "SBI CC 5544"))
        val d = data(bills, rows); val now = billsFace(d, 0, false, { true }); val next = billsFace(d, 1, false, { true })
        val l = inOrder(creditCards(rows, rows, bills, emptyMap(), emptySet(), emptyMap(), emptySet(), emptyMap(), m0.first, m0.second).map { it to billOf(it, now, next, bills, emptyMap(), emptySet(), m0.second) })
        assertEquals(listOf(i, h, "AXIS CC 4455", "SBI CC 5544"), l.map { it.first.key })
    }

    @Test fun words() {
        assertEquals("Due today", cardDueWords(today, today)); assertEquals("Due tomorrow", cardDueWords("2026-12-21", today)); assertEquals("1 day late", cardDueWords("2026-12-19", today)); assertEquals("Due Wed 23 Dec", cardDueWords("2026-12-23", today))
        assertEquals("No bill message yet", cardBillWords(null, today) { money(it) })
    }

    // ---- your own limit ----

    @Test fun yourLimitSaysWhatIsLeftOrHowFarOver() {
        LimitView(20000.0, 13439.0).let { assertEquals(6561.0, it.left, 0.0); assertFalse(it.over); assertEquals(0.67f, it.part, 0.01f) }
        LimitView(4000.0, 5290.0).let { assertTrue(it.over); assertEquals(-1290.0, it.left, 0.0); assertEquals(1f, it.part, 0f) }
        assertFalse(LimitView(4000.0, 4000.0).over)
    }

    @Test fun everyQuickSumAndEverySavedLimitIsOnTheSlider() {
        for (usual in listOf(0.0, 300.0, 1999.0, 18000.0, 64000.0, 240000.0, 900000.0, 4_000_000.0)) {
            val stops = limitStops(usual, null)
            assertEquals(stops.sorted().distinct(), stops); assertTrue("$usual", stops.size in 40..400)
            assertEquals(4, quickLimits(usual).size); assertTrue("$usual", stops.containsAll(quickLimits(usual))); assertTrue("$usual", firstLimit(usual) in stops)
        }
        assertTrue(12345.0 in limitStops(5000.0, 12345.0)); assertTrue(2_500_000.0 in limitStops(5000.0, 2_500_000.0))
        assertEquals(20000.0, firstLimit(0.0), 0.0); assertEquals(20000.0, firstLimit(18000.0), 0.0)
    }
}
