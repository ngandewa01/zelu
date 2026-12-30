package com.koolicream.zelu

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Test
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.ui.unit.dp
import org.junit.runner.RunWith

// Home on the approved mock's own made-up numbers, so a picture of the app can be laid beside a picture of the mock.
// The phone's date is set to 20 Dec 2026, 2:30 PM, as in the mock. Arguments: v = name, mode = sms | new | hand, and with SMS: two, one, none, in (this month's payments), short (bills above what is left).
@RunWith(AndroidJUnit4::class)
class QaHomeTest {
    private val args = InstrumentationRegistry.getArguments()
    private val v = args.getString("v") ?: "home"
    private val mode = args.getString("mode") ?: "sms"
    private val only = args.getString("look")?.takeIf { it.isNotBlank() }   // flick_light, flick_dark, chit_light, chit_dark: one look alone
    private val history = "2025-10-27:1630,2130,1990,560,800,1850,740,1000,1930,2070,1570,2010,2230,1370,940,1240,2280,1500,860,1950,580,1890,430,2030,1220,1420,1520,1640,1800,1080,3060;2025-11-27:760,2550,3640,600,1050,700,2390,1020,1760,3490,980,1490,910,1990,930,2260,3920,1140,2210,1250,640,1800,1610,1830,2090,2180,1720,1600,1470,2900;2025-12-27:1500,1810,1700,370,830,1200,1010,590,810,1390,1890,2240,1140,1700,510,2250,1840,2200,620,1940,410,910,2050,2750,2000,1940,1140,840,500,1420,3110;2026-01-27:410,1410,2130,1860,710,1560,1780,330,1850,1710,930,1190,1340,1580,1880,700,2190,1350,1240,830,1890,370,790,1820,400,1870,810,380,1500,540,1890;2026-02-27:1520,1670,1570,2310,940,630,1410,2310,1800,2900,2450,640,2210,2230,2200,1470,1560,1090,430,2130,2360,2060,1900,1720,960,620,860,2200;2026-03-27:380,1360,2220,1990,870,1210,470,1880,1090,1360,1430,1640,540,2170,1780,1820,2140,400,1220,990,2030,1390,630,2850,1250,830,600,1580,510,980,2260;2026-04-27:1540,1480,3660,2300,1070,2230,1870,2040,680,2390,800,1010,1170,570,1910,540,3480,2040,2470,2340,2360,1130,1710,2750,1980,1330,530,1450,2130,2500;2026-05-27:2410,1220,2200,2030,1010,680,840,1670,2130,2900,1980,2130,1570,720,1540,1050,1960,1230,1120,1130,2090,540,380,1900,2270,1530,2380,930,1280,1480,2630;2026-06-27:1200,980,2840,1770,950,1270,1860,1330,1410,1380,1030,1130,1870,830,1200,1470,2540,540,1860,2000,1820,1930,1150,3070,570,1670,2000,470,550,590;2026-07-27:1970,790,1650,1580,910,1800,990,1070,820,1890,2030,2080,380,940,940,1860,1310,1740,750,1000,1640,1380,1830,2340,910,1830,1720,1870,1710,1610,2380;2026-08-27:1270,810,2970,1840,1140,770,2470,1090,400,3050,1590,1610,970,1360,920,670,2470,1450,1890,2330,1910,1160,990,2200,1570,2550,1910,1860,1380,1080,1930;2026-09-27:3220,910,2420,2430,1620,2110,2150,1220,2750,2220,980,930,2060,2170,960,1760,4650,1070,930,1740,2530,870,2660,5200,2830,950,2380,1980,920,3320;2026-10-27:1670,3320,770,1080,1550,1710,680,2600,3390,1480,1180,2360,2070,680,1690,2540,2100,870,1840,1660,920,610,4230,2810,780,1560,2780,950,1500,3300,2080;2026-11-27:2140,980,1460,1720,720,1180,1640,860,1460,1520,940,1180,1260,610,1390,1080,1250,2860,3420,2240,3880,2610,3090,2690"
    private fun ms(date: String, time: String): Long { val c = Dates.parse(date); val (h, m) = time.split(":").map { it.toInt() }; c.set(java.util.Calendar.HOUR_OF_DAY, h); c.set(java.util.Calendar.MINUTE, m); return c.timeInMillis }
    private val sms = mode !in setOf("new", "hand")
    private var n = 0
    private fun row(date: String, time: String, who: String, cat: String, amount: Double, acc: String = YB, kind: Kind = Kind.EXPENSE, src: String = "sms") =
        Row("qa" + (n++), date, paiseOf(amount), if (kind == Kind.EXPENSE) Dir.DEBIT else Dir.CREDIT, who, null, if (src == "manual") "Added by you" else "Paid at $time", src, acc, kind, cat, ms(date, time))

    private fun fill(c: android.content.Context) {
        MonthCycle.save(c, MonthCycle.Rule(payday = true, fromEnd = true, n = 2))
        Storage.saveMonthlyBudget(c, 60000.0)
        fun bill(who: String, a: Double, due: String) { Storage.addManualReminder(c, who, a, due, false); Thread.sleep(4) }
        if (sms) {
            val names = listOf("Swiggy" to "Food", "BigBasket" to "Groceries", "Rapido" to "Transport", "Myntra" to "Shopping", "MedPlus" to "Health", "Suresh N" to "Family", "Laundry" to "Other")
            val out = ArrayList<Row>()
            for (m in history.split(";")) { val (from, d) = m.split(":"); d.split(",").forEachIndexed { i, a -> val day = Dates.shiftDays(from, i); if (day < "2026-12-20") { val (w, k) = names[(i * 5 + a.toInt()) % names.size]; out += row(day, "18:20", w, k, a.toDouble()) } } }
            val t = "2026-12-20"
            out += listOf(row(t, "13:05", "DMart", "Shopping", 870.0), row(t, "10:58", "Swiggy", "Food", 384.0), row(t, "10:45", "Apollo Pharmacy", "Health", 420.0), row(t, "10:30", "Sri Sai Vegetables", "Groceries", 160.0),
                row(t, "10:12", "Meera K", "Received", 2400.0, SB, Kind.INCOME), row(t, "10:02", "Blinkit", "Groceries", 590.0, SB), row(t, "09:20", "Rapido", "Transport", 96.0, SB), row(t, "08:40", "Ramesh auto", "Transport", 140.0), row(t, "08:10", "Anna Tea Stall", "Food", 30.0),
                row("2026-11-27", "09:30", "Salary", "Salary", 186000.0, SA, Kind.INCOME))
            val kept = when (mode) { "two" -> out.filter { it.date < "2026-11-27" } + out.filter { it.date == t }.take(2); "one" -> out.filter { it.date < "2026-11-27" } + out.filter { it.date == t }.take(1)
                "none" -> out.filter { it.date < "2026-11-27" }; "in" -> out.filter { it.date < t } + out.filter { it.date == t && it.ms <= ms(t, "10:12") }; else -> out }
            Storage.saveRows(c, kept)
            Storage.saveBalances(c, emptyMap(), mapOf(YB to (312480.0 to ms(t, "13:05")), SA to (148620.0 to ms("2026-12-19", "17:00")), SB to (74329.0 to ms(t, "10:12")), JA to (41250.0 to ms("2026-12-18", "10:12"))))
            bill("House help", 4000.0, "2026-12-15"); bill("Gym membership", 1500.0, "2026-12-20"); bill("Electricity", 2140.0, "2026-12-24"); bill("Jio fiber", 1178.0, "2026-12-26"); bill("Milk, monthly", 1860.0, "2026-12-28"); bill("Society maintenance", 3500.0, "2026-12-29")
            if (mode == "short") bill("School fees", 9000.0, "2026-12-27")
            Storage.confirmShownAccounts(c)
        }
        if (mode == "hand") {
            fun add(d: String, t: String, who: String, cat: String, a: Double, acc: String) = Storage.addManualTxn(c, row(d, t, who, cat, a, acc, src = "manual"), null)
            add("2026-12-20", "10:30", "Sri Sai Vegetables", "Groceries", 160.0, YB); add("2026-12-20", "08:40", "Ramesh auto", "Transport", 140.0, "Cash"); add("2026-12-20", "08:10", "Anna Tea Stall", "Food", 30.0, "Cash")
            add("2026-12-19", "19:45", "MedPlus", "Health", 420.0, YB); add("2026-12-19", "13:20", "Hotel Sitara", "Food", 650.0, "Cash"); add("2026-12-18", "18:30", "Electricity bill", "Bills", 1700.0, YB)
            Storage.saveTypedBalance(c, YB, 312480.0); Storage.saveTypedBalance(c, SA, 148620.0); Storage.saveTypedBalance(c, "Cash", 2140.0)
            bill("House help", 4000.0, "2026-12-15"); bill("Mobile recharge", 299.0, "2026-12-24"); bill("Rent", 15000.0, "2026-12-29")
        }
    }

    internal fun seedFor(k: QaKit) { k.seed(emptyList()) { c -> fill(c) }; k.prefs("zelu_theme").edit().putString("colours", Skin.FLICKBOOK.label).putBoolean("dark", false).commit() }

    @Test fun home() {
        val k = QaKit(v); k.skipIntro = mode != "sms"
        k.log("today ${Dates.today()} ${k.app.resources.displayMetrics}")
        k.step("seed") { k.seed(emptyList()) { c -> fill(c) } }
        fun theme(skin: Skin, dark: Boolean) = k.prefs("zelu_theme").edit().putString("colours", skin.label).putBoolean("dark", dark).commit()
        k.png = true
        if (mode in setOf("two", "one", "none", "in", "short")) {
            for ((skin, dark) in listOf(Skin.FLICKBOOK to false, Skin.CHIT_BOARD to true)) k.step("home $skin") { theme(skin, dark); k.launch(); k.settle(2500); k.shot("home_${mode}_" + (if (dark) "chit_dark" else "flick_light"), 2)
                if (mode == "short") { k.tapTag("home-safe"); k.settle(700); k.picture("safe_short_" + (if (dark) "chit_dark" else "flick_light")); k.back() } }
            k.log("END"); return
        }
        for (skin in Skin.entries) for (dark in listOf(false, true)) {
            val t = (if (skin == Skin.FLICKBOOK) "flick" else "chit") + "_" + (if (dark) "dark" else "light")
            if (only != null && only != t) continue
            k.step("home $t") { theme(skin, dark); k.launch(); k.settle(9000); k.shot("home_${mode}_$t", 3); k.toEnd("home-banks"); k.shot("banks_${mode}_$t") }
            fun fresh() { theme(skin, dark); k.ui { k.s.showOnHome(HomePeriod()) }; k.launch(); k.settle(1200) }
            if (mode == "new") { k.step("period $t") { k.tapTag("home-period"); k.settle(700); k.picture("per_new_$t"); k.back() }
                k.step("first $t") { fresh(); k.tapTag("add-transaction"); k.settle(900); for (x in "250") k.tap("$x"); k.tap("Save payment"); k.settle(1300); k.shot("saved_new_$t"); Storage.setOverride(k.app, k.s.rows.first().id, Kind.IGNORE, Storage.DELETED) } }
            if (mode != "sms") continue
            k.step("letters $t") { fresh(); k.ui { k.act!!.addContentView(androidx.compose.ui.platform.ComposeView(k.act!!).apply { setContent { Letters() } }, android.view.ViewGroup.LayoutParams(-1, -1)) }; k.settle(1200); k.shot("letters_$t") }
            k.step("month $t") { fresh(); k.ui { k.s.showOnHome(HomePeriod("m", 1)) }; k.settle(3500); k.shot("past_$t", 3) }
            k.step("three $t") { fresh(); k.ui { k.s.showOnHome(HomePeriod("3")) }; k.settle(3500); k.shot("three_$t") }
            k.step("all $t") { fresh(); k.ui { k.s.showOnHome(HomePeriod("all")) }; k.settle(3500); k.shot("all_$t"); k.ui { k.s.showOnHome(HomePeriod()) } }
            k.step("hidden $t") { fresh(); k.ui { Privacy.setBalance(k.app, true) }; k.shot("hidden_$t", 2); k.launch(); k.settle(900); k.tapTag("home-safe"); k.settle(600); k.picture("hidden_safe_$t"); k.back(); k.ui { Privacy.setBalance(k.app, false) } }
            k.step("period sheet $t") { fresh(); k.tapTag("home-period"); k.settle(700); k.shot("per_$t"); k.tap("Custom dates"); k.settle(900); k.shot("per_custom_$t"); k.back() }
            k.step("safe sheet $t") { fresh(); k.tapTag("home-safe"); k.settle(700); k.shot("safe_$t"); k.back() }
            k.step("menu sheet $t") { fresh(); k.tap("Menu"); k.settle(700); k.shot("menu_$t"); k.back() }
            k.step("slide $t") { fresh(); k.slideChart("slide_$t") }
            k.step("add $t") { fresh(); k.tapTag("add-transaction"); k.settle(900); k.shot("add_$t"); for (x in listOf("1", "2", "0", "Plus", "8", "0")) k.tap(x); k.shot("add_sum_$t", 2)
                k.tap("Close"); k.settle(700); k.shot("add_discard_$t"); k.tap("Keep editing"); k.settle(600); k.tap("Received"); k.settle(500); k.picture("add_in_$t"); k.tap("Transfer"); k.settle(500); k.picture("add_move_$t"); k.tap("Spent"); k.settle(400)
                k.type("add-note", "Chai"); k.settle(300); k.tap("Save payment"); k.settle(1300); k.shot("saved_$t")
                val got = k.s.rows.firstOrNull { it.counterparty == "Chai" }; k.log("SAVED ${got?.amount} ${got?.account} ${got?.category} ${got?.date}"); k.tap("Undo"); k.settle(1200); k.log("AFTER UNDO " + k.s.rows.count { it.counterparty == "Chai" }) }
            k.step("leave $t") { fresh(); k.back(); k.settle(600); k.shot("leave_$t"); k.tap("Stay") }
            k.step("tabs again $t") { fresh(); k.scrollHome(); for (x in listOf(Tab.LEDGER, Tab.PAYEES, Tab.SPEND, Tab.DUES, Tab.LEDGER)) repeat(2) { k.nav(x) }; k.log("TABS AGAIN ok"); k.picture("tabs_again_$t") }
            for ((nm, tab) in listOf("payments" to Tab.PAYEES, "insights" to Tab.SPEND, "bills" to Tab.DUES)) k.step("tab $nm $t") { k.nav(tab); k.settle(900); k.shot("tab_${nm}_$t") }
        }
        if (mode == "sms" && only in setOf(null, "flick_light")) k.step("choices kept") { theme(Skin.FLICKBOOK, false); k.launch(); k.settle(900); k.tap("Dark theme"); k.settle(1200); k.log("DARK " + ZTheme.dark); k.tap("Menu"); k.settle(600); k.tapTagAny("theme-CHIT_BOARD"); k.settle(1200)
            k.log("SKIN " + Look.skin + " saved " + k.prefs("zelu_theme").all); k.shot("chosen") }
        if (mode == "sms" && only in setOf(null, "flick_light")) k.step("opens") { theme(Skin.FLICKBOOK, false); k.launch(); k.settle(900); k.tap("See all"); k.settle(900); k.log("SEE ALL -> " + k.s.view); k.ui { k.s.view = Tab.LEDGER }; k.settle(600); k.tap("DMart"); k.settle(1000); k.log("ROW -> " + k.s.detailRow?.counterparty); k.shot("row_opened") }
        k.log("left the app: " + k.external.joinToString(" ;; ")); k.log("END")
    }
    private companion object { const val YB = "Your\u00A0bank 0000"; const val SB = "Second\u00A0bank 0000"; const val SA = "Salary\u00A0account 0000"; const val JA = "Joint\u00A0account 0000" }
}

/** The shared letters by themselves, to measure them. */
@androidx.compose.runtime.Composable private fun Letters() {
    val c = Look.colors; val f = Look.fonts
    androidx.compose.foundation.layout.Column(androidx.compose.ui.Modifier.fillMaxSize().background(c.page).padding(start = 16.dp, top = 80.dp)) {
        for (w in listOf(400, 500, 600, 700)) for (even in listOf(false, true)) androidx.compose.material3.Text("20 27 Nov – 11 Dec $w ${if (even) "even" else "plain"}", color = c.ink, style = Look.text(18f, androidx.compose.ui.text.font.FontWeight(w), even = even))
        androidx.compose.material3.Text("Your spending shows up here", color = c.ink, style = Look.text(22f, androidx.compose.ui.text.font.FontWeight.SemiBold, f.head))
        androidx.compose.material3.Text("Your spending shows up here", color = c.ink, style = Look.text(22f, androidx.compose.ui.text.font.FontWeight.SemiBold))
        androidx.compose.material3.Text("₹1,11,111", color = c.ink, style = Look.text(32f, androidx.compose.ui.text.font.FontWeight.SemiBold, f.figure))
        androidx.compose.material3.Text("₹1,11,111", color = c.ink, style = Look.text(32f, androidx.compose.ui.text.font.FontWeight.SemiBold, f.figure, even = false))
        androidx.compose.material3.Text(evenAmounts("₹11,111 for 11 days, 11 Nov"), color = c.ink, style = Look.text(18f))
    }
}
