package com.koolicream.zelu
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Search
import androidx.compose.foundation.gestures.detectHorizontalDragGestures

import androidx.compose.material.icons.rounded.Edit
import androidx.compose.ui.window.Dialog
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.heightIn
import androidx.compose.material.icons.rounded.Celebration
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
    LaunchedEffect(months.size) { scroll.scrollTo(scroll.maxValue) }
    val plot = 112.dp
    val labelH = 24.dp
    // In the strip that fits the width there is no room for the amount over a bar; the card shows it big above.
    // The twelve-month strip is capped when a month is far above the rest (over 2.5 x a usual month), so the others are not squashed.
    val paidAll = values.filter { it > 0 }
    val capLimit = if (fit && paidAll.size > 2) PatternMath.median(paidAll) * 2.5 else Double.MAX_VALUE
    val normalMax = values.filter { it <= capLimit }.maxOrNull() ?: 0.0
    val capped = fit && normalMax > 0 && values.any { it > capLimit }
    val tagH = if (fit) (if (capped) 16.dp else 14.dp) else 24.dp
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
    val max = androidx.compose.animation.core.animateFloatAsState(ceilTarget.toFloat(), tween(if (scroll.isScrollInProgress) 160 else 420, easing = FastOutSlowInEasing), label = "scale").value.toDouble()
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
                    else if (v > 0) Text(shortAmt(v), color = if (cut) color else if (on) color else ZColor.Muted, fontSize = 9.sp,
                        fontWeight = if (cut || on) FontWeight.SemiBold else FontWeight.Medium, maxLines = 1, softWrap = false)
                }
                // The amount eases to a new value (another month's data); the scale above eases on its own as you scroll.
                val vShown by androidx.compose.animation.core.animateFloatAsState(v.toFloat(), tween(520, easing = FastOutSlowInEasing), label = "bar")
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
                    Text(MONTH_ABBR[m.substring(5, 7).toInt() - 1].let { if (fit && !on) it.take(1) else it }, color = if (on) ZColor.Ink else ZColor.Muted, fontSize = 11.sp,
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
            Text(stringResource(R.string.chart_scale, shortAmt(ceilTarget)), color = ZColor.Muted, fontSize = 11.sp, maxLines = 1)
        }
    }
    // The twelve-month strip says when it is capped.
    if (fit && capped) Text(stringResource(R.string.capped_at, shortAmt(ceilTarget)), color = ZColor.Muted, fontSize = 11.sp, maxLines = 1,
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
        Text(money(v), color = ZColor.Ink, fontSize = 28.sp, fontWeight = FontWeight.SemiBold)
        if (usual > 0 && v > 0 && paid.size > 1) {
            val d = Math.round((v - usual) / usual * 100).toInt()
            if (d != 0) Text("  " + (if (d > 0) "▲ " else "▼ ") + kotlin.math.abs(d) + "% " + stringResource(R.string.vs_usual),
                color = if (d > 0) ZColor.Warn else ZColor.Income, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(bottom = 5.dp))
        }
    }
    if (paid.size > 1) MutedText(stringResource(R.string.average_a_month, money(usual)), 12)
    }
}

@Composable private fun PageBar(title: String, subtitle: String, onBack: () -> Unit, trailing: @Composable () -> Unit = {}) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        TopIcon(stringResource(R.string.back), onClick = onBack) { Text("‹", color = ZColor.Ink, fontSize = 22.sp, modifier = Unspoken) }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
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

/** Everything about one payee: how often, how much, and the chart of every month, with the chosen month's payments below. */
@Composable internal fun PayeePage(
    name: String, history: List<Row>, others: List<String>,
    onBack: () -> Unit, onRowClick: (Row) -> Unit,
    onRecategorize: (String?, String, Kind, String) -> Unit, onNewCat: (((String) -> Unit)) -> Unit,
    onRename: (String) -> Unit,
    income: Boolean = false,
) {
    OfferForPicking(history)
    val months = remember(history) { Analytics.monthsUpTo(lastMonthOf(history), CHART_MONTHS) }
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
    val total = history.sumOf { it.amount }
    Box(Modifier.fillMaxSize().background(ZColor.Paper)) {
        LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(start = 18.dp, end = 18.dp, top = 46.dp, bottom = if (Picking.active) 150.dp else 40.dp)) {
            item {
                PageBar(niceName(name), primary + " · " + (if (income) stringResource(R.string.usually_on_day) + " " + usualDays(history) else history.size.toString() + " " + stringResource(if (history.size == 1) R.string.visit else R.string.visits)), onBack) {
                    Box {
                        TopIcon(stringResource(R.string.more), onClick = { menu = true }) { Text("⋯", color = ZColor.Ink, fontSize = 20.sp, modifier = Unspoken) }
                        DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                            if (withPayee != null && !income) DropdownMenuItem(text = { Text(stringResource(R.string.change_category)) },
                                onClick = { menu = false; editing = true; renaming = false })
                            DropdownMenuItem(text = { Text(stringResource(R.string.rename_or_merge)) }, onClick = { menu = false; renaming = true; editing = false })
                        }
                    }
                }
                // Money in keeps to the chart and its list; the usual day is in the line under the name.
                if (!income) Spacer(Modifier.height(14.dp))
                if (!income) Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FactCard(stringResource(R.string.visits_label), history.count { it.kind != Kind.REFUND }.toString(), Modifier.weight(1f))
                    // All-time total of what counts (switched-off payments left out); the chart already shows the usual month.
                    FactCard(stringResource(R.string.total_label), money(history.filter { it.kind != Kind.IGNORE }.sumOf { if (it.kind == Kind.REFUND) -it.amount else it.amount }), Modifier.weight(1f))
                    FactCard(stringResource(R.string.last_paid), prettyDate(history.maxOf { it.date }).replace(Regex(""" (\d{2})(\d{2})$"""), " '$2"), Modifier.weight(1f))
                }
                if (renaming) {
                    Spacer(Modifier.height(12.dp))
                    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(ZColor.Card).padding(14.dp)) {
                        MutedText(stringResource(R.string.rename_it_or_type_another), 12)
                        Spacer(Modifier.height(6.dp))
                        OutlinedTextField(value = newName, onValueChange = { newName = it }, singleLine = true, modifier = Modifier.fillMaxWidth())
                        if (others.isNotEmpty()) {
                            Spacer(Modifier.height(6.dp))
                            MutedText(stringResource(R.string.merge_into), 11)
                            Spacer(Modifier.height(4.dp))
                            ChipScroll { others.forEach { o -> Chip(o, false) { newName = o } } }
                        }
                        Spacer(Modifier.height(8.dp))
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                            Text(stringResource(R.string.cancel), color = ZColor.Muted, fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.clickable { renaming = false }.padding(10.dp))
                            Box(Modifier.clip(RoundedCornerShape(20.dp)).background(ZColor.Ink)
                                .clickable { if (newName.isNotBlank()) { renaming = false; onRename(newName) } }.padding(horizontal = 20.dp, vertical = 9.dp)) {
                                Text(stringResource(R.string.save_name), color = ZColor.Paper, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                            }
                        }
                    }
                }
                if (editing && withPayee != null) {
                    fun pick(kind: Kind, cat: String) { editing = false; onRecategorize(withPayee.counterparty, withPayee.id, kind, cat) }
                    Spacer(Modifier.height(12.dp))
                    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(ZColor.Card).padding(14.dp)) {
                        MutedText(stringResource(R.string.applies_to_every_payment_to, name), 12)
                        Spacer(Modifier.height(6.dp))
                        ChipScroll {
                            Classifier.CATEGORIES.keys.forEach { c -> CatTab(c, false) { pick(if (c == "Investment") Kind.INVEST else Kind.EXPENSE, c) } }
                            CustomCats.names.forEach { c -> CatTab(c, false) { pick(Kind.EXPENSE, c) } }
                            KindTab("new", stringResource(R.string.new_label), false) { onNewCat { c -> pick(Kind.EXPENSE, c) } }
                        }
                        Spacer(Modifier.height(6.dp))
                        ChipScroll {
                            KindTab("income", stringResource(R.string.money_in), false) { pick(Kind.INCOME, "Income") }
                            KindTab("lent", stringResource(R.string.lent), false) { pick(Kind.LENT, "Lent") }
                            KindTab("borrowed", stringResource(R.string.borrowed), false) { pick(Kind.BORROWED, "Borrowed") }
                            KindTab("ignore", stringResource(R.string.ignore), false) { pick(Kind.IGNORE, "Ignore") }
                        }
                    }
                }
                Spacer(Modifier.height(14.dp))
                Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(22.dp)).background(ZColor.Card).padding(start = 12.dp, end = 12.dp, top = 14.dp, bottom = 10.dp)) {
                    MonthHeadline(values, sel)
                    MonthChart(months, values, catColor(primary), sel, { sel = it })
                }
                Spacer(Modifier.height(14.dp))
                Eyebrow(monthName(months[sel]))
                Spacer(Modifier.height(4.dp))
                if (inMonth.isEmpty()) MutedText(stringResource(R.string.nothing_in_month, monthName(months[sel])))
            }
            items(inMonth, key = { it.id }) { r -> TxnRow(r, false, onRowClick) }
            // Every visit stays reachable, even ones older than the chart: the rest fold under one heading.
            if (rest.isNotEmpty()) {
                item {
                    Spacer(Modifier.height(10.dp))
                    FoldHeading(stringResource(R.string.other_months), rest.size, showRest) { showRest = !showRest }
                }
                if (showRest) items(rest, key = { "o" + it.id }) { r -> TxnRow(r, false, onRowClick) }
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
    onBack: () -> Unit, onRowClick: (Row) -> Unit, onDelete: ((String) -> Unit)? = null, allOpen: Boolean = false,
) {
    OfferForPicking(history)
    val months = remember(history) { Analytics.monthsUpTo(lastMonthOf(history), CHART_MONTHS) }
    // The chart counts what counts: a payment switched off is in the list below but not in the bars.
    val values = remember(history) { Analytics.monthlyTotals(history.filter { it.kind != Kind.IGNORE }, months) }
    var sel by remember(category) { mutableStateOf(openMonth(values)) }
    val inMonth = remember(history, sel) { SplitMarks.forDisplay(history.filter { it.date.startsWith(months[sel]) }).newestFirst() }
    val rest = remember(history, sel) { SplitMarks.forDisplay(history.filter { !it.date.startsWith(months[sel]) }).newestFirst() }
    var showRest by remember(category, allOpen) { mutableStateOf(allOpen) }
    Box(Modifier.fillMaxSize().background(ZColor.Paper)) {
        LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(start = 18.dp, end = 18.dp, top = 46.dp, bottom = if (Picking.active) 150.dp else 40.dp)) {
            item {
                PageBar(if (category in CustomCats.names) customLabel(category) else catName(category), monthName(months[sel]), onBack) {
                    Text(if (budget > 0) stringResource(R.string.budget_amount, money(budget)) else stringResource(R.string.set_budget_action),
                        color = ZColor.Accent, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, maxLines = 1,
                        modifier = Modifier.clip(RoundedCornerShape(20.dp)).border(1.5.dp, ZColor.Accent, RoundedCornerShape(20.dp))
                            .clickable { onSetBudget() }.padding(horizontal = 13.dp, vertical = 7.dp))
                }
                Spacer(Modifier.height(14.dp))
                Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(22.dp)).background(ZColor.Card).padding(start = 12.dp, end = 12.dp, top = 14.dp, bottom = 10.dp)) {
                    MonthHeadline(values, sel)
                    MonthChart(months, values, catColor(category), sel, { sel = it }, budget)
                }
                Spacer(Modifier.height(14.dp))
                Eyebrow(if (inMonth.isEmpty()) monthName(months[sel]) else stringResource(R.string.n_payments, inMonth.size))
                Spacer(Modifier.height(4.dp))
                if (inMonth.isEmpty()) MutedText(stringResource(R.string.nothing_in_month, monthName(months[sel])))
            }
            items(inMonth, key = { it.id }) { r -> TxnRow(r, false, onRowClick) }
            // The other months fold under one heading, so all of the category is here, not only the month on the chart.
            if (rest.isNotEmpty()) {
                item {
                    Spacer(Modifier.height(10.dp))
                    FoldHeading(stringResource(R.string.other_months), rest.size, showRest) { showRest = !showRest }
                }
                if (showRest) items(rest, key = { "o" + it.id }) { r -> TxnRow(r, false, onRowClick) }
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
    Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).border(1.5.dp, ZColor.Line, RoundedCornerShape(16.dp))
        .clickable { target = null; open = true }.padding(14.dp), contentAlignment = Alignment.Center) {
        Text(stringResource(R.string.delete_category), color = ZColor.Warn, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
    }
    if (open) Dialog(onDismissRequest = { open = false }) {
        Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(ZColor.Card).padding(18.dp)) {
            Text(stringResource(R.string.delete_category_q, customLabel(name)), color = ZColor.Ink, fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
            Spacer(Modifier.height(4.dp))
            val chosen = target
            if (chosen == null) {
                MutedText(stringResource(R.string.delete_category_pick, count), 13)
                Spacer(Modifier.height(8.dp))
                Column(Modifier.heightIn(max = 300.dp).verticalScroll(rememberScrollState())) {
                    (Classifier.CATEGORIES.keys.toList() + CustomCats.names).filter { it != name }.forEach { c ->
                        Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).clickable { target = c }.padding(horizontal = 8.dp, vertical = 10.dp),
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
                        modifier = Modifier.clip(RoundedCornerShape(10.dp)).clickable { target = null }.padding(10.dp))
                    Spacer(Modifier.width(6.dp))
                    Box(Modifier.clip(RoundedCornerShape(16.dp)).background(ZColor.Warn).clickable { open = false; onDelete(chosen) }
                        .padding(horizontal = 18.dp, vertical = 8.dp)) { Text(stringResource(R.string.delete_word), color = Color.White, fontWeight = FontWeight.SemiBold) }
                }
            }
        }
    }
}

/** One event (a wedding): what it cost, against its budget, by category, and every payment in it. */
@Composable internal fun EventPage(name: String, history: List<Row>, budget: Double, onSetBudget: (Double) -> Unit,
    onBack: () -> Unit, onRowClick: (Row) -> Unit, onRename: (String) -> Unit = {}, onDelete: () -> Unit = {}) {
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
    val span = remember(history) { history.map { it.date }.let { ds -> monthName(ds.min().take(7)).let { a -> monthName(ds.max().take(7)).let { b -> if (a == b) a else "$a – $b" } } } }
    var settingBudget by remember { mutableStateOf(false) }
    var renaming by remember { mutableStateOf(false) }
    var deleting by remember { mutableStateOf(false) }
    Box(Modifier.fillMaxSize().background(ZColor.Paper)) {
        LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(start = 18.dp, end = 18.dp, top = 46.dp, bottom = if (Picking.active) 150.dp else 40.dp)) {
            item {
                PageBar(name, span + " · " + plural(history.size, "payment", "payments"), onBack) {
                    Text(if (budget > 0) stringResource(R.string.budget_amount, money(budget)) else stringResource(R.string.set_budget_action),
                        color = ZColor.Accent, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, maxLines = 1,
                        modifier = Modifier.clip(RoundedCornerShape(20.dp)).border(1.5.dp, ZColor.Accent, RoundedCornerShape(20.dp))
                            .clickable { settingBudget = true }.padding(horizontal = 13.dp, vertical = 7.dp))
                }
                Spacer(Modifier.height(14.dp))
                Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(22.dp)).background(ZColor.Card).padding(16.dp)) {
                    // The whole name (the bar above may cut it), and the pencil to change it.
                    Row(Modifier.clip(RoundedCornerShape(10.dp)).clickable { renaming = true }.padding(vertical = 2.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text(name, color = ZColor.Ink, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f, fill = false))
                        Spacer(Modifier.width(6.dp))
                        androidx.compose.material3.Icon(androidx.compose.material.icons.Icons.Rounded.Edit, stringResource(R.string.rename_word),
                            tint = ZColor.Accent, modifier = Modifier.size(16.dp))
                    }
                    Spacer(Modifier.height(4.dp))
                    Text(money(spent), color = ZColor.Ink, fontSize = 30.sp, fontWeight = FontWeight.SemiBold)
                    if (lentOut > 0) MutedText(stringResource(R.string.event_your_share, money(spent + lentOut), money(lentOut)), 13)
                    if (budget > 0) {
                        MutedText(if (spent <= budget) stringResource(R.string.event_budget_left, money(budget), money(budget - spent))
                            else stringResource(R.string.event_budget_over, money(budget), money(spent - budget)), 13)
                        Spacer(Modifier.height(10.dp))
                        Box(Modifier.fillMaxWidth().height(8.dp).clip(RoundedCornerShape(4.dp)).background(ZColor.Tile)) {
                            Box(Modifier.fillMaxWidth((spent / budget).toFloat().coerceIn(0f, 1f)).height(8.dp).clip(RoundedCornerShape(4.dp))
                                .background(if (spent <= budget) ZColor.Accent else ZColor.Warn))
                        }
                    }
                }
                if (byCat.isNotEmpty()) {
                    Spacer(Modifier.height(12.dp))
                    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(22.dp)).background(ZColor.Card).padding(16.dp)) {
                        Eyebrow(stringResource(R.string.by_category))
                        Spacer(Modifier.height(8.dp))
                        Row(Modifier.fillMaxWidth().height(12.dp).clip(RoundedCornerShape(6.dp))) {
                            byCat.forEach { (c, v) -> Box(Modifier.weight(v.toFloat().coerceAtLeast(0.01f)).height(12.dp).background(catColor(c))) }
                        }
                        Spacer(Modifier.height(8.dp))
                        byCat.forEach { (c, v) ->
                            Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                                Box(Modifier.size(10.dp).clip(RoundedCornerShape(3.dp)).background(catColor(c)))
                                Spacer(Modifier.width(8.dp))
                                Text(if (c in CustomCats.names) customLabel(c) else c, color = ZColor.Ink, fontSize = 13.sp, modifier = Modifier.weight(1f))
                                Text(money(v), color = ZColor.Ink, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                            }
                        }
                    }
                }
                Spacer(Modifier.height(14.dp))
                Eyebrow(stringResource(R.string.payments_label))
                Spacer(Modifier.height(4.dp))
            }
            items(list, key = { it.id }) { r -> TxnRow(r, false, onRowClick) }
            item {
                Spacer(Modifier.height(18.dp))
                Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).border(1.5.dp, ZColor.Line, RoundedCornerShape(16.dp))
                    .clickable { deleting = true }.padding(14.dp), contentAlignment = Alignment.Center) {
                    Text(stringResource(R.string.delete_event), color = ZColor.Warn, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                }
            }
        }
    }
    if (settingBudget) BudgetBox(budget) { settingBudget = false; if (it != null) onSetBudget(it) }
    if (renaming) TextForAll(stringResource(R.string.rename_event), stringResource(R.string.new_event_hint), emptyList(),
        onDismiss = { renaming = false }, initial = name) { renaming = false; onRename(it) }
    if (deleting) androidx.compose.material3.AlertDialog(onDismissRequest = { deleting = false },
        title = { Text(stringResource(R.string.delete_event_q, name)) },
        text = { Text(stringResource(R.string.delete_event_sub)) },
        confirmButton = { androidx.compose.material3.TextButton(onClick = { deleting = false; onDelete() }) { Text(stringResource(R.string.delete_word), color = ZColor.Warn) } },
        dismissButton = { androidx.compose.material3.TextButton(onClick = { deleting = false }) { Text(stringResource(R.string.cancel)) } })
}

/** Your events on Spend, each with what it cost: one tap opens it. Nothing shows until you make one. */
@Composable internal fun EventsBlock(rows: List<Row>, shown: List<Row>, onNew: (() -> Unit)? = null, onOpen: (String) -> Unit) {
    // Only events with a payment in the period you chose (this month, a year, all time); each shows its whole cost.
    val inPeriod = remember(shown, Events.byId) { shown.mapNotNull { Events.of(it) }.toSet() }
    val byEvent = remember(rows, Events.byId, inPeriod) { rows.mapNotNull { r -> Events.of(r)?.takeIf { it in inPeriod }?.let { it to r } }.groupBy({ it.first }, { it.second }) }
    if (byEvent.isEmpty()) {
        // Before the first event: say what events are, once, with a way in.
        if (Events.byId.isEmpty() && onNew != null) EventsIntro(onNew)
        return
    }
    Spacer(Modifier.height(18.dp))
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.weight(1f)) { Eyebrow(stringResource(R.string.events_title)) }
        if (onNew != null) Text("+ " + stringResource(R.string.new_label), color = ZColor.Accent, fontSize = 13.sp, fontWeight = FontWeight.SemiBold,
            modifier = Modifier.clip(RoundedCornerShape(12.dp)).clickable { onNew() }.padding(horizontal = 10.dp, vertical = 4.dp))
    }
    Spacer(Modifier.height(6.dp))
    byEvent.entries.sortedByDescending { e -> e.value.maxOf { it.date } }.forEach { (name, rs) ->
        val spent = rs.filter { it.kind != Kind.IGNORE && !(it.kind == Kind.LENT && it.id.contains('#')) }.sumOf { if (it.direction == Dir.DEBIT) it.amount else -it.amount }.coerceAtLeast(0.0)
        Row(Modifier.fillMaxWidth().padding(vertical = 4.dp).clip(RoundedCornerShape(16.dp)).background(ZColor.Card).clickable { onOpen(name) }
            .padding(horizontal = 14.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(34.dp).clip(androidx.compose.foundation.shape.CircleShape).background(ZColor.Tile), contentAlignment = Alignment.Center) {
                androidx.compose.material3.Icon(androidx.compose.material.icons.Icons.Rounded.Celebration, null, tint = ZColor.Accent, modifier = Modifier.size(18.dp))
            }
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f)) {
                Text(name, color = ZColor.Ink, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, maxLines = 2, overflow = TextOverflow.Ellipsis)
                MutedText(plural(rs.size, "payment", "payments"), 12)
            }
            Text(money(spent), color = ZColor.Ink, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
            Text("  ›", color = ZColor.Accent, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
        }
    }
}

/** Type a budget in rupees; empty or 0 removes it. */
@Composable private fun BudgetBox(current: Double, onDone: (Double?) -> Unit) {
    var draft by remember { mutableStateOf(if (current > 0) current.toLong().toString() else "") }
    androidx.compose.ui.window.Dialog(onDismissRequest = { onDone(null) }) {
        Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(ZColor.Card).padding(18.dp)) {
            androidx.compose.foundation.text.BasicTextField(
                value = draft, onValueChange = { v -> draft = v.filter { it.isDigit() }.take(9) },
                textStyle = androidx.compose.ui.text.TextStyle(color = ZColor.Ink, fontSize = 18.sp),
                keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(keyboardType = androidx.compose.ui.text.input.KeyboardType.Number),
                cursorBrush = androidx.compose.ui.graphics.SolidColor(ZColor.Ink),
                modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(ZColor.Tile).padding(14.dp),
                decorationBox = { inner -> if (draft.isEmpty()) Text(stringResource(R.string.event_budget_hint), color = ZColor.Muted, fontSize = 18.sp); inner() },
            )
            Row(Modifier.fillMaxWidth().padding(top = 10.dp), horizontalArrangement = Arrangement.End, verticalAlignment = Alignment.CenterVertically) {
                Text(stringResource(R.string.cancel), color = ZColor.Muted, fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.clip(RoundedCornerShape(10.dp)).clickable { onDone(null) }.padding(10.dp))
                Spacer(Modifier.width(6.dp))
                Box(Modifier.clip(RoundedCornerShape(16.dp)).background(ZColor.Ink).clickable { onDone(draft.toDoubleOrNull() ?: 0.0) }
                    .padding(horizontal = 18.dp, vertical = 8.dp)) { Text(stringResource(R.string.save), color = ZColor.Paper, fontWeight = FontWeight.SemiBold) }
            }
        }
    }
}

@Composable private fun FactCard(label: String, value: String, modifier: Modifier) {
    Column(modifier.clip(RoundedCornerShape(14.dp)).background(ZColor.Card).padding(horizontal = 11.dp, vertical = 9.dp)) {
        Text(label, color = ZColor.Muted, fontSize = 11.sp, maxLines = 1)
        // Long values ("₹10,00,000") step down a size so the three cards show them whole.
        Text(value, color = ZColor.Ink, fontSize = when { value.length > 11 -> 12.sp; value.length > 9 -> 13.sp; else -> 15.sp },
            fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

/** The one-tap category choice for a payment nothing could sort: the same choices as on a payee's page. */
@Composable internal fun QuickCategoryDialog(r: Row, onRecategorize: (String?, String, Kind, String) -> Unit, onNewCat: (((String) -> Unit)) -> Unit, onDismiss: () -> Unit) {
    fun pick(kind: Kind, cat: String) { onDismiss(); onRecategorize(r.counterparty, r.id, kind, cat) }
    androidx.compose.material3.AlertDialog(onDismissRequest = onDismiss, containerColor = ZColor.Card,
        title = { Text(rowTitle(r) + " · " + money(r.amount), color = ZColor.Ink, fontWeight = FontWeight.SemiBold, fontSize = 17.sp, maxLines = 2, overflow = TextOverflow.Ellipsis) },
        text = { Column(Modifier.verticalScroll(rememberScrollState())) {
            ChipScroll {
                Classifier.CATEGORIES.keys.forEach { c -> CatTab(c, false) { pick(if (c == "Investment") Kind.INVEST else Kind.EXPENSE, c) } }
                CustomCats.names.forEach { c -> CatTab(c, false) { pick(Kind.EXPENSE, c) } }
                KindTab("new", stringResource(R.string.new_label), false) { onDismiss(); onNewCat { c -> onRecategorize(r.counterparty, r.id, Kind.EXPENSE, c) } }
            }
        } },
        confirmButton = { androidx.compose.material3.TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel), color = ZColor.Muted) } })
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
    Box(Modifier.fillMaxSize().background(ZColor.Paper)) {
        LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(start = 18.dp, end = 18.dp, top = 46.dp, bottom = if (Picking.active) 150.dp else 40.dp)) {
            item {
                PageBar(account, if (f == 0 && q.isBlank()) plural(mine.size, "payment", "payments")
                    else stringResource(R.string.n_matching, shown.size, money(shown.sumOf { it.amount })), onBack)
                Spacer(Modifier.height(14.dp))
                AccountCard(account, balance, moneyOut, Modifier.fillMaxWidth())
                // The bank's last balance message is a while back: say so, and what that means for the figure above.
                val ageDays = balance?.takeIf { it.second > 0 }?.let { ((System.currentTimeMillis() - it.second) / 86_400_000L).toInt() }
                if (balance != null && ageDays != null && ageDays >= 14) {
                    Spacer(Modifier.height(8.dp))
                    Text("●  " + stringResource(R.string.stale_balance, ageDays, staleDate(balance.second)), color = ZColor.Warn, fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.clip(RoundedCornerShape(12.dp)).background(ZColor.WarnSoft).clickable { staleInfo = true }.padding(horizontal = 10.dp, vertical = 6.dp))
                }
                if (allPoints.size >= 2) {
                    Spacer(Modifier.height(12.dp))
                    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(ZColor.Card).padding(14.dp)) {
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                            Box(Modifier.weight(1f)) { Eyebrow(stringResource(listOf(R.string.balance_3_months, R.string.balance_6_months, R.string.balance_1_year)[span])) }
                            listOf("3M", "6M", "1Y").forEachIndexed { i, l ->
                                val on = span == i
                                Text(l, color = if (on) ZColor.AccentInk else ZColor.Muted, fontSize = 11.sp, fontWeight = FontWeight.SemiBold,
                                    modifier = Modifier.padding(start = 4.dp).clip(RoundedCornerShape(12.dp)).background(if (on) ZColor.Accent else ZColor.Tile)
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
                        Column(Modifier.weight(1f).clip(RoundedCornerShape(14.dp)).background(ZColor.Card)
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
                            modifier = Modifier.clip(RoundedCornerShape(14.dp)).background(if (on) ZColor.Accent else ZColor.Tile)
                                .clickable { filter = i }.padding(horizontal = 12.dp, vertical = 6.dp))
                    }
                    // Only while something is waiting to be sorted.
                    if (unsortedCount > 0) {
                        val on = f == 3
                        Text(stringResource(R.string.acct_uncategorised, unsortedCount), color = if (on) ZColor.AccentInk else ZColor.Warn, fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.clip(RoundedCornerShape(14.dp)).background(if (on) ZColor.Accent else ZColor.WarnSoft)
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
    if (staleInfo && balance != null) androidx.compose.material3.AlertDialog(onDismissRequest = { staleInfo = false }, containerColor = ZColor.Card,
        title = { Text(stringResource(R.string.stale_balance_title), color = ZColor.Ink, fontWeight = FontWeight.SemiBold, fontSize = 17.sp) },
        text = { Text(stringResource(R.string.stale_balance_body, prettyDate(Dates.fmtMs(balance.second))), color = ZColor.Ink, fontSize = 14.sp, lineHeight = 20.sp) },
        confirmButton = { androidx.compose.material3.TextButton(onClick = { staleInfo = false }) { Text(stringResource(R.string.ok_word), color = ZColor.Accent, fontWeight = FontWeight.SemiBold) } })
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
    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(ZColor.Card).padding(14.dp)) {
        Box(Modifier.size(34.dp).clip(androidx.compose.foundation.shape.CircleShape).background(ZColor.Tile), contentAlignment = Alignment.Center) {
            androidx.compose.material3.Icon(androidx.compose.material.icons.Icons.Rounded.Celebration, null, tint = ZColor.Accent, modifier = Modifier.size(18.dp))
        }
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f)) {
            Text(stringResource(R.string.events_intro_title), color = ZColor.Ink, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
            MutedText(stringResource(R.string.events_intro_sub), 12)
            Row(Modifier.padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("+ " + stringResource(R.string.new_event), color = ZColor.AccentInk, fontSize = 13.sp, fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.clip(RoundedCornerShape(16.dp)).background(ZColor.Accent).clickable { onNew() }.padding(horizontal = 14.dp, vertical = 8.dp))
                Text(stringResource(R.string.not_now), color = ZColor.Muted, fontSize = 13.sp, fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.clip(RoundedCornerShape(10.dp)).clickable { sp.edit().putBoolean("events_intro_off", true).apply(); off = true }
                        .padding(horizontal = 12.dp, vertical = 8.dp))
            }
        }
    }
}

/** Menu > Events: every event with its total, newest first, and New event. */
@Composable internal fun EventsListDialog(rows: List<Row>, onOpen: (String) -> Unit, onNew: () -> Unit, onDismiss: () -> Unit) {
    val byEvent = remember(rows, Events.byId) { rows.mapNotNull { r -> Events.of(r)?.let { it to r } }.groupBy({ it.first }, { it.second }) }
    Dialog(onDismissRequest = onDismiss) {
        Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(ZColor.Card).padding(20.dp).heightIn(max = 600.dp)) {
            Text(stringResource(R.string.events_title), color = ZColor.Ink, fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
            MutedText(stringResource(R.string.events_intro_sub), 12)
            Spacer(Modifier.height(10.dp))
            Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState())) {
                byEvent.entries.sortedByDescending { e -> e.value.maxOf { it.date } }.forEach { (name, rs) ->
                    val spent = rs.filter { it.kind != Kind.IGNORE && !(it.kind == Kind.LENT && it.id.contains('#')) }.sumOf { if (it.direction == Dir.DEBIT) it.amount else -it.amount }.coerceAtLeast(0.0)
                    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).clickable { onOpen(name) }.padding(vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(name, color = ZColor.Ink, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            MutedText(plural(rs.size, "payment", "payments"), 12)
                        }
                        Text(money(spent), color = ZColor.Ink, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                    }
                }
            }
            Spacer(Modifier.height(10.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End, verticalAlignment = Alignment.CenterVertically) {
                Text(stringResource(R.string.close), color = ZColor.Muted, fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.clip(RoundedCornerShape(10.dp)).clickable { onDismiss() }.padding(10.dp))
                Spacer(Modifier.width(6.dp))
                Text("+ " + stringResource(R.string.new_event), color = ZColor.AccentInk, fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.clip(RoundedCornerShape(20.dp)).background(ZColor.Accent).clickable { onNew() }.padding(horizontal = 18.dp, vertical = 10.dp))
            }
        }
    }
}

/** Name an event and tick its payments from the last 60 days (or the ones offered). */
@Composable internal fun NewEventDialog(rows: List<Row>, preset: List<Row>? = null, presetName: String = "", onDismiss: () -> Unit, onSave: (String, List<String>) -> Unit) {
    val from = Dates.shiftDays(Dates.today(), -60)
    val list = remember(rows, preset) { preset ?: rows.filter { it.direction == Dir.DEBIT && it.kind != Kind.IGNORE && it.kind != Kind.TRANSFER && it.date >= from }.newestFirst().take(150) }
    var name by remember { mutableStateOf(presetName) }
    val ticked = remember(list) { androidx.compose.runtime.mutableStateMapOf<String, Boolean>().apply { if (preset != null) preset.forEach { put(it.id, true) } } }
    Dialog(onDismissRequest = onDismiss) {
        Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(ZColor.Card).padding(20.dp).heightIn(max = 640.dp)) {
            Text(stringResource(R.string.new_event), color = ZColor.Ink, fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
            Spacer(Modifier.height(8.dp))
            OutlinedTextField(value = name, onValueChange = { name = it.take(40) }, singleLine = true,
                placeholder = { Text(stringResource(R.string.new_event_hint)) }, modifier = Modifier.fillMaxWidth())
            Spacer(Modifier.height(8.dp))
            MutedText(stringResource(R.string.tick_event_payments), 12)
            Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState())) {
                list.forEach { r ->
                    val on = ticked[r.id] == true
                    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).clickable { ticked[r.id] = !on }.padding(vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically) {
                        PickBox(on)
                        Spacer(Modifier.width(10.dp))
                        Column(Modifier.weight(1f)) {
                            Text(niceName(r.counterparty?.takeIf { it.isNotBlank() } ?: catName(r.category)), color = ZColor.Ink, fontSize = 14.sp,
                                maxLines = 1, overflow = TextOverflow.Ellipsis)
                            MutedText(prettyDate(r.date) + " · " + catName(r.category), 11)
                        }
                        Text(money(r.amount), color = ZColor.Ink, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                    }
                }
            }
            Spacer(Modifier.height(10.dp))
            val ids = ticked.filterValues { it }.keys.toList()
            val ok = name.isNotBlank() && ids.isNotEmpty()
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End, verticalAlignment = Alignment.CenterVertically) {
                Text(stringResource(R.string.cancel), color = ZColor.Muted, fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.clip(RoundedCornerShape(10.dp)).clickable { onDismiss() }.padding(10.dp))
                Spacer(Modifier.width(6.dp))
                Text(stringResource(R.string.save_event_n, ids.size), color = if (ok) ZColor.AccentInk else ZColor.Muted, fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.clip(RoundedCornerShape(20.dp)).background(if (ok) ZColor.Accent else ZColor.Tile)
                        .clickable(enabled = ok) { onSave(name.trim(), ids.map { it.substringBefore('#') }.distinct()) }.padding(horizontal = 18.dp, vertical = 10.dp))
            }
        }
    }
}
