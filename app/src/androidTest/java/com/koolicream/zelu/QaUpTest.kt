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
        rows.filter { it.account.contains("CC") }.map { it.account }.distinct().forEach { c.getSharedPreferences("zelu_card_limits", 0).edit().putString(it, "17500.0").commit() }
        Profile.save(c, "Asha"); MonthCycle.save(c, MonthCycle.Rule(payday = true, fixed = true, day = 25)); MonthCycle.save(c, MonthCycle.Rule())
        for (k in listOf("name", "month", "backup")) c.getSharedPreferences("zelu_setup", 0).edit().putBoolean(k, true).commit()
        write()
    }

    /** Made-up messages in the phone's own inbox. The phone lets this app write there once the shell has said so (WRITE_SMS). */
    @Test fun inbox() {
        val at = android.net.Uri.parse("content://sms/inbox")
        for ((from, body, day) in INBOX) c.contentResolver.insert(at, android.content.ContentValues().apply { put("address", from); put("body", body); put("date", day); put("read", 1) })
        val n = c.contentResolver.query(at, arrayOf("body"), null, null, null)?.use { q -> var k = 0; while (q.moveToNext()) if (INBOX.any { it.second == q.getString(0) }) k++; k }
        android.util.Log.i("ZQA", (if (n == INBOX.size) "CHECK ok" else "FAILED") + " $n of ${INBOX.size} messages in the inbox")
    }
    private val INBOX = listOf("10" to 1791265860000L, "11" to 1793944260000L, "12" to 1796536260000L).flatMap { (m, t) -> val h = 3_600_000L; listOf(
        Triple("AX-HDFCBK-S", "PAYMENT ALERT! INR 31200.00 deducted from HDFC Bank A/C No 0001 towards UNION BANK OF INDIA UMRN: HDFC7021408260011223", t + 2 * h),
        Triple("VM-SAISON-S", "Your Payment of Loan EMI for Rs. 7450 for Loan Account XXXXXX1234 has been received. Team Asha Saison", t - h),
        Triple("AX-HDFCBK-S", "PAYMENT ALERT! INR 7450.00 deducted from HDFC Bank A/C No 0001 towards ASHA SAISON FINANCE INDIA P UMRN: HDFC7021408260099887", t + h),
        Triple("AX-ICICIT-S", "ICICI Bank Acct XX777 debited for Rs 21,340.00 on 06-$m-26; HOME LOAN EMI. Avl Bal Rs 60,000.00", t + h)) } + listOf(
        Triple("VA-UNIONB-S", "Your Loan A/c *0455 Credited for Rs:31200.00 on 06-10-2026 11:20:30 by BRANCH Avl Bal Rs:12855.00. -Union Bank of India", 1791265860000L),
        Triple("AX-HDFCBK-S", "UPDATE: INR 31,200.00 debited from HDFC Bank XX0001 on 06-OCT-26. Info: ACH D- UNION BANK OF INDIA-0045510. Avl bal:INR 84,120.00", 1791254100000L),
        Triple("VA-UNIONB-S", "Your Loan A/c *0455 Credited for Rs:31200.00 on 06-11-2026 11:20:30 by BRANCH Avl Bal Rs:12855.00. -Union Bank of India", 1793944260000L),
        Triple("AX-HDFCBK-S", "UPDATE: INR 31,200.00 debited from HDFC Bank XX0001 on 06-NOV-26. Info: ACH D- UNION BANK OF INDIA-0045511. Avl bal:INR 84,120.00", 1793932500000L),
        Triple("VA-UNIONB-S", "Your Loan A/c *0455 Credited for Rs:31200.00 on 06-12-2026 11:20:30 by BRANCH Avl Bal Rs:12855.00. -Union Bank of India", 1796536260000L),
        Triple("AX-HDFCBK-S", "UPDATE: INR 31,200.00 debited from HDFC Bank XX0001 on 06-DEC-26. Info: ACH D- UNION BANK OF INDIA-0045512. Avl bal:INR 84,120.00", 1796524500000L),
        Triple("VA-UNIONB-S", "Your Loan A/c *0455 Debited for Rs:23990.00 on 30-11-2026 23:10:11 by INT Avl Bal Rs:12855.00 -Union Bank of India", 1796060460000L),
        Triple("AX-HDFCBK-S", "Txn Rs.320.00 On HDFC Bank Card 4821 At freshmart@ptys by UPI 635212345678 On 18-12 Not You? Call 18000000000", 1797600720000L),
        Triple("AX-HDFCBK-S", "Rs.450.00 without OTP/PIN HDFC Bank Card x4821 At BOOK CORNER On 18-12-2026. Not you? Call 18000000000", 1797604320000L),
        Triple("AX-HDFCBK-S", "Sent Rs.180.00 From HDFC Bank A/C *0001 To WWW GREENSOCIETY COM On 19/12/26 Ref 636200000777 Not You? Call 18000000000", 1797651120000L),
        // The loan's bank in its newer words, beside the older ones.
        Triple("VA-UNIONB-S", "Dear Customer, Your Loan A/c *0455 credited for Rs.31200.00 on 06-12-2026 17:13:13. Outstanding Balance is Rs. -4113273.00. -Union Bank of India.", 1796557393000L),
        // 1.6.04 skipped these two for their last lines.
        Triple("AX-HDFCBK-S", "Sent Rs.640.00 From HDFC Bank A/C *0001 To Zomato On 16/12/26 Ref 636200000640 You have earned 12 reward points on this transaction.", 1797417000000L),
        Triple("AX-HDFCBK-S", "Sent Rs.655.00 From HDFC Bank A/C *0001 To MEERA STORES On 16/12/26 Ref 636200000655 If this was not approved by you, call 18000000000.", 1797418000000L),
        // Moved between two accounts of one person, whose name the banks write differently.
        Triple("AX-HDFCBK-S", "Sent Rs.9100.00 From HDFC Bank A/C *0001 To ASHA KULKARNI On 15/12/26 Ref 636200009100 Not You? Call 18000000000", 1797330000000L),
        Triple("AX-ICICIT-S", "Dear Customer, Acct XX777 is credited with Rs 9100.00 on 15-Dec-26 from MRS ASHA RAMESH KULKARNI. UPI:636200009100-ICICI Bank.", 1797330060000L),
        // A shop's own receipt beside the bank's debit.
        Triple("AX-HDFCBK-S", "Sent Rs.599.00 From HDFC Bank A/C *0001 To Airtel On 14/12/26 Ref 636200000599 Not You? Call 18000000000", 1797240000000L),
        Triple("AD-AIRTEL-S", "Your payment of Rs.599 for Airtel mobile 98XXXXXX01 has been received. Txn ID 778899001122.", 1797240120000L))

    /** A large inbox: many made-up alerts and as many messages that are none, over three years. */
    @Test fun big() {
        val at = android.net.Uri.parse("content://sms/inbox"); val shops = listOf("Zomato", "FreshMart", "Metro Cabs", "BOOK CORNER", "Meera Stores"); val end = 1797000000000L
        for (part in (0 until 18_000).chunked(500)) c.contentResolver.bulkInsert(at, part.map { i -> val t = end - i * 5_256_000L; val d = java.text.SimpleDateFormat("dd/MM/yy", java.util.Locale.US).format(java.util.Date(t))
            android.content.ContentValues().apply { put("read", 1); put("date", t)
                if (i % 2 == 0) { put("address", "AX-HDFCBK-S"); put("body", "Sent Rs.${40 + i % 700}.00 From HDFC Bank A/C *0001 To ${shops[i % 5]} On $d Ref ${636300000000L + i} Not You? Call 18000000000") }
                else { put("address", "VM-OFFERS-P"); put("body", "Hello! Offer number $i ends soon. Visit your nearest store.") } } }.toTypedArray())
        android.util.Log.i("ZQA", "BIG " + c.contentResolver.query(at, arrayOf("_id"), null, null, null)?.use { it.count })
    }

    /** A phone past its first questions, with nothing read yet: the app reads the phone's own inbox when it opens. */
    @Test fun begin() {
        Storage.eraseAll(c); MonthCycle.load(c); Storage.setAccountsConfirmed(c); Storage.saveMonthlyBudget(c, 60000.0); Profile.save(c, "Asha")
        for (k in listOf("name", "month", "backup")) c.getSharedPreferences("zelu_setup", 0).edit().putBoolean(k, true).commit()
        android.util.Log.i("ZQA", "BEGIN version ${Storage.dataVersion(c)} of ${Storage.PARSER_VERSION}")
    }

    /** EMIs an older version saved twice, whose messages are gone from the phone: made up, in the shapes seen in 1.6.03. */
    @Test fun doubles() {
        var n = 0
        fun r(d: String, h: Int, who: String?, acc: String, from: String, paise: Long, raw: String) = Row("qa-double-${n++}", d, paise, Dir.DEBIT, who, null, raw, from, acc, Kind.EXPENSE, "EMI", Dates.parse(d).timeInMillis + h * 3_600_000L)
        val ach = { d: String -> "UPDATE: INR 31,200.00 debited from HDFC Bank XX0001 on $d. Info: ACH D- UNION BANK OF INDIA-UBIN00004551${n}77. Avl bal:INR 84,120.00" }
        val umrn = "PAYMENT ALERT! INR 31200.00 deducted from HDFC Bank A/C No 0001 towards UNION BANK OF INDIA UMRN: HDFC7021408260011223"
        val cred = { d: String -> "Your Loan A/c *0455 Credited for Rs:31200.00 on $d 11:20:30 by BRANCH Avl Bal Rs:12855.00. -Union Bank of India" }
        val saison = "PAYMENT ALERT! INR 7450.00 deducted from HDFC Bank A/C No 0001 towards ASHA SAISON FINANCE INDIA P UMRN: HDFC7021408260099887"
        val got = "Your Payment of Loan EMI for Rs. 7450 for Loan Account XXXXXX1234 has been received. Team Asha Saison"
        val rows = listOf(r("2026-08-06", 14, "UNION Loan 0455", "HDFC 0001", "AX-HDFCBK-S", 3120000L, ach("06-08-26")), r("2026-08-06", 15, "UNION Loan 0455", "UNION 0455", "VA-UNIONB-S", 3120000L, cred("06-08-2026")),
            r("2026-09-06", 14, "UNION Loan 0455", "HDFC 0001", "AX-HDFCBK-S", 3120000L, ach("06-09-26")), r("2026-09-06", 16, "UNION Loan 0455", "HDFC 0001", "AX-HDFCBK-S", 3120000L, umrn),
            r("2026-08-05", 11, "Payment", "", "VM-SAISON-S", 745000L, got), r("2026-08-05", 14, "Asha Saison Finance India P", "HDFC 0001", "AX-HDFCBK-S", 745000L, saison),
            r("2026-09-05", 11, "Payment", "SAISON 1234", "VM-SAISON-S", 745000L, got), r("2026-09-05", 14, "Asha Saison Finance India P", "HDFC 0001", "AX-HDFCBK-S", 745000L, saison))
        android.util.Log.i("ZQA", "SAVED ${Storage.saveRows(c, rows)} of ${rows.size} doubles"); Storage.confirmShownAccounts(c); Storage.setAccountsConfirmed(c)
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
