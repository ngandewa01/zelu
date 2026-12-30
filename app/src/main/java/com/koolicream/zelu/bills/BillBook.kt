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
}

@Composable internal fun rememberBillBook(s: AppState): BillBook? {
    val ctx = LocalContext.current; val today = Dates.today(); val rule = MonthCycle.rule
    // The list is read again only when payments, bills, the plan or what you said about a bill change; a tick only sorts it anew.
    val data by produceState<BillData?>(null, s.reminders, s.rows, s.fixedPlan, s.fixedPaid, BillNotes.version, today) {
        value = withContext(Dispatchers.Default) {
            try { loadBillData(ctx, s.reminders, s.rows, s.reminderState, today) } catch (e: Exception) { CrashLog.warn("BillBook", e); value }
        }
    }
    val book by produceState<BillBook?>(null, data, s.reminderState, rule) {
        val d = data?.copy(marks = s.reminderState) ?: return@produceState
        val (from, to) = MonthCycle.range(Dates.todayMonth())
        value = withContext(Dispatchers.Default) { try { BillBook(d, billsBetween(d, from, to)) } catch (e: Exception) { CrashLog.warn("BillBook", e); value } }
    }
    return book
}
