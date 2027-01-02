package com.koolicream.zelu

// What the Rhythm Deck shows, read from the app as it is now: the alerts and their times, the month, the budget and what
// is spent, messages, backup, categories. Nothing here is sample data. The pages read it fresh each time [DeckUi.tick]
// moves, so a change made on one page shows on the faceplate at once.

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

internal enum class DeckPage(val title: String) {
    FACE("Settings"), ALERTS("Alerts"), LOOK("Look"), BACKUP("Backup and privacy"), BANK("Bank messages"), BUDGET("Budget"), CATS("Categories"), HELP("Help");
    companion object { fun of(i: Int) = entries.getOrNull(i) ?: FACE }
}

internal class DeckToastMsg(val text: String, val undo: (() -> Unit)?, val id: Long = System.nanoTime())

/** The open page, sheet and dialog, and the toast. Back closes the top one first: dialog, then sheet, then page. */
internal class DeckUi {
    var page by mutableStateOf(DeckPage.FACE)
    var sheet by mutableStateOf<String?>(null)
    var dialog by mutableStateOf<String?>(null)
    var toast by mutableStateOf<DeckToastMsg?>(null)
    var tick by mutableIntStateOf(0)
    var selAlert by mutableStateOf("daily")
    var reading by mutableStateOf<String?>(null)
    var toSavings by mutableStateOf(false)
    var powered = false
    fun say(t: String, undo: (() -> Unit)? = null) { toast = DeckToastMsg(t, undo) }
    fun go(p: DeckPage) { page = p }
    fun refresh() { tick++ }
    fun back(): Boolean {
        when {
            dialog != null -> dialog = null
            sheet != null -> sheet = null
            page != DeckPage.FACE -> page = DeckPage.FACE
            else -> return false
        }
        return true
    }
}

/** The five alerts and their times, as saved. Hours are fractions of a day (21.25 = 9:15 PM). */
internal class AlertsNow(
    val pay: Boolean, val bill: Boolean, val billH: Float, val lead: Int, val daily: Boolean, val dailyH: Float,
    val weekly: Boolean, val weeklyH: Float, val weeklyDay: Int, val recap: Boolean,
) {
    val onCount get() = listOf(pay, bill, daily, weekly, recap).count { it }
    companion object {
        fun read(c: Context) = AlertsNow(
            NotifyPrefs.spend(c), NotifyPrefs.duesOn(c), NotifyPrefs.duesAt(c) / 60f, NotifyPrefs.leadIndex(c),
            NotifyPrefs.dailyOn(c), NotifyPrefs.dailyAt(c) / 60f, NotifyPrefs.weeklyOn(c), NotifyPrefs.weeklyAt(c) / 60f,
            NotifyPrefs.weeklyDay(c), NotifyPrefs.recapOn(c))
    }
}

/** The next timed alert: today if one is still to come, else tomorrow's first. */
internal class NextAlert(val key: String, val h: Float, val name: String, val tomorrow: Boolean)

internal fun nextAlert(a: AlertsNow, now: Float, todayDay: Int): NextAlert? {
    fun list(day: Int) = buildList {
        if (a.bill) add(NextAlert("bill", a.billH, "Bill reminder", false))
        if (a.daily) add(NextAlert("daily", a.dailyH, "Daily summary", false))
        if (a.weekly && a.weeklyDay == day) add(NextAlert("weekly", a.weeklyH, "Weekly summary", false))
    }
    list(todayDay).filter { it.h > now }.minByOrNull { it.h }?.let { return it }
    val tom = todayDay % 7 + 1
    return list(tom).minByOrNull { it.h }?.let { NextAlert(it.key, it.h, it.name, true) }
}

internal val DECK_DAYS = listOf("Sundays", "Mondays", "Tuesdays", "Wednesdays", "Thursdays", "Fridays", "Saturdays")

/** How early a bill reminder comes, in a few words, for each of NotifyPrefs' choices. */
internal fun leadShort(i: Int): String = when (NotifyPrefs.LEAD_PRESETS.getOrNull(i)?.second?.maxOrNull() ?: 0) {
    0 -> "On the day"; 1 -> "1 day before"; 7 -> "A week before"; else -> "${NotifyPrefs.LEAD_PRESETS[i].second.max()} days before"
}

/** The budget and what the month has spent so far, counted as Home counts it. */
internal class MonthMoney(val budget: Double, val spent: Double, val byCat: Map<String, Double>, val from: String, val to: String) {
    val left get() = budget - spent
    companion object {
        fun of(s: AppState): MonthMoney {
            val counted = LeaveOutEmis.counted(s.rows, s.excludeEmi)
            val m = MonthCycle.todayMonth()
            val (from, to) = MonthCycle.range(m)
            val byCat = Analytics.categoryTotals(counted, m, "All")
            return MonthMoney(s.monthlyBudget, byCat.values.sum(), byCat, from, to)
        }
    }
}

/** When the next month starts under the month rule: the day after this one ends. */
internal fun nextMonthStart(): String = Dates.shiftDays(MonthCycle.range(MonthCycle.todayMonth()).second, 1)

/** "Resets tomorrow", "Resets Fri 1 Jan". */
internal fun resetsText(): String { val n = nextMonthStart(); return if (n == Dates.shiftDays(Dates.today(), 1)) "Resets tomorrow" else "Resets " + dayLong(n) }

/** The month rules the You sheet offers, with the rule in use added when it is none of them. */
internal fun monthRules(cur: MonthCycle.Rule): List<MonthCycle.Rule> {
    val base = listOf(MonthCycle.Rule(), MonthCycle.Rule(payday = true, fixed = true, day = if (cur.payday && cur.fixed) cur.day else 25),
        MonthCycle.Rule(payday = true, fixed = false, fromEnd = true, n = 1), MonthCycle.Rule(payday = true, fixed = false, fromEnd = true, n = 2))
    return if (base.any { same(it, cur) }) base else base + cur
}
internal fun same(a: MonthCycle.Rule, b: MonthCycle.Rule) = a.payday == b.payday && (!a.payday || (a.fixed == b.fixed && (if (a.fixed) a.day == b.day else a.fromEnd == b.fromEnd && a.n == b.n && a.sat == b.sat)))
internal fun ruleName(r: MonthCycle.Rule): String = when {
    !r.payday -> "1st of the month"
    r.fixed -> "A fixed date, the " + MonthCycle.ord(r.day)
    r.fromEnd -> (if (r.n == 1) "Last" else MonthCycle.ord(r.n) + " last") + " working day"
    else -> MonthCycle.ord(r.n) + " working day"
}
/** The next day a month starts under [r], from today. */
internal fun nextStartFor(r: MonthCycle.Rule): String {
    val today = Dates.today()
    val m = MonthCycle.monthOfFor(r, today)
    return Dates.shiftDays(MonthCycle.rangeFor(r, m).second, 1)
}

/** The spending categories Settings lists: every category a spend has used, and any left out. */
internal fun spendCategories(s: AppState): List<Pair<String, Int>> {
    val n = HashMap<String, Int>()
    s.rows.forEach { r -> if (r.kind == Kind.EXPENSE || r.category in s.catOff) if (r.category.isNotBlank()) n[r.category] = (n[r.category] ?: 0) + 1 }
    s.catOff.forEach { if (it !in n) n[it] = 0 }
    CustomCats.names.forEach { if (it !in n && it !in IncomeCats.all) n[it] = 0 }
    return n.entries.sortedWith(compareByDescending<Map.Entry<String, Int>> { it.value }.thenBy { catName(it.key).lowercase() }).map { it.key to it.value }
}

/** The income categories in use, and the ones you added. */
internal fun incomeCategories(s: AppState): List<Pair<String, Int>> {
    val n = LinkedHashMap<String, Int>()
    s.rows.forEach { r -> if (r.kind == Kind.INCOME && r.category.isNotBlank() && r.category != "Received") n[r.category] = (n[r.category] ?: 0) + 1 }
    IncomeCats.custom.forEach { if (it !in n) n[it] = 0 }
    return n.entries.sortedByDescending { it.value }.map { it.key to it.value }
}
