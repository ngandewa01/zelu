package com.koolicream.zelu

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Test
import org.junit.runner.RunWith

// A tour of every screen on made-up data. Arguments: v = a name for this set of pictures, dark, data (rich | hard | none | nosms).
@RunWith(AndroidJUnit4::class)
class QaTourTest {
    private val args = InstrumentationRegistry.getArguments()
    private val v = args.getString("v") ?: "base"
    private val dark = args.getString("dark") == "1"
    private val data = args.getString("data") ?: "rich"

    private fun day(n: Int) = Dates.shiftDays(Dates.today(), n)

    @Test fun tour() {
        val k = QaKit(v)
        k.log("today ${Dates.today()} sdk ${android.os.Build.VERSION.SDK_INT} ${k.app.resources.displayMetrics} font ${k.app.resources.configuration.fontScale}")
        k.step("seed") {
            val msgs = when (data) { "hard" -> QaData.hard(); "rich" -> QaData.rich(); else -> emptyList() }
            k.seed(msgs, dark, name = if (data == "hard") "Venkatanarasimharajuvaripeta Subramaniam" else "Asha") { c ->
                if (data == "rich") {
                    Storage.saveMonthlyBudget(c, 60000.0); Storage.setBudget(c, "Food", 6000.0); Storage.setBudget(c, "Groceries", 9000.0); Storage.setBudget(c, "Shopping", 4000.0)
                    val rows = Storage.loadRows(c)
                    rows.filter { it.kind == Kind.EXPENSE && it.date in day(-9)..day(-6) }.take(9).forEach { Storage.setEvent(c, it.id, "Goa trip") }
                    rows.filter { it.kind == Kind.EXPENSE && it.date in day(-45)..day(-40) }.take(5).forEach { Storage.setEvent(c, it.id, "Cousin's wedding") }
                    Storage.setEventBudget(c, "Goa trip", 5000.0)
                    rows.firstOrNull { it.kind == Kind.EXPENSE && it.category == "Food" }?.let { Storage.setNote(c, it.id, "Team lunch, split later") }
                    Storage.addManualReminder(c, "House help", 3000.0, day(8), true); Thread.sleep(5)
                    Storage.addManualReminder(c, "Gym", 1500.0, day(0), true)
                }
                if (data == "hard") { Storage.saveMonthlyBudget(c, 99999999.0); Storage.addManualReminder(c, "Annual maintenance charges for the co-operative housing society", 9999999.0, day(3), true) }
            }
        }
        k.step("launch") { k.launch() }
        k.log("first screen: " + k.allText().take(700))
        val tabs = listOf("home" to Tab.LEDGER, "payments" to Tab.PAYEES, "insights" to Tab.SPEND, "bills" to Tab.DUES)
        for ((n, t) in tabs) k.step("tab $n") { k.ui { k.go(t) }; k.settle(1200); k.shot(n, if (n == "payments") 3 else 7) }
        fun tab(t: Tab) { k.ui { k.go(t) }; k.settle(500) }
        if (data == "none" || data == "nosms") {
            k.step("add empty") { tab(Tab.LEDGER); k.ui { k.s.addNew = true }; k.settle(900); k.shot("add") ; k.ui { k.s.addNew = false } }
            k.step("menu") { k.ui { k.s.menuOpen = true }; k.shot("menu", 3); k.ui { k.s.menuOpen = false } }
            k.step("events") { k.ui { k.s.eventsOpen = true }; k.shot("events"); k.ui { k.s.eventsOpen = false } }
            return
        }
        // Earlier months and ranges, on every tab
        for ((n, t) in tabs) {
            k.step("prev $n") { tab(t); k.ui { k.s.period = "month"; k.s.month = Dates.shiftMonth(Dates.todayMonth(), -1) }; k.settle(900); k.shot("prev_$n", if (n == "home" || n == "insights") 6 else 2) }
            k.step("range $n") { k.ui { k.s.month = Dates.todayMonth(); k.s.period = "3m" }; k.settle(1100); k.shot("r3_$n", if (n == "insights") 6 else 2) }
            k.step("year $n") { k.ui { k.s.period = "year" }; k.settle(1100); k.shot("ry_$n", if (n == "insights") 6 else 1); k.ui { k.s.period = "month" } }
        }
        k.step("period sheet") { tab(Tab.LEDGER); k.tap("Change period"); k.shot("period_sheet"); k.back() }
        k.step("home menu account") { tab(Tab.LEDGER); k.tap("More for this account"); k.shot("account_menu"); k.back() }
        k.step("hide amounts") { k.ui { Privacy.setBalance(k.app, true) }; k.shot("hidden_home", 4); tab(Tab.PAYEES); k.shot("hidden_payments"); tab(Tab.DUES); k.shot("hidden_bills"); k.ui { Privacy.setBalance(k.app, false) } }
        val rows = k.s.rows
        fun row(f: (Row) -> Boolean) = rows.newestFirst().firstOrNull(f)
        for ((n, r) in listOf("spend" to row { it.kind == Kind.EXPENSE && it.category == "Food" }, "unsorted" to row { it.kind == Kind.EXPENSE && it.category == "Unknown" },
            "income" to row { it.kind == Kind.INCOME }, "refund" to row { it.kind == Kind.REFUND }, "card" to row { it.account.contains("CC") && it.kind == Kind.EXPENSE })) if (r != null) k.step("payment $n") {
            tab(Tab.PAYEES); k.ui { k.s.detailRow = r }; k.settle(700); k.shot("payment_$n", 4)
            if (n == "spend") { k.tap("Categor"); k.shot("payment_category", 2); k.back() }
            k.ui { k.s.detailRow = null }
        }
        for ((n, p) in listOf("category" to Page.Category("Food"), "category_groceries" to Page.Category("Groceries"), "payee" to Page.Payee(row { it.kind == Kind.EXPENSE && it.counterparty != null }?.counterparty ?: ""),
            "account" to Page.Account(row { it.account.startsWith("HDFC") && !it.account.contains("CC") }?.account ?: ""), "card" to Page.Card(row { it.account.contains("CC") }?.account ?: ""),
            "income" to Page.Income(row { it.kind == Kind.INCOME }?.counterparty ?: ""), "event" to Page.Event("Goa trip"), "loans" to Page.Loans, "fixed" to Page.Fixed, "newyear" to Page.NewYear))
            k.step("page $n") { k.ui { k.go(Tab.LEDGER); k.s.open(p) }; k.settle(900); k.shot("page_$n", 6); k.ui { while (k.s.back()) { } } }
        k.step("all payments") { k.ui { k.s.drill = "All payments" to rows.newestFirst() }; k.settle(900); k.shot("all_payments", 2); k.ui { k.s.drill = null } }
        k.step("add") { k.ui { k.s.addNew = true }; k.settle(900); k.shot("add", 2); k.tap("Received"); k.shot("add_in"); k.ui { k.s.addNew = false } }
        k.step("split") { val r = row { it.kind == Kind.EXPENSE && it.amount > 300 && !it.id.contains('#') }!!; k.ui { k.s.splitChoice = r }; k.shot("split_choice"); k.ui { k.s.splitChoice = null; k.s.peopleSplitFor = r }; k.settle(700); k.shot("split_people", 2); k.ui { k.s.peopleSplitFor = null; k.s.splitFor = r }; k.shot("split_categories"); k.ui { k.s.splitFor = null } }
        k.step("events") { k.ui { k.s.eventsOpen = true }; k.shot("events", 2); k.ui { k.s.eventsOpen = false; k.s.newEventOpen = true }; k.shot("event_new", 2); k.ui { k.s.newEventOpen = false } }
        k.step("filters") { tab(Tab.PAYEES); k.ui { k.s.controlsOpen = true }; k.shot("filters", 2); k.ui { k.s.controlsOpen = false; k.s.query = "zzzz" }; k.shot("search_none"); k.ui { k.s.query = "" } }
        k.step("pay search") { tab(Tab.PAYEES); k.ui { k.s.searchOpen = true }; k.settle(900); k.shot("pay_search"); k.ui { k.s.searchOpen = false } }
        k.step("pay people") { tab(Tab.PAYEES); k.ui { k.s.payeesOpen = true }; k.settle(900); k.shot("pay_people", 2); k.ui { k.s.payeesOpen = false } }
        k.step("pay sort") { tab(Tab.PAYEES); k.ui { k.s.sortIds = k.s.rows.filter { it.kind == Kind.EXPENSE && it.category == "Unknown" }.map { it.id }.take(3) }; k.settle(900); k.shot("pay_sort", 2); k.tap("Food"); k.shot("pay_sort_pick"); k.ui { k.s.sortIds = null } }
        k.step("pay filter on") { tab(Tab.PAYEES); k.ui { k.s.payFilter = PayFilter(type = "Spent", min = 500.0) }; k.settle(900); k.shot("pay_filtered", 2); k.ui { k.s.payFilter = PayFilter(min = 99999999.0) }; k.settle(700); k.shot("pay_nomatch"); k.ui { k.s.payFilter = PayFilter() } }
        k.step("add transfer") { k.ui { k.s.addNew = true }; k.settle(900); k.tap("Transfer"); k.shot("add_tr"); k.ui { k.s.addNew = false } }
        k.step("voice") { k.ui { k.s.voiceOpen = true }; k.settle(900); k.shot("voice"); k.tap("Chai 30, samosa 40, auto 60"); k.settle(700); k.shot("voice_review"); k.ui { k.s.voiceOpen = false } }
        k.step("payee page") { val r = row { it.kind == Kind.EXPENSE && !it.counterparty.isNullOrBlank() }!!; k.ui { k.go(Tab.LEDGER); k.s.open(Page.Payee(r.counterparty!!)) }; k.settle(900); k.shot("payee_page", 2); k.ui { while (k.s.back()) { } } }
        k.step("settings") { tab(Tab.LEDGER); k.ui { k.s.settingsOpen = true }; k.settle(900); k.shot("settings", 2); k.ui { k.s.settingsOpen = false } }
        k.step("insights day") { tab(Tab.SPEND); k.tap("28 December"); k.settle(900); k.shot("ins_day"); k.back() }
        k.step("category page") { k.ui { k.go(Tab.SPEND); k.s.open(Page.Category("Food")) }; k.settle(900); k.shot("cat_page", 2); k.ui { while (k.s.back()) { } } }
        k.step("see that day") { k.ui { k.s.period = "month"; k.s.payFilter = PayFilter(day = Dates.shiftDays(Dates.today(), -2)); k.go(Tab.PAYEES) }; k.settle(900); k.shot("pay_day"); k.ui { k.s.payFilter = PayFilter() } }
        k.step("add bill") { tab(Tab.DUES); k.tap("Add bill"); k.settle(700); k.shot("add_bill", 2); k.back() }
        k.step("pay sheet") { tab(Tab.DUES); k.tap("Pay ₹"); k.settle(700); k.shot("pay_sheet"); k.back() }
        k.step("calculator") { tab(Tab.LEDGER); k.tap("Calculator"); k.settle(600); k.shot("calculator"); k.back() }
        val flags: List<Pair<String, (AppState, Boolean) -> Unit>> = listOf(
            "menu" to { s, o -> s.menuSection = null; s.menuOpen = o }, "budgets" to { s, o -> s.budgetsOpen = o }, "monthly_budget" to { s, o -> s.budgetDlg = o }, "category_budget" to { s, o -> s.budgetFor = if (o) "Food" else null },
            "month_cycle" to { s, o -> s.monthCycleOpen = o }, "savings" to { s, o -> s.savingsOpen = o }, "categories" to { s, o -> s.catsOpen = o }, "theme" to { s, o -> s.themeOpen = o }, "export" to { s, o -> s.exportOpen = o },
            "backup_password" to { s, o -> s.backupPwOpen = o }, "erase" to { s, o -> s.eraseOpen = o }, "help" to { s, o -> s.helpOpen = o }, "privacy" to { s, o -> s.privacyOpen = o }, "report" to { s, o -> s.reportOpen = o },
            "read_again" to { s, o -> s.fullConfirm = o }, "data_check" to { s, o -> s.checkOpen = o }, "missed" to { s, o -> s.unreadOpen = o; if (o) s.unreadList = emptyList() }, "senders" to { s, o -> s.sendersOpen = o; if (o) s.senderList = emptyList() },
            "read_range" to { s, o -> s.rescanRangeOpen = o }, "date_range" to { s, o -> s.rangeOpen = o })
        for ((n, f) in flags) k.step("dialog $n") { k.ui { f(k.s, true) }; k.settle(700); k.shot("d_$n", 4); k.ui { f(k.s, false) } }
        for (sec in listOf("Money", "Accounts", "Bank messages", "Alerts", "Backup and privacy", "Look", "Help")) k.step("menu $sec") { k.ui { k.s.menuSection = sec; k.s.menuOpen = true }; k.shot("menu_" + sec.replace(' ', '_'), 2); k.ui { k.s.menuOpen = false; k.s.menuSection = null } }
        k.step("other tabs") { tab(Tab.INVEST); k.shot("tab_invest", 2); tab(Tab.BUCKETS); k.shot("tab_buckets", 2); tab(Tab.LEDGER) }
        k.step("leave") { tab(Tab.LEDGER); k.back(); k.shot("leave_sheet"); k.back() }
        k.step("payments for real") { tab(Tab.LEDGER); k.nav(Tab.PAYEES); k.shot("payments_real") }
        k.step("accounts") { k.ui { k.s.stage = Stage.ACCOUNTS }; k.settle(900); k.shot("accounts", 4) }
        k.log("left the app: " + k.external.joinToString(" ;; "))
        k.log("END")
    }

    /** First launch, step by step, on a clean phone. */
    @Test fun firstRun() {
        val k = QaKit("$v-first")
        k.step("wipe") { k.wipe(); k.prefs("zelu_theme").edit().putBoolean("dark", dark).commit() }
        k.step("launch") { k.launch { k.roots().isNotEmpty() } }
        for (st in listOf(Stage.SPLASH, Stage.NAME, Stage.MONTH, Stage.PERM, Stage.NOTIF, Stage.SCAN)) k.step("stage $st") { k.ui { RowOpen.app?.stage = st; if (RowOpen.app == null) k.log("no state yet") }; k.settle(2600); k.shot("first_$st", 2); k.log(k.allText().take(500)) }
        k.log("END")
    }
}
