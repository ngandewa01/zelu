package com.koolicream.zelu

// One month of bills, as the Bills screen lists them: what is late, due today, this week or later, and what is paid; the month
// before and the month after. Plain rules, no screen code. What state a bill is in comes from billStatus (BillStatus.kt).

/** The lists on the Bills screen, in their order. */
internal enum class BillPart { LATE, TODAY, WEEK, LATER, PAID }

/** A bill, the day it was paid, when that is known, and the payment that paid it, when there is one. */
internal data class DatedBill(val bill: Reminder, val paidOn: String? = null, val pay: Row? = null)

/** One bill in a month. [estimate]: the amount is Zelu's guess (a card's next bill). [asked]: you said "Not yet" today. [pay]: the payment that paid it. [ticked]: paid because you said so, with no payment Zelu can see. */
internal data class BillLine(val bill: Reminder, val part: BillPart, val paidOn: String? = null, val asked: Boolean = false, val estimate: Boolean = false, val pay: Row? = null, val ticked: Boolean = false) {
    val paid: Boolean get() = part == BillPart.PAID
}

/** A loan's EMI once paid reads what went out, not the amount Zelu expected: after a rate change they differ. */
internal fun paidAs(b: Reminder, pay: Row?): Reminder = if (b.source == "loan" && pay != null && pay.amount > 0 && pay.amount != b.amount) b.copy(amount = pay.amount) else b

/** The bank message behind a bill: the payment that paid it, else the message it came from. Null for one Zelu worked out itself or you typed in. */
internal fun billSms(l: BillLine): String? =
    l.pay?.takeIf { it.source != "manual" }?.raw?.takeIf { it.isNotBlank() }
        ?: l.bill.takeIf { it.source !in MADE_BILLS && !it.id.startsWith("est-") }?.raw?.takeIf { it.isNotBlank() }
private val MADE_BILLS = setOf("loan", "plan", "repeat", "manual", "mandate", "fixed")

/** The month's bills by due date (the bigger first on the same day), with the sums above them. */
internal class BillMonth(lines: List<BillLine>) {
    val all: List<BillLine> = lines.sortedWith(compareBy<BillLine> { it.bill.dueDate }.thenByDescending { it.bill.amount })
    val left: List<BillLine> = all.filter { !it.paid }
    val paid: List<BillLine> = all.filter { it.paid }
    val leftSum: Double = left.sumOf { it.bill.amount }
    val paidSum: Double = paid.sumOf { it.bill.amount }
    fun of(part: BillPart): List<BillLine> = all.filter { it.part == part }
}

/** What the lists are worked out from. [marks]: your own ticks; [markedOn]: the day you ticked each; [askedOn]: the day you last said "Not yet". */
internal class BillFacts(
    val bills: List<DatedBill>, val rows: List<Row>, val marks: Map<String, Boolean>, val today: String,
    val markedOn: Map<String, String> = emptyMap(), val askedOn: Map<String, String> = emptyMap(),
    others: List<Reminder> = emptyList(),   // bills of other months, which may own a payment made near one of these
) {
    private val plain = bills.map { it.bill }
    val matched: Map<String, Row> = matchedPayments((plain + others).distinctBy { it.id }, rows)
    private val replaced: Set<String> = replacedCardBills(plain)

    // A payment that settled one bill can't date another: December's EMI isn't the day November's was paid.
    private val claimed: Map<String, String> = matched.entries.associate { it.value.id to it.key }
    private fun free(b: Reminder): List<Row> = if (claimed.isEmpty()) rows else rows.filter { r -> claimed[r.id].let { it == null || it == b.id } }

    /** The payment that paid a bill, when Zelu has it. */
    fun payment(b: DatedBill): Row? = b.pay ?: matched[b.bill.id] ?: free(b.bill).let { left ->
        Reconcile.paidBy(b.bill, left)
            ?: left.filter { Reconcile.paysBill(b.bill, it) && it.date in Dates.shiftDays(b.bill.dueDate, -25)..Dates.shiftDays(b.bill.dueDate, 30) &&
                !(Reconcile.isCardBill(b.bill) && paysAnotherCard(b.bill, it, rows)) }.minByOrNull { it.date } }

    /** The day a paid bill was paid: its payment's day, else the day you ticked it, else unknown. Never the due date. */
    fun paidOn(b: DatedBill, pay: Row? = payment(b)): String? = b.paidOn ?: pay?.date ?: markedOn[b.bill.id]

    /** Paid only by your word: ticked in Bills or in your plan. A loan's EMI stored as done was seen in a payment, whatever its amount. */
    fun onlyTicked(b: Reminder, pay: Row?): Boolean = pay == null && if (marks[b.id] == true) !(b.source == "loan" && b.done) else b.source == "plan" && b.done

    /** A card statement a newer one took over, that nobody marked. */
    fun wasReplaced(b: Reminder): Boolean = b.id in replaced && marks[b.id] == null && !billPaid(b, marks, matched.keys)

    /** Null for a bill that is neither paid nor still to pay: a card statement a newer one replaced, or one let go after 30 days. */
    fun status(b: Reminder): BillStatus? {
        val s = billStatus(b, marks, matched.keys, today)
        return if (s == BillStatus.LET_GO || wasReplaced(b)) null else s
    }
}

/**
 * The month under way, [from] to [to]. A bill belongs to the month it is due in. A late one from before stays on the list
 * until it is paid or let go, and once paid it stays in the month it was paid in, so the sums don't lose it.
 */
internal fun billsThisMonth(f: BillFacts, from: String, to: String): BillMonth = BillMonth(f.bills.mapNotNull { b ->
    val s = f.status(b.bill) ?: return@mapNotNull null
    val due = b.bill.dueDate
    if (s == BillStatus.PAID) {
        val pay = f.payment(b); val day = f.paidOn(b, pay)
        return@mapNotNull if (due in from..to || (due < from && day != null && day in from..to)) BillLine(paidAs(b.bill, pay), BillPart.PAID, day, pay = pay, ticked = f.onlyTicked(b.bill, pay)) else null
    }
    if (due > to || (due < from && s != BillStatus.LATE)) return@mapNotNull null
    val asked = s == BillStatus.LATE && f.askedOn[b.bill.id] == f.today
    BillLine(b.bill, when {
        asked -> BillPart.LATER
        s == BillStatus.LATE -> BillPart.LATE
        s == BillStatus.TODAY -> BillPart.TODAY
        s == BillStatus.SOON || Dates.daysBetween(f.today, due) <= 7 -> BillPart.WEEK
        else -> BillPart.LATER
    }, asked = asked)
})

/** A month gone by: what was paid, and what was due in it and still isn't marked paid. One paid later is in the month it was paid in. */
internal fun billsPastMonth(f: BillFacts, from: String, to: String): BillMonth = BillMonth(f.bills.mapNotNull { b ->
    val due = b.bill.dueDate
    if (due > to) return@mapNotNull null
    if (f.status(b.bill) == BillStatus.PAID) {
        val day = f.paidOn(b)
        val paidLater = day != null && day > to
        return@mapNotNull if (!paidLater && (due >= from || (day != null && day >= from))) BillLine(paidAs(b.bill, f.payment(b)), BillPart.PAID, day) else null
    }
    // A payment Zelu only spotted repeating may simply not have been due; one of yours, or the bank's, was.
    if (due < from || b.bill.source == "repeat" || f.wasReplaced(b.bill)) null else BillLine(b.bill, BillPart.LATE)
})

/** The month to come: nothing in it is paid or late yet. [guesses]: ids whose amount is an estimate. */
internal fun billsNextMonth(bills: List<Reminder>, guesses: Set<String>, from: String, to: String): BillMonth =
    BillMonth(bills.filter { it.dueDate in from..to }.map { BillLine(it, BillPart.LATER, estimate = it.id in guesses) })

/** The bar's piece for a bill grows with the square root of its amount, so rent doesn't squeeze out the phone bill. */
internal fun barWeight(amount: Double): Float = Math.sqrt(amount.coerceAtLeast(1.0)).toFloat()

/** On the bar and first in line: late (unless you said "Not yet"), due today, or in the next 3 days. */
internal fun BillLine.urgent(today: String): Boolean = !paid && !asked && Dates.daysBetween(today, bill.dueDate) <= 3

// ---- where a month's bills come from ----

/** [day] of [month], kept inside short months. */
private fun dateIn(month: String, day: Int): String = month + "-" + day.coerceIn(1, Dates.daysInMonth(month)).toString().padStart(2, '0')
private fun monthsOver(from: String, to: String): List<String> = generateSequence(from.take(7)) { Dates.shiftMonth(it, 1) }.takeWhile { it <= to.take(7) }.toList()

/** Every date a plan's item (or a spotted repeat, [source] "repeat") is due from [from] to [to], under the same ids as [planReminders]. */
internal fun planBillsIn(items: List<FixedItem>, rows: List<Row>, from: String, to: String, ticked: Set<String> = emptySet(), source: String = "plan"): List<DatedBill> =
    items.filter { it.every <= 1 || it.months.isNotEmpty() }.flatMap { i ->
        monthsOver(from, to).filter { FixedPlan.dueIn(i, it) }.map { ym -> dateIn(ym, i.day) to ym }.filter { it.first in from..to }.map { (d, ym) ->
            val pay = FixedPlan.paidBy(i, ym, rows)
            DatedBill(Reminder("$source-${i.id.ifBlank { i.payee }}-$ym", d, i.amount, null, i.name, "", false, "$source:${i.every}", source, pay != null || "${i.id}|$ym" in ticked), pay?.date, pay)
        }
    }

/** Each loan's EMIs taken from [from] to [to], paid on the day they were. A part-payment far above the usual EMI is not one. */
internal fun loanBillsPaidIn(loans: Map<String, List<Row>>, from: String, to: String): List<DatedBill> = loans.flatMap { (name, rs) ->
    val usual = usualEmiOf(rs)
    rs.filter { it.direction == Dir.DEBIT && it.date in from..to && it.amount <= usual * 2.5 }.distinctBy { it.date to it.paise }.map { r ->
        DatedBill(Reminder("loan-$name-${r.date}", r.date, r.amount, null, name, r.account, false, "EMI loan", "loan", true), r.date, r) }
}

/** The first date in [from]..[to] a month or more after [last] on the same day of the month, or null. */
internal fun monthlyDateIn(last: String, from: String, to: String): String? {
    val day = last.substring(8, 10).toInt()
    return monthsOver(maxOf(Dates.shiftMonth(last.take(7), 1), from.take(7)) + "-01", to).map { dateIn(it, day) }.firstOrNull { it in from..to }
}

/** [first] in order, then what the others add: a bill already listed for the same name within 5 days is not added again. */
internal fun mergeBills(first: List<DatedBill>, vararg more: List<DatedBill>): List<DatedBill> {
    val out = first.toMutableList(); val ids = first.mapTo(HashSet()) { it.bill.id }
    for (list in more) for (b in list) if (b.bill.id !in ids && !alreadyListed(out.map { it.bill }, b.bill)) { out += b; ids += b.bill.id }
    return out
}

/** What each month's list starts from: [bills] is what Zelu lists today (allBills), the rest is where the other dates come from. */
internal class BillSources(
    val bills: List<Reminder>, val rows: List<Row>, val plan: List<FixedItem>, val spotted: List<FixedItem>, val ticked: Set<String>,
    val loans: Map<String, List<Row>>, val mandates: List<Mandate>,
) {
    /** Bills for a month under way or gone by, [from] to [to], with the late ones from before. */
    fun upTo(from: String, to: String): List<DatedBill> {
        val known = bills.filter { it.dueDate <= to }.map { b -> val pay = planPaidBy(b); DatedBill(b, pay?.date, pay) }
        return mergeBills(known, planBillsIn(plan, rows, from, to, ticked), loanBillsPaidIn(loans, from, to), planBillsIn(spotted, rows, from, to, source = "repeat"))
    }

    // A plan's bill is matched by its payee, not its name, so its payment is looked up the same way.
    private fun planPaidBy(b: Reminder): Row? = (if (b.source == "plan") plan else if (b.source == "repeat") spotted else null)
        ?.firstOrNull { b.id == b.source + "-" + it.id.ifBlank { it.payee } + "-" + b.dueDate.take(7) }?.let { FixedPlan.paidBy(it, b.dueDate.take(7), rows) }

    /** Bills to come from [from] to [to]: those already dated, then each repeating one's date in that month. */
    fun next(from: String, to: String): List<Reminder> {
        fun again(b: Reminder): DatedBill? = monthlyDateIn(b.dueDate, from, to)?.takeIf { !b.raw.endsWith("every year") || it.substring(5, 7) == b.dueDate.substring(5, 7) }?.let { DatedBill(b.copy(id = b.id + "@" + it, dueDate = it, done = false)) }
        val live = mandates.filter { it.status == "active" || it.status == "scheduled" }
        val known = bills.filter { it.dueDate in from..to }.map { DatedBill(it) }
        val sms = bills.filter { b -> b.recurring && b.source != "manual" && b.source != "loan" && b.minAmount == null && b.dueDate < from &&
            mandates.none { it.merchant.equals(b.counterparty, true) && it !in live } }.sortedByDescending { it.dueDate }.mapNotNull(::again)
        // Yours are written out only up to the next calendar month, which a payday month to come can run past.
        val yours = bills.filter { it.source == "manual" && it.recurring }.groupBy { billKey(it) }.values.mapNotNull { l -> l.maxByOrNull { it.dueDate } }.filter { it.dueDate < to }.flatMap { b ->
            if (b.raw.endsWith("every week")) generateSequence(Dates.shiftDays(b.dueDate, 7)) { Dates.shiftDays(it, 7) }.takeWhile { it <= to }.filter { it >= from }.map { DatedBill(b.copy(id = b.id + "@" + it, dueDate = it, done = false)) }.toList()
            else if (b.dueDate >= from) emptyList() else listOfNotNull(again(b)) }
        val emis = loans.mapNotNull { (name, rs) ->
            val last = rs.filter { it.direction == Dir.DEBIT }.maxByOrNull { it.date } ?: return@mapNotNull null
            // A loan with no EMI for over two months has probably ended.
            if (Dates.daysBetween(last.date, from) > 100) return@mapNotNull null
            monthlyDateIn(last.date, from, to)?.let { DatedBill(Reminder("loan-$name-$it", it, usualEmiOf(rs), null, name, last.account, false, "EMI loan", "loan")) }
        }
        val auto = live.mapNotNull { m -> val d0 = m.nextDate ?: return@mapNotNull null
            (if (d0 in from..to) d0 else if (d0 < from) monthlyDateIn(d0, from, to) else null)?.let {
                DatedBill(Reminder("auto-${m.key}-$it", it, m.amount ?: 0.0, null, m.merchant, m.account, true, autopayWords(m), "mandate")) } }
        // Paid early (January's rent on 31 December) is no longer to come.
        return mergeBills(known + yours, planBillsIn(plan, rows, from, to, ticked), emis, auto, sms, planBillsIn(spotted, rows, from, to, source = "repeat")).map { it.bill }.filter { !it.done }
    }
}

/**
 * A card's bill to come, before its statement does: the last statement's amount on its usual day, only for days after
 * [monthEnd], the end of the month under way, so a guess never counts in what is safe to spend now. None for a card with no
 * statement yet, with one already due from [from] to [to], or with none for over two months. The real one takes its place.
 */
internal fun cardGuesses(bills: List<Reminder>, today: String, monthEnd: String, from: String, to: String): List<Reminder> =
    bills.filter { dueType(it) == DueType.CARD && it.source != "manual" && it.account.isNotBlank() && it.amount > 0 }.groupBy { it.account }.mapNotNull { (account, all) ->
        val last = all.maxBy { it.dueDate }
        if (all.any { it.dueDate in from..to } || last.dueDate > to || Dates.daysBetween(last.dueDate, today) > 70) return@mapNotNull null
        monthlyDateIn(last.dueDate, from, to)?.takeIf { it > monthEnd }?.let { last.copy(id = "est-$account-$it", dueDate = it, done = false) }
    }

// ---- the last six months of one bill ----

internal fun namesMatch(paid: String, name: String) = FixedPlan.samePayee(paid, name) || paid.trim().length >= 3 && FixedPlan.samePayee(name, paid)

/** The payments that may be this bill's, by name: all that [billHistory] needs. */
internal fun paymentsNamed(bill: Reminder, d: BillData): List<Row> = (bill.counterparty ?: "").trim().let { n -> if (n.length < 3) emptyList() else d.paidTo.filterKeys { namesMatch(it, n) }.values.flatten() }

/** What was paid for [bill] in each of [months] (0 for none): its payments by name near the usual amount, or your ticks for one you typed in. */
internal fun billHistory(bill: Reminder, months: List<String>, rows: List<Row>, marks: Map<String, Boolean>, loan: List<Row> = emptyList()): List<Double> {
    val name = (bill.counterparty ?: "").trim()
    val typed = if (bill.source == "manual") bill.id.removePrefix("man-").substringBefore("-") else null
    return months.map { ym ->
        val paid = if (loan.isNotEmpty()) loan.filter { it.direction == Dir.DEBIT && MonthCycle.monthOf(it.date) == ym && it.amount <= usualEmiOf(loan) * 2.5 }.sumOf { it.amount }
        else rows.filter { r -> r.direction == Dir.DEBIT && name.length >= 3 && MonthCycle.monthOf(r.date) == ym && r.amount in bill.amount * 0.4..bill.amount * 2.5 &&
            namesMatch(r.counterparty ?: "", name) }
            .minByOrNull { kotlin.math.abs(it.amount - bill.amount) }?.amount ?: 0.0
        if (paid > 0 || typed == null) paid else if (marks["man-$typed-$ym"] == true) bill.amount else 0.0
    }
}
