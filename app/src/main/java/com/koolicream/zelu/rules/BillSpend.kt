package com.koolicream.zelu

import kotlin.math.abs

// A bill you ticked that was paid in cash, or from an account Zelu can't read, sends no message, so nothing adds it to Spent. After
// the tick Zelu offers to add it. When the bank's own message about it does come later, that one counts and this one steps back.

private const val BILL_PAID = "billpaid-"

/** The payment that stands for bill [billId]: always the same one, so it can't be added twice. */
internal fun billSpendId(billId: String): String = BILL_PAID + billId.replace('#', '_')

/** What a ticked bill was spent on: what its last payment was, else what its name says, else "Bills". Null when it isn't spending: a card's bill (already counted), an investment. */
internal fun billSpendCategory(b: Reminder, rows: List<Row>): String? {
    if (dueType(b) == DueType.CARD || saysCardBill(b)) return null
    if (dueType(b) == DueType.EMI) return "EMI"
    val name = (b.counterparty ?: "").trim()
    val last = if (name.length < 3) null else rows.filter { it.direction == Dir.DEBIT && it.category != "Unknown" && namesMatch(it.counterparty ?: "", name) }.maxByOrNull { it.date }
    if (last != null) return if (last.kind == Kind.EXPENSE) last.category else if (last.kind == Kind.INVEST || last.kind == Kind.TRANSFER) null else "Bills"
    val guess = Classifier.classify(Txn("", b.dueDate, paiseOf(b.amount), Dir.DEBIT, name.ifEmpty { null }, null, "", "manual", ""), emptyList())
    return when (guess.kind) { Kind.EXPENSE -> guess.category.takeIf { it.isNotBlank() && it != "Unknown" } ?: "Bills"; Kind.INVEST -> null; else -> "Bills" }
}

/** Whether to offer it: nothing already in [rows] looks like its payment. [used]: payments that pay other bills. */
internal fun offersBillSpend(l: BillLine, rows: List<Row>, used: Set<String>, today: String, leaveOutEmis: Boolean): Boolean {
    if (l.bill.amount <= 0 || l.pay != null || rows.any { it.id == billSpendId(l.bill.id) }) return false
    val cat = billSpendCategory(l.bill, rows) ?: return false
    if (cat == "EMI" && leaveOutEmis) return false
    return tickedPayments(listOf(l.copy(part = BillPart.PAID, paidOn = today, ticked = true)), rows, used).isEmpty()
}

/** The payment itself, paid today in cash. */
internal fun billSpendRow(b: Reminder, category: String, cash: String, note: String, today: String, ms: Long): Row =
    Row(billSpendId(b.id), today, paiseOf(b.amount), Dir.DEBIT, billName(b), null, note, "manual", cash, Kind.EXPENSE, category, ms)

/** A message read a moment late may have come a little before the tick. */
private const val LATE_MS = 120_000L
private const val DAYS_AFTER = 5

/**
 * [rows] without the payments added from a ticked bill whose own message has come since: money out from an account within five days
 * of the tick, of exactly its amount, or to its name for about its amount. Each message takes the place of one.
 */
internal fun withoutBillTwins(rows: List<Row>): List<Row> {
    val mine = rows.filter { it.id.startsWith(BILL_PAID) && it.kind == Kind.EXPENSE }
    if (mine.isEmpty()) return rows
    val taken = HashSet<String>(); val gone = HashSet<String>()
    for (m in mine.sortedBy { it.ms }) {
        val till = Dates.shiftDays(m.date, DAYS_AFTER); val name = (m.counterparty ?: "").trim()
        val later = rows.filter { it.source != "manual" && it.direction == Dir.DEBIT && it.kind == Kind.EXPENSE && it.ms >= m.ms - LATE_MS && it.date <= till && it.id !in taken }
        val r = later.filter { name.length >= 3 && it.amount in m.amount * 0.5..m.amount * 1.5 && namesMatch(it.counterparty ?: "", name) }.minByOrNull { abs(it.paise - m.paise) }
            ?: later.filter { it.paise == m.paise }.minByOrNull { it.ms } ?: continue
        taken += r.id; gone += m.id
    }
    return if (gone.isEmpty()) rows else rows.filter { it.id !in gone }
}
