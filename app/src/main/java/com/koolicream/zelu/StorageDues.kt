package com.koolicream.zelu

import android.content.Context
import org.json.JSONObject

// The Dues page: bill reminders (read from messages and added by you), AutoPay mandates, and the fixed plan.
// Part of Storage: these use its lock and its database helpers (readKv, putKv, doc...).

private fun Storage.mandateToJson(m: Mandate) = JSONObject().put("key", m.key).put("merchant", m.merchant)
    .put("amount", m.amount ?: JSONObject.NULL).put("account", m.account).put("status", m.status)
    .put("next", m.nextDate ?: JSONObject.NULL).put("since", m.since).put("last", m.lastMs)
    .put("raw", m.raw).put("source", m.source)

private fun Storage.mandateFromJson(o: JSONObject) = Mandate(
    o.getString("key"), o.getString("merchant"), if (o.isNull("amount")) null else o.getDouble("amount"),
    o.optString("account"), o.getString("status"), if (o.isNull("next")) null else o.getString("next"),
    o.optLong("since"), o.optLong("last"), o.optString("raw"), o.optString("source"))

fun Storage.loadMandates(context: Context): List<Mandate> = synchronized(lock) {
    val f = doc(context, MANDATE_FILE)
    if (!f.exists()) emptyList() else try {
        val obj = f.readWithBackup { JSONObject(it) }; val out = ArrayList<Mandate>()
        // Your word beats the messages: a mandate you cancelled in your UPI app shows as ended here too.
        val mine = readKv(context, MANDATE_STATUS_FILE)
        for (k in obj.keys()) out.add(mandateFromJson(obj.getJSONObject(k)).let { m -> mine[m.key]?.first?.let { st -> m.copy(status = st) } ?: m })
        out.sortedByDescending { it.lastMs }
    } catch (e: Exception) { CrashLog.warn("Storage.loadMandates", e); emptyList() }
}

// The newest message about a mandate decides its status; older ones only fill in what is missing.
fun Storage.setMandateStatus(context: Context, key: String, status: String?): Unit = synchronized(lock) {
    putKv(context, MANDATE_STATUS_FILE, key, status?.let { it to "" })
}

fun Storage.endedMandateKeys(context: Context): Set<String> = synchronized(lock) {
    readKv(context, MANDATE_STATUS_FILE).filterValues { it.first == "ended" }.keys
}

fun Storage.saveMandates(context: Context, found: List<Mandate>, replace: Boolean = false): Unit = synchronized(lock) {
    val cur = if (replace) HashMap<String, Mandate>() else loadMandates(context).associateBy { it.key }.toMutableMap()
    for (m in found.sortedBy { it.lastMs }) {
        val e = cur[m.key]
        cur[m.key] = if (e == null) m else if (m.lastMs >= e.lastMs) m.copy(
            amount = m.amount ?: e.amount, account = m.account.ifBlank { e.account }, since = minOf(e.since, m.since),
            nextDate = if (m.status == "scheduled" || m.status == "active") (m.nextDate ?: e.nextDate) else null)
        else e.copy(amount = e.amount ?: m.amount, account = e.account.ifBlank { m.account }, since = minOf(e.since, m.since))
    }
    if (found.isNotEmpty() || replace) {
        val obj = JSONObject()
        for ((k, v) in cur) obj.put(k, mandateToJson(v))
        doc(context, MANDATE_FILE).writeKeepingBackup(obj.toString())
    }
}

// ---- reminders (Dues page) ----
fun Storage.saveReminders(context: Context, newOnes: List<Reminder>, replace: Boolean = false): Int = synchronized(lock) {
    val map = if (replace) HashMap<String, Reminder>() else readReminderMap(context).toMutableMap()
    var added = 0
    for (r in newOnes) if (!map.containsKey(r.id)) { map[r.id] = r; added++ }
    writeReminderMap(context, map)
    added
}

// A loan that only has payment notices (a "pay your dues" link) and no EMI debit yet is still a loan of yours.
internal fun Storage.loansFromNotices(context: Context, rows: List<Row>): Map<String, AccountBook.Stat> {
    val have = rows.mapNotNull { it.counterparty }.toSet()
    return readReminderMap(context).values
        .filter { r -> r.counterparty != null && r.counterparty !in have && LoanLink.isLoanName(r.counterparty) }
        .groupBy { it.counterparty!! }
        .mapValues { e -> val l = e.value.maxByOrNull { it.dueDate }!!; AccountBook.Stat(0, l.dueDate, l.amount, l.raw) }
}

fun Storage.loadReminders(context: Context): List<Reminder> = synchronized(lock) {
    val state = loadReminderState(context)
    // A bill you haven't ticked counts as paid when a payment clearly matches it (Reconcile.paidBy); yours always wins.
    val rows by lazy { loadRows(context) }
    val ended = endedMandateKeys(context)
    val sorted = (readReminderMap(context).values + manualReminders(context))
        // An autopay you marked ended has no upcoming debits.
        .filter { r -> ended.none { k -> r.id.startsWith("mand-$k-") } }
        .map { it.copy(done = state[it.id] ?: (Reconcile.paidBy(it, rows) != null)) }
        .sortedBy { it.dueDate }
    // Collapse true duplicates: same payee + amount whose due dates are within 3 days
    // (the same bill arriving as two SMS). Keeps the earliest.
    val out = ArrayList<Reminder>()
    for (r in sorted) {
        val key = (r.counterparty ?: "").lowercase().trim()
        val dup = out.any { d ->
            (d.counterparty ?: "").lowercase().trim() == key &&
                kotlin.math.abs(d.amount - r.amount) < 1.0 &&
                (-3..3).any { Dates.shiftDays(d.dueDate, it) == r.dueDate }
        }
        if (!dup) out.add(r)
    }
    out
}

// ---- bills you add yourself (rent, school fee...) — kept apart so an SMS re-read never removes them ----

private fun Storage.readManual(context: Context): org.json.JSONArray = try {
    val f = doc(context, MANUAL_FILE)
    if (f.exists()) f.readWithBackup { org.json.JSONArray(it) } else org.json.JSONArray()
} catch (e: Exception) { CrashLog.warn("Storage.readManual", e); org.json.JSONArray() }

fun Storage.addManualReminder(context: Context, name: String, amount: Double, dueDate: String, recurring: Boolean) = synchronized(lock) {
    val arr = readManual(context)
    arr.put(JSONObject().put("id", System.currentTimeMillis().toString()).put("name", name).put("amount", amount)
        .put("due", dueDate).put("recurring", recurring))
    doc(context, MANUAL_FILE).writeKeepingBackup(arr.toString())
}

// id is a reminder id ("man-<id>" or "man-<id>-<yyyy-MM>").
fun Storage.removeManualReminder(context: Context, reminderId: String) = synchronized(lock) {
    val base = reminderId.removePrefix("man-").substringBefore("-")
    val arr = readManual(context); val keep = org.json.JSONArray()
    for (i in 0 until arr.length()) if (arr.getJSONObject(i).getString("id") != base) keep.put(arr.getJSONObject(i))
    doc(context, MANUAL_FILE).writeKeepingBackup(keep.toString())
}

private fun Storage.manualReminders(context: Context): List<Reminder> {
    val arr = readManual(context)
    val out = ArrayList<Reminder>()
    val thisMonth = Dates.todayMonth()
    val lastMonth = Dates.shiftMonth(thisMonth, 1)
    for (i in 0 until arr.length()) {
        val o = arr.getJSONObject(i)
        val id = o.getString("id"); val due = o.getString("due"); val name = o.getString("name")
        val amt = o.getDouble("amount"); val rec = o.optBoolean("recurring", false)
        fun make(rid: String, d: String) = Reminder(rid, d, amt, null, name, "", rec, "Added by you", "manual")
        if (!rec) { out.add(make("man-$id", due)); continue }
        val day = due.substring(8, 10).toIntOrNull() ?: 1
        var ym = due.take(7)
        var guard = 0
        while (ym <= lastMonth && guard++ < 60) {
            if (ym >= Dates.shiftMonth(thisMonth, -3)) {
                val d = minOf(day, Dates.daysInMonth(ym))
                out.add(make("man-$id-$ym", "$ym-" + d.toString().padStart(2, '0')))
            }
            ym = Dates.shiftMonth(ym, 1)
        }
    }
    return out
}

// Explicit paid(true)/unpaid(false) override per reminder. An explicit entry always
// wins over the auto rules (past-month / matched-debit), so unmark works from any state.
fun Storage.setReminderDone(context: Context, id: String, done: Boolean) = synchronized(lock) {
    val m = loadReminderState(context).toMutableMap()
    m[id] = done
    val o = JSONObject()
    for ((k, v) in m) o.put(k, v)
    doc(context, REM_DONE_FILE).writeKeepingBackup(o.toString())
}

fun Storage.loadReminderState(context: Context): Map<String, Boolean> = synchronized(lock) {
    val f = doc(context, REM_DONE_FILE)
    if (!f.exists()) return emptyMap()
    return try {
        f.readWithBackup { txt ->
            if (txt.trimStart().startsWith("[")) {
                // legacy format: a JSON array of paid ids
                val arr = org.json.JSONArray(txt)
                (0 until arr.length()).associate { arr.getString(it) to true }
            } else {
                val o = JSONObject(txt)
                val m = HashMap<String, Boolean>()
                val ks = o.keys()
                while (ks.hasNext()) { val k = ks.next(); m[k] = o.getBoolean(k) }
                m
            }
        }
    } catch (e: Exception) { CrashLog.warn("Storage.loadReminderState", e); emptyMap() }
}

internal fun Storage.readReminderMap(context: Context): Map<String, Reminder> {
    val f = doc(context, REMINDER_FILE)
    if (!f.exists()) return emptyMap()
    return try {
        val obj = f.readWithBackup { JSONObject(it) }
        val out = HashMap<String, Reminder>()
        val keys = obj.keys()
        while (keys.hasNext()) { val k = keys.next(); out[k] = reminderFromJson(obj.getJSONObject(k)) }
        out
    } catch (e: Exception) { CrashLog.warn("Storage.readReminderMap", e); emptyMap() }
}

private fun Storage.writeReminderMap(context: Context, map: Map<String, Reminder>) {
    val obj = JSONObject()
    for ((k, r) in map) obj.put(k, reminderToJson(r))
    doc(context, REMINDER_FILE).writeKeepingBackup(obj.toString())
}

private fun Storage.reminderToJson(r: Reminder): JSONObject = JSONObject().apply {
    put("id", r.id); put("dueDate", r.dueDate); put("amount", r.amount)
    put("minAmount", r.minAmount ?: JSONObject.NULL)
    put("counterparty", r.counterparty ?: JSONObject.NULL)
    put("account", r.account); put("recurring", r.recurring)
    put("raw", r.raw); put("source", r.source)
}

private fun Storage.reminderFromJson(o: JSONObject): Reminder = Reminder(
    id = o.getString("id"),
    dueDate = o.getString("dueDate"),
    amount = o.getDouble("amount"),
    minAmount = if (o.isNull("minAmount")) null else o.getDouble("minAmount"),
    counterparty = if (o.isNull("counterparty")) null else o.getString("counterparty"),
    account = o.optString("account", ""),
    recurring = o.optBoolean("recurring", false),
    raw = o.optString("raw", ""),
    source = o.optString("source", ""),
)

// ---- the fixed plan: monthly, quarterly and yearly money-outs (see FixedPlan) ----
fun Storage.loadFixedPlan(context: Context): List<FixedItem> = synchronized(lock) {
    val f = doc(context, "fixed_plan.json")
    if (!f.exists()) return emptyList()
    try {
        val a = f.readWithBackup { org.json.JSONArray(it) }
        (0 until a.length()).map { k ->
            val o = a.getJSONObject(k)
            val ms = o.optJSONArray("m")
            FixedItem(o.getString("id"), o.getString("n"), o.getDouble("a"), o.optInt("e", 1),
                if (ms == null) emptySet() else (0 until ms.length()).map { ms.getInt(it) }.toSet(), o.optInt("d", 1), o.optString("p", ""))
        }
    } catch (e: Exception) { CrashLog.warn("Storage.loadFixedPlan", e); emptyList() }
}

/** Fixed items you ticked as paid yourself, as "<id>|<month>". */
fun Storage.fixedPaid(context: Context): Set<String> = synchronized(lock) { readKv(context, FIXED_PAID_FILE).keys }

fun Storage.setFixedPaid(context: Context, key: String, paid: Boolean): Unit = synchronized(lock) {
    putKv(context, FIXED_PAID_FILE, key, if (paid) "yes" to "" else null)
}

/** Payees you said are not fixed: never offered for the plan again. */
fun Storage.notFixed(context: Context): Set<String> = synchronized(lock) { readKv(context, NOT_FIXED_FILE).keys }

fun Storage.setNotFixed(context: Context, payee: String): Unit = synchronized(lock) { putKv(context, NOT_FIXED_FILE, payee.lowercase().trim(), "no" to "") }

fun Storage.saveFixedPlan(context: Context, items: List<FixedItem>): Unit = synchronized(lock) {
    val a = org.json.JSONArray()
    items.forEach { i ->
        a.put(JSONObject().put("id", i.id).put("n", i.name).put("a", i.amount).put("e", i.every)
            .put("m", org.json.JSONArray(i.months.sorted())).put("d", i.day).put("p", i.payee))
    }
    doc(context, "fixed_plan.json").writeKeepingBackup(a.toString())
}

// ---- fixed monthly outflow plan (name -> typical monthly amount) ----
fun Storage.loadFixed(context: Context): Map<String, Double> = synchronized(lock) {
    val f = doc(context, "fixed_outflow.json")
    if (!f.exists()) return emptyMap()
    try {
        val o = f.readWithBackup { JSONObject(it) }
        val m = LinkedHashMap<String, Double>()
        val ks = o.keys()
        while (ks.hasNext()) { val k = ks.next(); m[k] = o.getDouble(k) }
        m
    } catch (e: Exception) { CrashLog.warn("Storage.loadFixed", e); emptyMap() }
}

fun Storage.setFixed(context: Context, name: String, amount: Double) = synchronized(lock) {
    val cur = loadFixed(context).toMutableMap()
    if (amount <= 0.0) cur.remove(name) else cur[name] = amount
    val o = JSONObject()
    for ((k, v) in cur) o.put(k, v)
    doc(context, "fixed_outflow.json").writeKeepingBackup(o.toString())
}
