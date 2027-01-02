package com.koolicream.zelu

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

// The People pages' sums: balances, what came back, the nudge, groups and the line on Bills. Made-up names; account numbers are zeros.
class PeopleBookTest {
    private val today = "2027-01-02"
    private var n = 0
    private fun pay(id: String, date: String, shop: String, amount: Double, ms: Long = 0) =
        Row(id, date, paiseOf(amount), Dir.DEBIT, shop, null, "Rs.$amount debited from A/c XX0000", "sms", "Bank 0000", Kind.EXPENSE, "Food", ms)
    /** A payment split with people: your part keeps the shop; each person's part is money lent to them. */
    private fun split(base: String, date: String, shop: String, mine: Double, vararg shares: Pair<String, Double>): List<Row> {
        val whole = pay(base, date, shop, mine + shares.sumOf { it.second }, ms = (n++).toLong())
        return listOf(whole.copy(id = "$base#1", paise = paiseOf(mine))) + shares.mapIndexed { i, (who, a) ->
            whole.copy(id = "$base#${i + 2}", paise = paiseOf(a), kind = Kind.LENT, category = "Lent", counterparty = who) }
    }
    private fun borrowed(id: String, date: String, who: String, amount: Double) =
        Row(id, date, paiseOf(amount), Dir.CREDIT, who, null, "Rs.$amount credited to A/c XX0000", "sms", "Bank 0000", Kind.BORROWED, "Borrowed", 0)
    private fun e(key: String, a: Double, date: String, note: String? = null, group: String? = null, ms: Long = 0) = Storage.RepayEntry(key, a, date, ms, note, group)

    private val rows = split("pvr", "2026-12-04", "PVR Cinemas", 600.0, "Meera K" to 600.0) +
        split("toit", "2026-12-12", "Toit", 2400.0, "Meera K" to 1200.0) +
        split("blk", "2026-12-26", "Blinkit", 1800.0, "Meera K" to 1800.0) +
        split("cab", "2026-12-09", "Cab to airport", 850.0, "Rahul" to 850.0) +
        split("turf", "2026-11-08", "Cricket turf", 1200.0, "Karthik" to 600.0) +
        listOf(borrowed("in1", "2026-12-20", "Priya S", 2000.0))

    @Test fun balancesAndTheHead() {
        val b = peopleBook(rows, mapOf("meera k" to 1200.0, "karthik" to 600.0, "b:priya s" to 500.0),
            listOf(e("karthik", 600.0, "2026-11-14"), e("meera k", 1200.0, "2026-12-15", "UPI"), e("b:priya s", 500.0, "2026-12-27")), emptyMap(), emptyMap(), today)
        assertEquals(listOf("Meera K", "Rahul"), b.owe.map { it.name })
        assertEquals(2400.0, b.person("meera k")!!.net, 0.01)
        assertEquals(listOf("Priya S"), b.owed.map { it.name })
        assertEquals(-1500.0, b.person("priya s")!!.net, 0.01)
        assertEquals(listOf("Karthik"), b.settled.map { it.name })
        assertEquals(3250.0, b.toGet, 0.01); assertEquals(1500.0, b.toGive, 0.01); assertEquals(1750.0, b.net, 0.01)
        val m = b.person("meera k")!!
        assertEquals(1200.0, m.repaid, 0.01); assertEquals(3600.0, m.repaidOf, 0.01)
    }

    @Test fun linesAreNewestFirstWithTheShopAndTheNote() {
        val b = peopleBook(rows, mapOf("meera k" to 1200.0), listOf(e("meera k", 1200.0, "2026-12-15", "UPI")), emptyMap(), emptyMap(), today)
        val m = b.person("meera k")!!
        assertEquals(listOf("Blinkit", "Paid back", "Toit", "PVR Cinemas"), m.lines.map { it.title })
        val toit = m.lines.first { it.title == "Toit" }
        assertEquals(1200.0, toit.amount, 0.01); assertEquals(3600.0, toit.whole, 0.01)
        assertEquals("UPI", m.lines.first { it.kind == PeopleKind.BACK_IN }.note)
        assertEquals("2026-12-26", m.lastDate)
    }

    @Test fun undoTakesBackTheNewestRepayment() {
        val log = listOf(e("meera k", 1200.0, "2026-12-15"), e("meera k", 1000.0, today, "Cash"), e("meera k", -1000.0, today))
        val live = standingRepays(log, 1200.0)
        assertEquals(1, live.size); assertEquals(1200.0, live[0].amount, 0.01)
        // A total lowered by hand takes a part of the newest one.
        assertEquals(listOf(1200.0, 300.0), standingRepays(listOf(e("k", 1200.0, "2026-12-15"), e("k", 1000.0, today)), 1500.0).map { it.amount })
    }

    @Test fun whatCameBackBeforeTheLogIsOneEarlierLine() {
        val b = peopleBook(rows, mapOf("meera k" to 1500.0), listOf(e("meera k", 1000.0, "2026-12-15")), emptyMap(), emptyMap(), today)
        val backs = b.person("meera k")!!.lines.filter { it.kind == PeopleKind.BACK_IN }
        assertEquals(listOf(1000.0, 500.0), backs.map { it.amount })
        assertNull(backs.last().date)
    }

    @Test fun theNudgeGoesToTheLongestWaitOverThreeWeeksWithNothingBack() {
        val b = peopleBook(rows, mapOf("meera k" to 1200.0, "karthik" to 600.0), listOf(e("meera k", 1200.0, "2026-12-15")), emptyMap(), emptyMap(), today)
        // Meera paid something back and Karthik is square; Rahul's first share is 24 days old.
        assertEquals("rahul" to 24, b.nudge)
        val fresh = peopleBook(split("x", "2026-12-20", "Shop", 100.0, "Asha" to 100.0), emptyMap(), emptyList(), emptyMap(), emptyMap(), today)
        assertNull(fresh.nudge)
    }

    @Test fun aGroupSettlesItsOwnSharesFirst() {
        val goa = split("stay", "2026-12-18", "Casa Anjuna", 1900.0, "Rahul" to 1900.0, "Arjun" to 1900.0, "Meera K" to 1900.0) +
            split("ferry", "2026-12-20", "Ferry", 400.0, "Rahul" to 400.0, "Arjun" to 400.0, "Meera K" to 400.0)
        val groupOf = mapOf("stay" to "Goa trip", "ferry" to "Goa trip")
        val groups = mapOf("Goa trip" to listOf("Rahul", "Arjun", "Meera K"))
        // Rahul's cab share (9 Dec) is older than the trip, but the ₹800 was settled from the group.
        val all = rows + goa
        val b = peopleBook(all, mapOf("rahul" to 800.0), listOf(e("rahul", 800.0, "2026-12-28", group = "Goa trip", ms = 5)), groups, groupOf, today)
        val g = b.group("Goa trip")!!
        assertEquals(1500.0, g.flows.first { it.key == "rahul" }.amount, 0.01)
        assertEquals(2300.0, g.flows.first { it.key == "arjun" }.amount, 0.01)
        assertEquals(9200.0, g.total, 0.01); assertEquals(2300.0, g.share!!, 0.01)
        assertEquals(9200.0 - 800.0, g.paid.first().second, 0.01)
        assertTrue(g.lines.any { it.kind == PeopleKind.BACK_IN && it.title == "Rahul paid you back" && it.amount == 800.0 })
        assertEquals(1500.0 + 2300.0 + 2300.0, g.net, 0.01)
        // The person page shows one line for the group.
        assertEquals(1, b.person("rahul")!!.lines.count { it.kind == PeopleKind.GROUP })
        assertEquals(850.0 + 2300.0 - 800.0, b.person("rahul")!!.net, 0.01)
    }

    @Test fun aSquareGroupHasNoFlowsAndUnequalSharesHaveNoEachLine() {
        val flat = split("elec", "2026-11-28", "Electricity", 900.0, "Sneha R" to 900.0, "Priya S" to 600.0)
        val b = peopleBook(flat, mapOf("sneha r" to 900.0, "priya s" to 600.0), emptyList(), mapOf("Flat 302" to listOf("Sneha R", "Priya S")), mapOf("elec" to "Flat 302"), today)
        val g = b.group("Flat 302")!!
        assertTrue(g.flows.isEmpty()); assertEquals(0.0, g.net, 0.01)
        assertNull(g.share)
        assertEquals(listOf("Sneha R", "Priya S"), g.square)
    }

    @Test fun billsLineNamesTheLargestOpenBalance() {
        val b = peopleBook(rows, mapOf("meera k" to 1200.0), emptyList(), emptyMap(), emptyMap(), today)
        val l = peopleOnBills(b)!!
        assertEquals("Meera K", l.name); assertEquals(2400.0, l.amount, 0.01); assertTrue(l.owesYou); assertEquals(3, l.more)
        assertNull(peopleOnBills(peopleBook(emptyList(), emptyMap(), emptyList(), emptyMap(), emptyMap(), today)))
        assertTrue(peopleBook(emptyList(), emptyMap(), emptyList(), emptyMap(), emptyMap(), today).empty)
        assertFalse(b.empty)
    }
}
