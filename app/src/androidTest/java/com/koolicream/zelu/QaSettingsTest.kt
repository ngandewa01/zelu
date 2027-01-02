package com.koolicream.zelu

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Test
import org.junit.runner.RunWith

// Settings (the Rhythm Deck) on made-up numbers close to the approved mock's: Asha, a ₹60,000 month that starts on the 2nd
// last working day, ₹41,250 spent, three limits. The phone's date is Tue 29 Dec 2026, 4:20 PM, as in the mock. Each of the
// eight pages is pictured in light and dark, then a few controls are pressed and checked.
@RunWith(AndroidJUnit4::class)
class QaSettingsTest {
    private val args = InstrumentationRegistry.getArguments()
    private val v = args.getString("v") ?: "settings"
    private var n = 0
    private fun ms(date: String, h: Int, m: Int): Long { val c = Dates.parse(date); c.set(java.util.Calendar.HOUR_OF_DAY, h); c.set(java.util.Calendar.MINUTE, m); return c.timeInMillis }
    private fun row(date: String, h: Int, m: Int, who: String, cat: String, amount: Double, acc: String = YB, kind: Kind = Kind.EXPENSE) =
        Row("qs" + (n++), date, paiseOf(amount), if (kind == Kind.EXPENSE) Dir.DEBIT else Dir.CREDIT, who, null, "Paid", "sms", acc, kind, cat, ms(date, h, m))

    private fun fill(c: android.content.Context) {
        MonthCycle.save(c, MonthCycle.Rule(payday = true, fromEnd = true, n = 2))
        Storage.saveMonthlyBudget(c, 60000.0)
        val out = ArrayList<Row>()
        // This month (27 Nov to 29 Dec): ₹41,250 across the categories, the limits' three as the mock has them.
        val cats = listOf("Food" to 7400.0, "Shopping" to 5100.0, "Transport" to 1900.0, "Groceries" to 6200.0, "Bills" to 8600.0, "Other" to 2300.0, "Fuel" to 3100.0,
            "Health" to 1850.0, "Family" to 2500.0, "Education" to 1200.0, "Gifts" to 700.0, "Entertainment" to 400.0)
        val t = "2026-12-29"
        // Today's five payments, as on the mock's clock; they are part of the totals above.
        val today = listOf(row(t, 8, 12, "Chai Point", "Other", 120.0), row(t, 11, 34, "Blinkit", "Groceries", 590.0), row(t, 13, 5, "Rapido", "Transport", 160.0),
            row(t, 13, 41, "Swiggy", "Food", 384.0), row(t, 15, 52, "Xerox", "Other", 40.0))
        out += today
        val names = mapOf("Food" to "Swiggy", "Shopping" to "Myntra", "Transport" to "Rapido", "Groceries" to "BigBasket", "Bills" to "Electricity", "Other" to "Laundry",
            "Fuel" to "HP Petrol", "Health" to "MedPlus", "Family" to "Suresh N", "Education" to "Udemy", "Gifts" to "Archies", "Entertainment" to "BookMyShow")
        cats.forEachIndexed { ci, (cat, total0) ->
            val total = total0 - today.filter { it.category == cat }.sumOf { it.amount }
            val parts = 4 + ci % 3; val each = Math.floor(total / parts)
            for (p in 0 until parts) { val day = Dates.shiftDays("2026-11-27", (ci * 5 + p * 7) % 32); out += row(day, 10 + p, 15, names.getValue(cat), cat, if (p == parts - 1) total - each * (parts - 1) else each) }
        }
        // Earlier months, so the read strip and the category counts have something to show.
        for (d in 0 until 150) { val day = Dates.shiftDays("2026-06-29", d); if (d % 2 == 0) out += row(day, 18, 20, "Swiggy", "Food", 240.0 + d % 7 * 30) }
        out += listOf(row("2026-10-31", 9, 0, "Salary", "Salary", 98000.0, SA, Kind.INCOME), row("2026-11-27", 9, 0, "Salary", "Salary", 98000.0, SA, Kind.INCOME),
            row("2026-09-30", 9, 0, "Salary", "Salary", 98000.0, SA, Kind.INCOME), row("2026-12-01", 9, 0, "Interest", "Interest", 412.0, SB, Kind.INCOME), row("2026-09-01", 9, 0, "Interest", "Interest", 398.0, JA, Kind.INCOME))
        Storage.saveRows(c, out.filter { it.paise > 0 })
        Storage.setBudget(c, "Food", 8000.0); Storage.setBudget(c, "Shopping", 10000.0); Storage.setBudget(c, "Transport", 4000.0)
        Storage.savePlan(c, mapOf("sip" to "12000"))
        Storage.setAlias(c, "SWGY*INSTAMART BLR", "Swiggy Instamart"); Storage.setAlias(c, "UPI-RAMESH KUMAR-OKSBI", "Milk, Ramesh"); Storage.setAlias(c, "BMTC BUS PASS 0000", "Bus pass")
        Storage.setReadStamp(c, ms(t, 9, 1), ms(t, 8, 12))
        NotifyPrefs.setLeadIndex(c, 1); NotifyPrefs.setDuesAt(c, 9 * 60); NotifyPrefs.setDailyAt(c, 21 * 60); NotifyPrefs.setWeeklyAt(c, 19 * 60)
        Storage.confirmShownAccounts(c)
    }

    @Test fun settings() {
        val k = QaKit(v)
        k.log("today ${Dates.today()} ${k.app.resources.displayMetrics}")
        k.step("seed") { k.seed(emptyList()) { c -> fill(c) } }
        fun theme(dark: Boolean) = k.prefs("zelu_theme").edit().putString("colours", Skin.FLICKBOOK.label).putBoolean("dark", dark).commit()
        for (dark in listOf(false, true)) {
            val t = if (dark) "dark" else "light"
            for (p in DeckPage.entries) k.step("page ${p.name} $t") {
                theme(dark); k.launch(); k.settle(3000)
                k.ui { k.s.settingsAt = p.ordinal; k.s.settingsOpen = true }
                k.log("deck shown " + k.waitFor(10000) { k.has("deck-scroll") }); k.settle(2500)
                k.shot("${p.ordinal + 1}_${p.name.lowercase()}_$t", 3)
                k.ui { k.s.settingsOpen = false; k.s.settingsAt = 0 }
            }
        }
        fun open(p: DeckPage) { theme(false); k.launch(); k.settle(2500); k.ui { k.s.settingsAt = p.ordinal; k.s.settingsOpen = true }; k.waitFor(10000) { k.has("deck-scroll") }; k.settle(1800) }
        k.step("you sheet") { open(DeckPage.FACE); k.tap("You and your month"); k.settle(900); k.picture("sheet_you"); k.back(); k.settle(700); k.log("after back sheet: settings open " + k.s.settingsOpen) }
        k.step("lever") { open(DeckPage.FACE); val before = NotifyPrefs.dailyOn(k.app); k.tapTag("lever-daily"); k.settle(600); val after = NotifyPrefs.dailyOn(k.app)
            k.log((if (before != after) "" else "FAILED ") + "LEVER daily $before -> $after"); k.picture("lever_off"); k.tapTag("lever-daily"); k.settle(400) }
        k.step("next opens alerts") { open(DeckPage.FACE); k.tapTag("deck-next"); k.settle(1200); k.log("NEXT -> " + k.allText().take(160)); k.picture("next_alerts"); k.back(); k.settle(900); k.log("BACK -> page " + k.allText().take(80)) }
        k.step("pw sheet") { open(DeckPage.BACKUP); k.tapTag("backup-setpw"); k.settle(900); k.picture("sheet_pw"); k.back() }
        k.step("cover") { open(DeckPage.BACKUP); k.scroll(2000f); k.settle(500); k.tapTag("erase-cover"); k.settle(900); k.picture("cover_open"); k.tapTag("erase-button"); k.settle(700); k.picture("erase_confirm"); k.back() }
        k.step("add cat") { open(DeckPage.CATS); k.scroll(3000f); k.settle(400); k.tapTag("cats-add"); k.settle(900); k.picture("sheet_addcat"); k.back() }
        k.step("report") { open(DeckPage.HELP); k.tapTag("help-report"); k.settle(900); k.picture("sheet_report"); k.back() }
        k.step("savings key") { open(DeckPage.FACE); k.scroll(2000f); k.settle(400); k.tap("Savings and investments"); k.settle(1500); k.picture("savings_jump") }
        k.step("hidden") { k.ui { Privacy.setBalance(k.app, true) }; open(DeckPage.FACE); k.picture("face_hidden"); k.ui { Privacy.setBalance(k.app, false) } }
        k.log("left the app: " + k.external.joinToString(" ;; ")); k.log("END")
    }
    private companion object { const val YB = "Your\u00A0bank 0000"; const val SB = "Second\u00A0bank 0000"; const val SA = "Salary\u00A0account 0000"; const val JA = "Joint\u00A0account 0000" }
}
