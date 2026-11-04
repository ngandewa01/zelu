package com.koolicream.zelu

// The decisions behind the main screen's actions (AppState), kept apart from the ViewModel so they can be checked on
// the JVM without a phone: AppState reads and saves, these work out what to read and save.
object AppLogic {

    /** Of two messages for one payment, the one to hide: the one that says less (no payee name, no reference). */
    fun duplicateToHide(a: Row, b: Row): Row {
        fun info(r: Row) = (if (!r.counterparty.isNullOrBlank()) 1 else 0) + (if (!r.ref.isNullOrBlank()) 1 else 0)
        return if (info(b) > info(a)) a else b
    }

    /** Your tick on a fixed item for a month: the new set of ticks, and whether this one is now on. */
    fun toggleFixedPaid(paid: Set<String>, id: String, month: String): Pair<Set<String>, Boolean> {
        val key = fixedPaidKey(id, month)
        val on = key !in paid
        return (if (on) paid + key else paid - key) to on
    }

    fun fixedPaidKey(id: String, month: String) = "$id|$month"

    /** A fixed-plan item added or changed (matched by id): the new plan, and whether the item is new to it. */
    fun withFixedItem(plan: List<FixedItem>, item: FixedItem): Pair<List<FixedItem>, Boolean> =
        (plan.filter { it.id != item.id } + item) to plan.none { it.id == item.id }

    /**
     * A payment split with people: your share stays in the payment's category, each person's share is "@Name".
     * Shares of less than half a paisa are left out.
     */
    fun peopleSplitParts(category: String, yours: Double, shares: List<Pair<String, Double>>, personPart: String): List<Pair<Double, String>> =
        (listOf(yours to category) + shares.map { (who, amt) -> amt to personPart + who }).filter { it.first > 0.004 }

    /** The type the payments of a deleted category take, from the category they move to. */
    fun kindForCategory(moveTo: String, incomeCategories: Collection<String>): Kind = when {
        moveTo == "Investment" -> Kind.INVEST
        moveTo in incomeCategories -> Kind.INCOME
        else -> Kind.EXPENSE
    }

    /**
     * Counting a payment again: one switched off before the "not counted" mark existed was saved as Ignore. It comes
     * back as spending (money out) or income (money in), keeping its category. Null when nothing needs to change.
     */
    fun recountAs(r: Row, counted: Boolean, savedKind: String?): Pair<Kind, String>? {
        if (!counted || r.kind != Kind.IGNORE || savedKind != Kind.IGNORE.key) return null
        val kind = if (r.direction == Dir.DEBIT) Kind.EXPENSE else Kind.INCOME
        return kind to (r.category.takeIf { it != "Ignore" } ?: "Unknown")
    }

    /** What a payment moved to [kind] teaches: its payee, its message shape when it has no payee, or nothing. */
    sealed class Learn {
        data class Payee(val name: String) : Learn()
        data class Shape(val key: String) : Learn()
    }

    fun learnFrom(r: Row, kind: Kind, remember: Boolean): Learn? {
        if (!remember || kind == Kind.INCOME || kind == Kind.IGNORE) return null
        if (!r.counterparty.isNullOrBlank()) return Learn.Payee(r.counterparty)
        return MessageShape.key(r.raw, r.source)?.let { Learn.Shape(it) }
    }

    /** The message shape of a payment that has no payee name of its own: other messages like it may take your choice. */
    fun shapeOf(rows: List<Row>, id: String): String? = rows.firstOrNull { it.id == id }
        ?.takeIf { it.counterparty.isNullOrBlank() }?.let { MessageShape.key(it.raw, it.source) }

    /** The other whole payments (not split parts) whose message has [shape]. */
    fun similarTo(rows: List<Row>, id: String, shape: String): List<Row> =
        rows.filter { it.id != id && !it.id.contains('#') && MessageShape.key(it.raw, it.source) == shape }

    /** A new event name, or null when there is nothing to rename (blank, or the same name). */
    fun eventRename(from: String, to: String): String? = to.trim().takeIf { it.isNotEmpty() && it != from }

    /** "Read everything again" when the parser changed since the last read, or when you asked for it. */
    fun readsEverything(full: Boolean, dataVersion: Int, parserVersion: Int) = full || dataVersion < parserVersion

    /**
     * Where a quick read (coming back to the app) starts: two days before the last read, for messages the phone
     * delivered late. Null when the whole inbox is read instead.
     */
    fun quickReadFrom(quick: Boolean, everything: Boolean, lastRead: Long): Long? =
        if (quick && !everything && lastRead > 0L) lastRead - 2L * 86_400_000L else null

    /** How many messages a read takes from the inbox: a full read goes back further. */
    fun readDepth(everything: Boolean, depth: Int) = if (everything) maxOf(depth, 20_000) else depth

    /** The note shown after a read you asked for. */
    fun readMessage(full: Boolean, added: Int): String = when {
        full -> "Read everything again"
        added == 0 -> "Nothing new in your messages"
        else -> plural(added, "new payment", "new payments") + " found"
    }
}
