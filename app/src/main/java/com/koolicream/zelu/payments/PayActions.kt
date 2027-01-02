package com.koolicream.zelu

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

// Every change made from a payment's page. Each is one edit with the mock's own words in the message bar and one Undo.

// What was changed since the payments were last read, oldest first. Several changes can come faster than one reading: then the reading
// is done once more at the end, and until that one is in, the later changes are shown on top of the older reading.
private object PayEdits { var count = 0L; val since = ArrayList<Pair<Long, () -> Unit>>(); var reading = false }

/** [now]: what shows straight away; everything is read again after it, with every rule. */
private fun AppState.payEdit(words: String?, now: () -> Unit, change: (Context) -> Unit) {
    scope.launch {
        val snap = withContext(Dispatchers.IO) { Storage.snapshot(context) }
        withContext(Dispatchers.IO) { change(context) }
        now(); PayEdits.since += ++PayEdits.count to now
        message = null; if (words != null) undo = words to snap
        if (PayEdits.reading) return@launch
        PayEdits.reading = true
        try {
            do { val upTo = PayEdits.count; refreshRows(); PayEdits.since.removeAll { it.first <= upTo }; PayEdits.since.forEach { it.second() } } while (PayEdits.count > upTo)
        } finally { PayEdits.reading = false }
    }
}

/** The same one edit, for the payment actions kept in other files. */
internal fun AppState.payEditing(words: String?, now: () -> Unit, change: (Context) -> Unit) = payEdit(words, now, change)

/** Puts everything a change touched back to how it stood: [was] is Storage.snapshot() from before it. */
internal fun AppState.putBack(was: Map<String, String?>) { scope.launch { withContext(Dispatchers.IO) { Storage.restoreSnapshot(context, was) }; PayEdits.since.clear(); refreshRows() } }

/** The kind of payment a spending category stands for. */
internal fun kindOfCategory(c: String): Kind = when (c) { "Investment" -> Kind.INVEST; "Transfer", "Card bill" -> Kind.TRANSFER; else -> Kind.EXPENSE }

/** Sets what a payment was; others to the same name follow, and so will new ones. [quiet] leaves the message bar alone. */
internal fun AppState.payCategory(i: PayItem, category: String, quiet: Boolean = false) {
    val r = i.row; val name = r.counterparty?.takeIf { it.isNotBlank() }; val kind = kindOfCategory(category)
    val words = if (quiet) null else if (Classifier.onlyThisOne(name, category)) "Moved to " + catName(category) else if (i.unnamed) "Zelu will call " + payName(i) + " " + catName(category) + " from now on" else "Moved to " + catName(category) + (if (name != null) ". Other " + payName(i) + " payments follow" else "")
    payEdit(words, now = { if (i.tag != PayTag.DUPLICATE) rows = nowCategory(rows, r, kind, category) }) { c ->
        // A duplicate stays one: its category follows its shop's.
        if (i.tag != PayTag.DUPLICATE || name == null) Storage.setOverride(c, r.id, kind, category)
        if (name != null) Storage.setPayeeRule(c, name, kind, category)
        else MessageShape.key(r.raw, r.source)?.let { Storage.setShapeRule(c, it, kind, category) }
    }
}

/** Leaves a payment out of every total, or counts it again. One left out by its category or by "leave out EMIs" brings that back in. */
internal fun AppState.payCount(i: PayItem, on: Boolean) {
    val r = i.row
    if (on && i.tag == PayTag.OUT_OF_BUDGET) {
        if (r.kind == Kind.EXPENSE) { excludeEmi = false; message = LookMessage("EMIs count in totals again") { excludeEmi = true }; return }
        fun set(counts: Boolean) { scope.launch { withContext(Dispatchers.IO) { Storage.setCategoryCounts(context, r.category, counts) }; catOff = withContext(Dispatchers.IO) { Storage.categoriesOff(context) }; refreshRows() } }
        set(true); message = LookMessage(catName(r.category) + " counts in totals again") { set(false) }; return
    }
    payEdit(if (on) "Counted in totals again" else "Left out of totals", now = {
        Analytics.notCounted = if (on) Analytics.notCounted - r.id else Analytics.notCounted + r.id
        rows = nowKind(rows, r.id, if (!on) Kind.IGNORE else if (r.kind != Kind.IGNORE) r.kind else if (r.direction == Dir.DEBIT) Kind.EXPENSE else if (r.category == "Refund") Kind.REFUND else Kind.INCOME)
    }) { c ->
        Storage.setNotCounted(c, r.id, !on)
        // Switched off before this mark existed (it was turned into "Ignore"): count it again as spending or income.
        if (on && r.kind == Kind.IGNORE && Storage.overrideOf(c, r.id)?.first == Kind.IGNORE.key)
            Storage.setOverride(c, r.id, if (r.direction == Dir.DEBIT) Kind.EXPENSE else Kind.INCOME, r.category.takeIf { it != "Ignore" } ?: "Unknown")
    }
}

/** Says what money from a person was (approved page, Payments): income counts as money in; paid back and something else stay listed and count as neither. */
internal fun AppState.payPersonIn(i: PayItem, what: String) {
    val r = i.row; val counts = what == "inc"
    val words = when (what) { "inc" -> "Counted as income."; "back" -> "Not counted as income."; else -> "Counted as neither." }
    payEdit(words, now = { if (!counts) { Analytics.notCounted = Analytics.notCounted + r.id; rows = nowKind(rows, r.id, Kind.IGNORE) } }) { c ->
        Storage.setPersonIn(c, r.id, what); if (!counts) Storage.setNotCounted(c, r.id, true)
    }
}

internal fun AppState.payDuplicate(i: PayItem) = payEdit("Marked as duplicate. It isn’t counted", now = { rows = nowKind(rows, i.id, Kind.IGNORE, DUPLICATE) }) { c -> Storage.setOverride(c, i.id, Kind.IGNORE, "Duplicate") }
internal fun AppState.payNotDuplicate(i: PayItem) = payEdit("Counted again", now = { rows = nowKind(rows, i.id, Kind.EXPENSE, i.category.ifEmpty { "Unknown" }) }) { c -> Storage.clearOverride(c, i.id) }

/** [refund] pays back [purchase]. [fromRefund]: chosen on the refund's own page. */
internal fun AppState.payLink(purchase: PayItem, refund: Row, fromRefund: Boolean) =
    payEdit(if (fromRefund) "Linked to " + payName(purchase) else "Refund linked. " + payMoney((purchase.paise - purchase.refunded - refund.paise).coerceAtLeast(0)) + " counts now", now = {
        RefundFor.byId = RefundFor.byId + (refund.id to purchase.id); rows = nowKind(rows, refund.id, Kind.REFUND, purchase.row.category)
    }) { c ->
        Storage.setOverride(c, refund.id, Kind.REFUND, purchase.row.category); Storage.setRefundFor(c, refund.id, purchase.id)
    }
internal fun AppState.payUnlink(refunds: List<Row>, fromRefund: Boolean) = payEdit(if (fromRefund) "Unlinked" else "Refund unlinked", now = {
    RefundFor.byId = RefundFor.byId - refunds.mapTo(HashSet()) { it.id }; rows = refunds.fold(rows) { l, r -> nowKind(l, r.id, Kind.REFUND, "Refund") }
}) { c ->
    refunds.forEach { Storage.setRefundFor(c, it.id, null); Storage.clearOverride(c, it.id); Storage.setRefundLink(c, it.id, false) }
}

internal fun AppState.payRename(i: PayItem, to: String, all: Boolean) {
    val from = i.row.counterparty?.takeIf { it.isNotBlank() }
    if (all && from != null) {
        PayNav.shop?.let { if (it.name.equals(from, ignoreCase = true)) PayNav.shop = ShopRef(to, it.into) }
        payEdit("Renamed to $to everywhere", now = { rows = nowNamed(rows, i.row, to, all = true) }) { c -> Storage.setAlias(c, from, to) }
    } else payEdit("This payment is now $to", now = { rows = nowNamed(rows, i.row, to, all = false) }) { c -> Storage.setTitle(c, i.baseId, to) }
}

internal fun AppState.payNote(i: PayItem, note: String, quiet: Boolean = false) = payEdit(if (quiet) null else "Note saved", now = { Notes.byId = if (note.isBlank()) Notes.byId - i.baseId else Notes.byId + (i.baseId to note) }) { c -> Storage.setNote(c, i.baseId, note) }

/** [shares]: what each of the others owes, in paise; the rest is yours. */
internal fun AppState.paySplit(i: PayItem, shares: List<Pair<String, Long>>) {
    val mine = yourShare(i.paise, shares.map { it.second }) ?: return
    val category = i.row.category
    payEdit("Split " + (shares.size + 1) + " ways. Your share is " + payMoney(mine), now = { rows = nowSplit(rows, i, shares) }) { c ->
        Storage.setSplit(c, i.baseId, (listOf(mine to category) + shares.map { (n, a) -> a to Storage.PERSON_PART + n }).filter { it.first > 0 }.map { it.first / 100.0 to it.second })
        Storage.setGroupOfSplit(c, i.baseId, null)
    }
    loadGroups()
}
internal fun AppState.payUnsplit(i: PayItem) { payEdit("Split removed", now = { rows = nowSplit(rows, i, emptyList()) }) { c -> Storage.setSplit(c, i.baseId, null); Storage.setGroupOfSplit(c, i.baseId, null) }; loadGroups() }

internal fun AppState.payDelete(i: PayItem) = payEdit("Deleted " + payName(i), now = { rows = rows.filter { it.id.substringBefore('#') != i.baseId } }) { c ->
    Storage.setSplit(c, i.baseId, null); Storage.setGroupOfSplit(c, i.baseId, null); Storage.setOverride(c, i.baseId, Kind.IGNORE, Storage.DELETED)
}

// ---- several payments picked at once (long press in Payments), and the payment page's questions ----

/** Picked payments to one category. Only these change: their shops keep what they had for other payments. */
internal fun AppState.pickCategory(list: List<Row>, category: String) {
    val kind = kindOfCategory(category)
    payEdit("Moved " + plural(list.size, "payment", "payments") + " to " + catName(category), now = { val ids = list.mapTo(HashSet()) { it.id }; rows = rows.map { if (it.id in ids) it.copy(category = category, kind = if (it.kind == Kind.IGNORE) it.kind else kind) else it } }) { c ->
        list.forEach { Storage.setOverride(c, it.id, kind, category) }
    }
}
/** One name for every picked payment, replacing what each was called. */
internal fun AppState.pickRename(list: List<Row>, to: String) =
    payEdit(plural(list.size, "payment", "payments") + " renamed to $to", now = { rows = list.fold(rows) { l, r -> nowNamed(l, r, to, all = false) } }) { c -> list.forEach { Storage.setTitle(c, it.id.substringBefore('#'), to) } }
/** One note for every picked payment; blank takes their notes away. */
internal fun AppState.pickNote(list: List<Row>, note: String) {
    val ids = list.map { it.id.substringBefore('#') }.distinct()
    payEdit(if (note.isBlank()) "Notes removed" else "Note saved on " + plural(ids.size, "payment", "payments"), now = { Notes.byId = if (note.isBlank()) Notes.byId - ids.toSet() else Notes.byId + ids.map { it to note } }) { c -> ids.forEach { Storage.setNote(c, it, note) } }
}
/** Puts payments in an event; a blank name takes them out. Insights > Events follows. */
internal fun AppState.payEvent(list: List<Row>, event: String) {
    val ids = list.map { it.id.substringBefore('#') }.distinct(); val was = list.mapNotNull { Events.of(it) }.distinct()
    val words = if (event.isBlank()) "Taken out of " + (was.singleOrNull() ?: "their events") else "Added to $event"
    payEdit(words, now = { Events.byId = if (event.isBlank()) Events.byId - ids.toSet() else Events.byId + ids.map { it to event } }) { c -> ids.forEach { Storage.setEvent(c, it, event) } }
}

/** "Same payment twice?" Yes: [drop], the message that says less (or the later one), is left out. */
internal fun AppState.payTwinSame(drop: Row) {
    payEdit("Counted once. The copy is left out", now = { rows = nowKind(rows, drop.id, Kind.IGNORE, DUPLICATE) }) { c -> Storage.setOverride(c, drop.id, Kind.IGNORE, "Duplicate") }
}
/** No: they are two payments, and Zelu won't ask again. */
internal fun AppState.payTwinBoth(a: Row, b: Row) { val k = a.id + "|" + b.id; payEdit("Kept as two payments", now = { dupOk = dupOk + k }) { c -> Storage.markDupOk(c, k) } }
/** "Refund for X?" Yes ties it to that payment; no keeps it as money in and asks no more. */
internal fun AppState.payRefundAnswer(refund: Row, purchase: Row, yes: Boolean) = payEdit(if (yes) "Linked to " + niceName(purchase.counterparty ?: catName(purchase.category)) else "Kept as money in", now = {
    refundSuggestions = refundSuggestions.filter { it.first.id != refund.id }; if (yes) RefundFor.byId = RefundFor.byId + (refund.id to purchase.id)
}) { c -> Storage.setRefundLink(c, refund.id, yes); Storage.setRefundFor(c, refund.id, if (yes) purchase.id else null) }
/** "Same as X?" Yes: every payment to [from] takes the name [to]. */
internal fun AppState.paySameName(from: String, to: String) = payEdit("Joined with " + niceName(to), now = {}) { c -> Storage.setAlias(c, from, to) }
/** Two names, or a payee and a loan, that are not the same: not asked again. */
internal fun AppState.payNotSame(a: String, b: String, words: String) { val k = PayeeMatch.pairKey(a, b); payEdit(words, now = { notSamePairs = notSamePairs + k }) { c -> Storage.setNotSame(c, k) } }
/** "Is this the loan's EMI?" Yes: this EMI and its repeats (same name, same amount) take the loan's name. */
internal fun AppState.payLoanEmi(r: Row, loan: String) {
    val ids = rows.filter { it.counterparty == r.counterparty && it.category == "EMI" && it.paise == r.paise }.map { it.id.substringBefore('#') }.distinct().ifEmpty { listOf(r.id.substringBefore('#')) }
    payEdit("Tied to " + niceName(loan), now = {}) { c -> ids.forEach { Storage.setTitle(c, it, loan) } }
}
