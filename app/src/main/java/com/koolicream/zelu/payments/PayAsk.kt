package com.koolicream.zelu

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp

// The payment page's questions from old Zelu, one quiet card at a time, the most useful first: the same payment twice, a refund that
// may belong to an earlier payment, a payee written two ways, and an EMI that may be a loan's. Answering shows a toast with Undo.
// The logic is old Zelu's (OldPaymentPage, Analytics, Reconcile's refund pairs, PayeeMatch, LoanLink); only the drawing is new.

internal sealed class PayAsk(val key: String) {
    /** Two messages that may be one payment. [drop] is left out on "Count once"; [minutes] when the other came just before. */
    class Twin(val a: Row, val b: Row, val other: Row, val drop: Row, val minutes: Int?) : PayAsk("twin|" + listOf(a.id, b.id).sorted().joinToString("|"))
    class Refund(val refund: Row, val purchase: Row) : PayAsk("refund|" + refund.id + "|" + purchase.id)
    class SameName(val from: String, val to: String) : PayAsk("same|" + PayeeMatch.pairKey(from, to))
    class Loan(val row: Row, val loan: String) : PayAsk("loan|" + row.id + "|" + loan)
}

/** Payments told twice that no one has answered yet, newest first: what Payments asks about by itself (a split's parts aside). */
internal fun payTwins(rows: List<Row>, dupOk: Set<String>): List<Pair<Row, Row>> =
    Analytics.possibleDuplicates(rows, dupOk).filter { (a, b) -> !a.id.contains('#') && !b.id.contains('#') && a.kind != Kind.IGNORE && b.kind != Kind.IGNORE }

/** What the payment [r] may need settled, the most useful first. */
internal fun payAsks(r: Row, rows: List<Row>, refunds: List<Pair<Row, Row>>, dupOk: Set<String>, notSame: Set<String>): List<PayAsk> = buildList {
    if (r.kind == Kind.IGNORE || r.id.contains('#')) return@buildList
    Analytics.possibleDuplicates(rows, dupOk).firstOrNull { it.first.id == r.id || it.second.id == r.id }?.let { (a, b) ->
        fun info(x: Row) = (if (!x.counterparty.isNullOrBlank()) 1 else 0) + (if (!x.ref.isNullOrBlank()) 1 else 0)
        add(PayAsk.Twin(a, b, if (a.id == r.id) b else a, if (info(b) > info(a)) a else b, null))
    } ?: likelyTwin(r, rows)?.takeIf { it.second > 0 && listOf(r.id, it.first.id).sorted().joinToString("|") !in dupOk }?.let { (o, m) -> add(PayAsk.Twin(o, r, o, r, m)) }
    refunds.firstOrNull { it.first.id == r.id }?.let { add(PayAsk.Refund(r, it.second)) }
    val payee = r.counterparty?.takeIf { it.isNotBlank() } ?: return@buildList
    val counts = rows.mapNotNull { it.counterparty?.takeIf { c -> c.isNotBlank() } }.groupingBy { it }.eachCount()
    val close = PayeeMatch.closeTo(payee, counts, counts.keys.filter { PayeeMatch.pairKey(payee, it) in notSame }.toSet())
    close.firstOrNull()?.let { add(PayAsk.SameName(payee, it)) }
    if (close.isEmpty()) LoanLink.maybeLoans(r, counts.keys).firstOrNull { PayeeMatch.pairKey(payee, it) !in notSame }?.let { add(PayAsk.Loan(r, it)) }
}

/** The first question that applies, as one card: an icon, the question, a quiet line, and the two answers (yes in ink). */
@Composable internal fun AskCard(s: AppState, r: Row, today: String, modifier: Modifier = Modifier) {
    val c = Look.colors
    val all = remember(s.rows, s.refundSuggestions, s.dupOk, s.notSamePairs, r) { payAsks(r, s.rows, s.refundSuggestions, s.dupOk, s.notSamePairs) }
    // An answer hides its card at once, until the payments are read again with it; Undo then brings the card back.
    var answered by remember(all) { mutableStateOf(emptySet<String>()) }
    val ask = all.firstOrNull { it.key !in answered } ?: return
    fun go(f: () -> Unit) { answered = answered + ask.key; f() }
    class Words(val icon: String, val question: String, val line: String?, val no: String, val yes: String)
    val w = when (ask) {
        is PayAsk.Twin -> Words(LineIcons.COPY, "Same payment twice?", if (ask.minutes != null) "The same amount " + plural(ask.minutes, "minute", "minutes") + " earlier"
            else "Another " + paid(ask.other.paise) + (TxnTime.label(ask.other).takeIf { it.isNotEmpty() }?.let { " at $it" } ?: " the same day"), "Two payments", "Count once")
        is PayAsk.Refund -> Words(LineIcons.UNDO, "Refund for " + niceName(ask.purchase.counterparty ?: catName(ask.purchase.category)) + "?",
            paid(ask.purchase.paise) + " paid " + payDayName(ask.purchase.date, today).let { if (it == "Today" || it == "Yesterday") it.lowercase() else "on $it" }, "No", "Yes, link it")
        is PayAsk.SameName -> Words(LineIcons.STORE, "Same as " + niceName(ask.to) + "?", null, "Different", "Same place")
        is PayAsk.Loan -> Words(LineIcons.BANK, "Is this " + niceName(ask.loan) + "’s EMI?", null, "No", "Yes")
    }
    key(ask.key) {
        Column(modifier.fillMaxWidth().riseIn(0, time = 260).raised(RoundedCornerShape(24.dp), c.low, c.card).padding(start = 16.dp, top = 16.dp, end = 12.dp, bottom = 12.dp).testTag("pay-ask")) {
            Row(Modifier.padding(end = 4.dp), verticalAlignment = Alignment.Top) {
                LineIcon(w.icon, c.ink, size = 20.dp)
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(w.question, color = c.ink, style = Look.text(15f, FontWeight.SemiBold), modifier = Modifier.semantics { heading() })
                    if (w.line != null) Text(evenAmounts(w.line), color = c.ink2, style = Look.text(14f), modifier = Modifier.padding(top = 2.dp))
                }
            }
            Row(Modifier.align(Alignment.End).padding(top = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                PayButton(w.no, PayButtonLook.TINT, Modifier.testTag("pay-ask-no")) { go {
                    when (ask) {
                        is PayAsk.Twin -> s.payTwinBoth(ask.a, ask.b)
                        is PayAsk.Refund -> s.payRefundAnswer(ask.refund, ask.purchase, yes = false)
                        is PayAsk.SameName -> s.payNotSame(ask.from, ask.to, "Kept as two places")
                        is PayAsk.Loan -> s.payNotSame(ask.row.counterparty ?: "", ask.loan, "Not " + niceName(ask.loan) + "’s EMI")
                    }
                } }
                PayButton(w.yes, PayButtonLook.INK, Modifier.testTag("pay-ask-yes")) { go {
                    when (ask) {
                        is PayAsk.Twin -> s.payTwinSame(ask.drop)
                        is PayAsk.Refund -> s.payRefundAnswer(ask.refund, ask.purchase, yes = true)
                        is PayAsk.SameName -> s.paySameName(ask.from, ask.to)
                        is PayAsk.Loan -> s.payLoanEmi(ask.row, ask.loan)
                    }
                } }
            }
        }
    }
}

/** "Report this message": an email to Zelu with the message's personal parts hidden (long numbers, UPI names). You press Send. */
internal fun AppState.reportMessage(r: Row) {
    val v = BuildConfig.VERSION_NAME
    val mail = android.content.Intent(android.content.Intent.ACTION_SENDTO, android.net.Uri.parse("mailto:"))
        .putExtra(android.content.Intent.EXTRA_EMAIL, arrayOf(Storage.reportEmail(context)))
        .putExtra(android.content.Intent.EXTRA_SUBJECT, ReportMail.subject(r, v))
        .putExtra(android.content.Intent.EXTRA_TEXT, ReportMail.body(r, v, BuildConfig.VERSION_CODE.toLong(), android.os.Build.VERSION.SDK_INT, ""))
        .addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
    runCatching { context.startActivity(mail) }.onFailure { message = LookMessage("No email app on this phone") }
}
