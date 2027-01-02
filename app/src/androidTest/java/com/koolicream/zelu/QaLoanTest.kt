package com.koolicream.zelu

import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Test
import org.junit.runner.RunWith

// A loan whose EMI changed after a rate change, on 20 Dec 2026: made-up bank, loan number and amounts.
@RunWith(AndroidJUnit4::class)
class QaLoanTest {
    private var n = 0
    private fun ms(date: String, h: Int) = Dates.parse(date).timeInMillis + h * 3_600_000L
    private fun dmy(d: String) = d.substring(8) + "-" + d.substring(5, 7) + "-" + d.take(4)
    private fun emi(date: String, rs: Long) = Row("ql" + n++, date, rs * 100, Dir.DEBIT, "UNION Loan 0455", null,
        "Your Loan A/c *0455 Credited for Rs:$rs.00 on ${dmy(date)} 14:42:30 by BRANCH Avl Bal Rs:12855.00. -Union Bank of India", "VA-UNIONB-S", "UNION 7711", Kind.EXPENSE, "EMI", ms(date, 14))
    private fun shop(date: String, who: String, a: Long) = Row("qs" + n++, date, a * 100, Dir.DEBIT, who, null, "Paid by UPI at 11:20", "sms", "UNION 7711", Kind.EXPENSE, "Food", ms(date, 11))
    private lateinit var k: QaKit
    private fun press(w: String): Boolean {
        val den = k.app.resources.displayMetrics.density
        val x = k.nodes().filter { it.config.contains(SemanticsActions.OnClick) && k.words(it).contains(w, true) && it.size.height > 40 * den }.minByOrNull { it.size.width * it.size.height } ?: run { k.log("NOTHING TO PRESS '$w'"); return false }
        k.onUi { x.config[SemanticsActions.OnClick].action?.invoke() }; k.settle(900); return true
    }

    @Test fun loan() {
        k = QaKit("loan")
        k.step("seed") { k.seed(emptyList()) { c ->
            c.getSharedPreferences("loan_terms", 0).edit().remove("emi_yes").remove("emi_no").commit()
            Storage.saveRows(c, listOf(emi("2026-09-18", 31200), emi("2026-10-18", 31200), emi("2026-11-18", 31200), emi("2026-12-18", 30650),
                shop("2026-12-10", "Bakery", 220), shop("2026-12-12", "Grocer", 1480)))
            Storage.saveBalances(c, emptyMap(), mapOf("UNION 7711" to (84120.0 to ms("2026-12-20", 13)))); Storage.confirmShownAccounts(c)
        } }
        fun theme(dark: Boolean) = k.prefs("zelu_theme").edit().putString("colours", Skin.FLICKBOOK.label).putBoolean("dark", dark).commit()
        fun fresh(dark: Boolean) { theme(dark); k.ui { LoanExtras.loadEmiWord(k.app); BillsUi.off = 0; BillsUi.open = null; BillsUi.message = null }; k.launch(); k.settle(1200); k.nav(Tab.DUES); k.settle(2200) }
        for (dark in listOf(false, true)) { val t = if (dark) "dark" else "light"
            k.step("bills $t") { fresh(dark); k.shot("bills_$t", 4)
                k.log("ASK $t: " + k.nodes().filter { it.config.getOrNull(SemanticsProperties.TestTag) == "emi-ask" }.map { k.words(it) }) }
            k.step("paid $t") { fresh(dark); k.reveal("1 bill"); press("1 bill"); k.settle(900); press("Loans and cards"); k.settle(900); k.reveal("Paid 18 Dec"); k.shot("paid_$t")
                k.log("PAID ROWS $t: " + k.nodes().filter { k.words(it).startsWith("Union") && k.words(it).contains("Paid") }.map { k.words(it) }.distinct()) }
            k.step("page $t") { fresh(dark); k.reveal("1 bill"); press("1 bill"); k.settle(900); press("Loans and cards"); k.settle(900); k.reveal("Paid 18 Dec"); press("Paid 18 Dec"); k.settle(1500); k.shot("page_$t", 3)
                k.log("SMS $t: " + k.nodes().filter { it.config.getOrNull(SemanticsProperties.TestTag) == "bill-sms" }.map { k.words(it) }) }
        }
        k.step("yes") { fresh(false); k.reveal("the new EMI"); k.shot("ask_before"); k.tapTag("emi-yes"); k.settle(2500); k.shot("ask_yes", 3)
            k.log("AFTER YES: " + k.nodes().filter { k.words(it).contains("a month") }.map { k.words(it) }.take(4) + " ask " + k.nodes().count { it.config.getOrNull(SemanticsProperties.TestTag) == "emi-ask" }) }
        k.step("undo") { k.tap("Undo"); k.settle(2500); k.log("AFTER UNDO ask " + k.nodes().count { it.config.getOrNull(SemanticsProperties.TestTag) == "emi-ask" }); k.shot("ask_undo") }
        k.log("END")
    }
}
