package com.koolicream.zelu

import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog

/** What this month's due items add up to, and how much of that is already paid. */
internal fun monthProgress(items: List<FixedItem>, rows: List<Row>, month: String, marked: Set<String>): Pair<Double, Double> {
    val due = items.filter { FixedPlan.dueIn(it, month) }
    return due.sumOf { it.amount } to due.filter { FixedPlan.isPaid(it, month, rows, marked) }.sumOf { it.amount }
}

/** On top of Dues: the one number to set aside each month, and how this month is going. Opens the plan. */
@Composable internal fun FixedPlanCard(items: List<FixedItem>, rows: List<Row>, marked: Set<String>, onOpen: () -> Unit) {
    val month = Dates.todayMonth()
    Column(Modifier.fillMaxWidth().padding(top = 12.dp).zCard(zRound(20.dp)).clickable { onOpen() }.padding(16.dp)) {
        Eyebrow(stringResource(R.string.fixed_plan))
        Spacer(Modifier.height(4.dp))
        if (items.isEmpty()) {
            Text(stringResource(R.string.fixed_plan_empty), color = ZColor.Ink, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
            Spacer(Modifier.height(6.dp))
            Text(stringResource(R.string.fixed_plan_set_up) + " ›", color = ZColor.Accent, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
            return@Column
        }
        val (due, paid) = remember(items, rows, month, marked) { monthProgress(items, rows, month, marked) }
        Text(money(FixedPlan.setAside(items)), fontFamily = ZStyle.num, color = ZColor.Ink, fontSize = 26.sp, fontWeight = FontWeight.SemiBold)
        MutedText(stringResource(R.string.fixed_set_aside_sub), 12)
        if (due > 0) {
            Spacer(Modifier.height(10.dp))
            Bar((paid / due).toFloat())
            Spacer(Modifier.height(6.dp))
            MutedText(stringResource(R.string.fixed_paid_of, money(paid), money(due)), 12)
        }
        Spacer(Modifier.height(8.dp))
        Text(stringResource(R.string.fixed_see_plan) + " ›", color = ZColor.Accent, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
    }
}

/** Under the plan card: a payment Zelu sees repeating, asked about one at a time. Add opens the form filled in. */
@Composable internal fun FixedSuggestCard(rows: List<Row>, items: List<FixedItem>, notFixed: Set<String>, payees: List<String>,
    onSave: (FixedItem) -> Unit, onNotFixed: (String) -> Unit) {
    val month = Dates.todayMonth()
    val all = remember(rows, items, notFixed) { FixedPlan.suggestions(rows, items, notFixed, month) }
    val first = all.firstOrNull() ?: return
    var filling by remember(first.item.payee) { mutableStateOf(false) }
    val i = first.item
    val how = when (i.every) {
        1 -> stringResource(R.string.fixed_seen_monthly, money(i.amount), i.day, first.times)
        else -> stringResource(R.string.fixed_seen_every, money(i.amount), i.every, first.times)
    }
    Column(Modifier.fillMaxWidth().padding(top = 10.dp).zCard(zRound(18.dp))
        .border(1.5.dp, ZColor.Accent, zRound(18.dp)).padding(14.dp)) {
        Text(stringResource(R.string.fixed_add_q, i.name), color = ZColor.Ink, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
        MutedText(how, 12)
        Spacer(Modifier.height(10.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Box(Modifier.weight(1f).clip(zRound(14.dp)).background(ZColor.Tile).clickable { onNotFixed(i.payee) }
                .padding(vertical = 10.dp), contentAlignment = Alignment.Center) {
                Text(stringResource(R.string.fixed_not_fixed), color = ZColor.Ink, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
            }
            Box(Modifier.weight(1f).clip(zRound(14.dp)).background(ZColor.Ink).clickable { filling = true }
                .padding(vertical = 10.dp), contentAlignment = Alignment.Center) {
                Text(stringResource(R.string.fixed_add_word), color = ZColor.Paper, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
            }
        }
        val more = all.drop(1).take(2)
        if (more.isNotEmpty()) {
            Spacer(Modifier.height(8.dp))
            MutedText(stringResource(R.string.also_seen, more.joinToString(" · ") { it.item.name + " " + money(it.item.amount) }), 12)
        }
    }
    if (filling) FixedItemDialog(i, payees, onDismiss = { filling = false }, onDelete = null) { filling = false; onSave(it) }
}

@Composable private fun Bar(f: Float) {
    Box(Modifier.fillMaxWidth().height(8.dp).clip(zRound(4.dp)).background(ZColor.Tile)) {
        Box(Modifier.fillMaxWidth(f.coerceIn(0f, 1f)).height(8.dp).clip(zRound(4.dp)).background(ZColor.Income))
    }
}

/** The whole plan: the set-aside number, every item by how often it falls with this month's state, and the year ahead. */
@Composable internal fun FixedPlanPage(items: List<FixedItem>, rows: List<Row>, payees: List<String>, marked: Set<String>,
    suggest: @Composable () -> Unit = {}, onToggle: (String) -> Unit, onSave: (FixedItem) -> Unit, onDelete: (String) -> Unit, onBack: () -> Unit) {
    val month = Dates.todayMonth()
    var editing by remember { mutableStateOf<FixedItem?>(null) }
    var adding by remember { mutableStateOf(false) }
    Box(Modifier.fillMaxSize().zPage()) {
        LazyColumn(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.systemBars), contentPadding = PaddingValues(start = 18.dp, end = 18.dp, top = 16.dp, bottom = 40.dp)) {
            item {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    TopIcon(stringResource(R.string.back), onClick = onBack) { Text("‹", color = ZColor.Ink, fontSize = 22.sp, modifier = Unspoken) }
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text(stringResource(R.string.fixed_plan), color = ZColor.Ink, fontSize = 20.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
                        MutedText(Dates.monthLong(month), 12)
                    }
                    TopIcon(stringResource(R.string.fixed_add), onClick = { adding = true }) { Text("＋", color = ZColor.Ink, fontSize = 18.sp, modifier = Unspoken) }
                }
                Spacer(Modifier.height(14.dp))
                val (due, paid) = monthProgress(items, rows, month, marked)
                Column(Modifier.fillMaxWidth().zCard(zRound(20.dp)).padding(16.dp)) {
                    Eyebrow(stringResource(R.string.fixed_set_aside))
                    Text(money(FixedPlan.setAside(items)), fontFamily = ZStyle.num, color = ZColor.Ink, fontSize = 28.sp, fontWeight = FontWeight.SemiBold)
                    MutedText(stringResource(R.string.fixed_set_aside_sub), 12)
                    if (due > 0) {
                        Spacer(Modifier.height(10.dp)); Bar((paid / due).toFloat()); Spacer(Modifier.height(6.dp))
                        MutedText(stringResource(R.string.fixed_paid_of, money(paid), money(due)), 12)
                    }
                }
                // Payments that look fixed, asked about one at a time; the Dues plan pill shows a dot while one waits.
                suggest()
                if (items.isEmpty()) {
                    Spacer(Modifier.height(14.dp))
                    MutedText(stringResource(R.string.fixed_plan_empty_long), 13)
                }
            }
            // Grouped by how often they fall: every month first, then quarterly, half-yearly, yearly.
            listOf(1, 3, 6, 12).forEach { every ->
                val group = items.filter { it.every == every }.sortedBy { it.day }
                if (group.isNotEmpty()) {
                    item {
                        Spacer(Modifier.height(14.dp))
                        Eyebrow(stringResource(when (every) { 1 -> R.string.fixed_every_month; 3 -> R.string.fixed_quarterly; 6 -> R.string.fixed_half_yearly; else -> R.string.fixed_yearly }))
                        Spacer(Modifier.height(4.dp))
                        Column(Modifier.fillMaxWidth().zCard(zRound(18.dp)).padding(horizontal = 14.dp, vertical = 4.dp)) {
                            group.forEach { i -> ItemRow(i, rows, month, "${i.id}|$month" in marked, onTick = { onToggle(i.id) }, onRemove = { onDelete(i.id) }) { editing = i } }
                        }
                    }
                }
            }
            if (items.isNotEmpty()) item {
                Spacer(Modifier.height(14.dp))
                YearAhead(items, month)
            }
        }
    }
    if (adding || editing != null) FixedItemDialog(editing, payees, onDismiss = { adding = false; editing = null },
        onDelete = editing?.let { e -> { onDelete(e.id); editing = null } }) { onSave(it); adding = false; editing = null }
}

@Composable private fun ItemRow(i: FixedItem, rows: List<Row>, month: String, ticked: Boolean, onTick: () -> Unit,
    onRemove: () -> Unit, onClick: () -> Unit) {
    val dueNow = FixedPlan.dueIn(i, month)
    val paid = if (dueNow) FixedPlan.paidBy(i, month, rows) else null
    val today = Dates.today()
    val dueDate = "$month-%02d".format(i.day.coerceIn(1, Dates.daysInMonth(month)))
    val (state, color) = when {
        paid != null -> stringResource(R.string.fixed_paid_on, prettyDate(paid.date)) to ZColor.Income
        dueNow && ticked -> stringResource(R.string.fixed_marked_paid) to ZColor.Income
        // A few days' grace: the milk or maid paid on the 3rd for the 1st is not overdue.
        dueNow && Dates.shiftDays(dueDate, 5) < today -> stringResource(R.string.fixed_overdue, prettyDate(dueDate)) to ZColor.Warn
        dueNow -> stringResource(R.string.fixed_due_on, prettyDate(dueDate)) to ZColor.AmberInk
        else -> stringResource(R.string.fixed_next_due, monthName(FixedPlan.nextDue(i, month))) to ZColor.Muted
    }
    val sub = if (i.every <= 1) stringResource(R.string.fixed_day_n, i.day)
        else i.months.sorted().joinToString(" · ") { MONTH_ABBR[it - 1] }
    Row(Modifier.fillMaxWidth().clip(zRound(12.dp)).clickable { onClick() }.padding(vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
        // The tick: filled once paid (by a payment Zelu saw, or by you); tap it to mark this month paid yourself, or undo
        // your own tick. Only for a month the item is due in.
        val done = paid != null || (dueNow && ticked)
        Box(Modifier.size(32.dp).clip(CircleShape).background(if (done) ZColor.Income else if (dueNow) ZColor.Card else ZColor.Tile)
            .border(2.dp, if (done) ZColor.Income else if (dueNow) ZColor.Muted.copy(alpha = 0.5f) else ZColor.Line, CircleShape)
            .clickable(enabled = dueNow && paid == null) { onTick() }
            .spoken(stringResource(if (done) R.string.fixed_marked_paid else R.string.fixed_mark_paid)),
            contentAlignment = Alignment.Center) {
            // An empty ring with a faint tick reads as "tap to mark paid"; a month it isn't due shows the item's letter.
            if (done) Text("✓", color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
            else if (dueNow) Text("✓", color = ZColor.Line, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
            else Text(i.name.take(1).uppercase(), color = ZColor.Accent, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
        }
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f)) {
            Text(i.name, color = ZColor.Ink, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            MutedText(sub + (if (i.payee.isNotBlank()) " · " + niceName(i.payee) else ""), 11)
        }
        Column(horizontalAlignment = Alignment.End) {
            Text(money(i.amount), fontFamily = ZStyle.num, color = ZColor.Ink, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
            if (i.every > 1) MutedText(stringResource(R.string.fixed_per_month, money(FixedPlan.share(i))), 11)
            Text(state, color = color, fontSize = 11.sp)
        }
        // Out of the plan in one tap; Undo brings it back.
        Spacer(Modifier.width(4.dp))
        Box(Modifier.size(32.dp).clip(CircleShape).clickable { onRemove() }.spoken(stringResource(R.string.fixed_remove, i.name)),
            contentAlignment = Alignment.Center) { Text("✕", color = ZColor.Muted, fontSize = 14.sp) }
    }
}

/** Twelve bars of what falls due each month, against the set-aside line: the quarter months are covered by the quiet ones. */
@Composable private fun YearAhead(items: List<FixedItem>, month: String) {
    val year = remember(items, month) { FixedPlan.yearAhead(items, month) }
    val aside = FixedPlan.setAside(items)
    val top = maxOf(year.maxOf { it.second }, aside, 1.0)
    Column(Modifier.fillMaxWidth().zCard(zRound(20.dp)).padding(16.dp)) {
        Eyebrow(stringResource(R.string.fixed_next_12))
        Spacer(Modifier.height(10.dp))
        Box(Modifier.fillMaxWidth().height(130.dp)) {
            Row(Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(5.dp), verticalAlignment = Alignment.Bottom) {
                year.forEach { (m, v) ->
                    val big = v > aside
                    Column(Modifier.weight(1f).fillMaxHeight(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Bottom) {
                        Box(Modifier.fillMaxWidth().fillMaxHeight((v / top).toFloat().coerceIn(0.02f, 0.85f))
                            .clip(RoundedCornerShape(topStart = 6.dp, topEnd = 6.dp, bottomStart = 2.dp, bottomEnd = 2.dp))
                            .background(if (big) ZColor.AmberInk else ZColor.Accent.copy(alpha = 0.35f)))
                        Text(MONTH_ABBR[m.substring(5, 7).toInt() - 1].take(1), color = ZColor.Muted, fontSize = 11.sp)
                    }
                }
            }
        }
        Spacer(Modifier.height(8.dp))
        MutedText(stringResource(R.string.fixed_year_note, money(aside)), 12)
    }
}

/** Add or change an item: name, amount, how often, which months, the day, and the payee whose payments tick it off. */
@Composable private fun FixedItemDialog(initial: FixedItem?, payees: List<String>, onDismiss: () -> Unit,
    onDelete: (() -> Unit)?, onSave: (FixedItem) -> Unit) {
    var name by remember { mutableStateOf(initial?.name ?: "") }
    var amount by remember { mutableStateOf(initial?.amount?.let { if (it % 1.0 == 0.0) it.toLong().toString() else it.toString() } ?: "") }
    var every by remember { mutableStateOf(initial?.every ?: 1) }
    var months by remember { mutableStateOf(initial?.months ?: emptySet()) }
    var day by remember { mutableStateOf((initial?.day ?: 1).toString()) }
    var payee by remember { mutableStateOf(initial?.payee ?: "") }
    Dialog(onDismissRequest = onDismiss) {
        Column(Modifier.fillMaxWidth().heightIn(max = 620.dp).zCard(zRound(20.dp))
            .verticalScroll(rememberScrollState()).padding(18.dp)) {
            Text(stringResource(if (initial == null || initial.id.isBlank()) R.string.fixed_add else R.string.fixed_edit), color = ZColor.Ink, fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
            Spacer(Modifier.height(10.dp))
            Field(stringResource(R.string.fixed_name), name) { name = it.take(40) }
            Field(stringResource(R.string.fixed_amount), amount, KeyboardType.Number) { v -> amount = v.filter { it.isDigit() || it == '.' }.take(10) }
            Eyebrow(stringResource(R.string.fixed_how_often))
            Spacer(Modifier.height(6.dp))
            ChipScroll {
                listOf(1 to R.string.fixed_every_month, 3 to R.string.fixed_quarterly, 6 to R.string.fixed_half_yearly, 12 to R.string.fixed_yearly).forEach { (e, label) ->
                    Chip(stringResource(label), every == e) {
                        every = e
                        // Picking how often fills in the months from this one; tap months to change them.
                        months = FixedPlan.monthsFrom(e, Dates.todayMonth().substring(5, 7).toInt())
                    }
                }
            }
            if (every > 1) {
                Spacer(Modifier.height(10.dp))
                Eyebrow(stringResource(R.string.fixed_due_in))
                Spacer(Modifier.height(6.dp))
                (1..12).chunked(6).forEach { line ->
                    Row(Modifier.fillMaxWidth().padding(vertical = 3.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        line.forEach { m ->
                            val on = m in months
                            Box(Modifier.weight(1f).clip(zRound(10.dp)).background(if (on) ZColor.Accent else ZColor.Card)
                                .border(1.dp, if (on) ZColor.Accent else ZColor.Line, zRound(10.dp))
                                .clickable { months = if (on) months - m else months + m }.padding(vertical = 7.dp), contentAlignment = Alignment.Center) {
                                Text(MONTH_ABBR[m - 1], color = if (on) ZColor.AccentInk else ZColor.Ink, fontSize = 12.sp)
                            }
                        }
                    }
                }
            }
            Spacer(Modifier.height(10.dp))
            Field(stringResource(R.string.fixed_day), day, KeyboardType.Number) { v -> day = v.filter { it.isDigit() }.take(2) }
            Eyebrow(stringResource(R.string.fixed_match))
            Spacer(Modifier.height(6.dp))
            Field(stringResource(R.string.fixed_payee_hint), payee) { payee = it.take(60) }
            val sugg = payees.filter { payee.isBlank() || it.contains(payee, ignoreCase = true) }.filter { !it.equals(payee, ignoreCase = true) }.take(8)
            if (sugg.isNotEmpty()) ChipScroll { sugg.forEach { p -> Chip(niceName(p), false) { payee = p } } }
            val amt = amount.toDoubleOrNull() ?: 0.0
            if (amt > 0 && every > 1) {
                Spacer(Modifier.height(8.dp))
                MutedText(stringResource(R.string.fixed_share_hint, money(amt / every)), 12)
            }
            Row(Modifier.fillMaxWidth().padding(top = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                if (onDelete != null) Text(stringResource(R.string.delete_word), color = ZColor.Warn, fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.clip(zRound(10.dp)).clickable { onDelete() }.padding(10.dp))
                Spacer(Modifier.weight(1f))
                Text(stringResource(R.string.cancel), color = ZColor.Muted, fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.clip(zRound(10.dp)).clickable { onDismiss() }.padding(10.dp))
                Spacer(Modifier.width(6.dp))
                val ok = name.isNotBlank() && amt > 0 && (every <= 1 || months.isNotEmpty())
                Box(Modifier.clip(zRound(16.dp)).background(if (ok) ZColor.Ink else ZColor.Line).clickable(enabled = ok) {
                    onSave(FixedItem(initial?.id?.takeIf { it.isNotBlank() } ?: ("f" + System.currentTimeMillis()), name.trim(), amt, every,
                        if (every <= 1) emptySet() else months, (day.toIntOrNull() ?: 1).coerceIn(1, 31), payee.trim()))
                }.padding(horizontal = 18.dp, vertical = 8.dp)) { Text(stringResource(R.string.save), color = ZColor.Paper, fontWeight = FontWeight.SemiBold) }
            }
        }
    }
}

@Composable private fun Field(label: String, value: String, keyboard: KeyboardType = KeyboardType.Text, onChange: (String) -> Unit) {
    Column(Modifier.fillMaxWidth().padding(bottom = 8.dp).clip(zRound(12.dp)).border(1.dp, ZColor.Line, zRound(12.dp))
        .padding(horizontal = 12.dp, vertical = 8.dp)) {
        Text(label, color = ZColor.Muted, fontSize = 11.sp)
        BasicTextField(value = value, onValueChange = onChange, singleLine = true,
            textStyle = TextStyle(color = ZColor.Ink, fontSize = 15.sp), cursorBrush = SolidColor(ZColor.Ink),
            keyboardOptions = KeyboardOptions(keyboardType = keyboard), modifier = Modifier.fillMaxWidth())
    }
}

/** Payees offered when linking a fixed item: the ones you pay most often. */
internal fun fixedPayees(rows: List<Row>): List<String> = rows.filter { it.direction == Dir.DEBIT }
    .mapNotNull { it.counterparty?.takeIf { c -> c.isNotBlank() } }.groupingBy { it }.eachCount().entries
    .sortedByDescending { it.value }.map { it.key }.take(40)
