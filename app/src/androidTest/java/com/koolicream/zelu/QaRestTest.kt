package com.koolicream.zelu

import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.junit.Test
import org.junit.runner.RunWith

// The testers' other faults: one picture of every place that changed. Phone date 20 Dec 2026, 2:30 PM. look = flick_light | chit_dark
@RunWith(AndroidJUnit4::class)
class QaRestTest {
    private val args = InstrumentationRegistry.getArguments(); private val v = args.getString("v") ?: "rest"; private val look = args.getString("look") ?: "flick_light"
    private val k = QaKit(v); private val den get() = k.app.resources.displayMetrics.density
    private val H = "AX-HDFCBK-S"; private var ref = 636200000100
    private fun at(d: String, h: Int, m: Int) = Dates.parse(d).apply { set(java.util.Calendar.HOUR_OF_DAY, h); set(java.util.Calendar.MINUTE, m) }.timeInMillis
    private fun upi(to: String, a: String, d: String, h: Int, m: Int) = RawSms(H, "Sent Rs.$a\nFrom HDFC Bank A/C *0001\nTo $to\nOn ${d.substring(8)}/${d.substring(5, 7)}/26\nRef ${ref++}\nNot You?\nCall 18000000000/SMS BLOCK UPI to 7300000000", at(d, h, m))
    private fun messages(): List<RawSms> = listOf(
        RawSms(H, "Update! INR 1,60,000.00 deposited in HDFC Bank A/c XX0001 on 27-NOV-26 for SALARY. Avl bal INR 1,64,210.00.", at("2026-11-27", 9, 30)),
        RawSms(H, "UPDATE: INR 16,000.00 debited from HDFC Bank XX0001 on 01-DEC-26. Info: UPI-RENT. Avl bal:INR 1,48,210.00", at("2026-12-01", 10, 5)),
        upi("LIFESTYLE STORES", "2240.00", "2026-10-12", 20, 12), upi("SRI BALAJI KIRANA", "860.00", "2026-10-14", 9, 12), upi("LIFESTYLE STORES", "1310.00", "2026-09-05", 19, 2)) +
        (2..19).map { n -> upi(listOf("SRI BALAJI KIRANA", "SWIGGY", "BLINKIT", "MEDPLUS")[n % 4], "${900 + (n * 397) % 1900}.00", "2026-12-%02d".format(n), 13, 10 + n) } + (3..25).map { n -> upi(listOf("SRI BALAJI KIRANA", "SWIGGY", "BLINKIT")[n % 3], "${200 + (n * 397) % 1400}.00", "2026-11-%02d".format(n), 13, 10 + n) }
    private val loan = (0..5).map { n -> val d = listOf("2026-12-05", "2026-11-05", "2026-10-05", "2026-09-05", "2026-08-05", "2026-07-05")[n]
        RawSms(H, "Your HDFC Bank A/c XX0001 is debited for INR 18,450.00 on ${d.substring(8)}-${listOf("DEC", "NOV", "OCT", "SEP", "AUG", "JUL")[n]}-26 towards EMI of Loan A/c 45671234. Avl bal: INR 90,000.00", at(d, 7, 5)) }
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

    private fun start() = theme(if (look.startsWith("chit")) Skin.CHIT_BOARD else Skin.FLICKBOOK, look.endsWith("dark"))
    /** Opens something, takes its picture and closes it with Back. */
    private fun see(name: String, pages: Int = 1, back: Int = 1, open: () -> Unit) { k.step(name) { open(); k.settle(1500); k.shot(name, pages); repeat(back) { k.back(); k.settle(700) } } }
    private fun said1(): String = plain(k.allText())

    @Test fun months() {
        k.png = true
        k.step("seed") { k.seed(messages() + loan) { c -> MonthCycle.save(c, MonthCycle.Rule(payday = true, fixed = true, day = 27)); Storage.saveMonthlyBudget(c, 90000.0) } }
        k.step("a date") { start(); k.ui { k.s.monthCycleOpen = true }; k.settle(3000); k.shot("month_date"); ok("Continue is there", node0("Continue")) }
        k.step("a working day") { hit("Use the last working day"); k.settle(2500); k.shot("month_working"); ok("Continue is there", node0("Continue")); hit("Saturday"); k.settle(500); hit("Continue"); k.settle(2500); k.shot("month_saved"); ok("saved", !MonthCycle.rule.fixed && MonthCycle.rule.payday && MonthCycle.rule.sat) }
        k.log("END")
    }
    /** On the screen, not only in the page. */
    private fun node0(w: String): Boolean { val high = k.app.resources.displayMetrics.heightPixels; return k.nodes().any { it.config.contains(SemanticsActions.OnClick) && k.words(it).contains(w, true) && it.boundsInWindow.let { b -> b.height > 40 && b.bottom <= high + 200 } } }

    @Test fun days() {
        k.png = true
        k.step("seed") { k.seed(messages() + loan) { c -> MonthCycle.save(c, MonthCycle.Rule(payday = true, fixed = true, day = 27)); Storage.saveMonthlyBudget(c, 90000.0)
            Storage.addManualReminder(c, "House help", 4000.0, "2026-12-15", true); Thread.sleep(4); Storage.addManualReminder(c, "Netflix", 199.0, "2026-12-22", true) } }
        fun sheet(day: String) = said1().contains("spent, 1 payment") && said1().contains(day)
        k.step("a day") { start(); k.nav(Tab.SPEND); k.settle(3500); k.reveal("Calendar"); k.settle(800); k.shot("ins"); hit("14 Dec, "); k.settle(1500); k.shot("day_pay"); ok("the day's sheet is open", sheet("Monday 14 Dec"), said1().takeLast(300)) }
        k.step("its payment") { hit("Blinkit"); k.settle(2000); k.shot("day_payment"); ok("the payment opened", k.s.detailRow?.date == "2026-12-14", k.s.detailRow?.date); k.back(); k.settle(1500); ok("back in Insights", k.s.view == Tab.SPEND && k.s.detailRow == null) }
        k.step("a day with a bill") { hit("15 Dec, "); k.settle(1500); k.shot("day_bill"); ok("the bill is in it", said1().contains("House help, ")); hit("Close"); k.settle(1200); ok("closed", !said1().contains("House help, Not paid, ")); k.shot("day_closed") }
        k.step("a day to come") { hit("22 Dec, "); k.settle(1500); k.shot("day_next"); ok("its bill", said1().contains("Netflix, To pay")); k.back(); k.settle(1000) }
        for (p in listOf("3", "12", "all", "year")) k.step("period $p") { k.ui { k.s.showOnHome(HomePeriod(p)) }; k.settle(3000); k.reveal("Calendar"); k.settle(800); k.shot("period_$p"); k.log("PERIOD $p: " + Regex("[0-9]+ [A-Z][a-z]+[^|]{0,5} – [0-9]+ [A-Z][a-z]+( [’0-9]+)?").findAll(said1()).map { it.value }.distinct().toList()) }
        k.log("END")
    }

    @Test fun rest() {
        k.png = true; k.log("today ${Dates.today()} ${k.app.resources.displayMetrics} text ${k.app.resources.configuration.fontScale}")
        k.step("seed") { k.seed(messages() + loan + listOf(upi("LAKSHMI DEVI", "2500.00", "2026-12-14", 9, 5), upi("LAKSHMI DEVI", "700.00", "2026-12-19", 9, 5), upi("GREENSOCIETY", "1200.00", "2026-12-18", 11, 5))) { c ->
            MonthCycle.save(c, MonthCycle.Rule(payday = true, fixed = true, day = 27)); Storage.saveMonthlyBudget(c, 90000.0)
            Storage.addManualReminder(c, "House help", 4000.0, "2026-12-15", true); Thread.sleep(4); Storage.addManualReminder(c, "Netflix", 199.0, "2026-12-22", true); Thread.sleep(4); Storage.addManualReminder(c, "Broadband", 1180.0, "2026-12-26", true); Thread.sleep(4); Storage.addManualReminder(c, "Electricity", 2140.0, "2026-12-24", true) } }
        k.step("home") { start(); k.shot("home", 3) }
        see("period") { k.nav(Tab.LEDGER); k.tapTagAny("home-period") }
        see("menu", 2) { hit("Menu") }
        k.step("add") { k.nav(Tab.LEDGER); k.ui { k.s.addNew = true }; k.settle(1200); for (x in listOf("2", "5", "0")) k.key(x); k.type("add-note", "sabzi"); k.back(); k.settle(900); if (!k.has("add-amount")) k.log("FAILED Back closed Add"); k.shot("add")
            hit("Another day"); k.settle(2000); k.shot("add_full"); val t = said1() + (node("add-amount")?.config?.getOrNull(SemanticsProperties.EditableText)?.text ?: ""); ok("the longer form keeps the amount", t.contains("250"), t.take(300)); ok("and the note", k.nodes().any { it.config.getOrNull(SemanticsProperties.EditableText)?.text == "sabzi" })
            k.ui { k.s.addFull = false }; k.settle(900) }
        k.step("add saved") { val n = k.s.rows.size; k.ui { k.s.addNew = true }; k.settle(1200); for (x in listOf("1", "5", "0", "0")) k.key(x); k.key("Save payment"); k.settle(700); k.shot("add_saved"); k.settle(400); k.shot("add_glow"); k.settle(2500); k.shot("add_after"); ok("one more payment", k.s.rows.size == n + 1) }
        k.step("payments") { start(); k.nav(Tab.PAYEES); k.settle(2000); k.shot("payments", 3) }
        k.step("chips") { k.nav(Tab.LEDGER); k.nav(Tab.PAYEES); k.settle(1500); k.toEnd("pay-chips"); k.settle(400); k.shot("chips_end") }
        k.step("naming") { start(); k.nav(Tab.PAYEES); k.settle(1500); hit("Name them"); k.settle(1500); k.shot("naming"); k.nodes().last { it.config.contains(SemanticsActions.OnClick) && k.words(it).contains("Food") && k.words(it).length < 12 }.let { n -> k.onUi { n.config[SemanticsActions.OnClick].action?.invoke() } }; k.settle(1500); k.shot("naming_two"); ok("offers Undo", said1().contains("Undo")); hit("Undo"); k.settle(1000); k.shot("naming_undone"); hit("Something else"); k.settle(1200); k.shot("naming_more"); k.nodes().last { it.config.contains(SemanticsActions.OnClick) && k.words(it).contains("Rent") && k.words(it).length < 12 }.let { n -> k.onUi { n.config[SemanticsActions.OnClick].action?.invoke() } }; k.settle(1500); k.shot("naming_rent"); ok("filed as Rent", k.s.rows.any { (it.counterparty ?: "").contains("Greensociety", true) && it.category == "Rent" } || k.s.rows.any { (it.counterparty ?: "").contains("Lakshmi", true) && it.category == "Rent" }); k.back(); k.settle(800) }
        see("filter") { hit("Filter") }
        k.step("payment") { start(); k.nav(Tab.PAYEES); k.ui { k.s.openPayment(k.s.rows.first { (it.counterparty ?: "").contains("Swiggy", true) }) }; k.settle(1800); k.shot("payment", 3); k.back(); k.settle(900) }
        k.step("shop") { k.ui { k.s.openShop(k.s.rows.first { (it.counterparty ?: "").contains("Swiggy", true) }.counterparty!!) }; k.settle(1800); k.shot("shop", 2); k.back(); k.settle(900) }
        k.step("insights") { start(); k.nav(Tab.SPEND); k.settle(2500); k.shot("insights", 5) }
        k.step("bills") { start(); bills(); k.shot("bills", 3)
            val b = node("bill-bar"); if (b == null) k.log("FAILED no bar") else { val y = b.positionOnScreen.y + b.size.height * 0.75f; ok("the bar is one button", (b.config.getOrNull(SemanticsProperties.ContentDescription)?.joinToString() ?: "").contains("paid")) } }
        k.step("bar slides") { start(); bills(); k.settle(1500); val b = node("bill-bar"); if (b != null) k.swipe(b.positionOnScreen.x + b.size.width * 0.1f, b.positionOnScreen.x + b.size.width * 0.6f, b.positionOnScreen.y + b.size.height * 0.75f, true) { k.shot("bar_slide") }; k.settle(1200); k.shot("bar_went") }
        k.step("ticket read") { start(); bills(); val n = k.nodes().firstOrNull { it.config.contains(SemanticsActions.OnClick) && it.config.getOrNull(SemanticsActions.OnClick)?.label?.startsWith("Open House help") == true }; ok("the amount is read with the name", n != null && plain(k.words(n)).contains("4,000"), n?.let { k.words(it) }) }
        k.step("bill page") { start(); bills(); k.reveal("House help"); hit("Open House help"); if (!k.has("bill-page")) hit("House help"); k.settle(1500); k.shot("bill", 2); k.back(); k.settle(900) }
        k.step("loan page") { start(); k.nav(Tab.LEDGER); k.nav(Tab.DUES); k.settle(2000); k.reveal("loan"); hit("loan"); k.settle(1500); k.shot("loan", 2); if (k.has("bill-page")) { hit("Leave EMIs out"); k.settle(600); k.shot("loan_out"); hit("Undo"); k.settle(600); ok("Undo counts them again", !k.s.excludeEmi) }; k.back(); k.settle(900) }
        see("add_bill", 2) { start(); bills(); k.ui { BillsUi.add = BillDraft() } }
        see("settings", 2) { start(); k.ui { k.s.settingsOpen = true } }
        see("more_settings", 2) { start(); k.ui { k.s.settingsOpen = true } }
        see("categories", 2) { start(); k.ui { k.s.catsOpen = true } }
        see("categories_in") { start(); k.ui { k.s.catsOpen = true }; k.settle(900); hit("Income") }
        see("budgets", 2) { start(); k.ui { k.s.budgetsOpen = true } }
        see("help") { start(); k.ui { k.s.helpOpen = true } }
        see("linked") { start(); k.ui { k.s.stage = Stage.ACCOUNTS } }
        k.log("left the app: " + k.external.joinToString(" ;; ")); k.log("END")
    }
}
