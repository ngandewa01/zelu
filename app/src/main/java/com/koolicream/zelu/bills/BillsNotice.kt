package com.koolicream.zelu

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp

// The one line above the bills. The mock has one, "Bills tick off by themselves with bank SMS"; what else needs an answer from
// you (an update, a new account, a trip...) takes its place in the same look, one at a time and only while there is something.

/** One thing to say, its button, and how to be rid of it. */
internal class Notice(val icon: String, val text: String, val go: String?, val onGo: () -> Unit, val no: String? = null, val onNo: (() -> Unit)? = null)

@Composable internal fun BillsNotice(s: AppState, accounts: List<AccountBook.Acct>?, nudge: Boolean, onAllow: () -> Unit, modifier: Modifier) {
    val n = rememberUpdateNotice() ?: (if (nudge) Notice(LineIcons.SMS, "Bills tick off by themselves with bank SMS", "Allow", onAllow) else null)
        ?: rememberSetupNotice() ?: newAccountNotice(s, accounts) ?: alertsNotice(s) ?: tripNotice(s) ?: paybackNotice(s) ?: olderNotice(s) ?: return
    androidx.compose.runtime.SideEffect { PerfProbe.mark("billsNotice.composed") }
    val c = Look.colors
    // Two answers sit under the words; a single one beside them, as in the mock.
    val two = n.no != null && n.go != null
    Column(modifier.fillMaxWidth().padding(top = 24.dp).testTag("bills-notice").raised(RoundedCornerShape(20.dp), c.low, c.card).padding(start = 16.dp, end = 8.dp, top = 8.dp, bottom = 8.dp)) {
        Row(Modifier.fillMaxWidth().heightIn(min = 44.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
            LineIcon(n.icon, c.ink)
            Text(evenAmounts(n.text), color = c.ink2, style = Look.text(14f), modifier = Modifier.weight(1f))
            if (!two && n.go != null) SmallButton(n.go, Fill.TINT, onClick = n.onGo)
        }
        if (two) Row(Modifier.padding(start = 36.dp, top = 4.dp), Arrangement.spacedBy(8.dp)) {
            SmallButton(n.go!!, Fill.TINT, onClick = n.onGo); SmallButton(n.no!!, Fill.NONE) { n.onNo?.invoke() }
        }
    }
}

/** An account that showed up in your messages after you set things up. */
private fun newAccountNotice(s: AppState, accounts: List<AccountBook.Acct>?): Notice? {
    if (!s.acctConfirmed) return null
    val cash = s.context.getString(R.string.cash_label)
    // Cash you typed in is not an account Zelu found.
    val new = accounts.orEmpty().filter { !it.declined && it.key !in s.registry && it.count > 0 && !it.key.equals("cash", ignoreCase = true) && it.key != "manual" && !it.key.equals(cash, ignoreCase = true) &&
        (it.count >= 2 || it.balance != null || it.limit != null || it.type == "loan") }
    val a = new.firstOrNull() ?: return null
    return Notice(LineIcons.BANK, if (new.size == 1) "New account found: " + AccountBook.displayName(a.key) else "${new.size} new accounts found", "Review", { s.stage = Stage.ACCOUNTS })
}

private fun alertsNotice(s: AppState): Notice? = if (!s.notifBlocked) null
    else Notice(LineIcons.BELL, "Alerts are off, so Zelu can’t remind you of bills", "Turn on", { s.fixNotif() })

private fun hints(s: AppState) = s.context.getSharedPreferences("zelu_hints", android.content.Context.MODE_PRIVATE)
private fun rememberNo(s: AppState, key: String, id: String) = hints(s).let { p -> p.edit().putStringSet(key, (p.getStringSet(key, emptySet()) ?: emptySet()) + id).apply() }

/** A burst of spending around a flight or hotel: offers to group it as an event, once per trip. */
@Composable private fun tripNotice(s: AppState): Notice? {
    var no by remember { mutableStateOf(hints(s).getStringSet("trip_no", emptySet()) ?: emptySet()) }
    val t = remember(s.rows, Events.byId, no, Events.ready) { if (!Events.ready) null else TripGuess.find(s.rows, Dates.today(), no) { Events.of(it) != null } } ?: return null
    val span = if (t.from == t.to) prettyDate(t.from) else prettyDate(t.from) + " – " + prettyDate(t.to)
    return Notice(LineIcons.CALENDAR, "Looks like a trip, $span: ${t.rows.size} payments, " + billAmount(t.rows.sumOf { it.amount }), "Make event", {
        s.newEventPreset = s.context.getString(R.string.trip_guess_name, MONTH_ABBR[t.from.substring(5, 7).toInt() - 1]) to t.rows; s.newEventOpen = true
    }, "No", { rememberNo(s, "trip_no", t.key); no = no + t.key })
}

/**
 * You owe someone (they paid for you) and a payment to them has just gone out: asks if it is the payback. Yes settles what
 * you owe and keeps the payment out of your spending, so it isn't counted twice.
 */
@Composable private fun paybackNotice(s: AppState): Notice? {
    var no by remember { mutableStateOf(hints(s).getStringSet("payback_no", emptySet()) ?: emptySet()) }
    val (r, p) = remember(s.rows, s.repaid, no) {
        val owed = personBalances(s.rows, s.repaid).filter { it.borrowedLeft > 0.5 }; val since = Dates.shiftDays(Dates.today(), -10)
        s.rows.asSequence().filter { r -> r.direction == Dir.DEBIT && r.date >= since && r.id !in no && r.source != "manual" && (r.kind == Kind.EXPENSE || r.kind == Kind.TRANSFER || r.kind == Kind.LENT) }
            .sortedByDescending { it.ms }.mapNotNull { r ->
                val cp = (r.counterparty ?: "").lowercase()
                owed.firstOrNull { p -> val first = p.name.trim().split(" ").first().lowercase(); first.length >= 3 && cp.contains(first) && r.amount <= p.borrowedLeft + 1.0 }?.let { r to it }
            }.firstOrNull()
    } ?: return null
    fun done() { rememberNo(s, "payback_no", r.id); no = no + r.id }
    return Notice(LineIcons.PEOPLE, "Paying " + niceName(p.name) + " back? " + billAmount(r.amount) + " on " + prettyDate(r.date) + ", you owe " + billAmount(p.borrowedLeft), "Yes, settle it", {
        val key = "b:" + p.name.lowercase().trim()
        s.setRepayment(key, (s.repaid[key] ?: 0.0) + r.amount); s.decide(r.id, Kind.TRANSFER, "Repayment", r.counterparty, false); done()
    }, "Not this", { done() })
}

/** The first read stopped before the oldest messages: says from when, and offers the rest. */
private fun olderNotice(s: AppState): Notice? = if (s.olderSkippedFrom <= 0L || s.loading) null
    else Notice(LineIcons.SMS, "Payments from " + prettyDate(Dates.fmtMs(s.olderSkippedFrom)), "Read older", { s.rescan(notify = true, depth = 100_000) }, "Not now", { s.dismissOlder() })
