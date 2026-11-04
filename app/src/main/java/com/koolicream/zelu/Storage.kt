package com.koolicream.zelu

import android.content.Context
import org.json.JSONObject
import java.io.File

object Storage {

    internal val lock = Any()
    internal const val PREFS = "zelu_prefs"
    private const val KEY_SENDERS = "bank_senders"
    private const val KEY_OWN = "own_accounts"
    private const val KEY_DATA_VERSION = "data_version"
    private const val TXN_FILE = "transactions.json"
    private const val OVERRIDE_FILE = "overrides.json"   // per-transaction decisions
    private const val RULE_FILE = "payee_rules.json"     // learned payee -> kind/category
    internal const val REMINDER_FILE = "reminders.json"   // parsed bill/payment reminders
    internal const val REM_DONE_FILE = "reminder_done.json" // reminder ids ticked as paid
    internal const val REPAID_FILE = "lent_repaid.json"   // person -> amount repaid against money you lent
    internal const val MANDATE_STATUS_FILE = "mandate_status.json"   // autopays you marked ended (or active again) yourself
    internal const val FIXED_PAID_FILE = "fixed_paid.json"   // "<item id>|<YYYY-MM>" -> "yes": ticked as paid by you
    internal const val NOT_FIXED_FILE = "not_fixed.json"   // payee -> "no": not to be offered for the fixed plan
    private const val EVENT_FILE = "events.json"   // payment id -> the event it belongs to ("Wedding")
    private const val EVENT_BUDGET_FILE = "event_budgets.json"   // event -> its budget in rupees
    private const val NOTE_FILE = "notes.json"   // payment id -> your note ("Tea and samosa with team")
    internal const val HIDDEN_ACCT_FILE = "hidden_accounts.json"   // accounts kept off Home; their payments still count
    private const val NOT_SAME_FILE = "not_same.json"   // pairs of payee names you said are different places
    private const val ALIAS_FILE = "payee_alias.json"   // payee name -> the name you renamed / merged it into
    internal const val ACCOUNTS_FILE = "accounts.json"   // account / loan -> accepted, declined or joined into another ("duplicate"), and its type
    internal const val APART_FILE = "apart.json"         // accounts you separated: Zelu does not join them by itself again
    private const val TITLE_FILE = "title_overrides.json" // transaction id -> the title you gave it
    internal const val BUDGET_FILE = "category_budgets.json" // category -> monthly budget cap
    internal const val CLOSEDLOAN_FILE = "closed_loans.json"
    internal const val MANUAL_FILE = "manual_reminders.json"   // bills you added yourself
    internal const val SPLIT_FILE = "splits.json"
    internal const val GROUP_FILE = "split_groups.json"
    internal const val GROUP_OF_FILE = "split_group_of.json"
    internal const val CATOFF_FILE = "category_off.json"
    internal const val NOT_COUNTED_FILE = "not_counted.json"

    // Bump when parser/classifier changes so history rebuilds on next open.
    const val PARSER_VERSION = 91

    data class Settings(val bankSenders: String, val ownAccounts: String)

    fun dataVersion(context: Context): Int =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getInt(KEY_DATA_VERSION, 0)

    fun setDataVersion(context: Context, v: Int) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit().putInt(KEY_DATA_VERSION, v).apply()
    }

    fun loadSettings(context: Context): Settings {
        val p = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        return Settings(p.getString(KEY_SENDERS, "") ?: "", p.getString(KEY_OWN, "") ?: "")
    }

    fun saveSettings(context: Context, bankSenders: String, ownAccounts: String) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .putString(KEY_SENDERS, bankSenders).putString(KEY_OWN, ownAccounts).apply()
    }

    // Working out every payment's final category from years of messages is the slow part, so it is done in three
    // stages, each kept until something it reads changes: (1) the stored payments, (2) your decisions applied to them,
    // (3) accounts joined, repeats counted once, refunds and transfers matched. Moving one payment to another category
    // redoes (2) and (3) without reading every payment again; answering a refund question redoes only (3).
    // Each saved name has a version that every write to it raises; [epoch] covers a restore or erase.
    internal val versions = HashMap<String, Long>()
    private var epoch = 0L
    private fun bump(name: String) { versions[name] = (versions[name] ?: 0L) + 1; SafeFileStats.writes++ }
    internal fun v(vararg names: String) = names.joinToString(",") { (versions[it] ?: 0L).toString() }

    private class Decided(
        val rows: List<Row>, val overrides: Map<String, Pair<String, String>>, val rules: Map<String, Pair<String, String>>,
        val reg: Map<String, Pair<String, String>>, val apart: Set<String>, val catOff: Set<String>, val own: List<String>,
    )
    private var stage1: Pair<String, Map<String, Row>>? = null
    private var stage2: Pair<String, Decided>? = null
    private var stage3Key: String? = null
    private var cacheRows: List<Row> = emptyList()
    private var cacheRefunds: List<Pair<Row, Row>> = emptyList()

    fun loadRows(context: Context): List<Row> = loadRowsAndRefunds(context).first

    /** The payments, and the refunds that look like they belong to an earlier spend (refund, spend), read together. */
    fun loadRowsAndRefunds(context: Context): Pair<List<Row>, List<Pair<Row, Row>>> = synchronized(lock) {
        store(context)                                            // takes in any restored files first (raises versions)
        // The folder is part of every key, so sample data (its own folder) and your data never share a result.
        val k1 = context.filesDir.absolutePath + "|" + epoch + "|" + v(TXN_FILE, MANUAL_TXN_FILE)
        val own = loadSettings(context).ownAccounts
        val k2 = k1 + "|" + v(OVERRIDE_FILE, RULE_FILE, ALIAS_FILE, ACCOUNTS_FILE, APART_FILE, TITLE_FILE, CATOFF_FILE, SPLIT_FILE, NOT_COUNTED_FILE) + "|" + own
        val k3 = k2 + "|" + v("refund_links.json", REMINDER_FILE)
        if (k3 != stage3Key) {
            val base = stage1?.takeIf { it.first == k1 }?.second ?: (readMap(context) + manualTxns(context)).also { stage1 = k1 to it }
            val decided = stage2?.takeIf { it.first == k2 }?.second ?: decide(context, base).also { stage2 = k2 to it }
            cacheRows = reconcile(context, decided)
            cacheRefunds = lastRefunds
            stage3Key = k3
        }
        cacheRows to cacheRefunds
    }
    private var lastRefunds: List<Pair<Row, Row>> = emptyList()

    // Stage 2: your decisions (renames, titles, payee rules, overrides, splits, categories switched off) on each payment.
    private fun decide(context: Context, base: Map<String, Row>): Decided {
        val overrides = readKv(context, OVERRIDE_FILE)
        val rules = readKv(context, RULE_FILE)
        val aliases = readKv(context, ALIAS_FILE)
        fun resolve(n: String?): String? {
            var cur = n ?: return null
            var steps = 0
            while (steps < 6) {
                val next = aliases[cur.lowercase().trim()]?.first?.takeIf { it.isNotBlank() } ?: break
                if (next.equals(cur, ignoreCase = true)) break
                cur = next; steps++
            }
            return cur
        }
        val reg = readKv(context, ACCOUNTS_FILE)
        val apart = readKv(context, APART_FILE).keys
        val titles = readKv(context, TITLE_FILE)
        val catOff = readKv(context, CATOFF_FILE).keys
        val notCounted = readKv(context, NOT_COUNTED_FILE).keys
        val splits = loadSplits(context)
        val own = splitList(loadSettings(context).ownAccounts)
        // The same account written with different digit counts is joined here, unless you decided otherwise about that
        // label: you separated it, removed it, joined it yourself, or said it is not a savings account.
        val keep = apart + reg.filter { it.value.first != "accepted" || (it.value.second.isNotBlank() && it.value.second != "savings") }.keys
        val auto = Analytics.autoMerge(base.values.groupingBy { it.account }.eachCount()).filterKeys { it !in keep }
        autoMap = auto
        val rawStats = if (auto.isEmpty()) emptyMap() else AccountBook.stats(base.values.filter { it.account in auto })
        autoPartCache = auto.mapNotNull { (old, main) -> rawStats[old]?.let { old to (main to it) } }.toMap()
        val rows = base.values.map { r ->
            var row = auto[r.account]?.let { r.copy(account = it) } ?: r
            // A title you typed replaces the one read from the SMS, and the transaction is classified again under it.
            // A payment with no payee name is matched to others of the same message shape (see MessageShape): a title or
            // category you gave one of them is used for all of them, unless that payment has its own.
            val shape = if (r.counterparty.isNullOrBlank()) MessageShape.key(r.raw, r.source) else null
            (titles[r.id] ?: shape?.let { titles[it] })?.first?.takeIf { it.isNotBlank() }?.let { t ->
                val c = Classifier.classify(Txn(r.id, r.date, r.paise, r.direction, t, r.ref, r.raw, r.source, r.account), own)
                row = row.copy(counterparty = t, kind = c.kind, category = c.category)
            }
            if (titles[r.id] == null && shape?.let { titles[it] } == null && aliases.isNotEmpty()) { val n = resolve(r.counterparty); if (n != r.counterparty) row = row.copy(counterparty = n) }
            val payeeKey = (row.counterparty ?: "").lowercase().trim()
            if (payeeKey.isNotEmpty() && rules.containsKey(payeeKey)) {
                val (k, c) = rules.getValue(payeeKey)
                row = row.copy(kind = Kind.of(k), category = c)
            }
            if (payeeKey.isEmpty() || !rules.containsKey(payeeKey)) shape?.let { rules[it] }?.let { (k, c) -> row = row.copy(kind = Kind.of(k), category = c) }
            overrides[r.id]?.let { (k, c) -> row = row.copy(kind = Kind.of(k), category = c) }
            Classifier.ALIAS[row.category]?.let { row = row.copy(category = it) }
            if (row.kind == Kind.EXPENSE && row.category in catOff) row = row.copy(kind = Kind.IGNORE)
            // Switched off on its page: left out of every total, its type and category untouched (switching on brings them back).
            if (r.id in notCounted) row = row.copy(kind = Kind.IGNORE)
            row
        }.filter { it.category != DELETED }.newestFirst()   // a payment you deleted is gone everywhere (undo brings it back)
        // A payment you split becomes several rows that add up to it, one per category.
        val expanded = if (splits.isEmpty()) rows else rows.flatMap { r ->
            val parts = splits[r.id]
            if (parts == null || r.kind != Kind.EXPENSE || Math.abs(parts.sumOf { it.first } - r.amount) > 0.5) listOf(r)
            else parts.mapIndexed { i, pc ->
                val pid = r.id + "#" + (i + 1)
                // A part marked "@Name" is someone's share of a split with people: money you lent them, so it counts in
                // what they owe you and not in your spending.
                var part = if (pc.second.startsWith(PERSON_PART)) r.copy(id = pid, paise = paiseOf(pc.first), kind = Kind.LENT, category = "Lent",
                    counterparty = pc.second.removePrefix(PERSON_PART))
                else r.copy(id = pid, paise = paiseOf(pc.first), category = pc.second)
                overrides[pid]?.let { (k, c) -> part = part.copy(kind = Kind.of(k), category = c) }
                if (pid in notCounted) part = part.copy(kind = Kind.IGNORE)
                part
            }
        }
        return Decided(expanded, overrides, rules, reg, apart, catOff, own)
    }

    // Stage 3: accounts written several ways joined, retyped and joined by you; repeats counted once; EMI series,
    // transfers between your accounts and refunds matched.
    private fun reconcile(context: Context, d: Decided): List<Row> {
        val overrides = d.overrides; val rules = d.rules; val reg = d.reg; val apart = d.apart; val catOff = d.catOff; val own = d.own
        // A loan's EMI notice ("HDFC Loan 543 … INSTALLMENT of RS.9731 scheduled for debit on 05-apr") and the debit that
        // follows ("INR 9731 deducted … towards HDFC LTD UMRN") are one EMI: the debit takes the loan's name, so the
        // loan counts its EMIs. Only when the amount matches and the dates are within a few days; your own choices win.
        val loanDues = readReminderMap(context).values.filter { LoanLink.isLoanName(it.counterparty) }
        val expanded = if (loanDues.isEmpty()) d.rows else d.rows.map { r ->
            if (r.id in overrides) r else LoanLink.loanFor(r, loanDues)?.let { r.copy(counterparty = it, kind = Kind.EXPENSE, category = "EMI") } ?: r
        }
        // An account you joined into another on the Your accounts screen: its payments move to that account (or, for a
        // loan, to the bank's main account, since the money left from there). Applied once the labels are final, below.
        val dups = reg.filter { it.value.first == "duplicate" }.mapValues { it.value.second }
        // Accounts you said are a different type than Zelu guessed (say, a savings account it read as a card).
        val retype = reg.filter { it.value.first == "accepted" }
            .mapNotNull { (k, v) -> val n = relabel(k, v.second); if (n != k) k to n else null }.toMap()
        // A card/savings change also changes how its credits read (a card payment is a transfer; salary is income).
        fun reapply(r0: Row): Row {
            if (r0.id.contains('#') || overrides.containsKey(r0.id)) return r0
            val c = Classifier.classify(Txn(r0.id, r0.date, r0.paise, r0.direction, r0.counterparty, r0.ref, r0.raw, r0.source, r0.account), own)
            var row = r0.copy(kind = c.kind, category = c.category)
            val pk = (row.counterparty ?: "").lowercase().trim()
            if (pk.isNotEmpty() && rules.containsKey(pk)) { val (k, cat) = rules.getValue(pk); row = row.copy(kind = Kind.of(k), category = cat) }
            Classifier.ALIAS[row.category]?.let { row = row.copy(category = it) }
            if (row.kind == Kind.EXPENSE && row.category in catOff) row = row.copy(kind = Kind.IGNORE)
            return row
        }
        val canon = Reconcile.dedupCrossBank(Reconcile.canonicalizeAccounts(expanded, apart))
        val retyped = if (retype.isEmpty()) canon else canon.map { r ->
            val n = retype[r.account]
            if (n == null) r else reapply(r.copy(account = n))
        }
        // Every label before anything you joined is applied, for the Your accounts screen.
        labelStatsCache = AccountBook.stats(retyped)
        val joined = if (dups.isEmpty()) retyped else Reconcile.joinAccounts(retyped, dups)
        cardNetAuto = AccountBook.networks(joined)
        val declined = reg.filter { it.value.first == "declined" }.keys
        val userSet = overrides.keys
        val paired = Reconcile.pairRefunds(
            Reconcile.detectSelfTransfers(Reconcile.dedupBillers(Reconcile.inferEmiSeries(joined, userSet)), userSet),
            loadRefundLinks(context))
        lastRefunds = paired.suggestions
        val processed = paired.rows
        loanStatsCache = AccountBook.loanStats(processed) + loansFromNotices(context, processed)
        return (if (declined.isEmpty()) processed else processed.filter { it.account !in declined && (it.counterparty ?: "") !in declined }).newestFirst()
    }

    // The label an account takes once you say what it is: a savings account never carries "CC", a card always does.
    fun relabel(key: String, type: String): String = AccountBook.relabel(key, type)

    // ---- accounts you confirmed (or turned down) ----  key -> (status, type)
    // The network (Visa, Mastercard, RuPay...) of each credit card: read from its messages, and what you picked wins.
    @Volatile internal var cardNetAuto: Map<String, String> = emptyMap()

    // Adds payments not stored yet; with replace (a rebuild) the stored list becomes exactly these. Returns how many
    // were not stored before. Payments that can't be read are never overwritten by an ordinary save.
    fun saveRows(context: Context, newRows: List<Row>, replace: Boolean = false): Int = synchronized(lock) {
        val dao = try { txnDao(context) } catch (e: Exception) {
            CrashLog.warn("Read payments before saving", e)
            if (!replace) return@synchronized 0
            // A rebuild replaces every payment anyway; the file it could not read was kept aside as .corrupt.
            file(context, TXN_FILE).delete()
            ZeluDb.get(context).txns()
        }
        var added = 0
        ZeluDb.get(context).runInTransaction(Runnable {
            val before = dao.ids().toHashSet()
            if (replace) dao.deleteAll()
            val inserted = dao.insertNew(newRows.map(TxnEntity::of))
            newRows.forEachIndexed { i, r -> if (inserted[i] != -1L && r.id !in before) added++ }
        })
        bump(TXN_FILE)
        added
    }

    /** Every stored payment as one JSON object (id -> payment), the transactions.json a backup carries; null if unreadable. */
    fun transactionsJson(context: Context): String? = synchronized(lock) {
        val map = readMapOrNull(context) ?: return@synchronized null
        val obj = JSONObject()
        for ((k, r) in map) obj.put(k, rowToJson(r))
        obj.toString()
    }

    /** The payments as stored, before any of your decisions are applied (what a rebuild reads again). */
    fun storedRows(context: Context): Collection<Row> = synchronized(lock) { readMap(context).values }

    /** Reminders read from messages, as stored (not the ones you added yourself). */
    fun storedReminders(context: Context): Collection<Reminder> = synchronized(lock) { readReminderMap(context).values }

    // Payment IDs from a reference number used to be the same for money in and money out ("ref-629112345678"), so a
    // reversal replaced the payment it undid. Money in now has its own ID ("...-cr"). Your decisions about a payment
    // stored under the old ID move to the new one. Safe to run again: only stored credits with the old ID are renamed.
    fun migrateCreditIds(context: Context, rows: Collection<Row>): Unit = synchronized(lock) {
        val renames = Rebuild.creditRenames(rows)
        if (renames.isEmpty()) return@synchronized
        fun <V> moved(m: Map<String, V>): Map<String, V> = m.mapKeys { Rebuild.renameKey(it.key, renames) }
        for (name in listOf(OVERRIDE_FILE, TITLE_FILE, "dup_ok.json")) {
            val kv = readKv(context, name)
            if (kv.isNotEmpty()) writeKv(context, name, moved(kv))
        }
        val splits = loadSplits(context)
        if (splits.isNotEmpty()) writeSplits(context, moved(splits))
        val links = loadRefundLinks(context)
        if (links.isNotEmpty()) writeRefundLinks(context, moved(links))
    }

    // ---- senders you said are your bank ----
    private const val SENDER_FILE = "trusted_senders.json"
    fun trustedSenders(context: Context): Set<String> = synchronized(lock) { readKv(context, SENDER_FILE).keys }
    fun loadTrust(context: Context) = synchronized(lock) {
        applyTrust(readKv(context, SENDER_FILE))
        Parser.taughtBanks = readKv(context, SENDER_BANK_FILE).mapValues { it.value.first }
    }
    internal const val SENDER_BANK_FILE = "sender_banks.json"   // sender id -> the bank you told Zelu it belongs to
    private fun applyTrust(kv: Map<String, Pair<String, String>>) {
        Parser.trusted = kv.keys.toSet()
        Parser.walletSenders = kv.filter { it.value.first == "wallet" }.keys.toSet()
        Parser.otherSenders = kv.filter { it.value.first == "other" }.keys.toSet()
    }
    // type: "bank" (read as an account), "wallet" (spends not counted again) or "other" (read, with no account).
    fun trustSender(context: Context, address: String, type: String = "bank"): Unit = synchronized(lock) {
        val kv = readKv(context, SENDER_FILE).toMutableMap()
        kv[address.uppercase()] = type to ""
        writeKv(context, SENDER_FILE, kv)
        applyTrust(kv)
    }

    // ---- one payment split across categories ----  id -> [(amount, category)]; a category "@Name" is that person's share
    const val PERSON_PART = "@"
    // The category a payment you deleted is kept under, so the message is not read in again and undo can bring it back.
    const val DELETED = "Deleted"

    // Pairs of payments you said are really two payments ("Keep both"), so they are not flagged again.
    fun dupOk(context: Context): Set<String> = synchronized(lock) { readKv(context, "dup_ok.json").keys }
    fun markDupOk(context: Context, key: String): Unit = synchronized(lock) {
        val kv = readKv(context, "dup_ok.json").toMutableMap()
        kv[key] = "1" to ""
        writeKv(context, "dup_ok.json", kv)
    }

    // "Do it later" on the refund question hides that whole card for a day, then it comes back.
    fun refundSnoozed(context: Context): Boolean =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getLong("refund_later_until", 0L) > System.currentTimeMillis()
    fun snoozeRefund(context: Context, hours: Int = 24) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .putLong("refund_later_until", System.currentTimeMillis() + hours * 3_600_000L).apply()
    }

    // How many missed messages you have already seen, so the menu can show a dot when new ones appear.
    fun missedSeen(context: Context): Int = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getInt("missed_seen", 0)
    fun setMissedSeen(context: Context, n: Int) { context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putInt("missed_seen", n).apply() }

    // When messages were last read, and the date of the newest bank message found. A quick read sees only recent
    // messages, so the newest date seen before is kept when this read found nothing newer.
    fun setReadStamp(context: Context, readAt: Long, newestBank: Long) {
        val sp = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        sp.edit().putLong("last_read", readAt).putLong("newest_bank", maxOf(newestBank, sp.getLong("newest_bank", 0L))).apply()
    }
    // A bank message arrived (even with the app closed): remember its time, for the "last SMS" line on Home.
    fun noteBankSms(context: Context, ms: Long) {
        val sp = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        if (ms > sp.getLong("newest_bank", 0L)) sp.edit().putLong("newest_bank", ms).apply()
    }
    fun lastRead(context: Context): Long = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getLong("last_read", 0L)
    fun newestBank(context: Context): Long = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getLong("newest_bank", 0L)

    // Deletes everything Zelu keeps on this phone (files and saved settings). Theme and app lock are left alone.
    fun eraseAll(context: Context): Unit = synchronized(lock) {
        context.filesDir.listFiles()?.forEach { if (it.isFile) it.delete() }
        clearTransactions(context)
        try { store(context).let { it.clearAllKv(); it.clearAllDocs() } } catch (e: Exception) { CrashLog.warn("Erase decisions", e) }
        epoch++
        for (n in listOf(PREFS, "zelu_backup", "zelu_recap")) context.getSharedPreferences(n, Context.MODE_PRIVATE).edit().clear().apply()
    }

    /** Deletes every stored payment (Erase everything, and a fresh sample). */
    fun clearTransactions(context: Context): Unit = synchronized(lock) {
        try { ZeluDb.get(context).txns().deleteAll() } catch (e: Exception) { CrashLog.warn("Erase payments", e) }
        bump(TXN_FILE)
    }

    // Where "Report a problem" emails go. Fixed: it is ours, not something a user sets.
    const val DEFAULT_REPORT_EMAIL = "koolicream@gmail.com"
    fun reportEmail(context: Context): String {
        val p = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        // Earlier versions saved the report address on the phone; forget it once so everyone uses the current one.
        if (!p.getBoolean("report_email_reset_v2", false)) p.edit().remove("report_email").putBoolean("report_email_reset_v2", true).apply()
        return DEFAULT_REPORT_EMAIL
    }
    fun setReportEmail(context: Context, email: String) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putString("report_email", email.trim()).apply()
    }

    // Accounts you said "not mine" to come back and are asked about again.
    fun forgetDeclined(context: Context): Int = synchronized(lock) {
        val kv = readKv(context, ACCOUNTS_FILE).toMutableMap()
        val n = kv.count { it.value.first == "declined" }
        kv.entries.removeAll { it.value.first == "declined" }
        writeKv(context, ACCOUNTS_FILE, kv)
        n
    }

    // ---- UPI AutoPay / mandates (Dues page) ----
    internal const val MANDATE_FILE = "mandates.json"
    private const val MANUAL_TXN_FILE = "manual_txns.json"
    private const val HANDLED_FILE = "handled_sms.json"

    // ---- payments you added by hand from a message Zelu couldn't read ----
    fun addManualTxn(context: Context, row: Row, smsKey: String?): Unit = synchronized(lock) {
        val f = doc(context, MANUAL_TXN_FILE)
        val obj = try { if (f.exists()) f.readWithBackup { JSONObject(it) } else JSONObject() } catch (e: Exception) { CrashLog.warn("Storage.addManualTxn", e); JSONObject() }
        obj.put(row.id, rowToJson(row))
        f.writeKeepingBackup(obj.toString())
        if (smsKey != null) markSmsHandled(context, smsKey)
    }

    private fun manualTxns(context: Context): Map<String, Row> {
        val f = doc(context, MANUAL_TXN_FILE)
        if (!f.exists()) return emptyMap()
        return try {
            val obj = f.readWithBackup { JSONObject(it) }; val out = HashMap<String, Row>()
            for (k in obj.keys()) out[k] = rowFromJson(obj.getJSONObject(k))
            out
        } catch (e: Exception) { CrashLog.warn("Storage.manualTxns", e); emptyMap() }
    }

    // A message you added as a payment, or told Zelu to stop listing.
    fun markSmsHandled(context: Context, key: String): Unit = synchronized(lock) {
        val kv = readKv(context, HANDLED_FILE).toMutableMap()
        kv[key] = "1" to ""
        writeKv(context, HANDLED_FILE, kv)
    }

    fun handledSms(context: Context): Set<String> = synchronized(lock) { readKv(context, HANDLED_FILE).keys }

    // Old account label -> the account it was joined to (see Analytics.autoMerge). Set whenever the rows are computed.
    @Volatile internal var autoMap: Map<String, String> = emptyMap()
    // Set whenever the rows are computed, for the Your accounts screen: Zelu's own joins (old label -> main, its payments),
    // payments per label before your joins, and EMIs per loan.
    @Volatile internal var autoPartCache: Map<String, Pair<String, AccountBook.Stat>> = emptyMap()
    @Volatile internal var labelStatsCache: Map<String, AccountBook.Stat> = emptyMap()
    @Volatile internal var loanStatsCache: Map<String, AccountBook.Stat> = emptyMap()

    // ---- refund links: refund id -> true (same spend, net it) / false (not related) ----
    fun loadRefundLinks(context: Context): Map<String, Boolean> = synchronized(lock) {
        val f = doc(context, "refund_links.json")
        if (!f.exists()) return emptyMap()
        try {
            val o = f.readWithBackup { JSONObject(it) }; val m = HashMap<String, Boolean>()
            val ks = o.keys(); while (ks.hasNext()) { val k = ks.next(); m[k] = o.getBoolean(k) }
            m
        } catch (e: Exception) { CrashLog.warn("Storage.loadRefundLinks", e); emptyMap() }
    }

    fun setRefundLink(context: Context, refundId: String, yes: Boolean): Unit = synchronized(lock) {
        val cur = loadRefundLinks(context).toMutableMap(); cur[refundId] = yes
        writeRefundLinks(context, cur)
    }

    private fun writeRefundLinks(context: Context, links: Map<String, Boolean>) {
        val o = JSONObject(); for ((k, v) in links) o.put(k, v)
        doc(context, "refund_links.json").writeKeepingBackup(o.toString())
    }

    fun overrideOf(context: Context, id: String): Pair<String, String>? = synchronized(lock) { readKv(context, OVERRIDE_FILE)[id] }

    fun setOverride(context: Context, id: String, kind: Kind, category: String) = synchronized(lock) {
        putKv(context, OVERRIDE_FILE, id, kind.key to category)
    }

    // Rename a payee, or merge it into another by giving it that payee's name. Rules follow the new name.
    fun notes(context: Context): Map<String, String> = synchronized(lock) { readKv(context, NOTE_FILE).mapValues { it.value.first } }
    fun setNote(context: Context, id: String, note: String): Unit = synchronized(lock) {
        putKv(context, NOTE_FILE, id, note.trim().takeIf { it.isNotEmpty() }?.let { it to "" })
    }

    fun events(context: Context): Map<String, String> = synchronized(lock) { readKv(context, EVENT_FILE).mapValues { it.value.first } }
    fun setEvent(context: Context, id: String, event: String): Unit = synchronized(lock) {
        putKv(context, EVENT_FILE, id, event.trim().takeIf { it.isNotEmpty() }?.let { it to "" })
    }
    fun eventBudgets(context: Context): Map<String, Double> = synchronized(lock) {
        readKv(context, EVENT_BUDGET_FILE).mapNotNull { (k, v) -> v.first.toDoubleOrNull()?.let { k to it } }.toMap()
    }
    fun setEventBudget(context: Context, event: String, rupees: Double): Unit = synchronized(lock) {
        putKv(context, EVENT_BUDGET_FILE, event, if (rupees > 0) rupees.toString() to "" else null)
    }

    fun notSame(context: Context): Set<String> = synchronized(lock) { readKv(context, NOT_SAME_FILE).keys }
    fun setNotSame(context: Context, key: String): Unit = synchronized(lock) { putKv(context, NOT_SAME_FILE, key, "no" to "") }

    fun setAlias(context: Context, from: String, to: String): Unit = synchronized(lock) {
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

    // Undo support: a copy of everything a category / refund / rename decision can change.
    private val UNDO_FILES = listOf(NOTE_FILE, EVENT_FILE, EVENT_BUDGET_FILE, "fixed_plan.json", NOT_FIXED_FILE, FIXED_PAID_FILE, OVERRIDE_FILE, RULE_FILE, ALIAS_FILE, TITLE_FILE, "refund_links.json", ACCOUNTS_FILE, APART_FILE, SPLIT_FILE, GROUP_OF_FILE, NOT_COUNTED_FILE)

    fun snapshot(context: Context): Map<String, String?> = synchronized(lock) {
        UNDO_FILES.associateWith { n -> exportText(context, n) }
    }

    fun restoreSnapshot(context: Context, snap: Map<String, String?>): Unit = synchronized(lock) {
        for ((n, t) in snap) importText(context, n, t)
    }

    fun setTitle(context: Context, id: String, title: String): Unit = synchronized(lock) {
        putKv(context, TITLE_FILE, id, if (title.isBlank()) null else title.trim() to "")
    }

    /** Keeps a payment's own name from the message even when others of its shape are given a title. */
    fun keepNoTitle(context: Context, id: String): Unit = synchronized(lock) {
        putKv(context, TITLE_FILE, id, "" to "keep")
    }

    fun setShapeRule(context: Context, shape: String, kind: Kind, category: String) = synchronized(lock) {
        putKv(context, RULE_FILE, shape, kind.key to category)
    }

    fun setPayeeRule(context: Context, payee: String, kind: Kind, category: String) = synchronized(lock) {
        val key = payee.lowercase().trim()
        if (key.isEmpty()) return@synchronized
        putKv(context, RULE_FILE, key, kind.key to category)
    }

    fun splitList(s: String): List<String> =
        s.split(",").map { it.trim() }.filter { it.isNotEmpty() }

    // ---- payments (in the database, see Db.kt) ----
    internal fun file(context: Context, name: String) = File(context.filesDir, name)

    // A transactions.json among the app's files holds payments to take in: the file every version before the database
    // kept (taken in once, on the first open after the update), or one a restored backup just wrote. Its payments
    // replace what the database holds, in one step, and the file is kept as transactions.json.imported.
    // Throws when neither the file nor its .bak can be read, so the payments already stored are never replaced by nothing.
    private fun txnDao(context: Context): TxnDao {
        val db = ZeluDb.get(context)
        val f = file(context, TXN_FILE)
        if (f.exists()) {
            val rows = f.readWithBackup { text ->
                val obj = JSONObject(text)
                val out = ArrayList<Row>()
                val keys = obj.keys()
                while (keys.hasNext()) out.add(rowFromJson(obj.getJSONObject(keys.next())))
                out
            }
            db.runInTransaction(Runnable { db.txns().deleteAll(); db.txns().insertNew(rows.map(TxnEntity::of)) })
            bump(TXN_FILE)
            val done = file(context, "$TXN_FILE.imported")
            done.delete()
            if (!f.renameTo(done)) f.delete()
            file(context, "$TXN_FILE.bak").delete()
        }
        return db.txns()
    }

    // Every stored payment by id, or null when they can't be read (see txnDao).
    private fun readMapOrNull(context: Context): Map<String, Row>? = try {
        txnDao(context).all().associate { it.id to it.toRow() }
    } catch (e: Exception) {
        CrashLog.warn("Read payments", e)
        null
    }

    internal fun readMap(context: Context): Map<String, Row> = readMapOrNull(context) ?: emptyMap()

    // ---- your decisions, in the database (kv and doc tables, see Db.kt) ----
    // Files whose every entry is "key -> a|b": one row per key in the kv table.
    private val KV_FILES = setOf(OVERRIDE_FILE, RULE_FILE, ALIAS_FILE, ACCOUNTS_FILE, APART_FILE, TITLE_FILE, "card_networks.json",
        "dup_ok.json", SENDER_FILE, SENDER_BANK_FILE, CLOSEDLOAN_FILE, CATOFF_FILE, HANDLED_FILE, GROUP_FILE, GROUP_OF_FILE, NOT_COUNTED_FILE, NOT_SAME_FILE, HIDDEN_ACCT_FILE, NOTE_FILE, MANDATE_STATUS_FILE, EVENT_FILE, EVENT_BUDGET_FILE, NOT_FIXED_FILE, FIXED_PAID_FILE)
    // Every other file Zelu keeps, as its whole text in the doc table.
    private val DOC_FILES = setOf(SPLIT_FILE, MANDATE_FILE, MANUAL_TXN_FILE, MANUAL_FILE, REPAID_FILE, BUDGET_FILE, REM_DONE_FILE,
        REMINDER_FILE, "balances.json", "limits.json", "refund_links.json", "plan.json", "card_prefs.json", "monthly_budget.txt",
        "custom_categories.json", "fixed_outflow.json", "fixed_plan.json", "income_categories.json", "taught.json")

    // Files folders already checked for old files to take in; a restored backup clears it (see filesWritten).
    private val checkedDirs = HashSet<String>()

    /** A backup was just restored into the app's files: they are taken into the database on the next read. */
    fun filesWritten(context: Context): Unit = synchronized(lock) { checkedDirs.remove(context.filesDir.absolutePath); epoch++ }

    // The database's decision tables, after taking in any of the files above found among the app's files: what an
    // earlier version kept (taken in once, on the first open after the update) or what a restored backup wrote. Each
    // replaces what the table holds for it, in one step, and is kept as "<name>.imported". A file that can't be read
    // (nor its .bak) is left where it is and its decisions in the database stay as they were.
    private fun store(context: Context): StoreDao = synchronized(lock) {
        val db = ZeluDb.get(context)
        val dir = context.filesDir.absolutePath
        if (dir !in checkedDirs) {
            val present = context.filesDir.list()?.toSet() ?: emptySet()
            for (name in present.filter { it in KV_FILES || it in DOC_FILES }) {
                val f = file(context, name)
                try {
                    val text = f.readWithBackup { t -> if (name in KV_FILES) JSONObject(t); t }
                    db.runInTransaction(Runnable { writeText(db.store(), name, text) })
                    bump(name)
                    val done = file(context, "$name.imported")
                    done.delete()
                    if (!f.renameTo(done)) f.delete()
                    file(context, "$name.bak").delete()
                } catch (e: Exception) { CrashLog.warn("Take in $name", e) }
            }
            checkedDirs.add(dir)
        }
        db.store()
    }

    // A file's text into its table: a key/value file's JSON object becomes its rows; any other file is kept as it is.
    private fun writeText(dao: StoreDao, name: String, text: String?) {
        if (name in KV_FILES) {
            dao.clearKv(name)
            if (text == null) return
            val obj = JSONObject(text)
            val rows = ArrayList<KvEntity>()
            for (k in obj.keys()) {
                val parts = obj.getString(k).split("|", limit = 2)
                if (parts.size == 2) rows.add(KvEntity(name, k, parts[0], parts[1]))
            }
            dao.putKv(rows)
        } else if (text == null) dao.removeDoc(name) else dao.putDoc(DocEntity(name, text))
    }

    /** A saved file's text as the file held it (a key/value file as its JSON object), or null when there is none. */
    private fun exportText(context: Context, name: String): String? {
        val dao = store(context)
        if (name !in KV_FILES) return dao.doc(name)
        val rows = dao.kv(name)
        if (rows.isEmpty()) return null
        val obj = JSONObject()
        for (r in rows) obj.put(r.k, r.a + "|" + r.b)
        return obj.toString()
    }

    /** Replaces a saved file's content with [text] (null deletes it), as restoring an undo snapshot does. */
    private fun importText(context: Context, name: String, text: String?) {
        val db = ZeluDb.get(context)
        val dao = store(context)
        db.runInTransaction(Runnable { writeText(dao, name, text) })
        bump(name)
    }

    /** Every saved file's text by its name, for a backup: the files older versions kept, so any version restores it. */
    fun backupFiles(context: Context): Map<String, String> = synchronized(lock) {
        val out = LinkedHashMap<String, String>()
        for (n in KV_FILES + DOC_FILES) exportText(context, n)?.let { out[n] = it }
        out
    }

    /** The text of one of Zelu's small saved files (income categories, taught messages...), or null. */
    fun docText(context: Context, name: String): String? = synchronized(lock) { store(context).doc(name) }

    /** Saves one of Zelu's small files' text. */
    fun putDocText(context: Context, name: String, text: String): Unit = synchronized(lock) {
        store(context).putDoc(DocEntity(name, text)); bump(name)
    }

    // A saved document, read and written like the file it was (exists / readWithBackup / writeKeepingBackup), so each
    // reader below kept its parsing as it was.
    internal class Doc(val context: Context, val name: String) {
        private val text: String? by lazy { Storage.store(context).doc(name) }
        fun exists(): Boolean = text != null
        fun readText(): String = text ?: throw java.io.FileNotFoundException(name)
        fun <T> readWithBackup(parse: (String) -> T): T = parse(readText())
        fun writeKeepingBackup(body: String) { Storage.store(context).putDoc(DocEntity(name, body)); Storage.bump(name) }
    }
    internal fun doc(context: Context, name: String) = Doc(context, name)

    internal fun readKv(context: Context, name: String): Map<String, Pair<String, String>> = try {
        store(context).kv(name).associate { it.k to (it.a to it.b) }
    } catch (e: Exception) { CrashLog.warn("Read $name", e); emptyMap() }

    internal fun writeKv(context: Context, name: String, kv: Map<String, Pair<String, String>>) {
        val db = ZeluDb.get(context)
        val dao = store(context)
        db.runInTransaction(Runnable { dao.clearKv(name); dao.putKv(kv.map { (k, v) -> KvEntity(name, k, v.first, v.second) }) })
        bump(name)
    }

    // One decision: writes (or, with null, removes) a single row.
    internal fun putKv(context: Context, name: String, key: String, value: Pair<String, String>?) {
        val dao = store(context)
        if (value == null) dao.removeKv(name, key) else dao.putKv(listOf(KvEntity(name, key, value.first, value.second)))
        bump(name)
    }

    private fun rowToJson(r: Row): JSONObject = JSONObject().apply {
        put("id", r.id); put("date", r.date); put("amount", r.amount)
        put("direction", r.direction.key)
        put("counterparty", r.counterparty ?: JSONObject.NULL)
        put("ref", r.ref ?: JSONObject.NULL)
        put("raw", r.raw); put("source", r.source); put("account", r.account)
        put("kind", r.kind.key); put("category", r.category)
        if (r.ms > 0) put("ms", r.ms)
    }

    private fun rowFromJson(o: JSONObject): Row = Row(
        id = o.getString("id"),
        date = o.getString("date"),
        paise = paiseOf(o.getDouble("amount")),
        direction = Dir.of(o.getString("direction")),
        counterparty = if (o.isNull("counterparty")) null else o.getString("counterparty"),
        ref = if (o.isNull("ref")) null else o.getString("ref"),
        raw = o.optString("raw", ""),
        source = o.optString("source", ""),
        account = o.optString("account", ""),
        kind = Kind.of(o.getString("kind")),
        category = o.getString("category"),
        ms = o.optLong("ms", 0L),
    )
}
