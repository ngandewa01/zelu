package com.koolicream.zelu

import android.app.NotificationManager
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.view.View
import android.widget.FrameLayout
import android.widget.RemoteViews
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

// Checks that need a phone: alerts, the widget, backup, erase, a payday month, a long history and a new year.
@RunWith(AndroidJUnit4::class)
class QaCheckTest {
    @get:Rule val compose = createEmptyComposeRule()
    private val args = InstrumentationRegistry.getArguments()
    private val v = args.getString("v") ?: "check"
    private lateinit var k: QaKit
    private val c: Context get() = k.app
    private val nm get() = c.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
    private fun alerts() = nm.activeNotifications.joinToString(" ;; ") { n -> "${n.id}: " + n.notification.extras.getCharSequence("android.title") + " / " + n.notification.extras.getCharSequence("android.text") + " / " + n.notification.extras.getCharSequence("android.bigText") }
    private fun day(n: Int) = Dates.shiftDays(Dates.today(), n)
    private fun spentToday() = k.app.let { x -> val t = Dates.today(); Storage.loadRows(x).filter { it.kind == Kind.EXPENSE && it.date == t }.rupees() }

    private fun widget(name: String) {
        val m = ZeluWidget.Companion::class.java.getDeclaredMethod("build", Context::class.java).apply { isAccessible = true }
        val rv = m.invoke(ZeluWidget.Companion, c) as RemoteViews
        val words = ArrayList<String>()
        k.inst.runOnMainSync {
            val box = FrameLayout(c); val view = rv.apply(c, box); box.addView(view)
            val w = (320 * c.resources.displayMetrics.density).toInt(); val h = (150 * c.resources.displayMetrics.density).toInt()
            box.measure(View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(h, View.MeasureSpec.EXACTLY)); box.layout(0, 0, w, h)
            fun go(x: View) { if (x.visibility != View.VISIBLE) return; if (x is android.widget.TextView) words.add(x.text.toString()); if (x is android.view.ViewGroup) for (i in 0 until x.childCount) go(x.getChildAt(i)) }
            go(box)
            val b = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888); box.draw(Canvas(b))
            File(k.dir, "$name.webp").outputStream().use { b.compress(Bitmap.CompressFormat.PNG, 90, it) }
        }
        k.log("WIDGET $name: " + words.joinToString(" | ") + " ; really spent today " + spentToday())
    }
    private fun shade(name: String) { k.inst.uiAutomation.performGlobalAction(android.accessibilityservice.AccessibilityService.GLOBAL_ACTION_NOTIFICATIONS); Thread.sleep(1800); k.picture(name); k.inst.uiAutomation.performGlobalAction(android.accessibilityservice.AccessibilityService.GLOBAL_ACTION_BACK); Thread.sleep(700) }

    @Test fun check() {
        k = QaKit(compose, v)
        k.log("today ${Dates.today()} sdk ${android.os.Build.VERSION.SDK_INT}")
        val pay = MonthCycle.Rule(payday = true, fixed = true, day = 25)
        k.step("seed") { k.seed(QaData.rich()) { x -> Storage.saveMonthlyBudget(x, 60000.0); Storage.setBudget(x, "Food", 6000.0) } }
        k.step("widget") { widget("widget") }
        k.step("daily") { nm.cancelAll(); DailySummary.notifyToday(c); Thread.sleep(500); k.log("DAILY alerts: [" + alerts() + "] really spent today " + spentToday()) }
        k.step("payday alerts") { MonthCycle.save(c, pay); nm.cancelAll(); c.getSharedPreferences("zelu_daily", 0).edit().clear().commit(); DailySummary.notifyToday(c); Thread.sleep(500); k.log("DAILY PAYDAY alerts: [" + alerts() + "] really spent today " + spentToday()); widget("widget_payday"); shade("shade_daily_payday"); MonthCycle.save(c, MonthCycle.Rule()) }
        k.step("payment alerts") { nm.cancelAll(); val rows = Storage.loadRows(c).newestFirst()
            for (r in listOfNotNull(rows.firstOrNull { it.kind == Kind.EXPENSE && it.category == "Food" }, rows.firstOrNull { it.kind == Kind.TRANSFER && it.direction == Dir.DEBIT }, rows.firstOrNull { it.kind == Kind.INCOME }, rows.firstOrNull { it.category == "Unknown" })) { Notifier.notifyTxn(c, r); k.log("ALERT for ${r.kind} ${r.category}: " + alerts()); Thread.sleep(400) }
            shade("shade_payments"); nm.cancelAll() }
        k.step("own transfer alert") { val t = System.currentTimeMillis(); val res = Ingest.ingest(c, listOf(QaData.upi("SELF TRANSFER", 5000.0, t), QaData.upi("ATM WDL", 2000.0, t))); res.rows.forEach { Notifier.notifyTxn(c, it) }; k.log("OWN " + res.rows.map { "${it.kind} ${it.category} ${it.counterparty}" } + " " + alerts()); nm.cancelAll() }
        k.step("hidden widget") { Privacy.setBalance(c, true); widget("widget_hidden"); Privacy.setBalance(c, false) }
        k.step("due reminders") { nm.cancelAll(); Storage.addManualReminder(c, "Netflix", 199.0, day(1), true); Thread.sleep(3); Storage.addManualReminder(c, "Society", 2750.0, day(1), true); Thread.sleep(3); Storage.addManualReminder(c, "Old gym", 1499.0, day(-1), true)
            Ingest.ingest(c, listOf(QaData.upi("STATIONERY SHOP", 199.0, System.currentTimeMillis() - 3 * 86400_000L))); DueReminders.check(c); Thread.sleep(500); k.log("DUES alerts: " + alerts()); shade("shade_dues"); nm.cancelAll() }
        k.step("backup") {
            Profile.save(c, "Asha"); MonthCycle.save(c, pay); c.getSharedPreferences("loan_terms", 0).edit().putString("qa", "1").commit()
            val b = Backup.export(c); k.log("BACKUP holds: " + org.json.JSONObject(b).getJSONObject("prefs").keys().asSequence().toList())
            Storage.saveMonthlyBudget(c, 123.0); Storage.setBudget(c, "Travel", 77.0); Storage.addManualReminder(c, "Added after the backup", 5.0, day(2), true); MonthCycle.save(c, MonthCycle.Rule()); Profile.save(c, "")
            k.log("RESTORE " + Backup.restore(c, b) + " budget ${Storage.loadMonthlyBudget(c)} budgets ${Storage.loadBudgets(c)} bills ${Storage.loadReminders(c).map { it.counterparty }} payday ${MonthCycle.rule.payday} name '${Profile.name(c)}'")
        }
        k.step("erase") { Profile.save(c, "Asha"); MonthCycle.save(c, pay); Storage.eraseAll(c)
            k.log("AFTER ERASE rows ${Storage.loadRows(c).size} left: " + (File(c.applicationInfo.dataDir, "shared_prefs").listFiles()?.map { it.name.removeSuffix(".xml") }?.map { n -> n + "=" + c.getSharedPreferences(n, 0).all.keys.take(8) })) }
        k.step("payday month") { k.seed(QaData.rich()) { x -> Storage.saveMonthlyBudget(x, 60000.0); MonthCycle.save(x, pay) }; k.launch(); for ((n, t) in listOf("home" to Tab.LEDGER, "payments" to Tab.PAYEES, "insights" to Tab.SPEND, "bills" to Tab.DUES)) { k.ui { k.s.view = t }; k.settle(1000); k.shot("payday_$n", if (n == "insights") 6 else 3) }
            k.ui { k.s.exportOpen = true }; k.shot("payday_export", 2); k.ui { k.s.exportOpen = false }; MonthCycle.save(c, MonthCycle.Rule()) }
        k.step("export") { k.ui { k.s.exportOpen = true }; k.settle(700); k.shot("export", 2); k.tap("Export "); k.settle(1500); k.shot("exported"); k.ui { k.s.exportOpen = false } }
        k.step("long history") {
            val now = System.currentTimeMillis(); val msgs = ArrayList<RawSms>(); val names = listOf("SWIGGY", "ZOMATO", "BIGBASKET", "UBER INDIA", "AMAZON PAY", "APOLLO PHARMACY", "RAHUL SHARMA", "METRO CASH", "BLINKIT", "IRCTC")
            for (i in 0 until 6000) msgs.add(QaData.upi(names[i % names.size], 50.0 + (i * 37) % 900, now - i * 4L * 3600_000))
            val t0 = System.currentTimeMillis(); k.seed(msgs); val t1 = System.currentTimeMillis(); k.log("LONG seed of 6000 took ${t1 - t0} ms, rows ${Storage.loadRows(c).size}")
            val t2 = System.currentTimeMillis(); k.launch(); k.log("LONG launch took ${System.currentTimeMillis() - t2} ms")
            for ((n, t) in listOf("home" to Tab.LEDGER, "payments" to Tab.PAYEES, "insights" to Tab.SPEND, "bills" to Tab.DUES)) { val a = System.currentTimeMillis(); k.inst.runOnMainSync { k.s.view = t }; k.inst.runOnMainSync { }; k.log("LONG open $n ${System.currentTimeMillis() - a} ms"); k.settle(1000); k.shot("long_$n", 1) }
            k.ui { k.s.period = "year"; k.s.view = Tab.PAYEES }; k.settle(1500); k.shot("long_year")
        }
        k.log("END")
    }

    /** The four pages on whatever day the phone says it is. */
    @Test fun pages() {
        k = QaKit(compose, v)
        k.step("seed") { k.seed(QaData.rich()) { x -> Storage.saveMonthlyBudget(x, 60000.0) }; k.launch(); k.log("today ${Dates.today()} " + k.allText().take(400)) }
        for ((n, t) in listOf("home" to Tab.LEDGER, "payments" to Tab.PAYEES, "insights" to Tab.SPEND, "bills" to Tab.DUES)) { k.step(n) { k.ui { k.s.view = t; k.s.period = "month"; k.s.month = Dates.todayMonth() }; k.settle(1100); k.shot(n, if (n == "insights") 6 else 4) }
            k.step("$n back") { k.ui { k.s.month = Dates.shiftMonth(Dates.todayMonth(), -1) }; k.settle(1000); k.shot("${n}_prev", 2); k.ui { k.s.month = Dates.todayMonth(); k.s.period = "3m" }; k.settle(900); k.shot("${n}_3m", 2); k.ui { k.s.period = "month" } } }
        k.step("widget") { widget("widget") }
        k.log("END")
    }
}
