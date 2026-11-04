package com.koolicream.zelu

import android.content.Context
import org.json.JSONObject

// Your decisions about payments: their type and category, notes, events, titles and renames, the payees and
// message shapes that learned a category, refunds you linked, and pairs you said are different or duplicates.
// Part of Storage: these use its lock and its database helpers (readKv, putKv, doc...).

// Pairs of payments you said are really two payments ("Keep both"), so they are not flagged again.
fun Storage.dupOk(context: Context): Set<String> = synchronized(lock) { readKv(context, "dup_ok.json").keys }

fun Storage.markDupOk(context: Context, key: String): Unit = synchronized(lock) {
    val kv = readKv(context, "dup_ok.json").toMutableMap()
    kv[key] = "1" to ""
    writeKv(context, "dup_ok.json", kv)
}

// ---- refund links: refund id -> true (same spend, net it) / false (not related) ----
fun Storage.loadRefundLinks(context: Context): Map<String, Boolean> = synchronized(lock) {
    val f = doc(context, "refund_links.json")
    if (!f.exists()) return emptyMap()
    try {
        val o = f.readWithBackup { JSONObject(it) }; val m = HashMap<String, Boolean>()
        val ks = o.keys(); while (ks.hasNext()) { val k = ks.next(); m[k] = o.getBoolean(k) }
        m
    } catch (e: Exception) { CrashLog.warn("Storage.loadRefundLinks", e); emptyMap() }
}

fun Storage.setRefundLink(context: Context, refundId: String, yes: Boolean): Unit = synchronized(lock) {
    val cur = loadRefundLinks(context).toMutableMap(); cur[refundId] = yes
    writeRefundLinks(context, cur)
}

internal fun Storage.writeRefundLinks(context: Context, links: Map<String, Boolean>) {
    val o = JSONObject(); for ((k, v) in links) o.put(k, v)
    doc(context, "refund_links.json").writeKeepingBackup(o.toString())
}

fun Storage.overrideOf(context: Context, id: String): Pair<String, String>? = synchronized(lock) { readKv(context, OVERRIDE_FILE)[id] }

fun Storage.setOverride(context: Context, id: String, kind: Kind, category: String) = synchronized(lock) {
    putKv(context, OVERRIDE_FILE, id, kind.key to category)
}

// Rename a payee, or merge it into another by giving it that payee's name. Rules follow the new name.
fun Storage.notes(context: Context): Map<String, String> = synchronized(lock) { readKv(context, NOTE_FILE).mapValues { it.value.first } }

fun Storage.setNote(context: Context, id: String, note: String): Unit = synchronized(lock) {
    putKv(context, NOTE_FILE, id, note.trim().takeIf { it.isNotEmpty() }?.let { it to "" })
}

fun Storage.events(context: Context): Map<String, String> = synchronized(lock) { readKv(context, EVENT_FILE).mapValues { it.value.first } }

fun Storage.setEvent(context: Context, id: String, event: String): Unit = synchronized(lock) {
    putKv(context, EVENT_FILE, id, event.trim().takeIf { it.isNotEmpty() }?.let { it to "" })
}

fun Storage.eventBudgets(context: Context): Map<String, Double> = synchronized(lock) {
    readKv(context, EVENT_BUDGET_FILE).mapNotNull { (k, v) -> v.first.toDoubleOrNull()?.let { k to it } }.toMap()
}

fun Storage.setEventBudget(context: Context, event: String, rupees: Double): Unit = synchronized(lock) {
    putKv(context, EVENT_BUDGET_FILE, event, if (rupees > 0) rupees.toString() to "" else null)
}

fun Storage.notSame(context: Context): Set<String> = synchronized(lock) { readKv(context, NOT_SAME_FILE).keys }

fun Storage.setNotSame(context: Context, key: String): Unit = synchronized(lock) { putKv(context, NOT_SAME_FILE, key, "no" to "") }

fun Storage.setAlias(context: Context, from: String, to: String): Unit = synchronized(lock) {
    val fk = from.lowercase().trim(); val target = to.trim()
    if (fk.isEmpty()) return@synchronized
    val kv = readKv(context, ALIAS_FILE).toMutableMap()
    if (target.isEmpty() || target.equals(from.trim(), ignoreCase = true)) kv.remove(fk)
    else {
        kv[fk] = target to ""
        if (kv[target.lowercase()]?.first.equals(from.trim(), ignoreCase = true)) kv.remove(target.lowercase())
        val rules = readKv(context, RULE_FILE).toMutableMap()
        val r = rules[fk]
        if (r != null && !rules.containsKey(target.lowercase())) { rules[target.lowercase()] = r; writeKv(context, RULE_FILE, rules) }
    }
    writeKv(context, ALIAS_FILE, kv)
}

fun Storage.setTitle(context: Context, id: String, title: String): Unit = synchronized(lock) {
    putKv(context, TITLE_FILE, id, if (title.isBlank()) null else title.trim() to "")
}

/** Keeps a payment's own name from the message even when others of its shape are given a title. */
fun Storage.keepNoTitle(context: Context, id: String): Unit = synchronized(lock) {
    putKv(context, TITLE_FILE, id, "" to "keep")
}

fun Storage.setShapeRule(context: Context, shape: String, kind: Kind, category: String) = synchronized(lock) {
    putKv(context, RULE_FILE, shape, kind.key to category)
}

fun Storage.setPayeeRule(context: Context, payee: String, kind: Kind, category: String) = synchronized(lock) {
    val key = payee.lowercase().trim()
    if (key.isEmpty()) return@synchronized
    putKv(context, RULE_FILE, key, kind.key to category)
}
