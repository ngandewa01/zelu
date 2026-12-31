package com.koolicream.zelu

/**
 * One money-out you know is coming: an EMI, school fees, the maid. [every] is how many months apart it falls (1 monthly,
 * 3 quarterly, 6 half-yearly, 12 yearly); [months] are the months it is due in (1-12, empty for monthly); [day] its day.
 * [payee] links it to your payments, so one to that payee in a due month marks it paid.
 */
data class FixedItem(
    val id: String, val name: String, val amount: Double, val every: Int, val months: Set<Int>, val day: Int, val payee: String = "",
    /** Money you put away (a SIP, a saving), shown in its own Savings group. */
    val save: Boolean = false,
    /** The month of the last payment ("2027-05") for a loan that ends; blank when it runs on. */
    val ends: String = "",
)

/** The fixed plan's sums: what to set aside each month, what is due when, and what is already paid. */
object FixedPlan {
    /** This item's share of each month, from the months it is really due in: ₹30,000 a quarter is ₹10,000 a month, and
     *  "yearly" fees due in May and Nov count twice a year. */
    fun share(i: FixedItem): Double =
        if (i.every <= 1) i.amount else i.amount * i.months.size.coerceAtLeast(1) / 12.0

    /** The one number to move to your bills account on salary day. */
    fun setAside(items: List<FixedItem>): Double = items.filter { live(it, Dates.todayMonth()) }.sumOf { share(it) }

    /** Whether [i] still runs in [month]: a loan stops after its last EMI. */
    fun live(i: FixedItem, month: String): Boolean = i.ends.isBlank() || month <= i.ends

    /** Whether [i] falls in [month] ("2026-11"). */
    fun dueIn(i: FixedItem, month: String): Boolean = live(i, month) && (i.every <= 1 || (month.substring(5, 7).toIntOrNull() ?: 0) in i.months)

    /** The months a new item falls in, from the first one: quarterly from April is Apr, Jul, Oct, Jan. */
    fun monthsFrom(every: Int, first: Int): Set<Int> =
        if (every <= 1) emptySet() else (0 until 12 / every).map { ((first - 1 + it * every) % 12) + 1 }.toSet()

    /** The payment that paid [i] in [month]: money out to its payee that month, for most of the amount. ₹200 for tea to
     *  the person you pay ₹20,000 rent is not the rent. */
    fun paidBy(i: FixedItem, month: String, rows: List<Row>): Row? {
        if (i.payee.isBlank()) return null
        // Paid a few days early counts: January's rent paid on 31 December pays January, when no other payment paid December.
        val start = Dates.shiftDays("$month-01", -EARLY_DAYS)
        val prev = Dates.shiftMonth(month, -1)
        val mine = rows.filter { r ->
            r.direction == Dir.DEBIT && r.date >= start && r.date.take(7) <= month && samePayee(r.counterparty ?: "", i.payee) && r.amount >= i.amount * 0.8
        }.sortedBy { it.date }
        mine.firstOrNull { it.date.startsWith(month) }?.let { return it }
        // An early one only when the month before was already paid by another payment (or wasn't due).
        val first = firstInPrev(i, prev, rows)
        return mine.lastOrNull { r -> r.date.startsWith(prev) && (!dueIn(i, prev) || (first != null && first !== r)) }
    }

    private const val EARLY_DAYS = 7
    private fun firstInPrev(i: FixedItem, prev: String, rows: List<Row>): Row? = rows.filter { r ->
        r.direction == Dir.DEBIT && r.date.startsWith(prev) && samePayee(r.counterparty ?: "", i.payee) && r.amount >= i.amount * 0.8
    }.minByOrNull { it.date }

    /** Whole words of the planned payee in the payment's payee: "Jio" is Jio, not an order at JioMart. */
    internal fun samePayee(paid: String, planned: String): Boolean {
        val p = planned.trim().lowercase(); val q = paid.lowercase()
        if (p.isEmpty()) return false
        // As a whole word. Looked for by hand: this runs for every payment, and a pattern made each time is slow on a phone.
        fun word(c: Char?) = c != null && (c in 'a'..'z' || c in '0'..'9')
        var at = q.indexOf(p)
        while (at >= 0) { if (!word(q.getOrNull(at - 1)) && !word(q.getOrNull(at + p.length))) return true; at = q.indexOf(p, at + 1) }
        return false
    }

    /** Paid in [month]: ticked by you ([marked] holds "<id>|<month>"), or a payment to its payee. */
    fun isPaid(i: FixedItem, month: String, rows: List<Row>, marked: Set<String>): Boolean =
        "${i.id}|$month" in marked || paidBy(i, month, rows) != null

    /** The next month (from [month] on) that [i] is due in. */
    fun nextDue(i: FixedItem, month: String): String {
        var m = month
        repeat(12) { if (dueIn(i, m)) return m; m = Dates.shiftMonth(m, 1) }
        return month
    }

    /** A payment Zelu sees repeating, offered for the plan: [item] filled in, and how many times it was seen. */
    data class Suggestion(val item: FixedItem, val times: Int)

    /**
     * Payees paid like a fixed bill: once in each of the last few months (or every 3, 6 or 12 months), a similar amount
     * (within 15% of the usual) on a similar day (within 5 days). Payees already in the plan, ones you said are not fixed,
     * cash and places you pay many times a month (Swiggy, a grocer) are left out. Only ever offered; never added by itself.
     */
    fun suggestions(rows: List<Row>, items: List<FixedItem>, notFixed: Set<String>, month: String): List<Suggestion> {
        val planned = items.map { it.payee.lowercase() }.filter { it.isNotBlank() }
        val out = rows.filter { it.direction == Dir.DEBIT && (it.kind == Kind.EXPENSE || it.kind == Kind.INVEST) && it.date.take(7) <= month }
            .filter { r -> val p = r.counterparty ?: ""; p.isNotBlank() && p != "Cash withdrawal" }
        return out.groupBy { it.counterparty!! }.mapNotNull { (payee, rs) ->
            val key = payee.lowercase()
            if (key in notFixed || planned.any { key.contains(it) || it.contains(key) }) return@mapNotNull null
            val byMonth = rs.groupBy { it.date.take(7) }
            if (byMonth.values.any { it.size > 1 }) return@mapNotNull null   // paid more than once a month: not a fixed bill
            val ps = rs.sortedBy { it.date }
            for (every in listOf(1, 3, 6, 12)) {
                val need = if (every == 1) 3 else 2
                // The newest run of payments [every] months apart, ending within one gap of now.
                val run = ArrayList<Row>()
                for (r in ps.asReversed()) {
                    val prev = run.lastOrNull()
                    if (prev == null) {
                        if (monthsBetween(r.date.take(7), month) > every) break
                        run.add(r)
                    } else if (monthsBetween(r.date.take(7), prev.date.take(7)) == every) run.add(r) else break
                }
                if (run.size < need) continue
                val amounts = run.map { it.amount }.sorted()
                val usual = amounts[amounts.size / 2]
                if (amounts.any { kotlin.math.abs(it - usual) > usual * 0.15 }) continue
                // A payment service carries many billers: only the very same amount each time is one bill.
                if (isPayService(payee) && amounts.any { kotlin.math.abs(it - usual) >= 1.0 }) continue
                val days = run.map { it.date.substring(8, 10).toInt() }.sorted()
                val day = days[days.size / 2]
                if (days.any { kotlin.math.abs(it - day) > 5 }) continue
                val months = if (every == 1) emptySet() else monthsFrom(every, run.first().date.substring(5, 7).toInt())
                return@mapNotNull Suggestion(FixedItem("", niceName(payee), Math.round(usual).toDouble(), every, months, day, payee), run.size)
            }
            null
        }.sortedByDescending { it.item.amount / it.item.every }
    }

    private fun monthsBetween(a: String, b: String): Int =
        (b.take(4).toInt() - a.take(4).toInt()) * 12 + (b.substring(5, 7).toInt() - a.substring(5, 7).toInt())

    /** What falls due in each of the 12 months from [month]: the quarter months stand out against the set-aside line. */
    fun yearAhead(items: List<FixedItem>, month: String): List<Pair<String, Double>> =
        (0 until 12).map { k -> Dates.shiftMonth(month, k) }.map { m -> m to items.filter { dueIn(it, m) }.sumOf { it.amount } }
}
