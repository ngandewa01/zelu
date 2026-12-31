package com.koolicream.zelu

import kotlin.math.max

// The credit cards at the top of Bills: which ones Zelu knows, what each was used for this month, and its bill. Plain rules, no
// screen code. Nothing here is added to any total: a card's payments are already in the month's spending.

/** What a card was used for: a category, its money and its part of the card's spending. */
internal data class CardCat(val name: String, val spent: Double, val share: Double)

/**
 * One credit card. [keys]: every label its messages gave it, [key] the main one. [spent] and [cats]: the month under way, by the
 * same rule as Spent. [limitTotal] and [limitLeft] are the bank's words only; [limitTyped]: you typed what is left yourself.
 * A limit of your own is kept apart ([CardLimits]) and is never put in these.
 */
internal data class CreditCard(
    val key: String, val keys: Set<String>, val name: String, val last4: String?, val network: String,
    val spent: Double, val payments: Int, val cats: List<CardCat>, val usual: Double,
    val limitTotal: Double?, val limitLeft: Double?, val limitTyped: Boolean, val lastUsed: String?,
) {
    /** "HDFC card •• 1291". */
    val fullName: String get() = name + (last4?.let { " •• $it" } ?: "")
    fun owns(account: String): Boolean = account in keys || (account.isNotBlank() && isCardAccount(account) && keys.any { sameCard(it, account) })
}

/** They give cards and nothing else, so their name alone says it is one. */
private val ONLY_CARDS = setOf("AMEX", "ONECARD", "SBICARD")

/** Two labels of one card: the same number, and the same bank unless one of them names none. */
internal fun sameCard(a: String, b: String): Boolean {
    if (a == b) return true
    val x = AccountBook.numberOf(a) ?: return false; val y = AccountBook.numberOf(b) ?: return false
    val short = minOf(x.length, y.length)
    if (short < 3 || x.takeLast(short) != y.takeLast(short)) return false
    val p = AccountBook.bankOf(a); val q = AccountBook.bankOf(b)
    return p == null || q == null || p.equals(q, ignoreCase = true)
}

/**
 * Every credit card Zelu knows: from payments, from bill messages, from messages that only tell a limit, and accounts you marked as
 * a card. Not those you hid, removed or joined into another account ([out]), nor ones you said are something else ([types]).
 *
 * @param counted the payments that count as spending, as every other screen counts them (spendRowsOf)
 * @param from the first and [to] the last day of the month under way
 * @param limits what the bank said is free, by account, and the whole limit under "account#total"
 * @param typed the accounts whose free limit you typed
 */
internal fun creditCards(rows: List<Row>, counted: List<Row>, bills: List<Reminder>, limits: Map<String, Pair<Double, Long>>, typed: Set<String>,
                         types: Map<String, String>, out: Set<String>, networks: Map<String, String>, from: String, to: String): List<CreditCard> {
    fun isCard(a: String): Boolean {
        if (a.isBlank() || a in out || a.contains("FASTag", true) || LoanAccounts.isLoan(a)) return false
        val t = types[a]
        return t == "card" || (t.isNullOrBlank() && (isCardAccount(a) || AccountBook.bankOf(a)?.uppercase() in ONLY_CARDS))
    }
    val found = LinkedHashSet<String>()
    rows.forEach { if (isCard(it.account)) found += it.account }
    // A bill with a smallest payment is a card's, also when its message never says "credit card", unless that account pays for things as a savings account does.
    val pays = rows.mapTo(HashSet()) { it.account }
    fun billed(b: Reminder) = isCard(b.account) || (b.minAmount != null && b.account.isNotBlank() && b.account !in out && b.account !in pays && AccountBook.guessType(b.account) == "savings" && types[b.account].isNullOrBlank())
    bills.forEach { if (dueType(it) == DueType.CARD && billed(it)) found += it.account }
    limits.keys.forEach { k -> k.substringBefore("#total").let { if (isCard(it)) found += it } }
    types.keys.forEach { if (types[it] == "card" && isCard(it)) found += it }

    // One card, whatever its messages call it. The label with a bank and the most digits speaks for it.
    val groups = ArrayList<MutableList<String>>()
    for (a in found.sortedWith(compareByDescending<String> { AccountBook.bankOf(it) != null }.thenByDescending { AccountBook.numberOf(it)?.length ?: 0 }.thenBy { it })) {
        val bank = AccountBook.bankOf(a); val number = AccountBook.numberOf(a)
        val home = when {
            // "CC 1291" could be either of two banks' cards that end so: then it stays by itself.
            number != null -> groups.filter { sameCard(it.first(), a) }.let { l -> if (bank == null) l.singleOrNull() else l.firstOrNull() }
            // A message that tells no number belongs to that bank's card when there is only one.
            else -> groups.filter { AccountBook.bankOf(it.first()).equals(bank, ignoreCase = true) && AccountBook.numberOf(it.first()) != null }.singleOrNull()
        }
        if (home != null) home += a else groups += mutableListOf(a)
    }

    val by = counted.groupBy { it.account }; val all = rows.groupBy { it.account }
    val months = (1..3).map { MonthCycle.range(Dates.shiftMonth(MonthCycle.monthOf(from), -it)) }
    return groups.map { g ->
        val key = g.first(); val own = g.flatMap { by[it].orEmpty() }
        val now = own.filter { it.date in from..to }
        val spent = now.sumOf(InsightsData::counted)
        val cats = now.groupBy { it.category }.map { (c, l) -> c to l.sumOf(InsightsData::counted) }.filter { it.second > 0.5 }.sortedByDescending { it.second }
        val sum = cats.sumOf { it.second }
        val past = months.map { (a, b) -> own.sumOf { if (it.date in a..b) InsightsData.counted(it) else 0.0 } }.filter { it > 0.5 }
        // The newest word on each limit, whichever label it came under.
        val left = g.mapNotNull { a -> limits[a]?.let { a to it } }.maxByOrNull { it.second.second }
        val total = g.mapNotNull { limits["$it#total"] }.maxByOrNull { it.second }?.first?.takeIf { it > 0 }
        CreditCard(key, g.toSet(), AccountBook.bankOf(key)?.let(::cardSaid) ?: "Credit card", AccountBook.lastDigits(key), g.firstNotNullOfOrNull { networks[it] } ?: "",
            max(0.0, spent), now.count { it.kind == Kind.EXPENSE }, cats.map { (c, v) -> CardCat(c, v, v / sum) }, if (past.isEmpty()) 0.0 else past.sum() / past.size,
            total, left?.let { (_, l) -> max(0.0, l.first - g.sumOf { k -> Analytics.cardUsedSince(rows, k, l) }) }?.let { v -> if (total != null) minOf(v, total) else v },
            left?.first in typed, g.mapNotNull { k -> all[k]?.maxOfOrNull { it.date } }.maxOrNull())
    }
}

/** A card's bill, and which month of Bills it is on: 0 the one under way, 1 the next. [paid]: settled, by a payment or by your tick. */
internal class CardBill(val face: BillFace, val off: Int, val paid: Boolean)

/**
 * The bill to show on [card]: its newest statement, this month's or one that already came for next month. A newer statement carries
 * whatever an older one left unpaid, so the older is never shown beside it. A guess at a coming bill is never shown as a bill.
 */
internal fun billOf(card: CreditCard, now: BillsFace, next: BillsFace?, bills: List<Reminder>, marks: Map<String, Boolean>, auto: Set<String>, monthEnd: String, markedOn: Map<String, String> = emptyMap()): CardBill? {
    fun paid(b: Reminder) = marks[b.id] ?: (b.id in auto || b.done)
    fun mine(m: BillsFace) = m.all.filter { it.kind == BillKind.CARD && !it.line.estimate && card.owns(it.bill.account) }
    val here = mine(now).map { CardBill(it, 0, it.line.paid) }
    val coming = next?.let(::mine).orEmpty().filter { n -> !paid(n.bill) && here.none { it.face.id == n.id } }.map { CardBill(it, 1, false) }
    // Paid before its month began: Bills leaves it out of what is to come, but the card still says so.
    val early = bills.filter { it.dueDate > monthEnd && dueType(it) == DueType.CARD && card.owns(it.account) && paid(it) }
        .map { CardBill(BillFace(BillLine(it, BillPart.PAID, paidOn = markedOn[it.id]), billName(it), null, null, false, null, false, false), 1, true) }
    return (here + coming + early).maxByOrNull { it.face.bill.dueDate }
}

/** Cards with a bill to pay first, the soonest in front; then the ones used most this month, then the ones used last. */
internal fun inOrder(cards: List<Pair<CreditCard, CardBill?>>): List<Pair<CreditCard, CardBill?>> = cards.sortedWith(
    compareBy<Pair<CreditCard, CardBill?>> { (_, b) -> if (b != null && !b.paid) b.face.bill.dueDate else "9999" }
        .thenByDescending { it.first.spent }.thenByDescending { it.first.lastUsed ?: "" }.thenBy { it.first.key })

/** Under a card's name: the bank's smallest payment, or how its bill stands. [amount] turns a sum into text, hidden or not. */
internal fun cardBillWords(b: CardBill?, today: String, amount: (Double) -> String): String = when {
    b == null -> "No bill message yet"
    b.paid -> "Bill of " + amount(b.face.bill.amount) + " paid" + (b.face.line.paidOn?.let { " " + dayMonth(it) } ?: "")
    b.face.bill.minAmount != null -> "Minimum " + amount(b.face.bill.minAmount!!)
    b.face.bill.dueDate < today -> "Not marked paid"
    else -> "Bill to pay"
}

/** "Due Wed 23 Dec", "Due today", "5 days late". */
internal fun cardDueWords(due: String, today: String): String = when (val n = Dates.daysBetween(today, due)) {
    0 -> "Due today"; 1 -> "Due tomorrow"
    else -> if (n < 0) plural(-n, "day", "days") + " late" else "Due " + homeDay(due)
}

/** The bank's own limit, in words that never pass for the limit you set: what it is and how much of it is free, or that it isn't known. */
internal fun bankLimitWords(c: CreditCard, amount: (Double) -> String): Pair<String, String> {
    val total = c.limitTotal; val left = c.limitLeft
    val free = if (c.limitTyped) " free, as you typed it" else " free"
    return when {
        total != null && left != null -> amount(total) to amount(left) + free
        total != null -> amount(total) to "How much is free isn’t in its messages"
        left != null -> amount(left) + " free" to if (c.limitTyped) "As you typed it. The whole limit isn’t known" else "The whole limit isn’t in its messages"
        else -> "Not known" to "No message from the bank has said\u00A0it"
    }
}

// ---- the limit you set yourself ----

/** How a card's month stands against your own limit. */
internal class LimitView(val limit: Double, spent: Double) {
    val left: Double = limit - spent
    val over: Boolean = left < -0.5
    val part: Float = if (limit > 0) (spent / limit).coerceIn(0.0, 1.0).toFloat() else 1f
}

private val LADDER = listOf(1_000, 2_000, 3_000, 5_000, 7_500, 10_000, 15_000, 20_000, 25_000, 30_000, 40_000, 50_000, 75_000, 100_000, 150_000, 200_000, 300_000, 500_000, 750_000, 1_000_000).map { it.toDouble() }

/** What the slider can stand on: round sums, closer together where small sums matter, up to well above what the card is used for. */
internal fun limitStops(usual: Double, set: Double?): List<Double> {
    val top = LADDER.firstOrNull { it >= maxOf(50_000.0, usual * 3, (set ?: 0.0) * 1.5) } ?: maxOf(LADDER.last(), set ?: 0.0)
    val out = ArrayList<Double>(); var v = 500.0
    while (v <= top) { out += v; v += when { v < 20_000 -> 500.0; v < 50_000 -> 1_000.0; v < 200_000 -> 5_000.0; else -> 10_000.0 } }
    if (set != null && set > 0 && set !in out) out += set
    return out.sorted()
}

/** Four sums to pick with one press: two under and two over what the card is used for in a month. */
internal fun quickLimits(usual: Double): List<Double> {
    val at = LADDER.indexOfFirst { it >= if (usual <= 0) 15_000.0 else usual }.let { if (it < 0) LADDER.lastIndex else it }
    val first = (at - 1).coerceIn(0, LADDER.size - 4)
    return LADDER.subList(first, first + 4)
}

/** Where the slider starts for a card without a limit: the first round sum the card's usual month fits in. */
internal fun firstLimit(usual: Double): Double = if (usual <= 0) 20_000.0 else LADDER.firstOrNull { it >= usual } ?: LADDER.last()
