package com.koolicream.zelu

import java.text.SimpleDateFormat
import java.util.Date
import java.util.GregorianCalendar
import java.util.Locale

// Dates in messages: numeric (14-03-26), ISO (2026-03-14) or with a month name (11-Mar-26, 12Mar26).
// Part of Parser: these read the same normalised message text and share its patterns.

val DATE = Regex("""\b(\d{1,2})[-/.](\d{1,2})[-/.](\d{2}|\d{4})\b""")

private val DATE_ISO = Regex("""\b(20\d{2})-(\d{1,2})-(\d{1,2})\b""")

val MONTHS = mapOf(
    "jan" to 1, "feb" to 2, "mar" to 3, "apr" to 4, "may" to 5, "jun" to 6,
    "jul" to 7, "aug" to 8, "sep" to 9, "oct" to 10, "nov" to 11, "dec" to 12,
)

private val DATE_MON = Regex("""\b(\d{1,2})[-/ ]?([A-Za-z]{3})[A-Za-z]*[-/ ]?(\d{2}|\d{4})\b""")

// The earliest date written in the message, as numbers (14-03-26) or with a month name (11-Mar-26, 12Mar26).
private fun Parser.firstDate(text: String): Triple<Int, Int, Int>? {
    DATE_ISO.find(text)?.let { iso ->
        val other = listOfNotNull(DATE.find(text), DATE_MON.findAll(text).firstOrNull { MONTHS.containsKey(it.groupValues[2].lowercase()) })
        if (other.none { it.range.first < iso.range.first })
            return Triple(iso.groupValues[3].toInt(), iso.groupValues[2].toInt(), iso.groupValues[1].toInt())
    }
    val a = DATE.find(text)
    val b = DATE_MON.findAll(text).firstOrNull { MONTHS.containsKey(it.groupValues[2].lowercase()) }
    val useB = b != null && (a == null || b.range.first < a.range.first)
    if (useB) return Triple(b!!.groupValues[1].toInt(), MONTHS[b.groupValues[2].lowercase()]!!, b.groupValues[3].toInt())
    if (a != null) return Triple(a.groupValues[1].toInt(), a.groupValues[2].toInt(), a.groupValues[3].toInt())
    return null
}

// A payment can't happen in a later month than the message telling you about it: a bank that writes a wrong month
// or year ("28-12-26" in October) gets the day the message arrived. Bills (due dates) are not checked here.
fun Parser.paymentDate(parsed: String, receivedMs: Long?): String {
    val arrived = fmt(receivedMs ?: System.currentTimeMillis())
    return if (parsed.take(7) > arrived.take(7)) arrived else parsed
}

fun Parser.parseDate(text: String, receivedMs: Long?): String {
    val m = firstDate(text)
    if (m != null) {
        val dd = m.first
        val mm = m.second
        var yy = m.third
        if (yy < 100) yy += 2000
        try {
            val cal = GregorianCalendar(IST)
            cal.isLenient = false
            cal.clear()
            cal.set(yy, mm - 1, dd)
            return fmt(cal.timeInMillis)
        } catch (_: IllegalArgumentException) {
            // invalid date, fall through to received time
        }
    }
    val base = receivedMs ?: System.currentTimeMillis()
    return fmt(base)
}

fun Parser.fmt(ms: Long): String {
    val f = SimpleDateFormat("yyyy-MM-dd", Locale.US)
    f.timeZone = IST
    return f.format(Date(ms))
}
