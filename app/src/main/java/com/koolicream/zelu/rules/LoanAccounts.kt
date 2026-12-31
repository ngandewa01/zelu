package com.koolicream.zelu

/** A loan's own account ("UNION Loan 0455"), told apart from your savings, and its half of an EMI joined to the bank's half. */
internal object LoanAccounts {
    private val LABEL = Regex("""^(.+) Loan (\d{3,4})$""")
    private val LOAN_DEBITED = Regex("""\bloan\s*a(?:/c|cc?t?|ccount)(?:\s*no\.?)?\s*:?\s*[*xX#\d]{3,}\s*(?:is\s+|has\s+been\s+|was\s+)?debited\b""", RegexOption.IGNORE_CASE)
    private const val DAYS = 3

    fun isLoan(key: String): Boolean = LABEL.matches(key)

    /** The loans these payments and notices name. */
    fun named(rows: Collection<Row>, notices: Collection<String> = emptyList()): Set<String> =
        (rows.asSequence().flatMap { sequenceOf(it.account, it.counterparty ?: "") } + notices.asSequence()).filter { LABEL.matches(it) }.toSet()

    /** The loan a label without the word names ("UNION 0455" when "UNION Loan 0455" is known), or null. */
    fun loanOf(key: String, loans: Collection<String>): String? {
        if (AccountBook.guessType(key) != "savings") return null
        val bank = AccountBook.bankOf(key) ?: return null
        val number = AccountBook.numberOf(key)?.takeIf { it.length >= 3 } ?: return null
        return loans.firstOrNull { l -> AccountBook.bankOf(l) == bank && AccountBook.numberOf(l)!!.let { number.endsWith(it) || it.endsWith(number) } }
    }

    /**
     * Some messages about a loan leave the word out ("A/c *0455 Credited"), and rows saved by an older version may carry that
     * label. The loan's number is the loan's wherever it stands, unless that account pays people, which no loan does.
     * Money that reached the loan is your EMI, never income; interest the bank adds to it isn't money you spent.
     */
    fun label(rows: List<Row>, notices: Collection<String>, userSet: Set<String>): List<Row> {
        val loans = named(rows, notices)
        if (loans.isEmpty()) return rows
        val to = rows.asSequence().map { it.account }.distinct().mapNotNull { k -> loanOf(k, loans)?.let { k to it } }.toMap()
            .filterKeys { k -> rows.none { it.account == k && it.direction == Dir.DEBIT && !it.counterparty.isNullOrBlank() && !LABEL.matches(it.counterparty) } }
        return rows.map { r ->
            // "Loan A/c *0455 Debited by INT": interest or a charge the bank adds to the loan. You owe more, but paid nothing.
            val own = r.counterparty?.takeIf { LABEL.matches(it) && r.direction == Dir.DEBIT && LOAN_DEBITED.containsMatchIn(r.raw) }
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
    fun joinHalves(rows: List<Row>, userSet: Set<String>, kept: Set<String> = emptySet()): List<Row> {
        val received = rows.filter { isLoan(it.account) && it.direction == Dir.DEBIT && it.kind == Kind.EXPENSE && it.category == "EMI" }
        if (received.isEmpty()) return rows
        val paid = rows.filter { !isLoan(it.account) && it.account.isNotBlank() && it.direction == Dir.DEBIT && (it.category in MAYBE_EMI || it.kind == Kind.TRANSFER) }.groupBy { it.paise }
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

    private val MAYBE_EMI = setOf("EMI", "Unknown", "Transfer")

    private fun fits(d: Row, r: Row): Boolean {
        if (d.ref != null && d.ref == r.ref) return true
        val days = kotlin.math.abs(Dates.daysBetween(d.date, r.date))
        return if (d.category == "EMI") days <= DAYS else days <= 1
    }

    /** A name you gave: the message doesn't hold it. */
    private fun yours(r: Row): Boolean {
        fun plain(s: String) = s.lowercase().filter { it.isLetterOrDigit() }
        return r.raw.isNotBlank() && plain(r.counterparty.orEmpty()).let { it.isNotEmpty() && it !in plain(r.raw) }
    }
}
