package com.koolicream.zelu

import android.content.Context
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.getOrNull
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Test
import org.junit.runner.RunWith

// The People page (approved People mock): opened from the Payments filter and from the line on Bills, a person's page, settling
// part (balance, message, Undo), marking fully paid (stamp, Undo), a group's page and the empty state, in light and dark.
// Made-up names and payments only; every account number is zeros. The phone's date is Sat 2 Jan 2027, as in the mock.
@RunWith(AndroidJUnit4::class)
class QaPeopleTest {
    private val args = InstrumentationRegistry.getArguments()
    private val v = args.getString("v") ?: "people"
    private val k = QaKit(v).apply { png = true }
    private var n = 0
    private fun ms(date: String, h: Int, m: Int): Long { val c = Dates.parse(date); c.set(java.util.Calendar.HOUR_OF_DAY, h); c.set(java.util.Calendar.MINUTE, m); return c.timeInMillis }
    private fun row(id: String, date: String, who: String, amount: Double, cat: String = "Food", kind: Kind = Kind.EXPENSE, dir: Dir = Dir.DEBIT) =
        Row(id, date, paiseOf(amount), dir, who, null, (if (dir == Dir.DEBIT) "Rs.%.2f debited from A/c XX0000 to " else "Rs.%.2f credited to A/c XX0000 from ").format(amount) + who + " on $date.",
            "sms", YB, kind, cat, ms(date, 12, (n++) % 60))

    /** The mock's people, as far as Zelu's own records can hold them: you pay, others owe their shares. */
    private fun fill(c: Context) {
        val out = ArrayList<Row>()
        out += row("pvr", "2026-12-04", "PVR Cinemas", 1200.0, "Entertainment"); out += row("toit", "2026-12-12", "Toit", 3600.0)
        out += row("blk", "2026-12-26", "Blinkit", 3600.0, "Groceries"); out += row("cab", "2026-12-09", "Cab to airport", 1700.0, "Travel")
        out += row("stay", "2026-12-18", "Casa Anjuna stay", 1800.0, "Travel"); out += row("bfast", "2026-12-21", "Breakfast at Artjuna", 600.0)
        out += row("elec", "2026-11-28", "Electricity bill", 2700.0, "Bills"); out += row("turf", "2026-11-08", "Cricket turf", 1800.0, "Entertainment")
        out += row("lunch", "2026-12-30", "Chai Point", 240.0)
        out += row("priya", "2026-12-20", "Priya S", 2000.0, "Borrowed", Kind.BORROWED, Dir.CREDIT)
        out += row("vikram", "2026-10-20", "Vikram", 700.0, "Borrowed", Kind.BORROWED, Dir.CREDIT)
        out += row("sal", "2026-12-01", "Salary", 98000.0, "Salary", Kind.INCOME, Dir.CREDIT)
        Storage.saveRows(c, out)
        Storage.setOverride(c, "priya", Kind.BORROWED, "Borrowed"); Storage.setOverride(c, "vikram", Kind.BORROWED, "Borrowed")
        fun split(id: String, cat: String, mine: Double, vararg shares: Pair<String, Double>) = Storage.setSplit(c, id, listOf(mine to cat) + shares.map { (w, a) -> a to Storage.PERSON_PART + w })
        split("pvr", "Entertainment", 600.0, "Meera K" to 600.0); split("toit", "Food", 2400.0, "Meera K" to 1200.0); split("blk", "Groceries", 1800.0, "Meera K" to 1800.0)
        split("cab", "Travel", 850.0, "Rahul" to 850.0)
        split("stay", "Travel", 600.0, "Rahul" to 600.0, "Arjun" to 600.0); split("bfast", "Food", 200.0, "Rahul" to 200.0, "Arjun" to 200.0)
        split("elec", "Bills", 900.0, "Sneha R" to 900.0, "Priya S" to 900.0); split("turf", "Entertainment", 1200.0, "Karthik" to 600.0)
        Storage.saveGroup(c, "Goa trip", listOf("Rahul", "Arjun")); Storage.setGroupOfSplit(c, "stay", "Goa trip"); Storage.setGroupOfSplit(c, "bfast", "Goa trip")
        Storage.saveGroup(c, "Flat 302", listOf("Priya S", "Sneha R")); Storage.setGroupOfSplit(c, "elec", "Flat 302")
        // What came back, on the days it came (written as the app keeps it).
        val log = org.json.JSONArray()
        fun back(key: String, a: Double, d: String, note: String?, g: String? = null) { log.put(org.json.JSONObject().put("k", key).put("a", a).put("d", d).put("t", ms(d, 18, 0)).apply { note?.let { put("n", it) }; g?.let { put("g", it) } }) }
        back("karthik", 600.0, "2026-11-14", "Cash"); back("priya s", 900.0, "2026-11-30", "UPI", "Flat 302"); back("sneha r", 900.0, "2026-12-02", "UPI", "Flat 302")
        back("meera k", 1200.0, "2026-12-15", "UPI"); back("arjun", 200.0, "2026-12-24", "UPI", "Goa trip"); back("b:priya s", 500.0, "2026-12-27", "UPI"); back("b:vikram", 700.0, "2026-10-28", "UPI")
        val paid = org.json.JSONObject().put("karthik", 600.0).put("priya s", 900.0).put("sneha r", 900.0).put("meera k", 1200.0).put("arjun", 200.0).put("b:priya s", 500.0).put("b:vikram", 700.0)
        val put = Storage::class.java.getDeclaredMethod("importText", Context::class.java, String::class.java, String::class.java).apply { isAccessible = true }
        put.invoke(Storage, c, "lent_repaid.json", paid.toString()); put.invoke(Storage, c, "repay_log.json", log.toString())
        Storage.saveMonthlyBudget(c, 60000.0)
    }

    private fun theme(dark: Boolean) = k.prefs("zelu_theme").edit().putString("colours", Skin.FLICKBOOK.label).putBoolean("dark", dark).commit()
    private fun open(dark: Boolean) { theme(dark); PeopleUi.close(); Privacy.setBalance(k.app, false); k.launch(); k.settle(2000) }
    private fun check(ok: Boolean, what: String) = k.log((if (ok) "OK " else "FAILED ") + what)
    /** Presses the smallest thing with these words in the window on top. */
    private fun press(w: String): Boolean {
        val all = ArrayList<SemanticsNode>(); fun go(x: SemanticsNode) { all += x; x.children.forEach { go(it) } }
        k.onUi { k.roots().last().let { go(it) } }
        val x = all.filter { it.config.contains(SemanticsActions.OnClick) && k.words(it).contains(w, true) }.minByOrNull { it.size.width * it.size.height } ?: run { k.log("NO BUTTON ON TOP '$w'"); return false }
        k.onUi { x.config[SemanticsActions.OnClick].action?.invoke() }; k.settle(); return true
    }
    /** Presses the smallest thing with these words inside the page tagged [page] (the pages under it are still in the tree). */
    private fun tapIn(page: String, w: String): Boolean {
        val root = k.nodes().lastOrNull { it.config.getOrNull(androidx.compose.ui.semantics.SemanticsProperties.TestTag) == page } ?: run { k.log("NO PAGE '$page'"); return false }
        val all = ArrayList<SemanticsNode>(); fun go(x: SemanticsNode) { all += x; x.children.forEach { go(it) } }; k.onUi { go(root) }
        val x = all.filter { it.config.contains(SemanticsActions.OnClick) && k.words(it).contains(w, true) }.minByOrNull { it.size.width * it.size.height } ?: run { k.log("NO BUTTON '$w' in $page"); return false }
        k.onUi { x.config[SemanticsActions.OnClick].action?.invoke() }; k.settle(); return true
    }
    /** A picture, then the page tagged [page] scrolled by about a screen and pictured again. */
    private fun shotIn(page: String, name: String) {
        k.picture(name)
        val root = k.nodes().lastOrNull { it.config.getOrNull(androidx.compose.ui.semantics.SemanticsProperties.TestTag) == page } ?: return
        val all = ArrayList<SemanticsNode>(); fun go(x: SemanticsNode) { all += x; x.children.forEach { go(it) } }; k.onUi { go(root) }
        val sc = all.firstOrNull { it.config.contains(SemanticsActions.ScrollBy) } ?: run { k.log("NO SCROLL in $page"); return }
        k.onUi { sc.config[SemanticsActions.ScrollBy].action?.invoke(0f, k.app.resources.displayMetrics.heightPixels * 0.72f) }; k.settle(700); k.picture(name + "_p1")
        k.onUi { sc.config[SemanticsActions.ScrollBy].action?.invoke(0f, -100000f) }; k.settle(500)
    }
    private fun repaid(key: String) = k.s.repaid[key] ?: 0.0
    private fun book() = peopleBook(k.s.rows, k.s.repaid, k.s.repayLog, k.s.groups, k.s.groupOf, Dates.today())
    private fun fromPayments() { k.nav(Tab.PAYEES); k.settle(2000); k.tap("All payments"); k.settle(1200); k.tapTag("pay-people"); k.settle(1500) }

    @Test fun people() {
        k.log("today ${Dates.today()} ${k.app.resources.displayMetrics}")
        k.step("seed") { k.seed(emptyList()) { c -> fill(c) } }
        for (dark in listOf(false, true)) {
            val t = if (dark) "dark" else "light"
            k.step("people $t") {
                open(dark); fromPayments()
                check(k.has("people-page"), "PEOPLE opened from the Payments filter")
                val b = book(); check(Math.round(b.net) == 3150L, "NET ${b.net} (wanted 3150)"); check(b.nudge?.first == "rahul", "NUDGE ${b.nudge}")
                k.settle(1200); k.picture("1_people_$t")
                k.tapTag("people-fold"); k.settle(900); shotIn("people-page", "1b_people_settled_$t")
                k.tapTag("people-fold"); k.settle(500)
                k.back(); k.settle(900); check(!PeopleUi.open && k.s.view == Tab.PAYEES, "BACK from People went back to Payments (${k.s.view})")
            }
            k.step("person $t") {
                open(dark); fromPayments(); tapIn("people-page", "Meera K"); k.settle(1500)
                check(k.has("person-page"), "PERSON page opened"); shotIn("person-page", "2_person_$t")
                // Settle part: ₹1,000 with a note, as the mock's third phone shows it.
                k.tapTag("person-settle"); k.settle(1200); k.tapTag("settle-part"); k.settle(400)
                for (d in listOf("1", "0", "0", "0")) k.key(d)
                k.type("settle-note", "UPI"); k.settle(600); k.picture("3_settle_$t")
                k.tapTag("settle-save"); k.settle(2500)
                check(Math.round(repaid("meera k")) == 2200L, "SETTLE saved: repaid ${repaid("meera k")} (wanted 2200)")
                val said = PeopleUi.message?.text ?: ""; check(said.contains("1,000 from Meera K saved"), "MESSAGE '$said'")
                check(Math.round(book().person("meera k")!!.net) == 1400L, "BALANCE after part ${book().person("meera k")!!.net}")
                k.picture("3b_saved_$t")
                press("Undo"); k.settle(2000); check(Math.round(repaid("meera k")) == 1200L, "UNDO settle: repaid ${repaid("meera k")}")
                // Too much: the helper warns and Save stays off.
                k.tapTag("person-settle"); k.settle(1200); k.tapTag("settle-part"); for (d in listOf("9", "9", "9", "9")) k.key(d); k.settle(500)
                check(k.allText().contains("More than the"), "TOO MUCH warned"); k.picture("3c_too_much_$t"); k.back(); k.settle(900)
                check(k.has("person-page"), "BACK closed the sheet, the page stays")
                // Fully paid: asks, then the stamp lands; Undo brings it back.
                k.tapTag("person-full"); k.settle(1200); k.picture("2b_full_ask_$t"); k.tapTag("full-yes"); k.settle(2500)
                check(book().person("meera k")!!.settled, "FULLY PAID settled"); check(k.has("person-stamp"), "STAMP shown"); k.picture("2c_settled_$t")
                press("Undo"); k.settle(2000); check(!book().person("meera k")!!.settled, "UNDO fully paid")
                if (!dark) { k.tapTag("person-remind"); k.settle(800); check(k.external.any { it.contains("CHOOSER") || it.contains("SEND") }, "REMIND opened the share sheet: " + k.external.lastOrNull()) }
                k.back(); k.settle(900); check(k.has("people-page"), "BACK from the person went to People")
            }
            k.step("group $t") {
                open(dark); fromPayments(); tapIn("people-page", "Goa trip"); k.settle(2200)
                check(k.has("group-page"), "GROUP page opened"); shotIn("group-page", "4_group_$t")
                tapIn("group-page", "Rahul"); k.settle(1200); k.picture("4b_group_settle_$t"); k.tapTag("settle-save"); k.settle(2500)
                val g = book().group("Goa trip")!!; check(g.flows.none { it.key == "rahul" }, "GROUP Rahul settled: ${g.flows.map { it.key + " " + it.amount }}")
                check(k.allText().contains("Rahul is square"), "RAHUL is square line"); k.picture("4c_group_square_$t")
                press("Undo"); k.settle(2000); check(book().group("Goa trip")!!.flows.any { it.key == "rahul" }, "UNDO group settle")
            }
            k.step("bills $t") {
                open(dark); k.nav(Tab.DUES); k.settle(2500); k.reveal("owes you"); k.settle(800)
                check(k.has("bills-people"), "BILLS line shown: " + (k.find("owes you")?.let { k.words(it) } ?: "-")); k.picture("6_bills_line_$t")
                k.tapTag("bills-people"); k.settle(1500); check(k.has("people-page"), "PEOPLE opened from Bills"); k.back(); k.settle(900)
                check(!PeopleUi.open && k.s.view == Tab.DUES, "BACK went back to Bills")
            }
        }
        k.step("empty") {
            k.seed(emptyList()) { c -> Storage.saveRows(c, listOf(row("e1", "2026-12-30", "Chai Point", 120.0))); Storage.saveMonthlyBudget(c, 60000.0) }
            for (dark in listOf(false, true)) { val t = if (dark) "dark" else "light"
                open(dark); fromPayments(); check(k.has("people-empty"), "EMPTY state $t"); k.settle(1400); k.picture("5_empty_$t")
                check(!k.has("bills-people") , "no Bills line with nobody open") }
            k.tapTag("people-to-payments"); k.settle(1200); check(!PeopleUi.open && k.s.view == Tab.PAYEES, "OPEN PAYMENTS from the empty state")
        }
        k.log("left the app: " + k.external.joinToString(" ;; ")); k.log("END")
    }
    private companion object { const val YB = "Your\u00A0bank 0000" }
}
