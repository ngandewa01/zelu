package com.koolicream.zelu

import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Test
import org.junit.runner.RunWith

// Pictures of every screen for the page "Zelu, all screens", on one set of made-up payments. Phone date 20 Dec 2026, 2:30 PM.
// Arguments: v = name, part = main | rest | first
@RunWith(AndroidJUnit4::class)
class QaMockTest {
    private val args = InstrumentationRegistry.getArguments(); private val v = args.getString("v") ?: "mock"; private val whole = args.getString("part") ?: "main"; private val part = whole.substringBefore("-")
    private lateinit var k: QaKit
    private val B = "HDFC 5997"; private val S = "SBI 2210"; private val I = "ICICI 8834"; private val H = "HDFC CC 1291"; private val C = "ICICI CC 7003"
    private fun lines(n: String) = InstrumentationRegistry.getInstrumentation().context.assets.open(n).bufferedReader().readLines().filter { it.isNotBlank() }.map { it.split("\t") }
    private fun ms(date: String, time: String): Long { val (t, ap) = time.split(" "); val (h, m) = t.split(":").map { it.toInt() }; return Dates.parse(date).timeInMillis + ((h % 12 + if (ap == "PM") 12 else 0) * 60L + m) * 60000 }
    private fun bill(c: android.content.Context, who: String, a: Double, due: String, paid: Boolean) { val was = Storage.loadReminders(c).map { it.id }.toSet(); Storage.addManualReminder(c, who, a, due, false); Thread.sleep(3)
        if (paid) Storage.loadReminders(c).firstOrNull { it.id !in was }?.let { Storage.setReminderDone(c, it.id, true); BillNotes.setMarked(c, it.id, due) } }
    private fun rs(a: Double) = java.text.DecimalFormat("#,##,##0.00").format(a)

    private fun fill(c: android.content.Context) {
        MonthCycle.save(c, MonthCycle.Rule(payday = true, fromEnd = true, n = 2)); Storage.saveMonthlyBudget(c, 60000.0); LeaveOutEmis.set(c, true)
        val acc = mapOf("cash" to "Cash", "yb" to B, "sb" to S, "sa" to I, "cc" to H); val out = ArrayList<Row>(); val events = ArrayList<Pair<String, String>>(); var n = 0; var card = 0
        fun row(d: String, t: String, who: String?, cat: String, a: Double, ac: String, kind: Kind, into: Boolean = kind == Kind.INCOME) { out += Row("mk" + n++, d, paiseOf(a), if (into) Dir.CREDIT else Dir.DEBIT, who, null, "", "sms", ac, kind, cat, ms(d, t)) }
        for (f0 in lines("ins_pays.tsv")) { val f = f0.toMutableList(); if (f[0] == "2026-12-19" && f[1] == "7:44 PM") f[1] = "1:44 PM"
            if (f[2] == "Home loan EMI") continue
            val kind = if (f[5] == "in") Kind.INCOME else if (f[5] == "tr") Kind.TRANSFER else if (f[7] == "0") Kind.IGNORE else Kind.EXPENSE
            val ac = if (f[9] == "cc" && ++card % 4 == 0) C else acc[f[9]] ?: f[9]
            row(f[0], f[1], f[2], if (f[3] == "?") "Unknown" else if (f[3] == "Transport") "Travel" else f[3], f[4].toDouble(), ac, kind); if (f[8] != "") events += out.last().id to f[8]
            if (kind == Kind.TRANSFER && f[2] == "Moved to Your bank") row(f[0], "10:06 AM", "Moved from ICICI", "Transfer", f[4].toDouble(), B, Kind.TRANSFER, true) }
        row("2026-12-20", "11:32 AM", "Burge", "Unknown", 166.96, B, Kind.EXPENSE)
        for (m in 0..11) { val y = if (m == 0) "2025-12" else "2026-%02d".format(m); row("$y-11", "9:05 AM", "HDFC Loan 0455", "EMI", 32400.0, B, Kind.EXPENSE); row("$y-05", "9:12 AM", "Kaveri Finance", "EMI", 7450.0, B, Kind.EXPENSE) }
        row("2026-12-11", "9:05 AM", "HDFC Loan 0455", "EMI", 32400.0, B, Kind.EXPENSE); row("2026-12-05", "9:12 AM", "Kaveri Finance", "EMI", 7450.0, B, Kind.EXPENSE)
        for (m in listOf("2026-07", "2026-08", "2026-09", "2026-10", "2026-11")) row("$m-22", "10:10 AM", "Asha Finance", "EMI", 5300.0, S, Kind.EXPENSE)
        // Each bank's own words, with the balance after it, so the bank's page can tell the balance beside every payment.
        val ends = mapOf(B to 62480.0, S to 24115.0, I to 118620.0); val done = HashMap<String, Row>(); val last = HashMap<String, Pair<Double, Long>>()
        for ((ac, end0) in ends) { var bal = end0; var first = true; var lost = false; for (r in out.filter { it.account == ac }.sortedByDescending { it.ms }) { val into = r.direction == Dir.CREDIT; val told = ac != B || r.date <= "2026-12-18"
            if (told && first) { first = false; last[ac] = bal to r.ms }; if (ac == B && !lost && r.date <= "2026-12-14") { lost = true; bal += 500.0 }
            val raw = "Rs.${rs(r.amount)} ${if (into) "credited to" else "debited from"} A/c XX${ac.takeLast(4)} ${if (into) "from" else "to"} ${r.counterparty}. UPI Ref ${(r.ms / 1000).toString().padStart(12, '0')}." + if (told) " Avl Bal Rs.${rs(bal)}" else ""
            done[r.id] = r.copy(raw = raw); bal += if (into) -r.amount else r.amount } }
        val all = out.map { r -> done[r.id] ?: r.copy(raw = if (r.account == "Cash") "Added by you" else "Rs.${rs(r.amount)} spent on Card XX${r.account.takeLast(4)} at ${r.counterparty}.") }
        for (f in lines("ins_bills.tsv")) if (f[0] == "0" && f[5] == "paid" && f[3] != "card" && f[2] != "Home loan") row(f[1], "9:00 AM", f[2], "Transfer", f[4].toDouble(), S, Kind.TRANSFER)
        Storage.saveRows(c, all + out.drop(all.size)); events.forEach { (id, e) -> Storage.setEvent(c, id, e) }
        for (f in lines("ins_bills.tsv")) if (f[2] != "Home loan") {
            if (f[3] != "card") bill(c, f[2], f[4].toDouble(), f[1], f[5] == "paid")
            else { val a = if (f[2] == "Credit card") H else C; val id = "mkcard-${f[1]}"; Storage.saveReminders(c, listOf(Reminder(id, f[1], f[4].toDouble(), 500.0, null, a, false, "Card bill", "sms"))); if (f[5] == "paid") { Storage.setReminderDone(c, id, true); BillNotes.setMarked(c, id, f[1]) } } }
        val now = ms("2026-12-20", "1:05 PM"); Storage.saveBalances(c, emptyMap(), last)
        Storage.saveLimits(c, mapOf("$H#total" to (200000.0 to now), H to (163400.0 to now), "$C#total" to (120000.0 to now), C to (104200.0 to now))); Storage.confirmShownAccounts(c)
    }

    private fun theme(dark: Boolean) = k.prefs("zelu_theme").edit().putString("colours", Skin.FLICKBOOK.label).putBoolean("dark", dark).commit()
    private fun open(dark: Boolean, tab: Tab = Tab.LEDGER) { theme(dark); PayNav.clear(); PayNav.shop = null; PayNav.from = null
        k.ui { BillsUi.off = 0; BillsUi.open = null; BillsUi.message = null; BillsUi.card = null; CardsFace.last = null; LoansFace.last = null }
        k.launch(); k.settle(2200); k.ui { k.s.showOnHome(HomePeriod()); k.s.view = Tab.LEDGER }; k.settle(1200)
        if (tab != Tab.LEDGER) { k.nav(tab); if (tab == Tab.SPEND) k.waitFor(15_000) { k.has("insights") }; if (tab == Tab.DUES) k.waitFor(9000) { k.has("bills") }; k.settle(2500) } }
    private fun big(w: String): Boolean { val n = k.nodes().filter { it.config.contains(SemanticsActions.OnClick) && k.words(it).contains(w) }.maxByOrNull { it.size.width * it.size.height } ?: run { k.log("NOTHING BIG $w"); return false }; k.onUi { n.config[SemanticsActions.OnClick].action?.invoke() }; k.settle(1800); return true }
    private fun key(w: String) { val n = k.nodes().lastOrNull { it.config.getOrNull(SemanticsProperties.ContentDescription)?.any { d -> d == w } == true && it.config.contains(SemanticsActions.OnClick) } ?: run { k.log("NO KEY $w"); return }; k.onUi { n.config[SemanticsActions.OnClick].action?.invoke() }; k.settle(300) }
    private fun row(f: (Row) -> Boolean) = k.s.rows.newestFirst().first(f)

    @Test fun mock() {
        k = QaKit(v); k.log("today ${Dates.today()} ${k.app.resources.displayMetrics} sdk ${android.os.Build.VERSION.SDK_INT}")
        if (part == "first") { first(); return }
        k.step("seed") { k.seed(emptyList()) { c -> fill(c) }; k.prefs("zelu_ui").edit().putBoolean("onboarded", true).commit(); LeaveOutEmis.set(k.app, true) }
        for (dark in listOf(false, true)) { val t = if (dark) "dark" else "light"; if ("-" in whole && !whole.endsWith(t)) continue
            fun shot(n: String) = k.shot("${n}_$t")
            if (part == "main") {
            k.step("main $t") { MockLook.five = false; open(dark); shot("home"); k.nav(Tab.PAYEES); k.settle(2500); shot("payments"); k.nav(Tab.SPEND); k.waitFor(15_000) { k.has("insights") }; k.settle(3000); shot("insights"); k.nav(Tab.DUES); k.waitFor(9000) { k.has("bills") }; k.settle(3000); shot("bills") }
            k.step("five $t") { MockLook.five = true; Class.forName("com.koolicream.zelu.InsightsLast").let { c -> val o = c.getDeclaredField("INSTANCE").apply { isAccessible = true }.get(null); c.getDeclaredField("shown").apply { isAccessible = true }.set(o, null) }; open(dark, Tab.SPEND); k.settle(1000); shot("insights5"); MockLook.five = false }
            k.step("payment $t") { open(dark); k.ui { k.s.openPayment(row { it.counterparty == "BigBasket" && it.kind == Kind.EXPENSE }) }; k.settle(2000); shot("payment"); k.back() }
            k.step("unnamed $t") { open(dark); k.ui { k.s.openPayment(row { it.counterparty == "Burge" }) }; k.settle(2000); shot("unnamed"); k.back() }
            k.step("shop $t") { open(dark); k.ui { k.s.openShop("BigBasket") }; k.settle(2000); shot("shop"); k.back() }
            k.step("category $t") { open(dark, Tab.SPEND); k.tap("Groceries"); k.settle(2500); shot("category"); k.back() }
            k.step("bill $t") { open(dark, Tab.DUES); big("Electricity"); k.settle(1200); shot("bill"); k.back() }
            k.step("loan $t") { open(dark, Tab.DUES); k.tapTag("loan-card"); k.settle(2200); shot("loan"); k.back() }
            k.step("bank $t") { open(dark); k.ui { k.s.open(Page.Account(B)) }; k.waitFor(9000) { k.has("account-figure") }; k.settle(2200); shot("bank"); k.back() }
            k.step("card $t") { open(dark, Tab.DUES); k.ui { BillsUi.card = H }; k.tap("Details"); k.settle(2200); shot("card"); k.back() }
            }
            if (part == "rest") {
                k.step("add $t") { open(dark); k.tapTag("add-transaction"); k.settle(1300); for (d in listOf("4", "8", "0")) key(d); k.settle(500); shot("add"); k.back(); k.settle(600); k.back() }
                k.step("naming $t") { open(dark, Tab.PAYEES); k.ui { k.s.namePayments() }; k.settle(1500); shot("naming"); k.tap("Something else"); k.settle(1300); shot("naming_all"); k.back(); k.back() }
                k.step("homeaccounts $t") { Storage.setAccountHidden(k.app, S, true); open(dark); k.reveal("Accounts"); k.tapTag("edit-accounts"); k.settle(1300); shot("homeaccounts"); k.back(); Storage.setAccountHidden(k.app, S, false) }
                k.step("how $t") { open(dark); k.ui { k.s.open(Page.Account(B)) }; k.waitFor(9000) { k.has("account-figure") }; k.settle(1500); k.tapTag("account-source"); k.settle(1300); shot("how"); k.back(); k.back() }
                k.step("eye $t") { open(dark); k.tap("Hide amounts"); k.settle(1200); shot("hidden"); k.tap("Show amounts") }
                for (f in 1..3) k.step("filters $f $t") { MockLook.filters = f; open(dark, Tab.PAYEES); shot("pay_f$f"); k.ui { PayNav.pick = PayPick(chip = "Groceries") }; k.settle(1500); shot("pay_f${f}_on"); open(dark); k.ui { k.s.open(Page.Account(B)) }; k.waitFor(9000) { k.has("account-figure") }; k.settle(1500); shot("bank_f$f"); k.back(); MockLook.filters = 1 }
                k.step("filteropen $t") { MockLook.open = "Show"; open(dark, Tab.PAYEES); k.tap("Filter"); k.settle(1300); shot("filter_open"); k.back(); MockLook.open = null }
                k.step("menu $t") { open(dark); k.tap("Menu"); k.settle(1200); shot("menu"); k.back() }
                k.step("settings $t") { open(dark); k.ui { k.s.settingsOpen = true }; k.settle(1300); shot("settings"); k.ui { k.s.settingsOpen = false } }
                k.step("more $t") { open(dark); k.ui { k.s.menuSection = null; k.s.menuOpen = true }; k.settle(1300); k.shot("more_$t", 2); k.ui { k.s.menuOpen = false } }
                k.step("search $t") { open(dark, Tab.PAYEES); k.tap("Search"); k.settle(1500); k.type("pay-search", "big"); k.settle(900); k.sh("input keyevent 111"); k.settle(1500); shot("search"); k.back(); k.back() }
                k.step("filter $t") { open(dark, Tab.PAYEES); k.tap("Filter"); k.settle(1300); shot("filter"); k.back() }
                k.step("period $t") { open(dark); k.tapTag("home-period"); k.settle(1200); shot("period"); k.back(); k.settle(600); k.tapTag("home-safe"); k.settle(1200); shot("safe"); k.back() }
                k.step("limit $t") { open(dark, Tab.DUES); if (!k.tap("Set limit")) k.tap("Limit"); k.settle(1300); shot("limit"); k.back() }
                k.step("addbill $t") { open(dark, Tab.DUES); if (!k.tap("Add a bill")) k.tap("Add bill"); k.settle(1300); shot("addbill"); k.back() }
                k.step("accounts $t") { open(dark); k.ui { k.s.stage = Stage.ACCOUNTS }; k.settle(1800); k.shot("accounts_$t", 2); k.ui { k.s.stage = Stage.APP } }
            }
        }
        k.log("left the app: " + k.external.joinToString(" ;; ")); k.log("END")
    }

    private fun first() { for (dark in listOf(false, true)) { val t = if (dark) "dark" else "light"
        for (st in listOf(Stage.NAME, Stage.MONTH, Stage.PERM, Stage.NOTIF)) k.step("stage $st $t") { k.wipe(); theme(dark); ZTheme.dark = dark; k.launch { k.roots().isNotEmpty() && RowOpen.app?.stage == Stage.NAME }; k.ui { ZTheme.dark = dark; RowOpen.app!!.stage = st }; k.settle(4500); k.shot("first_${st}_$t"); k.log("$st is ${RowOpen.app?.stage} " + k.allText().take(300)) }
        k.step("splash $t") { k.wipe(); theme(dark); ZTheme.dark = dark; k.scenario?.close(); k.scenario = androidx.test.core.app.ActivityScenario.launch(MainActivity::class.java); for (i in 0..11) { k.picture("splash${i}_$t"); Thread.sleep(150) } } }
        for (dark in listOf(false, true)) { val t = if (dark) "dark" else "light"
        k.step("scan $t") { k.wipe(); theme(dark); ZTheme.dark = dark; k.launch { k.roots().isNotEmpty() && RowOpen.app?.stage == Stage.NAME }; k.ui { RowOpen.app!!.let { it.scanTotal = 1840; it.scanDone = 1120; it.scanFound = 412; it.loading = true; it.stage = Stage.SCAN } }; for (i in 0..7) { k.picture("scan${i}_$t"); Thread.sleep(200) } } }
        k.log("END") }
}
