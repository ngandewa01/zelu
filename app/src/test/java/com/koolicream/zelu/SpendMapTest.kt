package com.koolicream.zelu

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

// The spending map on Insights: tiles sized by spend, every name readable, nothing overlapping.
class SpendMapTest {
    // The mock's own December, with the room each name and short amount needs in a small tile.
    private val december = listOf(
        MapItem("Groceries", 9081.0, 71f, 48f), MapItem("Shopping", 8955.0, 70f, 48f), MapItem("Food", 7357.0, 48f, 48f),
        MapItem("Health", 5360.0, 54f, 48f), MapItem("Transport", 4604.0, 70f, 48f), MapItem("Bills", 2032.0, 44f, 48f),
        MapItem("Family", 717.0, 53f, 48f), MapItem("Other", 644.0, 48f, 48f), MapItem("Not named", 3430.0, 76f, 48f, 54f, 62f),
    )

    /** Inside the map, 6 apart, the whole map covered, and nothing smaller than it may be. */
    private fun check(items: List<MapItem>, width: Float): MapLayout {
        val l = SpendMap.layout(items, width)
        assertEquals(items.map { it.key }.toSet(), l.tiles.map { it.key }.toSet())
        assertEquals(items.size, l.tiles.size)
        for (t in l.tiles) {
            assertTrue("${t.key} leaves the map: $t", t.x >= 2.9f && t.y >= 2.9f && t.x + t.w <= width - 2.9f && t.y + t.h <= l.height - 2.9f)
            val need = items.first { it.key == t.key }
            fun holds(w: Float, h: Float) = t.w >= minOf(w, width - 6f) - 0.1f && t.h >= h - 0.1f
            assertTrue("$t is smaller than ${need.minW} x ${need.minH} at $width", holds(need.minW, need.minH) || holds(need.tallW, need.tallH))
        }
        for (i in l.tiles.indices) for (j in 0 until i) {
            val a = l.tiles[i]; val b = l.tiles[j]
            val apart = a.x + a.w + 5.9f <= b.x || b.x + b.w + 5.9f <= a.x || a.y + a.h + 5.9f <= b.y || b.y + b.h + 5.9f <= a.y
            assertTrue("$a and $b overlap", apart)
        }
        val filled = l.tiles.sumOf { (it.w + 6.0) * (it.h + 6.0) }
        assertEquals(width.toDouble() * l.height, filled, width * l.height * 0.001)
        return l
    }

    @Test fun decemberAt360KeepsTheMocksBigTiles() {
        val l = check(december, 328f)
        assertEquals(302f, l.height, 0f)
        // To the pixel, from the mock drawn 360 wide.
        val mock = mapOf("Groceries" to listOf(3.0f, 3.0f, 134.3f, 146.1f), "Shopping" to listOf(3.0f, 155.1f, 134.3f, 143.9f),
            "Food" to listOf(143.3f, 3.0f, 102.6f, 153.1f), "Health" to listOf(251.9f, 3.0f, 73.1f, 153.1f))
        for ((k, m) in mock) { val t = l.tiles.first { it.key == k }
            assertEquals(m[0], t.x, 0.1f); assertEquals(m[1], t.y, 0.1f); assertEquals(m[2], t.w, 0.1f); assertEquals(m[3], t.h, 0.1f) }
    }

    @Test fun theSameAsTheMockWhenEveryTileIsReadable() {
        // The mock's Food opened into its shops: Hotel Sitara, Swiggy, Udupi Grand, Zomato, Anna Tea Stall.
        val shops = listOf(9000.0, 7000.0, 5000.0, 4000.0).mapIndexed { i, v -> MapItem("s$i", v, 60f, 48f) }
        val l = check(shops, 328f)
        val whole = 328.0 * 302.0 / 25000.0
        for (s in shops) { val t = l.tiles.first { it.key == s.key }; assertEquals(s.value * whole, (t.w + 6.0) * (t.h + 6.0), 40.0) }
    }

    @Test fun narrowAndWidePhones() { for (w in listOf(288f, 328f, 358f, 380f, 568f)) check(december, w) }

    @Test fun aDearerCategoryIsNeverDrawnSmaller() {
        for (w in listOf(288f, 328f, 380f)) {
            val l = check(december, w); val area = l.tiles.associate { it.key to it.w * it.h }
            for (a in december) for (b in december) if (a.value > b.value * 1.02)
                assertTrue("${a.key} is drawn smaller than ${b.key} at $w", area.getValue(a.key) >= area.getValue(b.key) * 0.9f)
        }
    }

    @Test fun oneCategoryFillsTheMap() {
        val t = check(listOf(MapItem("Food", 120.0, 50f, 48f)), 328f).tiles.single()
        assertEquals(322f, t.w, 0.1f); assertEquals(296f, t.h, 0.1f)
    }

    @Test fun nothingSpentDrawsNothing() = assertTrue(SpendMap.layout(listOf(MapItem("Food", 0.0, 50f, 48f)), 328f).tiles.isEmpty())

    @Test fun oneHugeCategoryLeavesTheRestReadable() {
        check(listOf(MapItem("Rent", 250000.0, 50f, 48f)) + (1..6).map { MapItem("c$it", 20.0 * it, 70f, 48f) }, 328f)
    }

    @Test fun twentyFiveCategoriesAllKeepTheirNames() {
        val r = Random(7)
        check((1..25).map { MapItem("c$it", 40000.0 / (it * it) + r.nextInt(50), 60f + r.nextInt(35), 48f) }, 328f)
    }

    @Test fun largeTextGrowsTheMapInsteadOfDroppingNames() {
        val big = december.map { MapItem(it.key, it.value, it.minW * 2, it.minH * 2, it.tallW * 2, it.tallH * 2) }
        assertTrue(check(big, 328f).height > 302f)
        assertTrue(SpendMap.layout(december.map { MapItem(it.key, it.value, 400f, 90f) }, 288f).tiles.size == 9)
    }

    @Test fun anyMonthIsReadable() {
        val r = Random(42)
        repeat(300) {
            val n = 1 + r.nextInt(16)
            check((1..n).map { MapItem("c$it", Math.exp(r.nextDouble() * 9 + 2), 44f + r.nextInt(46), 46f + r.nextInt(8)) }.sortedByDescending { it.value }, listOf(288f, 328f, 380f)[r.nextInt(3)])
        }
    }

    @Test fun theSameMonthAlwaysLooksTheSame() =
        assertEquals(SpendMap.layout(december, 328f).tiles, SpendMap.layout(december, 328f).tiles)

    /** Typed by hand: Health is a big tile in the mock, and stays one when the two smallest just fit under it. */
    @Test fun aBigTileStaysBig() {
        val hand = listOf(MapItem("Bills", 1700.0, 60f, 48f), MapItem("Food", 680.0, 48f, 48f), MapItem("Health", 420.0, 53f, 48f), MapItem("Groceries", 160.0, 67f, 48f), MapItem("Transport", 140.0, 65f, 48f))
        val health = SpendMap.layout(hand, 328f).tiles.first { it.key == "Health" }
        assertTrue(health.w >= SpendMap.BIG_W && health.h >= SpendMap.BIG_H)
    }
}
