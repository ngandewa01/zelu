package com.koolicream.zelu

// Freezing an account or a card in Zelu: what it did before stays, and what comes after counts nowhere. The bank's own card or
// account isn't touched. The one rule for both; FrozenAccounts.kt keeps what you froze. No screen code.

/** When it was frozen: the day, and the moment on it, since what was paid earlier that day still counts. */
internal data class FrozenAt(val day: String, val ms: Long) {
    override fun toString() = "$day;$ms"
    companion object { fun of(s: String): FrozenAt? = s.split(";").let { p -> val d = p[0]; if (d.length == 10 && d[4] == '-') FrozenAt(d, p.getOrNull(1)?.toLongOrNull() ?: 0L) else null } }
}

/** [rows] with nothing frozen counted; [was]: what each payment left out would have been, by its id. */
internal class WithoutFrozen(val rows: List<Row>, val was: Map<String, Kind>)

/** Whether [r] came after its account was frozen. On the day itself the moment decides; one without a moment still counts. */
internal fun afterFreeze(r: Row, at: FrozenAt): Boolean = r.date > at.day || (r.date == at.day && r.ms > 0 && at.ms > 0 && r.ms > at.ms)

/** When the account [label] was frozen, under any label the same card goes by, or null. */
internal fun frozenSince(label: String, frozen: Map<String, FrozenAt>): FrozenAt? = if (label.isBlank() || frozen.isEmpty()) null
    else frozen[label] ?: if (!isCardAccount(label)) null else frozen.entries.firstOrNull { isCardAccount(it.key) && sameCard(it.key, label) }?.value

/**
 * Leaves out of every sum what came to a frozen account after it was frozen. Such a payment stays in the list as one that isn't
 * counted, and takes its place again when the account is unfrozen. Moves between your accounts and a card's own bill never counted, so
 * they stay as they are. Money back for a purchase that does count goes on counting ([refundFor]: refund to purchase).
 */
internal fun withoutFrozen(rows: List<Row>, frozen: Map<String, FrozenAt>, refundFor: Map<String, String> = emptyMap()): WithoutFrozen {
    if (frozen.isEmpty()) return WithoutFrozen(rows, emptyMap())
    val since = HashMap<String, FrozenAt?>(); val was = HashMap<String, Kind>()
    for (r in rows) {
        if (r.kind == Kind.IGNORE || r.kind == Kind.TRANSFER) continue
        val at = since.getOrPut(r.account) { frozenSince(r.account, frozen) } ?: continue
        if (afterFreeze(r, at)) was[r.id] = r.kind
    }
    if (was.isEmpty()) return WithoutFrozen(rows, emptyMap())
    for (r in rows) if (r.id in was && Analytics.isPairedRefund(r)) refundFor[r.id]?.let { p -> if (p !in was) was -= r.id }
    return WithoutFrozen(rows.map { if (it.id in was) it.copy(kind = Kind.IGNORE) else it }, was)
}

/** The rows as they were before: a payment from a frozen account still pays its bill, and an EMI from one is still that loan's. */
internal fun List<Row>.thawed(was: Map<String, Kind>): List<Row> = if (was.isEmpty()) this else map { r -> was[r.id]?.let { r.copy(kind = it) } ?: r }

/** "Frozen today", "Frozen since 3 Dec", "Frozen since 3 Dec 2025". */
internal fun frozenWords(at: FrozenAt, today: String): String = if (at.day >= today) "Frozen today" else "Frozen since " + dayMonth(at.day) + if (at.day.take(4) == today.take(4)) "" else " " + at.day.take(4)

/** What freezing took out of the sums just now, payment to its own kind: those stay listed, and bills still see them as paid. */
internal object FrozenRows { @Volatile var was: Map<String, Kind> = emptyMap() }
