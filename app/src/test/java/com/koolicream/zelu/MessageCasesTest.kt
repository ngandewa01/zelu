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
        val seen = HashMap<String, MutableList<Long>>()
        c.msgs.forEachIndexed { i, (sender, body) ->
            val at = base + i * 60_000L
            if (!Parser.isFinancialSender(sender)) return@forEachIndexed
            if (Parser.hasSuspiciousLink(body, sender)) return@forEachIndexed
            val up = sender.uppercase()
            val side = up in Parser.walletSenders || up in Parser.otherSenders
            val t = Parser.parseSms(body, at, sender)?.let { if (side) it.copy(account = "") else it } ?: return@forEachIndexed
            val k = if (up in Parser.walletSenders) Classifier.Result(Kind.IGNORE, "Wallet") else Classifier.classify(t, emptyList())
            // As Ingest does: the same alert twice within 45 seconds is one payment; the same words later are another.
            val prior = seen.getOrPut(up + "|" + t.raw) { mutableListOf() }
            if (prior.any { kotlin.math.abs(it - at) <= 45_000L }) return@forEachIndexed
            val rid = if (prior.isNotEmpty() && t.ref == null) t.id + "~" + (at / 60_000L) else t.id
            prior.add(at)
            if (rid !in rows) rows[rid] = Row(rid, t.date, t.paise, t.direction, t.counterparty, t.ref, t.raw, t.source, t.account, k.kind, k.category, t.ms)
        }
        val canon = Reconcile.dedupCrossBank(Reconcile.canonicalizeAccounts(rows.values.toList()))
        val done = Reconcile.pairRefunds(Reconcile.detectSelfTransfers(Reconcile.walletSpends(Reconcile.dedupEchoes(Reconcile.dedupBillers(Reconcile.inferEmiSeries(canon, emptySet()))))), emptyMap()).rows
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
        // The cases still open (bugs in later batches, and the non-English alerts Zelu does not read). A fix that makes one
        // of them right should take it off this list; any other case that goes wrong fails the build.
        const val REPORT_ONLY = false
        // Still open: a merchant's full refund is asked about first (by design), Hindi and Marathi messages (English only
        // for now), a gift from a person, and a sender id ending in "-P" (a promotional header).
        val KNOWN_OPEN = setOf(
            "ref-4", "ref-5", "ref-6", "inc-6", "lang-4", "lang-6", "lang-8", "lang-9", "lang-10", "lang-11", "lang-12",
            "lang-13", "odd-22",
        )
    }
}
