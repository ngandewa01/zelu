package com.koolicream.zelu

/**
 * One money-out you know is coming: an EMI, school fees, the maid. [every] is how many months apart it falls (1 monthly,
 * 3 quarterly, 6 half-yearly, 12 yearly); [months] are the months it is due in (1-12, empty for monthly); [day] its day.
 * [payee] links it to your payments, so one to that payee in a due month marks it paid.
 */
data class FixedItem(
    val id: String, val name: String, val amount: Double, val every: Int, val months: Set<Int>, val day: Int, val payee: String = "",
)

/** The fixed plan's sums: what to set aside each month, what is due when, and what is already paid. */
object FixedPlan {
    /** This item's share of each month: ₹30,000 a quarter is ₹10,000 a month. */
    fun share(i: FixedItem): Double = i.amount / i.every.coerceAtLeast(1)

    /** The one number to move to your bills account on salary day. */
    fun setAside(items: List<FixedItem>): Double = items.sumOf { share(it) }

    /** Whether [i] falls in [month] ("2026-11"). */
    fun dueIn(i: FixedItem, month: String): Boolean = i.every <= 1 || (month.substring(5, 7).toIntOrNull() ?: 0) in i.months

    /** The months a new item falls in, from the first one: quarterly from April is Apr, Jul, Oct, Jan. */
    fun monthsFrom(every: Int, first: Int): Set<Int> =
        if (every <= 1) emptySet() else (0 until 12 / every).map { ((first - 1 + it * every) % 12) + 1 }.toSet()

    /** The payment that paid [i] in [month]: money out to its payee that month, if it has one. */
    fun paidBy(i: FixedItem, month: String, rows: List<Row>): Row? {
        if (i.payee.isBlank()) return null
        return rows.firstOrNull { r ->
            r.direction == Dir.DEBIT && r.date.startsWith(month) && (r.counterparty ?: "").contains(i.payee, ignoreCase = true)
        }
    }

    /** The next month (from [month] on) that [i] is due in. */
    fun nextDue(i: FixedItem, month: String): String {
        var m = month
        repeat(12) { if (dueIn(i, m)) return m; m = Dates.shiftMonth(m, 1) }
        return month
    }

    /** What falls due in each of the 12 months from [month]: the quarter months stand out against the set-aside line. */
    fun yearAhead(items: List<FixedItem>, month: String): List<Pair<String, Double>> =
        (0 until 12).map { k -> Dates.shiftMonth(month, k) }.map { m -> m to items.filter { dueIn(it, m) }.sumOf { it.amount } }
}
