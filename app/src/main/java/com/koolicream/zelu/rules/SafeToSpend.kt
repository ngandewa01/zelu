package com.koolicream.zelu

import kotlin.math.floor

/**
 * Safe to spend a day: what is left of the month's plan, minus the bills still to be paid before the month ends, shared over
 * the days left. Card bills are left out, since those spends are already counted in "spent". It is worked out from the plan,
 * never from a bank balance, so it reads the same with and without bank SMS.
 *
 * A bill's money is held back until Zelu sees its payment. Ticking a bill moves no money into "spent", so the tick alone never
 * makes the figure go up, on the day itself or later in the month; when the payment comes in, it takes the bill's place.
 */
internal data class SafeToSpend(
    val left: Double,      // plan minus spent
    val bills: Double,     // bills still due before the month ends
    val billCount: Int,
    val days: Int,         // days after today, at least 1
    val ticked: Double = 0.0,   // of [bills]: ones you ticked as paid, whose payment isn't in "spent" yet
) {
    val rest: Double get() = left - bills
    val perDay: Long get() = floor(rest.coerceAtLeast(0.0) / days).toLong()
    val short: Boolean get() = rest < 0
}

/**
 * Null without a plan. [month] is the bill list of the month under way, [from] to [to].
 * [leaveOutEmis]: EMIs are kept out of the month's spending, so they are kept out of its bills too.
 */
internal fun safeToSpend(plan: Double, spent: Double, month: BillMonth, rows: List<Row>, from: String, to: String, today: String,
                         leaveOutEmis: Boolean = false): SafeToSpend? {
    if (plan <= 0) return null
    val mine = month.all.filter { l -> dueType(l.bill).let { it != DueType.CARD && !(leaveOutEmis && it == DueType.EMI) } && !saysCardBill(l.bill) && l.bill.dueDate <= to }
    val paidBy = tickedPayments(mine, rows, month.all.mapNotNullTo(HashSet()) { it.pay?.id })
    // Ticked last month is last month's money.
    val held = mine.filter { l -> !l.paid || (l.ticked && l.bill.id !in paidBy && (l.paidOn == null || l.paidOn >= from)) }
    return SafeToSpend(plan - spent, held.sumOf { it.bill.amount }, held.size, Dates.daysBetween(today, to).coerceAtLeast(1), held.filter { it.paid }.sumOf { it.bill.amount })
}

/** A card's bill told by someone else than the card's bank, or typed in by you: "Your HDFC card bill" from CRED, "OneCard bill", "Credit card". */
internal fun saysCardBill(b: Reminder): Boolean = b.counterparty?.trim().equals("CRED", ignoreCase = true) || CARD_BILL_SAID.containsMatchIn((b.counterparty ?: "") + " " + b.raw)
private val CARD_BILL_SAID = Regex("""\b(?:credit\s*card|card)\s+(?:bill|dues?|statement|outstanding)\b|\bcredit\s*card\b[^.]{0,24}\bbill\b|\bonecard\b|^\s*[\w ]{0,20}credit\s*card\s*$""", RegexOption.IGNORE_CASE)

/**
 * The payments behind bills you ticked, when the bill list couldn't tell: "House help" is paid to "Sunita K", or this month's
 * electricity came to a little more. Money out to its name for about its amount, or of exactly its amount, from a week before the
 * tick to five days after. By amount alone the one nearest the tick counts, from the day before on; an earlier one only when no
 * other fits. It pays no other bill ([used]), and each is taken once.
 */
internal fun tickedPayments(lines: List<BillLine>, rows: List<Row>, used: Set<String>): Map<String, Row> {
    val ticked = lines.filter { it.ticked && it.paidOn != null }
    if (ticked.isEmpty()) return emptyMap()
    val taken = HashSet(used); val out = HashMap<String, Row>()
    for (l in ticked.sortedBy { it.paidOn }) {
        val on = l.paidOn!!; val a = Dates.shiftDays(on, -1); val z = Dates.shiftDays(on, 5); val week = Dates.shiftDays(on, -7)
        val paise = paiseOf(l.bill.amount); val name = (l.bill.counterparty ?: "").trim()
        val near = rows.filter { it.direction == Dir.DEBIT && it.kind == Kind.EXPENSE && it.date in week..z && it.id !in taken }
        val r = near.filter { name.length >= 3 && it.amount in l.bill.amount * 0.5..l.bill.amount * 1.5 && namesMatch(it.counterparty ?: "", name) }.minByOrNull { kotlin.math.abs(it.amount - l.bill.amount) }
            ?: near.filter { it.paise == paise }.let { l -> l.filter { it.date >= a }.minByOrNull { it.date } ?: l.singleOrNull() } ?: continue
        taken += r.id; out[l.bill.id] = r
    }
    return out
}
