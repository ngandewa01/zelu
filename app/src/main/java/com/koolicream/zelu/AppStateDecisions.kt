package com.koolicream.zelu

import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

// The main screen's decisions: a payment's category (and messages like it), notes, events, names and titles.
// Part of AppState: these read and change its state and save through Storage.

// decisions
fun AppState.decide(id: String, kind: Kind, category: String, payee: String?, remember: Boolean) {
    val shape = shapeOf(id)
    scope.launch {
        val snap = withContext(Dispatchers.IO) { Storage.snapshot(context) }
        withContext(Dispatchers.IO) {
            Storage.setOverride(context, id, kind, category)
            if (remember && !payee.isNullOrBlank()) Storage.setPayeeRule(context, payee, kind, category)
        }
        refreshRows()
        askOpen = false
        undo = (if (remember && !payee.isNullOrBlank()) "Moved $payee to $category" else "Moved to $category") to snap
        // No payee name: offer the messages of the same shape, ticked, so you choose which of them follow.
        if (remember && payee.isNullOrBlank()) askSimilar(id, shape, kind, category, null)
    }
}

private fun AppState.askSimilar(id: String, shape: String?, kind: Kind?, category: String?, title: String?) {
    if (shape == null) return
    val others = AppLogic.similarTo(rows, id, shape)
    if (others.isEmpty()) {
        // Nothing else yet: remember it quietly for new messages like this one.
        scope.launch(Dispatchers.IO) {
            if (title != null) Storage.setTitle(context, shape, title) else if (kind != null && category != null) Storage.setShapeRule(context, shape, kind, category)
        }
        return
    }
    similarAsk = AppState.SimilarAsk(shape, kind, category, title, others)
}

/** Your answer to "Apply to similar messages?": the ticked ones follow; with future on, new ones will too. */
fun AppState.applySimilar(ask: AppState.SimilarAsk, picked: Set<String>, future: Boolean) {
    similarAsk = null
    scope.launch {
        val snap = withContext(Dispatchers.IO) { Storage.snapshot(context) }
        withContext(Dispatchers.IO) {
            ask.others.forEach { r ->
                val on = r.id in picked
                if (ask.title != null) {
                    if (on) Storage.setTitle(context, r.id, ask.title) else if (future) Storage.keepNoTitle(context, r.id)
                } else if (ask.kind != null && ask.category != null) {
                    // An unticked one keeps what it has, even once new messages like it follow your choice.
                    if (on) Storage.setOverride(context, r.id, ask.kind, ask.category) else if (future) Storage.setOverride(context, r.id, r.kind, r.category)
                }
            }
            if (future) {
                if (ask.title != null) Storage.setTitle(context, ask.shape, ask.title)
                else if (ask.kind != null && ask.category != null) Storage.setShapeRule(context, ask.shape, ask.kind, ask.category)
            }
        }
        refreshRows()
        undo = context.getString(R.string.applied_to_n_similar, picked.size) to snap
    }
}

/** Several payments moved to one category at once; with remember, their payees (or message shapes) learn it too. */
fun AppState.moveMany(list: List<Row>, kind: Kind, category: String, remember: Boolean) {
    if (list.isEmpty()) return
    scope.launch {
        val snap = withContext(Dispatchers.IO) { Storage.snapshot(context) }
        withContext(Dispatchers.IO) {
            list.forEach { r ->
                Storage.setOverride(context, r.id, kind, category)
                when (val learn = AppLogic.learnFrom(r, kind, remember)) {
                    is AppLogic.Learn.Payee -> Storage.setPayeeRule(context, learn.name, kind, category)
                    is AppLogic.Learn.Shape -> Storage.setShapeRule(context, learn.key, kind, category)
                    null -> {}
                }
            }
        }
        refreshRows()
        undo = context.getString(R.string.moved_n_payments, list.size, if (category in CustomCats.names) customLabel(category) else category) to snap
    }
}

/** The message shape of a payment that has no payee name of its own, or null. */
private fun AppState.shapeOf(id: String): String? = AppLogic.shapeOf(rows, id)

fun AppState.setNote(id: String, note: String) {
    scope.launch {
        val snap = withContext(Dispatchers.IO) { Storage.snapshot(context) }
        withContext(Dispatchers.IO) { Storage.setNote(context, id, note) }
        refreshRows()
        undo = context.getString(if (note.isBlank()) R.string.note_removed else R.string.note_saved) to snap
    }
}

/** Puts payments in an event ("" takes them out), undone together. */
fun AppState.setEvent(ids: List<String>, event: String) {
    scope.launch {
        val snap = withContext(Dispatchers.IO) { Storage.snapshot(context) }
        withContext(Dispatchers.IO) { ids.forEach { Storage.setEvent(context, it, event) } }
        refreshRows()
        undo = context.getString(if (event.isBlank()) R.string.event_removed else R.string.event_added, event) to snap
    }
}

/** A new name for an event: every payment in it, and its budget, follow. */
fun AppState.renameEvent(from: String, to: String) {
    val name = AppLogic.eventRename(from, to) ?: return
    scope.launch {
        val snap = withContext(Dispatchers.IO) { Storage.snapshot(context) }
        val ids = Events.byId.filterValues { it == from }.keys
        withContext(Dispatchers.IO) {
            ids.forEach { Storage.setEvent(context, it, name) }
            Events.budgets[from]?.let { Storage.setEventBudget(context, name, it); Storage.setEventBudget(context, from, 0.0) }
        }
        refreshRows()
        undo = context.getString(R.string.event_renamed, name) to snap
    }
}

/** Ends an event: its payments stay as they are, only the event goes. */
fun AppState.deleteEvent(name: String) {
    scope.launch {
        val snap = withContext(Dispatchers.IO) { Storage.snapshot(context) }
        val ids = Events.byId.filterValues { it == name }.keys
        withContext(Dispatchers.IO) { ids.forEach { Storage.setEvent(context, it, "") }; Storage.setEventBudget(context, name, 0.0) }
        refreshRows()
        undo = context.getString(R.string.event_deleted, name) to snap
    }
}

fun AppState.setEventBudget(event: String, rupees: Double) {
    scope.launch {
        withContext(Dispatchers.IO) { Storage.setEventBudget(context, event, rupees) }
        Events.budgets = withContext(Dispatchers.IO) { Storage.eventBudgets(context) }
    }
}

/** Deletes one of your own categories. Its payments, and the payees that were filed under it, move to [moveTo]. */
fun AppState.deleteCategory(name: String, moveTo: String) {
    scope.launch {
        val snap = withContext(Dispatchers.IO) { Storage.snapshot(context) }
        val inCat = rows.filter { it.category == name }
        val kind = AppLogic.kindForCategory(moveTo, IncomeCats.all)
        withContext(Dispatchers.IO) {
            inCat.forEach { Storage.setOverride(context, it.id, kind, moveTo) }
            inCat.mapNotNull { it.counterparty?.takeIf { c -> c.isNotBlank() } }.distinct()
                .forEach { Storage.setPayeeRule(context, it, kind, moveTo) }
            Storage.setBudget(context, name, 0.0)
            Storage.removeCustomCat(context, name)
        }
        CustomCats.map = withContext(Dispatchers.IO) { Storage.loadCustomCats(context) }
        budgets = withContext(Dispatchers.IO) { Storage.loadBudgets(context) }
        refreshRows()
        undo = context.getString(R.string.category_deleted, customLabel(name)) to snap
    }
}

/** The same note on several payments at once, undone together. */
fun AppState.setNotes(ids: List<String>, note: String) {
    scope.launch {
        val snap = withContext(Dispatchers.IO) { Storage.snapshot(context) }
        withContext(Dispatchers.IO) { ids.forEach { Storage.setNote(context, it, note) } }
        refreshRows()
        undo = context.getString(R.string.note_saved) to snap
    }
}

fun AppState.markNotSame(a: String, b: String) {
    val k = PayeeMatch.pairKey(a, b)
    notSamePairs = notSamePairs + k
    scope.launch(Dispatchers.IO) { Storage.setNotSame(context, k) }
}

fun AppState.renamePayee(from: String, to: String) {
    scope.launch {
        val snap = withContext(Dispatchers.IO) { Storage.snapshot(context) }
        withContext(Dispatchers.IO) { Storage.setAlias(context, from, to) }
        refreshRows()
        undo = (if (to.isBlank()) "Name reset" else "Renamed to ${to.trim()}") to snap
    }
}

fun AppState.retitle(id: String, title: String) {
    scope.launch {
        val snap = withContext(Dispatchers.IO) { Storage.snapshot(context) }
        val shape = shapeOf(id)
        withContext(Dispatchers.IO) { Storage.setTitle(context, id, title) }
        refreshRows()
        undo = "Title changed" to snap
        // A payment with no payee name: offer the same title to messages like it.
        if (title.isNotBlank()) askSimilar(id, shape, null, null, title.trim())
    }
}

/** One name for several payments at once (a loan's EMIs), undone together. */
fun AppState.retitleAll(ids: List<String>, title: String) {
    if (ids.isEmpty()) return
    scope.launch {
        val snap = withContext(Dispatchers.IO) { Storage.snapshot(context) }
        withContext(Dispatchers.IO) { ids.forEach { Storage.setTitle(context, it, title) } }
        refreshRows()
        undo = "Title changed" to snap
    }
}
