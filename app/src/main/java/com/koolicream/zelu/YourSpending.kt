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

// "Your spending" on Home: one switch that steps through three views — a spending calendar, money in against money out
// for the last six months, and this month's running spend against your usual. The last view picked is remembered.
@Composable internal fun YourSpending(allRows: List<Row>, excludeEmi: Boolean, onDrill: (String, List<Row>) -> Unit) {
    val context = LocalContext.current
    val prefs = remember { context.getSharedPreferences("zelu_hints", android.content.Context.MODE_PRIVATE) }
    var view by remember { mutableIntStateOf(prefs.getInt("spend_view", 0).coerceIn(0, 2)) }
    val rows = remember(allRows, excludeEmi) { if (excludeEmi) allRows.filter { it.category != "EMI" } else allRows }
    if (rows.none { it.kind == Kind.EXPENSE }) return
    val labels = listOf(stringResource(R.string.view_calendar), stringResource(R.string.view_in_out), stringResource(R.string.view_usual))

    Spacer(Modifier.height(6.dp))
    Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(stringResource(R.string.your_spending), color = ZColor.Ink, fontSize = 20.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
        // A three-step switch: each tap moves the knob one place along and shows the next view.
        Row(Modifier.clip(RoundedCornerShape(16.dp)).clickable {
            view = (view + 1) % 3; prefs.edit().putInt("spend_view", view).apply()
        }.testTag("spend-view-switch").semantics { contentDescription = labels[view] }.padding(4.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(labels[view], color = ZColor.Accent, fontSize = 15.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.width(10.dp))
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                val knob by animateDpAsState((4 + view * 17).dp, label = "knob")
                Box(Modifier.size(width = 64.dp, height = 30.dp).clip(RoundedCornerShape(15.dp)).background(ZColor.Line)) {
                    Box(Modifier.offset(x = knob, y = 4.dp).size(22.dp).clip(CircleShape).background(ZColor.Accent))
                }
                Row(Modifier.padding(top = 4.dp), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                    repeat(3) { Box(Modifier.size(4.dp).clip(CircleShape).background(if (it == view) ZColor.Accent else ZColor.Line)) }
                }
            }
        }
    }
    Spacer(Modifier.height(8.dp))
    Panel(soft = true) {
        when (view) {
            0 -> CalendarView(rows, onDrill)
            1 -> InOutView(rows)
            else -> UsualView(rows)
        }
    }
}

private fun spentIn(rows: List<Row>, from: String, to: String): Double =
    rows.filter { it.date in from..to && (it.kind == Kind.EXPENSE || Analytics.isPairedRefund(it)) }
        .sumOf { if (it.kind == Kind.REFUND) -it.amount else it.amount }.coerceAtLeast(0.0)

@Composable private fun CalendarView(rows: List<Row>, onDrill: (String, List<Row>) -> Unit) {
    val today = Dates.todayMonth()
    var month by remember { mutableStateOf(today) }
    val daily = remember(rows, month) { Analytics.dailyTotals(rows, month, "All") }
    val dim = Dates.daysInMonth(month)
    val total = daily.sum()
    val prev = remember(rows, month) { Analytics.dailyTotals(rows, Dates.shiftMonth(month, -1), "All").sum() }
    val name = Dates.monthLong(month).take(3)
    Row(verticalAlignment = Alignment.Top) {
        Column(Modifier.weight(1f)) {
            Text(stringResource(R.string.spending_calendar), color = ZColor.Ink, fontSize = 17.sp, fontWeight = FontWeight.Bold)
            Row(verticalAlignment = Alignment.CenterVertically) {
                MutedText(money(total) + " in " + name + " · ", 13)
                val diff = total - prev
                if (prev > 0) Text((if (diff > 0) "▲ " else "▼ ") + money(Math.abs(diff)), color = if (diff > 0) ZColor.Warn else ZColor.Income,
                    fontSize = 13.sp, fontWeight = FontWeight.Bold)
                if (prev > 0) MutedText(" vs " + Dates.monthLong(Dates.shiftMonth(month, -1)).take(3), 13)
            }
            if (month != today) Text(stringResource(R.string.back_to_month, Dates.monthLong(today)) + " ›", color = ZColor.Accent, fontSize = 13.sp,
                fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 4.dp).clickable { month = today })
        }
        // Month arrows; the next one stops at this month.
        Row(Modifier.clip(RoundedCornerShape(14.dp)).background(ZColor.Tile).padding(3.dp), verticalAlignment = Alignment.CenterVertically) {
            NavKey("‹", true) { month = Dates.shiftMonth(month, -1) }
            Text(name, color = ZColor.Ink, fontSize = 14.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(horizontal = 10.dp))
            NavKey("›", month < today) { if (month < today) month = Dates.shiftMonth(month, 1) }
        }
    }
    // The busiest day, and the weekday you spend most on.
    val busiest = (1..dim).maxByOrNull { daily[it] }?.takeIf { daily[it] > 0 }
    if (busiest != null) {
        val dow = { d: Int -> java.util.GregorianCalendar(Dates.IST).apply { time = Dates.parse("%s-%02d".format(month, d)).time }.get(java.util.Calendar.DAY_OF_WEEK) }
        val names = listOf("", "Sunday", "Monday", "Tuesday", "Wednesday", "Thursday", "Friday", "Saturday")
        val top = (1..dim).groupBy { dow(it) }.maxByOrNull { (_, ds) -> ds.sumOf { daily[it] } }?.key ?: 1
        Spacer(Modifier.height(10.dp))
        Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(ZColor.Tile).padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically) {
            Text(money(daily[busiest]), color = ZColor.Ink, fontSize = 13.sp, fontWeight = FontWeight.Bold)
            Text(" " + stringResource(R.string.busiest_day, names[dow(busiest)].take(3) + " " + busiest + " " + name), color = ZColor.Ink, fontSize = 12.sp,
                maxLines = 1, modifier = Modifier.weight(1f))
            MutedText(stringResource(R.string.most_on_day, names[top]), 12)
        }
    }
    Spacer(Modifier.height(8.dp))
    val thisMonth = Dates.todayMonth()
    val lastPast = if (month == thisMonth) Dates.dayOfMonth() else if (month < thisMonth) dim else 0
    Calendar(month, daily, 0, { d ->
        val day = "%s-%02d".format(month, d)
        onDrill(prettyDate(day), rows.filter { it.date == day && it.kind == Kind.EXPENSE }.sortedByDescending { it.ms })
    }, noSpendFrom = 1, noSpendTo = lastPast)
}

@Composable private fun NavKey(t: String, on: Boolean, onClick: () -> Unit) {
    Box(Modifier.size(30.dp).clip(RoundedCornerShape(10.dp)).background(ZColor.Card).clickable(enabled = on) { onClick() }, contentAlignment = Alignment.Center) {
        Text(t, color = if (on) ZColor.Ink else ZColor.Line, fontSize = 18.sp, fontWeight = FontWeight.Bold)
    }
}

@Composable private fun InOutView(rows: List<Row>) {
    val today = Dates.todayMonth()
    val months = Analytics.monthsUpTo(today, 6)
    val data = remember(rows) {
        months.map { m ->
            val from = "$m-01"; val to = "$m-31"
            rows.filter { it.kind == Kind.INCOME && it.date in from..to }.sumOf { it.amount } to spentIn(rows, from, to)
        }
    }
    val cr = data.sumOf { it.first }; val sp = data.sumOf { it.second }
    Row(verticalAlignment = Alignment.Top) {
        Column(Modifier.weight(1f)) {
            Eyebrow(stringResource(R.string.last_6_months))
            Text(stringResource(R.string.credits_vs_spent), color = ZColor.Ink, fontSize = 17.sp, fontWeight = FontWeight.Bold)
        }
        if (cr > 0) {
            val over = sp > cr
            val pct = Math.round(Math.abs(sp - cr) / cr * 100)
            Text(stringResource(if (over) R.string.spent_more_than_credits else R.string.kept_of_credits, pct), color = if (over) ZColor.Warn else ZColor.Income,
                fontSize = 12.sp, fontWeight = FontWeight.Bold,
                modifier = Modifier.clip(RoundedCornerShape(12.dp)).background(if (over) ZColor.WarnSoft else ZColor.IncomeSoft).padding(horizontal = 10.dp, vertical = 5.dp))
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
                s > c -> stringResource(R.string.over_word) to ZColor.Warn
                else -> stringResource(R.string.kept_pct, Math.round((c - s) / c * 100)) to ZColor.Income
            }
            Text(t, color = col, fontSize = 11.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center, maxLines = 1, modifier = Modifier.weight(1f))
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
        months.forEach { m -> Text(Dates.monthLong(m).take(3) + if (m == today) "*" else "", color = ZColor.Muted, fontSize = 11.sp, textAlign = TextAlign.Center, modifier = Modifier.weight(1f)) }
    }
    Spacer(Modifier.height(8.dp))
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(10.dp).clip(RoundedCornerShape(3.dp)).background(inc)); Spacer(Modifier.width(5.dp)); MutedText(stringResource(R.string.credits_word), 12)
        Spacer(Modifier.width(14.dp))
        Box(Modifier.size(10.dp).clip(RoundedCornerShape(3.dp)).background(acc)); Spacer(Modifier.width(5.dp)); MutedText(stringResource(R.string.spent_word), 12)
    }
    Spacer(Modifier.height(4.dp))
    MutedText(stringResource(R.string.in_out_key), 11)
}

@Composable private fun UsualView(rows: List<Row>) {
    val month = Dates.todayMonth()
    val dim = Dates.daysInMonth(month)
    val day = Dates.dayOfMonth()
    // Running totals: this month by day, and the average of the last three months by day.
    val (mine, usual) = remember(rows) {
        fun running(m: String): DoubleArray {
            val d = Analytics.dailyTotals(rows, m, "All"); val out = DoubleArray(32)
            for (i in 1..31) out[i] = out[i - 1] + (if (i < d.size) d[i] else 0.0)
            return out
        }
        val past = (1..3).map { running(Dates.shiftMonth(month, -it)) }
        running(month) to DoubleArray(32) { i -> past.sumOf { it[i] } / 3 }
    }
    val now = mine[day]; val usualNow = usual[day]
    val ahead = now - usualNow
    Row(verticalAlignment = Alignment.Top) {
        Eyebrow(stringResource(R.string.month_so_far, Dates.monthLong(month).take(3).uppercase()))
        Spacer(Modifier.weight(1f))
        if (usualNow > 0) Text(stringResource(if (ahead > 0) R.string.ahead_of_usual else R.string.behind_usual, money(Math.abs(ahead))),
            color = if (ahead > 0) ZColor.Warn else ZColor.Income, fontSize = 12.sp, fontWeight = FontWeight.Bold,
            modifier = Modifier.clip(RoundedCornerShape(12.dp)).background(if (ahead > 0) ZColor.WarnSoft else ZColor.IncomeSoft).padding(horizontal = 10.dp, vertical = 5.dp))
    }
    Text(money(now), color = if (ahead > 0 && usualNow > 0) ZColor.Warn else ZColor.Ink, fontSize = 28.sp, fontWeight = FontWeight.ExtraBold)
    if (usualNow > 0) MutedText(stringResource(R.string.usual_by_day, ordinal(day), money(usualNow)), 13)
    val top = maxOf(usual[dim], mine[day]).coerceAtLeast(1.0) * 1.08
    val acc = ZColor.Accent; val mut = ZColor.Muted; val line = ZColor.Line
    Spacer(Modifier.height(10.dp))
    Row {
        Column(Modifier.height(150.dp).width(44.dp), verticalArrangement = Arrangement.SpaceBetween) {
            MutedText("₹" + shortAmt(top), 10); MutedText("₹" + shortAmt(top / 2), 10); MutedText("0", 10)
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
        listOf(1, 8, 15, 22, dim).forEach { d -> Text(if (d == 1 || d == dim) "$d " + Dates.monthLong(month).take(3) else "$d", color = ZColor.Muted, fontSize = 11.sp,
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

private fun ordinal(n: Int): String = n.toString() + when {
    n % 100 in 11..13 -> "th"; n % 10 == 1 -> "st"; n % 10 == 2 -> "nd"; n % 10 == 3 -> "rd"; else -> "th"
}
