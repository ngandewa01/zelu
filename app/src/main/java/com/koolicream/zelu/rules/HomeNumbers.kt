package com.koolicream.zelu.rules

import com.koolicream.zelu.Analytics
import com.koolicream.zelu.Dates
import com.koolicream.zelu.Kind
import com.koolicream.zelu.MonthCycle
import com.koolicream.zelu.Row

// What Home shows, worked out from the payments: the period's total, the chart's days or months, the safe-to-spend
// line, the pace line and the last payments. No screen code here, so it can be tested on its own.

/** The period picked on Home: "m" this month (stepped back with [off]), "lm" last month, "3" "6" "12" months, "all", "cus". */
data class Period(val kind: String = "m", val off: Int = 0, val from: String = "", val to: String = "")

private val MN = listOf("Jan", "Feb", "Mar", "Apr", "May", "Jun", "Jul", "Aug", "Sep", "Oct", "Nov", "Dec")
private val MFULL = listOf("January", "February", "March", "April", "May", "June", "July", "August", "September", "October", "November", "December")
private val WD = listOf("Sun", "Mon", "Tue", "Wed", "Thu", "Fri", "Sat")

/** "27 Nov", with the year when it isn't this one (the mock's fmtD). */
fun fmtD(d: String, today: String = Dates.today()): String =
    "${d.substring(8, 10).toInt()} ${MN[d.substring(5, 7).toInt() - 1]}" + if (d.take(4) != today.take(4)) " ${d.take(4)}" else ""

/** "Sat 26 Dec" (the mock's dayLabel). */
fun dayLabel(d: String): String = WD[(Dates.parse(d).get(java.util.Calendar.DAY_OF_WEEK) + 6) % 7] + " " + d.substring(8, 10).toInt() + " " + MN[d.substring(5, 7).toInt() - 1]

/** A payday month's name: "December", or "December 2025" when it isn't this year. */
fun monthName(month: String, today: String = Dates.today()): String =
    MFULL[month.substring(5, 7).toInt() - 1] + if (month.take(4) != today.take(4)) " ${month.take(4)}" else ""

/** One month on the chart, by day. Days before [from] are unknown (before the first payment), not zero. */
class DayView(
    val month: String?, val name: String, val start: String, val end: String, val days: List<Double>,
    val elapsed: Int, val from: Int, val plan: Double, val current: Boolean,
) {
    val len get() = days.size
    val spent get() = days.take(elapsed).sum()
    val range get() = fmtD(start) + " – " + fmtD(end)
    fun date(i: Int) = Dates.shiftDays(start, i)
}

/** One bar or point of a several-month chart. [part]: only some of its days are in the period. */
class Bucket(val label: String, val name: String, val total: Double, val current: Boolean, val part: Boolean)
class MonView(val buckets: List<Bucket>, val from: String, val to: String) {
    val total get() = buckets.sumOf { it.total }
    val range get() = fmtD(from) + " – " + fmtD(to)
}

/** The month maths for a day view (the mock's stats()). */
class MonthStats(v: DayView) {
    val spent = v.spent
    val left = v.plan - spent
    val toGo = v.len - v.elapsed
    val recent: Double = v.days.take(v.elapsed).let { d -> d.drop(maxOf(v.from, d.size - 7)).let { if (it.isEmpty()) 0.0 else it.average() } }
    val perDay: Double = if (toGo > 0) kotlin.math.floor(maxOf(0.0, left) / toGo) else 0.0
    val avg: Double = if (v.elapsed > 0) spent / v.elapsed else 0.0
    val planDay: Double = if (v.len > 0) v.plan / v.len else 0.0
}

class HomeNumbers(
    rows: List<Row>,
    private val plan: Double,
    private val excludeEmi: Boolean,
    private val today: String = Dates.today(),
) {
    /** What counts as spent on a day: spending less refunds tied to a purchase (as everywhere in Zelu). */
    private val byDay: Map<String, Double> = rows
        .filter { (it.kind == Kind.EXPENSE || Analytics.isPairedRefund(it)) && !(excludeEmi && it.category == "EMI") }
        .groupBy { it.date }.mapValues { Analytics.summarize(it.value).spent }
    /** The first day Zelu knows about. */
    val dataStart: String = byDay.keys.minOrNull() ?: today
    val thisMonth: String = MonthCycle.monthOf(today)
    private val firstMonth: String = MonthCycle.monthOf(dataStart)

    private fun spentOn(d: String) = byDay[d] ?: 0.0
    private fun spentBetween(a: String, b: String): Double {
        var s = 0.0; for ((d, v) in byDay) if (d in a..b) s += v; return s
    }

    fun dayView(month: String): DayView {
        val (a, b) = MonthCycle.range(month)
        val len = Dates.daysBetween(a, b) + 1
        val cur = month == thisMonth
        val elapsed = if (cur) (Dates.daysBetween(a, today) + 1).coerceIn(1, len) else len
        val days = (0 until len).map { spentOn(Dates.shiftDays(a, it)) }
        val from = if (dataStart > a) Dates.daysBetween(a, dataStart).coerceIn(0, len) else 0
        return DayView(month, monthName(month, today), a, b, days, elapsed, from, plan, cur)
    }

    private fun customDayView(f: String, t: String): DayView {
        val n = Dates.daysBetween(f, t) + 1
        val days = (0 until n).map { spentOn(Dates.shiftDays(f, it)) }
        val p = Math.round(plan * n / 30.4 / 100) * 100.0
        return DayView(null, fmtD(f, today) + " – " + fmtD(t, today), f, t, days, n, 0, p, false)
    }

    private fun bucketOf(month: String, from: String, to: String): Bucket {
        val (a, b) = MonthCycle.range(month)
        val x = maxOf(a, from); val y = minOf(b, to)
        val cur = month == thisMonth
        val label = MN[month.substring(5, 7).toInt() - 1] + if (month.take(4) != today.take(4)) " ’" + month.substring(2, 4) else ""
        val name = MN[month.substring(5, 7).toInt() - 1] + if (month.take(4) != today.take(4)) " " + month.take(4) else ""
        return Bucket(label, name, spentBetween(x, y), cur, !cur && (x > a || y < b))
    }

    private fun monView(months: List<String>, from: String, to: String) = MonView(months.map { bucketOf(it, from, to) }, from, to)

    /** The months from [first] to [last], oldest first. */
    private fun monthsBetween(first: String, last: String): List<String> {
        val out = ArrayList<String>(); var m = first; var g = 0
        while (m <= last && g++ < 600) { out.add(m); m = Dates.shiftMonth(m, 1) }
        return out
    }

    sealed class View { class Day(val v: DayView) : View(); class Mon(val v: MonView) : View() }

    /** What Home shows for [p]: one month by day, or several months by month (the mock's view()). */
    fun view(p: Period): View = when (p.kind) {
        "m" -> View.Day(dayView(Dates.shiftMonth(thisMonth, p.off)))
        "lm" -> View.Day(dayView(Dates.shiftMonth(thisMonth, -1 - p.off)))
        "cus" -> {
            val f = maxOf(p.from, dataStart); val t = minOf(p.to, today)
            if (Dates.daysBetween(f, t) + 1 <= 45) View.Day(customDayView(f, t))
            else View.Mon(monView(monthsBetween(MonthCycle.monthOf(f), MonthCycle.monthOf(t)), f, t))
        }
        else -> {
            val all = monthsBetween(firstMonth, thisMonth)
            val n = if (p.kind == "all") all.size else p.kind.toInt()
            val e = Dates.shiftMonth(thisMonth, -n * p.off)
            val s = maxOf(Dates.shiftMonth(e, -(n - 1)), firstMonth)
            val months = monthsBetween(s, e)
            View.Mon(monView(months, MonthCycle.range(months.first()).first, MonthCycle.range(months.last()).second))
        }
    }

    fun total(v: View): Double = when (v) { is View.Day -> v.v.spent; is View.Mon -> v.v.total }

    /** "Spent in December", "Spent in last 3 months", "Spent since you started" (the mock's perLabel()). */
    fun label(p: Period, v: View): String = when (p.kind) {
        "m", "lm" -> "Spent in " + (v as View.Day).v.name
        "all" -> "Spent since you started"
        "cus" -> "Spent " + fmtD(p.from.coerceAtLeast(dataStart), today) + " – " + fmtD(minOf(p.to, today), today)
        else -> if (p.off == 0) "Spent in last ${p.kind} months" else (v as View.Mon).v.buckets.let { b ->
            val a = b.first(); val z = b.last()
            if (a.name.takeLast(4).all { it.isDigit() } && a.name.takeLast(4) == z.name.takeLast(4)) "Spent " + a.name.take(3) + " – " + z.name.take(3) + " " + a.name.takeLast(4)
            else "Spent " + a.name + " – " + z.name
        }
    }

    /** The date range shown in the period sheet for each choice (the mock's perRangeOf()). */
    fun rangeOf(kind: String): String = when (kind) {
        "cus" -> "Pick dates"
        else -> when (val v = view(Period(kind))) { is View.Day -> v.v.range; is View.Mon -> v.v.range }
    }

    /** Whether the arrows can step back and forward from [p] (the mock's perNav()). */
    fun canStep(p: Period, back: Boolean): Boolean = when (p.kind) {
        "m" -> if (back) Dates.shiftMonth(thisMonth, p.off) > firstMonth else p.off < 0
        "lm" -> if (back) Dates.shiftMonth(thisMonth, -1 - p.off) > firstMonth else p.off > 0
        "all" -> false
        "cus" -> if (back) p.from > dataStart else p.to < today
        else -> if (back) Dates.shiftMonth(thisMonth, -p.kind.toInt() * (p.off + 1)) >= firstMonth else p.off > 0
    }

    fun step(p: Period, back: Boolean): Period = when (p.kind) {
        "m" -> p.copy(off = p.off + if (back) -1 else 1)
        "cus" -> {
            val span = Dates.daysBetween(p.from, p.to) + 1
            var f = Dates.shiftDays(p.from, if (back) -span else span); if (f < dataStart) f = dataStart
            var t = Dates.shiftDays(f, span - 1)
            if (t > today) { t = today; f = Dates.shiftDays(today, 1 - span).let { if (it < dataStart) dataStart else it } }
            p.copy(from = f, to = t)
        }
        else -> p.copy(off = p.off + if (back) 1 else -1)
    }

    /** A pace line for a closed month or a range (the mock's paceHTML / perPaceHTML), as (warn?, parts) or null. */
    fun paceLine(p: Period, v: View, sms: Boolean): Pace? = when (v) {
        is View.Day -> {
            val m = v.v
            if (m.current) null
            else if (!sms) MonthStats(m).let { st -> if (st.spent <= 0) null else Pace(false, listOf("From what you’ve added, about ", "#" + Math.round(st.spent / maxOf(1, m.elapsed - m.from)), " a day.")) }
            else MonthStats(m).let { st ->
                val diff = st.planDay - st.avg
                if (m.plan <= 0) Pace(false, listOf("You averaged ", "#" + Math.round(st.avg), " a day."))
                else Pace(false, listOf("You averaged ", "#" + Math.round(st.avg), " a day, ", "=" + Math.round(kotlin.math.abs(diff)), " a day " + (if (diff >= 0) "under" else "over") + " the plan’s pace."))
            }
        }
        is View.Mon -> {
            val full = v.v.buckets.filter { !it.current && !it.part }
            if (full.isNotEmpty()) Pace(false, listOf("About ", "#" + Math.round(full.sumOf { it.total } / full.size / 100) * 100, " a month on average."))
            else Pace(false, listOf("About ", "#" + Math.round(v.v.total / (Dates.daysBetween(v.v.from, v.v.to) + 1) / 10) * 10, " a day on average."))
        }
    }
}

/** A pace line: parts are plain text, "#123" a bold amount, "=123" a plain amount. */
class Pace(val warn: Boolean, val parts: List<String>)

/** Safe to spend a day until payday (the mock's safeCalc): plan left, minus bills due before payday, over the days left. */
class Safe(val left: Double, val bills: Double, val count: Int, val days: Int) {
    val rest get() = left - bills
    val perDay get() = kotlin.math.floor(maxOf(0.0, rest) / days)
}

fun safeToSpend(v: DayView, billsBeforePayday: List<Double>): Safe? {
    if (!v.current || v.plan <= 0) return null
    val st = MonthStats(v)
    return Safe(st.left, billsBeforePayday.sum(), billsBeforePayday.size, maxOf(1, st.toGo))
}
