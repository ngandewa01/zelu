package com.koolicream.zelu

import java.util.Calendar
import java.util.GregorianCalendar

/** One bank card on Home. [balance] is null when no message has said one yet and none was typed. [about]: Zelu counted it on from the bank's last figure. */
internal data class BankCard(val key: String, val name: String, val sub: String, val letters: String, val balance: Double?, val foot: String, val about: Boolean = false)

internal const val ADD_BANK_FOOT = "Balance from SMS, or enter it yourself"

/**
 * The bank cards, fullest first. A balance is what the account's own page says (see [bankNow]): the bank's last figure, or, after
 * payments since, what Zelu counts from it, with "about" and the bank's figure and day under it. One you typed moves with the
 * payments you add after it, and then the card says it is counted from your entries.
 *
 * @param typedAt when each balance you typed was typed: one of these on a balance means it is yours, not the bank's
 * @param types account to its type, as set on Linked accounts
 */
internal fun bankCards(balances: Map<String, Pair<Double, Long>>, typedAt: Set<Long>, types: Map<String, String>, hidden: Set<String>,
                       rows: List<Row>, cashName: String, today: String): List<BankCard> {
    val used = rows.asSequence().filter { it.kind == Kind.EXPENSE }.map { it.account }.toSet()
    val loans = LoanAccounts.named(rows); val live = rows.mapTo(HashSet()) { it.account }
    fun isCash(k: String) = k.equals(cashName, ignoreCase = true) || k.equals("cash", ignoreCase = true)
    return (balances.keys + used).filter { k ->
        k.isNotBlank() && k != "manual" && k !in hidden && AccountBook.guessType(k) == "savings" &&
            types[k].let { it == null || it == "" || it == "savings" || it == "debit" || it == "other" } && !(isCash(k) && k !in balances) &&
            (k in live || LoanAccounts.loanOf(k, loans) == null)
    }.map { k ->
        val bal = balances[k]
        val typed = bal != null && bal.second in typedAt
        val now = bankNow(k, bal, typed, rows, today)
        val foot = when {
            now == null -> ADD_BANK_FOOT
            isCash(k) || (typed && now.about) -> "Counted from your entries"
            typed -> "Balance you entered, " + dayMonth(Dates.fmtMs(now.wordMs))
            now.about -> "Bank said " + money(now.word) + " " + bookWhen(now.wordMs, today)
            else -> "Updated " + updatedWhen(now.wordMs, today)
        }
        if (isCash(k)) BankCard(k, "Cash", "In hand", "₹", now?.rupees, foot)
        else {
            val name = AccountBook.bankOf(k)?.let(::bankSaid) ?: AccountBook.displayName(k)
            BankCard(k, name, "Savings" + (AccountBook.lastDigits(k)?.let { " •• $it" } ?: ""), tileLetters(name), now?.rupees, foot, now?.about == true && !typed)
        }
    }.sortedByDescending { it.balance ?: Double.NEGATIVE_INFINITY }
}

/** "1:05 PM" today, then "yesterday", then "Mon 28 Dec". */
internal fun updatedWhen(ms: Long, today: String): String {
    val d = Dates.fmtMs(ms)
    if (d == Dates.shiftDays(today, -1)) return "yesterday"
    if (d != today) return homeDay(d)
    val c = GregorianCalendar(Dates.IST).apply { timeInMillis = ms }
    val h = c.get(Calendar.HOUR_OF_DAY)
    return (if (h % 12 == 0) 12 else h % 12).toString() + ":" + c.get(Calendar.MINUTE).toString().padStart(2, '0') + if (h < 12) " AM" else " PM"
}
