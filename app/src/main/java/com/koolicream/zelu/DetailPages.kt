package com.koolicream.zelu
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Search
import androidx.compose.foundation.gestures.detectHorizontalDragGestures

import androidx.compose.material.icons.rounded.Edit
import androidx.compose.ui.window.Dialog
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.rounded.Celebration
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.Build
import androidx.compose.material.icons.rounded.Flight
import androidx.compose.material.icons.rounded.Home
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.combinedClickable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.flow.first
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.ui.res.stringResource

// ---- the pages that open from a payee or a category: a month-by-month chart, and that month's payments ----

private const val CHART_MONTHS = 12

/** "Oct 2026" for "2026-10". */
internal fun monthName(m: String): String = MONTH_ABBR[m.substring(5, 7).toInt() - 1] + " " + m.take(4)

/**
 * One bar per month, the newest at the right, scrolling sideways when there are more than fit. Only the chosen month is
 * bright and carries its amount, so the chart is quiet; a month with nothing is a small dot, not a gap. A dashed line
 * marks a budget when there is one. Tapping a bar chooses that month.
 */
@Composable internal fun MonthChart(
    months: List<String>, values: List<Double>, color: Color, selected: Int, onSelect: (Int) -> Unit, budget: Double = 0.0,
    fit: Boolean = false,
) {
    val fullMax = (values.maxOrNull() ?: 0.0).coerceAtLeast(budget).coerceAtLeast(1.0)
    val scroll = rememberScrollState()
    val plot = 112.dp
    // The amount and month-name rows grow with the phone's text size, so neither is cut in half.
    val fs = androidx.compose.ui.platform.LocalDensity.current.fontScale.coerceAtLeast(1f)
    val labelH = 24.dp * fs
    // In the strip that fits the width there is no room for the amount over a bar; the card shows it big above.
    // The twelve-month strip is capped when a month is far above the rest (over 2.5 x a usual month), so the others are not squashed.
    val paidAll = values.filter { it > 0 }
    val capLimit = if (fit && paidAll.size > 2) PatternMath.median(paidAll) * 2.5 else Double.MAX_VALUE
    val normalMax = values.filter { it <= capLimit }.maxOrNull() ?: 0.0
    val capped = fit && normalMax > 0 && values.any { it > capLimit }
    val tagH = (if (fit) (if (capped) 16.dp else 14.dp) else 24.dp) * fs
    val lineColor = ZColor.Muted
    val cardTone = ZColor.Card
    // A usual month: the average of the months that have payments, drawn as a thin line through every bar.
    val paid = values.filter { it > 0 }
    val avg = if (paid.size > 1) PatternMath.median(paid) else 0.0
    // The scale follows the bars on screen, so one huge month far off to the side doesn't squash the ones you are looking
    // at. A bar half in view counts in proportion to how much shows, so the scale eases as you scroll. It never drops
    // below 1.35 × a usual month (quiet stretches stay modest) or the budget (so that line stays on the chart).
    val density = androidx.compose.ui.platform.LocalDensity.current
    var viewW by remember { androidx.compose.runtime.mutableIntStateOf(0) }
    // Bring the chosen month into view once the strip is laid out (before that the scroll range is still 0).
    LaunchedEffect(months.size, selected) {
        val maxV = androidx.compose.runtime.snapshotFlow { scroll.maxValue }.first { it > 0 }
        val pitch = with(density) { 44.dp.toPx() }
        scroll.animateScrollTo((selected * pitch - (viewW - pitch) / 2).toInt().coerceIn(0, maxV))
    }
    val ceilTarget = if (fit) (if (capped) maxOf(normalMax * 1.1, budget * 1.05, 1.0) else fullMax) else if (viewW <= 0) fullMax else {
        val itemW = with(density) { 38.dp.toPx() }; val pitch = with(density) { 44.dp.toPx() }
        val s = scroll.value.toFloat(); val e = s + viewW
        var peak = 0.0
        values.forEachIndexed { i, v ->
            val l = i * pitch
            val seen = (minOf(l + itemW, e) - maxOf(l, s)).coerceAtLeast(0f) / itemW
            if (seen > 0.05f) peak = maxOf(peak, v * Math.pow(seen.coerceAtMost(1f).toDouble(), 0.85))
        }
        maxOf(peak * 1.15, avg * 1.35, budget, 1.0)
    }
    val max = androidx.compose.animation.core.animateFloatAsState(ceilTarget.toFloat(), tween(if (scroll.isScrollInProgress) 160 else 420, easing = ZEaseOut), label = "scale").value.toDouble()
    // Zoomed in on part of the range: say so, since the same bar height then means a smaller amount.
    val zoomed = !fit && ceilTarget < fullMax * 1.1
    Column {
    // fit: every month shares the width (Spend's twelve months), so nothing scrolls sideways.
    Row(if (fit) Modifier.fillMaxWidth() else Modifier.fillMaxWidth().onSizeChanged { viewW = it.width }.horizontalScroll(scroll), horizontalArrangement = Arrangement.spacedBy(if (fit) 4.dp else 6.dp)) {
        months.forEachIndexed { i, m ->
            val v = values.getOrElse(i) { 0.0 }
            val on = i == selected
            Column(
                (if (fit) Modifier.weight(1f) else Modifier.width(38.dp)).height(tagH + plot + 4.dp + labelH)
                    .clickable(indication = null, interactionSource = remember { MutableInteractionSource() }) { onSelect(i) }
                    .drawBehind {
                        if (avg > 0) {
                            val y = size.height - labelH.toPx() - 4.dp.toPx() - (avg / max).toFloat() * plot.toPx()
                            drawLine(color.copy(alpha = 0.9f), Offset(-3.dp.toPx(), y), Offset(size.width + 3.dp.toPx(), y), strokeWidth = 1.5.dp.toPx(),
                                pathEffect = PathEffect.dashPathEffect(floatArrayOf(3f, 5f)))
                        }
                        if (budget > 0) {
                            val y = size.height - labelH.toPx() - 4.dp.toPx() - (budget / max).toFloat() * plot.toPx()
                            drawLine(lineColor, Offset(-3.dp.toPx(), y), Offset(size.width + 3.dp.toPx(), y), strokeWidth = 1.5.dp.toPx(),
                                pathEffect = PathEffect.dashPathEffect(floatArrayOf(8f, 6f)))
                        }
                    },
                horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Bottom,
            ) {
                // Each month's amount sits just above its bar; the chosen month's is bold in the bar's colour.
                // A bar taller than the scale is cut off at the top: ▲ says so, and the amount stays the true one.
                val cut = v / max > 1.001
                Box(Modifier.height(tagH), contentAlignment = Alignment.BottomCenter) {
                    if (v > 0 && !fit) Text((if (cut) "▲" else "") + shortAmt(v), color = if (on) color else ZColor.Muted, fontSize = if (on) 12.sp else 10.sp,
                        fontWeight = if (on) FontWeight.SemiBold else FontWeight.Medium, maxLines = 1, softWrap = false)
                    // In the year strip every month shows its amount (small), and a month above the cap its real amount in bold.
                    else if (v > 0) Text(shortAmt(v), color = if (cut) color else if (on) color else ZColor.Muted, fontSize = 12.sp,
                        fontWeight = if (cut || on) FontWeight.SemiBold else FontWeight.Medium, maxLines = 1, softWrap = false)
                }
                // The amount eases to a new value (another month's data); the scale above eases on its own as you scroll.
                val vShown by androidx.compose.animation.core.animateFloatAsState(v.toFloat(), tween(320, easing = ZEaseOut), label = "bar")
                val h: Dp = if (v > 0) (plot * (vShown / max).toFloat().coerceAtMost(1f)).coerceAtLeast(6.dp) else 5.dp
                Box((if (fit) Modifier.fillMaxWidth(0.8f) else Modifier.width(30.dp)).height(h)
                    .clip(RoundedCornerShape(topStart = 8.dp, topEnd = 8.dp, bottomStart = 4.dp, bottomEnd = 4.dp))
                    .background(if (v > 0) color.copy(alpha = if (on) 1f else 0.38f) else ZColor.Line)
                    // A bar above the cap ends in a zigzag break, so it does not read as the real height.
                    .then(if (fit && cut) Modifier.drawWithContent {
                        drawContent()
                        val zig = androidx.compose.ui.graphics.Path(); val zy = 9.dp.toPx(); val za = 2.5.dp.toPx(); val zw = size.width
                        zig.moveTo(0f, zy); for (k in 1..4) zig.lineTo(zw * k / 4f, zy + if (k % 2 == 1) -za else za)
                        drawPath(zig, cardTone, style = androidx.compose.ui.graphics.drawscope.Stroke(2.2.dp.toPx(), cap = androidx.compose.ui.graphics.StrokeCap.Round))
                    } else Modifier))
                Spacer(Modifier.height(4.dp))
                Box(Modifier.height(labelH), contentAlignment = Alignment.Center) {
                    Text(MONTH_ABBR[m.substring(5, 7).toInt() - 1].let { if (fit && !on) it.take(1) else it }, color = if (on) ZColor.Ink else ZColor.Muted, fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold, maxLines = 1)
                }
            }
        }
    }
    // What the lines are: a small key under the chart (Spend's strip has its own).
    if (!fit && (avg > 0 || budget > 0 || zoomed)) Row(Modifier.fillMaxWidth().padding(top = 4.dp, start = 2.dp), horizontalArrangement = Arrangement.spacedBy(14.dp),
        verticalAlignment = Alignment.CenterVertically) {
        if (avg > 0) LegendLine(floatArrayOf(3f, 5f), color, stringResource(R.string.legend_usual, shortAmt(avg)))
        if (budget > 0) LegendLine(floatArrayOf(8f, 6f), lineColor, stringResource(R.string.legend_budget, shortAmt(budget)))
        if (zoomed) {
            Spacer(Modifier.weight(1f))
            Text(stringResource(R.string.chart_scale, shortAmt(ceilTarget)), color = ZColor.Muted, fontSize = 12.sp, maxLines = 1)
        }
    }
    // The twelve-month strip says when it is capped.
    if (fit && capped) Text(stringResource(R.string.capped_at, shortAmt(ceilTarget)), color = ZColor.Muted, fontSize = 12.sp, maxLines = 1,
        textAlign = androidx.compose.ui.text.style.TextAlign.End, modifier = Modifier.fillMaxWidth().padding(top = 2.dp))
    }
}

// The big number for the chosen month, and how it sits against a usual month (the average of the months with payments).
@Composable private fun MonthHeadline(values: List<Double>, selected: Int) {
    val v = values.getOrElse(selected) { 0.0 }
    val paid = values.filter { it > 0 }
    val usual = PatternMath.median(paid)
    Column(Modifier.fillMaxWidth().padding(bottom = 8.dp)) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Bottom) {
        Text(money(v), fontFamily = ZStyle.num, color = ZColor.Ink, fontSize = 28.sp, fontWeight = FontWeight.SemiBold)
        if (usual > 0 && v > 0 && paid.size > 1) {
            val d = Math.round((v - usual) / usual * 100).toInt()
            if (d != 0) Text("  " + (if (d > 0) "▲ " else "▼ ") + kotlin.math.abs(d) + "% " + stringResource(R.string.vs_usual),
                color = if (d > 0) ZColor.Warn else ZColor.Income, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(bottom = 5.dp))
        }
    }
    if (paid.size > 1) MutedText(stringResource(R.string.average_a_month, money(usual)), 12)
    }
}

@Composable private fun PageBar(title: String, subtitle: String, onBack: () -> Unit, onEditTitle: (() -> Unit)? = null, trailing: @Composable () -> Unit = {}) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        TopIcon(stringResource(R.string.back), onClick = onBack) { ZGlyph("‹", color = ZColor.Ink, fontSize = 22.sp, modifier = Unspoken) }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            // An editable title carries a pencil after it; tapping the name or the pencil edits it.
            if (onEditTitle != null) Row(Modifier.clip(zRound(12.dp)).clickable { onEditTitle() }, verticalAlignment = Alignment.CenterVertically) {
                Text(title, color = ZColor.Ink, fontSize = 20.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
                Box(Modifier.size(40.dp), contentAlignment = Alignment.Center) {
                    androidx.compose.material3.Icon(androidx.compose.material.icons.Icons.Rounded.Edit, stringResource(R.string.rename_word), tint = ZColor.Accent, modifier = Modifier.size(20.dp))
                }
            } else
            Text(title, color = ZColor.Ink, fontSize = 20.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            MutedText(subtitle, 12)
        }
        trailing()
    }
}

// The month a page opens on: the newest month that has a payment, else the newest month shown.
// The bank's last balance message, with its year, so an old date is not read as recent.
private fun staleDate(ms: Long): String = java.text.SimpleDateFormat("d MMM yyyy", java.util.Locale.US).apply { timeZone = Dates.IST }.format(java.util.Date(ms))

private fun openMonth(values: List<Double>): Int = values.indexOfLast { it > 0 }.takeIf { it >= 0 } ?: (values.size - 1)

private fun lastMonthOf(rows: List<Row>): String = maxOf(rows.maxOfOrNull { it.date.take(7) } ?: "", Dates.todayMonth())

/** Everything about one payee: how often, how much, six months of bars, the chosen month's payments in a card, then
 *  "Always use category" and "Rename" as rows, as in the design. */
@Composable internal fun PayeePage(
    name: String, history: List<Row>, others: List<String>,
    onBack: () -> Unit, onRowClick: (Row) -> Unit,
    onRecategorize: (String?, String, Kind, String) -> Unit, onNewCat: (((String) -> Unit)) -> Unit,
    onRename: (String) -> Unit,
    income: Boolean = false,
) {
    OfferForPicking(history)
    val months = remember(history) { Analytics.monthsUpTo(lastMonthOf(history), 6) }
    // The chart counts what counts: a payment switched off is in the list below but not in the bars.
    val values = remember(history) { Analytics.monthlyTotals(history.filter { it.kind != Kind.IGNORE }, months) }
    var sel by remember(name) { mutableStateOf(openMonth(values)) }
    val primary = remember(history) { history.groupBy { it.category }.maxByOrNull { it.value.size }?.key ?: "Unknown" }
    val inMonth = remember(history, sel) { SplitMarks.forDisplay(history.filter { it.date.startsWith(months[sel]) }).newestFirst() }
    val rest = remember(history, sel) { SplitMarks.forDisplay(history.filter { !it.date.startsWith(months[sel]) }).newestFirst() }
    var showRest by remember(name) { mutableStateOf(false) }
    val withPayee = history.firstOrNull { !it.counterparty.isNullOrBlank() }
    var menu by remember { mutableStateOf(false) }
    var renaming by remember { mutableStateOf(false) }
    var editing by remember { mutableStateOf(false) }
    var newName by remember(name) { mutableStateOf(name) }
    Box(Modifier.fillMaxSize().zPage()) {
        LazyColumn(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.systemBars), contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = if (Picking.active) 150.dp else 40.dp)) {
            item {
                // The payment page's buttons: white circles with two-tone icons.
                RvTopBar(niceName(name), onBack) {
                    Box {
                        RvCircle(DIc.DotsThreeVertical, stringResource(R.string.more)) { menu = true }
                        ZMenu(expanded = menu, onDismissRequest = { menu = false }) {
                            if (withPayee != null && !income) DropdownMenuItem(text = { Text(stringResource(R.string.change_category)) },
                                onClick = { menu = false; editing = true; renaming = false })
                            DropdownMenuItem(text = { Text(stringResource(R.string.rename_or_merge)) }, onClick = { menu = false; renaming = true; editing = false })
                        }
                    }
                }
                MutedText(catName(primary) + " · " + (if (income) stringResource(R.string.usually_on_day) + " " + usualDays(history) else history.size.toString() + " " +
                    (if (history.size == 1) "payment" else "payments")), 13)
                // The design's dark card: spent here this year, how many payments and about how much each.
                // What counts only: switched-off payments are left out, a refund comes off.
                if (!income) {
                    Spacer(Modifier.height(16.dp))
                    val year = Dates.today().take(4)
                    val counted = history.filter { it.kind != Kind.IGNORE && it.date.startsWith(year) }
                    val spentYear = counted.sumOf { if (it.kind == Kind.REFUND) -it.amount else it.amount }.coerceAtLeast(0.0)
                    val visits = counted.count { it.kind != Kind.REFUND }
                    val hero = if (ZTheme.dark) Color(0xFF262626) else Color(0xFF141414)
                    Column(Modifier.fillMaxWidth().clip(zRound(24.dp)).background(hero).padding(20.dp)) {
                        Text("Spent here this year", color = Color.White.copy(alpha = 0.7f), fontSize = 13.sp)
                        FitText(if (Privacy.hideBalance) Privacy.MASK else money(spentYear), Color.White, 40.sp, fontWeight = FontWeight.Bold, style = androidx.compose.ui.text.TextStyle(fontFeatureSettings = "tnum"))
                        Text(if (visits == 0) "No payments this year" else (if (visits == 1) "1 payment" else "$visits payments") +
                            (if (visits > 1 && !Privacy.hideBalance) " · about " + money(spentYear / visits) + " each" else ""),
                            color = Color.White.copy(alpha = 0.7f), fontSize = 13.sp, modifier = Modifier.padding(top = 4.dp))
                    }
                }
                if (renaming) {
                    Spacer(Modifier.height(12.dp))
                    Column(Modifier.fillMaxWidth().rvCard().padding(16.dp)) {
                        MutedText(stringResource(R.string.rename_it_or_type_another), 12)
                        Spacer(Modifier.height(8.dp))
                        androidx.compose.foundation.text.BasicTextField(newName, { newName = it }, singleLine = true,
                            textStyle = androidx.compose.ui.text.TextStyle(color = ZColor.Ink, fontSize = 16.sp), cursorBrush = androidx.compose.ui.graphics.SolidColor(ZColor.Ink),
                            modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp).clip(zRound(14.dp)).background(ZColor.Tile).padding(horizontal = 16.dp).wrapContentHeight())
                        if (others.isNotEmpty()) {
                            Spacer(Modifier.height(8.dp))
                            MutedText(stringResource(R.string.merge_into), 12)
                            Spacer(Modifier.height(4.dp))
                            ChipScroll { others.forEach { o -> Chip(o, false) { newName = o } } }
                        }
                        Spacer(Modifier.height(12.dp))
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            RvSecondaryButton(stringResource(R.string.cancel), modifier = Modifier.weight(1f)) { renaming = false }
                            RvPrimaryButton(stringResource(R.string.save_name), newName.isNotBlank(), Modifier.weight(1f)) { renaming = false; onRename(newName) }
                        }
                    }
                }
                if (editing && withPayee != null) {
                    fun pick(kind: Kind, cat: String) { editing = false; onRecategorize(withPayee.counterparty, withPayee.id, kind, cat) }
                    Spacer(Modifier.height(12.dp))
                    Column(Modifier.fillMaxWidth().rvCard().padding(14.dp)) {
                        MutedText(stringResource(R.string.applies_to_every_payment_to, name), 12)
                        Spacer(Modifier.height(6.dp))
                        CategoryGrid(withPayee.category, { k, c -> pick(k, c) }, { onNewCat { c -> pick(Kind.EXPENSE, c) } }, scroll = false)
                    }
                }
                Spacer(Modifier.height(16.dp))
                // The design's chart: six bars, grey, the chosen month in black. The chosen month's amount sits above, so no
                // figure or line runs over the bars.
                Column(Modifier.fillMaxWidth().rvCard(24.dp).padding(16.dp)) {
                    Text(monthName(months[sel]), color = ZColor.Muted, fontSize = 13.sp)
                    Text(if (Privacy.hideBalance) Privacy.MASK else money(values.getOrElse(sel) { 0.0 }), fontFamily = ZStyle.num, color = ZColor.Ink, fontSize = 28.sp, fontWeight = FontWeight.SemiBold)
                    PayeeBars(months, values, sel) { sel = it }
                }
                Spacer(Modifier.height(16.dp))
                Eyebrow(monthName(months[sel]))
                Spacer(Modifier.height(8.dp))
                if (inMonth.isEmpty()) MutedText(stringResource(R.string.nothing_in_month, monthName(months[sel])))
                else PayeeRows(inMonth, onRowClick)
                // Every visit stays reachable, even ones older than the chart: the rest fold under one heading.
                if (rest.isNotEmpty()) {
                    Spacer(Modifier.height(12.dp))
                    FoldHeading(stringResource(R.string.other_months), rest.size, showRest) { showRest = !showRest }
                    if (showRest) { Spacer(Modifier.height(8.dp)); PayeeRows(rest, onRowClick) }
                }
                // The design ends the page with these two as rows.
                Spacer(Modifier.height(16.dp))
                Column(Modifier.fillMaxWidth().rvCard().padding(vertical = 4.dp)) {
                    if (withPayee != null && !income) {
                        RvLine("Always use category", onClick = { editing = true; renaming = false }) { RvValue(catName(withPayee.category), strong = true) }
                        RvDivider()
                    }
                    RvLine(stringResource(R.string.rename_word), onClick = { renaming = true; editing = false }) { RvValue(niceName(name)) }
                }
            }
        }
    }
}

/** Six months as grey bars, the chosen one black, the month under each. Tap a bar to choose its month. */
@Composable private fun PayeeBars(months: List<String>, values: List<Double>, selected: Int, onSelect: (Int) -> Unit) {
    val max = (values.maxOrNull() ?: 0.0).coerceAtLeast(1.0)
    Row(Modifier.fillMaxWidth().padding(top = 20.dp).height(130.dp), horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.Bottom) {
        months.forEachIndexed { i, m ->
            val on = i == selected
            val v = values.getOrElse(i) { 0.0 }
            val shown by androidx.compose.animation.core.animateFloatAsState((v / max).toFloat(), tween(320, easing = ZEaseOut), label = "pbar")
            Column(Modifier.weight(1f).fillMaxHeight().clip(zRound(8.dp)).clickable(role = androidx.compose.ui.semantics.Role.Button,
                onClickLabel = monthName(m)) { onSelect(i) }, horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Bottom) {
                Box(Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.BottomCenter) {
                    Box(Modifier.fillMaxWidth().fillMaxHeight(shown.coerceIn(0.04f, 1f)).clip(zRound(8.dp))
                        .background(if (on) ZColor.Ink else ZColor.Ink.copy(alpha = if (ZTheme.dark) 0.18f else 0.10f)))
                }
                Spacer(Modifier.height(6.dp))
                Text(MONTH_ABBR[m.substring(5, 7).toInt() - 1], color = if (on) ZColor.Ink else ZColor.Muted, fontSize = 11.sp,
                    fontWeight = if (on) FontWeight.SemiBold else FontWeight.Normal, maxLines = 1)
            }
        }
    }
}

/** The payee's payments in a white card: each leads with its category (the payee's name is the page title), with the date
 *  and the account under it, a 40dp rounded icon and the amount. Hold one to pick several. */
@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable private fun PayeeRows(rows: List<Row>, onRowClick: (Row) -> Unit) {
    Column(Modifier.fillMaxWidth().rvCard(24.dp).padding(horizontal = 12.dp, vertical = 4.dp)) {
        rows.forEachIndexed { i, r ->
            if (i > 0) Box(Modifier.padding(start = 52.dp)) { RvDivider() }
            val unsorted = r.kind == Kind.EXPENSE && r.category == "Unknown"
            val moneyIn = r.direction == Dir.CREDIT
            val (ic, tint) = payIcon(unsorted, moneyIn, r.category)
            Row(Modifier.fillMaxWidth().heightIn(min = 64.dp).combinedClickable(onLongClick = { Picking.toggle(r) }, onLongClickLabel = "Pick several") {
                if (Picking.active) Picking.toggle(r) else onRowClick(r)
            }, verticalAlignment = Alignment.CenterVertically) {
                if (Picking.active) PickBox(Picking.has(r)) else PhTile(ic, tint, PhMove.RISE, play = "pp" + r.id, tileSize = 40.dp, iconSize = 20.dp, corner = 12.dp, once = true)
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    val note = Notes.of(r)
                    Text(if (unsorted) "What was this?" else note?.takeIf { it.isNotBlank() } ?: catName(r.category), color = if (unsorted) AskGold else ZColor.Ink,
                        fontSize = 14.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(listOf(prettyDate(r.date), if (r.account.isNotBlank()) accountLabel(r.account) else "").filter { it.isNotBlank() }.joinToString(" · "),
                        color = ZColor.Muted, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                Spacer(Modifier.width(8.dp))
                FitText(if (Privacy.hideBalance) Privacy.MASK else (if (moneyIn) "+" else "") + moneyExact(r.amount), if (moneyIn) InGreen else if (r.kind == Kind.IGNORE) ZColor.Muted else ZColor.Ink,
                    14.sp, fontWeight = FontWeight.SemiBold, style = androidx.compose.ui.text.TextStyle(fontFeatureSettings = "tnum"), modifier = Modifier.widthIn(max = 120.dp))
            }
        }
    }
}

/** The days of the month money usually arrives on: the middle half of them, "1–3", or one day. */
internal fun usualDays(rows: List<Row>): String {
    val d = rows.mapNotNull { it.date.substring(8, 10).toIntOrNull() }.sorted()
    if (d.isEmpty()) return "–"
    val lo = d[d.size / 4]; val hi = d[minOf((d.size * 3) / 4, d.size - 1)]
    return if (lo == hi) "$lo" else "$lo–$hi"
}

/** One spending category: the chart of every month with its budget, and the chosen month's payments below. */
@Composable internal fun CategoryPage(
    category: String, history: List<Row>, budget: Double, onSetBudget: () -> Unit,
    onBack: () -> Unit, onRowClick: (Row) -> Unit, onDelete: ((String) -> Unit)? = null, allOpen: Boolean = false, startMonth: String? = null,
) {
    OfferForPicking(history)
    val months = remember(history) { Analytics.monthsUpTo(lastMonthOf(history), CHART_MONTHS) }
    // The chart counts what counts: a payment switched off is in the list below but not in the bars.
    val values = remember(history) { Analytics.monthlyTotals(history.filter { it.kind != Kind.IGNORE }, months) }
    // Opens on the month picked on Spend, not always the latest one.
    var sel by remember(category, startMonth) { mutableStateOf(startMonth?.let { m -> months.indexOf(m.take(7)).takeIf { it >= 0 } } ?: openMonth(values)) }
    val inMonth = remember(history, sel) { SplitMarks.forDisplay(history.filter { it.date.startsWith(months[sel]) }).newestFirst() }
    val rest = remember(history, sel) { SplitMarks.forDisplay(history.filter { !it.date.startsWith(months[sel]) }).newestFirst() }
    var showRest by remember(category, allOpen) { mutableStateOf(allOpen) }
    // Top payees of the month, as in the design: who you paid most in this category.
    val payees = remember(inMonth) { inMonth.filter { it.kind == Kind.EXPENSE }.groupBy { niceName(it.counterparty ?: rowTitle(it)) }
        .map { (n, rs) -> Triple(n, rs.size, rs.sumOf { it.amount }) }.sortedByDescending { it.third }.take(5) }
    Box(Modifier.fillMaxSize().zPage()) {
        LazyColumn(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.systemBars), contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = if (Picking.active) 150.dp else 40.dp)) {
            item {
                // The same top bar as the event pages and All events: a round back button and the name.
                RvTopBar(if (category in CustomCats.names) customLabel(category) else catName(category), onBack)
                Spacer(Modifier.height(8.dp))
                CategoryHero(months[sel], values[sel], budget, onSetBudget)
                Spacer(Modifier.height(14.dp))
                Column(Modifier.fillMaxWidth().zCard(zRound(20.dp)).padding(start = 12.dp, end = 12.dp, top = 14.dp, bottom = 10.dp)) {
                    MonthHeadline(values, sel)
                    MonthChart(months, values, catColor(category), sel, { sel = it }, budget)
                }
                if (payees.size > 1) {
                    Spacer(Modifier.height(14.dp))
                    Text("Top payees", color = ZColor.Muted, fontSize = 13.sp, fontWeight = FontWeight.Medium, modifier = Modifier.padding(start = 4.dp, bottom = 8.dp))
                    Column(Modifier.fillMaxWidth().rvCard(20.dp)) {
                        payees.forEachIndexed { i, (n, k, v) ->
                            if (i > 0) Box(Modifier.padding(start = 68.dp).fillMaxWidth().height(1.dp).background(ZColor.Line))
                            Row(Modifier.fillMaxWidth().heightIn(min = 56.dp).padding(horizontal = 16.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                                PayMark(n, PhMore.forCategory(category) ?: PhMore.Receipt, catColor(category), 40.dp, 20.dp)
                                Spacer(Modifier.width(12.dp))
                                Column(Modifier.weight(1f)) {
                                    Text(n, color = ZColor.Ink, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    Text(plural(k, "payment", "payments"), color = ZColor.Muted, fontSize = 13.sp)
                                }
                                Text(money(v), color = ZColor.Ink, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                            }
                        }
                    }
                }
                Spacer(Modifier.height(14.dp))
                Eyebrow(if (inMonth.isEmpty()) monthName(months[sel]) else if (inMonth.size == 1) "1 payment" else stringResource(R.string.n_payments, inMonth.size))
                Spacer(Modifier.height(4.dp))
                if (inMonth.isEmpty()) MutedText(stringResource(R.string.nothing_in_month, monthName(months[sel])))
            }
            // The design's rows: rounded squares with two-tone icons or the shop's logo, on one card.
            if (inMonth.isNotEmpty()) item {
                RecentCard(inMonth.map { r -> payToRecent(r, methodOf(r)) }, onPayment = { p -> inMonth.firstOrNull { it.id.hashCode().toLong() == p.id }?.let(onRowClick) },
                    quiet = false, compact = true)
            }
            // The other months fold under one heading, so all of the category is here, not only the month on the chart.
            if (rest.isNotEmpty()) {
                item {
                    Spacer(Modifier.height(10.dp))
                    FoldHeading(stringResource(R.string.other_months), rest.size, showRest) { showRest = !showRest }
                }
                if (showRest) item {
                    RecentCard(rest.map { r -> payToRecent(r, methodOf(r)) }, onPayment = { p -> rest.firstOrNull { it.id.hashCode().toLong() == p.id }?.let(onRowClick) },
                        quiet = false, compact = true)
                }
            }
            // The design ends the page with a full-width 'Change limit'.
            item {
                Spacer(Modifier.height(16.dp))
                RvSecondaryButton(if (budget > 0) "Change limit" else "Set a limit") { onSetBudget() }
            }
            // Only your own categories can go; the built-in ones stay.
            if (onDelete != null && category in CustomCats.names) item { DeleteCategoryRow(category, history.size, onDelete) }
        }
    }
}

/** Delete one of your own categories: choose where its payments go, then confirm. */
@Composable private fun DeleteCategoryRow(name: String, count: Int, onDelete: (String) -> Unit) {
    var open by remember { mutableStateOf(false) }
    var target by remember { mutableStateOf<String?>(null) }
    Spacer(Modifier.height(18.dp))
    Box(Modifier.fillMaxWidth().clip(zRound(24.dp)).border(1.5.dp, ZColor.Warn, zRound(24.dp))
        .clickable { target = null; open = true }.padding(14.dp), contentAlignment = Alignment.Center) {
        Text(stringResource(R.string.delete_category), color = ZColor.Warn, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
    }
    if (open) Dialog(onDismissRequest = { open = false }) {
        Column(Modifier.fillMaxWidth().zCard(zRound(20.dp)).padding(18.dp)) {
            Text(stringResource(R.string.delete_category_q, customLabel(name)), color = ZColor.Ink, fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
            Spacer(Modifier.height(4.dp))
            val chosen = target
            if (chosen == null) {
                MutedText(stringResource(R.string.delete_category_pick, count), 13)
                Spacer(Modifier.height(8.dp))
                Column(Modifier.heightIn(max = 300.dp).verticalScroll(rememberScrollState())) {
                    (Classifier.CATEGORIES.keys.toList() + CustomCats.names).filter { it != name }.forEach { c ->
                        Row(Modifier.fillMaxWidth().clip(zRound(12.dp)).clickable { target = c }.padding(horizontal = 8.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically) {
                            Text(if (c in CustomCats.names) customLabel(c) else c, color = ZColor.Ink, fontSize = 14.sp, modifier = Modifier.weight(1f))
                        }
                    }
                }
            } else {
                MutedText(stringResource(R.string.delete_category_moved, count, if (chosen in CustomCats.names) customLabel(chosen) else chosen), 13)
                Spacer(Modifier.height(12.dp))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End, verticalAlignment = Alignment.CenterVertically) {
                    Text(stringResource(R.string.change_word), color = ZColor.Muted, fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.clip(zRound(24.dp)).clickable { target = null }.padding(horizontal = 16.dp, vertical = 14.dp))
                    Spacer(Modifier.width(6.dp))
                    Box(Modifier.clip(zRound(24.dp)).border(1.5.dp, ZColor.Warn, zRound(24.dp)).clickable { open = false; onDelete(chosen) }
                        .padding(horizontal = 20.dp, vertical = 14.dp)) { Text(stringResource(R.string.delete_word), color = ZColor.Warn, fontWeight = FontWeight.SemiBold) }
                }
            }
        }
    }
}

/** One event (a wedding): what it cost, against its budget, by category, and every payment in it. */
@Composable internal fun EventPage(name: String, history: List<Row>, budget: Double, onSetBudget: (Double) -> Unit,
    onBack: () -> Unit, onRowClick: (Row) -> Unit, onRename: (String) -> Unit = {}, onDelete: () -> Unit = {}, onRemove: (Row) -> Unit = {}, onAdd: (() -> Unit)? = null) {
    OfferForPicking(history)
    // Money out counts; a refund back into the event takes it down.
    // Others' shares of a split are money lent, not your spending on the event.
    fun othersShare(r: Row) = r.kind == Kind.LENT && r.id.contains('#')
    val lentOut = history.filter(::othersShare).sumOf { it.amount }
    val spent = history.filter { it.kind != Kind.IGNORE && !othersShare(it) }.sumOf { if (it.direction == Dir.DEBIT) it.amount else -it.amount }.coerceAtLeast(0.0)
    val byCat = remember(history) { history.filter { it.direction == Dir.DEBIT && it.kind != Kind.IGNORE && !(it.kind == Kind.LENT && it.id.contains('#')) }
        .groupBy { it.category.ifBlank { "Unknown" } }
        .mapValues { (_, v) -> v.sumOf { it.amount } }.entries.sortedByDescending { it.value } }
    val list = remember(history) { SplitMarks.forDisplay(history).newestFirst() }
    // The dates the event ran, which is what you want to know about a trip: "18–21 Dec", or "28 Nov – 3 Dec".
    val span = remember(history) { history.map { it.date }.let { ds -> val a = ds.min(); val b = ds.max()
        fun dm(d: String) = "${d.substring(8, 10).toInt()} ${MONTH_ABBR[d.substring(5, 7).toInt() - 1]}"
        when { a.take(10) == b.take(10) -> dm(a); a.take(7) == b.take(7) -> "${a.substring(8, 10).toInt()}–${dm(b)}"; else -> "${dm(a)} – ${dm(b)}" } } }
    var settingBudget by remember { mutableStateOf(false) }
    var renaming by remember { mutableStateOf(false) }
    var deleting by remember { mutableStateOf(false) }
    Box(Modifier.fillMaxSize().zPage()) {
        LazyColumn(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.systemBars), contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = if (Picking.active) 152.dp else 40.dp)) {
            item {
                // From the revamp mock: the name on top with a pencil, then a black card with what it cost.
                RvTopBar(name, onBack) { RvCircle(DIc.PencilSimple, stringResource(R.string.rename_word)) { renaming = true } }
                Spacer(Modifier.height(8.dp))
                val days = remember(history) {
                    runCatching { java.time.temporal.ChronoUnit.DAYS.between(java.time.LocalDate.parse(history.minOf { it.date }.take(10)),
                        java.time.LocalDate.parse(history.maxOf { it.date }.take(10))) + 1 }.getOrDefault(1L).coerceAtLeast(1L)
                }
                val dark = androidx.compose.ui.graphics.Color(0xFF141414)
                val onDark = androidx.compose.ui.graphics.Color.White
                Column(Modifier.fillMaxWidth().clip(zRound(24.dp)).background(if (ZTheme.dark) ZColor.Card else dark).padding(16.dp)) {
                    Text(span + " · " + plural(history.size, "payment", "payments"), color = onDark.copy(alpha = 0.7f), fontSize = 13.sp)
                    Spacer(Modifier.height(4.dp))
                    Text(money(spent), fontFamily = ZStyle.num, color = onDark, fontSize = 38.sp, fontWeight = FontWeight.SemiBold, letterSpacing = (-1.2).sp)
                    if (days > 1) Text(stringResource(R.string.a_day_amount, money(spent / days)), color = onDark.copy(alpha = 0.7f), fontSize = 13.sp)
                    if (lentOut > 0) Text(stringResource(R.string.event_your_share, money(spent + lentOut), money(lentOut)), color = onDark.copy(alpha = 0.7f), fontSize = 13.sp)
                    if (budget > 0) {
                        Spacer(Modifier.height(16.dp))
                        Box(Modifier.fillMaxWidth().height(8.dp).clip(zRound(4.dp)).background(onDark.copy(alpha = 0.15f))) {
                            Box(Modifier.fillMaxWidth((spent / budget).toFloat().coerceIn(0f, 1f)).height(8.dp).clip(zRound(4.dp))
                                .background(if (spent <= budget) RvGold else androidx.compose.ui.graphics.Color(0xFFF07070)))
                        }
                        Spacer(Modifier.height(8.dp))
                        Text(if (spent <= budget) stringResource(R.string.event_budget_left, money(budget), money(budget - spent))
                            else stringResource(R.string.event_budget_over, money(budget), money(spent - budget)), color = onDark.copy(alpha = 0.7f), fontSize = 13.sp)
                    }
                    Spacer(Modifier.height(8.dp))
                    Text(if (budget > 0) stringResource(R.string.budget_amount, money(budget)) else stringResource(R.string.set_budget_action),
                        color = onDark, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, maxLines = 1,
                        modifier = Modifier.heightIn(min = 40.dp).clip(zRound(20.dp)).background(onDark.copy(alpha = 0.12f))
                            .clickable { settingBudget = true }.padding(horizontal = 16.dp, vertical = 10.dp))
                }
                if (byCat.isNotEmpty()) {
                    Spacer(Modifier.height(8.dp))
                    Column(Modifier.fillMaxWidth().rvCard().padding(16.dp)) {
                        Text(stringResource(R.string.by_category), color = ZColor.Muted, fontSize = 13.sp, fontWeight = FontWeight.Medium)
                        Spacer(Modifier.height(8.dp))
                        Row(Modifier.fillMaxWidth().height(8.dp).clip(zRound(4.dp))) {
                            byCat.forEach { (c, v) -> Box(Modifier.weight(v.toFloat().coerceAtLeast(0.01f)).height(8.dp).background(catColor(c))) }
                        }
                        Spacer(Modifier.height(8.dp))
                        byCat.forEach { (c, v) ->
                            Row(Modifier.fillMaxWidth().heightIn(min = 32.dp), verticalAlignment = Alignment.CenterVertically) {
                                val ph = PhMore.forCategory(c)
                                if (ph != null) DuoIcon(ph, 16.dp, catColor(c)) else Box(Modifier.size(8.dp).clip(zRound(4.dp)).background(catColor(c)))
                                Spacer(Modifier.width(8.dp))
                                Text(if (c in CustomCats.names) customLabel(c) else catName(c), color = ZColor.Ink, fontSize = 14.sp, modifier = Modifier.weight(1f))
                                Text(money(v), fontFamily = ZStyle.num, color = ZColor.Ink, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                            }
                        }
                    }
                }
                RvLabel(stringResource(R.string.payments_label))
            }
            // The event's payments on one white card with dividers, then a way to add more.
            item {
                Column(Modifier.fillMaxWidth().clip(zRound(20.dp)).background(ZColor.Card).padding(horizontal = 8.dp, vertical = 4.dp)) {
                    list.forEachIndexed { i, r ->
                        if (i > 0) Box(Modifier.fillMaxWidth().height(1.dp).background(ZColor.Line))
                        RemovableRow(r, onRowClick, onRemove)
                    }
                }
            }
            if (onAdd != null) item {
                Spacer(Modifier.height(12.dp))
                RvSecondaryButton("Add payments", DIc.Plus) { onAdd() }
            }
            item {
                Spacer(Modifier.height(16.dp))
                QuietButton(stringResource(R.string.delete_event), Modifier.fillMaxWidth(), color = ZColor.Warn) { deleting = true }
            }
        }
    }
    if (settingBudget) BudgetBox(budget) { settingBudget = false; if (it != null) onSetBudget(it) }
    if (renaming) TextForAll(stringResource(R.string.rename_event), stringResource(R.string.new_event_hint), emptyList(),
        onDismiss = { renaming = false }, initial = name, groupWords = true) { renaming = false; onRename(it) }
    if (deleting) ZDialog(stringResource(R.string.delete_event_q, name), stringResource(R.string.delete_event_sub),
        stringResource(R.string.delete_word), { deleting = false; onDelete() }, stringResource(R.string.cancel), { deleting = false }, danger = true)
}

/** Your events on Spend, each with what it cost: one tap opens it. Nothing shows until you make one. */
/** Events in the period, as the Events side of the category card: total, Biggest/Recent, plain rows with a share bar. */
@Composable internal fun EventsTab(rows: List<Row>, shown: List<Row>, onNew: () -> Unit, onGroup: ((List<Pair<String, String>>) -> Unit)? = null, onOpen: (String) -> Unit) {
    val inPeriod = remember(shown, Events.byId) { shown.mapNotNull { Events.of(it) }.toSet() }
    val byEvent = remember(rows, Events.byId, inPeriod) { rows.mapNotNull { r -> Events.of(r)?.takeIf { it in inPeriod }?.let { it to r } }.groupBy({ it.first }, { it.second }) }
    var recent by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(false) }
    var all by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(false) }
    class Ev(val name: String, val spent: Double, val from: String, val to: String, val n: Int)
    val evs = byEvent.map { (name, rs) ->
        Ev(name, rs.filter { it.kind != Kind.IGNORE && !(it.kind == Kind.LENT && it.id.contains('#')) }.sumOf { if (it.direction == Dir.DEBIT) it.amount else -it.amount }.coerceAtLeast(0.0),
            rs.minOf { it.date }, rs.maxOf { it.date }, rs.size)
    }
    // "Trip – Shimla" and "Trip – Munnar" show as one Trip line that opens to its parts; a name without a dash, or the
    // only one with its first word, stays a row of its own. Each item: (group name or null, its events).
    fun head(n: String) = Regex("""^\s*(.+?)\s+[–—-]\s+.+$""").find(n)?.groupValues?.get(1)?.trim()
    val byHead = evs.groupBy { head(it.name)?.lowercase() }
    val items = buildList<Pair<String?, List<Ev>>> {
        byHead.forEach { (k, l) -> if (k != null && l.size >= 2) add(head(l.first().name) to l) else l.forEach { add(null to listOf(it)) } }
    }.let { l -> if (recent) l.sortedByDescending { it.second.maxOf { e -> e.to } } else l.sortedByDescending { it.second.sumOf { e -> e.spent } } }
    var openGroups by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(listOf<String>()) }
    val total = evs.sumOf { it.spent }; val top = items.maxOfOrNull { it.second.sumOf { e -> e.spent } }?.takeIf { it > 0 } ?: 1.0
    Spacer(Modifier.height(14.dp))
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Bottom) {
        Text(money(total), fontFamily = ZStyle.num, color = ZColor.Ink, fontSize = 22.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
        MutedText(plural(evs.size, "event", "events"), 13)
    }
    // Two or more ungrouped events of one kind ("Goa trip", "Ooty trip"): offer once to group them.
    val ctx = androidx.compose.ui.platform.LocalContext.current
    val hints = remember { ctx.getSharedPreferences("zelu_hints", android.content.Context.MODE_PRIVATE) }
    var groupNo by remember { mutableStateOf(hints.getBoolean("event_group_no", false)) }
    val offer = remember(evs.map { it.name }) { groupOffer(evs.map { it.name }) }
    if (!groupNo && offer != null && onGroup != null) {
        val (word, pairs) = offer
        Column(Modifier.padding(top = 10.dp).fillMaxWidth().clip(zRound(18.dp)).background(ZColor.Tile).padding(14.dp)) {
            Text("Group your ${word.lowercase()}s?", color = ZColor.Ink, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
            MutedText("Rename ${pairs.size} to " + pairs.joinToString(", ") { it.second } + " to see them together.", 13)
            Row(Modifier.fillMaxWidth().padding(top = 8.dp), horizontalArrangement = Arrangement.End, verticalAlignment = Alignment.CenterVertically) {
                Text("Not now", color = ZColor.Muted, fontSize = 14.sp, fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.clip(zRound(20.dp)).clickable { groupNo = true; hints.edit().putBoolean("event_group_no", true).apply() }.heightIn(min = 44.dp).padding(horizontal = 14.dp, vertical = 12.dp))
                Spacer(Modifier.width(6.dp))
                Text("Group", color = RvOnPrimary, fontSize = 14.sp, fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.zFill(zRound(22.dp), RvPrimary).clickable { onGroup(pairs) }.heightIn(min = 44.dp).padding(horizontal = 18.dp, vertical = 12.dp))
            }
        }
    }
    Row(Modifier.padding(top = 8.dp, bottom = 4.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        @Composable fun sortChip(label: String, on: Boolean, pick: () -> Unit) = Text(label, color = if (on) ZColor.Paper else ZColor.Muted, fontSize = 13.sp,
            fontWeight = FontWeight.SemiBold, modifier = Modifier.clip(zRound(16.dp)).background(if (on) ZColor.Ink else ZColor.Card)
                .border(1.dp, if (on) ZColor.Ink else ZColor.Line, zRound(16.dp)).clickable { pick() }.heightIn(min = 36.dp).padding(horizontal = 12.dp, vertical = 8.dp))
        sortChip("Biggest", !recent) { recent = false }
        sortChip("Recent", recent) { recent = true }
    }
    fun span(from: String, to: String) = Dates.monthLabel(from.take(7)).let { x -> val y = Dates.monthLabel(to.take(7)); if (x == y) x else "$x – $y" }
    (if (all || items.size <= 6) items else items.take(5)).forEachIndexed { i, (g, list) ->
        if (i > 0) Box(Modifier.fillMaxWidth().height(1.dp).background(ZColor.Line))
        val spent = list.sumOf { it.spent }
        val name = g ?: list.first().name
        val isOpen = g != null && g in openGroups
        Row(Modifier.fillMaxWidth().heightIn(min = 72.dp).clip(zRound(12.dp))
            .clickable { if (g == null) onOpen(name) else openGroups = if (isOpen) openGroups - g else openGroups + g }
            .padding(vertical = 8.dp, horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            val (icon, tint) = eventLook(if (g != null && g.lowercase().startsWith("home")) "home" else name)
            Box(Modifier.size(44.dp).clip(zRound(14.dp)).background(tint.copy(alpha = 0.14f)), contentAlignment = Alignment.Center) {
                androidx.compose.material3.Icon(icon, null, tint = tint, modifier = Modifier.size(22.dp))
            }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(name, color = ZColor.Ink, fontSize = 15.5.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(span(list.minOf { it.from }, list.maxOf { it.to }) + " · " +
                    (if (g != null) plural(list.size, "event", "events") else plural(list.first().n, "payment", "payments")),
                    color = ZColor.Muted, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Box(Modifier.padding(top = 6.dp)) { Meter((spent / top).toFloat().coerceIn(0.02f, 1f), RvGold) }
            }
            Spacer(Modifier.width(10.dp))
            Column(horizontalAlignment = Alignment.End) {
                Text(money(spent), fontFamily = ZStyle.num, color = ZColor.Ink, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                if (total > 0) MutedText("${Math.round(spent / total * 100)}%", 12)
            }
            // The same slot on every row, so amounts and bars line up whether or not the row opens.
            Box(Modifier.width(18.dp), contentAlignment = Alignment.CenterEnd) {
                if (g != null) Text(if (isOpen) "⌄" else "›", color = ZColor.Muted, fontSize = 18.sp, modifier = Unspoken)
            }
        }
        // An open group: its parts, indented under it, each opening its own page.
        if (isOpen) Column(Modifier.padding(start = 28.dp, bottom = 6.dp)) {
            list.sortedByDescending { if (recent) 0.0 else it.spent }.forEach { e ->
                Row(Modifier.fillMaxWidth().heightIn(min = 56.dp).clip(zRound(12.dp)).clickable { onOpen(e.name) }.padding(horizontal = 8.dp),
                    verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(8.dp).clip(androidx.compose.foundation.shape.CircleShape).background(RvGold))
                    Spacer(Modifier.width(10.dp))
                    Column(Modifier.weight(1f)) {
                        Text(e.name.substringAfter(" – ").substringAfter(" - ").substringAfter(" — "), color = ZColor.Ink, fontSize = 14.5.sp, fontWeight = FontWeight.SemiBold,
                            maxLines = 1, overflow = TextOverflow.Ellipsis)
                        MutedText(span(e.from, e.to) + " · " + plural(e.n, "payment", "payments"), 12)
                    }
                    Text(money(e.spent), fontFamily = ZStyle.num, color = ZColor.Ink, fontSize = 14.5.sp, fontWeight = FontWeight.SemiBold)
                }
            }
        }
    }
    if (items.size > 6) Text(if (all) "Show less" else "Show all ${items.size}", color = ZColor.Ink, fontSize = 14.sp, fontWeight = FontWeight.SemiBold,
        textAlign = androidx.compose.ui.text.style.TextAlign.Center, modifier = Modifier.padding(top = 6.dp).fillMaxWidth().clip(zRound(16.dp)).background(ZColor.Tile).clickable { all = !all }.padding(vertical = 14.dp))
    Text("＋ " + stringResource(R.string.new_event), color = ZColor.Ink, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, textAlign = androidx.compose.ui.text.style.TextAlign.Center,
        modifier = Modifier.padding(top = 8.dp).fillMaxWidth().clip(zRound(16.dp)).border(1.5.dp, ZColor.Line, zRound(16.dp)).clickable { onNew() }.padding(vertical = 14.dp))
}

/** An event's icon and colour from its name: trips, renovations, weddings, else a celebration. */
internal fun eventLook(name: String): Pair<androidx.compose.ui.graphics.vector.ImageVector, androidx.compose.ui.graphics.Color> {
    val n = name.lowercase(); val I = androidx.compose.material.icons.Icons.Rounded
    return when {
        // Lighter versions in dark, so each icon reads on its tile (3 to 1 or better).
        Regex("trip|travel|tour|holiday|vacation|yatra").containsMatchIn(n) -> I.Flight to androidx.compose.ui.graphics.Color(if (ZTheme.dark) 0xFF7FA8F5 else 0xFF2563EB)
        n == "home" -> I.Home to androidx.compose.ui.graphics.Color(if (ZTheme.dark) 0xFFF0A37A else 0xFF9A3412)
        Regex("renovat|repair|interior|construct|paint|house work").containsMatchIn(n) -> I.Build to androidx.compose.ui.graphics.Color(if (ZTheme.dark) 0xFFF2B567 else 0xFFB45309)
        Regex("marriage|wedding|shaadi|engage|reception").containsMatchIn(n) -> I.Favorite to androidx.compose.ui.graphics.Color(if (ZTheme.dark) 0xFFF28AB8 else 0xFFBE185D)
        else -> I.Celebration to RvGold
    }
}

/** The same look as a Phosphor duotone icon, for the revamp screens. */
internal fun eventPh(name: String): PhIcon {
    val n = name.lowercase()
    return when {
        Regex("trip|travel|tour|holiday|vacation|yatra").containsMatchIn(n) -> PhMore.AirplaneTilt
        n == "home" -> PhMore.House
        Regex("renovat|repair|interior|construct|paint|house work").containsMatchIn(n) -> PhMore.Wrench
        Regex("marriage|wedding|shaadi|engage|reception").containsMatchIn(n) -> PhMore.Heart
        else -> DIc.Confetti
    }
}

@Composable internal fun EventsBlock(rows: List<Row>, shown: List<Row>, onNew: (() -> Unit)? = null, onOpen: (String) -> Unit) {
    // Only events with a payment in the period you chose (this month, a year, all time); each shows its whole cost.
    val inPeriod = remember(shown, Events.byId) { shown.mapNotNull { Events.of(it) }.toSet() }
    val byEvent = remember(rows, Events.byId, inPeriod) { rows.mapNotNull { r -> Events.of(r)?.takeIf { it in inPeriod }?.let { it to r } }.groupBy({ it.first }, { it.second }) }
    if (byEvent.isEmpty()) {
        // Before the first event: say what events are, once, with a way in.
        if (Events.byId.isEmpty() && onNew != null) EventsIntro(onNew)
        return
    }
    Spacer(Modifier.height(16.dp))
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.weight(1f)) { Eyebrow(stringResource(R.string.events_title), ZColor.Ink) }
        if (onNew != null) Text("+ " + stringResource(R.string.new_label), color = ZColor.Ink, fontSize = 13.sp, fontWeight = FontWeight.SemiBold,
            modifier = Modifier.clip(zRound(12.dp)).clickable { onNew() }.padding(horizontal = 10.dp, vertical = 4.dp))
    }
    Spacer(Modifier.height(6.dp))
    byEvent.entries.sortedByDescending { e -> e.value.maxOf { it.date } }.forEach { (name, rs) ->
        val spent = rs.filter { it.kind != Kind.IGNORE && !(it.kind == Kind.LENT && it.id.contains('#')) }.sumOf { if (it.direction == Dir.DEBIT) it.amount else -it.amount }.coerceAtLeast(0.0)
        Row(Modifier.fillMaxWidth().padding(vertical = 4.dp).clip(zRound(12.dp)).border(1.dp, ZColor.Line, zRound(12.dp)).clickable { onOpen(name) }
            .padding(horizontal = 12.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(34.dp).clip(androidx.compose.foundation.shape.CircleShape).background(ZColor.Tile), contentAlignment = Alignment.Center) {
                androidx.compose.material3.Icon(androidx.compose.material.icons.Icons.Rounded.Celebration, null, tint = RvGold, modifier = Modifier.size(18.dp))
            }
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f)) {
                Text(name, color = ZColor.Ink, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, maxLines = 2, overflow = TextOverflow.Ellipsis)
                MutedText(plural(rs.size, "payment", "payments"), 12)
            }
            Text(money(spent), fontFamily = ZStyle.num, color = ZColor.Ink, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
        }
    }
}

/** Type a budget in rupees; empty or 0 removes it. */
@Composable private fun BudgetBox(current: Double, onDone: (Double?) -> Unit) {
    var draft by remember { mutableStateOf(if (current > 0) current.toLong().toString() else "") }
    androidx.compose.ui.window.Dialog(onDismissRequest = { onDone(null) }) {
        Column(Modifier.fillMaxWidth().zCard(zRound(20.dp)).padding(18.dp)) {
            // Says what the number is for, and stays when you start typing.
            Text("Budget for this event", color = ZColor.Ink, fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
            Text("Zelu shows how much is left as you spend.", color = ZColor.Muted, fontSize = 14.sp, modifier = Modifier.padding(top = 4.dp, bottom = 12.dp))
            androidx.compose.foundation.text.BasicTextField(
                value = draft, onValueChange = { v -> draft = v.filter { it.isDigit() }.take(9) },
                textStyle = androidx.compose.ui.text.TextStyle(color = ZColor.Ink, fontSize = 18.sp),
                keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(keyboardType = androidx.compose.ui.text.input.KeyboardType.Number),
                cursorBrush = androidx.compose.ui.graphics.SolidColor(ZColor.Ink),
                modifier = Modifier.fillMaxWidth().clip(zRound(14.dp)).background(ZColor.Tile).padding(14.dp),
                decorationBox = { inner -> if (draft.isEmpty()) Text(stringResource(R.string.event_budget_hint), color = ZColor.Muted, fontSize = 18.sp); inner() },
            )
            Row(Modifier.fillMaxWidth().padding(top = 10.dp), horizontalArrangement = Arrangement.End, verticalAlignment = Alignment.CenterVertically) {
                Text(stringResource(R.string.cancel), color = ZColor.Muted, fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.clip(zRound(10.dp)).clickable { onDone(null) }.padding(10.dp))
                Spacer(Modifier.width(6.dp))
                Box(Modifier.clip(zRound(24.dp)).background(RvPrimary).clickable { onDone(draft.toDoubleOrNull() ?: 0.0) }
                    .padding(horizontal = 18.dp, vertical = 14.dp)) { Text(stringResource(R.string.save), color = RvOnPrimary, fontWeight = FontWeight.SemiBold) }
            }
        }
    }
}

@Composable private fun FactCard(label: String, value: String, modifier: Modifier) {
    Column(modifier.zCard(zRound(20.dp)).padding(horizontal = 11.dp, vertical = 9.dp)) {
        Text(label, color = ZColor.Muted, fontSize = 12.sp, maxLines = 1)
        // Long values ("₹10,00,000") step down a size so the three cards show them whole.
        Text(value, color = ZColor.Ink, fontSize = when { value.length > 11 -> 12.sp; value.length > 9 -> 13.sp; else -> 15.sp },
            fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

/** The one-tap category choice for a payment nothing could sort: the same choices as on a payee's page. */
@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable internal fun QuickCategoryDialog(r: Row, onRecategorize: (String?, String, Kind, String) -> Unit, onNewCat: (((String) -> Unit)) -> Unit, onDismiss: () -> Unit) {
    ZSheet(onDismiss) {
        Column(Modifier.padding(horizontal = 16.dp).padding(bottom = 16.dp)) {
            Text(rowTitle(r) + " · " + money(r.amount), color = ZColor.Ink, fontWeight = FontWeight.SemiBold, fontSize = 18.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Text("Now: " + catName(r.category), color = ZColor.Muted, fontSize = 13.sp)
            Spacer(Modifier.height(10.dp))
            CategoryGrid(r.category, { k, c -> onDismiss(); onRecategorize(r.counterparty, r.id, k, c) },
                { onDismiss(); onNewCat { c -> onRecategorize(r.counterparty, r.id, Kind.EXPENSE, c) } })
        }
    }
}

// One balance reading on the account's line: when, how much, and the payment that moved it (blank for the latest known).
private class BalPoint(val t: Long, val v: Double, val note: String)

// One point per day from the first bank balance in the range: a day with a balance message takes that balance; the days
// after it carry the balance forward, moved by that day's payments in and out (the same rule as the balance estimate).
private fun dailyBalance(sms: List<BalPoint>, rows: List<Row>, from: String): List<BalPoint> {
    // Each balance message's day is worked out once.
    val dated = sms.map { Dates.fmtMs(it.t) to it }
    val inRange = dated.filter { it.first >= from }
    val before = dated.lastOrNull { it.first < from }
    if (inRange.isEmpty() && before == null) return emptyList()
    // The last balance message of each day (sms is in time order, so the later one wins), and each day's money in less out.
    val msgOn = HashMap<String, BalPoint>()
    for ((d, pt) in inRange) msgOn[d] = pt
    val net = HashMap<String, Double>()
    for (r in rows) {
        if (r.kind == Kind.IGNORE || r.kind == Kind.TRANSFER) continue
        net[r.date] = (net[r.date] ?: 0.0) + (if (r.direction == Dir.CREDIT) r.paise / 100.0 else -r.paise / 100.0)
    }
    // A balance from before the range is carried to its first day by the payments in between.
    var bal: Double? = before?.second?.v
    if (before != null) for ((d, v) in net) if (d > before.first && d < from) bal = (bal ?: 0.0) + v
    val out = ArrayList<BalPoint>()
    val today = Dates.today()
    var ds = from
    var guard = 0
    while (ds <= today && guard++ < 800) {
        val msg = msgOn[ds]
        if (msg != null) { bal = msg.v; out.add(BalPoint(Dates.parse(ds).timeInMillis, msg.v, msg.note)) }
        else bal?.let { b -> val nb = b + (net[ds] ?: 0.0); bal = nb; out.add(BalPoint(Dates.parse(ds).timeInMillis, nb, "")) }
        ds = Dates.shiftDays(ds, 1)
    }
    return out
}

/** A savings or current account: its balance from the bank's SMS, how that moved (3 months, 6 months or a year; drag along it
 *  to read any point), this month in and out, and its payments by month (All / Out / In / Uncategorised, with a search). */
@Composable internal fun AccountPage(
    account: String, allRows: List<Row>, balance: Pair<Double, Long>?, onBack: () -> Unit, onRowClick: (Row) -> Unit,
    onRecategorize: (String?, String, Kind, String) -> Unit, onNewCat: (((String) -> Unit)) -> Unit,
) {
    val mine = remember(allRows, account) { rowsOfAccount(allRows, account).newestFirst() }
    OfferForPicking(mine)
    val month = Dates.todayMonth()
    val inMonth = mine.filter { it.date.startsWith(month) && it.kind != Kind.IGNORE && it.kind != Kind.TRANSFER }
    val moneyIn = inMonth.filter { it.direction == Dir.CREDIT }.sumOf { it.amount }
    val moneyOut = inMonth.filter { it.direction == Dir.DEBIT }.sumOf { it.amount }
    // Balance after each message that carried one ("Avl Bal …") over the last year, plus the latest known.
    val yearFrom = Dates.shiftMonth(month, -11) + "-01"
    val allPoints = remember(mine, balance) {
        val p = ArrayList<BalPoint>()
        mine.filter { it.date >= yearFrom }.forEach { r ->
            Parser.balanceFromTxn(r.raw)?.let { v ->
                p.add(BalPoint(if (r.ms > 0) r.ms else Dates.parse(r.date).timeInMillis, v,
                    rowTitle(r) + " " + (if (r.direction == Dir.CREDIT) "+" else "−") + money(r.amount)))
            }
        }
        balance?.let { (v, ms) -> if (ms > 0 && Dates.fmtMs(ms) >= yearFrom) p.add(BalPoint(ms, v, "")) }
        p.sortedBy { it.t }
    }
    var span by remember { mutableStateOf(0) }   // 0 = 3 months, 1 = 6 months, 2 = a year
    val points = remember(allPoints, span) {
        val from = Dates.shiftMonth(month, -listOf(2, 5, 11)[span]) + "-01"
        dailyBalance(allPoints, mine, from)
    }
    var scrubI by remember(span) { mutableStateOf<Int?>(null) }
    var filter by remember { mutableStateOf(0) }   // 0 all, 1 out, 2 in, 3 uncategorised
    var q by remember { mutableStateOf("") }
    var sorting by remember { mutableStateOf<Row?>(null) }
    var staleInfo by remember { mutableStateOf(false) }
    val unsortedCount = mine.count { it.kind == Kind.EXPENSE && it.category == "Unknown" }
    val f = if (filter == 3 && unsortedCount == 0) 0 else filter
    val shown = mine.filter { r ->
        (when (f) { 0 -> true; 1 -> r.direction == Dir.DEBIT; 2 -> r.direction == Dir.CREDIT; else -> r.kind == Kind.EXPENSE && r.category == "Unknown" }) &&
            (q.isBlank() || listOf(r.counterparty ?: "", r.category, r.raw).any { s -> s.contains(q.trim(), ignoreCase = true) })
    }
    // By month, newest first, each with what it came to (money in less money out; switched-off payments and moves between your own accounts left out).
    val months = remember(shown) { shown.groupBy { it.date.take(7) } }
    Box(Modifier.fillMaxSize().zPage()) {
        LazyColumn(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.systemBars), contentPadding = PaddingValues(start = 18.dp, end = 18.dp, top = 16.dp, bottom = if (Picking.active) 150.dp else 40.dp)) {
            item {
                PageBar(account, if (f == 0 && q.isBlank()) plural(mine.size, "payment", "payments")
                    else stringResource(R.string.n_matching, shown.size, money(shown.filter { it.kind == Kind.EXPENSE }.sumOf { it.amount })), onBack)
                Spacer(Modifier.height(14.dp))
                AccountCard(account, balance, moneyOut, Modifier.fillMaxWidth(), mine)
                // The bank's last balance message is a while back: say so, and what that means for the figure above.
                val ageDays = balance?.takeIf { it.second > 0 }?.let { ((System.currentTimeMillis() - it.second) / 86_400_000L).toInt() }
                if (balance != null && ageDays != null && ageDays >= 14) {
                    Spacer(Modifier.height(8.dp))
                    Text("●  " + stringResource(R.string.stale_balance, ageDays, staleDate(balance.second)), color = ZColor.Muted, fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.clip(zRound(12.dp)).background(ZColor.WarnSoft).clickable { staleInfo = true }.padding(horizontal = 10.dp, vertical = 6.dp))
                }
                if (allPoints.size >= 2) {
                    Spacer(Modifier.height(12.dp))
                    Column(Modifier.fillMaxWidth().zCard(zRound(20.dp)).padding(14.dp)) {
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                            Box(Modifier.weight(1f)) { Eyebrow(stringResource(listOf(R.string.balance_3_months, R.string.balance_6_months, R.string.balance_1_year)[span])) }
                            listOf("3M", "6M", "1Y").forEachIndexed { i, l ->
                                val on = span == i
                                Text(l, color = if (on) ZColor.AccentInk else ZColor.Muted, fontSize = 12.sp, fontWeight = FontWeight.SemiBold,
                                    modifier = Modifier.padding(start = 4.dp).clip(zRound(12.dp)).background(if (on) ZColor.Accent else ZColor.Tile)
                                        .clickable { span = i }.padding(horizontal = 9.dp, vertical = 4.dp))
                            }
                        }
                        if (points.size < 2) {
                            Spacer(Modifier.height(12.dp))
                            MutedText(stringResource(R.string.balance_not_enough), 12)
                        } else {
                            // The reading under the finger (or the latest one): the day, what moved it, and the balance after.
                            val on = points[(scrubI ?: points.lastIndex).coerceIn(0, points.lastIndex)]
                            Row(Modifier.fillMaxWidth().padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                                Text(prettyDate(Dates.fmtMs(on.t)) + " · " + (if (scrubI == null) stringResource(R.string.balance_latest) else on.note.ifBlank { stringResource(R.string.balance_latest) }),
                                    color = ZColor.Accent, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                                Spacer(Modifier.width(8.dp))
                                Text(privateMoney(on.v), color = ZColor.Ink, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
                            }
                            Spacer(Modifier.height(6.dp))
                            val lo = points.minOf { it.v }; val hi = points.maxOf { it.v }.coerceAtLeast(lo + 1.0)
                            val t0 = points.first().t; val t1 = points.last().t.coerceAtLeast(t0 + 1)
                            val lineColor = ZColor.Accent; val grid = ZColor.Line
                            androidx.compose.foundation.Canvas(Modifier.fillMaxWidth().height(110.dp).pointerInput(points) {
                                fun nearest(x: Float): Int {
                                    val tx = t0 + (x / size.width).coerceIn(0f, 1f) * (t1 - t0)
                                    return points.indices.minByOrNull { Math.abs(points[it].t - tx) } ?: 0
                                }
                                detectHorizontalDragGestures(
                                    onDragStart = { scrubI = nearest(it.x) },
                                    onHorizontalDrag = { c, _ -> c.consume(); scrubI = nearest(c.position.x) },
                                    onDragEnd = { scrubI = null }, onDragCancel = { scrubI = null },
                                )
                            }) {
                                fun px(p: BalPoint) = (p.t - t0).toFloat() / (t1 - t0) * size.width
                                fun py(p: BalPoint) = size.height - 6.dp.toPx() - ((p.v - lo) / (hi - lo)).toFloat() * (size.height - 14.dp.toPx())
                                drawLine(grid, Offset(0f, size.height - 1f), Offset(size.width, size.height - 1f), strokeWidth = 1.dp.toPx())
                                val path = androidx.compose.ui.graphics.Path()
                                points.forEachIndexed { i, p -> if (i == 0) path.moveTo(px(p), py(p)) else path.lineTo(px(p), py(p)) }
                                // A soft fill under the line.
                                val area = androidx.compose.ui.graphics.Path().apply { addPath(path); lineTo(px(points.last()), size.height - 1f); lineTo(px(points.first()), size.height - 1f); close() }
                                drawPath(area, androidx.compose.ui.graphics.Brush.verticalGradient(listOf(lineColor.copy(alpha = 0.22f), lineColor.copy(alpha = 0f))))
                                drawPath(path, lineColor, style = androidx.compose.ui.graphics.drawscope.Stroke(width = 2.5.dp.toPx(), cap = androidx.compose.ui.graphics.StrokeCap.Round,
                                    join = androidx.compose.ui.graphics.StrokeJoin.Round))
                                val a = points[(scrubI ?: points.lastIndex).coerceIn(0, points.lastIndex)]
                                if (scrubI != null) drawLine(lineColor.copy(alpha = 0.6f), Offset(px(a), 0f), Offset(px(a), size.height - 1f), strokeWidth = 1.4.dp.toPx(),
                                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(8f, 8f)))
                                drawCircle(lineColor.copy(alpha = 0.18f), 8.dp.toPx(), Offset(px(a), py(a)))
                                drawCircle(lineColor, 4.5.dp.toPx(), Offset(px(a), py(a)))
                            }
                            Row(Modifier.fillMaxWidth().padding(top = 4.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                                MutedText(prettyDate(Dates.fmtMs(t0)), 11)
                                MutedText(prettyDate(Dates.fmtMs(t1)), 11)
                            }
                        }
                    }
                }
                Spacer(Modifier.height(12.dp))
                // This month's money in and out; tapping one lists just those payments (tap again for all).
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(Triple(R.string.money_in, "+" + money(moneyIn), ZColor.Income), Triple(R.string.money_out, money(moneyOut), ZColor.Ink)).forEachIndexed { i, (l, v, c) ->
                        val target = if (i == 0) 2 else 1
                        Column(Modifier.weight(1f).zCard(zRound(20.dp))
                            .clickable { filter = if (f == target) 0 else target }.padding(12.dp)) {
                            MutedText(stringResource(l) + " · " + Dates.monthLong(month), 11)
                            Text(v, color = c, fontSize = 17.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
                        }
                    }
                }
                Spacer(Modifier.height(14.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf(R.string.acct_all, R.string.acct_out, R.string.acct_in).forEachIndexed { i, l ->
                        val on = f == i
                        Text(stringResource(l), color = if (on) ZColor.AccentInk else ZColor.Muted, fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.clip(zRound(14.dp)).background(if (on) ZColor.Accent else ZColor.Tile)
                                .clickable { filter = i }.padding(horizontal = 12.dp, vertical = 6.dp))
                    }
                    // Only while something is waiting to be sorted.
                    if (unsortedCount > 0) {
                        val on = f == 3
                        Text(stringResource(R.string.acct_uncategorised, unsortedCount), color = if (on) ZColor.AccentInk else ZColor.Muted, fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.clip(zRound(14.dp)).background(if (on) ZColor.Accent else ZColor.WarnSoft)
                                .clickable { filter = if (on) 0 else 3 }.padding(horizontal = 12.dp, vertical = 6.dp))
                    }
                }
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(value = q, onValueChange = { q = it }, singleLine = true, placeholder = { Text(stringResource(R.string.search_payments_hint), fontSize = 14.sp) },
                    textStyle = androidx.compose.material3.LocalTextStyle.current.copy(fontSize = 14.sp),
                    leadingIcon = { androidx.compose.material3.Icon(androidx.compose.material.icons.Icons.Rounded.Search, null, tint = ZColor.Muted, modifier = Modifier.size(20.dp)) },
                    trailingIcon = if (q.isEmpty()) null else ({
                        androidx.compose.material3.Icon(androidx.compose.material.icons.Icons.Rounded.Close, stringResource(R.string.clear), tint = ZColor.Muted,
                            modifier = Modifier.size(32.dp).clip(androidx.compose.foundation.shape.CircleShape).clickable { q = "" }.padding(6.dp))
                    }),
                    modifier = Modifier.fillMaxWidth())
                Spacer(Modifier.height(4.dp))
                if (shown.isEmpty()) MutedText(stringResource(R.string.no_transactions_here), 13)
            }
            months.forEach { (m, rs) ->
                item(key = "h$m") {
                    val net = rs.filter { it.kind != Kind.IGNORE && it.kind != Kind.TRANSFER }.sumOf { if (it.direction == Dir.CREDIT) it.amount else -it.amount }
                    Row(Modifier.fillMaxWidth().padding(top = 14.dp, bottom = 2.dp, start = 2.dp), verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.weight(1f)) { Eyebrow(monthName(m)) }
                        MutedText(stringResource(R.string.net_word, (if (net >= 0) "+" else "−") + money(Math.abs(net))), 12)
                    }
                }
                items(rs, key = { it.id }) { TxnRow(it, false, onRowClick, onPickCategory = { sorting = it }) }
            }
        }
    }
    sorting?.let { r -> QuickCategoryDialog(r, onRecategorize, onNewCat) { sorting = null } }
    if (staleInfo && balance != null) ZDialog(stringResource(R.string.stale_balance_title), stringResource(R.string.stale_balance_body, prettyDate(Dates.fmtMs(balance.second))),
        stringResource(R.string.ok_word), { staleInfo = false }, null, { staleInfo = false })
}

/** On Spend before any event exists: what an event is, and a way to make one. "Not now" hides it for good. */
@Composable private fun EventsIntro(onNew: () -> Unit) {
    val ctx = androidx.compose.ui.platform.LocalContext.current
    val sp = remember { ctx.getSharedPreferences("zelu_hints", android.content.Context.MODE_PRIVATE) }
    var off by remember { mutableStateOf(sp.getBoolean("events_intro_off", false)) }
    if (off) return
    Spacer(Modifier.height(18.dp))
    Eyebrow(stringResource(R.string.events_title))
    Spacer(Modifier.height(6.dp))
    Row(Modifier.fillMaxWidth().zCard(zRound(20.dp)).padding(14.dp)) {
        Box(Modifier.size(34.dp).clip(androidx.compose.foundation.shape.CircleShape).background(ZColor.Tile), contentAlignment = Alignment.Center) {
            androidx.compose.material3.Icon(androidx.compose.material.icons.Icons.Rounded.Celebration, null, tint = RvGold, modifier = Modifier.size(18.dp))
        }
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f)) {
            Text(stringResource(R.string.events_intro_title), color = ZColor.Ink, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
            MutedText(stringResource(R.string.events_intro_sub), 12)
            Row(Modifier.padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("+ " + stringResource(R.string.new_event), color = RvOnPrimary, fontSize = 13.sp, fontWeight = FontWeight.SemiBold,
                    maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false).zFill(zRound(24.dp), RvPrimary).clickable { onNew() }.padding(horizontal = 16.dp, vertical = 15.dp))
                // "Not now" keeps its one line; with large text the button gives way instead.
                Text(stringResource(R.string.not_now), color = ZColor.Muted, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, softWrap = false,
                    modifier = Modifier.clip(zRound(10.dp)).clickable { sp.edit().putBoolean("events_intro_off", true).apply(); off = true }
                        .padding(horizontal = 12.dp, vertical = 8.dp))
            }
        }
    }
}

/** Menu > Events: every event with its total, newest first, and New event. */
@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable internal fun EventsListDialog(rows: List<Row>, onOpen: (String) -> Unit, onNew: () -> Unit, onDismiss: () -> Unit) {
    val byEvent = remember(rows, Events.byId) { rows.mapNotNull { r -> Events.of(r)?.let { it to r } }.groupBy({ it.first }, { it.second }) }
    var recent by remember { mutableStateOf(false) }
    var openGroups by remember { mutableStateOf(setOf<String>()) }
    fun spentOf(rs: List<Row>) = rs.filter { it.kind != Kind.IGNORE && !(it.kind == Kind.LENT && it.id.contains('#')) }.sumOf { if (it.direction == Dir.DEBIT) it.amount else -it.amount }.coerceAtLeast(0.0)
    val totals = remember(byEvent) { byEvent.mapValues { (_, rs) -> spentOf(rs) } }
    val all = totals.values.sum()
    // All events, from the revamp mock: a page with + New, the total, Biggest or Recent, and a row per event with its share.
    Dialog(onDismissRequest = onDismiss, properties = androidx.compose.ui.window.DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
        PageWindow()
        Column(Modifier.fillMaxSize().zPage().windowInsetsPadding(WindowInsets.systemBars).verticalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 8.dp)) {
            RvTopBar(stringResource(R.string.events_title), onDismiss, big = true) {
                Row(Modifier.heightIn(min = 48.dp).clip(zRound(24.dp)).clickable { onNew() }.padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                    Row(Modifier.rvCard(20.dp).padding(horizontal = 16.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                        DuoIcon(DIc.Plus, 14.dp, ZColor.Ink)
                        Spacer(Modifier.width(4.dp))
                        Text(stringResource(R.string.new_label), color = ZColor.Ink, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                    }
                }
            }
            Spacer(Modifier.height(8.dp))
            Column(Modifier.fillMaxWidth().rvCard(24.dp).padding(16.dp)) {
                // Total and the sort switch only when there is something to sort; at large text the switch drops below the total.
                if (byEvent.isNotEmpty()) androidx.compose.foundation.layout.FlowRow(verticalArrangement = Arrangement.spacedBy(8.dp), horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(end = 12.dp)) {
                        Text(money(all), fontFamily = ZStyle.num, color = ZColor.Ink, fontSize = 26.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, softWrap = false)
                        MutedText(plural(byEvent.size, "event", "events"), 13)
                    }
                    Row(Modifier.clip(zRound(20.dp)).background(ZColor.Tile).padding(4.dp)) {
                        listOf(false to R.string.biggest_word, true to R.string.recent_word).forEach { (k, l) ->
                            Box(Modifier.heightIn(min = 40.dp).then(if (recent == k) Modifier.rvCard(16.dp) else Modifier.clip(zRound(16.dp)))
                                .clickable { recent = k }.padding(horizontal = 12.dp), contentAlignment = Alignment.Center) {
                                Text(stringResource(l), color = if (recent == k) ZColor.Ink else ZColor.Muted, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                            }
                        }
                    }
                }
                if (byEvent.isEmpty()) {
                    Text("No events yet", color = ZColor.Ink, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                    Spacer(Modifier.height(4.dp))
                    MutedText("Make one for a trip or a wedding to group its payments into one total. They keep their categories.", 13)
                }
                val order = if (recent) byEvent.entries.sortedByDescending { e -> e.value.maxOf { it.date } } else byEvent.entries.sortedByDescending { totals[it.key] ?: 0.0 }
                // Related events fold under one line, as in the design: "Home – Interiors" and "Home – Balcony" sit under "Home · 2 events".
                val groups = order.groupBy { eventGroupOf(it.key) }
                // Each bar measures against the biggest event, which fills its bar.
                val biggest = totals.values.maxOrNull()?.coerceAtLeast(1.0) ?: 1.0
                groups.forEach { (g, members) ->
                    if (g != null && members.size >= 2) {
                        val gSpent = members.sumOf { totals[it.key] ?: 0.0 }
                        val (_, gTint) = eventLook(members.first().key)
                        val isOpen = g in openGroups
                        Box(Modifier.padding(vertical = 8.dp).fillMaxWidth().height(1.dp).background(ZColor.Line))
                        Row(Modifier.fillMaxWidth().heightIn(min = 56.dp).clip(zRound(12.dp)).clickable { openGroups = if (isOpen) openGroups - g else openGroups + g },
                            verticalAlignment = Alignment.CenterVertically) {
                            Box(Modifier.size(44.dp).clip(zRound(14.dp)).background(gTint.copy(alpha = 0.14f)), contentAlignment = Alignment.Center) { DuoIcon(eventPh(members.first().key), 22.dp, gTint) }
                            Spacer(Modifier.width(12.dp))
                            Column(Modifier.weight(1f)) {
                                Text(g, color = ZColor.Ink, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                MutedText(plural(members.size, "event", "events"), 12)
                            }
                            Spacer(Modifier.width(12.dp))
                            Text(money(gSpent), fontFamily = ZStyle.num, color = ZColor.Ink, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                            Spacer(Modifier.width(4.dp))
                            DuoIcon(if (isOpen) DIc.CaretUp else DIc.CaretDown, 16.dp, ZColor.Muted)
                        }
                    }
                    (if (g != null && members.size >= 2 && g !in openGroups) emptyList() else members).forEach { (name, rs) ->
                    val spent = totals[name] ?: 0.0
                    val (_, tint) = eventLook(name)
                    val inGroup = g != null && members.size >= 2
                    Box(Modifier.padding(vertical = 8.dp).fillMaxWidth().height(1.dp).background(ZColor.Line))
                    Row(Modifier.fillMaxWidth().heightIn(min = 56.dp).padding(start = if (inGroup) 16.dp else 0.dp).clip(zRound(12.dp)).clickable { onOpen(name) }, verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.size(44.dp).clip(zRound(14.dp)).background(tint.copy(alpha = 0.14f)), contentAlignment = Alignment.Center) { DuoIcon(eventPh(name), 24.dp, tint) }
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(name, color = ZColor.Ink, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                                Spacer(Modifier.width(8.dp))
                                Text(money(spent), fontFamily = ZStyle.num, color = ZColor.Ink, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, softWrap = false)
                            }
                            // Short months ("Feb – Dec 2026") on one line with the count; the percent sits beside it.
                            val span = rs.map { it.date }.let { ds -> val a = ds.min(); val b = ds.max()
                                val ma = MONTH_ABBR[a.substring(5, 7).toInt() - 1]; val mb = MONTH_ABBR[b.substring(5, 7).toInt() - 1]
                                if (a.take(7) == b.take(7)) "$mb ${b.take(4)}" else if (a.take(4) == b.take(4)) "$ma – $mb ${b.take(4)}" else "$ma ${a.take(4)} – $mb ${b.take(4)}" }
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(span + " · " + plural(rs.size, "payment", "payments"), color = ZColor.Muted, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                                if (all > 0) Text(Math.round(spent * 100 / all).let { if (it < 1 && spent > 0) "<1%" else "$it%" }, color = ZColor.Muted, fontSize = 13.sp)
                            }
                            Spacer(Modifier.height(6.dp))
                            // One full-width track for every row, so the same share is drawn the same length.
                            Box(Modifier.fillMaxWidth().height(4.dp).clip(zRound(2.dp)).background(ZColor.Tile)) {
                                Box(Modifier.fillMaxWidth((spent / biggest).toFloat().coerceIn(0.01f, 1f)).height(4.dp).clip(zRound(2.dp)).background(tint))
                            }
                        }
                    }
                    }
                }
            }
            Spacer(Modifier.height(24.dp))
        }
    }
}
@Composable internal fun NewEventDialog(rows: List<Row>, preset: List<Row>? = null, presetName: String = "", onDismiss: () -> Unit, onSave: (String, List<String>) -> Unit) {
    val from = Dates.shiftDays(Dates.today(), -60)
    val list = remember(rows, preset) { preset ?: rows.filter { it.direction == Dir.DEBIT && it.kind != Kind.IGNORE && it.kind != Kind.TRANSFER && it.date >= from }.newestFirst().take(150) }
    var name by remember { mutableStateOf(presetName) }
    // A guessed trip comes ticked; adding to an event you already have starts with nothing ticked.
    val adding = presetName.isNotBlank() && Events.names().any { it.first == presetName }
    val ticked = remember(list) { androidx.compose.runtime.mutableStateMapOf<String, Boolean>().apply { if (preset != null && !adding) preset.forEach { put(it.id, true) } } }
    // A page from the revamp mock: name, then tick the payments, one black Save.
    Dialog(onDismissRequest = onDismiss, properties = androidx.compose.ui.window.DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
        PageWindow()
        Column(Modifier.fillMaxSize().zPage().windowInsetsPadding(WindowInsets.systemBars).imePadding().padding(horizontal = 16.dp, vertical = 8.dp)) {
            RvTopBar(if (adding) "Add to $presetName" else stringResource(R.string.new_event), onDismiss)
            Spacer(Modifier.height(8.dp))
            // Same name box as Rename event, so both event dialogs look alike.
            androidx.compose.foundation.text.BasicTextField(
                value = name, onValueChange = { name = it.take(40) }, singleLine = true,
                textStyle = androidx.compose.ui.text.TextStyle(color = ZColor.Ink, fontSize = 15.sp),
                cursorBrush = androidx.compose.ui.graphics.SolidColor(ZColor.Ink),
                modifier = Modifier.fillMaxWidth().rvCard(16.dp).heightIn(min = 56.dp).padding(16.dp),
                // The hint sits behind the text in one box, so the field keeps its height at the first letter.
                decorationBox = { inner -> Box(contentAlignment = Alignment.CenterStart) { if (name.isEmpty()) Text(stringResource(R.string.new_event_hint), color = ZColor.Muted, fontSize = 15.sp, maxLines = 1); inner() } },
            )
            GroupWords { name = it }
            Spacer(Modifier.height(8.dp))
            if (list.isEmpty()) MutedText("No payments in the last 60 days to add yet. Payments you add later can join the event from their own page.", 13)
            else MutedText(stringResource(R.string.tick_event_payments), 12)
            if (list.isEmpty()) Spacer(Modifier.weight(1f))
            else Column(Modifier.weight(1f).padding(top = 8.dp).rvCard().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 4.dp)) {
                list.forEach { r ->
                    val on = ticked[r.id] == true
                    Row(Modifier.fillMaxWidth().clip(zRound(10.dp)).clickable { ticked[r.id] = !on }.heightIn(min = 56.dp).padding(vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically) {
                        PickBox(on)
                        Spacer(Modifier.width(10.dp))
                        Column(Modifier.weight(1f)) {
                            Text(niceName(r.counterparty?.takeIf { it.isNotBlank() } ?: catName(r.category)), color = ZColor.Ink, fontSize = 14.sp,
                                maxLines = 1, overflow = TextOverflow.Ellipsis)
                            MutedText(prettyDate(r.date) + " · " + catName(r.category), 11)
                        }
                        Text(money(r.amount), fontFamily = ZStyle.num, color = ZColor.Ink, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                    }
                }
            }
            Spacer(Modifier.height(10.dp))
            val ids = ticked.filterValues { it }.keys.toList()
            val ok = name.isNotBlank() && ids.isNotEmpty()
            // "Save event · 3 payments", never "Save (0)".
            RvPrimaryButton(if (ids.isEmpty()) "Save event" else "Save event · " + plural(ids.size, "payment", "payments"), ok) { onSave(name.trim(), ids.map { it.substringBefore('#') }.distinct()) }
            Spacer(Modifier.height(8.dp))
        }
    }
}

internal const val EVENT_GROUP_TIP = "Start with a group word, like Trip – Goa, to see all trips together."

/** Group words already in use ("Trip – ", "Home – "), for the event name box. */
internal fun eventGroupChips(): List<String> =
    Events.names().mapNotNull { (n, _) -> Regex("""^\s*(.+?)\s+[–—-]\s+.+$""").find(n)?.groupValues?.get(1)?.trim() }.distinct().take(4).map { "$it – " }

/** Ungrouped events that share a kind: ("Trip", [("Goa trip", "Trip – Goa"), …]), or null. */
internal fun groupOffer(names: List<String>): Pair<String, List<Pair<String, String>>>? {
    val kinds = listOf("Trip" to Regex("(?i)\\b(trip|tour|travel)\\b"), "Renovation" to Regex("(?i)\\b(renovation|interiors?)\\b"),
        "Wedding" to Regex("(?i)\\b(wedding|marriage)\\b"))
    val loose = names.filter { !Regex("""\s[–—-]\s""").containsMatchIn(it) }
    for ((word, re) in kinds) {
        val hits = loose.filter { re.containsMatchIn(it) }
        if (hits.size < 2) continue
        return word to hits.map { n ->
            val rest = re.replace(n, "").replace(Regex("^[\\s,–-]+|[\\s,–-]+$"), "").replace(Regex("\\s{2,}"), " ")
            n to (if (rest.isBlank()) n else "$word – ${rest.replaceFirstChar { it.uppercase() }}")
        }
    }
    return null
}

/** A payment in an event: tap ✕, or swipe it left, to take it out of the event (Undo follows). Hidden while picking. */
@Composable private fun RemovableRow(r: Row, onClick: (Row) -> Unit, onRemove: (Row) -> Unit) {
    if (Picking.active) { TxnRow(r, false, onClick); return }
    var dx by remember(r.id) { mutableStateOf(0f) }
    val limit = with(androidx.compose.ui.platform.LocalDensity.current) { 96.dp.toPx() }
    Box(Modifier.fillMaxWidth().clip(zRound(16.dp)).background(if (dx < -1f) ZColor.Warn else androidx.compose.ui.graphics.Color.Transparent)) {
        if (dx < -1f) Text("Remove", color = ZColor.Paper, fontSize = 14.sp, fontWeight = FontWeight.SemiBold,
            modifier = Modifier.align(Alignment.CenterEnd).padding(end = 16.dp))
        Row(Modifier.fillMaxWidth().offset { androidx.compose.ui.unit.IntOffset(dx.toInt(), 0) }.zPage()
            .pointerInput(r.id) {
                detectHorizontalDragGestures(onDragEnd = { if (dx < -limit) onRemove(r) else dx = 0f }, onDragCancel = { dx = 0f }) { _, d -> dx = (dx + d).coerceIn(-limit * 1.6f, 0f) }
            }, verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.weight(1f)) { TxnRow(r, false, onClick) }
            Box(Modifier.size(44.dp).clip(androidx.compose.foundation.shape.CircleShape).clickable(onClickLabel = "Remove from event") { onRemove(r) },
                contentAlignment = Alignment.Center) {
                androidx.compose.material3.Icon(androidx.compose.material.icons.Icons.Rounded.Close, "Remove ${niceName(r.counterparty ?: "")} from event",
                    tint = ZColor.Muted, modifier = Modifier.size(18.dp))
            }
        }
    }
}

/** Under an event's name box: the group words already in use as small chips ("Trip –"), then one line on how grouping works. */
@OptIn(ExperimentalLayoutApi::class)
@Composable internal fun GroupWords(onPick: (String) -> Unit) {
    val words = eventGroupChips()
    if (words.isNotEmpty()) FlowRow(Modifier.padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        words.forEach { w ->
            Text(w.trim(), color = ZColor.Ink, fontSize = 14.sp, fontWeight = FontWeight.Medium, maxLines = 1,
                modifier = Modifier.clip(zRound(16.dp)).border(1.dp, ZColor.Line, zRound(16.dp)).clickable { onPick(w) }
                    .heightIn(min = 36.dp).padding(horizontal = 14.dp, vertical = 8.dp))
        }
    }
    Spacer(Modifier.height(8.dp))
    MutedText(EVENT_GROUP_TIP, 12)
}


/**
 * The design's dark card on a category page: "Spent in December", the amount large, and against a limit a gold line,
 * where this month is heading and the daily amount that keeps it under. [month] is yyyy-MM.
 */
@Composable private fun CategoryHero(month: String, spent: Double, limit: Double, onSetLimit: () -> Unit) {
    val hero = if (ZTheme.dark) Color(0xFF262626) else Color(0xFF141414)
    val soft = Color.White.copy(alpha = 0.7f)
    val gold = Color(0xFFD4B06A)
    val live = month == Dates.todayMonth()
    Column(Modifier.fillMaxWidth().clip(zRound(24.dp)).background(hero).padding(20.dp)) {
        Text("Spent in " + Dates.monthLong(month).substringBefore(' '), color = soft, fontSize = 13.sp)
        FitText(money(spent), Color.White, 38.sp, fontWeight = FontWeight.Bold, style = androidx.compose.ui.text.TextStyle(fontFeatureSettings = "tnum"))
        if (limit > 0) {
            Text("of " + money(limit) + " limit", color = soft, fontSize = 13.sp)
            Spacer(Modifier.height(12.dp))
            Box(Modifier.fillMaxWidth().height(6.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.15f))) {
                Box(Modifier.fillMaxWidth((spent / limit).toFloat().coerceIn(0f, 1f)).fillMaxHeight().clip(CircleShape)
                    .background(if (spent > limit) Color(0xFFF07070) else gold))
            }
            if (live) {
                val day = MonthCycle.dayIndex(month, Dates.today()).coerceAtLeast(1)
                val len = MonthCycle.length(month)
                val heading = spent / day * len
                val left = len - day + 1
                val line = when {
                    spent > limit -> money(spent - limit) + " over the limit"
                    heading > limit * 1.02 -> "Heading for " + money(heading) + ". Slow down to " + money((limit - spent) / left) + " a day."
                    else -> "On track: about " + money((limit - spent) / left) + " a day is left to spend."
                }
                Text(line, color = soft, fontSize = 13.sp, modifier = Modifier.padding(top = 10.dp))
            }
        }
    }
}

/** The family an event belongs to, from its name: "Home – Interiors" and "Home: Balcony" are both "Home". Null when the name has no such part. */
internal fun eventGroupOf(name: String): String? {
    val m = Regex("""^(.{2,}?)\s*(?:[–—:]|\s-\s)\s*\S""").find(name) ?: return null
    return m.groupValues[1].trim().takeIf { it.isNotEmpty() }
}
