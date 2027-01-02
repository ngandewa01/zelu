package com.koolicream.zelu

// The one bill list of the app. Home's count and safe-to-spend line, Bills and the calendar in Insights all call
// billsBetween(), so a bill is never paid on one screen and late on another. Plain rules; only loadBillData reads the phone.

internal enum class BillStanding { PAID, LATE, DUE }

/** Everything the list is worked out from, as read once by [loadBillData]. */
internal data class BillData(
    val bills: List<Reminder>,              // what Zelu lists today: allBills()
    val rows: List<Row>,
    val marks: Map<String, Boolean>,        // your own ticks: AppState.reminderState
    val today: String,
    val plan: List<FixedItem> = emptyList(), val spotted: List<FixedItem> = emptyList(), val ticked: Set<String> = emptySet(),
    val loans: Map<String, List<Row>> = emptyMap(), val mandates: List<Mandate> = emptyList(),
    val markedOn: Map<String, String> = emptyMap(), val askedOn: Map<String, String> = emptyMap(),
    val extras: BillExtras = BillExtras(),  // what you said about a bill: its reminder, its account, a change, one removed
) {
    /** Money out by who got it, so looking up a bill's payments compares names once each and not once a payment. */
    val paidTo: Map<String, List<Row>> by lazy { rows.filter { it.direction == Dir.DEBIT && it.kind != Kind.IGNORE && !it.counterparty.isNullOrBlank() }.groupBy { it.counterparty!! } }
}

/**
 * The payments that may pay a bill or say which month it was paid in: not those marked "don't count". A loan is the
 * exception when none of its EMIs count: keeping them out of spending doesn't end the loan, so its bill stays.
 */
internal fun payingRows(rows: List<Row>): List<Row> {
    if (rows.none { it.kind == Kind.IGNORE }) return rows
    val counted = rows.mapNotNullTo(HashSet()) { r -> r.counterparty?.takeIf { r.kind != Kind.IGNORE && r.category == "EMI" } }
    return rows.filter { it.kind != Kind.IGNORE || (it.category == "EMI" && it.counterparty !in counted) }
}

/**
 * The bills from [from] to [to], both days included, by due date. The days may be a payday month, a calendar month or several
 * months, gone by, under way or still to come. While today is among them, late bills from before are on the list too, since
 * they are still to pay; ask [BillMonth.dueBetween] for only those with a due date inside. A month to come also has each card's
 * next bill as an estimate ([BillLine.estimate]) until its statement arrives; the month under way never has one.
 */
internal fun billsBetween(d: BillData, from: String, to: String): BillMonth {
    val rows = payingRows(d.rows)
    // A bill you removed doesn't come back because its payments repeat, or an autopay has its name.
    val gone = if (d.extras.gone.isEmpty()) emptyList() else (d.extras.goneNames + d.bills.filter { billKey(it) in d.extras.gone }.mapNotNull { it.counterparty }).map { it.trim() }.filter { it.length >= 3 }.distinct()
    fun removed(name: String) = gone.any { it.equals(name.trim(), ignoreCase = true) || FixedPlan.samePayee(name, it) }
    // A loan's own dates tell its EMIs; that its payments also repeat, maybe under an older amount, adds no second bill.
    fun loanAgain(name: String, amount: Double) = d.loans.isNotEmpty() && loanOfBill(Reminder("", d.today, amount, null, name, "", false, "", "repeat"), d.loans) != null
    val respelled = oldSpellings(d.spotted, rows)
    val found = d.bills.filter { b -> (gone.isEmpty() || (b.source != "repeat" && b.source != "mandate") || !removed(b.counterparty ?: "")) && billKey(b) !in d.extras.gone &&
        !(b.source == "repeat" && (loanAgain(b.counterparty ?: "", b.amount) || respelled.any { b.id.startsWith("repeat-$it-") })) }
    fun one(l: List<DatedBill>) = oneBillEach(l, d.loans, rows) { d.marks[it.id] == true || it.id in d.extras.edits || billKey(it) in d.extras.edits }
    val listed = one(found.map { DatedBill(it) }).map { it.bill }
    val spotted = d.spotted.filter { it.payee !in respelled && !removed(it.payee.ifBlank { it.name }) && !loanAgain(it.payee.ifBlank { it.name }, it.amount) }
    val src = BillSources(withYourChanges(listed, d.extras), rows, d.plan, spotted, d.ticked, d.loans,
        if (gone.isEmpty()) d.mandates else d.mandates.filter { !removed(it.merchant) })
    if (from > d.today) {
        val guesses = cardGuesses(src.bills, d.today, MonthCycle.range(MonthCycle.monthOf(d.today)).second, from, to)
        return withEmisSaid(d, billsNextMonth(withYourChanges(one(src.next(from, to).map { DatedBill(it) }).map { it.bill } + guesses, d.extras).filter { it.dueDate in from..to }, guesses.mapTo(HashSet()) { it.id }, from, to))
    }
    val dated = one(src.upTo(from, to))
    val yours = if (d.extras.gone.isEmpty() && d.extras.edits.isEmpty()) dated else dated.mapNotNull { b -> withYourChanges(listOf(b.bill), d.extras).firstOrNull()?.let { b.copy(bill = it) } }
    val f = BillFacts(yours, rows, d.marks, d.today, d.markedOn, d.askedOn, src.bills)
    return withEmisSaid(d, if (to < d.today) billsPastMonth(f, from, to) else billsThisMonth(f, from, to))
}

/** Each bill told whether it is an EMI: by your word, else by what its payments are filed under. */
private fun withEmisSaid(d: BillData, m: BillMonth): BillMonth {
    var any = false
    val lines = m.all.map { l -> emiSaid(l.bill, d.extras.emi, d).let { e -> if (e == null) l else { any = true; l.copy(bill = l.bill.copy(emi = e)) } } }
    return if (any) BillMonth(lines) else m
}

internal fun BillLine.state(today: String): BillStanding = if (paid) BillStanding.PAID else if (bill.dueDate < today) BillStanding.LATE else BillStanding.DUE

internal fun BillMonth.dueBetween(from: String, to: String): BillMonth = BillMonth(all.filter { it.bill.dueDate in from..to })

/** The count on the Bills tab: late (unless you said "Not yet" today) and due today. */
internal val BillMonth.needYou: Int get() = all.count { it.part == BillPart.LATE || it.part == BillPart.TODAY }

/** Reads what [billsBetween] needs. Call it off the main thread; it goes stale when the payments, bills, ticks or the day change. */
internal fun loadBillData(ctx: android.content.Context, sms: List<Reminder>, all: List<Row>, marks: Map<String, Boolean>, today: String): BillData {
    val rows = payingRows(all)
    val plan = Storage.loadFixedPlan(ctx); val closed = Storage.closedLoans(ctx); val notLoans = LoanExtras.notLoans(ctx)
    val extras = BillNotes.load(ctx)
    return BillData(allBills(ctx, sms, rows, today), rows, marks, today, plan,
        FixedPlan.suggestions(rows, plan, Storage.notFixed(ctx), today.take(7)).map { it.item }, Storage.fixedPaid(ctx),
        findLoans(ctx, rows).filterKeys { it !in closed && it !in notLoans }, Storage.loadMandates(ctx), BillNotes.markedOn(ctx), BillNotes.askedOn(ctx), extras)
}

// ---- a bill's icon ----

private val ICON_WORDS = listOf(
    "Bills" to "electric|electricity|power|bescom|msedcl|mseb|tneb|bses|discom|energy", "shield" to "lic|insurance|policy|premium", "gym" to "gym|fitness|cult|yoga",
    "user" to "help|maid|cook|driver|nanny", "build" to "society|maintenance|apartment", "home" to "rent|flat", "flame" to "gas|lpg|cylinder|mngl|igl",
    "drop" to "milk|dairy", "water" to "water|bwssb", "wifi" to "broadband|wifi|fiber|fibre|jiofiber|internet|hathway|airtel xstream", "tv" to "dth|tata play|prime video|dish",
    "play" to "netflix|hotstar|jiohotstar|sony|zee5|youtube|streaming", "music" to "music|spotify|gaana|saavn", "cloud" to "cloud|icloud|google one|storage",
    "news" to "newspaper|news", "school" to "school|tuition|college|fees", "pill" to "medicine|medicines|pharmacy", "trend" to "sip|mutual|investment",
    "phone" to "mobile|postpaid|prepaid|recharge|phone|airtel|jio|vi|vodafone|bsnl",
).map { (k, w) -> k to Regex("""\b(?:$w)(?![a-z])""") }

/** The name of the bill's line icon in the mock (P.gym, P.flame...). Anything unknown gets the mock's own default, "Bills". */
internal fun billIcon(b: Reminder): String = when (dueType(b)) {
    DueType.CARD -> "card"
    DueType.EMI -> "bank"
    else -> billWord(b) ?: "Bills"
}

/** What a bill's name says it is for, as an icon's name ("Bills" is electricity), or null when it says nothing. */
internal fun billWord(b: Reminder): String? { val name = (b.counterparty ?: "").lowercase(); return ICON_WORDS.firstOrNull { it.second.containsMatchIn(name) }?.first }
