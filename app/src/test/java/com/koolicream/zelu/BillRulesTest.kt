package com.koolicream.zelu

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

// The bill rules that live inside the old Bills screens, written down as they work today, before they move to rules/.
class BillRulesTest {
    private val today = "2026-12-20"
    private fun bill(id: String, due: String, amount: Double, name: String? = "Gym", account: String = "", min: Double? = null, recurring: Boolean = false,
                     raw: String = "", source: String = "manual", done: Boolean = false) =
        Reminder(id, due, amount, min, name, account, recurring, raw, source, done)
    private fun row(id: String, date: String, amount: Double, who: String? = "Shop", kind: Kind = Kind.EXPENSE, dir: Dir = Dir.DEBIT, cat: String = "Food",
                    account: String = "HDFC 5997", raw: String = "") =
        Row(id, date, paiseOf(amount), dir, who, null, raw, "HDFCBK", account, kind, cat)

    // ---- which payment settles which bill ----
    @Test fun aBillIsSettledByThePayeeAndTheSameAmountWithinFiveDays() {
        val b = bill("b", "2026-12-15", 1500.0, "Cult Gym")
        fun ok(r: Row) = autoSettledReminders(listOf(b), listOf(r)) == setOf("b")
        assertTrue(ok(row("p", "2026-12-10", 1500.0, "CULT GYM")))
        assertTrue(ok(row("p", "2026-12-20", 1500.5, "Cult Gym Pune")))
        assertTrue(!ok(row("p", "2026-12-09", 1500.0, "Cult Gym")))
        assertTrue(!ok(row("p", "2026-12-21", 1500.0, "Cult Gym")))
        assertTrue(!ok(row("p", "2026-12-15", 1501.0, "Cult Gym")))
        assertTrue(!ok(row("p", "2026-12-15", 1500.0, "Chai Point")))
        assertTrue(!ok(row("p", "2026-12-15", 1500.0, null)))
        assertTrue(!ok(row("p", "2026-12-15", 1500.0, "Cult Gym", Kind.LENT)))
    }

    @Test fun onePaymentSettlesOneBillTheEarliest() {
        val two = listOf(bill("late", "2026-12-14", 299.0, "Jio"), bill("early", "2026-12-12", 299.0, "Jio"))
        assertEquals(setOf("early"), autoSettledReminders(two, listOf(row("p", "2026-12-13", 299.0, "Jio"))))
        assertEquals(setOf("early", "late"), autoSettledReminders(two, listOf(row("p", "2026-12-13", 299.0, "Jio"), row("q", "2026-12-14", 299.0, "Jio"))))
    }

    @Test fun aCardBillWithANameIsSettledByThePaymentThatLandsOnTheCard() {
        val b = bill("c", "2026-12-23", 18240.0, "HDFC Card", "HDFC CC 1291", 910.0)
        fun on(date: String, amount: Double = 18240.0, account: String = "HDFC CC 1291") =
            autoSettledReminders(listOf(b), listOf(row("p", date, amount, null, Kind.TRANSFER, Dir.CREDIT, "Card bill", account)))
        assertEquals(setOf("c"), on("2026-11-28")); assertEquals(setOf("c"), on("2026-12-28"))
        assertEquals(emptySet<String>(), on("2026-11-27")); assertEquals(emptySet<String>(), on("2026-12-20", account = "HDFC CC 4821"))
    }

    @Test fun aNewerStatementOfTheSameCardTakesTheOlderOneOffTheList() {
        val old = bill("old", "2026-11-23", 9000.0, null, "HDFC CC 1291", 450.0); val new = bill("new", "2026-12-23", 18240.0, null, "HDFC CC 1291", 910.0)
        val other = bill("other", "2026-11-25", 700.0, null, "ICICI CC 0937", 35.0)
        assertEquals(setOf("old"), autoSettledReminders(listOf(new, old, other), emptyList()))
    }

    // ---- the plan's bills ----
    private fun item(id: String, name: String, amount: Double, day: Int, every: Int = 1, months: Set<Int> = emptySet(), payee: String = "", ends: String = "") =
        FixedItem(id, name, amount, every, months, day, payee, ends = ends)

    @Test fun aPlanItemIsABillThisMonthOrInItsNextMonth() {
        val r = planReminders(listOf(item("rent", "Rent", 18000.0, 31, payee = "Sharma"), item("fees", "School fees", 30000.0, 5, 3, setOf(1, 4, 7, 10)), item("odd", "Odd", 1.0, 1, 12)),
            listOf(row("p", "2026-12-02", 18000.0, "SHARMA")), today)
        assertEquals(listOf("plan-rent-2026-12" to "2026-12-31", "plan-fees-2027-01" to "2027-01-05"), r.map { it.id to it.dueDate })
        assertEquals(listOf(true, false), r.map { it.done }); assertEquals("plan", r[0].source); assertEquals("Rent", r[0].counterparty)
    }

    @Test fun aPlanItemThatEndedIsNoLongerABill() = assertTrue(planReminders(listOf(item("e", "EMI", 5.0, 5, ends = "2026-11")), emptyList(), today).isEmpty())

    // ---- loans ----
    @Test fun anEmiFarAboveTheUsualShowsTheUsual() {
        val rows = listOf("2026-10-05", "2026-11-05", "2026-12-05").mapIndexed { i, d -> row("$i", d, 14849.0, "HDFC Loan 7781", cat = "EMI") }
        assertEquals(14849.0, shownAmount(bill("e", "2027-01-05", 900000.0, "HDFC Loan 7781", raw = "loan EMI"), rows), 0.0)
        assertEquals(20000.0, shownAmount(bill("e", "2027-01-05", 20000.0, "HDFC Loan 7781", raw = "loan EMI"), rows), 0.0)
        assertEquals(900000.0, shownAmount(bill("e", "2027-01-05", 900000.0, "Gym"), rows), 0.0)
        assertNull(usualEmi("", rows))
    }

    // ---- names ----
    @Test fun billNames() {
        assertEquals("Union Bank of India", dueName(bill("a", today, 1.0, "Union Bank OF")))
        assertEquals("HDFC Bank", dueName(bill("a", today, 1.0, "Hdfc")))
        assertEquals("Bill", dueName(bill("a", today, 1.0, null)))
        assertEquals("AXIS card bill", dueName(bill("a", today, 1.0, "AXIS •• 5512 bill")))
    }

    // ---- an autopay that didn't come ----
    @Test fun anAutopayWithNoDebitForTenDaysIsMissed() {
        val md = Mandate("k", "Netflix", 649.0, "HDFC 5997", "active", "2026-12-05", 0L, 0L, "", "")
        assertEquals("2026-12-05" to null, missedDebit(md, emptyList(), today))
        assertNull(missedDebit(md, listOf(row("p", "2026-12-04", 649.0, "NETFLIX")), today))
        assertNull(missedDebit(md.copy(nextDate = "2026-12-15"), emptyList(), today))
    }

    // ---- what counts as the payment of a card bill ----
    @Test fun shoppingNeverPaysACardBill() {
        val card = bill("c", "2026-12-23", 18240.0, null, "HDFC CC 1291", 910.0, source = "AX-HDFCBK-S")
        val shopping = listOf(row("g", "2026-12-20", 5000.0, "DMart"), row("same", "2026-12-20", 18240.0, "Croma"), row("on", "2026-12-20", 18240.0, "Croma", account = "HDFC CC 1291"),
            row("sent", "2026-12-20", 5000.0, "Asha", Kind.TRANSFER, cat = "Transfer"), row("back", "2026-12-20", 18240.0, "Croma", Kind.REFUND, Dir.CREDIT, "Refund", "HDFC CC 1291"))
        assertNull(Reconcile.paidBy(card, shopping)); assertTrue(shopping.none { Reconcile.paysBill(card, it) })
        assertEquals(emptySet<String>(), autoSettledReminders(listOf(card), shopping))
        assertEquals("p", Reconcile.paidBy(card, shopping + row("p", "2026-12-21", 18240.0, null, Kind.TRANSFER, cat = "Card bill"))?.id)
    }

    // ---- two cards, and cards paid from a bank Zelu doesn't read ----
    private val card1291 = bill("a", "2026-12-23", 18240.0, null, "HDFC CC 1291", 910.0)
    private fun cardPay(raw: String = "", who: String? = null, amount: Double = 3980.0, account: String = "HDFC 5997") =
        row("p", "2026-12-19", amount, who, Kind.TRANSFER, cat = "Card bill", account = account, raw = raw)
    private fun landed(account: String, amount: Double = 3980.0) = row("q", "2026-12-20", amount, null, Kind.TRANSFER, Dir.CREDIT, "Card bill", account)

    @Test fun payingOneCardNeverPaysAnother() {
        assertNull(Reconcile.paidBy(card1291, listOf(cardPay("Rs.3980 paid towards Credit Card XX4821"))))
        assertNull(Reconcile.paidBy(card1291, listOf(cardPay(), landed("HDFC CC 4821"))))
        assertNull(Reconcile.paidBy(card1291, listOf(cardPay(who = "HDFC CC 4821"))))
        assertTrue(paysAnotherCard(card1291, cardPay(account = "ICICI CC 0937"), emptyList()))
    }

    @Test fun aCardPaymentThatNamesThisCardOrNoCardStillCounts() {
        assertEquals("p", Reconcile.paidBy(card1291, listOf(cardPay("Rs.3980 paid towards Credit Card ending 1291")))?.id)
        assertEquals("p", Reconcile.paidBy(card1291, listOf(cardPay("CRED UPI 412345678901")))?.id)
        assertEquals("p", Reconcile.paidBy(card1291, listOf(cardPay(), landed("HDFC CC 1291"), landed("HDFC CC 4821")))?.id)
    }

    @Test fun aNamelessCardBillIsSettledByThePaymentThatLandsOnTheCard() {
        assertEquals("q", matchedPayments(listOf(card1291), listOf(landed("HDFC CC 1291", 18240.0)))["a"]?.id)
        assertTrue(matchedPayments(listOf(card1291), listOf(landed("HDFC CC 4821", 18240.0))).isEmpty())
        assertTrue(matchedPayments(listOf(card1291), listOf(landed("HDFC CC 1291", 5000.0))).isEmpty())
    }

    @Test fun shoppingAtTheCardsBrandIsNotItsPayment() {
        val b = bill("a", "2026-12-23", 500.0, "Amazon Pay ICICI", "ICICI CC 0937", 100.0)
        assertTrue(matchedPayments(listOf(b), listOf(row("p", "2026-12-22", 500.0, "Amazon Pay"))).isEmpty())
        assertTrue(matchedPayments(listOf(b.copy(counterparty = "ICICI Card")), listOf(row("p", "2026-12-22", 500.0, "ICICI Card", account = "ICICI CC 0937"))).isEmpty())
        // A bank debit to the card that was filed as spending still settles it.
        assertEquals("p", matchedPayments(listOf(b.copy(counterparty = "ICICI Card")), listOf(row("p", "2026-12-22", 500.0, "ICICI Card")))["a"]?.id)
    }

    @Test fun aReplacedStatementIsKnownApartFromAPaidOne() {
        val old = bill("old", "2026-12-02", 9000.0, null, "HDFC CC 1291", 450.0)
        assertTrue(matchedPayments(listOf(old, card1291), emptyList()).isEmpty()); assertEquals(setOf("old"), replacedCardBills(listOf(old, card1291)))
    }
}
