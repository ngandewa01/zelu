package com.koolicream.zelu

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

// Which chart the Home card shows under the total: chosen in Settings, the pace line by default.
internal object HeroStyle {
    val options = listOf("pace" to "Pace line", "bars" to "Daily bars", "number" to "Number first", "cats" to "Where it went")
    var key by mutableStateOf("pace")
    fun load(ctx: android.content.Context) { key = ctx.getSharedPreferences("zelu_ui", android.content.Context.MODE_PRIVATE).getString("hero", "pace") ?: "pace" }
    fun set(ctx: android.content.Context, k: String) { key = k; ctx.getSharedPreferences("zelu_ui", android.content.Context.MODE_PRIVATE).edit().putString("hero", k).apply() }
    fun label(k: String) = options.firstOrNull { it.first == k }?.second ?: "Pace line"
}

// The line under the total: how far over or under the budget the month is.
@Composable internal fun BudgetStateLine(spent: Double, budget: Double) {
    if (budget <= 0) return
    val over = spent > budget
    Row {
        // Over budget reads as a negative amount left, in red: "−₹3,450 left".
        Text(money(budget - spent) + " " + stringResource(R.string.left_word),
            color = if (over) ZColor.Warn else ZColor.Income, fontSize = 14.sp, fontWeight = FontWeight.Medium)
        Text(" " + stringResource(R.string.of_your_budget, money(budget)), color = ZColor.InkSoft, fontSize = 14.sp)
    }
}

// One bar per day of the month; only the big days (₹15,000 and up, or the top three) are in the accent; days to come are stubs.
@Composable internal fun HeroDailyBars(perDay: DoubleArray, days: Int, today: Int, monthKey: String) {
    val still = noMotion()
    val grow = remember(monthKey) { Animatable(if (still) 1f else 0f) }
    LaunchedEffect(monthKey) { if (!still) grow.animateTo(1f, tween(450, easing = ZEaseOut)) }
    val vals = (1..days).map { perDay.getOrElse(it) { 0.0 } }
    val mx = vals.take(today).maxOrNull()?.coerceAtLeast(1.0) ?: 1.0
    val big = vals.take(today).sortedDescending().getOrElse(2) { 0.0 }.coerceAtMost(15000.0).coerceAtLeast(1.0)
    val acc = ZColor.Accent; val soft = ZColor.Muted.copy(alpha = 0.35f); val line = ZColor.Line
    Canvas(Modifier.fillMaxWidth().height(120.dp)) {
        val w = size.width / days; val base = size.height
        drawLine(line, Offset(0f, base), Offset(size.width, base), 1.dp.toPx())
        vals.forEachIndexed { i, v ->
            val future = i + 1 > today
            // Each bar starts a little after the one before it.
            val t = ((grow.value * (days + 6) - i) / 6f).coerceIn(0f, 1f)
            val h = if (future) 3.dp.toPx() else (maxOf(2.dp.toPx(), (v / mx).toFloat() * (size.height - 4.dp.toPx())) * t)
            drawRoundRect(if (future) line else if (v >= big) acc else soft, Offset(i * w + 1.5f, base - h), Size(w - 3f, h), CornerRadius(2.dp.toPx()))
        }
    }
}

// No chart: one bar from ₹0 to the month-end estimate, filled to today, with a tick at the budget.
@Composable internal fun HeroNumberBar(spent: Double, budget: Double, forecast: Double, monthKey: String) {
    val still = noMotion()
    val grow = remember(monthKey) { Animatable(if (still) 1f else 0f) }
    LaunchedEffect(monthKey) { if (!still) grow.animateTo(1f, tween(550, easing = ZEaseOut)) }
    val end = maxOf(forecast, spent, budget, 1.0)
    val acc = ZColor.Accent; val track = ZColor.Line; val ink = ZColor.InkSoft
    Canvas(Modifier.fillMaxWidth().height(24.dp)) {
        val y = size.height / 2; val h = 8.dp.toPx()
        drawRoundRect(track, Offset(0f, y - h / 2), Size(size.width, h), CornerRadius(h / 2))
        drawRoundRect(acc, Offset(0f, y - h / 2), Size(size.width * (spent / end).toFloat() * grow.value, h), CornerRadius(h / 2))
        if (budget > 0) { val bx = size.width * (budget / end).toFloat(); drawLine(ink, Offset(bx, 0f), Offset(bx, size.height), 1.5.dp.toPx()) }
    }
    Row(Modifier.fillMaxWidth().padding(top = 4.dp)) {
        if (budget > 0) MutedText(stringResource(R.string.chart_budget), 12)
        Spacer(Modifier.weight(1f))
        if (forecast > 0) MutedText("≈ " + money(forecast), 12)
    }
}

// Where it went: one bar split by the top four categories and the rest, with the budget marked, then the list.
@Composable internal fun HeroCategories(cats: List<Pair<String, Double>>, budget: Double, monthKey: String) {
    if (cats.isEmpty()) return
    val still = noMotion()
    val grow = remember(monthKey) { Animatable(if (still) 1f else 0f) }
    LaunchedEffect(monthKey) { if (!still) grow.animateTo(1f, tween(550, easing = ZEaseOut)) }
    val top = cats.take(4); val restAmt = cats.drop(4).sumOf { it.second }
    val parts = top.mapIndexed { i, (c, v) -> Triple(catName(c), v, listOf(1f, 0.7f, 0.45f, 0.25f)[i]) } +
        (if (restAmt > 0) listOf(Triple(stringResource(R.string.other_word), restAmt, -1f)) else emptyList())
    val total = parts.sumOf { it.second }.coerceAtLeast(1.0)
    val acc = ZColor.Accent; val rest = ZColor.Line; val ink = ZColor.Ink
    Canvas(Modifier.fillMaxWidth().height(24.dp)) {
        var x = 0f; val h = 16.dp.toPx(); val y = (size.height - h) / 2
        parts.forEach { (_, v, a) ->
            val w = size.width * (v / total).toFloat()
            drawRoundRect(if (a < 0) rest else acc.copy(alpha = a), Offset(x, y), Size(((w - 2f) * grow.value).coerceAtLeast(0f), h), CornerRadius(3.dp.toPx()))
            x += w
        }
        if (budget in 1.0..total) { val bx = size.width * (budget / total).toFloat(); drawLine(ink, Offset(bx, 0f), Offset(bx, size.height), 1.5.dp.toPx()) }
    }
    Spacer(Modifier.height(8.dp))
    parts.forEach { (name, v, a) ->
        Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(10.dp).background(if (a < 0) rest else acc.copy(alpha = a), zRound(3.dp)))
            Spacer(Modifier.width(8.dp))
            Text(name, color = ZColor.Ink, fontSize = 14.sp, modifier = Modifier.weight(1f), maxLines = 1)
            Text(money(v), fontFamily = ZStyle.num, color = ZColor.Ink, fontSize = 14.sp, fontWeight = FontWeight.Medium)
        }
    }
}
