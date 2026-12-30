package com.koolicream.zelu

import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.GregorianCalendar
import java.util.Locale
import java.util.TimeZone

object Dates {
    val IST: TimeZone = TimeZone.getTimeZone("Asia/Kolkata")
    // Building a SimpleDateFormat is slow and dates are formatted thousands of times in loops, so each thread keeps one
    // per pattern. A formatter is not safe to share between threads, hence ThreadLocal.
    private val formats = ThreadLocal<HashMap<String, SimpleDateFormat>>()
    private fun sdf(p: String): SimpleDateFormat {
        val m = formats.get() ?: HashMap<String, SimpleDateFormat>().also { formats.set(it) }
        return m.getOrPut(p) { SimpleDateFormat(p, Locale.US).apply { timeZone = IST } }
    }

    fun today(): String = sdf("yyyy-MM-dd").format(Date())
    fun fmtMs(ms: Long): String = sdf("yyyy-MM-dd").format(Date(ms))
    // The month today falls in: the calendar month, or the payday month when that is chosen (MonthCycle).
    fun todayMonth(): String = MonthCycle.todayMonth()
    fun dayOfMonth(): Int = GregorianCalendar(IST).get(Calendar.DAY_OF_MONTH)

    fun parse(dateStr: String): Calendar =
        GregorianCalendar(IST).apply { time = sdf("yyyy-MM-dd").parse(dateStr) ?: Date() }

    // Lists of bills compare thousands of dates, and a calendar for each took a second on a phone. So a plain
    // yyyy-MM-dd is counted by arithmetic; anything else (another form, 31 February) still goes through the calendar.
    private fun dayNumber(s: String): Int? {
        if (s.length != 10 || s[4] != '-' || s[7] != '-') return null
        fun n(from: Int, to: Int): Int { var v = 0; for (i in from until to) { val c = s[i]; if (c !in '0'..'9') return -1; v = v * 10 + (c - '0') }; return v }
        val y = n(0, 4); val m = n(5, 7); val d = n(8, 10)
        if (y < 1900 || m !in 1..12 || d < 1) return null
        val long = when (m) { 2 -> if (y % 4 == 0 && (y % 100 != 0 || y % 400 == 0)) 29 else 28; 4, 6, 9, 11 -> 30; else -> 31 }
        if (d > long) return null
        // Days since 1 March of year 0, with the year starting in March so the leap day comes last.
        val yy = if (m <= 2) y - 1 else y; val mm = (m + 9) % 12
        return yy * 365 + yy / 4 - yy / 100 + yy / 400 + (mm * 306 + 5) / 10 + d - 1
    }
    private fun dayText(n: Int): String {
        var y = ((10000L * n + 14780) / 3652425).toInt()
        fun start(y: Int) = y * 365 + y / 4 - y / 100 + y / 400
        if (n - start(y) < 0) y--
        val left = n - start(y); val mm = (100 * left + 52) / 3060; val m = (mm + 2) % 12 + 1; val d = left - (mm * 306 + 5) / 10 + 1
        val year = y + (mm + 2) / 12
        return buildString(10) { append(year.toString().padStart(4, '0')).append('-'); if (m < 10) append('0'); append(m).append('-'); if (d < 10) append('0'); append(d) }
    }

    fun shiftDays(dateStr: String, delta: Int): String {
        dayNumber(dateStr)?.let { return dayText(it + delta) }
        val c = parse(dateStr); c.add(Calendar.DAY_OF_MONTH, delta); return sdf("yyyy-MM-dd").format(c.time)
    }

    // Whole days from one yyyy-MM-dd to another (negative when "to" is earlier).
    fun daysBetween(from: String, to: String): Int {
        val a = dayNumber(from); val b = dayNumber(to)
        return if (a != null && b != null) b - a else calendarDays(from, to)
    }
    private fun calendarDays(from: String, to: String): Int =
        Math.round((parse(to).timeInMillis - parse(from).timeInMillis) / 86_400_000.0).toInt()

    // First day of the month that is (n-1) months before monthStr (yyyy-MM).
    fun firstDayMonthsAgo(monthStr: String, n: Int): String {
        val (y, mo) = monthStr.split("-").map { it.toInt() }
        val c = GregorianCalendar(IST); c.clear(); c.set(y, mo - 1, 1); c.add(Calendar.MONTH, -(n - 1))
        return sdf("yyyy-MM-dd").format(c.time)
    }

    fun daysInMonth(monthStr: String): Int {
        val (y, mo) = monthStr.split("-").map { it.toInt() }
        val c = GregorianCalendar(IST); c.clear(); c.set(y, mo - 1, 1)
        return c.getActualMaximum(Calendar.DAY_OF_MONTH)
    }

    fun shiftMonth(monthStr: String, delta: Int): String {
        val (y, mo) = monthStr.split("-").map { it.toInt() }
        val c = GregorianCalendar(IST); c.clear(); c.set(y, mo - 1, 1); c.add(Calendar.MONTH, delta)
        return SimpleDateFormat("yyyy-MM", Locale.US).apply { timeZone = IST }.format(c.time)
    }

    fun monthLabel(monthStr: String): String {
        val (y, mo) = monthStr.split("-").map { it.toInt() }
        val names = arrayOf("Jan","Feb","Mar","Apr","May","Jun","Jul","Aug","Sep","Oct","Nov","Dec")
        return names[mo - 1] + " '" + y.toString().takeLast(2)
    }

    fun monthLong(monthStr: String): String {
        val names = arrayOf("January","February","March","April","May","June","July","August","September","October","November","December")
        return names[monthStr.split("-")[1].toInt() - 1]
    }

    // Recent months ending at todayMonth, most recent last.
    fun recentMonths(todayMonth: String, n: Int): List<String> {
        val (y, mo) = todayMonth.split("-").map { it.toInt() }
        return (0 until n).map {
            val c = GregorianCalendar(IST); c.clear(); c.set(y, mo - 1, 1); c.add(Calendar.MONTH, -(n - 1 - it))
            SimpleDateFormat("yyyy-MM", Locale.US).apply { timeZone = IST }.format(c.time)
        }
    }
}

object Analytics {

    data class Filter(
        val period: String,       // week|month|3m|6m|year|all|custom
        val month: String,        // yyyy-MM (used by month)
        val customFrom: String,
        val customTo: String,
        val account: String,      // "All" or an account label
        val type: String = "all", // all|expense|income
        val category: String = "All",
        // The month rule in force when the filter was made, so cached lists are redone when it changes.
        val cycle: MonthCycle.Rule = MonthCycle.rule,
    )

    // Inclusive [start, end] date range for a filter.
    fun range(f: Filter): Pair<String, String> {
        val today = Dates.today()
        return when (f.period) {
            "week" -> Dates.shiftDays(today, -6) to today
            "month" -> MonthCycle.range(f.month)
            "3m" -> Dates.firstDayMonthsAgo(Dates.todayMonth(), 3) to today
            "6m" -> Dates.firstDayMonthsAgo(Dates.todayMonth(), 6) to today
            "year" -> "${today.take(4)}-01-01" to "${today.take(4)}-12-31"
            "all" -> "0000-01-01" to "9999-12-31"
            "custom" -> f.customFrom to f.customTo
            else -> "${f.month}-01" to "${f.month}-31"
        }
    }

    fun periodLabel(f: Filter): String = when (f.period) {
        "week" -> "the last 7 days"
        "month" -> Dates.monthLong(f.month)
        "3m" -> "the last 3 months"
        "6m" -> "the last 6 months"
        "year" -> Dates.today().take(4)
        "all" -> "all time"
        "custom" -> prettyDate(f.customFrom) + " – " + prettyDate(f.customTo)
        else -> Dates.monthLong(f.month)
    }

    fun filter(rows: List<Row>, f: Filter): List<Row> {
        val (start, end) = range(f)
        return rows.filter { r ->
            r.date in start..end &&
                (f.account == "All" || r.account == f.account) &&
                typeOk(r, f.type) &&
                catOk(r, f.category)
        }
    }

    /** Payments switched off on their page: shown in lists (struck through), never in a total. Set after each refresh. */
    @Volatile var notCounted: Set<String> = emptySet()

    private fun typeOk(r: Row, type: String): Boolean = when (type) {
        "expense" -> r.kind == Kind.EXPENSE
        "income" -> r.kind == Kind.INCOME || r.kind == Kind.REFUND
        "ignore" -> r.kind == Kind.IGNORE
        // "Everything" hides ignored rows (duplicates and such) — but a payment you switched off still shows, struck through.
        else -> r.kind != Kind.IGNORE || r.id in notCounted
    }

    private fun catOk(r: Row, cat: String): Boolean = when (cat) {
        "All" -> true
        "Unknown" -> r.kind == Kind.EXPENSE && r.category == "Unknown"
        else -> r.category == cat
    }

    data class Summary(val spent: Double, val income: Double, val net: Double, val pending: Int)

    fun summarize(list: List<Row>): Summary {
        var spent = 0.0; var income = 0.0; var pending = 0
        for (t in list) when (t.kind) {
            Kind.EXPENSE -> { spent += t.amount; if (t.category == "Unknown") pending++ }
            Kind.INCOME -> income += t.amount
            Kind.REFUND -> if (!isPairedRefund(t)) income += t.amount else spent -= t.amount  // paired refund nets the spend
            else -> {}
        }
        return Summary(spent, income, income - spent, pending)
    }

    fun byCategory(list: List<Row>): List<Pair<String, Double>> {
        val m = LinkedHashMap<String, Double>()
        list.filter { it.kind == Kind.EXPENSE }.forEach { m[it.category] = (m[it.category] ?: 0.0) + it.amount }
        list.filter { it.kind == Kind.REFUND && it.category != "Refund" }.forEach { m[it.category] = (m[it.category] ?: 0.0) - it.amount }
        return m.entries.filter { it.value > 0.5 }.sortedByDescending { it.value }.map { it.key to it.value }
    }

    // Expense totals by category for one month/account — used for month-over-month deltas.
    fun categoryTotals(rows: List<Row>, month: String, account: String): Map<String, Double> {
        val (from, to) = MonthCycle.range(month)
        return categoryTotalsBetween(rows, from, to, account)
    }

    // The same totals for any run of days, both ends included (yyyy-MM-dd). A single day is from == to. The evening and
    // Sunday summaries and the widget use this: categoryTotals only understands a month name, and given a day it
    // returned nothing (or, with a payday month, the whole month).
    fun categoryTotalsBetween(rows: List<Row>, from: String, to: String, account: String): Map<String, Double> {
        val m = HashMap<String, Double>()
        rows.filter { it.kind == Kind.EXPENSE && it.date in from..to && (account == "All" || it.account == account) }
            .forEach { m[it.category] = (m[it.category] ?: 0.0) + it.amount }
        rows.filter { it.kind == Kind.REFUND && it.category != "Refund" && it.date in from..to && (account == "All" || it.account == account) }
            .forEach { m[it.category] = (m[it.category] ?: 0.0) - it.amount }
        return m
    }

    data class Payee(val name: String, val amount: Double, val count: Int, val cats: List<String>)

    // What a normal day costs lately: the last 30 days of spending, without the big one-offs (rent, EMI,
    // a large purchase), which are judged against your own typical payment, not a fixed number.
    /**
     * A normal day's spending, from the last 30 days: everyday payments only. EMI, rent and investments (fixed, already
     * counted when due) and the biggest 5% of payments (one-offs like a laptop or a deposit) are left out. Leaving out
     * everything above three times the typical payment, as before, dropped groceries and bills too and made month-end
     * estimates far too low.
     */
    fun typicalDaily(list: List<Row>, today: String): Double {
        val from = Dates.shiftDays(today, -30)
        val amts = list.filter { it.kind == Kind.EXPENSE && it.date >= from && it.date <= today && it.category !in FIXED_CATS }
            .map { it.amount }.sorted()
        if (amts.isEmpty()) return 0.0
        val cut = if (amts.size >= 20) amts[(amts.size * 0.95).toInt().coerceAtMost(amts.size - 1)] else amts.last()
        return amts.filter { it <= cut }.sum() / 30.0
    }
    private val FIXED_CATS = setOf("EMI", "Rent", "Investment")

    /**
     * A usual day for each weekday (Calendar.SUNDAY..SATURDAY), from the last 4 weeks before [today]: everyday spending
     * only (no EMI, rent, investments or the biggest 5% of payments), the latest week counting most (40/30/20/10%).
     * Weeks before your first payment are left out, so a short history isn't dragged down by empty weeks.
     */
    fun weekdayUsual(list: List<Row>, today: String): Map<Int, Double> {
        val from = Dates.shiftDays(today, -28)
        val everyday = list.filter { it.kind == Kind.EXPENSE && it.date >= from && it.date < today && it.category !in FIXED_CATS }
        val amts = everyday.map { it.amount }.sorted()
        val cut = if (amts.size >= 20) amts[(amts.size * 0.95).toInt().coerceAtMost(amts.size - 1)] else Double.MAX_VALUE
        val byDay = everyday.filter { it.amount <= cut }.groupBy { it.date }.mapValues { (_, v) -> v.sumOf { it.amount } }
        val first = list.filter { it.kind == Kind.EXPENSE }.minOfOrNull { it.date } ?: return emptyMap()
        val weights = listOf(0.4, 0.3, 0.2, 0.1)
        val out = HashMap<Int, Double>()
        for (back in 1..7) {
            val d0 = Dates.shiftDays(today, -back)
            val wd = Dates.parse(d0).get(Calendar.DAY_OF_WEEK)
            var sum = 0.0; var w = 0.0
            for (k in 0..3) {
                val d = Dates.shiftDays(d0, -7 * k)
                if (d < first) continue
                sum += weights[k] * (byDay[d] ?: 0.0); w += weights[k]
            }
            out[wd] = if (w > 0) sum / w else 0.0
        }
        return out
    }

    /**
     * The working behind one weekday's usual amount, for the "How Zelu works this out" box: the last 4 of that weekday
     * before [today] (newest first), what was spent on each (everyday spending only) and the weight it counts with.
     */
    fun weekdayWorking(list: List<Row>, today: String, weekday: Int): List<Triple<String, Double, Double>> {
        val from = Dates.shiftDays(today, -28)
        val everyday = list.filter { it.kind == Kind.EXPENSE && it.date >= from && it.date < today && it.category !in FIXED_CATS }
        val amts = everyday.map { it.amount }.sorted()
        val cut = if (amts.size >= 20) amts[(amts.size * 0.95).toInt().coerceAtMost(amts.size - 1)] else Double.MAX_VALUE
        val byDay = everyday.filter { it.amount <= cut }.groupBy { it.date }.mapValues { (_, v) -> v.sumOf { it.amount } }
        val first = list.filter { it.kind == Kind.EXPENSE }.minOfOrNull { it.date } ?: return emptyList()
        val d0 = (1..7).map { Dates.shiftDays(today, -it) }.first { Dates.parse(it).get(Calendar.DAY_OF_WEEK) == weekday }
        val weights = listOf(0.4, 0.3, 0.2, 0.1)
        return (0..3).map { k -> Dates.shiftDays(d0, -7 * k) }.mapIndexedNotNull { k, d ->
            if (d < first) null else Triple(d, byDay[d] ?: 0.0, weights[k])
        }
    }

    /** How many of each weekday are left in [month] after [today]: (Calendar weekday, count), Monday first. */
    fun daysLeftByWeekday(month: String, today: String): List<Pair<Int, Int>> {
        val end = MonthCycle.range(month).second
        val counts = HashMap<Int, Int>()
        var d = Dates.shiftDays(today, 1)
        while (d <= end) { val wd = Dates.parse(d).get(Calendar.DAY_OF_WEEK); counts[wd] = (counts[wd] ?: 0) + 1; d = Dates.shiftDays(d, 1) }
        val order = listOf(Calendar.MONDAY, Calendar.TUESDAY, Calendar.WEDNESDAY, Calendar.THURSDAY, Calendar.FRIDAY, Calendar.SATURDAY, Calendar.SUNDAY)
        return order.mapNotNull { wd -> counts[wd]?.let { wd to it } }
    }

    // Many card SMS don't state the available limit. The last SMS that did is the anchor; what the card has
    // spent (or been paid back) on later days, in messages that carry no limit of their own, is applied on top,
    // so the available credit keeps falling as you spend. Returns net spent since the anchor (can be negative).
    fun cardUsedSince(rows: List<Row>, account: String, limit: Pair<Double, Long>?): Double {
        if (limit == null) return 0.0
        val anchor = java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.US).apply { timeZone = Dates.IST }
            .format(java.util.Date(limit.second))
        var net = 0.0
        for (r in rows) {
            if (r.account != account || r.date < anchor) continue
            // A spend later on the anchor's own day ("Avl Limit" stated at 10:00, a plain spend at 14:00) counts too.
            if (r.date == anchor && (r.ms == 0L || r.ms <= limit.second)) continue
            if (Parser.limitFromTxn(r.raw) != null) continue
            net += if (r.direction == Dir.DEBIT) r.amount else -r.amount
        }
        return net
    }

    // Reference numbers named in a message: "UPI:756424637751", "UPI Ref no 123…", "Ref. no. 6085…", "reference number", "RRN", "UTR", "Txn id".
    private val REF_IN_TEXT = Regex("""\b(?:upi(?:\s*ref(?:erence)?)?|ref(?:erence)?|rrn|utr|txn\s*id|transaction\s*id|imps)\s*[:#.\-]*\s*(?:no\.?|number|id|#)?\s*[:#.\-]*\s*([A-Za-z]{0,4}\d{6,})""", RegexOption.IGNORE_CASE)
    private fun refsOf(r: Row): Set<String> {
        val s = HashSet<String>()
        r.ref?.takeIf { it.isNotBlank() }?.let { s.add(it.trim()) }
        REF_IN_TEXT.findAll(r.raw).forEach { s.add(it.groupValues[1]) }
        return s
    }

    // The balance a message reports after the payment ("Avl Bal Rs 1,200", "Wallet Bal: Rs.600"), the time it names, the payee.
    private val BAL_IN_TEXT = Regex("""\b(?:bal(?:ance)?|avl\.?\s*lmt|avl\.?\s*limit|available\s*limit)\s*(?:is|:|-)?\s*(?:rs\.?|inr|₹)?\s*([\d,]+(?:\.\d+)?)""", RegexOption.IGNORE_CASE)
    private fun balanceIn(raw: String): Double? = BAL_IN_TEXT.find(raw)?.groupValues?.get(1)?.replace(",", "")?.toDoubleOrNull()
    private val TIME_IN_TEXT = Regex("""\b([01]?\d|2[0-3]):([0-5]\d)(?::([0-5]\d))?\b""")
    private fun timeIn(raw: String): String? = TIME_IN_TEXT.find(raw)?.value
    private fun payeeKey(n: String?): String = (n ?: "").lowercase().filter { it.isLetterOrDigit() }

    // How the money moved. One payment goes one way, so a UPI payment and an NEFT transfer of the same amount on the same
    // day are two payments, however alike the rest looks.
    private val CHANNELS = listOf(
        "upi" to Regex("""\bupi\b|\bvpa\b|@[a-z]{2,}\b""", RegexOption.IGNORE_CASE),
        "neft" to Regex("""\bneft\b""", RegexOption.IGNORE_CASE),
        "imps" to Regex("""\bimps\b""", RegexOption.IGNORE_CASE),
        "rtgs" to Regex("""\brtgs\b""", RegexOption.IGNORE_CASE),
        "mandate" to Regex("""\b(?:nach|ach|ecs|e-?mandate|auto-?pay)\b""", RegexOption.IGNORE_CASE),
        "atm" to Regex("""\batm\b|\bcash\s*(?:wdl|withdrawal)\b""", RegexOption.IGNORE_CASE),
        "cheque" to Regex("""\b(?:cheque|chq)\b""", RegexOption.IGNORE_CASE),
    )
    private fun channelsOf(raw: String): Set<String> = CHANNELS.filter { it.second.containsMatchIn(raw) }.map { it.first }.toSet()

    // Two payments that could be one payment reported twice. The same amount, account and day is only the start:
    // the same reference number says it is one payment, different reference numbers say two real payments, and with no
    // reference at all they must come from the same sender to be worth asking about. A different balance, time, payee
    // or way of paying (UPI, NEFT, IMPS...) says they are two.
    /** The [count] months up to and including [last] ("2026-10"), oldest first. */
    fun monthsUpTo(last: String, count: Int): List<String> = (count - 1 downTo 0).map { Dates.shiftMonth(last, -it) }

    /** What was spent in each of [months] ("2026-10"): a month with no payments is 0.0, so quiet months still show. */
    fun monthlyTotals(rows: List<Row>, months: List<String>): List<Double> {
        val byMonth = rows.groupBy { it.date.take(7) }
        // A refund linked to a purchase takes that spend back, the same way Home counts it.
        // Any refund in the list (a linked one, or money back from the payee being shown) is taken off.
        return months.map { m -> (byMonth[m]?.sumOf { if (it.kind == Kind.REFUND) -it.amount else it.amount } ?: 0.0).coerceAtLeast(0.0) }
    }

    /** Money back for a purchase you linked it to: it reduces spending (a stand-alone "Refund" counts as money in). */
    fun isPairedRefund(r: Row): Boolean = r.kind == Kind.REFUND && r.category != "Refund"

    /** The payments that want a look, and why. Both payments of a possible duplicate are marked; a duplicate outranks a refund, a refund an unsorted one. */
    fun attention(rows: List<Row>, refunds: List<Pair<Row, Row>>, duplicates: List<Pair<Row, Row>>): Map<String, Attention> {
        val out = LinkedHashMap<String, Attention>()
        for (r in rows) if (r.kind == Kind.EXPENSE && r.category == "Unknown") out[r.id] = Attention.UNKNOWN
        for ((refund, _) in refunds) out[refund.id] = Attention.REFUND
        for ((a, b) in duplicates) { out[a.id] = Attention.DUPLICATE; out[b.id] = Attention.DUPLICATE }
        return out
    }

    fun possibleDuplicates(rows: List<Row>, dismissed: Set<String>): List<Pair<Row, Row>> {
        val out = ArrayList<Pair<Row, Row>>()
        val groups = rows.filter { (it.kind == Kind.EXPENSE || it.kind == Kind.INCOME) && it.category != "EMI" && it.account.isNotBlank() }
            .groupBy { it.account + "|" + it.date + "|" + it.direction + "|" + Math.round(it.amount * 100) }
        for (g in groups.values) {
            if (g.size < 2) continue
            val sorted = g.sortedBy { it.id }
            val first = sorted[0]
            val fr = refsOf(first)
            for (i in 1 until sorted.size) {
                val b = sorted[i]
                val br = refsOf(b)
                val same = if (fr.isNotEmpty() && br.isNotEmpty()) fr.any { it in br }
                else first.source.isNotBlank() && first.source == b.source
                if (!same) continue
                // Anything that differs between the two messages says they are two payments.
                val bal1 = balanceIn(first.raw); val bal2 = balanceIn(b.raw)
                if (bal1 != null && bal2 != null && Math.abs(bal1 - bal2) > 0.005) continue
                val t1 = timeIn(first.raw); val t2 = timeIn(b.raw)
                if (t1 != null && t2 != null && t1 != t2) continue
                val p1 = payeeKey(first.counterparty); val p2 = payeeKey(b.counterparty)
                if (p1.isNotEmpty() && p2.isNotEmpty() && !p1.contains(p2) && !p2.contains(p1)) continue
                val c1 = channelsOf(first.raw); val c2 = channelsOf(b.raw)
                if (c1.isNotEmpty() && c2.isNotEmpty() && c1.none { it in c2 }) continue
                if ((first.id + "|" + b.id) in dismissed) continue
                out.add(first to b)
            }
        }
        return out.sortedByDescending { it.first.date }
    }

    /**
     * The same bank account written with a different number of digits in different messages ("3076", "83076",
     * "883076") is one account. A label whose number is the end of a longer number of the same bank joins that account.
     * A label with no bank name joins only when exactly one bank has such a longer number. Returns old label -> main label.
     */
    fun autoMerge(counts: Map<String, Int>): Map<String, String> {
        fun plain(a: String) = a.isNotBlank() && !a.contains(" CC") && !a.startsWith("CC ") && !a.contains(" Loan ") && !a.contains("FASTag")
        fun num(a: String) = a.trim().substringAfterLast(' ').takeIf { t -> t.length >= 2 && t.all { it.isDigit() } }
        fun bank(a: String) = if (a.trim().contains(' ')) a.trim().substringBeforeLast(' ') else ""
        val labels = counts.keys.filter { plain(it) && num(it) != null }
        val step = HashMap<String, String>()
        // Pass 1: numbers of four or more digits that are the end of a longer number.
        for (a in labels) {
            val n = num(a)!!
            if (n.length < 4) continue
            val targets = labels.filter { b -> b != a && num(b)!!.length > n.length && num(b)!!.endsWith(n) && (bank(a).isEmpty() || bank(a) == bank(b)) }
            if (targets.isEmpty()) continue
            if (bank(a).isEmpty() && targets.map { bank(it) }.distinct().size > 1) continue
            step[a] = targets.maxByOrNull { counts[it] ?: 0 }!!
        }
        fun root(a: String): String { var cur = a; var hops = 0; while (step.containsKey(cur) && hops++ < 4) cur = step.getValue(cur); return cur }
        // Pass 2: a very short tail ("76") joins only when exactly one account of that bank ends the same way.
        for (a in labels) {
            val n = num(a)!!
            if (n.length >= 4 || bank(a).isEmpty()) continue
            val roots = labels.filter { b -> b != a && num(b)!!.length > n.length && num(b)!!.endsWith(n) && bank(b) == bank(a) }.map { root(it) }.distinct()
            if (roots.size == 1) step[a] = roots[0]
        }
        val out = HashMap<String, String>()
        for (a in step.keys) { val r = root(a); if (r != a) out[a] = r }
        return out
    }

    fun byPayee(list: List<Row>): List<Payee> {
        val amt = LinkedHashMap<String, Double>()
        val cnt = LinkedHashMap<String, Int>()
        val cats = LinkedHashMap<String, LinkedHashSet<String>>()
        list.filter { it.kind == Kind.EXPENSE }.forEach { t ->
            val n = t.counterparty?.takeIf { it.isNotBlank() } ?: t.category
            amt[n] = (amt[n] ?: 0.0) + t.amount
            cnt[n] = (cnt[n] ?: 0) + 1
            cats.getOrPut(n) { LinkedHashSet() }.add(t.category)
        }
        return amt.entries.sortedByDescending { it.value }
            .map { Payee(it.key, it.value, cnt[it.key] ?: 1, cats[it.key]?.toList() ?: emptyList()) }
    }

    // Spend per day-of-month for the calendar (index 1..daysInMonth).
    fun dailyTotals(allRows: List<Row>, month: String, account: String): DoubleArray {
        val dim = Dates.daysInMonth(month)
        val arr = DoubleArray(dim + 1)
        allRows.filter { it.kind == Kind.EXPENSE && it.date.startsWith(month) && (account == "All" || it.account == account) }
            .forEach { val d = it.date.substring(8, 10).toInt(); if (d in 1..dim) arr[d] += it.amount }
        return arr
    }

    fun spentByAccount(list: List<Row>, accounts: List<String>): List<Pair<String, Double>> =
        accounts.filter { it != "All" }.map { a ->
            a to list.filter { it.account == a && it.kind == Kind.EXPENSE }.rupees()
        }.filter { it.second > 0 }

    /** Today's balance worked out from the bank's last one: what left the account after that message is taken off,
     *  what came in is added. Only payments that arrived after it count (the message carrying the balance already
     *  includes its own payment). Ignored rows are still real money movements, so they count too. */
    data class BalanceEstimate(val balance: Double, val out: Double, val into: Double, val changed: Boolean)
    fun estimateBalance(account: String, bal: Pair<Double, Long>, rows: List<Row>): BalanceEstimate {
        val after = rows.filter { it.account == account && it.ms > bal.second }
        val out = after.filter { it.direction == Dir.DEBIT }.sumOf { it.paise } / 100.0
        val into = after.filter { it.direction == Dir.CREDIT }.sumOf { it.paise } / 100.0
        return BalanceEstimate(bal.first - out + into, out, into, after.isNotEmpty())
    }

    fun lent(list: List<Row>) = list.filter { it.kind == Kind.LENT }
    fun borrowed(list: List<Row>) = list.filter { it.kind == Kind.BORROWED }
    // Investments (PF, NPS, mutual funds) — tracked on their own, not spend or income.
    fun investments(list: List<Row>) = list.filter { it.kind == Kind.INVEST }.newestFirst()

    data class Insight(val topCat: String, val topCatAmt: Double, val topCatPct: Int,
                       val biggestName: String, val biggestAmt: Double,
                       val overBy: Double?)

    fun insight(list: List<Row>, f: Filter, budget: Double = 0.0): Insight? {
        val expenses = list.filter { it.kind == Kind.EXPENSE }
        if (expenses.isEmpty()) return null
        val cats = byCategory(list)
        val spent = expenses.rupees()
        val top = cats.first()
        val biggest = expenses.maxByOrNull { it.amount }!!
        val overBy = if (budget > 0 && f.period == "month" && f.month == Dates.todayMonth()) {
            spent - budget * Dates.dayOfMonth() / Dates.daysInMonth(f.month)
        } else null
        return Insight(top.first, top.second, (top.second / spent * 100).toInt(),
            biggest.counterparty?.takeIf { it.isNotBlank() } ?: biggest.category, biggest.amount, overBy)
    }

    // Top N expenses (by amount) in the list — for highlighting big spends.
    fun bigSpendIds(list: List<Row>, n: Int = 3): Set<String> =
        list.filter { it.kind == Kind.EXPENSE }.sortedByDescending { it.amount }.take(n).map { it.id }.toSet()

    // Cumulative spend by day for a month (for the pace chart), up to `upto`.
    fun runningTotals(allRows: List<Row>, month: String, account: String, upto: Int): DoubleArray {
        val daily = dailyTotals(allRows, month, account)
        val out = DoubleArray(upto + 1)
        var run = 0.0
        for (d in 1..upto) { run += daily[d]; out[d] = run }
        return out
    }

    // Spending + income per month for the three-month bars.
    fun monthlySpendIncome(allRows: List<Row>, months: List<String>, account: String): List<Triple<String, Double, Double>> =
        months.map { m ->
            val inM = allRows.filter { it.date.startsWith(m) && (account == "All" || it.account == account) }
            val spent = inM.filter { it.kind == Kind.EXPENSE }.rupees() -
                inM.filter { it.kind == Kind.REFUND && it.category != "Refund" }.rupees()
            val income = inM.filter { it.kind == Kind.INCOME || (it.kind == Kind.REFUND && it.category == "Refund") }.rupees()
            Triple(m, spent, income)
        }

    // "Heads up" items for a month: categories well above your own usual, and one-off big spends.
    // Returns (title, detail) pairs, at most three.
    fun unusual(all: List<Row>, month: String): List<Pair<String, String>> {
        fun inr(x: Double) = money(x)
        val skip = setOf("EMI", "Rent", "Investment", "Transfer", "Card bill", "Refund", "Income")
        val out = ArrayList<Triple<Double, String, String>>()
        val prev = (1..3).map { Dates.shiftMonth(month, -it) }
        val cur = categoryTotals(all, month, "All")
        val prevTotals = prev.map { categoryTotals(all, it, "All") }
        for ((c, v) in cur) {
            if (c in skip || v < 1000) continue
            val vals = prevTotals.map { it[c] ?: 0.0 }.filter { it > 0 }
            if (vals.size < 2) continue
            val usual = vals.average()
            if (v > usual * 1.5 && v - usual >= 1000)
                out.add(Triple(v - usual, "$c is " + inr(v) + " this month", "Your usual is about " + inr(usual) + "."))
        }
        // One-off big spend: > 3x the typical single spend in that category over the last 90 days.
        val from = Dates.shiftDays(Dates.today(), -90)
        for (e in all.filter { it.kind == Kind.EXPENSE && it.date.startsWith(month) && it.amount >= 5000 && it.category !in skip }) {
            val past = all.filter { it.kind == Kind.EXPENSE && it.category == e.category && it.date >= from && it.date < month + "-01" }
                .map { it.amount }.sorted()
            if (past.size < 3) continue
            val median = past[past.size / 2]
            if (e.amount > median * 3)
                out.add(Triple(e.amount - median, inr(e.amount) + " at " + (e.counterparty?.takeIf { it.isNotBlank() } ?: e.category),
                    "A typical " + e.category + " spend is about " + inr(median) + "."))
        }
        return out.sortedByDescending { it.first }.take(3).map { it.second to it.third }
    }

    // ---- Spend-page insights ----

    data class Recurring(val name: String, val category: String, val amount: Double, val prev: Double?, val last: String)

    // A payee you pay about the same amount to, once a month, in at least 3 of the last 4 months.
    fun recurring(all: List<Row>, todayMonth: String): List<Recurring> {
        val months = (0..3).map { Dates.shiftMonth(todayMonth, -it) } // newest first
        val out = ArrayList<Recurring>()
        val ex = all.filter { it.kind == Kind.EXPENSE && it.date.take(7) in months && !it.counterparty.isNullOrBlank() }
        ex.groupBy { it.counterparty!!.trim().lowercase() }.forEach { (_, rs) ->
            val byMonth = rs.groupBy { it.date.take(7) }
            val present = months.filter { byMonth[it]?.size == 1 }
            if (present.size < 3) return@forEach
            if (months[0] !in present && months[1] !in present) return@forEach
            val amts = present.map { byMonth[it]!![0].amount }
            if (amts.maxOrNull()!! > amts.minOrNull()!! * 1.2) return@forEach
            val newest = byMonth[present[0]]!![0]
            out.add(Recurring(newest.counterparty!!.trim(), newest.category, newest.amount, amts.getOrNull(1), newest.date))
        }
        return out.sortedByDescending { it.amount }
    }

    // Committed costs, as opposed to everyday spending. Learned from your own data: payees that repeat monthly
    // at a steady amount (EMI, rent, subscriptions...), categories made up almost entirely of those, plus any
    // category you marked as fixed in Budgets. Nothing about specific names is written into the app.
    class FixedSet(val payees: Set<String>, val cats: Set<String>)

    fun fixedSet(all: List<Row>, todayMonth: String, plan: Map<String, Double>): FixedSet {
        val payees = recurring(all, todayMonth).map { it.name.trim().lowercase() }.toSet()
        val months = (0..3).map { Dates.shiftMonth(todayMonth, -it) }
        val recent = all.filter { it.kind == Kind.EXPENSE && it.date.take(7) in months }
        val derived = recent.groupBy { it.category }.filter { (_, rs) ->
            val tot = rs.rupees()
            tot > 0 && rs.filter { (it.counterparty ?: "").trim().lowercase() in payees }.rupees() >= 0.8 * tot
        }.keys.map { it.lowercase() }.toSet()
        return FixedSet(payees, derived + plan.keys.map { it.trim().lowercase() })
    }

    fun isFixed(r: Row, fs: FixedSet): Boolean =
        r.category.lowercase() in fs.cats || (r.counterparty ?: "").trim().lowercase() in fs.payees

    // Average spend per weekday (Mon=0 .. Sun=6) between two dates, counting each weekday's occurrences.
    fun weekdayAverages(list: List<Row>, from: String, to: String): DoubleArray {
        val sums = DoubleArray(7); val counts = IntArray(7)
        fun idx(d: String): Int = (Dates.parse(d).get(Calendar.DAY_OF_WEEK) + 5) % 7
        var d = from; var guard = 0
        while (d <= to && guard++ < 400) { counts[idx(d)]++; d = Dates.shiftDays(d, 1) }
        list.filter { it.kind == Kind.EXPENSE && it.date >= from && it.date <= to }.forEach { sums[idx(it.date)] += it.amount }
        return DoubleArray(7) { if (counts[it] > 0) sums[it] / counts[it] else 0.0 }
    }
}
