package com.koolicream.zelu

import androidx.compose.ui.semantics.SemanticsActions
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Test
import org.junit.runner.RunWith

// Pictures of the four main screens and what opens from them, on data copied from the design page. The phone's date is 29 Dec 2026.
@RunWith(AndroidJUnit4::class)
class QaLookTest {
    private val args = InstrumentationRegistry.getArguments()
    private val v = args.getString("v") ?: "look"
    private val dark = args.getString("dark") == "1"
    private val only = (args.getString("areas") ?: "home,payments,insights,bills").split(",")
    private val now = QaDesign.on(2026, 12, 29, 14, 5)
    private lateinit var k: QaKit
    private fun tab(t: Tab) { k.ui { k.go(t); k.s.period = "month"; k.s.month = "2026-12" }; k.settle(900) }
    private fun row(f: (Row) -> Boolean) = k.s.rows.newestFirst().firstOrNull(f)
    private fun shot(n: String, p: Int = 1) = k.shot(n, p)
    private fun st(n: String, f: () -> Unit) = k.step(n, f)
    /** Presses for real, by touch, in the middle of the first button with these words. */
    private fun touch(w: String): Boolean = k.touch(w)
    private fun swipe(x1: Float, x2: Float, y: Float, hold: Boolean = false) = k.swipe(x1, x2, y, hold)

    private fun seed(msgs: List<RawSms>, extra: (android.content.Context) -> Unit = {}) { k.seed(msgs, dark, name = "Meera", extra = extra); k.launch(); k.log("today ${Dates.today()} words " + k.allText().take(300)) }

    @Test fun look() {
        k = QaKit(v)
        k.log("sdk ${android.os.Build.VERSION.SDK_INT} ${k.app.resources.displayMetrics} font ${k.app.resources.configuration.fontScale} dark $dark")
        st("seed main") { seed(QaDesign.main(now)) { QaDesign.extra(it) } }
        st("payments tab as a person opens it") { k.ui { k.go(Tab.LEDGER) }; k.nav(Tab.PAYEES); shot("payments_real") }
        if ("home" in only) home()
        if ("payments" in only) payments()
        if ("insights" in only) insights()
        if ("bills" in only) bills()
        if (args.getString("stress") != "0") {
            st("seed stress") { seed(QaDesign.stress(now)) { c -> QaDesign.extra(c); Storage.addManualReminder(c, "Annual maintenance charges for the co-operative housing society", 1234567.0, "2026-12-30", true)
                Storage.loadRows(c).firstOrNull { it.amount == 1240.0 }?.let { Storage.setEvent(c, it.id, "Grandparents golden anniversary and family reunion") } } }
            for ((n, t) in tabs) st("stress $n") { tab(t); shot("stress_$n", if (n == "payments") 4 else 7) }
            st("stress payment") { val r = row { it.amount == 12345678.0 }!!; k.ui { k.s.detailRow = r }; shot("stress_payment", 3); k.ui { k.s.detailRow = null } }
            st("stress events") { k.ui { k.s.eventsOpen = true }; shot("stress_events", 2); k.ui { k.s.eventsOpen = false } }
        }
        k.log("END")
    }
    private val tabs = listOf("home" to Tab.LEDGER, "payments" to Tab.PAYEES, "insights" to Tab.SPEND, "bills" to Tab.DUES)

    private fun home() {
        st("home") { tab(Tab.LEDGER); shot("home", 5) }
        st("home earlier") { k.ui { k.s.month = "2026-11" }; k.settle(900); shot("home_nov", 3); k.ui { k.s.month = "2026-12" } }
        st("home over") { k.ui { k.s.monthlyBudget = 20000.0 }; k.settle(900); shot("home_overbudget", 2) }
        st("home fast") { k.ui { k.s.monthlyBudget = 43500.0 }; k.settle(900); shot("home_fast", 2) }
        st("home nobudget") { k.ui { k.s.monthlyBudget = 0.0 }; k.settle(900); shot("home_nobudget", 2); k.ui { k.s.monthlyBudget = 55000.0 } }
        st("home period") { tab(Tab.LEDGER); k.tap("Change period"); shot("home_period"); k.back() }
        st("home hidden") { k.ui { Privacy.setBalance(k.app, true) }; shot("home_hidden", 4); k.ui { Privacy.setBalance(k.app, false) } }
        st("menu") { k.ui { k.s.menuSection = null; k.s.menuOpen = true }; shot("menu", 4); k.ui { k.s.menuOpen = false } }
        for (sec in listOf("Money", "Accounts", "Bank messages", "Alerts", "Backup and privacy", "Look", "Help")) st("menu $sec") { k.ui { k.s.menuSection = sec; k.s.menuOpen = true }; shot("menu_${sec.replace(" ", "_")}", 2); k.ui { k.s.menuOpen = false; k.s.menuSection = null } }
        st("menu search") { k.ui { k.s.menuOpen = true }; k.tap("Search"); k.type("", "budget"); shot("menu_search"); k.ui { k.s.menuOpen = false } }
        val flags: List<Pair<String, (AppState, Boolean) -> Unit>> = listOf("theme" to { s, o -> s.themeOpen = o }, "export" to { s, o -> s.exportOpen = o }, "month_start" to { s, o -> s.monthCycleOpen = o },
            "budgets" to { s, o -> s.budgetsOpen = o }, "monthly_budget" to { s, o -> s.budgetDlg = o }, "categories" to { s, o -> s.catsOpen = o }, "help" to { s, o -> s.helpOpen = o }, "privacy" to { s, o -> s.privacyOpen = o },
            "report" to { s, o -> s.reportOpen = o }, "backup_password" to { s, o -> s.backupPwOpen = o }, "erase" to { s, o -> s.eraseOpen = o }, "read_again" to { s, o -> s.fullConfirm = o })
        for ((n, f) in flags) st("dialog $n") { k.ui { f(k.s, true) }; k.settle(700); shot("dialog_$n", 3); k.ui { f(k.s, false) } }
        st("undo bar") { tab(Tab.LEDGER); k.ui { k.s.deletePayment(row { it.amount == 281.0 }!!) }; Thread.sleep(400); shot("home_undo_bar"); k.tap("Undo"); k.settle(900) }
        st("accounts") { k.ui { k.s.open(Page.Account("HDFC 5512")) }; k.settle(900); shot("page_account", 4); k.ui { while (k.s.back()) { } } }
        st("events") { k.ui { k.s.eventsOpen = true }; shot("events", 2); k.tap("Recent"); shot("events_recent", 2); k.ui { k.s.eventsOpen = false } }
        st("event") { k.ui { k.s.open(Page.Event("Travel – Hyderabad")) }; k.settle(900); shot("event", 3); k.tap("budget"); shot("event_budget"); k.back(); k.ui { while (k.s.back()) { } } }
        st("event new") { k.ui { k.s.newEventOpen = true }; shot("event_new", 2); k.type("", "Diwali at home"); shot("event_new_named"); k.ui { k.s.newEventOpen = false } }
    }

    private fun payments() {
        st("payments") { tab(Tab.PAYEES); shot("payments", 9) }
        st("payments sort") { tab(Tab.PAYEES); k.tap("Sort"); k.settle(900); shot("payments_unsorted", 2); k.tap("Sort") }
        st("payments search") { tab(Tab.PAYEES); k.tap("Search"); k.settle(700); shot("payments_search", 2); k.back(); k.tap("Filter"); k.settle(700); shot("payments_filter", 2); k.back(); k.ui { k.s.controlsOpen = false } }
        st("payments filtered") { k.ui { k.s.cat = "Food"; k.s.type = "expense" }; k.settle(900); shot("payments_filter_on", 2); k.ui { k.s.query = "zzzz" }; k.settle(900); shot("payments_none"); k.ui { k.s.query = ""; k.s.cat = "All"; k.s.type = "all" } }
        for ((n, r) in listOf("bigbasket" to row { it.amount == 375.0 && it.date == "2026-12-29" }, "unsorted" to row { it.amount == 1850.0 }, "in" to row { it.amount == 2000.0 && it.direction == Dir.CREDIT })) st("payment $n") {
            tab(Tab.PAYEES); k.ui { k.s.detailRow = r }; k.settle(700); shot("payment_$n", 4)
            if (n == "bigbasket") { k.tap("Category"); k.settle(700); shot("payment_category", 3); k.type("", "qwer"); shot("payment_category_none"); k.back() }
            k.ui { k.s.detailRow = null } }
        st("split") { val r = row { it.amount == 1240.0 }!!; k.ui { k.s.groups = mapOf("Flat" to listOf("Meera", "Arjun")); k.s.splitChoice = r }; shot("split_choice"); k.ui { k.s.splitChoice = null; k.s.peopleSplitFor = r }; k.settle(700); shot("split_one")
            k.tap("Add people"); k.settle(500); shot("split_people"); k.tap("Add"); k.settle(300); k.tap("Add"); k.back(); k.settle(500); shot("split_equal"); k.tap("Amounts"); shot("split_amounts"); k.tap("Shares"); shot("split_shares"); k.ui { k.s.peopleSplitFor = null } }
        st("paid back") { val r = row { it.amount == 1240.0 }!!; k.ui { k.s.savePeopleSplit(r, 413.34, listOf("Meera" to 413.33, "Arjun" to 413.33), null) }; k.settle(1500); k.ui { k.s.paidBackFor = row { it.id.substringBefore('#') == r.id.substringBefore('#') } ?: r }; k.settle(700); shot("paid_back", 2); k.ui { k.s.paidBackFor = null } }
        st("add") { tab(Tab.PAYEES); k.ui { k.s.addNew = true }; k.settle(900); shot("add", 2); k.type("Amount", "1234.5"); shot("add_amount"); k.tap("Received"); shot("add_received"); k.ui { k.s.addNew = false } }
        for ((n, p) in listOf("payee_bigbasket" to Page.Payee("BigBasket"), "payee_long" to Page.Payee("PARADISE BIRYANI HYDERABAD"))) st("page $n") { k.ui { k.go(Tab.LEDGER); k.s.open(p) }; k.settle(900); shot(n, 3); k.ui { while (k.s.back()) { } } }
        st("income page") { k.ui { k.go(Tab.LEDGER); k.s.open(Page.Income(row { it.kind == Kind.INCOME }?.counterparty ?: "")) }; k.settle(900); shot("page_income", 2); k.ui { while (k.s.back()) { } } }
    }

    private fun insights() {
        st("insights dec") { tab(Tab.SPEND); k.settle(1200); shot("insights", 7) }
        for ((n, m) in listOf("nov" to "2026-11", "oct" to "2026-10", "feb" to "2026-02")) st("insights $n") { tab(Tab.SPEND); k.ui { k.s.month = m }; k.settle(1200); shot("insights_$n", 6) }
        for (p in listOf("3m", "6m", "year")) st("insights $p") { tab(Tab.SPEND); k.ui { k.s.period = p }; k.settle(1300); shot("insights_$p", 6) }
        st("insights period") { tab(Tab.SPEND); k.tap("Change period"); shot("insights_period"); k.back() }
        for (d in listOf(13, 5, 18, 29, 30, 25, 1)) st("day $d") { tab(Tab.SPEND); k.relaunchTop(); k.reveal("$d December", "$d Dec"); if (k.touch("$d Dec")) { k.settle(700); shot("day_$d"); k.back(); k.settle(300) } else k.log("no day $d") }
        st("bills strip") { tab(Tab.SPEND); k.relaunchTop(); k.reveal("bill", "bill"); if (k.touch("bill")) { k.settle(700); shot("calendar_bills"); k.back() } }
        st("flip") { tab(Tab.SPEND); k.relaunchTop(); k.reveal("Previous month", "Previous month"); k.sh("settings put global animator_duration_scale 1"); k.settle(400); k.onUi { k.s.month = "2026-11" }; k.burst("flip", 14); k.sh("settings put global animator_duration_scale 0"); k.settle(800); shot("calendar_nov"); k.tap("Next month"); k.settle(800) }
        st("story") { tab(Tab.SPEND); k.relaunchTop(); k.reveal("1 of ", "1 of "); for (i in 1..6) { shot("story_$i"); if (!k.swipeOn("$i of ")) break; k.settle(700) } }
        st("story oct") { tab(Tab.SPEND); k.ui { k.s.month = "2026-10" }; k.settle(900); k.relaunchTop(); k.reveal("1 of ", "1 of "); for (i in 1..6) { shot("story_oct_$i"); if (!k.swipeOn("$i of ")) break; k.settle(700) } }
        for (c in listOf("Food", "Health", "Entertainment")) st("category $c") { tab(Tab.SPEND); k.ui { k.s.open(Page.Category(c)) }; k.settle(900); shot("category_$c", 3); k.ui { k.s.budgetFor = c }; k.settle(500); shot("limit_$c"); k.ui { k.s.budgetFor = null }; k.ui { while (k.s.back()) { } } }
    }

    private fun bills() {
        st("bills") { tab(Tab.DUES); shot("bills", 6) }
        st("bills fold") { tab(Tab.DUES); k.reveal(" paid", " paid"); k.tap(" paid"); k.settle(500); shot("bills_paid_open") }
        st("bills swipe") { tab(Tab.DUES); k.relaunchTop(); k.reveal("Jio", "Jio"); k.swipeRow("Jio", 0.35f, true) { shot("bills_swipe_half") }; k.settle(600) }
        st("bills undo") { tab(Tab.DUES); k.relaunchTop(); k.reveal("Jio", "Jio"); k.swipeRow("Jio", 0.8f, false) { }; Thread.sleep(700); shot("bills_undo"); k.tap("Undo"); k.settle(900) }
        st("bills cards") { tab(Tab.DUES); k.relaunchTop(); k.reveal("Open card", "Open card"); shot("bills_cards"); k.tap("Open card"); k.settle(900); shot("card_page", 5); k.ui { while (k.s.back()) { } } }
        for (a in listOf("HDFC CC 4821", "ICICI CC 0937")) st("card $a") { k.ui { k.s.open(Page.Card(a)) }; k.settle(900); shot("card_" + a.takeLast(4), 4); k.ui { while (k.s.back()) { } } }
        st("bills pay") { tab(Tab.DUES); k.relaunchTop(); k.tap("Pay"); k.settle(700); shot("bills_pay"); k.back() }
        st("bills add") { tab(Tab.DUES); k.tap("Add bill"); k.settle(700); shot("bills_add", 2); k.type("", "House help"); shot("bills_add_named"); k.back(); k.back() }
        st("bills past") { tab(Tab.DUES); k.ui { k.s.month = "2026-11" }; k.settle(900); shot("bills_nov", 4); k.ui { k.s.month = "2026-03" }; k.settle(900); shot("bills_mar", 2) }
        st("bills range") { k.ui { k.s.period = "3m" }; k.settle(900); shot("bills_3m", 3) }
        st("bills all paid") { tab(Tab.DUES); k.ui { k.s.reminders.forEach { r -> k.s.markReminder(r.id, true) } }; k.settle(1500); shot("bills_allpaid", 3); k.ui { k.s.reminders.forEach { r -> k.s.markReminder(r.id, false) } }; k.settle(900) }
        if (args.getString("stress") != "0") { st("seed cards") { seed(QaDesign.cards5(now)) { QaDesign.extra(it) } }; st("cards 5") { tab(Tab.DUES); k.reveal("Open card", "Open card"); shot("bills_cards5"); } }
    }

    /** No messages at all, then no permission, then a few typed payments. */
    @Test fun empty() {
        k = QaKit(v)
        val hand = args.getString("hand") == "1"; k.skipIntro = true
        st("seed empty") { seed(emptyList()) { c -> if (hand) for ((i, p) in listOf("Food" to 161.0, "Groceries" to 375.0, "Travel" to 650.0, "Shopping" to 2499.0, "Food" to 410.0, "Bills" to 649.0).withIndex())
            Storage.addManualTxn(c, Row("man-$i", "2026-12-${29 - i}", paiseOf(p.second), Dir.DEBIT, listOf("Lunch", "Vegetables", "Auto", "Shoes", "Coffee", "Phone")[i], null, "Added by you", "manual", "Cash", Kind.EXPENSE, p.first, QaDesign.on(2026, 12, 29 - i)), null)
            if (hand) { Storage.addManualReminder(c, "Electricity", 1640.0, "2026-12-18", true); Thread.sleep(3); Storage.addManualReminder(c, "Jio", 399.0, "2026-12-31", true) } } }
        st("payments tab as a person opens it") { k.ui { k.go(Tab.LEDGER) }; k.nav(Tab.PAYEES); shot("payments_real") }
        for ((n, t) in tabs) st("empty $n") { tab(t); shot(n, 5) }
        if (hand) { st("not yet") { tab(Tab.DUES); k.tap("Not yet"); shot("bills_notyet") } } else {
            st("picker") { tab(Tab.DUES); if (k.tap("See all")) { k.settle(700); shot("picker_all", 3); k.type("", "qwer"); shot("picker_none"); k.back() }; k.tap("Rent"); k.settle(700); shot("picker_rent"); listOf("1", "8", "0", "0", "0").forEach { k.tap(it) }; shot("picker_rent_typed")
                k.back(); k.back() } }
        st("events") { k.ui { k.s.eventsOpen = true }; shot("events"); k.ui { k.s.eventsOpen = false } }
        k.log("END")
    }
}
