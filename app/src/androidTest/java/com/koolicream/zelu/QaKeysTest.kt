package com.koolicream.zelu

import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Test
import org.junit.runner.RunWith

// The Add sheet and "Add a bank" with the phone's own keyboard up: where everything stands, and whether a finger can reach it.
@RunWith(AndroidJUnit4::class)
class QaKeysTest {
    private val v = InstrumentationRegistry.getArguments().getString("v") ?: "keys"

    private val bank = InstrumentationRegistry.getArguments().getString("mode") == "hand"   // only without bank SMS is there a card to add a bank

    @Test fun keys() {
        val k = QaKit(v); k.png = true; k.skipIntro = bank
        val d = k.app.resources.displayMetrics.density; val high = android.graphics.Point().also { @Suppress("DEPRECATION") (k.app.getSystemService(android.content.Context.WINDOW_SERVICE) as android.view.WindowManager).defaultDisplay.getRealSize(it) }.y
        fun clock() = ViewCompat.getRootWindowInsets(k.act!!.window.decorView)?.getInsets(WindowInsetsCompat.Type.statusBars())?.top ?: 0
        /** How high the keyboard is, told by the window on top. */
        fun high1(): Int { var h = 0; k.onUi { for (r in listOf(k.act!!.window.decorView) + (if (android.os.Build.VERSION.SDK_INT >= 29) android.view.inspector.WindowInspector.getGlobalWindowViews() else emptyList()))
            h = maxOf(h, ViewCompat.getRootWindowInsets(r)?.getInsets(WindowInsetsCompat.Type.ime())?.bottom ?: 0) }; return h }
        fun shown() = high1() > 0
        fun ime() = high - high1()
        fun node(w: String) = k.nodes().filter { n -> val c = n.config; c.getOrNull(SemanticsProperties.TestTag) == w || c.getOrNull(SemanticsProperties.ContentDescription)?.any { it == w } == true || c.getOrNull(SemanticsProperties.Text)?.any { it.text == w } == true }.lastOrNull()
        fun where(at: String, vararg w: String) { val top = if (shown()) ime() else 0
            k.log("$at keyboard ${shown()} its top ${(top / d).toInt()} clock ${(clock() / d).toInt()} screen ${(high / d).toInt()}")
            for (x in w) { val n = node(x); if (n == null) { k.log("  $x: not there"); continue }
                val y0 = n.positionOnScreen.y; val y1 = y0 + n.size.height; val b = n.boundsInWindow
                k.log("  $x: ${(y0 / d).toInt()}..${(y1 / d).toInt()} seen ${(b.height / d).toInt()} of ${(n.size.height / d).toInt()}" + (if (y0 < clock() - 1) " UNDER THE CLOCK" else "") + (if (top > 0 && y1 > top + 1) " BEHIND THE KEYBOARD" else "") + (if (b.height < n.size.height - 1) " CUT" else "")) } }
        /** A real finger on the middle of it, only if that point is in view. */
        fun finger(w: String): Boolean { val n = node(w) ?: run { k.log("FINGER no $w"); return false }; val b = n.boundsInWindow; val x = n.positionOnScreen.x + n.size.width / 2f; val y = n.positionOnScreen.y + n.size.height / 2f
            val top = if (shown()) ime() else high
            if (b.height < 4 || y < clock() || y > top) { k.log("FINGER cannot reach $w at ${(y / d).toInt()}"); return false }
            k.press(x, y); k.settle(700); return true }
        fun drag(from: Float, to: Float) { k.drag(k.app.resources.displayMetrics.widthPixels * 0.06f, high * from, high * to); k.settle(700) }
        val parts = arrayOf("Spent", "Close", "add-amount", "UPI", "Food", "add-note", "1", "Save payment", "Another day or account, or split it")
        k.step("seed") { QaHomeTest().seedFor(k) }
        for ((skin, dark) in listOf(Skin.FLICKBOOK to false)) {
            fun fresh() { k.prefs("zelu_theme").edit().putString("colours", skin.label).putBoolean("dark", dark).commit(); k.launch(); k.settle(2500) }
            if (!bank) k.step("add") { fresh(); k.tapTag("add-transaction"); k.settle(1200); for (x in listOf("2", "5", "0")) k.key(x); k.amountIs("₹250", "keys"); where("SHUT", *parts); k.picture("add_shut")
                finger("add-note"); k.settle(2500); where("OPEN", *parts); k.picture("add_open")
                k.sh("input text Chai"); k.settle(1200); where("TYPED", *parts); k.picture("add_typed")
                drag(0.42f, 0.12f); where("PULLED UP", *parts); k.picture("add_up")
                drag(0.25f, 0.55f); drag(0.25f, 0.55f); where("PULLED DOWN", *parts); k.picture("add_down")
                k.log("sheet still open " + k.s.addNew)
                // Another choice while the keyboard is up, then Done, then Save, all by finger.
                k.log("Groceries by finger " + finger("Groceries")); k.picture("add_chip")
                k.press(k.app.resources.displayMetrics.widthPixels * 0.92f, high - 78 * d); k.settle(1500); where("DONE", *parts); k.picture("add_done")
                k.log("Save by finger " + (finger("Save payment") || run { drag(0.6f, 0.2f); finger("Save payment") })); k.settle(2500); val r = k.s.rows.firstOrNull { it.counterparty == "Chai" }; k.log("SAVED ${r?.amount} ${r?.category}"); k.picture("add_saved") }
            if (!bank) k.step("add then save") { fresh(); k.tapTag("add-transaction"); k.settle(1200); for (x in listOf("7", "0")) k.key(x); k.amountIs("₹70", "keys save"); finger("add-note"); k.settle(2500); k.sh("input text Tea"); k.settle(900)
                // Save without closing the keyboard first.
                if (!finger("Save payment")) { drag(0.42f, 0.10f); drag(0.42f, 0.10f); where("LOOKING FOR SAVE", "add-note", "Save payment"); k.picture("add_find_save"); k.log("Save after pulling " + finger("Save payment")) }
                k.settle(2500); val r = k.s.rows.firstOrNull { it.counterparty == "Tea" }; k.log("SAVED WITH KEYBOARD ${r?.amount}"); if (k.s.addNew) { k.back(); k.settle(900); where("BACK ONCE", *parts); k.picture("add_back") } }
            if (bank) k.step("bank") { fresh(); k.waitFor(9000) { k.has("home-banks") }; k.scrollHome(); k.settle(900); k.toEnd("home-banks"); k.settle(900); if (!k.tap("Add a bank")) { k.toEnd("home-banks"); k.settle(1500); k.tap("Add a bank") }; k.settle(1500); val b = arrayOf("Add a bank", "Close", "bank-name", "1", "Save balance"); where("BANK SHUT", *b); k.picture("bank_shut")
                finger("bank-name"); k.settle(2500); where("BANK OPEN", *b); k.picture("bank_open"); k.sh("input text Post"); k.settle(900); where("BANK TYPED", *b); val f = (if (shown()) ime() else high) * 0.92f / high; drag(f, f - 0.35f); where("BANK PULLED", *b); k.picture("bank_up")
                k.press(k.app.resources.displayMetrics.widthPixels * 0.92f, high - 78 * d); k.settle(1500); where("BANK DONE", *b); k.picture("bank_done") }
        }
        k.log("END")
    }
}
