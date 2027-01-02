package com.koolicream.zelu

/** A loan's own account ("UNION Loan 0455"), told apart from your savings, and its half of an EMI joined to the bank's half. */
internal object LoanAccounts {
    private val LABEL = Regex("""^(.+) Loan (\d{3,4})$""")
    private val LOAN_DEBITED = Regex("""\bloan\s*a(?:/c|cc?t?|ccount)(?:\s*no\.?)?\s*:?\s*[*xX#\d]{3,}\s*(?:is\s+|has\s+been\s+|was\s+)?debited\b""", RegexOption.IGNORE_CASE)
    // "Interest of Rs.23990 debited to your Loan A/c *0455", "Rs.23990 debited to Loan Account XX0455 towards interest charged".
    private val LOAN_INTEREST = Regex("""\b(?:interest|int\.?)\b.{0,60}\bdebited\s+(?:to|in|from)\s+(?:your\s+)?(?:\w+\s+)?loan\b|\bdebited\s+(?:to|in)\s+(?:your\s+)?(?:\w+\s+)?loan\b.{0,60}\binterest\b""", RegexOption.IGNORE_CASE)
    // "INT Avl Bal": the words after "by" in a message that names no payee.
    private val NO_NAME = Regex("""^(?:int|interest|branch|transfer)\b""", RegexOption.IGNORE_CASE)
    private val EMI_WORDS = Regex("""\b(?:emis?|instal+ments?|repayment)\b""", RegexOption.IGNORE_CASE)
    private val CAME_BACK = Regex("""\b(?:return(?:ed)?|revers(?:al|ed)|bounced?|rejected|unpaid|rtn)\b""", RegexOption.IGNORE_CASE)
    private const val DAYS = 3
    private const val POSTED = 10    // a lender may note the EMI some days after your bank paid it

    fun isLoan(key: String): Boolean = LABEL.matches(key)

    /** The loans these payments and notices name. */
    fun named(rows: Collection<Row>, notices: Collection<String> = emptyList()): Set<String> =
        (rows.asSequence().flatMap { sequenceOf(it.account, it.counterparty ?: "") } + notices.asSequence()).filter { LABEL.matches(it) }.toSet()

    /** The loan a label without the word names ("UNION 0455" when "UNION Loan 0455" is known), or null. */
    fun loanOf(key: String, loans: Collection<String>): String? {
        if (AccountBook.guessType(key) != "savings") return null
        val bank = AccountBook.bankOf(key) ?: return null
        val number = AccountBook.numberOf(key)?.takeIf { it.length >= 3 } ?: return null
        return loans.firstOrNull { l -> AccountBook.bankOf(l).equals(bank, ignoreCase = true) && AccountBook.numberOf(l)!!.let { number.endsWith(it) || it.endsWith(number) } }
    }

    /**
     * Some messages about a loan leave the word out ("A/c *0455 Credited"), and rows saved by an older version may carry that
     * label. The loan's number is the loan's wherever it stands, unless that account pays people, which no loan does.
     * Money that reached the loan is your EMI, never income; interest the bank adds to it isn't money you spent.
     */
    fun label(rows0: List<Row>, notices: Collection<String>, userSet: Set<String>): List<Row> {
        // A lender's "payment received" is your EMI told again by the one who got it, never money of yours that came in.
        val rows = rows0.map { r -> if (r.direction == Dir.CREDIT && r.kind == Kind.INCOME && r.id !in userSet && AccountBook.numberOf(r.account) == null && RECEIPT.containsMatchIn(r.raw))
            r.copy(direction = Dir.DEBIT, kind = Kind.EXPENSE, category = "EMI") else r }
        val loans = named(rows, notices)
        if (loans.isEmpty()) return rows
        val to = rows.asSequence().map { it.account }.distinct().mapNotNull { k -> loanOf(k, loans)?.let { k to it } }.toMap()
            .filterKeys { k -> rows.none { it.account == k && it.direction == Dir.DEBIT && !it.counterparty.isNullOrBlank() && !LABEL.matches(it.counterparty) && !NO_NAME.containsMatchIn(it.counterparty) } }
        return rows.map { r ->
            // "Loan A/c *0455 Debited by INT": interest or a charge the bank adds to the loan. You owe more, but paid nothing.
            val own = r.counterparty?.takeIf { LABEL.matches(it) && r.direction == Dir.DEBIT && (LOAN_DEBITED.containsMatchIn(r.raw) && !EMI_WORDS.containsMatchIn(r.raw) || LOAN_INTEREST.containsMatchIn(r.raw)) }
            if (own != null) return@map if (r.id in userSet) r.copy(account = own) else r.copy(account = own, kind = Kind.IGNORE, category = "Bank charges")
            val loan = to[r.account] ?: return@map r
            when {
                LABEL.matches(r.counterparty ?: "") || r.id in userSet -> r.copy(account = loan)
                r.direction == Dir.CREDIT -> r.copy(account = loan, direction = Dir.DEBIT, counterparty = loan, kind = Kind.EXPENSE, category = "EMI")
                else -> r.copy(account = loan, counterparty = loan, kind = Kind.IGNORE, category = "Bank charges")
            }
        }
    }

    /**
     * One EMI is told twice: "debited from HDFC" by the bank that paid, and "Loan A/c credited" by the loan's bank. The paying
     * bank's row stays, since the money left from there, under the loan's name; the loan's own row goes.
     * [kept]: loans you typed details for, which keep the name you know them by.
     */
    fun joinHalves(rows: List<Row>, userSet: Set<String>, kept: Set<String> = emptySet()): List<Row> = oneEach(halves(rows, userSet, kept))

    private fun halves(rows: List<Row>, userSet: Set<String>, kept: Set<String>): List<Row> {
        val received = rows.filter { (isLoan(it.account) || toldByLender(it)) && it.direction == Dir.DEBIT && it.kind == Kind.EXPENSE && it.category == "EMI" }
        if (received.isEmpty()) return rows
        val paid = rows.filter { !isLoan(it.account) && !toldByLender(it) && it.account.isNotBlank() && it.direction == Dir.DEBIT && (it.category in MAYBE_EMI || it.kind == Kind.TRANSFER) }.groupBy { it.paise }
        val drop = HashSet<String>(); val loanFor = HashMap<String, Row>()
        for (r in received.sortedBy { it.date }) {
            val d = paid[r.paise].orEmpty().filter { d -> d.id !in loanFor && fits(d, r) && !(LABEL.matches(d.counterparty ?: "") && d.counterparty != r.counterparty) }
                .minWithOrNull(compareBy<Row> { if (it.category == "EMI") 0 else 1 }.thenBy { kotlin.math.abs(Dates.daysBetween(it.date, r.date)) }) ?: continue
            drop += r.id; loanFor[d.id] = r
        }
        if (drop.isEmpty()) return rows
        // The lender's name on the paying bank's side means that loan in the other months too, also in one the loan's bank said nothing.
        val names = rows.filter { it.id in loanFor }.filter { it.category == "EMI" && !it.counterparty.isNullOrBlank() && !LABEL.matches(it.counterparty) }
            .groupBy({ it.account to it.counterparty!! }, { loanFor.getValue(it.id) })
            .filterValues { v -> v.map { it.counterparty }.distinct().size == 1 }.mapValues { it.value.first() }
        return rows.filter { it.id !in drop }.map { d ->
            val r = loanFor[d.id] ?: names[d.account to d.counterparty.orEmpty()]?.takeIf { l -> d.category == "EMI" && d.direction == Dir.DEBIT && kotlin.math.abs(d.paise - l.paise) <= l.paise * 15 / 100 }
            if (r == null || d.id in userSet) return@map d
            val name = d.counterparty.orEmpty()
            d.copy(counterparty = if (name.isNotBlank() && (name in kept || yours(d))) name else r.counterparty, kind = Kind.EXPENSE, category = "EMI")
        }
    }

    /** The loan's bank telling of an EMI, with no account of yours: "EMI of Rs.31200 has been debited for your Loan A/c XX0455". */
    private fun toldByLender(r: Row): Boolean = LABEL.matches(r.counterparty ?: "") && r.account.isNotBlank() && AccountBook.numberOf(r.account) == null && AccountBook.bankOf(r.account) == AccountBook.bankOf(r.counterparty!!)

    // What a lender writes once it has your money: "Your payment of Loan EMI … has been received", "Received Rs.7450 towards EMI of your Loan A/c",
    // "Thank you for your payment towards your loan account", and "Your Loan A/c *0455 Credited for Rs:31200".
    private val RECEIPT = Regex("""(?=.*\b(?:emi|loan|instal+ments?)\b)(?=.*\b(?:received|receipt|thank\s*you|thanks)\b)""", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL))
    private val LOAN_CREDITED = Regex("""\bloan\s*a(?:/c|cc?t?|ccount)(?:\s*no\.?)?\s*:?\s*[*xX#\d]{3,}\s*(?:is\s+|has\s+been\s+|was\s+)?credited\b""", RegexOption.IGNORE_CASE)
    private val NO_LENDER = Regex("""^(?:(?:loan\s+)?(?:emi\s+)?payment|loan(?:\s+emi)?|emi|instal+ment|autopay|auto[- ]?debit|nach|ach|your|the|customer|loan\s+account.*)$""", RegexOption.IGNORE_CASE)
    private const val SPAN = 3
    private val SENT = Regex("""^\s*(?:sent|you(?:'ve| have)?\s+(?:sent|paid))\b|\b(?:upi|vpa|imps|neft|rtgs)\b""", RegexOption.IGNORE_CASE)
    private val TAKEN = Regex("""\b(?:ach|nach|ecs|umrn|e-?mandate|auto[- ]?debit)\b""", RegexOption.IGNORE_CASE)
    /** True for money you sent, false for money a mandate took, null when the message doesn't say. */
    private fun sentOrTaken(r: Row): Boolean? = if (TAKEN.containsMatchIn(r.raw)) false else if (SENT.containsMatchIn(r.raw)) true else null

    /** Told by the lender (or anyone but the bank the money left), so it is never a payment of its own. */
    private fun fromLender(r: Row): Boolean = r.account.isBlank() || isLoan(r.account) || AccountBook.numberOf(r.account) == null || LOAN_CREDITED.containsMatchIn(r.raw) || RECEIPT.containsMatchIn(r.raw) ||
        (LABEL.matches(r.counterparty ?: "") && AccountBook.numberOf(r.account) == AccountBook.numberOf(r.counterparty!!)) || Parser.bankOfSender(r.source) == null
    private fun bankOfLender(n: String): String? = AccountBook.bankOf(n)?.takeIf { LABEL.matches(n) } ?: Parser.bankNamed(n)
    private fun lenderIn(r: Row): String? = r.counterparty?.trim()?.takeIf { it.isNotEmpty() && !NO_LENDER.matches(it) }

    /** Two names for one lender, or a name that says nothing: only "Union Loan 0455" beside "Asha Finance" are surely two. */
    private fun oneLender(a: Row, b: Row): Boolean {
        val x = lenderIn(a) ?: return true; val y = lenderIn(b) ?: return true
        if (x.equals(y, true) || sameCompany(x, y)) return true
        // A name you gave says nothing of who lent it.
        if (yours(a) && !LABEL.matches(x) || yours(b) && !LABEL.matches(y)) return true
        if (LABEL.matches(x) && LABEL.matches(y)) return false
        val p = bankOfLender(x); val q = bankOfLender(y)
        return if (p != null || q != null) p.equals(q, true) || q == null && y.startsWith("$p ", true) || p == null && x.startsWith("$q ", true) else fromLender(a) != fromLender(b)
    }

    /**
     * One loan has one EMI of an amount within a few days, whatever the wording: your bank may tell of it twice ("ACH D- …" and
     * "deducted towards … UMRN"), the loan's account says "credited" and the lender says thank you. Only debits your bank tells of
     * in the same words, each with its own number, are payments of their own. An EMI that came back ("ACH D- … RETURN") was never paid.
     */
    fun oneEach(rows: List<Row>): List<Row> {
        val emis = rows.filter { it.category == "EMI" && it.direction == Dir.DEBIT && it.kind == Kind.EXPENSE && it.source != "manual" && it.account != "manual" }.groupBy { it.paise }
        if (emis.isEmpty()) return rows
        val drop = HashSet<String>(); val undone = HashSet<String>(); val moved = HashSet<String>(); val renamed = HashMap<String, String>()
        fun near(a: Row, b: Row, days: Int) = kotlin.math.abs(Dates.daysBetween(a.date, b.date)) <= days
        // A payment you sent yourself is never the autopay told again.
        fun oneWay(a: Row, b: Row): Boolean { val x = sentOrTaken(a); val y = sentOrTaken(b); return x == null || y == null || x == y }
        fun other(a: Row, b: Row) = Reconcile.opening(a.raw) != Reconcile.opening(b.raw) || Parser.senderCore(a.source) != Parser.senderCore(b.source)
        for ((_, l) in emis) {
            if (l.size < 2) continue
            val kept = ArrayList<Row>(); val told = HashMap<String, MutableList<Row>>()
            fun join(k: Row, r: Row) { drop += r.id; told.getOrPut(k.id) { ArrayList() } += r; if (lenderIn(k) == null && k.id !in renamed) lenderIn(r)?.let { renamed[k.id] = it } }
            for (r in l.filter { !fromLender(it) }.sortedWith(compareBy<Row> { it.date }.thenBy { it.ms })) {
                val same = kept.firstOrNull { k -> near(k, r, SPAN) && k.account == r.account && oneLender(k, r) && oneWay(k, r) && other(k, r) && told[k.id].orEmpty().all { t -> other(t, r) } }
                // The money went to an account at the loan's own bank first, and the EMI left from there.
                val through = if (same != null) null else kept.firstOrNull { k -> near(k, r, SPAN) && k.account != r.account && k.id !in moved && LABEL.matches(k.counterparty ?: "") && k.counterparty == r.counterparty &&
                    (AccountBook.bankOf(k.account) == AccountBook.bankOf(k.counterparty!!)) != (AccountBook.bankOf(r.account) == AccountBook.bankOf(k.counterparty)) }
                if (same != null) { join(same, r); continue }
                if (through != null) moved += if (AccountBook.bankOf(r.account) == AccountBook.bankOf(r.counterparty!!)) through.id else r.id
                kept += r
            }
            for (r in l.filter { fromLender(it) }.sortedWith(compareBy<Row> { it.date }.thenBy { it.ms })) {
                val fit = kept.filter { k -> k.id !in moved && oneLender(k, r) && (near(k, r, SPAN) || Dates.daysBetween(k.date, r.date) in 0..POSTED && lenderIn(r) != null) && (other(k, r) || k.id == r.id) && told[k.id].orEmpty().all { t -> other(t, r) } }
                    .minWithOrNull(compareBy<Row> { k -> val x = lenderIn(k); val y = lenderIn(r); if (x != null && y != null && (x.equals(y, true) || sameCompany(x, y))) 0 else 1 }.thenBy { kotlin.math.abs(Dates.daysBetween(it.date, r.date)) })
                if (fit != null) join(fit, r) else kept += r
            }
        }
        val byKey = emis.values.flatten().filter { it.id !in drop && it.account.isNotBlank() }.groupBy { it.account to it.paise }
        for (c in rows) if (c.direction == Dir.CREDIT && CAME_BACK.containsMatchIn(c.raw)) {
            val e = byKey[c.account to c.paise].orEmpty().filter { it.id !in undone && Dates.daysBetween(it.date, c.date) in 0..5 && oneLender(it, c) }.minByOrNull { it.date } ?: continue
            undone += e.id; undone += c.id
        }
        return if (drop.isEmpty() && undone.isEmpty() && moved.isEmpty()) rows else rows.filter { it.id !in drop }.map { r -> when {
            r.id in undone -> r.copy(kind = Kind.IGNORE, category = "Transfer")
            r.id in moved -> r.copy(kind = Kind.TRANSFER, category = "Transfer")
            r.id in renamed -> r.copy(counterparty = renamed.getValue(r.id))
            else -> r
        } }
    }

    private val MAYBE_EMI = setOf("EMI", "Unknown", "Transfer")

    private fun fits(d: Row, r: Row): Boolean {
        if (d.ref != null && d.ref == r.ref) return true
        if (d.category == "EMI" && !oneLender(d, r)) return false    // another bank's loan of the same amount
        val days = kotlin.math.abs(Dates.daysBetween(d.date, r.date))
        if (d.category == "EMI" && days > DAYS && Dates.daysBetween(d.date, r.date) in 0..POSTED) return d.counterparty != null && bankOfLender(d.counterparty).let { it != null && it == AccountBook.bankOf(r.counterparty ?: "") }
        return if (d.category == "EMI") days <= DAYS else days <= 1
    }

    /** A name you gave: the message doesn't hold it. */
    private fun yours(r: Row): Boolean {
        fun plain(s: String) = s.lowercase().filter { it.isLetterOrDigit() }
        return r.raw.isNotBlank() && plain(r.counterparty.orEmpty()).let { it.isNotEmpty() && it !in plain(r.raw) }
    }
}
