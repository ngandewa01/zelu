package com.koolicream.zelu

// Which payment settles which bill: plain rules, no screen code. Moved here from the old Dues page as they were.

// Bills that look paid from the payments themselves: a debit to the same payee for the same amount within ±5 days of
// the due date, or a card bill payment landing on that card up to 25 days before. Each payment is used at most once.
internal fun autoSettledReminders(reminders: List<Reminder>, rows: List<Row>): Set<String> =
    matchedPayments(reminders, rows).keys + replacedCardBills(reminders)

/** Bill id to the payment that settles it, for bills that look paid from the payments themselves. */
internal fun matchedPayments(reminders: List<Reminder>, rows: List<Row>): Map<String, Row> {
    val used = HashSet<String>()
    val matched = LinkedHashMap<String, Row>()
    reminders.sortedBy { it.dueDate }.forEach { r ->
        val cp = r.counterparty?.lowercase()?.trim().orEmpty()
        val card = Reconcile.isCardBill(r)
        // A bank's card bill often has no name, only the card; any other bill needs one to be matched.
        if (cp.isEmpty() && !(card && r.account.isNotBlank())) return@forEach
        val window = (-5..5).map { Dates.shiftDays(r.dueDate, it) }.toSet()
        // A card bill is paid onto the card itself ("Payment received on your ICICI Credit Card XX1291"),
        // often a couple of weeks before the due date.
        val cardWindow = (-25..5).map { Dates.shiftDays(r.dueDate, it) }.toSet()
        val debit = rows.firstOrNull { row ->
            row.id !in used &&
                (row.kind == Kind.EXPENSE || row.kind == Kind.TRANSFER || row.kind == Kind.INVEST) &&
                kotlin.math.abs(row.amount - r.amount) < 1.0 && run {
                    val rc = row.counterparty?.lowercase()?.trim()
                    // Shopping at a card's brand ("Amazon Pay" on an Amazon Pay card's bill) is not its payment: for a card
                    // bill the payee has to be a card, and the money can't come from a card.
                    val byName = cp.isNotEmpty() && window.contains(row.date) && !rc.isNullOrEmpty() && (rc == cp || rc.contains(cp) || cp.contains(rc)) &&
                        (!card || (CARD_PAYEE.containsMatchIn(rc) && !isCardAccount(row.account)))
                    byName || (cardWindow.contains(row.date) && r.account.isNotBlank() && row.account == r.account && row.category == "Card bill")
                }
        }
        if (debit != null) { used.add(debit.id); matched[r.id] = debit }
    }
    return matched
}

private val CARD_PAYEE = Regex("""\b(?:card|cc|cred)\b""")
private val CARD_IN_TEXT = Regex("""\b(?:card|cc)\b[^0-9.\n]{0,24}?(?:[x*•.]+\s*)?(\d{4})\b""", RegexOption.IGNORE_CASE)

/** "HDFC CC 1291": an account that is a credit card. */
internal fun isCardAccount(a: String): Boolean = a.contains(" CC ") || a.startsWith("CC ") || a.endsWith(" CC")

/**
 * Whether the card-bill payment [d] was for another card than [bill]'s: it was itself a spend on a card, its text names other
 * cards only, or the same amount landed on another card within 3 days and not on this one. With no sign either way it is
 * not another card's, so a payment that says nothing still counts as before.
 */
internal fun paysAnotherCard(bill: Reminder, d: Row, rows: List<Row>): Boolean {
    if (isCardAccount(d.account)) return true
    val mine = bill.account.filter { it.isDigit() }.takeLast(4)
    if (mine.length < 4) return false
    val named = CARD_IN_TEXT.findAll(d.raw + " " + (d.counterparty ?: "")).map { it.groupValues[1] }.toSet()
    if (named.isNotEmpty()) return mine !in named
    val landed = rows.filter { it.direction == Dir.CREDIT && it.category == "Card bill" && isCardAccount(it.account) &&
        kotlin.math.abs(it.amount - d.amount) < 1.0 && kotlin.math.abs(Dates.daysBetween(d.date, it.date)) <= 3 }
    return landed.isNotEmpty() && landed.none { it.account.filter { c -> c.isDigit() }.takeLast(4) == mine }
}

/** A card's newer statement replaces the older one (it carries over anything unpaid), so an older bill for the same card
 *  no longer shows as due or overdue next to it. Replaced is not the same as paid: nobody may have paid it. */
internal fun replacedCardBills(reminders: List<Reminder>): Set<String> {
    val replaced = HashSet<String>()
    fun isCard(r: Reminder) = r.minAmount != null || r.account.contains(" CC ") || r.account.startsWith("CC ") || r.account.endsWith(" CC")
    reminders.filter { isCard(it) && it.account.isNotBlank() }.groupBy { it.account }.values.forEach { bills ->
        val latest = bills.maxOf { it.dueDate }
        bills.filter { it.dueDate < latest }.forEach { replaced.add(it.id) }
    }
    return replaced
}

// A card's bill to show: the oldest unpaid one, overdue included (up to 45 days late), settled the same way as on Dues.
internal fun cardDue(account: String, reminders: List<Reminder>, state: Map<String, Boolean>, paid: Set<String>): Reminder? {
    val last4 = account.takeLast(4)
    val from = Dates.shiftDays(Dates.today(), -45)
    return reminders.filter { r -> r.account.takeLast(4) == last4 && r.dueDate >= from && !(state[r.id] ?: (r.done || r.id in paid)) }
        .minByOrNull { it.dueDate }
}

/** A live monthly autopay whose debit didn't come: the latest due date at least 10 days ago with no payment to that
 *  merchant (up to its amount) from 5 days before it, and no newer message about it. Gives that date and the last debit seen. */
internal fun missedDebit(md: Mandate, rows: List<Row>, today: String): Pair<String, String?>? {
    val d0 = md.nextDate ?: return null
    val cutoff = Dates.shiftDays(today, -10)
    if (d0 > cutoff) return null
    var due = d0; var g = 0
    while (g++ < 36) {
        val ym = Dates.shiftMonth(due.take(7), 1)
        val nxt = ym + "-" + minOf(d0.substring(8, 10).toInt(), Dates.daysInMonth(ym)).toString().padStart(2, '0')
        if (nxt > cutoff) break
        due = nxt
    }
    if (Dates.fmtMs(md.lastMs) >= due) return null
    val word = md.merchant.lowercase().split(Regex("[^a-z0-9]+")).firstOrNull { it.length >= 3 } ?: return null
    val cap = (md.amount ?: Double.MAX_VALUE) + 1.0
    val hits = rows.filter { it.kind == Kind.EXPENSE && it.amount <= cap && (it.counterparty ?: "").lowercase().contains(word) }
    if (hits.any { it.date >= Dates.shiftDays(due, -5) }) return null
    return due to hits.maxOfOrNull { it.date }
}
