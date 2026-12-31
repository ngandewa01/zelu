package com.koolicream.zelu

// Where bills come from besides the bank's messages (your plan, loans, autopays, payments that repeat), and what a bill is
// called: plain rules, no screen code. Moved here from the old Dues and Home pages as they were.

/** Bills from SMS, then whatever else goes out on a schedule: your Fixed plan, each loan's next EMI, and payees Zelu
 *  sees paid every 1, 3, 6 or 12 months at a steady amount and date. One already listed for the same name within
 *  5 days is not added again. */
internal fun scheduledDues(ctx: android.content.Context, sms: List<Reminder>, rows: List<Row>, today: String): List<Reminder> =
    // Loan EMIs a month after the last one (impliedDues also covers autopays, which the SMS bills already hold).
    scheduledDues(sms, rows, today, Storage.loadFixedPlan(ctx), Storage.notFixed(ctx), impliedDues(ctx, emptyList(), emptyList(), rows, today), Storage.fixedPaid(ctx))

/** The same from what is stored: your [plan] and what you [ticked] in it, the payees you said are [notFixed], and each
 *  loan's next EMI ([emis]). */
internal fun scheduledDues(sms: List<Reminder>, rows: List<Row>, today: String, plan: List<FixedItem>, notFixed: Set<String>, emis: List<Reminder>,
                           ticked: Set<String> = emptySet()): List<Reminder> {
    val out = withoutNamelessTwins(sms).toMutableList()
    fun addAll(list: List<Reminder>) { val before = out.toList(); list.forEach { if (!alreadyListed(before, it)) out += it } }
    addAll(planReminders(plan, rows, today, ticked = ticked))
    addAll(emis.map { it.copy(source = "loan", recurring = false) }
        .map { r -> r.copy(done = rows.any { it.direction == Dir.DEBIT && it.date.take(7) == r.dueDate.take(7) && it.date >= Dates.shiftDays(r.dueDate, -5) &&
            (it.counterparty ?: "") == r.counterparty }) })
    val spotted = FixedPlan.suggestions(rows, plan, notFixed, today.take(7)).map { it.item }
    addAll(planReminders(spotted, rows, today, "repeat"))
    return out
}

// Made once: these run for every bill, and making a pattern is the slow part on a phone.
private val LOAN_LABEL = Regex(".* loan \\d{3,4}")   // two loans of one bank on one day are two
private val NOT_WORD = Regex("[^a-z0-9]+")
private val CARD_BILL_NAME = Regex("\\s*[•·]+\\s*\\d{4}\\s*bill$", RegexOption.IGNORE_CASE)
private val BANK_NAMES = listOf("^union bank of?$" to "Union Bank of India", "^hdfc$" to "HDFC Bank", "\\bhdfc\\b" to "HDFC", "\\bicici\\b" to "ICICI", "\\bsbi\\b" to "SBI").map { (p, n) -> Regex("(?i)$p") to n }

/**
 * Whether [bill] is already on [list], told by another source: the same name ("Jio" and "Jio fiber"), or the same first word
 * for about the same amount, within 5 days. "House help" is not "House rent", and two loans of one bank are two loans.
 */
internal fun alreadyListed(list: Collection<Reminder>, bill: Reminder): Boolean {
    fun plain(s: String?) = (s ?: "").lowercase().split(NOT_WORD).filter { it.isNotEmpty() }
    fun word(w: List<String>) = w.firstOrNull { it.length >= 3 } ?: w.first()
    val b = plain(bill.counterparty)
    // A message that names nobody is told apart by its amount alone.
    if (b.isEmpty()) return list.any { sameNamelessBill(it, bill) }
    return list.any { r ->
        val a = plain(r.counterparty)
        if (a.isEmpty()) return@any sameNamelessBill(r, bill)
        if (kotlin.math.abs(Dates.daysBetween(r.dueDate, bill.dueDate)) > 5) return@any false
        // Two payments seen repeating are two; whether they are one company under two spellings is asked later (oneBillEach).
        if (r.source == "repeat" && bill.source == "repeat") return@any false
        // "HDFC Ergo" is not "HDFC Life".
        if (isInsurance(r) && isInsurance(bill) && !sameCompany(r.counterparty, bill.counterparty)) return@any false
        val na = a.last().takeIf { it.length >= 3 && it.all(Char::isDigit) }; val nb = b.last().takeIf { it.length >= 3 && it.all(Char::isDigit) }
        if (na != null && nb != null && na != nb) return@any false
        if (differentNumbers(r, bill)) return@any false
        // Two policies of one insurer: each keeps its own premium.
        if (r.source != "plan" && bill.source != "plan" && r.source != "manual" && isInsurance(bill) && isInsurance(r) && kotlin.math.abs(r.amount - bill.amount) > bill.amount * 0.03) return@any false
        val near = minOf(r.amount, bill.amount) >= maxOf(r.amount, bill.amount) * 0.6
        a.containsAll(b) || b.containsAll(a) || (near && (word(a) in b.joinToString(" ") || word(b) in a.joinToString(" ")))
    }
}

/** One bill in two messages, one of which names nobody ("Rs.7,800 will be debited from A/c XX0001"): the same amount within 3 days, and not from two different accounts. */
private fun sameNamelessBill(a: Reminder, b: Reminder): Boolean = kotlin.math.abs(a.amount - b.amount) < 1.0 && kotlin.math.abs(Dates.daysBetween(a.dueDate, b.dueDate)) <= 3 &&
    dueType(a) != DueType.CARD && dueType(b) != DueType.CARD && (a.account.isBlank() || b.account.isBlank() || AccountBook.bankOf(a.account) == AccountBook.bankOf(b.account))

/** The bank's own "will be debited" and the lender's reminder are one bill: the one with a name stays, paid when either is. */
internal fun withoutNamelessTwins(sms: List<Reminder>): List<Reminder> {
    val (nameless, named) = sms.partition { it.counterparty.isNullOrBlank() && it.source != "manual" }
    if (nameless.isEmpty() || named.isEmpty()) return sms
    val gone = HashSet<String>(); val paid = HashSet<String>()
    for (n in nameless) named.firstOrNull { it.id !in gone && sameNamelessBill(it, n) }?.let { gone += n.id; if (n.done) paid += it.id }
    return if (gone.isEmpty()) sms else sms.filter { it.id !in gone }.map { if (it.id in paid && !it.done) it.copy(done = true) else it }
}

/** Fixed-plan items paid every 3, 6 or 12 months, as dues on their next date (this month's, if it falls now). A payment to
 *  the item's payee that month marks it paid. */
internal fun planReminders(items: List<FixedItem>, rows: List<Row>, today: String, source: String = "plan", ticked: Set<String> = emptySet()): List<Reminder> = items.filter { it.every <= 1 || it.months.isNotEmpty() }.mapNotNull { i ->
    var ym = today.take(7); var g = 0
    while (!FixedPlan.dueIn(i, ym) && g++ < 12) ym = Dates.shiftMonth(ym, 1)
    if (!FixedPlan.dueIn(i, ym)) return@mapNotNull null
    val d = ym + "-" + i.day.coerceIn(1, Dates.daysInMonth(ym)).toString().padStart(2, '0')
    val paid = FixedPlan.isPaid(i, ym, rows, ticked)
    Reminder("$source-${i.id.ifBlank { i.payee }}-$ym", d, i.amount, null, i.name, "", false, "$source:${i.every}", source, paid)
}

/** Dues that have no bill SMS of their own: each live autopay's next debit, and each loan's next EMI (a month after
 *  the last one). One already in [reminders] for the same name within 5 days is not added twice. */
internal fun impliedDues(ctx: android.content.Context, reminders: List<Reminder>, mandates: List<Mandate>, rows: List<Row>, today: String): List<Reminder> {
    val closed = Storage.closedLoans(ctx); val notLoans = LoanExtras.notLoans(ctx)
    return impliedDues(reminders, mandates, findLoans(ctx, rows).filterKeys { it !in closed && it !in notLoans }, today)
}

/** The same from the loans already found ([loans]: name to its payments). */
internal fun impliedDues(reminders: List<Reminder>, mandates: List<Mandate>, loans: Map<String, List<Row>>, today: String): List<Reminder> {
    val out = mutableListOf<Reminder>()
    fun known(name: String, date: String) = (reminders + out).any { r ->
        val a = (r.counterparty ?: "").lowercase(); val b = name.lowercase()
        val w = b.split(NOT_WORD).firstOrNull { it.length >= 3 } ?: b
        !(LOAN_LABEL.matches(a) && LOAN_LABEL.matches(b) && a != b) && (a.contains(w) || b.contains(a.take(6).ifBlank { "\u0000" })) && kotlin.math.abs(Dates.daysBetween(r.dueDate, date)) <= 5 }
    fun rollFrom(d0: String, notBefore: String): String {
        var d = d0; var g = 0
        while (d < notBefore && g++ < 60) {
            val ym = Dates.shiftMonth(d.take(7), 1)
            d = ym + "-" + minOf(d0.substring(8, 10).toInt(), Dates.daysInMonth(ym)).toString().padStart(2, '0')
        }
        return d
    }
    mandates.filter { it.status == "active" || it.status == "scheduled" }.forEach { md ->
        val d = rollFrom(md.nextDate ?: return@forEach, today)
        if (!known(md.merchant, d)) out += Reminder("auto-${md.key}-$d", d, md.amount ?: 0.0, null, md.merchant, md.account, true, autopayWords(md), "mandate")
    }
    loans.forEach { (name, rs) ->
        val debits = rs.filter { it.direction == Dir.DEBIT }.sortedByDescending { it.date }
        if (debits.isEmpty()) return@forEach
        val last = debits.first().date
        val next0 = Dates.shiftMonth(last.take(7), 1) + "-" + minOf(last.substring(8, 10).toInt(), Dates.daysInMonth(Dates.shiftMonth(last.take(7), 1))).toString().padStart(2, '0')
        // A loan that stopped more than two months ago is likely closed; don't invent an EMI for it.
        if (Dates.daysBetween(next0, today) > 40) return@forEach
        val emi = debits.take(3).map { it.amount }.sorted().let { it[it.size / 2] }
        if (!known(name, next0)) out += Reminder("loan-$name-$next0", next0, emi, null, name, debits.first().account, true, "EMI loan", "loan")
    }
    return out
}

// The EMI the bank usually takes from this lender: the middle of the last three EMI debits. A one-off payment to the
// same lender (a top-up or a part-payment) can't pass for the monthly EMI this way.
internal fun usualEmi(name: String, rows: List<Row>): Double? {
    val key = name.lowercase().take(8)
    if (key.isBlank()) return null
    val emis = rows.filter { it.direction == Dir.DEBIT && it.category == "EMI" && (it.counterparty ?: "").lowercase().startsWith(key) }
        .sortedByDescending { it.date }.take(3).map { it.amount }.sorted()
    return emis.getOrNull(emis.size / 2)
}

// The amount to show for a due: for an EMI, the usual monthly debit when the reminder's amount is far off it.
internal fun shownAmount(r: Reminder, rows: List<Row>): Double {
    if (dueType(r) != DueType.EMI) return r.amount
    val u = usualEmi(r.counterparty ?: "", rows) ?: return r.amount
    return if (r.amount > u * 2.5) u else r.amount
}

internal fun dueName(r: Reminder): String {
    val n = niceName(r.counterparty?.takeIf { it.isNotBlank() } ?: "Bill")
    // "Union Bank OF" (cut off in the SMS) reads as the bank's full name.
    return fullBankName(n)
        .replace(CARD_BILL_NAME, " card bill")
}

/** Bank names as people write them: "Union Bank OF" (cut off in the SMS) → "Union Bank of India", "Hdfc" → "HDFC". */
internal fun fullBankName(n: String): String =
    BANK_NAMES.fold(n) { s, (p, name) -> s.replace(p, name) }
