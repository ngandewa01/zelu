package com.koolicream.zelu

import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Test
import org.junit.runner.RunWith

// Round 1 of old Zelu's tools in the new look: picking many payments in Payments, events from the payment page (and Insights >
// Events), and the payment page's questions (same payment twice, a refund's payment, a payee written two ways, a loan's EMI), the
// amount charged abroad and Report this message. Made-up payments only; every account and loan number is zeros.
// The phone's date is Tue 29 Dec 2026, 4:20 PM. Each part is pictured in light and dark.
@RunWith(AndroidJUnit4::class)
class QaOldZeluTest {
    private val args = InstrumentationRegistry.getArguments()
    private val v = args.getString("v") ?: "oldzelu"
    private val k = QaKit(v)
    private var n = 0
    private fun ms(date: String, h: Int, m: Int): Long { val c = Dates.parse(date); c.set(java.util.Calendar.HOUR_OF_DAY, h); c.set(java.util.Calendar.MINUTE, m); return c.timeInMillis }
    private fun row(date: String, h: Int, m: Int, who: String?, cat: String, amount: Double, raw: String? = null, acc: String = YB, kind: Kind = Kind.EXPENSE, dir: Dir = Dir.DEBIT, id: String? = null) =
        Row(id ?: ("oz" + (n++)), date, paiseOf(amount), dir, who, null, raw ?: ("Rs.%.2f debited from A/c XX0000 to ".format(amount) + (who ?: "someone") + " on $date."), "sms", acc, kind, cat, ms(date, h, m))

    private fun fill(c: android.content.Context) {
        val t = "2026-12-29"; val out = ArrayList<Row>()
        // Today, for picking.
        out += listOf(row(t, 8, 12, "Chai Point", "Food", 120.0), row(t, 11, 34, "Blinkit", "Groceries", 590.0), row(t, 13, 5, "Rapido", "Travel", 160.0),
            row(t, 13, 41, "Swiggy", "Food", 384.0), row(t, 15, 52, "Xerox", "Other", 40.0))
        // The same payment told twice: one account, day, amount, sender and words (a small shop, so no brand rule joins them first).
        val dup = "Rs.450.00 debited from A/c XX0000 to VPA annapurnamess@upi on 28-12-26."
        out += listOf(row("2026-12-28", 13, 5, "Annapurna Mess", "Food", 450.0, dup, id = "dupA"), row("2026-12-28", 13, 5, "Annapurna Mess", "Food", 450.0, dup, id = "dupB"))
        // A refund that looks like it belongs to an earlier payment.
        out += row("2026-12-20", 18, 40, "Myntra", "Shopping", 1299.0, id = "buy")
        out += row("2026-12-26", 10, 2, "Myntra", "Refund", 1299.0, "Rs.1299.00 credited to A/c XX0000 as refund from Myntra.", kind = Kind.REFUND, dir = Dir.CREDIT, id = "back")
        // A payee written two ways.
        out += listOf(row("2026-12-09", 11, 0, "Pranaam Hospitals Private", "Health", 800.0), row("2026-11-21", 12, 0, "Pranaam Hospitals Private", "Health", 650.0),
            row("2026-12-23", 9, 30, "Pranaam Hospitals Priavte", "Health", 1200.0, id = "priavte"))
        // An EMI from the bank of a loan Zelu knows by name.
        out += row("2026-11-05", 9, 0, "HDFC Loan 0000", "EMI", 5300.0, "Rs.5300.00 debited from A/c XX0000 towards loan EMI.")
        out += row("2026-12-05", 9, 0, "HDFC Bank", "EMI", 5300.0, "Rs.5300.00 debited from A/c XX0000 towards EMI. ACH.", id = "emi")
        // A card spend abroad: the bank gives dollars only.
        out += row("2026-12-27", 21, 15, "Netflix", "Entertainment", 15.49 * 84, "USD 15.49 spent on Credit Card XX0000 at NETFLIX.COM on 27-12-26.", acc = CC, id = "fx")
        // An event that is already there, and a salary.
        out += listOf(row("2026-12-18", 14, 0, "Taj Fort Aguada", "Travel", 4200.0, id = "goa1"), row("2026-12-19", 10, 0, "Goa cab", "Travel", 1800.0, id = "goa2"))
        out += row("2026-12-01", 9, 0, "Salary", "Salary", 98000.0, "Rs.98000.00 credited to A/c XX0000. Salary.", kind = Kind.INCOME, dir = Dir.CREDIT)
        Storage.saveRows(c, out)
        Storage.setEvent(c, "goa1", "Goa trip"); Storage.setEvent(c, "goa2", "Goa trip")
        Storage.saveMonthlyBudget(c, 60000.0)
        Storage.confirmShownAccounts(c)
    }

    private fun theme(dark: Boolean) = k.prefs("zelu_theme").edit().putString("colours", Skin.FLICKBOOK.label).putBoolean("dark", dark).commit()
    private fun open(dark: Boolean) { theme(dark); Picking.clear(); k.launch(); k.settle(2000) }
    private fun one(id: String) = k.s.rows.first { it.id == id }
    private fun named(who: String) = k.s.rows.first { it.counterparty == who }
    private fun page(r: Row) { k.ui { k.s.openPayment(r) }; k.settle(1500) }
    private fun shut() { k.ui { k.s.detailRow = null; k.s.message = null; k.s.undo = null }; k.settle(600) }
    /** Presses the smallest thing with these words in the window on top: what lies behind a sheet or a page is left alone. */
    private fun press(w: String): Boolean {
        val all = ArrayList<SemanticsNode>(); fun go(x: SemanticsNode) { all += x; x.children.forEach { go(it) } }
        k.onUi { k.roots().last().let { go(it) } }
        val x = all.filter { it.config.contains(SemanticsActions.OnClick) && k.words(it).contains(w, true) }.minByOrNull { it.size.width * it.size.height } ?: run { k.log("NO BUTTON ON TOP '$w'"); return false }
        k.onUi { x.config[SemanticsActions.OnClick].action?.invoke() }; k.settle(); return true
    }
    private fun line(who: String): SemanticsNode? = k.nodes().firstOrNull { it.config.contains(SemanticsActions.OnLongClick) && k.words(it).startsWith(who) }
    private fun hold(who: String) { val x = line(who) ?: run { k.log("FAILED no payment line '$who'"); return }; k.onUi { x.config[SemanticsActions.OnLongClick].action?.invoke() }; k.settle(700) }
    private fun tapLine(who: String) { val x = line(who) ?: run { k.log("FAILED no payment line '$who'"); return }; k.onUi { x.config[SemanticsActions.OnClick].action?.invoke() }; k.settle(500) }
    private fun check(ok: Boolean, what: String) = k.log((if (ok) "OK " else "FAILED ") + what)

    @Test fun oldzelu() {
        k.log("today ${Dates.today()} ${k.app.resources.displayMetrics}")
        k.step("seed") { k.seed(emptyList()) { c -> fill(c) } }
        for (dark in listOf(false, true)) {
            val t = if (dark) "dark" else "light"; val to = if (dark) "Health" else "Shopping"
            // ---- 1. Pick many payments ----
            k.step("pick $t") {
                open(dark); k.nav(Tab.PAYEES); k.settle(2500); k.picture("1_payments_$t")
                hold("Swiggy"); tapLine("Blinkit"); tapLine("Rapido")
                check(Picking.picked.size == 3, "PICKED ${Picking.picked.size} (wanted 3) " + Picking.picked.values.joinToString { it.counterparty ?: "" })
                check(k.has("pick-tray"), "tray shown"); k.scroll(700f); k.settle(600); k.shot("2_picked_$t")
                k.tapTag("pick-rename"); k.settle(900); k.picture("3a_pick_rename_$t"); k.back(); k.settle(700)
                k.tapTag("pick-note"); k.settle(900); k.picture("3b_pick_note_$t"); k.back(); k.settle(700)
                k.tapTag("pick-event"); k.settle(900); k.picture("3c_pick_event_$t"); k.back(); k.settle(700)
                check(Picking.picked.size == 3, "still picked after the sheets: ${Picking.picked.size}")
                k.tapTag("pick-category"); k.settle(1000); k.picture("3d_pick_category_$t")
                press(to); k.settle(1800)
                val cats = listOf("Swiggy", "Blinkit", "Rapido").map { named(it).category }
                check(cats.all { it == to }, "CATEGORY of the three: $cats (wanted $to)"); check(!Picking.active, "picking ended after the change")
                k.picture("4_after_category_$t")
                // Back ends picking first, before it leaves the tab.
                hold("Chai Point"); check(Picking.active, "picking again"); k.back(); k.settle(700)
                check(!Picking.active && k.s.view == Tab.PAYEES, "BACK ended picking and stayed on Payments (${k.s.view})")
                hold("Xerox"); k.tapTag("pick-cancel"); k.settle(600); check(!Picking.active, "Cancel ended picking")
            }
            // ---- 2. Events from the payment page ----
            k.step("event $t") {
                open(dark); val r = named(if (dark) "Chai Point" else "Blinkit"); page(r); k.picture("5_slip_before_$t")
                k.tapTag("pay-more"); k.settle(900); k.picture("6_slip_menu_$t")
                press("Add to an event"); k.settle(1200); k.picture("7_event_sheet_$t")
                if (!dark) { k.type("event-name", "Office party"); k.settle(500); k.picture("7b_event_typed_$t"); k.tapTag("event-make") }
                else press("Office party")
                k.settle(1800)
                check(Events.of(one(r.id)) == "Office party", "EVENT of ${r.counterparty}: ${Events.of(one(r.id))}")
                k.shot("8_slip_event_$t", 2)
                shut()
                k.nav(Tab.SPEND); k.settle(2500); k.reveal("Events"); k.settle(800)
                val said = k.allText(); check(said.contains("Office party"), "INSIGHTS Events shows Office party")
                k.picture("9_insights_events_$t")
                if (k.tap("Office party, 29 Dec")) { k.settle(1500); k.picture("9b_event_page_$t"); k.back(); k.settle(900) } else k.log("FAILED no Office party row")
            }
            // ---- 3. The payment page's questions ----
            k.step("asks $t") {
                open(dark)
                for ((id, name) in listOf("dupA" to "twin", "back" to "refund", "priavte" to "same", "emi" to "loan")) {
                    page(one(id)); val shown = k.has("pay-ask"); check(shown, "QUESTION $name shown: " + (k.find("?")?.let { k.words(it) } ?: "-").take(120))
                    k.picture("10_ask_${name}_$t"); shut()
                }
                page(one("fx")); check(k.allText().contains("Charged abroad"), "FX line shown"); k.shot("11_fx_$t", 3)
                k.scroll(4000f); k.settle(500); k.tapTag("pay-report"); k.settle(900)
                check(k.external.any { it.contains("SENDTO") || it.contains("mailto") }, "REPORT opened email: " + k.external.lastOrNull()); shut()
            }
            k.step("answer $t") {
                open(dark); page(one("dupA")); k.tapTag("pay-ask-yes"); k.settle(1500)
                val kinds = listOf("dupA", "dupB").map { id -> k.s.rows.firstOrNull { it.id == id }?.kind }
                check(kinds.count { it == Kind.IGNORE } == 1, "TWIN answered Count once: $kinds"); k.picture("12_answered_$t")
                if (!dark) { press("Undo"); k.settle(1500); val back = listOf("dupA", "dupB").map { id -> k.s.rows.firstOrNull { it.id == id }?.kind }
                    check(back.none { it == Kind.IGNORE }, "UNDO brought both back: $back"); check(k.has("pay-ask"), "question back after Undo"); k.picture("13_after_undo_$t") }
                shut()
                // Only at the very end: once answered, the question doesn't come back for the other theme's pictures.
                if (dark) { page(one("priavte")); k.tapTag("pay-ask-no"); k.settle(1500); check(!k.has("pay-ask"), "SAME-NAME no: card gone"); k.picture("14_same_no_$t"); shut() }
            }
        }
        k.log("left the app: " + k.external.joinToString(" ;; ")); k.log("END")
    }
    private companion object { const val YB = "Your\u00A0bank 0000"; const val CC = "Credit card CC 0000" }
}
