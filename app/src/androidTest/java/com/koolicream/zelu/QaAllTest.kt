package com.koolicream.zelu

import android.app.NotificationManager
import android.appwidget.AppWidgetHost
import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.TextView
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Test
import org.junit.runner.RunWith

// The four screens as one app, on the mock's own payments and bills (20 Dec 2026, 2:30 PM). part = looks | sums | back | duty.
@RunWith(AndroidJUnit4::class)
class QaAllTest {
    private val args = InstrumentationRegistry.getArguments()
    private val v = args.getString("v") ?: "all"
    private val mode = args.getString("mode") ?: "sms"
    private val part = args.getString("part") ?: "looks"

    @Test fun all() {
        val k = QaKit(v); k.png = true
        val tabs = listOf(Tab.LEDGER to "home", Tab.PAYEES to "payments", Tab.SPEND to "insights", Tab.DUES to "bills")
        fun open(skin: Skin = Skin.FLICKBOOK, dark: Boolean = false) { k.prefs("zelu_theme").edit().putString("colours", skin.label).putBoolean("dark", dark).commit(); PayNav.clear(); k.launch(); k.settle(2500); k.ui { k.s.showOnHome(HomePeriod()); k.s.view = Tab.LEDGER }; k.settle(1500) }
        fun now(): MainActivity? { var a: MainActivity? = null; k.inst.runOnMainSync { a = androidx.test.runner.lifecycle.ActivityLifecycleMonitorRegistry.getInstance().getActivitiesInStage(androidx.test.runner.lifecycle.Stage.RESUMED).filterIsInstance<MainActivity>().firstOrNull() }; return a }
        fun again() { k.scenario!!.recreate(); k.settle(3500); now()?.let { k.act = it } }
        fun said(n: Int) = k.nodes().mapNotNull { it.config.getOrNull(SemanticsProperties.Text)?.joinToString("") { t -> t.text } ?: it.config.getOrNull(SemanticsProperties.ContentDescription)?.joinToString("") }.filter { it.isNotBlank() }.distinct().take(n).joinToString(" | ")
        fun big(w: String) { val a = androidx.compose.ui.semantics.SemanticsActions.OnClick; val n = k.nodes().filter { it.config.contains(a) && k.words(it).contains(w) }.maxByOrNull { it.size.width * it.size.height } ?: run { k.log("NOTHING BIG $w"); return }; k.onUi { n.config[a].action?.invoke() }; k.settle() }
        fun key(c: String) { val n = k.nodes().lastOrNull { it.config.getOrNull(SemanticsProperties.ContentDescription)?.any { d -> d == c } == true && it.config.contains(androidx.compose.ui.semantics.SemanticsActions.OnClick) } ?: run { k.log("NO KEY $c"); return }; k.onUi { n.config[androidx.compose.ui.semantics.SemanticsActions.OnClick].action?.invoke() }; k.settle(300) }
        k.step("seed") { QaInsightsTest().seedFor(k) }

        if (part == "looks") for ((t, skin, dark) in listOf(Triple("flick_light", Skin.FLICKBOOK, false), Triple("flick_dark", Skin.FLICKBOOK, true), Triple("chit_light", Skin.CHIT_BOARD, false), Triple("chit_dark", Skin.CHIT_BOARD, true))) {
            k.step("tabs $t") { open(skin, dark); for ((tab, n) in tabs) { k.nav(tab); if (tab == Tab.SPEND) k.waitFor(15_000) { k.has("insights") }; k.settle(2500); k.shot("${n}_$t", if (tab == Tab.PAYEES) 1 else 3) } }
            k.step("twice $t") { open(skin, dark); for ((tab, _) in tabs + tabs.first()) repeat(2) { k.nav(tab, true); k.settle(300) }; k.log("TWICE ok") }
            k.step("payment $t") { open(skin, dark); k.reveal("Recent"); k.tap("DMart"); k.settle(1500); k.shot("payment_$t", 2); k.back(); k.settle(900); k.picture("payment_back_$t") }
            k.step("shop $t") { open(skin, dark); k.nav(Tab.SPEND); k.waitFor(15_000) { k.has("insights") }; k.settle(1500); k.tap("Groceries"); k.settle(1800); k.shot("category_$t", 2); k.tap("BigBasket"); k.settle(1500); k.shot("shop_$t"); k.back(); k.settle(900); k.back(); k.settle(900) }
            k.step("bill $t") { open(skin, dark); k.nav(Tab.DUES); k.settle(2500); big("Electricity"); k.settle(2000); k.shot("bill_$t", 2); k.back(); k.settle(900); k.picture("bill_back_$t") }
            k.step("sheets $t") { open(skin, dark); k.tapTag("add-transaction"); k.settle(1200); k.picture("add_$t"); k.back(); k.settle(700); k.tap("Menu"); k.settle(900); k.picture("menu_$t"); k.back(); k.settle(700); k.tapTag("home-period"); k.settle(900); k.picture("period_$t"); k.back(); k.settle(700); k.tapTag("home-safe"); k.settle(900); k.picture("safe_$t"); k.back() }
        }

        if (part == "sums") for ((n, p) in listOf("december" to HomePeriod(), "november" to HomePeriod("m", 1), "three" to HomePeriod("3"), "all" to HomePeriod("all"))) k.step("sums $n") {
            open(); k.ui { k.s.showOnHome(p) }; k.settle(2500)
            for ((tab, name) in tabs) { k.nav(tab); if (tab == Tab.SPEND) k.waitFor(15_000) { k.has("insights") }; if (tab == Tab.DUES && n == "november") { k.settle(1500); k.tap("Previous month") }; k.settle(3000); k.log("SAYS $n $name: " + said(26)); k.picture("sum_${n}_$name") }
            val c = k.app; val s = k.s; val today = Dates.today(); val b = loadBillData(c, s.reminders, s.rows, s.reminderState, today)
            if (n == "december" || n == "november") { val (from, to) = MonthCycle.range(if (n == "december") Dates.todayMonth() else Dates.shiftMonth(Dates.todayMonth(), -1)); val m = billsBetween(b, from, to)
                if (n == "november") { k.nav(Tab.SPEND); k.waitFor(15_000) { k.has("insights") }; k.settle(1500); k.reveal("Calendar"); k.settle(1500); k.log("CALENDAR " + k.nodes().map { k.words(it) }.filter { "bill" in it }.take(4)); k.reveal("bills this month"); k.settle(900); k.picture("sum_november_calendar") }
                k.log("RULES $n $from..$to bills left ${m.left.size} ${m.leftSum} paid ${m.paid.size} ${m.paidSum} needYou ${m.needYou}") } }

        if (part == "back") {
            for (remade in listOf(false, true)) k.step("search kept $remade") { open(); k.nav(Tab.PAYEES); k.settle(1500); k.tap("Search"); k.settle(2500); k.log("searching ${PayNav.searching} on ${k.s.view}"); if (remade) again(); k.picture("back_search_$remade")
                for (i in 1..5) { k.back(); k.settle(1200); k.log("BACK $i -> searching ${PayNav.searching} on ${k.s.view} leaving ${k.find("Leave Zelu?") != null}") }; k.picture("back_search_${remade}_end") }
            k.step("category kept") { open(); k.nav(Tab.SPEND); k.waitFor(15_000) { k.has("insights") }; k.settle(1500); k.tap("Groceries"); k.settle(1800); again(); k.settle(1500); k.picture("back_category"); k.back(); k.settle(1500); k.log("BACK 1 -> on ${k.s.view}"); k.picture("back_category_1"); k.back(); k.settle(900); k.log("BACK 2 -> on ${k.s.view}") }
            k.step("bill kept") { open(); k.nav(Tab.DUES); k.settle(2500); big("Electricity"); k.settle(1800); k.log("bill open at first ${BillsUi.open != null}"); again(); k.settle(1500); k.log("bill open ${BillsUi.open != null}"); k.picture("back_bill"); k.back(); k.settle(1500); k.log("BACK 1 -> bill open ${BillsUi.open != null} on ${k.s.view}"); k.back(); k.settle(900); k.log("BACK 2 -> on ${k.s.view}") }
            k.step("payment over bills") { open(); k.reveal("Recent"); k.tap("DMart"); k.settle(1500); again(); k.settle(1000); k.log("payment open ${k.s.detailRow != null}"); k.back(); k.settle(1200); k.log("BACK 1 -> payment open ${k.s.detailRow != null} on ${k.s.view}") }
            k.step("add from every tab") { for ((tab, n) in tabs) { open(); k.nav(tab); k.settle(1500); k.tapTag("add-transaction"); k.settle(1200); key("7"); k.tap("Save payment"); k.settle(2500); k.log("ADDED from $n, now on ${k.s.view}, rows ${k.s.rows.count { it.source == "manual" && it.paise == 700L }}"); k.picture("added_$n") } }
            fun line(w: String) { k.nav(Tab.LEDGER); k.settle(2200); k.log("SAFE $w: " + k.nodes().map { k.words(it) }.firstOrNull { "till payday" in it || "short for bills" in it }) }
            k.step("safe after a tick") { open(); line("before"); k.nav(Tab.DUES); k.settle(2500); k.tap("Mark paid"); k.settle(2500); k.picture("safe_bills_ticked"); line("ticked"); k.picture("safe_home_ticked"); k.tapTag("home-safe"); k.settle(900); k.picture("safe_sheet_ticked"); k.log("SHEET " + said(60)); k.back(); k.settle(700)
                k.scenario?.close(); k.scenario = null; k.launch(); k.settle(3500); line("opened again")
                val c = k.app; val now = Dates.today(); val hour = System.currentTimeMillis()
                Storage.saveRows(c, listOf(Row("qa-late-sms", now, paiseOf(4000.0), Dir.DEBIT, "Sunita K", null, "Paid at 2:40 PM", "sms", "Your bank 0000", Kind.EXPENSE, "Family", hour))); k.scenario?.close(); k.scenario = null; k.launch(); k.settle(3500); line("its message came") ; k.picture("safe_home_message")
                Storage.saveRows(c, Storage.loadRows(c).filter { it.id != "qa-late-sms" }, replace = true) }
            // Without leaving the app: Undo, then the bank's message comes; "Not paid" with only another bill's payment to go by.
            k.step("message after undo") { open(); val c = k.app; val b = k.s.reminders.first { it.counterparty == "House help" && it.dueDate == "2026-12-15" }; k.nav(Tab.DUES); k.settle(2500); k.tap("Mark paid"); k.settle(1200); k.tap("Undo"); k.settle(150); k.log("AT ONCE late again " + (k.find("Not marked paid") != null)); k.settle(2000)
                Storage.saveRows(c, listOf(Row("qa-own-sms", "2026-12-18", paiseOf(4000.0), Dir.DEBIT, "House help", null, "Paid at 9:10 AM", "sms", "Your bank 0000", Kind.EXPENSE, "Family", Dates.parse("2026-12-18").timeInMillis + 33_000_000L))); k.onUi { k.s.reload() }; k.settle(4000)
                val on = k.app.let { loadBillData(it, k.s.reminders, k.s.rows, k.s.reminderState, Dates.today()) }.let { d -> val (f, t) = MonthCycle.range(Dates.todayMonth()); billsBetween(d, f, t) }.all.first { it.bill.id == b.id }.paid; k.log((if (on) "" else "FAILED ") + "MESSAGE after undo ticks it: $on"); k.picture("undo_then_message")
                Storage.saveRows(c, Storage.loadRows(c).filter { it.id != "qa-own-sms" }, replace = true) }
            k.step("not paid with another's payment") { val c = k.app; Storage.saveReminders(c, listOf(Reminder("qa-post", "2026-12-17", 999.0, null, "Airtel postpaid two", "Your bank 0000", false, "", "sms"), Reminder("qa-fiber", "2026-12-18", 999.0, null, "Airtel fiber", "Your bank 0000", false, "", "sms")))
                Storage.saveRows(c, listOf(Row("qa-air", "2026-12-17", paiseOf(999.0), Dir.DEBIT, "Airtel postpaid two", null, "Paid at 9:10 AM", "sms", "Your bank 0000", Kind.EXPENSE, "Bills", Dates.parse("2026-12-17").timeInMillis + 33_000_000L))); open(); k.nav(Tab.DUES); k.settle(3000)
                fun paid(id: String) = loadBillData(c, k.s.reminders, k.s.rows, k.s.reminderState, Dates.today()).let { d -> val (f, t) = MonthCycle.range(Dates.todayMonth()); billsBetween(d, f, t) }.all.firstOrNull { it.bill.id == id }?.paid
                k.log("AIRTEL before post ${paid("qa-post")} fiber ${paid("qa-fiber")}"); k.reveal("Airtel fiber"); big("Airtel fiber"); k.settle(1800); k.picture("notpaid_page"); k.tap("Not paid"); k.settle(2500); k.picture("notpaid_after"); val f = paid("qa-fiber"); k.log((if (f == false && paid("qa-post") == true) "" else "FAILED ") + "AIRTEL after post ${paid("qa-post")} fiber $f stored ${Storage.loadReminderState(c)["qa-fiber"]}") }
            k.step("safe paid five days before the tick") { open(); val c = k.app; val b = k.s.reminders.first { it.counterparty == "House help" && it.dueDate == "2026-12-15" }; Storage.setReminderDone(c, b.id, null)
                Storage.saveRows(c, listOf(Row("qa-early-sms", "2026-12-15", paiseOf(4000.0), Dir.DEBIT, "Sunita K", null, "Paid at 9:10 AM", "sms", "Your bank 0000", Kind.EXPENSE, "Family", Dates.parse("2026-12-15").timeInMillis + 33_000_000L))); k.scenario?.close(); k.scenario = null; k.launch(); k.settle(3500); line("paid early, not ticked"); k.picture("safe_early_before")
                k.nav(Tab.DUES); k.settle(2500); k.tap("Mark paid"); k.settle(2500); line("ticked five days later"); k.picture("safe_early_ticked"); k.tapTag("home-safe"); k.settle(900); k.picture("safe_early_sheet"); k.back(); k.settle(700)
                Storage.saveRows(c, Storage.loadRows(c).filter { it.id != "qa-early-sms" }, replace = true) }
            k.step("safe after a tick taken back") { open(); val b = k.s.reminders.first { it.counterparty == "House help" && it.dueDate == "2026-12-15" }; Storage.setReminderDone(k.app, b.id, null); k.scenario?.close(); k.scenario = null; k.launch(); k.settle(3500); line("start"); k.nav(Tab.DUES); k.settle(2500); k.tap("Mark paid"); k.settle(1200); k.tap("Undo"); k.settle(2500); line("undone"); k.log("MARK ${Storage.loadReminderState(k.app)[b.id]}") }
        }

        // Real fingers on the Add sheet's pad, slow, quick and overlapping: what is shown, and what is saved.
        if (part == "pad") {
            val words = mapOf('+' to "Plus", '-' to "Minus", '<' to "Delete last digit", 'o' to "00")
            fun keys(t: String) = t.map { words[it] ?: "$it" }
            val sums = listOf("1o+8o" to 900_00L, "12345" to 12_345_00L, "987.50" to 987_50L, "5o-75" to 425_00L, "111111" to 111_111_00L, "4o4<<6" to 4_006_00L.let { 406_00L }, "120+80" to 200_00L)
            for ((name, d, g, roll) in listOf(Quad("normal", 70L, 280L, false), Quad("quick", 45L, 110L, false), Quad("very quick", 25L, 60L, false), Quad("two thumbs", 60L, 110L, true))) for (round in 1..2) k.step("pad $name $round") {
                open(); for ((t, want) in sums) { val before = k.s.rows.map { it.id }.toSet()
                    k.tapTag("add-transaction"); k.settle(1100); k.sheetEnd("Save payment"); k.touchKeys(keys(t), d, g, roll); k.settle(500); val w = moneyExact(want / 100.0)
                    k.amountIs(w, "$name $t"); if (round == 1 && (t == "1o+8o" || k.shownAmount() != w)) k.picture("pad_${name.replace(' ', '_')}_" + t.replace("+", "p").replace("-", "m").replace("<", "d"))
                    k.touchKeys(listOf("Save payment"), 60, 200); k.waitFor(6000) { k.s.rows.any { it.id !in before } }; k.settle(900)
                    val new = k.s.rows.filter { it.id !in before }; k.log((if (new.size == 1 && new[0].paise == want) "SAVED ok " else "FAILED saved ") + "$name $t: ${new.map { it.amount }}")
                    new.forEach { r -> k.ui { k.s.forget(r.id) } }; k.settle(700) } }
        }

        if (part == "duty") {
            val nm = k.app.getSystemService(NotificationManager::class.java)
            fun shown() = nm.activeNotifications.map { it.notification }.filter { it.channelId == "dues" || it.actions?.any { a -> a.title == "Mark paid" } == true }
            k.step("reminders") { open(); val c = k.app; nm.cancelAll(); DueReminders.check(c); k.settle(1500); shown().forEach { k.log("REMINDS ${it.extras.getCharSequence("android.title")} / ${it.extras.getCharSequence("android.text")}") }; k.log("REMINDERS ${shown().size}")
                k.nav(Tab.DUES); k.settle(2500); k.log("BILLS " + said(40)); k.picture("duty_bills") }
            k.step("mark paid") { open(); val c = k.app; nm.cancelAll(); DueReminders.check(c); k.settle(1500); val one = shown().firstOrNull(); k.log("PRESS on ${one?.extras?.getCharSequence("android.title")}"); one?.actions?.first { it.title == "Mark paid" }?.actionIntent?.send(); k.settle(3000); k.log("REMINDERS LEFT ${shown().size}")
                k.scenario?.close(); k.scenario = null; open(); k.nav(Tab.DUES); k.settle(2500); k.log("BILLS " + said(40)); k.picture("duty_paid"); nm.cancelAll(); DueReminders.check(c); k.settle(1500); shown().forEach { k.log("STILL REMINDS ${it.extras.getCharSequence("android.title")}") } }
            k.step("widget") { open(); val c = k.app; val m = AppWidgetManager.getInstance(c); val host = AppWidgetHost(c, 77); val id = host.allocateAppWidgetId(); val ok = m.bindAppWidgetIdIfAllowed(id, ComponentName(c, ZeluWidget::class.java)); k.log("BOUND $ok")
                if (ok) { host.startListening(); lateinit var box: FrameLayout; val d = c.resources.displayMetrics.density
                    for ((t, dark, hide) in listOf(Triple("light", false, false), Triple("dark", true, false))) { k.prefs("zelu_theme").edit().putBoolean("dark", dark).commit()
                        k.onUi { box = FrameLayout(k.act!!); box.setBackgroundColor(0xFF6688AA.toInt()); val w = host.createView(c, id, m.getAppWidgetInfo(id)); box.addView(w, FrameLayout.LayoutParams((330 * d).toInt(), (200 * d).toInt()).apply { topMargin = (90 * d).toInt(); leftMargin = (15 * d).toInt() }); k.act!!.addContentView(box, ViewGroup.LayoutParams(-1, -1)) }
                        ZeluWidget.refresh(c); k.settle(2500); val out = ArrayList<String>(); k.onUi { fun go(x: View) { if (x.visibility != View.VISIBLE) return; if (x is TextView) out.add(x.text.toString()); if (x is ViewGroup) for (i in 0 until x.childCount) go(x.getChildAt(i)) }; go(box) }
                        k.log("WIDGET $t: " + out.joinToString(" | ")); k.picture("widget_$t"); k.onUi { (box.parent as ViewGroup).removeView(box) } }
                    host.stopListening(); host.deleteAppWidgetId(id) }
                val b = loadBillData(c, Storage.loadReminders(c), Storage.loadRows(c), Storage.loadReminderState(c), Dates.today()); billsBetween(b, Dates.today(), Dates.shiftDays(Dates.today(), 10)).left.forEach { k.log("NEXT ${billName(it.bill)} ${it.bill.amount} ${it.bill.dueDate} estimate ${it.estimate}") } }
k.step("tapped reminder") { open(); val c = k.app; nm.cancelAll(); DueReminders.check(c); k.settle(1500); val one = shown().firstOrNull(); one?.contentIntent?.send(); k.settle(4000); now()?.let { k.act = it }; k.log("AFTER TAP " + said(5)); k.picture("reminder_tapped") }
        }
        k.log("left the app: " + k.external.joinToString(" ;; ")); k.log("END")
    }
}

private data class Quad(val name: String, val down: Long, val gap: Long, val roll: Boolean)
