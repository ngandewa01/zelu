package com.koolicream.zelu

// What kind of due a reminder is, for its colour on Home's Upcoming payments.
internal enum class DueType { EMI, AUTOPAY, CARD, BILL }

internal fun dueType(r: Reminder): DueType {
    val t = ((r.counterparty ?: "") + " " + r.raw).lowercase()
    return when {
        r.minAmount != null || r.account.contains(" CC ") || r.account.startsWith("CC ") || r.account.endsWith(" CC") -> DueType.CARD
        r.emi != null && r.emi -> DueType.EMI
        // A whole word: "premium" has the letters "emi" in it, and an insurance premium is a bill, not a loan's EMI.
        r.emi == null && !INSURANCE_WORD.containsMatchIn(t) && (EMI_WORD.containsMatchIn(t) || namesLender(r.counterparty)) -> DueType.EMI
        r.recurring -> DueType.AUTOPAY
        else -> DueType.BILL
    }
}

private val EMI_WORD = Regex("""\b(?:emis?|loan|instal+ments?)\b""")
private val INSURANCE_WORD = Regex("""\b(?:premium|policy|insurance|lic)\b""")
