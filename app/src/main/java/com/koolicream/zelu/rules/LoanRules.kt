package com.koolicream.zelu

import kotlin.math.abs

// Which payments are loans, what a loan's EMI usually is and when the next one comes: plain rules, no screen code.

private val LOAN_ROW_NAME = Regex(".*\\bLoan \\d{3,4}$")

/**
 * Loans by name: EMI payments to a "… Loan 1234" name or to one lender, and accounts marked as a loan ([types]: account to type).
 * Two loans of one lender are two: the later one is "Asha Finance (2)". An EMI whose message names nobody is a loan of the bank
 * it was taken from: "ICICI home loan".
 */
internal fun loansIn(rows: List<Row>, types: Map<String, String>): Map<String, List<Row>> {
    val emis = rows.filter { it.category == "EMI" && it.direction == Dir.DEBIT }
    val out = LinkedHashMap<String, List<Row>>()
    fun add(name: String, rs: List<Row>) = loansOfLender(rs).filter { s -> s.map { it.date.take(7) }.distinct().size >= 2 }.forEachIndexed { i, s -> out[if (i == 0) name else "$name (${i + 1})"] = s }
    emis.filter { !it.counterparty.isNullOrBlank() }.groupBy { it.counterparty!! }.forEach { (name, rs) -> if (LOAN_ROW_NAME.matches(name)) out[name] = rs else if (!notALender(name) && !isPayService(name)) add(name, rs) }
    emis.filter { it.counterparty.isNullOrBlank() && it.account.isNotBlank() && it.account != "manual" && !isCardAccount(it.account) && !LoanAccounts.isLoan(it.account) }.groupBy { it.account }.forEach { (a, rs) ->
        val kind = loanKind(rs.map { it.raw }).lowercase(); val name = (AccountBook.bankOf(a)?.let { bankSaid(it).replace('\u00A0', ' ') + " $kind" } ?: kind.replaceFirstChar { it.uppercase() })
        if (name !in out) add(name, rs) }
    // An account that is a loan and named by its EMIs is one loan, with the EMIs paid from another bank as well.
    types.filter { it.value == "loan" }.keys.forEach { a -> (out[a].orEmpty() + rows.filter { it.account == a && it.kind != Kind.IGNORE }).distinctBy { it.id }.let { if (it.isNotEmpty()) out[a] = it } }
    return out
}

private const val APART = 0.15       // EMIs of one loan stay this near each other

/** The EMIs of one lender, told apart into loans: amounts far from each other in the same months are two loans, one after the other is one loan whose EMI changed. */
internal fun loansOfLender(emis: List<Row>): List<List<Row>> {
    val sets = mutableListOf<MutableList<Row>>()
    for (r in emis.sortedBy { it.date }) {
        val near = sets.filter { s -> abs(s.last().amount - r.amount) <= s.last().amount * APART }.minByOrNull { abs(it.last().amount - r.amount) }
        if (near != null) near += r else sets += mutableListOf(r)
    }
    val real = sets.filter { s -> s.map { it.date.take(7) }.distinct().size >= 2 }
    // One payment that fits none of the others is a part-payment, not another loan. Nothing repeats yet: the newest one stands for the loan.
    if (real.isEmpty()) return listOfNotNull(sets.maxByOrNull { it.last().date })
    val out = mutableListOf<MutableList<Row>>()
    for (s in real.sortedBy { it.first().date }) {
        val before = out.firstOrNull { it.last().date.take(7) < s.first().date.take(7) }
        if (before != null) before += s else out += s
    }
    // A new amount seen once, after the old one has stopped, is this month's EMI of the same loan.
    val newest = sets.filter { it !in real }.maxByOrNull { it.last().date }
    if (out.size == 1 && newest != null && newest.last().date.take(7) > out[0].last().date.take(7) && newest.last().amount <= out[0].last().amount * 2) out[0] += newest
    return out
}

private val KINDS = listOf("Home loan" to """\b(?:home|housing)\s*(?:loan|fin)|\bhfl\b|\bhdfc ltd\b""", "Car loan" to """\b(?:car|auto|vehicle)\s*loan""", "Two-wheeler loan" to """\btwo[ -]?wheeler\s*loan|\bbike loan""",
    "Education loan" to """\b(?:education|student|study)\s*loan""", "Gold loan" to """\bgold\s*loan""", "Personal loan" to """\bpersonal\s*loan""", "Business loan" to """\bbusiness\s*loan""").map { (n, r) -> n to Regex(r, RegexOption.IGNORE_CASE) }

/** "Home loan", when most of its messages say so, since one may end with an offer of another loan. */
internal fun loanKind(words: List<String>): String = KINDS.firstOrNull { (_, r) -> words.isNotEmpty() && words.count { r.containsMatchIn(it) } * 2 > words.size }?.first ?: "Loan"

/** The EMI a loan usually takes: the middle one of its last three debits, or 0 with none. From a payment you said is the
 *  new EMI (a rate change), only that one and those after it count, so the old amount stops at once. */
internal fun usualEmiOf(rs: List<Row>): Double = middleEmi(sinceNewEmi(rs.filter { it.direction == Dir.DEBIT }.sortedByDescending { it.date }))

private fun middleEmi(newestFirst: List<Row>): Double = newestFirst.take(3).map { it.amount }.sorted().let { it.getOrNull(it.size / 2) ?: 0.0 }

/** [newestFirst] from the newest payment you said is a new EMI on, or all of it. */
internal fun sinceNewEmi(newestFirst: List<Row>): List<Row> {
    val yes = EmiWord.yes; if (yes.isEmpty()) return newestFirst
    val cut = newestFirst.firstOrNull { emiKey(it) in yes } ?: return newestFirst
    return newestFirst.filter { it.date >= cut.date }
}

/** Your word on a loan payment of a new amount: "date|paise" of those you said are the new EMI, and of those you said are not. */
internal object EmiWord { @Volatile var yes: Set<String> = emptySet(); @Volatile var no: Set<String> = emptySet() }
internal fun emiKey(r: Row): String = r.date + "|" + r.paise

/** A loan's EMI that moved: it [was] one steady amount, and the newest payment, on [on], took [now]. [key] names that payment. */
internal data class EmiChange(val was: Double, val now: Double, val on: String, val key: String)

/**
 * The question after a rate change: the newest EMI, in the last 40 days, differs from the steady amount before it by more than a
 * rupee or so and by less than a third (more is a part-payment, not a new rate). Null once you have answered it.
 */
internal fun emiChange(rs: List<Row>, today: String): EmiChange? {
    val d = rs.filter { it.direction == Dir.DEBIT }.sortedByDescending { it.date }.distinctBy { it.date to it.paise }
    val n = d.firstOrNull() ?: return null
    if (Dates.daysBetween(n.date, today) > 40) return null
    val key = emiKey(n); if (key in EmiWord.yes || key in EmiWord.no) return null
    val before = sinceNewEmi(d.filter { it.date < n.date })
    if (before.size < 2 || kotlin.math.abs(before[0].amount - before[1].amount) > 1.0) return null
    val was = before[0].amount; val gap = kotlin.math.abs(n.amount - was)
    return if (gap <= 1.0 || gap > was / 3) null else EmiChange(was, n.amount, n.date, key)
}

/** The date the next EMI is due: a month after the last one. */
internal fun nextEmiDate(rs: List<Row>): String = Dates.shiftMonth(rs.maxOf { it.date }.take(7), 1) + rs.maxOf { it.date }.substring(7)
