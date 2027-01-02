package com.koolicream.zelu

import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Test
import org.junit.runner.RunWith

// 1.7.06 as it is on Play (main c1433908), only to see where each Split goes: the payment page's, and an older list's
// (a category's page, whose rows open in place). Also which payments have no Split at all. Made-up data; numbers are zeros.
@RunWith(AndroidJUnit4::class)
class QaOldSplitTest {
    private val k = QaKit(InstrumentationRegistry.getArguments().getString("v") ?: "oldsplit").apply { png = true }
    private var n = 0
    private fun ms(date: String, h: Int): Long { val c = Dates.parse(date); c.set(java.util.Calendar.HOUR_OF_DAY, h); return c.timeInMillis }
    private fun row(id: String, who: String, cat: String, amount: Double, kind: Kind = Kind.EXPENSE, acc: String = "Your\u00A0bank 0000") =
        Row(id, "2027-01-02", paiseOf(amount), Dir.DEBIT, who, null, "Rs.%.2f debited from A/c XX0000 to %s on 02-01-27.".format(amount, who), "sms", acc, kind, cat, ms("2027-01-02", 9 + n++))
    private fun check(ok: Boolean, what: String) = k.log((if (ok) "OK " else "FAILED ") + what)
    private fun press(w: String): Boolean {
        val all = ArrayList<SemanticsNode>(); fun go(x: SemanticsNode) { all += x; x.children.forEach { go(it) } }
        k.onUi { k.roots().last().let { go(it) } }
        val x = all.filter { it.config.contains(SemanticsActions.OnClick) && k.words(it).contains(w, true) }.minByOrNull { it.size.width * it.size.height } ?: run { k.log("NO BUTTON ON TOP '$w'"); return false }
        k.onUi { x.config[SemanticsActions.OnClick].action?.invoke() }; k.settle(); return true
    }
    private fun page(id: String) { val r = k.s.rows.first { it.id == id }; k.ui { k.s.openPayment(r) }; k.settle(1500) }
    private fun shut() { k.ui { k.s.detailRow = null; k.s.peopleSplitFor = null; k.s.splitChoice = null; k.s.splitFor = null }; k.settle(700) }

    @Test fun oldsplit() {
        k.step("seed") { k.seed(emptyList()) { c -> Storage.saveRows(c, listOf(row("bbq", "Barbeque Nation", "Food", 1864.0), row("card", "Amazon", "Shopping", 2499.0, acc = "Credit CC 0000"),
            row("upi", "Rahul Verma", "Transfer", 500.0, Kind.TRANSFER), row("off", "Swiggy", "Food", 300.0, Kind.IGNORE), row("emi", "Home loan", "EMI", 32400.0))); Storage.saveMonthlyBudget(c, 60000.0); Storage.confirmShownAccounts(c) } }
        k.step("payment page") {
            k.launch(); k.settle(2500); k.log("version " + BuildConfig.VERSION_NAME)
            for (id in listOf("bbq", "card", "upi", "off", "emi")) { page(id); val has = k.allText().contains("Split"); k.log("SPLIT button on '$id' (${k.s.rows.first { it.id == id }.kind}): $has"); k.picture("o_page_$id"); shut() }
            page("bbq"); press("Split"); k.settle(1500); k.log("PAYMENT page Split opened: split-page=${k.has("split-page")} old choice=${k.allText().contains("Split this payment")} old bill=${k.allText().contains("Split bill")}"); k.picture("o1_from_payment_page"); shut()
        }
        k.step("category page") {
            k.launch(); k.settle(2500)
            k.ui { k.s.open(Page.Category("Food")) }; k.settle(1800); k.picture("o2_category_page")
            k.tap("Barbeque Nation"); k.settle(1200); k.picture("o3_row_open")
            press("Split"); k.settle(1500)
            k.log("CATEGORY row Split opened: split-page=${k.has("split-page")} old choice=${k.allText().contains("Split this payment")} words=" + k.allText().take(300)); k.picture("o4_from_category")
            if (k.allText().contains("Split this payment")) { press("With people"); k.settle(1500); k.log("then With people: old bill=${k.allText().contains("Split bill")} split-page=${k.has("split-page")}"); k.picture("o5_old_with_people") }
            shut()
        }
        k.log("END")
    }
}
