package com.koolicream.zelu

import androidx.compose.ui.res.stringResource

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Autorenew
import androidx.compose.material.icons.rounded.Group
import androidx.compose.material.icons.rounded.TaskAlt
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.OutlinedTextField
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import java.util.Calendar

@Composable internal fun RemindersView(
    smsReminders: List<Reminder>, rows: List<Row>, state: Map<String, Boolean>, onMark: (String, Boolean) -> Unit,
    onAdd: (String, Double, String, Boolean) -> Unit = { _, _, _, _ -> }, onRemove: (String) -> Unit = {},
    adding: Boolean = false, setAdding: (Boolean) -> Unit = {},
    tab: Int = 0, onTab: (Int) -> Unit = {}, people: @Composable () -> Unit = {},
    onMandatesChanged: () -> Unit = {}, planPill: (@Composable () -> Unit)? = null, planBar: Pair<Double, Double>? = null,
) {
    var detail by remember { mutableStateOf<Reminder?>(null) }
    val ctxAdd = LocalContext.current
    // Quarterly, half-yearly and yearly items in your Fixed plan join the bills on their next due date.
    // Plus what leaves your account on a schedule with no bill SMS: Fixed plan items, loan EMIs, and other payments
    // Zelu sees repeat every month or quarter. Each shows once, on its next date, and ticks itself when the debit comes.
    // Amounts as Home shows them (an EMI shows its usual monthly debit), so the same bill never has two numbers.
    val reminders = remember(smsReminders, rows) { scheduledDues(ctxAdd, smsReminders, rows, Dates.today()).map { r ->
        shownAmount(r, rows).let { a -> if (a != r.amount) r.copy(amount = a) else r } } }
    var mandates by remember { mutableStateOf<List<Mandate>>(emptyList()) }
    var mandateOpen by remember { mutableStateOf<Mandate?>(null) }
    LaunchedEffect(reminders) { mandates = withContext(Dispatchers.IO) { Storage.loadMandates(ctxAdd) } }
    val today = Dates.today()
    val curMonth = Dates.todayMonth()
    // Auto-settle: a real debit to the SAME merchant for the SAME amount within ±5 days of
    // the due date. Each debit is used at most once, so one payment can't tick two reminders.
    val autoSet = remember(reminders, rows) { autoSettledReminders(reminders, rows) }
    // An explicit paid/unpaid tap always wins; otherwise a debit-matched one is paid. An unpaid bill stays overdue for
    // 30 days after its date (a bill missed last month must not quietly move to Paid); only older ones are let go.
    val letGo = Dates.shiftDays(today, -30)
    fun settled(r: Reminder) = state[r.id] ?: (r.dueDate < letGo || r.id in autoSet || r.done)

    val pending = reminders.filter { !settled(it) }.sortedBy { it.dueDate }
    // A live autopay that is also a bill in the list: the bill shows once, with an Autopay tag, and opens the autopay.
    fun isLive(md: Mandate) = md.status == "active" || md.status == "scheduled"
    fun mandateFor(r: Reminder): Mandate? = if (!r.recurring) null else
        mandates.firstOrNull { isLive(it) && (r.counterparty ?: "").equals(it.merchant, ignoreCase = true) }
    // An autopay whose debit didn't come: its date passed 10 days ago with no matching payment. Zelu asks if it was cancelled.
    var stillOn by remember { mutableStateOf<Map<String, String>>(emptyMap()) }
    LaunchedEffect(mandates) { stillOn = withContext(Dispatchers.IO) { Storage.mandateStillOn(ctxAdd) } }
    val missed = remember(mandates, rows, stillOn) { mandates.filter { isLive(it) }.mapNotNull { md -> missedDebit(md, rows, today)?.let { md.key to it } }
        .filter { (k, v) -> stillOn[k] != v.first }.toMap() }
    val paid = reminders.filter { settled(it) }.sortedByDescending { it.dueDate }
    // Dues page tabs: what is coming (with the autopay set-ups under it), what is paid, and people you share money with.
    val duesTab = tab.coerceIn(0, 2)
    var showOlderPaid by remember { mutableStateOf(false) }
    val paidNow = paid.filter { it.dueDate.take(7) >= curMonth }
    val paidOlder = paid.filter { it.dueDate.take(7) < curMonth }

    Spacer(Modifier.height(4.dp))
    // The bar's + always adds a payment, so bills get their own button here.
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(stringResource(R.string.dues_reminders), color = ZColor.Ink, fontSize = 26.sp, fontWeight = FontWeight.SemiBold, maxLines = 2, modifier = Modifier.weight(1f))
        Text("+ Add bill", color = ZColor.Ink, fontSize = 14.sp, fontWeight = FontWeight.SemiBold,
            modifier = Modifier.clip(zRound(24.dp)).background(ZColor.Ink.copy(alpha = 0.07f)).clickable { setAdding(true) }
                .heightIn(min = 48.dp).padding(horizontal = 16.dp, vertical = 14.dp))
    }
    Spacer(Modifier.height(16.dp))
    DuesSegment(listOf(stringResource(R.string.upcoming_tab), stringResource(R.string.paid_2), stringResource(R.string.people_tab)), duesTab, onTab)

    val weekEnd = Dates.shiftDays(today, 7)
    val overdueList = pending.filter { it.dueDate < today }
    val upcoming = pending.filter { it.dueDate >= today }
    val shades = dueShades()
    val byDay = remember(upcoming) { upcoming.groupBy { it.dueDate }.mapValues { e -> e.value.sumOf { it.amount } } }
    fun shadeOf(r: Reminder) = byDay[r.dueDate]?.let { shades[shadeIndex(it)].bg }
    // Ticking a bill: it leaves the list, and the Undo pill above the nav bar can bring it back.
    fun tick(r: Reminder, name: String) { onMark(r.id, true); DuesUndo.show(ctxAdd.getString(R.string.marked_paid, name)) { onMark(r.id, false) } }
    @Composable fun row(r: Reminder, paidRow: Boolean) {
        val md = if (paidRow) null else mandateFor(r)
        val name = niceName(r.counterparty?.takeIf { it.isNotBlank() } ?: r.account.ifBlank { "Bill" })
        val acct = r.account.takeIf { a -> a.isNotBlank() && listOf(r.counterparty ?: "", name).none { n ->
            n.isNotBlank() && (n.contains(a.trim(), ignoreCase = true) || a.contains(n.trim(), ignoreCase = true)) } }
        val tag = reminderTag(r)?.let { stringResource(it) }
        val sub = listOfNotNull(tag ?: if (r.recurring) "Monthly" else null, (if (paidRow) "Paid " else "Due ") + prettyDate(r.dueDate), acct,
            r.minAmount?.let { "min " + money(it) }).joinToString(" · ")
        DueRow(name, sub, r.amount, if (paidRow) shades[shadeIndex(r.amount)].bg else shadeOf(r), paid = paidRow, autopay = md != null,
            onOpen = { if (md != null) mandateOpen = md else detail = r }) { if (paidRow) onMark(r.id, false) else tick(r, name) }
    }

    if (duesTab == 0) {
        val week = upcoming.filter { it.dueDate <= weekEnd }.sumOf { it.amount }
        DuesHero(stringResource(R.string.next_7_days_due), week,
            sub = if (overdueList.isNotEmpty()) stringResource(R.string.overdue_amount, money(overdueList.sumOf { it.amount })) else null,
            subColor = ZColor.Warn, action = planPill)
        if (overdueList.isNotEmpty()) {
            Spacer(Modifier.height(24.dp))
            Eyebrow(stringResource(R.string.overdue), ZColor.Warn)
            overdueList.forEach { row(it, false) }
        }
        if (upcoming.isEmpty()) {
            if (overdueList.isEmpty()) { Spacer(Modifier.height(16.dp)); Panel { MutedText(stringResource(R.string.nothing_due), 14) } }
        } else {
            // The calendar is the list: pick a day, see its bills. It starts on the next day with a bill.
            var picked by rememberSaveable { mutableStateOf<String?>(null) }
            val sel = picked ?: upcoming.first().dueDate
            DueDayStrip(upcoming, today, sel) { picked = it }
            val day = upcoming.filter { it.dueDate == sel }
            Spacer(Modifier.height(24.dp))
            Text(if (sel == today) stringResource(R.string.today) else prettyDate(sel), color = ZColor.Ink, fontSize = 16.sp, fontWeight = FontWeight.SemiBold,
                modifier = Modifier.padding(start = 4.dp))
            if (day.isEmpty()) { Spacer(Modifier.height(8.dp)); Panel { MutedText(stringResource(R.string.nothing_due_this_day), 14) } }
            day.forEach { row(it, false) }
        }
    }
    if (duesTab == 1) {
        val (due, done) = planBar ?: (0.0 to 0.0)
        DuesHero(stringResource(R.string.paid_in_month, Dates.monthLong(curMonth).substringBefore(' ')), paidNow.sumOf { it.amount },
            bar = if (due > 0) (done / due).toFloat() else null,
            sub = if (due <= 0) null else if (done >= due - 0.5) stringResource(R.string.plan_bills_all_paid) else stringResource(R.string.plan_bills_paid_of, money(done), money(due)))
        Spacer(Modifier.height(8.dp))
        if (paidNow.isEmpty() && paidOlder.isEmpty()) { Spacer(Modifier.height(8.dp)); Panel { MutedText(stringResource(R.string.nothing_paid_yet_bills_you)) } }
        paidNow.forEach { row(it, true) }
        if (paidOlder.isNotEmpty()) {
            Spacer(Modifier.height(16.dp))
            FoldHeading(stringResource(R.string.earlier_months), paidOlder.size, showOlderPaid) { showOlderPaid = !showOlderPaid }
            if (showOlderPaid) paidOlder.take(25).forEach { row(it, true) }
        }
    }
    if (duesTab == 2) people()
    // Autopay set-ups sit under the bills to pay, since each is a bill that pays itself: one card, folded under its heading.
    fun setEnded(md: Mandate, ended: Boolean) {
        Storage.setMandateStatus(ctxAdd, md.key, if (ended) "ended" else "active")
        mandates = Storage.loadMandates(ctxAdd); onMandatesChanged()
    }
    val liveMandates = mandates.filter { isLive(it) }
    val endedMandates = mandates.filter { !isLive(it) }.sortedByDescending { it.lastMs }
    @Composable fun foldHead(title: String, count: String, open: Boolean, muted: Boolean, onFlip: () -> Unit) {
        Row(Modifier.fillMaxWidth().heightIn(min = 48.dp).clip(zRound(12.dp)).clickable { onFlip() }.padding(horizontal = 4.dp),
            verticalAlignment = Alignment.CenterVertically) {
            Text(title, color = if (muted) ZColor.Muted else ZColor.Ink, fontSize = 16.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
            Text(count, color = ZColor.Muted, fontSize = 13.sp)
            Spacer(Modifier.width(8.dp))
            FoldArrow(open)
        }
    }
    @Composable fun quiet(label: String, tone: Color, onClick: () -> Unit) {
        Box(Modifier.heightIn(min = 40.dp).clip(zRound(20.dp)).border(1.dp, ZColor.Line, zRound(20.dp)).clickable { onClick() }
            .padding(horizontal = 16.dp), contentAlignment = Alignment.Center) {
            Text(label, color = tone, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
        }
    }
    @Composable fun mandateRow(md: Mandate, first: Boolean) {
        val live = isLive(md)
        val miss = missed[md.key]
        // A scheduled date in the past means that month's debit has happened: show the next monthly one.
        val nxt = md.nextDate?.let { d0 -> var d = d0; var g = 0
            while (d < today && g++ < 24) { val ym = Dates.shiftMonth(d.take(7), 1); d = ym + "-" + minOf(d.substring(8, 10).toInt(), Dates.daysInMonth(ym)).toString().padStart(2, '0') }
            d }
        if (!first) Box(Modifier.fillMaxWidth().height(1.dp).background(ZColor.Line))
        Column(Modifier.fillMaxWidth().clickable { mandateOpen = md }.padding(16.dp)) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                MerchantTile(md.merchant, "Bills", 40.dp, Kind.EXPENSE)
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(md.merchant, color = if (live) ZColor.Ink else ZColor.Muted, fontSize = 15.sp, fontWeight = FontWeight.SemiBold,
                        maxLines = 2, overflow = TextOverflow.Ellipsis, lineHeight = 19.sp)
                    val line = if (live) listOfNotNull(md.amount?.let { money(it) + " monthly" } ?: "Monthly",
                            if (md.amount == null && nxt != null) "next " + prettyDate(nxt) else null, md.account.ifBlank { null })
                        else listOfNotNull("Ended " + prettyDate(Dates.fmtMs(md.lastMs)), md.amount?.let { money(it) })
                    Text(line.joinToString(" · "), color = ZColor.Muted, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(top = 2.dp))
                    if (live && md.amount != null) {
                        val inDues = reminders.any { it.recurring && (it.counterparty ?: "").equals(md.merchant, ignoreCase = true) }
                        if (inDues) Text("✓ " + stringResource(R.string.in_your_dues), color = ZColor.Income, fontSize = 13.sp, fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.padding(top = 4.dp))
                        else Text(stringResource(R.string.add_to_dues), color = ZColor.Accent, fontSize = 13.sp, fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.padding(top = 4.dp).clip(zRound(8.dp)).clickable { onAdd(md.merchant, md.amount, nxt ?: Dates.today(), true) }
                                .padding(vertical = 4.dp))
                    }
                }
                Spacer(Modifier.width(8.dp))
                if (live) quiet(stringResource(R.string.end_autopay), ZColor.Warn) {
                    setEnded(md, true); DuesUndo.show(ctxAdd.getString(R.string.autopay_moved_ended, md.merchant)) { setEnded(md, false) }
                } else quiet(stringResource(R.string.restart_autopay), ZColor.Accent) {
                    setEnded(md, false); DuesUndo.show(ctxAdd.getString(R.string.autopay_active_again, md.merchant)) { setEnded(md, true) }
                }
            }
            if (live && miss != null) {
                Column(Modifier.fillMaxWidth().padding(top = 12.dp).clip(zRound(12.dp)).background(ZColor.WarnSoft).padding(12.dp)) {
                    Text(if (miss.second != null) stringResource(R.string.autopay_no_debit_since, money(md.amount ?: 0.0), prettyDate(miss.second!!))
                        else stringResource(R.string.autopay_no_debit_seen), color = ZColor.Ink, fontSize = 13.sp)
                    Spacer(Modifier.height(8.dp))
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(stringResource(R.string.autopay_yes_ended), color = ZColor.Paper, fontSize = 13.sp, fontWeight = FontWeight.SemiBold,
                            textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                            modifier = Modifier.weight(1f).zFill(zRound(24.dp), ZColor.Accent)
                                .clickable { setEnded(md, true); DuesUndo.show(ctxAdd.getString(R.string.autopay_moved_ended, md.merchant)) { setEnded(md, false) } }
                                .padding(vertical = 14.dp))
                        Text(stringResource(R.string.autopay_still_on), color = ZColor.Ink, fontSize = 13.sp, fontWeight = FontWeight.SemiBold,
                            textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                            modifier = Modifier.weight(1f).clip(zRound(20.dp)).border(1.dp, ZColor.Line, zRound(20.dp))
                                .clickable { Storage.markMandateStillOn(ctxAdd, md.key, miss.first); stillOn = stillOn + (md.key to miss.first) }
                                .padding(vertical = 12.dp))
                    }
                }
            }
        }
    }
    if (duesTab == 0 && mandates.isNotEmpty()) {
        var autopayOpen by rememberSaveable { mutableStateOf(false) }
        var endedOpen by rememberSaveable { mutableStateOf(false) }
        var endedAll by rememberSaveable { mutableStateOf(false) }
        if (liveMandates.isNotEmpty()) {
            Spacer(Modifier.height(32.dp))
            foldHead(stringResource(R.string.autopay_title), stringResource(R.string.n_active, liveMandates.size), autopayOpen, false) { autopayOpen = !autopayOpen }
            if (autopayOpen) Column(Modifier.fillMaxWidth().padding(top = 8.dp).zCard(zRound(20.dp))) {
                liveMandates.forEachIndexed { i, md -> mandateRow(md, i == 0) }
            }
        }
        if (endedMandates.isNotEmpty()) {
            Spacer(Modifier.height(24.dp))
            foldHead(stringResource(R.string.ended_label), endedMandates.size.toString(), endedOpen, true) { endedOpen = !endedOpen }
            if (endedOpen) Column(Modifier.fillMaxWidth().padding(top = 8.dp).zCard(zRound(20.dp))) {
                val shown = if (endedAll) endedMandates else endedMandates.take(3)
                shown.forEachIndexed { i, md -> mandateRow(md, i == 0) }
                if (endedMandates.size > 3 && !endedAll) {
                    Box(Modifier.fillMaxWidth().height(1.dp).background(ZColor.Line))
                    Box(Modifier.fillMaxWidth().heightIn(min = 48.dp).clickable { endedAll = true }, contentAlignment = Alignment.Center) {
                        Text(stringResource(R.string.show_all_n, endedMandates.size), color = ZColor.Accent, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                    }
                }
            }
        }
    }
    // Room under the last row so the round + button never covers it.
    Spacer(Modifier.height(96.dp))

    mandateOpen?.let { md ->
        Dialog(onDismissRequest = { mandateOpen = null }) {
            Column(Modifier.fillMaxWidth().zCard(zRound(20.dp)).padding(20.dp).heightIn(max = 560.dp)) {
                Text(md.merchant, color = ZColor.Ink, fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
                Spacer(Modifier.height(4.dp))
                MutedText(stringResource(R.string.upi_autopay) + when (md.status) { "paused" -> "paused"; "ended" -> "cancelled or expired"; else -> "active" } +
                    (md.amount?.let { " · up to " + money(it) } ?: ""), 12)
                Spacer(Modifier.height(10.dp))
                Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState())
                    .clip(zRound(12.dp)).background(ZColor.Paper).padding(12.dp)) {
                    MutedText(md.source + " · " + prettyDate(Dates.fmtMs(md.lastMs)), 11)
                    Spacer(Modifier.height(4.dp))
                    Text(md.raw, color = ZColor.Ink, fontSize = 12.sp)
                }
                Spacer(Modifier.height(8.dp))
                MutedText(stringResource(R.string.to_stop_it_cancel_it), 11)
                Spacer(Modifier.height(10.dp))
                // Cancelled or revoked in your UPI app but no message came: say so here. It moves to Ended and its
                // upcoming debits leave your dues; you can make it active again.
                val ended = md.status == "ended"
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End, verticalAlignment = Alignment.CenterVertically) {
                    // Ending is the row's End button; the box only offers to make an ended one active again.
                    if (ended) Text(stringResource(R.string.mark_active), color = ZColor.Accent,
                        fontWeight = FontWeight.SemiBold, modifier = Modifier.clip(zRound(10.dp)).clickable {
                            Storage.setMandateStatus(ctxAdd, md.key, if (ended) "active" else "ended")
                            mandates = Storage.loadMandates(ctxAdd); mandateOpen = null; onMandatesChanged()
                        }.padding(12.dp))
                    Spacer(Modifier.width(6.dp))
                    Box(Modifier.zFill(zRound(24.dp), ZColor.Accent)
                        .clickable { mandateOpen = null }.padding(horizontal = 22.dp, vertical = 14.dp)) {
                        Text(stringResource(R.string.close), color = ZColor.AccentInk, fontWeight = FontWeight.SemiBold)
                    }
                }
            }
        }
    }
    detail?.let { r -> ReminderDetailDialog(r, onRemove = if (r.id.startsWith("man-")) ({ onRemove(r.id); detail = null }) else null) { detail = null } }
    if (adding) AddBillDialog(onAdd) { setAdding(false) }
}

/** "Add a bill": name, amount, due date and Every month, for bills with no SMS. */
@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable internal fun AddBillDialog(onAdd: (String, Double, String, Boolean) -> Unit, onDismiss: () -> Unit) {
    val ctx = LocalContext.current
    var name by remember { mutableStateOf("") }
    var amt by remember { mutableStateOf("") }
    var due by remember { mutableStateOf(Dates.today()) }
    var monthly by remember { mutableStateOf(true) }
    Dialog(onDismissRequest = { onDismiss() }) {
        Column(Modifier.fillMaxWidth().zCard(zRound(20.dp)).padding(20.dp)) {
            Text(stringResource(R.string.add_a_bill), color = ZColor.Ink, fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
            Spacer(Modifier.height(4.dp))
            MutedText(stringResource(R.string.for_bills_with_no_sms), 12)
            Spacer(Modifier.height(10.dp))
            OutlinedTextField(value = name, onValueChange = { name = it }, singleLine = true, placeholder = { Text(stringResource(R.string.what_is_it_rent)) }, modifier = Modifier.fillMaxWidth())
            Spacer(Modifier.height(8.dp))
            OutlinedTextField(value = amt, onValueChange = { v -> amt = moneyInput(v) }, singleLine = true,
                placeholder = { Text(stringResource(R.string.amount)) }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), modifier = Modifier.fillMaxWidth())
            Spacer(Modifier.height(10.dp))
            // The date and "Every month" wrap onto two lines with large text, rather than cutting "Every month" to "Every".
            androidx.compose.foundation.layout.FlowRow(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Box(Modifier.clip(zRound(20.dp)).border(1.dp, ZColor.Line, zRound(20.dp))
                    .clickable { pickDate(ctx, due) { due = it } }.padding(horizontal = 16.dp, vertical = 9.dp)) {
                    Text(stringResource(R.string.due, prettyDate(due)), color = ZColor.Ink, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                }
                Chip(stringResource(R.string.every_month), monthly, true) { monthly = !monthly }
            }
            Spacer(Modifier.height(14.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End, verticalAlignment = Alignment.CenterVertically) {
                Text(stringResource(R.string.cancel), color = ZColor.Muted, fontWeight = FontWeight.SemiBold, modifier = Modifier.clip(zRound(24.dp)).clickable { onDismiss() }.padding(horizontal = 16.dp, vertical = 14.dp))
                Spacer(Modifier.width(8.dp))
                // Save stays faded and does nothing until there is a name and an amount.
                val a = amt.toDoubleOrNull() ?: 0.0
                val ready = name.isNotBlank() && a > 0
                Box(Modifier.clip(zRound(24.dp)).background(ZColor.Accent.copy(alpha = if (ready) 1f else 0.35f)).clickable(enabled = ready) {
                    onAdd(name.trim(), a, due, monthly); onDismiss()
                }.padding(horizontal = 22.dp, vertical = 14.dp)) { Text(stringResource(R.string.save), color = ZColor.AccentInk, fontWeight = FontWeight.SemiBold) }
            }
        }
    }
}

// The label for a bill Zelu made itself (from a plan, a loan or a repeat), or null for a bill read from a bank message.
private fun reminderTag(r: Reminder): Int? = when (r.source) {
    "plan" -> when (r.raw.removePrefix("plan:")) { "1" -> R.string.plan_tag_monthly; "3" -> R.string.plan_tag_quarterly; "6" -> R.string.plan_tag_half; else -> R.string.plan_tag_yearly }
    "loan" -> R.string.loan_tag
    "repeat" -> when (r.raw.removePrefix("repeat:")) { "1" -> R.string.repeat_tag_monthly; "3" -> R.string.repeat_tag_quarterly; "6" -> R.string.repeat_tag_half; else -> R.string.repeat_tag_yearly }
    else -> null }

@Composable internal fun ReminderDetailDialog(r: Reminder, onRemove: (() -> Unit)? = null, onDismiss: () -> Unit) {
    Dialog(onDismissRequest = onDismiss) {
        Column(
            Modifier.fillMaxWidth().zCard(zRound(20.dp)).padding(20.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                MerchantTile(r.counterparty ?: "Bill", "Bills", 40.dp)
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(r.counterparty?.takeIf { it.isNotBlank() } ?: r.account.ifBlank { "Bill" },
                        color = ZColor.Ink, fontSize = 16.sp, fontWeight = FontWeight.SemiBold,
                        maxLines = 2, overflow = TextOverflow.Ellipsis, lineHeight = 20.sp)
                    MutedText(stringResource(R.string.due, prettyDate(r.dueDate)) + if (r.recurring) " · Monthly" else "", 12, oneLine = true)
                }
                Spacer(Modifier.width(10.dp))
                Text(money(r.amount), fontFamily = ZStyle.num, color = ZColor.Ink, fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
            }
            if (r.minAmount != null) { Spacer(Modifier.height(6.dp)); MutedText(stringResource(R.string.minimum_due, money(r.minAmount)), 12) }
            if (r.account.isNotBlank()) { Spacer(Modifier.height(4.dp)); MutedText(stringResource(R.string.account_2, r.account), 12) }
            Spacer(Modifier.height(16.dp))
            // Bills made from a plan, a loan or a repeat have no bank message: say where they came from instead.
            val tag = reminderTag(r)
            if (tag != null) Text(stringResource(tag), color = ZColor.InkSoft, fontSize = 13.sp)
            else {
                Eyebrow(stringResource(R.string.from_this_message))
                Spacer(Modifier.height(6.dp))
                Text(
                    r.raw.ifBlank { "(no message text stored)" }, color = ZColor.InkSoft, fontSize = 13.sp,
                    modifier = Modifier.heightIn(max = 300.dp).verticalScroll(rememberScrollState()),
                )
            }
            Spacer(Modifier.height(16.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End, verticalAlignment = Alignment.CenterVertically) {
                if (onRemove != null) {
                    Text(stringResource(R.string.remove_bill), color = ZColor.Warn, fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.clip(zRound(24.dp)).border(1.5.dp, ZColor.Warn, zRound(24.dp)).clickable { onRemove() }.padding(horizontal = 20.dp, vertical = 14.dp))
                    Spacer(Modifier.width(8.dp))
                }
                Box(
                    Modifier.zFill(zRound(24.dp), ZColor.Accent)
                        .clickable { onDismiss() }.padding(horizontal = 22.dp, vertical = 14.dp),
                ) { Text(stringResource(R.string.close), color = ZColor.AccentInk, fontWeight = FontWeight.SemiBold) }
            }
        }
    }
}

// One bill on one compact line: name with "Due 2 Oct · Monthly" under it, the amount, and the ✓ to mark it paid.
@Composable internal fun ReminderCard(r: Reminder, overdue: Boolean, paid: Boolean = false, autopay: Boolean = false, onOpen: () -> Unit = {}, onTick: () -> Unit) {
    val name = niceName(r.counterparty?.takeIf { it.isNotBlank() } ?: r.account.ifBlank { "Bill" })
    Box(Modifier.fillMaxWidth()) {
    Row(
        Modifier.fillMaxWidth().padding(top = 8.dp).zCard(zRound(20.dp), outline = true)
            .clickable { onOpen() }.padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        MerchantTile(name, "Bills", 34.dp)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(niceName(name), color = ZColor.Ink, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, maxLines = 2, overflow = TextOverflow.Ellipsis,
                    lineHeight = 19.sp, modifier = Modifier.weight(1f, fill = false))
                if (autopay) Text(stringResource(R.string.autopay_tag), color = ZColor.Income, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, maxLines = 1,
                    modifier = Modifier.padding(start = 6.dp).clip(zRound(8.dp)).background(ZColor.IncomeSoft).padding(horizontal = 7.dp, vertical = 2.dp))
            }
            // The account is left out when the name already says it ("HDFC" under HDFC, "ICICI CC 8003" under ICICI CC 8003).
            val acct = r.account.takeIf { a -> a.isNotBlank() && listOf(r.counterparty ?: "", name).none { n ->
                n.isNotBlank() && (n.contains(a.trim(), ignoreCase = true) || a.contains(n.trim(), ignoreCase = true)) } }
            val tagRes = reminderTag(r)
            if (tagRes != null) Text(stringResource(tagRes),
                color = ZColor.AmberInk, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, maxLines = 2, lineHeight = 14.sp,
                modifier = Modifier.padding(vertical = 2.dp).clip(zRound(8.dp)).background(ZColor.AmberSoft).padding(horizontal = 7.dp, vertical = 2.dp))
            MutedText(listOfNotNull("Due " + prettyDate(r.dueDate), if (r.recurring) "Monthly" else null, acct,
                r.minAmount?.let { "min " + money(it) }).joinToString(" · "), 12, oneLine = true)
        }
        Spacer(Modifier.width(8.dp))
        Text(money(r.amount), fontFamily = ZStyle.num, color = ZColor.Ink, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
        Spacer(Modifier.width(10.dp))
        Box(
            Modifier.size(32.dp).clip(zRound(16.dp))
                .background(if (paid) ZColor.Income.copy(alpha = 0.15f) else Color.Transparent)
                .border(1.5.dp, if (paid) ZColor.Income else ZColor.Line, zRound(16.dp))
                .checkRow(paid) { if (!paid) Stamps.at[r.id] = System.currentTimeMillis(); onTick() }.spoken("Bill paid"),
            contentAlignment = Alignment.Center,
        ) { ZGlyph("✓", color = if (paid) ZColor.Income else ZColor.Muted, fontWeight = FontWeight.SemiBold, fontSize = 14.sp, modifier = Unspoken) }
    }
    PaidStamp(paid, r.id, Modifier.align(Alignment.CenterEnd).padding(end = 120.dp, top = 8.dp))
    }
}

// Bills that look paid from the payments themselves: a debit to the same payee for the same amount within ±5 days of
// the due date, or a card bill payment landing on that card up to 25 days before. Each payment is used at most once.
// A card's bill to show: the oldest unpaid one, overdue included (up to 45 days late), settled the same way as on Dues.
internal fun cardDue(account: String, reminders: List<Reminder>, state: Map<String, Boolean>, paid: Set<String>): Reminder? {
    val last4 = account.takeLast(4)
    val from = Dates.shiftDays(Dates.today(), -45)
    return reminders.filter { r -> r.account.takeLast(4) == last4 && r.dueDate >= from && !(state[r.id] ?: (r.done || r.id in paid)) }
        .minByOrNull { it.dueDate }
}

internal fun autoSettledReminders(reminders: List<Reminder>, rows: List<Row>): Set<String> {
    val used = HashSet<String>()
    val matched = HashSet<String>()
    reminders.sortedBy { it.dueDate }.forEach { r ->
        val cp = r.counterparty?.lowercase()?.trim()
        if (cp.isNullOrEmpty()) return@forEach
        val window = (-5..5).map { Dates.shiftDays(r.dueDate, it) }.toSet()
        // A card bill is paid onto the card itself ("Payment received on your ICICI Credit Card XX1291"),
        // often a couple of weeks before the due date.
        val cardWindow = (-25..5).map { Dates.shiftDays(r.dueDate, it) }.toSet()
        val debit = rows.firstOrNull { row ->
            row.id !in used &&
                (row.kind == Kind.EXPENSE || row.kind == Kind.TRANSFER || row.kind == Kind.INVEST) &&
                kotlin.math.abs(row.amount - r.amount) < 1.0 && run {
                    val rc = row.counterparty?.lowercase()?.trim()
                    (window.contains(row.date) && !rc.isNullOrEmpty() && (rc == cp || rc.contains(cp) || cp.contains(rc))) ||
                        (cardWindow.contains(row.date) && r.account.isNotBlank() && row.account == r.account && row.category == "Card bill")
                }
        }
        if (debit != null) { used.add(debit.id); matched.add(r.id) }
    }
    // A card's newer statement replaces the older one (it carries over anything unpaid), so an older bill for the
    // same card no longer shows as due or overdue next to it.
    fun isCard(r: Reminder) = r.minAmount != null || r.account.contains(" CC ") || r.account.startsWith("CC ") || r.account.endsWith(" CC")
    reminders.filter { isCard(it) && it.account.isNotBlank() }.groupBy { it.account }.values.forEach { bills ->
        val latest = bills.maxOf { it.dueDate }
        bills.filter { it.dueDate < latest }.forEach { matched.add(it.id) }
    }
    return matched
}

/** A live monthly autopay whose debit didn't come: the latest due date at least 10 days ago with no payment to that
 *  merchant (up to its amount) from 5 days before it, and no newer message about it. Gives that date and the last debit seen. */
internal fun missedDebit(md: Mandate, rows: List<Row>, today: String): Pair<String, String?>? {
    val d0 = md.nextDate ?: return null
    val cutoff = Dates.shiftDays(today, -10)
    if (d0 > cutoff) return null
    var due = d0; var g = 0
    while (g++ < 36) {
        val ym = Dates.shiftMonth(due.take(7), 1)
        val nxt = ym + "-" + minOf(d0.substring(8, 10).toInt(), Dates.daysInMonth(ym)).toString().padStart(2, '0')
        if (nxt > cutoff) break
        due = nxt
    }
    if (Dates.fmtMs(md.lastMs) >= due) return null
    val word = md.merchant.lowercase().split(Regex("[^a-z0-9]+")).firstOrNull { it.length >= 3 } ?: return null
    val cap = (md.amount ?: Double.MAX_VALUE) + 1.0
    val hits = rows.filter { it.kind == Kind.EXPENSE && it.amount <= cap && (it.counterparty ?: "").lowercase().contains(word) }
    if (hits.any { it.date >= Dates.shiftDays(due, -5) }) return null
    return due to hits.maxOfOrNull { it.date }
}


/** Fixed-plan items paid every 3, 6 or 12 months, as dues on their next date (this month's, if it falls now). A payment to
 *  the item's payee that month marks it paid. */
internal fun planReminders(items: List<FixedItem>, rows: List<Row>, today: String, source: String = "plan"): List<Reminder> = items.filter { it.every <= 1 || it.months.isNotEmpty() }.mapNotNull { i ->
    var ym = today.take(7); var g = 0
    while (!FixedPlan.dueIn(i, ym) && g++ < 12) ym = Dates.shiftMonth(ym, 1)
    if (!FixedPlan.dueIn(i, ym)) return@mapNotNull null
    val d = ym + "-" + i.day.coerceIn(1, Dates.daysInMonth(ym)).toString().padStart(2, '0')
    val paid = FixedPlan.paidBy(i, ym, rows) != null
    Reminder("$source-${i.id.ifBlank { i.payee }}-$ym", d, i.amount, null, i.name, "", false, "$source:${i.every}", source, paid)
}

/** Bills from SMS, then whatever else goes out on a schedule: your Fixed plan, each loan's next EMI, and payees Zelu
 *  sees paid every 1, 3, 6 or 12 months at a steady amount and date. One already listed for the same name within
 *  5 days is not added again. */
internal fun scheduledDues(ctx: android.content.Context, sms: List<Reminder>, rows: List<Row>, today: String): List<Reminder> {
    val out = sms.toMutableList()
    fun known(name: String, date: String): Boolean {
        if (name.isBlank()) return false
        val b = name.lowercase(); val w = b.split(Regex("[^a-z0-9]+")).firstOrNull { it.length >= 3 } ?: b
        return out.any { r -> val a = (r.counterparty ?: "").lowercase()
            a.isNotBlank() && (a.contains(w) || b.contains(a.split(Regex("[^a-z0-9]+")).firstOrNull { it.length >= 3 } ?: a)) &&
                kotlin.math.abs(Dates.daysBetween(r.dueDate, date)) <= 5 }
    }
    fun addAll(list: List<Reminder>) = list.forEach { if (!known(it.counterparty ?: "", it.dueDate)) out += it }
    val plan = Storage.loadFixedPlan(ctx)
    addAll(planReminders(plan, rows, today))
    // Loan EMIs a month after the last one (impliedDues also covers autopays, which the SMS bills already hold).
    addAll(impliedDues(ctx, emptyList(), emptyList(), rows, today).map { it.copy(source = "loan", recurring = false) }
        .map { r -> r.copy(done = rows.any { it.direction == Dir.DEBIT && it.date.take(7) == r.dueDate.take(7) && it.date >= Dates.shiftDays(r.dueDate, -5) &&
            (it.counterparty ?: "") == r.counterparty }) })
    val spotted = FixedPlan.suggestions(rows, plan, Storage.notFixed(ctx), today.take(7)).map { it.item }
    addAll(planReminders(spotted, rows, today, "repeat"))
    return out
}
