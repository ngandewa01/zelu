package com.koolicream.zelu

import kotlin.math.abs
import kotlin.math.max

/*
 * What the Insights screen shows, worked out from the saved payments. No drawing, no storage and no clock in here: the
 * screen passes the payments that count as spending (spendRowsOf), the period and today's date, so every rule is tested.
 * Dates are "2026-12-20"; a month is a [Span] because a month can start on payday.
 */

/** A run of days, both ends included. [month] is its name ("2026-12") when it is one month. */
internal data class Span(val from: String, val to: String, val month: String? = null) {
    operator fun contains(date: String) = date in from..to
}

internal object InsightsData {
    /** A category moves the list only from ₹300, or 12% of its usual when that is more (from the mock). */
    private const val MOVED_LEAST = 300.0
    private const val MOVED_SHARE = 0.12
    const val UNNAMED = "Unknown"

    /** What one payment adds to Spent, as Analytics.summarize counts it: a refund tied to a purchase takes its amount off. */
    fun counted(r: Row): Double = when {
        r.kind == Kind.EXPENSE -> r.amount
        Analytics.isPairedRefund(r) -> -r.amount
        else -> 0.0
    }

    // ---- The map ----

    class Shop(val name: String, val spent: Double, val payments: Int)

    class Cat(val name: String, val spent: Double, val payments: Int, val share: Double, val shops: List<Shop>,
              /** What it usually is, and null when there is nothing to compare with. */
              val usual: Double?) {
        val change: Double get() = if (usual == null) 0.0 else spent - usual
        val moved: Boolean get() = usual != null && abs(change) >= max(MOVED_LEAST, usual * MOVED_SHARE)
        /** The change as it is written, to the nearest ₹10. */
        val changeShown: Double get() = Math.round(abs(change) / 10) * 10.0
    }

    class Spending(val total: Double, val cats: List<Cat>, val unnamed: Double, val unnamedPayments: Int, val payments: Int) {
        /** The category that went up most: the ring on the map and the first row of "Moved most". */
        val riser: Cat? get() = cats.filter { it.moved && it.change > 0 }.maxByOrNull { it.change }
        val faller: Cat? get() = cats.filter { it.moved && it.change < 0 }.minByOrNull { it.change }
    }

    /** The period's categories, biggest first; payments nothing could name are kept apart. [usual] is from [usualFor]. */
    fun spending(rows: List<Row>, span: Span, usual: Map<String, Double>?): Spending {
        val inSpan = rows.filter { it.date in span && counted(it) != 0.0 }
        val total = inSpan.sumOf { counted(it) }
        val (unnamed, named) = inSpan.partition { it.category == UNNAMED }
        val cats = named.groupBy { it.category }.map { (c, l) ->
            val shops = l.groupBy { shopOf(it) }.map { (n, s) -> Shop(n, s.sumOf(::counted), s.count { it.kind == Kind.EXPENSE }) }
                .filter { it.spent > 0.5 }.sortedByDescending { it.spent }
            val spent = l.sumOf(::counted)
            Cat(c, spent, l.count { it.kind == Kind.EXPENSE }, if (total > 0) spent / total else 0.0, shops, usual?.let { it[c] ?: 0.0 })
        }.filter { it.spent > 0.5 }.sortedByDescending { it.spent }
        return Spending(total, cats, max(0.0, unnamed.sumOf(::counted)), unnamed.count { it.kind == Kind.EXPENSE }, inSpan.count { it.kind == Kind.EXPENSE })
    }

    /** The name a shop's own page opens with (Page.Payee uses the same). */
    fun shopOf(r: Row): String = r.counterparty?.takeIf { it.isNotBlank() } ?: r.category

    /** "22%", "<1%". */
    fun percent(share: Double): String { val v = Math.round(share * 100); return if (v < 1 && share > 0) "<1%" else "$v%" }

    /** A category opened on the map shows its six biggest shops; the rest share one tile. */
    fun shopTiles(cat: Cat): Pair<List<Shop>, List<Shop>> = cat.shops.take(6) to cat.shops.drop(6)

    // ---- Usual ----

    /**
     * What each category usually is by this point of the month: the average of up to three months before [months]' last,
     * over the same number of days while that month still runs. [months] is every month up to the one shown, oldest first.
     * A month counts only when payments go back to its start, so a half-recorded first month never makes the next look
     * like a jump. Null when no month can be compared.
     */
    fun usualFor(rows: List<Row>, months: List<Span>, today: String): Map<String, Double>? {
        val shown = months.lastOrNull() ?: return null
        val start = rows.minOfOrNull { it.date } ?: return null
        val days = if (today in shown) Dates.daysBetween(shown.from, today) else null
        val before = months.dropLast(1).filter { covered(it, start) }.takeLast(3)
        if (before.isEmpty()) return null
        val sum = HashMap<String, Double>()
        before.forEach { m ->
            val to = if (days == null) m.to else minOf(m.to, Dates.shiftDays(m.from, days))
            totals(rows, Span(m.from, to)).forEach { (c, v) -> sum[c] = (sum[c] ?: 0.0) + v }
        }
        return sum.mapValues { it.value / before.size }
    }

    /**
     * For several months at once: the same number of months just before them. While the last month runs, the last of the
     * earlier ones is cut at the same day. Null when payments don't go back that far. Also gives the days compared with,
     * for "vs Jul – Sep".
     */
    fun beforeFor(rows: List<Row>, shown: List<Span>, earlier: List<Span>, today: String): Pair<Map<String, Double>, Span>? {
        if (shown.isEmpty() || earlier.size != shown.size) return null
        val start = rows.minOfOrNull { it.date } ?: return null
        if (!covered(earlier.first(), start)) return null
        val last = earlier.last()
        val to = if (today in shown.last()) minOf(last.to, Dates.shiftDays(last.from, Dates.daysBetween(shown.last().from, today))) else last.to
        val span = Span(earlier.first().from, to)
        return totals(rows, span) to span
    }

    /** Payments go back to the start of this month, give or take a quiet week. */
    private fun covered(m: Span, firstPayment: String) = firstPayment <= Dates.shiftDays(m.from, 6)

    fun totals(rows: List<Row>, span: Span): Map<String, Double> {
        val m = HashMap<String, Double>()
        for (r in rows) if (r.date in span && r.category != UNNAMED) { val v = counted(r); if (v != 0.0) m[r.category] = (m[r.category] ?: 0.0) + v }
        return m
    }

    // ---- Six months of one category ----

    class Bar(val month: Span, val spent: Double, val current: Boolean, /** Where the running month is heading; else what was spent. */ val heading: Double)
    class Trend(val bars: List<Bar>, val usual: Double) {
        val peak: Bar get() = bars.maxBy { it.spent }
        val current: Bar? get() = bars.lastOrNull()?.takeIf { it.current }
        /** The top of the chart: the tallest bar, or the usual line, with a little air. */
        val top: Double get() = max(max(bars.maxOf { it.heading }, usual), 1.0) * 1.06
    }

    /** [months]: the six months to draw, oldest first. Null when only one of them has payments, so there is no trend yet. */
    fun trend(rows: List<Row>, category: String, months: List<Span>, today: String): Trend? {
        val start = rows.minOfOrNull { it.date } ?: return null
        if (months.count { it.to >= start && it.from <= today } < 2) return null
        val own = rows.filter { it.category == category }
        val bars = months.map { m ->
            val v = max(0.0, own.sumOf { if (it.date in m) counted(it) else 0.0 }); val now = today in m
            val gone = Dates.daysBetween(m.from, today) + 1; val len = Dates.daysBetween(m.from, m.to) + 1
            Bar(m, v, now, if (now) v / gone * len else v)
        }
        val past = bars.filter { !it.current && it.month.to >= start }
        return Trend(bars, if (past.isEmpty()) 0.0 else past.sumOf { it.spent } / past.size)
    }

    // ---- The calendar ----

    fun byDay(rows: List<Row>, span: Span): Map<String, Double> {
        val m = HashMap<String, Double>()
        for (r in rows) if (r.date in span) { val v = counted(r); if (v != 0.0) m[r.date] = (m[r.date] ?: 0.0) + v }
        return m.filterValues { it > 0.0 }
    }

    /** What was spent on one day, the newest first: the same payments its amount is made of, a refund that took some of it off included. */
    fun onDay(rows: List<Row>, date: String): List<Row> = rows.filter { it.date == date && counted(it) != 0.0 }.newestFirst()

    /** The three limits between the four shades: a quarter of the days that had spending falls in each. */
    fun shades(amounts: Collection<Double>): DoubleArray {
        val a = amounts.filter { it > 0 }.sorted()
        if (a.isEmpty()) return doubleArrayOf(1.0, 1.0, 1.0)
        fun at(f: Double) = a[minOf(a.size - 1, (a.size * f).toInt())]
        return doubleArrayOf(at(.25), at(.5), at(.75))
    }

    /** 0 for nothing spent, then 1 (quiet) to 4 (the dearest quarter). */
    fun shade(v: Double, q: DoubleArray): Int = when { v <= 0 -> 0; v <= q[0] -> 1; v <= q[1] -> 2; v <= q[2] -> 3; else -> 4 }

    /** One box of the desk calendar. [date] is null for the empty boxes before the first day and after the last. */
    class Day(val date: String?, val spent: Double, val payments: Int, val shade: Int, val future: Boolean, val today: Boolean) {
        val number: String get() = date?.substring(8)?.toInt()?.toString() ?: ""
    }

    /** Whole weeks from Monday to Sunday that hold every day of [span], a payday month's days included. */
    fun calendar(rows: List<Row>, span: Span, today: String): List<Day> {
        val spent = byDay(rows, span); val q = shades(spent.values)
        val count = rows.filter { it.kind == Kind.EXPENSE && it.date in span }.groupingBy { it.date }.eachCount()
        val first = weekStart(span.from); val last = Dates.shiftDays(weekStart(span.to), 6)
        return (0..Dates.daysBetween(first, last)).map { i ->
            val d = Dates.shiftDays(first, i)
            if (d !in span) Day(null, 0.0, 0, 0, false, false)
            else { val v = spent[d] ?: 0.0; val fut = d > today; Day(d, v, count[d] ?: 0, if (fut) 0 else shade(v, q), fut, d == today) }
        }
    }

    /** A longer period: one row of days per month, all months on one set of shades. Newest first. */
    fun monthRows(rows: List<Row>, months: List<Span>, today: String): List<Pair<Span, List<Day>>> {
        val spent = months.associateWith { byDay(rows, it) }; val q = shades(spent.values.flatMap { it.values })
        return months.reversed().map { m ->
            m to (0..Dates.daysBetween(m.from, m.to)).map { i ->
                val d = Dates.shiftDays(m.from, i); val v = spent.getValue(m)[d] ?: 0.0
                Day(d, v, 0, if (d > today) 0 else shade(v, q), d > today, d == today)
            }
        }
    }

    // ---- Events ----

    class Event(val name: String, val from: String, val to: String, val spent: Double, val payments: Int, /** The category most of its payments are in. */ val mostOn: String = "", val rows: List<Row> = emptyList()) {
        val days: Int get() = Dates.daysBetween(from, to) + 1
        /** "18–19 Dec", "28 Nov – 3 Dec", "18 Dec". */
        val dates: String get() = when {
            from == to -> dayMonth(from)
            from.take(7) == to.take(7) -> "${from.substring(8).toInt()}–${dayMonth(to)}"
            else -> dayMonth(from) + " – " + dayMonth(to)
        }
    }

    /**
     * What an event cost, as its own page says: money out less money back, leaving out payments that count nowhere and
     * other people's shares of a split (those are lent, not spent).
     */
    fun eventSpent(rows: List<Row>): Double = rows.filter { eventCounts(it) }
        .sumOf { if (it.direction == Dir.DEBIT) it.amount else -it.amount }.coerceAtLeast(0.0)
    private fun eventCounts(r: Row) = r.kind != Kind.IGNORE && !(r.kind == Kind.LENT && r.id.contains('#'))

    /** Every event that has begun, with its whole cost, the newest first. [eventOf] names a payment's event, if it has one. */
    fun events(rows: List<Row>, today: String, eventOf: (Row) -> String?): List<Event> =
        rows.mapNotNull { r -> eventOf(r)?.let { it to r } }.groupBy({ it.first }, { it.second })
            .map { (n, l) -> Event(n, l.minOf { it.date }, l.maxOf { it.date }, eventSpent(l), l.count { eventCounts(it) && it.direction == Dir.DEBIT },
                l.filter { eventCounts(it) && it.direction == Dir.DEBIT }.groupBy { it.category }.maxWithOrNull(compareBy({ g -> g.value.size }, { g -> g.value.sumOf { it.amount } }))?.key ?: "", l.filter { eventCounts(it) }.newestFirst()) }
            .filter { it.from <= today && it.payments > 0 }.sortedByDescending { it.from }

    /** The events that touch the period, the dearest first. */
    fun eventsIn(all: List<Event>, span: Span): List<Event> = all.filter { it.to >= span.from && it.from <= span.to }.sortedByDescending { it.spent }
}
