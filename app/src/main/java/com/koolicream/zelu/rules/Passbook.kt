package com.koolicream.zelu

import kotlin.math.abs

// The bank account page's sums: the balance each payment left behind. Plain sums over the app's own rows, in whole paise.
//
// The bank's own figure is shown wherever one of its messages gave it. Between two of those Zelu works the balance out, and says
// "about". Where the payments between two bank figures don't add up to the second one, money moved that Zelu never saw: the
// balances in that stretch are left out and the difference is told. Nothing here is saved, and no other total uses it.

/** A payment as this account sees it. A payment split with people is one entry. [other]: the account on the other side of a move. */
internal class BookEntry(val row: Row, val paise: Long, val into: Boolean, val other: String?, at: Long) {
    /** When it happened, for the order of the sums. */
    var at: Long = at; internal set
    /** Marked as the same payment told twice: it is listed, but no money moved. */
    val twice: Boolean get() = row.kind == Kind.IGNORE && row.category == DUPLICATE
    val flow: Long get() = if (twice) 0L else if (into) paise else -paise
    val id: String get() = row.id
    val date: String get() = row.date

    /** The balance after it, or null when Zelu can't tell. */
    var after: Long? = null; internal set
    /** [after] is the bank's own figure, from this payment's message. */
    var bankSaid: Boolean = false; internal set
    /** Money that moved between this and the bank's figure before it without a message: above 0 came in, below 0 went out. */
    var unseen: Long = 0L; internal set
}

/** The last balance the bank sent, or the one you typed. [entry]: the payment whose message gave it, if one did. */
internal class LastWord(val paise: Long, val ms: Long, val typed: Boolean, val entry: BookEntry?) {
    val date: String = Dates.fmtMs(ms)
    /** As [BookEntry.unseen], for a balance that came without a payment. */
    var unseen: Long = 0L; internal set
}

/** What the big figure is. [LOST]: payments after the last word come to more than was there, so it stays at the last word. */
internal enum class BookNow { NONE, SAID, COUNTED, LOST }

/** A balance and whether it is the bank's own figure, or yours. */
internal class BookPoint(val paise: Long, val sure: Boolean)

/** The balance at the end of a day; null where Zelu can't tell. [known]: between two figures of the bank that agree. */
internal class BookDay(val date: String, val paise: Long?, val known: Boolean, val sure: Boolean, val entry: BookEntry?)

internal class Passbook(
    /** Newest first. */ val entries: List<BookEntry>, val word: LastWord?, val state: BookNow, val now: Long?,
    /** Since the last word. */ val cameIn: Long, val wentOut: Long, val since: Int,
    /** Times the bank's figures moved without a message. */ val gaps: Int, private val points: List<Point>, private val today: String,
) {
    /** The account after one entry, or at a balance message, in time order. */
    internal class Point(val date: String, val paise: Long?, val sure: Boolean, val known: Boolean, val entry: BookEntry?)

    /** The balance with which a month that starts on [day] opened. */
    fun before(day: String): BookPoint? {
        val p = points.lastOrNull { it.date < day }
        if (p != null) return p.paise?.let { BookPoint(it, p.sure) }
        val first = points.firstOrNull()?.takeIf { it.date >= day }?.entry ?: return null
        return if (first.unseen != 0L) null else first.after?.let { a -> BookPoint(a - first.flow, false).takeIf { it.paise >= 0 } }
    }

    /** The balance at the end of [day]. */
    fun on(day: String): BookPoint? = points.lastOrNull { it.date <= day }?.let { p -> p.paise?.let { BookPoint(it, p.sure) } }

    /** A day for every date from [from], or from the first one known, up to today. */
    fun days(from: String): List<BookDay> {
        val start = points.firstOrNull { it.paise != null }?.date?.let { maxOf(it, from) } ?: return emptyList()
        if (start > today) return emptyList()
        val lastSaid = word?.date.orEmpty()
        var i = 0; var last: Point? = null; var big: BookEntry?
        while (i < points.size && points[i].date < start) last = points[i++]
        return (0..Dates.daysBetween(start, today)).map { n ->
            val d = Dates.shiftDays(start, n); big = null
            while (i < points.size && points[i].date <= d) { last = points[i]; points[i].entry?.let { e -> if (!e.twice && e.date == d && e.paise > (big?.paise ?: 0)) big = e }; i++ }
            BookDay(d, last?.paise, last?.paise != null && last!!.known && d <= lastSaid, last?.sure == true && last!!.date == d, big)
        }
    }
}

/** How far back from the bank's first figure Zelu counts: further, one missed message would put every month wrong. */
internal const val BACK_DAYS = 92
private const val RUPEE = 100L
/** Messages of one busy day can come in the wrong order. So many figures, or so many days, later the sums must agree again. */
private const val SETTLES_IN = 5
private const val SETTLES_MS = 2 * 86_400_000L

private class Reading(val at: Long, val paise: Long, val index: Int, val typed: Boolean, val alone: Boolean) { var level = 0L; var odd = false; var shift = 0L }

/**
 * @param said the newest balance Zelu has for this account, with when it came
 * @param typed [said] is one you typed
 */
internal fun passbook(rows: List<Row>, account: String, said: Pair<Double, Long>?, typed: Boolean, today: String): Passbook {
    val list = inOrder(bookEntries(rows, account, if (typed) said?.second else null), account)            // oldest first
    val run = LongArray(list.size + 1); list.forEachIndexed { i, e -> run[i + 1] = run[i] + e.flow }

    // Every figure the bank gave, each after the payment it came with.
    val seen = HashSet<String>(); val readings = ArrayList<Reading>()
    list.forEachIndexed { i, e -> balanceIn(e, account)?.let { b -> if (seen.add(e.row.raw + e.row.ms)) readings += Reading(e.at, b, i, typed = false, alone = false) } }
    if (said != null && said.second > 0) {
        val v = paiseOf(said.first); val newest = readings.lastOrNull()
        val same = readings.any { it.paise == v && list[it.index].row.ms == said.second }
        if (!same && (newest == null || said.second >= newest.at)) readings += Reading(said.second, v, list.indexOfLast { it.at <= said.second }, typed, alone = true)
    }
    readings.sortWith(compareBy({ it.index }, { it.at }))
    for (r in readings) r.level = r.paise - run[r.index + 1]
    settle(readings)

    // What Zelu works out between, before and after them. A balance below nothing means money it never saw.
    readings.zipWithNext { a, b -> if (!a.odd && !b.odd && b.shift == 0L && abs(b.level - a.level) < RUPEE) for (i in a.index + 1..b.index - (if (b.alone) 0 else 1)) list[i].after = a.level + run[i + 1] }
    val first = readings.firstOrNull { !it.odd }; val last = readings.lastOrNull()
    if (first != null && !first.typed) {
        val from = first.at - BACK_DAYS * 86_400_000L
        for (i in first.index - (if (first.alone) 0 else 1) downTo 0) { val v = first.level + run[i + 1]; if (v < 0 || list[i].at < from) break; list[i].after = v }
    }
    var state = if (last == null) BookNow.NONE else BookNow.SAID; var now = last?.paise; var into = 0L; var out = 0L; var since = 0
    if (last != null) for (i in last.index + 1 until list.size) {
        val e = list[i]; if (e.twice) { e.after = if (state == BookNow.LOST) null else now; continue }
        since++; if (e.into) into += e.paise else out += e.paise
        val v = last.level + run[i + 1]
        if (state != BookNow.LOST && v >= 0) { state = BookNow.COUNTED; now = v; e.after = v } else { state = BookNow.LOST; now = last.paise }
    }
    if (last != null && state == BookNow.LOST) for (i in last.index + 1 until list.size) list[i].after = null
    for (r in readings) if (!r.alone) list[r.index].let { it.after = r.paise; it.bankSaid = true; it.unseen = r.shift }
    val word = last?.let { r -> LastWord(r.paise, if (r.alone) r.at else list[r.index].row.ms.takeIf { it > 0 } ?: r.at, r.typed, if (r.alone) null else list[r.index]).also { if (r.alone) it.unseen = r.shift } }

    // The account's way through time, for the line, the months' ends and what a month opened with.
    val points = ArrayList<Passbook.Point>(); var k = 0; val firstAt = first?.index ?: Int.MAX_VALUE; val lastAt = last?.index ?: -1
    for (i in -1 until list.size) {
        if (i >= 0) { val e = list[i]; points += Passbook.Point(Dates.fmtMs(e.at), e.after, e.bankSaid, i in firstAt..lastAt, e) }
        while (k < readings.size && readings[k].index <= i) { val r = readings[k++]; if (r.alone) points += Passbook.Point(Dates.fmtMs(r.at), r.paise, true, true, null) }
    }
    return Passbook(list.asReversed().sortedWith(compareByDescending<BookEntry> { it.date }.thenByDescending { it.at }), word, state, now, into, out, since, readings.count { it.shift != 0L }, points, today)
}

/** Marks where money moved unseen ([Reading.shift]) and the figures that only came in the wrong order ([Reading.odd]). */
private fun settle(readings: List<Reading>) {
    if (readings.isEmpty()) return
    var i = 1; var level = readings[0].level
    while (i < readings.size) {
        val r = readings[i]
        if (abs(r.level - level) < RUPEE) { level = r.level; i++; continue }
        // Yours: it puts right whatever went before, so it is no gap. The payments since the bank's last figure are then unsure.
        if (r.typed) { level = r.level; i++; continue }
        val near = (i + 1 until readings.size).takeWhile { it <= i + SETTLES_IN && readings[it].at - r.at <= SETTLES_MS && !readings[it].typed }
        val back = near.firstOrNull { abs(readings[it].level - level) < RUPEE }
        if (back != null) { for (j in i until back) readings[j].odd = true; i = back; continue }
        // A new level: the first that two figures in a row agree on.
        val held = (listOf(i) + near).firstOrNull { it + 1 < readings.size && !readings[it + 1].typed && abs(readings[it + 1].level - readings[it].level) < RUPEE } ?: i
        for (j in i until held) readings[j].odd = true
        r.shift = readings[held].level - level; level = readings[held].level
        i = held + 1
    }
}

/**
 * Two payments a moment apart whose messages came the wrong way round: the first one's balance starts from what the second one left.
 * They change places, so the list, the sums and the last balance follow what really happened.
 */
private fun inOrder(oldestFirst: List<BookEntry>, account: String): List<BookEntry> {
    val l = oldestFirst.toMutableList(); val bal = HashMap<BookEntry, Long?>(); l.forEach { bal[it] = balanceIn(it, account) }
    fun follows(a: BookEntry, b: BookEntry): Boolean { val left = bal[a] ?: return false; val then = bal[b] ?: return false; return abs(then - b.flow - left) < RUPEE }
    repeat(3) {
        var moved = false
        for (i in 0 until l.size - 1) { val a = l[i]; val b = l[i + 1]
            if (b.at - a.at <= SETTLES_MS && a.date == b.date && follows(b, a) && !follows(a, b)) { l[i] = b; l[i + 1] = a; val t = a.at; a.at = b.at; b.at = t; moved = true } }
        if (!moved) return l
    }
    return l
}

/** The balance in a payment's own message, read as the inbox reader does. A card's or a loan's figure is not this account's money. */
private fun balanceIn(e: BookEntry, account: String): Long? {
    val r = e.row
    if (r.account != account || r.source == "manual" || r.raw.isBlank() || Parser.isLoanAccountText(r.raw)) return null
    return Parser.balanceFromTxn(r.raw)?.let(::paiseOf)
}

/** Everything that moved money in or out of [account], oldest first. [typedAt]: when a balance was typed, if it is yours. */
internal fun bookEntries(rows: List<Row>, account: String, typedAt: Long? = null): List<BookEntry> {
    val pairs = pairMoves(rows.filter { it.kind == Kind.TRANSFER })
    val out = ArrayList<BookEntry>(); val parts = LinkedHashMap<String, ArrayList<Row>>()
    for (r in rows) {
        val own = r.account == account
        // Told only by the other account's bank: the same move, seen from this side.
        if (!own && (r.kind != Kind.TRANSFER || r.counterparty != account || pairs[r.id]?.account == account)) continue
        if (own && '#' in r.id) { parts.getOrPut(r.id.substringBefore('#')) { ArrayList() } += r; continue }
        out += BookEntry(r, r.paise, (r.direction == Dir.CREDIT) == own, if (own) pairs[r.id]?.account else r.account, bookAt(r, typedAt))
    }
    // The parts of one payment were one movement at the bank. The part that isn't lent stands for it.
    for (ps in parts.values) { val lead = ps.firstOrNull { it.kind != Kind.LENT } ?: ps.first(); out += BookEntry(lead, ps.sumOf { it.paise }, lead.direction == Dir.CREDIT, pairs[lead.id]?.account, bookAt(lead, typedAt)) }
    return out.sortedBy { it.at }
}

/**
 * When a payment happened, for the order of the sums: when its message arrived. One you added counts on the day you gave it, so a
 * forgotten payment of last week isn't taken off this week's balance; but a balance you typed is as of that moment, and what you add after it is counted.
 */
private fun bookAt(r: Row, typedAt: Long?): Long {
    if (r.ms > 0 && (r.source != "manual" || (typedAt != null && r.ms > typedAt) || Dates.fmtMs(r.ms) == r.date)) return r.ms
    val s = TxnTime.secondsOf(r).let { if (it < 0 || r.source == "manual") 12 * 3600 else it }
    return Dates.parse(r.date).timeInMillis + s * 1000L
}

/** A page of the passbook: one month, with what came in and went out, and what it opened with. */
internal class BookMonth(val month: String, val from: String, val to: String, val entries: List<BookEntry>, val opened: BookPoint?) {
    val into: Long = entries.sumOf { maxOf(it.flow, 0L) }
    val out: Long = entries.sumOf { maxOf(-it.flow, 0L) }
}

/** The months from this one back to the first payment, empty ones too; with [shown] only those that hold one of them. */
internal fun bookMonths(book: Passbook, today: String, shown: List<BookEntry>? = null): List<BookMonth> {
    val by = (shown ?: book.entries).groupBy { MonthCycle.monthOf(it.date) }; val now = MonthCycle.monthOf(today)
    val months = if (shown != null) by.keys.sortedDescending() else { val first = by.keys.minOrNull() ?: return emptyList(); val newest = maxOf(now, by.keys.max()); generateSequence(newest) { Dates.shiftMonth(it, -1) }.takeWhile { it >= first }.toList() }
    return months.map { m -> val (a, b) = MonthCycle.range(m); BookMonth(m, a, b, by[m].orEmpty(), if (shown == null && by[m] != null) book.before(a) else null) }
}

internal enum class BookFilter { ALL, OUT, IN, TO_NAME }

internal fun bookPicked(entries: List<BookEntry>, f: BookFilter, query: String, matches: (BookEntry, String) -> Boolean): List<BookEntry> {
    val q = query.trim().lowercase()
    return entries.filter { e -> (when (f) { BookFilter.ALL -> true; BookFilter.OUT -> !e.into; BookFilter.IN -> e.into; BookFilter.TO_NAME -> isUnnamed(e.row) }) && (q.isEmpty() || matches(e, q)) }
}

/** The balance at the end of each of the last twelve months, oldest first; this month's is now. */
internal class BookBar(val month: String, val point: BookPoint?)
internal fun bookBars(book: Passbook, today: String): List<BookBar> {
    val now = MonthCycle.monthOf(today)
    return (11 downTo 0).map { n -> val m = Dates.shiftMonth(now, -n)
        BookBar(m, if (n == 0) (if (book.state == BookNow.NONE || book.state == BookNow.LOST) null else BookPoint(book.now!!, book.state == BookNow.SAID)) else book.on(MonthCycle.range(m).second)) }
}

// ---- its words ----

/** "at 1:05 PM", "yesterday", "on 18 Dec", with the year when it isn't this one. */
internal fun bookWhen(ms: Long, today: String): String = when (val d = Dates.fmtMs(ms)) {
    today -> "at " + updatedWhen(ms, today).replace(' ', '\u00a0'); Dates.shiftDays(today, -1) -> "yesterday"
    else -> "on " + homeDate(d, today).replace(' ', '\u00a0')
}

/** The line under the big figure that says where it comes from. */
internal fun bookSource(b: Passbook, today: String, say: (Long) -> String): String {
    val w = b.word ?: return "Your bank hasn’t sent a balance yet. It fills in with the first SMS that has one."
    val at = bookWhen(w.ms, today); val age = Dates.daysBetween(w.date, today); val old = if (age > 13) ", $age\u00a0days\u00a0ago" else ""
    return when {
        b.state == BookNow.LOST -> (if (w.typed) "You typed this $at" else "Your bank’s last word, $at$old") + ". The payments since then come to more, so some money in is missing."
        w.typed -> if (b.state == BookNow.COUNTED) "Counted from the " + say(w.paise) + " you typed $at" else "You typed this $at"
        b.state == BookNow.COUNTED -> "Counted from " + say(w.paise) + ", your bank’s last word $at$old"
        else -> "From your bank’s SMS $at$old"
    }
}

/** What stands where money moved without a message. */
internal fun bookGapWords(unseen: Long, say: (Long) -> String): String = say(abs(unseen)) + (if (unseen > 0) " came in" else " went out") + " around here without an SMS"
