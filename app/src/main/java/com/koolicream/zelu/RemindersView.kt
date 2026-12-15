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
    onMandatesChanged: () -> Unit = {}, fixedCard: @Composable () -> Unit = {},
) {
    var detail by remember { mutableStateOf<Reminder?>(null) }
    val ctxAdd = LocalContext.current
    // Quarterly, half-yearly and yearly items in your Fixed plan join the bills on their next due date.
    // Plus what leaves your account on a schedule with no bill SMS: Fixed plan items, loan EMIs, and other payments
    // Zelu sees repeat every month or quarter. Each shows once, on its next date, and ticks itself when the debit comes.
    val reminders = remember(smsReminders, rows) { scheduledDues(ctxAdd, smsReminders, rows, Dates.today()) }
    var mandates by remember { mutableStateOf<List<Mandate>>(emptyList()) }
    var mandateOpen by remember { mutableStateOf<Mandate?>(null) }
    LaunchedEffect(reminders) { mandates = withContext(Dispatchers.IO) { Storage.loadMandates(ctxAdd) } }
    val today = Dates.today()
    val curMonth = Dates.todayMonth()
    // Auto-settle: a real debit to the SAME merchant for the SAME amount within ±5 days of
    // the due date. Each debit is used at most once, so one payment can't tick two reminders.
    val autoSet = remember(reminders, rows) { autoSettledReminders(reminders, rows) }
    // An explicit paid/unpaid tap always wins; otherwise a previous-month due or a debit-matched
    // one is assumed paid.
    fun settled(r: Reminder) = state[r.id] ?: (r.dueDate.take(7) < curMonth || r.id in autoSet || r.done)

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
    // Adding a bill is the round + button above the nav bar (MainActivity), so the title stands alone.
    Text(stringResource(R.string.dues_reminders), color = ZColor.Ink, fontSize = 26.sp, fontWeight = FontWeight.SemiBold, maxLines = 2)

    Spacer(Modifier.height(12.dp))
    TabRowWrap {
        IconTab(Icons.Rounded.Schedule, stringResource(R.string.upcoming_tab), 0xFFEAB308, 0xFFFACC15, duesTab == 0, pending.size, modifier = Modifier.weight(1f)) { onTab(0) }
        IconTab(Icons.Rounded.TaskAlt, stringResource(R.string.paid_2), 0xFF22B455, 0xFF3DD171, duesTab == 1, modifier = Modifier.weight(1f)) { onTab(1) }
        IconTab(Icons.Rounded.Group, stringResource(R.string.people_tab), 0xFF3B82F6, 0xFF60A5FA, duesTab == 2, modifier = Modifier.weight(1f)) { onTab(2) }
    }
    // The fixed plan sits first under Upcoming: what to set aside each month, and how this month is going.
    if (duesTab == 0) fixedCard()

    // Summary: what is overdue, what lands this week, and where the month is heading.
    val weekEnd = Dates.shiftDays(today, 7)
    val overdueList = pending.filter { it.dueDate < today }
    val weekList = pending.filter { it.dueDate >= today && it.dueDate <= weekEnd }
    val laterList = pending.filter { it.dueDate > weekEnd }
    val stripHas = pending.any { it.dueDate >= today && it.dueDate <= Dates.shiftDays(today, 29) }
    val groupsUsed = listOf(overdueList, weekList, laterList).count { it.isNotEmpty() }
    if (duesTab == 0 && pending.isNotEmpty() && (groupsUsed >= 2 || stripHas)) Panel {
        run {
        // Only the totals that have something in them: a "₹0" box says nothing.
        val od = overdueList.sumOf { it.amount }
        val wk = weekList.sumOf { it.amount }
        val lt = laterList.sumOf { it.amount }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            if (od > 0) Fact(stringResource(R.string.overdue), money(od), ZColor.Warn)
            if (wk > 0) Fact(stringResource(R.string.next_7_days), money(wk))
            if (lt > 0) Fact(stringResource(R.string.later), money(lt))
        }
        // The 30-day strip shows whenever a bill falls inside it, so it never shows only empty days.
        // Today has an outline; a day with a bill takes the theme colour and opens it; swipe for later days.
        val stripEnd = Dates.shiftDays(today, 29)
        if (pending.any { it.dueDate >= today && it.dueDate <= stripEnd }) {
        Spacer(Modifier.height(14.dp))
        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            for (i in 0..29) {
                val d = Dates.shiftDays(today, i)
                val due = pending.filter { it.dueDate == d }
                val letter = "SMTWTFS"[Dates.parse(d).get(java.util.Calendar.DAY_OF_WEEK) - 1].toString()
                val dayN = d.substring(8, 10).toInt()
                val shape = zRound(10.dp)
                Column(Modifier.width(50.dp).clip(shape)
                    .background(if (due.isNotEmpty()) ZColor.Accent.copy(alpha = 0.16f) else ZColor.Paper)
                    .then(if (due.isNotEmpty()) Modifier.border(1.dp, ZColor.Accent.copy(alpha = 0.55f), shape) else Modifier)
                    .then(if (i == 0) Modifier.border(2.dp, ZColor.Ink, shape) else Modifier)
                    .then(if (due.isNotEmpty()) Modifier.clickable { detail = due.first() } else Modifier)
                    .padding(vertical = 8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(if (i == 0) "Today" else if (dayN == 1) MONTH_ABBR[d.substring(5, 7).toInt() - 1] else letter,
                        color = if (i == 0) ZColor.Ink else ZColor.Muted, fontSize = 11.sp,
                        fontWeight = if (i == 0 || dayN == 1) FontWeight.SemiBold else FontWeight.Normal, maxLines = 1)
                    Text(dayN.toString(), color = ZColor.Ink, fontSize = 15.sp,
                        fontWeight = if (i == 0) FontWeight.SemiBold else FontWeight.Medium)
                    // A bill day shows its amount; an empty day shows nothing, so bill days stand out.
                    Text(if (due.isNotEmpty()) "₹" + shortAmt(due.sumOf { it.amount }) else " ",
                        color = ZColor.Accent, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
                }
            }
        }
        }
        }
    }

    if (duesTab != 0) { /* the Upcoming list is only on its own tab */ }
    else if (pending.isEmpty()) {
        Spacer(Modifier.height(10.dp))
        MutedText(stringResource(R.string.nothing_due), 13)
    } else {
        Spacer(Modifier.height(4.dp))
        OnceHint("dues_tick", "Tap ✓ when a bill is paid.")
        @Composable fun group(label: String, list: List<Reminder>, overdue: Boolean) {
            if (list.isEmpty()) return
            Spacer(Modifier.height(14.dp))
            // The total for each group is already in the summary above, so the heading is just its name.
            Text(label, color = if (overdue) ZColor.Ink else ZColor.Muted, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
            list.forEach { r -> val md = mandateFor(r)
                ReminderCard(r, overdue = overdue, autopay = md != null, onOpen = { if (md != null) mandateOpen = md else detail = r }) { onMark(r.id, true) } }
        }
        group("Overdue", overdueList, true)
        group("This week", weekList, false)
        group("Later", laterList, false)
    }
    if (duesTab == 1) {
        Spacer(Modifier.height(14.dp))
        if (paidNow.isEmpty() && paidOlder.isEmpty()) Panel { MutedText(stringResource(R.string.nothing_paid_yet_bills_you)) }
        if (paidNow.isNotEmpty()) {
            Eyebrow(stringResource(R.string.paid_this_month))
            paidNow.forEach { r -> ReminderCard(r, overdue = false, paid = true, onOpen = { detail = r }) { onMark(r.id, false) } }
        }
        if (paidOlder.isNotEmpty()) {
            Spacer(Modifier.height(12.dp))
            FoldHeading(stringResource(R.string.earlier_months), paidOlder.size, showOlderPaid) { showOlderPaid = !showOlderPaid }
            if (showOlderPaid) paidOlder.take(25).forEach { r -> ReminderCard(r, overdue = false, paid = true, onOpen = { detail = r }) { onMark(r.id, false) } }
        }
    }
    if (duesTab == 2) people()
    // Autopay set-ups sit under the bills to pay, since each is a bill that pays itself.
    // Every autopay is listed here, as in the mock, so each live one has its End button.
    val listed = mandates
    var endedUndo by remember { mutableStateOf<Mandate?>(null) }
    endedUndo?.let { u -> LaunchedEffect(u) { delay(6000); if (endedUndo === u) endedUndo = null } }
    fun setEnded(md: Mandate, ended: Boolean) {
        Storage.setMandateStatus(ctxAdd, md.key, if (ended) "ended" else null)
        mandates = Storage.loadMandates(ctxAdd); onMandatesChanged()
    }
    if (duesTab == 0 && (listed.isNotEmpty() || endedUndo != null)) {
        var autopayOpen by remember { mutableStateOf(true) }
        Spacer(Modifier.height(18.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Eyebrow(stringResource(R.string.autopay_mandates))
                InfoDot(stringResource(R.string.upi_autopay_set_up_from))
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                MutedText("${listed.count { isLive(it) }} active", 12)
                FoldArrow(autopayOpen, Modifier.clip(CircleShape).clickable { autopayOpen = !autopayOpen })
            }
        }

        Spacer(Modifier.height(6.dp))
        // Ended or paused set-ups are history: folded away under one line unless you open them.
        var showEnded by remember { mutableStateOf(false) }
        val liveMandates = listed.filter { isLive(it) }
        val endedMandates = listed.filter { it !in liveMandates }
        @Composable fun mandateRow(md: Mandate) {
            val live = md.status == "active" || md.status == "scheduled"
            val tone = when (md.status) { "paused" -> ZColor.Warn; "ended" -> ZColor.Muted; else -> ZColor.Income }
            val miss = missed[md.key]
            Column(Modifier.fillMaxWidth().padding(vertical = 4.dp).zCard(zRound(14.dp))
                .border(1.dp, ZColor.Line, zRound(14.dp)).clickable { mandateOpen = md }.padding(12.dp)) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                MerchantTile(md.merchant, "Bills", 38.dp, Kind.EXPENSE)
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(md.merchant, color = if (live) ZColor.Ink else ZColor.Muted, fontSize = 15.sp, fontWeight = FontWeight.SemiBold,
                        maxLines = 2, overflow = TextOverflow.Ellipsis, lineHeight = 19.sp)
                    val live2 = md.status == "active" || md.status == "scheduled"
                    // A scheduled date in the past means that month's debit has happened: show the next monthly one.
                    val nxt = md.nextDate?.let { d0 -> var d = d0; var g = 0
                        while (d < today && g++ < 24) { val ym = Dates.shiftMonth(d.take(7), 1); d = ym + "-" + minOf(d.substring(8, 10).toInt(), Dates.daysInMonth(ym)).toString().padStart(2, '0') }
                        d }
                    // With the End pill on the right, the amount moves into this line.
                    val pill = live && miss == null
                    MutedText((if (live2 && nxt != null) "Monthly · next " + prettyDate(nxt) else "Set up " + prettyDate(Dates.fmtMs(md.since))) +
                        (if (md.account.isNotBlank()) " · " + md.account else "") + (if (pill && md.amount != null) " · " + money(md.amount) else ""), 12, oneLine = true)
                    val inDues = reminders.any { it.recurring && (it.counterparty ?: "").equals(md.merchant, ignoreCase = true) }
                    if (live2 && md.amount != null) {
                        if (inDues) Text(stringResource(R.string.in_your_dues), color = ZColor.Income, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                        else Text(stringResource(R.string.add_to_dues), color = ZColor.Accent, fontSize = 12.sp, fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.padding(top = 2.dp).clickable { onAdd(md.merchant, md.amount, nxt ?: Dates.today(), true) })
                    }
                }
                Column(horizontalAlignment = Alignment.End) {
                    if (md.amount != null && !(live && miss == null)) Text(money(md.amount), fontFamily = ZStyle.num, color = ZColor.Ink, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                    if (!live || miss != null) Text(when (md.status) { "paused" -> "PAUSED"; "ended" -> "ENDED"; else -> "ACTIVE" }, color = tone, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                }
                // Cancelled in your UPI app and no message came: end it right here, with Undo.
                if (live && miss == null) {
                    Spacer(Modifier.width(10.dp))
                    // A soft red pill with a small stop sign.
                    Row(Modifier.clip(zRound(20.dp)).background(ZColor.WarnSoft)
                        .clickable { setEnded(md, true); endedUndo = md }.padding(start = 9.dp, end = 11.dp, top = 6.dp, bottom = 6.dp),
                        verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.size(9.dp).clip(zRound(2.dp)).background(ZColor.Warn))
                        Spacer(Modifier.width(5.dp))
                        Text(stringResource(R.string.end_autopay), color = ZColor.Warn, fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold)
                    }
                }
            }
            if (miss != null) {
                Column(Modifier.fillMaxWidth().padding(top = 10.dp).clip(zRound(12.dp)).background(ZColor.WarnSoft).padding(10.dp)) {
                    Text(if (miss.second != null) stringResource(R.string.autopay_no_debit_since, money(md.amount ?: 0.0), prettyDate(miss.second!!))
                        else stringResource(R.string.autopay_no_debit_seen), color = ZColor.Ink, fontSize = 12.5.sp)
                    Spacer(Modifier.height(8.dp))
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(stringResource(R.string.autopay_yes_ended), color = ZColor.Paper, fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold,
                            textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                            modifier = Modifier.weight(1f).zFill(zRound(10.dp), ZColor.Accent)
                                .clickable { setEnded(md, true); endedUndo = md }.padding(vertical = 8.dp))
                        Text(stringResource(R.string.autopay_still_on), color = ZColor.Ink, fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold,
                            textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                            modifier = Modifier.weight(1f).zCard(zRound(10.dp))
                                .border(1.dp, ZColor.Line, zRound(10.dp))
                                .clickable { Storage.markMandateStillOn(ctxAdd, md.key, miss.first); stillOn = stillOn + (md.key to miss.first) }
                                .padding(vertical = 8.dp))
                    }
                }
            }
            }
        }
        endedUndo?.let { u ->
            Row(Modifier.fillMaxWidth().padding(vertical = 4.dp).clip(zRound(12.dp)).background(ZColor.Ink).padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically) {
                Text(stringResource(R.string.autopay_moved_ended, u.merchant), color = ZColor.Paper, fontSize = 12.5.sp, modifier = Modifier.weight(1f),
                    maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(stringResource(R.string.undo), color = ZColor.Accent, fontSize = 13.sp, fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.clickable { setEnded(u, false); endedUndo = null }.padding(start = 12.dp))
            }
        }
        if (autopayOpen) {
            liveMandates.forEach { mandateRow(it) }
            // Ended set-ups are history: their own heading, folded until opened.
            if (endedMandates.isNotEmpty()) {
                Spacer(Modifier.height(6.dp))
                FoldHeading(stringResource(R.string.ended_label), endedMandates.size, showEnded) { showEnded = !showEnded }
                if (showEnded) endedMandates.forEach { mandateRow(it) }
            }
        }
    }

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
                    Box(Modifier.clip(zRound(20.dp)).background(ZColor.Ink)
                        .clickable { mandateOpen = null }.padding(horizontal = 22.dp, vertical = 10.dp)) {
                        Text(stringResource(R.string.close), color = ZColor.Paper, fontWeight = FontWeight.SemiBold)
                    }
                }
            }
        }
    }
    detail?.let { r -> ReminderDetailDialog(r, onRemove = if (r.id.startsWith("man-")) ({ onRemove(r.id); detail = null }) else null) { detail = null } }
    if (adding) {
        var name by remember { mutableStateOf("") }
        var amt by remember { mutableStateOf("") }
        var due by remember { mutableStateOf(Dates.today()) }
        var monthly by remember { mutableStateOf(true) }
        Dialog(onDismissRequest = { setAdding(false) }) {
            Column(Modifier.fillMaxWidth().zCard(zRound(20.dp)).padding(20.dp)) {
                Text(stringResource(R.string.add_a_bill), color = ZColor.Ink, fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
                Spacer(Modifier.height(4.dp))
                MutedText(stringResource(R.string.for_bills_with_no_sms), 12)
                Spacer(Modifier.height(10.dp))
                OutlinedTextField(value = name, onValueChange = { name = it }, singleLine = true, placeholder = { Text(stringResource(R.string.what_is_it_rent)) }, modifier = Modifier.fillMaxWidth())
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(value = amt, onValueChange = { v -> amt = v.filter { it.isDigit() || it == '.' } }, singleLine = true,
                    placeholder = { Text(stringResource(R.string.amount)) }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), modifier = Modifier.fillMaxWidth())
                Spacer(Modifier.height(10.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.clip(zRound(20.dp)).border(1.dp, ZColor.Line, zRound(20.dp))
                        .clickable { pickDate(ctxAdd, due) { due = it } }.padding(horizontal = 16.dp, vertical = 9.dp)) {
                        Text(stringResource(R.string.due, prettyDate(due)), color = ZColor.Ink, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                    }
                    Spacer(Modifier.width(10.dp))
                    Chip(stringResource(R.string.every_month), monthly, true) { monthly = !monthly }
                }
                Spacer(Modifier.height(14.dp))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End, verticalAlignment = Alignment.CenterVertically) {
                    Text(stringResource(R.string.cancel), color = ZColor.Muted, fontWeight = FontWeight.SemiBold, modifier = Modifier.clickable { setAdding(false) }.padding(12.dp))
                    Spacer(Modifier.width(8.dp))
                    Box(Modifier.clip(zRound(20.dp)).background(ZColor.Ink).clickable {
                        val a = amt.toDoubleOrNull() ?: 0.0
                        if (name.isNotBlank() && a > 0) { onAdd(name.trim(), a, due, monthly); setAdding(false) }
                    }.padding(horizontal = 22.dp, vertical = 10.dp)) { Text(stringResource(R.string.save), color = ZColor.Paper, fontWeight = FontWeight.SemiBold) }
                }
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
                        modifier = Modifier.clickable { onRemove() }.padding(12.dp))
                    Spacer(Modifier.width(8.dp))
                }
                Box(
                    Modifier.clip(zRound(20.dp)).background(ZColor.Ink)
                        .clickable { onDismiss() }.padding(horizontal = 22.dp, vertical = 10.dp),
                ) { Text(stringResource(R.string.close), color = ZColor.Paper, fontWeight = FontWeight.SemiBold) }
            }
        }
    }
}

// One bill on one compact line: name with "Due 2 Oct · Monthly" under it, the amount, and the ✓ to mark it paid.
@Composable internal fun ReminderCard(r: Reminder, overdue: Boolean, paid: Boolean = false, autopay: Boolean = false, onOpen: () -> Unit = {}, onTick: () -> Unit) {
    val name = niceName(r.counterparty?.takeIf { it.isNotBlank() } ?: r.account.ifBlank { "Bill" })
    Box(Modifier.fillMaxWidth()) {
    Row(
        Modifier.fillMaxWidth().padding(top = 8.dp).zCard(zRound(14.dp), outline = true)
            .clickable { onOpen() }.padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        MerchantTile(name, "Bills", 34.dp)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(niceName(name), color = ZColor.Ink, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, maxLines = 2, overflow = TextOverflow.Ellipsis,
                    lineHeight = 19.sp, modifier = Modifier.weight(1f, fill = false))
                if (autopay) Text(stringResource(R.string.autopay_tag), color = ZColor.Income, fontSize = 11.sp, fontWeight = FontWeight.SemiBold, maxLines = 1,
                    modifier = Modifier.padding(start = 6.dp).clip(zRound(8.dp)).background(ZColor.IncomeSoft).padding(horizontal = 7.dp, vertical = 2.dp))
            }
            // The account is left out when the name already says it ("HDFC" under HDFC, "ICICI CC 8003" under ICICI CC 8003).
            val acct = r.account.takeIf { a -> a.isNotBlank() && listOf(r.counterparty ?: "", name).none { n ->
                n.isNotBlank() && (n.contains(a.trim(), ignoreCase = true) || a.contains(n.trim(), ignoreCase = true)) } }
            val tagRes = reminderTag(r)
            if (tagRes != null) Text(stringResource(tagRes),
                color = ZColor.AmberInk, fontSize = 11.sp, fontWeight = FontWeight.SemiBold, maxLines = 2, lineHeight = 14.sp,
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
        ) { Text("✓", color = if (paid) ZColor.Income else ZColor.Muted, fontWeight = FontWeight.SemiBold, fontSize = 14.sp, modifier = Unspoken) }
    }
    PaidStamp(paid, r.id, Modifier.align(Alignment.CenterEnd).padding(end = 120.dp, top = 8.dp))
    }
}

// Bills that look paid from the payments themselves: a debit to the same payee for the same amount within ±5 days of
// the due date, or a card bill payment landing on that card up to 25 days before. Each payment is used at most once.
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
