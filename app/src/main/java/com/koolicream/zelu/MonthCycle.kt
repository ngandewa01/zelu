package com.koolicream.zelu

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import java.util.Calendar
import java.util.GregorianCalendar

// What a "month" is in Zelu. By default the calendar month (1st to the last day). People who plan around their salary can
// start each month on their payday instead: a fixed date (the 25th), or a working day counted from the end of the month
// (the last, the 2nd last...) or from its start (the 1st, the 3rd...). Saturday can count as a working day.
//
// A payday month is named after the calendar month most of its days fall in: 27 Nov – 29 Dec is "Dec". Everything that
// asks for a month's dates goes through range(), so totals, lists, budgets and the Home chart all follow the same rule.
object MonthCycle {
    data class Rule(
        val payday: Boolean = false,   // false: calendar month
        val fixed: Boolean = false,    // true: same date every month; false: a working day
        val day: Int = 25,             // the date, for a fixed payday (shorter months use their last day)
        val fromEnd: Boolean = true,   // working day counted from the end of the month, or from its start
        val n: Int = 1,                // which working day: 1 = the last (or the first)
        val sat: Boolean = false,      // Saturday is a working day
    )

    private const val PREFS = "zelu_month"
    var rule by mutableStateOf(Rule())
        private set

    // Ranges are worked out often (every list, chart and total), so each one is kept per rule and month.
    private val cache = java.util.concurrent.ConcurrentHashMap<String, Pair<String, String>>()

    fun load(c: Context) {
        val s = c.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        rule = Rule(s.getBoolean("payday", false), s.getBoolean("fixed", false), s.getInt("day", 25).coerceIn(1, 31),
            s.getBoolean("fromEnd", true), s.getInt("n", 1).coerceIn(1, 10), s.getBoolean("sat", false))
        cache.clear(); startDay.clear()
    }

    fun save(c: Context, r: Rule) {
        startDay.clear()
        c.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .putBoolean("payday", r.payday).putBoolean("fixed", r.fixed).putInt("day", r.day)
            .putBoolean("fromEnd", r.fromEnd).putInt("n", r.n).putBoolean("sat", r.sat).apply()
        rule = r
        cache.clear()
    }

    private fun ymd(y: Int, m0: Int, d: Int) = "%04d-%02d-%02d".format(y, m0 + 1, d)

    // The payday of a calendar month under rule r. m0 is 0-based and may run past either end of the year.
    fun payday(r: Rule, y: Int, m0: Int): String {
        val c = GregorianCalendar(Dates.IST); c.clear(); c.set(y, m0, 1)
        val yy = c.get(Calendar.YEAR); val mm = c.get(Calendar.MONTH); val last = c.getActualMaximum(Calendar.DAY_OF_MONTH)
        if (r.fixed) return ymd(yy, mm, minOf(r.day, last))
        var count = 0
        for (d in if (r.fromEnd) (last downTo 1) else (1..last)) {
            c.set(Calendar.DAY_OF_MONTH, d)
            val w = c.get(Calendar.DAY_OF_WEEK)
            val working = w != Calendar.SUNDAY && (w != Calendar.SATURDAY || r.sat)
            if (working && ++count == r.n) return ymd(yy, mm, d)
        }
        return ymd(yy, mm, if (r.fromEnd) 1 else last)
    }

    private fun calendarRange(month: String) = "$month-01" to "$month-%02d".format(Dates.daysInMonth(month))

    private fun daysIn(p: Pair<String, String>, month: String): Int {
        val (ms, me) = calendarRange(month)
        val s = maxOf(p.first, ms); val e = minOf(p.second, me)
        return if (s > e) 0 else Dates.daysBetween(s, e) + 1
    }

    // The first and last day (yyyy-MM-dd, both included) of the month named [month] (yyyy-MM) under rule r.
    fun rangeFor(r: Rule, month: String): Pair<String, String> {
        if (!r.payday) return calendarRange(month)
        return cache.getOrPut("$r|$month") {
            val y = month.take(4).toInt(); val m0 = month.substring(5, 7).toInt() - 1
            val pPrev = payday(r, y, m0 - 1); val pThis = payday(r, y, m0); val pNext = payday(r, y, m0 + 1)
            val early = pPrev to Dates.shiftDays(pThis, -1)
            val late = pThis to Dates.shiftDays(pNext, -1)
            if (daysIn(early, month) >= daysIn(late, month)) early else late
        }
    }

    // The month (yyyy-MM) whose range holds [date] under rule r.
    fun monthOfFor(r: Rule, date: String): String {
        val m = date.take(7)
        if (!r.payday) return m
        for (cand in listOf(m, Dates.shiftMonth(m, 1), Dates.shiftMonth(m, -1))) {
            val (s, e) = rangeFor(r, cand)
            if (date in s..e) return cand
        }
        return m
    }

    fun range(month: String) = rangeFor(rule, month)
    /** The range of the month [by] months before or after the one that holds [date] (by -1 is last month). */
    fun shiftedRange(date: String, by: Int): Pair<String, String> = range(Dates.shiftMonth(monthOf(date), by))
    fun monthOf(date: String) = monthOfFor(rule, date)
    fun todayMonth(): String = monthOf(Dates.today())
    fun length(month: String): Int = if (!rule.payday) Dates.daysInMonth(month) else range(month).let { (epochDay(it.second) - epochDay(it.first)).toInt() + 1 }
    // Day 1 is the month's first day, whatever its date. Called once per payment when charts and lists are drawn, so it
    // only does integer arithmetic: the start of each month is worked out once and kept.
    private val startDay = java.util.concurrent.ConcurrentHashMap<String, Long>()
    private fun epochDay(d: String): Long {
        val y = d.substring(0, 4).toInt(); val m = d.substring(5, 7).toInt(); val dd = d.substring(8, 10).toInt()
        val yy = if (m <= 2) y - 1 else y
        val era = (if (yy >= 0) yy else yy - 399) / 400
        val yoe = yy - era * 400
        val doy = (153 * (if (m > 2) m - 3 else m + 9) + 2) / 5 + dd - 1
        val doe = yoe * 365 + yoe / 4 - yoe / 100 + doy
        return era.toLong() * 146097 + doe - 719468
    }
    fun dayIndex(month: String, date: String): Int {
        if (!rule.payday) return date.substring(8, 10).toInt()
        val key = "$rule|$month"
        val start = startDay.getOrPut(key) { epochDay(range(month).first) }
        return (epochDay(date) - start + 1).toInt()
    }
    fun dateAt(month: String, d: Int): String = Dates.shiftDays(range(month).first, d - 1)

    private fun ordinal(n: Int): String {
        val s = if (n % 100 in 11..13) "th" else when (n % 10) { 1 -> "st"; 2 -> "nd"; 3 -> "rd"; else -> "th" }
        return "$n$s"
    }

    // "Calendar month", "Payday, 25th", "Payday, 2nd last working day".
    fun describe(r: Rule = rule): String = when {
        !r.payday -> "Calendar month"
        r.fixed -> "Payday, " + ordinal(r.day)
        r.fromEnd -> "Payday, " + (if (r.n == 1) "last" else ordinal(r.n) + " last") + " working day"
        else -> "Payday, " + ordinal(r.n) + " working day"
    }

    fun ord(n: Int) = ordinal(n)

    // The first salary credit of each of the last few months, newest first.
    fun salaryDates(rows: List<Row>): List<String> =
        rows.filter { it.kind == Kind.INCOME && it.category.equals("Salary", ignoreCase = true) }
            .groupBy { it.date.take(7) }.values.map { g -> g.minOf { it.date } }.sortedDescending().take(3)

    // The rule that matches every recent salary date, if one does: a working day from the end, then from the start, then a
    // fixed date. Needs salary in at least two months.
    fun suggest(rows: List<Row>): Rule? {
        val pays = salaryDates(rows)
        if (pays.size < 2) return null
        fun fits(r: Rule) = pays.all { d -> payday(r, d.take(4).toInt(), d.substring(5, 7).toInt() - 1) == d }
        for (sat in listOf(false, true)) {
            for (n in 1..5) Rule(payday = true, fromEnd = true, n = n, sat = sat).let { if (fits(it)) return it }
            for (n in 1..8) Rule(payday = true, fromEnd = false, n = n, sat = sat).let { if (fits(it)) return it }
        }
        val days = pays.map { it.substring(8, 10).toInt() }.distinct()
        return if (days.size == 1) Rule(payday = true, fixed = true, day = days[0]) else null
    }
}
