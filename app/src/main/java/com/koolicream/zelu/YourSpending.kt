package com.koolicream.zelu

import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

// "Your spending" on Spend: one switch that steps through three views — the spending calendar ([calendar], the Daily spend
// card), money in against money out for the last six months, and this month's running spend against your usual.
// The last view picked is remembered.
@Composable internal fun YourSpending(allRows: List<Row>, excludeEmi: Boolean, calendar: @Composable () -> Unit) {
    val context = LocalContext.current
    val prefs = remember { context.getSharedPreferences("zelu_hints", android.content.Context.MODE_PRIVATE) }
    var view by remember { mutableIntStateOf(prefs.getInt("spend_view3", 0).coerceIn(0, 2)) }
    val rows = remember(allRows, excludeEmi) { if (excludeEmi) allRows.filter { it.category != "EMI" } else allRows }
    val labels = listOf(stringResource(R.string.view_calendar), stringResource(R.string.view_in_out), stringResource(R.string.view_usual))

    Spacer(Modifier.height(6.dp))
    Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(stringResource(R.string.your_spending), color = ZColor.Ink, fontSize = 20.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
        // A three-step switch: each tap moves the knob one place along and shows the next view.
        Row(Modifier.clip(zRound(16.dp)).clickable {
            view = (view + 1) % 3; prefs.edit().putInt("spend_view3", view).apply()
        }.testTag("spend-view-switch").semantics { contentDescription = labels[view] }.padding(4.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(labels[view], color = ZColor.Accent, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
            Spacer(Modifier.width(10.dp))
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                val knob by animateDpAsState((4 + view * 17).dp, label = "knob")
                Box(Modifier.size(width = 64.dp, height = 30.dp).clip(zRound(15.dp)).background(ZColor.Line)) {
                    Box(Modifier.offset(x = knob, y = 4.dp).size(22.dp).zFill(CircleShape, ZColor.Accent))
                }
                Row(Modifier.padding(top = 4.dp), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                    repeat(3) { Box(Modifier.size(4.dp).clip(CircleShape).background(if (it == view) ZColor.Accent else ZColor.Line)) }
                }
            }
        }
    }
    Spacer(Modifier.height(8.dp))
    when (view) {
        0 -> calendar()
        1 -> Panel(soft = true) { InOutView(rows) }
        else -> Panel(soft = true) { UsualView(rows) }
    }
}

private fun spentIn(rows: List<Row>, from: String, to: String): Double =
    rows.filter { it.date in from..to && (it.kind == Kind.EXPENSE || Analytics.isPairedRefund(it)) }
        .sumOf { if (it.kind == Kind.REFUND) -it.amount else it.amount }.coerceAtLeast(0.0)

@Composable internal fun NavKey(t: String, on: Boolean, onClick: () -> Unit) {
    Box(Modifier.size(30.dp).zCard(zRound(10.dp)).clickable(enabled = on) { onClick() }, contentAlignment = Alignment.Center) {
        Text(t, color = if (on) ZColor.Ink else ZColor.Line, fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
    }
}

@Composable internal fun InOutView(rows: List<Row>) {
    val today = Dates.todayMonth()
    val months = Analytics.monthsUpTo(today, 6)
    val data = remember(rows) {
        months.map { m ->
            val (from, to) = MonthCycle.range(m)
            rows.filter { it.kind == Kind.INCOME && it.date in from..to }.sumOf { it.amount } to spentIn(rows, from, to)
        }
    }
    val cr = data.sumOf { it.first }; val sp = data.sumOf { it.second }
    Row(verticalAlignment = Alignment.Top) {
        Column(Modifier.weight(1f)) {
            Eyebrow(stringResource(R.string.last_6_months))
            Text(stringResource(R.string.credits_vs_spent), color = ZColor.Ink, fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
        }
        if (cr > 0) {
            val over = sp > cr
            val pct = Math.round(Math.abs(sp - cr) / cr * 100)
            Text(stringResource(if (over) R.string.spent_more_than_credits else R.string.kept_of_credits, pct), color = if (over) ZColor.Ink else ZColor.Income,
                fontSize = 12.sp, fontWeight = FontWeight.SemiBold,
                modifier = Modifier.clip(zRound(12.dp)).background(if (over) ZColor.WarnSoft else ZColor.IncomeSoft).padding(horizontal = 10.dp, vertical = 5.dp))
        }
    }
    Spacer(Modifier.height(12.dp))
    // What each month did, above its bars: kept a share of what came in, or went over. This month isn't over yet.
    Row(Modifier.fillMaxWidth()) {
        data.forEachIndexed { i, (c, s) ->
            val live = months[i] == today
            val (t, col) = when {
                live -> stringResource(R.string.so_far) to ZColor.Muted
                c <= 0 && s <= 0 -> "" to ZColor.Muted
                s > c -> stringResource(R.string.over_pct, if (c > 0) Math.round((s - c) / c * 100).toInt() else 100) to ZColor.Warn
                else -> stringResource(R.string.kept_pct, Math.round((c - s) / c * 100)) to ZColor.Income
            }
            Text(t, color = col, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center, maxLines = 1, modifier = Modifier.weight(1f))
        }
    }
    val max = data.maxOfOrNull { maxOf(it.first, it.second) }?.coerceAtLeast(1.0) ?: 1.0
    val inc = ZColor.Income; val acc = ZColor.Accent; val line = ZColor.Line; val tile = ZColor.Tile
    Canvas(Modifier.fillMaxWidth().height(150.dp).padding(top = 6.dp)) {
        val slot = size.width / 6; val bw = slot * 0.26f; val h = size.height
        drawLine(line, Offset(0f, h), Offset(size.width, h), 1.dp.toPx())
        data.forEachIndexed { i, (c, s) ->
            val x = slot * i + slot / 2
            val live = months[i] == today
            if (live) drawRoundRect(tile, Offset(slot * i + 3, 0f), Size(slot - 6, h), CornerRadius(10.dp.toPx()))
            val a = if (live) 0.55f else 1f
            val hc = (c / max * (h - 6)).toFloat(); val hs = (s / max * (h - 6)).toFloat()
            drawRoundRect(inc.copy(alpha = a), Offset(x - bw - 2, h - hc), Size(bw, hc), CornerRadius(4.dp.toPx()))
            drawRoundRect(acc.copy(alpha = a), Offset(x + 2, h - hs), Size(bw, hs), CornerRadius(4.dp.toPx()))
        }
    }
    Row(Modifier.fillMaxWidth().padding(top = 4.dp)) {
        months.forEach { m -> Text(Dates.monthLong(m).take(3) + if (m == today) "*" else "", color = ZColor.Muted, fontSize = 12.sp, textAlign = TextAlign.Center, modifier = Modifier.weight(1f)) }
    }
    Spacer(Modifier.height(8.dp))
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(10.dp).clip(zRound(3.dp)).background(inc)); Spacer(Modifier.width(5.dp)); MutedText(stringResource(R.string.credits_word), 12)
        Spacer(Modifier.width(14.dp))
        Box(Modifier.size(10.dp).clip(zRound(3.dp)).background(acc)); Spacer(Modifier.width(5.dp)); MutedText(stringResource(R.string.spent_word), 12)
    }
    Spacer(Modifier.height(4.dp))
    MutedText(stringResource(R.string.in_out_key), 11)
}

@Composable internal fun UsualView(rows: List<Row>) {
    val month = Dates.todayMonth()
    val dim = MonthCycle.length(month)
    val day = MonthCycle.dayIndex(month, Dates.today())
    // Running totals: this month by day, and the average of the last three months by day. Days count from the start of
    // your month (payday or the 1st), the same as Home.
    val (mine, usual) = remember(rows, MonthCycle.rule) {
        fun running(m: String): DoubleArray {
            val (a, b) = MonthCycle.range(m); val d = DoubleArray(33)
            rows.forEach { r -> if (r.kind == Kind.EXPENSE && r.date in a..b) MonthCycle.dayIndex(m, r.date).let { i -> if (i in 1..32) d[i] += r.amount } }
            val out = DoubleArray(33)
            for (i in 1..32) out[i] = out[i - 1] + d[i]
            return out
        }
        val past = (1..3).map { running(Dates.shiftMonth(month, -it)) }
        // Only the months that had spending count, so a first month isn't averaged with empty ones.
        val had = past.filter { it[32] > 0 }.ifEmpty { past.take(1) }
        running(month) to DoubleArray(33) { i -> had.sumOf { it[i] } / had.size }
    }
    val now = mine[day]; val usualNow = usual[day]
    val ahead = now - usualNow
    Row(verticalAlignment = Alignment.Top) {
        Eyebrow(stringResource(R.string.month_so_far, Dates.monthLong(month).take(3).uppercase()))
        Spacer(Modifier.weight(1f))
        if (usualNow > 0) Text(stringResource(if (ahead > 0) R.string.ahead_of_usual else R.string.behind_usual, money(Math.abs(ahead))),
            color = if (ahead > 0) ZColor.Warn else ZColor.Income, fontSize = 12.sp, fontWeight = FontWeight.SemiBold,
            modifier = Modifier.clip(zRound(12.dp)).background(if (ahead > 0) ZColor.WarnSoft else ZColor.IncomeSoft).padding(horizontal = 10.dp, vertical = 5.dp))
    }
    Text(money(now), fontFamily = ZStyle.num, color = ZColor.Ink, fontSize = 28.sp, fontWeight = FontWeight.SemiBold)
    if (usualNow > 0) MutedText(stringResource(R.string.usual_by_day, ordinal(day), money(usualNow)), 13)
    val top = maxOf(usual[dim], mine[day]).coerceAtLeast(1.0) * 1.08
    val acc = ZColor.Accent; val mut = ZColor.Muted; val line = ZColor.Line
    Spacer(Modifier.height(10.dp))
    Row {
        Column(Modifier.height(150.dp).width(44.dp), verticalArrangement = Arrangement.SpaceBetween) {
            MutedText(shortMoney(top), 10); MutedText(shortMoney(top / 2), 10); MutedText("0", 10)
        }
        Canvas(Modifier.weight(1f).height(150.dp)) {
            val w = size.width; val h = size.height
            val x = { d: Int -> (d - 1f) / (dim - 1f) * w }
            val y = { v: Double -> (h - v / top * h).toFloat() }
            listOf(0f, h / 2, h).forEach { drawLine(line, Offset(0f, it), Offset(w, it), 1.dp.toPx()) }
            val fill = Path().apply { moveTo(x(1), h); for (d in 1..day) lineTo(x(d), y(mine[d])); lineTo(x(day), h); close() }
            drawPath(fill, acc.copy(alpha = 0.1f))
            val u = Path().apply { moveTo(x(1), y(usual[1])); for (d in 2..dim) lineTo(x(d), y(usual[d])) }
            drawPath(u, mut, style = Stroke(2.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(12f, 9f))))
            val m = Path().apply { moveTo(x(1), y(mine[1])); for (d in 2..day) lineTo(x(d), y(mine[d])) }
            drawPath(m, acc, style = Stroke(3.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
            drawCircle(acc, 5.dp.toPx(), Offset(x(day), y(mine[day])))
        }
    }
    Row(Modifier.fillMaxWidth().padding(start = 44.dp, top = 4.dp)) {
        listOf(1, 8, 15, 22, dim).forEach { d -> val dt = MonthCycle.dateAt(month, d); val dn = dt.substring(8).toInt()
            Text(if (d == 1 || d == dim) "$dn " + Dates.monthLong(dt.take(7)).take(3) else "$dn", color = ZColor.Muted, fontSize = 12.sp,
            textAlign = TextAlign.Center, modifier = Modifier.weight(1f)) }
    }
    Spacer(Modifier.height(8.dp))
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(width = 16.dp, height = 3.dp).background(acc)); Spacer(Modifier.width(6.dp)); MutedText(stringResource(R.string.this_month_word), 12)
        Spacer(Modifier.width(14.dp))
        Box(Modifier.size(width = 16.dp, height = 2.dp).background(mut)); Spacer(Modifier.width(6.dp))
        MutedText(stringResource(R.string.usual_months, Dates.monthLong(Dates.shiftMonth(month, -3)).take(3), Dates.monthLong(Dates.shiftMonth(month, -1)).take(3)), 12)
    }
}
