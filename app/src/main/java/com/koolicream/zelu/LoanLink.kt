package com.koolicream.zelu

/** Matches an EMI debit to the loan whose EMI notice has the same amount and a due date a few days away. */
object LoanLink {
    private val LOAN_NAME = Regex(""".*\bLoan \d{3,4}$""")
    fun isLoanName(name: String?) = name != null && LOAN_NAME.matches(name)

    fun loanFor(r: Row, dues: Collection<Reminder>): String? {
        if (r.direction != Dir.DEBIT || isLoanName(r.counterparty)) return null
        val days = Dates.parse(r.date).timeInMillis / 86_400_000L
        return dues.firstOrNull { d ->
            kotlin.math.abs(d.amount - r.amount) < 1.0 &&
                kotlin.math.abs(Dates.parse(d.dueDate).timeInMillis / 86_400_000L - days) <= 3
        }?.counterparty
    }

    /** The same EMI in another month, written without the loan number ("Union Bank Of India", EMI, the same ₹72,894):
     *  joins the loan whose amount it matches, when the bank is the same and only one loan fits. */
    fun sameEmi(r: Row, loans: Map<String, Set<Long>>): String? {
        if (r.direction != Dir.DEBIT || r.category != "EMI" || isLoanName(r.counterparty)) return null
        val where = ((r.counterparty ?: "") + " " + r.account).lowercase()
        val fits = loans.filter { (name, amounts) ->
            r.paise in amounts && Regex("""\b""" + Regex.escape(name.substringBefore(' ').lowercase()) + """\b""").containsMatchIn(where)
        }.keys
        return fits.singleOrNull()
    }

    /** Loans of the same bank an EMI may belong to, when nothing linked it by itself: asked, never assumed. */
    fun maybeLoans(r: Row, loanNames: Collection<String>): List<String> {
        if (r.direction != Dir.DEBIT || r.category != "EMI" || isLoanName(r.counterparty)) return emptyList()
        val where = ((r.counterparty ?: "") + " " + r.account).lowercase()
        return loanNames.filter { isLoanName(it) &&
            Regex("""\b""" + Regex.escape(it.substringBefore(' ').lowercase()) + """\b""").containsMatchIn(where) }
    }
}
