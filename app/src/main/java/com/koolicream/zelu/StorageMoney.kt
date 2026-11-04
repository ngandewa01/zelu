package com.koolicream.zelu

import android.content.Context
import org.json.JSONObject

// Money plans and shares: budgets, the savings plan, your own categories, splits with people and their groups,
// and money lent and repaid.
// Part of Storage: these use its lock and its database helpers (readKv, putKv, doc...).

fun Storage.loadSplits(context: Context): Map<String, List<Pair<Double, String>>> = synchronized(lock) {
    val f = doc(context, SPLIT_FILE)
    if (!f.exists()) emptyMap() else try {
        val obj = f.readWithBackup { JSONObject(it) }; val out = HashMap<String, List<Pair<Double, String>>>()
        for (k in obj.keys()) {
            val arr = obj.getJSONArray(k)
            out[k] = (0 until arr.length()).map { i -> arr.getJSONObject(i).let { it.getDouble("a") to it.getString("c") } }
        }
        out
    } catch (e: Exception) { CrashLog.warn("Storage.loadSplits", e); emptyMap() }
}

fun Storage.setSplit(context: Context, id: String, parts: List<Pair<Double, String>>?): Unit = synchronized(lock) {
    val cur = loadSplits(context).toMutableMap()
    if (parts == null) cur.remove(id) else cur[id] = parts
    writeSplits(context, cur)
}

internal fun Storage.writeSplits(context: Context, splits: Map<String, List<Pair<Double, String>>>) {
    val obj = JSONObject()
    for ((k, v) in splits) obj.put(k, org.json.JSONArray().also { arr -> v.forEach { arr.put(JSONObject().put("a", it.first).put("c", it.second)) } })
    doc(context, SPLIT_FILE).writeKeepingBackup(obj.toString())
}

// ---- groups of people to split with, and which split was with which group ----

fun Storage.loadGroups(context: Context): Map<String, List<String>> = synchronized(lock) {
    readKv(context, GROUP_FILE).mapValues { it.value.first.split('\n').filter { n -> n.isNotBlank() } }
}

fun Storage.saveGroup(context: Context, name: String, members: List<String>?): Unit = synchronized(lock) {
    val kv = readKv(context, GROUP_FILE).toMutableMap()
    if (members == null) kv.remove(name) else kv[name] = members.joinToString("\n") to ""
    writeKv(context, GROUP_FILE, kv)
}

fun Storage.groupOfSplits(context: Context): Map<String, String> = synchronized(lock) { readKv(context, GROUP_OF_FILE).mapValues { it.value.first } }

fun Storage.setGroupOfSplit(context: Context, id: String, group: String?): Unit = synchronized(lock) {
    val kv = readKv(context, GROUP_OF_FILE).toMutableMap()
    if (group == null) kv.remove(id) else kv[id] = group to ""
    writeKv(context, GROUP_OF_FILE, kv)
}

// ---- lending repayments ----  person key (lowercased counterparty) -> amount repaid
fun Storage.loadRepaid(context: Context): Map<String, Double> = synchronized(lock) {
    val f = doc(context, REPAID_FILE)
    if (!f.exists()) return emptyMap()
    try {
        val o = f.readWithBackup { JSONObject(it) }
        val m = HashMap<String, Double>()
        val ks = o.keys()
        while (ks.hasNext()) { val k = ks.next(); m[k] = o.getDouble(k) }
        m
    } catch (e: Exception) { CrashLog.warn("Storage.loadRepaid", e); emptyMap() }
}

fun Storage.setRepaid(context: Context, personKey: String, amount: Double) = synchronized(lock) {
    val cur = loadRepaid(context).toMutableMap()
    if (amount <= 0.0) cur.remove(personKey) else cur[personKey] = amount
    val o = JSONObject()
    for ((k, v) in cur) o.put(k, v)
    doc(context, REPAID_FILE).writeKeepingBackup(o.toString())
}

// ---- per-category budgets ----
fun Storage.loadBudgets(context: Context): Map<String, Double> = synchronized(lock) {
    val f = doc(context, BUDGET_FILE)
    if (!f.exists()) return emptyMap()
    try {
        val o = f.readWithBackup { JSONObject(it) }
        val m = HashMap<String, Double>()
        val ks = o.keys()
        while (ks.hasNext()) { val k = ks.next(); m[k] = o.getDouble(k) }
        m
    } catch (e: Exception) { CrashLog.warn("Storage.loadBudgets", e); emptyMap() }
}

fun Storage.setBudget(context: Context, category: String, amount: Double) = synchronized(lock) {
    val cur = loadBudgets(context).toMutableMap()
    if (amount <= 0.0) cur.remove(category) else cur[category] = amount
    val o = JSONObject()
    for ((k, v) in cur) o.put(k, v)
    doc(context, BUDGET_FILE).writeKeepingBackup(o.toString())
}

// ---- savings plan inputs (SIP, EMI, goal...) ----
fun Storage.loadPlan(context: Context): Map<String, String> = synchronized(lock) {
    val f = doc(context, "plan.json")
    if (!f.exists()) return emptyMap()
    try {
        val o = f.readWithBackup { JSONObject(it) }; val m = HashMap<String, String>()
        val ks = o.keys(); while (ks.hasNext()) { val k = ks.next(); m[k] = o.getString(k) }
        m
    } catch (e: Exception) { CrashLog.warn("Storage.loadPlan", e); emptyMap() }
}

fun Storage.savePlan(context: Context, m: Map<String, String>): Unit = synchronized(lock) {
    val o = JSONObject(); for ((k, v) in m) o.put(k, v)
    doc(context, "plan.json").writeKeepingBackup(o.toString())
}

// ---- overall monthly spending budget ----
fun Storage.loadMonthlyBudget(context: Context): Double = synchronized(lock) {
    val f = doc(context, "monthly_budget.txt")
    if (!f.exists()) 0.0 else f.readText().trim().toDoubleOrNull()?.takeIf { it >= 0 } ?: 0.0
}

fun Storage.saveMonthlyBudget(context: Context, amount: Double): Unit = synchronized(lock) {
    doc(context, "monthly_budget.txt").writeKeepingBackup(amount.toString())
}

// ---- user-made categories (name -> emoji + colour) ----
fun Storage.loadCustomCats(context: Context): Map<String, Pair<String, Long>> = synchronized(lock) {
    val f = doc(context, "custom_categories.json")
    if (!f.exists()) return emptyMap()
    try {
        val o = f.readWithBackup { JSONObject(it) }
        val m = LinkedHashMap<String, Pair<String, Long>>()
        val ks = o.keys()
        while (ks.hasNext()) { val k = ks.next(); val e = o.getJSONObject(k); m[k] = e.getString("e") to e.getLong("c") }
        m
    } catch (e: Exception) { CrashLog.warn("Storage.loadCustomCats", e); emptyMap() }
}

fun Storage.addCustomCat(context: Context, name: String, emoji: String, color: Long): Unit = synchronized(lock) {
    val cur = loadCustomCats(context).toMutableMap()
    cur[name] = emoji to color
    val o = JSONObject()
    for ((k, v) in cur) o.put(k, JSONObject().put("e", v.first).put("c", v.second))
    doc(context, "custom_categories.json").writeKeepingBackup(o.toString())
}

fun Storage.removeCustomCat(context: Context, name: String): Unit = synchronized(lock) {
    val cur = loadCustomCats(context).toMutableMap()
    cur.remove(name)
    val o = JSONObject()
    for ((k, v) in cur) o.put(k, JSONObject().put("e", v.first).put("c", v.second))
    doc(context, "custom_categories.json").writeKeepingBackup(o.toString())
}

fun Storage.categoriesOff(context: Context): Set<String> = synchronized(lock) { readKv(context, CATOFF_FILE).keys }

fun Storage.setCategoryCounts(context: Context, category: String, counts: Boolean): Unit = synchronized(lock) {
    val kv = readKv(context, CATOFF_FILE).toMutableMap()
    if (counts) kv.remove(category) else kv[category] = "off" to ""
    writeKv(context, CATOFF_FILE, kv)
}

// ---- payments switched off on their page: not counted, but their type and category are kept ----

fun Storage.notCounted(context: Context): Set<String> = synchronized(lock) { readKv(context, NOT_COUNTED_FILE).keys }

fun Storage.setNotCounted(context: Context, id: String, off: Boolean): Unit = synchronized(lock) {
    val kv = readKv(context, NOT_COUNTED_FILE).toMutableMap()
    if (off) kv[id] = "1" to "" else kv.remove(id)
    writeKv(context, NOT_COUNTED_FILE, kv)
}
