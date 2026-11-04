package com.koolicream.zelu

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

// The main screen's decisions (AppState's actions), checked without a phone.
class AppLogicTest {
    private fun row(
        id: String = "r1", counterparty: String? = "Zomato", ref: String? = null, kind: Kind = Kind.EXPENSE,
        category: String = "Food", direction: Dir = Dir.DEBIT,
        raw: String = "Rs.250.00 debited from A/c XX1234 on 10-03-26 to ZOMATO.", source: String = "AD-HDFCBK",
    ) = Row(id, "2026-03-10", 25_000L, direction, counterparty, ref, raw, source, "HDFC 1234", kind, category)

    // ---- pages over Home ----

    @Test fun pagesOpenAndCloseNewestFirst() {
        var saved = ""
        assertNull(PageStack.top(saved))
        saved = PageStack.push(saved, Page.Card("HDFC CC 9065"))
        saved = PageStack.push(saved, Page.Payee("Zomato"))
        assertEquals(Page.Payee("Zomato"), PageStack.top(saved))
        saved = PageStack.pop(saved)!!
        assertEquals(Page.Card("HDFC CC 9065"), PageStack.top(saved))
        saved = PageStack.pop(saved)!!
        assertNull(PageStack.top(saved))
        // Nothing open: Back leaves Home instead.
        assertNull(PageStack.pop(saved))
    }

    @Test fun everyPageComesBackFromItsRoute() {
        val pages = listOf(Page.Card("SBI 5997"), Page.Payee("Big Bazaar"), Page.Income("Salary"), Page.Category("Food"),
            Page.Event("Goa trip"), Page.Fixed)
        pages.forEach { assertEquals(it, Page.of(it.route)) }
        assertNull(Page.of("nothing:here"))
    }

    @Test fun aNameWithALineBreakStaysOnePage() {
        // The stack keeps one route per line: a name with a line break once became two broken pages.
        var saved = PageStack.push("", Page.Category("Food"))
        saved = PageStack.push(saved, Page.Payee("Chai\nWorld"))
        assertEquals(Page.Payee("Chai World"), PageStack.top(saved))
        assertEquals(Page.Category("Food"), PageStack.top(PageStack.pop(saved)!!))
    }

    // ---- duplicates, fixed plan, splits ----

    @Test fun theDuplicateThatSaysLessIsHidden() {
        val full = row(id = "a", counterparty = "Zomato", ref = "629112345678")
        val bare = row(id = "b", counterparty = null, ref = null)
        assertEquals("b", AppLogic.duplicateToHide(full, bare).id)
        assertEquals("b", AppLogic.duplicateToHide(bare, full).id)
        // Equal: the second one goes.
        assertEquals("b", AppLogic.duplicateToHide(full, full.copy(id = "b")).id)
    }

    @Test fun aFixedTickTurnsOnThenOff() {
        val (on, isOn) = AppLogic.toggleFixedPaid(emptySet(), "rent", "2026-03")
        assertTrue(isOn)
        assertEquals(setOf("rent|2026-03"), on)
        val (off, stillOn) = AppLogic.toggleFixedPaid(on, "rent", "2026-03")
        assertFalse(stillOn)
        assertTrue(off.isEmpty())
        // Another month is its own tick.
        assertEquals(setOf("rent|2026-03", "rent|2026-04"), AppLogic.toggleFixedPaid(on, "rent", "2026-04").first)
    }

    @Test fun aFixedItemIsAddedOrReplacedById() {
        val rent = FixedItem("rent", "Rent", 25_000.0, 1, (1..12).toSet(), 5)
        val (plan, isNew) = AppLogic.withFixedItem(emptyList(), rent)
        assertTrue(isNew)
        val (changed, again) = AppLogic.withFixedItem(plan, rent.copy(amount = 27_000.0))
        assertFalse(again)
        assertEquals(listOf(27_000.0), changed.map { it.amount })
    }

    @Test fun splitSharesNameEachPersonAndDropNothingShares() {
        val parts = AppLogic.peopleSplitParts("Food", 400.0, listOf("Ravi" to 300.0, "Anu" to 0.0), "@")
        assertEquals(listOf(400.0 to "Food", 300.0 to "@Ravi"), parts)
        // Paid for everyone, nothing of your own: only the people's shares stay.
        assertEquals(listOf(500.0 to "@Ravi"), AppLogic.peopleSplitParts("Food", 0.0, listOf("Ravi" to 500.0), "@"))
    }

    // ---- categories and counting ----

    @Test fun aDeletedCategorysPaymentsTakeTheTypeOfWhereTheyGo() {
        val income = listOf("Salary", "Interest")
        assertEquals(Kind.INVEST, AppLogic.kindForCategory("Investment", income))
        assertEquals(Kind.INCOME, AppLogic.kindForCategory("Salary", income))
        assertEquals(Kind.EXPENSE, AppLogic.kindForCategory("Shopping", income))
    }

    @Test fun anOldSwitchedOffPaymentIsCountedAgainAsWhatItWas() {
        val ignored = row(kind = Kind.IGNORE, category = "Food")
        assertEquals(Kind.EXPENSE to "Food", AppLogic.recountAs(ignored, true, Kind.IGNORE.key))
        assertEquals(Kind.INCOME to "Unknown", AppLogic.recountAs(ignored.copy(direction = Dir.CREDIT, category = "Ignore"), true, Kind.IGNORE.key))
        // Switching off, a payment that wasn't ignored, or one Zelu ignored by itself: nothing to change.
        assertNull(AppLogic.recountAs(ignored, false, Kind.IGNORE.key))
        assertNull(AppLogic.recountAs(row(), true, Kind.IGNORE.key))
        assertNull(AppLogic.recountAs(ignored, true, null))
    }

    @Test fun movingPaymentsTeachesThePayeeOrTheMessageShape() {
        assertEquals(AppLogic.Learn.Payee("Zomato"), AppLogic.learnFrom(row(), Kind.EXPENSE, remember = true))
        val nameless = row(counterparty = null)
        val learn = AppLogic.learnFrom(nameless, Kind.EXPENSE, remember = true)
        assertTrue(learn is AppLogic.Learn.Shape)
        assertEquals(MessageShape.key(nameless.raw, nameless.source), (learn as AppLogic.Learn.Shape).key)
        // Not remembered, or moved to income / ignore: nothing is learned.
        assertNull(AppLogic.learnFrom(row(), Kind.EXPENSE, remember = false))
        assertNull(AppLogic.learnFrom(row(), Kind.INCOME, remember = true))
        assertNull(AppLogic.learnFrom(row(), Kind.IGNORE, remember = true))
    }

    @Test fun similarMessagesAreOtherWholePaymentsOfTheSameShape() {
        val a = row(id = "a", counterparty = null)
        val b = row(id = "b", counterparty = null, raw = "Rs.90.00 debited from A/c XX1234 on 11-03-26 to ZOMATO.")
        val part = b.copy(id = "b#1")
        val other = row(id = "c", counterparty = null, raw = "Rs.5,000.00 credited to A/c XX1234 on 11-03-26 by NEFT from ACME.", direction = Dir.CREDIT)
        val rows = listOf(a, b, part, other)
        val shape = AppLogic.shapeOf(rows, "a")!!
        assertEquals(listOf("b"), AppLogic.similarTo(rows, "a", shape).map { it.id })
        // A payment with a payee name is matched by its payee, not its shape.
        assertNull(AppLogic.shapeOf(listOf(row(id = "n")), "n"))
    }

    @Test fun anEventRenameNeedsANewName() {
        assertEquals("Goa 2026", AppLogic.eventRename("Goa", "  Goa 2026 "))
        assertNull(AppLogic.eventRename("Goa", "Goa"))
        assertNull(AppLogic.eventRename("Goa", "   "))
    }

    // ---- reading the inbox ----

    @Test fun aNewParserReadsEverythingAgain() {
        assertTrue(AppLogic.readsEverything(full = false, dataVersion = 89, parserVersion = 90))
        assertTrue(AppLogic.readsEverything(full = true, dataVersion = 90, parserVersion = 90))
        assertFalse(AppLogic.readsEverything(full = false, dataVersion = 90, parserVersion = 90))
        assertEquals(20_000, AppLogic.readDepth(everything = true, depth = 5000))
        assertEquals(5000, AppLogic.readDepth(everything = false, depth = 5000))
    }

    @Test fun aQuickReadStartsTwoDaysBeforeTheLastOne() {
        val last = 1_773_556_200_000L
        assertEquals(last - 2 * 86_400_000L, AppLogic.quickReadFrom(quick = true, everything = false, lastRead = last))
        // Never read yet, a full read, or not a quick one: the whole inbox.
        assertNull(AppLogic.quickReadFrom(quick = true, everything = false, lastRead = 0L))
        assertNull(AppLogic.quickReadFrom(quick = true, everything = true, lastRead = last))
        assertNull(AppLogic.quickReadFrom(quick = false, everything = false, lastRead = last))
    }

    @Test fun theNoteAfterAReadSaysWhatItFound() {
        assertEquals("Read everything again", AppLogic.readMessage(full = true, added = 3))
        assertEquals("Nothing new in your messages", AppLogic.readMessage(full = false, added = 0))
        assertEquals("1 new payment found", AppLogic.readMessage(full = false, added = 1))
        assertEquals("4 new payments found", AppLogic.readMessage(full = false, added = 4))
    }
}
