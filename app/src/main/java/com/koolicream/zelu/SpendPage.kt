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
    val inMonth = spendRows.filter { it.date.startsWith(month) }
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
                val prev = Dates.shiftMonth(month, -1); val cut = Dates.dayOfMonth()
                spendRows.filter { it.date.startsWith(prev) && it.date.substring(8, 10).toInt() <= cut && (!split || !isFixed(it)) }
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
        Text(money(headline), color = ZColor.Ink, fontSize = 34.sp, fontWeight = FontWeight.Bold)
        if (usual > 0) MutedText(stringResource(R.string.usual_month_is, money(usual)), 13)
        if (split) Row(Modifier.fillMaxWidth().padding(top = 10.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            @Composable fun tile(k: String, v: Double, m: Modifier) = Column(m.clip(RoundedCornerShape(12.dp)).background(ZColor.Tile).padding(horizontal = 10.dp, vertical = 8.dp)) {
                Text(k, color = ZColor.Muted, fontSize = 12.sp, maxLines = 1)
                Text(money(v), color = ZColor.Ink, fontSize = 15.sp, fontWeight = FontWeight.Bold)
            }
            tile(stringResource(R.string.everyday_tile), headline, Modifier.weight(1f))
            tile(stringResource(R.string.fixed_tile), fixedAmt, Modifier.weight(1f))
        }
        Spacer(Modifier.height(10.dp))
        MonthChart(months, values, ZColor.Accent, sel, { onPickMonth(months[it]) }, budget, fit = true)
        // A small legend in one line: each line's look, its name and its amount.
        if (usual > 0 || budget > 0) Row(Modifier.fillMaxWidth().padding(top = 4.dp), horizontalArrangement = Arrangement.spacedBy(16.dp),
            verticalAlignment = Alignment.CenterVertically) {
            if (usual > 0) LegendLine(floatArrayOf(3f, 5f), ZColor.Accent, stringResource(R.string.legend_usual, shortAmt(usual)))
            if (budget > 0) LegendLine(floatArrayOf(10f, 6f), ZColor.Muted, stringResource(R.string.legend_budget, shortAmt(budget)))
        }
        // A budget below what you spend most months is said in words, with the two ways out, instead of only two lines.
        if (budget > 0 && others.size >= 6) {
            val over = others.count { it > budget }
            val ctx = androidx.compose.ui.platform.LocalContext.current
            val prefs = remember { ctx.getSharedPreferences("zelu_ui", android.content.Context.MODE_PRIVATE) }
            var kept by remember(budget) { mutableStateOf(prefs.getLong("budget_kept", -1L) == budget.toLong()) }
            if (over * 3 >= others.size * 2 && !kept) {
                val suggest = (Math.ceil(usual / 5000.0) * 5000.0)
                Column(Modifier.fillMaxWidth().padding(top = 10.dp).clip(RoundedCornerShape(12.dp)).background(ZColor.WarnSoft).padding(12.dp)) {
                    Text(stringResource(R.string.budget_low_say, money(budget), over, others.size, money(usual)), color = ZColor.Ink, fontSize = 13.sp, lineHeight = 18.sp)
                    Row(Modifier.padding(top = 6.dp), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                        Text(stringResource(R.string.budget_set_suggest, money(suggest)), color = ZColor.Accent, fontSize = 13.sp, fontWeight = FontWeight.Bold,
                            modifier = Modifier.clip(RoundedCornerShape(8.dp)).clickable { onSetBudget(suggest) }.padding(vertical = 4.dp))
                        Text(stringResource(R.string.budget_keep, money(budget)), color = ZColor.Accent, fontSize = 13.sp, fontWeight = FontWeight.Bold,
                            modifier = Modifier.clip(RoundedCornerShape(8.dp)).clickable { prefs.edit().putLong("budget_kept", budget.toLong()).apply(); kept = true }.padding(vertical = 4.dp))
                    }
                }
            }
        }
    }
}

private val FIXED_CATS = setOf("EMI", "Rent", "Insurance")

// One pattern: a short headline for its small card, and bars that each list their own payments.
internal class Pattern(val title: String, val short: String, val head: String, val sub: String, val labels: List<String>, val values: List<Double>,
                       val top: Int, val rowsFor: (Int) -> List<Row>)

// Three small cards in a row; tapping one opens its chart below, and tapping a bar there lists just those payments.
@Composable internal fun PatternsBlock(patterns: List<Pattern>, onRowClick: (Row) -> Unit, last4: Boolean? = null, onLast4: (Boolean) -> Unit = {}) {
    if (patterns.isEmpty() && last4 == null) return
    var open by remember { mutableStateOf<Int?>(null) }
    var pick by remember { mutableStateOf<Int?>(null) }
    Spacer(Modifier.height(16.dp))
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.weight(1f)) { Eyebrow(stringResource(R.string.patterns_title)) }
        // The two windows, side by side: Last 4 weeks | This month (only for a month view).
        if (last4 != null) Row(Modifier.clip(RoundedCornerShape(12.dp)).background(ZColor.Tile).padding(2.dp)) {
            listOf(true to R.string.patterns_last4, false to R.string.patterns_this_month).forEach { (v, label) ->
                val on = last4 == v
                Text(stringResource(label), color = if (on) ZColor.Ink else ZColor.Muted, fontSize = 11.5.sp, fontWeight = FontWeight.Bold,
                    modifier = Modifier.clip(RoundedCornerShape(10.dp)).background(if (on) ZColor.Card else ZColor.Tile)
                        .clickable { if (!on) { onLast4(v); open = null; pick = null } }.padding(horizontal = 9.dp, vertical = 5.dp))
            }
        }
    }
    Spacer(Modifier.height(8.dp))
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        patterns.forEachIndexed { i, p ->
            val on = open == i
            Column(Modifier.weight(1f).clip(RoundedCornerShape(18.dp)).background(ZColor.Card)
                .border(if (on) 1.5.dp else 1.dp, if (on) ZColor.Accent else ZColor.Line, RoundedCornerShape(18.dp))
                .clickable { if (on) open = null else { open = i; pick = null } }.padding(10.dp)) {
                Text(p.short.uppercase(), color = ZColor.Muted, fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 0.6.sp, maxLines = 1,
                    overflow = TextOverflow.Ellipsis)
                Spacer(Modifier.height(3.dp))
                Text(p.head, color = ZColor.Ink, fontSize = 14.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(p.sub, color = ZColor.Muted, fontSize = 11.sp, maxLines = 2, lineHeight = 13.sp)
                Spacer(Modifier.height(6.dp))
                MiniBars(p.values, p.top, 26)
                // Each bar named underneath (M T W…, or the part of the day), so the little chart reads on its own.
                Row(Modifier.fillMaxWidth().padding(top = 2.dp), horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                    p.labels.forEach { l -> Text(l.take(1), color = ZColor.Muted, fontSize = 8.sp, textAlign = androidx.compose.ui.text.style.TextAlign.Center, modifier = Modifier.weight(1f)) }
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
                Column(Modifier.weight(1f).clip(RoundedCornerShape(8.dp)).clickable { pick = i }, horizontalAlignment = Alignment.CenterHorizontally) {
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
    if (enough && avg.any { it > 0 }) {
        val t = avg.indices.maxByOrNull { avg[it] } ?: 0
        out.add(Pattern(stringResource(R.string.weekday_pattern), stringResource(R.string.weekday_short), dayLong[t], stringResource(R.string.heaviest_day_sub, money(avg[t])) + excl, dayShort, avg, t) { i -> PatternMath.forWeekday(spend, i) })
    }
    val tod = PatternMath.timeOfDay(spend).toList()
    if (enough && tod.any { it > 0 }) {
        val t = tod.indices.maxByOrNull { tod[it] } ?: 0
        val names = listOf(R.string.tod_morning, R.string.tod_afternoon, R.string.tod_evening, R.string.tod_night).map { stringResource(it) }
        out.add(Pattern(stringResource(R.string.time_of_day), stringResource(R.string.time_of_day), names[t], stringResource(R.string.busiest_time_sub, money(tod[t])) + excl, names, tod, t) { i -> PatternMath.forPartOfDay(spend, i) })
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
    return if (month == Dates.todayMonth()) "1–${Dates.dayOfMonth()} $m" else Dates.monthLong(prev)
}
