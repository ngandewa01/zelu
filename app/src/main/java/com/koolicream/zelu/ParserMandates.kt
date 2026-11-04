package com.koolicream.zelu

import java.util.GregorianCalendar

// UPI AutoPay and e-mandates: set up, paused, scheduled or ended.
// Part of Parser: these read the same normalised message text and share its patterns.

// ---- UPI AutoPay / mandates ----
private val M_WORD = Regex("""\b(upi[- ]?(?:auto ?pay|mandate)|auto ?pay|e-?mandate|mandate)\b""", RegexOption.IGNORE_CASE)

private val M_END = Regex("""\b(revok(?:ed|e)|cancel+ed|deleted|removed|expired|terminated|declined|rejected|failed|unsuccessful|closed)\b""", RegexOption.IGNORE_CASE)

private val M_PAUSE = Regex("""\bpaus(?:ed|e)\b""", RegexOption.IGNORE_CASE)

private val M_NEW = Regex("""\b(created|registered|activated|approved|set ?up|successfully|resumed|modified|accepted)\b""", RegexOption.IGNORE_CASE)

private val M_SCHED = Regex("""\b(scheduled|will be debited|pre-?debit|upcoming)\b""", RegexOption.IGNORE_CASE)

private val M_OTP = Regex("""\b(otp|one[- ]time password|offer|cashback|click|apply now)\b""", RegexOption.IGNORE_CASE)

private val M_NAME = listOf(
    Regex("""towards\s+(.+?)\s*(?:auto ?pay\b|from\b|for\b|of\b|\.|,|$)""", RegexOption.IGNORE_CASE),
    Regex("""auto ?pay\s+for\s+(.+?)\s+(?:debit|of|is|has|for|from)\b""", RegexOption.IGNORE_CASE),
    Regex("""mandate\s+(?:on|for|with|to|towards)\s+(.+?)\s+(?:for|of|from|is|has|worth|rs|inr|₹)\b""", RegexOption.IGNORE_CASE),
    Regex("""merchant\s*(?:name)?\s*[:\-]\s*(.+?)(?:\.|,|\s{2}|$)""", RegexOption.IGNORE_CASE),
)

private val M_ON = Regex("""\bon\s*\.?\s*(\d{1,2})[-/](\d{1,2})[-/](\d{2}|\d{4})\b""", RegexOption.IGNORE_CASE)

private val NOT_KEY_CHAR = Regex("[^a-z0-9]")

fun Parser.parseMandate(body: String, receivedMs: Long?, source: String): Mandate? {
    val text = WS.replace(body, " ").trim()
    if (text.isEmpty() || !M_WORD.containsMatchIn(text) || M_OTP.containsMatchIn(text)) return null
    val status = when {
        M_END.containsMatchIn(text) -> "ended"
        M_PAUSE.containsMatchIn(text) -> "paused"
        M_SCHED.containsMatchIn(text) -> "scheduled"
        M_NEW.containsMatchIn(text) -> "active"
        else -> return null
    }
    var name: String? = null
    for (r in M_NAME) {
        val g = r.find(text)?.groupValues?.get(1)?.replace("<", "")?.replace(">", "")?.trim(' ', '.', ',', ':', '-') ?: continue
        if (g.length in 2..90 && !g.equals("upi", true)) { name = g; break }
    }
    name ?: return null
    val merchant = if (name == name.uppercase()) titleCase(name) else name
    val amount = AMOUNT.find(text)?.groupValues?.get(1)?.replace(",", "")?.toDoubleOrNull()
    val next = if (status == "scheduled") M_ON.find(text)?.let { m ->
        try {
            val dd = m.groupValues[1].toInt(); val mm = m.groupValues[2].toInt()
            var yy = m.groupValues[3].toInt(); if (yy < 100) yy += 2000
            val cal = GregorianCalendar(IST); cal.isLenient = false; cal.clear(); cal.set(yy, mm - 1, dd)
            fmt(cal.timeInMillis)
        } catch (_: IllegalArgumentException) { null }
    } else null
    val ms = receivedMs ?: System.currentTimeMillis()
    val account = accountOf(text, source, Dir.DEBIT)
    return Mandate(merchant.lowercase().replace(NOT_KEY_CHAR, ""), merchant, amount, account, if (status == "scheduled" && next == null) "active" else status, next, ms, ms, text, source)
}
