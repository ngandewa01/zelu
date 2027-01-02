package com.koolicream.zelu

import kotlin.math.abs

// One bill is one bill, however many messages and payments tell of it: a loan has one EMI a month whatever the amounts say,
// and a policy one premium. Two policies of one insurer stay two bills. Plain rules, no screen code.

private val POLICY_NUMBER = Regex("""\bpolicy\s*(?:no\.?|number|#)?\s*:?\s*[x*]*([a-z0-9/\-]*\d{4,})""", RegexOption.IGNORE_CASE)
private val MANDATE_NUMBER = Regex("""\b(?:umrn|umn|mandate\s*(?:no\b\.?|number|id|ref(?:erence)?\b(?:\s*no\.?)?))\s*[:.#\-]?\s*([a-z0-9]{6,})""", RegexOption.IGNORE_CASE)
private val INSURER_WORD = Regex("""\b(?:insurance|insur|premium|policy|lic|ergo|assurance|life insurance|health insurance|lombard|allianz)\b""", RegexOption.IGNORE_CASE)
private val SAVING_WORD = Regex("""\b(?:sip|mutual|clearing|amc|fund|bse|nse|folio)\b""", RegexOption.IGNORE_CASE)

private fun policyOf(b: Reminder) = POLICY_NUMBER.find((b.counterparty ?: "") + " . " + b.raw)?.groupValues?.get(1)?.lowercase()?.filter { it.isLetterOrDigit() }
internal fun mandateNo(raw: String): String? = MANDATE_NUMBER.find(raw)?.groupValues?.get(1)?.lowercase()

/** Two different policy numbers, or two different mandate numbers: two bills, even for the same amount on the same day. */
internal fun differentNumbers(a: Reminder, b: Reminder): Boolean {
    val p = policyOf(a); val q = policyOf(b)
    if (p != null && q != null) return !p.endsWith(q) && !q.endsWith(p)   // one message may show only the last digits
    val m = mandateNo(a.raw); val n = mandateNo(b.raw)
    return m != null && n != null && m != n
}

internal fun isInsurance(b: Reminder): Boolean = INSURER_WORD.containsMatchIn((b.counterparty ?: "") + " " + b.raw)

private val FILLER = setOf("limited", "ltd", "pvt", "private", "company", "co", "corporation", "corp", "india", "general", "gen", "insurance", "insur", "ins", "insuran",
    "the", "p", "m", "s", "ach", "nach", "d", "dr", "policy", "premium", "services", "service")
private val BANK_ONLY = setOf("hdfc", "icici", "sbi", "axis", "kotak", "bajaj", "tata", "union", "canara", "idfc", "reliance", "aditya", "birla", "hdb", "life")
private val NAME_SPLIT = Regex("[^a-z0-9]+")
private fun core(name: String?): List<String> = (name ?: "").lowercase().split(NAME_SPLIT).filter { w -> w.isNotEmpty() && w !in FILLER && !(w.length >= 4 && w.all(Char::isDigit)) }

/** The same company under two spellings: "HDFC ERGO GENERAL INSUR" and "Hdfc Ergo General Insurance Company Limited", but never "HDFC Ergo" and "HDFC Life". */
internal fun sameCompany(a: String?, b: String?): Boolean {
    val x = core(a); val y = core(b)
    if (x.isEmpty() || y.isEmpty()) return !a.isNullOrBlank() && a.trim().equals(b?.trim(), ignoreCase = true)
    if (x == y) return true
    val (few, many) = if (x.size <= y.size) x to y else y to x
    if (few.size == 1 && few[0] in BANK_ONLY) return false
    val p = x.joinToString(""); val q = y.joinToString("")
    return few == many.take(few.size) || (minOf(p.length, q.length) >= 7 && (p.startsWith(q) || q.startsWith(p)))   // a name cut off by the bank
}

/** Payments to this company of this amount that came two at a time (within 15 days) in the last four months: two real bills. */
private fun paidTwiceAMonth(b: Reminder, rows: List<Row>): Boolean {
    val days = rows.filter { it.direction == Dir.DEBIT && abs(it.amount - b.amount) < 1.0 && it.date >= Dates.shiftDays(b.dueDate, -125) && it.date < Dates.shiftDays(b.dueDate, -12) && sameCompany(it.counterparty, b.counterparty) }
        .map { it.date }.sorted()
    return days.zipWithNext().any { (p, q) -> Dates.daysBetween(p, q) <= 15 }
}

/** The loan a bill is an EMI of, or null: by its name or number, or a message that names nobody for the loan's usual amount. */
internal fun loanOfBill(b: Reminder, loans: Map<String, List<Row>>): String? {
    if (loans.isEmpty() || dueType(b) == DueType.CARD) return null
    val name = b.counterparty?.trim().orEmpty()
    if (name.isEmpty()) return if (b.source == "manual") null else loans.entries.filter { (_, rs) -> abs(usualEmiOf(rs) - b.amount) < 1.0 && rs.filter { it.direction == Dir.DEBIT }.maxOfOrNull { it.date }
        ?.let { monthlyDateNear(it, b.dueDate) } == true }.map { it.key }.singleOrNull()
    if (name in loans) return name
    // "Union Loan 0455", as a payment seen repeating writes it, is the bank's "UNION Loan 0455".
    loans.keys.firstOrNull { it.equals(name, ignoreCase = true) }?.let { return it }
    LoanAccounts.loanOf(name, loans.keys)?.let { return it }
    LOAN_NUMBERED.find(name)?.let { n -> return loans.keys.firstOrNull { LOAN_NUMBERED.find(it)?.value.equals(n.value, true) && AccountBook.bankOf(it).equals(AccountBook.bankOf(name), ignoreCase = true) } }
    // A lender known by name alone ("Asha Finance") may have lent twice: then the amounts tell the two apart.
    return loans.entries.firstOrNull { (n, rs) -> !LOAN_NUMBERED.containsMatchIn(n) && sameCompany(n, name) && usualEmiOf(rs).let { u -> minOf(u, b.amount) >= maxOf(u, b.amount) * 0.6 } }?.key
}
private val LOAN_NUMBERED = Regex("""\bLoan \d{3,}$""", RegexOption.IGNORE_CASE)
private fun monthlyDateNear(paid: String, due: String): Boolean = abs(paid.substring(8, 10).toInt() - due.substring(8, 10).toInt()).let { it <= 5 || it >= 25 }

/** Whether two bills are one, told twice. Yours are never joined: what you typed in or planned stays as you said. */
private fun sameBill(x: DatedBill, y: DatedBill, la: String?, lb: String?, rows: List<Row>): Boolean {
    // Two payments, two bills; but one payment told by the loan and by the account it left is one.
    if (x.pay != null && y.pay != null && x.pay.id != y.pay.id && !(x.pay.date == y.pay.date && x.pay.paise == y.pay.paise && la != null && la == lb)) return false
    val a = x.bill; val b = y.bill
    val apart = abs(Dates.daysBetween(a.dueDate, b.dueDate))
    if (apart > LOAN_DAYS || dueType(a) == DueType.CARD || dueType(b) == DueType.CARD) return false
    if (a.source in YOURS && b.source in YOURS) return false
    if (la != null && la == lb) return !differentNumbers(a, b) || LOAN_NUMBERED.containsMatchIn(la)
    if (la != null && lb != null) return false
    if (a.source in YOURS || b.source in YOURS || differentNumbers(a, b) || abs(a.amount - b.amount) >= 1.0 || !sameCompany(a.counterparty, b.counterparty)) return false
    if (SAVING_WORD.containsMatchIn((a.counterparty ?: "") + " " + a.raw + " " + b.raw)) return false   // two SIPs of ₹5,000 on the 5th and the 10th
    return apart <= (if (isInsurance(a) || isInsurance(b)) POLICY_DAYS else NEAR_DAYS) && !paidTwiceAMonth(a, rows)
}
private val YOURS = setOf("manual", "plan")
private const val LOAN_DAYS = 19; private const val POLICY_DAYS = 12; private const val NEAR_DAYS = 5

/** Which of two tellings stays: the one you ticked or changed, then yours, the bank's message, a loan's own date, and last a payment seen repeating. */
private fun rank(b: Reminder, yours: (Reminder) -> Boolean): Int = if (yours(b)) 0 else when (b.source) { "manual" -> 1; "plan" -> 2; "loan" -> 4; "repeat" -> 5; else -> if (b.counterparty.isNullOrBlank()) 6 else 3 }

/**
 * [bills] with each told once. It is paid when any telling of it was, and a loan's bill is paid by any EMI of the loan
 * around its date, whatever its amount.
 */
internal fun oneBillEach(bills: List<DatedBill>, loans: Map<String, List<Row>>, rows: List<Row>, yours: (Reminder) -> Boolean = { false }): List<DatedBill> {
    class Told(var bill: DatedBill, val loan: String?)
    val out = ArrayList<Told>()
    for (raw in bills.sortedBy { it.bill.dueDate }) {
        val loan = loanOfBill(raw.bill, loans); val b = if (loan == null || raw.pay != null || raw.bill.source in YOURS) raw else paidByEmi(raw, loans.getValue(loan))
        val same = out.firstOrNull { sameBill(it.bill, b, it.loan, loan, rows) }
        if (same == null) { out += Told(b, loan); continue }
        val a = same.bill; val (keep, drop) = if (rank(b.bill, yours) < rank(a.bill, yours)) b to a else a to b
        val one = if (keep.bill.done && (keep.pay != null || drop.pay == null)) keep
            else keep.copy(bill = keep.bill.copy(done = keep.bill.done || drop.bill.done), paidOn = keep.paidOn ?: drop.paidOn, pay = keep.pay ?: drop.pay)
        // The bank's notice of a loan's EMI names the amount before a rate change; what went out, else the loan's own EMI, is what it is.
        // Unless you changed it yourself: then your amount stays.
        val loanOwn = listOf(a, b).firstOrNull { it.bill.source == "loan" }
        val amount = if (loan == null || same.loan != loan || one.bill.source == "loan" || one.bill.source in YOURS || yours(one.bill)) null
            else one.pay?.takeIf { one.bill.done }?.amount ?: loanOwn?.bill?.amount
        same.bill = if (amount != null && amount > 0 && amount != one.bill.amount) one.copy(bill = one.bill.copy(amount = amount)) else one
    }
    val kept = out.map { it.bill }; val order = bills.withIndex().associate { it.value.bill.id to it.index }
    return kept.sortedBy { order[it.bill.id] ?: 0 }
}

/** The EMI that paid a loan's bill: from ten days before its date to fifteen after, so one month's never pays another's. */
private fun paidByEmi(b: DatedBill, loan: List<Row>): DatedBill {
    val usual = usualEmiOf(loan)
    val pay = loan.filter { it.direction == Dir.DEBIT && it.date in Dates.shiftDays(b.bill.dueDate, -10)..Dates.shiftDays(b.bill.dueDate, 15) && it.amount in usual * 0.5..usual * 2.5 }
        .minByOrNull { abs(Dates.daysBetween(it.date, b.bill.dueDate)) } ?: return b
    return DatedBill(b.bill.copy(done = true), pay.date, pay)
}

// ---- whether a bill is an EMI ----

/** Your word for a name ("Counts as an EMI" on its page), else what its payments are filed under. Null: go by the bill's words. */
internal fun emiSaid(b: Reminder, words: Map<String, Boolean>, d: BillData): Boolean? {
    val name = b.counterparty?.trim().orEmpty()
    if (name.length < 3 || dueType(b) == DueType.CARD) return null
    words[name.lowercase()]?.let { return it }
    if (b.source == "loan") return null
    val filed = d.paidTo.filterKeys { it.equals(name, true) || sameCompany(it, name) }.values.flatten().sortedByDescending { it.date }.take(3).map { it.category }.filter { it != "Unknown" }
    return if (filed.isEmpty()) null else if (filed.count { it == "EMI" } * 2 > filed.size) true else if (namesLender(name)) false else null
}

// Brokers call themselves "Financial Services" too; what goes to them is an investment.
private val BROKER = Regex("""\b(?:motilal|oswal|nuvama|anand rathi|geojit|share ?khan|5 ?paisa|angel one|zerodha|groww|upstox|broking|brokers?|securities|stocks?|demat|wealth|capital markets?)\b""", RegexOption.IGNORE_CASE)
private val LENDER = Regex("""\b(?:financ(?:e|ial)|fincorp|finserv|fincap|finvest|finco|nbfc|housing fin|credit fin|leasing|micro ?finance|fincare|capital first|lending)\b""", RegexOption.IGNORE_CASE)
/** A company that lends, by its name: "Asha Finance India", "Kaveri Fincorp". */
internal fun namesLender(name: String?): Boolean = name != null && LENDER.containsMatchIn(name) && !notALender(name)

private val LENT_BY_INSURER = Regex("""\bhousing fin""", RegexOption.IGNORE_CASE)   // LIC Housing Finance lends
/** An insurer, a saving or a broker: what goes to them each month is never a loan's EMI. */
internal fun notALender(name: String): Boolean = INSURER_WORD.containsMatchIn(name) && !LENT_BY_INSURER.containsMatchIn(name) || SAVING_WORD.containsMatchIn(name) || BROKER.containsMatchIn(name)

/** Companies that only carry a payment to someone else. What repeats under such a name may be a different biller each month. */
private val PAY_SERVICE = Regex("""\b(?:bharat ?connect|bharat ?bill ?pay|bbps|bill ?desk|razorpay|pay ?u|cc ?avenue|cashfree|easebuzz|phone ?pe|google ?pay|gpay|paytm|mobikwik|freecharge|amazon ?pay|bhim|juspay|worldline|infibeam|npci)\b""", RegexOption.IGNORE_CASE)
internal fun isPayService(name: String?): Boolean = name != null && PAY_SERVICE.containsMatchIn(name)

/** An autopay's bill keeps its mandate's number, so two mandates of one company stay apart. */
internal fun autopayWords(m: Mandate): String = "autopay" + (mandateNo(m.raw)?.let { " UMN $it" } ?: "")

/** Two mandates of one company due on one day share an id: the second gets its own, by its number (for an insurer without numbers, by its amount). */
internal fun secondMandate(r: Reminder, have: Map<String, Reminder>): Reminder {
    val first = have[r.id]?.takeIf { r.id.startsWith("mand-") && it.raw != r.raw } ?: return r
    return when {
        differentNumbers(first, r) -> r.copy(id = r.id + "~" + mandateNo(r.raw)!!.take(12))
        mandateNo(first.raw) == null && mandateNo(r.raw) == null && isInsurance(r) && abs(first.amount - r.amount) >= 1.0 -> r.copy(id = r.id + "~" + paiseOf(r.amount))
        else -> r
    }
}

/**
 * A bank may spell one payee two ways, so its payments look like two bills, one of them stopped. The spelling seen last goes
 * on; the others are told here, by payee. Two that were paid in the same weeks are two bills.
 */
internal fun oldSpellings(spotted: List<FixedItem>, rows: List<Row>): Set<String> {
    if (spotted.size < 2) return emptySet()
    val gone = HashSet<String>()
    for ((i, a) in spotted.withIndex()) for (b in spotted.drop(i + 1)) {
        if (a.every != b.every || abs(a.amount - b.amount) >= 1.0 || a.payee.isBlank() || b.payee.isBlank() || !sameCompany(a.payee, b.payee)) continue
        val x = rows.filter { it.direction == Dir.DEBIT && it.counterparty == a.payee }.map { it.date }; val y = rows.filter { it.direction == Dir.DEBIT && it.counterparty == b.payee }.map { it.date }
        // Both still paid in their last month: two bills.
        val p = x.maxOrNull() ?: continue; val q = y.maxOrNull() ?: continue
        if (p.take(7) == q.take(7)) continue
        gone += if (p < q) a.payee else b.payee
    }
    return gone
}
