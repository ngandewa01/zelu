package com.koolicream.zelu

import android.content.Context
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

// Fills an app with made-up payments, bills and choices, and writes down all it holds. The same file is built into the
// older version too, so what it held before an update can be compared with what it holds after.
@RunWith(AndroidJUnit4::class)
class QaUpTest {
    private val c: Context get() = InstrumentationRegistry.getInstrumentation().targetContext.applicationContext
    private val name = InstrumentationRegistry.getArguments().getString("name") ?: "state"

    @Test fun fill() {
        Storage.eraseAll(c); MonthCycle.load(c)
        Ingest.rebuild(c, QaData.rich())
        Storage.setDataVersion(c, Storage.PARSER_VERSION); Storage.confirmShownAccounts(c); Storage.setAccountsConfirmed(c)
        Storage.saveMonthlyBudget(c, 61000.0); Storage.setBudget(c, "Food", 6100.0); Storage.setBudget(c, "Groceries", 9100.0)
        val rows = Storage.loadRows(c).newestFirst(); val spend = rows.filter { it.kind == Kind.EXPENSE }
        Storage.setNote(c, spend[0].id, "Note kept?"); Storage.setNote(c, spend[5].id, "₹ and हिन्दी 🙂")
        spend.take(4).forEach { Storage.setEvent(c, it.id, "Goa trip") }
        Storage.setPayeeRule(c, spend[2].counterparty ?: "x", Kind.EXPENSE, "Shopping"); Storage.setOverride(c, spend[3].id, Kind.IGNORE, "Ignore")
        Storage.addCustomCat(c, "Pets", "🐶", 0xFF336699); Storage.setOverride(c, spend[6].id, Kind.EXPENSE, "Pets")
        Storage.setNotCounted(c, spend[7].id, true)
        spend.firstOrNull { it.amount >= 400 }?.let { Storage.setSplit(c, it.id, listOf(it.amount - 100.0 to it.category, 100.0 to "Food")) }
        Storage.addManualReminder(c, "Gym", 1500.0, Dates.shiftDays(Dates.today(), 2), true); Thread.sleep(5)
        Storage.addManualReminder(c, "Paid one", 800.0, Dates.shiftDays(Dates.today(), 4), false)
        Storage.loadReminders(c).firstOrNull { it.counterparty == "Paid one" }?.let { Storage.setReminderDone(c, it.id, true) }
        Storage.addManualTxn(c, Row("man-qa1", Dates.today(), 12345L, Dir.DEBIT, "Vegetables", null, "Added by you", "manual", "Cash", Kind.EXPENSE, "Groceries", System.currentTimeMillis()), null)
        rows.firstOrNull { it.account.contains("CC") }?.let { Storage.setCardPref(c, it.account, 5, 20000.0) }
        Profile.save(c, "Asha"); MonthCycle.save(c, MonthCycle.Rule(payday = true, fixed = true, day = 25)); MonthCycle.save(c, MonthCycle.Rule())
        for (k in listOf("name", "month", "backup")) c.getSharedPreferences("zelu_setup", 0).edit().putBoolean(k, true).commit()
        write()
    }

    /** A phone past its first questions, with nothing read yet: the app reads the phone's own inbox when it opens. */
    @Test fun begin() {
        Storage.eraseAll(c); MonthCycle.load(c); Storage.setAccountsConfirmed(c); Storage.saveMonthlyBudget(c, 60000.0); Profile.save(c, "Asha")
        for (k in listOf("name", "month", "backup")) c.getSharedPreferences("zelu_setup", 0).edit().putBoolean(k, true).commit()
        android.util.Log.i("ZQA", "BEGIN version ${Storage.dataVersion(c)} of ${Storage.PARSER_VERSION}")
    }

    @Test fun write() {
        val o = JSONObject(); o.put("read by", Storage.dataVersion(c)); o.put("rules", Storage.PARSER_VERSION)
        o.put("payments", JSONArray(Storage.loadRows(c).sortedBy { it.id }.map { "${it.id} ${it.date} ${it.direction} ${it.paise} ${it.kind} ${it.category} ${it.counterparty} ${it.account}" }))
        o.put("bills", JSONArray(Storage.loadReminders(c).sortedBy { it.id }.map { "${it.id} ${it.counterparty} ${it.amount} ${it.dueDate} done=${it.done}" }))
        o.put("bill state", Storage.loadReminderState(c).toSortedMap().toString()); o.put("budget", Storage.loadMonthlyBudget(c)); o.put("budgets", Storage.loadBudgets(c).toSortedMap().toString())
        o.put("notes", Storage.notes(c).toSortedMap().toString()); o.put("events", Storage.events(c).toSortedMap().toString())
        val p = JSONObject(); File(c.applicationInfo.dataDir, "shared_prefs").listFiles()?.map { it.name.removeSuffix(".xml") }?.filter { it.startsWith("zelu") }?.sorted()?.forEach { n -> p.put(n, c.getSharedPreferences(n, 0).all.toSortedMap().toString()) }
        o.put("settings", p); val m = Dates.todayMonth(); o.put("month total", Analytics.categoryTotals(Storage.loadRows(c), m, "All").toSortedMap().toString())
        val d = File(c.getExternalFilesDir(null), "qa/up").apply { mkdirs() }; File(d, "$name.json").writeText(o.toString(1))
        android.util.Log.i("ZQA", "WROTE $name payments ${Storage.loadRows(c).size}")
    }
}
