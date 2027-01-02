package com.koolicream.zelu

import java.util.Calendar
import kotlin.math.pow

// Fixed and recurring deposits, from what the bank SMS already told: money put into one (a payment Zelu kept as an investment, or
// one on an account you said is a deposit) and the bank's notes about it (booked, maturing, renewed, closed). Plain sums, no screen code.

/** A bank message about a deposit that moved no money Zelu counts: "FD 0000 booked ... maturity date 12-02-2028". */
internal data class DepositNote(val raw: String, val ms: Long, val source: String)

/**
 * One deposit. Amounts in paise. [worth] is what it is worth today: what was put in, with the interest earned so far when the rate
 * or the maturity amount says how much that is ([estimated]). [maturesOn] and [atMaturity] are null when no message said them.
 */
internal class Deposit(
    val key: String, val kind: String, val bank: String?, val digits: String?,
    val putIn: Long, val paid: Int, val since: String?, val instalment: Long?,
    val rate: Double?, val maturesOn: String?, val atMaturity: Long?,
    val worth: Long, val estimated: Boolean, val rows: List<Row>,
) {
    val recurring: Boolean get() = kind == "rd"
    /** "HDFC fixed deposit", "SBI recurring deposit". */
    val name: String get() = listOfNotNull(bank?.let(::bankSaid), if (recurring) "recurring deposit" else "fixed deposit").joinToString(" ").replaceFirstChar { it.uppercase() }
    /** Days from [today] to maturity; negative once it has matured, null when the date isn't known. */
    fun daysLeft(today: String): Int? = maturesOn?.let { Dates.daysBetween(today, it) }
}

internal object Deposits {
    private val I = RegexOption.IGNORE_CASE
    val FD = Regex("""\b(?:fd|fixed\s+deposits?|term\s+deposits?|tdr|stdr)\b""", I)
    val RD = Regex("""\b(?:rd|recurring\s+deposits?)\b""", I)
    private val NUMBER = Regex("""\b(?:fd|rd|deposit|tdr|stdr)\b(?:\s*(?:a/?c|acct|account|no|number|id)\b\.?)*\s*[:#\-]?\s*(?:[xX*]+)?(\d{3,})""", I)
    private val MONEY = Regex("""(?:Rs\.?|INR\.?|₹)\s*:?\s*([\d,]+(?:\.\d{1,2})?)""", I)
    private val AT_MATURITY = Regex("""\bmaturity\s+(?:amount|amt|value|proceeds)\b\W{0,6}(?:of\s+|is\s+|will\s+be\s+)?(?:Rs\.?|INR\.?|₹)\s*:?\s*([\d,]+(?:\.\d{1,2})?)""", I)
    private val MATURITY_WORD = Regex("""\bmatur(?:ity|es|ing|ed|e)\b""", I)
    private val RATE = Regex("""(\d{1,2}(?:\.\d{1,2})?)\s*%""")
    private val INSTALMENT = Regex("""\binstal?l?ment(?:\s+(?:amount|amt))?\W{0,4}(?:of\s+)?(?:Rs\.?|INR\.?|₹)\s*:?\s*([\d,]+(?:\.\d{1,2})?)""", I)
    private val CLOSED = Regex("""\b(?:closed|liquidated|redeemed|pre-?maturely\s+(?:closed|withdrawn)|matured\s+and\s+(?:credited|paid)|proceeds\s+(?:(?:have|has)\s+been\s+)?credited|maturity\s+(?:amount|proceeds|value)[^.]{0,60}?\b(?:has\s+been\s+|is\s+|was\s+)?credited)\b""", I)
    private val RENEWED = Regex("""\b(?:renewed|auto-?renew(?:ed|al))\b""", I)
    private val MONTHS = listOf("jan", "feb", "mar", "apr", "may", "jun", "jul", "aug", "sep", "oct", "nov", "dec")
    private val DATE = Regex("""\b(\d{4})-(\d{2})-(\d{2})\b|\b(\d{1,2})(?:st|nd|rd|th)?[-/. ]{1,2}(\d{1,2}|[A-Za-z]{3,9})[-/., ]{1,3}(\d{4}|\d{2})\b""")

    /** A message about a deposit that is worth keeping: it says when one matures, what it pays, or that it was booked, renewed or closed. */
    fun isNote(text: String): Boolean = (FD.containsMatchIn(text) || RD.containsMatchIn(text)) &&
        (MATURITY_WORD.containsMatchIn(text) || RENEWED.containsMatchIn(text) || CLOSED.containsMatchIn(text) || Regex("""\b(?:booked|opened|created)\b""", I).containsMatchIn(text))

    fun kindOf(text: String): String = if (RD.containsMatchIn(text)) "rd" else "fd"
    fun numberIn(text: String): String? = NUMBER.find(text)?.groupValues?.get(1)?.takeLast(4)

    /** A date written in the text, as yyyy-MM-dd; two-digit years are this century. */
    fun dateAt(text: String, from: Int = 0): String? {
        for (m in DATE.findAll(text, from)) {
            val g = m.groupValues
            val (y, mo, d) = if (g[1].isNotEmpty()) Triple(g[1].toInt(), g[2].toInt(), g[3].toInt()) else {
                val month = g[5].toIntOrNull() ?: MONTHS.indexOf(g[5].take(3).lowercase()).takeIf { it >= 0 }?.plus(1) ?: continue
                Triple(g[6].toInt().let { if (it < 100) it + 2000 else it }, month, g[4].toInt())
            }
            if (mo !in 1..12 || d !in 1..31 || y !in 2000..2100) continue
            return "%04d-%02d-%02d".format(y, mo, d.coerceAtMost(Dates.daysInMonth("%04d-%02d".format(y, mo))))
        }
        return null
    }

    /** When the text says the deposit matures: the first date written after a word for maturity. */
    fun maturityIn(text: String): String? = MATURITY_WORD.findAll(text).firstNotNullOfOrNull { m ->
        DATE.findAll(text, m.range.last).firstOrNull { it.range.first - m.range.last <= 60 && dateAt(it.value) != null }?.let { dateAt(it.value) } }

    fun atMaturityIn(text: String): Long? = AT_MATURITY.find(text)?.groupValues?.get(1)?.let(::paiseIn)
    fun rateIn(text: String): Double? = RATE.findAll(text).mapNotNull { it.groupValues[1].toDoubleOrNull() }.firstOrNull { it in 2.0..15.0 }
    fun closes(text: String): Boolean = CLOSED.containsMatchIn(text) && !RENEWED.containsMatchIn(text)
    private fun paiseIn(s: String): Long? = s.replace(",", "").toDoubleOrNull()?.let { Math.round(it * 100) }

    /** The amount the deposit was opened with, in a note: the first sum that isn't the maturity amount. */
    private fun principalIn(text: String): Long? {
        val skip = AT_MATURITY.find(text)?.range
        return MONEY.findAll(text).firstOrNull { skip == null || it.range.first !in skip }?.groupValues?.get(1)?.let(::paiseIn)
    }

    /** "AD-HDFCBK" is HDFC, "JM-SBIINB-S" SBI, "VM-ICICIB" ICICI: the longest part of the sender, the bank's own code at its start. */
    fun bankOfSender(source: String): String? {
        val part = source.uppercase().split('-').map { p -> p.filter { it.isLetter() } }.maxByOrNull { it.length } ?: return null
        SENDER_BANKS.firstOrNull { part.startsWith(it) }?.let { return it }
        var s = part
        for (end in listOf("BANK", "BNK", "BK", "INB", "B")) if (s.endsWith(end) && s.length - end.length >= 3) { s = s.dropLast(end.length); break }
        return s.takeIf { it.length >= 3 }
    }
    private val SENDER_BANKS = listOf("HDFC", "ICICI", "SBI", "AXIS", "KOTAK", "YES", "IDFC", "INDUS", "PNB", "BOB", "BOI", "CANARA", "UNION", "FEDERAL", "IDBI", "RBL", "UCO")

    /** Whether a payment is money into (or out of) a deposit. [types]: account to the type you set for it on Linked accounts. */
    fun isDepositRow(r: Row, types: Map<String, String>): Boolean =
        depositAccount(r.account, types) || ((r.kind == Kind.INVEST || r.kind == Kind.TRANSFER) && (FD.containsMatchIn(r.raw) || RD.containsMatchIn(r.raw)) && !ADVERT.containsMatchIn(r.raw))
    // A bank's footer that only mentions deposits: "Book an FD at 7.5%", "For FD rates visit ...".
    private val ADVERT = Regex("""\b(?:fd|rd|deposit)\s+rates?\b|\b(?:book|open|start)\s+(?:an?\s+)?(?:fd|rd|fixed|recurring)\b""", I)
    private fun depositAccount(account: String, types: Map<String, String>): Boolean =
        account.isNotBlank() && (types[account] == "fd" || types[account] == "rd" || AccountBook.guessType(account).let { it == "fd" || it == "rd" })

    /**
     * Every deposit still open, the one maturing first at the top (those with no date after). A deposit a message says was closed or
     * paid out is left out, and so is one that matured more than a month ago with no word since.
     */
    fun all(rows: List<Row>, notes: List<DepositNote>, types: Map<String, String>, today: String): List<Deposit> {
        val found = LinkedHashMap<String, Acc>()
        fun acc(key: String, kind: String) = found.getOrPut(key) { Acc(key, kind) }
        for (r in rows.filter { isDepositRow(it, types) }.sortedBy { it.date }) {
            val onAccount = depositAccount(r.account, types)
            val kind = if (onAccount) (types[r.account]?.takeIf { it == "fd" || it == "rd" } ?: AccountBook.guessType(r.account).takeIf { it == "fd" || it == "rd" } ?: kindOf(r.raw)) else kindOf(r.raw)
            val digits = if (onAccount) AccountBook.lastDigits(r.account) else numberIn(r.raw)
            val bank = AccountBook.bankOf(r.account) ?: bankOfSender(r.source)
            // Without a number, each fixed deposit paid for is one of its own; a recurring one is the same sum every month.
            val key = kind + ":" + (bank ?: "") + ":" + (digits ?: if (kind == "rd") "p" + r.paise else "r" + r.id)
            val a = acc(key, kind); a.bank = a.bank ?: bank; a.digits = a.digits ?: digits
            // Money coming back from a deposit (interest paid out, maturity, closing) isn't put in; a message that says so ends it.
            val back = if (onAccount) closes(r.raw) || (r.direction == Dir.DEBIT && MATURITY_WORD.containsMatchIn(r.raw)) else r.direction == Dir.CREDIT
            if (back) { if (closes(r.raw) || MATURITY_WORD.containsMatchIn(r.raw)) a.out = true } else { a.ins += r; a.out = false }
            read(a, r.raw)
        }
        for (n in notes.sortedBy { it.ms }) {
            val kind = kindOf(n.raw); val digits = numberIn(n.raw); val bank = bankOfSender(n.source)
            // The same deposit: same kind, the same bank when both are known (two banks can end in the same four digits), and the same digits when the note has them.
            val sameBank = { a: Acc -> bank == null || a.bank == null || a.bank.equals(bank, ignoreCase = true) }
            val same = found.values.filter { it.kind == kind && sameBank(it) && (digits == null || it.digits == digits) }
            val a = when {
                same.size == 1 -> same.single()
                digits != null -> acc("$kind:${bank ?: ""}:$digits", kind).also { it.bank = it.bank ?: bank; it.digits = digits }
                else -> continue   // a note that can't be told apart from another deposit says nothing for sure
            }
            if (closes(n.raw)) { a.out = true; continue }
            if (RENEWED.containsMatchIn(n.raw)) a.out = false
            read(a, n.raw)
            if (a.ins.isEmpty() && a.opened == null) { a.opened = principalIn(n.raw); a.openedOn = Dates.fmtMs(n.ms) }
        }
        return found.values.filter { !it.out }.mapNotNull { a ->
            val putIn = a.ins.sumOf { it.paise }.takeIf { it > 0 } ?: a.opened ?: return@mapNotNull null
            val since = a.ins.firstOrNull()?.date ?: a.openedOn
            // Matured over a month ago and no word since: paid out, most likely, so it no longer stands here.
            val matures = a.matures
            if (matures != null && Dates.daysBetween(matures, today) > 31) return@mapNotNull null
            val instalment = if (a.kind == "rd") a.instalment ?: a.ins.groupingBy { it.paise }.eachCount().maxByOrNull { it.value }?.key else null
            val payments = if (a.ins.isNotEmpty()) a.ins.map { it.date to it.paise } else listOf((since ?: today) to putIn)
            val (worth, est) = worthOf(payments, a.rate, a.atMaturity, matures, today)
            Deposit(a.key, a.kind, a.bank, a.digits, putIn, a.ins.size, since, instalment, a.rate, matures, a.atMaturity, worth, est, a.ins.sortedByDescending { it.date })
        }.sortedWith(compareBy<Deposit> { it.maturesOn ?: "9999" }.thenByDescending { it.worth })
    }

    /** What is gathered for one deposit while the payments and notes are read. */
    private class Acc(val key: String, val kind: String) {
        var bank: String? = null; var digits: String? = null; val ins = ArrayList<Row>(); var out = false
        var rate: Double? = null; var matures: String? = null; var atMaturity: Long? = null; var instalment: Long? = null
        var opened: Long? = null; var openedOn: String? = null
    }
    private fun read(a: Acc, text: String) {
        rateIn(text)?.let { a.rate = it }; maturityIn(text)?.let { a.matures = it }; atMaturityIn(text)?.let { a.atMaturity = it }
        INSTALMENT.find(text)?.groupValues?.get(1)?.let(::paiseIn)?.let { a.instalment = it }
    }

    /**
     * What money put in on those days is worth on [today]. With a rate: interest added every quarter, as Indian banks do, and simple
     * interest for the part of a quarter since. Without one but with what it pays at maturity: that interest spread evenly over the
     * days. Otherwise what was put in. Never more than it pays at maturity.
     */
    fun worthOf(payments: List<Pair<String, Long>>, rate: Double?, atMaturity: Long?, maturesOn: String?, today: String): Pair<Long, Boolean> {
        val put = payments.sumOf { it.second }
        if (put <= 0) return 0L to false
        val grown = when {
            rate != null -> payments.sumOf { (d, p) ->
                val days = Dates.daysBetween(d, minOf(today, maturesOn ?: today)).coerceAtLeast(0); val q = days / 91; val rest = days % 91
                Math.round(p * (1 + rate / 400).pow(q) * (1 + rate / 100 * rest / 365.0))
            }
            atMaturity != null && maturesOn != null && atMaturity > put -> {
                val from = payments.minOf { it.first }; val all = Dates.daysBetween(from, maturesOn).coerceAtLeast(1)
                val gone = Dates.daysBetween(from, today).coerceIn(0, all)
                put + Math.round((atMaturity - put) * gone.toDouble() / all)
            }
            else -> put
        }
        val capped = if (atMaturity != null && atMaturity >= put) minOf(grown, atMaturity) else grown
        return capped to (capped != put)
    }

    /** The card's line under the total: the next maturity, or how many there are when no date is known. */
    fun nextWords(list: List<Deposit>, today: String, money: (Long) -> String): String {
        val next = list.firstOrNull { it.maturesOn != null && (it.daysLeft(today) ?: -1) >= 0 }
        return if (next != null) "Next matures " + whenWords(next.maturesOn!!, today) + ", " + money(next.atMaturity ?: next.worth)
        else list.count { !it.recurring }.let { f -> val r = list.size - f; listOfNotNull(if (f > 0) plural(f, "fixed", "fixed") else null, if (r > 0) plural(r, "recurring", "recurring") else null).joinToString(", ") }
    }

    /** "12 Feb 2027"; "in 5 days" when it is near; "today". */
    fun whenWords(date: String, today: String): String {
        val d = Dates.daysBetween(today, date)
        return when { d == 0 -> "today"; d == 1 -> "tomorrow"; d in 2..14 -> "in $d days"; else -> longDay(date) }
    }

    fun longDay(date: String): String {
        val c = Dates.parse(date)
        return c.get(Calendar.DAY_OF_MONTH).toString() + " " + MONTHS[c.get(Calendar.MONTH)].replaceFirstChar { it.uppercase() } + " " + c.get(Calendar.YEAR)
    }

    /** Whole months from [from] to [to], for "3 of 24 months" on a recurring deposit. */
    fun monthsBetween(from: String, to: String): Int {
        val a = Dates.parse(from); val b = Dates.parse(to)
        return (b.get(Calendar.YEAR) - a.get(Calendar.YEAR)) * 12 + b.get(Calendar.MONTH) - a.get(Calendar.MONTH) + (if (b.get(Calendar.DAY_OF_MONTH) >= a.get(Calendar.DAY_OF_MONTH)) 0 else -1)
    }

}
