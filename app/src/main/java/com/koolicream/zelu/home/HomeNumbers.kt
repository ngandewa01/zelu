package com.koolicream.zelu

import java.util.Calendar

// What Home shows, worked out from the payments: the period picked, its total, its chart and the line under it.
// Nothing here draws or reads storage, so all of it is unit tested (HomeNumbersTest).

/**
 * The period Home is on. [kind]: "m" one month, "3" "6" "12" that many months, "year" this year so far, "all" everything,
 * "cus" the dates [from]..[to]. [off] counts steps back in time by the period's own length.
 */
internal data class HomePeriod(val kind: String = "m", val off: Int = 0, val from: String = "", val to: String = "") {
    val isNow: Boolean get() = kind == "m" && off == 0
    fun encode() = "$kind|$off|$from|$to"
    companion object {
        fun decode(s: String): HomePeriod? = s.split("|").takeIf { it.size == 4 && it[0] in KINDS }?.let { HomePeriod(it[0], it[1].toIntOrNull() ?: 0, it[2], it[3]) }
        private val KINDS = setOf("m", "3", "6", "12", "year", "all", "cus")
    }
}

internal sealed interface HomeChart

/** One bar or point per day. Days before [from] are unknown (no bank SMS and nothing added yet), not zero. */
internal data class DayChart(val start: String, val length: Int, val days: List<Double>, val from: Int, val plan: Double, val running: Boolean) : HomeChart {
    val elapsed: Int get() = days.size
    val end: String get() = Dates.shiftDays(start, length - 1)
    val spent: Double get() = days.sum()
    val allowance: Double get() = if (plan > 0) plan / length else 0.0
    fun upTo(i: Int): Double = days.take(i + 1).sum()
    fun dateAt(i: Int): String = Dates.shiftDays(start, i)
}

internal data class MonthPoint(val label: String, val name: String, val total: Double, val running: Boolean, val part: Boolean)
internal data class MonthChart(val points: List<MonthPoint>, val plan: Double, val from: String, val to: String) : HomeChart

/** The quiet line under a past month's or a longer period's chart. */
internal sealed interface PaceNote {
    data class AgainstPlan(val average: Double, val difference: Double) : PaceNote   // difference > 0: under the plan's pace
    data class PerDay(val average: Double) : PaceNote
    data class PerMonth(val average: Double) : PaceNote
}

internal class HomeView(
    val title: String, val range: String, val total: Double, val chart: HomeChart, val pace: PaceNote?,
    val canPrev: Boolean, val canNext: Boolean, val prevLabel: String, val nextLabel: String,
    val pastMonth: String?,   // the month's name when Home is on one finished month
)

private val WEEKDAYS = arrayOf("Sun", "Mon", "Tue", "Wed", "Thu", "Fri", "Sat")

/** "19 Dec", with the year when it isn't this one. */
internal fun homeDate(d: String, today: String): String = dayMonth(d) + if (d.take(4) != today.take(4)) " " + d.take(4) else ""
/** "1 Oct – 31 Dec", and "29 Jan ’26 – 27 Jan ’27" when the two ends are in different years: with a year on one end only, a whole year read as one month. */
internal fun homeDates(from: String, to: String, today: String): String =
    if (from.take(4) == to.take(4)) homeDate(from, today) + " – " + homeDate(to, today)
    else listOf(from, to).joinToString(" – ") { dayMonth(it) + " ’" + it.substring(2, 4) }
/** "Sat 19 Dec". */
internal fun homeDay(d: String): String = WEEKDAYS[Dates.parse(d).get(Calendar.DAY_OF_WEEK) - 1] + " " + dayMonth(d)

/** Spending by day: payments, less refunds matched to a purchase on the day they came back. */
internal fun spendByDay(spendRows: List<Row>): Map<String, Double> {
    val m = HashMap<String, Double>()
    for (r in spendRows) if (r.kind == Kind.EXPENSE) m[r.date] = (m[r.date] ?: 0.0) + r.amount
        else if (Analytics.isPairedRefund(r)) m[r.date] = (m[r.date] ?: 0.0) - r.amount
    return m
}

private fun monthsApart(a: String, b: String): Int =
    (b.take(4).toInt() - a.take(4).toInt()) * 12 + b.substring(5, 7).toInt() - a.substring(5, 7).toInt()

/**
 * @param firstDay the first payment Zelu knows of, or null with none
 * @param knowsWholeMonth false without bank SMS: the days before the first payment are unknown, so the chart leaves them blank
 */
internal class HomeNumbers(private val byDay: Map<String, Double>, private val plan: Double, private val today: String,
                           private val firstDay: String?, private val knowsWholeMonth: Boolean) {
    val now: String = MonthCycle.monthOf(today)
    val first: String = firstDay?.let { MonthCycle.monthOf(it) }?.takeIf { it <= now } ?: now
    /** Only this month is known, so there is no other period to show. */
    val onlyThisMonth: Boolean get() = first == now
    private val monthsKnown = monthsApart(first, now) + 1
    private val dataStart = MonthCycle.range(first).first
    private val monthTotals: Map<String, Double> by lazy {
        val m = HashMap<String, Double>(); byDay.forEach { (d, v) -> val k = MonthCycle.monthOf(d); m[k] = (m[k] ?: 0.0) + v }; m
    }

    private fun between(a: String, b: String): List<Double> {
        val n = Dates.daysBetween(a, b) + 1
        return (0 until n.coerceAtLeast(0)).map { byDay[Dates.shiftDays(a, it)] ?: 0.0 }
    }

    private fun monthChart(month: String): DayChart {
        val (a, b) = MonthCycle.range(month)
        val running = month == now
        val days = between(a, if (running) today else b)
        val from = if (knowsWholeMonth || !running) 0 else {
            val f = firstDay?.takeIf { it <= today }
            if (f == null) days.size - 1 else Dates.daysBetween(a, f).coerceIn(0, days.size - 1)
        }
        return DayChart(a, MonthCycle.length(month), days, from, plan, running)
    }

    private fun yearTail(m: String) = if (m.take(4) != now.take(4)) " " + m.take(4) else ""
    private fun monthName(m: String) = Dates.monthLong(m) + yearTail(m)
    private fun shortName(m: String) = MONTH_ABBR[m.substring(5, 7).toInt() - 1] + yearTail(m)
    private fun point(m: String, total: Double = monthTotals[m] ?: 0.0, part: Boolean = false) =
        MonthPoint(MONTH_ABBR[m.substring(5, 7).toInt() - 1] + (if (m.take(4) != now.take(4)) " ’" + m.substring(2, 4) else ""), shortName(m), total, m == now, part && m != now)

    private fun monthsChart(a: String, b: String): MonthChart = (0..monthsApart(a, b)).map { Dates.shiftMonth(a, it) }
        .let { ms -> MonthChart(ms.map { point(it) }, plan, MonthCycle.range(a).first, MonthCycle.range(b).second) }

    private fun customChart(f: String, t: String): HomeChart {
        val n = Dates.daysBetween(f, t) + 1
        if (n <= 45) return DayChart(f, n, between(f, t), 0, if (plan > 0) Math.round(plan * n / 30.4 / 100) * 100.0 else 0.0, false)
        val a = MonthCycle.monthOf(f); val b = MonthCycle.monthOf(t)
        return MonthChart((0..monthsApart(a, b)).map { Dates.shiftMonth(a, it) }.map { m ->
            val (ms, me) = MonthCycle.range(m)
            val x = maxOf(ms, f); val y = minOf(me, t)
            point(m, byDay.entries.sumOf { (d, v) -> if (d in x..y) v else 0.0 }, x > ms || y < me)
        }, plan, f, t)
    }

    fun view(p: HomePeriod): HomeView {
        fun out(title: String, c: HomeChart, prev: Boolean, next: Boolean, pl: String, nl: String, past: String? = null): HomeView {
            val (total, a, b) = when (c) {
                is DayChart -> Triple(c.spent, c.start, c.end)
                is MonthChart -> Triple(c.points.sumOf { it.total }, c.from, c.to)
            }
            return HomeView(title, homeDates(a, b, today), total, c, if (p.isNow) null else pace(c, total), prev, next, pl, nl, past)
        }
        return when (p.kind) {
            "m" -> {
                val m = Dates.shiftMonth(now, -p.off)
                out("Spent in " + monthName(m), monthChart(m), m > first, p.off > 0, if (m > first) "Previous month" else "No earlier months yet", "Next month",
                    if (p.off > 0) monthName(m) else null)
            }
            "year" -> out("Spent in " + now.take(4), monthsChart(now.take(4) + "-01", now), false, false, "No earlier dates", "No later dates")
            "all" -> out("Spent since you started", monthsChart(first, now), false, false, "No earlier dates", "No later dates")
            "cus" -> {
                val f = p.from; val t = p.to; val span = Dates.daysBetween(f, t) + 1
                out("Spent " + homeDates(f, t, today), customChart(f, t), f > dataStart, t < today, "Previous " + plural(span, "day", "days"), "Next " + plural(span, "day", "days"))
            }
            else -> {
                val n = p.kind.toInt()
                val end = Dates.shiftMonth(now, -n * p.off)
                val start = maxOf(Dates.shiftMonth(end, -(n - 1)), first)
                val title = if (p.off == 0) "Spent in last $n months"
                    else if (start.take(4) == end.take(4) && start.take(4) != now.take(4)) "Spent " + shortName(start).substringBefore(' ') + " – " + shortName(end)
                    else "Spent " + shortName(start) + " – " + shortName(end)
                out(title, monthsChart(start, end), start > first, p.off > 0, "Previous $n months", "Next $n months")
            }
        }
    }

    private fun pace(c: HomeChart, total: Double): PaceNote? = when (c) {
        is DayChart -> if (total <= 0) null else (Math.round(total / c.elapsed)).toDouble().let { avg ->
            if (c.plan > 0) PaceNote.AgainstPlan(avg, Math.round(c.plan / c.length) - avg) else PaceNote.PerDay(avg) }
        is MonthChart -> c.points.filter { !it.running && !it.part }.let { full ->
            if (total <= 0) null
            else if (full.isNotEmpty()) PaceNote.PerMonth(Math.round(full.sumOf { it.total } / full.size / 100) * 100.0)
            else PaceNote.PerDay(Math.round(total / (Dates.daysBetween(c.from, minOf(c.to, today)) + 1) / 10) * 10.0)
        }
    }

    /** The period one step back ([dir] -1) or forward (+1). */
    fun step(p: HomePeriod, dir: Int): HomePeriod {
        if (p.kind != "cus") return p.copy(off = (p.off - dir).coerceAtLeast(0))
        val span = Dates.daysBetween(p.from, p.to) + 1
        var f = maxOf(Dates.shiftDays(p.from, dir * span), dataStart)
        var t = Dates.shiftDays(f, span - 1)
        if (t > today) { t = today; f = maxOf(Dates.shiftDays(today, 1 - span), dataStart) }
        return p.copy(from = f, to = t)
    }

    /** The dates a row of the period sheet stands for. */
    fun rangeOf(p: HomePeriod): String = view(p).range

    val earliest: String get() = dataStart

    /** What is wrong with the dates typed in, or null when they can be shown. */
    fun customError(f: String, t: String): String? = when {
        f.isBlank() || t.isBlank() -> "Pick both dates."
        f > t -> "The From date needs to come before the To date."
        t < dataStart || f > today -> "Zelu has payments from " + homeDate(dataStart, today) + " to " + homeDate(today, today) + "."
        else -> null
    }
    fun custom(f: String, t: String) = HomePeriod("cus", 0, maxOf(f, dataStart), minOf(t, today))
}

// ---- Recent ----

/** A line of the Recent card: a payment, a day's name, or a gap of two hours or more on the same day. */
internal sealed interface RecentLine {
    data class Pay(val row: Row, val time: String) : RecentLine
    data class Day(val label: String) : RecentLine
    data class Quiet(val hours: Int) : RecentLine
}

/** The last [max] payments and money received, newest first, with the day named whenever it isn't today's. */
internal fun recentLines(rows: List<Row>, today: String, max: Int = 3): List<RecentLine> {
    val out = ArrayList<RecentLine>()
    var last: Row? = null
    for (r in rows.take(max)) {
        val p = last
        if ((p?.date ?: today) != r.date) out += RecentLine.Day(if (r.date == Dates.shiftDays(today, -1)) "Yesterday" else dayMonth(r.date))
        else if (p != null) {
            val a = TxnTime.secondsOf(p); val b = TxnTime.secondsOf(r)
            if (a >= 0 && b >= 0 && a - b >= 7200) out += RecentLine.Quiet((a - b) / 3600)
        }
        out += RecentLine.Pay(r, TxnTime.label(r)); last = r
    }
    return out
}

internal fun isRecentKind(r: Row) = r.kind == Kind.EXPENSE || r.kind == Kind.INCOME || r.kind == Kind.REFUND

/** Two letters for a name's tile, letters only: "Apollo Pharmacy" is AP. */
internal fun tileLetters(name: String): String =
    name.replace(Regex("[^\\p{L} ]"), " ").trim().split(Regex("\\s+")).filter { it.isNotEmpty() }.take(2).joinToString("") { it.take(1).uppercase() }.ifEmpty { "?" }

/** The short form the chart uses: "₹60K", "₹1.5K", "₹1.25L". */
internal fun chartMoney(v: Double): String {
    val n = Math.round(v).toDouble()
    fun trim(s: String) = if (s.contains('.')) s.trimEnd('0').trimEnd('.') else s
    return when {
        n >= 100_000 -> "₹" + trim(String.format(java.util.Locale.US, if (n >= 1_000_000) "%.1f" else "%.2f", n / 100_000)) + "L"
        n >= 1_000 -> "₹" + trim(String.format(java.util.Locale.US, "%.1f", n / 1_000)) + "K"
        else -> "₹" + n.toLong()
    }
}
