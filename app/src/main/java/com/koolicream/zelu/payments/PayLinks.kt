package com.koolicream.zelu

// The payment page's and the shop page's rules: how it was paid, what it can be linked to, whose share is what, and a
// shop's visits month by month. No screen code.

/** How it was paid, from the row's own account and message: "UPI", "HDFC card", "Cash". */
internal fun payMethod(r: Row): String {
    val a = r.account.trim()
    return when {
        a.contains(" CC") -> cardSaid(AccountBook.bankOf(a) ?: "Credit")
        UPI.containsMatchIn(r.raw) -> "UPI"
        a.equals("cash", ignoreCase = true) -> "Cash"
        a.isNotEmpty() -> AccountBook.bankOf(a)?.let(::bankSaid) ?: a.split(" ").first()
        r.source == "manual" -> "Cash"
        else -> ""
    }
}
private val UPI = Regex("\\bUPI\\b", RegexOption.IGNORE_CASE)

// name@bank: a UPI ID's bank part has no dot, which is what tells it from an email address.
private val VPA = Regex("""(?<![\w.@-])[A-Za-z0-9][\w.-]{1,255}@[A-Za-z][A-Za-z0-9]{1,63}(?![\w@-]|\.[A-Za-z])""")
/** The UPI ID written in a bank message, or null when it has none. */
internal fun upiIdIn(raw: String): String? = VPA.find(raw)?.value

// ---- linking ----

private fun lower(r: Row) = r.counterparty?.trim()?.lowercase().orEmpty()
private fun nearest(t: Row) = compareBy<Row> { if (lower(it).isNotEmpty() && lower(it) == lower(t)) 0 else 1 }.thenBy { kotlin.math.abs(it.paise - t.paise) }.thenBy { kotlin.math.abs(Dates.daysBetween(it.date, t.date)) }

/** Refunds that could belong to [t]: money that came in within 30 days after it, no more than was paid, not linked elsewhere, never salary. */
internal fun refundChoices(t: Row, rows: List<Row>, linked: Set<String>): List<Row> = rows.filter {
    it.direction == Dir.CREDIT && (it.kind == Kind.INCOME || it.kind == Kind.REFUND) && it.category != "Salary" && it.id !in linked && it.paise <= t.paise && Dates.daysBetween(t.date, it.date) in 0..30
}.sortedWith(nearest(t))

/** Payments [refund] could be the refund of: within the 30 days before it and at least as large. */
internal fun purchaseChoices(refund: Row, rows: List<Row>): List<Row> = rows.filter {
    it.kind == Kind.EXPENSE && it.direction == Dir.DEBIT && it.paise >= refund.paise && Dates.daysBetween(it.date, refund.date) in 0..30
}.sortedWith(nearest(refund))

/** Payments [t] could be a second message of: the same amount the same way, within 3 days. The same name comes first. */
internal fun duplicateChoices(t: Row, rows: List<Row>): List<Row> = rows.filter {
    it.id != t.id && it.kind != Kind.IGNORE && it.direction == t.direction && it.paise == t.paise && kotlin.math.abs(Dates.daysBetween(it.date, t.date)) <= 3
}.sortedWith(nearest(t))

/** The payment made at most ten minutes before [t] with the same name and amount, and how many minutes earlier it was. */
internal fun likelyTwin(t: Row, rows: List<Row>): Pair<Row, Int>? {
    val at = TxnTime.secondsOf(t)
    if (at < 0 || t.kind != Kind.EXPENSE || lower(t).isEmpty()) return null
    return rows.asSequence().filter { it.id != t.id && it.kind == Kind.EXPENSE && it.date == t.date && it.paise == t.paise && lower(it) == lower(t) && TxnTime.secondsOf(it) >= 0 }
        .map { it to (at / 60 - TxnTime.secondsOf(it) / 60) }.filter { (r, m) -> m in 0..10 && (m > 0 || r.id < t.id) }.minByOrNull { it.second }
}

// ---- splitting ----

/** An equal split of [paise] between you and [others] people: each of them pays whole rupees and you take what is left over. */
internal fun equalShares(paise: Long, others: Int): Pair<Long, List<Long>> {
    require(others >= 0)
    val each = (paise / (others + 1)).let { if (it >= 100) it / 100 * 100 else it }
    return paise - each * others to List(others) { each }
}

/** Your part when the others' amounts are typed in, or null when they come to more than the payment. */
internal fun yourShare(paise: Long, others: List<Long>): Long? = (paise - others.sum()).takeIf { it >= 0 && others.all { o -> o >= 0 } }

// ---- a shop ----

/** Every payment with the same name going the same way, newest first. One with no name has none but itself. */
internal fun sameShop(i: PayItem, all: List<PayItem>): List<PayItem> =
    if (lower(i.row).isEmpty()) listOf(i) else all.filter { it.type == i.type && lower(it.row) == lower(i.row) }

/** What a visit adds to its shop's total: what came back for it is taken off, whenever it came back. */
internal fun shopPart(i: PayItem): Long = when (i.type) {
    PayType.OUT -> (i.out - i.refunded).coerceAtLeast(0)
    PayType.IN -> i.into
    PayType.MOVE -> 0
}

/** The shop card on a payment: this is visit number [nth], with [inMonth] visits in its month and [total] in all. */
internal class ShopCard(val nth: Int, val visits: Int, val inMonth: Int, val total: Long, val months: List<ShopMonth>)
internal class ShopMonth(val month: String, val paise: Long, val visits: Int)

private fun monthRow(visits: List<PayItem>, last: String, count: Int): List<ShopMonth> {
    val by = visits.groupBy { MonthCycle.monthOf(it.date) }
    return Analytics.monthsUpTo(last, count).map { m -> by[m].orEmpty().let { ShopMonth(m, it.sumOf(::shopPart), it.size) } }
}

/** [visits]: [sameShop] of [i]. Duplicates aside, the first visit is number 1. The six months end with this payment's own, or today's. */
internal fun shopCard(i: PayItem, visits: List<PayItem>, today: String): ShopCard {
    val real = visits.filter { it.tag != PayTag.DUPLICATE || it.id == i.id }.sortedWith(compareBy(NEWEST_FIRST) { it.row })
    val m = MonthCycle.monthOf(i.date)
    return ShopCard(real.size - real.indexOfFirst { it.id == i.id }, real.size, real.count { MonthCycle.monthOf(it.date) == m }, real.sumOf(::shopPart), monthRow(real, chartEnd(m, today, 6), 6))
}

/** The last month a shop's bars show: this month, unless the payment in hand would fall off the start. */
internal fun chartEnd(month: String, today: String, count: Int): String {
    val now = MonthCycle.monthOf(today)
    return if (month >= Analytics.monthsUpTo(now, count).first()) now else month
}

/** The shop page's bars: up to 12 months, starting at the first visit. */
internal fun shopMonths(visits: List<PayItem>, today: String): List<ShopMonth> {
    if (visits.isEmpty()) return emptyList()
    val real = visits.filter { it.tag != PayTag.DUPLICATE }.ifEmpty { visits }
    val newest = MonthCycle.monthOf(real.maxOf { it.date }); val first = MonthCycle.monthOf(real.minOf { it.date })
    val end = chartEnd(newest, today, 6)
    var n = 1
    while (n < 12 && Dates.shiftMonth(end, -(n - 1)) > first) n++
    return monthRow(real, end, n)
}
