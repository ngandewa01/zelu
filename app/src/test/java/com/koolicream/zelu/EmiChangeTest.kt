package com.koolicream.zelu

import org.junit.Assert.assertEquals
import org.junit.Test

/** A loan whose EMI changed after a rate change: one payment is one paid bill, at the amount that went out. Made-up numbers. */
class EmiChangeTest {
    private var n = 0
    private val today = "2027-01-02"
    private fun credit(date: String, rs: Long) = "Your Loan A/c *0455 Credited for Rs:${rs}.00 on ${date.substring(8)}-${date.substring(5, 7)}-${date.take(4)} 14:42:30 by BRANCH Avl Bal Rs:12855.00. -Union Bank of India"
    private fun saving(date: String, rs: Long) = "Your SB A/c *7711 Debited for Rs:${rs}.00 on ${date.substring(8)}-${date.substring(5, 7)}-${date.take(4)} 16:09:30 by Transfer Avl Bal Rs:1655.00 -Union Bank of India"
    private fun read(raw: String, date: String, h: Int): Row? {
        val ms = Dates.parse(date).timeInMillis + h * 3_600_000L
        val t = Parser.parseSms(raw, ms, "VA-UNIONB-S") ?: return null; val c = Classifier.classify(t, emptyList())
        return Row(t.id + n++, t.date, t.paise, t.direction, t.counterparty, t.ref, t.raw, t.source, t.account, c.kind, c.category, t.ms)
    }
    private val months = listOf("2026-10-02" to 73885L, "2026-11-02" to 73885L, "2026-12-02" to 73885L, "2027-01-02" to 72894L)

    private fun paidIn(raw: List<Row>): List<Pair<String, Double>> = lines(raw).map { it.first to it.second }
    private fun lines(raw: List<Row>): List<Triple<String, Double, String>> {
        val joined = LoanAccounts.joinHalves(raw, emptySet())
        val rows = payingRows(joined); val loans = loansIn(rows, emptyMap())
        val bills = scheduledDues(emptyList(), rows, today, emptyList(), emptySet(), impliedDues(emptyList(), emptyList(), loans, today)).map { r -> shownAmount(r, rows).let { if (it != r.amount) r.copy(amount = it) else r } }
        val d = BillData(bills, rows, emptyMap(), today, loans = loans)
        return billsBetween(d, "2027-01-01", "2027-01-31").paid.map { Triple(it.bill.counterparty ?: "", it.bill.amount, it.bill.id + " due " + it.bill.dueDate + " paid " + it.paidOn + " pay " + it.pay?.amount) }
    }

    @Test fun theLoansOwnMessagesAlone() {
        val raw = months.mapNotNull { (d, rs) -> read(credit(d, rs), d, 14) }
        assertEquals("rows " + raw.map { it.counterparty + " " + it.amount + " " + it.category + " " + it.kind }, listOf(72894.0), paidIn(raw).map { it.second })
    }

    @Test fun theLoanAndTheSavingsAccountBothTellIt() {
        val raw = months.flatMap { (d, rs) -> listOfNotNull(read(credit(d, rs), d, 14), read(saving(d, rs), d, 16)) }
        assertEquals("rows " + raw.map { it.counterparty + " " + it.amount + " " + it.category + " " + it.kind }, listOf(72894.0), paidIn(raw).map { it.second })
    }

    @Test fun otherDays() {
        val out = StringBuilder()
        for (days in listOf(listOf("02", "02", "02"), listOf("05", "05", "05"), listOf("28", "28", "28"), listOf("20", "22", "24"), listOf("01", "31", "30"))) {
            val m = listOf("2026-10", "2026-11", "2026-12").zip(days).map { (ym, d) -> "$ym-${if (ym == "2026-11" && d == "31") "30" else d}" to 73885L } + ("2027-01-02" to 72894L)
            val a = m.mapNotNull { (d, rs) -> read(credit(d, rs), d, 14) }
            val b = m.flatMap { (d, rs) -> listOfNotNull(read(credit(d, rs), d, 14), read(saving(d, rs), d, 16)) }
            for (raw in listOf(a, b)) if (paidIn(raw).map { it.second } != listOf(72894.0)) out.append(days).append(": ").append(lines(raw)).append(" || ")
        }
        assertEquals(out.toString(), 0, out.length)
    }
}

class EmiChangeAskTest {
    private var n = 0
    private fun emi(date: String, amount: Double) = Row("x" + n++, date, paiseOf(amount), Dir.DEBIT, "UNION Loan 0455", null, "", "VA-UNIONB-S", "UNION 7711", Kind.EXPENSE, "EMI", 0L)
    private val rows = listOf(emi("2026-10-02", 73885.0), emi("2026-11-02", 73885.0), emi("2026-12-02", 73885.0), emi("2027-01-02", 72894.0))

    @Test fun aNewAmountAsksOnceAndYesMakesItTheEmi() {
        EmiWord.yes = emptySet(); EmiWord.no = emptySet()
        val ch = emiChange(rows, "2027-01-02")!!
        assertEquals(73885.0 to 72894.0, ch.was to ch.now); assertEquals(73885.0, usualEmiOf(rows), 0.0)
        EmiWord.yes = setOf(ch.key)
        assertEquals(null, emiChange(rows, "2027-01-02")); assertEquals(72894.0, usualEmiOf(rows), 0.0)
        EmiWord.yes = emptySet(); EmiWord.no = setOf(ch.key)
        assertEquals(null, emiChange(rows, "2027-01-02")); assertEquals(73885.0, usualEmiOf(rows), 0.0)
        EmiWord.no = emptySet()
    }

    @Test fun noAskForAPartPaymentASteadyEmiOrAnOldChange() {
        EmiWord.yes = emptySet(); EmiWord.no = emptySet()
        assertEquals(null, emiChange(rows.dropLast(1) + emi("2027-01-02", 73885.0), "2027-01-02"))
        assertEquals(null, emiChange(rows.dropLast(1) + emi("2027-01-02", 200000.0), "2027-01-02"))
        assertEquals(null, emiChange(rows, "2027-03-01"))
        assertEquals(null, emiChange(listOf(emi("2026-12-02", 73885.0), emi("2027-01-02", 72894.0)), "2027-01-02"))
    }
}

/** The EMI paid from another bank by ACH, told by that bank and by the loan; older EMIs on the 11th, the new one on the 2nd. */
class EmiFromAnotherBankTest {
    private var n = 0
    private val today = "2027-01-02"
    private val mon = listOf("JAN", "FEB", "MAR", "APR", "MAY", "JUN", "JUL", "AUG", "SEP", "OCT", "NOV", "DEC")
    private fun ach(d: String, rs: String) = "UPDATE: INR $rs debited from HDFC Bank XX0001 on ${d.substring(8)}-${mon[d.substring(5, 7).toInt() - 1]}-${d.substring(2, 4)}. Info: ACH D- UNION BANK OF INDIA-21R0000000455. Avl bal:INR 2,71,354.24"
    private fun credit(d: String, rs: String) = "Your Loan A/c *0455 Credited for Rs:${rs.replace(",", "")} on ${d.substring(8)}-${d.substring(5, 7)}-${d.take(4)} 14:42:30 by BRANCH Avl Bal Rs:12855.00. -Union Bank of India"
    private fun read(raw: String, date: String, h: Int, from: String): Row? {
        val t = Parser.parseSms(raw, Dates.parse(date).timeInMillis + h * 3_600_000L, from) ?: return null; val c = Classifier.classify(t, emptyList())
        return Row(t.id + n++, t.date, t.paise, t.direction, t.counterparty, t.ref, t.raw, t.source, t.account, c.kind, c.category, t.ms)
    }
    private val months = listOf("2026-08-11", "2026-09-11", "2026-10-11", "2026-11-11", "2026-12-11").map { it to "72,894.00" } + ("2027-01-02" to "73,885.00")

    private fun report(raw: List<Row>): String {
        val joined = LoanAccounts.joinHalves(raw, emptySet()); val rows = payingRows(joined); val loans = loansIn(rows, emptyMap())
        val bills = scheduledDues(emptyList(), rows, today, emptyList(), emptySet(), impliedDues(emptyList(), emptyList(), loans, today)).map { r -> shownAmount(r, rows).let { if (it != r.amount) r.copy(amount = it) else r } }
        val d = BillData(bills, rows, emptyMap(), today, loans = loans)
        val now = billsBetween(d, "2027-01-01", "2027-01-31"); val next = billsBetween(d, "2027-02-01", "2027-02-28")
        val found = foundLoans(d, now, next, joined, emptyList())
        return "rows " + joined.map { "${it.date} ${it.counterparty} ${it.amount} ${it.category} ${it.kind}" } + " || loans " + loans.mapValues { it.value.size } +
            " || bills " + bills.map { "${it.id}/${it.source}/${it.amount}/${it.dueDate}" } + " || paid " + now.paid.map { "${it.bill.id}/${it.bill.source}/${it.bill.amount} pay ${it.pay?.amount}" } +
            " || left " + now.left.map { "${it.bill.id}/${it.bill.amount}" } + " || found " + found.map { "${it.name} ${it.emi}" } + " || ask " + found.map { emiChange(it.rows, today) }
    }

    private val notice = "Dear Customer, EMI of Rs.72,894.00 for your Loan A/c XXXX0455 is due on 11/01/2027. Ensure sufficient funds in your linked SB account. -Union Bank of India"
    private fun withNotice(raw: List<Row>, edits: Map<String, BillEdit> = emptyMap()): String {
        val r = Parser.parseReminder(notice, Dates.parse("2026-12-28").timeInMillis, "VA-UNIONB-S") ?: return "NOTICE NOT READ"
        val joined = LoanAccounts.joinHalves(raw, emptySet()); val rows = payingRows(joined); val loans = loansIn(rows, emptyMap())
        val bills = scheduledDues(listOf(r), rows, today, emptyList(), emptySet(), impliedDues(emptyList(), emptyList(), loans, today)).map { b -> shownAmount(b, rows).let { if (it != b.amount) b.copy(amount = it) else b } }
        val d = BillData(bills, rows, emptyMap(), today, loans = loans, extras = BillExtras(edits = edits))
        val now = billsBetween(d, "2027-01-01", "2027-01-31"); val feb = billsBetween(d, "2027-02-01", "2027-02-28")
        return "notice ${r.id}/${r.counterparty}/${r.amount}/${r.dueDate}/key ${billKey(r)} || paid " + now.paid.map { "${it.bill.id}/${it.bill.source}/${it.bill.counterparty}/${it.bill.amount}/${it.bill.dueDate} pay ${it.pay?.amount}" } +
            " || left " + now.left.map { "${it.bill.id}/${it.bill.amount}" } + " || feb " + feb.all.map { "${it.bill.id}/${it.bill.source}/${it.bill.amount}/${it.bill.dueDate}" }
    }

    @Test fun withTheBanksNotice() {
        EmiWord.yes = emptySet(); EmiWord.no = emptySet()
        val b = months.flatMap { (d, rs) -> listOfNotNull(read(ach(d, rs), d, 10, "AX-HDFCBK-S"), read(credit(d, rs), d, 14, "VA-UNIONB-S")) }
        val r = Parser.parseReminder(notice, Dates.parse("2026-12-28").timeInMillis, "VA-UNIONB-S")
        val edited = r?.let { withNotice(b, mapOf(it.id.substringBefore('@') to BillEdit(73885.0, 11, null))) }
        val plain = withNotice(b)
        // One paid row at what went out, February at the loan's EMI (the old one until you say yes), and your own change stays.
        org.junit.Assert.assertTrue(plain, plain.contains("paid [rem-") && plain.contains("/73885.0/2027-01-11 pay 73885.0]") && plain.contains("feb [") && !plain.contains("/72894.0/2027-01"))
        org.junit.Assert.assertTrue(edited, edited!!.contains("/73885.0/2027-01-11"))
        EmiWord.yes = setOf("2027-01-02|7388500")
        val yes = withNotice(b); EmiWord.yes = emptySet()
        org.junit.Assert.assertTrue(yes, yes.contains("/73885.0/2027-02-"))
    }

    @Test fun whatItShows() {
        EmiWord.yes = emptySet(); EmiWord.no = emptySet()
        val a = months.mapNotNull { (d, rs) -> read(ach(d, rs), d, 10, "AX-HDFCBK-S") }
        val b = months.flatMap { (d, rs) -> listOfNotNull(read(ach(d, rs), d, 10, "AX-HDFCBK-S"), read(credit(d, rs), d, 14, "VA-UNIONB-S")) }
        for (x in listOf(report(a), report(b))) org.junit.Assert.assertTrue(x, x.contains("/73885.0 pay 73885.0]") && x.contains("now=73885.0"))
    }
}
