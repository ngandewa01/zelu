package com.koolicream.zelu

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

// Every change made from a payment's page. Each is one edit with the mock's own words in the message bar and one Undo.

/** [atOnce]: what the list shows straight away, before everything is read again. */
private fun AppState.payEdit(words: String?, atOnce: ((List<Row>) -> List<Row>)? = null, change: (Context) -> Unit) {
    scope.launch {
        val snap = withContext(Dispatchers.IO) { Storage.snapshot(context) }
        withContext(Dispatchers.IO) { change(context) }
        if (atOnce != null) { rows = atOnce(rows); message = null; if (words != null) undo = words to snap }
        refreshRows()
        if (atOnce != null) return@launch
        message = null
        if (words != null) undo = words to snap
    }
}

/** The kind of payment a spending category stands for. */
internal fun kindOfCategory(c: String): Kind = if (c == "Investment") Kind.INVEST else Kind.EXPENSE

/** Sets what a payment was; others to the same name follow, and so will new ones. [quiet] leaves the message bar alone. */
internal fun AppState.payCategory(i: PayItem, category: String, quiet: Boolean = false) {
    val r = i.row; val name = r.counterparty?.takeIf { it.isNotBlank() }; val kind = kindOfCategory(category)
    val words = if (quiet) null else if (i.unnamed) "Zelu will call " + payName(i) + " " + catName(category) + " from now on" else "Moved to " + catName(category) + (if (name != null) ". Other " + payName(i) + " payments follow" else "")
    payEdit(words) { c ->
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
    payEdit(if (on) "Counted in totals again" else "Left out of totals") { c ->
        Storage.setNotCounted(c, r.id, !on)
        // Switched off before this mark existed (it was turned into "Ignore"): count it again as spending or income.
        if (on && r.kind == Kind.IGNORE && Storage.overrideOf(c, r.id)?.first == Kind.IGNORE.key)
            Storage.setOverride(c, r.id, if (r.direction == Dir.DEBIT) Kind.EXPENSE else Kind.INCOME, r.category.takeIf { it != "Ignore" } ?: "Unknown")
    }
}

internal fun AppState.payDuplicate(i: PayItem) = payEdit("Marked as duplicate. It isn’t counted") { c -> Storage.setOverride(c, i.id, Kind.IGNORE, "Duplicate") }
internal fun AppState.payNotDuplicate(i: PayItem) = payEdit("Counted again") { c -> Storage.clearOverride(c, i.id) }

/** [refund] pays back [purchase]. [fromRefund]: chosen on the refund's own page. */
internal fun AppState.payLink(purchase: PayItem, refund: Row, fromRefund: Boolean) =
    payEdit(if (fromRefund) "Linked to " + payName(purchase) else "Refund linked. " + payMoney((purchase.paise - purchase.refunded - refund.paise).coerceAtLeast(0)) + " counts now") { c ->
        Storage.setOverride(c, refund.id, Kind.REFUND, purchase.row.category); Storage.setRefundFor(c, refund.id, purchase.id)
    }
internal fun AppState.payUnlink(refunds: List<Row>, fromRefund: Boolean) = payEdit(if (fromRefund) "Unlinked" else "Refund unlinked") { c ->
    refunds.forEach { Storage.setRefundFor(c, it.id, null); Storage.clearOverride(c, it.id); Storage.setRefundLink(c, it.id, false) }
}

internal fun AppState.payRename(i: PayItem, to: String, all: Boolean) {
    val from = i.row.counterparty?.takeIf { it.isNotBlank() }
    if (all && from != null) {
        PayNav.shop?.let { if (it.name.equals(from, ignoreCase = true)) PayNav.shop = ShopRef(to, it.into) }
        payEdit("Renamed to $to everywhere") { c -> Storage.setAlias(c, from, to) }
    } else payEdit("This payment is now $to") { c -> Storage.setTitle(c, i.baseId, to) }
}

internal fun AppState.payNote(i: PayItem, note: String, quiet: Boolean = false) = payEdit(if (quiet) null else "Note saved") { c -> Storage.setNote(c, i.baseId, note) }

/** [shares]: what each of the others owes, in paise; the rest is yours. */
internal fun AppState.paySplit(i: PayItem, shares: List<Pair<String, Long>>) {
    val mine = yourShare(i.paise, shares.map { it.second }) ?: return
    val category = i.row.category
    payEdit("Split " + (shares.size + 1) + " ways. Your share is " + payMoney(mine)) { c ->
        Storage.setSplit(c, i.baseId, (listOf(mine to category) + shares.map { (n, a) -> a to Storage.PERSON_PART + n }).filter { it.first > 0 }.map { it.first / 100.0 to it.second })
        Storage.setGroupOfSplit(c, i.baseId, null)
    }
    loadGroups()
}
internal fun AppState.payUnsplit(i: PayItem) { payEdit("Split removed") { c -> Storage.setSplit(c, i.baseId, null); Storage.setGroupOfSplit(c, i.baseId, null) }; loadGroups() }

internal fun AppState.payDelete(i: PayItem) = payEdit("Deleted " + payName(i), atOnce = { l -> l.filter { it.id.substringBefore('#') != i.baseId } }) { c ->
    Storage.setSplit(c, i.baseId, null); Storage.setGroupOfSplit(c, i.baseId, null); Storage.setOverride(c, i.baseId, Kind.IGNORE, Storage.DELETED)
}
