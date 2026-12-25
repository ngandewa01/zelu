package com.koolicream.zelu

import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.offset
import androidx.compose.material.icons.rounded.Search
import androidx.compose.ui.graphics.graphicsLayer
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
import androidx.compose.ui.text.style.TextAlign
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
    Column(Modifier.fillMaxWidth().padding(top = 10.dp).zCard(zRound(20.dp))
        .border(1.5.dp, ZColor.Accent, zRound(20.dp)).padding(14.dp)) {
        Text(stringResource(R.string.fixed_add_q, i.name), color = ZColor.Ink, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
        MutedText(how, 12)
        Spacer(Modifier.height(10.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Box(Modifier.weight(1f).clip(zRound(14.dp)).background(ZColor.Tile).clickable { onNotFixed(i.payee) }
                .padding(vertical = 10.dp), contentAlignment = Alignment.Center) {
                Text(stringResource(R.string.fixed_not_fixed), color = ZColor.Ink, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
            }
            Box(Modifier.weight(1f).clip(zRound(24.dp)).background(ZColor.Accent).clickable { filling = true }
                .padding(vertical = 14.dp), contentAlignment = Alignment.Center) {
                Text(stringResource(R.string.fixed_add_word), color = ZColor.AccentInk, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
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
                    TopIcon(stringResource(R.string.back), onClick = onBack) { ZGlyph("‹", color = ZColor.Ink, fontSize = 22.sp, modifier = Unspoken) }
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text(stringResource(R.string.fixed_plan), color = ZColor.Ink, fontSize = 20.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
                        MutedText(Dates.monthLong(month), 12)
                    }
                    TopIcon(stringResource(R.string.fixed_add), onClick = { adding = true }) { ZGlyph("＋", color = ZColor.Ink, fontSize = 18.sp, modifier = Unspoken) }
                }
                // Just back from the New Year steps: one line saying the plan is ready.
                if (NewYear.justPlanned) {
                    Spacer(Modifier.height(16.dp))
                    Text(stringResource(R.string.ny_ready, (Dates.todayMonth().take(4).toInt() + if (Dates.todayMonth().endsWith("-12")) 1 else 0).toString(), money(FixedPlan.setAside(items))),
                        color = ZColor.Income, fontSize = 14.sp, fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.fillMaxWidth().background(ZColor.IncomeSoft, zRound(16.dp)).padding(horizontal = 16.dp, vertical = 12.dp))
                    androidx.compose.runtime.DisposableEffect(Unit) { onDispose { NewYear.justPlanned = false } }
                }
                val (due, paid) = monthProgress(items, rows, month, marked)
                // The same tinted top card as Dues: the set-aside amount, one line on what to do with it, and this month's progress.
                val allPaid = due > 0 && paid >= due
                DuesHero(stringResource(R.string.fixed_set_aside), FixedPlan.setAside(items),
                    note = stringResource(R.string.fixed_set_aside_sub),
                    sub = when { due <= 0 -> null; allPaid -> stringResource(R.string.fixed_all_paid, Dates.monthLong(month).substringBefore(' '), money(paid))
                        else -> stringResource(R.string.fixed_paid_of, money(paid), money(due)) },
                    subColor = if (allPaid) ZColor.Income else ZColor.InkSoft, bar = if (due > 0) (paid / due).toFloat() else null)
                // Payments that look fixed, asked about one at a time; the Dues plan pill shows a dot while one waits.
                suggest()
                // Any time of year: the same steps as the New Year card.
                // Any time of year: the same steps as the New Year banner.
                PlanYearRow { RowOpen.app?.open(Page.NewYear) }
                if (items.isEmpty()) {
                    Spacer(Modifier.height(14.dp))
                    MutedText(stringResource(R.string.fixed_plan_empty_long), 13)
                }
            }
            // Grouped by how often they fall: every month first, then quarterly, half-yearly, yearly.
            // Savings sit in their own group after every month, whatever their frequency.
            listOf(1, 0, 3, 6, 12).forEach { every ->
                val group = (if (every == 0) items.filter { it.save } else items.filter { !it.save && it.every == every }).sortedBy { it.day }
                if (group.isNotEmpty()) {
                    item {
                        // The heading with what the group adds to the plan each month.
                        Row(Modifier.fillMaxWidth().padding(start = 4.dp, end = 4.dp, top = 24.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                            Text(stringResource(when (every) { 0 -> R.string.fixed_savings; 1 -> R.string.fixed_every_month; 3 -> R.string.fixed_quarterly; 6 -> R.string.fixed_half_yearly; else -> R.string.fixed_yearly }),
                                color = ZColor.Muted, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                            val perMonth = group.sumOf { FixedPlan.share(it) }
                            Text(if (every <= 1) money(perMonth) else stringResource(R.string.fixed_per_month, money(perMonth)),
                                color = ZColor.Muted, fontSize = 12.sp, fontFamily = ZStyle.num)
                        }
                        Column(Modifier.fillMaxWidth().lift(zRound(20.dp), 1).zCard(zRound(20.dp)).padding(horizontal = 16.dp, vertical = 4.dp)) {
                            group.forEachIndexed { k, i ->
                                if (k > 0) Box(Modifier.fillMaxWidth().height(1.dp).background(ZColor.Line))
                                ItemRow(i, rows, month, "${i.id}|$month" in marked, onTick = { onToggle(i.id) }) { editing = i }
                            }
                        }
                    }
                }
            }
            if (items.isNotEmpty()) item {
                YearAhead(items, month)
            }
        }
    }
    if (adding || editing != null) FixedItemDialog(editing, payees, onDismiss = { adding = false; editing = null },
        onDelete = editing?.let { e -> { onDelete(e.id); editing = null } }) { onSave(it); adding = false; editing = null }
}

@Composable private fun ItemRow(i: FixedItem, rows: List<Row>, month: String, ticked: Boolean, onTick: () -> Unit, onClick: () -> Unit) {
    val dueNow = FixedPlan.dueIn(i, month)
    val paid = if (dueNow) FixedPlan.paidBy(i, month, rows) else null
    val today = Dates.today()
    val dueDate = "$month-%02d".format(i.day.coerceIn(1, Dates.daysInMonth(month)))
    val done = paid != null || (dueNow && ticked)
    // The state as a chip: green once paid, purple with an empty ring while due (tap to mark paid), grey for a later month.
    val (state, kind) = when {
        paid != null -> stringResource(R.string.fixed_paid_on, prettyDate(paid.date)) to 0
        dueNow && ticked -> stringResource(R.string.fixed_marked_paid) to 0
        // A few days' grace: the milk or maid paid on the 3rd for the 1st is not overdue.
        dueNow && Dates.shiftDays(dueDate, 5) < today -> stringResource(R.string.fixed_overdue, prettyDate(dueDate)) to 2
        dueNow -> stringResource(R.string.fixed_due_on, prettyDate(dueDate)) to 1
        else -> stringResource(R.string.fixed_next_due, monthName(FixedPlan.nextDue(i, month))) to 3
    }
    val sub = if (i.every <= 1) stringResource(R.string.fixed_day_n, i.day)
        else i.months.sorted().joinToString(" · ") { MONTH_ABBR[it - 1] }
    Row(Modifier.fillMaxWidth().clip(zRound(12.dp)).clickable { onClick() }.padding(vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
        MerchantTile(i.payee.ifBlank { i.name }, "", 40.dp)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(i.name, color = ZColor.Ink, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(sub, color = ZColor.Muted, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        Spacer(Modifier.width(8.dp))
        Column(horizontalAlignment = Alignment.End) {
            Text(money(i.amount), fontFamily = ZStyle.num, color = ZColor.Ink, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
            Spacer(Modifier.height(4.dp))
            val (bg, fg) = when (kind) {
                0 -> ZColor.Income.copy(alpha = 0.14f) to ZColor.Income
                1 -> ZColor.Tile to ZColor.Accent
                2 -> ZColor.WarnSoft to ZColor.Warn
                else -> ZColor.Paper to ZColor.Muted
            }
            // Tapping the chip marks this month paid, or undoes your own tick; a payment Zelu saw can't be unticked.
            val canTap = dueNow && paid == null
            Row(Modifier.clip(zRound(10.dp)).background(bg).clickable(enabled = canTap) { onTick() }
                .spoken(stringResource(if (done) R.string.fixed_marked_paid else R.string.fixed_mark_paid))
                .padding(horizontal = 8.dp, vertical = 2.dp), verticalAlignment = Alignment.CenterVertically) {
                if (kind == 1 || kind == 2) {
                    Box(Modifier.size(10.dp).border(1.5.dp, fg, CircleShape))
                    Spacer(Modifier.width(4.dp))
                }
                Text(state, color = fg, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
            }
        }
    }
}

/** Twelve bars of what falls due each month, against the set-aside line: the quarter months are covered by the quiet ones. */
@Composable private fun YearAhead(items: List<FixedItem>, month: String) {
    val year = remember(items, month) { FixedPlan.yearAhead(items, month) }
    // What falls every month, month by month: a loan that ends drops out after its last EMI.
    fun baseOf(m: String) = items.filter { it.every <= 1 && FixedPlan.dueIn(it, m) }.sumOf { it.amount }
    val base = baseOf(month)
    val aside = FixedPlan.setAside(items)
    val top = maxOf(year.maxOf { it.second }, aside, 1.0) * 1.12
    val bigMonths = year.filter { it.second > baseOf(it.first) + 0.5 }
    // The first loan in the plan that ends within these 12 months.
    val ending = items.filter { it.ends.isNotBlank() && it.ends >= month && it.ends < Dates.shiftMonth(month, 11) }.minByOrNull { it.ends }
    val soft = ZColor.Accent.copy(alpha = 0.25f); val acc = ZColor.Accent; val dash = ZColor.Muted.copy(alpha = 0.7f)
    Column(Modifier.fillMaxWidth().padding(top = 24.dp).lift(zRound(20.dp), 1).zCard(zRound(20.dp)).padding(20.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(stringResource(R.string.fixed_next_12), color = ZColor.Ink, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
            MutedText(stringResource(R.string.fixed_year_total, money(year.sumOf { it.second })), 13)
        }
        Spacer(Modifier.height(24.dp))
        // Each month: what you pay every month (light) with the quarterly or yearly payments on top (dark); big months show their total.
        Box(Modifier.fillMaxWidth().height(150.dp)) {
            Row(Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.Bottom) {
                year.forEach { (m, v) ->
                    val b = baseOf(m)
                    val extra = (v - b).coerceAtLeast(0.0)
                    Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                        if (extra > 0.5) Text("+" + shortMoney(extra), color = ZColor.Accent, fontSize = 12.sp, fontWeight = FontWeight.Bold, fontFamily = ZStyle.num, maxLines = 1, softWrap = false,
                            modifier = Modifier.wrapContentWidth(unbounded = true))
                        Spacer(Modifier.height(4.dp))
                        Column(Modifier.fillMaxWidth().height((130 * (v / top)).coerceAtLeast(3.0).dp).clip(zRound(6.dp))) {
                            if (extra > 0.5) Box(Modifier.fillMaxWidth().weight(extra.toFloat()).background(acc))
                            if (b > 0) Box(Modifier.fillMaxWidth().weight(b.toFloat()).background(soft))
                        }
                    }
                }
            }
            // The set-aside line, at the same scale as the bars.
            androidx.compose.foundation.Canvas(Modifier.fillMaxSize()) {
                val y = size.height - 130.dp.toPx() * (aside / top).toFloat()
                drawLine(dash, androidx.compose.ui.geometry.Offset(0f, y), androidx.compose.ui.geometry.Offset(size.width, y),
                    strokeWidth = 1.5.dp.toPx(), pathEffect = androidx.compose.ui.graphics.PathEffect.dashPathEffect(floatArrayOf(6.dp.toPx(), 4.dp.toPx())))
            }
        }
        // Month letters on their own line, so they all sit level; this month in bold.
        Row(Modifier.fillMaxWidth().padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            year.forEachIndexed { k, (m, _) ->
                Text(MONTH_ABBR[m.substring(5, 7).toInt() - 1].take(1), color = if (k == 0) ZColor.Ink else ZColor.Muted, fontSize = 12.sp,
                    fontWeight = if (k == 0) FontWeight.Bold else FontWeight.Normal, textAlign = TextAlign.Center, modifier = Modifier.weight(1f))
            }
        }
        Spacer(Modifier.height(16.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(16.dp), verticalAlignment = Alignment.CenterVertically) {
            ChartKey(soft, stringResource(R.string.fixed_every_month))
            if (bigMonths.isNotEmpty()) ChartKey(acc, stringResource(R.string.fixed_legend_big))
        }
        // The set-aside key on its own line, so no label wraps on a narrow phone.
        Spacer(Modifier.height(8.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                androidx.compose.foundation.Canvas(Modifier.width(14.dp).height(2.dp)) {
                    drawLine(dash, androidx.compose.ui.geometry.Offset(0f, size.height / 2), androidx.compose.ui.geometry.Offset(size.width, size.height / 2), 1.5.dp.toPx(),
                        pathEffect = androidx.compose.ui.graphics.PathEffect.dashPathEffect(floatArrayOf(3.dp.toPx(), 2.dp.toPx())))
                }
                Spacer(Modifier.width(6.dp)); MutedText(stringResource(R.string.fixed_set_aside_short), 12)
            }
        }
        if (ending != null) {
            Spacer(Modifier.height(16.dp))
            Text(stringResource(R.string.fixed_freed, MONTH_ABBR[Dates.shiftMonth(ending.ends, 1).substring(5, 7).toInt() - 1], money(ending.amount)),
                color = ZColor.Income, fontSize = 13.sp, fontWeight = FontWeight.SemiBold,
                modifier = Modifier.fillMaxWidth().background(ZColor.IncomeSoft, zRound(14.dp)).padding(horizontal = 16.dp, vertical = 12.dp))
        }
        Spacer(Modifier.height(12.dp))
        MutedText(if (bigMonths.isEmpty()) stringResource(R.string.fixed_year_note, money(aside))
            else stringResource(R.string.fixed_year_note2, money(aside), money((aside - base).coerceAtLeast(0.0)),
                bigMonths.joinToString(", ") { MONTH_ABBR[it.first.substring(5, 7).toInt() - 1] }), 13)
    }
}

@Composable private fun ChartKey(c: androidx.compose.ui.graphics.Color, t: String) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(10.dp).background(c, zRound(3.dp))); Spacer(Modifier.width(6.dp)); MutedText(t, 12)
    }
}


/** Add or change an item, as a sheet from the bottom: the amount large first, then the name, how often, the due months,
 *  the day, and the payee whose payments tick it off. A line at the end says what it adds to the plan. */
@Composable private fun FixedItemDialog(initial: FixedItem?, payees: List<String>, onDismiss: () -> Unit,
    onDelete: (() -> Unit)?, onSave: (FixedItem) -> Unit) {
    val gap = rememberBarGap()
    var name by remember { mutableStateOf(initial?.name ?: "") }
    var amount by remember { mutableStateOf(initial?.amount?.let { if (it % 1.0 == 0.0) it.toLong().toString() else it.toString() } ?: "") }
    var every by remember { mutableStateOf(initial?.every ?: 1) }
    var months by remember { mutableStateOf(initial?.months ?: emptySet()) }
    var day by remember { mutableStateOf((initial?.day ?: 1).coerceIn(1, 31)) }
    var payee by remember { mutableStateOf(initial?.payee ?: "") }
    var typing by remember { mutableStateOf(false) }
    val editing = initial != null && initial.id.isNotBlank()
    val still = noMotion()
    var shown by remember { mutableStateOf(false) }
    androidx.compose.runtime.LaunchedEffect(Unit) { shown = true }
    Dialog(onDismissRequest = onDismiss, properties = androidx.compose.ui.window.DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
        Box(Modifier.fillMaxSize().measureBarGap(gap).clickable(interactionSource = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }, indication = null) { onDismiss() },
            contentAlignment = Alignment.BottomCenter) {
            androidx.compose.animation.AnimatedVisibility(shown,
                enter = androidx.compose.animation.slideInVertically(androidx.compose.animation.core.tween(if (still) 0 else 300, easing = ZEaseOut)) { it }) {
                Column(Modifier.fillMaxWidth().heightIn(max = 720.dp)
                    .lift(RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp), 3)
                    .zCard(RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp))
                    .clickable(interactionSource = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }, indication = null) { }
                    .padding(bottom = gap.value).imePadding()
                    .verticalScroll(rememberScrollState()).padding(start = 20.dp, end = 20.dp, top = 8.dp, bottom = 24.dp)) {
                    Box(Modifier.align(Alignment.CenterHorizontally).width(36.dp).height(4.dp).clip(zRound(2.dp)).background(ZColor.Line))
                    Spacer(Modifier.height(16.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(stringResource(if (editing) R.string.fixed_edit else R.string.fixed_add), color = ZColor.Ink, fontSize = 18.sp,
                            fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                        var askDel by remember { mutableStateOf(false) }
                        if (onDelete != null) Text(stringResource(R.string.delete_word), color = ZColor.Warn, fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.clip(zRound(24.dp)).border(1.5.dp, ZColor.Warn, zRound(24.dp)).clickable { askDel = true }.padding(horizontal = 20.dp, vertical = 14.dp))
                        if (askDel && onDelete != null) ZDialog("Delete this?", null, stringResource(R.string.delete_word), { askDel = false; onDelete() }, stringResource(R.string.cancel), { askDel = false }, danger = true)
                        Box(Modifier.size(40.dp).clip(CircleShape).background(ZColor.Paper).clickable { onDismiss() }.spoken(stringResource(R.string.close)),
                            contentAlignment = Alignment.Center) { ZGlyph("✕", color = ZColor.Muted, fontSize = 15.sp) }
                    }
                    // The amount, large and centred: the number that matters most.
                    Row(Modifier.fillMaxWidth().padding(top = 24.dp), horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
                        Text("₹", color = ZColor.Muted, fontSize = 28.sp, fontWeight = FontWeight.Medium)
                        Spacer(Modifier.width(4.dp))
                        BasicTextField(value = amount, onValueChange = { v -> amount = moneyInput(v).take(10) }, singleLine = true,
                            textStyle = TextStyle(color = ZColor.Ink, fontSize = 44.sp, fontWeight = FontWeight.SemiBold, fontFamily = ZStyle.num),
                            cursorBrush = SolidColor(ZColor.Accent), keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            modifier = Modifier.width(androidx.compose.foundation.layout.IntrinsicSize.Min),
                            decorationBox = { inner -> Box { if (amount.isEmpty()) Text("0", color = ZColor.Line, fontSize = 44.sp, fontWeight = FontWeight.SemiBold, fontFamily = ZStyle.num); inner() } })
                    }
                    Text(stringResource(R.string.fixed_each_time), color = ZColor.Muted, fontSize = 13.sp, modifier = Modifier.align(Alignment.CenterHorizontally))
                    Spacer(Modifier.height(16.dp))
                    Field(stringResource(R.string.fixed_name), name) { name = it.take(40) }
                    Label(stringResource(R.string.fixed_how_often))
                    val opts = listOf(1, 3, 6, 12)
                    DuesSegment(listOf(stringResource(R.string.fixed_monthly_short), stringResource(R.string.fixed_quarterly),
                        stringResource(R.string.fixed_half_short), stringResource(R.string.fixed_yearly)), opts.indexOf(every).coerceAtLeast(0)) { i ->
                        every = opts[i]
                        // Picking how often fills in the months from this one; tap months to change them.
                        months = FixedPlan.monthsFrom(every, Dates.todayMonth().substring(5, 7).toInt())
                    }
                    if (every > 1) {
                        Label(stringResource(R.string.fixed_due_in))
                        (1..12).chunked(6).forEach { line ->
                            Row(Modifier.fillMaxWidth().padding(bottom = 6.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                line.forEach { m ->
                                    val on = m in months
                                    Box(Modifier.weight(1f).clip(zRound(10.dp)).background(if (on) ZColor.Tile else ZColor.Paper)
                                        .clickable { months = if (on) months - m else months + m }.padding(vertical = 8.dp), contentAlignment = Alignment.Center) {
                                        Text(MONTH_ABBR[m - 1], color = if (on) ZColor.Accent else ZColor.Ink, fontSize = 12.sp,
                                            fontWeight = if (on) FontWeight.Bold else FontWeight.Medium)
                                    }
                                }
                            }
                        }
                    }
                    // The day as a strip of 1 to 31: nothing to type, nothing out of range.
                    Label(stringResource(R.string.fixed_day))
                    val dayList = androidx.compose.foundation.lazy.rememberLazyListState(initialFirstVisibleItemIndex = (day - 3).coerceAtLeast(0))
                    androidx.compose.foundation.lazy.LazyRow(state = dayList, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(31) { i ->
                            val d = i + 1
                            val on = d == day
                            Box(Modifier.size(width = 40.dp, height = 48.dp).clip(zRound(12.dp)).background(if (on) ZColor.Accent else ZColor.Paper)
                                .clickable { day = d }, contentAlignment = Alignment.Center) {
                                Text("$d", color = if (on) ZColor.AccentInk else ZColor.Ink, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, fontFamily = ZStyle.num)
                            }
                        }
                    }
                    // Payees as tiles; the picked one gets a tick, and Search types any other.
                    Label(stringResource(R.string.fixed_match))
                    val sugg = (listOfNotNull(payee.takeIf { it.isNotBlank() }) + payees.filter { !it.equals(payee, ignoreCase = true) }).take(8)
                    androidx.compose.foundation.lazy.LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(sugg.size) { i ->
                            val p = sugg[i]
                            val on = p.equals(payee, ignoreCase = true)
                            Column(Modifier.width(72.dp).clip(zRound(12.dp)).clickable { payee = if (on) "" else p; typing = false }.padding(vertical = 4.dp),
                                horizontalAlignment = Alignment.CenterHorizontally) {
                                Box {
                                    MerchantTile(p, "", 48.dp)
                                    if (on) Box(Modifier.align(Alignment.BottomEnd).offset(4.dp, 4.dp).size(20.dp).clip(CircleShape).background(ZColor.Card).padding(2.dp)
                                        .clip(CircleShape).background(ZColor.Income), contentAlignment = Alignment.Center) {
                                        ZGlyph("✓", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                                    }
                                }
                                Spacer(Modifier.height(6.dp))
                                Text(niceName(p), color = ZColor.Ink, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                        }
                        item {
                            Column(Modifier.width(72.dp).clip(zRound(12.dp)).clickable { typing = true }.padding(vertical = 4.dp),
                                horizontalAlignment = Alignment.CenterHorizontally) {
                                Box(Modifier.size(48.dp).clip(CircleShape).background(ZColor.Paper), contentAlignment = Alignment.Center) {
                                    androidx.compose.material3.Icon(androidx.compose.material.icons.Icons.Rounded.Search, null, tint = ZColor.Muted)
                                }
                                Spacer(Modifier.height(6.dp))
                                Text(stringResource(R.string.search_or_ask_remind_me), color = ZColor.Muted, fontSize = 12.sp, maxLines = 1)
                            }
                        }
                    }
                    if (typing) {
                        Spacer(Modifier.height(8.dp))
                        Field(stringResource(R.string.fixed_payee_hint), payee) { payee = it.take(60) }
                    }
                    val amt = amount.toDoubleOrNull() ?: 0.0
                    if (amt > 0) {
                        Spacer(Modifier.height(16.dp))
                        Text(stringResource(R.string.fixed_summary, money(amt / every), nextDue(every, months, day)), color = ZColor.Ink, fontSize = 13.sp,
                            modifier = Modifier.fillMaxWidth().clip(zRound(16.dp)).background(ZColor.Tile).padding(horizontal = 16.dp, vertical = 12.dp))
                    }
                    val ok = name.isNotBlank() && amt > 0 && (every <= 1 || months.isNotEmpty())
                    Spacer(Modifier.height(16.dp))
                    Box(Modifier.fillMaxWidth().graphicsLayer { alpha = if (ok) 1f else 0.45f }.lift(zRound(26.dp), if (ok) 2 else 0)
                        .zFill(zRound(26.dp), ZColor.Accent).clickable(enabled = ok) {
                            onSave(FixedItem(initial?.id?.takeIf { it.isNotBlank() } ?: ("f" + System.currentTimeMillis()), name.trim(), amt, every,
                                if (every <= 1) emptySet() else months, day, payee.trim(), initial?.save ?: false, initial?.ends ?: ""))
                        }.padding(vertical = 15.dp), contentAlignment = Alignment.Center) {
                        Text(stringResource(if (editing) R.string.save else R.string.fixed_add_to_plan), color = ZColor.AccentInk, fontWeight = FontWeight.SemiBold, fontSize = 16.sp)
                    }
                }
            }
        }
    }
}

@Composable private fun Label(text: String) {
    Text(text, color = ZColor.Muted, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(top = 24.dp, bottom = 8.dp))
}

/** "5 Mar": the next date this item falls due, counting from today. */
private fun nextDue(every: Int, months: Set<Int>, day: Int): String {
    val today = Dates.today()
    val m0 = today.substring(5, 7).toInt()
    val d0 = today.substring(8, 10).toInt()
    val due = if (every <= 1 || months.isEmpty()) (1..12).toSet() else months
    val m = (0..12).map { ((m0 - 1 + it) % 12) + 1 }.withIndex().first { (k, m) -> m in due && (k > 0 || day >= d0) }.value
    return "$day ${MONTH_ABBR[m - 1]}"
}

@Composable private fun Field(label: String, value: String, keyboard: KeyboardType = KeyboardType.Text, onChange: (String) -> Unit) {
    Column(Modifier.fillMaxWidth()) {
        Label(label)
        BasicTextField(value = value, onValueChange = onChange, singleLine = true,
            textStyle = TextStyle(color = ZColor.Ink, fontSize = 16.sp, fontWeight = FontWeight.Medium), cursorBrush = SolidColor(ZColor.Accent),
            keyboardOptions = KeyboardOptions(keyboardType = keyboard),
            modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp).clip(zRound(16.dp)).background(ZColor.Paper).padding(horizontal = 16.dp, vertical = 17.dp))
    }
}

/** Payees offered when linking a fixed item: the ones you pay most often. */
internal fun fixedPayees(rows: List<Row>): List<String> = rows.filter { it.direction == Dir.DEBIT }
    .mapNotNull { it.counterparty?.takeIf { c -> c.isNotBlank() } }.groupingBy { it }.eachCount().entries
    .sortedByDescending { it.value }.map { it.key }.take(40)

/** "Plan my year" on the Fixed plan page: the gold year badge, what it covers, and an arrow. */
@Composable private fun PlanYearRow(onClick: () -> Unit) {
    val year = NewYear.planYear(Dates.today()).toString()
    Row(Modifier.fillMaxWidth().padding(top = 16.dp).lift(zRound(20.dp), 1).zCard(zRound(20.dp)).clip(zRound(20.dp)).clickable { onClick() }.padding(16.dp),
        verticalAlignment = Alignment.CenterVertically) {
        Text(year, color = ZColor.AmberInk, fontWeight = FontWeight.Bold, fontSize = 15.sp, fontFamily = ZStyle.num,
            modifier = Modifier.background(ZColor.AmberSoft, zRound(12.dp)).padding(horizontal = 10.dp, vertical = 8.dp))
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(stringResource(R.string.ny_plan_year), color = ZColor.Ink, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
            MutedText(stringResource(R.string.ny_card_sub), 13)
        }
        ZGlyph("›", color = ZColor.Accent, fontSize = 22.sp, modifier = Unspoken)
    }
}
