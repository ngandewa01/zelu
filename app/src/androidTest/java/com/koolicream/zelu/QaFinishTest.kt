package com.koolicream.zelu

import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Test
import org.junit.runner.RunWith

// The Jan 3 build (1.7.07): Payments without its top figure and with the folding day strip, Bills' Cards, Loans and People parts,
// the plain Settings page, and every way to the new split screen. Light and dark. Made-up names and payments; every account
// and card number is zeros. The phone's date is Sat 2 Jan 2027, 4:20 PM; the month starts on the 20th.
@RunWith(AndroidJUnit4::class)
class QaFinishTest {
    private val args = InstrumentationRegistry.getArguments()
    private val v = args.getString("v") ?: "finish"
    private val k = QaKit(v).apply { png = true }
    private var n = 0
    private fun ms(date: String, h: Int, m: Int): Long { val c = Dates.parse(date); c.set(java.util.Calendar.HOUR_OF_DAY, h); c.set(java.util.Calendar.MINUTE, m); return c.timeInMillis }
    private fun row(date: String, h: Int, who: String?, cat: String, amount: Double, raw: String? = null, acc: String = YB, kind: Kind = Kind.EXPENSE, dir: Dir = Dir.DEBIT, id: String? = null) =
        Row(id ?: ("fi" + (n++)), date, paiseOf(amount), dir, who, null, raw ?: ("Rs.%.2f debited from A/c XX0000 to ".format(amount) + (who ?: "someone") + " on $date."), "sms", acc, kind, cat, ms(date, h, (n * 7) % 60))

    private fun fill(c: android.content.Context) {
        MonthCycle.save(c, MonthCycle.Rule(payday = true, fixed = true, day = 20))
        val out = ArrayList<Row>()
        out += row("2026-12-01", 9, "Salary", "Salary", 98000.0, "Rs.98000.00 credited to A/c XX0000. Salary.", kind = Kind.INCOME, dir = Dir.CREDIT)
        // A payment most days since the month began, none on the 25th.
        val days = listOf("2026-12-20" to ("DMart" to 1240.0), "2026-12-21" to ("Swiggy" to 384.0), "2026-12-22" to ("Blinkit" to 540.0), "2026-12-23" to ("Uber" to 212.0),
            "2026-12-24" to ("Toit" to 2600.0), "2026-12-26" to ("Apollo Pharmacy" to 640.0), "2026-12-27" to ("Chai Point" to 120.0), "2026-12-28" to ("Croma" to 5499.0),
            "2026-12-29" to ("Zomato" to 760.0), "2026-12-30" to ("Rapido" to 96.0), "2026-12-31" to ("Third Wave Coffee" to 450.0), "2027-01-01" to ("Swiggy" to 1120.0))
        for ((d, p) in days) out += row(d, 13, p.first, if (p.first in listOf("DMart", "Blinkit")) "Groceries" else "Food", p.second)
        out += row("2027-01-02", 9, "Barbeque Nation", "Food", 1864.0, id = "bbq")
        out += row("2027-01-02", 8, "Chai Point", "Food", 90.0)
        // The same payment told twice, so the "Same payment twice?" card stays where it is.
        val dup = "Rs.450.00 debited from A/c XX0000 to VPA annapurnamess@upi on 28-12-26."
        out += listOf(row("2026-12-28", 13, "Annapurna Mess", "Food", 450.0, dup, id = "dupA"), row("2026-12-28", 13, "Annapurna Mess", "Food", 450.0, dup, id = "dupB"))
        // Money with people: two splits (Meera K and Rahul owe) and money borrowed from Priya S.
        out += row("2026-12-12", 20, "Pizza Hut", "Food", 600.0, id = "piz#1"); out += row("2026-12-12", 20, "Meera K", "Lent", 600.0, id = "piz#2", kind = Kind.LENT)
        out += row("2026-12-18", 19, "PVR Cinemas", "Entertainment", 450.0, id = "pvr#1"); out += row("2026-12-18", 19, "Rahul", "Lent", 450.0, id = "pvr#2", kind = Kind.LENT)
        out += row("2026-12-15", 10, "Priya S", "Borrowed", 2000.0, "Rs.2000.00 credited to A/c XX0000 from Priya S.", kind = Kind.BORROWED, dir = Dir.CREDIT)
        // Two cards with statements and two loans with EMIs, for the Cards and Loans parts.
        val cards = ArrayList<Reminder>()
        for ((acc, a) in listOf(CC to 18240.0, C2 to 3980.0)) { for (m in listOf("2026-10", "2026-11", "2026-12")) { val due = "$m-23"; cards += Reminder("$acc-$due", due, a, 900.0, null, acc, false, "Statement", "S")
            out += row(Dates.shiftDays(due, -1), 10, acc.substringBefore(' ') + " card " + acc.takeLast(4), "Card bill", a, kind = Kind.TRANSFER) }
            cards += Reminder("$acc-2027-01-23", "2027-01-23", a, 900.0, null, acc, false, "Statement", "S") }
        Storage.saveReminders(c, cards)
        for (m in listOf("2026-09", "2026-10", "2026-11", "2026-12")) { out += row("$m-11", 9, "Home loan", "EMI", 32400.0, "Rs.32400.00 debited from A/c XX0000 towards loan EMI. NACH.")
            out += row("$m-05", 9, "Car loan", "EMI", 9800.0, "Rs.9800.00 debited from A/c XX0000 towards loan EMI. NACH.") }
        LoanBook.put(c, "Home loan", LoanBook.Terms("Your bank", "0000", "Home loan", 32400.0, "2024-01", 3500000.0, 8.5, 240))
        LoanBook.put(c, "Car loan", LoanBook.Terms("Your bank", "0000", "Car loan", 9800.0, "2025-01", 600000.0, 9.0, 60))
        Storage.saveRows(c, out)
        Storage.addManualReminder(c, "Rent", 18000.0, "2027-01-05", true)
        Storage.saveMonthlyBudget(c, 60000.0); Storage.confirmShownAccounts(c)
        NotifyPrefs.setLeadIndex(c, 1); NotifyPrefs.setDuesAt(c, 9 * 60); NotifyPrefs.setDailyAt(c, 21 * 60); NotifyPrefs.setWeeklyAt(c, 19 * 60)
    }

    private fun theme(dark: Boolean) = k.prefs("zelu_theme").edit().putString("colours", Skin.FLICKBOOK.label).putBoolean("dark", dark).commit()
    private fun open(dark: Boolean) { theme(dark); Privacy.setBalance(k.app, false); k.ui { BillsUi.open = null; BillsUi.off = 0; PayNav.clear(); PeopleUi.close() }; k.launch(); k.settle(2000) }
    private fun check(ok: Boolean, what: String) = k.log((if (ok) "OK " else "FAILED ") + what)
    private fun tagged(t: String) = k.nodes().filter { it.config.getOrNull(SemanticsProperties.TestTag) == t }
    private fun under(t: String): List<SemanticsNode> { val o = ArrayList<SemanticsNode>(); fun go(x: SemanticsNode) { o += x; x.children.forEach { go(it) } }; k.onUi { tagged(t).forEach { go(it) } }; return o }
    /** Presses the smallest thing with these words in the window on top. */
    private fun press(w: String): Boolean {
        val all = ArrayList<SemanticsNode>(); fun go(x: SemanticsNode) { all += x; x.children.forEach { go(it) } }
        k.onUi { k.roots().last().let { go(it) } }
        val x = all.filter { it.config.contains(SemanticsActions.OnClick) && k.words(it).contains(w, true) }.minByOrNull { it.size.width * it.size.height } ?: run { k.log("NO BUTTON ON TOP '$w'"); return false }
        k.onUi { x.config[SemanticsActions.OnClick].action?.invoke() }; k.settle(); return true
    }
    private fun click(x: SemanticsNode) { k.onUi { x.config[SemanticsActions.OnClick].action?.invoke() }; k.settle() }
    private fun page(id: String) { val r = k.s.rows.first { it.id == id || it.id.substringBefore('#') == id }; k.ui { k.s.openPayment(r) }; k.settle(1500) }
    private fun shut() { k.ui { k.s.detailRow = null; k.s.message = null; k.s.undo = null }; k.settle(700) }
    private fun stripDays(): List<SemanticsNode> = (under("pay-strip") + under("pay-strip-open")).filter { it.config.contains(SemanticsActions.OnClick) }
    private fun openDeck() { k.ui { k.s.settingsAt = 0; k.s.settingsOpen = true }; k.waitFor(10000) { k.has("deck-face") }; k.settle(1500) }
    private fun closeDeck() { k.ui { k.s.settingsOpen = false; k.s.settingsAt = 0 }; k.settle(800) }

    @Test fun finish() {
        k.log("today ${Dates.today()} ${k.app.resources.displayMetrics}")
        k.step("seed") { k.seed(emptyList(), name = "Asha") { c -> fill(c) } }
        for (dark in listOf(false, true)) {
            val t = if (dark) "dark" else "light"
            k.step("payments $t") {
                open(dark); k.nav(Tab.PAYEES); k.settle(2500)
                check(!k.has("pay-figure") && !k.has("pay-period") && !k.allText().contains("Spent in"), "PAYMENTS has no top figure, arrows or Spent in ($t)")
                check(k.has("pay-strip") && !k.has("pay-strip-open"), "STRIP starts folded")
                val days = stripDays()
                check(days.isNotEmpty() && days.none { k.words(it).contains("still to come") }, "STRIP has no days still to come: ${days.size} days, last " + (days.lastOrNull()?.let { k.words(it) } ?: "-"))
                check(k.has("pay-twins"), "SAME payment twice card still there")
                k.picture("p1_payments_folded_$t")
                days.getOrNull(days.size - 3)?.let { click(it) }; k.settle(900)
                check(k.has("pay-strip-open"), "TAP a date opens the strip to its bars")
                val shown = k.nodes().mapNotNull { it.config.getOrNull(SemanticsProperties.TestTag) }.count { it == "pay-day" }
                k.log("LIST after the tap: " + k.allText().take(400))
                k.picture("p2_payments_open_$t")
                stripDays().firstOrNull { it.config.getOrNull(SemanticsProperties.Selected) == true }?.let { click(it) }; k.settle(900)
                check(k.has("pay-strip") && !k.has("pay-strip-open"), "SAME date again folds it")
                k.picture("p3_payments_folded_again_$t")
                // A day with nothing: the 25th.
                stripDays().firstOrNull { k.words(it).contains("nothing") }?.let { click(it); k.settle(900); check(k.has("pay-day-empty"), "EMPTY day says Nothing on"); k.picture("p4_payments_empty_day_$t") }
            }
            k.step("bills $t") {
                open(dark); k.nav(Tab.DUES); k.settle(2600)
                k.reveal("Cards"); k.settle(700)
                check(k.has("bills-cards") && k.has("bills-loans"), "BILLS has Cards and Loans as two parts ($t)")
                check(!k.allText().contains("Cards and loans"), "NO Cards and loans title")
                k.picture("b1_cards_$t")
                k.reveal("Loans"); k.settle(700)
                val loans = tagged("loans").firstOrNull()?.let { k.words(it) } ?: ""
                check(k.allText().contains("2 loans, "), "LOANS line: 2 loans, ... together: " + k.allText().split("||").flatMap { it.split("|") }.firstOrNull { it.contains("loans,") })
                k.picture("b2_loans_$t")
                k.reveal("People"); k.settle(700)
                val said = tagged("bills-people").firstOrNull()?.let { k.words(it) } ?: ""
                check(said.contains("owed to you, 2 people") && said.contains("you owe"), "PEOPLE row: $said")
                k.picture("b3_people_$t")
                k.tapTag("bills-people"); k.settle(1500); check(k.has("people-page"), "PEOPLE row opens People"); k.ui { PeopleUi.close() }; k.settle(600)
            }
            k.step("settings $t") {
                open(dark); openDeck()
                val all = k.allText()
                for (w in listOf("Asha", "Month starts on the 20th", "₹60,000", "left this month", "Every payment", "2 days before, 9 AM", "9 PM", "Sunday, 7 PM", "Accounts and cards", "Bank messages", "Categories", "Look", "Backup and privacy", "Help", "Erase everything", "Zelu 1.7.07"))
                    check(all.contains(w), "SETTINGS shows '$w' ($t)")
                check(!k.has("deck-knob") && !k.has("lever-daily"), "NO Rhythm Deck knob or levers")
                k.shot("s1_settings_$t", 3)
                k.tapTag("plain-budget"); k.settle(900); check(k.has("plain-sheet"), "BUDGET opens its sheet"); k.picture("s2_budget_sheet_$t"); k.back(); k.settle(700)
                k.tapTag("plain-time-daily"); k.settle(900); check(k.has("plain-sheet"), "TIME opens its sheet"); k.picture("s3_time_sheet_$t"); k.back(); k.settle(700)
                k.tapTag("plain-me"); k.settle(900); k.picture("s4_me_sheet_$t"); k.back(); k.settle(700)
                if (!dark) {
                    val before = NotifyPrefs.dailyOn(k.app); k.tapTag("plain-sw-daily"); k.settle(600); check(NotifyPrefs.dailyOn(k.app) != before, "SWITCH turns the daily summary off"); k.picture("s5_switch_off")
                    k.tapTag("plain-sw-daily"); k.settle(500); check(NotifyPrefs.dailyOn(k.app) == before, "SWITCH on again")
                    k.tapTag("plain-time-daily"); k.settle(900); k.tapTag("plain-opt-3"); k.settle(700); check(NotifyPrefs.dailyAt(k.app) == 22 * 60, "TIME set to 10 PM: ${NotifyPrefs.dailyAt(k.app)}")
                    k.tapTag("plain-budget"); k.settle(900); press("₹75,000"); k.tapTag("plain-save"); k.settle(900); check(k.s.monthlyBudget == 75000.0, "BUDGET saved ₹75,000: ${k.s.monthlyBudget}")
                    k.ui { setBudget(k.s, k.app, 60000.0); NotifyPrefs.setDailyAt(k.app, 21 * 60) }; k.tapTag("plain-budget"); k.settle(900); k.tapTag("plain-budget-more"); k.settle(1200); check(k.allText().contains("Savings and investments"), "LIMITS and savings open the Budget page"); k.picture("s6_budget_page"); k.back(); k.settle(900)
                    for ((tag, title) in listOf("plain-bank" to "Bank messages", "plain-cats" to "Categories", "plain-look" to "Look", "plain-backup" to "Backup and privacy", "plain-help" to "Help")) {
                        k.tapTag(tag); k.settle(1200); check(k.has("deck-back") && !k.has("deck-face") && k.allText().contains(title), "ROW $title opens its page"); k.picture("s7_${tag.removePrefix("plain-")}"); k.back(); k.settle(900)
                        check(k.has("deck-face"), "BACK from $title to Settings")
                    }
                    k.tapTag("plain-erase"); k.settle(900); check(k.has("deck-dialog"), "ERASE asks first"); k.picture("s8_erase"); k.back(); k.settle(700)
                    k.tapTag("plain-accounts"); k.settle(1500); check(k.s.stage == Stage.ACCOUNTS, "ACCOUNTS and cards opens the accounts screen"); k.picture("s9_accounts"); k.ui { k.s.stage = Stage.APP }
                    k.ui { Privacy.setBalance(k.app, true) }; openDeck(); k.picture("s10_settings_hidden"); k.ui { Privacy.setBalance(k.app, false) }
                }
                closeDeck()
            }
            k.step("split $t") {
                open(dark)
                // 1. The payment page: Split, then With people / By category, then the new split screen.
                page("bbq"); check(press("Split"), "SPLIT button on a spending payment"); k.settle(900)
                check(k.allText().contains("With people") && k.allText().contains("By category"), "SPLIT asks with people or by category"); k.picture("x1_split_ask_$t")
                press("With people"); k.settle(1300); check(k.has("split-page"), "NEW split screen opens"); k.picture("x2_split_screen_$t"); shut()
                // 2. An older list (a category's page): its row opens in place and its Split goes to the same new screen.
                k.ui { k.s.open(Page.Category("Food")) }; k.settle(1800)
                k.picture("x3_category_page_$t")
                k.tap("Barbeque Nation"); k.settle(1200); k.picture("x4_row_open_$t")
                check(press("Split"), "SPLIT on the opened row"); k.settle(1500)
                val oldShown = k.allText().contains("Split this payment")
                check(!oldShown && (k.allText().contains("With people") || k.has("split-page")), "OLDER list's Split reaches the new split: " + k.allText().take(200))
                k.picture("x5_from_category_$t"); shut(); k.ui { k.s.back() }; k.settle(900)
                // 3. People: New split, pick a payment, straight into the split screen with people.
                k.ui { k.s.openPeople() }; k.settle(1500); k.tapTag("people-new-split"); k.settle(1200)
                check(k.has("new-split-list"), "NEW split lists payments to pick"); k.picture("x6_new_split_$t")
                press("Barbeque Nation"); k.settle(2000); check(k.has("split-page"), "NEW split goes straight to the split screen"); k.picture("x7_new_split_screen_$t")
                shut(); k.ui { PeopleUi.close() }; k.settle(600)
            }
        }
        k.log("left the app: " + k.external.joinToString(" ;; ")); k.log("END")
    }
    private companion object { const val YB = "Your\u00A0bank 0000"; const val CC = "Credit CC 0000"; const val C2 = "Second CC 0000" }
}
