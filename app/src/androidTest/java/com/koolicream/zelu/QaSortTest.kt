package com.koolicream.zelu

import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Test
import org.junit.runner.RunWith

// Payments' category sheet with "Transfer" and "Card bill", on made-up bank messages. Phone date 20 Dec 2026, 2:30 PM.
@RunWith(AndroidJUnit4::class)
class QaSortTest {
    private val v = InstrumentationRegistry.getArguments().getString("v") ?: "sort"
    private val k = QaKit(v)
    private val H = "AX-HDFCBK-S"
    private var ref = 636200000100
    private fun at(d: String, h: Int, m: Int) = Dates.parse(d).apply { set(java.util.Calendar.HOUR_OF_DAY, h); set(java.util.Calendar.MINUTE, m) }.timeInMillis
    private fun day(d: String) = "${d.substring(8)}/${d.substring(5, 7)}/26"
    private fun paid(to: String, a: String, d: String, h: Int) = RawSms(H, "Sent Rs.$a\nFrom HDFC Bank A/C *0001\nTo $to\nOn ${day(d)}\nRef ${ref++}\nNot You?\nCall 18000000000/SMS BLOCK UPI to 7300000000", at(d, h, 10))
    private fun messages() = listOf(
        paid("ASHA MEHTA", "8000.00", "2026-12-19", 10), paid("ASHA MEHTA", "3000.00", "2026-12-12", 11), paid("PHONEPE", "1111.00", "2026-12-18", 12), paid("PHONEPE", "2222.00", "2026-12-10", 12),
        paid("Amazon Pay", "333.00", "2026-12-17", 9), paid("Amazon Pay", "444.00", "2026-12-09", 9), paid("SWIGGY", "250.00", "2026-12-20", 13), paid("SRI BALAJI KIRANA", "180.00", "2026-12-16", 18), paid("JAR SAVE", "500.00", "2026-12-15", 7),
        RawSms(H, "Credit Alert!\nRs.1500.00 credited to HDFC Bank A/c XX0001 on 14-12-26 from VPA asha.mehta@upi (UPI 636200000777)", at("2026-12-14", 15, 0)))

    private fun ok(c: Boolean, w: String) = k.log((if (c) "CHECK ok " else "CHECK FAILED ") + w)
    private fun all(): List<SemanticsNode> { val o = ArrayList<SemanticsNode>(); fun go(n: SemanticsNode) { o += n; n.children.forEach { go(it) } }; k.onUi { go(k.roots().last()) }; return o }
    private fun press(w: String, exact: Boolean = false): Boolean { val n = all().filter { it.config.contains(SemanticsActions.OnClick) && k.words(it).let { x -> if (exact) x.trim() == w else x.contains(w, true) } }.minByOrNull { it.size.width * it.size.height } ?: run { k.log("NO BUTTON '$w'"); return false }
        k.onUi { n.config[SemanticsActions.OnClick].action?.invoke() }; k.settle(); return true }
    private fun of(name: String) = k.s.rows.filter { it.counterparty.equals(name, true) }
    private fun row(name: String, d: String) = k.s.rows.first { it.counterparty.equals(name, true) && it.date == d }
    private fun open(r: Row) { k.ui { k.s.openPayment(r) }; k.settle(1500) }
    /** Opens the category sheet: by the category's button, or by "Something else" under "What was this?" for one not sorted yet. */
    private fun sheet() { val tag = if (k.has("pay-category")) "pay-category" else "naming-more"; if (tag == "naming-more") { k.reveal("Something else"); k.settle(500) }
        if (k.has(tag)) k.tapTag(tag) else k.log("CHECK FAILED no way to the categories"); k.settle(1200) }
    private fun gone() { k.ui { k.s.detailRow = null; k.s.message = null; k.s.undo = null }; k.settle(600) }
    private fun spent() = k.s.rows.filter { it.kind == Kind.EXPENSE && it.direction == Dir.DEBIT && it.date.startsWith("2026-12") }.sumOf { it.paise } / 100.0
    private fun list(w: String) = k.s.rows.filter { it.counterparty != null }.sortedBy { it.date }.forEach { k.log("  $w ${it.date} ${it.direction} ${it.paise / 100.0} ${it.counterparty} ${it.kind} ${it.category}") }

    @Test fun sort() {
        k.log("today ${Dates.today()} ${k.app.resources.displayMetrics} letters ${k.app.resources.configuration.fontScale}")
        k.step("seed") { k.seed(messages()) { c -> MonthCycle.save(c, MonthCycle.Rule()); Storage.saveMonthlyBudget(c, 60000.0) } }
        k.step("read") { k.launch(); k.settle(3000); list("read"); ok(of("Asha Mehta").size >= 2, "both payments to Asha are read"); ok(k.s.rows.any { it.paise == 50000L && it.kind == Kind.INVEST }, "Jar is savings") }
        for (dark in listOf(false, true)) k.step("sheet $dark") {
            k.prefs("zelu_theme").edit().putString("colours", Skin.FLICKBOOK.label).putBoolean("dark", dark).commit(); k.launch(); k.settle(1500); k.nav(Tab.PAYEES); k.settle(2000)
            open(row("Asha Mehta", "2026-12-19")); k.picture("page_$dark"); sheet(); k.shot("sheet_$dark", 3)
            for (w in listOf("Transfer", "Card bill", "Food", "Investment")) { val n = all().filter { it.config.contains(SemanticsActions.OnClick) && k.words(it).trim() == w }; ok(n.size == 1, "'$w' is on the sheet once (${n.size})") }
            k.back(); gone() }
        k.step("transfer") { k.prefs("zelu_theme").edit().putBoolean("dark", false).commit(); k.launch(); k.settle(1500); k.nav(Tab.PAYEES); k.settle(2000); val before = spent()
            open(row("Asha Mehta", "2026-12-19")); sheet(); k.reveal("Transfer"); press("Transfer", true); k.settle(300); k.picture("moved"); k.settle(2500); k.log("moved: " + k.allText().take(400)); list("transfer")
            ok(of("Asha Mehta").filter { it.direction == Dir.DEBIT }.all { it.kind == Kind.TRANSFER && it.category == "Transfer" }, "both payments to Asha are transfers"); ok(before - spent() == 11000.0, "spending is 11,000 less ($before to ${spent()})"); k.picture("page_transfer"); gone()
            k.relaunchTop(); k.shot("list_transfer", 2); k.nav(Tab.LEDGER); k.settle(2500); k.picture("home_transfer") }
        k.step("undo") { k.launch(); k.settle(1500); k.nav(Tab.PAYEES); k.settle(2000); val before = spent(); open(row("Swiggy", "2026-12-20")); sheet(); k.reveal("Transfer"); press("Transfer", true); k.settle(900); ok(row("Swiggy", "2026-12-20").kind == Kind.TRANSFER, "Swiggy is a transfer"); press("Undo"); k.settle(2500)
            ok(row("Swiggy", "2026-12-20").let { it.kind == Kind.EXPENSE && it.category == "Food" }, "Undo makes it food again"); ok(spent() == before, "spending is as before"); gone() }
        k.step("card bill") { k.launch(); k.settle(1500); k.nav(Tab.PAYEES); k.settle(2000); of("PhonePe").firstOrNull()?.let { k.log("PhonePe is ${it.kind} ${it.category}") }
            open(row("PhonePe", "2026-12-18")); sheet(); k.reveal("Card bill"); press("Card bill", true); k.settle(2500); list("card bill"); k.picture("page_cardbill")
            ok(row("PhonePe", "2026-12-18").kind == Kind.TRANSFER, "this PhonePe payment is a card bill"); ok(row("PhonePe", "2026-12-10").kind == Kind.EXPENSE, "the other PhonePe payment stays a bill"); gone() }
        k.step("amazon pay") { k.launch(); k.settle(1500); k.nav(Tab.PAYEES); k.settle(2000); open(row("Amazon Pay", "2026-12-17")); k.picture("amazon"); sheet(); k.reveal("Groceries"); press("Groceries", true); k.settle(2500); list("amazon")
            ok(row("Amazon Pay", "2026-12-17").category == "Groceries", "this one is groceries"); ok(row("Amazon Pay", "2026-12-09").category != "Groceries", "the other one is still asked about"); gone() }
        k.step("kept") { k.launch(); k.settle(1500); k.ui { k.s.rescan(true) }; k.settle(6000); list("kept"); ok(of("Asha Mehta").filter { it.direction == Dir.DEBIT }.all { it.kind == Kind.TRANSFER }, "Asha stays a transfer after all messages are read again")
            ok(row("PhonePe", "2026-12-18").kind == Kind.TRANSFER && row("PhonePe", "2026-12-10").kind == Kind.EXPENSE, "PhonePe stays as said"); ok(row("Amazon Pay", "2026-12-17").category == "Groceries", "Amazon Pay stays as said") }
        k.step("back again") { k.nav(Tab.PAYEES); k.settle(2000); open(row("Asha Mehta", "2026-12-19")); k.shot("page_back", 2); if (k.has("pay-category")) { sheet(); k.picture("sheet_transfer"); k.reveal("Food"); press("Food", true); k.settle(2500); list("back"); ok(row("Asha Mehta", "2026-12-19").kind == Kind.EXPENSE, "a transfer can be spending again") } else k.log("CHECK FAILED a transfer has no category button, so it can't be changed back"); gone() }
        k.log("END")
    }
}
