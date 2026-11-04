package com.koolicream.zelu

/** Matches an EMI debit to the loan whose EMI notice has the same amount and a due date a few days away. */
object LoanLink {
    private val LOAN_NAME = Regex("""(.*)\bLoan (\d{3,4})$""")
    fun isLoanName(name: String?) = name != null && LOAN_NAME.matches(name)

    /** "HDFC Loan 448" -> ("HDFC", "448"); null for a payee that is not named after a loan. */
    fun parts(name: String): Pair<String, String>? =
        LOAN_NAME.matchEntire(name)?.let { it.groupValues[1].trim() to it.groupValues[2] }

    fun loanFor(r: Row, dues: Collection<Reminder>): String? {
        if (r.direction != Dir.DEBIT || isLoanName(r.counterparty)) return null
        val days = Dates.parse(r.date).timeInMillis / 86_400_000L
        return dues.firstOrNull { d ->
            kotlin.math.abs(d.amount - r.amount) < 1.0 &&
                kotlin.math.abs(Dates.parse(d.dueDate).timeInMillis / 86_400_000L - days) <= 3
        }?.counterparty
    }

    /** Loans of the same bank an EMI may belong to, when nothing linked it by itself: asked, never assumed. */
    fun maybeLoans(r: Row, loanNames: Collection<String>): List<String> {
        if (r.direction != Dir.DEBIT || r.category != "EMI" || isLoanName(r.counterparty)) return emptyList()
        val where = ((r.counterparty ?: "") + " " + r.account).lowercase()
        return loanNames.filter { isLoanName(it) &&
            Regex("""\b""" + Regex.escape(it.substringBefore(' ').lowercase()) + """\b""").containsMatchIn(where) }
    }
}
