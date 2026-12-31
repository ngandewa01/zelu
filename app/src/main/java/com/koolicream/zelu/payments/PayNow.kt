package com.koolicream.zelu

// What the list shows the moment something is changed. The payments are read again right after, with every rule; until then these
// say the same thing in advance, so a page never shows its old state behind a change.

private fun Row.base() = id.substringBefore('#')

/** [id] is now [category]; so are the other payments to the same name that were sorted like it. */
internal fun nowCategory(rows: List<Row>, r: Row, kind: Kind, category: String): List<Row> {
    val name = r.counterparty?.trim()?.lowercase()?.takeIf { it.isNotEmpty() && !Classifier.onlyThisOne(it, category) }
    return rows.map { x ->
        val same = x.id == r.id || (name != null && x.kind == r.kind && x.category == r.category && x.direction == r.direction && x.counterparty?.trim()?.lowercase() == name)
        if (!same) x else x.copy(category = category, kind = if (x.kind == Kind.IGNORE) x.kind else kind)
    }
}

internal fun nowKind(rows: List<Row>, id: String, kind: Kind, category: String? = null): List<Row> = rows.map { if (it.id == id) it.copy(kind = kind, category = category ?: it.category) else it }

/** Renamed: this payment, or every one with its name. */
internal fun nowNamed(rows: List<Row>, r: Row, to: String, all: Boolean): List<Row> {
    val name = r.counterparty?.trim()?.lowercase()
    return rows.map { if (it.base() == r.base() || (all && !name.isNullOrEmpty() && it.counterparty?.trim()?.lowercase() == name && it.kind != Kind.LENT)) it.copy(counterparty = to) else it }
}

/** Split with people: yours first, then each share as money lent. No [shares]: whole again. */
internal fun nowSplit(rows: List<Row>, i: PayItem, shares: List<Pair<String, Long>>): List<Row> {
    val at = rows.indexOfFirst { it.base() == i.baseId }; if (at < 0) return rows
    val whole = i.row.copy(id = i.baseId, paise = i.paise); val mine = i.paise - shares.sumOf { it.second }
    val parts = if (shares.isEmpty()) listOf(whole) else (listOf(null to mine) + shares).filter { it.second > 0 }.mapIndexed { n, (who, p) ->
        whole.copy(id = i.baseId + "#" + (n + 1), paise = p).let { if (who == null) it else it.copy(kind = Kind.LENT, category = "Lent", counterparty = who) } }
    return rows.take(at) + parts + rows.drop(at).filter { it.base() != i.baseId }
}
