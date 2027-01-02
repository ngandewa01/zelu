package com.koolicream.zelu

// How the Bills page is laid out, as in the approved mock ("Zelu, all screens", 4): one or two bills to pay one under the other, three
// or more in a row that slides sideways, and what is paid in one card that opens in groups. Plain rules, no screen code.

/** The bills still to pay in the order of their tickets: late, today, this week, then later; the soonest first in each. */
internal fun ticketOrder(left: List<BillLine>): List<BillLine> = left.filter { !it.paid }.sortedBy { it.part.ordinal }

/** From this many on the tickets stand side by side. */
internal const val ROW_FROM = 3
/** Up to this many, dots say which one is in front; more are said in figures. */
internal const val ROW_DOTS = 10

/** A month with bills, all of them paid: no sum, no "nothing left" and no bar. */
internal val BillMonth.allPaid: Boolean get() = all.isNotEmpty() && left.isEmpty()

/**
 * What each bill is called on its ticket: a card's is "HDFC card bill", a loan's "Asha Finance EMI", so neither reads as a second card or
 * loan. Two cards of one bank keep their last digits.
 */
internal fun ticketNames(bills: List<Reminder>): Map<String, String> {
    val cards = bills.filter { dueType(it) == DueType.CARD }.groupBy { billName(it).substringBefore(" ••") }.mapValues { (_, l) -> l.mapTo(HashSet()) { AccountBook.lastDigits(it.account) ?: it.account }.size }
    return bills.associate { b -> val name = billName(b)
        b.id to when (dueType(b)) {
            DueType.CARD -> (if ((cards[name.substringBefore(" ••")] ?: 0) > 1) name.replace("•• ", "••\u00A0") else name.substringBefore(" ••")).let { if (it.endsWith("bill", true)) it else "$it bill" }
            DueType.EMI -> if (SAYS_LOAN.containsMatchIn(name)) name else "$name EMI"
            else -> name
        } }
}
private val SAYS_LOAN = Regex("""(?i)\b(?:loan|emi)\b""")

/** What a paid bill belongs to. */
internal enum class PaidGroup(val title: String, val icon: String) {
    LOANS("Loans and cards", "bank"), HOME("Home", "home"), PHONE("Phone and TV", "wifi"), CLASSES("Gym and classes", "gym"),
    COVER("Insurance and savings", "shield"), OTHER("Other bills", "Bills")
}

/** Its group, by the same words its icon goes by. */
internal fun paidGroup(b: Reminder): PaidGroup = when (dueType(b)) {
    DueType.CARD, DueType.EMI -> PaidGroup.LOANS
    else -> when (billWord(b)) {
        "Bills", "user", "build", "home", "flame", "drop", "water", "news" -> PaidGroup.HOME
        "phone", "wifi", "tv", "play", "cloud" -> PaidGroup.PHONE
        "music" -> if (isSubscriptionBill(b)) PaidGroup.PHONE else PaidGroup.CLASSES
        "gym", "school" -> PaidGroup.CLASSES
        "shield", "trend" -> PaidGroup.COVER
        else -> if (isSubscriptionBill(b)) PaidGroup.PHONE else PaidGroup.OTHER
    }
}

/** The paid bills in their groups, in the groups' order; each bill is in exactly one. */
internal fun <T> paidGroups(paid: List<T>, bill: (T) -> Reminder): List<Pair<PaidGroup, List<T>>> = paid.groupBy { paidGroup(bill(it)) }.toSortedMap().map { it.key to it.value }

/** On the list of every bill to pay: "5 days late", "Today", "Wed 23 Dec". */
internal fun dueWord(due: String, today: String): String = when (val n = Dates.daysBetween(today, due)) {
    0 -> "Today"
    else -> if (n < 0) plural(-n, "day", "days") + " late" else homeDay(due)
}

// ---- cards and loans ----

/** After this long without a payment or a bill a card is an old one: "Not used since March". */
private const val OLD_CARD = 60

/** Whether a card has had neither a bill nor a payment for a while. */
internal fun isOldCard(c: CreditCard, bill: CardBill?, today: String): Boolean = bill == null && c.lastUsed != null && Dates.daysBetween(c.lastUsed, today) > OLD_CARD

/** "Not used since March", and with the year when it was another one. */
internal fun oldCardWords(lastUsed: String, today: String): String = "Not used since " + Dates.monthLong(lastUsed.take(7)).substringBefore(' ') + if (lastUsed.take(4) == today.take(4)) "" else " " + lastUsed.take(4)

/** The loans as they stand side by side: those to pay first, then the paid ones, each by its next day. */
internal fun loansInOrder(loans: List<FoundLoan>): List<FoundLoan> = loans.sortedWith(compareBy<FoundLoan> { when (it.now) { LoanNow.LATE -> 0; LoanNow.SOON, LoanNow.DUE -> 1; LoanNow.PAID -> 2; LoanNow.UNKNOWN -> 3; LoanNow.QUIET -> 4 } }.thenBy { it.due ?: "9" })

/** Under a loan's name: "Loan, 5 EMIs seen". */
internal fun loanSeen(l: FoundLoan): String = (if (l.sub == "EMI") "Loan" else l.sub) + when { l.seen > 0 -> ", " + plural(l.seen, "EMI seen", "EMIs seen"); l.now == LoanNow.UNKNOWN -> ", EMI not in your SMS yet"; else -> "" }

/** Over a loan's EMI: when it is due, or when the next one goes. [open]: still to pay, so the words stand on a label. */
internal data class LoanDue(val words: String, val open: Boolean, val late: Boolean)
internal fun loanDue(l: FoundLoan, today: String): LoanDue = when (l.now) {
    LoanNow.PAID -> { val next = l.due?.takeIf { it > today }?.let(::homeDay)
        LoanDue(when { l.paidOn == today -> if (next == null) "Paid today" else "Paid, next $next"; next != null -> "Next $next"; l.paidOn != null -> "Paid " + dayMonth(l.paidOn); else -> "Paid" }, false, false) }
    LoanNow.DUE, LoanNow.SOON -> LoanDue(cardDueWords(l.due!!, today), true, false)
    LoanNow.LATE -> LoanDue(cardDueWords(l.due!!, today), true, true)
    LoanNow.QUIET -> LoanDue(l.paidOn?.let { "Last EMI " + dayMonth(it) } ?: "No EMI lately", false, false)
    LoanNow.UNKNOWN -> LoanDue("", false, false)
}

/** What all loans take in a month. One that has gone quiet takes nothing; one whose EMI isn't known yet is said. [amount] turns a sum into text. */
internal fun loansTogether(loans: List<FoundLoan>, amount: (Double) -> String): String {
    val known = loans.filter { it.now != LoanNow.QUIET && it.emi != null }; val unknown = loans.count { it.now != LoanNow.QUIET && it.emi == null }
    if (known.isEmpty()) return if (unknown > 0) "EMIs not in your SMS yet" else "No EMI lately"
    return amount(known.sumOf { it.emi!! }) + " a month" + (if (known.size > 1) " together" else "") + if (unknown > 0) ", $unknown not known yet" else ""
}

/** Under the card stack, as on the approved page: "Minimum ₹500", "Paid today", "Paid 7 Dec", "Not used since March" or "No bill yet". */
internal fun stackWords(c: CreditCard, b: CardBill?, today: String, amount: (Double) -> String): String = when {
    b == null -> if (c.lastUsed != null && isOldCard(c, null, today)) oldCardWords(c.lastUsed, today) else "No bill yet"
    b.paid -> b.face.line.paidOn?.let { if (it == today) "Paid today" else "Paid " + dayMonth(it) } ?: "Bill paid"
    else -> cardBillWords(b, today, amount)
}
