package com.koolicream.zelu

import java.util.Calendar
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.pow
import kotlin.math.sqrt

/**
 * The month-end estimate on Home: spent so far, bills and regular payments still to come, everyday spending for the
 * days left (a normal day, nudged by weekday); big one-offs are shown apart as a risk. It replays itself on past months to say how
 * far off it usually is, and takes its range from those misses once there are enough of them.
 */
object Forecast {
    private val FIXED = setOf("EMI", "Rent", "Investment")

    /** A regular payment not yet paid this month: who, the date it usually comes, and its usual amount. */
    data class Come(val name: String, val date: String, val amount: Double)

    /** One weekday among the days left: how many there are and a usual day's amount. */
    data class Day(val weekday: Int, val count: Int, val usual: Double)

    data class Result(
        val come: List<Come>,
        val todayPart: Double,
        val days: List<Day>,
        val everyday: Double,
        val estimate: Double,
        val low: Double,
        val high: Double,
        val rough: Boolean,
        val historyDays: Int,
        /** Past months replayed with the same days left, oldest first. */
        val checks: List<Check>,
        val normalDay: Double,
        val weekdayLift: Map<Int, Double>,
        /** Big one-offs: how many of [oneOffOf] past months had one, and a typical month's one-offs. */
        val oneOffMonths: Int,
        val oneOffOf: Int,
        val oneOffTypical: Double,
        /** Those very big payments, newest first. */
        val oneOffRows: List<Row> = emptyList(),
    ) {
        val misses get() = checks.map { it.month to it.miss }
        val comeTotal get() = come.sumOf { it.amount }
        /** "usually within 5%": the middle miss, rounded up to a whole percent. Null until 3 months are replayed. */
        val within: Int? get() = if (misses.size < 3) null else kotlin.math.ceil(median(misses.map { it.second }) * 100).toInt().coerceAtLeast(1)
    }

    /** One past month replayed: the everyday guess, what everyday spending really was, and its biggest payments. */
    data class Check(val month: String, val days: Int, val guess: Double, val actual: Double, val top: List<Row>) {
        val miss get() = max(actual, guess).let { if (it > 0) abs(actual - guess) / it else 0.0 }
    }

    private class Model(
        val normal: Double, val lift: Map<Int, Double>, val sigma: Double, val nEff: Double,
        val cap: Double, val afterHour: DoubleArray, val historyDays: Int,
    )

    private fun everyday(r: Row, regular: Set<String>) =
        r.kind == Kind.EXPENSE && r.category !in FIXED && (r.counterparty?.let { it !in regular } ?: true)

    private fun median(v: List<Double>): Double {
        if (v.isEmpty()) return 0.0
        val s = v.sorted(); val n = s.size
        return if (n % 2 == 1) s[n / 2] else (s[n / 2 - 1] + s[n / 2]) / 2
    }

    private fun quantile(v: List<Double>, q: Double): Double {
        if (v.isEmpty()) return 0.0
        val s = v.sorted(); val p = q * (s.size - 1); val i = p.toInt(); val f = p - i
        return if (i + 1 < s.size) s[i] + f * (s[i + 1] - s[i]) else s[i]
    }

    private fun weekday(d: String) = Dates.parse(d).get(Calendar.DAY_OF_WEEK)

    /**
     * A normal day and its weekday nudges, from everyday spending on the days before [asOf] (not counting [asOf]).
     * Null when there is no history at all.
     */
    private fun model(rows: List<Row>, regular: Set<String>, asOf: String, first: String): Model? {
        val start = maxOf(first, Dates.shiftDays(asOf, -56))
        if (start >= asOf) return null
        val byDay = HashMap<String, Double>()
        val hourAmt = DoubleArray(24)
        val start90 = maxOf(first, Dates.shiftDays(asOf, -90))
        rows.forEach { r ->
            if (r.date >= start90 && r.date < asOf && everyday(r, regular)) {
                byDay[r.date] = (byDay[r.date] ?: 0.0) + r.amount
                if (r.date >= start) TxnTime.secondsOf(r).takeIf { it >= 0 }?.let { hourAmt[(it / 3600).coerceIn(0, 23)] += r.amount }
            }
        }
        val days = ArrayList<String>()
        var d = start
        while (d < asOf) { days.add(d); d = Dates.shiftDays(d, 1) }
        val x = days.map { byDay[it] ?: 0.0 }
        // A very big day is capped at 3 times a usual spending day (days with no spending left out of "usual"), so a
        // month with a few huge payments doesn't make every day look expensive.
        val med = median(x.filter { it > 0 })
        val cap = if (med > 0) 3 * med else Double.MAX_VALUE
        val capped = x.map { minOf(it, cap) }
        // Recent weeks count more: a day's weight halves every 21 days.
        val w = days.map { 0.5.pow((Dates.daysBetween(it, asOf) - 1) / 21.0) }
        val sw = w.sum(); val sw2 = w.sumOf { it * it }
        val normal = capped.indices.sumOf { w[it] * capped[it] } / sw
        val sigma = sqrt(capped.indices.sumOf { w[it] * (capped[it] - normal).pow(2) } / sw)
        // Weekday nudges, pulled towards 1 when there are few of that weekday, then scaled so a week is still 7 days.
        val lift = HashMap<Int, Double>()
        for (wd in Calendar.SUNDAY..Calendar.SATURDAY) {
            val idx = days.indices.filter { weekday(days[it]) == wd }
            val n = idx.size
            val raw = if (n == 0 || normal <= 0) 1.0 else idx.sumOf { w[it] * capped[it] } / idx.sumOf { w[it] } / normal
            lift[wd] = if (days.size < 14) 1.0 else ((n * raw + 4.0) / (n + 4.0)).coerceIn(0.6, 1.6)
        }
        val total = lift.values.sum()
        lift.keys.toList().forEach { lift[it] = lift.getValue(it) * 7 / total }
        // The share of a day's spending that usually comes after each hour.
        val hourTotal = hourAmt.sum()
        val after = DoubleArray(25) { h -> if (hourTotal <= 0) (24 - h) / 24.0 else (h until 24).sumOf { hourAmt[it] } / hourTotal }
        return Model(normal, lift, sigma, sw * sw / sw2, cap, after, days.size)
    }

    private fun dayOfMonth(d: String) = d.substring(8, 10).toInt()

    /**
     * Payees paid about the same day every month (3 of the last 4 months, amounts within 20%), or the same time each
     * year (last year and the year before), that aren't paid yet this month and fall due before [end].
     */
    private fun regular(rows: List<Row>, asOf: String, cycleStart: String, end: String): Pair<List<Come>, Set<String>> {
        val names = HashSet<String>()
        val come = ArrayList<Come>()
        val byPayee = rows.filter { it.kind == Kind.EXPENSE && it.category !in FIXED && !it.counterparty.isNullOrBlank() && it.date < asOf }
            .groupBy { it.counterparty!! }
        byPayee.forEach { (payee, ps) ->
            // Monthly: one payment in at least 3 of the last four 30-day windows, never more than 2 in one.
            val windows = (1..4).map { i -> ps.filter { it.date >= Dates.shiftDays(asOf, -30 * i) && it.date < Dates.shiftDays(asOf, -30 * (i - 1)) } }
            val hit = windows.filter { it.isNotEmpty() }
            if (hit.size >= 3 && windows.all { it.size <= 2 }) {
                val last = hit.map { w -> w.maxBy { it.date } }
                val amts = last.map { it.amount }
                val mid = median(amts)
                val dom = dayOfMonth(last.first().date)
                val sameDay = last.all { val dd = abs(dayOfMonth(it.date) - dom); minOf(dd, 30 - dd) <= 4 }
                if (mid > 0 && amts.all { abs(it - mid) <= mid * 0.2 } && sameDay) {
                    names.add(payee)
                    val paidThisMonth = ps.any { it.date >= cycleStart }
                    var d = maxOf(cycleStart, Dates.shiftDays(asOf, -7))
                    var due: String? = null
                    while (d <= end) {
                        if (dayOfMonth(d) == minOf(dom, Dates.daysInMonth(d.take(7)))) { due = d; break }
                        d = Dates.shiftDays(d, 1)
                    }
                    if (!paidThisMonth && due != null) come.add(Come(payee, maxOf(due, asOf), mid))
                    return@forEach
                }
            }
            // Yearly: paid within 15 days of this time last year and the year before, and not in between.
            val tail = Dates.shiftDays(end, -365)
            val lastYear = ps.filter { it.date > Dates.shiftDays(asOf, -380) && it.date <= Dates.shiftDays(tail, 15) }
            val yearBefore = ps.filter { it.date > Dates.shiftDays(asOf, -745) && it.date <= Dates.shiftDays(tail, -350) }
            val between = ps.count { it.date > Dates.shiftDays(asOf, -335) }
            if (lastYear.size == 1 && yearBefore.size == 1 && between == 0) {
                val a = lastYear[0].amount; val b = yearBefore[0].amount
                if (abs(a - b) <= max(a, b) * 0.3) {
                    names.add(payee)
                    come.add(Come(payee, maxOf(asOf, Dates.shiftDays(lastYear[0].date, 365)).let { minOf(it, end) }, a))
                }
            }
        }
        return come.sortedBy { it.date } to names
    }

    /**
     * Payees with a big payment (more than 3 usual days) in at least 3 of the last 6 months, at amounts within 25% of
     * each other: those not paid yet this month are still to come, on their usual day.
     */
    private fun bigRepeats(rows: List<Row>, known: Set<String>, today: String, month: String, first: String): Pair<List<Come>, Set<String>> {
        val m = model(rows, known, today, first) ?: return emptyList<Come>() to emptySet()
        val (cs, ce) = MonthCycle.range(month)
        val months = (1..6).map { MonthCycle.range(Dates.shiftMonth(month, -it)) }
        val big = rows.filter { everyday(it, known) && it.amount > m.cap && !it.counterparty.isNullOrBlank() }.groupBy { it.counterparty!! }
        val come = ArrayList<Come>(); val names = HashSet<String>()
        big.forEach { (payee, ps) ->
            val per = months.mapNotNull { (a, b) -> ps.filter { it.date in a..b }.maxByOrNull { it.paise } }
            if (per.size < 3) return@forEach
            val mid = median(per.map { it.amount })
            if (per.any { abs(it.amount - mid) > mid * 0.25 }) return@forEach
            names.add(payee)
            if (ps.any { it.date in cs..today }) return@forEach
            val dom = median(per.map { dayOfMonth(it.date).toDouble() }).toInt()
            var d = cs; var due = ce
            while (d <= ce) { if (dayOfMonth(d) == minOf(dom, Dates.daysInMonth(d.take(7)))) { due = d; break }; d = Dates.shiftDays(d, 1) }
            come.add(Come(payee, maxOf(due, today), mid))
        }
        return come to names
    }

    /** Everyday spending for [daysLeft] whole days after [asOf], and the weekday breakdown. */
    private fun ahead(m: Model, asOf: String, end: String): Pair<List<Day>, Double> {
        val counts = HashMap<Int, Int>()
        var d = Dates.shiftDays(asOf, 1)
        while (d <= end) { weekday(d).let { counts[it] = (counts[it] ?: 0) + 1 }; d = Dates.shiftDays(d, 1) }
        val order = listOf(Calendar.MONDAY, Calendar.TUESDAY, Calendar.WEDNESDAY, Calendar.THURSDAY, Calendar.FRIDAY, Calendar.SATURDAY, Calendar.SUNDAY)
        val days = order.mapNotNull { wd -> counts[wd]?.let { Day(wd, it, m.normal * (m.lift[wd] ?: 1.0)) } }
        return days to days.sumOf { it.count * it.usual }
    }

    /**
     * The estimate for [month] as of [today] at [hour]. [rows] are already narrowed to the account shown; [spent] is
     * what the hero shows as spent; [bills] is unpaid reminders due this month; [billNames] keeps a reminder's payee
     * from being counted again as a regular payment.
     */
    fun estimate(rows: List<Row>, month: String, today: String, hour: Int, spent: Double, bills: Double, billNames: List<String>,
                 plan: List<FixedItem> = emptyList(), planPaid: Set<String> = emptySet()): Result? {
        val first = rows.filter { it.kind == Kind.EXPENSE }.minOfOrNull { it.date } ?: return null
        val (cycleStart, end) = MonthCycle.range(month)
        val (come0, found) = regular(rows, today, cycleStart, end)
        // The Fixed plan comes first: each item due in this month and not paid yet (by you or a payment to its payee).
        val planCome = plan.mapNotNull { i ->
            var d = cycleStart; var due: String? = null
            while (d <= end) { if (dayOfMonth(d) == minOf(i.day.coerceAtLeast(1), Dates.daysInMonth(d.take(7)))) { due = d; break }; d = Dates.shiftDays(d, 1) }
            due?.takeIf { FixedPlan.dueIn(i, it.take(7)) && !FixedPlan.isPaid(i, it.take(7), rows, planPaid) }?.let { Come(i.name, maxOf(it, today), i.amount) }
        }
        val planKeys = plan.map { it.payee.lowercase() }.filter { it.isNotBlank() }
        fun planned(name: String) = name.lowercase().let { n -> planKeys.any { n.contains(it) || it.contains(n) } }
        // Payees in the plan never count as daily spending or as one-offs.
        val regularNames = found + rows.mapNotNull { it.counterparty }.filter { planned(it) }.toSet()
        // Big payments to the same payee in 3 or more of the last 6 months are a repeating bill (a home loan EMI that
        // isn't marked as EMI), not a one-off: counted as still to come when not paid yet this month.
        val bigRepeat = bigRepeats(rows, regularNames, today, month, first)
        val billKeys = billNames.map { it.lowercase() }
        val come = (planCome + (come0 + bigRepeat.first).filter { c -> !planned(c.name) &&
            billKeys.none { k -> k.isNotBlank() && (c.name.lowercase().contains(k) || k.contains(c.name.lowercase())) } }).sortedBy { it.date }
        val allRegular = regularNames + bigRepeat.second
        val m = model(rows, allRegular, today, first) ?: return null
        val (days, dayTotal) = ahead(m, today, end)
        val todayPart = m.normal * (m.lift[weekday(today)] ?: 1.0) * m.afterHour[(hour + 1).coerceIn(0, 24)]
        val dayCount = days.sumOf { it.count } + m.afterHour[(hour + 1).coerceIn(0, 24)]
        val everyday = dayTotal + todayPart
        val known = spent + bills + come.sumOf { it.amount }

        // Replay the last 6 months with the same days left, using only what was known on that day. Only the everyday
        // guess is checked, with very big days capped as in the guess: spent so far is known, regular payments come
        // from their own list, and big one-offs are shown apart as a risk.
        val daysLeft = days.sumOf { it.count }
        val checks = ArrayList<Check>()
        val ratios = ArrayList<Double>()
        for (i in 1..6) {
            val pm = Dates.shiftMonth(month, -i)
            val (ps, pe) = MonthCycle.range(pm)
            val at = Dates.shiftDays(pe, -daysLeft)
            if (at < ps || first > Dates.shiftDays(ps, -14)) continue
            val asOf = Dates.shiftDays(at, 1)
            val (_, pn) = regular(rows, asOf, ps, pe)
            val pmod = model(rows, pn + allRegular, asOf, first) ?: continue
            val (_, guess) = ahead(pmod, at, pe)
            val after = rows.filter { it.kind == Kind.EXPENSE && it.date > at && it.date <= pe }
            val actual = after.filter { everyday(it, pn + allRegular) }.groupBy { it.date }.values.sumOf { minOf(it.rupees(), pmod.cap) }
            if (guess <= 0) continue
            checks.add(Check(pm, daysLeft, guess, actual, after.sortedByDescending { it.paise }.take(3)))
            ratios.add(actual / guess)
        }
        // Zelu learns how your last days usually go (many people spend less just before payday): each past month's
        // guess is scaled by how the OTHER months turned out, so a month never grades itself, and today's guess is
        // scaled by all of them.
        if (ratios.size >= 3) for (j in checks.indices) {
            val lean = median(ratios.filterIndexed { i, _ -> i != j }).coerceIn(0.5, 1.5)
            checks[j] = checks[j].copy(guess = checks[j].guess * lean)
        }
        checks.reverse()

        // Big one-offs over the same months: the biggest single very big payment in each month.
        var oneOffMonths = 0; var oneOffOf = 0
        val oneOffSums = ArrayList<Double>()
        val oneOffRows = ArrayList<Row>()
        for (i in 1..6) {
            val (ps, pe) = MonthCycle.range(Dates.shiftMonth(month, -i))
            if (first > ps) continue
            oneOffOf++
            // One very big payment: more than 3 capped days and at least ₹10,000. The month's biggest one is kept.
            val bar = max(3 * m.cap, 10_000.0)
            val top = rows.filter { it.date in ps..pe && everyday(it, allRegular) && it.amount > bar }.maxByOrNull { it.paise }
            if (top != null) { oneOffMonths++; oneOffSums.add(top.amount); oneOffRows.add(top) }
        }

        // With 3 or more months replayed, the middle miss corrects a steady lean (up to half) and the spread of
        // misses gives the range; before that, the range comes from how much days vary.
        val rough = m.historyDays < 14
        val est: Double; val low: Double; val high: Double
        if (ratios.size >= 3) {
            val mid = median(ratios).coerceIn(0.5, 1.5)
            est = known + everyday * mid
            low = minOf(est, known + everyday * quantile(ratios, 0.1).coerceAtLeast(0.0))
            high = maxOf(est, known + everyday * quantile(ratios, 0.9))
        } else {
            val var0 = dayCount * m.sigma * m.sigma + dayCount * dayCount * m.sigma * m.sigma / m.nEff
            val widen = if (rough) 2.0 else 1.0
            est = known + everyday
            low = maxOf(known, est - 1.28 * sqrt(var0) * widen)
            high = est + 1.28 * sqrt(var0) * widen
        }
        return Result(come, todayPart, days, everyday, est, low, high, rough, m.historyDays, checks, m.normal, m.lift,
            oneOffMonths, oneOffOf, median(oneOffSums), oneOffRows)
    }

    /** Rounds to about a tenth of the range: ₹100, ₹500, ₹1,000 or ₹5,000. */
    fun step(r: Result): Double {
        val w = (r.high - r.low) / 10
        return listOf(5000.0, 1000.0, 500.0, 100.0).firstOrNull { it <= w } ?: 100.0
    }

    fun round(v: Double, step: Double) = Math.round(v / step) * step
}
