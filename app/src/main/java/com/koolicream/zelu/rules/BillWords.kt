package com.koolicream.zelu

// Every line of text on the Bills screen, word for word as in the approved mock (design/mock/final.html). No screen code.

private fun monthWord(month: String): String = Dates.monthLong(month).substringBefore(' ') + (if (billMonthsApart(month, Dates.todayMonth()) >= 12) " " + month.take(4) else "")

/** Whole months from [a] to [b] ("2026-03" to "2027-01" is 10). */
internal fun billMonthsApart(a: String, b: String): Int = monthIndex(b) - monthIndex(a)
private fun monthIndex(m: String): Int = m.take(4).toInt() * 12 + m.substring(5, 7).toInt()

/** The furthest month back (as a negative count from [now]) that any of these days ("2026-03-14") falls in: at least one back, at most 24. */
internal fun billsOldest(days: Sequence<String>, now: String): Int {
    val first = days.filter { it.length >= 7 && it[4] == '-' }.map { it.take(7) }.minOrNull() ?: return -1
    return -billMonthsApart(first, now).coerceIn(1, 24)
}

/** The three lines at the top. [amount] turns a sum into text, hidden or not. */
internal data class BillHead(val label: String, val sum: Double, val sub: String)

internal fun headOfThisMonth(m: BillMonth, month: String, amount: (Double) -> String) = BillHead("Left to pay in " + monthWord(month), m.leftSum,
    if (m.all.isEmpty()) "" else amount(m.paidSum) + " paid, " + if (m.left.isEmpty()) "nothing left" else plural(m.left.size, "bill", "bills") + " left")
internal fun headOfPastMonth(m: BillMonth, month: String) = BillHead("Paid in " + monthWord(month), m.paidSum, plural(m.paid.size, "bill", "bills"))
internal fun headOfNextMonth(m: BillMonth, month: String) = BillHead("Due in " + monthWord(month), m.leftSum,
    m.left.firstOrNull()?.let { plural(m.left.size, "bill", "bills") + ", first on " + homeDay(it.bill.dueDate) } ?: "")

internal enum class ChitAct(val label: String) { PAID("Mark paid"), YES_PAID("Yes, it’s paid"), NOT_YET("Not yet"), REMIND("Remind me"), REMINDER_SET("Reminder set"), CARD_PAID("Paid"), PAY("Pay") }

/** What one ticket says. [warn]: the line under the name is in the warning colour. [bigStub]: the stub shows days, not an amount. */
internal data class ChitText(val title: String, val sub: String, val warn: Boolean, val acts: List<ChitAct>, val bigStub: Boolean, val stub: String, val stubLabel: String)

/**
 * The ticket of an unpaid bill. [from]: the account it is paid from ("Cash" for cash), or null when Zelu doesn't know it, and then
 * the line says when it is due. [byHand]: nothing ticks it off by itself (typed in, paid in cash, or no bank SMS), so once late it asks.
 * [payable]: Zelu knows the UPI ID it is paid to, so it has Pay.
 */
internal fun chitText(l: BillLine, today: String, name: String, from: String?, auto: Boolean, byHand: Boolean, reminded: Boolean, payable: Boolean = false, amount: (Double) -> String): ChitText {
    val b = l.bill; val days = Dates.daysBetween(today, b.dueDate); val card = dueType(b) == DueType.CARD
    val cash = from == "Cash"; val ask = days < 0 && (byHand || cash)
    val sub = when {
        ask -> "Due " + dayMonth(b.dueDate)
        card -> amount(b.amount) + " due " + homeDay(b.dueDate) + (b.minAmount?.let { ", minimum " + amount(it) } ?: "")
        days < 0 -> "Not marked paid"
        from == null -> if (days == 0) "Due today" else "Due " + homeDay(b.dueDate)
        else -> (if (auto) "Autopay from " else "From ") + from
    }
    val acts = when {
        ask -> listOf(ChitAct.YES_PAID, ChitAct.NOT_YET)
        card -> listOf(if (reminded) ChitAct.REMINDER_SET else ChitAct.REMIND, ChitAct.CARD_PAID)
        payable && !cash && !auto -> listOf(ChitAct.PAID, ChitAct.PAY)
        else -> listOf(ChitAct.PAID)
    }
    val big = card && days > 0
    return ChitText(if (ask) "Did you pay $name?" else name, sub, !ask && days < 0 && !card, acts, big, if (big) "$days" else amount(b.amount), when {
        big -> if (days == 1) "day" else "days"
        days < 0 -> "${-days} " + if (days == -1) "day late" else "days late"
        days == 0 -> "today"; days == 1 -> "tomorrow"
        else -> homeDay(b.dueDate).substringBefore(' ') + " " + b.dueDate.substring(8, 10).toInt()
    })
}

/** Under a paid bill's amount: the day it was paid. Without one it says when it was due, never a made-up day. */
internal fun paidLine(l: BillLine, outOfBudget: Boolean): String =
    (l.paidOn?.let { dayMonth(it) } ?: ("Due " + dayMonth(l.bill.dueDate))) + if (outOfBudget) ", out of budget" else ""

/** A bill's own page: when it is due or was paid. */
internal fun pageWhen(l: BillLine, today: String): String {
    val b = l.bill; val days = Dates.daysBetween(today, b.dueDate)
    return when {
        l.paid -> l.paidOn?.let { "Paid " + dayMonth(it) } ?: ("Paid, due " + dayMonth(b.dueDate))
        days < 0 -> "Not marked paid, due " + dayMonth(b.dueDate)
        days == 0 -> "Due today"; days == 1 -> "Due tomorrow"; else -> "Due " + homeDay(b.dueDate)
    }
}

/** "Every month on the 29th". [seenMonths]: in how many months it was paid, which tells a repeating biller from a one-off. */
internal fun repeatWords(b: Reminder, seenMonths: Int = 0): String {
    val d = b.dueDate.substring(8, 10).toInt()
    val every = b.raw.substringAfter(':', "").toIntOrNull()?.takeIf { b.source == "plan" || b.source == "repeat" }
    return when {
        b.raw.endsWith("every week") -> "Every week"
        b.raw.endsWith("every year") || every == 12 -> "Every year, " + dayMonth(b.dueDate)
        every != null && every > 1 -> "Every $every months on the $d" + ordinal(d)
        b.recurring || every != null || b.source == "loan" || seenMonths > 1 -> "Every month on the $d" + ordinal(d)
        else -> "Once"
    }
}

/** The day a reminder for [due] comes: the day before, or tomorrow when that has gone by. */
internal fun remindDay(due: String, today: String): String = maxOf(Dates.shiftDays(due, -1), Dates.shiftDays(today, 1))
