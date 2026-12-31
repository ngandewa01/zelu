package com.koolicream.zelu

// Which payments are loans, what a loan's EMI usually is and when the next one comes: plain rules, no screen code.

private val LOAN_ROW_NAME = Regex(".*\\bLoan \\d{3,4}$")

/** Loans by name: EMI payments to a "… Loan 1234" name or to a known lender, and accounts marked as a loan ([types]: account to type). */
internal fun loansIn(rows: List<Row>, types: Map<String, String>): Map<String, List<Row>> {
    val lenders = emiLenders(rows)
    val named = rows.filter { it.category == "EMI" && it.direction == Dir.DEBIT && (LOAN_ROW_NAME.matches(it.counterparty ?: "") || it.counterparty in lenders) }.groupBy { it.counterparty!! }
    // An account that is a loan and named by its EMIs is one loan, with the EMIs paid from another bank as well.
    return named + types.filter { it.value == "loan" }.keys.associateWith { a -> (named[a].orEmpty() + rows.filter { it.account == a && it.kind != Kind.IGNORE }).distinctBy { it.id } }.filterValues { it.isNotEmpty() }
}

/** The EMI a loan usually takes: the middle one of its last three debits, or 0 with none. */
internal fun usualEmiOf(rs: List<Row>): Double =
    rs.filter { it.direction == Dir.DEBIT }.sortedByDescending { it.date }.take(3).map { it.amount }.sorted().let { it.getOrNull(it.size / 2) ?: 0.0 }

/** The date the next EMI is due: a month after the last one. */
internal fun nextEmiDate(rs: List<Row>): String = Dates.shiftMonth(rs.maxOf { it.date }.take(7), 1) + rs.maxOf { it.date }.substring(7)
