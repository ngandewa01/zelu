package com.koolicream.zelu

// The steps that turn stored payments into what the screens count: one account written several ways becomes one,
// accounts you joined count together, repeated EMI and biller notices count once, refunds meet their spends, and money
// moved between your own accounts is a transfer. Plain functions over rows, so they are tested without a phone.
object Reconcile {
    // Labels you joined into another account count under it. A label joined to a loan is that loan's EMI messages, and
    // the money left from the bank's main account, so it counts there.
    fun joinAccounts(rows: List<Row>, dups: Map<String, String>): List<Row> {
        fun root(k: String): String {
            var c = k; var hops = 0
            while (hops++ < 8) { val t = dups[c] ?: break; if (t == c) break; c = t }
            return c
        }
        val counts = rows.groupingBy { it.account }.eachCount()
        val mainOfBank = HashMap<String, String>()
        fun bankMain(loan: String): String {
            val bank = AccountBook.bankOf(loan) ?: return loan.substringBefore(' ')
            return mainOfBank.getOrPut(bank) {
                counts.keys.filter { AccountBook.bankOf(it) == bank && AccountBook.guessType(it) == "savings" && !dups.containsKey(it) }
                    .maxByOrNull { counts[it] ?: 0 } ?: bank
            }
        }
        val target = HashMap<String, String>()
        for (k in counts.keys) if (dups.containsKey(k)) {
            val t = root(k)
            target[k] = if (t.contains(" Loan ")) bankMain(t) else t
        }
        return if (target.isEmpty()) rows else rows.map { r -> target[r.account]?.let { r.copy(account = it) } ?: r }
    }

    // An EMI repeats: the same amount leaves the same account around the same day every month. When one
    // payment of such a series is already known as an EMI (its SMS says so), the other months of that
    // series that came without the word (and stayed Unknown / Transfer) are the same EMI. Nothing is
    // hard-coded, and a category you set yourself is never touched.
    fun inferEmiSeries(rows: List<Row>, userSet: Set<String>): List<Row> {
        val known = rows.filter { it.category == "EMI" && it.direction == Dir.DEBIT && it.account.isNotBlank() }
        if (known.isEmpty()) return rows
        fun day(d: String) = d.substring(8, 10).toIntOrNull() ?: 0
        return rows.map { c ->
            if (c.direction != Dir.DEBIT || c.account.isBlank() || c.id in userSet) return@map c
            if (c.category != "Unknown" && c.category != "Transfer") return@map c
            val series = known.any { e ->
                e.account == c.account && kotlin.math.abs(e.amount - c.amount) < 0.5 &&
                    e.date.take(7) != c.date.take(7) && kotlin.math.abs(day(e.date) - day(c.date)) <= 3
            }
            if (series) c.copy(kind = Kind.EXPENSE, category = "EMI") else c
        }
    }

    // A refund that looks like it belongs to an earlier spend (same merchant, or same amount on the
    // same account, within 120 days) is suggested to you; once you confirm it takes that spend's
    // category and nets against it. Until then (or on "No") it stays a plain "Refund" in Money in.
    // A reversal that quotes the reference of a spend on the same account is that spend coming back: it is paired
    // without asking.
    class Paired(val rows: List<Row>, val suggestions: List<Pair<Row, Row>>)

    // How soon money must come back to count as the same payment undone (a failed ATM withdrawal or card payment), with
    // a little leeway for two banks' clocks; and how far apart one credit's messages from two banks may arrive.
    private const val REVERSAL_WINDOW_S = 15 * 60
    private const val CLOCK_LEEWAY_S = 60
    private const val ECHO_WINDOW_MS = 36 * 3600_000L

    /**
     * True when [back] came within [REVERSAL_WINDOW_S] after [spend] ([CLOCK_LEEWAY_S] of leeway for clocks): by when the two messages
     * arrived, or, for payments stored without that, by the times written in them.
     */
    internal fun isQuickReversal(spend: Row, back: Row): Boolean {
        if (spend.ms > 0 && back.ms > 0) return (back.ms - spend.ms) / 1000 in -CLOCK_LEEWAY_S.toLong()..REVERSAL_WINDOW_S.toLong()
        val a = TxnTime.fromText(spend.raw) ?: return false
        val b = TxnTime.fromText(back.raw) ?: return false
        return b - a in -CLOCK_LEEWAY_S..REVERSAL_WINDOW_S
    }

    private val ATM_NOT_GIVEN = Regex("""\b(?:cash\s+not\s+dispensed|not\s+dispensed|atm\b[^.]{0,30}\b(?:reversal|reversed|failed))\b""", RegexOption.IGNORE_CASE)
    private val BANK_TRANSFER = Regex("""\b(?:NEFT|RTGS|IMPS|money transfer|online banking|net ?banking)\b""", RegexOption.IGNORE_CASE)
    fun pairRefunds(rows: List<Row>, answers: Map<String, Boolean>): Paired {
        fun norm(x: String?) = (x ?: "").lowercase().filter { it.isLetterOrDigit() }
        val expenses = rows.filter { it.kind == Kind.EXPENSE }
        val remaining = HashMap<String, Double>().apply { expenses.forEach { put(it.id, it.amount) } }
        val paired = HashMap<String, String>()
        val suggest = ArrayList<Pair<Row, Row>>()
        for (r in rows.filter { it.kind == Kind.REFUND && it.category == "Refund" }.sortedBy { it.date }) {
            if (answers[r.id] == false) continue
            val sameRef = r.ref?.takeIf { it.isNotBlank() }?.let { ref ->
                expenses.firstOrNull { e -> e.ref == ref && e.account == r.account && (remaining[e.id] ?: 0.0) >= r.amount - 0.5 }
            }
            if (sameRef != null) {
                remaining[sameRef.id] = (remaining[sameRef.id] ?: 0.0) - r.amount
                paired[r.id] = sameRef.category
                continue
            }
            // "reversal of UPI txn 636200000072": the money back names the failed payment's own reference.
            val named = LONG_NUMBER.findAll(r.raw).map { it.value }.toSet().let { nums ->
                if (nums.isEmpty()) null else expenses.firstOrNull { e -> !e.ref.isNullOrBlank() && e.ref in nums && (remaining[e.id] ?: 0.0) >= r.amount - 0.5 }
            }
            // "credited ... for ATM cash not dispensed on 24-12-26": the withdrawal that gave no cash, days before.
            val atm = if (named != null || !ATM_NOT_GIVEN.containsMatchIn(r.raw)) null else expenses.firstOrNull { e ->
                e.account == r.account && kotlin.math.abs(e.amount - r.amount) < 0.5 && e.date <= r.date && e.date >= Dates.shiftDays(r.date, -10) &&
                    (remaining[e.id] ?: 0.0) >= r.amount - 0.5 && e.category == "ATM / Cash"
            }
            // "deposited ... for NEFT RETURN-...": the transfer of that sum from the same account, days before at most.
            val back = if (named != null || atm != null || !Parser.SENT_BACK.containsMatchIn(r.raw)) null else expenses.filter { e ->
                e.account == r.account && kotlin.math.abs(e.amount - r.amount) < 0.5 && e.date <= r.date && e.date >= Dates.shiftDays(r.date, -5) &&
                    (remaining[e.id] ?: 0.0) >= r.amount - 0.5 && BANK_TRANSFER.containsMatchIn(e.raw)
            }.maxByOrNull { it.date }
            val known = named ?: atm ?: back
            if (known != null) {
                remaining[known.id] = (remaining[known.id] ?: 0.0) - r.amount
                paired[r.id] = known.category
                continue
            }
            // A part refund from the shop, on the same card or account it was paid from, within 60 days: offered for
            // matching like a full one (the rules below only offered most of the amount back). Asked about first.
            val rcn = norm(r.counterparty)
            val part = if (rcn.length < 4 || r.account.isBlank()) null else expenses.filter { e ->
                e.account == r.account && e.date <= r.date && e.date >= Dates.shiftDays(r.date, -60) && (remaining[e.id] ?: 0.0) >= r.amount - 0.5 &&
                    e.amount - r.amount > 0.5 && norm(e.counterparty).let { ec -> ec.length >= 4 && (ec.contains(rcn) || rcn.contains(ec)) }
            }.maxByOrNull { it.date }
            if (part != null && kotlin.math.abs(part.amount - r.amount) >= 0.5 && r.amount < part.amount * 0.6) {
                if (answers[r.id] == true) { remaining[part.id] = (remaining[part.id] ?: 0.0) - r.amount; paired[r.id] = part.category }
                else suggest.add(r to part)
                continue
            }
            // The same amount back on the same account within minutes of the spend: a failed ATM withdrawal or card
            // payment ("ATM Txn Reversed: Rs.10000" two seconds after "Withdrawn Rs.10000"). The money never left, so it
            // nets without asking.
            val quick = expenses.firstOrNull { e ->
                e.account.isNotBlank() && e.account == r.account && e.date == r.date && kotlin.math.abs(e.amount - r.amount) < 0.5 &&
                    (remaining[e.id] ?: 0.0) >= r.amount - 0.5 && isQuickReversal(e, r)
            }
            if (quick != null) {
                remaining[quick.id] = (remaining[quick.id] ?: 0.0) - r.amount
                paired[r.id] = quick.category
                continue
            }
            // Only suggest a pairing that is clearly the same purchase: the same amount (within 60 days),
            // or the same payee with a refund that is most of the original (within 45 days). A small
            // refund against a much bigger spend at a busy merchant (Amazon...) is too uncertain to guess.
            val lo = Dates.shiftDays(r.date, -60)
            val lo45 = Dates.shiftDays(r.date, -45)
            val rc = norm(r.counterparty)
            val best = expenses.filter { e ->
                val samePayee = rc.length >= 4 && norm(e.counterparty).let { ec -> ec.length >= 4 && (ec.contains(rc) || rc.contains(ec)) }
                val exact = kotlin.math.abs(e.amount - r.amount) < 0.5
                e.date <= r.date && e.date >= lo && (remaining[e.id] ?: 0.0) >= r.amount - 0.5 && (
                    (samePayee && (exact || (e.date >= lo45 && r.amount >= e.amount * 0.6))) ||
                        (exact && e.account.isNotBlank() && e.account == r.account))
            }.sortedWith(compareByDescending<Row> { kotlin.math.abs(it.amount - r.amount) < 0.5 }.thenByDescending { it.date })
                .firstOrNull() ?: continue
            if (answers[r.id] == true) {
                remaining[best.id] = (remaining[best.id] ?: 0.0) - r.amount
                paired[r.id] = best.category
            } else suggest.add(r to best)
        }
        val out = if (paired.isEmpty()) rows else rows.map { r -> paired[r.id]?.let { r.copy(category = it) } ?: r }
        return Paired(out, suggest.sortedByDescending { it.first.date })
    }

    // A transfer between your OWN accounts shows up as the same amount leaving one account
    // and arriving in another within a day. Mark both as transfers, so it counts as neither
    // spending nor income. Learned automatically from your accounts — nothing to configure.
    // Both banks' messages for one such transfer often quote the same reference, which settles it whatever the payee
    // reads as. A payment you categorised yourself (userSet) is left as you set it.
    fun detectSelfTransfers(rows: List<Row>, userSet: Set<String> = emptySet()): List<Row> {
        val move = HashSet<String>()
        val used = HashSet<String>()
        val creditsByRef = rows.filter {
            it.direction == Dir.CREDIT && (it.kind == Kind.INCOME || (it.kind == Kind.TRANSFER && it.category == "Transfer")) && it.account.isNotBlank() &&
                it.id !in userSet
        }.flatMap { c -> moveNumbers(c).map { it to c } }.groupBy({ it.first }, { it.second })
        for (d in rows) {
            if (d.direction != Dir.DEBIT || d.kind != Kind.EXPENSE || d.account.isBlank() || d.id in userSet) continue
            val match = moveNumbers(d).firstNotNullOfOrNull { creditsByRef[it] }?.firstOrNull { c ->
                c.id !in used && kotlin.math.abs(c.amount - d.amount) < 0.5 && c.account != d.account
            } ?: continue
            used.add(match.id); move.add(d.id); move.add(match.id)
        }
        val credits = rows.filter { it.direction == Dir.CREDIT && it.kind == Kind.INCOME && it.account.isNotBlank() && it.id !in userSet }
        // Money that came from yourself (your own name) is already a move where it came in; the bank it left is found with it.
        val arrived = credits + rows.filter { it.direction == Dir.CREDIT && it.kind == Kind.TRANSFER && it.category == "Transfer" && it.account.isNotBlank() && it.id !in userSet && it.id !in used }
        for (d in rows) {
            if (d.direction != Dir.DEBIT || d.kind != Kind.EXPENSE || d.account.isBlank() || d.id in move || d.id in userSet) continue
            // Without a shared reference, the same amount is only a move between your accounts when nothing says
            // otherwise: rent paid to a landlord and a client's payment into another bank are two payments, not one move.
            val match = arrived.firstOrNull { c ->
                c.id !in used && c.amount == d.amount && c.account != d.account && nearDay(c.date, d.date) && couldBeOwnMove(d, c)
            } ?: continue
            used.add(match.id); move.add(d.id); move.add(match.id)
        }
        // "NEFT to OWN ACCOUNT" from one bank, and days later "credited by NEFT" at your other bank: one move. A NEFT or
        // cheque can take a few days to land, so the credit may come up to 5 days after the debit.
        val ownDebits = rows.filter { it.direction == Dir.DEBIT && it.kind == Kind.TRANSFER && it.category == "Transfer" && it.account.isNotBlank() &&
            OWN_WORDS.containsMatchIn((it.counterparty ?: "") + " " + it.raw) && Regex("(?i)\\b(?:own|self)\\b").containsMatchIn((it.counterparty ?: "") + " " + it.raw) }
        for (d in ownDebits) {
            val match = credits.firstOrNull { c ->
                c.id !in used && c.id !in move && kotlin.math.abs(c.amount - d.amount) < 0.5 && c.account != d.account &&
                    c.date >= d.date && c.date <= Dates.shiftDays(d.date, 5) && (c.counterparty.isNullOrBlank() || OWN_WORDS.containsMatchIn(c.counterparty))
            } ?: continue
            used.add(match.id); move.add(match.id)
        }
        // Your FASTag was filled ("Rs.471 credited to HDFC Bank NETC FASTag") minutes after the same sum left your bank, under
        // whatever name: that debit is the money moved to the tag. The tolls taken from it are the spending.
        for (f in rows) {
            if (f.direction != Dir.CREDIT || f.ms <= 0 || !f.account.endsWith("FASTag")) continue
            val d = rows.filter { it.direction == Dir.DEBIT && it.kind == Kind.EXPENSE && it.id !in move && it.id !in userSet && it.account.isNotBlank() && !it.account.endsWith("FASTag") &&
                it.paise == f.paise && it.ms > 0 && f.ms - it.ms in -TAG_FILL_MS..TAG_FILL_MS }.minByOrNull { kotlin.math.abs(f.ms - it.ms) } ?: continue
            move.add(d.id)
        }
        return rows.map { if (it.id in move) it.copy(kind = Kind.TRANSFER, category = "Transfer") else it }
    }
    private const val TAG_FILL_MS = 15 * 60_000L

    // The payment's number: its reference, or, where the bank writes no "Ref" before it, the 12 digits after UPI, IMPS or MB ("Dr Rs471.00 on
    // 01-01-26 10:15 by MB 600112345678 Fv. ...", "credited ... from VPA asha@example (UPI 600112345678)").
    private fun moveNumbers(r: Row): List<String> = if (!r.ref.isNullOrBlank()) listOf(r.ref) else UPI_NUMBER.findAll(r.raw).map { it.groupValues[1] }.toList()
    private val UPI_NUMBER = Regex("""\b(?:UPI|IMPS|by\s+MB)\D{0,3}(\d{12})(?!\d)""", RegexOption.IGNORE_CASE)
    private val LONG_NUMBER = Regex("""\d{9,}""")
    // The time of day written in a message, in minutes ("10:15:44", "2026-12-28:20:40:02", "18:01"), or null.
    private val CLOCK = Regex("""(?<!\d)([01]?\d|2[0-3]):([0-5]\d)(?::[0-5]\d)?(?!\d)""")
    private fun minuteOf(raw: String): Int? = CLOCK.find(raw)?.let { it.groupValues[1].toInt() * 60 + it.groupValues[2].toInt() }
    private val OWN_WORDS = Regex("""\b(?:self|own|transfer|trf|a/?c|acct|account)\b|[xX*#]{2,}\d{3,4}""", RegexOption.IGNORE_CASE)
    private fun norm(s: String?) = (s ?: "").lowercase().filter { it.isLetterOrDigit() }
    // A move between two of your own accounts names no third party: the payee and the sender are blank, say "self" or
    // an account, or are the same name (your own name on both sides).
    internal fun couldBeOwnMove(d: Row, c: Row): Boolean {
        fun own(r: Row) = r.counterparty.isNullOrBlank() || OWN_WORDS.containsMatchIn(r.counterparty)
        return (own(d) && own(c)) || (norm(d.counterparty).length >= 3 && norm(d.counterparty) == norm(c.counterparty)) || sameFullName(d.counterparty, c.counterparty)
    }
    private val TITLES = setOf("mr", "mrs", "ms", "miss", "dr", "shri", "smt", "sri")
    // One person as two banks write them: "ASHA KULKARNI", "MRS ASHA R KULKARNI", "KULKARNI ASHA R -SBI". Every whole word of the
    // shorter name (at least two) is in the other one; a bank may cut the last letters of a long name.
    private fun sameFullName(a: String?, b: String?): Boolean {
        fun words(n: String?) = n.orEmpty().replace(Regex("""\s+-\s*[A-Za-z]+\s*$"""), "").lowercase().split(Regex("[^\\p{L}]+")).filter { it.length > 1 && it !in TITLES }
        val x = words(a); val y = words(b)
        val (few, many) = if (x.size <= y.size) x to y else y to x
        return few.size >= 2 && few.all { w -> many.any { it == w || (minOf(it.length, w.length) >= 4 && (it.startsWith(w) || w.startsWith(it))) } }
    }

    // One payment told twice by your own bank: the ATM's message and the account's ("withdrawn at SBI ATM" from SBIATM and
    // "debited ... towards ATM WDL" from SBIINB), or the debit card's ("Debit Card XX3308 was used for Rs.450 at APOLLO")
    // and the account's ("Rs.450 debited from A/c XX5997 for POS txn at APOLLO"). Same account, day and amount, the
    // same shop (or both cash), told by two different senders or in two different shapes (card and account), and never
    // two different references. The account's own message stays. Two real payments of the same amount come from one
    // sender in one shape, or carry their own references, so they both stay.
    private val CARD_SHAPE = Regex("""\bdebit\s*card\b|\bcard\b[^.]{0,30}\b(?:was |is )?used\b|\batm\b[^.]{0,20}\bwithdrawn\b|\bwithdrawn\s+at\b""", RegexOption.IGNORE_CASE)
    // Spending from a wallet (PhonePe, Paytm, Amazon Pay balance...) is left out of spending, because the money was
    // counted when it was loaded from your bank. When no load into that wallet, and no payment from your bank to it,
    // shows up in the 90 days before, the money came from somewhere Zelu never saw, so the spend counts after all.
    private val WALLET_BRANDS = listOf("phonepe", "paytm", "amazon pay", "amazonpay", "mobikwik", "freecharge", "jio money", "airtel money",
        "google pay", "gpay", "ola money", "payzapp", "pluxee", "sodexo")
    fun walletSpends(rows: List<Row>): List<Row> {
        fun brandOf(r: Row): String? { val t = (r.raw + " " + (r.counterparty ?: "")).lowercase(); return WALLET_BRANDS.firstOrNull { t.contains(it) }?.replace(" ", "") }
        val feeds = rows.filter { it.direction == Dir.DEBIT && it.kind != Kind.IGNORE }.mapNotNull { r -> brandOf(r)?.let { it to r.date } }
        return rows.map { r ->
            if (r.kind != Kind.IGNORE || r.category != "Wallet" || r.direction != Dir.DEBIT) return@map r
            val b = brandOf(r) ?: return@map r
            val from = Dates.shiftDays(r.date, -90)
            if (feeds.any { (fb, d) -> fb == b && d in from..r.date }) r
            else {
                val cp = r.counterparty?.replace(Regex("(?i)\\s+(?:from|via|using)\\b.*$"), "")?.trim()
                val cat = Classifier.CATEGORIES.entries.firstOrNull { (_, keys) -> val n = " " + (cp ?: "").lowercase() + " "; keys.any { n.contains(" $it ") } }?.key ?: "Unknown"
                r.copy(kind = Kind.EXPENSE, category = cat, counterparty = cp)
            }
        }
    }

    private const val TOLD_AGAIN_MS = 10 * 60_000L
    private val UPI_WORD = Regex("""\bupi\b""", RegexOption.IGNORE_CASE)
    // "Sent Rs.500 From HDFC Bank" and "Rs.500 debited from a/c": how a message starts, without its figures. Two payments of the
    // same kind start with the same words.
    internal fun opening(raw: String): String = raw.lowercase().filter { it in 'a'..'z' }.take(12)
    // "WWW GREENSOCIETY COM" and "greensociety.payu" are one shop; a name missing on one side says nothing.
    private fun sameShopAs(a: String?, b: String?): Boolean {
        val x = norm(webName(a.orEmpty()) ?: a); val y = norm(webName(b.orEmpty()) ?: b)
        return minOf(x.length, y.length) >= 4 && (x.contains(y) || y.contains(x))
    }
    /** Whether [a] and [b], of one account and amount, are one payment told twice in different words, at most one of them with a reference. */
    private fun toldAgain(a: Row, b: Row, otherSender: Boolean): Boolean {
        if (!a.ref.isNullOrBlank() && !b.ref.isNullOrBlank()) return false
        if (a.ms <= 0 || b.ms <= 0 || kotlin.math.abs(a.ms - b.ms) > TOLD_AGAIN_MS || opening(a.raw) == opening(b.raw)) return false
        return if (a.counterparty.isNullOrBlank() || b.counterparty.isNullOrBlank()) otherSender else sameShopAs(a.counterparty, b.counterparty)
    }

    // "Amt Deducted! Rs.61390 from your HDFC Bank A/c XX4321 for IMPS txn via HDFC Bank Online Banking": the bank's site saying it took
    // the transfer; the transfer's own message ("IMPS INR 61,390.00 sent from HDFC Bank A/c XX4321 ... Ref-6001...") follows.
    private val TAKEN_ONLINE = Regex("""\bdeducted!.{0,90}\bfor\s+(IMPS|NEFT|RTGS|money transfer)\b.{0,40}\bvia\b""", RegexOption.IGNORE_CASE)
    private val BANK_MOVE = Regex("""\b(IMPS|NEFT|RTGS)\b""", RegexOption.IGNORE_CASE)
    private fun transferEchoes(debits: List<Row>, drop: MutableSet<String>) {
        for ((_, g) in debits.groupBy { it.account + "|" + it.paise }) {
            if (g.size < 2) continue
            // One message's reference stands inside the other ("Info: IMPS-600112345678-ASHA KULKARNI-..."): the one with a name stays.
            for (a in g) if (a.id !in drop && !a.ref.isNullOrBlank() && a.ref.length >= 9) for (b in g) {
                if (b.id == a.id || b.id in drop || a.id in drop || !b.ref.isNullOrBlank() || !nearDay(a.date, b.date)) continue
                if (LONG_NUMBER.findAll(b.raw).any { it.value == a.ref }) drop.add(if (a.counterparty.isNullOrBlank() && !b.counterparty.isNullOrBlank()) a.id else b.id)
            }
            val answered = HashSet<String>()
            for (t in g) {
                if (t.id in drop || t.ms <= 0) continue
                val how = TAKEN_ONLINE.find(t.raw)?.groupValues?.get(1)?.uppercase() ?: continue
                val own = g.filter { it.id != t.id && it.id !in drop && it.id !in answered && it.ms > 0 && it.ms - t.ms in -2 * 60_000L..TOLD_AGAIN_MS && !TAKEN_ONLINE.containsMatchIn(it.raw) &&
                    BANK_MOVE.find(it.raw)?.groupValues?.get(1)?.uppercase().let { h -> h != null && (h == how || how == "MONEY TRANSFER") } }.minByOrNull { kotlin.math.abs(it.ms - t.ms) } ?: continue
                answered.add(own.id); drop.add(t.id)
            }
        }
    }

    fun dedupEchoes(rows: List<Row>): List<Row> {
        val drop = HashSet<String>()
        transferEchoes(rows.filter { it.direction == Dir.DEBIT && it.account.isNotBlank() && !it.account.contains(" CC ") && (it.kind == Kind.EXPENSE || it.kind == Kind.TRANSFER) }, drop)
        val debits = rows.filter { it.direction == Dir.DEBIT && it.account.isNotBlank() && !it.account.contains(" CC ") && it.kind == Kind.EXPENSE }
        // Grouped by the account's last digits: a UPI app names the account only by its number ("Paid from State Bank of
        // India XX1234"), the bank's own message by bank and number ("SBI 1234").
        fun tail(a: String) = a.filter { it.isDigit() }.takeLast(4).ifEmpty { a }
        // A day apart is allowed: an app's message often has no date of its own and is dated by when it arrived.
        for ((_, g) in debits.groupBy { tail(it.account) + "|" + Math.round(it.amount * 100) }) {
            if (g.size < 2) continue
            for (i in g.indices) for (j in i + 1 until g.size) {
                val a = g[i]; val b = g[j]
                if (a.id in drop || b.id in drop) continue
                if (!nearDay(a.date, b.date)) continue
                if (!a.ref.isNullOrBlank() && !b.ref.isNullOrBlank() && a.ref != b.ref) continue
                val sameShop = norm(a.counterparty).isNotEmpty() && norm(a.counterparty) == norm(b.counterparty)
                val otherSender = Parser.senderCore(a.source).uppercase() != Parser.senderCore(b.source).uppercase()
                // Told again in other words within minutes, and only one of the two has a reference: one payment. The one with it stays.
                if (toldAgain(a, b, otherSender)) { drop.add(if (a.ref.isNullOrBlank()) a.id else b.id); continue }
                if (!sameShop) continue
                val otherShape = CARD_SHAPE.containsMatchIn(a.raw) != CARD_SHAPE.containsMatchIn(b.raw)
                if (!otherSender && !otherShape) continue
                // Keep the account's own message (not the card's or the ATM's).
                drop.add(if (CARD_SHAPE.containsMatchIn(a.raw) && !CARD_SHAPE.containsMatchIn(b.raw)) a.id else b.id)
            }
        }
        // A card used by UPI is told by the bank, with its reference, and by the UPI app, often without one and by the shop's own
        // name where the bank has only its address: within minutes, for the same card and sum, one spend. Each of the bank's
        // messages answers for one of the app's, so two teas at one stall stay two.
        val byCard = rows.filter { it.direction == Dir.DEBIT && it.account.contains("CC ") && it.kind == Kind.EXPENSE && it.ms > 0 }
        for ((_, g) in byCard.groupBy { tail(it.account) + "|" + Math.round(it.amount * 100) }) {
            val fromApp = g.filter { it.ref.isNullOrBlank() && !isBankSender(it.source) }; if (fromApp.isEmpty()) continue
            val fromBank = g.filter { !it.ref.isNullOrBlank() && isBankSender(it.source) && UPI_WORD.containsMatchIn(it.raw) }.toMutableList()
            for (a in fromApp) fromBank.filter { kotlin.math.abs(it.ms - a.ms) <= TOLD_AGAIN_MS }.minByOrNull { kotlin.math.abs(it.ms - a.ms) }?.let { fromBank.remove(it); drop.add(a.id) }
        }
        // The same income told by the bank and by someone else ("your December salary of Rs.85,000 is credited to HDFC Bank
        // a/c ending 5997" from the payroll app): one salary, so the bank's own message is kept.
        val credits = rows.filter { it.direction == Dir.CREDIT && it.kind == Kind.INCOME && it.account.isNotBlank() && it.id !in drop }
        for ((_, g) in credits.groupBy { tail(it.account) + "|" + Math.round(it.amount * 100) }) {
            if (g.size < 2) continue
            val fromBank = g.filter { isBankSender(it.source) }
            val others = g.filter { !isBankSender(it.source) }
            for (o in others) {
                val b = fromBank.firstOrNull { it.id !in drop && nearDay(it.date, o.date) } ?: continue
                if (!b.ref.isNullOrBlank() && !o.ref.isNullOrBlank() && b.ref != o.ref) continue
                drop.add(o.id)
            }
        }
        return if (drop.isEmpty()) rows else rows.filter { it.id !in drop }
    }

    private fun isBankSender(source: String): Boolean {
        return Parser.bankOfSender(source) != null
    }

    // A card bill paid from your bank (directly, or through CRED) shows twice: as the bank's debit and as the card's
    // "payment received". Both are transfers, so totals are right; this finds the card's copy, to leave it off Recent.
    fun linkedCardPayments(rows: List<Row>): Set<String> {
        val debits = rows.filter { it.direction == Dir.DEBIT && it.kind == Kind.TRANSFER && it.category == "Card bill" && it.account.isNotBlank() }
        val credits = rows.filter { it.direction == Dir.CREDIT && it.kind == Kind.TRANSFER && it.category == "Card bill" && it.account.isNotBlank() }
        val used = HashSet<String>()
        val out = HashSet<String>()
        for (d in debits) {
            val c = credits.firstOrNull { it.id !in used && kotlin.math.abs(it.amount - d.amount) < 0.5 && within3(it.date, d.date) && it.account != d.account } ?: continue
            used.add(c.id); out.add(c.id)
        }
        return out
    }

    // A card bill paid by UPI often leaves the bank under the app's or its bank's name ("To Axis Bank", "To cred.club"), which says
    // nothing of a card. The card's own "payment received" for the same sum, soon after, does: that debit settles the bill and
    // is not spending. Half an hour for any payee without a category; the card may take the day to say so when the payee is a bank or a payment app.
    // One debit for each "received"; a payment you filed yourself is left alone.
    private const val BILL_SOON_MS = 45 * 60_000L
    private const val BILL_DAY_MS = 24 * 3600_000L
    private val PAY_APP = Regex("""\b(?:cred|mobikwik|paytm|phonepe|google\s*pay|amazon\s*pay|freecharge|bharat\s*(?:connect|bill\s*pay(?:ment)?)|billdesk|bbps|cheq|payzapp|(?:[a-z]+\s+)?bank(?:\s+(?:ltd|limited))?|axis|sbi\s*cards?|credit\s*card)\b""", RegexOption.IGNORE_CASE)
    fun cardBillsByReceipt(rows: List<Row>, userSet: Set<String> = emptySet()): List<Row> {
        val receipts = rows.filter { it.direction == Dir.CREDIT && it.kind == Kind.TRANSFER && it.category == "Card bill" && it.ms > 0 && it.account.contains("CC") }.sortedBy { it.ms }
        if (receipts.isEmpty()) return rows
        val debits = rows.filter { it.direction == Dir.DEBIT && it.account.isNotBlank() && !it.account.contains("CC") && it.ms > 0 }.groupBy { it.paise }
        val used = HashSet<String>(); val bill = HashSet<String>()
        val told = ArrayList<Row>()
        for (c in receipts) {
            // The card can say "received" twice for one payment, in other words each time; two equal payments come in the same words.
            if (told.any { it.account == c.account && it.paise == c.paise && c.ms - it.ms <= 2 * BILL_DAY_MS && opening(it.raw) != opening(c.raw) }) continue
            told.add(c)
            val near = debits[c.paise].orEmpty().filter { it.id !in used && c.ms - it.ms in -5 * 60_000L..BILL_DAY_MS }
            val known = near.filter { it.kind == Kind.TRANSFER && it.category == "Card bill" }.minByOrNull { kotlin.math.abs(c.ms - it.ms) }
            if (known != null) { used.add(known.id); continue }
            val d = near.filter { it.kind == Kind.EXPENSE && it.id !in userSet && (it.category == "Unknown" || it.category == "Wallet" || (it.category == "Bills" && Classifier.billsInApp(it.counterparty))) &&
                (c.ms - it.ms <= BILL_SOON_MS || it.category == "Wallet" || PAY_APP.containsMatchIn(it.counterparty.orEmpty())) }.minByOrNull { kotlin.math.abs(c.ms - it.ms) } ?: continue
            used.add(d.id); bill.add(d.id)
        }
        return if (bill.isEmpty()) rows else rows.map { if (it.id in bill) it.copy(kind = Kind.TRANSFER, category = "Card bill") else it }
    }

    private fun within3(a: String, b: String): Boolean = (-3..3).any { a == Dates.shiftDays(b, it) }

    // One card bill logged twice (two SMS for the same payment): same card, same amount, same or next day. The
    // first one (newest) is kept.
    fun dropRepeatCardBills(rows: List<Row>): List<Row> {
        val kept = ArrayList<Row>()
        for (r in rows) {
            val isBill = r.kind == Kind.TRANSFER && r.category == "Card bill"
            val repeat = isBill && kept.any { k ->
                k.kind == Kind.TRANSFER && k.category == "Card bill" && k.account == r.account && k.direction == r.direction &&
                    kotlin.math.abs(k.amount - r.amount) < 0.5 && nearDay(k.date, r.date)
            }
            if (!repeat) kept.add(r)
        }
        return kept
    }

    // Same day, or one day apart (a credit can post the next day).
    private fun nearDay(a: String, b: String): Boolean =
        a == b || a == Dates.shiftDays(b, 1) || a == Dates.shiftDays(b, -1)

    // Merge account labels that are the same real account. Each account number is resolved
    // to the bank it appears under MOST often, so a stray signature ("...-SBI" on an IT
    // refund credited to an HDFC account) can't split HDFC 5997 into a phantom SBI 5997.
    // Also folds "CC 6781" into "HDFC CC 6781" and "HDFC 1208" into "HDFC CC 1208".
    // One account written with different tails ("898" and "4898", or "8003" and "4xxx8003" read badly) is one account:
    // same bank, same kind, and at least three trailing digits in common.
    fun mergeTails(rows: List<Row>, apart: Set<String> = emptySet()): List<Row> {
        val digits = Regex("""^\d{2,}$""")
        fun split(s: String): Triple<String, Boolean, String>? {
            if (s.contains("Loan") || s.contains("FASTag")) return null
            val parts = s.trim().split(" ").filter { it.isNotEmpty() }
            val tail = parts.lastOrNull()?.takeIf { digits.matches(it) } ?: return null
            val bank = parts.firstOrNull { !it.equals("CC", true) && it != tail } ?: return null
            return Triple(bank, parts.any { it.equals("CC", true) }, tail)
        }
        val count = HashMap<Triple<String, Boolean, String>, Int>()
        for (r in rows) split(r.account)?.let { count[it] = (count[it] ?: 0) + 1 }
        // "898" and "4898" are one account written short. "1997" and "5997" are two accounts: when both tails have all
        // four digits, three matching digits prove nothing.
        fun same(a: String, b: String) = a == b ||
            (minOf(a.length, b.length) >= 3 && minOf(a.length, b.length) < 4 && a.takeLast(minOf(a.length, b.length)) == b.takeLast(minOf(a.length, b.length)))
        val remap = HashMap<String, String>()
        for ((key, _) in count.entries.groupBy { it.key.first to it.key.second }) {
            val tails = count.filter { it.key.first == key.first && it.key.second == key.second }.map { it.key.third to it.value }
            val used = HashSet<String>()
            for ((t, _) in tails.sortedWith(compareByDescending<Pair<String, Int>> { it.second }.thenByDescending { it.first.length })) {
                if (t in used) continue
                for ((u, _) in tails) if (u != t && u !in used && same(t, u)) {
                    val from = key.first + (if (key.second) " CC " else " ") + u
                    if (from in apart) continue                 // you separated it
                    used.add(u)
                    remap[from] = key.first + (if (key.second) " CC " else " ") + t
                }
                used.add(t)
            }
        }
        return if (remap.isEmpty()) rows else rows.map { r -> remap[r.account]?.let { r.copy(account = it) } ?: r }
    }

    fun canonicalizeAccounts(rows0: List<Row>, apart: Set<String> = emptySet()): List<Row> {
        val rows = mergeTails(rows0, apart)
        val four = Regex("""^\d{4}$""")
        val anyDigits = Regex("""^\d{2,}$""")
        fun parse(s: String): Triple<String, Boolean, String> {
            var bank = ""; var cc = false; var last4 = ""
            val isTail = if (s.contains("Loan")) four else anyDigits
            for (p in s.trim().split(" ").filter { it.isNotEmpty() }) when {
                p.equals("CC", true) -> cc = true
                isTail.matches(p) -> last4 = p
                else -> if (bank.isEmpty()) bank = p
            }
            return Triple(bank, cc, last4)
        }
        // "HDFC DC 4421" is a debit card (its digits are the card, not an account).
        fun isDc(s: String) = s.trim().split(" ").contains("DC")
        // last4 -> (bank -> how many rows name that bank); and whether any row marked it a card.
        val bankCount = HashMap<String, HashMap<String, Int>>()
        val ccForBankLast4 = HashMap<String, Boolean>()
        // A savings account reports "Avl Bal"; a card reports "Avl Lmt". One stray message that says "card" must
        // not turn an account that keeps reporting balances into a credit card.
        val ccRows = HashMap<String, Int>()
        val balRows = HashMap<String, Int>()
        // A card and a savings account can end in the same four digits. Rows on each side are counted, so a real card
        // (it reports a limit, or keeps coming) and a real savings account (it reports a balance, or has many payments)
        // stay two accounts instead of the card swallowing the savings account.
        val plainRows = HashMap<String, Int>()
        val ccLimitRows = HashMap<String, Int>()
        for (r in rows) {
            if (isDc(r.account) || LoanAccounts.isLoan(r.account)) continue
            val (bank, cc, last4) = parse(r.account)
            if (last4.isNotEmpty() && bank.isNotEmpty()) {
                val m = bankCount.getOrPut(last4) { HashMap() }
                m[bank] = (m[bank] ?: 0) + 1
                val k = "$bank|$last4"
                if (cc) {
                    ccRows[k] = (ccRows[k] ?: 0) + 1
                    if (Parser.limitFromTxn(r.raw) != null) ccLimitRows[k] = (ccLimitRows[k] ?: 0) + 1
                } else {
                    plainRows[k] = (plainRows[k] ?: 0) + 1
                    if (Parser.balanceFromTxn(r.raw) != null && Parser.limitFromTxn(r.raw) == null) balRows[k] = (balRows[k] ?: 0) + 1
                }
            }
        }
        val cardAndSavings = ccRows.filter { (k, n) ->
            val plain = plainRows[k] ?: 0
            plain > 0 && ((balRows[k] ?: 0) > 0 || plain >= 3) && ((ccLimitRows[k] ?: 0) > 0 || n >= 2)
        }.keys
        for ((k, n) in ccRows) ccForBankLast4[k] = n > 0 && (balRows[k] ?: 0) < n * 2
        for (k in balRows.keys) if (!ccForBankLast4.containsKey(k)) ccForBankLast4[k] = false
        // Savings accounts per bank (last4 not seen as a card) with their row counts, so a
        // bank-only label like "HDFC" (from loan EMIs) folds into the main HDFC savings a/c.
        val savingsCount = HashMap<String, HashMap<String, Int>>()
        val cardCount = HashMap<String, HashMap<String, Int>>()
        for ((l4, banks) in bankCount) {
            for ((bk, cnt) in banks) {
                if ("$bk|$l4" in cardAndSavings) {
                    cardCount.getOrPut(bk) { HashMap() }[l4] = ccRows["$bk|$l4"] ?: 0
                    savingsCount.getOrPut(bk) { HashMap() }[l4] = plainRows["$bk|$l4"] ?: 0
                } else if (ccForBankLast4["$bk|$l4"] == true) cardCount.getOrPut(bk) { HashMap() }[l4] = cnt
                else savingsCount.getOrPut(bk) { HashMap() }[l4] = cnt
            }
        }
        fun canonical(acct: String): String {
            if (LoanAccounts.isLoan(acct)) return acct   // a loan's own account stays a loan, whatever else ends in its number
            if (acct.endsWith("FASTag")) return acct     // the tag holds its own money: a toll never leaves the savings account
            val (bank0, cc0, last4) = parse(acct)
            if (isDc(acct) && last4.isNotEmpty()) {
                // A debit card belongs to its bank's savings account when that bank has only one. With two or more it stays
                // a card of that bank, and joins when a message names the account (never guessed).
                val only = savingsCount[bank0]?.keys?.singleOrNull()
                return if (only != null) "$bank0 $only" else "$bank0 DC $last4"
            }
            if (last4.isEmpty()) {
                if (bank0.isNotEmpty() && !cc0) {
                    val sav = savingsCount[bank0]?.maxByOrNull { it.value }?.key
                    if (sav != null) return "$bank0 $sav"
                    // No savings for this bank — fold into its main card instead.
                    val card = cardCount[bank0]?.maxByOrNull { it.value }?.key
                    if (card != null) return "$bank0 CC $card"
                }
                return acct
            }
            val bank = bankCount[last4]?.maxByOrNull { it.value }?.key ?: bank0
            if (bank.isEmpty()) return acct
            val anyCC = if ("$bank|$last4" in cardAndSavings) cc0 else ccForBankLast4["$bank|$last4"] ?: cc0
            return (bank + " " + (if (anyCC) "CC " else "") + last4).trim()
        }
        return rows.map { it.copy(account = canonical(it.account)) }
    }

    // Collapse duplicates:
    //  - Billers (e.g. Jio) send two confirmation SMS for one payment: same
    //    date + amount + known merchant + direction.
    //  - Loan EMIs arrive as repeated NACH notices: keep one per month per loan.
    /**
     * One credit reported by two banks: the bank that sent the money (SBI, as the income tax refund banker: "An IT Refund
     * amount of Rs 20990 ... credited to your account XXXXXXXXXX5997") and your own bank ("INR 20,990.00 deposited in HDFC
     * Bank A/c XX5997"). Once the account labels are joined (canonicalizeAccounts puts both on HDFC 5997), two credits
     * of the same amount on one account within a day, from senders of different banks, are one payment: the message from
     * the account's own bank stays. Two credits from the account's own bank are left alone.
     */
    fun dedupCrossBank(rows: List<Row>): List<Row> {
        fun bankOf(acct: String) = acct.trim().split(" ").firstOrNull()?.uppercase().orEmpty()
        fun fromOwnBank(r: Row): Boolean {
            val b = bankOf(r.account)
            return b.length >= 2 && Parser.senderCore(r.source).uppercase().contains(b)
        }
        val drop = HashSet<String>()
        val credits = rows.filter { it.direction == Dir.CREDIT && it.account.isNotBlank() && it.source.isNotBlank() }
        for ((_, group) in credits.groupBy { it.account + "|" + Math.round(it.amount * 100) }) {
            if (group.size < 2) continue
            val own = group.filter { fromOwnBank(it) }
            for (other in group) {
                if (fromOwnBank(other) || other.id in drop) continue
                val match = own.any { o ->
                    if (o.ms > 0 && other.ms > 0) kotlin.math.abs(o.ms - other.ms) <= ECHO_WINDOW_MS else nearDay(o.date, other.date)
                }
                if (match) drop.add(other.id)
            }
        }
        return if (drop.isEmpty()) rows else rows.filter { it.id !in drop }
    }

    private val UNITS_NOTE = Regex("""\bunits?\b.{0,80}\bcredited\s+with\s+NAV\b""", RegexOption.IGNORE_CASE)
    fun dedupBillers(rows: List<Row>): List<Row> {
        // A brand's repeat confirmation is the same payment only when nothing tells them apart: two different references,
        // or two different accounts or cards, are two payments (three Rapido rides of Rs.20, two Amazon items on two cards).
        val seenBrand = HashMap<String, MutableList<Row>>()
        fun conflict(a: String?, b: String?) = !a.isNullOrBlank() && !b.isNullOrBlank() && a != b
        // Without a reference Zelu could read, two messages still differ when each carries its own long number
        // ("UPI:636200000013" and "UPI:636200000014") or its own time of day (10:15 and 20:40).
        fun numbers(r: Row) = LONG_NUMBER.findAll(r.raw).map { it.value }.toSet()
        fun distinct(a: Row, b: Row): Boolean {
            if (conflict(a.ref, b.ref) || conflict(a.account, b.account)) return true
            val na = numbers(a); val nb = numbers(b)
            if (na.isNotEmpty() && nb.isNotEmpty() && na.intersect(nb).isEmpty()) return true
            // The limit or balance left after each: a message sent twice shows the same figure, a second purchase a lower one.
            fun left(r: Row) = Parser.limitFromTxn(r.raw) ?: Parser.balanceFromTxn(r.raw)
            val la = left(a); val lb = left(b)
            if (la != null && lb != null && kotlin.math.abs(la - lb) > 0.5) return true
            val ta = minuteOf(a.raw); val tb = minuteOf(b.raw)
            return ta != null && tb != null && kotlin.math.abs(ta - tb) > 10
        }
        // EMIs: the bank's debit and the lender's "payment received" note (no account) for one installment are one. Two
        // loans with the same EMI are two: debits from an account are told apart by the loan they name.
        val emis = rows.filter { it.category == "EMI" }
        val emiKeep = HashSet<String>()
        for ((_, g) in emis.groupBy { "${it.date.take(7)}|${it.amount}" }) {
            val withAcct = g.filter { it.account.isNotBlank() }
            if (withAcct.isEmpty()) { emiKeep.add(g.first().id); continue }
            // The same loan's notice and debit come a few days apart; the same amount ten days later is another loan.
            for ((_, same) in withAcct.groupBy { it.account + "|" + norm(it.counterparty) }) {
                val kept = ArrayList<Row>()
                for (r in same) if (kept.none { within3(it.date, r.date) && !distinct(it, r) }) kept.add(r)
                kept.forEach { emiKeep.add(it.id) }
            }
        }
        // The shop's own receipt ("Your payment of Rs.599 for Airtel ... Txn ID 7788...") names no account and carries the shop's
        // number, not the bank's: with your bank's debit for that shop, day and amount it is one payment. One receipt for each debit.
        val receiptEcho = HashSet<String>()
        for ((_, g) in rows.filter { it.direction == Dir.DEBIT && it.counterparty in Parser.CANON_NAMES }.groupBy { "${it.date}|${it.paise}|${it.counterparty}" }) {
            val receipts = g.filter { it.account.isBlank() && it.ref.isNullOrBlank() && !isBankSender(it.source) }
            receipts.take(g.count { it.account.isNotBlank() }).forEach { receiptEcho.add(it.id) }
        }
        // Your bank's transfer to NPS, and NPS's own "PRAN XX1234: Units for Voluntary contribution of Rs.18,350.00 credited with NAV of
        // 04/11/26" once the units are priced, up to a week later: one contribution. The bank's message stays; one note for each transfer.
        val unitNotes = rows.filter { it.direction == Dir.DEBIT && it.account.isBlank() && UNITS_NOTE.containsMatchIn(it.raw) }.sortedBy { it.date }
        if (unitNotes.isNotEmpty()) {
            val sent = rows.filter { it.direction == Dir.DEBIT && it.counterparty == "NPS" && isBankSender(it.source) && !UNITS_NOTE.containsMatchIn(it.raw) }
                .sortedBy { it.date }.distinctBy { it.date + "|" + it.paise }.toMutableList()
            for (n in unitNotes) sent.firstOrNull { it.paise == n.paise && it.date <= n.date && it.date >= Dates.shiftDays(n.date, -7) }?.let { sent.remove(it); receiptEcho.add(n.id) }
        }
        // A biller's own "payment received" note (no account) is the same payment as your bank's debit of that
        // amount within three days. Keep the bank's row, which has the account.
        val bankDebits = rows.filter { it.direction == Dir.DEBIT && it.account.isNotBlank() }
        val billerEcho = rows.filter { r ->
            r.direction == Dir.DEBIT && r.account.isBlank() && Parser.isBillerSender(r.source.uppercase()) &&
                bankDebits.any { b -> kotlin.math.abs(b.amount - r.amount) < 0.5 && within3(b.date, r.date) }
        }.map { it.id }.toHashSet()
        return rows.filter { r ->
            val cp = r.counterparty
            when {
                r.id in billerEcho || r.id in receiptEcho -> false
                r.category == "EMI" -> r.id in emiKeep
                cp != null && Parser.CANON_NAMES.contains(cp) -> {
                    val list = seenBrand.getOrPut("${r.date}|${r.amount}|$cp|${r.direction}") { ArrayList() }
                    val repeat = list.any { k -> !distinct(k, r) }
                    if (!repeat) list.add(r)
                    !repeat
                }
                else -> true
            }
        }
    }

    // A bill counts as paid when a payment clearly matches it: money left the same bank between 10 days before and
    // 3 days after the due date, for the same amount (a card bill: anything from its minimum due up to the full amount).
    // Returns the matching payment, or null. A bill with no bank named is never matched, to avoid guessing.
    fun paidBy(bill: Reminder, rows: List<Row>): Row? {
        val bank = bill.account.trim().substringBefore(' ').uppercase()
        if (bank.isEmpty()) return null
        val from = Dates.shiftDays(bill.dueDate, -10)
        val to = Dates.shiftDays(bill.dueDate, 3)
        val card = isCardBill(bill)
        fun amountFits(a: Double) = kotlin.math.abs(a - bill.amount) <= maxOf(1.0, bill.amount * 0.01) ||
            (bill.minAmount != null && a >= bill.minAmount - 1.0 && a <= bill.amount + 1.0)
        return rows.filter { r ->
            r.direction == Dir.DEBIT && (r.kind == Kind.EXPENSE || r.kind == Kind.TRANSFER) && r.date in from..to &&
                r.account.trim().substringBefore(' ').uppercase() == bank && amountFits(r.amount) &&
                // A card bill is paid only by a card-bill payment from another account: groceries from the same bank, or
                // a spend on the card itself, used to tick a ₹14,200 bill off because they were above its minimum.
                (if (card) r.kind == Kind.TRANSFER && r.category == "Card bill" && r.account != bill.account && !paysAnotherCard(bill, r, rows) else payeeFits(bill, r))
        }.minByOrNull { kotlin.math.abs(Dates.daysBetween(bill.dueDate, it.date)) }
    }

    fun isCardBill(bill: Reminder): Boolean = bill.minAmount != null || bill.account.contains(" CC ") || bill.account.startsWith("CC ") ||
        bill.account.endsWith(" CC") || (bill.counterparty ?: "").contains("card", ignoreCase = true)

    // When both the bill and the payment name who is paid, the names have to agree ("Airtel" and "AIRTEL PREPAID").
    // A payment with no name, or a bill with none, is judged on the amount alone.
    fun payeeFits(bill: Reminder, r: Row): Boolean {
        val a = norm(bill.counterparty); val b = norm(r.counterparty)
        if (a.length < 3 || b.length < 3) return true
        return a.contains(b) || b.contains(a) || a.take(4) == b.take(4)
    }

    /** True when [d] looks like the payment of [bill]: the amount (a card bill: a card-bill payment from its minimum up) and who was paid. */
    fun paysBill(bill: Reminder, d: Row): Boolean {
        if (d.direction != Dir.DEBIT) return false
        if (isCardBill(bill)) return d.kind == Kind.TRANSFER && d.category == "Card bill" &&
            d.amount >= (bill.minAmount ?: bill.amount) - 1.0 && d.amount <= bill.amount + 1.0
        if (kotlin.math.abs(d.amount - bill.amount) >= 1.0) return false
        val a = norm(bill.counterparty); val b = norm(d.counterparty)
        return a.length >= 3 && b.length >= 3 && (a.contains(b) || b.contains(a) || a.take(4) == b.take(4))
    }
}
