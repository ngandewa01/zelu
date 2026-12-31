package com.koolicream.zelu

// What is known about a bill beside its date and amount: which bill it is from month to month, whether it goes by itself,
// the account it is paid from and how, and what you changed about it. Plain rules, no screen code.

/** What stays the same when a bill comes again, so one reminder, one account and one "Remove" hold for all its months. */
internal fun billKey(b: Reminder): String {
    val id = b.id.substringBefore('@'); val name = (b.counterparty ?: "").lowercase().trim()
    return when {
        b.source == "manual" -> "man-" + id.removePrefix("man-").substringBefore('-')
        b.source == "plan" || b.source == "repeat" -> id.replace(Regex("-\\d{4}-\\d{2}$"), "")
        dueType(b) == DueType.CARD && b.account.isNotBlank() -> "card-" + (AccountBook.numberOf(b.account) ?: b.account.lowercase())
        name.isNotEmpty() -> "name-$name" + (if ('~' in id) id.substring(id.indexOf('~')) else "")   // a second mandate of the same company
        else -> id
    }
}

/** A change you made to a bill Zelu found by itself. [every]: "month", "year" or "once"; null leaves it as found. It holds from the month [since] on. */
internal data class BillEdit(val amount: Double, val day: Int, val every: String? = null, val since: String = "") {
    fun encode() = "$amount;$day;${every ?: ""};$since"
    companion object {
        fun decode(s: String): BillEdit? = s.split(";").let { p -> val a = p.getOrNull(0)?.toDoubleOrNull(); val d = p.getOrNull(1)?.toIntOrNull()
            if (a == null || d == null) null else BillEdit(a, d, p.getOrNull(2)?.ifBlank { null }, p.getOrNull(3) ?: "") }
    }
}

/** What you said about bills, by [billKey] ([nudged]: by bill id; [edits]: by either). [from] holds an account, [CASH] or [SOME_BANK];
 *  [goneNames]: what the removed ones were called, since a removed bill itself is no longer read. */
internal data class BillExtras(val remind: Map<String, Boolean> = emptyMap(), val nudged: Set<String> = emptySet(), val from: Map<String, String> = emptyMap(),
                               val edits: Map<String, BillEdit> = emptyMap(), val gone: Set<String> = emptySet(), val goneNames: Set<String> = emptySet(),
                               /** By name in small letters: whether you said it is an EMI. */ val emi: Map<String, Boolean> = emptyMap())

internal const val CASH = "Cash"
/** "Your bank", for someone Zelu knows no account of. */
internal const val SOME_BANK = "Your bank"

/** The bills as you want them: without the ones you removed, with your own amount and day on the ones you changed. */
internal fun withYourChanges(bills: List<Reminder>, x: BillExtras): List<Reminder> =
    if (x.gone.isEmpty() && x.edits.isEmpty()) bills
    else bills.mapNotNull { b ->
        val key = billKey(b)
        if (key in x.gone) return@mapNotNull null
        val e = x.edits[b.id.substringBefore('@')] ?: x.edits[key] ?: return@mapNotNull b
        val ym = b.dueDate.take(7)
        if (ym < e.since) return@mapNotNull b
        // Now once, or once a year: Zelu's own guesses for the other months go.
        if (e.since.isNotEmpty() && ((e.every == "once" && ym != e.since) || (e.every == "year" && ym.takeLast(2) != e.since.takeLast(2)))) return@mapNotNull null
        b.copy(amount = e.amount, dueDate = ym + "-" + e.day.coerceIn(1, Dates.daysInMonth(ym)).toString().padStart(2, '0'),
            recurring = when (e.every) { null -> b.recurring; "once" -> false; else -> true }, raw = if (e.every == "year" && !b.raw.endsWith(YEARLY)) b.raw + YEARLY else b.raw)
    }
private const val YEARLY = " · every year"

/** Goes out by itself: an EMI, or a live autopay for the same name. */
internal fun goesByItself(b: Reminder, mandates: List<Mandate>): Boolean = b.source == "loan" || b.source == "mandate" || isSpottedEmi(b) ||
    (dueType(b) != DueType.CARD && mandates.any { (it.status == "active" || it.status == "scheduled") && samePayer(it.merchant, b.counterparty) })
private fun samePayer(a: String?, b: String?): Boolean = !a.isNullOrBlank() && !b.isNullOrBlank() && a.trim().equals(b.trim(), ignoreCase = true)

/** The last payment of this bill or of the same bill in an earlier month, or null when none is known. */
internal fun lastPaymentOf(b: Reminder, d: BillData): Row? = when {
    b.source == "loan" -> d.loans[b.counterparty]?.filter { it.direction == Dir.DEBIT }?.maxByOrNull { it.date }
    dueType(b) == DueType.CARD -> d.rows.filter { it.direction == Dir.DEBIT && Reconcile.paysBill(b, it) && !paysAnotherCard(b, it, d.rows) }.maxByOrNull { it.date }
    else -> {
        val item = if (b.source == "plan") d.plan.firstOrNull { b.id.startsWith("plan-" + it.id.ifBlank { it.payee } + "-") } else null
        val name = (item?.payee?.ifBlank { null } ?: b.counterparty ?: "").trim()
        if (name.length < 3) null
        else d.paidTo.filterKeys { FixedPlan.samePayee(it, name) }.values.mapNotNull { l -> l.filter { it.amount in b.amount * 0.4..b.amount * 2.5 }.maxByOrNull { it.date } }.maxByOrNull { it.date }
    }
}

/** The account a bill is paid from: what you said, else the one its message names, else the one its last payment left. Null when unknown. */
internal fun paidFrom(b: Reminder, d: BillData, last: Row?): String? = d.extras.from[billKey(b)]
    // The lender's own notice names the lender's bank, not the one that pays.
    ?: b.account.takeIf { it.isNotBlank() && dueType(b) != DueType.CARD && (last == null || b.source == "loan" || loanOfBill(b, d.loans) == null) && !LoanAccounts.isLoan(it) && LoanAccounts.loanOf(it, d.loans.keys) == null }
    ?: last?.account?.takeIf { it.isNotBlank() && it != "manual" && !LoanAccounts.isLoan(it) }   // a loan's own account pays nothing
        ?.let { if (it.equals("cash", ignoreCase = true)) CASH else it }

/** How it is paid: "UPI", "Card", "Cash", "Autopay" or "Auto-debit", or null when no payment shows it. */
internal fun paidHow(b: Reminder, auto: Boolean, from: String?, last: Row?): String? = when {
    b.source == "loan" || isSpottedEmi(b) -> "Auto-debit"
    auto -> "Autopay"
    from == CASH -> "Cash"
    from != null && isCardAccount(from) -> "Card"
    last == null -> null
    isCardAccount(last.account) -> "Card"
    Regex("\\b(?:UPI|VPA)\\b", RegexOption.IGNORE_CASE).containsMatchIn(last.raw) -> "UPI"
    Regex("\\b(?:NEFT|IMPS|RTGS|net ?banking|NACH|ECS)\\b", RegexOption.IGNORE_CASE).containsMatchIn(last.raw) -> "Bank transfer"
    else -> null
}

/** "HDFC", "HDFC card", "Cash": an account as a bill's line names it. */
internal fun payAccountName(key: String): String = when {
    key == CASH || key == SOME_BANK -> key
    isCardAccount(key) -> cardSaid(AccountBook.bankOf(key) ?: "Credit")
    else -> AccountBook.bankOf(key)?.let(::bankSaid) ?: AccountBook.displayName(key)
}

/** "HDFC, Savings •• 5997", "Cash in hand": the same on the bill's own page. */
internal fun payAccountFull(key: String): String = when {
    key == CASH -> "Cash in hand"
    key == SOME_BANK -> SOME_BANK
    else -> payAccountName(key) + (AccountBook.lastDigits(key)?.takeIf { AccountBook.bankOf(key) != null }?.let { ", " + (when (AccountBook.guessType(key)) { "savings" -> "Savings "; "loan" -> "Loan "; else -> "" }) + "•• $it" } ?: "")
}

/** A bill's name on Bills: "Gym membership", and for a card its bank and last digits, "HDFC card •• 1291". */
internal fun billName(b: Reminder): String {
    if (dueType(b) != DueType.CARD || b.account.isBlank()) return dueName(b)
    return cardSaid(AccountBook.bankOf(b.account) ?: "Credit") + (AccountBook.lastDigits(b.account)?.let { " •• $it" } ?: "")
}

/** An EMI known only from its payments repeating, under a name that doesn't say it is a loan. */
internal fun isSpottedEmi(b: Reminder): Boolean = b.source == "repeat" && dueType(b) == DueType.EMI

/** The payments of such an EMI. */
internal fun emiPayments(b: Reminder, rows: List<Row>): List<Row> =
    rows.filter { it.direction == Dir.DEBIT && it.category == "EMI" && FixedPlan.samePayee(it.counterparty ?: "", b.counterparty ?: "") }

/** Working out a name's category reads many patterns, and a name's answer doesn't change. */
private val SUBSCRIPTIONS = java.util.concurrent.ConcurrentHashMap<String, Boolean>()

/** A subscription (an app or a streaming service), by its payee's category. */
internal fun isSubscriptionBill(b: Reminder): Boolean {
    val n = b.counterparty ?: return false
    return SUBSCRIPTIONS.getOrPut(n) { Classifier.classify(Txn("s", b.dueDate, 100, Dir.DEBIT, n, null, n, "", ""), emptyList()).category.let { it == "Subscriptions" || it == "Entertainment" } }
}

/** Whether a bill's reminder is on: your switch, else on for all but those that go by themselves, as in the mock. */
internal fun remindOn(b: Reminder, auto: Boolean, x: BillExtras, cardSwitch: Boolean = true): Boolean = x.remind[billKey(b)] ?: (cardSwitch && !auto)

/** Whether a reminder for [b] comes [today]. [leads]: the days before that Notifications is set to, empty when bill alerts are off. */
internal fun remindsToday(b: Reminder, today: String, on: Boolean, x: BillExtras, leads: List<Int>, late: (Int) -> Boolean): Boolean {
    val left = Dates.daysBetween(today, b.dueDate)
    // "Remind me" on the bill, or its own switch turned on by you, always brings the day before, whatever Notifications says.
    if ((b.id in x.nudged || x.remind[billKey(b)] == true) && left == 1) return true
    if (b.id in x.nudged && left == 0) return true
    return on && leads.isNotEmpty() && (left in leads || late(left))
}
