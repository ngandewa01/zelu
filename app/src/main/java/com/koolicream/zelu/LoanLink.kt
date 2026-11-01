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
}
