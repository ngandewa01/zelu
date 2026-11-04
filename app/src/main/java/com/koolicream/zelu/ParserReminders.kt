package com.koolicream.zelu

import java.util.GregorianCalendar

// Bills and dues: reminders read from "due on" and "will be debited" notices, for the Dues page.
// Part of Parser: these read the same normalised message text and share its patterns.

private val NOTHING_DUE = Regex("""\b(?:total\s*)?(?:amt|amount)\s*due\s*:?\s*(?:Rs\.?|INR|₹)\s*0(?:\.0+)?(?![\d.,]*[1-9])|\bno payment is required\b""", RegexOption.IGNORE_CASE)

// ---- Reminder / dues parsing (the Dues page) ----
// Promo / OTP / phishing text that must never become a bill reminder.
private val NOT_REMINDER = Regex(
    """\b(otp|one[- ]time password|do not share|offer|pre-?approved|loan offer|cashback|""" +
        """apply now|pre-?qualified|eligible for|lottery|lucky|have won|claim|kyc|vvip|astro|""" +
        """bodhi|declined|failed|unsuccessful|up ?to rs|save \d{1,2}%|limit[^.]{0,25}(changed|revised|enhanced|increased)|""" +
        """collect request|has requested|requested rs|converted into)\b""",
    RegexOption.IGNORE_CASE,
)

// An amount to ignore when picking the bill amount (a balance, limit or min-due figure).
private val REM_SKIP_AMT = Regex(
    """(\bmin(?:imum)?\b(\s*(amt|amount|due))?|disburse(?:d|ment)?|avl|avbl|available|balance|\bbal\b|limit|o/s|outstanding)[^.]{0,10}$""",
    RegexOption.IGNORE_CASE,
)

private val MIN_AMT = Regex(
    """\bmin(?:imum)?\b\.?\s*(?:amt|amount)?\s*(?:due)?\s*[:\-]?\s*(?:Rs\.?|INR|₹)\s*:?\s*(${Parser.NUM})""",
    RegexOption.IGNORE_CASE,
)

private val RECURRING = Regex(
    """\b(emi|sip|auto ?pay|autopay|auto[- ]?debit|e-?mandate|nach|standing instruction|mandate|subscription|monthly|every month|recurring|renewal|renews)\b""",
    RegexOption.IGNORE_CASE,
)

private val DUE_KW = Regex("""\b(due(?:\s*(?:on|date|by))?|pay(?:able)?\s*by|last date(?:\s*to pay)?)\b""", RegexOption.IGNORE_CASE)

private val DATE_NAMED = Regex("""\b(\d{1,2})[-/ ]([A-Za-z]{3,9})[-/ ]?(\d{2,4})?\b""")

// "EMI of Rs.10,000 ... has been debited ... Next EMI of Rs.10,000 will be debited on 05-11-26": the payment is read
// by parseSms, and the line about the next one is a reminder for the Dues page.
private val NEXT_EMI = Regex("""\bnext\s+(?:emi|instal?ment)\b(?:[^.]|\.(?=\d)|(?<=rs)\.)*""", RegexOption.IGNORE_CASE)

/** The reminder in a completed payment's "Next EMI ... will be debited on ..." line, if it has one. */
fun Parser.nextReminder(body: String, receivedMs: Long?, source: String): Reminder? {
    val text = WS.replace(body, " ").trim()
    val next = NEXT_EMI.find(text)?.value ?: return null
    val loan = LOAN_AC.find(text)?.value?.let { " for $it" } ?: ""
    val r = parseReminder("$next$loan.", receivedMs, source) ?: return null
    return r.copy(raw = text)
}

private val CURRENCY_DR = Regex("""(?i)\b(INR|Rs\.?|₹)\s*Dr\.?\s*(?=\d)""")

// Parse a bill / payment reminder (a "due" or "will be debited" notice) into a Reminder.
// Called by Ingest only when parseSms returned null, so a completed payment is never a reminder.
fun Parser.parseReminder(body: String, receivedMs: Long?, source: String): Reminder? {
    // "Total amount due: INR Dr. 13028.96": the "Dr." between the currency and the figure is a label, not text.
    val text = CURRENCY_DR.replace(WS.replace(body, " ").trim(), "$1 ")
    if (text.isEmpty() || NOT_REMINDER.containsMatchIn(text)) return null
    // Must read like an upcoming / due payment.
    if (!FUTURE_DEBIT.containsMatchIn(text) && !DUES_NOTICE.containsMatchIn(text)) return null
    // A statement with nothing to pay ("Total Amt Due: Rs.0.00 ... No payment is required").
    if (NOTHING_DUE.containsMatchIn(text)) return null

    val amounts = AMOUNT.findAll(text).toList()
    if (amounts.isEmpty()) return null
    val loanNo = LOAN_AC.find(text)?.groupValues?.get(1)
    // The bill amount: the first figure that isn't a balance / limit / min-due.
    val billAmt = amounts.firstOrNull { m ->
        !REM_SKIP_AMT.containsMatchIn(text.substring(0, m.range.first))
    } ?: (if (loanNo != null) return null else amounts.first())
    val amount = valueOf(billAmt, text)?.takeIf { it > 0.0 } ?: return null
    val minAmount = MIN_AMT.find(text)?.groupValues?.get(1)?.replace(",", "")?.toDoubleOrNull()
    val dueDate = parseDueDate(text) ?: parseDate(text, receivedMs)
    val recurring = RECURRING.containsMatchIn(text)

    var cp = canonicalMerchant(text)
        ?: ACH_PAYEE.find(text)?.groupValues?.get(1)?.let { titleCase(it.trim()) }
        ?: CP.findAll(text).firstNotNullOfOrNull { cleanCp(it.groupValues[1]) }
    // A message about a loan names the loan, never a savings account of yours.
    if (loanNo != null) {
        val bk = accountOf(text, source, Dir.DEBIT).substringBefore(' ').takeIf { it.isNotBlank() && !it.all { c -> c.isDigit() } } ?: bankInText(text)
        cp = (if (bk.isNotEmpty()) "$bk " else "") + "Loan $loanNo"
    }
    val account = if (loanNo != null) accountOf(text, source, Dir.DEBIT).substringBefore(' ') else accountOf(text, source, Dir.DEBIT)
    val ref = REF_ID.find(text)?.groupValues?.get(1)   // the ID pattern, so saved reminders keep their IDs
    val id = if (ref != null) "rem-$ref" else "rem-" + hash("$dueDate|$amount|$text")
    return Reminder(id, dueDate, amount, minAmount, cp, account, recurring, text, source)
}

// The date following a "due on / due by / payable by / last date" keyword — numeric
// (02/11/26) or named-month (02 Nov 26). Null if none found.
// "Total Amt Due Rs 119; … Payable by 10/08/2024": the first "due" has no date after it, so every one is tried.
private fun Parser.parseDueDate(text: String): String? =
    DUE_KW.findAll(text).firstNotNullOfOrNull { dueDateAfter(text, it) }

private fun Parser.dueDateAfter(text: String, kw: MatchResult): String? {
    val after = text.substring((kw.range.last + 1).coerceAtMost(text.length)).take(32)
    DATE.find(after)?.let { m ->
        return try {
            val dd = m.groupValues[1].toInt(); val mm = m.groupValues[2].toInt()
            var yy = m.groupValues[3].toInt(); if (yy < 100) yy += 2000
            val cal = GregorianCalendar(IST); cal.isLenient = false; cal.clear(); cal.set(yy, mm - 1, dd)
            fmt(cal.timeInMillis)
        } catch (_: IllegalArgumentException) { null }
    }
    DATE_NAMED.find(after)?.let { m ->
        val mm = MONTHS[m.groupValues[2].lowercase().take(3)] ?: return null
        val dd = m.groupValues[1].toInt()
        var yy = m.groupValues[3].toIntOrNull() ?: fmt(System.currentTimeMillis()).substring(0, 4).toInt()
        if (yy < 100) yy += 2000
        return try {
            val cal = GregorianCalendar(IST); cal.isLenient = false; cal.clear(); cal.set(yy, mm - 1, dd)
            fmt(cal.timeInMillis)
        } catch (_: IllegalArgumentException) { null }
    }
    return null
}
