package com.koolicream.zelu

// Paying a bill from Zelu: only to a UPI ID you have paid for it before. No screen code.
//
// Zelu copies the ID and opens the payment app; it fills nothing in. NPCI's rules (UPI consolidated circular, 7.9) have payment apps
// refuse a payment another app filled in when it goes to a person or to a shop that isn't verified, and only after the PIN. A bank
// message doesn't say which of these an ID is.

/** Where a bill can be paid: the UPI ID, and the day it was last paid there. */
internal data class PayTo(val id: String, val paidOn: String)

private val TO_ID = Regex("""(?i)\b(?:to|towards|favou?ring|payee)\b[^@]{0,40}?(?<![\w.@-])([A-Za-z0-9][\w.-]{1,255}@[A-Za-z][A-Za-z0-9]{1,63})(?![\w@-]|\.[A-Za-z])""")
private val ANY_ID = Regex("""(?<![\w.@-])[A-Za-z0-9][\w.-]{1,255}@[A-Za-z][A-Za-z0-9]{1,63}(?![\w@-]|\.[A-Za-z])""")

/** The UPI ID a message says the money went to. One with several IDs must say which got it; "from me@bank" is yours. */
internal fun paidToId(raw: String): String? {
    val all = ANY_ID.findAll(raw).map { it.value }.distinctBy { it.lowercase() }.toList()
    return when (all.size) {
        0 -> null
        1 -> all[0].takeUnless { id -> Regex("""(?i)\bfrom\s+(?:vpa\s+|upi\s+id\s+)?""" + Regex.escape(id)).containsMatchIn(raw) }
        else -> TO_ID.findAll(raw).map { it.groupValues[1] }.distinctBy { it.lowercase() }.singleOrNull()
    }
}

/**
 * Where this bill can be paid, from its own earlier payments, newest first; null for one that goes by itself, a card's, a loan's or a
 * cash one. Only a payment's message counts: a "bill is due" message, which anyone can send, never does. [last]: the bill's last payment;
 * only payments to that same name are looked at, so no one else's ID is ever taken for it.
 */
internal fun payTo(b: Reminder, auto: Boolean, from: String?, last: Row?, rows: List<Row>): PayTo? {
    if (auto || from == CASH || last == null || dueType(b) == DueType.CARD || dueType(b) == DueType.EMI) return null
    val name = last.counterparty?.trim()?.takeIf { it.isNotEmpty() } ?: return null
    return rows.filter { it.direction == Dir.DEBIT && it.source != "manual" && it.counterparty?.trim().equals(name, ignoreCase = true) }
        .sortedByDescending { it.date }.firstNotNullOfOrNull { r -> paidToId(r.raw)?.let { PayTo(it, r.date) } }
}

/** What the sheet says over the apps: the ID is copied, and this is what to type. */
internal fun payHelp(amount: String): String = "A tap copies the UPI ID and opens the app. Paste it there and type $amount."
