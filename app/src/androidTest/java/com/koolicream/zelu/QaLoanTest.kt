package com.koolicream.zelu

import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Test
import org.junit.runner.RunWith

// A loan whose EMI went up after a rate change, on 2 Jan 2027: paid by ACH from another bank, told by the loan too, and the bank's
// notice of the January EMI still at the old amount. Made-up bank accounts, loan number and references.
@RunWith(AndroidJUnit4::class)
class QaLoanTest {
    private var n = 0
    private val mon = listOf("JAN", "FEB", "MAR", "APR", "MAY", "JUN", "JUL", "AUG", "SEP", "OCT", "NOV", "DEC")
    private fun ms(date: String, h: Int) = Dates.parse(date).timeInMillis + h * 3_600_000L
    private fun read(raw: String, date: String, h: Int, from: String): Row? {
        val t = Parser.parseSms(raw, ms(date, h), from) ?: return null; val c = Classifier.classify(t, emptyList())
        return Row(t.id + "q" + n++, t.date, t.paise, t.direction, t.counterparty, t.ref, t.raw, t.source, t.account, c.kind, c.category, t.ms)
    }
    private fun ach(d: String, rs: String) = "UPDATE: INR $rs debited from HDFC Bank XX0001 on ${d.substring(8)}-${mon[d.substring(5, 7).toInt() - 1]}-${d.substring(2, 4)}. Info: ACH D- UNION BANK OF INDIA-21R0000000455. Avl bal:INR 2,71,354.24"
    private fun credit(d: String, rs: String) = "Your Loan A/c *0455 Credited for Rs:${rs.replace(",", "")} on ${d.substring(8)}-${d.substring(5, 7)}-${d.take(4)} 14:42:30 by BRANCH Avl Bal Rs:12855.00. -Union Bank of India"
    private val notice = "Dear Customer, EMI of Rs.72,894.00 for your Loan A/c XXXX0455 is due on 11/01/2027. Ensure sufficient funds in your linked SB account. -Union Bank of India"
    private val months = listOf("2026-08-11", "2026-09-11", "2026-10-11", "2026-11-11", "2026-12-11").map { it to "72,894.00" } + ("2027-01-02" to "73,885.00")
    private lateinit var k: QaKit
    private fun press(w: String): Boolean {
        val den = k.app.resources.displayMetrics.density
        val x = k.nodes().filter { it.config.contains(SemanticsActions.OnClick) && k.words(it).contains(w, true) && it.size.height > 40 * den }.minByOrNull { it.size.width * it.size.height } ?: run { k.log("NOTHING TO PRESS '$w'"); return false }
        k.onUi { x.config[SemanticsActions.OnClick].action?.invoke() }; k.settle(900); return true
    }
    private fun hit(w: String): Boolean { val x = k.nodes().lastOrNull { it.config.contains(SemanticsActions.OnClick) && k.words(it).split(" | ").distinct().joinToString(" ").equals(w, true) } ?: run { k.log("NOTHING CALLED '$w'"); return false }
        k.onUi { x.config[SemanticsActions.OnClick].action?.invoke() }; k.settle(300); return true }
    private fun texts() = k.nodes().mapNotNull { it.config.getOrNull(SemanticsProperties.Text)?.joinToString("") { t -> t.text } }.filter { it.contains("₹") }.distinct().take(12)

    @Test fun loan() {
        k = QaKit("loan")
        k.step("seed") { k.seed(emptyList()) { c ->
            c.getSharedPreferences("loan_terms", 0).edit().remove("emi_yes").remove("emi_no").commit()
            val rows = months.flatMap { (d, rs) -> listOfNotNull(read(ach(d, rs), d, 10, "AX-HDFCBK-S"), read(credit(d, rs), d, 14, "VA-UNIONB-S")) }
            k.log("ROWS " + rows.map { "${it.date} ${it.counterparty} ${it.amount} ${it.category}" })
            Storage.saveRows(c, rows + listOfNotNull(read("Sent Rs.220.00 From HDFC Bank A/C *0001 To BAKERY On 01/01/27 Ref 700000000001", "2027-01-01", 11, "AX-HDFCBK-S")))
            Parser.parseReminder(notice, ms("2026-12-28", 10), "VA-UNIONB-S")?.let { Storage.saveReminders(c, listOf(it)); k.log("NOTICE ${it.counterparty} ${it.amount} ${it.dueDate}") } ?: k.log("NOTICE NOT READ")
            Storage.confirmShownAccounts(c)
        } }
        fun theme(dark: Boolean) = k.prefs("zelu_theme").edit().putString("colours", Skin.FLICKBOOK.label).putBoolean("dark", dark).commit()
        fun fresh(dark: Boolean) { theme(dark); k.ui { LoanExtras.loadEmiWord(k.app); BillsUi.off = 0; BillsUi.open = null; BillsUi.message = null; BillsUi.add = null }; k.launch(); k.settle(1200); k.nav(Tab.DUES); k.settle(2200) }
        fun openRow() { k.reveal("1 bill"); press("1 bill"); k.settle(900); press("Loans and cards"); k.settle(900); k.reveal("Paid 2 Jan"); press("Paid 2 Jan"); k.settle(1500) }
        k.log("today ${Dates.today()}")
        for (dark in listOf(true, false)) { val t = if (dark) "dark" else "light"
            k.step("bills $t") { fresh(dark); k.shot("bills_$t", 4); k.log("BILLS $t " + texts()) }
            k.step("page $t") { fresh(dark); openRow(); k.shot("page_$t", 3); k.log("PAGE $t " + texts()) }
        }
        k.step("edit") { fresh(true); openRow(); k.tapTag("page-more"); k.settle(700); k.shot("edit_menu"); hit("Edit bill"); k.settle(1200); k.shot("edit_open")
            k.log("EDIT OPEN " + texts()); repeat(6) { hit("Delete") }; for (x in listOf("7", "4", "0", "0", "0")) hit(x); k.settle(500); k.shot("edit_typed"); k.log("EDIT TYPED " + texts())
            hit("Save"); k.settle(2500); k.shot("edit_saved", 2); k.log("EDIT SAVED " + texts() + " msg ${BillsUi.message?.text} edits ${BillNotes.load(k.app).edits}") }
        k.step("edit back") { k.ui { BillNotes.load(k.app).edits.keys.forEach { BillNotes.setEdit(k.app, it, null) } }; k.log("EDITS CLEARED") }
        k.step("yes") { fresh(false); k.reveal("the new EMI"); k.shot("ask_before"); k.tapTag("emi-yes"); k.settle(2500); k.shot("ask_yes", 3)
            k.log("AFTER YES: " + texts()) }
        k.log("END")
    }
}
