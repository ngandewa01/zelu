package com.koolicream.zelu

import kotlin.math.abs

// The People pages' sums: who owes you, whom you owe, what came back and when, and each group's flows. No screen code.
//
// What Zelu keeps (old Zelu's storage, unchanged): a person's share of a split is a Kind.LENT row ("id#n"), money you lent
// on its own is a LENT row too, and money that came in as borrowed is a Kind.BORROWED row. What came back is one running
// total per person ("key" for what they paid you, "b:key" for what you paid them), with every change logged by day.

/** What a line on a person's or a group's page stands for. */
internal enum class PeopleKind { SPLIT, GROUP, LENT, BORROWED, BACK_IN, BACK_OUT }

/**
 * One line between you and a person (or in a group). [amount] is what it moved, always positive; [whole] is the whole payment
 * for a split. [date] null: paid back before Zelu kept the day. [row]: the payment it opens. [who]: for a group's lines.
 */
internal class PeopleLine(val id: String, val date: String?, val kind: PeopleKind, val title: String, val note: String?, val amount: Double,
                          val whole: Double = 0.0, val group: String? = null, val row: Row? = null, val who: String? = null, internal val ms: Long = 0)

internal class PersonBook(val key: String, val name: String, val lent: Double, val borrowed: Double, val back: Double, val backOut: Double,
                          /** Newest first. */ val lines: List<PeopleLine>, internal val firstLent: String?) {
    /** Positive: they owe you. Negative: you owe them. */
    val net: Double get() = (lent - back).coerceAtLeast(0.0) - (borrowed - backOut).coerceAtLeast(0.0)
    val owesYou get() = net > 0.5
    val youOwe get() = net < -0.5
    val settled get() = !owesYou && !youOwe
    /** "Repaid so far ₹X of ₹Y". */
    val repaid get() = back.coerceAtMost(lent) + backOut.coerceAtMost(borrowed)
    val repaidOf get() = lent + borrowed
    val lastDate: String? get() = lines.firstNotNullOfOrNull { it.date }
    val anyBack get() = back > 0.004
}

/** [key] pays you [amount] in the group. */
internal class GroupFlow(val key: String, val name: String, val amount: Double)

internal class GroupBook(val name: String, /** Keys, you left out. */ val members: List<String>, val flows: List<GroupFlow>, val square: List<String>,
                         val total: Double, /** The same share for everyone, or null when the shares differ. */ val share: Double?,
                         /** Who has put in what: you first (key ""), what you paid less what came back, then what each paid back. */ val paid: List<Pair<String, Double>>,
                         /** Newest first. */ val lines: List<PeopleLine>) {
    val net: Double get() = flows.sumOf { it.amount }
    val lastDate: String? get() = lines.firstNotNullOfOrNull { it.date }
}

internal class PeopleBook(val people: List<PersonBook>, val groups: List<GroupBook>, /** The one person to nudge and the days since. */ val nudge: Pair<String, Int>?,
                          /** What is still open of each lent row, by row id. */ val open: Map<String, Double> = emptyMap(),
                          /** The repayment that settled a lent row, by row id; null for one settled before the days were kept. */ val paidBy: Map<String, Storage.RepayEntry?> = emptyMap()) {
    val owe get() = people.filter { it.owesYou }.sortedByDescending { it.net }
    val owed get() = people.filter { it.youOwe }.sortedBy { it.net }
    val settled get() = people.filter { it.settled }.sortedByDescending { it.lastDate ?: "" }
    val toGet get() = owe.sumOf { it.net }
    val toGive get() = owed.sumOf { -it.net }
    val net get() = toGet - toGive
    val empty get() = people.isEmpty() && groups.isEmpty()
    fun person(key: String) = people.firstOrNull { it.key == key }
    fun group(name: String) = groups.firstOrNull { it.name == name }
    fun nameOf(key: String) = person(key)?.name ?: key
}

/** The key a person is kept under: their name however it was typed ("Ravi", "ravi "). */
internal fun personKey(name: String?): String = (name?.takeIf { it.isNotBlank() } ?: "Someone").lowercase().trim()

/**
 * The repayments that still stand, oldest first: a change down (Undo, a smaller total) takes back the newest ones first, and
 * they never add up to more than the running [total]. What the total holds beyond them came back before the log was kept.
 */
internal fun standingRepays(log: List<Storage.RepayEntry>, total: Double): List<Storage.RepayEntry> {
    val live = ArrayList<Storage.RepayEntry>()
    fun takeBack(amount: Double) {
        var left = amount
        while (left > 0.004 && live.isNotEmpty()) {
            val last = live.removeAt(live.lastIndex)
            if (last.amount > left + 0.004) { live += Storage.RepayEntry(last.key, last.amount - left, last.date, last.ms, last.note, last.group); left = 0.0 }
            else left -= last.amount
        }
    }
    log.forEach { if (it.amount > 0) live += it else takeBack(-it.amount) }
    val over = live.sumOf { it.amount } - total.coerceAtLeast(0.0)
    if (over > 0.004) takeBack(over)
    return live
}

private fun lentOrder() = compareBy<Row>({ it.date }, { it.ms }, { it.id })

/**
 * Everyone you split with, lent to or borrowed from, and every group, from the payments and what came back.
 * Repayments settle a person's shares oldest first; one made from a group's page settles that group's shares first.
 */
internal fun peopleBook(rows: List<Row>, repaid: Map<String, Double>, log: List<Storage.RepayEntry>, groups: Map<String, List<String>>,
                        groupOf: Map<String, String>, today: String): PeopleBook {
    fun base(r: Row) = r.id.substringBefore('#')
    val parts = rows.filter { it.id.contains('#') }.groupBy { base(it) }
    fun shop(r: Row): String? = parts[base(r)].orEmpty().firstOrNull { it.kind != Kind.LENT && !it.counterparty.isNullOrBlank() }?.counterparty
    fun whole(r: Row) = parts[base(r)].orEmpty().sumOf { it.amount }.takeIf { it > 0 } ?: r.amount
    val lentAll = rows.filter { it.kind == Kind.LENT }.groupBy { personKey(it.counterparty) }
    val borrowedAll = rows.filter { it.kind == Kind.BORROWED }.groupBy { personKey(it.counterparty) }
    val logBy = log.groupBy { it.key }
    // Open left of every lent row, and which repayment paid how much of which row (for a group's own lines).
    val left = HashMap<String, Double>()
    class Paid(val entry: Storage.RepayEntry?, val row: Row, val amount: Double)
    val paidOut = ArrayList<Paid>()
    val paidBy = HashMap<String, Storage.RepayEntry?>()
    val people = (lentAll.keys + borrowedAll.keys).map { key ->
        val lent = lentAll[key].orEmpty().sortedWith(lentOrder()); val borrowed = borrowedAll[key].orEmpty().sortedWith(lentOrder())
        val all = lent + borrowed
        val name = all.groupingBy { (it.counterparty ?: "Someone").trim() }.eachCount().maxByOrNull { it.value }?.key ?: key
        val back = repaid[key] ?: 0.0; val backOut = repaid["b:$key"] ?: 0.0
        val ins = standingRepays(logBy[key].orEmpty(), back); val outs = standingRepays(logBy["b:$key"].orEmpty(), backOut)
        // Settle the shares: what came back before the log first, then each repayment, its group's shares before the rest.
        lent.forEach { left[it.id] = it.amount }
        fun settle(e: Storage.RepayEntry?, amount: Double) {
            var pool = amount
            // A repayment made for one payment settles that payment's share first, one made in a group that group's shares.
            val byGroup = if (e?.group != null) lent.filter { groupOf[base(it)] == e.group } + lent.filter { groupOf[base(it)] != e.group } else lent
            val order = if (e?.split != null) byGroup.filter { base(it) == e.split } + byGroup.filter { base(it) != e.split } else byGroup
            for (r in order) { if (pool <= 0.004) break; val take = minOf(pool, left.getValue(r.id)); if (take <= 0.004) continue
                left[r.id] = left.getValue(r.id) - take; pool -= take; paidOut += Paid(e, r, take)
                if (left.getValue(r.id) <= 0.004) paidBy[r.id] = e }
        }
        val before = (back - ins.sumOf { it.amount }).coerceAtLeast(0.0)
        if (before > 0.004) settle(null, before)
        ins.forEach { settle(it, it.amount) }
        val lines = ArrayList<PeopleLine>()
        // A split in a group is one line for the group; one outside a group is a line for its payment.
        lent.filter { it.id.contains('#') && groupOf[base(it)] != null }.groupBy { groupOf.getValue(base(it)) }.forEach { (g, rs) ->
            val last = rs.maxWith(lentOrder())
            lines += PeopleLine("g:$g:$key", last.date, PeopleKind.GROUP, g, null, rs.sumOf { it.amount }, group = g, ms = last.ms)
        }
        lent.filter { it.id.contains('#') && groupOf[base(it)] == null }.forEach { r ->
            lines += PeopleLine(r.id, r.date, PeopleKind.SPLIT, shop(r) ?: "Split", null, r.amount, whole(r), row = r, ms = r.ms)
        }
        lent.filter { !it.id.contains('#') }.forEach { r -> lines += PeopleLine(r.id, r.date, PeopleKind.LENT, "Lent", null, r.amount, r.amount, row = r, ms = r.ms) }
        borrowed.forEach { r -> lines += PeopleLine(r.id, r.date, PeopleKind.BORROWED, "Borrowed", null, r.amount, r.amount, row = r, ms = r.ms) }
        fun backs(list: List<Storage.RepayEntry>, total: Double, kind: PeopleKind) {
            val early = total - list.sumOf { it.amount }
            if (early > 0.5) lines += PeopleLine("$kind:$key:early", null, kind, if (kind == PeopleKind.BACK_IN) "Paid back" else "You paid back", null, early)
            list.forEachIndexed { i, e -> lines += PeopleLine("$kind:$key:$i", e.date, kind, if (kind == PeopleKind.BACK_IN) "Paid back" else "You paid back", e.note, e.amount, group = e.group, ms = e.ms) }
        }
        backs(ins, back, PeopleKind.BACK_IN); backs(outs, backOut, PeopleKind.BACK_OUT)
        PersonBook(key, name, lent.sumOf { it.amount }, borrowed.sumOf { it.amount }, back, backOut,
            lines.sortedWith(compareByDescending<PeopleLine> { it.date ?: "" }.thenByDescending { it.ms }), lent.firstOrNull()?.date)
    }
    val byKey = people.associateBy { it.key }

    val groupBooks = (groups.keys + groupOf.values).distinct().mapNotNull { g ->
        val ids = groupOf.filterValues { it == g }.keys
        val gRows = rows.filter { it.id.contains('#') && base(it) in ids }
        if (gRows.isEmpty()) return@mapNotNull null
        val lentRows = gRows.filter { it.kind == Kind.LENT }
        val keys = (groups[g].orEmpty().map { personKey(it) } + lentRows.map { personKey(it.counterparty) }).distinct()
        val shareOf = keys.associateWith { k -> lentRows.filter { personKey(it.counterparty) == k }.sumOf { it.amount } }
        val openOf = keys.associateWith { k -> lentRows.filter { personKey(it.counterparty) == k }.sumOf { left[it.id] ?: 0.0 } }
        fun nameOf(k: String) = byKey[k]?.name ?: groups[g].orEmpty().firstOrNull { personKey(it) == k }?.trim() ?: k
        val flows = keys.filter { (openOf[it] ?: 0.0) > 0.5 }.map { GroupFlow(it, nameOf(it), openOf.getValue(it)) }.sortedByDescending { it.amount }
        val square = keys.filter { (shareOf[it] ?: 0.0) > 0.004 && (openOf[it] ?: 0.0) <= 0.5 }
        val total = gRows.sumOf { it.amount }
        val yours = gRows.filter { it.kind != Kind.LENT }.sumOf { it.amount }
        val shares = listOf(yours) + keys.map { shareOf.getValue(it) }
        val same = shares.all { abs(it - yours) <= 1.0 }
        val backOf = keys.associateWith { k -> shareOf.getValue(k) - openOf.getValue(k) }
        val paid = listOf("" to total - backOf.values.sum()) + keys.map { it to backOf.getValue(it) }
        val lines = ArrayList<PeopleLine>()
        gRows.groupBy { base(it) }.forEach { (b, ps) ->
            val first = ps.first()
            lines += PeopleLine("gp:$b", first.date, PeopleKind.SPLIT, shop(first) ?: "Split", null, ps.sumOf { it.amount }, ps.sumOf { it.amount }, group = g, row = first, who = "", ms = first.ms)
        }
        // What came back for the group's shares, one line for each repayment (and one for what came back before the days were kept).
        paidOut.filter { p -> p.row.id in lentRows.map { it.id } }.groupBy { (it.entry?.key ?: personKey(it.row.counterparty)) to it.entry }.forEach { (k, ps) ->
            val e = k.second; val who = personKey(ps.first().row.counterparty)
            lines += PeopleLine("gb:$g:$who:" + (e?.let { "${it.date}:${it.ms}:${it.amount}" } ?: "early"), e?.date, PeopleKind.BACK_IN, nameOf(who) + " paid you back", e?.note,
                ps.sumOf { it.amount }, group = g, who = who, ms = e?.ms ?: 0)
        }
        GroupBook(g, keys, flows, square.map { nameOf(it) }, total, if (same) yours else null, paid,
            lines.sortedWith(compareByDescending<PeopleLine> { it.date ?: "" }.thenByDescending { it.ms }))
    }.sortedByDescending { it.lastDate ?: "" }

    // Nudge one person: they owe you, have paid nothing back, and their first share is over three weeks old. The longest wait wins.
    val nudge = people.filter { it.owesYou && !it.anyBack && it.firstLent != null }.map { it.key to Dates.daysBetween(it.firstLent!!, today) }
        .filter { it.second > 21 }.maxByOrNull { it.second }
    return PeopleBook(people, groupBooks, nudge, HashMap(left), paidBy)
}

/** The one line on Bills: the person with the most open, or null when everyone is square. [more]: how many others are open too. */
internal class PeopleLineOnBills(val name: String, val amount: Double, val owesYou: Boolean, val more: Int)
internal fun peopleOnBills(b: PeopleBook): PeopleLineOnBills? {
    val open = b.people.filter { !it.settled }.sortedByDescending { abs(it.net) }
    val top = open.firstOrNull() ?: return null
    return PeopleLineOnBills(top.name, abs(top.net), top.owesYou, open.size - 1)
}

/** Bills' People row: what is owed to you and what you owe in all, and how many people are open. Null when everyone is square. */
internal class PeopleSum(val toGet: Double, val toGive: Double, val people: Int, val oweYou: Int = 0, val youOwe: Int = 0)
internal fun peopleSum(b: PeopleBook): PeopleSum? {
    val open = b.people.count { !it.settled }
    return if (open == 0) null else PeopleSum(b.toGet, b.toGive, open, b.owe.size, b.owed.size)
}
