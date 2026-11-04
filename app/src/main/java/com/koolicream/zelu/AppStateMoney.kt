package com.koolicream.zelu

import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

// The main screen's actions on money: the fixed plan, duplicates and refunds, budgets and card preferences, bills,
// splits and groups, deleting a payment, and lending.
// Part of AppState: these read and change its state and save through Storage.

/** Adds or changes one item of the fixed plan (matched by id). */
fun AppState.saveFixedItem(item: FixedItem) {
    val (next, isNew) = AppLogic.withFixedItem(fixedPlan, item)
    fixedPlan = next
    scope.launch {
        val snap = withContext(Dispatchers.IO) { Storage.snapshot(context) }
        withContext(Dispatchers.IO) { Storage.saveFixedPlan(context, next) }
        // Undo takes an item straight back out, whether you added it or Zelu offered it.
        if (isNew) undo = context.getString(R.string.fixed_added, item.name) to snap
    }
}

/** Your own tick on a fixed item for a month: paid in cash, from another account, or a payee Zelu can't see. */
fun AppState.toggleFixedPaid(id: String, month: String) {
    val key = AppLogic.fixedPaidKey(id, month)
    val (next, on) = AppLogic.toggleFixedPaid(fixedPaid, id, month)
    fixedPaid = next
    scope.launch(Dispatchers.IO) { Storage.setFixedPaid(context, key, on) }
}

/** "Not fixed": this payee is not offered for the plan again. */
fun AppState.markNotFixed(payee: String) {
    notFixed = notFixed + payee.lowercase().trim()
    scope.launch {
        val snap = withContext(Dispatchers.IO) { Storage.snapshot(context) }
        withContext(Dispatchers.IO) { Storage.setNotFixed(context, payee) }
        undo = context.getString(R.string.fixed_wont_ask, niceName(payee)) to snap
    }
}

fun AppState.deleteFixedItem(id: String) {
    val gone = fixedPlan.firstOrNull { it.id == id } ?: return
    val next = fixedPlan.filter { it.id != id }
    fixedPlan = next
    scope.launch {
        val snap = withContext(Dispatchers.IO) { Storage.snapshot(context) }
        withContext(Dispatchers.IO) { Storage.saveFixedPlan(context, next) }
        undo = context.getString(R.string.fixed_removed, gone.name) to snap
    }
}

fun AppState.setFixed(name: String, amount: Double) {
    scope.launch {
        withContext(Dispatchers.IO) { Storage.setFixed(context, name, amount) }
        fixed = withContext(Dispatchers.IO) { Storage.loadFixed(context) }
    }
}

// Two messages for one payment: hide the one that says less (it is the same payment), or keep both (they are two).
fun AppState.hideDuplicate(a: Row, b: Row) {
    val drop = AppLogic.duplicateToHide(a, b)
    decide(drop.id, Kind.IGNORE, "Duplicate", null, false)
}

fun AppState.keepBothDuplicates(a: Row, b: Row) {
    scope.launch {
        withContext(Dispatchers.IO) { Storage.markDupOk(context, a.id + "|" + b.id) }
        dupOk = withContext(Dispatchers.IO) { Storage.dupOk(context) }
    }
}

fun AppState.answerRefund(refundId: String, yes: Boolean) {
    scope.launch {
        val snap = withContext(Dispatchers.IO) { Storage.snapshot(context) }
        withContext(Dispatchers.IO) { Storage.setRefundLink(context, refundId, yes) }
        refreshRows()
        undo = (if (yes) "Refund matched to the spend" else "Refund kept separate") to snap
    }
}

fun AppState.setBudget(category: String, amount: Double) {
    scope.launch {
        withContext(Dispatchers.IO) { Storage.setBudget(context, category, amount) }
        budgets = withContext(Dispatchers.IO) { Storage.loadBudgets(context) }
    }
}

fun AppState.setCardPref(account: String, day: Int, budget: Double) {
    scope.launch {
        withContext(Dispatchers.IO) { Storage.setCardPref(context, account, day, budget) }
        cardPrefs = withContext(Dispatchers.IO) { Storage.loadCardPrefs(context) }
        monthlyBudget = withContext(Dispatchers.IO) { Storage.loadMonthlyBudget(context) }
    }
}

fun AppState.markReminder(id: String, done: Boolean) {
    scope.launch {
        withContext(Dispatchers.IO) { Storage.setReminderDone(context, id, done) }
        reminderState = withContext(Dispatchers.IO) { Storage.loadReminderState(context) }
        reminders = withContext(Dispatchers.IO) { Storage.loadReminders(context) }
    }
}

fun AppState.loadGroups() {
    scope.launch {
        groups = withContext(Dispatchers.IO) { Storage.loadGroups(context) }
        groupOf = withContext(Dispatchers.IO) { Storage.groupOfSplits(context) }
    }
}

/** Saves a split with people: your share keeps the payment's category, each person's share is money lent to them. */
fun AppState.savePeopleSplit(t: Row, yours: Double, shares: List<Pair<String, Double>>, group: String?) {
    scope.launch {
        val parts = AppLogic.peopleSplitParts(t.category, yours, shares, Storage.PERSON_PART)
        withContext(Dispatchers.IO) {
            Storage.setSplit(context, t.id, parts)
            Storage.setGroupOfSplit(context, t.id, group)
        }
        refreshRows()
        groupOf = withContext(Dispatchers.IO) { Storage.groupOfSplits(context) }
    }
}

/** Deletes a payment: it leaves every list and total. Undo brings it back. */
fun AppState.deletePayment(r: Row) {
    scope.launch {
        val snap = withContext(Dispatchers.IO) { Storage.snapshot(context) }
        val base = r.id.substringBefore('#')
        withContext(Dispatchers.IO) {
            Storage.setSplit(context, base, null)
            Storage.setGroupOfSplit(context, base, null)
            Storage.setOverride(context, base, Kind.IGNORE, Storage.DELETED)
        }
        refreshRows()
        undo = context.getString(R.string.payment_deleted) to snap
    }
}

/** Takes a split apart again: the payment is one row, whole, with its category. */
fun AppState.removeSplit(r: Row) {
    scope.launch {
        val snap = withContext(Dispatchers.IO) { Storage.snapshot(context) }
        val base = r.id.substringBefore('#')
        withContext(Dispatchers.IO) { Storage.setSplit(context, base, null); Storage.setGroupOfSplit(context, base, null) }
        refreshRows()
        groupOf = withContext(Dispatchers.IO) { Storage.groupOfSplits(context) }
        undo = context.getString(R.string.split_removed) to snap
    }
}

/** A refund you matched by hand: it nets against the purchase's category, the way an automatic match does. */
fun AppState.linkRefund(refund: Row, purchase: Row) {
    scope.launch {
        val snap = withContext(Dispatchers.IO) { Storage.snapshot(context) }
        withContext(Dispatchers.IO) { Storage.setOverride(context, refund.id, Kind.REFUND, purchase.category) }
        refreshRows()
        undo = context.getString(R.string.refund_linked, purchase.category) to snap
    }
}

/** Two messages for one payment, matched by hand: the other one is hidden as a duplicate. */
fun AppState.linkDuplicate(keep: Row, drop: Row) {
    scope.launch {
        val snap = withContext(Dispatchers.IO) { Storage.snapshot(context) }
        withContext(Dispatchers.IO) { Storage.setOverride(context, drop.id, Kind.IGNORE, "Duplicate") }
        refreshRows()
        undo = context.getString(R.string.duplicate_hidden) to snap
    }
}

/** The payment page's switch: off leaves the payment out of every total, on counts it again as exactly what it was. */
fun AppState.setCounted(r: Row, counted: Boolean) {
    scope.launch {
        val snap = withContext(Dispatchers.IO) { Storage.snapshot(context) }
        val base = r.id.substringBefore('#')
        withContext(Dispatchers.IO) {
            Storage.setNotCounted(context, r.id, !counted)
            // Switched off before this mark existed (it was turned into "Ignore"): count it again as spending or income.
            if (counted) AppLogic.recountAs(r, true, Storage.overrideOf(context, r.id)?.first)
                ?.let { (kind, category) -> Storage.setOverride(context, r.id, kind, category) }
        }
        refreshRows()
        undo = context.getString(if (counted) R.string.counted_again else R.string.not_counted_now) to snap
    }
}

fun AppState.saveGroup(name: String, members: List<String>) {
    scope.launch {
        withContext(Dispatchers.IO) { Storage.saveGroup(context, name, members) }
        groups = withContext(Dispatchers.IO) { Storage.loadGroups(context) }
    }
}

fun AppState.setRepayment(personKey: String, amount: Double) {
    scope.launch {
        withContext(Dispatchers.IO) { Storage.setRepaid(context, personKey, amount) }
        repaid = withContext(Dispatchers.IO) { Storage.loadRepaid(context) }
    }
}
