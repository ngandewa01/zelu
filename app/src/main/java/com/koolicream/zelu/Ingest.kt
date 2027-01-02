package com.koolicream.zelu

import android.content.Context

object Ingest {

    data class Result(val found: Int, val added: Int, val rows: List<Row> = emptyList(),
                      val balanceHits: Map<String, Double> = emptyMap())

    // What a batch of messages holds, before anything is stored.
    private class Parsed {
        val rows = ArrayList<Row>()
        val reminders = ArrayList<Reminder>()
        val mandates = ArrayList<Mandate>()
        val balances = HashMap<String, Pair<Double, Long>>()
        val txnBalances = HashMap<String, Pair<Double, Long>>()
        val limits = HashMap<String, Pair<Double, Long>>()
        val balanceHits = LinkedHashMap<String, Double>()
        val depositNotes = ArrayList<DepositNote>()

        /** What a later part of the same read found, taken in as reading it in one go would have: the newest balance and limit win. */
        fun addAll(o: Parsed) {
            rows.addAll(o.rows); reminders.addAll(o.reminders); mandates.addAll(o.mandates); depositNotes.addAll(o.depositNotes)
            fun newer(into: HashMap<String, Pair<Double, Long>>, from: Map<String, Pair<Double, Long>>) =
                from.forEach { (k, v) -> val c = into[k]; if (c == null || v.second >= c.second) into[k] = v }
            newer(balances, o.balances); newer(txnBalances, o.txnBalances); newer(limits, o.limits)
            balanceHits.putAll(o.balanceHits)
        }
    }

    // Parses and classifies raw SMS, then stores the new transactions.
    @Synchronized
    fun ingest(context: Context, raw: List<RawSms>, onProgress: ((done: Int, total: Int, found: Int) -> Unit)? = null): Result =
        store(context, read(context, raw, onProgress), replace = false)

    /**
     * Reads the inbox afresh and replaces what was stored (a new parser version, or "Read everything again"). Payments,
     * AutoPays and bills whose message has left the inbox are read again from their stored copy (see [Rebuild]), and the
     * stored list is replaced in one save, so nothing is lost if the phone stops halfway. A long read keeps a mark of where it
     * got to (see [ReadResume]), so a read left halfway carries on from there on the next start instead of starting over.
     */
    @Synchronized
    fun rebuild(context: Context, inbox: List<RawSms>, onProgress: ((done: Int, total: Int, found: Int) -> Unit)? = null): Result {
        val stored = Storage.storedRows(context)
        val plan = Rebuild.plan(inbox, stored, Storage.loadMandates(context), Storage.storedReminders(context))
        Storage.migrateCreditIds(context, stored)
        val p: Parsed
        if (!ReadResume.newestFirst(inbox) || !ReadResume.newestFirst(plan.messages)) {
            // Only a list read newest first can be marked; anything else (sample data) is read in one go, as always.
            p = read(context, inbox + plan.messages, onProgress)
        } else {
            val now = System.currentTimeMillis()
            val saved = Marks.load(context)?.takeIf { ReadResume.usable(it.first, Storage.PARSER_VERSION, now) != null }
            val mark0 = saved?.first
            p = saved?.second ?: Parsed()
            val seen = saved?.third ?: HashMap()
            val todo = ReadResume.plan(inbox, plan.messages, mark0)
            PerfProbe.mark("rebuild.start resumed=${mark0 != null} done=${mark0?.done ?: 0} todo=${todo.size} rowsKept=${p.rows.size}")
            val before = mark0?.done ?: 0; val total = before + todo.size
            var from = 0; var savedAt = System.currentTimeMillis()
            // What came since the mark is read with the first part, so a mark never falls among those messages.
            val first = todo.count { it.arrival } + CHUNK
            while (from < todo.size) {
                val to = minOf(todo.size, if (from == 0) first else from + CHUNK)
                val part = read(context, todo.subList(from, to).map { it.msg }, onProgress?.let { f -> { d: Int, _: Int, n: Int -> f(before + from + d, total, p.rows.size + n) } }, seen)
                p.addAll(part)
                from = to
                if (from < todo.size && System.currentTimeMillis() - savedAt >= MARK_EVERY_MS) {
                    PerfProbe.sec("rebuild.markSave at=$from rows=${p.rows.size}") { Marks.save(context, ReadResume.markAfter(mark0, Storage.PARSER_VERSION, now, inbox, todo.subList(0, from)), p, seen) }; savedAt = System.currentTimeMillis()
                }
            }
        }
        Rebuild.keepIds(p.rows, stored).let { p.rows.clear(); p.rows.addAll(it) }
        p.rows.addAll(plan.keep)
        val r = store(context, p, replace = true)
        Marks.clear(context)
        return r
    }

    /** Messages read between two looks at the clock, and how often a mark is kept. */
    private const val CHUNK = 400
    private const val MARK_EVERY_MS = 2_500L

    // The mark of a whole read, kept in a file of its own with what was read so far. Never in a backup: it speaks of this phone's inbox.
    private object Marks {
        private const val FILE = "whole_read_mark.json"
        private fun file(c: Context) = java.io.File(c.filesDir, FILE)
        fun clear(c: Context) { runCatching { file(c).delete() } }
        fun save(c: Context, m: ReadMark, p: Parsed, seen: Map<String, List<Long>>) { try {
            val o = org.json.JSONObject().put("parser", m.parser).put("started", m.startedAt).put("newest", m.newest).put("phase", m.phase)
                .put("at", m.at).put("done", m.done).put("keys", org.json.JSONArray(m.keysAt.toList()))
            o.put("rows", org.json.JSONArray().apply { p.rows.forEach { put(Storage.rowToJson(it)) } })
            o.put("reminders", org.json.JSONArray().apply { p.reminders.forEach { put(Storage.reminderToJson(it)) } })
            o.put("mandates", org.json.JSONArray().apply { p.mandates.forEach { put(Storage.mandateToJson(it)) } })
            fun when2(map: Map<String, Pair<Double, Long>>) = org.json.JSONObject().apply { map.forEach { (k, v) -> put(k, org.json.JSONArray().put(v.first).put(v.second)) } }
            o.put("balances", when2(p.balances)).put("txnBalances", when2(p.txnBalances)).put("limits", when2(p.limits))
            o.put("hits", org.json.JSONObject().apply { p.balanceHits.forEach { (k, v) -> put(k, v) } })
            o.put("deposits", org.json.JSONArray().apply { p.depositNotes.forEach { put(org.json.JSONObject().put("t", it.raw).put("ms", it.ms).put("s", it.source)) } })
            o.put("seen", org.json.JSONObject().apply { seen.forEach { (k, v) -> put(k, org.json.JSONArray(v)) } })
            val tmp = java.io.File(c.filesDir, "$FILE.tmp")
            tmp.writeText(o.toString())
            if (!tmp.renameTo(file(c))) { file(c).delete(); tmp.renameTo(file(c)) }
        } catch (e: Exception) { CrashLog.warn("Ingest.Marks.save", e) } }

        fun load(c: Context): Triple<ReadMark, Parsed, HashMap<String, MutableList<Long>>>? {
            val f = file(c); if (!f.exists()) return null
            return try {
                val o = org.json.JSONObject(f.readText())
                val keys = o.getJSONArray("keys").let { a -> (0 until a.length()).map { a.getString(it) }.toSet() }
                val m = ReadMark(o.getInt("parser"), o.getLong("started"), o.getLong("newest"), o.getInt("phase"), o.getLong("at"), keys, o.getInt("done"))
                val p = Parsed()
                o.getJSONArray("rows").let { a -> for (i in 0 until a.length()) p.rows.add(Storage.rowFromJson(a.getJSONObject(i))) }
                o.getJSONArray("reminders").let { a -> for (i in 0 until a.length()) p.reminders.add(Storage.reminderFromJson(a.getJSONObject(i))) }
                o.getJSONArray("mandates").let { a -> for (i in 0 until a.length()) p.mandates.add(Storage.mandateFromJson(a.getJSONObject(i))) }
                fun when2(j: org.json.JSONObject, into: HashMap<String, Pair<Double, Long>>) = j.keys().forEach { k -> j.getJSONArray(k).let { into[k] = it.getDouble(0) to it.getLong(1) } }
                when2(o.getJSONObject("balances"), p.balances); when2(o.getJSONObject("txnBalances"), p.txnBalances); when2(o.getJSONObject("limits"), p.limits)
                o.getJSONObject("hits").let { j -> j.keys().forEach { k -> p.balanceHits[k] = j.getDouble(k) } }
                o.getJSONArray("deposits").let { a -> for (i in 0 until a.length()) a.getJSONObject(i).let { p.depositNotes.add(DepositNote(it.getString("t"), it.optLong("ms"), it.optString("s"))) } }
                val seen = HashMap<String, MutableList<Long>>()
                o.getJSONObject("seen").let { j -> j.keys().forEach { k -> j.getJSONArray(k).let { a -> seen[k] = (0 until a.length()).mapTo(ArrayList()) { a.getLong(it) } } } }
                Triple(m, p, seen)
            } catch (e: Exception) { CrashLog.warn("Ingest.Marks.load", e); clear(c); null }
        }
    }

    private fun store(context: Context, p: Parsed, replace: Boolean): Result {
        val added = Storage.saveRows(context, p.rows, replace)
        Storage.saveReminders(context, p.reminders, replace)
        Storage.saveMandates(context, p.mandates, replace)
        Storage.saveBalances(context, p.balances, p.txnBalances, replace)
        Storage.saveLimits(context, p.limits)
        Storage.saveDepositNotes(context, p.depositNotes)
        return Result(p.rows.size, added, p.rows, p.balanceHits)
    }

    /** How many messages are read between two reports of progress: often enough to look alive, rarely enough to cost nothing. */
    private const val PROGRESS_STEP = 100

    // [seenText]: the alerts already read in this read (by sender and words, with their times), when it comes in parts.
    private fun read(context: Context, raw: List<RawSms>, onProgress: ((done: Int, total: Int, found: Int) -> Unit)? = null,
                     seenText: HashMap<String, MutableList<Long>> = HashMap()): Parsed {
        Storage.loadTrust(context)
        val settings = Storage.loadSettings(context)
        val own = Storage.splitList(settings.ownAccounts)
        val p = Parsed()
        val rows = p.rows
        val reminders = p.reminders
        val mandates = p.mandates
        val taught = Taught.load(context)
        val balances = p.balances
        val txnBalances = p.txnBalances
        val limits = p.limits
        val balanceHits = p.balanceHits
        // The same alert delivered twice (it happens, also either side of midnight) is one payment; the same words a
        // minute or more apart with no reference (two ₹20 parking tickets) are two payments.
        for ((i, msg) in raw.withIndex()) {
            if (onProgress != null && i % PROGRESS_STEP == 0) onProgress(i, raw.size, rows.size)
            // 1) Trust the sender first: accept only bank/financial sender IDs
            //    (HDFCBK, ICICIB, SBIINB…). Personal numbers, astrology apps,
            //    lottery and fake-KYC senders are not banks — drop before parsing.
            if (!Parser.isFinancialSender(msg.address)) continue
            // 2) A genuine bank alert never carries a link shortener or a throwaway
            //    short URL. If it does, the message is spoofed / phishing — ignore it.
            if (Parser.hasSuspiciousLink(msg.body, msg.address)) continue

            Parser.cardLimit(msg.body, msg.address)?.let { (acct, amt, isTotal) ->
                val key = if (isTotal) "$acct#total" else acct
                val cur = limits[key]
                if (cur == null || msg.date >= cur.second) limits[key] = amt to msg.date
            }
            val upSender = msg.address.uppercase()
            val sideSender = upSender in Parser.walletSenders || upSender in Parser.otherSenders
            val txn = (Parser.parseSms(msg.body, msg.date, msg.address) ?: Taught.apply(taught, msg))
                ?.let { if (sideSender) it.copy(account = "") else it }
            if (txn == null) {
                // Balance-only alert -> remember the latest balance per account.
                val bal = Parser.parseBalance(msg.body, msg.date, msg.address)
                if (bal != null) {
                    val cur = balances[bal.first]
                    if (cur == null || bal.third >= cur.second) balances[bal.first] = bal.second to bal.third
                    balanceHits[bal.first] = bal.second
                    continue
                }
                // A UPI AutoPay / mandate notice: remember it for the Dues page, and line up the next debit.
                val mand = Parser.parseMandate(msg.body, msg.date, msg.address)
                if (mand != null) {
                    mandates.add(mand)
                    val due = mand.nextDate
                    val amt = mand.amount
                    if (due != null && amt != null && due >= Dates.today()) {
                        reminders.add(Reminder("mand-" + mand.key + "-" + due, due, amt, null, mand.merchant, mand.account, true, mand.raw, mand.source))
                    }
                    continue
                }
                // A deposit booked, maturing, renewed or closed: kept for the deposits card (nothing to pay, so never a bill).
                if (Deposits.isNote(msg.body)) p.depositNotes.add(DepositNote(msg.body, msg.date, msg.address))
                // Not a completed payment — it may be a bill/EMI reminder for the Dues page.
                Parser.parseReminder(msg.body, msg.date, msg.address)?.let { reminders.add(it) }
                continue
            }
            Parser.nextReminder(msg.body, msg.date, msg.address)?.let { reminders.add(it) }
            if (txn.account.isNotBlank() && !txn.account.contains(" CC") && !Parser.isLoanAccountText(msg.body)) {
                Parser.balanceFromTxn(msg.body)?.let { b ->
                    val cur = txnBalances[txn.account]
                    if (cur == null || msg.date >= cur.second) txnBalances[txn.account] = b to msg.date
                }
            }
            if (txn.account.contains(" CC")) {
                Parser.limitFromTxn(msg.body)?.let { l ->
                    val cur = limits[txn.account]
                    if (cur == null || msg.date >= cur.second) limits[txn.account] = l to msg.date
                }
            }
            val prior = seenText.getOrPut(msg.address.uppercase() + "|" + txn.raw) { mutableListOf() }
            if (prior.any { kotlin.math.abs(it - msg.date) <= REPEAT_WINDOW_MS }) continue
            val rowId = if (prior.isNotEmpty() && txn.ref == null) txn.id + "~" + (msg.date / 60_000L) else txn.id
            prior.add(msg.date)
            val c = if (upSender in Parser.walletSenders) Classifier.Result(Kind.IGNORE, "Wallet") else Classifier.classify(txn, own)
            rows.add(
                Row(
                    id = rowId,
                    date = txn.date,
                    paise = txn.paise,
                    direction = txn.direction,
                    counterparty = txn.counterparty,
                    ref = txn.ref,
                    raw = txn.raw,
                    source = txn.source,
                    account = txn.account,
                    kind = c.kind,
                    category = c.category,
                    ms = txn.ms,
                ),
            )
        }
        return p
    }

    // Two copies of one alert arrive within seconds of each other.
    private const val REPEAT_WINDOW_MS = 45_000L
    private val MONEYISH = Regex("""(?i)(rs\.?|inr|₹)\s*[\d,]+""")
    // "Credit Card" / "Debit Card" alone is the card's name, not money moving.
    private val ACTIONISH = Regex("""(?i)\b(debit(ed)?(?!\s*card)|credit(ed)?(?!\s*card)|paid|sent|spent|withdraw(n|al)?|received|deposit(ed)?|transferred|purchase|txn|upi)\b""")
    private val NOT_TXN = Regex("""(?i)\b(otp|one time password|offer|cashback offer|apply now|pre-?approved|click|raise the limit|increas(?:e|ing) the limit|limit enhancement|crlim)\b""")
    /**
     * A bank-looking message that mentions money changing hands, and that Zelu's parser does not set aside on purpose
     * (a declined or failed attempt, an OTP, a debit still to come...): worth listing when it can't be read.
     */
    internal fun looksLikeMoneyMoved(body: String, source: String): Boolean =
        MONEYISH.containsMatchIn(body) && ACTIONISH.containsMatchIn(body) &&
            // What the spam rules set aside is left out, unless it still reads like a finished payment from your own account.
            ((!NOT_TXN.containsMatchIn(body) && !Parser.isNotAPayment(body, source)) || Parser.mayBeDroppedPayment(body, source))

    // Bank-looking messages that mention money but that Zelu could not turn into a transaction, balance
    // or reminder. These are the ones worth reporting so the reader can be taught about them.
    /** How far back the messages that couldn't be read are looked for: the newest this many. */
    const val UNREADABLE_DEPTH = 3000
    fun smsKey(m: RawSms): String = m.date.toString() + "|" + m.body.hashCode()

    /** [inbox]: the newest messages, just read for something else (a whole read), so the inbox isn't read a second time. */
    fun unreadable(context: Context, limit: Int = 40, inbox: List<RawSms>? = null): List<RawSms> {
        Storage.loadTrust(context)
        val handled = Storage.handledSms(context)
        val taught = Taught.load(context)
        val all = inbox?.take(UNREADABLE_DEPTH) ?: try { SmsReader.readInbox(context, UNREADABLE_DEPTH) } catch (e: Exception) { CrashLog.warn("Ingest.unreadable", e); return emptyList() }
        val out = ArrayList<RawSms>()
        for (m in all) {
            if (out.size >= limit) break
            if (!Parser.isFinancialSender(m.address) || Parser.hasSuspiciousLink(m.body, m.address)) continue
            if (!looksLikeMoneyMoved(m.body, m.address)) continue
            if (Parser.parseSms(m.body, m.date, m.address) != null) continue
            if (Parser.parseBalance(m.body, m.date, m.address) != null) continue
            if (Parser.parseReminder(m.body, m.date, m.address) != null) continue
            if (Parser.parseMandate(m.body, m.date, m.address) != null) continue
            if (smsKey(m) in handled) continue
            if (Taught.apply(taught, m) != null) continue
            out.add(m)
        }
        return out
    }

    // Senders Zelu skipped as "not a bank" although their messages read like payments.
    data class UnknownSender(val address: String, val count: Int, val samples: List<String>)

    fun unrecognisedSenders(context: Context): List<UnknownSender> {
        Storage.loadTrust(context)
        val skipped = Storage.handledSms(context)
        val all = try { SmsReader.readInbox(context, 5000) } catch (e: Exception) { CrashLog.warn("Ingest.unrecognisedSenders", e); return emptyList() }
        val by = LinkedHashMap<String, MutableList<String>>()
        for (m in all) {
            if (m.address.isBlank() || Parser.isFinancialSender(m.address)) continue
            if (("sender|" + m.address.uppercase()) in skipped) continue
            if (Parser.hasSuspiciousLink(m.body, m.address)) continue
            if (!looksLikeMoneyMoved(m.body, m.address)) continue
            if (Parser.parseSms(m.body, m.date, m.address) == null) continue
            by.getOrPut(m.address) { ArrayList() }.add(m.body)
        }
        return by.entries.map { UnknownSender(it.key, it.value.size, it.value.take(2)) }.sortedByDescending { it.count }.take(15)
    }

    // The SMS an account on the Home screen was built from, so you can judge whether it belongs there.
    data class Ref(val sender: String, val date: String, val body: String, val why: String)

    fun referencesFor(context: Context, account: String, rows: List<Row>): List<Ref> {
        Storage.loadTrust(context)
        val out = ArrayList<Ref>()
        val fmt = java.text.SimpleDateFormat("d MMM yyyy", java.util.Locale.US)
        try {
            for (m in SmsReader.readInbox(context, 5000)) {
                if (out.size >= 3) break
                if (!Parser.isFinancialSender(m.address) || Parser.hasSuspiciousLink(m.body, m.address)) continue
                val txn = Parser.parseSms(m.body, m.date, m.address)
                val acct = txn?.account ?: Parser.parseBalance(m.body, m.date, m.address)?.first ?: continue
                val hasBal = Parser.balanceFromTxn(m.body) != null || txn == null
                if (acct == account && hasBal) out.add(Ref(m.address, fmt.format(java.util.Date(m.date)), m.body,
                    if (txn == null) "Balance alert" else "Balance in a payment alert"))
            }
        } catch (e: Exception) { CrashLog.warn("Ingest.referencesFor", e) }
        rows.filter { it.account == account }.sortedByDescending { it.date }.take(2).forEach {
            out.add(Ref(it.source, it.date, it.raw, "Payment on this account"))
        }
        return out
    }

    data class Check(
        val bankSms: Int, val txns: Int, val balanceAlerts: Int, val reminders: Int, val unread: Int,
        val gaps: List<Pair<String, Int>>, // account -> times the running balance doesn't add up
    )

    // Reads the inbox the way the app does and reports what became what. On each account, consecutive
    // transaction alerts that state a balance must add up (previous balance +/- the amount = next balance);
    // where they don't, a message is missing between them.
    fun diagnose(context: Context): Check {
        Storage.loadTrust(context)
        var bank = 0; var txns = 0; var bal = 0; var rem = 0; var unread = 0
        val points = HashMap<String, ArrayList<Triple<Long, Double, Double>>>() // account -> (time, balance, signed amount)
        val all = try { SmsReader.readInbox(context, 5000) } catch (e: Exception) { CrashLog.warn("Ingest.diagnose", e); emptyList() }
        for (m in all) {
            if (!Parser.isFinancialSender(m.address) || Parser.hasSuspiciousLink(m.body, m.address)) continue
            bank++
            val t = Parser.parseSms(m.body, m.date, m.address)
            if (t != null) {
                txns++
                val b = Parser.balanceFromTxn(m.body)
                if (b != null && t.account.isNotBlank() && !t.account.contains(" CC") && !Parser.isLoanAccountText(m.body))
                    points.getOrPut(t.account) { ArrayList() }.add(Triple(m.date, b, if (t.direction == Dir.DEBIT) -t.amount else t.amount))
            } else if (Parser.parseBalance(m.body, m.date, m.address) != null) bal++
            else if (Parser.parseReminder(m.body, m.date, m.address) != null) rem++
            else if (looksLikeMoneyMoved(m.body, m.address)) unread++
        }
        val gaps = ArrayList<Pair<String, Int>>()
        for ((acct, list) in points) {
            val sorted = list.sortedBy { it.first }
            var n = 0
            for (k in 1 until sorted.size) if (kotlin.math.abs(sorted[k - 1].second + sorted[k].third - sorted[k].second) > 1.0) n++
            if (n > 0) gaps.add(acct to n)
        }
        return Check(bank, txns, bal, rem, unread, gaps.sortedByDescending { it.second })
    }
}
