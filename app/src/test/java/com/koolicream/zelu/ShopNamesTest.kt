package com.koolicream.zelu

import org.junit.Assert.assertEquals
import org.junit.Test

// Shop names from the bug list that were filed under the wrong category or none: a word inside the name ("auto",
// "metro", "kitchen", "zoom", "seva", "pg", "lab") must not win over what the shop plainly is.
class ShopNamesTest {
    private fun cat(name: String): String {
        val raw = "Rs.500.00 debited from A/c XX5997 on 28-12-26 to $name. Ref 636200009999"
        return Classifier.classify(Txn("t", "2026-12-28", 50000, Dir.DEBIT, name, null, raw, "AX-HDFCBK-S", "HDFC 5997", 0L), emptyList()).category
    }

    @Test fun typeWordsWin() {
        val want = mapOf(
            "AUTO CAD CLASSES" to "Education", "LAB GROWN DIAMONDS" to "Shopping", "SEVA SADAN SCHOOL" to "Education",
            "SEVA MEDICALS" to "Health", "METRO CASH AND CARRY" to "Groceries", "ZOOM CAR" to "Travel", "AMAZON PRIME VIDEO" to "Entertainment",
            "ARENA ANIMATION" to "Education", "KITCHEN APPLIANCES" to "Shopping", "PROTON THERAPY CENTRE" to "Health",
        )
        val got = want.keys.associateWith { cat(it) }
        assertEquals(want, got)
    }

    @Test fun firstWordsThatAreNotTheApp() {
        val wrong = listOf("PG ELECTROPLAST", "NOTION PRESS", "SLACK LINE").map { it to cat(it) }.filter { it.second == "Rent" || it.second == "Subscriptions" }
        assertEquals(emptyList<Pair<String, String>>(), wrong)
    }

    @Test fun commonPlacesGetACategory() {
        val want = mapOf(
            "COOKIE MAN" to "Food", "EGGETARIAN" to "Food", "JOSHI VADEWALE" to "Food", "CHITALE BANDHU" to "Food", "CREAM CENTRE" to "Food",
            "BEER BAR" to "Food", "RELIANCE ENERGY" to "Bills", "MNGL" to "Bills", "WATER TANKER" to "Bills", "MILKMAN" to "Groceries",
            "PMPML" to "Travel", "IDEAL BOOK DEPOT" to "Education", "KIDS ZEE" to "Education", "BABY CARE STORE" to "Shopping",
            "SPARE PARTS" to "Shopping", "PURPLLE" to "Personal care", "WINE SHOP" to "Shopping", "TINDER" to "Subscriptions",
            "HINGE HEALTH" to "Health", "SAFEGOLD" to "Investment", "CARTOON NETWORK" to "Entertainment", "AKSHAYA PATRA" to "Donation",
        )
        val got = want.keys.associateWith { cat(it) }
        val wrong = want.filter { (k, v) -> got[k] != v }.map { (k, v) -> "$k: want $v got ${got[k]}" }
        assertEquals(emptyList<String>(), wrong)
    }
}
