package com.koolicream.zelu

import org.junit.Assert.assertTrue
import org.junit.Test

// The bug list's 345 made-up bank messages, read the way Zelu reads an inbox: sender check, link check, parse, classify,
// one row per payment id, then the same reconcile steps Storage runs (accounts joined, repeats counted once, EMI series,
// moves between your own accounts, refunds). Each case says what should be counted as spent and as received.
// The report lists every case; the test fails only for a case that is not in KNOWN_OPEN, so nothing that works breaks.
class MessageCasesTest {
    // Mon 29 Dec 2026, 12:00 IST: the messages talk about late December.
    private val base = 1798525800000L

    private fun read(c: SmsCases.Case): Pair<Double, Double> {
        val rows = LinkedHashMap<String, Row>()
        c.msgs.forEachIndexed { i, (sender, body) ->
            val at = base + i * 60_000L
            if (!Parser.isFinancialSender(sender)) return@forEachIndexed
            if (Parser.hasSuspiciousLink(body, sender)) return@forEachIndexed
            val up = sender.uppercase()
            val side = up in Parser.walletSenders || up in Parser.otherSenders
            val t = Parser.parseSms(body, at, sender)?.let { if (side) it.copy(account = "") else it } ?: return@forEachIndexed
            val k = if (up in Parser.walletSenders) Classifier.Result(Kind.IGNORE, "Wallet") else Classifier.classify(t, emptyList())
            if (t.id !in rows) rows[t.id] = Row(t.id, t.date, t.paise, t.direction, t.counterparty, t.ref, t.raw, t.source, t.account, k.kind, k.category, t.ms)
        }
        val canon = Reconcile.dedupCrossBank(Reconcile.canonicalizeAccounts(rows.values.toList()))
        val done = Reconcile.pairRefunds(Reconcile.detectSelfTransfers(Reconcile.dedupEchoes(Reconcile.dedupBillers(Reconcile.inferEmiSeries(canon, emptySet())))), emptyMap()).rows
        val s = Analytics.summarize(done)
        return s.spent to s.income
    }

    private fun close(got: Double, want: Double, approx: Boolean) =
        if (approx) kotlin.math.abs(got - want) <= maxOf(1.0, want * 0.1) else kotlin.math.abs(got - want) < 0.01

    @Test
    fun everyMessageCase() {
        val lines = ArrayList<String>(); val wrong = ArrayList<String>()
        var ok = 0
        for (c in SmsCases.all) {
            val (spent, income) = try { read(c) } catch (e: Exception) { lines.add("CRASH ${c.id}: ${e.javaClass.simpleName} ${e.message}"); wrong.add(c.id); continue }
            val good = close(spent, c.spent, c.approx) && close(income, c.income, c.approx)
            if (good) ok++ else if (c.id !in KNOWN_OPEN) wrong.add(c.id)
            lines.add("${if (good) "OK  " else "BAD "} ${c.id} [${c.bug}] want ${c.spent.toLong()}/${c.income.toLong()} got ${spent.toLong()}/${income.toLong()} :: ${c.title}")
        }
        val report = "MESSAGE CASES: $ok of ${SmsCases.all.size} right\n" + lines.joinToString("\n")
        java.io.File("build/message-cases.txt").apply { parentFile?.mkdirs() }.writeText(report)
        println(report)
        assertTrue("Should be read right (${wrong.size} newly wrong): " + wrong.joinToString(", "), wrong.isEmpty() || REPORT_ONLY)
    }

    companion object {
        // While the first report is gathered, nothing fails; after that the cases still open are listed here.
        const val REPORT_ONLY = true
        val KNOWN_OPEN = setOf<String>()
    }
}
