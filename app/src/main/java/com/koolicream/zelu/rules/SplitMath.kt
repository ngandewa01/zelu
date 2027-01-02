package com.koolicream.zelu

// The split screen's sums (approved split mock): everyone's part by Equally, Amounts or Shares, what is left to assign, and, once a
// payment is split, what each person has paid back of their share. Plain logic, no screen.

internal enum class SplitMode { EQUAL, AMOUNTS, SHARES }

/** Equally between [n] people, you first: the others pay whole rupees, you take what is left over. */
internal fun equalParts(total: Long, n: Int): List<Long> {
    if (n <= 0) return emptyList()
    val (mine, others) = equalShares(total, n - 1)
    return listOf(mine) + others
}

/**
 * By shares, you first: each of the others pays their part of [total] in whole rupees (paise when a part is under one rupee),
 * you take what is left over. Null when no one has a share.
 */
internal fun shareParts(total: Long, shares: List<Int>): List<Long>? {
    val all = shares.sumOf { it.coerceAtLeast(0) }
    if (shares.isEmpty() || all <= 0) return null
    val others = shares.drop(1).map { s ->
        val exact = total * s.coerceAtLeast(0) / all
        if (exact >= 100) exact / 100 * 100 else exact
    }
    return listOf(total - others.sum()) + others
}

/** What is still to be given to someone: positive while short, negative when the parts come to more than [total]. */
internal fun leftToAssign(total: Long, parts: List<Long>): Long = total - parts.sum()

/** Save is open once every rupee has a person and someone besides you has a part. [parts]: you first. */
internal fun canSaveSplit(total: Long, parts: List<Long>): Boolean =
    parts.size >= 2 && parts.all { it >= 0 } && leftToAssign(total, parts) == 0L && parts.drop(1).any { it > 0 }

/** The mode a saved split opens in: Equally when the shares are the equal ones, else Amounts. [others]: the others' parts. */
internal fun modeOf(total: Long, others: List<Long>): SplitMode =
    if (others.isEmpty() || equalShares(total, others.size).second == others) SplitMode.EQUAL else SplitMode.AMOUNTS

/** A category split's parts to save: the ones above zero, in order, when they add up to [total] and there are two or more. */
internal fun catSplitReady(total: Long, parts: List<Pair<String, Long>>): List<Pair<String, Long>>? {
    val kept = LinkedHashMap<String, Long>()
    parts.filter { it.second > 0 && it.first.isNotBlank() }.forEach { (c, p) -> kept[c] = (kept[c] ?: 0) + p }
    return if (kept.size >= 2 && kept.values.sum() == total) kept.map { it.key to it.value } else null
}

// ---- collected ----

/** One person's share of a split payment: how much, what is still open, and when it was settled (ms 0 when not known). */
internal class SplitOwed(val key: String, val name: String, val share: Double, val left: Double, val paidMs: Long, val paidDate: String?) {
    val paid get() = left <= 0.5
    val back get() = (share - left).coerceAtLeast(0.0)
}

/** What has come back of a payment split with people: the others' shares, and yours. */
internal class Collected(val owed: List<SplitOwed>, val yours: Double) {
    val total get() = owed.sumOf { it.share }
    val back get() = owed.sumOf { it.back }
    val paidCount get() = owed.count { it.paid }
    val waiting get() = owed.filter { !it.paid }
}

/** The collected view of the payment [baseId], from the People book, or null when it isn't split with people. */
internal fun collectedOf(book: PeopleBook, rows: List<Row>, baseId: String): Collected? {
    val mine = rows.filter { it.id.contains('#') && it.id.substringBefore('#') == baseId }
    val lent = mine.filter { it.kind == Kind.LENT }.sortedBy { it.id.substringAfter('#').toIntOrNull() ?: 0 }
    if (lent.isEmpty()) return null
    val owed = lent.map { r ->
        val key = personKey(r.counterparty)
        val left = book.open[r.id] ?: r.amount
        val by = book.paidBy[r.id]
        SplitOwed(key, book.person(key)?.name ?: (r.counterparty?.trim()?.takeIf { it.isNotEmpty() } ?: "Someone"), r.amount, left.coerceAtLeast(0.0),
            if (left <= 0.5) by?.ms ?: 0 else 0, if (left <= 0.5) by?.date else null)
    }
    return Collected(owed, mine.filter { it.kind != Kind.LENT }.sumOf { it.amount })
}

/** "Waiting on Priya S", "Waiting on Rahul and Priya S", "Waiting on 3 people"; null when everyone has paid. */
internal fun waitingWords(names: List<String>): String? = when (names.size) {
    0 -> null
    1 -> "Waiting on " + names[0]
    2 -> "Waiting on " + names[0] + " and " + names[1]
    else -> "Waiting on " + names.size + " people"
}

/** How long ago, in the mock's words: "just now", "2 min", "1 hour", "3 days"; [day] for anything a week or older. */
internal fun agoWords(ms: Long, now: Long, day: String): String {
    val min = ((now - ms) / 60_000L).coerceAtLeast(0)
    return when {
        min < 1 -> "just now"
        min < 60 -> "$min min"
        min < 60 * 24 -> (min / 60).let { if (it == 1L) "1 hour" else "$it hours" }
        min < 60 * 24 * 7 -> (min / (60 * 24)).let { if (it == 1L) "1 day" else "$it days" }
        else -> day
    }
}

/** Under a person on the collected view: "Paid 2 min ago", "Paid 26 Dec", "Paid ₹200 of ₹466", "Pending, 1 hour". */
internal fun owedLine(o: SplitOwed, now: Long, sinceMs: Long, sinceDay: String, today: String, money: (Double) -> String): String = when {
    o.paid && o.paidMs > 0 -> agoWords(o.paidMs, now, "").let { if (it.isEmpty()) "Paid " + dayMonthOrToday(o.paidDate, today) else if (it == "just now") "Paid just now" else "Paid $it ago" }
    o.paid -> "Paid " + dayMonthOrToday(o.paidDate, today)
    o.back > 0.5 -> "Paid " + money(o.back) + " of " + money(o.share)
    sinceMs > 0 -> agoWords(sinceMs, now, sinceDay).let { if (it == sinceDay) "Pending since $sinceDay" else "Pending, $it" }
    else -> "Pending since $sinceDay"
}

private fun dayMonthOrToday(d: String?, today: String) = when (d) { null -> "earlier"; today -> "today"; else -> dayMonth(d) }

/** The message the owner sends from the chat app they pick: this payment and their share. Zelu sends nothing itself. */
internal fun splitRemindText(name: String, shop: String, day: String, amount: String): String =
    "Hi " + name.trim().substringBefore(' ') + ", a reminder for your " + amount + " share of " + shop + (if (day == "today" || day == "yesterday") " $day" else " on $day") + ". Thanks!"
