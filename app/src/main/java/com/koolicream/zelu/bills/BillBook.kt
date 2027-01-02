package com.koolicream.zelu

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.platform.LocalContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * The app's bills, read once in MainActivity for every tab. [now] is the month under way; [between] gives any other days.
 * Home's safe line takes [now]'s bills left, the count on the Bills tab is [now].needYou, and Insights' calendar calls [between].
 */
internal class BillBook(val data: BillData, val now: BillMonth) {
    val bills: List<Reminder> get() = data.bills
    val auto: Set<String> by lazy { autoSettledReminders(data.bills, data.rows) }
    fun between(from: String, to: String): BillMonth = billsBetween(data, from, to)
    /** How many months back Bills' arrows go: to the first month with a payment or a bill, two years at most, and always one. */
    val oldest: Int by lazy { billsOldest(data.rows.asSequence().map { it.date } + data.bills.asSequence().map { it.dueDate }, Dates.todayMonth()) }

    // The months as Bills draws them, kept with the book: a new book is made whenever anything in them changes.
    private val faces = java.util.concurrent.ConcurrentHashMap<String, BillsFace>()
    private fun key(off: Int, leaveOut: Boolean) = "$off|$leaveOut|${Privacy.hideBalance}"
    /** The month [off] from now, if it was worked out already. */
    fun ready(off: Int, leaveOut: Boolean): BillsFace? = faces[key(off, leaveOut)]
    /** The month [off] from now. Not for the main thread the first time. */
    fun face(ctx: android.content.Context, off: Int, leaveOut: Boolean): BillsFace =
        faces.getOrPut(key(off, leaveOut)) { billsFace(data, off, leaveOut, { WalletPrefs.remind(ctx, it) }, now) }
}

@Composable internal fun rememberBillBook(s: AppState): BillBook? {
    val ctx = LocalContext.current; val today = Dates.today(); val rule = MonthCycle.rule
    // The list is read again only when payments, bills, or the plan change; a tick, or a word about a bill, only sorts it anew.
    val data by produceState<BillData?>(null, s.reminders, s.rows, s.fixedPlan, s.fixedPaid, today, LoansFace.version) {
        value = withContext(Dispatchers.Default) {
            try { PerfProbe.sec("BillBook.loadBillData(bg) n=${s.rows.size}") { loadBillData(ctx, s.reminders, s.rows.thawed(FrozenRows.was), s.reminderState, today) } } catch (e: Exception) { CrashLog.warn("BillBook", e); value }
        }
    }
    val book by produceState<BillBook?>(null, data, s.reminderState, BillNotes.version, rule) {
        val d = data?.copy(marks = s.reminderState, markedOn = BillNotes.markedOn(ctx), askedOn = BillNotes.askedOn(ctx), extras = BillNotes.load(ctx)) ?: return@produceState
        val (from, to) = MonthCycle.range(Dates.todayMonth())
        value = withContext(Dispatchers.Default) { try { PerfProbe.sec("BillBook.billsBetween(bg)") { BillBook(d, billsBetween(d, from, to)) } } catch (e: Exception) { CrashLog.warn("BillBook", e); value } }
        // Bills opens at once, and so do the months beside it.
        val b = value ?: return@produceState; val out = s.excludeEmi
        withContext(Dispatchers.Default) { try { for (off in listOf(0, 1, -1)) { b.face(ctx, off, out); kotlinx.coroutines.yield() } } catch (e: Exception) { if (e is kotlinx.coroutines.CancellationException) throw e; CrashLog.warn("BillBook", e) } }
    }
    return book
}
