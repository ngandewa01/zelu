package com.koolicream.zelu

// The Payments tab's rules: which payments it lists, what each one counts for, how they are filtered, searched and grouped.
// Plain sums over the app's own rows, no screen code. Amounts are whole paise, so everything here adds up exactly.

internal enum class PayType { OUT, IN, MOVE }

/** The mark on a payment, in the order they win when several apply. */
internal enum class PayTag { DUPLICATE, SPLIT, PART, REFUNDED, REFUND_LINKED, OUT_OF_BUDGET, NOT_COUNTED }

/** What the rules need to know besides the rows themselves. [refundFor]: refund id -> purchase id. */
internal data class PayFacts(
    val notCounted: Set<String> = emptySet(), val categoriesOff: Set<String> = emptySet(), val leaveOutEmi: Boolean = false,
    val refundFor: Map<String, String> = emptyMap(), val titled: Set<String> = emptySet(),
)

/**
 * One line of Payments. [paise] is the amount shown; [out] is what it adds to Spent (a linked refund takes some off) and
 * [into] what it adds to money in. [ways] is above 1 for a payment split with people; [refunded] is what came back for it.
 */
internal class PayItem(
    val row: Row, val type: PayType, val paise: Long, val out: Long, val into: Long, val tag: PayTag?,
    val ways: Int = 1, val refunded: Long = 0, val otherSide: Row? = null,
    /** What it was paid for. A duplicate shows its shop's usual one: its own was written over when it was marked. */
    val category: String = row.category,
    /** You gave this one its name yourself. */
    val titled: Boolean = false,
    /** One part of a payment split into categories: the whole payment's amount. 0 for any other payment. */
    val partOf: Long = 0,
) {
    val id: String get() = row.id
    val date: String get() = row.date
    val baseId: String get() = row.id.substringBefore('#')
    /** Zelu could not tell what it was: the "What was this?" ones. */
    val unnamed: Boolean get() = isUnnamed(row)
    val counts: Boolean get() = out != 0L || into != 0L
    /** The account the money left and the one it reached, for a move between your own accounts. */
    val from: String get() = if (row.direction == Dir.DEBIT) row.account else otherSide?.account.orEmpty()
    val to: String get() = if (row.direction == Dir.DEBIT) otherSide?.account.orEmpty() else row.account
}

internal fun isUnnamed(r: Row): Boolean = r.kind == Kind.EXPENSE && r.category == "Unknown"

internal const val DUPLICATE = "Duplicate"

/** Listed: everything but the rows Zelu hides by itself. One you switched off, marked as a duplicate or budgeted out stays, marked. */
internal fun isListed(r: Row, f: PayFacts): Boolean =
    r.kind != Kind.IGNORE || r.id in f.notCounted || r.id in FrozenRows.was || r.category == DUPLICATE || r.category in f.categoriesOff

/** Every payment as Payments shows it, newest first: a split with people is one line, so is a move between your accounts. */
internal fun payItems(rows: List<Row>, facts: PayFacts): List<PayItem> {
    val listed = rows.filter { isListed(it, facts) }
    val shares = listed.filter { it.id.contains('#') }.groupBy { it.id.substringBefore('#') }
    val withPeople = shares.filterValues { ps -> ps.any { it.kind == Kind.LENT } && ps.any { it.kind != Kind.LENT } }
    // Split into categories: each part is a line of its own, in its own category, and knows the whole.
    val wholes = shares.filterValues { ps -> ps.size > 1 && ps.none { it.kind == Kind.LENT } }.mapValues { (_, ps) -> ps.sumOf { it.paise } }
    val back = HashMap<String, Long>()
    val byId = rows.associateBy { it.id }
    for ((refund, purchase) in facts.refundFor) byId[refund]?.takeIf { Analytics.isPairedRefund(it) }?.let { back[purchase] = (back[purchase] ?: 0) + it.paise }
    val otherSide = pairMoves(listed.filter { it.kind == Kind.TRANSFER })
    val out = ArrayList<PayItem>()
    for (r in listed) {
        val parts = withPeople[r.id.substringBefore('#')]
        if (parts != null && r.kind == Kind.LENT) continue
        val move = otherSide[r.id]
        if (move != null && r.direction == Dir.CREDIT) continue
        out += payItem(r, parts, back[r.id] ?: back[r.id.substringBefore('#')] ?: 0, move, facts, if (r.kind == Kind.IGNORE && r.category == DUPLICATE) usualCategory(r, rows) else r.category,
            if (r.id.contains('#')) wholes[r.id.substringBefore('#')] ?: 0 else 0)
    }
    return out.sortedWith(compareBy(NEWEST_FIRST) { it.row })
}

private fun payItem(r: Row, parts: List<Row>?, back: Long, move: Row?, f: PayFacts, category: String, partOf: Long = 0): PayItem {
    val type = when (r.kind) {
        Kind.TRANSFER -> PayType.MOVE
        Kind.INCOME, Kind.REFUND, Kind.BORROWED -> PayType.IN
        Kind.EXPENSE, Kind.LENT, Kind.INVEST -> PayType.OUT
        Kind.IGNORE -> if (r.direction == Dir.DEBIT) PayType.OUT else PayType.IN
    }
    val switchedOff = r.id in f.notCounted
    val emiOff = f.leaveOutEmi && r.kind == Kind.EXPENSE && r.category == "EMI"
    val paired = Analytics.isPairedRefund(r)
    val out = when { emiOff || switchedOff -> 0L; r.kind == Kind.EXPENSE -> r.paise; paired -> -r.paise; else -> 0L }
    val into = if (!switchedOff && (r.kind == Kind.INCOME || (r.kind == Kind.REFUND && !paired))) r.paise else 0L
    val tag = when {
        r.kind == Kind.IGNORE && r.category == DUPLICATE -> PayTag.DUPLICATE
        parts != null -> PayTag.SPLIT
        partOf > 0 && !switchedOff -> PayTag.PART
        back > 0 -> PayTag.REFUNDED
        paired && !switchedOff -> PayTag.REFUND_LINKED
        emiOff || (r.kind == Kind.IGNORE && !switchedOff) -> PayTag.OUT_OF_BUDGET
        type != PayType.MOVE && out == 0L && into == 0L -> PayTag.NOT_COUNTED
        else -> null
    }
    return PayItem(r, type, parts?.sumOf { it.paise } ?: r.paise, out, into, tag, parts?.size ?: 1, back, move, category, r.id.substringBefore('#') in f.titled, partOf)
}

/** Marking a duplicate writes over what the payment was. The newest other payment to the same name still tells; empty when there is none. */
private fun usualCategory(r: Row, rows: List<Row>): String {
    val name = r.counterparty?.trim()?.lowercase()?.takeIf { it.isNotEmpty() } ?: return ""
    return rows.filter { it.kind == Kind.EXPENSE && it.category != "Unknown" && it.counterparty?.trim()?.lowercase() == name }.maxByOrNull { it.date }?.category ?: ""
}

/** The two messages of one move between your own accounts: the same amount out of one and into another, a day apart at most. */
internal fun pairMoves(moves: List<Row>): Map<String, Row> {
    val pairs = HashMap<String, Row>()
    val arrivals = moves.filter { it.direction == Dir.CREDIT }.groupBy { it.paise }
    for (o in moves.filter { it.direction == Dir.DEBIT }.newestFirst()) {
        val i = arrivals[o.paise].orEmpty().filter { it.id !in pairs && it.account.isNotBlank() && it.account != o.account && kotlin.math.abs(Dates.daysBetween(o.date, it.date)) <= 1 }
            .minByOrNull { kotlin.math.abs(Dates.daysBetween(o.date, it.date)) * 86_400L + kotlin.math.abs(TxnTime.secondsOf(o) - TxnTime.secondsOf(it)) } ?: continue
        pairs[o.id] = i; pairs[i.id] = o
    }
    return pairs
}

/** What the top of the screen says of a period: Spent, money in, and how many payments (moves between your accounts aside). */
internal class PayTotals(val spent: Long, val into: Long, val count: Int)
internal fun payTotals(items: List<PayItem>) = PayTotals(items.sumOf { it.out }.coerceAtLeast(0), items.sumOf { it.into }, items.count { it.type != PayType.MOVE })

// ---- chips, search and filters ----

/** What is picked on Payments. [chip]: a category, [MONEY_IN], or null for All. */
internal data class PayPick(
    val chip: String? = null, val query: String = "", val unnamedOnly: Boolean = false, val peopleOnly: Boolean = false,
    val accounts: Set<String> = emptySet(), val largestFirst: Boolean = false,
) {
    /** Anything that can hide a payment. */
    val narrows: Boolean get() = chip != null || query.isNotBlank() || unnamedOnly || peopleOnly || accounts.isNotEmpty()
    /** The filters shown as removable words under the chips. */
    val words: Int get() = (if (unnamedOnly) 1 else 0) + (if (peopleOnly) 1 else 0) + accounts.size + (if (largestFirst) 1 else 0)
}
internal const val MONEY_IN = "Money in"

/** The category chips: what the period was spent on, biggest first, then money in when there was some. */
internal fun payChips(items: List<PayItem>): List<String> {
    val sums = LinkedHashMap<String, Long>()
    for (i in items) if (i.out != 0L && !i.unnamed) sums[i.row.category] = (sums[i.row.category] ?: 0) + i.out
    return sums.entries.filter { it.value > 0 }.sortedByDescending { it.value }.map { it.key } + (if (items.any { it.type == PayType.IN }) listOf(MONEY_IN) else emptyList())
}

/** [people]: names of those you split with, lend to or borrow from. [note]: the note on a payment, by its id. [words]: from [searchWords], when they are ready. */
internal fun payPicked(items: List<PayItem>, p: PayPick, people: Set<String> = emptySet(), words: Map<String, String>? = null, note: (String) -> String? = { null }): List<PayItem> {
    val q = payQuery(p.query)
    val kept = items.filter { i ->
        (p.chip == null || (if (p.chip == MONEY_IN) i.type == PayType.IN else i.type != PayType.MOVE && i.row.category == p.chip && (i.type == PayType.OUT || i.tag == PayTag.REFUND_LINKED))) &&
            (!p.unnamedOnly || i.unnamed) && (!p.peopleOnly || isWithPerson(i, people)) &&
            (p.accounts.isEmpty() || i.row.account in p.accounts || i.otherSide?.account in p.accounts) &&
            (q.isEmpty || q.fits(i, note(i.baseId), words?.get(i.id)))
    }
    return if (p.largestFirst) kept.sortedByDescending { it.paise } else kept
}

internal fun isWithPerson(i: PayItem, people: Set<String>): Boolean =
    i.ways > 1 || i.row.kind == Kind.LENT || i.row.kind == Kind.BORROWED || isPerson(i, people)
/** The name on it is a person's, not a shop's: one makes payments to a person and visits to a shop. */
internal fun isPerson(i: PayItem, people: Set<String>): Boolean = i.row.counterparty?.trim()?.lowercase() in people

private val NOT_A_PERSON = Regex("(?i)\\b(salary|payroll|refund|reversal|reversed|cashback|interest|dividend|ltd|limited|pvt|private|bank|insurance|technologies|solutions|services|corp|inc|llp|nach|ach|ecs|pay ?out|settlement|rewards?)\\b")

/**
 * Money that came in from a person, not a company: Zelu can't tell if it is income or your own money coming back,
 * so it asks each time (approved page, Payments). A name of one to four plain words on a UPI credit, or one you lent to or split with.
 */
internal fun fromPerson(r: Row, people: Set<String>): Boolean {
    if (r.direction != Dir.CREDIT || r.kind != Kind.INCOME) return false
    val n = r.counterparty?.trim().orEmpty()
    if (n.isEmpty()) return false
    if (n.lowercase() in people) return true
    if (NOT_A_PERSON.containsMatchIn(n) || NOT_A_PERSON.containsMatchIn(r.category)) return false
    val words = n.split(Regex("\\s+")).filter { it.isNotEmpty() }
    return words.size in 1..4 && words.all { w -> w.all { it.isLetter() || it == '.' } } && Regex("(?i)\\bupi\\b").containsMatchIn(r.raw)
}

/** A name that reads as a person's: one to four plain words, none of them a company's or a bank's word. */
internal fun personLikeName(n: String?): Boolean {
    val t = n?.trim().orEmpty(); if (t.isEmpty() || NOT_A_PERSON.containsMatchIn(t)) return false
    val words = t.split(Regex("\\s+")).filter { it.isNotEmpty() }
    return words.size in 1..4 && words.all { w -> w.all { it.isLetter() || it == '.' } }
}

/** People you paid by UPI (a person's name on a UPI payment, not a shop's), most paid first, each written as first seen. */
internal fun upiPeople(rows: List<Row>, isBrand: (String) -> Boolean = { false }): List<String> {
    val count = HashMap<String, Int>(); val shown = HashMap<String, String>()
    for (r in rows) {
        val n = r.counterparty?.trim() ?: continue
        if (r.direction != Dir.DEBIT || r.kind == Kind.LENT || !personLikeName(n) || !UPI_WORD.containsMatchIn(r.raw) || isBrand(n)) continue
        val k = n.lowercase(); count[k] = (count[k] ?: 0) + 1; shown.putIfAbsent(k, n)
    }
    return count.entries.sortedByDescending { it.value }.map { shown.getValue(it.key) }
}
private val UPI_WORD = Regex("(?i)\\bupi\\b")

/** People Zelu knows by name, in small letters: everyone you lent to, borrowed from or split with, and your groups. */
internal fun knownPeople(rows: List<Row>, groups: Collection<Collection<String>> = emptyList()): Set<String> =
    (rows.asSequence().filter { it.kind == Kind.LENT || it.kind == Kind.BORROWED }.mapNotNull { it.counterparty } + groups.asSequence().flatten())
        .map { it.trim().lowercase() }.filter { it.isNotEmpty() }.toSet()

/** [q] in small letters: part of the name, category, account, note or way of paying, or the start of the amount. */
internal fun paySearch(i: PayItem, q: String, note: String?, words: String? = null): Boolean =
    (words ?: wordsOf(i, note)).contains(q) || amountStarts(i.paise, q) || (i.paise != i.row.paise && amountStarts(i.row.paise, q))

/**
 * A search as old Zelu read it: what it asks of the amount ("over 500", "under 100", "above 2k", "below ₹300", "500-1000",
 * "between 500 and 1000") and the words left, each of which has to be in the name, category, note, account or way of paying.
 * [lo] and [hi] are in paise and both count ("over 500" is from ₹500.01).
 */
internal class PayQuery(val words: List<String>, val lo: Long?, val hi: Long?) {
    val isEmpty: Boolean get() = words.isEmpty() && lo == null && hi == null
    val hasAmount: Boolean get() = lo != null || hi != null
    fun fits(i: PayItem, note: String?, seen: String? = null): Boolean {
        val p = i.paise
        if (lo != null && p < lo) return false
        if (hi != null && p > hi) return false
        if (words.isEmpty()) return true
        val all = seen ?: wordsOf(i, note)
        return words.all { w -> all.contains(w) || amountStarts(p, w) || (p != i.row.paise && amountStarts(i.row.paise, w)) }
    }
    /** How the amount part was read, for the line over the results: "Over ₹500", "Under ₹100", "₹500 to ₹1,000". */
    val said: String? get() = when {
        lo != null && hi != null -> money(lo / 100.0) + " to " + money(hi / 100.0)
        lo != null -> "Over " + money((lo - 1) / 100.0)
        hi != null -> "Under " + money((hi + 1) / 100.0)
        else -> null
    }
}

private const val NUM = """(?:₹|rs\.?|inr)?\s*(\d[\d,]*(?:\.\d+)?)\s*(k|l|lakh|lakhs)?\b"""
private val RANGE = Regex("""(?:between\s+)?$NUM\s*(?:-|–|to|and)\s*$NUM""")
private val OVER = Regex("""(?:over|above|more than|greater than|at least|min|>=?|≥)\s*$NUM""")
private val UNDER = Regex("""(?:under|below|less than|at most|upto|up to|max|<=?|≤)\s*$NUM""")
/** Words that join an amount to the rest and mean nothing alone. */
private val JOINS = setOf("and", "&", "with", "of", "for", "amount", "rs", "₹")

private fun paiseOfSaid(n: String, unit: String): Long? {
    val v = n.replace(",", "").toDoubleOrNull() ?: return null
    val times = when (unit) { "k" -> 1_000.0; "l", "lakh", "lakhs" -> 100_000.0; else -> 1.0 }
    return Math.round(v * times * 100)
}

internal fun payQuery(query: String): PayQuery {
    var rest = query.trim().lowercase()
    var lo: Long? = null; var hi: Long? = null
    RANGE.find(rest)?.let { m -> val a = paiseOfSaid(m.groupValues[1], m.groupValues[2]); val b = paiseOfSaid(m.groupValues[3], m.groupValues[4])
        if (a != null && b != null) { lo = minOf(a, b); hi = maxOf(a, b); rest = rest.removeRange(m.range) } }
    if (lo == null) OVER.find(rest)?.let { m -> paiseOfSaid(m.groupValues[1], m.groupValues[2])?.let { lo = it + 1; rest = rest.removeRange(m.range) } }
    if (hi == null) UNDER.find(rest)?.let { m -> paiseOfSaid(m.groupValues[1], m.groupValues[2])?.let { hi = (it - 1).coerceAtLeast(0); rest = rest.removeRange(m.range) } }
    val amount = lo != null || hi != null
    // "1,59" stays one word (the start of ₹1,590); a comma only ends a word.
    val words = rest.split(Regex("\\s+")).map { it.trim(',', ' ') }.filter { it.isNotEmpty() && !(amount && it in JOINS) }
    return PayQuery(words, lo, hi)
}

/** What a search reads of each payment, by its id. A search goes through every month, so this is made once and not at every letter. */
internal fun searchWords(items: List<PayItem>, note: (String) -> String?): Map<String, String> = items.associate { it.id to wordsOf(it, note(it.baseId)) }

private fun wordsOf(i: PayItem, note: String?): String {
    val r = i.row
    return listOf(r.counterparty.orEmpty(), if (r.counterparty.isNullOrBlank()) r.category else "", catName(r.category), note.orEmpty(), r.account, AccountBook.displayName(r.account), AccountBook.bankOf(r.account)?.let(::bankSaid).orEmpty(),
        i.otherSide?.account.orEmpty(), payMethod(r), if (r.source == "manual") r.raw else "").joinToString("\n").lowercase()
}

/** "375", "1,2" and "₹60.5" find amounts that start so. */
internal fun amountStarts(paise: Long, q: String): Boolean {
    val num = q.replace(",", "").replace("₹", "").replace("rs.", "").replace("rs", "").trim()
    if (num.isEmpty() || !num.all { it.isDigit() || it == '.' } || num.count { it == '.' } > 1) return false
    val whole = (paise / 100).toString()
    return if ('.' in num) (whole + "." + (paise % 100).toString().padStart(2, '0')).startsWith(num) else whole.startsWith(num)
}

// ---- days ----

/** A day of the list. Its heading shows [spent], or [into] on a day with nothing spent, or nothing. */
internal class PayDay(val date: String, val items: List<PayItem>) {
    val spent: Long = items.sumOf { it.out }.coerceAtLeast(0)
    val into: Long = items.sumOf { it.into }
}
internal fun payDays(newestFirst: List<PayItem>): List<PayDay> = newestFirst.groupBy { it.date }.map { (d, l) -> PayDay(d, l) }

/** "Today", "Yesterday", "Wed 16 Dec", and the year when it isn't this one. */
internal fun payDayName(date: String, today: String): String = when (date) {
    today -> "Today"
    Dates.shiftDays(today, -1) -> "Yesterday"
    else -> weekday(date) + " " + dayMonth(date) + (if (date.take(4) != today.take(4)) " " + date.take(4) else "")
}
/** The short form over the time when the list is by size: "Today", "Yest.", "18 Dec". */
internal fun payDayShort(date: String, today: String): String = when (date) { today -> "Today"; Dates.shiftDays(today, -1) -> "Yest."; else -> dayMonth(date) }

internal fun weekday(date: String): String = listOf("Sun", "Mon", "Tue", "Wed", "Thu", "Fri", "Sat")[Dates.parse(date).get(java.util.Calendar.DAY_OF_WEEK) - 1]

/** One bar of the day strip. */
internal class StripDay(val date: String, val paise: Long, val future: Boolean)
internal fun stripDays(from: String, to: String, picked: List<PayItem>, moneyIn: Boolean, today: String): List<StripDay> {
    val sums = HashMap<String, Long>()
    for (i in picked) sums[i.date] = (sums[i.date] ?: 0) + (if (moneyIn) i.into else i.out)
    return (0..Dates.daysBetween(from, to)).map { n ->
        val d = Dates.shiftDays(from, n)
        StripDay(d, (sums[d] ?: 0).coerceAtLeast(0), d > today)
    }
}

/**
 * What a full bar of the strip stands for: the most spent on any day in view. [seen] pairs an amount with how much of its bar shows,
 * 0 to 1. A bar sliding in or out counts by how far in it is, on a ratio scale, so the others grow and shrink with the finger and
 * never jump.
 */
internal fun stripTop(seen: List<Pair<Double, Float>>): Double {
    val bars = seen.filter { it.first > 0 && it.second > 0f }
    val whole = bars.filter { it.second >= 1f }.maxOfOrNull { it.first } ?: bars.minOfOrNull { it.first } ?: return 0.0
    return bars.maxOf { (v, part) -> if (v <= whole) v else whole * Math.pow(v / whole, part.toDouble()) }.coerceAtLeast(whole)
}

/** A bar's height in dp: 72 for [top], at least 14 for any spending and always more for more, 10 for none. */
internal fun stripBar(amount: Double, top: Double): Float {
    if (amount <= 0 || top <= 0) return 10f
    val part = (amount / top).coerceIn(0.0, 1.0).toFloat()
    return maxOf(14f + 10f * part, 72f * part)
}

/**
 * The one line that stands for the filter, as on the approved page (9): "All payments", or what is chosen instead ("Groceries",
 * "Money in", "HDFC •• 2468"), and "+2" when more is. [account] gives an account's short name.
 */
internal fun payLine(p: PayPick, account: (String) -> String, category: (String) -> String): String {
    val parts = listOfNotNull(p.chip?.let { if (it == MONEY_IN) it else category(it) }, "To name".takeIf { p.unnamedOnly }, "People".takeIf { p.peopleOnly }) +
        p.accounts.map(account) + listOfNotNull("Largest first".takeIf { p.largestFirst })
    return when (parts.size) { 0 -> "All payments"; 1 -> parts[0]; else -> parts[0] + " +" + (parts.size - 1) }
}
