package com.koolicream.zelu

/** A trip worth grouping as an event: a Travel payment of ₹1,000 or more (flight, train, hotel) and the burst of spending
 *  around it — the day before to five days after, at least five payments, none already in an event. Only bursts that
 *  ended within the last three weeks are offered, newest first, so it is about a trip you just had. */
object TripGuess {
    class Trip(val key: String, val from: String, val to: String, val rows: List<Row>)

    private val SKIP = setOf("EMI", "Rent", "Investment", "Insurance")

    fun find(rows: List<Row>, today: String, dismissed: Set<String>, inEvent: (Row) -> Boolean): Trip? {
        val spend = rows.filter { it.kind == Kind.EXPENSE && it.direction == Dir.DEBIT && it.category !in SKIP }
        val since = Dates.shiftDays(today, -21)
        val anchors = spend.filter { it.category == "Travel" && it.amount >= 1000.0 && it.date >= since && !inEvent(it) }
            .sortedByDescending { it.date }
        for (a in anchors) {
            val from = Dates.shiftDays(a.date, -1); val to = Dates.shiftDays(a.date, 5)
            val key = a.id
            if (key in dismissed) continue
            val inside = spend.filter { it.date in from..to && it.date <= today }
            if (inside.size < 5 || inside.any(inEvent)) continue
            val ds = inside.map { it.date }
            return Trip(key, ds.min(), ds.max(), inside.sortedBy { it.date })
        }
        return null
    }
}
