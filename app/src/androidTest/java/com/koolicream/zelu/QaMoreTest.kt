package com.koolicream.zelu

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Test
import org.junit.runner.RunWith

// The last states that still needed a picture. Everything is made-up data.
@RunWith(AndroidJUnit4::class)
class QaMoreTest {
    private val args = InstrumentationRegistry.getArguments()
    private val v = args.getString("v") ?: "more"
    private val dark = args.getString("dark") == "1"
    private val day = (args.getString("day") ?: "2026-12-29").split("-").map { it.toInt() }
    private val now = QaDesign.on(day[0], day[1], day[2], 14, 5)
    private lateinit var k: QaKit
    private val hdfc = "HDFC 5512"
    private fun st(n: String, f: () -> Unit) = k.step(n, f)
    private fun shot(n: String, p: Int = 1) = k.shot(n, p)
    private fun tab(t: Tab, m: String = Dates.todayMonth(), p: String = "month") { k.ui { while (k.s.back()) { }; k.go(t); k.s.period = p; k.s.month = m }; k.settle(1000); k.relaunchTop() }
    private fun row(f: (Row) -> Boolean) = k.s.rows.newestFirst().firstOrNull(f)
    private fun seed(m: List<RawSms>, name: String = "Meera", extra: (android.content.Context) -> Unit = {}) { k.seed(m.filter { it.date <= now }.sortedByDescending { it.date }, dark, name = name, extra = extra); k.launch(); k.log("today ${Dates.today()} rows ${k.s.rows.size} words " + k.allText().take(200)) }
    private fun hand(c: android.content.Context, id: String, date: String, v: Double, name: String, cat: String, ms: Long = 0L, dir: Dir = Dir.DEBIT, acct: String = "manual") =
        Storage.addManualTxn(c, Row(id, date, paiseOf(v), dir, name, null, "Added by you", acct, "Cash", if (dir == Dir.DEBIT) Kind.EXPENSE else Kind.INCOME, cat, ms), null)
    private fun pay(m: Int, d: Int, to: String, v: Double) = QaDesign.upi(to, v, QaDesign.on(2026, m, d, 12, 10))
    private fun story(name: String) { k.reveal("1 of ", "1 of "); for (i in 1..6) { shot("${name}_$i"); if (!k.swipeOn("$i of ")) { k.log("STORY $name stops at $i"); break }; k.settle(800) } }

    /** First-time bill picker and bills typed by hand; needs messages access refused. */
    @Test fun picker() {
        k = QaKit(v); k.skipIntro = true
        val few = listOf(pay(12, 20, "SWIGGY", 240.0), pay(12, 21, "BLINKIT", 610.0), pay(12, 22, "UBER INDIA", 310.0))
        st("seed picker") { seed(few) }
        st("picker") { tab(Tab.DUES); shot("picker", 3) }
        st("picker all") { tab(Tab.DUES); k.tap("See all"); k.settle(700); shot("picker_all", 4); k.type("", "e"); k.type("", "zee"); shot("picker_watch"); k.type("", "qqqq"); shot("picker_nomatch"); k.back() }
        st("picker rent") { tab(Tab.DUES); k.tap("Rent"); k.settle(700); shot("picker_rent"); listOf("1", "8", "0", "0", "0").forEach { k.tap(it) }; shot("picker_rent_typed") }
        st("picker day") { k.tap("the 29th"); k.settle(500); shot("picker_day"); k.tap("29") }
        st("picker often") { k.tap("Every month"); k.settle(500); shot("picker_often"); k.tap("Monthly") }
        st("picker bank") { k.tap("Cash"); k.settle(500); shot("picker_accounts"); k.tap("HDFC"); k.settle(500); shot("picker_bank"); k.back() }
        st("picker added") { tab(Tab.DUES); k.tap("Rent"); k.settle(700); listOf("1", "8", "0", "0", "0").forEach { k.tap(it) }; k.tap("Add Rent"); k.settle(1200); shot("picker_added_1")
            k.tap("See all"); k.settle(600); k.type("", "Karnataka Electricity Board BESCOM"); k.tap("Add your own"); k.settle(700); shot("picker_own"); listOf("1", "2", "5", "0").forEach { k.tap(it) }; k.tap("Add Karn"); k.settle(1200); k.relaunchTop(); shot("picker_added", 2) }
        st("seed hand") { seed(few) { c -> for ((n, a, d) in listOf(Triple("Rent", 1234567.0, "2026-12-29"), Triple("Water", 850.0, "2026-12-20"), Triple("Gas", 900.0, "2026-12-22"), Triple("Karnataka Electricity", 1250.0, "2027-01-01"))) { Storage.addManualReminder(c, n, a, d, true); Thread.sleep(3) } } }
        st("hand late") { tab(Tab.DUES); shot("hand_late", 4) }
        st("hand yes") { tab(Tab.DUES); shot("hand_yes"); for (i in 1..3) { if (!k.tap("Not yet")) break; k.settle(700); shot("hand_pay_$i") } }
        st("hand home") { tab(Tab.LEDGER); shot("hand_home", 4) }
        st("seed typed") { seed(emptyList()) { c -> for (i in 0..5) hand(c, "man-$i", "2026-12-${29 - i}", 161.0 + i * 90, listOf("Lunch", "Vegetables", "Auto", "Shoes", "Coffee", "Phone")[i], listOf("Food", "Groceries", "Travel", "Shopping", "Food", "Bills")[i], QaDesign.on(2026, 12, 29 - i)) } }
        st("typed home") { tab(Tab.LEDGER); shot("typed_home", 4) }
        st("typed balance") { tab(Tab.LEDGER); k.reveal("Add your bank balance"); k.tap("Add"); k.settle(900); shot("typed_account", 2); if (k.type("", "48260")) { shot("typed_balance_form"); k.tap("Save") }; tab(Tab.LEDGER); shot("typed_balance_home", 4) }
        st("seed nothing") { seed(emptyList()) }
        st("nothing home") { tab(Tab.LEDGER); shot("nothing_home", 4) }
        st("nothing payments") { tab(Tab.PAYEES); shot("nothing_payments", 2) }
        st("new event nothing") { k.ui { k.s.newEventOpen = true }; k.settle(600); shot("event_new_nothing"); k.ui { k.s.newEventOpen = false } }
        k.log("END")
    }

    /** Everything else, with messages access allowed. */
    @Test fun more() {
        k = QaKit(v)
        st("seed cards") { seed(QaDesign.main(now) + RawSms("AX-HDFCBK-S", "UPI Mandate: Your UPI-Mandate for Rs.199.00 is successfully created towards NETFLIX from A/c No: XXXXXX5512. UMN: 0123456789abcdef@okhdfcbank -HDFC Bank", QaDesign.on(2026, 11, 20)) +
            RawSms("AX-HDFCBK-S", "E-Mandate! Rs.199.00 will be deducted on 05/01/27, 09:00:00 For NETFLIX mandate UMN 0123456789abcdef@okhdfcbank Maintain Balance -HDFC Bank", QaDesign.on(2026, 12, 28)) +
            QaDesign.inn("MYNTRA REFUND", 799.0, QaDesign.on(2026, 12, 16, 11, 0))) { c -> QaDesign.extra(c)
            for (n in listOf("HDFC Loan 5448", "HDFC Bank Loan", "HDFC")) LoanBook.put(c, n, LoanBook.Terms("HDFC Loan 5448", "5448", "Home loan", 14849.0, "2026-10", 1600000.0, 8.5, 240)) } }
        st("card due") { tab(Tab.DUES); shot("card_due", 6); k.relaunchTop(); k.reveal("Open card"); shot("card_due_line") }
        st("card bar") { k.ui { k.s.limits = k.s.limits + ("HDFC CC 4821#total" to (200000.0 to now)) + ("HDFC CC 4821" to (137600.0 to now)) }; k.settle(700); shot("card_bar") }
        st("loan saved") { tab(Tab.DUES); k.reveal("HDFC Loan"); shot("loan_saved") }
        st("tap loan") { k.touch("HDFC Loan"); k.settle(1000); shot("tap_loan"); k.ui { while (k.s.back()) { } } }
        st("autopay row") { tab(Tab.DUES); k.reveal("5 Jan"); shot("autopay_row", 2) }
        st("tap bill") { tab(Tab.DUES); k.reveal("Maintenance"); k.touch("Maintenance"); k.settle(1000); shot("tap_bill") }

        st("refund row") { tab(Tab.PAYEES); k.reveal("16 Dec"); shot("payments_refund") }
        st("sorted top") { tab(Tab.PAYEES); k.tap("Sort"); k.settle(900); k.relaunchTop(); shot("payments_sort_top"); k.tap("Show all") }
        st("old month") { tab(Tab.PAYEES, "2025-06"); shot("payments_old_month", 2) }
        st("filter end") { tab(Tab.PAYEES); k.tap("Filter"); k.settle(700); shot("payments_filter_all", 5); k.ui { k.s.controlsOpen = false } }
        st("rename") { val r = row { it.amount == 375.0 }; k.ui { k.s.detailRow = r }; k.settle(700); if (!k.tap("Rename")) k.tap("Edit"); k.settle(700); shot("payment_rename"); k.back(); k.ui { k.s.detailRow = null } }
        st("add account") { tab(Tab.LEDGER); k.ui { k.s.addNew = true }; k.settle(900); k.type("Amount", "250"); k.settle(400); shot("add_no_category", 2); k.tap("Save"); k.settle(500); shot("add_no_category_pressed"); k.tap("Account"); k.settle(700); shot("add_accounts"); k.back(); k.ui { k.s.addNew = false } }
        st("split three") { val r = row { it.amount == 1240.0 }!!; k.ui { k.s.groups = mapOf("Flat" to listOf("Meera", "Arjun")); k.s.peopleSplitFor = r }; k.settle(700); k.tap("Add people"); k.settle(600); shot("split_people_1"); for (n in listOf("Meera", "Arjun")) { if (!k.type("", n)) k.log("no name field"); k.settle(300); if (!k.tap("Add $n")) k.tap("Add"); k.settle(500) }; shot("split_people_2"); if (!k.tap("Done")) k.back(); k.settle(600); shot("split_three", 2); k.tap("Shares"); shot("split_three_shares", 2); k.ui { k.s.peopleSplitFor = null } }

        for (p in listOf("3m", "6m", "year")) st("range $p") { tab(Tab.SPEND, p = p); shot("range_$p", 6) }
        st("range 6m story") { tab(Tab.SPEND, p = "6m"); story("range_6m_story") }
        st("old bar") { tab(Tab.SPEND); k.tap("Dec '26"); k.settle(700); shot("oldbar_menu"); k.tap("Last 7 days"); k.settle(1200); shot("oldbar_7days", 3) }
        st("calendar arrow") { tab(Tab.SPEND); k.reveal("Next month in the calendar", "Jan"); k.touch("Jan"); k.settle(1200); shot("calendar_jan") }
        for (m in listOf("2026-12", "2026-11", "2026-10")) st("story $m") { tab(Tab.SPEND, m); story("story_$m") }
        st("story no budget") { k.ui { k.s.monthlyBudget = 0.0 }; tab(Tab.SPEND); k.reveal("1 of "); shot("story_no_budget"); k.ui { k.s.monthlyBudget = 55000.0 } }
        st("story waits") { tab(Tab.SPEND); k.reveal("1 of "); for (i in 0..5) { k.picture("story_wait_$i", 540); Thread.sleep(1200) } }
        st("unknown limit") { tab(Tab.SPEND); k.ui { k.s.open(Page.Category("Unknown")) }; k.settle(900); shot("category_unknown"); k.tap("budget"); k.settle(600); shot("limit_unknown"); k.back(); k.ui { k.s.budgetFor = null; while (k.s.back()) { } } }
        st("event page") { k.ui { k.s.open(Page.Event("Travel – Hyderabad")) }; k.settle(900); shot("event_page", 2); k.ui { while (k.s.back()) { } } }

        st("nov home") { tab(Tab.LEDGER); k.tap("Previous month"); k.settle(900); k.relaunchTop(); shot("home_nov_top", 2) }
        st("chart finger") { tab(Tab.LEDGER); val h = k.app.resources.displayMetrics.heightPixels; val w = k.app.resources.displayMetrics.widthPixels.toFloat(); k.swipe(w * 0.3f, w * 0.55f, h * 0.44f, true) { k.picture("home_chart_finger"); k.dump("home_chart_finger") } }
        st("menu undo") { k.ui { k.s.menuOpen = true }; k.settle(500); k.tap("Exclude EMI"); Thread.sleep(300); shot("menu_undo"); k.tap("Undo"); k.ui { k.s.menuOpen = false } }
        st("menu good") { k.ui { Backup.setPassword(k.app, "Made-up-1234"); k.s.menuOpen = true }; k.settle(900); shot("menu_good"); k.ui { k.s.menuOpen = false } }
        st("sample") { k.ui { k.s.menuSection = "Help"; k.s.menuOpen = true }; k.settle(500); k.reveal("sample"); if (k.tap("sample")) { Thread.sleep(6000); k.settle(1500); shot("sample_home", 2) } else k.log("no sample row") }

        st("seed own") { seed(QaDesign.main(now)) { c -> QaDesign.extra(c); Storage.addCustomCat(c, "Home renovation and furniture", "🛋️", 0xFF7A5CFF); Storage.addCustomCat(c, "Pet care", "🐶", 0xFF2E9E6B)
            hand(c, "own-1", "2026-12-28", 14500.0, "Oak and Pine", "Home renovation and furniture", QaDesign.on(2026, 12, 28, 10, 0)); hand(c, "own-2", "2026-12-28", 9200.0, "Paws Clinic", "Pet care", QaDesign.on(2026, 12, 28, 11, 0)); hand(c, "own-3", "2026-12-29", 60.0, "Tea", "Food", 0L) } }
        st("own bubbles") { tab(Tab.SPEND); shot("own_insights", 7); k.relaunchTop(); k.reveal("28 December", "28 Dec"); if (k.touch("28 Dec")) { k.settle(700); shot("own_day_28") } else k.log("no day 28"); k.back() }
        st("no time") { tab(Tab.PAYEES); shot("payments_no_time", 2) }
        st("seed small event") { seed(QaDesign.main(now)) { c -> Storage.saveMonthlyBudget(c, 55000.0); hand(c, "ev-1", "2026-12-10", 50.0, "Parking", "Travel", QaDesign.on(2026, 12, 10)); hand(c, "ev-2", "2026-10-28", 25000.0, "Hotel", "Travel", QaDesign.on(2026, 10, 28)); hand(c, "ev-3", "2026-11-02", 25000.0, "Hotel", "Travel", QaDesign.on(2026, 11, 2)); hand(c, "ev-4", "2026-12-12", 99960.0, "Sofa shop", "Shopping", QaDesign.on(2026, 12, 12))
            Storage.setEvent(c, "ev-1", "Museum"); Storage.setEvent(c, "ev-2", "Kerala"); Storage.setEvent(c, "ev-3", "Kerala") } }
        st("events small") { k.ui { k.s.eventsOpen = true }; k.settle(800); shot("events_small"); k.ui { k.s.eventsOpen = false } }
        st("event over two months") { tab(Tab.SPEND, "2026-10"); shot("event_october", 2) }
        st("lakh") { tab(Tab.SPEND); shot("lakh_insights", 6) }
        st("one event") { k.ui { k.s.setEvent(listOf("ev-1"), "") }; k.settle(900); k.ui { k.s.eventsOpen = true }; k.settle(700); shot("events_one"); k.ui { k.s.eventsOpen = false } }
        st("seed same") { seed(listOf(pay(11, 5, "SWIGGY", 5000.0), pay(12, 5, "SWIGGY", 5000.0), pay(12, 6, "BLINKIT", 1.0), pay(11, 6, "BLINKIT", 1.0)), name = "") { c -> k.prefs("zelu_profile").edit().clear().commit() } }
        st("same month") { shot("name_prompt"); tab(Tab.SPEND); shot("same_insights", 3) }
        k.log("END")
    }

    /** Insights and Bills on another day: 14 Dec, 31 Dec, January. */
    @Test fun day() {
        k = QaKit(v)
        st("seed day") { seed(QaDesign.main(QaDesign.on(2026, 12, 31, 23, 0))) { c -> Storage.saveMonthlyBudget(c, 55000.0); for ((n, x) in mapOf("Food" to 1500.0, "Shopping" to 9000.0, "Groceries" to 3000.0)) Storage.setBudget(c, n, x) } }
        for ((n, t) in listOf("home" to Tab.LEDGER, "insights" to Tab.SPEND, "bills" to Tab.DUES)) st("day $n") { tab(t); shot(n, 6) }
        st("day story") { tab(Tab.SPEND); story("story") }
        st("day year") { tab(Tab.SPEND, p = "year"); shot("year", 5) }
        k.log("END")
    }

    /** Payments inside the app's own page, in a build that steps over the crash. */
    @Test fun inside() {
        k = QaKit(v); k.skipIntro = args.getString("nosms") == "1"
        st("seed inside") { seed(QaDesign.main(now)) { QaDesign.extra(it) } }
        st("inside payments") { k.nav(Tab.PAYEES); k.settle(1200); shot("inside_payments", 5) }
        st("inside november") { k.ui { k.s.month = "2026-11" }; k.settle(900); k.relaunchTop(); shot("inside_payments_nov", 2) }
        st("inside add") { k.ui { k.s.month = "2026-12"; k.s.addNew = true }; k.settle(900); shot("inside_add"); k.ui { k.s.addNew = false } }
        k.log("END")
    }
}
