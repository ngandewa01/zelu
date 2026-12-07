package com.koolicream.zelu

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

// The top of Spend: what the month cost, how that sits against a usual month, and twelve months as bars. Tapping a bar
// switches the whole page to that month, so there is no separate Trends page.
@Composable internal fun MonthCard(spendRows: List<Row>, month: String, total: Double, budget: Double, onPickMonth: (String) -> Unit,
    fixedPayees: List<String> = emptyList(), onSetBudget: (Double) -> Unit = {}) {
    val months = remember(month) { Analytics.monthsUpTo(Dates.todayMonth(), 12) }
    val values = remember(spendRows, months) { Analytics.monthlyTotals(spendRows, months) }
    val sel = months.indexOf(month)
    val others = values.filterIndexed { i, v -> i != sel && v > 0 }
    val usual = PatternMath.median(others)
    val live = month == Dates.todayMonth()
    // Fixed costs you can't change this month (rent, EMI, insurance, items in your fixed plan) are shown apart, so the
    // number up top is the everyday spending you can still do something about.
    fun isFixed(r: Row) = r.category in FIXED_CATS || fixedPayees.any { p -> p.isNotBlank() && (r.counterparty ?: "").contains(p, ignoreCase = true) }
    fun signed(r: Row) = if (Analytics.isPairedRefund(r)) -r.amount else r.amount
    val (mFrom, mTo) = MonthCycle.range(month)
    val inMonth = spendRows.filter { it.date in mFrom..mTo }
    val fixedAmt = remember(spendRows, month, fixedPayees) { inMonth.filter { isFixed(it) }.sumOf { signed(it) } }
    val split = false   // everyday/fixed split taken out at your request; the card shows everything spent
    val headline = if (split) (total - fixedAmt).coerceAtLeast(0.0) else total
    Column(Modifier.fillMaxWidth().padding(top = 12.dp).clip(RoundedCornerShape(22.dp)).background(ZColor.Card)
        .padding(start = 14.dp, end = 14.dp, top = 16.dp, bottom = 10.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.weight(1f)) { Eyebrow(if (split) stringResource(R.string.month_everyday, Dates.monthLong(month)) else stringResource(R.string.month_spent, Dates.monthLong(month))) }
            // While the month runs, against the same days of last month ("vs 1–8 Oct"); a finished month, against a usual one.
            // With fixed costs (rent, EMI, insurance) in the month, both sides are everyday spending only.
            val against = if (live) remember(spendRows, month, fixedPayees) {
                val prev = Dates.shiftMonth(month, -1); val cut = MonthCycle.dayIndex(month, Dates.today())
                val (pFrom, pTo) = MonthCycle.range(prev)
                spendRows.filter { it.date in pFrom..pTo && MonthCycle.dayIndex(prev, it.date) <= cut && (!split || !isFixed(it)) }
                    .sumOf { signed(it) }
            } else usual
            if (against > 0 && headline > 0) {
                val d = Math.round((headline - against) / against * 100).toInt()
                if (d != 0) Box(Modifier.clip(RoundedCornerShape(10.dp)).background(if (d > 0) ZColor.WarnSoft else ZColor.IncomeSoft)
                    .padding(horizontal = 9.dp, vertical = 4.dp)) {
                    Text((if (d > 0) "▲ " else "▼ ") + kotlin.math.abs(d) + "% " + (if (live) "vs " + sameDaysLabel(month) else stringResource(R.string.vs_usual)),
                        color = if (d > 0) ZColor.Warn else ZColor.Income, fontSize = 12.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                }
            }
        }
        Spacer(Modifier.height(10.dp))
        WeekBars(inMonth, month, budget)
    }
}

// The month card's chart: spend per week of the chosen month, each bar labelled Week 1, 2, 3... of that month.
// Weeks are split by the day of the month (1-7, 8-14, 15-21, 22-28, then the rest). A week still to come is grey and empty.
@Composable internal fun WeekBars(monthRows: List<Row>, month: String, budget: Double) {
    val dim = MonthCycle.length(month)
    val weeks = (1..dim step 7).map { s -> s to minOf(s + 6, dim) }
    val amounts = weeks.map { (s, e) ->
        monthRows.filter { MonthCycle.dayIndex(month, it.date) in s..e }
            .sumOf { if (it.kind == Kind.REFUND) -it.amount else it.amount }.coerceAtLeast(0.0)
    }
    val live = month == Dates.todayMonth()
    val today = MonthCycle.dayIndex(month, Dates.today())
    val plot = 110.dp
    val max = maxOf(amounts.maxOrNull() ?: 0.0, budget, 1.0)
    Row(Modifier.fillMaxWidth().padding(top = 6.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.Bottom) {
        weeks.forEachIndexed { i, (s, e) ->
            val v = amounts[i]
            val future = live && s > today
            Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                Box(Modifier.height(16.dp), contentAlignment = Alignment.BottomCenter) {
                    if (v > 0) Text(shortAmt(v), color = ZColor.Muted, fontSize = 10.sp, fontWeight = FontWeight.Medium, maxLines = 1, softWrap = false)
                }
                Box(Modifier.fillMaxWidth(0.72f).height(plot * (v / max).toFloat().coerceAtLeast(0f) + if (future) 0.dp else 4.dp)
                    .clip(RoundedCornerShape(topStart = 8.dp, topEnd = 8.dp, bottomStart = 4.dp, bottomEnd = 4.dp))
                    .background(if (future) ZColor.Line else ZColor.Accent))
                Spacer(Modifier.height(6.dp))
                Text("Week ${i + 1}", color = if (future) ZColor.Muted else ZColor.Ink, fontSize = 11.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
            }
        }
    }
}

// The top card for the last 7 days: one bar per day, Monday to Sunday order, each with its amount above it. Today is the last bar.
@Composable internal fun DayBars(spendRows: List<Row>, from: String, today: String) {
    val days = remember(from, today) { (0..6).map { Dates.shiftDays(from, it) } }
    val amounts = remember(spendRows, days) {
        days.map { d -> spendRows.filter { it.date == d }.sumOf { if (it.kind == Kind.REFUND) -it.amount else it.amount }.coerceAtLeast(0.0) }
    }
    val names = listOf(R.string.d_mon, R.string.d_tue, R.string.d_wed, R.string.d_thu, R.string.d_fri, R.string.d_sat, R.string.d_sun)
    val plot = 110.dp
    val max = maxOf(amounts.maxOrNull() ?: 0.0, 1.0)
    Column(Modifier.fillMaxWidth().padding(top = 12.dp).clip(RoundedCornerShape(22.dp)).background(ZColor.Card)
        .padding(start = 14.dp, end = 14.dp, top = 16.dp, bottom = 10.dp)) {
        Eyebrow(stringResource(R.string.last_7_days_by_day))
        Spacer(Modifier.height(10.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.Bottom) {
            days.forEachIndexed { i, d ->
                val v = amounts[i]
                val isToday = d == today
                // Monday is 0: Calendar's Sunday is 1, so Sunday maps to 6.
                val dow = Dates.parse(d).get(java.util.Calendar.DAY_OF_WEEK)
                Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                    Box(Modifier.height(16.dp), contentAlignment = Alignment.BottomCenter) {
                        if (v > 0) Text(shortAmt(v), color = if (isToday) ZColor.Accent else ZColor.Muted, fontSize = 10.sp,
                            fontWeight = if (isToday) FontWeight.ExtraBold else FontWeight.Medium, maxLines = 1, softWrap = false)
                    }
                    Box(Modifier.fillMaxWidth(0.72f).height(plot * (v / max).toFloat().coerceAtLeast(0f) + if (v > 0) 4.dp else 2.dp)
                        .clip(RoundedCornerShape(topStart = 8.dp, topEnd = 8.dp, bottomStart = 4.dp, bottomEnd = 4.dp))
                        .background(if (isToday) ZColor.Accent else if (v > 0) ZColor.Accent.copy(alpha = 0.45f) else ZColor.Line))
                    Spacer(Modifier.height(6.dp))
                    Text(stringResource(names[(dow + 5) % 7]), color = if (isToday) ZColor.Ink else ZColor.Muted, fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold, maxLines = 1)
                }
            }
        }
    }
}

// The top of Spend for the longer views: one bar per month (last 3 or 6 months, this year) or per year (all time), with
// the total, a usual month (or year) and its dotted line. Tapping a bar opens that month, or that year.
@Composable internal fun PeriodCard(spendRows: List<Row>, period: String, total: Double, onPickMonth: (String) -> Unit, onPickYear: (String) -> Unit) {
    val nowM = Dates.todayMonth(); val nowY = nowM.take(4)
    val byYear = period == "all"
    val keys = remember(spendRows, period) { when (period) {
        "3m" -> Analytics.monthsUpTo(nowM, 3)
        "6m" -> Analytics.monthsUpTo(nowM, 6)
        "year" -> (1..12).map { "$nowY-%02d".format(it) }
        else -> {
            val first = (spendRows.minOfOrNull { it.date.take(4) } ?: nowY).toIntOrNull() ?: nowY.toInt()
            (first..nowY.toInt()).map { it.toString() }
        }
    } }
    val values = remember(spendRows, keys) {
        if (byYear) keys.map { y -> spendRows.filter { it.date.startsWith(y) }.sumOf { if (it.kind == Kind.REFUND) -it.amount else it.amount }.coerceAtLeast(0.0) }
        else Analytics.monthlyTotals(spendRows, keys)
    }
    // The average counts the months (or years) so far, not the ones still to come.
    val counted = keys.indices.filter { keys[it] <= (if (byYear) nowY else nowM) }
    val avg = if (counted.isEmpty()) 0.0 else counted.sumOf { values[it] } / counted.size
    val sel = keys.indexOf(if (byYear) nowY else nowM)
    val head = when (period) {
        "3m", "6m" -> MONTH_ABBR[keys.first().substring(5, 7).toInt() - 1] + " – " + MONTH_ABBR[keys.last().substring(5, 7).toInt() - 1]
        "year" -> nowY
        else -> stringResource(R.string.all_time_label)
    }
    Column(Modifier.fillMaxWidth().padding(top = 12.dp).clip(RoundedCornerShape(22.dp)).background(ZColor.Card)
        .padding(start = 14.dp, end = 14.dp, top = 16.dp, bottom = 10.dp)) {
        Eyebrow(stringResource(R.string.spent_range, head))
        Text(money(total), color = ZColor.Ink, fontSize = 34.sp, fontWeight = FontWeight.Bold)
        if (avg > 0) MutedText(stringResource(if (byYear) R.string.about_a_year else R.string.about_a_month, money(avg)), 13)
        Spacer(Modifier.height(10.dp))
        val max = (values.maxOrNull() ?: 0.0).coerceAtLeast(1.0)
        val plot = 112.dp; val tagH = 18.dp; val labelH = 22.dp
        val color = ZColor.Accent
        Row(Modifier.fillMaxWidth().height(tagH + plot + 4.dp + labelH).drawBehind {
            if (avg > 0) {
                val y = size.height - labelH.toPx() - 4.dp.toPx() - (avg / max).toFloat() * plot.toPx()
                drawLine(color.copy(alpha = 0.9f), Offset(0f, y), Offset(size.width, y), strokeWidth = 1.5.dp.toPx(),
                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(3f, 5f)))
            }
        }, horizontalArrangement = Arrangement.spacedBy(if (keys.size > 6) 4.dp else 8.dp)) {
            keys.forEachIndexed { i, k ->
                val v = values[i]; val on = i == sel
                Column(Modifier.weight(1f).fillMaxHeight().clickable { if (byYear) onPickYear(k) else onPickMonth(k) },
                    horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Bottom) {
                    Box(Modifier.height(tagH), contentAlignment = Alignment.BottomCenter) {
                        // Every bar shows its amount; with 12 bars the text is smaller so it fits.
                        if (v > 0) Text(shortAmt(v), color = if (on) color else ZColor.Muted, fontSize = if (keys.size > 6) 9.sp else 10.sp,
                            fontWeight = if (on) FontWeight.ExtraBold else FontWeight.Medium, maxLines = 1, softWrap = false)
                    }
                    val h = if (v > 0) (plot * (v / max).toFloat()).coerceAtLeast(6.dp) else 5.dp
                    Box(Modifier.fillMaxWidth(if (keys.size > 6) 0.8f else 0.7f).height(h)
                        .clip(RoundedCornerShape(topStart = 8.dp, topEnd = 8.dp, bottomStart = 4.dp, bottomEnd = 4.dp))
                        .background(if (v > 0) color.copy(alpha = if (on) 1f else 0.38f) else ZColor.Line))
                    Spacer(Modifier.height(4.dp))
                    Box(Modifier.height(labelH), contentAlignment = Alignment.Center) {
                        val label = if (byYear) k else MONTH_ABBR[k.substring(5, 7).toInt() - 1].let { if (keys.size > 6) it.take(1) else it }
                        Text(label, color = if (on) ZColor.Ink else ZColor.Muted, fontSize = 11.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
                    }
                }
            }
        }
        if (avg > 0) Row(Modifier.padding(top = 4.dp)) {
            LegendLine(floatArrayOf(3f, 5f), color, stringResource(R.string.legend_average, shortAmt(avg)))
        }
    }
}

private val FIXED_CATS = setOf("EMI", "Rent", "Insurance")

// One pattern: a short headline for its small card, and bars that each list their own payments.
internal class Pattern(val title: String, val short: String, val head: String, val sub: String, val labels: List<String>, val values: List<Double>,
                       val top: Int, val rowsFor: (Int) -> List<Row>)

/** The payments of the pattern bar being looked at ("Weekday · Sat"): the calendar rings the days they fall on. */
internal data class PatternMark(val label: String, val dates: Set<String>)

// Three small cards in a row; tapping one opens its chart below, and tapping a bar there lists just those payments.
@Composable internal fun PatternsBlock(patterns: List<Pattern>, onRowClick: (Row) -> Unit, open: Int?, pick: Int?, onOpen: (Int?) -> Unit, onPick: (Int?) -> Unit,
                                         last4: Boolean? = null, onLast4: (Boolean) -> Unit = {}) {
    if (patterns.isEmpty() && last4 == null) return
    Spacer(Modifier.height(16.dp))
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.weight(1f)) { Eyebrow(stringResource(R.string.patterns_title)) }
        // The two windows, side by side: Last 4 weeks | This month (only for a month view).
        if (last4 != null) Row(Modifier.clip(RoundedCornerShape(12.dp)).background(ZColor.Tile).padding(2.dp)) {
            listOf(true to R.string.patterns_last4, false to R.string.patterns_this_month).forEach { (v, label) ->
                val on = last4 == v
                Text(stringResource(label), color = if (on) ZColor.Ink else ZColor.Muted, fontSize = 11.5.sp, fontWeight = FontWeight.Bold,
                    modifier = Modifier.clip(RoundedCornerShape(10.dp)).background(if (on) ZColor.Card else ZColor.Tile)
                        .clickable { if (!on) { onLast4(v); onOpen(null); onPick(null) } }.padding(horizontal = 9.dp, vertical = 5.dp))
            }
        }
    }
    Spacer(Modifier.height(8.dp))
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        patterns.forEachIndexed { i, p ->
            val on = open == i
            Column(Modifier.weight(1f).clip(RoundedCornerShape(18.dp)).background(ZColor.Card)
                .border(if (on) 1.5.dp else 1.dp, if (on) ZColor.Accent else ZColor.Line, RoundedCornerShape(18.dp))
                .clickable { if (on) onOpen(null) else { onOpen(i); onPick(null) } }.padding(10.dp)) {
                Text(p.short.uppercase(), color = ZColor.Muted, fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 0.6.sp, maxLines = 1,
                    overflow = TextOverflow.Ellipsis)
                Spacer(Modifier.height(3.dp))
                Text(p.head, color = ZColor.Ink, fontSize = 14.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(p.sub, color = ZColor.Muted, fontSize = 11.sp, maxLines = 2, lineHeight = 13.sp)
                Spacer(Modifier.height(6.dp))
                MiniBars(p.values, p.top, 26)
                // Each bar named underneath (M T W…, or the part of the day), so the little chart reads on its own.
                Row(Modifier.fillMaxWidth().padding(top = 2.dp), horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                    p.labels.forEachIndexed { li, l -> Text(l.take(1), color = if (li == p.top) ZColor.Accent else ZColor.Muted, fontSize = 8.sp, fontWeight = if (li == p.top) FontWeight.ExtraBold else FontWeight.Normal, textAlign = androidx.compose.ui.text.style.TextAlign.Center, modifier = Modifier.weight(1f)) }
                }
            }
        }
    }
    val o = open ?: return
    val p = patterns.getOrNull(o) ?: return
    val chosen = pick ?: p.top
    Spacer(Modifier.height(10.dp))
    Panel {
        Eyebrow(p.title)
        Spacer(Modifier.height(10.dp))
        val mx = (p.values.maxOrNull() ?: 0.0).coerceAtLeast(1.0)
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.Bottom) {
            p.values.forEachIndexed { i, v ->
                Column(Modifier.weight(1f).clip(RoundedCornerShape(8.dp)).clickable { onPick(i) }, horizontalAlignment = Alignment.CenterHorizontally) {
                    Text("₹" + shortAmt(v), color = ZColor.Muted, fontSize = 10.sp, maxLines = 1, softWrap = false)
                    Spacer(Modifier.height(3.dp))
                    Box(Modifier.height(60.dp).fillMaxWidth(), contentAlignment = Alignment.BottomCenter) {
                        Box(Modifier.fillMaxWidth().height((60 * (v / mx)).coerceAtLeast(3.0).dp).clip(RoundedCornerShape(6.dp))
                            .background(if (i == chosen) ZColor.Accent else ZColor.Line))
                    }
                    Spacer(Modifier.height(5.dp))
                    Text(p.labels[i], color = if (i == chosen) ZColor.Ink else ZColor.Muted, fontSize = 10.sp,
                        fontWeight = if (i == chosen) FontWeight.Bold else FontWeight.Normal, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        }
        val list = p.rowsFor(chosen).sortedByDescending { it.paise }
        Spacer(Modifier.height(12.dp))
        MutedText(stringResource(R.string.pattern_list_head, p.labels[chosen], list.size, money(list.rupees())), 12)
        list.take(30).forEach { TxnRow(it, false, onRowClick) }
    }
}

@Composable private fun MiniBars(values: List<Double>, top: Int, height: Int) {
    val mx = (values.maxOrNull() ?: 0.0).coerceAtLeast(1.0)
    Row(Modifier.fillMaxWidth().height(height.dp), horizontalArrangement = Arrangement.spacedBy(2.dp), verticalAlignment = Alignment.Bottom) {
        values.forEachIndexed { i, v ->
            Box(Modifier.weight(1f).height((height * (v / mx)).coerceAtLeast(2.0).dp).clip(RoundedCornerShape(3.dp))
                .background(if (i == top) ZColor.Accent else ZColor.Line))
        }
    }
}

// The three patterns from everyday spending (EMI and rent left out): which weekday, which part of the day, and small payments.
@Composable internal fun spendPatterns(rows: List<Row>, from: String, to: String): List<Pattern> {
    val out = ArrayList<Pattern>()
    val spend = rows.filter { it.kind == Kind.EXPENSE && it.date >= from && it.date <= to }
    if (spend.isEmpty()) return out
    val dayShort = listOf(R.string.d_mon, R.string.d_tue, R.string.d_wed, R.string.d_thu, R.string.d_fri, R.string.d_sat, R.string.d_sun).map { stringResource(it) }
    val dayLong = listOf(R.string.dp_mon, R.string.dp_tue, R.string.dp_wed, R.string.dp_thu, R.string.dp_fri, R.string.dp_sat, R.string.dp_sun).map { stringResource(it) }
    // A weekday or time-of-day "pattern" needs a few weeks to mean anything; until then only small spends show.
    val avg = Analytics.weekdayAverages(spend, from, to).toList()
    if (avg.any { it > 0 }) {
        val t = avg.indices.maxByOrNull { avg[it] } ?: 0
        out.add(Pattern(stringResource(R.string.weekday_pattern), stringResource(R.string.weekday_short), dayLong[t], stringResource(R.string.heaviest_day_sub, money(avg[t])), dayShort, avg, t) { i -> PatternMath.forWeekday(spend, i) })
    }
    val tod = PatternMath.timeOfDay(spend).toList()
    if (tod.any { it > 0 }) {
        val t = tod.indices.maxByOrNull { tod[it] } ?: 0
        val names = listOf(R.string.tod_morning, R.string.tod_afternoon, R.string.tod_evening, R.string.tod_night).map { stringResource(it) }
        out.add(Pattern(stringResource(R.string.time_of_day), stringResource(R.string.time_of_day), names[t], stringResource(R.string.busiest_time_sub, money(tod[t])), names, tod, t) { i -> PatternMath.forPartOfDay(spend, i) })
    }
    val small = spend.filter { it.paise < PatternMath.SMALL_LIMIT * 100 }
    if (small.isNotEmpty()) {
        val byDay = (0..6).map { i -> PatternMath.forWeekday(small, i).rupees() }
        val t = byDay.indices.maxByOrNull { byDay[it] } ?: 0
        out.add(Pattern(stringResource(R.string.small_spends), stringResource(R.string.small_spends), stringResource(R.string.small_card_head, small.size),
            stringResource(R.string.small_card_sub, money(PatternMath.SMALL_LIMIT), money(small.rupees())), dayShort, byDay, t) { i -> PatternMath.forWeekday(small, i) })
    }
    return out
}

@Composable internal fun LegendLine(dash: FloatArray, color: androidx.compose.ui.graphics.Color, label: String) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        androidx.compose.foundation.Canvas(Modifier.width(22.dp).height(8.dp)) {
            drawLine(color, androidx.compose.ui.geometry.Offset(0f, size.height / 2), androidx.compose.ui.geometry.Offset(size.width, size.height / 2),
                strokeWidth = 1.5.dp.toPx(), pathEffect = androidx.compose.ui.graphics.PathEffect.dashPathEffect(dash))
        }
        Spacer(Modifier.width(6.dp))
        Text(label, color = ZColor.Muted, fontSize = 11.sp, maxLines = 1)
    }
}

/** "1–8 Oct" while [month] is running (the same days of last month), else last month's name. */
internal fun sameDaysLabel(month: String): String {
    val prev = Dates.shiftMonth(month, -1)
    val m = MONTH_ABBR[prev.substring(5, 7).toInt() - 1]
    val live = month == Dates.todayMonth()
    if (MonthCycle.rule.payday) {
        val cut = MonthCycle.dayIndex(month, Dates.today())
        return if (live) dayMonth(MonthCycle.range(prev).first) + "–" + dayMonth(MonthCycle.dateAt(prev, cut)) else Dates.monthLong(prev)
    }
    return if (live) "1–${Dates.dayOfMonth()} $m" else Dates.monthLong(prev)
}
