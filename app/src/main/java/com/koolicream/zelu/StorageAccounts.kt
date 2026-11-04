package com.koolicream.zelu

import android.content.Context
import org.json.JSONObject

// Your accounts, cards and loans: which labels you confirmed, hid or joined, their balances, card limits and
// card preferences.
// Part of Storage: these use its lock and its database helpers (readKv, putKv, doc...).

fun Storage.cardNetworks(context: Context): Map<String, String> = synchronized(lock) { cardNetAuto + readKv(context, "card_networks.json").mapValues { it.value.first } }

fun Storage.setCardNetwork(context: Context, account: String, network: String?) = synchronized(lock) {
    val kv = readKv(context, "card_networks.json").toMutableMap()
    if (network == null) kv.remove(account) else kv[account] = network to ""
    writeKv(context, "card_networks.json", kv)
}

fun Storage.accountRegistry(context: Context): Map<String, Pair<String, String>> = synchronized(lock) { readKv(context, ACCOUNTS_FILE) }

fun Storage.declinedKeys(context: Context): Set<String> =
    accountRegistry(context).filter { it.value.first == "declined" }.keys

// Declined and duplicate accounts both disappear from balances and limits.
private fun Storage.hiddenKeys(context: Context): Set<String> =
    accountRegistry(context).filter { it.value.first != "accepted" }.keys

fun Storage.setAccountStatuses(context: Context, decisions: Map<String, Pair<String, String>>): Unit = synchronized(lock) {
    val kv = readKv(context, ACCOUNTS_FILE).toMutableMap()
    kv.putAll(decisions)
    writeKv(context, ACCOUNTS_FILE, kv)
}

fun Storage.accountsConfirmed(context: Context): Boolean =
    context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getBoolean("accounts_confirmed", false)

fun Storage.setAccountsConfirmed(context: Context) {
    context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putBoolean("accounts_confirmed", true).apply()
}

// ---- latest known bank balance per account (account -> amount, receivedMs) ----
// Source "b" = a balance-only alert (authoritative); "t" = tail of a debit/credit alert,
// used only for accounts that never send a balance-only alert.
private fun Storage.readBalFile(context: Context): MutableMap<String, Triple<Double, Long, String>> {
    val f = doc(context, "balances.json")
    val m = LinkedHashMap<String, Triple<Double, Long, String>>()
    if (!f.exists()) return m
    try {
        val o = f.readWithBackup { JSONObject(it) }
        val ks = o.keys()
        while (ks.hasNext()) {
            val k = ks.next(); val e = o.getJSONObject(k)
            m[k] = Triple(e.getDouble("a"), e.getLong("d"), e.optString("s", "b"))
        }
    } catch (e: Exception) { CrashLog.warn("Storage.readBalFile", e) }
    return m
}

/** Every account for the Your accounts screen, with what is joined into each. */
fun Storage.accountBook(context: Context): List<AccountBook.Acct> {
    loadRows(context)                                   // makes sure the caches below are current
    return AccountBook.build(labelStatsCache, autoPartCache, loanStatsCache, accountRegistry(context),
        loadBalances(context), loadLimits(context))
}

/** Save on an account's sheet (see [AccountBook.plan]). */
fun Storage.applyAccountPlan(context: Context, plan: AccountBook.Plan): Unit = synchronized(lock) {
    val kv = readKv(context, ACCOUNTS_FILE).toMutableMap()
    kv.putAll(plan.registry)
    writeKv(context, ACCOUNTS_FILE, kv)
    val apart = readKv(context, APART_FILE).toMutableMap()
    plan.apartAdd.forEach { apart[it] = "1" to "" }
    plan.apartRemove.forEach { apart.remove(it) }
    writeKv(context, APART_FILE, apart)
    learnSenderBanks(context, plan.registry)
}

// A number with no bank name that you join to an account of a bank: its sender belongs to that bank, so the next
// messages from it are read under that bank without asking.
private fun Storage.learnSenderBanks(context: Context, reg: Map<String, Pair<String, String>>) {
    val joins = reg.filter { it.value.first == "duplicate" && AccountBook.bankOf(it.key) == null && AccountBook.bankOf(it.value.second) != null }
    if (joins.isEmpty()) return
    val rows = readMap(context).values
    val learned = readKv(context, SENDER_BANK_FILE).toMutableMap()
    for ((label, v) in joins) {
        val bank = AccountBook.bankOf(v.second)!!.uppercase()
        val cores = rows.filter { it.account == label && it.source.isNotBlank() }.map { Parser.senderCore(it.source) }.filter { it.length >= 3 }.toSet()
        for (c in cores) learned[c] = bank to ""
    }
    writeKv(context, SENDER_BANK_FILE, learned)
    Parser.taughtBanks = learned.mapValues { it.value.first }
}

/** Continue on the screen: accounts shown and not removed are yours. */
fun Storage.confirmShownAccounts(context: Context): Unit = synchronized(lock) {
    val plan = AccountBook.confirmPlan(accountBook(context), accountRegistry(context))
    if (plan.isNotEmpty()) setAccountStatuses(context, plan)
}

/** "Not my account": removes the account and its payments from Zelu (the screen asks first). */
fun Storage.declineAccount(context: Context, key: String, type: String): Unit = synchronized(lock) {
    val kv = readKv(context, ACCOUNTS_FILE).toMutableMap()
    kv[key] = "declined" to type
    // What was joined into it comes back as its own accounts.
    for ((k, v) in kv.toMap()) if (v.first == "duplicate" && v.second == key) kv[k] = "accepted" to AccountBook.guessType(k)
    writeKv(context, ACCOUNTS_FILE, kv)
}

/** "This is my account" on a removed account. */
fun Storage.restoreAccount(context: Context, key: String): Unit = synchronized(lock) {
    val kv = readKv(context, ACCOUNTS_FILE).toMutableMap()
    kv[key] = "accepted" to (kv[key]?.second?.takeIf { it.isNotBlank() } ?: AccountBook.guessType(key))
    writeKv(context, ACCOUNTS_FILE, kv)
}

fun Storage.loadBalances(context: Context): Map<String, Pair<Double, Long>> {
    loadRows(context)                                   // makes sure autoMap is current
    val auto = autoMap
    val raw = loadBalancesRaw(context)
    val m = if (auto.isEmpty()) raw else {
        val joined = LinkedHashMap<String, Pair<Double, Long>>()
        for ((k, v) in raw) {
            val t = auto[k] ?: k
            val cur = joined[t]
            if (cur == null || v.second >= cur.second) joined[t] = v
        }
        joined
    }
    val joined = accountRegistry(context).filter { it.value.first == "duplicate" && !it.value.second.contains(" Loan ") }
    val withJoined = if (joined.isEmpty()) m else {
        val out = LinkedHashMap(m)
        for ((k, v) in joined) {
            val b = m[k] ?: continue
            var t = v.second; var hops = 0
            while (hops++ < 8) { val n = joined[t]?.second ?: break; if (n == t) break; t = n }
            val cur = out[t]
            if (cur == null || b.second > cur.second) out[t] = b
            if (t != k) out.remove(k)   // a joined label is no longer an account of its own
        }
        out
    }
    val d = hiddenKeys(context)
    return if (d.isEmpty()) withJoined else withJoined.filterKeys { it !in d }
}

private fun Storage.loadBalancesRaw(context: Context): Map<String, Pair<Double, Long>> = synchronized(lock) {
    readBalFile(context).mapValues { it.value.first to it.value.second }
}

// alerts: from balance-only messages; tails: from the end of payment messages. With replace (a rebuild) only what
// these messages say is kept, so a balance that no message produces any more does not linger.
fun Storage.saveBalances(context: Context, alerts: Map<String, Pair<Double, Long>>, tails: Map<String, Pair<Double, Long>>,
                 replace: Boolean = false): Unit = synchronized(lock) {
    if (alerts.isEmpty() && tails.isEmpty() && !replace) return@synchronized
    val cur = if (replace) LinkedHashMap<String, Triple<Double, Long, String>>() else readBalFile(context)
    for ((fresh, source) in listOf(alerts to "b", tails to "t")) for ((k, v) in fresh) {
        val c = cur[k]
        // The newest figure wins, whichever kind of SMS it came from.
        val take = c == null || v.second >= c.second
        if (take) cur[k] = Triple(v.first, v.second, source)
    }
    val o = JSONObject()
    for ((k, v) in cur) o.put(k, JSONObject().put("a", v.first).put("d", v.second).put("s", v.third))
    doc(context, "balances.json").writeKeepingBackup(o.toString())
}

// ---- latest available credit limit per card account ----
fun Storage.loadLimits(context: Context): Map<String, Pair<Double, Long>> = loadLimitsRaw(context).let { m ->
    val d = hiddenKeys(context); if (d.isEmpty()) m else m.filterKeys { k -> k.substringBefore("#total") !in d }
}

private fun Storage.loadLimitsRaw(context: Context): Map<String, Pair<Double, Long>> = synchronized(lock) {
    val f = doc(context, "limits.json")
    if (!f.exists()) return emptyMap()
    try {
        val o = f.readWithBackup { JSONObject(it) }
        val m = LinkedHashMap<String, Pair<Double, Long>>()
        val ks = o.keys()
        while (ks.hasNext()) { val k = ks.next(); val e = o.getJSONObject(k); m[k] = e.getDouble("a") to e.getLong("d") }
        m
    } catch (e: Exception) { CrashLog.warn("Storage.loadLimitsRaw", e); emptyMap() }
}

// A limit you typed in because no SMS states it. A later SMS that does state it replaces it.
fun Storage.manualLimitKeys(context: Context): Set<String> =
    context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getStringSet("manual_limits", emptySet()) ?: emptySet()

fun Storage.setManualLimit(context: Context, account: String, amount: Double): Unit = synchronized(lock) {
    val cur = loadLimits(context).toMutableMap()
    cur[account] = amount to System.currentTimeMillis()
    val o = JSONObject()
    for ((k, v) in cur) o.put(k, JSONObject().put("a", v.first).put("d", v.second))
    doc(context, "limits.json").writeKeepingBackup(o.toString())
    context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putStringSet("manual_limits", manualLimitKeys(context) + account).apply()
}

fun Storage.saveLimits(context: Context, fresh: Map<String, Pair<Double, Long>>): Unit = synchronized(lock) {
    if (fresh.isEmpty()) return@synchronized
    val cur = loadLimits(context).toMutableMap()
    val man = manualLimitKeys(context).toMutableSet()
    var manChanged = false
    for ((k, v) in fresh) { val c = cur[k]; if (c == null || v.second >= c.second) { cur[k] = v; if (man.remove(k)) manChanged = true } }
    if (manChanged) context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putStringSet("manual_limits", man).apply()
    val o = JSONObject()
    for ((k, v) in cur) o.put(k, JSONObject().put("a", v.first).put("d", v.second))
    doc(context, "limits.json").writeKeepingBackup(o.toString())
}

// ---- per-card preferences: billing cycle day + monthly budget ----
fun Storage.loadCardPrefs(context: Context): Map<String, Pair<Int, Double>> = synchronized(lock) {
    val f = doc(context, "card_prefs.json")
    if (!f.exists()) return emptyMap()
    try {
        val o = f.readWithBackup { JSONObject(it) }
        val m = HashMap<String, Pair<Int, Double>>()
        val ks = o.keys()
        while (ks.hasNext()) { val k = ks.next(); val e = o.getJSONObject(k); m[k] = e.optInt("d", 1) to e.optDouble("b", 0.0) }
        m
    } catch (e: Exception) { CrashLog.warn("Storage.loadCardPrefs", e); emptyMap() }
}

fun Storage.setCardPref(context: Context, account: String, day: Int, budget: Double): Unit = synchronized(lock) {
    val cur = loadCardPrefs(context).toMutableMap()
    cur[account] = day to budget
    val o = JSONObject()
    for ((k, v) in cur) o.put(k, JSONObject().put("d", v.first).put("b", v.second))
    doc(context, "card_prefs.json").writeKeepingBackup(o.toString())
}

// Accounts you chose not to show on Home.
// Kept in a file that backups carry; ones hidden by older versions (phone settings) are still read.
fun Storage.hiddenAccounts(context: Context): Set<String> = synchronized(lock) {
    readKv(context, HIDDEN_ACCT_FILE).keys +
        splitList(context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString("hidden_accounts", "") ?: "")
}

fun Storage.setAccountHidden(context: Context, account: String, hidden: Boolean): Unit = synchronized(lock) {
    putKv(context, HIDDEN_ACCT_FILE, account, if (hidden) "hidden" to "" else null)
    if (!hidden) {
        val old = splitList(context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString("hidden_accounts", "") ?: "") - account
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putString("hidden_accounts", old.joinToString(",")).apply()
    }
}

// ---- categories you don't want counted as spending ----
// Loans you have paid off: name -> the day you marked it closed. They stay on Home, frozen.

fun Storage.closedLoans(context: Context): Map<String, String> = synchronized(lock) { readKv(context, CLOSEDLOAN_FILE).mapValues { it.value.first } }

fun Storage.setLoanClosed(context: Context, name: String, closed: Boolean) = synchronized(lock) {
    val kv = readKv(context, CLOSEDLOAN_FILE).toMutableMap()
    if (closed) kv[name] = Dates.today() to "" else kv.remove(name)
    writeKv(context, CLOSEDLOAN_FILE, kv)
}
