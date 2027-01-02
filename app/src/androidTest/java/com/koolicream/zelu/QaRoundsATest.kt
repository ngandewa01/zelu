package com.koolicream.zelu

import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Test
import org.junit.runner.RunWith

// Engineer A's rounds: the sideways row of bills (how closely the tickets follow a finger, and frame times during swipes), and the
// round 4 and 5 parts. Made-up bills and payments only; every account number is zeros. The phone's date is Sat 2 Jan 2027, 4:20 PM.
@RunWith(AndroidJUnit4::class)
class QaRoundsATest {
    private val args = InstrumentationRegistry.getArguments()
    private val v = args.getString("v") ?: "roundsa"
    private val part = args.getString("part") ?: "scroll"
    private val k = QaKit(v)
    private var n = 0
    private val den get() = k.app.resources.displayMetrics.density
    private val W get() = k.app.resources.displayMetrics.widthPixels
    private fun ms(date: String, h: Int, m: Int): Long { val c = Dates.parse(date); c.set(java.util.Calendar.HOUR_OF_DAY, h); c.set(java.util.Calendar.MINUTE, m); return c.timeInMillis }
    private fun row(date: String, h: Int, m: Int, who: String?, cat: String, amount: Double, raw: String? = null, acc: String = YB, kind: Kind = Kind.EXPENSE, dir: Dir = Dir.DEBIT, id: String? = null, note: String? = null) =
        Row(id ?: ("ra" + (n++)), date, paiseOf(amount), dir, who, note, raw ?: ("Rs.%.2f debited from A/c XX0000 to ".format(amount) + (who ?: "someone") + " on $date."), "sms", acc, kind, cat, ms(date, h, m))

    /** Seven bills still to pay, one late, one today, the rest this week, and a few payments in December and November. */
    private fun fillBills(c: android.content.Context) {
        val out = ArrayList<Row>()
        out += row("2026-12-01", 9, 0, "Salary", "Salary", 98000.0, "Rs.98000.00 credited to A/c XX0000. Salary.", kind = Kind.INCOME, dir = Dir.CREDIT)
        out += row("2026-12-14", 13, 0, "Swiggy", "Food", 420.0); out += row("2026-12-20", 11, 0, "Blinkit", "Groceries", 780.0)
        // Two cards and a loan, for the stack and the loan row under the tickets.
        val cards = ArrayList<Reminder>()
        for ((acc, a) in listOf(CC to 18240.0, C2 to 3980.0)) { for (m in listOf("2026-10", "2026-11", "2026-12")) { val due = "$m-23"; cards += Reminder("$acc-$due", due, a, 900.0, null, acc, false, "Statement", "S")
            out += row(Dates.shiftDays(due, -1), 10, 0, acc.substringBefore(' ') + " card " + acc.takeLast(4), "Card bill", a, kind = Kind.TRANSFER) }
            cards += Reminder("$acc-2027-01-23", "2027-01-23", a, 900.0, null, acc, false, "Statement", "S") }
        Storage.saveReminders(c, cards)
        for (m in listOf("2026-09", "2026-10", "2026-11", "2026-12")) { out += row("$m-11", 9, 0, "Home loan", "EMI", 32400.0, "Rs.32400.00 debited from A/c XX0000 towards loan EMI. NACH."); out += row("$m-05", 9, 0, "Car loan", "EMI", 9800.0, "Rs.9800.00 debited from A/c XX0000 towards loan EMI. NACH.") }
        LoanBook.put(c, "Home loan", LoanBook.Terms("Your bank", "0000", "Home loan", 32400.0, "2024-01", 3500000.0, 8.5, 240))
        LoanBook.put(c, "Car loan", LoanBook.Terms("Your bank", "0000", "Car loan", 9800.0, "2025-01", 600000.0, 9.0, 60))
        Storage.saveRows(c, out)
        listOf("Maid" to 3500.0 to "2027-01-01", "Rent" to 18000.0 to "2027-01-02", "Electricity" to 2140.0 to "2027-01-04", "Jio fiber" to 1178.0 to "2027-01-05",
            "Gym membership" to 1500.0 to "2027-01-06", "Music class" to 1200.0 to "2027-01-07", "Cooking gas" to 905.0 to "2027-01-08")
            .forEach { (p, due) -> Storage.addManualReminder(c, p.first, p.second, due, true); Thread.sleep(3) }
        Storage.saveMonthlyBudget(c, 60000.0); Storage.confirmShownAccounts(c)
    }

    private fun theme(dark: Boolean) = k.prefs("zelu_theme").edit().putString("colours", Skin.FLICKBOOK.label).putBoolean("dark", dark).commit()
    private fun open(dark: Boolean) { theme(dark); Privacy.setBalance(k.app, false); k.launch(); k.settle(2000) }
    private fun check(ok: Boolean, what: String) = k.log((if (ok) "OK " else "FAILED ") + what)
    private fun tagged(t: String) = k.nodes().filter { it.config.getOrNull(SemanticsProperties.TestTag) == t }
    private fun send(action: Int, x: Float, y: Float, down: Long) { val e = android.view.MotionEvent.obtain(down, android.os.SystemClock.uptimeMillis(), action, x, y, 0).apply { source = android.view.InputDevice.SOURCE_TOUCHSCREEN }
        k.inst.uiAutomation.injectInputEvent(e, true); e.recycle() }
    /** Where the left edge of the ticket with these words is on the screen, as drawn (moves of its layer counted). */
    private fun ticketX(name: String): Float? = tagged("bill-ticket").firstOrNull { k.words(it).contains(name) }?.positionOnScreen?.x

    /**
     * A finger pulls the row slowly to the left by half the screen and stays down: how far the first ticket is behind the finger while it
     * moves, and how far it still moves once the finger has stopped (a ticket that glides after its place lags and keeps moving).
     */
    private fun follow(t: String) {
        val row = tagged("bill-row").firstOrNull() ?: run { check(false, "NO ROW"); return }
        val y = row.positionOnScreen.y + row.size.height * 0.35f; val x1 = W * 0.85f; val dx = W * 0.5f
        val start = ticketX("Maid") ?: run { check(false, "NO MAID TICKET"); return }
        val d = android.os.SystemClock.uptimeMillis(); send(0, x1, y, d); var worst = 0f; val lags = ArrayList<Int>()
        for (i in 1..30) { Thread.sleep(16); send(2, x1 - dx * i / 30, y, d)
            if (i > 6 && i % 3 == 0) { val now = ticketX("Maid") ?: continue; val finger = dx * i / 30; val lag = finger - (start - now); lags += lag.toInt(); if (lag > worst) worst = lag } }
        val stop = ticketX("Maid") ?: 0f; val seen = ArrayList<Int>()
        for (q in 1..8) { Thread.sleep(60); seen += ((ticketX("Maid") ?: stop) - stop).toInt() }
        val drift = seen.maxOf { kotlin.math.abs(it) }
        send(1, x1 - dx, y, d); k.settle(1500)
        val slop = android.view.ViewConfiguration.get(k.app).scaledTouchSlop
        k.log("FOLLOW $t: finger moved ${dx.toInt()} px; ticket behind the finger while moving ${lags} px (touch slop $slop); moved on ${drift} px after the finger stopped ${seen}")
        check(worst <= slop + 12 * den, "FOLLOW $t: ticket keeps up with the finger (worst ${worst.toInt()} px behind, slop $slop)")
        check(drift <= 2, "FOLLOW $t: ticket stops when the finger stops (moved on $drift px)")
    }

    /** Frame times from Android's own counter while six real swipes go over the row, three each way. */
    private fun frames(t: String, tag: String, yAt: Float = 0.35f) {
        val row = tagged(tag).firstOrNull() ?: run { k.log("NO $tag"); return }
        val y = (row.positionOnScreen.y + row.size.height * yAt).toInt(); val p = k.app.packageName
        k.sh("dumpsys gfxinfo $p reset"); Thread.sleep(300)
        repeat(3) { k.sh("input swipe ${(W * 0.85f).toInt()} $y ${(W * 0.15f).toInt()} $y 220"); Thread.sleep(900) }
        repeat(3) { k.sh("input swipe ${(W * 0.15f).toInt()} $y ${(W * 0.85f).toInt()} $y 220"); Thread.sleep(900) }
        val g = k.sh2("dumpsys gfxinfo $p").lines().filter { it.contains("Total frames") || it.contains("Janky frames") || it.contains("percentile") || it.contains("Slow") || it.contains("Number") }.filter { !it.contains("gpu", true) }
        k.log("FRAMES $t $tag: " + g.joinToString(" ;; ") { it.trim() })
    }

    /** After a fling the front ticket lies still at the page's margin, not between two. */
    private fun snapped(t: String) {
        val row = tagged("bill-row").firstOrNull() ?: return; val y = row.positionOnScreen.y + row.size.height * 0.35f
        k.sh("input swipe ${(W * 0.8f).toInt()} ${y.toInt()} ${(W * 0.45f).toInt()} ${y.toInt()} 90"); k.settle(1600)
        val xs = tagged("bill-ticket").map { it.positionOnScreen.x }.filter { it > -W && it < W }
        val near = xs.minByOrNull { kotlin.math.abs(it - 16 * den) } ?: 0f
        check(kotlin.math.abs(near - 16 * den) <= 2f, "SNAP $t: front ticket at ${near.toInt()} px (wanted ${(16 * den).toInt()})")
    }

    @Test fun run() {
        k.log("today ${Dates.today()} ${k.app.resources.displayMetrics} part $part")
        if (part == "scroll") {
            k.step("seed") { k.seed(emptyList()) { c -> fillBills(c) } }
            for (dark in listOf(true, false)) { val t = if (dark) "dark" else "light"
                k.step("row $t") {
                    open(dark); k.nav(Tab.DUES); k.settle(2600)
                    check(k.has("bill-row"), "ROW of tickets shown ($t)"); k.picture("s1_row_$t")
                    follow(t); k.picture("s2_row_pulled_$t")
                    frames(t, "bill-row"); snapped(t); k.picture("s3_row_snapped_$t")
                    if (k.reveal("Cards and loans")) { k.settle(600); frames(t, "card-deck", 0.5f); frames(t, "loan-row", 0.5f) }
                }
            }
        }
        k.log("left the app: " + k.external.joinToString(" ;; ")); k.log("END")
    }
    private companion object { const val YB = "Your\u00A0bank 0000"; const val CC = "Credit CC 0000"; const val C2 = "Second CC 0000" }
}
