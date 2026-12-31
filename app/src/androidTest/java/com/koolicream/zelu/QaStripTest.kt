package com.koolicream.zelu

import androidx.compose.ui.graphics.toArgb
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Test
import org.junit.runner.RunWith

// The strip behind the clock (and the one at the bottom) after everything that opens over Home has closed again: is it the page's colour, and can the clock be read?
@RunWith(AndroidJUnit4::class)
class QaStripTest {
    private val v = InstrumentationRegistry.getArguments().getString("v") ?: "strip"

    private val changes = InstrumentationRegistry.getArguments().getString("part") == "changes"

    @Test fun strip() {
        val k = QaKit(v); k.png = true; val d = k.app.resources.displayMetrics.density; var bad = 0; var seen = 0
        fun hex(c: Int) = String.format("%06X", c and 0xFFFFFF)
        fun part(x: Int): Double { val v1 = x / 255.0; return if (v1 <= 0.03928) { v1 / 12.92 } else { Math.pow((v1 + 0.055) / 1.055, 2.4) } }
        fun lum(c: Int): Double = 0.2126 * part((c shr 16) and 255) + 0.7152 * part((c shr 8) and 255) + 0.0722 * part(c and 255)
        fun far(a: Int, b: Int): Int = listOf(16, 8, 0).maxOf { Math.abs(((a shr it) and 255) - ((b shr it) and 255)) }
        fun now(): MainActivity? { var a: MainActivity? = null; k.inst.runOnMainSync { a = androidx.test.runner.lifecycle.ActivityLifecycleMonitorRegistry.getInstance().getActivitiesInStage(androidx.test.runner.lifecycle.Stage.RESUMED).filterIsInstance<MainActivity>().firstOrNull() }; return a }
        fun look(at: String) {
            for (wait in listOf(300L, 1800L)) { Thread.sleep(wait); val b = k.inst.uiAutomation.takeScreenshot()?.copy(android.graphics.Bitmap.Config.ARGB_8888, false) ?: return
                val h = ViewCompat.getRootWindowInsets(k.act!!.window.decorView)?.getInsetsIgnoringVisibility(WindowInsetsCompat.Type.statusBars())?.top ?: (24 * d).toInt()
                val page = ZColor.Paper.toArgb(); val y = h / 2
                val strip = listOf(0.42f, 0.46f, 0.54f, 0.58f).map { b.getPixel((b.width * it).toInt(), y) }.groupingBy { it }.eachCount().maxBy { it.value }.key; val under = b.getPixel((3 * d).toInt(), h + (3 * d).toInt()); val foot = b.getPixel((3 * d).toInt(), b.height - (4 * d).toInt())
                var most = 1.0; for (x in (b.width * 0.03f).toInt()..(b.width * 0.16f).toInt() step 1) for (yy in h / 4..h * 3 / 4 step 2) { val a = lum(b.getPixel(x, yy)); val s = lum(strip); most = maxOf(most, (maxOf(a, s) + 0.05) / (minOf(a, s) + 0.05)) }
                val open = k.s.addNew || k.nodes().any { k.words(it).let { w -> w == "Leave Zelu?" || w == "Discard this payment?" } }   // a sheet dims the strip with the page
                val wrong = if (open) far(strip, under) > 3 || most < (if (at.endsWith("question open")) 4.5 else 3.0) else far(strip, page) > 3 || most < 4.5 || far(foot, page) > 3; seen++; if (wrong) bad++
                k.log((if (wrong) "BAD " else "ok ") + "$at +$wait strip ${hex(strip)} page ${hex(page)} under ${hex(under)} foot ${hex(foot)} clock contrast ${"%.1f".format(most)}")
                if (wrong) k.picture("bad_" + at.replace(" ", "_") + "_$wait") } }
        k.step("seed") { QaHomeTest().seedFor(k) }
        for ((t, skin, dark) in listOf(Triple("flick_dark", Skin.FLICKBOOK, true), Triple("flick_light", Skin.FLICKBOOK, false), Triple("chit_dark", Skin.CHIT_BOARD, true), Triple("chit_light", Skin.CHIT_BOARD, false))) {
            fun st(n: String, f: () -> Unit) = k.step("$t $n") { f(); k.nav(Tab.LEDGER); look("$t $n") }
            // Each change of the phone alone, on Zelu just opened: its own dark mode, text size, display size and language. Then every tab.
            if (changes) { fun change(n: String, on: String, off: String) = k.step("$t change $n") { k.prefs("zelu_theme").edit().putString("colours", skin.label).putBoolean("dark", dark).commit(); k.launch(); k.settle(2500); look("$t before $n"); val was = System.identityHashCode(k.act)
                    k.sh(on); k.settle(3500); now()?.let { k.act = it }; k.log("made anew " + (System.identityHashCode(k.act) != was)); look("$t after $n")
                    for (x in listOf(Tab.PAYEES, Tab.SPEND, Tab.DUES, Tab.LEDGER)) { k.nav(x); k.settle(900); look("$t after $n on ${x.key}") }
                    k.tapTag("add-transaction"); k.settle(1000); k.back(); k.settle(700); look("$t after $n add closed"); k.sh(off); k.settle(3500); now()?.let { k.act = it }; look("$t after $n undone") }
                change("dark", "cmd uimode night yes", "cmd uimode night no"); change("text", "settings put system font_scale 1.3", "settings put system font_scale 1.0"); change("display", "wm density 440", "wm density 480")
                if (android.os.Build.VERSION.SDK_INT >= 33) change("language", "cmd locale set-app-locales ${k.app.packageName} --locales hi-IN", "cmd locale set-app-locales ${k.app.packageName} --locales en-IN"); continue }
            k.step("$t start") { PayNav.clear(); k.prefs("zelu_theme").edit().putString("colours", skin.label).putBoolean("dark", dark).commit(); k.launch(); k.settle(2500); look("$t start"); k.picture("start_$t") }
            st("add closed") { k.tapTag("add-transaction"); k.settle(1000); k.tap("Close"); k.settle(500) }
            st("add back") { k.tapTag("add-transaction"); k.settle(1000); k.back(); k.settle(500) }
            st("add typed and back") { k.tapTag("add-transaction"); k.settle(1000); k.touchTag("add-note"); k.settle(2200); k.picture("typing_$t"); k.back(); k.settle(900); look("$t keyboard put away"); k.back(); k.settle(700) }
            st("add closed with keyboard") { k.tapTag("add-transaction"); k.settle(1000); k.touchTag("add-note"); k.settle(2200); k.tap("Close"); k.settle(900) }
            st("add saved with keyboard") { k.tapTag("add-transaction"); k.settle(1000); k.tap("5"); k.touchTag("add-note"); k.settle(2200); k.tap("Save payment"); k.settle(1800) }
            st("add discarded") { k.tapTag("add-transaction"); k.settle(1000); k.tap("5"); k.tap("Close"); k.settle(700); look("$t question open"); k.tap("Discard"); k.settle(900) }
            st("menu") { k.tap("Menu"); k.settle(900); k.back(); k.settle(500) }
            st("menu closed") { k.tap("Menu"); k.settle(900); k.tap("Close"); k.settle(500) }
            st("period") { k.tapTag("home-period"); k.settle(900); k.back(); k.settle(500) }
            st("period picked") { k.tapTag("home-period"); k.settle(900); k.tap("Last month"); k.settle(900); k.ui { k.s.showOnHome(HomePeriod()) } }
            st("safe sheet") { k.tapTag("home-safe"); k.settle(900); k.tap("Got it"); k.settle(500) }
            st("bank page") { k.ui { k.s.open(Page.Account(k.s.balances.keys.first())) }; k.settle(1500); k.picture("bankpage_$t"); k.back(); k.settle(700) }
            st("payment page") { if (k.tap("DMart")) { k.settle(1500); k.back(); k.settle(700) } }
            st("theme there and back") { k.tap("Dark theme"); k.settle(1500); look("$t other side"); k.tap("Dark theme"); k.settle(1500) }
            st("tabs") { for (x in listOf(Tab.PAYEES, Tab.SPEND, Tab.DUES)) { k.nav(x); k.settle(700); look("$t tab ${x.key}") } }
            st("payments search") { k.nav(Tab.PAYEES); k.settle(700); if (k.nodes().any { k.words(it).startsWith("Search") }) { k.tap("Search"); k.settle(2000); k.back(); k.settle(900); look("$t search back") } }
            // The phone makes the screen again: by hand, when the phone itself turns dark or light, and for another text size.
            fun again() { k.settle(3500); now()?.let { k.act = it } }
            st("made again") { k.scenario!!.recreate(); again() }
            st("made again then typed") { k.tapTag("add-transaction"); k.settle(1000); k.touchTag("add-note"); k.settle(2200); k.back(); k.settle(900); k.back(); k.settle(700) }
            st("made again menu") { k.tap("Menu"); k.settle(900); k.tap("Close"); k.settle(500) }
            for (m in listOf("yes", "no")) st("phone dark $m") { k.sh("cmd uimode night $m"); again() }
            st("made again theme") { k.tap("Dark theme"); k.settle(1500); look("$t again other side"); k.tap("Dark theme"); k.settle(1500) }
            st("text size") { k.sh("settings put system font_scale 1.15"); again(); look("$t text larger"); k.sh("settings put system font_scale 1.0"); again() }
            // The phone throws the screen away behind another app, as when it runs short of memory, and restores it.
            st("restored") { k.sh("settings put global always_finish_activities 1"); k.sh("input keyevent 3"); k.settle(2500); k.sh("am start -a android.intent.action.MAIN -c android.intent.category.LAUNCHER -n ${k.app.packageName}/com.koolicream.zelu.MainActivity"); k.settle(2500); again(); k.sh("settings put global always_finish_activities 0") }
            st("home button") { k.sh("input keyevent 3"); k.settle(1500); k.sh("am start -a android.intent.action.MAIN -c android.intent.category.LAUNCHER -n ${k.app.packageName}/com.koolicream.zelu.MainActivity"); k.settle(2500); again() }
        }
        k.log("STRIPS seen $seen bad $bad"); k.log("END")
    }
}
