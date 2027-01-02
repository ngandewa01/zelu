package com.koolicream.zelu

import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Test
import org.junit.runner.RunWith

// The testers' first five, on made-up bank messages read by the app itself. Phone date 20 Dec 2026, 2:30 PM. mode = acts | looks
@RunWith(AndroidJUnit4::class)
class QaFiveTest {
    private val args = InstrumentationRegistry.getArguments(); private val v = args.getString("v") ?: "acts"; private val mode = args.getString("mode") ?: "acts"
    private val k = QaKit(v); private val den get() = k.app.resources.displayMetrics.density
    private val H = "AX-HDFCBK-S"; private var ref = 636200000100
    private fun at(d: String, h: Int, m: Int) = Dates.parse(d).apply { set(java.util.Calendar.HOUR_OF_DAY, h); set(java.util.Calendar.MINUTE, m) }.timeInMillis
    private fun upi(to: String, a: String, d: String, h: Int, m: Int) = RawSms(H, "Sent Rs.$a\nFrom HDFC Bank A/C *0001\nTo $to\nOn ${d.substring(8)}/${d.substring(5, 7)}/26\nRef ${ref++}\nNot You?\nCall 18000000000/SMS BLOCK UPI to 7300000000", at(d, h, m))
    private fun messages(): List<RawSms> = listOf(
        RawSms(H, "Update! INR 1,60,000.00 deposited in HDFC Bank A/c XX0001 on 27-NOV-26 for SALARY. Avl bal INR 1,64,210.00.", at("2026-11-27", 9, 30)),
        RawSms(H, "UPDATE: INR 16,000.00 debited from HDFC Bank XX0001 on 01-DEC-26. Info: UPI-RENT. Avl bal:INR 1,48,210.00", at("2026-12-01", 10, 5)),
        upi("LIFESTYLE STORES", "2240.00", "2026-10-12", 20, 12), upi("SRI BALAJI KIRANA", "860.00", "2026-10-14", 9, 12), upi("LIFESTYLE STORES", "1310.00", "2026-09-05", 19, 2)) +
        (2..19).map { n -> upi(listOf("SRI BALAJI KIRANA", "SWIGGY", "BLINKIT", "MEDPLUS")[n % 4], "${900 + (n * 397) % 1900}.00", "2026-12-%02d".format(n), 13, 10 + n) } + (3..25).map { n -> upi(listOf("SRI BALAJI KIRANA", "SWIGGY", "BLINKIT")[n % 3], "${200 + (n * 397) % 1400}.00", "2026-11-%02d".format(n), 13, 10 + n) }
    private fun ok(what: String, yes: Boolean, more: Any? = "") = k.log((if (yes) "OK " else "FAILED ") + what + (if (yes) "" else ": $more"))
    private fun theme(skin: Skin, dark: Boolean) { k.prefs("zelu_theme").edit().putString("colours", skin.label).putBoolean("dark", dark).commit(); PayNav.clear(); PayNav.shop = null; PayNav.from = null; k.launch(); k.settle(2500) }
    private fun node(tag: String): SemanticsNode? = k.nodes().lastOrNull { it.config.getOrNull(SemanticsProperties.TestTag) == tag && it.size.height > 0 }
    private fun said(tag: String) = node(tag)?.let { it.config.getOrNull(SemanticsProperties.ContentDescription)?.joinToString() ?: k.words(it) } ?: ""
    private fun hit(w: String): Boolean { val n = k.nodes().filter { it.config.contains(SemanticsActions.OnClick) && it.size.width > 0 && k.words(it).contains(w, true) }.minByOrNull { it.size.width * it.size.height } ?: run { k.log("FAILED nothing to press '$w'"); return false }; k.onUi { n.config[SemanticsActions.OnClick].action?.invoke() }; k.settle(500); return true }
    private fun month(): Double { val (a, b) = MonthCycle.range(MonthCycle.monthOf(Dates.today())); return k.s.rows.filter { it.kind == Kind.EXPENSE && it.date in a..b }.sumOf { it.amount } }
    private fun bills() { k.nav(Tab.LEDGER); k.nav(Tab.DUES); k.settle(2500) }
    private fun plain(t: String) = t.replace('\u00A0', ' ')
    /** The app's own receiver does this with a message that has just come. */
    private fun live(m: RawSms) { Ingest.ingest(k.app, listOf(m)); k.onUi { k.s.reload() }; k.settle(2500) }

    @Test fun five() {
        k.png = true; k.log("today ${Dates.today()} ${k.app.resources.displayMetrics} text ${k.app.resources.configuration.fontScale}")
        k.step("seed") { k.seed(messages()) { c -> MonthCycle.save(c, MonthCycle.Rule(payday = true, fixed = true, day = 27)); Storage.saveMonthlyBudget(c, 90000.0)
            Storage.addManualReminder(c, "House help", 4000.0, "2026-12-15", true); Thread.sleep(4); Storage.addManualReminder(c, "Cook", 2500.0, "2026-12-18", true); Thread.sleep(4); Storage.addManualReminder(c, "Electricity", 2140.0, "2026-12-24", true) } }
        if (mode == "looks") looks() else acts()
        k.log("left the app: " + k.external.joinToString(" ;; ")); k.log("END")
    }

    private fun looks() { for ((skin, dark) in listOf(Skin.FLICKBOOK to false, Skin.FLICKBOOK to true, Skin.CHIT_BOARD to false, Skin.CHIT_BOARD to true)) { val t = (if (skin == Skin.FLICKBOOK) "flick" else "chit") + (if (dark) "_dark" else "_light")
        k.step("banks $t") { theme(skin, dark); k.reveal("HDFC"); k.toEnd("home-banks"); k.settle(600); k.shot("banks_$t"); k.ui { k.s.stage = Stage.ACCOUNTS }; k.settle(2500); k.shot("linked_$t") }
        k.step("pages $t") { theme(skin, dark); for ((n, p) in listOf("loans" to Page.Loans, "shop" to Page.Payee("Swiggy"), "category" to Page.Category("Groceries"))) { k.ui { k.s.open(p) }; k.settle(1800); k.shot("page_${n}_$t"); k.back(); k.settle(700) }; k.ui { k.s.eventsOpen = true }; k.settle(1800); k.shot("page_events_$t") }
        k.step("search $t") { theme(skin, dark); k.nav(Tab.PAYEES); k.settle(2500); hit("Search payments"); k.settle(900); k.type("pay-search", "lifestyle"); k.settle(1500); k.shot("search_$t") }
        k.step("offer $t") { theme(skin, dark); bills(); k.reveal("House help"); hit("Mark paid"); k.settle(500); k.shot("offer_$t"); hit("Undo"); k.settle(900) } } }

    private fun acts() {
        k.step("pages have their own Back") { theme(Skin.FLICKBOOK, false)
            for ((n, p) in listOf("loans" to Page.Loans, "shop" to Page.Payee("Swiggy"), "category" to Page.Category("Groceries"))) { k.ui { k.s.open(p) }; k.settle(1800); k.shot("open_$n"); ok("$n is open", k.s.page != null); k.touch("Back"); k.settle(1200); ok("$n closes by a touch on its Back", k.s.page == null && !k.s.settingsOpen, k.s.page) }
            k.ui { k.s.eventsOpen = true }; k.settle(1800); k.shot("open_events"); k.touch("Back"); k.settle(1200); ok("events close by a touch on their Back", !k.s.eventsOpen) }
        k.step("one balance") { theme(Skin.FLICKBOOK, false); val now = Regex("₹[0-9,]*[0-9]"); k.reveal("HDFC"); val home = plain(k.nodes().filter { it.config.contains(SemanticsActions.OnClick) && k.words(it).let { w -> w.contains("HDFC") && w.contains("₹") } }.minByOrNull { it.size.width * it.size.height }?.let { k.words(it) } ?: ""); k.log("HOME $home"); k.shot("balance_home")
            val a = now.find(home)?.value; k.ui { k.s.open(Page.Account(k.s.rows.first { it.account.contains("0001") }.account)) }; k.waitFor(9000) { k.has("account-figure") }; k.settle(1500); val page = plain(said("account-figure")); k.log("PAGE $page"); k.shot("balance_page"); k.back(); k.settle(900)
            k.ui { k.s.stage = Stage.ACCOUNTS }; k.settle(2500); val linked = plain(k.allText()); k.log("LINKED " + linked.take(500)); k.shot("balance_linked"); ok("Home and the page agree", a != null && page.contains(a), "$a / $page"); ok("and Linked accounts", a != null && linked.contains(a)); ok("Home says the bank's own word", home.contains("1,48,210"), home); k.back() }
        k.step("search every month") { theme(Skin.FLICKBOOK, false); k.nav(Tab.PAYEES); k.settle(2500); hit("Search payments"); k.settle(900); k.type("pay-search", "lifestyle"); k.settle(1800); val t = plain(k.allText()); ok("says where it looked", t.contains("in all months"), t.take(600)); ok("finds October's and September's", t.contains("2,240") && t.contains("1,310")); k.shot("search")
            k.touch("Lifestyle"); k.settle(1500); k.shot("search_opened"); k.log("OPENED " + plain(k.words(k.roots().last())).take(200)) ; k.back(); k.settle(900); ok("still searching after Back", plain(k.allText()).contains("in all months")); k.type("pay-search", "zzqq"); k.settle(1500); k.shot("search_none"); k.log("NONE " + plain(k.allText()).takeLast(400)) }
        k.step("paid in cash") { theme(Skin.FLICKBOOK, false); val was = month(); bills(); k.reveal("House help"); hit("Mark paid"); k.settle(400); k.shot("offer"); ok("offers to add it", plain(k.allText()).contains("Add ₹4,000 to spending"), plain(k.allText()).takeLast(300)); ok("nothing added yet", month() == was)
            hit("to spending"); k.settle(1500); k.shot("added"); ok("added once", month() == was + 4000, "${month()} was $was"); k.log("ROW " + k.s.rows.firstOrNull { it.id.startsWith("billpaid-") }); hit("Undo"); k.settle(1500); ok("Undo takes it back", month() == was, "${month()} was $was") }
        k.step("again, then the bank's message") { bills(); val was = month(); val b = k.s.reminders.first { it.counterparty == "Cook" }; hit("Cook"); k.settle(1500); k.shot("cook"); hit("Mark paid"); k.settle(500); k.shot("cook_offer"); ok("offers on the bill's page too", plain(k.allText()).contains("Add ₹2,500 to spending")); hit("to spending"); k.settle(1500); ok("added", month() == was + 2500, "${month()} was $was")
            k.shot("cook_added"); live(upi("LAKSHMI DEVI", "2500.00", Dates.today(), 14, 45).copy(date = System.currentTimeMillis())); ok("the bank's message takes its place", month() == was + 2500 && k.s.rows.none { it.id.startsWith("billpaid-") }, "${month()} was $was " + k.s.rows.filter { it.amount == 2500.0 }); k.log("BILL ${b.id} " + k.s.reminderState[b.id])
            k.launch(); k.settle(2500); ok("and after a restart", month() == was + 2500, "${month()} was $was"); k.shot("home_after") }
        k.step("added, then not paid after all") { bills(); k.reveal("Electricity"); val was = month(); hit("Electricity"); k.settle(1500); hit("Mark paid"); k.settle(500); hit("to spending"); k.settle(1500); ok("added", month() == was + 2140, "${month()} was $was"); k.shot("elec_paid"); k.settle(6000); k.back(); bills(); k.reveal("Electricity"); hit("Electricity"); k.settle(1500); k.shot("elec_page"); hit("not paid"); k.settle(1500); k.shot("elec_not"); ok("not paid takes it out", month() == was, "${month()} was $was") }
        k.step("hidden amounts") { theme(Skin.FLICKBOOK, false); k.nav(Tab.LEDGER); hit("Hide amounts"); k.settle(900); k.reveal("HDFC"); k.shot("hidden_banks"); bills(); k.reveal("Electricity"); hit("Electricity"); k.settle(1200); hit("Mark paid"); k.settle(500); k.shot("hidden_offer"); ok("no amount in the offer", !plain(k.allText()).contains("Add ₹")); hit("Undo") }
    }
}
