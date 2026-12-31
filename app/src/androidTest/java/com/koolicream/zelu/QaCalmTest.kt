package com.koolicream.zelu

import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Test
import org.junit.runner.RunWith

// The calmer top bar and the plain month arrows, on every tab and in every look, pressed with a real finger.
@RunWith(AndroidJUnit4::class)
class QaCalmTest {
    @Test fun calm() {
        val k = QaKit(InstrumentationRegistry.getArguments().getString("v") ?: "calm"); k.png = true
        val tabs = listOf(Tab.LEDGER to "home", Tab.PAYEES to "payments", Tab.SPEND to "insights", Tab.DUES to "bills")
        fun open(skin: Skin, dark: Boolean, back: Int = 0) { k.prefs("zelu_theme").edit().putString("colours", skin.label).putBoolean("dark", dark).commit(); PayNav.clear(); BillsUi.off = 0; k.launch(); k.settle(2500)
            k.ui { k.s.showOnHome(if (back == 0) HomePeriod() else HomePeriod("m", back)) }; k.settle(1500) }
        fun go(t: Tab) { k.nav(t); if (t == Tab.SPEND) k.waitFor(15_000) { k.has("insights") }; k.settle(2200) }
        fun ok(what: String, good: Boolean) = k.log((if (good) "OK " else "FAILED ") + what)
        k.step("seed") { QaInsightsTest().seedFor(k) }
        for ((t, skin, dark) in listOf(Triple("flick_light", Skin.FLICKBOOK, false), Triple("flick_dark", Skin.FLICKBOOK, true), Triple("chit_light", Skin.CHIT_BOARD, false), Triple("chit_dark", Skin.CHIT_BOARD, true))) {
            k.step("now $t") { open(skin, dark); for ((tab, n) in tabs) { go(tab); k.shot("${n}_$t"); ok("no switch on the bar, $n", k.nodes().none { it.config.getOrNull(SemanticsProperties.ContentDescription)?.any { d -> d == "Dark theme" } == true }) } }
            k.step("past $t") { open(skin, dark, 1); for ((tab, n) in tabs.take(3)) { go(tab); k.shot("${n}_past_$t") } }
            k.step("menu $t") { open(skin, dark); k.tap("Menu"); k.settle(900); k.shot("menu_$t"); k.tapTagIn("dark-theme"); k.settle(300); k.picture("menu_turning_$t"); k.settle(1500)
                ok("dark is now ${ZTheme.dark}", ZTheme.dark == !dark && k.prefs("zelu_theme").getBoolean("dark", dark) == !dark); k.shot("menu_after_$t"); k.back(); k.settle(1200); k.picture("home_after_$t")
                k.scenario?.close(); k.scenario = null; k.launch(); k.settle(1500); ok("kept after a new start", ZTheme.dark == !dark) }
        }
        // The arrows: size, that they end inside the screen, and that a finger at their middle and near their edges turns the month.
        k.step("arrows") { open(Skin.FLICKBOOK, false); val W = k.app.resources.displayMetrics.widthPixels; val d = k.app.resources.displayMetrics.density
            for ((tab, n) in tabs) { open(Skin.FLICKBOOK, false, if (tab == Tab.DUES) 0 else 1); go(tab)
                fun arrow(right: Boolean) = k.nodes().filter { it.config.contains(SemanticsActions.OnClick) && it.size.width in (46 * d).toInt()..(50 * d).toInt() && it.positionOnScreen.x > W * 0.45f && it.positionOnScreen.y > 90 * d }
                    .filter { a -> a.config.getOrNull(SemanticsProperties.ContentDescription)?.any { w -> w.contains("month", true) || Regex("(January|February|March|April|May|June|July|August|September|October|November|December)").containsMatchIn(w) } == true }
                    .sortedBy { it.positionOnScreen.y }.take(2).sortedBy { it.positionOnScreen.x }.let { if (it.size < 2) null else it[if (right) 1 else 0] }
                fun state() = if (tab == Tab.DUES) "" + BillsUi.off else "" + k.s.homePeriod
                val l = arrow(false); val r = arrow(true); if (l == null || r == null) { ok("$n has two arrows", false); continue }
                k.log("ARROWS $n left ${l.positionOnScreen.x / d} right ends ${(r.positionOnScreen.x + r.size.width) / d} of ${W / d}, says ${k.words(l)} / ${k.words(r)}")
                ok("$n arrows inside the screen", r.positionOnScreen.x + r.size.width <= W + 1)
                val start = state()
                for ((name, fx) in listOf("middle" to 0.5f, "outer edge" to 0.9f)) {
                    arrow(true)!!.let { k.press(it.positionOnScreen.x + it.size.width * fx, it.positionOnScreen.y + it.size.height / 2f) }; k.settle(1800); val a = state(); ok("$n right arrow, $name: $start to $a", a != start)
                    arrow(false)!!.let { k.press(it.positionOnScreen.x + it.size.width * (1 - fx), it.positionOnScreen.y + it.size.height / 2f) }; k.settle(1800); ok("$n left arrow, $name: back to ${state()}", state() == start) }
            } }
        k.step("long amounts") { open(Skin.FLICKBOOK, false, 1); val c = k.app; val at = Dates.parse("2026-11-20").timeInMillis
            Storage.saveRows(c, listOf(Row("qa-long", "2026-11-20", paiseOf(1234567.0), Dir.DEBIT, "Builder", null, "Paid at 9:10 AM", "sms", "Your bank 0000", Kind.EXPENSE, "Shopping", at))); k.scenario?.close(); k.scenario = null; k.launch(); k.settle(1500); k.ui { k.s.showOnHome(HomePeriod("m", 1)) }
            for ((tab, n) in tabs.take(3)) { go(tab); k.shot("${n}_long") }; Storage.saveRows(c, Storage.loadRows(c).filter { it.id != "qa-long" }, replace = true) }
        k.log("END")
    }
    /** Presses what can be pressed inside the thing with this tag. */
    private fun QaKit.tapTagIn(tag: String) { val n = nodes().firstOrNull { it.config.getOrNull(SemanticsProperties.TestTag) == tag } ?: run { log("FAILED no tag $tag"); return }
        val p = n.positionOnScreen; press(p.x + n.size.width * 0.92f, p.y + n.size.height / 2f) }
}
