package com.koolicream.zelu

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

// A payment split into categories: the parts always add up to it, each is a line of its own, and every total counts each in its category.
class SplitCatsTest {
    private val today = "2026-12-20"
    private fun row(id: String, amount: Double, cat: String, who: String = "DMart", kind: Kind = Kind.EXPENSE, date: String = today) =
        Row(id, date, paiseOf(amount), if (kind == Kind.INCOME) Dir.CREDIT else Dir.DEBIT, who, null, "Rs.$amount debited from A/c XX0000", "HDFCBK", "Bank 0000", kind, cat, 0)
    /** The rows Storage makes of a split payment: x#1, x#2, ... in the order saved. */
    private fun split(id: String, vararg parts: Pair<String, Double>) = parts.mapIndexed { n, (c, a) -> row("$id#${n + 1}", a, c) }

    @Test fun theFirstPartTakesWhatTheOthersLeave() {
        assertEquals(listOf("Groceries" to 30000L, "Home" to 20000L), catParts(50000, "Groceries", listOf("Home" to 20000L)))
        assertEquals(30000L, catRest(50000, listOf(20000L)))
        assertNull("the others take it all", catParts(50000, "Groceries", listOf("Home" to 50000L)))
        assertNull(catRest(50000, listOf(60000L)))
        assertNull("an empty part", catParts(50000, "Groceries", listOf("Home" to 0L)))
        assertNull("nothing to split into", catParts(50000, "Groceries", emptyList()))
    }

    @Test fun theSameCategoryTwiceIsOnePart() {
        assertEquals(listOf("Food" to 30000L, "Home" to 20000L), catParts(50000, "Food", listOf("Home" to 15000L, "Home" to 5000L)))
        assertNull("one category is no split", catParts(50000, "Food", listOf("Food" to 10000L)))
    }

    @Test fun thePartsAlwaysAddUpToThePayment() {
        for (others in listOf(listOf(1L), listOf(12345L, 6789L), listOf(49999L))) {
            val parts = catParts(50000, "Food", others.mapIndexed { n, p -> "C$n" to p })!!
            assertEquals(50000L, parts.sumOf { it.second })
        }
    }

    @Test fun eachPartIsALineInItsOwnCategoryThatKnowsTheWhole() {
        val rows = split("dm", "Groceries" to 1200.0, "Home" to 800.0) + row("sw", 300.0, "Food", "Swiggy")
        val items = payItems(rows, PayFacts())
        val parts = items.filter { it.baseId == "dm" }
        assertEquals(2, parts.size)
        assertTrue(parts.all { it.tag == PayTag.PART && it.partOf == 200000L })
        assertEquals(listOf("Part of ₹2,000"), parts.map { payTagWords(it) }.distinct())
        assertEquals(230000L, payTotals(items).spent)
        assertEquals(listOf("Groceries", "Home", "Food"), payChips(items))
        assertEquals(0L, items.first { it.id == "sw" }.partOf)
    }

    @Test fun totalsAndInsightsCountEachPartInItsCategory() {
        val rows = split("dm", "Groceries" to 1200.0, "Home" to 800.0)
        val month = MonthCycle.monthOf(today)
        val byCat = Analytics.categoryTotals(rows, month, "All")
        assertEquals(1200.0, byCat["Groceries"]!!, 0.001); assertEquals(800.0, byCat["Home"]!!, 0.001)
        val ins = InsightsData.totals(rows, Span("2026-12-01", "2026-12-31"))
        assertEquals(1200.0, ins["Groceries"]!!, 0.001); assertEquals(800.0, ins["Home"]!!, 0.001)
    }

    @Test fun aSplitWithPeopleIsNotASplitIntoCategories() {
        val rows = listOf(row("x#1", 600.0, "Food"), row("x#2", 600.0, "Lent", "Meera", Kind.LENT))
        assertTrue(catPartsOf(rows, "x").isEmpty())
        assertEquals(0L, payItems(rows, PayFacts()).single().partOf)
        assertEquals(listOf("Groceries" to 120000L, "Home" to 80000L), catPartsOf(split("dm", "Groceries" to 1200.0, "Home" to 800.0).reversed(), "dm"))
    }

    @Test fun theListShowsTheSplitAtOnceAndTheWholeWhenItGoes() {
        val whole = row("dm", 2000.0, "Groceries")
        val item = payItems(listOf(whole), PayFacts()).single()
        val now = nowCatSplit(listOf(row("a", 10.0, "Food"), whole, row("b", 20.0, "Food")), item, listOf("Groceries" to 120000L, "Home" to 80000L))
        assertEquals(listOf("a", "dm#1", "dm#2", "b"), now.map { it.id })
        assertEquals(listOf("Groceries", "Home"), now.filter { it.id.startsWith("dm") }.map { it.category })
        val part = payItems(now, PayFacts()).first { it.id == "dm#2" }
        val back = wholeItem(part, now)
        assertEquals("dm", back.id); assertEquals(200000L, back.paise); assertEquals("Groceries", back.category)
        val again = nowCatSplit(now, back, emptyList())
        assertEquals(listOf("a", "dm", "b"), again.map { it.id }); assertEquals(200000L, again[1].paise); assertEquals("Groceries", again[1].category)
    }

    @Test fun newPartsAreOfferedFromWhatIsUsuallyBought() {
        val rows = listOf(row("1", 10.0, "Food"), row("2", 10.0, "Food"), row("3", 10.0, "Travel"), row("4", 10.0, "Unknown"))
        val offer = catsToOffer(rows, listOf("Travel"), today)
        assertEquals("Food", offer.first()); assertTrue("Travel" !in offer && "Unknown" !in offer)
    }
}
