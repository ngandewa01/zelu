package com.koolicream.zelu

import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Test
import org.junit.runner.RunWith

// Bills on the approved mock's own made-up bills (BILLS_SMS and BILLS_HAND in design/mock/final.html), on 20 Dec 2026.
@RunWith(AndroidJUnit4::class)
class QaBillsTest {
    private val args = InstrumentationRegistry.getArguments()
    private val v = args.getString("v") ?: "bills"; private val part = args.getString("mode") ?: "flick"; private val mode = if (part == "new" || part == "hand") part else "sms"
    private val YB = "Your\u00A0bank 0005"; private val SA = "Salary\u00A0account 0002"; private val JA = "Joint\u00A0account 0003"; private val CC = "Credit CC 0000"; private val C2 = "Second CC 0001"
    private val months = listOf("2026-07", "2026-08", "2026-09", "2026-10", "2026-11", "2026-12")
    private fun ms(date: String, time: String): Long { val c = Dates.parse(date); val (h, m) = time.split(":").map { it.toInt() }; c.set(java.util.Calendar.HOUR_OF_DAY, h); c.set(java.util.Calendar.MINUTE, m); return c.timeInMillis }
    private var n = 0
    private fun row(date: String, who: String?, cat: String, amount: Double, acc: String, kind: Kind = Kind.EXPENSE, via: String = "UPI") =
        Row("qb" + (n++), date, paiseOf(amount), Dir.DEBIT, who, null, "Paid by $via at 11:20", "sms", acc, kind, cat, ms(date, "11:20"))

    /** A bill typed in July whose amount moved as [hist] says, paid each month from [acc] up to [paidTo]. */
    private fun bill(c: android.content.Context, out: MutableList<Row>, who: String, day: Int, hist: List<Double>, acc: String, paidTo: Int, via: String = "UPI", cat: String = "Bills") {
        val d = day.toString().padStart(2, '0')
        val key = Storage.addManualReminder(c, who, hist[0], "2026-07-$d", true); Thread.sleep(3)
        for (i in 1..5) if (hist[i] != hist[i - 1]) Storage.updateManualReminder(c, key, hist[i], "${months[i]}-$d", "month", months[i])
        for (i in 0..paidTo) out += row("${months[i]}-$d", who, cat, hist[i], acc, via = via)
    }
    /** A bill of the 28th or 29th. The mock leaves its November payment out of both months, so it is left out here too: with it, the real December (27 Nov to 29 Dec) holds two. */
    private fun ends(c: android.content.Context, out: MutableList<Row>, who: String, day: Int, hist: List<Double>, now: Double, acc: String) {
        listOf("2026-06", "2026-07", "2026-08", "2026-09", "2026-10").forEachIndexed { i, m -> out += row("$m-$day", who, "Bills", hist[i], acc) }
        Storage.addManualReminder(c, who, hist[4], "2026-10-$day", false); Thread.sleep(3); Storage.addManualReminder(c, who, now, "2026-12-$day", true); Thread.sleep(3)
    }
    private fun six(a: Double) = List(6) { a }
    private var twice = false
    /** The payday in the mock's months, as in the Insights check: each month up to November from the 27th to the 26th. */
    private fun mockMonths() { val f = MonthCycle::class.java.getDeclaredField("cache"); f.isAccessible = true
        @Suppress("UNCHECKED_CAST") val m = f.get(MonthCycle) as MutableMap<String, Pair<String, String>>
        var x = "2025-11"; while (x <= "2026-11") { val p = Dates.shiftMonth(x, -1); m["${MonthCycle.rule}|$x"] = "$p-27" to "$x-26"; x = Dates.shiftMonth(x, 1) } }

    private fun fill(c: android.content.Context) {
        MonthCycle.save(c, MonthCycle.Rule(payday = true, fromEnd = true, n = 2)); Storage.saveMonthlyBudget(c, 60000.0)
        c.getSharedPreferences("zelu_ui", 0).edit().putBoolean("exclude_emi", true).commit()
        val out = ArrayList<Row>()
        if (mode == "sms") {
            bill(c, out, "Music class", 1, six(1200.0), YB, 5); bill(c, out, "Netflix", 5, six(649.0), CC, 5, "Card", "Subscriptions"); bill(c, out, "Airtel postpaid", 9, six(999.0), YB, 4); out += row("2026-12-08", "Airtel postpaid", "Bills", 999.0, YB)
            bill(c, out, "Cooking gas", 14, listOf(885.0, 885.0, 905.0, 905.0, 905.0, 905.0), JA, 5); bill(c, out, "House help", 15, six(4000.0), "Cash", 4, "cash"); bill(c, out, "Gym membership", 20, six(1500.0), YB, 4)
            bill(c, out, "Electricity", 24, listOf(1880.0, 2310.0, 2640.0, 2420.0, 1960.0, 2140.0), SA, 4); bill(c, out, "Jio fiber", 26, six(1178.0), YB, 4); 
            if (twice) { bill(c, out, "Milk, monthly", 28, listOf(1800.0, 1860.0, 1860.0, 1860.0, 1860.0, 1860.0), JA, 4); bill(c, out, "Society maintenance", 29, six(3500.0), YB, 4) }
            else { ends(c, out, "Milk, monthly", 28, listOf(1800.0, 1800.0, 1860.0, 1860.0, 1860.0), 1860.0, JA); ends(c, out, "Society maintenance", 29, List(5) { 3500.0 }, 3500.0, YB) }
            Storage.addManualReminder(c, "Prime Video", 1499.0, "2027-01-02", true, "year").let { BillNotes.setFrom(c, it, CC) }
            for (m in months) out += row("$m-11", "Home loan", "EMI", 32400.0, SA, via = "NACH")
            val cards = ArrayList<Reminder>()
            fun card(acc: String, day: Int, hist: List<Double>, min: Double, paidTo: Int) = hist.forEachIndexed { i, a -> val due = "${months[i]}-" + day.toString().padStart(2, '0'); cards += Reminder("$acc-$due", due, a, min, null, acc, false, "Statement", "S")
                if (i <= paidTo) out += row(Dates.shiftDays(due, -1), acc.substringBefore(' ') + " card " + acc.takeLast(4), "Card bill", a, YB, Kind.TRANSFER).also { r -> out += r.copy(id = r.id + "c", direction = Dir.CREDIT, account = acc, counterparty = "Payment received") } }
            card(CC, 23, listOf(14200.0, 16880.0, 12950.0, 21400.0, 15730.0, 18240.0), 910.0, 4); card(C2, 7, listOf(2100.0, 3400.0, 2860.0, 5120.0, 4410.0, 3980.0), 200.0, 5)
            // The Second card's statement for January came on 18 December, as in the mock; the Credit card's hasn't.
            cards += Reminder("$C2-2027-01-07", "2027-01-07", 4320.0, 200.0, null, C2, false, "Statement", "S")
            Storage.saveReminders(c, cards)
            LoanBook.put(c, "Home loan", LoanBook.Terms("Your bank", "0002", "Home loan", 32400.0, "2024-01", 3500000.0, 8.5, 240))
            out += listOf(row("2026-12-02", "Lifestyle", "Shopping", 2240.0, CC, via = "Card"), row("2026-12-09", "Amazon", "Shopping", 649.0, CC, via = "Card"), row("2026-12-14", "Myntra", "Shopping", 1890.0, CC, via = "Card"),
                row("2026-12-17", "Petrol pump", "Fuel", 1460.0, C2, via = "Card"), row("2026-12-12", "Decathlon", "Shopping", 2180.0, C2, via = "Card"), row("2026-12-09", "Uber", "Transport", 680.0, C2, via = "Card"))
            Storage.saveMandates(c, listOf(Mandate("jio", "Jio fiber", 1178.0, YB, "active", null, 0L, 0L, "", "")))
            val now = ms("2026-12-20", "13:05")
            Storage.saveLimits(c, mapOf("$CC#total" to (100000.0 to now), CC to (81760.0 to now), "$C2#total" to (50000.0 to now), C2 to (45680.0 to now)))
            Storage.saveBalances(c, emptyMap(), mapOf(YB to (312480.0 to now), SA to (148620.0 to now), JA to (41250.0 to now)))
            Storage.saveRows(c, out); Storage.confirmShownAccounts(c)
        }
        if (mode == "hand") {
            Storage.saveTypedBalance(c, YB, 312480.0)
            fun hand(who: String, day: Int, hist: List<Double>, from: String, paidTo: Int) { val d = day.toString().padStart(2, '0'); val key = Storage.addManualReminder(c, who, hist[0], "2026-07-$d", true); Thread.sleep(3)
                for (i in 1..5) if (hist[i] != hist[i - 1]) Storage.updateManualReminder(c, key, hist[i], "${months[i]}-$d", "month", months[i])
                BillNotes.setFrom(c, key, from); for (i in 0..paidTo) { val id = "$key-${months[i]}"; Storage.setReminderDone(c, id, true); BillNotes.setMarked(c, id, "${months[i]}-$d") } }
            hand("House help", 15, six(4000.0), CASH, 4); hand("Electricity", 18, listOf(1500.0, 1640.0, 1820.0, 1760.0, 1580.0, 1700.0), YB, 5); hand("Mobile recharge", 24, six(299.0), YB, 4)
            BillNotes.setFrom(c, Storage.addManualReminder(c, "Rent", 15000.0, "2026-12-29", true), YB)
        }
    }

    private lateinit var k: QaKit
    private val den get() = k.app.resources.displayMetrics.density
    /** Pictures of what is open over Bills, scrolled down: the last thing that scrolls is the one on top. */
    private fun page(name: String, pages: Int = 2) { k.shot(name); for (i in 1 until pages) {
        val n = k.nodes().lastOrNull { x -> x.config.contains(SemanticsActions.ScrollBy) && (x.config.getOrNull(SemanticsProperties.VerticalScrollAxisRange)?.let { r -> r.value() < r.maxValue() - 1f } ?: false) } ?: break
        k.onUi { n.config[SemanticsActions.ScrollBy].action?.invoke(0f, n.size.height * 0.72f) }; k.settle(500); k.shot("${name}_p$i") } }
    /** Presses the ticket, card or row (not the bar's piece) with these words. */
    private fun press(w: String): Boolean {
        val n = k.nodes().filter { it.config.contains(SemanticsActions.OnClick) && k.words(it).contains(w, true) && it.size.height > 60 * den }.minByOrNull { it.size.width * it.size.height } ?: run { k.log("NOTHING TO PRESS '$w'"); return false }
        k.onUi { n.config[SemanticsActions.OnClick].action?.invoke() }; k.settle(900); return true
    }
    /** The topmost button with exactly these words. */
    private fun hit(w: String): Boolean { val n = k.nodes().lastOrNull { it.config.contains(SemanticsActions.OnClick) && k.words(it).split(" | ").distinct().joinToString(" ").equals(w, true) } ?: run { k.log("NOTHING CALLED '$w': " + k.nodes().filter { it.config.contains(SemanticsActions.OnClick) }.map { k.words(it) }.takeLast(18)); return false }
        k.onUi { n.config[SemanticsActions.OnClick].action?.invoke() }; k.settle(250); return true }
    /** A ticket's own button. */
    private fun ticket(name: String, button: String): Boolean {
        val t = k.nodes().filter { it.config.getOrNull(SemanticsProperties.TestTag) == "bill-ticket" && k.words(it).contains(name, true) }.firstOrNull() ?: run { k.log("NO TICKET '$name'"); return false }
        val out = ArrayList<androidx.compose.ui.semantics.SemanticsNode>(); fun go(x: androidx.compose.ui.semantics.SemanticsNode) { out += x; x.children.forEach { go(it) } }; k.onUi { go(t) }
        val b = out.lastOrNull { it.config.contains(SemanticsActions.OnClick) && k.words(it) == button } ?: run { k.log("NO BUTTON '$button' on $name"); return false }
        k.onUi { b.config[SemanticsActions.OnClick].action?.invoke() }; return true
    }
    private fun top(t: String) { k.log("$t: " + k.nodes().mapNotNull { it.config.getOrNull(SemanticsProperties.Text)?.joinToString("") { x -> x.text } }.filter { it.startsWith("Left to pay") || it.startsWith("Paid in") || it.startsWith("Due in") || it.contains("bills") }.take(4) + " count ${k.nodes().firstOrNull { it.config.getOrNull(SemanticsProperties.TestTag) == "nav-dues" }?.let { k.words(it) }}") }

    /** Words that stand on the page but aren't drawn: looks for ink in the picture where each text says it is. */
    private fun unseen(where: String) {
        val b = InstrumentationRegistry.getInstrumentation().uiAutomation.takeScreenshot().copy(android.graphics.Bitmap.Config.ARGB_8888, false); var n = 0; val lost = ArrayList<String>()
        for (x in k.nodes()) { val t = x.config.getOrNull(SemanticsProperties.Text)?.joinToString("") { it.text }?.trim() ?: continue
            val l = x.positionOnScreen.x.toInt(); val u = x.positionOnScreen.y.toInt(); val r = l + x.size.width; val d = u + x.size.height
            if (t.isEmpty() || x.size.width < 6 || l < 0 || r > b.width || u < 110 * den || d > b.height - 130 * den) continue
            n++; var lo = 255; var hi = 0
            for (py in u until d step 2) for (px in l until r step 2) { val p = b.getPixel(px, py); val g = (((p shr 16) and 255) * 3 + ((p shr 8) and 255) * 6 + (p and 255)) / 10; if (g < lo) lo = g; if (g > hi) hi = g }
            if (hi - lo < 40) lost += t }
        k.log("WORDS $where: $n looked at, not drawn: $lost")
    }

    @Test fun bills() {
        k = QaKit(v); k.skipIntro = mode != "sms"
        k.log("today ${Dates.today()} ${k.app.resources.displayMetrics}")
        k.step("seed") { k.seed(emptyList()) { c -> fill(c) } }
        fun theme(skin: Skin, dark: Boolean) = k.prefs("zelu_theme").edit().putString("colours", skin.label).putBoolean("dark", dark).commit()
        fun fresh(skin: Skin, dark: Boolean) { theme(skin, dark); k.ui { BillsUi.off = 0; BillsUi.open = null; BillsUi.add = null; BillsUi.pay = null; BillsUi.remove = null; BillsUi.message = null }; k.launch(); k.settle(1200); k.onUi { mockMonths(); BillNotes.setAsked(k.app, "again", "1"); BillNotes.setAsked(k.app, "again", null) }; k.settle(900); k.nav(Tab.DUES); k.settle(2200) }
        val kinds = when (part) { "acts", "more", "motion", "states", "bars" -> emptyList(); "flick", "narrow" -> listOf(Skin.FLICKBOOK to false, Skin.FLICKBOOK to true); "chit" -> listOf(Skin.CHIT_BOARD to false, Skin.CHIT_BOARD to true); else -> Skin.entries.flatMap { listOf(it to false, it to true) } }
        for ((skin, dark) in kinds) {
            val t = (if (skin == Skin.FLICKBOOK) "flick" else "chit") + "_" + (if (dark) "dark" else "light")
            k.step("bills $t") { fresh(skin, dark); top("DECEMBER"); k.shot("bills_${mode}_$t", 6) }
            if (mode == "sms" && !(part == "narrow" && dark)) {
                k.step("november $t") { fresh(skin, dark); k.tap("Previous month"); k.waitFor(6000) { k.allText().contains("Paid in November") }; k.settle(1500); top("NOVEMBER"); k.shot("nov_$t", 5) }
                k.step("january $t") { fresh(skin, dark); k.tap("Next month"); k.waitFor(6000) { k.allText().contains("Due in January") }; k.settle(1500); top("JANUARY"); k.shot("jan_$t", 5) }
                k.step("gym $t") { fresh(skin, dark); press("Gym membership"); k.settle(1500); page("page_gym_$t") }
                k.step("late $t") { fresh(skin, dark); press("House help"); page("page_late_$t") }
                k.step("paid $t") { fresh(skin, dark); press("Netflix"); page("page_paid_$t") }
                k.step("card $t") { fresh(skin, dark); press("Credit card"); page("page_card_$t") }
                k.step("loan $t") { fresh(skin, dark); press("Home loan"); page("page_loan_$t") }
            }
        }
        val L = Skin.FLICKBOOK to false; fun fresh() = fresh(L.first, L.second)
        if (part == "acts") {
            k.step("hidden") { fresh(); k.ui { Privacy.setBalance(k.app, true) }; k.settle(900); k.shot("hidden", 6); press("Credit card"); page("hidden_card"); k.ui { Privacy.setBalance(k.app, false) } }
            k.step("remind") { fresh(); ticket("Credit card", "Remind me"); k.settle(700); k.shot("remind", 2); k.log("NUDGED ${BillNotes.load(k.app).nudged}") }
            k.step("not yet") { fresh(); ticket("House help", "Not yet"); for (i in 1..5) { k.picture("notyet_%02d".format(i), 540) }; k.tap("Undo"); k.settle(1200); top("UNDO"); ticket("House help", "Not yet"); k.settle(4500); top("NOT YET"); k.shot("notyet", 3) }
            k.step("mark paid") { fresh(); ticket("House help", "Yes, it’s paid"); for (i in 1..8) { k.picture("tear_%02d".format(i), 540) }; k.settle(4500); top("PAID"); k.shot("paid_one", 6) }
            k.step("mark paid undone") { fresh(); ticket("Gym membership", "Mark paid"); k.settle(1600); top("PAID"); k.tap("Undo"); k.settle(1500); top("UNDO"); k.shot("undone") }
            k.step("bar tap") { fresh(); k.tap("Society maintenance"); k.settle(500); k.picture("bar_tap"); k.settle(1500); k.shot("bar_tapped") }
            k.step("pay") { fresh(); ticket("Gym membership", "Pay"); k.settle(900); k.shot("pay") }
            k.step("words stay") { fresh(); unseen("start")
                for (i in 1..3) { hit("Next month"); k.settle(500); unseen("january $i"); hit("Previous month"); k.settle(500); unseen("december $i"); hit("Previous month"); k.settle(500); unseen("november $i"); hit("Next month"); k.settle(500); unseen("december again $i") }
                k.scrollHome(); unseen("scrolled"); if (BillNotes.load(k.app).nudged.isEmpty()) ticket("Credit card", "Remind me"); k.settle(600); unseen("reminder set"); k.shot("words_reminder")
                BillNotes.load(k.app).nudged.forEach { BillNotes.setNudged(k.app, it, false) }; k.settle(900); unseen("reminder off again"); k.shot("words_again"); k.relaunchTop()
                press("Gym membership"); unseen("page"); hit("Mark paid"); k.settle(1500); unseen("page paid"); k.shot("words_page_paid"); hit("Not paid"); k.settle(1500); unseen("page not paid"); k.shot("words_page_unpaid"); k.back(); k.settle(700); unseen("back") }
            k.step("remove") { fresh(); press("Gym membership"); hit("Remove this bill"); k.settle(900); k.shot("remove_ask"); hit("Remove"); for (i in 1..14) { k.log("GONE $i ${System.currentTimeMillis() % 100000} ${BillNotes.load(k.app).gone} 5: ${k.allText().contains("5 bills left")} 6: ${k.allText().contains("6 bills left")} msg ${BillsUi.message?.text}"); Thread.sleep(150) }
                run { val d = loadBillData(k.app, k.s.reminders, k.s.rows, k.s.reminderState, Dates.today()); val (a, z) = MonthCycle.range(Dates.todayMonth()); k.log("LIST " + billsBetween(d, a, z).left.map { it.bill.id + "/" + it.bill.source + "/" + billKey(it.bill) } + " spotted " + d.spotted.map { it.payee }) }
                top("REMOVED"); k.shot("removed", 2); BillNotes.load(k.app).gone.forEach { BillNotes.setGone(k.app, it, null, false) } }
            k.step("remove undone") { fresh(); top("BEFORE"); press("Gym membership"); hit("Remove this bill"); k.settle(900); hit("Remove"); k.settle(900); top("REMOVED"); k.tap("Undo"); k.settle(2500); top("UNDO"); k.log("GONE ${BillNotes.load(k.app).gone}"); k.shot("remove_undone") }
        }
        if (part == "more") {
            k.step("edit") { fresh(); press("Gym membership"); hit("Edit"); k.settle(900); k.shot("edit"); for (x in listOf("Delete", "Delete", "Delete", "Delete", "1", "6", "0", "0")) hit(x); hit("Save"); for (i in 1..12) { k.log("AFTER SAVE $i " + System.currentTimeMillis() % 100000 + " list ${k.s.reminders.firstOrNull { it.counterparty == "Gym membership" && it.dueDate == "2026-12-20" }?.amount} page ${k.nodes().any { k.words(it) == "₹1,600" }} bar ${k.nodes().any { k.words(it).contains("saved") }}"); k.settle(500) }; top("EDITED"); k.shot("edited", 2) }
            k.step("add") { fresh(); k.tapTag("bill-add"); k.settle(900); page("add_pick"); k.type("Rent, gym", "zzz"); k.settle(500); k.shot("add_none"); k.type("zzz", "ren"); k.settle(500); hit("Rent"); k.settle(700); k.shot("add_rent"); k.tapTag("bill-day"); k.settle(600); page("add_days"); hit("29"); k.settle(400)
                for (x in listOf("1", "5", "00", "0")) hit(x); k.tapTag("bill-every"); k.settle(400); k.shot("add_week"); k.tapTag("bill-every"); k.tapTag("bill-every"); k.tapTag("bill-every"); k.tapTag("bill-day"); k.settle(500); hit("29"); k.settle(400); k.shot("add_typed"); hit("Add Rent"); k.settle(900); k.picture("added"); k.settle(1600); top("ADDED"); k.shot("added_after", 5) }
            k.step("reminder off") { fresh(); press("Gym membership"); hit("Reminder on"); k.settle(900); k.shot("reminder_off"); hit("Mark paid"); k.settle(1500); k.shot("page_marked"); k.back(); k.settle(900); top("PAGE PAID") }
            k.step("count it") { fresh(); press("Home loan"); hit("Count it"); k.settle(900); k.shot("counted") }
            k.step("all paid") { k.ui { val b = k.s.reminders.map { it.id }; b.filter { it.contains("2026-12") }.forEach { Storage.setReminderDone(k.app, it, true) } }; k.launch(); k.settle(900); fresh(); top("ALL PAID"); k.shot("all_paid", 4) }
            k.step("back") { fresh(); hit("Previous month"); k.settle(900); k.back(); k.settle(900); top("BACK"); k.log("TAB ${k.s.view} off ${BillsUi.off}") }
        }
        if (part == "states") {
            k.step("other bills") {
                k.seed(emptyList()) { c -> fill(c)
                    fun one(who: String, due: String, a: Double, from: String) = Storage.addManualReminder(c, who, a, due, true).also { BillNotes.setFrom(c, it, from); Thread.sleep(3) }
                    one("Newspaper", "2026-12-21", 310.0, YB); one("Broadband", "2026-12-19", 899.0, SA); one("Cook", "2026-12-22", 3000.0, CASH)
                    Storage.saveReminders(c, Storage.loadReminders(c).filter { it.source != "manual" }.map { if (it.dueDate == "2026-12-23") it.copy(dueDate = "2026-12-21") else it }, replace = true)
                }
                fresh(); top("OTHERS"); k.shot("others", 6) }
            k.step("twice") { twice = true; k.seed(emptyList()) { c -> fill(c) }; twice = false; fresh(); top("TWICE"); k.shot("twice", 6); press("Milk"); page("twice_page"); k.back(); k.settle(800); k.tap("Previous month"); k.settle(2500); k.shot("twice_nov", 5) }
            k.step("again") { k.seed(emptyList()) { c -> fill(c) } }
            k.step("second card") { fresh(); press("Second card"); page("page_second") }
            k.step("guess page") { fresh(); k.tap("Next month"); k.settle(2500); press("Credit card ••"); page("jan_page_estimate"); k.back(); k.settle(900); press("Second card"); page("jan_page_card"); k.back(); k.settle(900); k.back(); k.settle(1500); top("BACK"); k.shot("back_from_january") }
            k.step("home") { fresh(); k.nav(Tab.LEDGER); k.settle(1500); k.shot("home_before", 2); k.nav(Tab.DUES); k.settle(1500); ticket("House help", "Yes, it’s paid"); k.waitFor(5000) { k.allText().contains("6 bills left") }; k.picture("still_paid"); k.settle(2500); k.nav(Tab.LEDGER); k.settle(1500); k.shot("home_after", 2); k.nav(Tab.DUES); k.settle(1200); press("House help"); hit("Not paid"); k.settle(900) }
            k.step("menu") { fresh(); k.tap("Menu"); k.settle(1200); k.shot("menu"); k.back() }
            k.step("add year") { fresh(); k.tapTag("bill-add"); k.settle(900); k.type("Rent, gym", "ren"); k.settle(500); hit("Rent"); k.settle(700); for (x in listOf("5", "00")) hit(x); k.tapTag("bill-every"); k.settle(300); k.tapTag("bill-every"); k.settle(400); k.shot("add_every_2"); k.tapTag("bill-every"); k.settle(400); k.shot("add_every_3") }
            k.step("alerts off") { fresh(); k.ui { k.s.notifBlocked = true }; k.settle(700); k.shot("notice_alerts"); k.ui { k.s.notifBlocked = false } }
            k.step("new account") { k.seed(emptyList()) { c -> fill(c); Storage.saveRows(c, Storage.loadRows(c) + listOf(row("2026-12-10", "Bakery", "Food", 220.0, "New bank 0007"), row("2026-12-12", "Bakery", "Food", 180.0, "New bank 0007"))) }; fresh(); k.shot("notice_account") }
        }
        if (part == "bars") for ((skin, dark) in listOf(Skin.FLICKBOOK to true, Skin.FLICKBOOK to false, Skin.CHIT_BOARD to true, Skin.CHIT_BOARD to false)) {
            val t = (if (skin == Skin.FLICKBOOK) "flick" else "chit") + "_" + (if (dark) "dark" else "light")
            // The strip behind the clock, read in the middle of its height between the clock and the signs, and the page just under it.
            fun strip(what: String, picture: Boolean = false) { val b = InstrumentationRegistry.getInstrumentation().uiAutomation.takeScreenshot().copy(android.graphics.Bitmap.Config.ARGB_8888, false)
                fun at(x: Int, y: Int) = Integer.toHexString(b.getPixel(x, y)).takeLast(6)
                var lo = 255; var hi = 0; for (y in (6 * den).toInt()..(24 * den).toInt()) for (x in (14 * den).toInt()..(44 * den).toInt()) { val g = (b.getPixel(x, y) shr 8) and 255; if (g < lo) lo = g; if (g > hi) hi = g }
                k.log("CLOCK $t $what: contrast ${hi - lo}" + if (hi - lo < 70) " HARD TO READ" else "")
                k.log("STRIP $t $what: ${at(b.width / 2, (12 * den).toInt())} ${at((b.width * 0.62f).toInt(), (12 * den).toInt())} below ${at((3 * den).toInt(), (75 * den).toInt())} foot ${at((3 * den).toInt(), b.height - (6 * den).toInt())}"); if (picture) k.picture("strip_${t}_$what", 540) }
            fun shut(what: String, open: () -> Unit) { open(); k.settle(900); strip(what + "_open", true); k.back(); k.settle(300); strip(what + "_closed", true); k.settle(2000); strip(what + "_closed_later") }
            k.step("bars $t") { fresh(skin, dark); strip("start", true)
                shut("bill") { press("Gym membership") }; shut("card") { press("Credit card") }; shut("loan") { press("Home loan") }
                shut("add") { k.tapTag("bill-add") }; shut("pay") { ticket("Gym membership", "Pay") }; shut("menu") { k.tap("Menu") }
                press("Gym membership"); hit("Remove this bill"); k.settle(900); strip("remove_open", true); hit("Keep bill"); k.settle(500); strip("remove_kept", true); k.back(); k.settle(600); strip("remove_closed", true)
                k.tapTag("bill-add"); k.settle(900); k.touch("Rent, gym, phone"); k.settle(1800); strip("keys_open", true); k.type("Rent, gym", "rent"); k.settle(700); strip("keys_typed", true); k.type("rent", ""); k.settle(500); k.back(); k.settle(300); strip("keys_down", true); k.settle(2000); strip("keys_down_later", true); k.back(); k.settle(400); strip("keys_closed", true); k.settle(2000); strip("keys_closed_later", true) }
        }
        if (part == "motion") {
            fun speed(x: Int) { for (a in listOf("animator_duration_scale", "transition_animation_scale", "window_animation_scale")) k.sh("settings put global $a $x"); k.settle(400) }
            fun press1(w: String) { k.nodes().firstOrNull { k.words(it).contains(w) && it.config.contains(SemanticsActions.OnClick) }?.let { n -> k.onUi { n.config[SemanticsActions.OnClick].action?.invoke() } } ?: k.log("NO '$w'") }
            fun chit(w: String) { k.nodes().filter { it.config.contains(SemanticsActions.OnClick) && k.words(it).contains(w) && it.size.height > 60 * den }.minByOrNull { it.size.width * it.size.height }?.let { n -> k.onUi { n.config[SemanticsActions.OnClick].action?.invoke() } } }
            // The slow test phone skips frames, so these run five times slower than in real life.
            k.step("rise") { theme(L.first, L.second); speed(5); k.ui { BillsUi.played = false }; k.launch(); k.settle(1500); k.onUi { mockMonths() }; k.settle(1500); k.nodes().firstOrNull { it.config.getOrNull(SemanticsProperties.TestTag) == "nav-dues" }?.let { n -> k.onUi { n.config[SemanticsActions.OnClick].action?.invoke() } }; k.burst("rise", 24) }
            k.step("grow") { speed(1); fresh(); speed(5); chit("House help"); k.burst("grow", 16); k.settle(2500); k.back(); k.burst("shrink", 10) }
            k.step("month") { speed(1); fresh(); speed(5); press1("Next month"); k.burst("month", 16); k.settle(2500); k.picture("month_end", 540) }
            k.step("flash") { speed(1); fresh(); speed(5); press1("Society maintenance"); k.burst("flash", 26) }
            k.step("tear") { speed(1); fresh()
                val film = InstrumentationRegistry.getInstrumentation().uiAutomation.executeShellCommand("screenrecord --time-limit 9 --size 540x1200 --bit-rate 4000000 /sdcard/Android/data/${k.app.packageName}/files/qa/$v/tear.mp4")
                k.settle(1500); ticket("House help", "Yes, it’s paid"); k.settle(4000); ticket("Gym membership", "Mark paid"); k.settle(5500); film.close() }
            speed(1)
        }
        if (mode == "hand") k.step("hand page") { fresh(); press("Electricity"); page("hand_page"); k.back(); k.settle(700) }
        if (mode == "hand") k.step("hand paid") { fresh(); ticket("House help", "Yes, it’s paid"); k.settle(2200); top("HAND PAID"); k.shot("hand_paid", 3) }
        if (mode == "new") k.step("new add") { fresh(); k.tap("Gym"); k.settle(900); k.shot("new_gym"); for (x in listOf("9", "00")) k.tap(x); k.tap("Add Gym"); k.settle(2000); top("NEW ADDED"); k.shot("new_added", 2) }
        k.log("left the app: " + k.external.joinToString(" ;; ")); k.log("END")
    }
}
