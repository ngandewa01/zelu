package com.koolicream.zelu

import kotlin.math.abs

// Every loan Zelu finds by itself, as the account cards show it: plain rules, no screen code.

internal enum class LoanNow { PAID, DUE, SOON, LATE, QUIET, UNKNOWN }

/**
 * One loan. [emi] is null while no message has told it; [due]: when the next EMI goes out, or went out when it is late;
 * [seen]: how many EMIs Zelu has read; [from]: the account that pays; [line]: its bill in the month [off] months from now.
 */
internal data class FoundLoan(val key: String, val name: String, val sub: String, val letters: String, val emi: Double?, val now: LoanNow, val due: String?, val paidOn: String?,
                              val seen: Int, val from: String?, val rows: List<Row>, val line: BillLine?, val off: Int, val payee: String) {
    /** A loan's own number leaves no doubt that it is one. */
    val numbered: Boolean get() = LOAN_NAMED.containsMatchIn(payee)
}

private val LOAN_NAMED = Regex("""(?:^|\s)Loan \d{3,}$""")
private const val STOPPED = 200      // days without an EMI after which a loan is taken for paid off

private class Found(val key: String, val payee: String, val rows: List<Row>, var label: String? = null, val told: Reminder? = null)

/**
 * The loans in these payments and messages. [all]: every row, also those that count nowhere, since a loan's interest is one of them;
 * [notices]: the bank's "EMI is due" messages; [left]: loans you said are closed or are none; [lender], [type]: what you typed in a loan's details.
 */
internal fun foundLoans(d: BillData, now: BillMonth, next: BillMonth?, all: List<Row>, notices: List<Reminder>, left: Set<String> = emptySet(),
                        lender: (String) -> String? = { null }, type: (String) -> String? = { null }): List<FoundLoan> {
    val today = d.today; val found = mutableListOf<Found>()
    fun isLoan(name: String) = name !in left && d.extras.emi[name.trim().lowercase()] != false
    d.loans.forEach { (name, rs) -> if (isLoan(name)) found += Found(name, name, rs.filter { it.direction == Dir.DEBIT }, name.takeIf { LoanAccounts.isLoan(it) }) }
    // The first EMI of a new loan, when its name says that a lender took it.
    val known = d.loans.values.flatten().mapTo(HashSet()) { it.id }
    d.rows.filter { it.category == "EMI" && it.direction == Dir.DEBIT && it.id !in known && !isCardAccount(it.account) && (namesLender(it.counterparty) || LOAN_NAMED.containsMatchIn(it.counterparty ?: "")) }
        .groupBy { it.counterparty!! }.forEach { (name, rs) -> if (isLoan(name) && found.none { it.payee == name || sameCompany(it.payee, name) }) found += Found(name, name, rs) }
    // Loans known only by their number: from a notice of an EMI, or from interest the bank adds.
    val said = notices.filter { LoanLink.isLoanName(it.counterparty) && Dates.daysBetween(it.dueDate, today) <= 45 }.groupBy { it.counterparty!! }.mapValues { e -> e.value.maxBy { it.dueDate } }
    val charged = all.filter { LoanAccounts.isLoan(it.account) && Dates.daysBetween(it.date, today) <= STOPPED }.map { it.account }.distinct()
    for (label in (said.keys + charged).distinct()) {
        if (!isLoan(label) || found.any { sameLoan(it.payee, label) || it.label?.let { l -> sameLoan(l, label) } == true }) continue
        // The bank's one loan without a number, and this bank's one number, are the same loan.
        val bank = AccountBook.bankOf(label)
        val same = found.filter { it.label == null && bank != null && bankIn(it.payee) == bank }
        if (same.size == 1 && (said.keys + charged).distinct().count { AccountBook.bankOf(it) == bank } == 1) same[0].label = label
        else found += Found(label, label, emptyList(), label, said[label])
    }
    return found.mapNotNull { f -> f.shown(d, now, next, all, today, lender, type) }
        .sortedWith(compareBy<FoundLoan> { when (it.now) { LoanNow.LATE, LoanNow.SOON, LoanNow.DUE, LoanNow.PAID -> 0; LoanNow.UNKNOWN -> 1; LoanNow.QUIET -> 2 } }.thenBy { it.due ?: "9" }.thenByDescending { it.emi ?: 0.0 })
}

/** "UNION Loan 0455" and "Union Loan 455 (2)" are one loan: the same bank and the same last digits. */
private fun sameLoan(a: String, b: String): Boolean {
    fun parts(n: String) = Regex("""(?i)^(.+?)\s+loan\s+(\d{3,})(?: \(\d+\))?$""").find(n.trim())?.let { (AccountBook.bankOf(it.groupValues[1].uppercase()) ?: it.groupValues[1].uppercase()) to it.groupValues[2] }
    val x = parts(a); val y = parts(b); if (x == null || y == null) return a.equals(b, true)
    return x.first == y.first && (x.second.endsWith(y.second) || y.second.endsWith(x.second))
}

/** The bank a lender's name starts with: "Union Bank Of India" is UNION, "HDFC Ltd" HDFC. */
private fun bankIn(name: String): String? = Parser.bankNamed(name) ?: name.trim().substringBefore(' ').uppercase()

private fun Found.shown(d: BillData, now: BillMonth, next: BillMonth?, all: List<Row>, today: String, lender: (String) -> String?, type: (String) -> String?): FoundLoan? {
    val usual = usualEmiOf(rows); val emis = rows.filter { it.amount in usual * 0.5..usual * 2.5 }.distinctBy { it.date to it.paise }
    val last = emis.maxOfOrNull { it.date }
    fun mine(b: Reminder): Boolean = dueType(b) == DueType.EMI && when {
        b.source != "loan" && LOAN_NAMED.containsMatchIn(payee) != LOAN_NAMED.containsMatchIn(b.counterparty ?: "") && label == null -> false
        b.counterparty.equals(label ?: payee, true) || b.counterparty.equals(payee, true) -> true
        b.source == "loan" -> false   // another loan of this lender
        else -> loanOfBill(b, mapOf(payee to rows)) != null || !LOAN_NAMED.containsMatchIn(payee) && sameCompany(b.counterparty, payee) && usual > 0 && abs(b.amount - usual) <= usual * 0.15
    }
    val lines = now.all.filter { mine(it.bill) }; val coming = next?.all?.firstOrNull { !it.paid && mine(it.bill) }
    val line = lines.firstOrNull { !it.paid } ?: lines.lastOrNull(); val open = line?.takeIf { !it.paid }
    val after = last?.let { monthlyDateIn(it, Dates.shiftDays(it, 1), Dates.shiftDays(it, 62)) }
    val due = open?.bill?.dueDate ?: coming?.bill?.dueDate ?: line?.let { monthlyDateIn(it.bill.dueDate, Dates.shiftDays(it.bill.dueDate, 1), Dates.shiftDays(it.bill.dueDate, 62)) } ?: after ?: told?.dueDate
    val state = when {
        rows.isEmpty() && told == null && line == null -> LoanNow.UNKNOWN
        line == null && last != null && Dates.daysBetween(last, today) > STOPPED -> return null
        line != null && line.paid -> LoanNow.PAID
        due == null -> LoanNow.UNKNOWN
        line == null && due < today -> if (Dates.daysBetween(due, today) > 20) LoanNow.QUIET else LoanNow.LATE
        line == null && last != null && MonthCycle.monthOf(last) == MonthCycle.monthOf(today) -> LoanNow.PAID
        due < today -> LoanNow.LATE
        Dates.daysBetween(today, due) <= 3 -> LoanNow.SOON
        else -> LoanNow.DUE
    }
    val amount = (open ?: coming ?: line)?.bill?.amount?.takeIf { usual <= 0 || it in usual * 0.5..usual * 2.5 } ?: usual.takeIf { it > 0 } ?: told?.amount
    val payer = if (rows.isEmpty()) null else (line ?: coming)?.let { paidFrom(it.bill, d, emis.maxByOrNull { r -> r.date }) } ?: emis.filter { it.account.isNotBlank() && it.account != "manual" && !LoanAccounts.isLoan(it.account) }.maxByOrNull { it.date }?.account
    val number = label?.substringAfterLast(' ') ?: payee.takeIf { LOAN_NAMED.containsMatchIn(it) }?.substringAfterLast(' ')?.takeLast(4)
    val bank = label?.let { AccountBook.bankOf(it) } ?: payee.takeIf { number != null }?.let { AccountBook.bankOf(it) }
    val kind = type(payee)?.takeIf { it.isNotBlank() } ?: loanKind(emis.sortedByDescending { it.date }.take(6).map { it.raw } + listOfNotNull(told?.raw) + all.filter { it.account == label }.take(3).map { it.raw })
    val whole = kind.replaceFirstChar { it.uppercase() }.let { if (it.contains("loan", true)) it else "$it loan" }
    val nameless = rows.isNotEmpty() && rows.all { it.counterparty.isNullOrBlank() }
    // Where nobody is named, the bank that takes the EMI from your account is the one that lent it.
    val name = lender(payee)?.takeIf { it.isNotBlank() } ?: (if (nameless) rows[0].account.let { AccountBook.bankOf(it) }?.let(::bankSaid) else if (!LOAN_NAMED.containsMatchIn(payee)) lenderSaid(payee) else null) ?: bank?.let(::bankSaid) ?: whole
    val sub = (if (name == whole) "" else whole) + (number?.let { (if (name == whole) "" else " ") + "•• $it" } ?: "")
    return FoundLoan(key, name.replace('\u00A0', ' '), sub.ifBlank { "EMI" }, tileLetters(name), amount, state, due, line?.paidOn ?: last, emis.size, payer, rows, line ?: coming, if (line == null && coming != null) 1 else 0, payee)
}

/** A lender as people say it: "ASHA FINANCE INDIA P" is Asha Finance India, "BAJAJ FINANCE LTD" Bajaj Finance. */
private fun lenderSaid(name: String): String = fullBankName(niceName(name.replace(NTH, ""))).let { n -> n.replace(COMPANY_TAIL, "").trim().ifEmpty { n } }
private val COMPANY_TAIL = Regex("""(?i)(?:[\s,.]+(?:p|pvt|private|ltd|limited|co|company))+\.?$""")
private val NTH = Regex(""" \(\d+\)$""")

/** What stands beside the EMI on a loan's card. */
internal fun loanWord(l: FoundLoan, today: String): String = when (l.now) {
    LoanNow.PAID -> l.paidOn?.let { "Paid " + dayMonth(it) } ?: "Paid"
    LoanNow.DUE -> "Next EMI " + dayMonth(l.due!!)
    LoanNow.SOON -> when (Dates.daysBetween(today, l.due!!)) { 0 -> "Due today"; 1 -> "Due tomorrow"; else -> "Due " + dayMonth(l.due) }
    LoanNow.LATE -> (if (l.seen > 0) "Late, due " else "Was due ") + dayMonth(l.due!!)
    LoanNow.QUIET -> "No EMI lately"
    LoanNow.UNKNOWN -> ""
}

/** The quiet line under it. */
internal fun loanFoot(l: FoundLoan, outOfBudget: Boolean): String = listOfNotNull(
    when (l.now) { LoanNow.PAID -> l.due?.takeIf { l.seen > 1 || l.line != null }?.let { "Next " + dayMonth(it) }; LoanNow.QUIET -> l.paidOn?.let { "Last " + dayMonth(it) }; LoanNow.UNKNOWN -> "EMI not in your SMS yet"; else -> null },
    if (l.seen > 0) plural(l.seen, "EMI seen", "EMIs seen") else if (l.now != LoanNow.UNKNOWN) "No payment seen yet" else null,
    l.from?.let { "from " + payAccountName(it) }, if (outOfBudget) "out of budget" else null).joinToString(", ")
