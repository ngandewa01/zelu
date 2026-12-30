package com.koolicream.zelu

// How Payments writes things: names, amounts, accounts and the line under an amount that says why it counts differently.

/** A payment's own amount: paise only when it has some. */
internal fun payMoney(paise: Long): String = moneyExact(paise / 100.0)

/** The name on the row. A move between your own accounts says where the money went. */
internal fun payName(i: PayItem, accounts: PayAccounts? = null): String {
    val r = i.row
    if (i.type == PayType.MOVE && accounts != null && i.to.isNotBlank() && i.otherSide != null && !i.titled) return "Moved to " + accounts.short(i.to)
    return r.counterparty?.takeIf { it.isNotBlank() }?.let { niceName(it) } ?: when (i.type) {
        PayType.MOVE -> r.category.ifBlank { "Transfer" }
        PayType.IN -> "Money in"
        PayType.OUT -> if (r.account.contains(" CC")) "Card payment" else "Payment"
    }
}

/** The quiet line under the name; null for one still to name. */
internal fun payMeta(i: PayItem, accounts: PayAccounts): String? = when {
    i.unnamed -> null
    i.type == PayType.MOVE -> if (i.from.isNotBlank() && i.to.isNotBlank()) accounts.short(i.from) + " to " + accounts.short(i.to) else i.row.category.ifBlank { "Transfer" }
    i.type == PayType.IN -> if (i.row.kind == Kind.REFUND) "Refund" else if (i.row.kind == Kind.BORROWED) "Borrowed" else "Received"
    i.row.kind == Kind.LENT -> "Lent"
    else -> catName(i.category)
}

internal fun payTagWords(i: PayItem): String? = when (i.tag) {
    PayTag.DUPLICATE -> "Duplicate"
    PayTag.SPLIT -> "Split " + i.ways + " ways"
    PayTag.REFUNDED -> "Refunded " + payMoney(i.refunded)
    PayTag.REFUND_LINKED -> "Refund linked"
    PayTag.OUT_OF_BUDGET -> "Out of budget"
    PayTag.NOT_COUNTED -> "Not counted"
    null -> null
}

/** The sentence on the payment's page. [twin]: the time of the payment a duplicate repeats, when it can be told. */
internal fun payTagLine(i: PayItem, twin: String?): String? = when {
    i.tag == PayTag.DUPLICATE -> "Marked as a duplicate" + (if (twin.isNullOrEmpty()) "" else " of the $twin payment") + ". Not counted."
    i.refunded > 0 -> "Refund of " + payMoney(i.refunded) + " linked, so " + payMoney((i.out - i.refunded).coerceAtLeast(0)) + " counts."
    i.tag == PayTag.REFUND_LINKED -> "Linked to a payment, so it isn’t counted as money in."
    i.tag == PayTag.OUT_OF_BUDGET -> "Kept out of budget. Not in your totals."
    i.tag == PayTag.NOT_COUNTED || (i.tag == PayTag.SPLIT && i.type == PayType.OUT && !i.counts) -> "Left out of your totals."
    else -> null
}

/** How it was paid when that isn't UPI, a card or cash: "NEFT", "Auto-debit". */
internal fun payHow(raw: String): String? = HOWS.firstOrNull { it.second.containsMatchIn(raw) }?.first
private val HOWS = listOf("NEFT" to "neft", "IMPS" to "imps", "RTGS" to "rtgs", "Auto-debit" to "nach|ach|ecs|e-?mandate|auto-?pay|auto-?debit", "ATM" to "atm", "Cheque" to "cheque|chq")
    .map { (n, w) -> n to Regex("\\b(?:$w)\\b", RegexOption.IGNORE_CASE) }

/** Account names as the mock writes them: the bank's name alone, with its number only when two would read the same. */
internal class PayAccounts(all: Collection<String>, private val typeOf: (String) -> String = { AccountBook.guessType(it) }) {
    private val names: Map<String, String> = run {
        val plain = all.filter { it.isNotBlank() }.distinct().associateWith { bare(it) }
        val twice = plain.values.groupingBy { it }.eachCount().filterValues { it > 1 }.keys
        plain.mapValues { (k, n) -> if (n in twice) AccountBook.numberOf(k)?.let { "$n $it" } ?: n else n }
    }
    private fun bare(k: String): String {
        if (isCash(k)) return "Cash"
        val b = payBank(AccountBook.bankOf(k) ?: return AccountBook.displayName(k))
        return if (typeOf(k) == "card" && !b.contains("card", ignoreCase = true)) "$b card" else b
    }
    val keys: Set<String> get() = names.keys
    fun short(k: String): String = names[k] ?: bare(k)
    /** "Your bank, Savings •• 0000", "Credit card, •• 0000", "Cash in hand". */
    fun full(k: String): String {
        if (isCash(k)) return "Cash in hand"
        val number = AccountBook.numberOf(k)?.let { "•• $it" }
        val type = when (typeOf(k)) { "savings" -> "Savings"; "loan" -> "Loan"; "fd" -> "Fixed deposit"; "rd" -> "Recurring deposit"; "debit" -> "Debit card"; else -> null }
        if (AccountBook.bankOf(k) == null) return AccountBook.displayName(k)
        return bare(k) + (listOfNotNull(type, number).joinToString(" ").let { if (it.isEmpty() || number == null) "" else ", $it" })
    }
    private fun isCash(k: String) = k.equals("cash", ignoreCase = true)
}

/** A bank as people say it. The app keeps short codes, and some of those are ordinary words: "YES 1234" is Yes Bank, "BOI 1234" Bank of India. */
internal fun payBank(code: String): String = BANKS_SAID[code.trim().uppercase()]
    ?: code.takeIf { it.length <= 4 || it != it.uppercase() || it in setOf("ICICI") } ?: code.lowercase().split(" ").joinToString(" ") { w -> w.replaceFirstChar { it.uppercase() } }
private val BANKS_SAID = mapOf("YES" to "Yes Bank", "UNION" to "Union Bank", "INDIAN" to "Indian Bank", "CENTRAL" to "Central Bank", "FEDERAL" to "Federal Bank", "CANARA" to "Canara Bank",
    "BOI" to "Bank of India", "BOB" to "Bank of Baroda", "BOM" to "Bank of Maharashtra", "AU" to "AU Bank", "AXIS" to "Axis", "INDUSIND" to "IndusInd", "BANDHAN" to "Bandhan Bank",
    "SARASWAT" to "Saraswat Bank", "SURYODAY" to "Suryoday Bank", "UTKARSH" to "Utkarsh Bank", "NAINITAL" to "Nainital Bank", "DHANLAXMI" to "Dhanlaxmi Bank", "ONECARD" to "OneCard", "UCO" to "UCO Bank")

/** "12th", "1st". */
internal fun nth(n: Int): String = "$n" + if (n % 100 in 11..13) "th" else when (n % 10) { 1 -> "st"; 2 -> "nd"; 3 -> "rd"; else -> "th" }

/** The last visit in the shop page's facts: "Today", "Yesterday", "18 Dec", "18 Dec ’25". */
internal fun payLast(date: String, today: String): String = when (date) {
    today -> "Today"; Dates.shiftDays(today, -1) -> "Yesterday"
    else -> dayMonth(date) + if (date.take(4) != today.take(4)) " ’" + date.substring(2, 4) else ""
}
/** "December", with the year when it isn't this one. */
internal fun payMonth(m: String, today: String): String = Dates.monthLong(m) + if (m.take(4) != MonthCycle.monthOf(today).take(4)) " " + m.take(4) else ""

/** A bank message with its amounts dotted out, for when amounts are hidden. */
internal fun withoutAmounts(raw: String): String = AMOUNT_IN_TEXT.replace(raw, HOME_MASK)
private val AMOUNT_IN_TEXT = Regex("""(?:\b(?:rs|inr)\b\.?|₹)\s*\d[\d,]*(?<!,)(?:\.\d+)?""", RegexOption.IGNORE_CASE)
