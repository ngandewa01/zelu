package com.koolicream.zelu

import java.util.Calendar
import java.util.Locale

// Indian digit grouping: 1,76,217 and 12,34,56,789.
fun groupIndian(n: Long): String {
    val s = kotlin.math.abs(n).toString()
    val g = if (s.length <= 3) s else s.dropLast(3).reversed().chunked(2).joinToString(",").reversed() + "," + s.takeLast(3)
    return if (n < 0) "-$g" else g
}

fun money(n: Double): String = (if (n < 0) "−₹" else "₹") + groupIndian(Math.abs(Math.round(n)))

/** Short money for tight labels: "₹1.2K". */
internal fun shortMoney(v: Double): String = (if (v < 0) "−₹" else "₹") + shortAmt(kotlin.math.abs(v))

/** One payment's own amount: with paise when it has some ("₹60.50"), whole rupees when not ("₹60"). */
fun moneyExact(n: Double): String = if (Math.round(kotlin.math.abs(n) * 100) % 100 == 0L) money(n) else moneyPaise(n)

/** With paise: "₹1,76,217.50". */
fun moneyPaise(n: Double): String {
    val p = Math.round(kotlin.math.abs(n) * 100)
    return (if (n < 0) "−₹" else "₹") + groupIndian(p / 100) + "." + String.format(Locale.US, "%02d", p % 100)
}

internal val RANGE_OPTS = listOf(
    "week" to "Last 7 days", "month" to "By month", "3m" to "Last 3 months",
    "6m" to "Last 6 months", "year" to "This year", "all" to "All time", "custom" to "Custom dates",
)
internal val TYPE_OPTS = listOf(
    "all" to "Everything", "expense" to "Spending only", "income" to "Money in only",
    "ignore" to "Ignored",
)
internal val CAT_OPTS: List<Pair<String, String>> =
    listOf("All" to "All categories") +
        Classifier.CATEGORIES.keys.map { it to it } +
        listOf("Unknown" to "Unknown")

internal fun acctTypeLabel(t: String) = when (t) { "card" -> "Credit card"; "loan" -> "Loan"; "debit" -> "Debit card"; "fd" -> "Fixed deposit"; "rd" -> "Recurring deposit"; "other" -> "Wallet"; else -> "Savings account" }

internal fun rowsOfAccount(rows: List<Row>, key: String) = rows.filter { it.account == key || (it.counterparty ?: "") == key }

internal fun plural(n: Int, one: String, many: String) = if (n == 1) "$n $one" else "$n $many"

internal fun acctLine(type: String, count: Int) = when (type) {
    "loan" -> acctTypeLabel(type) + " · " + plural(count, "EMI", "EMIs")
    else -> acctTypeLabel(type) + " · " + plural(count, "payment", "payments")
}

internal fun agoText(ms: Long): String {
    val min = (System.currentTimeMillis() - ms) / 60_000L
    return when {
        min < 1 -> "just now"
        min < 60 -> "$min min ago"
        min < 1440 -> "${min / 60} h ago"
        else -> (min / 1440).let { d -> if (d == 1L) "1 day ago" else "$d days ago" }
    }
}

internal fun fmtPlain(n: Double): String =
    if (n == n.toLong().toDouble()) n.toLong().toString() else n.toString()

// "₹2.37 L", "₹1.20 Cr", "₹57,328": short Indian-style amounts for the plan screen.
internal fun inr(v: Double): String {
    val a = kotlin.math.abs(v)
    // Lakhs and crores in the one short style ("₹2.4L"); smaller amounts in full.
    val t = if (a >= 1e5) shortAmt(a) else groupIndian(Math.round(a))
    return (if (v < 0) "−₹" else "₹") + t
}

// Future value of 1 invested at the start of each month, for `months` months.
internal fun sipFactor(months: Int, monthlyRate: Double): Double =
    if (monthlyRate == 0.0) months.toDouble()
    else ((Math.pow(1 + monthlyRate, months.toDouble()) - 1) / monthlyRate) * (1 + monthlyRate)

internal fun yrMo(m: Int): String {
    val y = m / 12; val mo = m % 12
    return when { y == 0 -> "$mo mo"; mo == 0 -> "$y yr"; else -> "$y yr $mo mo" }
}

internal fun cycleYmd(idx: Int, d: Int): String {
    val y = idx / 12; val mo = idx % 12
    val cal = java.util.Calendar.getInstance().apply { clear(); set(y, mo, 1) }
    val maxd = cal.getActualMaximum(java.util.Calendar.DAY_OF_MONTH)
    return String.format(java.util.Locale.US, "%04d-%02d-%02d", y, mo + 1, minOf(d, maxd))
}

// Billing cycle [start, end] for a cycle-start day; offset 0 = the cycle containing today.
internal fun cycleRange(day: Int, offset: Int): Pair<String, String> {
    val now = java.util.Calendar.getInstance()
    val idxNow = now.get(java.util.Calendar.YEAR) * 12 + now.get(java.util.Calendar.MONTH)
    val startIdx = (if (now.get(java.util.Calendar.DAY_OF_MONTH) >= day) idxNow else idxNow - 1) + offset
    return cycleYmd(startIdx, day) to Dates.shiftDays(cycleYmd(startIdx + 1, day), -1)
}

internal fun prettyDay(ymd: String): String {
    val m = listOf("Jan", "Feb", "Mar", "Apr", "May", "Jun", "Jul", "Aug", "Sep", "Oct", "Nov", "Dec")
    return ymd.substring(8, 10).toInt().toString() + " " + m[ymd.substring(5, 7).toInt() - 1]
}

/** The name shown for a category: "Unknown" (what nothing could sort) reads as "Not named", as on Payments and Insights; set from strings at start. */
internal object CatNames { var uncategorised = "Not named" }
internal fun catName(c: String): String = when (c) { "Unknown" -> CatNames.uncategorised; "Travel" -> "Transport"; else -> c }   // saved as Travel, shown as the mock names it

internal fun subtitleFor(t: Row): String = when (t.kind) {
    Kind.EXPENSE -> catName(t.category)
    Kind.LENT -> "Lent"
    Kind.BORROWED -> "Borrowed"
    Kind.TRANSFER -> t.category.ifBlank { "Transfer" }
    Kind.INVEST -> "Investment"
    Kind.IGNORE -> "Ignored"
    Kind.REFUND -> if (t.category != "Refund") "Refund · ${t.category}" else "Refund"
    Kind.INCOME -> "Income"
}

internal fun ordinal(n: Int): String = if (n in 11..13) "th" else when (n % 10) { 1 -> "st"; 2 -> "nd"; 3 -> "rd"; else -> "th" }

internal val MONTH_ABBR = listOf("Jan", "Feb", "Mar", "Apr", "May", "Jun", "Jul", "Aug", "Sep", "Oct", "Nov", "Dec")
// "2 Oct", or "2 Oct 2025" when it isn't this year.
internal fun prettyDate(iso: String): String = try {
    val p = iso.split("-")
    "${p[2].toInt()} ${MONTH_ABBR[p[1].toInt() - 1]}" + if (p[0] != Dates.todayMonth().take(4)) " ${p[0]}" else ""
} catch (_: Exception) { iso }

// "WWW SOMESHOP COM", "www.someshop.co.in", "https://someshop.com/pay", "SOMESHOP.COM".
private val WEB_NAME = Regex("""^(?:https?[\s:/]+)?(www[\s.]+)?([a-z0-9][a-z0-9-]*(?:[\s.][a-z0-9-]+)*?)[\s.]+(?:co[\s.]in|com|in|net|org|co|app|io|shop|store)(?:[/?].*)?$""", RegexOption.IGNORE_CASE)

/**
 * The name inside a web address: "Someshop" for "WWW SOMESHOP COM". Only for showing; the payment keeps its payee as the bank wrote
 * it, so nothing is merged. Null for anything else, also for a name with a dot that isn't all capitals ("Booking.com"), which
 * may be one you typed.
 */
internal fun webName(s: String): String? {
    val m = WEB_NAME.matchEntire(s.trim()) ?: return null
    val www = m.groupValues[1].isNotEmpty() || s.trim().startsWith("http", ignoreCase = true)
    val name = m.groupValues[2]
    // Without www only a bank's own capitals with a dot count: "SOMESHOP.COM", not "AMAZON IN" or "SRI COM".
    if (!www && (s.any { it.isLowerCase() } || ' ' in s.trim())) return null
    if (name.none { it.isLetter() }) return null
    // "S.S.STORE", "M.K.SHOP": initials and what the shop is, no address.
    if (!www && '.' in name && name.split('.').all { it.length <= 2 }) return null
    return name.split(' ', '.', '-').filter { it.isNotEmpty() }.joinToString(" ") { w ->
        if (w.uppercase() in KEEP_CAPS) w.uppercase() else w.lowercase().replaceFirstChar { it.uppercase() } }
}

// Names written in capitals by banks ("CHAI WORLD", "SHIVPRAKASH ARUN GANDEWAR") read as "Chai World". Names that
// already have small letters keep them, and so are short codes and bank names (HDFC, SBI, UPI, LIC).
private val KEEP_CAPS = setOf("HDFC", "ICICI", "SBI", "IDFC", "AXIS", "UPI", "ATM", "EMI", "LIC", "NPS", "EPF", "IRCTC", "BSNL",
    "NACH", "ACH", "IMPS", "NEFT", "RTGS", "KFC", "IOB", "BOB", "UCO", "PNB", "HPCL", "BPCL", "IOCL", "MGB", "TGB", "CC", "PVT", "LTD")
internal fun niceName(s: String): String {
    if (s.none { it.isLetter() }) return s
    webName(s)?.let { return it }
    // Word by word, so a half-capital name like "UNION Loan 0126" reads "Union Loan 0126" too.
    return s.split(" ").joinToString(" ") { w ->
        val letters = w.filter { it.isLetter() }
        if (letters.any { it.isLowerCase() } || w.uppercase() in KEEP_CAPS || letters.length <= 2 || w.any { it.isDigit() }) w
        else w.lowercase().replaceFirstChar { it.uppercase() }
    }
}

internal fun accountLabel(a: String): String {
    if (a == "All") return "All accounts"
    val p = a.trim().split(" ")
    val last = p.last()
    return if (p.size > 1 && last.all { it.isDigit() })
        (if (a.contains(" CC")) "${p.first()} card ••" else "${p.first()} ••") + last.takeLast(4) else a
}

internal fun dayMonth(d: String) = "${d.substring(8, 10).toInt()} ${MONTH_ABBR[d.substring(5, 7).toInt() - 1]}"

internal fun weekStart(d: String): String {
    val dow = Dates.parse(d).get(java.util.Calendar.DAY_OF_WEEK) // Sun = 1
    return Dates.shiftDays(d, -((dow + 5) % 7))
}

internal fun shortAmt(v: Double): String {
    val a = kotlin.math.abs(v)
    // One decimal while it matters (₹1,503 is "1.5K", not "2K"); a ".0" is dropped.
    fun one(x: Double) = String.format(java.util.Locale.US, "%.1f", x).removeSuffix(".0")
    val t = when {
        a >= 10000000 -> one(a / 10000000) + "Cr"
        a >= 99500 -> one(a / 100000) + "L"
        a >= 10000 -> String.format(java.util.Locale.US, "%.0fK", a / 1000)
        a >= 1000 -> one(a / 1000) + "K"
        else -> String.format(java.util.Locale.US, "%.0f", a)
    }
    return if (v < 0) "−$t" else t
}

internal fun niceCeil(x: Double): Double {
    if (x <= 0) return 1000.0
    val mag = Math.pow(10.0, Math.floor(Math.log10(x)))
    return Math.ceil(x / mag * 2) / 2 * mag
}

/** A day heading in lists: "Today", "Yesterday", then "Mon, 22 Dec" (with the year for other years). */
internal fun dayHeading(iso: String): String {
    val today = Dates.today()
    if (iso == today) return "Today"
    if (iso == Dates.shiftDays(today, -1)) return "Yesterday"
    val dow = try { listOf("Sun", "Mon", "Tue", "Wed", "Thu", "Fri", "Sat")[Dates.parse(iso).get(java.util.Calendar.DAY_OF_WEEK) - 1] } catch (_: Exception) { "" }
    return (if (dow.isEmpty()) "" else "$dow, ") + prettyDate(iso)
}
