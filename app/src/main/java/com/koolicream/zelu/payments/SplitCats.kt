package com.koolicream.zelu

// One payment split into categories (old Zelu's SplitDialog, on the split screen's By category): the parts add up to the payment. Each part is a row of its own, so every total and Insights count it in its own category.

/** The parts of a payment split into categories, as saved, in order; empty when it isn't. */
internal fun catPartsOf(rows: List<Row>, baseId: String): List<Pair<String, Long>> {
    val mine = rows.filter { it.id.contains('#') && it.id.substringBefore('#') == baseId }
    if (mine.size < 2 || mine.any { it.kind == Kind.LENT }) return emptyList()
    return mine.sortedBy { it.id.substringAfter('#').toIntOrNull() ?: 0 }.map { it.category to it.paise }
}

/** The whole payment behind one of its parts, for the sheets that work on all of it (a split with people, the amount on top). */
internal fun wholeItem(i: PayItem, rows: List<Row>): PayItem {
    if (i.partOf <= 0) return i
    val main = catPartsOf(rows, i.baseId).firstOrNull()?.first ?: i.category
    return PayItem(i.row.copy(id = i.baseId, paise = i.partOf, category = main), i.type, i.partOf, i.partOf, 0, null, category = main, titled = i.titled)
}

/** What the list shows the moment a payment is split into [parts] (or made whole again, with none). */
internal fun nowCatSplit(rows: List<Row>, i: PayItem, parts: List<Pair<String, Long>>): List<Row> {
    val at = rows.indexOfFirst { it.id.substringBefore('#') == i.baseId }; if (at < 0) return rows
    val whole = i.row.copy(id = i.baseId, paise = if (i.partOf > 0) i.partOf else i.paise, kind = Kind.EXPENSE)
    val now = if (parts.isEmpty()) listOf(whole.copy(category = catPartsOf(rows, i.baseId).firstOrNull()?.first ?: whole.category))
        else parts.mapIndexed { n, (c, p) -> whole.copy(id = i.baseId + "#" + (n + 1), paise = p, category = c) }
    return rows.take(at) + now + rows.drop(at).filter { it.id.substringBefore('#') != i.baseId }
}

/** Splits a payment into categories. It takes the place of a split with people, if there was one. */
internal fun AppState.payCatSplit(i: PayItem, parts: List<Pair<String, Long>>) {
    payEditing("Split into " + parts.size + " categories", now = { rows = nowCatSplit(rows, i, parts) }) { c ->
        Storage.setSplit(c, i.baseId, parts.map { it.second / 100.0 to it.first }); Storage.setGroupOfSplit(c, i.baseId, null)
    }
    loadGroups()
}

/** Makes a payment split into categories whole again, in its first part's category. */
internal fun AppState.payCatUnsplit(i: PayItem) {
    val main = catPartsOf(rows, i.baseId).firstOrNull()?.first
    payEditing("Split removed", now = { rows = nowCatSplit(rows, i, emptyList()) }) { c ->
        Storage.setSplit(c, i.baseId, null)
        if (main != null) Storage.setOverride(c, i.baseId, kindOfCategory(main), main)
    }
}
