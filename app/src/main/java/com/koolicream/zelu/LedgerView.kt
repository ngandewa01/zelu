@file:OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)

package com.koolicream.zelu

import androidx.compose.ui.text.withStyle
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.platform.testTag

import androidx.compose.material.icons.rounded.MoveToInbox
import androidx.compose.material.icons.rounded.Block
import androidx.compose.material.icons.rounded.AccountBalanceWallet
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.RealEstateAgent
import androidx.compose.material.icons.rounded.AccountBalance
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.ui.graphics.luminance
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Savings
import androidx.compose.material.icons.rounded.Category
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.automirrored.rounded.TrendingUp
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.CreditCard
import androidx.compose.material.icons.rounded.Lightbulb
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.People
import androidx.compose.material.icons.rounded.Group
import androidx.compose.material.icons.automirrored.rounded.CallSplit
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.foundation.gestures.animateScrollBy
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Calendar
import java.util.Locale

// A payment's name: the payee in readable case, or, when the message names none, what kind of payment it was
// (so a row never says its category twice).
private val LOAN_NAME = Regex(".*\\bLoan \\d{3,4}$")

internal fun rowTitle(t: Row): String = t.counterparty?.takeIf { it.isNotBlank() }?.let { niceName(it) } ?: when {
    t.kind == Kind.EXPENSE && (t.account.contains(" CC ") || t.account.endsWith(" CC")) -> "Card payment"
    t.kind == Kind.EXPENSE -> "Payment"
    t.kind == Kind.INCOME -> "Money in"
    else -> t.category
}

@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable internal fun TxnRow(t: Row, highlight: Boolean, onClick: (Row) -> Unit, onPickCategory: ((Row) -> Unit)? = null,
                                  showDate: Boolean = true, lentTag: Boolean = false) {
    // Hold a payment to start picking several (see Picking); while picking, a tap ticks or unticks it.
    val picking = Picking.active
    val on = picking && Picking.has(t)
    Row(Modifier.staggerIn().writeIn(t.id, t.ms).fillMaxWidth().clip(zRound(12.dp)).background(if (on) ZColor.Card else if (lentTag && t.kind == Kind.LENT) ZColor.IncomeSoft.copy(alpha = 0.55f) else androidx.compose.ui.graphics.Color.Transparent)
        .combinedClickable(onClick = { if (picking) Picking.toggle(t) else onClick(t) }, onLongClick = { Picking.toggle(t) })
        .padding(vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically) {
        if (picking) PickBox(on) else MerchantTile(t.counterparty ?: t.category, t.category, kind = t.kind)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
            Text(rowTitle(t), color = ZColor.Ink, fontSize = 15.sp, fontWeight = FontWeight.Medium, modifier = Modifier.weight(1f, fill = false),
                maxLines = 1, overflow = TextOverflow.Ellipsis)
            // Money you are to get back says so.
            if (lentTag && t.kind == Kind.LENT) Text(stringResource(R.string.to_get_tag), color = ZColor.Income, fontSize = 11.sp, fontWeight = FontWeight.SemiBold,
                modifier = Modifier.padding(start = 6.dp).clip(zRound(6.dp)).background(ZColor.IncomeSoft).padding(horizontal = 6.dp, vertical = 1.dp))
            }
            val at = TxnTime.label(t)
            // Under a day heading the date is not repeated: just the time of day.
            val whenText = if (showDate) prettyDate(t.date) + (if (at.isNotEmpty()) ", $at" else "") else at
            val lead = if (whenText.isEmpty()) "" else " · "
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
                // Where a page offers it, a payment nothing could sort carries a small tappable "Uncategorised ▾" in place of its
                // category, which opens the category choice right there.
                val sortable = onPickCategory != null && !picking && t.kind == Kind.EXPENSE && t.category == "Unknown"
                if (sortable) {
                    MutedText(whenText + lead, 12)
                    Text(stringResource(R.string.categorise_pill), color = ZColor.Warn, fontSize = 11.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, softWrap = false,
                        modifier = Modifier.clip(zRound(10.dp)).background(ZColor.WarnSoft).clickable { onPickCategory?.invoke(t) }
                            .padding(horizontal = 8.dp, vertical = 2.dp))
                } else
                MutedText(whenText + lead + (if (nt != null) "📝 $nt" else if (t.category == "Bank charges") "⚠️ " + subtitleFor(t) else subtitleFor(t)) +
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
        // Money between your own accounts: its amount in grey with ⇄, so every row has an amount to scan.
        Kind.TRANSFER -> Text("⇄ " + money(t.amount), fontFamily = ZStyle.num, color = ZColor.Muted, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
        Kind.INVEST -> Text(money(t.amount), fontFamily = ZStyle.num, color = ZColor.Muted, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
        // Switched off on its page: the amount, struck through. Other ignored rows (duplicates and such) show a dash.
        Kind.IGNORE -> if (t.id in Analytics.notCounted) Text(money(t.amount), fontFamily = ZStyle.num, color = ZColor.Muted, fontSize = 15.sp, fontWeight = FontWeight.SemiBold,
            textDecoration = androidx.compose.ui.text.style.TextDecoration.LineThrough) else Text("—", color = ZColor.Muted, fontSize = 14.sp)
        Kind.INCOME, Kind.REFUND, Kind.BORROWED ->
            Text("+" + money(t.amount), fontFamily = ZStyle.num, color = ZColor.Income, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
        else -> Text(money(t.amount), fontFamily = ZStyle.num,   // spending as a plain amount; only money in gets a +
            color = if (highlight && t.kind == Kind.EXPENSE) ZColor.Accent else ZColor.Ink,   // spending is normal: not red
            fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
    }
}

// ---------- Ledger ----------

// A credit-card bill settles spends already counted, so it is not new spending.
private fun isCardBill(r: Reminder) = r.minAmount != null || r.account.contains(" CC ") || r.account.startsWith("CC ") || r.account.endsWith(" CC")

@Composable internal fun LedgerView(
    allRows: List<Row>, list: List<Row>, f: Analytics.Filter, accounts: List<String>,
    month: String, account: String, daySel: Int, onDay: (Int) -> Unit,
    onRowClick: (Row) -> Unit,
    onDrill: (String, List<Row>) -> Unit,
    excludeEmi: Boolean = false,
    repaid: Map<String, Double> = emptyMap(),
    onOpenLend: (String) -> Unit = {},
    onOpenBorrow: (String) -> Unit = {},
    fixed: Map<String, Double> = emptyMap(),
    onOpenFixed: () -> Unit = {},
    balances: Map<String, Pair<Double, Long>> = emptyMap(),
    limits: Map<String, Pair<Double, Long>> = emptyMap(),
    reminders: List<Reminder> = emptyList(),
    onOpenCard: (String) -> Unit = {},
    onToggleEmi: () -> Unit = {},
    onEditBudget: () -> Unit = {},
    onOpenDues: () -> Unit = {},
    reminderState: Map<String, Boolean> = emptyMap(),
    attention: Map<String, Attention> = emptyMap(),
    budgets: Map<String, Double> = emptyMap(),
    onOpenSpend: () -> Unit = {},
    onAdd: () -> Unit = {},
    onSetBudget: (Double, Boolean) -> Unit = { _, _ -> },
    monthlyBudget: Double = 0.0,
    onOpenPeople: () -> Unit = {},
    onChangeType: (String) -> Unit = {},
    onDeclineAccount: (String) -> Unit = {},
    onOpenAccount: (String) -> Unit = {},
    repayLog: List<Storage.RepayEntry> = emptyList(),
    onMarkReminder: (String, Boolean) -> Unit = { _, _ -> },
    onOpenLoans: () -> Unit = {},
) {
    val s = Analytics.summarize(list)

    // Heads up — budgets nearly used or exceeded, and cards running low (current month only).
    // They show as chips on the Home card.
    val glanceAlerts = ArrayList<Triple<String, Boolean, () -> Unit>>()   // (what, over?, open)
    val glanceAlertPct = ArrayList<Int>()
    run {
        if (f.period == "month" && f.month == Dates.todayMonth()) {
            // (over?, ratio, icon, title, detail, onClick)
            data class Alert(val over: Boolean, val ratio: Double, val icon: androidx.compose.ui.graphics.vector.ImageVector,
                             val title: String, val detail: String, val go: () -> Unit)
            val alerts = ArrayList<Alert>()
            val totals = Analytics.categoryTotals(allRows, f.month, "All")
            val dayNow = MonthCycle.dayIndex(f.month, Dates.today()); val dimNow = MonthCycle.length(f.month)
            val (mFrom, mTo) = MonthCycle.range(f.month)
            budgets.forEach { (c, b) ->
                val v = totals[c] ?: 0.0
                if (b > 0 && v < b * 0.8 && dayNow >= 5 && v / b > dayNow.toDouble() / dimNow + 0.2) {
                    alerts.add(Alert(false, v / b, CatIcons.forCategory(c) ?: Icons.Rounded.Warning, c,
                        "Running ahead: " + (v / b * 100).toInt() + "% of the budget gone, " + (dayNow * 100 / dimNow) + "% of the month passed",
                    ) { onDrill(c, allRows.filter { it.kind == Kind.EXPENSE && it.category == c && it.date in mFrom..mTo }) })
                }
                if (b > 0 && v >= b * 0.8) {
                    val over = v > b
                    alerts.add(Alert(over, v / b, CatIcons.forCategory(c) ?: Icons.Rounded.Warning,
                        c,
                        if (over) money(v - b) + " over your " + money(b) + " budget"
                        else money(b - v) + " left of your " + money(b) + " budget",
                    ) { onDrill(c, allRows.filter { it.kind == Kind.EXPENSE && it.category == c && it.date in mFrom..mTo }) })
                }
            }
            accounts.filter { it.contains(" CC ") }.forEach { a ->
                val avail = limits[a]?.let { it.first - Analytics.cardUsedSince(allRows, a, it) }
                val total = limits["$a#total"]?.first
                if (avail != null && total != null && total > 0 && avail < total * 0.2) {
                    val used = 1.0 - avail / total
                    alerts.add(Alert(avail < total * 0.1, used, Icons.Rounded.CreditCard,
                        a + " is " + (used * 100).toInt() + "% used", money(avail) + " of " + money(total) + " left") { onOpenCard(a) })
                }
            }
            val shownAlerts = alerts.sortedByDescending { it.ratio }.take(3)
            shownAlerts.forEach { a -> glanceAlerts.add(Triple(a.title, a.over, a.go)); glanceAlertPct.add((a.ratio * 100).toInt()) }
        }
    }

    // Home looks ahead: what you can still spend, what's due and where the month will end.
    // Where the money went is on the Spend tab, so it isn't repeated here.
    // On a gradient theme the spend card sits straight on the page, with no white card around it.
    // A newer version on Play shows as a banner first thing on Home.
    UpdateBanner()
    HeroPanel {
        val isMonth = f.period == "month"
        val liveMonth = isMonth && f.month == Dates.todayMonth()
        val budget = monthlyBudget
        val emiAmt = list.filter { it.kind == Kind.EXPENSE && it.category == "EMI" }.rupees()
        val today = Dates.today()
        // Bills still to pay this month, overdue ones included, settled the same way as on Dues. A card bill pays for
        // spends already counted, so it doesn't use up the budget.
        val autoPaid = remember(reminders, allRows) { autoSettledReminders(reminders, allRows) }
        val billsLeft = if (!liveMonth) 0.0 else reminders.filter { r ->
            !(reminderState[r.id] ?: (r.done || r.id in autoPaid)) && !isCardBill(r) && MonthCycle.range(f.month).let { (a, b) -> r.dueDate in a..b }
        }.sumOf { it.amount }
        val daysLeft = if (liveMonth) MonthCycle.length(f.month) - MonthCycle.dayIndex(f.month, today) + 1 else 0
        val free = budget - s.spent - billsLeft
        // One shape with or without a budget: what you spent, a thin bar and one pill under it. Setting a budget fills the
        // pill and the bar; nothing else on the card moves. The bolder themes draw it on a two-colour gradient.
        val hero = ZColor.Hero
        val onHero = hero != null
        val heroInk = hero?.let { Color(it.ink) } ?: ZColor.Ink
        val soft = if (onHero) heroInk.copy(alpha = 0.82f) else ZColor.Muted
        val hasBudget = isMonth && budget > 0
        // heatColor: 2.0 is plenty of room (green), 0.0 is none (red); here, the share of the budget that is left, doubled.
        // Graphite stays black-and-white: the amount and line are plain ink, orange marks the dots and forecast.
        val mono = PALETTES[ZTheme.palette].name == "Graphite" || ZStyle.apple
        val heat = if (mono) ZColor.Ink else heatColor(if (hasBudget) 2.0 * (1.0 - s.spent / budget) else 2.0)
        val prevMonth = if (isMonth) Dates.shiftMonth(f.month, -1) else ""
        // Day N of this month against day N of the last one; with a payday month, days are counted from its first day.
        val cutDay = if (liveMonth) MonthCycle.dayIndex(f.month, today) else 99
        val prevSpent = if (!isMonth) 0.0 else Analytics.filter(allRows, f.copy(month = prevMonth))
            .filter { it.kind == Kind.EXPENSE && MonthCycle.dayIndex(prevMonth, it.date) <= cutDay && !(excludeEmi && it.category == "EMI") }.rupees()
        // Month-end estimate from the same numbers as above: spent, bills still due, and a normal day's spending
        // (last 30 days, big one-offs left out) for the days still to come.
        // The rest of the month, day by day: each remaining day counts at the usual amount for its weekday.
        val usual = remember(allRows, account, excludeEmi, today, liveMonth) {
            if (!liveMonth) emptyMap()
            else Analytics.weekdayUsual(allRows.filter { (account == "All" || it.account == account) && !(excludeEmi && it.category == "EMI") }, today)
        }
        val left = remember(f, today, liveMonth) { if (!liveMonth) emptyList() else Analytics.daysLeftByWeekday(f.month, today) }
        val restDays = left.sumOf { it.second }
        val rest = left.sumOf { (wd, n) -> n * (usual[wd] ?: 0.0) }
        // Money friends paid back for things you paid for (lent), dated inside the period shown, is not your spending.
        val recovered = remember(repayLog, f) {
            val (from, to) = Analytics.range(f)
            repayLog.filter { !it.key.startsWith("b:") && it.date >= from && it.date <= to }.sumOf { it.amount }
        }
        val heroSpent = (s.spent - recovered).coerceAtLeast(0.0)
        val forecast = if (!liveMonth || heroSpent <= 0) 0.0 else heroSpent + billsLeft + rest
        var openDays by remember { mutableStateOf(false) }
        var howOpen by remember { mutableStateOf(false) }
        var explain by remember { mutableStateOf(false) }
        // The day a finger is on while dragging along the chart; the number above follows it.
        var scrubDay by remember { mutableStateOf<Int?>(null) }
        val dim = if (isMonth) MonthCycle.length(f.month) else 31
        val untilDay = if (liveMonth) MonthCycle.dayIndex(f.month, today) else dim
        val dayWord = if (isMonth) Dates.monthLabel(f.month).take(3) else ""
        // "8 Dec" for day 8 of a calendar month; with a payday month, day N is a date in either month ("29 Nov").
        fun dayText(d: Int) = if (isMonth && MonthCycle.rule.payday) dayMonth(MonthCycle.dateAt(f.month, d)) else "$d $dayWord"
        val perDay = remember(list, dim, isMonth) {
            DoubleArray(dim + 1).also { a -> if (isMonth) list.filter { it.kind == Kind.EXPENSE }.forEach { a[MonthCycle.dayIndex(f.month, it.date).coerceIn(1, dim)] += it.paise / 100.0 } }
        }
        val running = remember(perDay, untilDay) {
            ArrayList<Double>(untilDay).also { r -> var acc = 0.0; for (d in 1..untilDay) { acc += perDay[d]; r.add(acc) } }
        }
        val peaks = remember(perDay, untilDay, list) {
            spendPeaks(perDay, untilDay) { d ->
                list.filter { it.kind == Kind.EXPENSE && MonthCycle.dayIndex(f.month, it.date) == d }.maxByOrNull { it.paise }
                    ?.let { r -> niceName(r.counterparty?.takeIf { it.isNotBlank() } ?: r.category) }
            }
        }
        val shownSpent = scrubDay?.let { running.getOrNull(it - 1) } ?: heroSpent
        Column(if (hero == null) Modifier.pageTurn(f.month + f.period).fillMaxWidth().then(if (ZStyle.passbook) Modifier.ledgerRule() else Modifier) else Modifier.fillMaxWidth().lift(zRound(16.dp), 3).clip(zRound(16.dp))
            .background(androidx.compose.ui.graphics.Brush.linearGradient(listOf(Color(hero.from), Color(hero.to)))).puffShine(zRound(16.dp), 0.28f).padding(14.dp)) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                // The label gives way to the chip, which stays on one line.
                Box(Modifier.weight(1f).padding(end = 8.dp)) {
                    Eyebrow(scrubDay?.let { stringResource(R.string.spent_by, dayText(it)) } ?: stringResource(R.string.spent_label), soft)
                }
                if (prevSpent > 0 && s.spent > 0) {
                    val diff = Math.round((s.spent - prevSpent) / prevSpent * 100).toInt()
                    val down = diff <= 0
                    Box(Modifier.clip(zRound(10.dp)).background(if (down) ZColor.IncomeSoft else ZColor.WarnSoft)
                        .padding(horizontal = 9.dp, vertical = 4.dp)) {
                        // Says which days it compares: while the month runs, the same days of last month ("vs 1–8 Oct").
                        val vs = if (MonthCycle.rule.payday) {
                            if (liveMonth) dayMonth(MonthCycle.range(prevMonth).first) + "–" + dayMonth(MonthCycle.dateAt(prevMonth, cutDay)) else Dates.monthLabel(prevMonth)
                        } else Dates.monthLabel(prevMonth).take(3).let { m -> if (liveMonth) "1–$cutDay $m" else m }
                        Text((if (down) "▼ " else "▲ ") + Math.abs(diff) + "% vs " + vs,
                            color = if (down) ZColor.Income else ZColor.Warn, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, softWrap = false)
                    }
                }
            }
            // The number itself says how much of the budget is gone: 20 steps from green to red. With no budget it stays plain.
            Row(verticalAlignment = Alignment.Bottom) {
                RollingText(money(shownSpent), color = if (onHero) heroInk else if (hasBudget) heat else ZColor.Ink, fontSize = 38.sp, fontWeight = FontWeight.SemiBold)
            }
            // The month as one line: spent so far, where it is heading, and the budget. Tapping it edits the budget.
            if (isMonth && s.spent > 0) {
                val lineColor = if (onHero) heroInk else if (ZStyle.apple) ZColor.Accent else if (hasBudget) heat else ZColor.Ink
                Spacer(Modifier.height(10.dp))
                SpendLine(running, dim, untilDay, if (liveMonth) forecast else 0.0, if (hasBudget) budget else 0.0, lineColor,
                    if (onHero) heroInk else ZColor.Ink, if (onHero) heroInk.copy(alpha = 0.95f) else soft, if (onHero) heroInk.copy(alpha = 0.18f) else ZColor.Line,
                    f.month, liveMonth, peaks, { d -> dayText(d) }, { scrubDay = it },
                    // Tapping the line shows how the month-end estimate was worked out (and leads on to the budget).
                    { if (liveMonth && forecast > 0) explain = true else onEditBudget() },
                    Modifier.clip(zRound(12.dp)),
                    tickLabel = { d -> if (MonthCycle.rule.payday) dayMonth(MonthCycle.dateAt(f.month, d)) else d.toString() },
                    // Amber on a gradient with white text; on the light (lime) gradient the dark ink reads better.
                    budgetLine = if (onHero) (if (heroInk.luminance() > 0.5f) Color(0xFFFFC53D) else heroInk) else null,
                    dot = if (mono && !onHero) ZColor.Warn else lineColor)
                if (explain) {
                    androidx.compose.material3.AlertDialog(onDismissRequest = { explain = false }, containerColor = ZColor.Card,
                        // ⓘ beside the title opens how the numbers are worked out, in a box of its own.
                        title = { Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(stringResource(R.string.estimate_title, money(forecast)), color = ZColor.Ink, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f, fill = false))
                            Spacer(Modifier.width(8.dp))
                            Box(Modifier.size(24.dp).clip(CircleShape).border(1.5.dp, ZColor.Accent, CircleShape).clickable { howOpen = true }
                                .spoken(stringResource(R.string.estimate_how_title)), contentAlignment = Alignment.Center) {
                                Text("i", color = ZColor.Accent, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, fontStyle = androidx.compose.ui.text.font.FontStyle.Italic)
                            }
                        } },
                        text = { Column {
                            @Composable fun line(k: String, v: String) = Row(Modifier.fillMaxWidth().padding(vertical = 3.dp)) {
                                Text(k, color = ZColor.Ink, fontSize = 14.sp, modifier = Modifier.weight(1f)); Text(v, color = ZColor.Ink, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                            }
                            line(stringResource(R.string.estimate_spent, untilDay), money(s.spent))
                            if (billsLeft > 0) line(stringResource(R.string.estimate_bills), "+ " + money(billsLeft))
                            // "Next 22 days ▾": tap to see the weekdays it was built from.
                            Row(Modifier.fillMaxWidth().clip(zRound(8.dp)).clickable { openDays = !openDays }.padding(vertical = 3.dp)) {
                                Text(stringResource(R.string.estimate_next, restDays) + if (openDays) "  ▴" else "  ▾", color = ZColor.Accent, fontSize = 14.sp, modifier = Modifier.weight(1f))
                                Text("+ " + money(rest), fontFamily = ZStyle.num, color = ZColor.Accent, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                            }
                            if (openDays) Column(Modifier.fillMaxWidth().padding(vertical = 4.dp).clip(zRound(10.dp)).background(ZColor.Tile)
                                .padding(horizontal = 10.dp, vertical = 6.dp)) {
                                val names = java.text.DateFormatSymbols.getInstance().shortWeekdays
                                left.forEach { (wd, n) ->
                                    val u = usual[wd] ?: 0.0
                                    Row(Modifier.fillMaxWidth().padding(vertical = 2.dp)) {
                                        Text(stringResource(R.string.estimate_weekday, n, names[wd], money(u)), color = ZColor.Ink, fontSize = 13.sp, modifier = Modifier.weight(1f))
                                        Text(money(n * u), fontFamily = ZStyle.num, color = ZColor.Ink, fontSize = 13.sp)
                                    }
                                }
                            }
                            Box(Modifier.fillMaxWidth().padding(vertical = 4.dp).height(1.dp).background(ZColor.Line))
                            Row(Modifier.fillMaxWidth().padding(vertical = 3.dp)) {
                                Text(stringResource(R.string.estimate_total), color = ZColor.Ink, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                                Text("≈ " + money(forecast), fontFamily = ZStyle.num, color = ZColor.Ink, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                            }
                            Spacer(Modifier.height(8.dp))
                            MutedText(stringResource(R.string.estimate_note), 12)
                        } },
                        confirmButton = { androidx.compose.material3.TextButton(onClick = { explain = false }) { Text(stringResource(R.string.ok_word), color = ZColor.Accent, fontWeight = FontWeight.SemiBold) } },
                        dismissButton = { androidx.compose.material3.TextButton(onClick = { explain = false; onEditBudget() }) {
                            Text(stringResource(if (hasBudget) R.string.estimate_change_budget else R.string.set_budget_action), color = ZColor.Muted) } })
                }
                if (howOpen) {
                    // The steps, then one weekday worked out with real dates: the first weekday in the list above.
                    val wd = left.firstOrNull()?.first
                    val working = remember(wd, allRows, today) {
                        if (wd == null) emptyList() else Analytics.weekdayWorking(allRows.filter { (account == "All" || it.account == account) && !(excludeEmi && it.category == "EMI") }, today, wd)
                    }
                    val longNames = java.text.DateFormatSymbols.getInstance().weekdays
                    androidx.compose.material3.AlertDialog(onDismissRequest = { howOpen = false }, containerColor = ZColor.Card,
                        title = { Text(stringResource(R.string.estimate_how_title), color = ZColor.Ink, fontWeight = FontWeight.SemiBold) },
                        text = { Column {
                            listOf(R.string.estimate_how_1, R.string.estimate_how_2, R.string.estimate_how_3).forEachIndexed { i, res ->
                                Row(Modifier.padding(vertical = 3.dp)) {
                                    Text("${i + 1}.", color = ZColor.Ink, fontSize = 13.sp, modifier = Modifier.width(18.dp))
                                    Text(stringResource(res), color = ZColor.Ink, fontSize = 13.sp, lineHeight = 18.sp)
                                }
                            }
                            if (wd != null && working.isNotEmpty()) {
                                Spacer(Modifier.height(10.dp))
                                Column(Modifier.fillMaxWidth().clip(zRound(12.dp)).background(ZColor.Tile).padding(horizontal = 10.dp, vertical = 6.dp)) {
                                    val dayName = java.text.DateFormatSymbols.getInstance().shortWeekdays[wd]
                                    working.forEach { (d, amt, w) ->
                                        Row(Modifier.fillMaxWidth().padding(vertical = 2.dp)) {
                                            Text("$dayName ${prettyDate(d)} · ${money(amt)} × ${Math.round(w * 100)}%", color = ZColor.Ink, fontSize = 12.sp, modifier = Modifier.weight(1f))
                                            Text(money(amt * w), fontFamily = ZStyle.num, color = ZColor.Ink, fontSize = 12.sp)
                                        }
                                    }
                                    Box(Modifier.fillMaxWidth().padding(vertical = 3.dp).height(1.dp).background(ZColor.Line))
                                    Row(Modifier.fillMaxWidth()) {
                                        Text(stringResource(R.string.estimate_how_usual, longNames[wd]), color = ZColor.Ink, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                                        Text(money(usual[wd] ?: 0.0), fontFamily = ZStyle.num, color = ZColor.Ink, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                                    }
                                }
                            }
                        } },
                        confirmButton = { androidx.compose.material3.TextButton(onClick = { howOpen = false }) { Text(stringResource(R.string.estimate_how_ok), color = ZColor.Accent, fontWeight = FontWeight.SemiBold) } })
                }
            }
            // One row below: a link to set a budget when there is none, and the EMI switch at the other end.
            val showEmi = emiAmt > 0 || excludeEmi
            if ((!hasBudget && isMonth) || showEmi) {
                Spacer(Modifier.height(8.dp))
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    if (!hasBudget && isMonth) Text(stringResource(R.string.set_budget_action), color = if (onHero) heroInk else ZColor.Accent, fontSize = 14.sp,
                        fontWeight = FontWeight.SemiBold, maxLines = 1, modifier = Modifier.clip(zRound(10.dp)).clickable { onEditBudget() }.padding(vertical = 8.dp, horizontal = 4.dp))
                    Spacer(Modifier.weight(1f))
                }
            }
        }

        if (glanceAlerts.isNotEmpty()) {
            Spacer(Modifier.height(10.dp))
            Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                glanceAlerts.forEachIndexed { i, (what, over, go) ->
                    val tone = if (over) ZColor.Warn else ZColor.AmberInk
                    val soft = if (over) ZColor.WarnSoft else ZColor.AmberSoft
                    Box(Modifier.clip(zRound(10.dp)).background(soft).clickable { go() }.padding(horizontal = 10.dp, vertical = 6.dp)) {
                        Text(what + " " + glanceAlertPct[i] + "%", color = tone, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
                    }
                }
            }
        }
    }

    // Recent — horizontal strip
    Panel(soft = true) {
        val linkedCards = remember(allRows) { Reconcile.linkedCardPayments(allRows) }
        val recent = SplitMarks.forDisplay(list.filter { it.kind != Kind.INVEST && it.id !in linkedCards && !it.id.endsWith("-owe") }).newestFirst()
        // A payment that wants a look wears a small mark on its card (red: nothing sorted it; amber: a refund or a message
        // twice to check). Tapping the card opens the payment, where it is settled. The cards stay in date and time order.
        val strip = recent.take(10)
        Row(Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Eyebrow(stringResource(R.string.recent))
            Row(verticalAlignment = Alignment.CenterVertically) {
                // Adding a payment is the round + button at the bottom right.
                Text(stringResource(R.string.see_all), color = ZColor.Muted, fontSize = 12.sp, fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.clickable { onDrill("All payments", recent) })
            }
        }
        Spacer(Modifier.height(8.dp))
        if (recent.isEmpty()) MutedText(stringResource(R.string.no_transactions_here))
        else if (ZStyle.apple) {
            // Apple: one grouped list (no cards inside the card), hairline dividers, a grey chevron on each row.
            recent.take(5).forEachIndexed { i, t ->
                if (i > 0) Box(Modifier.padding(start = 48.dp).fillMaxWidth().height(0.5.dp).background(ZColor.Line))
                val moneyIn = t.kind == Kind.INCOME || t.kind == Kind.REFUND || t.kind == Kind.BORROWED
                val at = TxnTime.label(t)
                Row(Modifier.fillMaxWidth().clickable { onRowClick(t) }.padding(vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                    MerchantTile(t.counterparty ?: "", t.category, 36.dp, t.kind)
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text(rowTitle(t), color = ZColor.Ink, fontSize = 15.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        MutedText(prettyDay(t.date) + (if (at.isNotEmpty()) ", $at" else ""), 12)
                    }
                    Text((if (moneyIn) "+" else "") + money(SplitMarks.wholeOf(t)?.let { it / 100.0 } ?: t.amount), color = if (moneyIn) ZColor.Income else ZColor.Ink,
                        fontSize = 15.sp, fontWeight = FontWeight.SemiBold, fontFamily = ZStyle.num)
                    androidx.compose.material3.Icon(Icons.Rounded.ChevronRight, null, tint = ZColor.Line, modifier = Modifier.padding(start = 6.dp).size(20.dp))
                }
            }
        }
        else {
        val stripScroll = rememberScrollState()
        val stripScope = rememberCoroutineScope()
        val density = androidx.compose.ui.platform.LocalDensity.current
        val stripCtx = LocalContext.current
        // The first time Recent has more cards than fit, the row slides a little to the left and back, once, so it is
        // clear that it scrolls. Remembered in zelu_ui so it never plays again.
        androidx.compose.runtime.LaunchedEffect(Unit) {
            val sp = stripCtx.getSharedPreferences("zelu_ui", android.content.Context.MODE_PRIVATE)
            if (sp.getBoolean("recent_nudged", false)) return@LaunchedEffect
            kotlinx.coroutines.delay(700)
            if (stripScroll.maxValue <= 0 || stripScroll.maxValue == Int.MAX_VALUE) return@LaunchedEffect
            stripScroll.animateScrollTo(with(density) { 56.dp.roundToPx() }, androidx.compose.animation.core.tween(300, easing = ZEaseOut))
            kotlinx.coroutines.delay(200)
            stripScroll.animateScrollTo(0, androidx.compose.animation.core.tween(300, easing = ZEaseOut))
            sp.edit().putBoolean("recent_nudged", true).apply()
        }
        Box {
        Row(Modifier.horizontalScroll(stripScroll), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            strip.forEach { t ->
                Column(
                    Modifier.width(150.dp).clip(zRound(14.dp)).background(ZColor.Paper)
                        .border(1.dp, ZColor.Line, zRound(14.dp))
                        .clickable { onRowClick(t) }.padding(12.dp),
                ) {
                    // Like a bank app's card: icon, which way the money went, name, amount and when.
                    val moneyIn = t.kind == Kind.INCOME || t.kind == Kind.REFUND || t.kind == Kind.BORROWED
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Top) {
                        val mark = attention[t.id]
                        MerchantTile(t.counterparty ?: "", if (mark == Attention.UNKNOWN) "" else t.category, 36.dp, t.kind)
                        Spacer(Modifier.weight(1f))
                        if (mark != null) {
                            Box(Modifier.size(22.dp).clip(CircleShape).background(if (mark == Attention.UNKNOWN) ZColor.WarnSoft else ZColor.AmberSoft)
                                .spoken(stringResource(when (mark) { Attention.UNKNOWN -> R.string.mark_unsorted; Attention.REFUND -> R.string.mark_refund; Attention.DUPLICATE -> R.string.mark_duplicate })),
                                contentAlignment = Alignment.Center) {
                                Text(when (mark) { Attention.UNKNOWN -> "!"; Attention.REFUND -> "?"; Attention.DUPLICATE -> "=" },
                                    color = if (mark == Attention.UNKNOWN) ZColor.Warn else ZColor.AmberInk, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, modifier = Unspoken)
                            }
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                    Text(rowTitle(t), color = ZColor.Ink, fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text((if (moneyIn) "+" else "") + money(SplitMarks.wholeOf(t)?.let { it / 100.0 } ?: t.amount), color = if (moneyIn) ZColor.Income else ZColor.Ink,
                        fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
                    val at = TxnTime.label(t)
                    // A split shows its mark here too: people for a split with people, a fork for categories.
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        if (t.id.contains('#')) {
                            val withPeople = t.id.substringBefore('#') in SplitMarks.people
                            androidx.compose.material3.Icon(if (withPeople) Icons.Rounded.Group else Icons.AutoMirrored.Rounded.CallSplit,
                                stringResource(if (withPeople) R.string.split_with_people else R.string.split_into_categories),
                                tint = ZColor.Muted, modifier = Modifier.size(13.dp))
                            Spacer(Modifier.width(4.dp))
                        }
                        MutedText(if (t.category == "Unknown" && t.kind == Kind.EXPENSE) stringResource(R.string.unknown_label) else prettyDay(t.date) + (if (at.isNotEmpty()) ", $at" else ""), 11)
                    }
                }
            }
        }
        // More cards to the right: the last one fades out and a round arrow moves the row on by one card.
        if (stripScroll.canScrollForward) {
            Box(Modifier.matchParentSize()) {
                Box(Modifier.align(Alignment.CenterEnd).fillMaxHeight().width(56.dp).background(
                    androidx.compose.ui.graphics.Brush.horizontalGradient(listOf(androidx.compose.ui.graphics.Color.Transparent, ZColor.Card))))
                Box(Modifier.align(Alignment.CenterEnd).padding(end = 4.dp).size(32.dp).zFill(CircleShape, ZColor.Accent)
                    .clickable { stripScope.launch { stripScroll.animateScrollBy(with(density) { 160.dp.toPx() }) } },
                    contentAlignment = Alignment.Center) {
                    androidx.compose.material3.Icon(Icons.Rounded.ChevronRight, stringResource(R.string.recent_more),
                        tint = ZColor.AccentInk, modifier = Modifier.size(22.dp))
                }
            }
        }
        }
        }
    }
    
    // Accounts — latest balance + spend this period per account, swipeable
    val spentBy = Analytics.spentByAccount(list, accounts).toMap()
    val acctCtx = LocalContext.current
    val acctScope = rememberCoroutineScope()
    var hiddenAccts by remember { mutableStateOf(Storage.hiddenAccounts(acctCtx)) }
    var sourceFor by remember { mutableStateOf<String?>(null) }
    var removeFor by remember { mutableStateOf<String?>(null) }
    var sourceRefs by remember { mutableStateOf<List<Ingest.Ref>?>(null) }
    // The type you chose for an account (Linked accounts or a tile's Change type) decides which tab it sits under.
    val chosenType = remember(accounts, allRows) { Storage.accountRegistry(acctCtx).mapValues { it.value.second } }
    fun typed(a: String, t: String) = chosenType[a] == t
    val acctNames = (balances.keys + spentBy.keys).distinct().filter { !(it.contains(" CC ") || it.startsWith("CC ") || it.endsWith(" CC")) }
        .filter { a -> chosenType[a].let { it == null || it == "" || it == "savings" || it == "debit" || it == "other" } }
        // A debit card is not an account of its own: it counts under the savings account you link it to.
        .filter { !it.contains(" DC ") }
        .filter { a -> a.split(' ').none { it == "FD" || it == "RD" } }   // fixed and recurring deposits have their own tab
        .filter { it !in hiddenAccts }
        .sortedByDescending { balances[it]?.first ?: -1.0 }
    var allAccountsOpen by remember { mutableStateOf(false) }
    // Accounts, cards and loans share one card with tabs, so Home stays short.
    val cardAccounts = accounts.filter { (it.contains(" CC ") || it.startsWith("CC ") || it.endsWith(" CC")) && chosenType[it].let { t -> t == null || t == "" || t == "card" } } +
        accounts.filter { typed(it, "card") && !(it.contains(" CC ") || it.startsWith("CC ") || it.endsWith(" CC")) }
    val cardsShown = cardAccounts.filter { it !in hiddenAccts }
    // Loans: EMI payments named after a loan ("HDFC Loan 529"), plus accounts you marked as a loan.
    // Worked out once per change of payments or account types, not on every redraw.
    val loanGroups = remember(allRows, accounts, chosenType) {
        emiLenders(allRows).let { lenders -> allRows.filter { it.category == "EMI" && (LOAN_NAME.matches(it.counterparty ?: "") || it.counterparty in lenders) } }.groupBy { it.counterparty!! } +
            accounts.filter { typed(it, "loan") }.associateWith { a -> allRows.filter { it.account == a } }.filterValues { it.isNotEmpty() }
    }
    var moneyTab by remember { mutableStateOf("accounts") }
    var closedLoans by remember { mutableStateOf(Storage.closedLoans(acctCtx)) }
    // Accounts marked (or recognised) as a fixed or recurring deposit: "HDFC FD 0025", "2653 FD".
    val depositNames = accounts.filter { a -> a != "All" && a !in hiddenAccts && (a.split(' ').any { it == "FD" || it == "RD" } || typed(a, "fd") || typed(a, "rd")) }
    val hasAcc = acctNames.isNotEmpty(); val hasCard = cardAccounts.isNotEmpty(); val hasLoan = loanGroups.isNotEmpty(); val hasDep = depositNames.isNotEmpty()
    val moneyTabNow = when {
        moneyTab == "accounts" && hasAcc -> "accounts"
        moneyTab == "cards" && hasCard -> "cards"
        moneyTab == "loans" && hasLoan -> "loans"
        moneyTab == "deposits" && hasDep -> "deposits"
        hasAcc -> "accounts"; hasCard -> "cards"; hasLoan -> "loans"; else -> "deposits"
    }
    @Composable fun MoneyTabs() {
        val shown = listOf(hasAcc, hasCard, hasLoan, hasDep).count { it }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            if (shown < 2) Eyebrow(when (moneyTabNow) { "accounts" -> stringResource(R.string.accounts); "cards" -> "Cards"; "deposits" -> stringResource(R.string.deposits); else -> "Loans" })
            // The tabs share the row equally, so they stay on one line next to the eye button.
            else Box(Modifier.weight(1f)) { TabRowWrap {
                if (hasAcc) IconTab(Icons.Rounded.AccountBalance, stringResource(R.string.accounts), 0xFF3B82F6, 0xFF60A5FA, moneyTabNow == "accounts", compact = true, modifier = Modifier.weight(1f)) { moneyTab = "accounts" }
                if (hasCard) IconTab(Icons.Rounded.CreditCard, stringResource(R.string.cards), 0xFFFF6B1A, 0xFFFF8A3D, moneyTabNow == "cards", compact = true, modifier = Modifier.weight(1f)) { moneyTab = "cards" }
                if (hasLoan) IconTab(Icons.Rounded.RealEstateAgent, stringResource(R.string.loans), 0xFF64748B, 0xFF94A3B8, moneyTabNow == "loans", compact = true, modifier = Modifier.weight(1f)) { moneyTab = "loans" }
                if (hasDep) IconTab(Icons.Rounded.Savings, stringResource(R.string.deposits), 0xFF14B8A6, 0xFF2DD4BF, moneyTabNow == "deposits", compact = true, modifier = Modifier.weight(1f)) { moneyTab = "deposits" }
            } }
            // One switch for every balance and available limit on accounts and cards.
            androidx.compose.material3.Icon(
                if (Privacy.hideBalance) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility, null,
                tint = if (Privacy.hideBalance) ZColor.Accent else ZColor.Muted,
                modifier = Modifier.size(30.dp).clip(CircleShape).clickable { Privacy.setBalance(acctCtx, !Privacy.hideBalance) }
                    .buttonLabel(if (Privacy.hideBalance) "Show balances" else "Hide balances").padding(5.dp))
        }
    }
    if (hasAcc && moneyTabNow == "accounts") {
        Panel(soft = true) {
            MoneyTabs()
            Spacer(Modifier.height(10.dp))
            // With more than one account the card is a little narrower, so the next one peeks in, and dots under the strip
            // say how many there are and which one is showing.
            val many = acctNames.size > 1
            val acctScroll = rememberScrollState()
            val cardW = if (many) 256.dp else 280.dp
            Row(Modifier.horizontalScroll(acctScroll), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                acctNames.sortedBy { it in closedLoans }.forEach { a ->
                    ClosableFrame(a in closedLoans, 16.dp, Modifier.width(cardW), onChangeType = { onChangeType(a) }, onRemove = { removeFor = a }, onHide = { Storage.setAccountHidden(acctCtx, a, true); hiddenAccts = Storage.hiddenAccounts(acctCtx) }, onToggle = {
                        Storage.setLoanClosed(acctCtx, a, a !in closedLoans); closedLoans = Storage.closedLoans(acctCtx)
                    }) { AccountCard(a, balances[a], spentBy[a] ?: 0.0, Modifier.fillMaxWidth().clickable { onOpenAccount(a) }, allRows) }
                }
                // Every account, with where each one came from, sits at the end of the strip.
                Box(Modifier.align(Alignment.CenterVertically).clip(zRound(16.dp))
                    .border(1.dp, ZColor.Line, zRound(16.dp)).clickable { allAccountsOpen = true }
                    .padding(horizontal = 18.dp, vertical = 14.dp)) {
                    Text(stringResource(R.string.see_all_2), color = ZColor.Accent, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                }
            }
            if (many) {
                val step = with(androidx.compose.ui.platform.LocalDensity.current) { (cardW + 10.dp).toPx() }
                val at = if (acctScroll.value >= acctScroll.maxValue && acctScroll.maxValue > 0) acctNames.size - 1
                    else Math.round(acctScroll.value / step).coerceIn(0, acctNames.size - 1)
                Spacer(Modifier.height(10.dp))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
                    repeat(acctNames.size) { i ->
                        Box(Modifier.padding(horizontal = 3.dp).size(width = if (i == at) 16.dp else 6.dp, height = 6.dp)
                            .clip(zRound(3.dp)).background(if (i == at) ZColor.Accent else ZColor.Line))
                    }
                }
            }
        }
    }
    if (allAccountsOpen) {
        Dialog(onDismissRequest = { allAccountsOpen = false }) {
            Column(Modifier.fillMaxWidth().clip(zRound(20.dp)).background(ZColor.Paper).padding(16.dp)
                .heightIn(max = 640.dp).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(stringResource(R.string.all_accounts), color = ZColor.Ink, fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
                MutedText(stringResource(R.string.tap_one_to_see_its), 12)
                acctNames.sortedBy { it in closedLoans }.forEach { a ->
                    ClosableFrame(a in closedLoans, 16.dp, Modifier.fillMaxWidth(), onChangeType = { onChangeType(a) }, onRemove = { removeFor = a }, onHide = { Storage.setAccountHidden(acctCtx, a, true); hiddenAccts = Storage.hiddenAccounts(acctCtx) }, onToggle = {
                        Storage.setLoanClosed(acctCtx, a, a !in closedLoans); closedLoans = Storage.closedLoans(acctCtx)
                    }) {
                        AccountCard(a, balances[a], spentBy[a] ?: 0.0, Modifier.fillMaxWidth().clickable {
                            sourceFor = a; sourceRefs = null
                            acctScope.launch { sourceRefs = withContext(Dispatchers.IO) { Ingest.referencesFor(acctCtx, a, allRows) } }
                        }, allRows)
                    }
                }
                if (hiddenAccts.isNotEmpty()) {
                    Eyebrow(stringResource(R.string.hidden))
                    hiddenAccts.forEach { h ->
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                            Text(h, color = ZColor.Muted, fontSize = 14.sp)
                            Text(stringResource(R.string.show_again), color = ZColor.Accent, fontSize = 13.sp, fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.clickable { Storage.setAccountHidden(acctCtx, h, false); hiddenAccts = Storage.hiddenAccounts(acctCtx) }.padding(8.dp))
                        }
                    }
                }
            }
        }
    }
    // Removing an account takes its payments and money in out of Zelu: the warning lists them first.
    removeFor?.let { a ->
        DeclineConfirmDialog(a, allRows, onKeep = { removeFor = null }, onRemove = { removeFor = null; onDeclineAccount(a) })
    }
    sourceFor?.let { a ->
        Dialog(onDismissRequest = { sourceFor = null }) {
            Column(Modifier.fillMaxWidth().zCard(zRound(20.dp)).padding(20.dp).heightIn(max = 640.dp)) {
                Text(a, color = ZColor.Ink, fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
                Spacer(Modifier.height(4.dp))
                MutedText(stringResource(R.string.made_from_these_messages_not), 12)
                Spacer(Modifier.height(10.dp))
                val refs = sourceRefs
                Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState())) {
                    when {
                        refs == null -> MutedText(stringResource(R.string.looking_for_the_messages), 13)
                        refs.isEmpty() -> MutedText(stringResource(R.string.no_message_found_for_it), 13)
                        else -> refs.forEach { r ->
                            Column(Modifier.fillMaxWidth().padding(bottom = 10.dp).clip(zRound(12.dp)).background(ZColor.Paper).padding(12.dp)) {
                                MutedText(r.why + " · " + r.sender + " · " + (if (r.date.length == 10) prettyDate(r.date) else r.date), 11)
                                Spacer(Modifier.height(4.dp))
                                Text(r.body, color = ZColor.Ink, fontSize = 12.sp, maxLines = 8, overflow = TextOverflow.Ellipsis)
                            }
                        }
                    }
                }
                Spacer(Modifier.height(10.dp))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End, verticalAlignment = Alignment.CenterVertically) {
                    // Hide: off Home, its payments stay. Remove: gone with its payments (warned first).
                    Text(stringResource(R.string.remove_account), color = ZColor.Warn, fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.clickable { sourceFor = null; removeFor = a }.padding(10.dp))
                    Text(stringResource(R.string.hide_account), color = ZColor.Muted, fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.clickable { Storage.setAccountHidden(acctCtx, a, true); hiddenAccts = Storage.hiddenAccounts(acctCtx); sourceFor = null }.padding(10.dp))
                    Spacer(Modifier.width(8.dp))
                    Box(Modifier.clip(zRound(20.dp)).background(ZColor.Ink).clickable { sourceFor = null }
                        .padding(horizontal = 22.dp, vertical = 10.dp)) { Text(stringResource(R.string.keep), color = ZColor.Paper, fontWeight = FontWeight.SemiBold) }
                }
            }
        }
    }

    // Cards
    if (cardAccounts.isNotEmpty() && moneyTabNow == "cards") {
        Panel(soft = true) {
            MoneyTabs()
            Spacer(Modifier.height(10.dp))
            // Like Accounts: with more than one card the next one peeks in and dots under the strip follow the swipe.
            val manyCards = cardsShown.size > 1
            val cardScroll = rememberScrollState()
            val tileW = if (manyCards) 256.dp else 290.dp
            Row(Modifier.fillMaxWidth().horizontalScroll(cardScroll),
                horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                cardsShown.sortedBy { it in closedLoans }.forEach { a ->
                    // Card totals follow only the date range, not the Show/Category filter.
                    val cardRows = Analytics.filter(allRows, f.copy(account = a, type = "all", category = "All"))
                    val spent = cardRows.filter { it.kind == Kind.EXPENSE }.rupees()
                    val today = Dates.today()
                    val due = reminders.filter { r -> !r.done && r.dueDate >= today && r.account.takeLast(4) == a.takeLast(4) }
                        .minByOrNull { it.dueDate }
                    ClosableFrame(a in closedLoans, 18.dp, onChangeType = { onChangeType(a) }, onRemove = { removeFor = a }, onHide = { Storage.setAccountHidden(acctCtx, a, true); hiddenAccts = Storage.hiddenAccounts(acctCtx) }, onToggle = {
                        Storage.setLoanClosed(acctCtx, a, a !in closedLoans); closedLoans = Storage.closedLoans(acctCtx)
                    }) { CardTile(a, spent, limits[a], limits["$a#total"], due, usedSince = Analytics.cardUsedSince(allRows, a, limits[a]), width = tileW) { onOpenCard(a) } }
                }
            }
            if (manyCards) {
                val step = with(androidx.compose.ui.platform.LocalDensity.current) { (tileW + 12.dp).toPx() }
                val at = if (cardScroll.value >= cardScroll.maxValue && cardScroll.maxValue > 0) cardsShown.size - 1
                    else Math.round(cardScroll.value / step).coerceIn(0, cardsShown.size - 1)
                Spacer(Modifier.height(10.dp))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
                    repeat(cardsShown.size) { i ->
                        Box(Modifier.padding(horizontal = 3.dp).size(width = if (i == at) 16.dp else 6.dp, height = 6.dp)
                            .clip(zRound(3.dp)).background(if (i == at) ZColor.Accent else ZColor.Line))
                    }
                }
            }
        }
    }

    // Fixed and recurring deposits: accounts marked (or recognised) as one. A deposit has no balance of its own, so each card
    // shows its latest payment and how many there are; tap one for its payments.
    if (hasDep && moneyTabNow == "deposits") {
        Panel(soft = true) {
            MoneyTabs()
            Spacer(Modifier.height(10.dp))
            val depScroll = rememberScrollState()
            val depW = if (depositNames.size > 1) 240.dp else 260.dp
            Row(Modifier.fillMaxWidth().horizontalScroll(depScroll), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                depositNames.forEach { a ->
                    val rs = allRows.filter { it.account == a }.newestFirst()
                    val last = rs.firstOrNull()
                    Column(Modifier.width(depW).clip(zRound(16.dp)).background(ZColor.Paper)
                        .border(1.dp, ZColor.Line, zRound(16.dp)).clickable { onDrill(a, rs) }.padding(14.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            AcctLogo(a)
                            Spacer(Modifier.width(10.dp))
                            Column(Modifier.weight(1f)) {
                                Text(AccountBook.displayName(a), color = ZColor.Ink, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(acctTypeLabel(AccountBook.guessType(a)), color = ZColor.Muted, fontSize = 12.sp)
                            }
                        }
                        Spacer(Modifier.height(12.dp))
                        if (last != null) {
                            Text(privateMoney(last.amount), color = ZColor.Ink, fontSize = 24.sp, fontWeight = FontWeight.SemiBold)
                            Spacer(Modifier.height(6.dp))
                            MutedText(plural(rs.size, "payment", "payments") + " · " + stringResource(R.string.last) + prettyDay(last.date), 12)
                        } else MutedText(stringResource(R.string.no_payments_in_this_view), 12)
                    }
                }
            }
            if (depositNames.size > 1) SwipeDots(depScroll, depositNames.size, depW + 12.dp)
        }
    }

    // Loans — found from EMI payments named after the loan ("HDFC Loan 529"), all-time.
    if (loanGroups.isNotEmpty() && moneyTabNow == "loans") {
        Panel(soft = true) {
            MoneyTabs()
            Spacer(Modifier.height(10.dp))
            // Open loans as cards: the EMI is the one big number. Closed ones fold into a line each underneath.
            val byLatest = loanGroups.entries.sortedByDescending { e -> e.value.maxOf { it.date } }
            fun loanTitle(name: String): Pair<String, String> {
                val m = Regex("(.*)\\bLoan (\\d{3,4})$").find(name)
                return if (m == null) niceName(name) to "Loan" else (niceName(m.groupValues[1].trim()) + " loan") to ("•• " + m.groupValues[2])
            }
            val openLoans = byLatest.filter { it.key !in closedLoans }
            // Like Accounts and Cards: with more than one loan the next one peeks in, with dots under the strip.
            val loanScroll = rememberScrollState()
            val loanW = if (openLoans.size > 1) 240.dp else 260.dp
            if (openLoans.isNotEmpty()) Row(Modifier.fillMaxWidth().horizontalScroll(loanScroll), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                openLoans.forEach { (name, rs) ->
                    val last = rs.maxByOrNull { it.date }!!
                    val logo = bankLogoRes(name)
                    val (title, sub) = loanTitle(name)
                    ClosableFrame(false, 16.dp, Modifier.width(loanW), onToggle = {
                        Storage.setLoanClosed(acctCtx, name, true); closedLoans = Storage.closedLoans(acctCtx)
                    }) {
                        Column(Modifier.fillMaxWidth().clip(zRound(16.dp)).background(ZColor.Paper)
                            .border(1.dp, ZColor.Line, zRound(16.dp)).clickable { onDrill(name, rs.newestFirst()) }.padding(14.dp)) {
                            Row(Modifier.padding(end = 30.dp), verticalAlignment = Alignment.CenterVertically) {
                                Box(Modifier.size(38.dp).clip(zRound(11.dp)).background(Color.White).border(1.dp, ZColor.Line, zRound(11.dp)),
                                    contentAlignment = Alignment.Center) {
                                    if (logo != null) androidx.compose.foundation.Image(painter = androidx.compose.ui.res.painterResource(logo),
                                        contentDescription = null, modifier = Modifier.size(26.dp))
                                    else BankMark(name)
                                }
                                Spacer(Modifier.width(10.dp))
                                Column(Modifier.weight(1f)) {
                                    Text(title, color = ZColor.Ink, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    Text(sub, color = ZColor.Muted, fontSize = 12.sp)
                                }
                            }
                            Spacer(Modifier.height(12.dp))
                            Text(stringResource(R.string.emi_every_month), color = ZColor.Muted, fontSize = 12.sp)
                            Text(privateMoney(last.amount), color = ZColor.Ink, fontSize = 24.sp, fontWeight = FontWeight.SemiBold)
                            Spacer(Modifier.height(6.dp))
                            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                                Text(stringResource(R.string.paid, rs.size), color = ZColor.Ink, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                                Text(" · " + privateMoney(rs.rupees()), color = ZColor.Muted, fontSize = 13.sp, modifier = Modifier.weight(1f))
                                Text(stringResource(R.string.last) + prettyDay(last.date), color = ZColor.Muted, fontSize = 12.sp)
                            }
                        }
                    }
                }
            }
            if (openLoans.size > 1) SwipeDots(loanScroll, openLoans.size, loanW + 12.dp)
            Text(stringResource(R.string.see_all_loans) + " ›", color = ZColor.Accent, fontSize = 13.sp, fontWeight = FontWeight.SemiBold,
                modifier = Modifier.padding(top = 10.dp).clip(zRound(10.dp)).clickable { onOpenLoans() }.testTag("see-all-loans").padding(4.dp))
            byLatest.filter { it.key in closedLoans }.forEach { (name, rs) ->
                val ice = Color(0xFF6FA8D6)
                val (title, sub) = loanTitle(name)
                Spacer(Modifier.height(10.dp))
                Row(Modifier.fillMaxWidth().clip(zRound(12.dp)).border(1.dp, ZColor.Line, zRound(12.dp))
                    .clickable { onDrill(name, rs.newestFirst()) }.padding(horizontal = 12.dp, vertical = 9.dp),
                    verticalAlignment = Alignment.CenterVertically) {
                    Text("❄", color = ice, fontSize = 14.sp)
                    Spacer(Modifier.width(8.dp))
                    Text("$title $sub · closed · ${plural(rs.size, "EMI", "EMIs")}", color = ZColor.Muted, fontSize = 13.sp,
                        maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                    Text(stringResource(R.string.reopen), color = ZColor.Accent, fontSize = 13.sp, fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.clip(zRound(8.dp)).clickable { Storage.setLoanClosed(acctCtx, name, false); closedLoans = Storage.closedLoans(acctCtx) }
                            .padding(horizontal = 4.dp, vertical = 2.dp))
                }
            }
        }
    }


    // People: one line with what you are owed and what you owe; the people themselves are on Dues › People.
    val peopleBal = remember(allRows, repaid) { personBalances(allRows, repaid) }
    if (peopleBal.isNotEmpty()) {
        val get = peopleBal.sumOf { it.net.coerceAtLeast(0.0) }
        val pay = peopleBal.sumOf { (-it.net).coerceAtLeast(0.0) }
        Panel {
            Row(Modifier.fillMaxWidth().clip(zRound(12.dp)).clickable { onOpenPeople() }, verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Eyebrow(stringResource(R.string.people_card))
                    Spacer(Modifier.height(4.dp))
                    Text(stringResource(R.string.people_card_sub, money(get), money(pay)), color = ZColor.Ink, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                }
                Text("›", color = ZColor.Accent, fontSize = 20.sp, fontWeight = FontWeight.SemiBold)
            }
        }
    }

}

@Composable internal fun DailyCalendarBlock(
    allRows: List<Row>, list: List<Row>, f: Analytics.Filter, month: String, account: String,
    daySel: Int, onDay: (Int) -> Unit, onRowClick: (Row) -> Unit,
    showCal: Boolean = true, showList: Boolean = true, excludeEmi: Boolean = false,
    budget: Double = 0.0, mark: PatternMark? = null, onClearMark: () -> Unit = {},
    onMonth: ((String) -> Unit)? = null,
) {
    val bigIds = Analytics.bigSpendIds(list)
    // The days follow "Exclude EMI" like the rest of the page.
    val daily = Analytics.dailyTotals(if (excludeEmi) allRows.filter { it.category != "EMI" } else allRows, month, account)
    val dim = Dates.daysInMonth(month)
    // Days that are over and had no spending (from the day the first payment was recorded, so days before any data are not "no-spend wins").
    val thisMonth = Dates.todayMonth()
    val lastPast = if (month == thisMonth) Dates.dayOfMonth() else if (month < thisMonth) dim else 0
    val firstData = remember(allRows, account) { allRows.filter { account == "All" || it.account == account }.minOfOrNull { it.date } }
    val firstDay = when { firstData == null -> dim + 1; firstData.take(7) < month -> 1; firstData.take(7) == month -> firstData.substring(8, 10).toInt(); else -> dim + 1 }
    val lit = mark?.dates?.filter { it.startsWith(month) }?.map { it.substring(8, 10).toInt() }?.toSet()
    if (showCal) Panel {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Eyebrow(stringResource(R.string.daily_spend))
            InfoDot(stringResource(R.string.darker_days_cost_more_tap))
            Spacer(Modifier.weight(1f))
            // Month arrows: they move the whole Spend page; the next one stops at this month.
            if (onMonth != null) Row(Modifier.clip(zRound(14.dp)).background(ZColor.Tile).padding(3.dp), verticalAlignment = Alignment.CenterVertically) {
                NavKey("‹", true) { onMonth(Dates.shiftMonth(month, -1)) }
                Text(Dates.monthLong(month).take(3), color = ZColor.Ink, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(horizontal = 10.dp))
                NavKey("›", month < thisMonth) { if (month < thisMonth) onMonth(Dates.shiftMonth(month, 1)) }
            }
        }
        // The month's total against the month before, as one line of text so it wraps as words, never letter by letter.
        val total = daily.sum()
        val prevTotal = remember(allRows, month, account, excludeEmi) {
            Analytics.dailyTotals(if (excludeEmi) allRows.filter { it.category != "EMI" } else allRows, Dates.shiftMonth(month, -1), account).sum() }
        val mName = Dates.monthLong(month).take(3)
        Spacer(Modifier.height(4.dp))
        Text(androidx.compose.ui.text.buildAnnotatedString {
            withStyle(androidx.compose.ui.text.SpanStyle(color = ZColor.Muted)) { append(money(total) + " in " + mName) }
            if (prevTotal > 0) {
                val diff = total - prevTotal
                withStyle(androidx.compose.ui.text.SpanStyle(color = ZColor.Muted)) { append(" · ") }
                withStyle(androidx.compose.ui.text.SpanStyle(color = if (diff > 0) ZColor.Warn else ZColor.Income, fontWeight = FontWeight.SemiBold)) {
                    append((if (diff > 0) "▲\u00A0" else "▼\u00A0") + money(Math.abs(diff))) }
                withStyle(androidx.compose.ui.text.SpanStyle(color = ZColor.Muted)) { append("\u00A0vs\u00A0" + Dates.monthLong(Dates.shiftMonth(month, -1)).take(3)) }
            }
        }, fontSize = 13.sp)
        // The busiest day, and the weekday you spend most on.
        val busiest = (1..dim).maxByOrNull { daily[it] }?.takeIf { daily[it] > 0 }
        if (busiest != null) {
            val dow = { d: Int -> Dates.parse("%s-%02d".format(month, d)).get(java.util.Calendar.DAY_OF_WEEK) }
            val names = listOf("", "Sunday", "Monday", "Tuesday", "Wednesday", "Thursday", "Friday", "Saturday")
            val top = (1..dim).groupBy { dow(it) }.maxByOrNull { (_, ds) -> ds.sumOf { daily[it] } }?.key ?: 1
            Spacer(Modifier.height(10.dp))
            Row(Modifier.fillMaxWidth().clip(zRound(12.dp)).background(ZColor.Tile).padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically) {
                Text(money(daily[busiest]), fontFamily = ZStyle.num, color = ZColor.Ink, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                Text(" " + stringResource(R.string.busiest_day, names[dow(busiest)].take(3) + " " + busiest + " " + mName), color = ZColor.Ink, fontSize = 12.sp,
                    maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                MutedText(stringResource(R.string.most_on_day, names[top]), 12)
            }
        }
        // A pattern bar is open above: its days are ringed here, the rest dimmed.
        if (mark != null) {
            Spacer(Modifier.height(8.dp))
            Row(Modifier.fillMaxWidth().clip(zRound(14.dp)).background(ZColor.Tile).padding(start = 12.dp, top = 4.dp, bottom = 4.dp, end = 4.dp),
                verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(8.dp).zFill(CircleShape, ZColor.Accent))
                Spacer(Modifier.width(8.dp))
                Text(stringResource(R.string.highlighting, mark.label), color = ZColor.Ink, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, maxLines = 1,
                    overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                Text(stringResource(R.string.clear) + " ✕", color = ZColor.Muted, fontSize = 12.sp, fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.clip(zRound(10.dp)).clickable { onClearMark() }.padding(horizontal = 10.dp, vertical = 6.dp))
            }
        }
        Spacer(Modifier.height(8.dp))
        Calendar(month, daily, daySel, onDay, lit = lit, noSpendFrom = firstDay, noSpendTo = lastPast)
    }
    if (showList && daySel > 0) {
        val dayStr = "%s-%02d".format(month, daySel)
        val dayRows = SplitMarks.forDisplay(list.filter { it.date == dayStr }).sortedByDescending { it.ms }   // a timeline: latest first, as you read a day
        val dtot = dayRows.filter { it.kind == Kind.EXPENSE }.rupees()
        Panel {
            Eyebrow(stringResource(R.string.spent, daySel, Dates.monthLong(month), money(dtot)))
            // Against an even share of the budget (the budget over the days of the month), for a day that has happened.
            if (budget > 0 && daySel <= lastPast) {
                val pace = budget / dim
                val diff = pace - dtot
                Spacer(Modifier.height(4.dp))
                Text((if (diff >= 0) "▼ " else "▲ ") + stringResource(if (diff >= 0) R.string.day_under_pace else R.string.day_over_pace, money(Math.abs(diff)), shortAmt(pace)),
                    color = if (diff >= 0) ZColor.Income else ZColor.Warn, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
            }
            if (dayRows.isEmpty()) { Spacer(Modifier.height(6.dp)); MutedText(stringResource(if (daySel <= lastPast) R.string.no_spend_day else R.string.no_transactions_on_this_day)) }
            else dayRows.forEach { TxnRow(it, bigIds.contains(it.id), onRowClick) }
        }
    }
}

// [lit]: days to ring while a pattern bar is open (the rest dimmed). [noSpendFrom]..[noSpendTo]: days that are over and had no
// spending show a dashed outline and "₹0", so they read differently from days still to come.
@Composable internal fun Calendar(month: String, daily: DoubleArray, daySel: Int, onDay: (Int) -> Unit,
                                  lit: Set<Int>? = null, noSpendFrom: Int = Int.MAX_VALUE, noSpendTo: Int = 0) {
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
                    // The heaviest day stops short of solid, so it never looks like the picked day (that one has a ring).
                    val alpha = if (v <= 0) 0f else listOf(0.22f, 0.42f, 0.62f, 0.9f)[((v / max) * 4).toInt().coerceIn(0, 3)]
                    val noSpend = v <= 0 && d in noSpendFrom..noSpendTo
                    // A day with no spend still gets its tile (a light one), so days still to come read as dates, not gaps.
                    val bg = when {
                        alpha > 0f -> ZColor.Accent.copy(alpha = alpha)
                        noSpend -> Color.Transparent
                        else -> ZColor.Tile
                    }
                    val ringed = lit != null && d in lit
                    val dashColor = ZColor.Muted.copy(alpha = 0.55f)
                    Box(
                        Modifier.weight(1f).aspectRatio(0.8f).alpha(if (lit != null && !ringed && daySel != d) 0.35f else 1f).clip(zRound(9.dp))
                            .background(bg)
                            .then(if (noSpend) Modifier.drawBehind {
                                drawRoundRect(dashColor, cornerRadius = androidx.compose.ui.geometry.CornerRadius(9.dp.toPx()),
                                    style = androidx.compose.ui.graphics.drawscope.Stroke(1.dp.toPx(), pathEffect = androidx.compose.ui.graphics.PathEffect.dashPathEffect(floatArrayOf(8f, 6f))))
                            } else Modifier)
                            .border(if (daySel == d) 3.dp else if (ringed) 2.dp else 0.dp, if (daySel == d) ZColor.Ink else if (ringed) ZColor.Accent else Color.Transparent, zRound(9.dp))
                            .padding(if (daySel == d) 2.dp else 0.dp)
                            .clickable { onDay(d) },
                        contentAlignment = Alignment.Center,
                    ) {
                        // The day and what it cost; on a dark (heavy) day the text turns light so it stays readable.
                        val ink = if (alpha > 0.5f) ZColor.Paper else ZColor.InkSoft
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text("$d", color = ink, fontSize = 11.sp, lineHeight = 13.sp, fontWeight = if (daySel == d) FontWeight.SemiBold else FontWeight.Normal)
                            if (v > 0) Text("₹" + shortAmt(v), color = ink, fontSize = 11.sp, lineHeight = 10.sp, maxLines = 1, softWrap = false)
                            else if (noSpend) Text("₹0", color = ZColor.Income, fontSize = 11.sp, lineHeight = 10.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, softWrap = false)
                        }
                    }
                }
            }
        }
    }
}

// ---------- Buckets ----------

// The Panel around the spend card, left out when the card is drawn on its own gradient (a card inside a card).
@Composable private fun HeroPanel(content: @Composable androidx.compose.foundation.layout.ColumnScope.() -> Unit) {
    if (ZColor.Hero == null) Panel(content = content)
    else Column(Modifier.fillMaxWidth().padding(top = 14.dp), content = content)
}

// Dots under a sideways strip of cards: one per card, the one showing drawn longer. step is a card's width plus the gap.
@Composable private fun SwipeDots(scroll: androidx.compose.foundation.ScrollState, count: Int, step: androidx.compose.ui.unit.Dp) {
    val px = with(androidx.compose.ui.platform.LocalDensity.current) { step.toPx() }
    val at = if (scroll.value >= scroll.maxValue && scroll.maxValue > 0) count - 1 else Math.round(scroll.value / px).coerceIn(0, count - 1)
    Spacer(Modifier.height(10.dp))
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
        repeat(count) { i ->
            Box(Modifier.padding(horizontal = 3.dp).size(width = if (i == at) 16.dp else 6.dp, height = 6.dp)
                .clip(zRound(3.dp)).background(if (i == at) ZColor.Accent else ZColor.Line))
        }
    }
}
