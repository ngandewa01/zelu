package com.koolicream.zelu

import androidx.compose.ui.res.stringResource
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Group
import androidx.compose.material.icons.automirrored.rounded.CallSplit
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.util.Calendar



// A payment as a row in a list, its amount, and the month calendar.

// A payment's name: the payee in readable case, or, when the message names none, what kind of payment it was
// (so a row never says its category twice).
internal fun rowTitle(t: Row): String = t.counterparty?.takeIf { it.isNotBlank() }?.let { niceName(it) } ?: when {
    t.kind == Kind.EXPENSE && (t.account.contains(" CC ") || t.account.endsWith(" CC")) -> "Card payment"
    t.kind == Kind.EXPENSE -> "Payment"
    t.kind == Kind.INCOME -> "Money in"
    else -> t.category
}

@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable internal fun TxnRow(t: Row, highlight: Boolean, onClick: (Row) -> Unit) {
    // Hold a payment to start picking several (see Picking); while picking, a tap ticks or unticks it.
    val picking = Picking.active
    val on = picking && Picking.has(t)
    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(if (on) ZColor.Card else androidx.compose.ui.graphics.Color.Transparent)
        .combinedClickable(onClick = { if (picking) Picking.toggle(t) else onClick(t) }, onLongClick = { Picking.toggle(t) })
        .padding(vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically) {
        if (picking) PickBox(on) else MerchantTile(t.counterparty ?: t.category, t.category, kind = t.kind)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(rowTitle(t), color = ZColor.Ink, fontSize = 15.sp, fontWeight = FontWeight.Medium,
                maxLines = 1, overflow = TextOverflow.Ellipsis)
            val at = TxnTime.label(t)
            // A foreign-currency card spend shows what was actually charged ("USD 25.00").
            val fx = remember(t.raw) { Parser.foreign(t.raw) }
            // A part of a split shows a small mark: people for a split with people, a fork for one split into categories.
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (t.id.contains('#')) {
                    val withPeople = t.id.substringBefore('#') in SplitMarks.people
                    androidx.compose.material3.Icon(if (withPeople) Icons.Rounded.Group else Icons.AutoMirrored.Rounded.CallSplit,
                        stringResource(if (withPeople) R.string.split_with_people else R.string.split_into_categories),
                        tint = ZColor.Muted, modifier = Modifier.size(14.dp))
                    Spacer(Modifier.width(4.dp))
                }
                val whole = SplitMarks.wholeOf(t)
                val nt = Notes.of(t)
                MutedText(prettyDate(t.date) + (if (at.isNotEmpty()) ", $at" else "") + " · " + (if (nt != null) "📝 $nt" else if (t.category == "Bank charges") "⚠️ " + subtitleFor(t) else subtitleFor(t)) +
                    (if (whole != null) " · " + stringResource(R.string.yours_amount, money(t.amount)) else "") +
                    (if (fx != null) " · " + Fx.label(fx) else ""), 12)
            }
        }
        Spacer(Modifier.width(10.dp))
        // Your share of a split with people: the row shows the whole payment, your part is in the line under the name.
        AmountText(SplitMarks.wholeOf(t)?.let { t.copy(paise = it) } ?: t, highlight)
    }
}

@Composable internal fun AmountText(t: Row, highlight: Boolean) {
    when (t.kind) {
        Kind.TRANSFER -> Text(stringResource(R.string.transfer), color = ZColor.Muted, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
        Kind.INVEST -> Text(money(t.amount), color = ZColor.Muted, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
        // Switched off on its page: the amount, struck through. Other ignored rows (duplicates and such) show a dash.
        Kind.IGNORE -> if (t.id in Analytics.notCounted) Text(money(t.amount), color = ZColor.Muted, fontSize = 15.sp, fontWeight = FontWeight.SemiBold,
            textDecoration = androidx.compose.ui.text.style.TextDecoration.LineThrough) else Text("—", color = ZColor.Muted, fontSize = 14.sp)
        Kind.INCOME, Kind.REFUND, Kind.BORROWED ->
            Text("+" + money(t.amount), color = ZColor.Income, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
        else -> Text("−" + money(t.amount),
            color = if (highlight && t.kind == Kind.EXPENSE) ZColor.Accent else ZColor.Ink,   // spending is normal: not red
            fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
    }
}

@Composable internal fun DailyCalendarBlock(
    allRows: List<Row>, list: List<Row>, f: Analytics.Filter, month: String, account: String,
    daySel: Int, onDay: (Int) -> Unit, onRowClick: (Row) -> Unit,
    showCal: Boolean = true, showList: Boolean = true, excludeEmi: Boolean = false,
) {
    val bigIds = Analytics.bigSpendIds(list)
    // The days follow "Exclude EMI" like the rest of the page.
    val daily = Analytics.dailyTotals(if (excludeEmi) allRows.filter { it.category != "EMI" } else allRows, month, account)
    if (showCal) Panel {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Eyebrow(stringResource(R.string.daily_spend))
            InfoDot(stringResource(R.string.darker_days_cost_more_tap))
        }
        Spacer(Modifier.height(8.dp))
        Calendar(month, daily, daySel, onDay)
    }
    if (showList && daySel > 0) {
        val dayStr = "%s-%02d".format(month, daySel)
        val dayRows = SplitMarks.forDisplay(list.filter { it.date == dayStr }).sortedByDescending { it.amount }
        val dtot = dayRows.filter { it.kind == Kind.EXPENSE }.rupees()
        Panel {
            Eyebrow(stringResource(R.string.spent, daySel, Dates.monthLong(month), money(dtot)))
            if (dayRows.isEmpty()) { Spacer(Modifier.height(6.dp)); MutedText(stringResource(R.string.no_transactions_on_this_day)) }
            else dayRows.forEach { TxnRow(it, bigIds.contains(it.id), onRowClick) }
        }
    }
}

@Composable internal fun Calendar(month: String, daily: DoubleArray, daySel: Int, onDay: (Int) -> Unit) {
    val dim = Dates.daysInMonth(month)
    val max = (daily.maxOrNull() ?: 1.0).coerceAtLeast(1.0)
    val (y, mo) = month.split("-").map { it.toInt() }
    val cal = java.util.GregorianCalendar(Dates.IST); cal.clear(); cal.set(y, mo - 1, 1)
    val firstWeekday = (cal.get(java.util.Calendar.DAY_OF_WEEK) + 5) % 7 // Mon=0
    val cells = ArrayList<Int>() // 0 = blank
    repeat(firstWeekday) { cells.add(0) }
    for (d in 1..dim) cells.add(d)
    while (cells.size % 7 != 0) cells.add(0)

    Row(Modifier.fillMaxWidth()) {
        listOf("M", "T", "W", "T", "F", "S", "S").forEach {
            Box(Modifier.weight(1f), contentAlignment = Alignment.Center) { MutedText(it, 10) }
        }
    }
    cells.chunked(7).forEach { week ->
        Row(Modifier.fillMaxWidth().padding(top = 5.dp), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
            week.forEach { d ->
                if (d == 0) {
                    Box(Modifier.weight(1f).aspectRatio(0.8f))
                } else {
                    val v = daily[d]
                    val alpha = if (v <= 0) 0f else (0.18f + (v / max).toFloat() * 0.72f)
                    val bg = if (alpha == 0f) Color.Transparent else ZColor.Accent.copy(alpha = alpha)
                    Box(
                        Modifier.weight(1f).aspectRatio(0.8f).clip(RoundedCornerShape(9.dp))
                            .background(bg)
                            .border(if (daySel == d) 2.dp else 0.dp, if (daySel == d) ZColor.Ink else Color.Transparent, RoundedCornerShape(9.dp))
                            .clickable { onDay(d) },
                        contentAlignment = Alignment.Center,
                    ) {
                        // The day and what it cost; on a dark (heavy) day the text turns light so it stays readable.
                        val ink = if (alpha > 0.55f) ZColor.Paper else ZColor.InkSoft
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text("$d", color = ink, fontSize = 11.sp, lineHeight = 13.sp, fontWeight = if (daySel == d) FontWeight.Bold else FontWeight.Normal)
                            if (v > 0) Text("₹" + shortAmt(v), color = ink, fontSize = 9.sp, lineHeight = 10.sp, maxLines = 1, softWrap = false)
                        }
                    }
                }
            }
        }
    }
}
