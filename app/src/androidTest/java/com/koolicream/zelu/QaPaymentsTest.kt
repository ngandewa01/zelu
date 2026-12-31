package com.koolicream.zelu

import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.semantics.getOrNull
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Test
import org.junit.runner.RunWith

// Payments, the payment page and the shop page on the approved mock's own made-up payments (assets/mockpay.txt, written out by
// the mock's own code), so each picture lies beside one of the mock. Phone date 20 Dec 2026, 2:30 PM.
// Arguments: v = name, mode = sms | new | hand, skin = flick | chit, part = look | do
@RunWith(AndroidJUnit4::class)
class QaPaymentsTest {
    private val args = InstrumentationRegistry.getArguments()
    private val v = args.getString("v") ?: "pay"
    private val mode = args.getString("mode") ?: "sms"
    private val skin = if (args.getString("skin") == "chit") Skin.CHIT_BOARD else Skin.FLICKBOOK
    private val part = args.getString("part") ?: "look"
    private val acc = mapOf("yb" to "YES 0000", "sb" to "BOI 0001", "sa" to "UNION 0002", "ja" to "HDFC 0003", "cc" to "Credit card CC 0004", "cash" to "Cash")
    private val vpa = mapOf("u1" to "rktraders@upi", "u2" to "sribalaji@upi", "u3" to "rameshk@upi", "u4" to "annapurna@upi", "u5" to "mlfancy@upi", "u6" to "anil.v@upi")
    private fun ms(d: String, t: String): Long { val c = Dates.parse(d); val (h, m) = t.split(":").map { it.toInt() }; c.set(java.util.Calendar.HOUR_OF_DAY, h); c.set(java.util.Calendar.MINUTE, m); return c.timeInMillis }

    private fun fill(c: android.content.Context) {
        MonthCycle.save(c, MonthCycle.Rule(payday = true, fixed = true, day = 27)); Storage.saveGroup(c, "Friends", listOf("Meera K", "Suresh N", "Ramesh K", "Priya S", "Arun V")); Storage.saveMonthlyBudget(c, 60000.0)
        val lines = InstrumentationRegistry.getInstrumentation().context.assets.open("mockpay.txt").bufferedReader().readLines().map { it.split("|") }
        val out = ArrayList<Row>(); val hand = ArrayList<Row>()
        lines.forEachIndexed { n, x ->
            val (d, t, who, kind, cat) = x; val via = x[5]; val a = acc.getValue(x[6]); val amt = x[7].toDouble(); val rs = "Rs." + java.text.DecimalFormat("#,##,###").format(amt) + ".00"
            fun row(id: String, dir: Dir, k: Kind, c2: String, raw: String, account: String = a, name: String? = who, src: String = "sms") = Row(id, d, paiseOf(amt), dir, name, null, raw, src, account, k, c2, ms(d, t))
            val c2 = when { x[9].isNotEmpty() -> "Unknown"; who == "Home loan EMI" -> "EMI"; cat == "Transport" -> "Travel"; else -> cat }
            when {
                kind == "tr" -> { out += row("qa$n", Dir.DEBIT, Kind.TRANSFER, "Self transfer", "$rs debited from A/c XX0000 to own A/c XX0000. UPI Ref 000000000000.", name = null); out += row("qa${n}b", Dir.CREDIT, Kind.TRANSFER, "Self transfer", "$rs credited to A/c XX0000.", acc.getValue(x[8]), null) }
                kind == "in" -> out += if (x[12] == "1") row("qa$n", Dir.CREDIT, Kind.REFUND, "Refund", "$rs credited to A/c XX0000 as a refund. Avl bal updated. Ref 000000000000.") else row("qa$n", Dir.CREDIT, Kind.INCOME, if (who == "Salary") "Salary" else "Received", "$rs credited to A/c XX0000. Avl bal updated. Ref 000000000000.")
                via == "Cash" -> hand += row("qa$n", Dir.DEBIT, Kind.EXPENSE, c2, "Added by you", src = "manual")
                via == "Card" -> out += row("qa$n", Dir.DEBIT, Kind.EXPENSE, c2, "$rs spent on Credit Card XX0000 at ${who.uppercase()}.")
                via == "Auto-debit" -> out += row("qa$n", Dir.DEBIT, Kind.EXPENSE, c2, "$rs debited from A/c XX0000 towards loan EMI. ACH Ref 000000000000.")
                else -> out += row("qa$n", Dir.DEBIT, Kind.EXPENSE, c2, "$rs debited from A/c XX0000 to VPA ${vpa[x[9]] ?: ("pay." + who.lowercase().filter { it in 'a'..'z' }.take(12) + "@upi")}. UPI Ref 00000000000${if (t == "19:44") 1 else 0}.")
            }
        }
        Storage.saveRows(c, out + hand)
    }
    private fun byHand(c: android.content.Context) {
        fun add(d: String, t: String, who: String, cat: String, a: Double, ac: String) = Storage.addManualTxn(c, Row("h$d$t", d, paiseOf(a), Dir.DEBIT, who, null, "Added by you", "manual", ac, Kind.EXPENSE, cat, ms(d, t)), null)
        add("2026-12-20", "10:30", "Sri Sai Vegetables", "Groceries", 160.0, "Your bank 0000"); add("2026-12-20", "08:40", "Ramesh auto", "Travel", 140.0, "Cash"); add("2026-12-20", "08:10", "Anna Tea Stall", "Food", 30.0, "Cash")
        add("2026-12-19", "19:45", "MedPlus", "Health", 420.0, "Your bank 0000"); add("2026-12-19", "13:20", "Hotel Sitara", "Food", 650.0, "Cash"); add("2026-12-18", "18:30", "Electricity bill", "Bills", 1700.0, "Your bank 0000")
    }

    private val k = QaKit(v)
    private fun theme(dark: Boolean) = k.prefs("zelu_theme").edit().putString("colours", skin.label).putBoolean("dark", dark).commit()
    private fun fresh(dark: Boolean) { theme(dark); PayNav.clear(); PayNav.shop = null; PayNav.from = null; k.launch(); k.settle(1200); if (mode == "sms") k.ui { k.s.excludeEmi = true }; k.nav(Tab.PAYEES); k.settle(3200) }
    /** Presses the smallest thing with these words in the window on top: what lies behind an open page or sheet is left alone. */
    private fun up(w: String) { k.waitFor(9000) { k.nodes().any { k.words(it).contains(w, true) } }; k.settle(700) }
    private fun press(w: String, wait: Boolean = true): Boolean {
        val all = ArrayList<androidx.compose.ui.semantics.SemanticsNode>(); fun go(n: androidx.compose.ui.semantics.SemanticsNode) { all += n; n.children.forEach { go(it) } }
        k.onUi { k.roots().last().let { go(it) } }
        val n = all.filter { it.config.contains(androidx.compose.ui.semantics.SemanticsActions.OnClick) && k.words(it).contains(w, true) }.minByOrNull { it.size.width * it.size.height } ?: run { k.log("NO BUTTON ON TOP '$w'"); return false }
        k.onUi { n.config[androidx.compose.ui.semantics.SemanticsActions.OnClick].action?.invoke() }; if (wait) k.settle(); return true
    }
    private fun one(who: String, date: String = "", time: String = ""): Row = k.s.rows.first { it.counterparty.equals(who, true) && it.date.startsWith(date) && (time.isEmpty() || it.ms == ms(it.date, time)) }
    private fun openRow(r: Row) { k.ui { k.s.openPayment(r) }; k.settle(1300) }
    private fun gone() { k.ui { k.s.detailRow = null; PayNav.shop = null; k.s.sortIds = null; k.s.message = null; k.s.undo = null }; k.settle(500) }

    @Test fun pay() {
        k.skipIntro = mode != "sms"
        k.log("today ${Dates.today()} ${k.app.resources.displayMetrics}")
        k.step("seed") { k.seed(emptyList()) { c -> if (mode == "sms") fill(c) else if (mode == "hand") byHand(c) } }
        for (dark in listOf(false, true)) {
            val t = (if (skin == Skin.FLICKBOOK) "flick" else "chit") + "_" + (if (dark) "dark" else "light")
            fun st(n: String, f: () -> Unit) = k.step("$n $t") { if (k.scenario == null) fresh(dark); f() }
            if (mode != "sms") { st("main") { k.shot("main_${mode}_$t", 2) }; k.step("away $t") { k.scenario?.close(); k.scenario = null }; continue }
            if (part == "move") {
                if (dark) continue
                st("grow") { k.relaunchTop(); k.reveal("Swiggy"); k.ui { }; val n = k.nodes().first { k.words(it).startsWith("Swiggy") && it.config.contains(androidx.compose.ui.semantics.SemanticsActions.OnClick) }
                    k.onUi { n.config[androidx.compose.ui.semantics.SemanticsActions.OnClick].action?.invoke() }; k.burst("move_grow", 14); k.settle(900); k.shot("move_page"); press("Back", wait = false); k.burst("move_close", 6); gone() }
                st("glide") { k.relaunchTop(); k.onUi { PayNav.pick = PayPick(chip = "Health") }; k.burst("move_chip", 10); k.settle(600); k.onUi { PayNav.clear() }; k.burst("move_unchip", 12); k.settle(600) }
                st("ring") { k.relaunchTop(); k.onUi { PayNav.day = "2026-12-18" }; k.burst("move_day", 22); k.settle(900); k.onUi { k.scroll(-200_000f) }; k.burst("move_top", 16); k.settle(600)
                    k.onUi { PayNav.day = "2026-12-01" }; k.burst("move_far", 14); k.settle(900); k.onUi { k.s.showOnHome(HomePeriod("m", 1)) }; k.burst("move_month", 12); k.settle(2000); k.shot("move_month_later"); k.ui { k.s.showOnHome(HomePeriod()) }; k.settle(900) }
                st("stamp") { k.relaunchTop(); k.ui { k.s.namePayments() }; k.settle(1500); press("Food", wait = false); k.burst("move_stamp", 10); k.settle(900)
                    for (i in 1..5) { press("Shopping", wait = false); if (i == 5) k.burst("move_last", 12) else k.settle(1700) }; k.settle(500); k.shot("move_done"); press("Close", wait = false); k.burst("move_tear", 16) }
                st("eye") { k.settle(1500); k.ui { }; k.onUi { Privacy.setBalance(k.app, true) }; k.burst("move_eye", 6); k.ui { Privacy.setBalance(k.app, false) } }
                st("away list") { k.settle(700); openRow(one("Blinkit", "2026-12-20")); k.reveal("Delete"); press("Delete"); k.settle(900); press("Delete", wait = false); k.burst("move_delete", 12) }
            } else if (part == "bars") {
                // The strips behind the clock and under the bottom bar must have the page's colour whatever was opened and closed.
                fun bars(n: String) {
                    val b = k.inst.uiAutomation.takeScreenshot()?.copy(android.graphics.Bitmap.Config.ARGB_8888, false) ?: return
                    fun near(a: Int, c: Int) = (0..2).all { kotlin.math.abs((a shr (8 * it) and 255) - (c shr (8 * it) and 255)) < 6 }
                    val page = ZColor.Paper.toArgb()
                    val up = b.getPixel(4, 4); val down = b.getPixel(4, b.height - 4); val ok = near(up, page) && near(down, page)
                    k.log((if (ok) "BARS ok   " else "BARS WRONG") + " $n $t clock " + Integer.toHexString(up) + " bottom " + Integer.toHexString(down) + " page " + Integer.toHexString(page)); if (!ok || n.startsWith("start")) k.picture("bars_${n.replace(' ', '_')}_$t", 540) }
                fun window(n: String) = k.scenario!!.onActivity { a -> val w = a.window
                    fun f(x: String) = try { w.javaClass.getDeclaredField(x).apply { isAccessible = true }.get(w).toString() } catch (e: Throwable) { "?" }
                    k.log("WINDOW $n fits " + f("mDecorFitsSystemWindows") + " enforced " + f("mEdgeToEdgeEnforced"))
                    var v: android.view.View? = a.findViewById<android.view.ViewGroup>(android.R.id.content).getChildAt(0)
                    while (v != null) { k.log("  " + v.javaClass.simpleName + " top ${v.top} h ${v.height} pad ${v.paddingTop}/${v.paddingBottom} fits ${v.fitsSystemWindows}"); v = v.parent as? android.view.View } }
                fun round(n: String) {
                    bars("start$n")
                    fun open(w: String, close: () -> Unit = { gone() }, doIt: () -> Unit) { try { doIt(); k.settle(900); k.back(); k.settle(700) } catch (e: Throwable) { k.log("BARS step $w: $e") }; close(); k.settle(500); bars("$w$n") }
                    fun clean() { gone(); PayNav.searching = false; k.ui { PayNav.clear(); PayNav.searching = false } }
                    open("search", { clean() }) { k.tap("Search payments"); k.settle(900); k.type("", "swiggy"); k.back() }
                    open("cancel", { k.settle(100) }) { k.tap("Search payments"); k.settle(900); k.type("", "swiggy"); k.tap("Cancel"); k.settle(700); k.ui { k.s.openPayment(one("Uber")) }; k.settle(900) }
                    open("page") { openRow(one("Uber")) }
                    open("shop") { openRow(one("Uber")); k.tapTag("pay-shop"); k.settle(1200); k.back() }
                    open("category") { openRow(one("Uber")); k.tapTag("pay-category"); k.settle(900); k.back() }
                    open("rename") { openRow(one("Uber")); k.tapTag("pay-name"); k.settle(900); k.back() }
                    open("split") { openRow(one("Uber")); press("Split"); k.settle(900); k.back() }
                    open("note") { openRow(one("Uber")); press("Note"); k.settle(900) }
                    open("delete") { openRow(one("Uber")); k.reveal("Delete"); press("Delete"); k.settle(900); k.back() }
                    open("naming") { k.ui { k.s.namePayments() } }
                    open("filter") { k.tap("Filter") }
                    open("period") { k.relaunchTop(); k.tapTag("pay-period") }
                    open("menu") { k.tap("Menu") }
                    open("add") { k.ui { k.s.addNew = true }; k.settle(900) }
                }
                st("bars") { window("new"); round("") }
                st("bars anew") { k.nav(Tab.PAYEES); k.settle(900); k.scenario!!.recreate(); k.settle(4000); window("made anew"); round(" anew") }
            } else if (part == "keys") {
                // With the phone's own keyboard up.
                fun point(tag: String) { val n = k.nodes().firstOrNull { it.config.getOrNull(androidx.compose.ui.semantics.SemanticsProperties.TestTag) == tag } ?: run { k.log("NO FIELD '$tag'"); return }
                    k.onUi { n.config.getOrNull(androidx.compose.ui.semantics.SemanticsActions.RequestFocus)?.action?.invoke(); n.config.getOrNull(androidx.compose.ui.semantics.SemanticsActions.OnClick)?.action?.invoke() }; k.settle(1800) }
                st("search") { k.tap("Search payments"); k.settle(2500); point("pay-search"); k.shot("keys_search_$t"); k.type("", "swiggy"); k.settle(900); k.shot("keys_swiggy_$t"); k.type("", "zzz"); k.settle(900); k.shot("keys_none_$t"); k.back(); k.settle(900); k.shot("keys_closed_$t"); k.ui { PayNav.clear(); PayNav.searching = false } }
                st("back") { k.tap("Search payments"); k.settle(1500); k.type("", "swiggy"); k.settle(900); k.scenario!!.recreate(); k.settle(4000); k.log("after turning: searching " + PayNav.searching + " tab " + k.s.view); k.back(); k.settle(900); k.log("after Back 1: searching " + PayNav.searching + " tab " + k.s.view); if (PayNav.searching) k.back(); k.settle(900); k.log("after Back: searching " + PayNav.searching + " tab " + k.s.view); k.shot("keys_back_$t"); k.settle(2000); k.shot("keys_back_later_$t"); PayNav.searching = false; k.ui { PayNav.clear() } }
                st("note") { openRow(one("Uber")); press("Note"); k.settle(2500); point("pay-note"); k.type("pay-note", "Airport, with Meera"); k.settle(700); k.shot("keys_note_$t"); k.back(); k.settle(900); k.shot("keys_noteclosed_$t"); gone() }
                st("rename") { openRow(one("Uber")); k.tapTag("pay-name"); k.settle(2500); point("rename"); k.shot("keys_rename_$t"); k.back(); press("Close"); gone() }
                st("split") { openRow(one("Uber")); press("Split"); k.settle(900); press("New name"); k.settle(2500); point("split-name"); k.type("split-name", "Asha"); k.settle(700); k.shot("keys_split_$t"); k.back(); gone() }
            } else if (part == "look") {
                st("main") { k.shot("main_sms_$t", 4); k.relaunchTop() }
                st("search") { k.tap("Search payments"); k.settle(700); k.shot("search_$t"); k.type("", "swiggy"); k.settle(600); k.shot("search_swiggy_$t"); k.type("", "zzz"); k.settle(600); k.shot("search_none_$t"); k.ui { PayNav.clear() } }
                st("chip") { k.ui { PayNav.pick = PayPick(chip = "Food") }; k.settle(700); k.shot("chip_$t", 2); k.ui { PayNav.clear() }; k.relaunchTop() }
                st("filter") { k.tap("Filter"); k.settle(800); k.shot("filter_$t"); k.back() }
                st("filtered") { k.ui { PayNav.pick = PayPick(largestFirst = true, accounts = setOf(one("Amazon").account)) }; k.settle(700); k.shot("filtered_$t", 2); k.ui { PayNav.clear() }; k.relaunchTop() }
                st("day") { k.onUi { PayNav.day = "2026-12-15" }; k.burst("day_tapped_$t", 14); k.settle(1500); k.shot("day_$t"); k.relaunchTop() }
                st("naming") { k.ui { k.s.namePayments() }; k.settle(1000); k.shot("naming_$t"); k.back() }
                for ((n, r) in listOf("dmart" to { one("DMart", "2026-12-20") }, "twin" to { one("Swiggy", "2026-12-19", "19:44") }, "unnamed" to { one("RK Traders") }, "amazon" to { one("Amazon", "2026-12-09") }, "refund" to { one("Amazon refund") },
                    "loan" to { one("Home loan EMI", "2026-12") }, "meera" to { one("Meera K") }, "cash" to { one("Ramesh auto", "2026-12-20") }, "move" to { k.s.rows.first { it.kind == Kind.TRANSFER && it.direction == Dir.DEBIT } }))
                    st("page $n") { openRow(r()); k.shot("page_${n}_$t", 3); gone() }
                st("shop") { openRow(one("Swiggy", "2026-12-20")); k.tapTag("pay-shop"); k.settle(1500); k.shot("shop_$t", 2); gone() }
                st("shop in") { k.ui { k.s.openShop("Salary", into = true) }; k.settle(1500); k.shot("shopin_$t", 1); gone() }
                st("period") { k.relaunchTop(); k.tapTag("pay-period"); k.settle(900); k.shot("period_$t"); k.back() }
                st("show them") { k.relaunchTop(); press("Show them"); k.settle(900); k.shot("showthem_$t", 2); k.ui { PayNav.clear() } }
                st("empty day") { k.relaunchTop(); k.ui { PayNav.pick = PayPick(chip = "Health") }; k.settle(700); var n = 0; val d = generateSequence("2026-12-19") { Dates.shiftDays(it, -1) }.first { d -> k.s.rows.none { it.date == d && it.category == "Health" } }
                    k.ui { PayNav.day = d }; k.settle(700); k.shot("emptyday_$t"); k.ui { PayNav.clear(); k.s.message = null } }
                st("half") { k.relaunchTop(); val n = k.nodes().filter { it.config.contains(androidx.compose.ui.semantics.SemanticsActions.ScrollBy) }.maxBy { it.size.height }; k.onUi { n.config[androidx.compose.ui.semantics.SemanticsActions.ScrollBy].action?.invoke(0f, 230f * k.app.resources.displayMetrics.density) }; k.settle(700); k.shot("half_$t") }
                for ((n, d) in listOf("move" to "2026-11-28", "loan" to "2026-12-11")) st("rows $n") { k.relaunchTop(); k.ui { PayNav.day = d }; k.settle(1800); k.shot("rows_${n}_$t") }
                st("nov") { k.relaunchTop(); k.ui { k.s.showOnHome(HomePeriod("m", 1)) }; k.settle(1500); k.shot("nov_$t", 2); k.relaunchTop() }
                st("three") { k.ui { k.s.showOnHome(HomePeriod("3")) }; k.settle(1500); k.shot("three_$t"); k.ui { k.s.showOnHome(HomePeriod()) } }
                st("hidden") { k.ui { Privacy.setBalance(k.app, true) }; k.settle(700); k.shot("hidden_$t"); openRow(one("DMart", "2026-12-20")); k.shot("hidden_page_$t", 2); gone(); k.ui { Privacy.setBalance(k.app, false) } }
            } else {
                st("sheets") { openRow(one("DMart", "2026-12-20")); k.tapTag("pay-category"); k.settle(800); k.shot("category_$t"); k.back()
                    k.tapTag("pay-name"); k.settle(800); k.shot("rename_$t"); press("Close"); k.settle(700)
                    press("Split"); k.settle(800); k.shot("split_$t"); press("New name"); k.settle(600); k.type("split-name", "Asha"); k.settle(400); k.done("split-name"); k.settle(700); k.shot("split_two_$t"); k.settle(1500); press("By amount"); k.settle(500); k.shot("split_amount_$t"); press("Save split"); k.settle(900); k.shot("page_split_$t", 2); gone() }
                st("acts") { openRow(one("DMart", "2026-12-20")); press("Leave out"); up("Count it"); k.shot("page_out_$t"); press("Count it"); up("Leave out"); k.settle(5000); press("Note"); k.settle(900); k.shot("page_note_$t"); gone() }
                st("refund list") { openRow(one("Amazon", "2026-12-09")); press("Link a refund"); k.settle(500); k.reveal("Link a refund"); k.shot("refundlist_$t"); press("Amazon refund"); k.settle(900); k.shot("refunded_$t", 2); gone() }
                st("twin list") { openRow(one("Swiggy", "2026-12-19", "19:44")); press("Mark duplicate"); k.settle(900); k.shot("duplicate_$t", 2); gone() }
                st("delete") { openRow(one("Blinkit", "2026-12-20")); k.reveal("Delete"); press("Delete"); k.settle(900); k.shot("delete_$t"); press("Delete"); k.settle(2200); k.shot("deleted_$t"); press("Undo"); k.settle(1200); k.log("back again " + k.s.rows.any { it.counterparty == "Blinkit" && it.date == "2026-12-20" }) }
                st("tags") { k.relaunchTop(); k.ui { PayNav.day = "2026-12-20" }; k.settle(1800); k.shot("tags_$t", 2) }
                st("half two") { k.relaunchTop(); k.ui { PayNav.pick = PayPick(chip = "Travel") }; k.settle(700); val n = k.nodes().filter { it.config.contains(androidx.compose.ui.semantics.SemanticsActions.ScrollBy) }.maxBy { it.size.height }
                    val y = k.nodes().filter { k.words(it).startsWith("Yesterday") }.minByOrNull { it.size.height }?.positionOnScreen?.y ?: 0f; k.log("yesterday at $y"); k.onUi { n.config[androidx.compose.ui.semantics.SemanticsActions.ScrollBy].action?.invoke(0f, 330f * k.app.resources.displayMetrics.density) }; k.settle(700); k.shot("half_two_$t"); k.ui { PayNav.clear() } }
                st("end") { k.relaunchTop(); for (x in 1..60) { k.scroll(1_600f); Thread.sleep(120) }; k.settle(700); k.shot("list_end_$t"); k.relaunchTop() }
                st("name one") { openRow(one("RK Traders")); k.reveal("Shopping"); press("Shopping", wait = false); k.settle(700); k.shot("page_named_$t"); press("Undo"); k.settle(1500); gone() }
                st("rows done") { k.relaunchTop(); k.ui { PayNav.day = "2026-12-09" }; k.settle(1800); k.shot("rows_refunded_$t"); k.ui { PayNav.day = "2026-12-19" }; k.settle(1800); k.shot("rows_duplicate_$t") }
                st("note kept") { openRow(one("Uber")); press("Note"); k.settle(900); k.type("pay-note", "Airport, with Meera"); k.settle(500); press("Back"); k.settle(2500); gone(); openRow(one("Uber")); k.reveal("Airport"); k.settle(800); k.shot("page_notekept_$t"); gone() }
                st("undo") { gone(); val r = one("Rapido", "2026-12-20"); openRow(r); press("Leave out"); up("Count it"); k.shot("undo_before_$t"); press("Undo"); up("Leave out"); k.settle(2500); k.shot("undo_after_$t"); gone() }
                st("shop month") { k.ui { k.s.openShop("Swiggy") }; k.settle(1500); k.touch("each month"); k.settle(600); k.shot("shopmonth_$t"); gone() }
                st("name all") { k.relaunchTop(); k.ui { k.s.namePayments() }; k.settle(1000); press("Food", wait = false); Thread.sleep(200); k.picture("naming_stamp_$t"); k.settle(1500); k.shot("naming_2_$t"); for (i in 1..6) { if (!k.has("naming-card")) break; press("Shopping"); k.settle(1300) }; k.settle(900); k.shot("naming_done_$t"); press("Back to Home"); k.settle(900); k.shot("allnamed_$t") }
                k.step("again $t") { k.seed(emptyList()) { c -> fill(c) } }
            }
            k.step("away $t") { k.scenario?.close(); k.scenario = null }
        }
        k.log("left the app: " + k.external.joinToString(" ;; ")); k.log("END")
    }
}
