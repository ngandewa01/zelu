package com.koolicream.zelu

import android.content.Context
import org.json.JSONObject
import java.io.File

object Storage {

    private val lock = Any()
    private const val PREFS = "zelu_prefs"
    private const val KEY_SENDERS = "bank_senders"
    private const val KEY_OWN = "own_accounts"
    private const val KEY_DATA_VERSION = "data_version"
    private const val TXN_FILE = "transactions.json"
    private const val OVERRIDE_FILE = "overrides.json"   // per-transaction decisions
    private const val RULE_FILE = "payee_rules.json"     // learned payee -> kind/category
    private const val REMINDER_FILE = "reminders.json"   // parsed bill/payment reminders
    private const val REM_DONE_FILE = "reminder_done.json" // reminder ids ticked as paid
    private const val REPAID_FILE = "lent_repaid.json"   // person -> amount repaid against money you lent
    private const val REPAY_LOG_FILE = "repay_log.json"  // each change to a repayment, with its date
    private const val MANDATE_STATUS_FILE = "mandate_status.json"   // autopays you marked ended (or active again) yourself
    private const val FIXED_PAID_FILE = "fixed_paid.json"   // "<item id>|<YYYY-MM>" -> "yes": ticked as paid by you
    private const val NOT_FIXED_FILE = "not_fixed.json"   // payee -> "no": not to be offered for the fixed plan
    private const val REFUND_FOR_FILE = "refund_for.json" // refund id -> the purchase id it came back for
    private const val EVENT_FILE = "events.json"   // payment id -> the event it belongs to ("Wedding")
    private const val EVENT_BUDGET_FILE = "event_budgets.json"   // event -> its budget in rupees
    private const val NOTE_FILE = "notes.json"   // payment id -> your note ("Tea and samosa with team")
    private const val HIDDEN_ACCT_FILE = "hidden_accounts.json"   // accounts kept off Home; their payments still count
    private const val NOT_SAME_FILE = "not_same.json"   // pairs of payee names you said are different places
    private const val ALIAS_FILE = "payee_alias.json"   // payee name -> the name you renamed / merged it into
    private const val ACCOUNTS_FILE = "accounts.json"   // account / loan -> accepted, declined or joined into another ("duplicate"), and its type
    private const val APART_FILE = "apart.json"         // accounts you separated: Zelu does not join them by itself again
    private const val TITLE_FILE = "title_overrides.json" // transaction id -> the title you gave it
    private const val BUDGET_FILE = "category_budgets.json" // category -> monthly budget cap

    // Bump when parser/classifier changes so history rebuilds on next open.
    const val PARSER_VERSION = 103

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
    private val versions = HashMap<String, Long>()
    private var epoch = 0L
    private fun bump(name: String) { versions[name] = (versions[name] ?: 0L) + 1; SafeFileStats.writes++ }
    private fun v(vararg names: String) = names.joinToString(",") { (versions[it] ?: 0L).toString() }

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
            val older = if (r.counterparty.isNullOrBlank()) MessageShape.olderKey(r.raw, r.source) else null
            fun <V> Map<String, V>.ofShape(): V? = shape?.let { this[it] } ?: older?.let { this[it] }
            (titles[r.id] ?: titles.ofShape())?.first?.takeIf { it.isNotBlank() }?.let { t ->
                val c = Classifier.classify(Txn(r.id, r.date, r.paise, r.direction, t, r.ref, r.raw, r.source, r.account), own)
                // A name you gave one payment still follows a later rename of everything under that name.
                row = row.copy(counterparty = resolve(t) ?: t, kind = c.kind, category = c.category)
            }
            if (titles[r.id] == null && titles.ofShape() == null && aliases.isNotEmpty()) { val n = resolve(r.counterparty); if (n != r.counterparty) row = row.copy(counterparty = n) }
            val payeeKey = (row.counterparty ?: "").lowercase().trim()
            if (payeeKey.isNotEmpty() && rules.containsKey(payeeKey)) {
                val (k, c) = rules.getValue(payeeKey)
                val kind = Kind.of(k)
                // A payee's rule is about money going to them. Money coming back from a place you pay (Apple, Amazon)
                // is a refund, not a "Bills" payment, and never spending.
                row = if (r.direction == Dir.CREDIT && (kind == Kind.EXPENSE || kind == Kind.INVEST || kind == Kind.LENT))
                    row.copy(kind = Kind.REFUND, category = "Refund")
                else if (r.direction == Dir.DEBIT && (kind == Kind.INCOME || kind == Kind.BORROWED)) row
                else row.copy(kind = kind, category = c)
            }
            if (payeeKey.isEmpty() || !rules.containsKey(payeeKey)) rules.ofShape()?.let { (k, c) -> row = row.copy(kind = Kind.of(k), category = c) }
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
        val canon = LoanAccounts.label(Reconcile.dedupCrossBank(Reconcile.canonicalizeAccounts(expanded, apart)), loanDues.mapNotNull { it.counterparty }, overrides.keys)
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
            Reconcile.detectSelfTransfers(Reconcile.cardBillsByReceipt(Reconcile.walletSpends(Reconcile.dedupEchoes(Reconcile.dedupBillers(LoanAccounts.joinHalves(Reconcile.inferEmiSeries(joined, userSet), userSet, loansWithDetails(context, joined))))), userSet), userSet),
            loadRefundLinks(context))
        lastRefunds = paired.suggestions
        val processed = withoutBillTwins(paired.rows)
        loanNames = LoanAccounts.named(joined, loanDues.mapNotNull { it.counterparty })
        loanStatsCache = AccountBook.loanStats(processed) + loansFromNotices(context, processed)
        return (if (declined.isEmpty()) processed else processed.filter { it.account !in declined && (it.counterparty ?: "") !in declined }).newestFirst()
    }

    // The loans your messages name, so a balance kept under a loan's number without the word is never shown as your money.
    @Volatile private var loanNames: Set<String> = emptySet()

    /** Lenders you typed loan details for: an EMI keeps that name when the loan's own bank reports it too. */
    private fun loansWithDetails(context: Context, rows: List<Row>): Set<String> =
        rows.asSequence().filter { it.category == "EMI" }.mapNotNull { it.counterparty }.filter { it.isNotBlank() }.distinct().filter { LoanBook.get(context, it) != null }.toSet()

    // The label an account takes once you say what it is: a savings account never carries "CC", a card always does.
    fun relabel(key: String, type: String): String = AccountBook.relabel(key, type)

    // ---- accounts you confirmed (or turned down) ----  key -> (status, type)
    // The network (Visa, Mastercard, RuPay...) of each credit card: read from its messages, and what you picked wins.
    @Volatile private var cardNetAuto: Map<String, String> = emptyMap()
    fun cardNetworks(context: Context): Map<String, String> = synchronized(lock) { cardNetAuto + readKv(context, "card_networks.json").mapValues { it.value.first } }
    fun setCardNetwork(context: Context, account: String, network: String?) = synchronized(lock) {
        val kv = readKv(context, "card_networks.json").toMutableMap()
        if (network == null) kv.remove(account) else kv[account] = network to ""
        writeKv(context, "card_networks.json", kv)
    }

    fun accountRegistry(context: Context): Map<String, Pair<String, String>> = synchronized(lock) { readKv(context, ACCOUNTS_FILE) }

    fun declinedKeys(context: Context): Set<String> =
        accountRegistry(context).filter { it.value.first == "declined" }.keys

    // Declined and duplicate accounts both disappear from balances and limits.
    private fun hiddenKeys(context: Context): Set<String> =
        accountRegistry(context).filter { it.value.first != "accepted" }.keys

    fun setAccountStatuses(context: Context, decisions: Map<String, Pair<String, String>>): Unit = synchronized(lock) {
        val kv = readKv(context, ACCOUNTS_FILE).toMutableMap()
        kv.putAll(decisions)
        writeKv(context, ACCOUNTS_FILE, kv)
    }

    fun accountsConfirmed(context: Context): Boolean =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getBoolean("accounts_confirmed", false)

    fun setAccountsConfirmed(context: Context) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putBoolean("accounts_confirmed", true).apply()
    }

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
        for (name in listOf(OVERRIDE_FILE, TITLE_FILE, "dup_ok.json", REFUND_FOR_FILE)) {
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
    private const val SENDER_BANK_FILE = "sender_banks.json"   // sender id -> the bank you told Zelu it belongs to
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

    // ---- categories you don't want counted as spending ----
    // Loans you have paid off: name -> the day you marked it closed. They stay on Home, frozen.
    private const val CLOSEDLOAN_FILE = "closed_loans.json"
    fun closedLoans(context: Context): Map<String, String> = synchronized(lock) { readKv(context, CLOSEDLOAN_FILE).mapValues { it.value.first } }
    fun setLoanClosed(context: Context, name: String, closed: Boolean) = synchronized(lock) {
        val kv = readKv(context, CLOSEDLOAN_FILE).toMutableMap()
        if (closed) kv[name] = Dates.today() to "" else kv.remove(name)
        writeKv(context, CLOSEDLOAN_FILE, kv)
    }
    private const val CATOFF_FILE = "category_off.json"
    fun categoriesOff(context: Context): Set<String> = synchronized(lock) { readKv(context, CATOFF_FILE).keys }
    fun setCategoryCounts(context: Context, category: String, counts: Boolean): Unit = synchronized(lock) {
        val kv = readKv(context, CATOFF_FILE).toMutableMap()
        if (counts) kv.remove(category) else kv[category] = "off" to ""
        writeKv(context, CATOFF_FILE, kv)
    }

    // ---- one payment split across categories ----  id -> [(amount, category)]; a category "@Name" is that person's share
    const val PERSON_PART = "@"
    // The category a payment you deleted is kept under, so the message is not read in again and undo can bring it back.
    const val DELETED = "Deleted"
    private const val SPLIT_FILE = "splits.json"
    fun loadSplits(context: Context): Map<String, List<Pair<Double, String>>> = synchronized(lock) {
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
    fun setSplit(context: Context, id: String, parts: List<Pair<Double, String>>?): Unit = synchronized(lock) {
        val cur = loadSplits(context).toMutableMap()
        if (parts == null) cur.remove(id) else cur[id] = parts
        writeSplits(context, cur)
    }

    private fun writeSplits(context: Context, splits: Map<String, List<Pair<Double, String>>>) {
        val obj = JSONObject()
        for ((k, v) in splits) obj.put(k, org.json.JSONArray().also { arr -> v.forEach { arr.put(JSONObject().put("a", it.first).put("c", it.second)) } })
        doc(context, SPLIT_FILE).writeKeepingBackup(obj.toString())
    }

    // ---- bank notes about a deposit (booked, maturing, renewed, closed): what the deposits card knows besides the payments ----
    private const val DEPOSIT_NOTES_FILE = "deposit_notes.json"
    internal fun depositNotes(context: Context): List<DepositNote> = synchronized(lock) {
        val f = doc(context, DEPOSIT_NOTES_FILE)
        if (!f.exists()) emptyList() else try {
            val arr = f.readWithBackup { org.json.JSONArray(it) }
            (0 until arr.length()).map { i -> arr.getJSONObject(i).let { DepositNote(it.getString("t"), it.optLong("ms"), it.optString("s")) } }
        } catch (e: Exception) { CrashLog.warn("Storage.depositNotes", e); emptyList() }
    }
    /** Adds what was just read to what is kept: the same words once, and a message gone from the inbox is not forgotten. The newest 120. */
    internal fun saveDepositNotes(context: Context, found: List<DepositNote>): Unit = synchronized(lock) {
        if (found.isEmpty()) return
        val all = (depositNotes(context) + found).distinctBy { it.raw.trim() }.sortedByDescending { it.ms }.take(120)
        val arr = org.json.JSONArray(); all.forEach { arr.put(JSONObject().put("t", it.raw).put("ms", it.ms).put("s", it.source)) }
        doc(context, DEPOSIT_NOTES_FILE).writeKeepingBackup(arr.toString())
    }

    // ---- payments switched off on their page: not counted, but their type and category are kept ----
    private const val NOT_COUNTED_FILE = "not_counted.json"
    private const val TYPED_BAL_FILE = "balances_typed.json"
    fun notCounted(context: Context): Set<String> = synchronized(lock) { readKv(context, NOT_COUNTED_FILE).keys }

    // What money from a person was, once you said: "inc" income, "back" paid back to you, "oth" something else.
    private const val PERSON_IN_FILE = "person_in.json"
    fun personIn(context: Context): Map<String, String> = synchronized(lock) { readKv(context, PERSON_IN_FILE).mapValues { it.value.first } }
    fun setPersonIn(context: Context, id: String, what: String?): Unit = synchronized(lock) { putKv(context, PERSON_IN_FILE, id, what?.let { it to "" }); personInSeen.intValue++ }
    /** Goes up whenever an answer is saved or put back by Undo, so the Payments tab reads them again. */
    val personInSeen = androidx.compose.runtime.mutableIntStateOf(0)
    fun setNotCounted(context: Context, id: String, off: Boolean): Unit = synchronized(lock) {
        val kv = readKv(context, NOT_COUNTED_FILE).toMutableMap()
        if (off) kv[id] = "1" to "" else kv.remove(id)
        writeKv(context, NOT_COUNTED_FILE, kv)
    }

    // ---- groups of people to split with, and which split was with which group ----
    private const val GROUP_FILE = "split_groups.json"
    private const val GROUP_OF_FILE = "split_group_of.json"
    fun loadGroups(context: Context): Map<String, List<String>> = synchronized(lock) {
        readKv(context, GROUP_FILE).mapValues { it.value.first.split('\n').filter { n -> n.isNotBlank() } }
    }
    fun saveGroup(context: Context, name: String, members: List<String>?): Unit = synchronized(lock) {
        val kv = readKv(context, GROUP_FILE).toMutableMap()
        if (members == null) kv.remove(name) else kv[name] = members.joinToString("\n") to ""
        writeKv(context, GROUP_FILE, kv)
    }
    fun groupOfSplits(context: Context): Map<String, String> = synchronized(lock) { readKv(context, GROUP_OF_FILE).mapValues { it.value.first } }
    fun setGroupOfSplit(context: Context, id: String, group: String?): Unit = synchronized(lock) {
        val kv = readKv(context, GROUP_OF_FILE).toMutableMap()
        if (group == null) kv.remove(id) else kv[id] = group to ""
        writeKv(context, GROUP_OF_FILE, kv)
    }

    /**
     * A person called [to] from now on (People page: Rename, or Merge with another name when [to] is someone already there):
     * their split shares, money lent to or borrowed from them ([rowIds], by title), what came back, the log and the groups.
     */
    fun renamePerson(context: Context, from: String, to: String, rowIds: List<String>): Unit = synchronized(lock) {
        val old = from.lowercase().trim(); val new = to.trim(); val newKey = new.lowercase()
        if (old.isEmpty() || new.isEmpty() || old == newKey && from.trim() == new) return@synchronized
        writeSplits(context, loadSplits(context).mapValues { (_, parts) -> parts.map { (a, c) ->
            if (c.startsWith(PERSON_PART) && c.removePrefix(PERSON_PART).lowercase().trim() == old) a to PERSON_PART + new else a to c } })
        rowIds.forEach { putKv(context, TITLE_FILE, it, new to "") }
        val paid = loadRepaid(context).toMutableMap()
        for ((a, b) in listOf(old to newKey, "b:$old" to "b:$newKey")) if (a != b) paid.remove(a)?.let { paid[b] = (paid[b] ?: 0.0) + it }
        val o = JSONObject(); for ((k, v) in paid) o.put(k, v); doc(context, REPAID_FILE).writeKeepingBackup(o.toString())
        val log = loadRepayLogRaw(context)
        for (i in 0 until log.length()) { val e = log.getJSONObject(i); val k = e.getString("k")
            if (k == old) e.put("k", newKey) else if (k == "b:$old") e.put("k", "b:$newKey") }
        doc(context, REPAY_LOG_FILE).writeKeepingBackup(log.toString())
        val groups = readKv(context, GROUP_FILE).mapValues { (_, v) -> v.first.split('\n').filter { it.isNotBlank() }
            .map { if (it.lowercase().trim() == old) new else it }.distinctBy { it.lowercase().trim() }.joinToString("\n") to v.second }
        writeKv(context, GROUP_FILE, groups)
    }

    /** A group called [to]: its members and every split made in it. */
    fun renameGroup(context: Context, from: String, to: String): Unit = synchronized(lock) {
        val name = to.trim(); if (name.isEmpty() || name == from) return@synchronized
        val groups = readKv(context, GROUP_FILE).toMutableMap(); groups.remove(from)?.let { groups[name] = it }; writeKv(context, GROUP_FILE, groups)
        writeKv(context, GROUP_OF_FILE, readKv(context, GROUP_OF_FILE).mapValues { (_, v) -> if (v.first == from) name to v.second else v })
    }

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

    // Deletes everything Zelu keeps on this phone: files, the database and every saved setting (name, month rule, loan
    // details, theme, Hide amounts, first-run answers). Only the app lock is left alone: it protects the phone, not data.
    fun eraseAll(context: Context): Unit = synchronized(lock) {
        context.filesDir.listFiles()?.forEach { if (it.isFile) it.delete() }
        clearTransactions(context)
        try { store(context).let { it.clearAllKv(); it.clearAllDocs() } } catch (e: Exception) { CrashLog.warn("Erase decisions", e) }
        epoch++
        for (n in zeluPrefNames(context)) if (n != KEEP_ON_ERASE) context.getSharedPreferences(n, Context.MODE_PRIVATE).edit().clear().commit()
    }

    private const val KEEP_ON_ERASE = "zelu_security"

    // Every settings file Zelu itself writes. Read from the phone's own list, so a setting added later is never missed;
    // files that Android libraries keep there (WorkManager and the like) are left alone.
    internal fun zeluPrefNames(context: Context): List<String> {
        val dir = java.io.File(context.applicationInfo.dataDir, "shared_prefs")
        val onDisk = dir.listFiles()?.map { it.name.removeSuffix(".xml") }.orEmpty()
        val known = listOf(PREFS, "zelu_backup", "zelu_recap", "zelu_profile", "zelu_month", "loan_terms", "zelu_theme", "zelu_ui", "zelu_reading", "zelu_card_limits", "zelu_card_faces", "zelu_cards", "zelu_bill_notes")
        return (onDisk.filter { isZeluPref(it) } + known).distinct()
    }
    internal fun isZeluPref(name: String) = name.startsWith("zelu_") || name.startsWith("demo_") || name == "loan_terms" || name == "revamp_home"

    /** Before a backup is restored: empties every saved file the backup doesn't carry, and the payments if it has none. */
    fun clearAllExcept(context: Context, keep: Set<String>): Unit = synchronized(lock) {
        for (n in KV_FILES + DOC_FILES) if (n !in keep) importText(context, n, null)
        if (TXN_FILE !in keep) clearTransactions(context)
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
    private const val MANDATE_FILE = "mandates.json"
    private const val MANUAL_TXN_FILE = "manual_txns.json"
    private const val HANDLED_FILE = "handled_sms.json"

    internal fun mandateToJson(m: Mandate) = JSONObject().put("key", m.key).put("merchant", m.merchant)
        .put("amount", m.amount ?: JSONObject.NULL).put("account", m.account).put("status", m.status)
        .put("next", m.nextDate ?: JSONObject.NULL).put("since", m.since).put("last", m.lastMs)
        .put("raw", m.raw).put("source", m.source)

    internal fun mandateFromJson(o: JSONObject) = Mandate(
        o.getString("key"), o.getString("merchant"), if (o.isNull("amount")) null else o.getDouble("amount"),
        o.optString("account"), o.getString("status"), if (o.isNull("next")) null else o.getString("next"),
        o.optLong("since"), o.optLong("last"), o.optString("raw"), o.optString("source"))

    fun loadMandates(context: Context): List<Mandate> = synchronized(lock) {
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
    fun setMandateStatus(context: Context, key: String, status: String?): Unit = synchronized(lock) {
        putKv(context, MANDATE_STATUS_FILE, key, status?.let { it to "" })
    }
    /** You said an autopay is still on after Zelu asked about a missed debit: kept per due date, so the next miss asks again. */
    fun markMandateStillOn(context: Context, key: String, due: String): Unit = synchronized(lock) {
        putKv(context, MANDATE_STATUS_FILE, "ok:$key", due to "")
    }
    fun mandateStillOn(context: Context): Map<String, String> = synchronized(lock) {
        readKv(context, MANDATE_STATUS_FILE).filterKeys { it.startsWith("ok:") }.map { (k, v) -> k.removePrefix("ok:") to v.first }.toMap()
    }
    fun endedMandateKeys(context: Context): Set<String> = synchronized(lock) {
        readKv(context, MANDATE_STATUS_FILE).filterValues { it.first == "ended" }.keys
    }

    fun saveMandates(context: Context, found: List<Mandate>, replace: Boolean = false): Unit = synchronized(lock) {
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

    // ---- reminders (Dues page) ----
    fun saveReminders(context: Context, newOnes: List<Reminder>, replace: Boolean = false): Int = synchronized(lock) {
        val map = if (replace) HashMap<String, Reminder>() else readReminderMap(context).toMutableMap()
        var added = 0
        for (r0 in newOnes) {
            val r = secondMandate(r0, map)
            if (!map.containsKey(r.id)) { map[r.id] = r; added++ }
        }
        writeReminderMap(context, map)
        added
    }

    // A loan that only has payment notices (a "pay your dues" link) and no EMI debit yet is still a loan of yours.
    private fun loansFromNotices(context: Context, rows: List<Row>): Map<String, AccountBook.Stat> {
        val have = rows.mapNotNull { it.counterparty }.toSet()
        return readReminderMap(context).values
            .filter { r -> r.counterparty != null && r.counterparty !in have && Regex(""".*\bLoan \d{3,4}$""").matches(r.counterparty) }
            .groupBy { it.counterparty!! }
            .mapValues { e -> val l = e.value.maxByOrNull { it.dueDate }!!; AccountBook.Stat(0, l.dueDate, l.amount, l.raw) }
    }

    fun loadReminders(context: Context): List<Reminder> = synchronized(lock) {
        val state = loadReminderState(context)
        // A bill you haven't ticked counts as paid when a payment clearly matches it (Reconcile.paidBy); yours always wins.
        val rows by lazy { loadRows(context) }
        val ended = endedMandateKeys(context)
        val sorted = withYourChanges(readReminderMap(context).values + manualReminders(context), BillNotes.load(context))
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
                    kotlin.math.abs(d.amount - r.amount) < 1.0 && !differentNumbers(d, r) &&
                    (-3..3).any { Dates.shiftDays(d.dueDate, it) == r.dueDate }
            }
            if (!dup) out.add(r)
        }
        out
    }

    // ---- bills you add yourself (rent, school fee...) — kept apart so an SMS re-read never removes them ----
    private const val MANUAL_FILE = "manual_reminders.json"

    private fun readManual(context: Context): org.json.JSONArray = try {
        val f = doc(context, MANUAL_FILE)
        if (f.exists()) f.readWithBackup { org.json.JSONArray(it) } else org.json.JSONArray()
    } catch (e: Exception) { CrashLog.warn("Storage.readManual", e); org.json.JSONArray() }

    /** [every]: "week", "month", "year" or "once". Answers the new bill's id, as billKey() gives it. */
    fun addManualReminder(context: Context, name: String, amount: Double, dueDate: String, recurring: Boolean, every: String = if (recurring) "month" else "once"): String = synchronized(lock) {
        val arr = readManual(context)
        val taken = (0 until arr.length()).mapTo(HashSet()) { arr.getJSONObject(it).getString("id") }
        val id = generateSequence(System.currentTimeMillis()) { it + 1 }.first { "$it" !in taken }.toString()
        arr.put(JSONObject().put("id", id).put("name", name).put("amount", amount)
            .put("due", dueDate).put("recurring", every != "once").put("every", every))
        doc(context, MANUAL_FILE).writeKeepingBackup(arr.toString())
        "man-$id"
    }

    /** Changes a bill you typed in, next due on [next], from the month [since] on: the months before keep the amount and day they had. */
    fun updateManualReminder(context: Context, reminderId: String, amount: Double, next: String, every: String, since: String) = synchronized(lock) {
        val base = reminderId.removePrefix("man-").substringBefore("@").substringBefore("-")
        val arr = readManual(context)
        for (i in 0 until arr.length()) {
            val o = arr.getJSONObject(i)
            if (o.getString("id") != base) continue
            val due = o.getString("due"); val was = o.optJSONArray("was") ?: org.json.JSONArray()
            if (due.take(7) < since && o.optBoolean("recurring", false)) was.put(JSONObject().put("before", since).put("amount", o.getDouble("amount")).put("day", due.substring(8, 10).toInt()))
            // One due every month or year keeps the month it began in; one due once, or every week, moves to its next date.
            o.put("amount", amount).put("due", if (every == "month" || every == "year") due.take(8) + next.substring(8) else next)
                .put("recurring", every != "once").put("every", every).put("was", was)
        }
        doc(context, MANUAL_FILE).writeKeepingBackup(arr.toString())
    }

    // id is a reminder id ("man-<id>" or "man-<id>-<yyyy-MM>").
    fun removeManualReminder(context: Context, reminderId: String) = synchronized(lock) {
        val base = reminderId.removePrefix("man-").substringBefore("-")
        val arr = readManual(context); val keep = org.json.JSONArray()
        for (i in 0 until arr.length()) if (arr.getJSONObject(i).getString("id") != base) keep.put(arr.getJSONObject(i))
        doc(context, MANUAL_FILE).writeKeepingBackup(keep.toString())
    }

    private fun manualReminders(context: Context): List<Reminder> {
        val arr = readManual(context)
        val out = ArrayList<Reminder>()
        val thisMonth = Dates.todayMonth()
        val lastMonth = Dates.shiftMonth(thisMonth, 1)
        for (i in 0 until arr.length()) {
            val o = arr.getJSONObject(i)
            val id = o.getString("id"); val due = o.getString("due"); val name = o.getString("name")
            val amt = o.getDouble("amount"); val rec = o.optBoolean("recurring", false)
            val every = if (!rec) "once" else o.optString("every", "month")
            // What it was before you changed it, oldest first.
            val was = o.optJSONArray("was")?.let { a -> (0 until a.length()).map { a.getJSONObject(it) } }.orEmpty()
            fun before(ym: String) = was.firstOrNull { ym < it.getString("before") }
            fun make(rid: String, d: String) = Reminder(rid, d, before(d.take(7))?.getDouble("amount") ?: amt, null, name, "", rec,
                "Added by you" + (if (every == "week") " · every week" else if (every == "year") " · every year" else ""), "manual")
            if (!rec) { out.add(make("man-$id", due)); continue }
            // Weekly: each week from the first date, over the same window as monthly bills (three months back to next month).
            if (every == "week") {
                var d = due; var g = 0
                val from = Dates.shiftMonth(thisMonth, -3) + "-01"
                while (d.take(7) <= lastMonth && g++ < 400) { if (d >= from) out.add(make("man-$id-$d", d)); d = Dates.shiftDays(d, 7) }
                continue
            }
            // Yearly: the same day each year.
            if (every == "year") {
                var y = due.take(4).toInt(); val md = due.substring(4)
                while ("$y".padStart(4, '0') + md.take(3) <= lastMonth) {
                    val ym = "$y" + md.take(3)
                    if (ym >= Dates.shiftMonth(thisMonth, -3)) {
                        val d = minOf(md.substring(4).toInt(), Dates.daysInMonth(ym))
                        out.add(make("man-$id-$ym", "$ym-" + d.toString().padStart(2, '0')))
                    }
                    y++
                }
                continue
            }
            val day = due.substring(8, 10).toIntOrNull() ?: 1
            var ym = due.take(7)
            var guard = 0
            while (ym <= lastMonth && guard++ < 60) {
                if (ym >= Dates.shiftMonth(thisMonth, -3)) {
                    val d = minOf(before(ym)?.getInt("day") ?: day, Dates.daysInMonth(ym))
                    out.add(make("man-$id-$ym", "$ym-" + d.toString().padStart(2, '0')))
                }
                ym = Dates.shiftMonth(ym, 1)
            }
        }
        return out
    }

    // ---- lending repayments ----  person key (lowercased counterparty) -> amount repaid
    fun loadRepaid(context: Context): Map<String, Double> = synchronized(lock) {
        val f = doc(context, REPAID_FILE)
        if (!f.exists()) return emptyMap()
        try {
            val o = f.readWithBackup { JSONObject(it) }
            val m = HashMap<String, Double>()
            val ks = o.keys()
            // A category folded into another (Transport into Travel) brings its budget along.
            while (ks.hasNext()) { val k = ks.next(); val to = Classifier.ALIAS[k] ?: k; m[to] = (m[to] ?: 0.0) + o.getDouble(k) }
            m
        } catch (e: Exception) { CrashLog.warn("Storage.loadRepaid", e); emptyMap() }
    }

    /** [note] and [group] go with the change in the log: what the owner wrote ("UPI"), and the group it was settled in. */
    fun setRepaid(context: Context, personKey: String, amount: Double, note: String? = null, group: String? = null, split: String? = null) = synchronized(lock) {
        val cur = loadRepaid(context).toMutableMap()
        val before = cur[personKey] ?: 0.0
        val now = if (amount <= 0.0) 0.0 else amount
        if (now <= 0.0) cur.remove(personKey) else cur[personKey] = now
        val o = JSONObject()
        for ((k, v) in cur) o.put(k, v)
        doc(context, REPAID_FILE).writeKeepingBackup(o.toString())
        // Every change is also kept with its date, so Spend can take back only what was repaid in the month being shown.
        val delta = now - before
        if (delta != 0.0) {
            val log = loadRepayLogRaw(context)
            val e = JSONObject().put("k", personKey).put("a", delta).put("d", Dates.today()).put("t", System.currentTimeMillis())
            note?.trim()?.takeIf { it.isNotEmpty() }?.let { e.put("n", it) }; group?.let { e.put("g", it) }; split?.let { e.put("s", it) }
            log.put(e)
            doc(context, REPAY_LOG_FILE).writeKeepingBackup(log.toString())
        }
    }

    // Each change to a repayment: who (person key), how much it moved the total, and the day it was entered (yyyy-MM-dd).
    // Newer entries also carry when (ms), the owner's note and the group it was settled in.
    class RepayEntry(val key: String, val amount: Double, val date: String, val ms: Long = 0, val note: String? = null, val group: String? = null, val split: String? = null)

    private fun loadRepayLogRaw(context: Context): org.json.JSONArray {
        val f = doc(context, REPAY_LOG_FILE)
        if (!f.exists()) return org.json.JSONArray()
        return try { f.readWithBackup { org.json.JSONArray(it) } } catch (e: Exception) { CrashLog.warn("Storage.repayLog", e); org.json.JSONArray() }
    }

    fun loadRepayLog(context: Context): List<RepayEntry> = synchronized(lock) {
        val a = loadRepayLogRaw(context)
        (0 until a.length()).map { i -> a.getJSONObject(i).let { RepayEntry(it.getString("k"), it.getDouble("a"), it.getString("d"), it.optLong("t", 0L),
            it.optString("n").takeIf { n -> n.isNotEmpty() }, it.optString("g").takeIf { g -> g.isNotEmpty() }, it.optString("s").takeIf { x -> x.isNotEmpty() }) } }
    }

    /** Everything the People pages change (repayments, their log, groups, splits, names), for Undo with [restoreSnapshot]. */
    fun peopleSnapshot(context: Context): Map<String, String?> = synchronized(lock) {
        (UNDO_FILES + listOf(GROUP_FILE, REPAID_FILE, REPAY_LOG_FILE)).associateWith { n -> exportText(context, n) }
    }

    // ---- per-category budgets ----
    fun loadBudgets(context: Context): Map<String, Double> = synchronized(lock) {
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

    fun setBudget(context: Context, category: String, amount: Double) = synchronized(lock) {
        val cur = loadBudgets(context).toMutableMap()
        if (amount <= 0.0) cur.remove(category) else cur[category] = amount
        val o = JSONObject()
        for ((k, v) in cur) o.put(k, v)
        doc(context, BUDGET_FILE).writeKeepingBackup(o.toString())
    }

    // ---- latest known bank balance per account (account -> amount, receivedMs) ----
    // Source "b" = a balance-only alert (authoritative); "t" = tail of a debit/credit alert,
    // used only for accounts that never send a balance-only alert.
    private fun readBalFile(context: Context): MutableMap<String, Triple<Double, Long, String>> {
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

    // Old account label -> the account it was joined to (see Analytics.autoMerge). Set whenever the rows are computed.
    @Volatile private var autoMap: Map<String, String> = emptyMap()
    // Set whenever the rows are computed, for the Your accounts screen: Zelu's own joins (old label -> main, its payments),
    // payments per label before your joins, and EMIs per loan.
    @Volatile private var autoPartCache: Map<String, Pair<String, AccountBook.Stat>> = emptyMap()
    @Volatile private var labelStatsCache: Map<String, AccountBook.Stat> = emptyMap()
    @Volatile private var loanStatsCache: Map<String, AccountBook.Stat> = emptyMap()

    /** Every account for the Your accounts screen, with what is joined into each. */
    fun accountBook(context: Context): List<AccountBook.Acct> {
        loadRows(context)                                   // makes sure the caches below are current
        return AccountBook.build(labelStatsCache, autoPartCache, loanStatsCache, accountRegistry(context),
            loadBalances(context), loadLimits(context))
    }

    /** Save on an account's sheet (see [AccountBook.plan]). */
    fun applyAccountPlan(context: Context, plan: AccountBook.Plan): Unit = synchronized(lock) {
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
    private fun learnSenderBanks(context: Context, reg: Map<String, Pair<String, String>>) {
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
    fun confirmShownAccounts(context: Context): Unit = synchronized(lock) {
        val plan = AccountBook.confirmPlan(accountBook(context), accountRegistry(context))
        if (plan.isNotEmpty()) setAccountStatuses(context, plan)
    }

    /** "Not my account": removes the account and its payments from Zelu (the screen asks first). */
    fun declineAccount(context: Context, key: String, type: String): Unit = synchronized(lock) {
        val kv = readKv(context, ACCOUNTS_FILE).toMutableMap()
        kv[key] = "declined" to type
        // What was joined into it comes back as its own accounts.
        for ((k, v) in kv.toMap()) if (v.first == "duplicate" && v.second == key) kv[k] = "accepted" to AccountBook.guessType(k)
        writeKv(context, ACCOUNTS_FILE, kv)
    }

    /** "This is my account" on a removed account. */
    fun restoreAccount(context: Context, key: String): Unit = synchronized(lock) {
        val kv = readKv(context, ACCOUNTS_FILE).toMutableMap()
        kv[key] = "accepted" to (kv[key]?.second?.takeIf { it.isNotBlank() } ?: AccountBook.guessType(key))
        writeKv(context, ACCOUNTS_FILE, kv)
    }

    fun loadBalances(context: Context): Map<String, Pair<Double, Long>> {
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
        val loans = loanNames; val live = loadRows(context).mapTo(HashSet()) { it.account }
        return withJoined.filterKeys { k -> k !in d && !LoanAccounts.isLoan(k) && (k in live || LoanAccounts.loanOf(k, loans) == null) }
    }

    private fun loadBalancesRaw(context: Context): Map<String, Pair<Double, Long>> = synchronized(lock) {
        val m = LinkedHashMap(readBalFile(context).mapValues { it.value.first to it.value.second })
        // A balance you typed counts like one read from SMS: the newer of the two wins. Kept in its own file, so a
        // rebuild from messages never drops it.
        for ((k, v) in readKv(context, TYPED_BAL_FILE)) {
            val a = v.first.toDoubleOrNull() ?: continue; val d = v.second.toLongOrNull() ?: continue
            val c = m[k]; if (c == null || d >= c.second) m[k] = a to d
        }
        m
    }

    /** A balance typed on Home's "Add your bank balance", as of now. */
    /** When each balance you typed was typed: a balance carrying one of these times is yours, not the bank's. */
    fun typedBalanceTimes(context: Context): Set<Long> = synchronized(lock) { readKv(context, TYPED_BAL_FILE).values.mapNotNull { it.second.toLongOrNull() }.toSet() }

    fun saveTypedBalance(context: Context, key: String, amount: Double): Unit = synchronized(lock) {
        val kv = readKv(context, TYPED_BAL_FILE).toMutableMap()
        kv[key] = amount.toString() to System.currentTimeMillis().toString()
        writeKv(context, TYPED_BAL_FILE, kv)
    }

    /** What was typed for [key] before, so a new one can be taken back; null when there was none. */
    fun typedBalance(context: Context, key: String): Pair<String, String>? = synchronized(lock) { readKv(context, TYPED_BAL_FILE)[key] }
    fun putTypedBalance(context: Context, key: String, was: Pair<String, String>?): Unit = synchronized(lock) { putKv(context, TYPED_BAL_FILE, key, was) }

    // alerts: from balance-only messages; tails: from the end of payment messages. With replace (a rebuild) only what
    // these messages say is kept, so a balance that no message produces any more does not linger.
    fun saveBalances(context: Context, alerts: Map<String, Pair<Double, Long>>, tails: Map<String, Pair<Double, Long>>,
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
    fun loadLimits(context: Context): Map<String, Pair<Double, Long>> = loadLimitsRaw(context).let { m ->
        val d = hiddenKeys(context); if (d.isEmpty()) m else m.filterKeys { k -> k.substringBefore("#total") !in d }
    }

    private fun loadLimitsRaw(context: Context): Map<String, Pair<Double, Long>> = synchronized(lock) {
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
    fun manualLimitKeys(context: Context): Set<String> =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getStringSet("manual_limits", emptySet()) ?: emptySet()

    fun setManualLimit(context: Context, account: String, amount: Double): Unit = synchronized(lock) {
        val cur = loadLimits(context).toMutableMap()
        cur[account] = amount to System.currentTimeMillis()
        val o = JSONObject()
        for ((k, v) in cur) o.put(k, JSONObject().put("a", v.first).put("d", v.second))
        doc(context, "limits.json").writeKeepingBackup(o.toString())
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putStringSet("manual_limits", manualLimitKeys(context) + account).apply()
    }

    fun saveLimits(context: Context, fresh: Map<String, Pair<Double, Long>>): Unit = synchronized(lock) {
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

    // ---- savings plan inputs (SIP, EMI, goal...) ----
    fun loadPlan(context: Context): Map<String, String> = synchronized(lock) {
        val f = doc(context, "plan.json")
        if (!f.exists()) return emptyMap()
        try {
            val o = f.readWithBackup { JSONObject(it) }; val m = HashMap<String, String>()
            val ks = o.keys(); while (ks.hasNext()) { val k = ks.next(); m[k] = o.getString(k) }
            m
        } catch (e: Exception) { CrashLog.warn("Storage.loadPlan", e); emptyMap() }
    }

    fun savePlan(context: Context, m: Map<String, String>): Unit = synchronized(lock) {
        val o = JSONObject(); for ((k, v) in m) o.put(k, v)
        doc(context, "plan.json").writeKeepingBackup(o.toString())
    }

    // ---- per-card preferences: billing cycle day + monthly budget ----
    fun loadCardPrefs(context: Context): Map<String, Pair<Int, Double>> = synchronized(lock) {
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

    fun setCardPref(context: Context, account: String, day: Int, budget: Double): Unit = synchronized(lock) {
        val cur = loadCardPrefs(context).toMutableMap()
        cur[account] = day to budget
        val o = JSONObject()
        for ((k, v) in cur) o.put(k, JSONObject().put("d", v.first).put("b", v.second))
        doc(context, "card_prefs.json").writeKeepingBackup(o.toString())
    }

    // ---- overall monthly spending budget ----
    fun loadMonthlyBudget(context: Context): Double = synchronized(lock) {
        val f = doc(context, "monthly_budget.txt")
        if (!f.exists()) 0.0 else f.readText().trim().toDoubleOrNull()?.takeIf { it >= 0 } ?: 0.0
    }

    fun saveMonthlyBudget(context: Context, amount: Double): Unit = synchronized(lock) {
        doc(context, "monthly_budget.txt").writeKeepingBackup(amount.toString())
    }

    // ---- user-made categories (name -> emoji + colour) ----
    fun loadCustomCats(context: Context): Map<String, Pair<String, Long>> = synchronized(lock) {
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

    fun addCustomCat(context: Context, name: String, emoji: String, color: Long): Unit = synchronized(lock) {
        val cur = loadCustomCats(context).toMutableMap()
        cur[name] = emoji to color
        val o = JSONObject()
        for ((k, v) in cur) o.put(k, JSONObject().put("e", v.first).put("c", v.second))
        doc(context, "custom_categories.json").writeKeepingBackup(o.toString())
    }

    fun removeCustomCat(context: Context, name: String): Unit = synchronized(lock) {
        val cur = loadCustomCats(context).toMutableMap()
        cur.remove(name)
        val o = JSONObject()
        for ((k, v) in cur) o.put(k, JSONObject().put("e", v.first).put("c", v.second))
        doc(context, "custom_categories.json").writeKeepingBackup(o.toString())
    }

    // ---- the fixed plan: monthly, quarterly and yearly money-outs (see FixedPlan) ----
    fun loadFixedPlan(context: Context): List<FixedItem> = synchronized(lock) {
        val f = doc(context, "fixed_plan.json")
        if (!f.exists()) return emptyList()
        try {
            val a = f.readWithBackup { org.json.JSONArray(it) }
            (0 until a.length()).map { k ->
                val o = a.getJSONObject(k)
                val ms = o.optJSONArray("m")
                FixedItem(o.getString("id"), o.getString("n"), o.getDouble("a"), o.optInt("e", 1),
                    if (ms == null) emptySet() else (0 until ms.length()).map { ms.getInt(it) }.toSet(), o.optInt("d", 1), o.optString("p", ""), o.optBoolean("s", false), o.optString("x", ""))
            }
        } catch (e: Exception) { CrashLog.warn("Storage.loadFixedPlan", e); emptyList() }
    }

    /** Fixed items you ticked as paid yourself, as "<id>|<month>". */
    fun fixedPaid(context: Context): Set<String> = synchronized(lock) { readKv(context, FIXED_PAID_FILE).keys }
    fun setFixedPaid(context: Context, key: String, paid: Boolean): Unit = synchronized(lock) {
        putKv(context, FIXED_PAID_FILE, key, if (paid) "yes" to "" else null)
    }

    /** Payees you said are not fixed: never offered for the plan again. */
    fun notFixed(context: Context): Set<String> = synchronized(lock) { readKv(context, NOT_FIXED_FILE).keys }
    fun setNotFixed(context: Context, payee: String): Unit = synchronized(lock) { putKv(context, NOT_FIXED_FILE, payee.lowercase().trim(), "no" to "") }

    fun saveFixedPlan(context: Context, items: List<FixedItem>): Unit = synchronized(lock) {
        val a = org.json.JSONArray()
        items.forEach { i ->
            a.put(JSONObject().put("id", i.id).put("n", i.name).put("a", i.amount).put("e", i.every)
                .put("m", org.json.JSONArray(i.months.sorted())).put("d", i.day).put("p", i.payee).put("s", i.save).put("x", i.ends))
        }
        doc(context, "fixed_plan.json").writeKeepingBackup(a.toString())
    }

    // ---- fixed monthly outflow plan (name -> typical monthly amount) ----
    fun loadFixed(context: Context): Map<String, Double> = synchronized(lock) {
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

    fun setFixed(context: Context, name: String, amount: Double) = synchronized(lock) {
        val cur = loadFixed(context).toMutableMap()
        if (amount <= 0.0) cur.remove(name) else cur[name] = amount
        val o = JSONObject()
        for ((k, v) in cur) o.put(k, v)
        doc(context, "fixed_outflow.json").writeKeepingBackup(o.toString())
    }

    // Explicit paid(true)/unpaid(false) override per reminder. An explicit entry always
    // wins over the auto rules (past-month / matched-debit), so unmark works from any state.
    // Null takes the entry away: the auto rules decide again.
    fun setReminderDone(context: Context, id: String, done: Boolean?) = synchronized(lock) {
        val m = loadReminderState(context).toMutableMap()
        if (done == null) m.remove(id) else m[id] = done
        BillNotes.setMarked(context, id, if (done == true) Dates.today() else null)
        val o = JSONObject()
        for ((k, v) in m) o.put(k, v)
        doc(context, REM_DONE_FILE).writeKeepingBackup(o.toString())
    }

    fun loadReminderState(context: Context): Map<String, Boolean> = synchronized(lock) {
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

    private fun readReminderMap(context: Context): Map<String, Reminder> {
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

    private fun writeReminderMap(context: Context, map: Map<String, Reminder>) {
        val obj = JSONObject()
        for ((k, r) in map) obj.put(k, reminderToJson(r))
        doc(context, REMINDER_FILE).writeKeepingBackup(obj.toString())
    }

    internal fun reminderToJson(r: Reminder): JSONObject = JSONObject().apply {
        put("id", r.id); put("dueDate", r.dueDate); put("amount", r.amount)
        put("minAmount", r.minAmount ?: JSONObject.NULL)
        put("counterparty", r.counterparty ?: JSONObject.NULL)
        put("account", r.account); put("recurring", r.recurring)
        put("raw", r.raw); put("source", r.source)
    }

    internal fun reminderFromJson(o: JSONObject): Reminder = Reminder(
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
    fun refundFor(context: Context): Map<String, String> = synchronized(lock) { readKv(context, REFUND_FOR_FILE).mapValues { it.value.first } }
    fun setRefundFor(context: Context, refundId: String, purchaseId: String?): Unit = synchronized(lock) {
        putKv(context, REFUND_FOR_FILE, refundId, purchaseId?.let { it to "" })
    }
    fun clearOverride(context: Context, id: String): Unit = synchronized(lock) { putKv(context, OVERRIDE_FILE, id, null) }
    fun eventBudgets(context: Context): Map<String, Double> = synchronized(lock) {
        readKv(context, EVENT_BUDGET_FILE).mapNotNull { (k, v) -> v.first.toDoubleOrNull()?.let { k to it } }.toMap()
    }
    fun setEventBudget(context: Context, event: String, rupees: Double): Unit = synchronized(lock) {
        putKv(context, EVENT_BUDGET_FILE, event, if (rupees > 0) rupees.toString() to "" else null)
    }

    fun notSame(context: Context): Set<String> = synchronized(lock) { readKv(context, NOT_SAME_FILE).keys }
    fun setNotSame(context: Context, key: String): Unit = synchronized(lock) { putKv(context, NOT_SAME_FILE, key, "no" to "") }

    /** Names you gave a payee, which Zelu uses for every payment from it: the name as read (lowercase) to yours. */
    fun aliases(context: Context): Map<String, String> = synchronized(lock) { readKv(context, ALIAS_FILE).mapValues { it.value.first }.filterValues { it.isNotBlank() } }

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
    private val UNDO_FILES = listOf(NOTE_FILE, EVENT_FILE, REFUND_FOR_FILE, EVENT_BUDGET_FILE, "fixed_plan.json", NOT_FIXED_FILE, FIXED_PAID_FILE, OVERRIDE_FILE, RULE_FILE, ALIAS_FILE, TITLE_FILE, "refund_links.json", ACCOUNTS_FILE, APART_FILE, SPLIT_FILE, GROUP_OF_FILE, NOT_COUNTED_FILE, PERSON_IN_FILE, "dup_ok.json", NOT_SAME_FILE)

    fun snapshot(context: Context): Map<String, String?> = synchronized(lock) {
        UNDO_FILES.associateWith { n -> exportText(context, n) }
    }

    fun restoreSnapshot(context: Context, snap: Map<String, String?>): Unit = synchronized(lock) {
        for ((n, t) in snap) importText(context, n, t)
        personInSeen.intValue++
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
        if (key.isEmpty() || Classifier.onlyThisOne(payee, category)) return@synchronized
        putKv(context, RULE_FILE, key, kind.key to category)
    }

    fun splitList(s: String): List<String> =
        s.split(",").map { it.trim() }.filter { it.isNotEmpty() }

    // Accounts you chose not to show on Home.
    // Kept in a file that backups carry; ones hidden by older versions (phone settings) are still read.
    fun hiddenAccounts(context: Context): Set<String> = synchronized(lock) {
        readKv(context, HIDDEN_ACCT_FILE).keys +
            splitList(context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString("hidden_accounts", "") ?: "")
    }

    fun setAccountHidden(context: Context, account: String, hidden: Boolean): Unit = synchronized(lock) {
        putKv(context, HIDDEN_ACCT_FILE, account, if (hidden) "hidden" to "" else null)
        if (!hidden) {
            val old = splitList(context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString("hidden_accounts", "") ?: "") - account
            context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putString("hidden_accounts", old.joinToString(",")).apply()
        }
    }

    // ---- payments (in the database, see Db.kt) ----
    private fun file(context: Context, name: String) = File(context.filesDir, name)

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

    private fun readMap(context: Context): Map<String, Row> = readMapOrNull(context) ?: emptyMap()

    // ---- your decisions, in the database (kv and doc tables, see Db.kt) ----
    // Files whose every entry is "key -> a|b": one row per key in the kv table.
    private val KV_FILES = setOf(OVERRIDE_FILE, RULE_FILE, ALIAS_FILE, ACCOUNTS_FILE, APART_FILE, TITLE_FILE, "card_networks.json",
        "dup_ok.json", SENDER_FILE, SENDER_BANK_FILE, CLOSEDLOAN_FILE, CATOFF_FILE, HANDLED_FILE, GROUP_FILE, GROUP_OF_FILE, NOT_COUNTED_FILE, NOT_SAME_FILE, HIDDEN_ACCT_FILE, NOTE_FILE, MANDATE_STATUS_FILE, EVENT_FILE, REFUND_FOR_FILE, EVENT_BUDGET_FILE, NOT_FIXED_FILE, FIXED_PAID_FILE)
    // Every other file Zelu keeps, as its whole text in the doc table.
    private val DOC_FILES = setOf(SPLIT_FILE, MANDATE_FILE, MANUAL_TXN_FILE, MANUAL_FILE, REPAID_FILE, BUDGET_FILE, REM_DONE_FILE,
        REMINDER_FILE, "balances.json", "limits.json", "refund_links.json", "plan.json", "card_prefs.json", "monthly_budget.txt",
        "custom_categories.json", "fixed_outflow.json", "fixed_plan.json", "income_categories.json", "taught.json", DEPOSIT_NOTES_FILE)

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
    private class Doc(val context: Context, val name: String) {
        private val text: String? by lazy { Storage.store(context).doc(name) }
        fun exists(): Boolean = text != null
        fun readText(): String = text ?: throw java.io.FileNotFoundException(name)
        fun <T> readWithBackup(parse: (String) -> T): T = parse(readText())
        fun writeKeepingBackup(body: String) { Storage.store(context).putDoc(DocEntity(name, body)); Storage.bump(name) }
    }
    private fun doc(context: Context, name: String) = Doc(context, name)

    private fun readKv(context: Context, name: String): Map<String, Pair<String, String>> = try {
        store(context).kv(name).associate { it.k to (it.a to it.b) }
    } catch (e: Exception) { CrashLog.warn("Read $name", e); emptyMap() }

    private fun writeKv(context: Context, name: String, kv: Map<String, Pair<String, String>>) {
        val db = ZeluDb.get(context)
        val dao = store(context)
        db.runInTransaction(Runnable { dao.clearKv(name); dao.putKv(kv.map { (k, v) -> KvEntity(name, k, v.first, v.second) }) })
        bump(name)
    }

    // One decision: writes (or, with null, removes) a single row.
    private fun putKv(context: Context, name: String, key: String, value: Pair<String, String>?) {
        val dao = store(context)
        if (value == null) dao.removeKv(name, key) else dao.putKv(listOf(KvEntity(name, key, value.first, value.second)))
        bump(name)
    }

    internal fun rowToJson(r: Row): JSONObject = JSONObject().apply {
        put("id", r.id); put("date", r.date); put("amount", r.amount)
        put("direction", r.direction.key)
        put("counterparty", r.counterparty ?: JSONObject.NULL)
        put("ref", r.ref ?: JSONObject.NULL)
        put("raw", r.raw); put("source", r.source); put("account", r.account)
        put("kind", r.kind.key); put("category", r.category)
        if (r.ms > 0) put("ms", r.ms)
    }

    internal fun rowFromJson(o: JSONObject): Row = Row(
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
