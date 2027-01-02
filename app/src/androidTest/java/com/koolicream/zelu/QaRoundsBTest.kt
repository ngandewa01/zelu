package com.koolicream.zelu

import android.content.Context
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.getOrNull
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Test
import org.junit.runner.RunWith

// Round 3 (engineer B): a payment split into categories (Split sheet, second tab), the deposits card at the end of Home's accounts
// row and the page it opens, and the limit line on a category's month bars in Insights. Light and dark.
// Made-up names, payments and bank messages only; every account and deposit number is zeros. The phone's date is Sat 2 Jan 2027.
@RunWith(AndroidJUnit4::class)
class QaRoundsBTest {
    private val args = InstrumentationRegistry.getArguments()
    private val v = args.getString("v") ?: "roundsb"
    private val k = QaKit(v).apply { png = true }
    private var n = 0
    private fun ms(date: String, h: Int = 12, m: Int = 0): Long { val c = Dates.parse(date); c.set(java.util.Calendar.HOUR_OF_DAY, h); c.set(java.util.Calendar.MINUTE, m); return c.timeInMillis }
    private fun row(id: String, date: String, who: String?, amount: Double, cat: String = "Food", kind: Kind = Kind.EXPENSE, dir: Dir = Dir.DEBIT, raw: String? = null) =
        Row(id, date, paiseOf(amount), dir, who, null, raw ?: ((if (dir == Dir.DEBIT) "Rs.%.2f debited from A/c XX0000 to " else "Rs.%.2f credited to A/c XX0000 from ").format(amount) + who + " on $date."),
            "AX-HDFCBK-S", HD, kind, cat, ms(date, 10 + (n % 9), (n++ * 7) % 60))

    /** The bank's note about a deposit it booked: read from the inbox like any message, and kept for the deposits card. */
    private val sbiNote = RawSms("AX-SBIINB-S", "Dear Customer, your Fixed Deposit A/c XXXX0000 for Rs 50,000.00 has been booked. ROI 6.80% p.a. Maturity amount Rs 53,400.00 on 14-Feb-2027.", ms("2026-02-14", 11))

    private fun fill(c: Context) {
        val out = ArrayList<Row>()
        // Six months of food, so its page has bars, and a limit is set for it.
        for ((m, v) in listOf("2026-08" to 5200.0, "2026-09" to 6400.0, "2026-10" to 4800.0, "2026-11" to 7100.0, "2026-12" to 5600.0)) {
            out += row("f$m-1", "$m-06", "Swiggy", v * 0.6); out += row("f$m-2", "$m-19", "Chai Point", v * 0.4)
        }
        out += row("fjan", "2027-01-02", "Swiggy", 640.0)
        out += row("sh1", "2026-12-14", "Myntra", 1800.0, "Shopping"); out += row("sh2", "2026-11-22", "Decathlon", 2400.0, "Shopping")
        out += row("hl1", "2026-12-09", "Apollo Pharmacy", 420.0, "Health")
        out += row("dm", "2026-12-30", "DMart", 2000.0, "Groceries")
        out += row("sal", "2026-12-01", "Acme Technologies", 98000.0, "Salary", Kind.INCOME, Dir.CREDIT)
        // A fixed deposit paid from the bank, and a recurring one: kept by Zelu as investments.
        out += row("fd1", "2026-07-12", null, 100000.0, "Investment", Kind.INVEST, raw = "Rs.1,00,000.00 debited from A/c XX0000 towards FD No. XXXX0000 on 12-07-2026. ROI 7.10% p.a. Maturity Date 12-07-2027, Maturity Amount Rs.1,07,290.00")
        for (m in listOf("2026-08", "2026-09", "2026-10", "2026-11", "2026-12")) out += row("rd$m", "$m-05", null, 5000.0, "Investment", Kind.INVEST, raw = "Rs.5,000.00 debited from A/c XX0000 for RD instalment. RD A/c XX0000. Maturity date 05-08-2027.")
        Storage.saveRows(c, out)
        Storage.saveTypedBalance(c, HD, 41250.0)
        Storage.setBudget(c, "Food", 6000.0)
        Storage.saveMonthlyBudget(c, 60000.0)
    }

    private fun theme(dark: Boolean) = k.prefs("zelu_theme").edit().putString("colours", Skin.FLICKBOOK.label).putBoolean("dark", dark).commit()
    private fun open(dark: Boolean) { theme(dark); Privacy.setBalance(k.app, false); k.launch(); k.settle(2000) }
    private fun check(ok: Boolean, what: String) = k.log((if (ok) "OK " else "FAILED ") + what)
    /** Presses the smallest thing with these words in the window on top. */
    private fun press(w: String): Boolean {
        val all = ArrayList<SemanticsNode>(); fun go(x: SemanticsNode) { all += x; x.children.forEach { go(it) } }
        k.onUi { k.roots().last().let { go(it) } }
        val x = all.filter { it.config.contains(SemanticsActions.OnClick) && k.words(it).contains(w, true) }.minByOrNull { it.size.width * it.size.height } ?: run { k.log("NO BUTTON ON TOP '$w'"); return false }
        k.onUi { x.config[SemanticsActions.OnClick].action?.invoke() }; k.settle(); return true
    }
    private fun page(id: String) { val r = k.s.rows.first { it.id == id || it.id.substringBefore('#') == id }; k.ui { k.s.openPayment(r) }; k.settle(1500) }
    private fun shut() { k.ui { k.s.detailRow = null; k.s.message = null; k.s.undo = null }; k.settle(600) }
    private fun parts() = k.s.rows.filter { it.id.startsWith("dm#") }.sortedBy { it.id }.map { it.category to it.paise }
    private fun shotScrolled(name: String) {
        k.picture(name)
        val sc = k.nodes().lastOrNull { it.config.contains(SemanticsActions.ScrollBy) && (it.config.getOrNull(androidx.compose.ui.semantics.SemanticsProperties.VerticalScrollAxisRange)?.maxValue() ?: 0f) > 0f } ?: return
        k.onUi { sc.config[SemanticsActions.ScrollBy].action?.invoke(0f, k.app.resources.displayMetrics.heightPixels * 0.7f) }; k.settle(700); k.picture(name + "_p1")
        k.onUi { sc.config[SemanticsActions.ScrollBy].action?.invoke(0f, -100000f) }; k.settle(400)
    }

    @Test fun roundsb() {
        k.log("today ${Dates.today()} ${k.app.resources.displayMetrics}")
        for (dark in listOf(false, true)) {
            val t = if (dark) "dark" else "light"
            k.step("seed $t") { k.seed(listOf(sbiNote)) { c -> fill(c) } }
            k.step("split $t") {
                open(dark)
                check(Storage.depositNotes(k.app).size == 1, "NOTE kept from the inbox: ${Storage.depositNotes(k.app).size}")
                page("dm"); k.picture("1_payment_$t")
                press("Split"); k.settle(900); k.tapTagAny("split-tab-cats"); k.settle(700)
                check(k.has("split-cats"), "CATEGORIES tab shown"); k.picture("2_split_cats_$t")
                if (!k.tapTag("split-add-Shopping")) k.tapTag("split-add-Food")
                k.settle(900); k.type("split-part-0", "800"); k.settle(600)
                check(k.allText().contains("1,200"), "FIRST PART takes the rest (₹1,200)"); k.picture("3_split_typed_$t")
                k.tapTag("split-cats-save"); k.settle(2500)
                val p = parts(); check(p == listOf("Groceries" to 120000L, "Shopping" to 80000L), "SAVED parts $p")
                val month = MonthCycle.monthOf("2026-12-30"); val by = Analytics.categoryTotals(k.s.rows, month, "All")
                check(Math.round(by["Shopping"] ?: 0.0) == 1800L + 800L, "TOTALS count the part in Shopping: ${by["Shopping"]}")
                check(k.has("pay-parts"), "PARTS card on the payment page"); k.settle(600); k.picture("4_parts_card_$t")
                // Too much: the first part's amount turns red and Save stays off.
                press("Edit"); k.settle(900); check(k.has("split-cats"), "EDIT opens the categories tab")
                k.type("split-part-0", "2500"); k.settle(600); check(k.allText().contains("more than"), "TOO MUCH warned"); k.picture("3c_too_much_$t")
                k.back(); k.settle(900); if (k.has("split-cats")) { k.back(); k.settle(900) }
                shut()
                k.nav(Tab.PAYEES); k.settle(2000); k.reveal("DMart"); k.settle(600)
                check(k.allText().contains("Part of ₹2,000"), "PAYMENTS rows say Part of ₹2,000"); k.picture("5_payments_parts_$t")
                if (!dark) {
                    page("dm"); press("Edit"); k.settle(900); press("Remove split"); k.settle(2500)
                    check(parts().isEmpty() && k.s.rows.any { it.id == "dm" && it.paise == 200000L }, "REMOVE split makes it whole: " + k.s.rows.filter { it.id.startsWith("dm") }.map { it.id })
                    press("Undo"); k.settle(2000); check(parts().size == 2, "UNDO brings the parts back"); shut()
                }
            }
            k.step("deposits $t") {
                open(dark); k.nav(Tab.LEDGER); k.settle(1500); k.reveal("Deposits"); k.settle(500); k.toEnd("home-banks"); k.settle(900)
                check(k.has("home-deposits"), "DEPOSITS card at the end of the row"); k.picture("6_home_deposits_$t")
                val said = k.nodes().firstOrNull { it.config.getOrNull(androidx.compose.ui.semantics.SemanticsProperties.TestTag) == "home-deposits" }?.let { k.words(it) } ?: ""
                check(said.contains("Next matures") && said.contains("14 Feb 2027"), "CARD says the next maturity: $said")
                k.tapTag("home-deposits"); k.settle(1800)
                check(k.allText().contains("State Bank") || k.allText().contains("SBI"), "PAGE lists the SBI deposit")
                check(k.nodes().count { it.config.getOrNull(androidx.compose.ui.semantics.SemanticsProperties.TestTag) == "deposit-card" } == 3, "THREE deposits")
                shotScrolled("7_deposits_page_$t")
                if (!dark) { k.onUi { Privacy.setBalance(k.app, true) }; k.settle(1200); k.picture("7b_deposits_hidden_$t"); k.onUi { Privacy.setBalance(k.app, false) }; k.settle(600) }
                k.back(); k.settle(1200); check(!k.has("deposit-card"), "BACK closes the deposits page")
            }
            k.step("limit $t") {
                open(dark); k.nav(Tab.SPEND); k.settle(2500); k.tap("Food"); k.settle(2200); k.reveal("See Food payments"); k.settle(900)
                check(k.allText().contains("limit"), "LIMIT named on the bars"); k.picture("8_category_limit_$t")
                k.back(); k.settle(900)
            }
        }
        k.log("left the app: " + k.external.joinToString(" ;; ")); k.log("END")
    }
    private companion object { const val HD = "HDFC 0000" }
}
