package com.koolicream.zelu

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Test
import org.junit.runner.RunWith

// Insights on the approved mock's own made-up payments and bills (assets/ins_*.tsv), so a picture of the app can be laid beside one of the mock.
// The phone's date is 20 Dec 2026, 2:30 PM, as in the mock. Arguments: v = name, mode = sms | new | hand | empty, part = still | few | phone | move.
@RunWith(AndroidJUnit4::class)
class QaInsightsTest {
    private val args = InstrumentationRegistry.getArguments()
    private val v = args.getString("v") ?: "insights"
    private val mode = args.getString("mode") ?: "sms"
    private val part = args.getString("part") ?: "still"
    private fun lines(n: String) = InstrumentationRegistry.getInstrumentation().context.assets.open(n).bufferedReader().readLines().filter { it.isNotBlank() }.map { it.split("\t") }
    private fun ms(date: String, time: String): Long { val (t, ap) = time.split(" "); val (h, m) = t.split(":").map { it.toInt() }
        return Dates.parse(date).timeInMillis + ((h % 12 + if (ap == "PM") 12 else 0) * 60L + m) * 60000 }
    private var n = 0
    private fun row(d: String, t: String, who: String, cat: String, a: Double, acc: String, src: String = "sms", kind: Kind = Kind.EXPENSE) =
        Row("qa" + n++, d, paiseOf(a), if (kind == Kind.INCOME) Dir.CREDIT else Dir.DEBIT, who, null, if (src == "manual") "Added by you" else "Paid at $t", src, acc, kind, cat, ms(d, t))
    private fun bill(c: android.content.Context, who: String, a: Double, due: String, paid: Boolean) { val was = Storage.loadReminders(c).map { it.id }.toSet(); Storage.addManualReminder(c, who, a, due, false); Thread.sleep(3)
        if (paid) Storage.loadReminders(c).firstOrNull { it.id !in was }?.let { Storage.setReminderDone(c, it.id, true); BillNotes.setMarked(c, it.id, due) } }

    private fun fill(c: android.content.Context) {
        MonthCycle.save(c, MonthCycle.Rule(payday = true, fromEnd = true, n = 2)); Storage.saveMonthlyBudget(c, 60000.0)
        if (mode == "sms" || mode == "new") {
            val acc = mapOf("yb" to "Your bank 0000", "sb" to "Second bank 0000", "sa" to "Salary account 0000", "cc" to "Credit card CC 0000", "jt" to "Joint account 0000")
            val out = ArrayList<Row>(); val events = ArrayList<Pair<String, String>>()
            for (f0 in lines("ins_pays.tsv")) { val f = f0.toMutableList()
                if (f[0] == "2026-12-19" && f[1] == "7:44 PM") f[1] = "1:44 PM" // two equal payments two minutes apart: the app takes the second for a message sent twice
                if (mode == "new" && f[0] < "2026-11-27") continue
                val kind = if (f[5] == "in") Kind.INCOME else if (f[5] == "tr") Kind.TRANSFER else if (f[2] == "Home loan EMI") Kind.TRANSFER else if (f[7] == "0") Kind.IGNORE else Kind.EXPENSE
                val r = row(f[0], f[1], f[2], if (f[3] == "?") "Unknown" else if (f[3] == "Transport") "Travel" else f[3], f[4].toDouble(), acc[f[9]] ?: f[9], kind = kind); out += r
                if (mode == "sms" && f[8] != "") events += r.id to f[8] }
            // The mock ticks December's paid bills off from the bank's messages but leaves those out of its payments: seen here as transfers, which no total counts.
            for (f in lines("ins_bills.tsv")) if (f[0] == "0" && f[5] == "paid" && f[3] != "card" && f[2] != "Home loan") out += row(f[1], "9:00 AM", f[2], "Transfer", f[4].toDouble(), "Your bank 0000", kind = Kind.TRANSFER)
            Storage.saveRows(c, out); events.forEach { (id, e) -> Storage.setEvent(c, id, e) }
            for (f in lines("ins_bills.tsv")) if (mode == "sms" || f[0] == "0") {
                if (f[3] != "card") bill(c, f[2], f[4].toDouble(), f[1], f[5] == "paid")
                else { val id = "qacard-${f[1]}"; Storage.saveReminders(c, listOf(Reminder(id, f[1], f[4].toDouble(), 500.0, f[2], if (f[2] == "Credit card") "Credit card CC 0000" else "Second card CC 1111", false, "Card bill", "sms"))); if (f[5] == "paid") { Storage.setReminderDone(c, id, true); BillNotes.setMarked(c, id, f[1]) } }
            }
        }
        if (mode == "hand") {
            fun add(d: String, t: String, who: String, cat: String, a: Double, acc: String) = Storage.addManualTxn(c, row(d, t, who, cat, a, acc, "manual"), null)
            add("2026-12-20", "10:30 AM", "Sri Sai Vegetables", "Groceries", 160.0, "Your bank 0000"); add("2026-12-20", "8:40 AM", "Ramesh auto", "Travel", 140.0, "Cash"); add("2026-12-20", "8:10 AM", "Anna Tea Stall", "Food", 30.0, "Cash")
            add("2026-12-19", "7:45 PM", "MedPlus", "Health", 420.0, "Your bank 0000"); add("2026-12-19", "1:20 PM", "Hotel Sitara", "Food", 650.0, "Cash"); add("2026-12-18", "6:30 PM", "Electricity bill", "Bills", 1700.0, "Your bank 0000")
            bill(c, "House help", 4000.0, "2026-12-15", false); bill(c, "Electricity bill", 1700.0, "2026-12-18", true); bill(c, "Mobile recharge", 299.0, "2026-12-24", false); bill(c, "Rent", 15000.0, "2026-12-29", false)
        }
    }

    /** The mock's earlier months run from the 27th to the 26th; the app's payday rule starts some on another day. Same months, same sums. */
    private fun mockMonths() { val f = MonthCycle::class.java.getDeclaredField("cache"); f.isAccessible = true
        @Suppress("UNCHECKED_CAST") val m = f.get(MonthCycle) as MutableMap<String, Pair<String, String>>
        var k = "2025-11"; while (k <= "2026-11") { val p = Dates.shiftMonth(k, -1); m["${MonthCycle.rule}|$k"] = "$p-27" to "$k-26"; k = Dates.shiftMonth(k, 1) } }

    /** The app works Insights out ahead, with its own months: waits for that, puts the mock's months in, and has it worked out again. */
    private fun months(k: QaKit) {
        val c = Class.forName("com.koolicream.zelu.InsightsLast"); val o = c.getDeclaredField("INSTANCE").apply { isAccessible = true }.get(null); val f = c.getDeclaredField("shown").apply { isAccessible = true }
        k.waitFor(12_000) { f.get(o) != null }; k.log("ahead ${f.get(o) != null}"); k.onUi { mockMonths(); f.set(o, null) }
        k.onUi { k.s.showOnHome(HomePeriod("m", 1)) }; k.settle(300); k.onUi { k.s.showOnHome(HomePeriod()) }; k.waitFor(12_000) { f.get(o) != null }; k.log("again ${f.get(o) != null}"); k.settle(300)
    }

    /** A reminder check in the background reads the month rule again, and the app's own months with it: the mock's go back in. */
    private fun kept(k: QaKit) { if (mode == "sms") repeat(3) { if (MonthCycle.range("2026-10").first != "2026-09-27" || MonthCycle.range("2026-11").first != "2026-10-27") { k.log("months lost"); val was = k.s.homePeriod; months(k); if (was != k.s.homePeriod) k.onUi { k.s.showOnHome(was) }; k.settle(2500) } } }

    internal fun seedFor(k: QaKit) { k.skipIntro = mode == "hand" || mode == "empty"; k.seed(emptyList()) { c -> fill(c) }; k.prefs("zelu_theme").edit().putString("colours", Skin.FLICKBOOK.label).putBoolean("dark", false).commit() }
    @Test fun insights() {
        val k = QaKit(v); k.png = part == "still" || part == "few" || part == "phone"; k.skipIntro = mode == "hand" || mode == "empty"
        k.log("today ${Dates.today()} ${k.app.resources.displayMetrics}")
        k.step("seed") { k.seed(emptyList()) { c -> fill(c) } }
        fun theme(skin: Skin, dark: Boolean) = k.prefs("zelu_theme").edit().putString("colours", skin.label).putBoolean("dark", dark).commit()
        fun open(skin: Skin, dark: Boolean) { theme(skin, dark); k.launch(); k.settle(1500); if (mode == "sms") months(k); k.nav(Tab.SPEND); k.waitFor(15_000) { k.has("insights") }; k.settle(2500); kept(k) }
        fun name(s: Skin, d: Boolean) = (if (s == Skin.FLICKBOOK) "flick" else "chit") + "_" + (if (d) "dark" else "light")
        fun ready() { if (k.scenario == null) open(Skin.FLICKBOOK, false) else kept(k) }
        val m = if (mode == "sms") "" else mode + "_"
        if (part == "still" || part == "few") for (skin in Skin.entries) for (dark in listOf(false, true)) { if (part == "few" && dark != (skin != Skin.FLICKBOOK)) continue
            k.step("page ${name(skin, dark)}") { open(skin, dark); k.shot("ins_$m${name(skin, dark)}") } }
        if (part == "still" && mode == "sms") {
            theme(Skin.FLICKBOOK, false); k.scenario?.close(); k.scenario = null
            for (d in listOf("Friday 18 Dec", "Thursday 24 Dec", "Tuesday 15 Dec", "Monday 14 Dec", "Sunday 20 Dec", "Wednesday 23 Dec")) k.step("day $d") { ready(); k.tap(d); k.settle(900); k.shot("day_" + d.filter { it.isDigit() }); k.back(); k.settle(700) }
            k.step("groceries") { ready(); k.tap("Groceries"); k.settle(1800); k.shot("open_groceries"); k.back(); k.settle(1500); k.shot("open_back") }
            k.step("food") { ready(); k.tap("Food"); k.settle(1800); k.shot("open_food"); k.back(); k.settle(1000) }
            k.step("back") { ready(); k.tap("Friday 18 Dec"); k.settle(700); k.back(); k.settle(700); k.shot("back_day"); k.tap("Groceries"); k.settle(1500); k.tap("Back to all"); k.settle(1300); k.shot("back_all") }
            k.step("chart month") { ready(); k.tap("Groceries"); k.settle(1600); k.tap("October, "); k.settle(700); k.shot("open_groceries_oct"); k.back(); k.settle(1200) }
            k.step("moved row") { ready(); k.tap("Health, ₹5,360, ₹2,180"); k.settle(1800); k.shot("open_from_moved"); k.back(); k.settle(1200) }
            k.step("late day hidden") { ready(); k.ui { Privacy.setBalance(k.app, true) }; k.tap("Thursday 24 Dec"); k.settle(900); k.shot("hidden_day_24"); k.back(); k.ui { Privacy.setBalance(k.app, false) }; k.settle(500) }
            for ((nm, p) in listOf("nov" to HomePeriod("m", 1), "three" to HomePeriod("3"), "all" to HomePeriod("all"), "own" to HomePeriod("cus", 0, "2026-10-10", "2026-11-12"))) k.step("period $nm") { ready(); k.ui { k.s.showOnHome(p) }; k.settle(1500); k.shot("per_$nm")
                if (nm == "all") { k.tap("Shopping"); k.settle(1700); k.shot("open_many"); k.back(); k.settle(1200) }
                if (nm == "three") { k.tap("November"); k.settle(1700); k.shot("per_three_nov") } }
            k.step("event pages") { ready(); k.ui { k.s.showOnHome(HomePeriod()) }; k.settle(1200); k.tap("Birthday party, 18"); k.settle(1800); k.shot("event_whole"); k.back(); k.settle(1200); k.tap("All 4"); k.settle(1800); k.shot("events_whole"); k.tap("Diwali"); k.settle(1800); k.shot("event_diwali_whole"); k.back(); k.settle(1200); k.back(); k.settle(1200) }
            // The calendar turned page by page, and the same months opened straight away: the two must look the same.
            k.step("turned") { ready(); k.ui { k.s.showOnHome(HomePeriod()) }; k.settle(1500)
                for (i in 1..3) { k.onUi { press(k, "Previous month", true) }; k.settle(2500); k.shot("turned_$i") }
                for (i in 2 downTo 0) { k.onUi { press(k, "Next month", true) }; k.settle(2500); k.shot("turned_on_$i") }
                k.tap("Friday 18 Dec"); k.settle(700); k.onUi { press(k, "Previous month", true) }; k.settle(2500); k.shot("turned_after_tap")
                for (i in 1..3) { k.ui { k.s.showOnHome(HomePeriod("m", i)) }; k.settle(2500); k.shot("straight_$i") }
                k.ui { k.s.showOnHome(HomePeriod()) }; k.settle(1500); k.shot("straight_0") }
            k.step("the word All") { ready(); k.ui { k.s.showOnHome(HomePeriod()) }; k.settle(1200); k.tap("Food"); k.settle(1800); val a = androidx.compose.ui.semantics.SemanticsActions.OnClick
                val all = k.nodes().filter { it.config.contains(a) && k.words(it).trim() == "All" }; k.log("buttons All: ${all.size}"); k.onUi { all.firstOrNull()?.config?.get(a)?.action?.invoke() }; k.settle(1800); k.shot("back_by_word") }
            k.step("hidden") { ready(); k.ui { k.s.showOnHome(HomePeriod()) }; k.ui { Privacy.setBalance(k.app, true) }; k.settle(900); k.shot("hidden"); k.ui { Privacy.setBalance(k.app, false) } }
            k.step("more shops") { val c = k.app; k.scenario?.close(); k.scenario = null
                listOf("Croma" to 310.0, "Westside" to 280.0, "Nykaa" to 240.0, "Ajio" to 190.0, "FirstCry" to 150.0).forEachIndexed { n, (who, a) -> Storage.addManualTxn(c, row("2026-12-0${n + 2}", "11:00 AM", who, "Shopping", a, "Cash", "manual"), null) }
                open(Skin.FLICKBOOK, false); k.tap("Shopping"); k.settle(1800); k.shot("open_more_shops") }
        }
        if (part == "phone") {
            k.step("how long") { open(Skin.FLICKBOOK, false); val c = k.app; val s = k.s; val today = Dates.today(); val rows = s.rows; val spend = spendRowsOf(s)
                fun <T> t(w: String, f: () -> T): T { val a = System.nanoTime(); val r = f(); k.log("TIME $w ${(System.nanoTime() - a) / 1000000} ms"); return r }
                for (i in 1..2) { val b = t("bill data") { loadBillData(c, s.reminders, rows, s.reminderState, today) }
                    for (p in listOf(HomePeriod(), HomePeriod("m", 1), HomePeriod("all"))) { t("bills ${p.kind}${p.off}") { billsBetween(b, if (p.off == 1) "2026-10-27" else "2026-11-27", if (p.off == 1) "2026-11-26" else "2026-12-29") }
                        val h = t("home numbers") { HomeNumbers(spendByDay(spend), 0.0, today, rows.minOf { it.date }, true) }
                        t("all numbers ${p.kind}${p.off}") { InsightsNumbers.of(InsightsInput(rows, spend, p, h, b, today, { Events.byId[it.id] }, true)) } } } }
            k.step("top") { open(Skin.FLICKBOOK, false); k.shot("phone", 3) }
            k.step("event") { ready(); k.reveal("Birthday party"); k.tap("Birthday party, 18"); k.settle(1500); k.shot("event", 2); k.tap("Amazon"); k.settle(1800); k.picture("event_payment"); k.back(); k.settle(1200); k.picture("event_payment_back"); k.back(); k.settle(1200); k.picture("event_back") }
            k.step("events") { open(Skin.FLICKBOOK, false); k.reveal("All 4", "All 3", "All 5"); k.tap("All 4") || k.tap("All 5") || k.tap("All 3"); k.settle(1500); k.shot("events"); k.tap("Diwali"); k.settle(1000); k.shot("events_diwali"); k.back(); k.settle(600); k.picture("events_back"); k.back(); k.settle(600) }
            k.step("dark event") { open(Skin.CHIT_BOARD, true); k.reveal("Birthday party"); k.tap("Birthday party, 18"); k.settle(1500); k.shot("event_chit_dark", 2); k.back() }
            k.step("period sheet") { open(Skin.FLICKBOOK, false); k.tapTag("insights-period"); k.settle(900); k.shot("sheet"); k.back() }
            k.step("not named") { ready(); k.tap("Not named"); k.settle(1200); k.shot("not_named"); k.back(); k.settle(700); k.picture("not_named_back") }
            k.step("shop") { ready(); k.tap("Groceries"); k.settle(1500); k.tap("BigBasket"); k.settle(1500); k.shot("shop"); k.back(); k.settle(900); k.picture("shop_back"); k.back(); k.settle(900); k.picture("shop_back2") }
            k.step("payments of a day") { ready(); k.reveal("Friday 18 Dec"); k.tap("Friday 18 Dec"); k.settle(700); k.tap("See payments"); k.settle(1500); k.shot("day_payments"); k.nav(Tab.SPEND); k.settle(900); k.picture("day_payments_back") }
            k.step("bill page") { open(Skin.FLICKBOOK, false); k.reveal("Thursday 24 Dec"); k.tap("Thursday 24 Dec"); k.settle(700); k.tap("Open bill"); k.waitFor(9000) { k.find("Mark paid") != null }; k.settle(2500); k.shot("bill_page"); k.back(); k.settle(900); k.picture("bill_back"); k.nav(Tab.SPEND); k.settle(700); k.reveal("Wednesday 23 Dec"); k.tap("Wednesday 23 Dec"); k.settle(700); k.tap("Open bill"); k.settle(1500); k.shot("bill_card"); k.back(); k.settle(700) }
            k.step("second tap") { open(Skin.FLICKBOOK, false); k.reveal("Tuesday 15 Dec"); k.tap("Tuesday 15 Dec"); k.settle(800); k.tap("Tuesday 15 Dec"); k.settle(1500); k.picture("second_tap"); k.nav(Tab.SPEND) }
            k.step("menu") { open(Skin.FLICKBOOK, false); k.tap("Menu"); k.settle(900); k.shot("menu"); k.back(); k.settle(600) }
            k.step("category payments") { open(Skin.FLICKBOOK, false); k.tap("Groceries"); k.settle(1500); k.reveal("See Groceries payments"); k.shot("open_groceries_foot"); k.tap("See Groceries payments"); k.settle(1500); k.picture("groceries_payments"); k.nav(Tab.SPEND) }
            k.step("bills") { ready(); k.reveal("bills this month"); k.tap("bills this month"); k.settle(1200); k.picture("to_bills"); k.nav(Tab.SPEND) }
            // The phone's animations are off here: the first picture after a press is already the end.
            k.step("no motion") { open(Skin.FLICKBOOK, false); k.log("animator scale " + android.provider.Settings.Global.getString(k.app.contentResolver, "animator_duration_scale")); k.onUi { press(k, "Groceries") }; k.burst("off_tile", 3); k.back(); k.settle(900); k.onUi { press(k, "Previous month", true) }; k.burst("off_turn", 9) }
            k.step("words") { open(Skin.FLICKBOOK, false); java.io.File(k.dir, "words.txt").writeText(k.nodes().filter { it.config.contains(androidx.compose.ui.semantics.SemanticsActions.OnClick) }.joinToString("\n") { k.words(it) }) }
        }
        // Slowed down so each frame can be pictured: the shell sets how many times slower.
        if (part == "move") {
            k.step("drop") { theme(Skin.FLICKBOOK, false); k.launch(); k.settle(1500); months(k); k.onUi { k.s.view = Tab.SPEND }; k.waitFor(15_000) { k.has("insights") }; k.burst("drop", 24); k.settle(9000); k.picture("drop_end", 540) }
            k.step("open tile") { k.onUi { press(k, "Groceries") }; k.burst("tile", 26); k.settle(6000); k.back(); k.settle(8000) }
            k.step("turn") { k.reveal("Calendar"); k.settle(1500); k.onUi { press(k, "Previous month", true) }; k.burst("turn", 24); k.settle(7000); k.onUi { press(k, "Next month", true) }; k.burst("turnback", 24); k.settle(7000) }
            k.step("eye") { k.relaunchTop(); k.settle(1000); k.onUi { Privacy.setBalance(k.app, true) }; k.burst("eye", 16); k.settle(3000); k.onUi { Privacy.setBalance(k.app, false) }; k.settle(4000) }
            k.step("event grows") { repeat(3) { k.reveal("Birthday party"); k.settle(5000) }; k.onUi { press(k, "Birthday party, 18") }; k.burst("event", 16); k.settle(6000); k.onUi { press(k, "Back") }; k.burst("event_shut", 12) }
        }
        // The strip behind the clock, before, over and after each page, in both.
        if (part == "strip") for (dark in listOf(true, false)) { val t = if (dark) "dark" else "light"
            fun p(n: String) { k.settle(1500); k.picture("${t}_$n") }
            k.step("strip $t") { open(Skin.FLICKBOOK, dark); p("0_insights")
                k.reveal("Birthday party, 18"); k.settle(800); k.onUi { press(k, "Birthday party, 18") }; p("1_event"); k.back(); p("2_event_closed")
                k.onUi { press(k, "All 4") }; p("3_events"); k.onUi { press(k, "Back") }; p("4_events_closed")
                k.relaunchTop(); k.settle(1500); k.onUi { press(k, "Groceries") }; k.settle(1500); k.onUi { press(k, "BigBasket") }; p("5_shop"); k.back(); p("6_shop_closed"); k.back(); k.settle(900)
                k.nav(Tab.LEDGER); k.nav(Tab.SPEND); p("7_came_back") } }
        // At its own speed, while the shell records the screen.
        if (part == "film") { fun at(n: String) = k.log("AT $n ${System.currentTimeMillis()}")
            k.step("film") { theme(Skin.FLICKBOOK, false); k.launch(); k.settle(2500); months(k); k.settle(1500); at("open"); k.nav(Tab.SPEND); k.settle(3000)
                at("tile"); k.onUi { press(k, "Groceries") }; k.settle(2500); at("leave"); k.back(); k.settle(2500)
                k.reveal("bills this month"); k.settle(1500); at("month back"); k.onUi { press(k, "Previous month", true) }; k.waitFor(9000) { k.find("Diwali") != null }; k.settle(4000); at("month on"); k.onUi { press(k, "Next month", true) }; k.waitFor(9000) { k.find("Birthday party, 18") != null }; k.settle(4000)
                k.reveal("Birthday party, 18"); k.settle(1500); at("event"); k.onUi { press(k, "Birthday party, 18") }; k.settle(2000); at("event shut"); k.back(); k.settle(1500) } }
        k.log("left the app: " + k.external.joinToString(" ;; ")); k.log("END")
    }
    private fun press(k: QaKit, w: String, last: Boolean = false) { val a = androidx.compose.ui.semantics.SemanticsActions.OnClick
        k.nodes().filter { it.config.contains(a) && k.words(it).contains(w, true) }.let { l -> if (last) l.lastOrNull() else l.minByOrNull { it.size.width * it.size.height } }?.config?.get(a)?.action?.invoke() ?: k.log("NO BUTTON '$w'") }
}
