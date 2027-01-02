package com.koolicream.zelu

// One payment split into categories (old Zelu's SplitDialog, in the new look): the first part takes what the others leave, so the
// parts always add up to the payment. Each part is a row of its own, so every total and Insights count it in its own category.

/**
 * The parts to save: [main] gets the rest of [total] once [others] are taken off. The same category twice is one part.
 * Null when an other part is empty, the others take all of it or more, or fewer than two categories are left.
 */
internal fun catParts(total: Long, main: String, others: List<Pair<String, Long>>): List<Pair<String, Long>>? {
    if (others.isEmpty() || others.any { it.second <= 0 || it.first.isBlank() }) return null
    val rest = total - others.sumOf { it.second }
    if (rest <= 0) return null
    val joined = LinkedHashMap<String, Long>()
    for ((c, p) in listOf(main to rest) + others) joined[c] = (joined[c] ?: 0) + p
    return if (joined.size < 2) null else joined.map { it.key to it.value }
}

/** What is left for the first part, or null when the others take it all. */
internal fun catRest(total: Long, others: List<Long>): Long? = (total - others.sum()).takeIf { it > 0 }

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

/** The categories to offer for a new part: those spent on most in the last three months, not already in the split. */
internal fun catsToOffer(rows: List<Row>, taken: Collection<String>, today: String): List<String> {
    val from = Dates.shiftDays(today, -92)
    val used = rows.filter { it.kind == Kind.EXPENSE && it.date >= from && it.category.isNotBlank() && it.category != "Unknown" }
        .groupingBy { it.category }.eachCount().entries.sortedByDescending { it.value }.map { it.key }
    return (used + spendCategories()).filter { it !in taken && it != "Unknown" && it.isNotBlank() }.distinct()
}
