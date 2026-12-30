package com.koolicream.zelu

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.abs

/** A day that stood out: [day] of the month, [amount] spent that day, and [text] naming the biggest payment on it. */
internal class SpendPeak(val day: Int, val amount: Double, val text: String)

/**
 * Up to three days whose spending was far above a normal day (at least twice the daily average and ₹1,000), each with
 * the name of its biggest payment. `perDay[d]` is what was spent on day d; [biggest] gives the biggest payment's name.
 */
internal fun spendPeaks(perDay: DoubleArray, upTo: Int, biggest: (Int) -> String?): List<SpendPeak> {
    if (upTo < 5) return emptyList()
    val avg = (1..upTo).sumOf { perDay[it] } / upTo
    return (1..upTo).filter { perDay[it] >= 1000.0 && perDay[it] >= 2 * avg }
        .sortedByDescending { perDay[it] }.take(3).sorted()
        .map { SpendPeak(it, perDay[it], biggest(it) ?: "") }
}

// True when the phone's "remove animations" / animator scale is off, so nothing here should move on its own.
@Composable internal fun noMotion(): Boolean {
    val ctx = LocalContext.current
    return remember { android.provider.Settings.Global.getFloat(ctx.contentResolver, android.provider.Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f }
}

private fun lerp(a: Double, b: Double, t: Float) = a + (b - a) * t

// The month so far as one line: what has been spent each day (solid), where the month is heading (dotted) and the budget
// (dashed), all on one scale. `spentByDay[d - 1]` is the running total at the end of day d, up to `today`.
//  - The line draws itself in when the month changes (or the page opens), and glides to its new shape when the data
//    changes (turning EMI off or on); today's dot pulses while the month is running.
//  - Dragging a finger along the line shows any day: [onScrub] gets the day (or null on release) for the number above.
//  - The few days that stood out ([peaks]) have a dot; tapping one names the payment. Any other tap calls [onClick].
@Composable internal fun SpendLine(
    spentByDay: List<Double>, days: Int, today: Int, expected: Double, budget: Double, color: Color, ink: Color, muted: Color, grid: Color,
    monthKey: String, live: Boolean, peaks: List<SpendPeak>, dayLabel: (Int) -> String, onScrub: (Int?) -> Unit, onClick: () -> Unit,
    modifier: Modifier = Modifier,
    // The words under the chart: day numbers for a calendar month, dates for a payday month.
    tickLabel: (Int) -> String = { it.toString() },
    // The budget line's colour; null draws it in [muted] as before.
    budgetLine: Color? = null,
    dot: Color = color,
    // Home's design: a taller chart running to the right edge, one base line, the gold dots carrying on from today's dot,
    // "Today" marked under it with a dashed drop line, the day the budget is crossed ringed, and short amounts.
    revamp: Boolean = false,
    // Amounts hidden (Home's eye): the shape of the month stays, every figure goes.
    hide: Boolean = false,
    // Where the month is heading: ink, or the warning colour when it will cross the budget.
    pace: Color = ink,
) {
    val measurer = rememberTextMeasurer()
    val budgetWord = stringResource(R.string.chart_budget)
    val underWord = stringResource(R.string.chart_under_pace)
    val overWord = stringResource(R.string.chart_over_pace)
    val face = androidx.compose.material3.LocalTextStyle.current.fontFamily
    val small = TextStyle(color = muted, fontSize = 12.sp, fontFamily = face)
    val bold = TextStyle(color = ink, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, fontFamily = face)
    // On the gradient card (budgetLine set) the day numbers and the budget word are full-strength, larger and bold.
    val tickStyle = if (budgetLine != null) TextStyle(color = ink, fontSize = 12.sp, fontWeight = FontWeight.SemiBold) else small
    val tagStyle = if (budgetLine != null) TextStyle(color = ink, fontSize = 12.sp, fontWeight = FontWeight.SemiBold) else small
    val still = noMotion()

    // Drawing in: from nothing to the whole line each time the month changes.
    val draw = remember(monthKey) { Animatable(if (still) 1f else 0f) }
    LaunchedEffect(monthKey) { if (!still) draw.animateTo(1f, tween(400, easing = ZEaseOut)) }

    // Gliding: when the numbers change but the month is the same (and the line is as long), the old line eases into the new.
    var from by remember { mutableStateOf(spentByDay) }
    var fromExpected by remember { mutableStateOf(expected) }
    var to by remember { mutableStateOf(spentByDay) }
    var toExpected by remember { mutableStateOf(expected) }
    var toKey by remember { mutableStateOf(monthKey) }
    val glide = remember { Animatable(1f) }
    LaunchedEffect(spentByDay, expected, monthKey) {
        if (spentByDay == to && expected == toExpected && monthKey == toKey) return@LaunchedEffect
        val t = glide.value
        val sameShape = monthKey == toKey && spentByDay.size == to.size && !still
        if (sameShape) {
            from = to.mapIndexed { i, v -> lerp(from.getOrElse(i) { v }, v, t) }
            fromExpected = lerp(fromExpected, toExpected, t)
        } else { from = spentByDay; fromExpected = expected }
        to = spentByDay; toExpected = expected; toKey = monthKey
        glide.snapTo(0f)
        glide.animateTo(1f, tween(300, easing = ZEaseOut))
    }
    val g = glide.value
    val values = if (g >= 1f || from.size != to.size) to else to.mapIndexed { i, v -> lerp(from[i], v, g) }
    val shownExpected = if (g >= 1f) toExpected else lerp(fromExpected, toExpected, g)

    // Today's dot: a ring that swells and fades, over and over, while the month is running.
    val pulse by (if (live && !still) rememberInfiniteTransition(label = "beacon").animateFloat(0f, 1f,
        infiniteRepeatable(tween(2200, easing = LinearEasing), RepeatMode.Restart), label = "beacon") else remember { mutableStateOf(0f) })

    val latestValues = androidx.compose.runtime.rememberUpdatedState(values)
    val latestExpected = androidx.compose.runtime.rememberUpdatedState(shownExpected)
    var scrub by remember { mutableStateOf<Int?>(null) }
    var peakOpen by remember { mutableStateOf<SpendPeak?>(null) }
    LaunchedEffect(peakOpen) { if (peakOpen != null) { kotlinx.coroutines.delay(3000); peakOpen = null } }

    // Geometry shared by drawing and touch.
    fun plot(w: Float, density: Float): Triple<Float, Float, Float> {
        val left = 4 * density; val right = (if (revamp) 8 else 40) * density
        return Triple(left, w - left - right, right)
    }
    val fontScale = androidx.compose.ui.platform.LocalDensity.current.fontScale
    val tickRoom = if (revamp) (16 * fontScale.coerceIn(1f, 2f) + 8).dp else 18.dp
    // Home's design leaves air between the big number and the budget line.
    val topRoom = if (revamp) 52.dp else 14.dp

    Canvas(modifier.fillMaxWidth().height(if (revamp) 206.dp else 130.dp)
        .semantics { role = Role.Button; onClick { onClick(); true } }
        .pointerInput(days, today, peaks) {
            // A tap on a stand-out day's dot names the payment; a tap anywhere else does what the card always did.
            detectTapGestures { p ->
                val (left, pw, _) = plot(size.width.toFloat(), density)
                val top = topRoom.toPx(); val ph = size.height - top - tickRoom.toPx()
                val vs = latestValues.value; val ex = latestExpected.value
                val yMax = maxOf(ex, budget, vs.lastOrNull() ?: 0.0, 1.0) * 1.08
                val hit = peaks.firstOrNull { pk ->
                    val px = left + pw * (pk.day - 1) / (days - 1).coerceAtLeast(1)
                    val py = top + ph * (1f - (vs.getOrElse(pk.day - 1) { 0.0 } / yMax).toFloat())
                    abs(p.x - px) < 18.dp.toPx() && abs(p.y - py) < 18.dp.toPx()
                }
                if (hit == null) { peakOpen = null; onClick() }
                else peakOpen = if (peakOpen === hit) null else hit
            }
        }
        .pointerInput(days, today) {
            fun dayAt(x: Float): Int {
                val (left, pw, _) = plot(size.width.toFloat(), density)
                return (1 + Math.round((x - left) / pw * (days - 1).coerceAtLeast(1))).coerceIn(1, today.coerceAtLeast(1))
            }
            detectHorizontalDragGestures(
                onDragStart = { p -> peakOpen = null; dayAt(p.x).let { scrub = it; onScrub(it) } },
                onHorizontalDrag = { change, _ -> change.consume(); dayAt(change.position.x).let { if (it != scrub) { scrub = it; onScrub(it) } } },
                onDragEnd = { scrub = null; onScrub(null) },
                onDragCancel = { scrub = null; onScrub(null) },
            )
        }
    ) {
        val (left, pw, _) = plot(size.width, density)
        val top = topRoom.toPx(); val bottom = tickRoom.toPx()
        val ph = size.height - top - bottom
        val end = values.lastOrNull() ?: 0.0
        val yMax = maxOf(shownExpected, budget, end, 1.0) * 1.08
        fun x(d: Int) = left + pw * (d - 1) / (days - 1).coerceAtLeast(1)
        fun y(v: Double) = top + ph * (1f - (v / yMax).toFloat())
        val p = draw.value
        // Labels find a clear place: the spots taken by the line, the dots and the other labels are kept free.
        val taken = mutableListOf<Rect>()
        val pad = 4.dp.toPx()
        if (values.isNotEmpty()) values.forEachIndexed { i, v -> val c = Offset(x(i + 1), y(v)); taken.add(Rect(c.x - pad, c.y - pad, c.x + pad, c.y + pad)) }
        peaks.forEach { pk -> val c = Offset(x(pk.day), y(values.getOrElse(pk.day - 1) { 0.0 })); taken.add(Rect(c.x - 7.dp.toPx(), c.y - 7.dp.toPx(), c.x + 7.dp.toPx(), c.y + 7.dp.toPx())) }
        taken.add(Rect(x(today) - pad * 2, y(end) - pad * 2, x(today) + pad * 2, y(end) + pad * 2))
        if (shownExpected > 0 && today < days) taken.add(Rect(x(days) - pad * 2, y(shownExpected) - pad * 2, x(days) + pad * 2, y(shownExpected) + pad * 2))
        if (revamp && live && values.isNotEmpty()) taken.add(Rect(x(today) - 2f, y(end), x(today) + 2f, y(0.0)))   // today's drop line
        // Puts a label at the first of its spots that is clear, otherwise the spot that overlaps least. Stays inside the chart.
        fun placeLabel(w: Float, h: Float, spots: List<Offset>): Offset {
            var best = Offset.Zero; var bestHit = Int.MAX_VALUE
            for (s0 in spots) {
                val o = Offset(s0.x.coerceIn(0f, (size.width - w).coerceAtLeast(0f)), s0.y.coerceIn(0f, (size.height - h).coerceAtLeast(0f)))
                val r = Rect(o.x, o.y, o.x + w, o.y + h)
                val hit = taken.count { it.overlaps(r) }
                if (hit < bestHit) { bestHit = hit; best = o }
                if (hit == 0) break
            }
            taken.add(Rect(best.x, best.y, best.x + w, best.y + h))
            return best
        }
        // Baseline and a mid line (Home: the base line only).
        (if (revamp) listOf(0.0) else listOf(0.0, yMax / 2.16, yMax / 1.08)).forEach { v -> drawLine(grid, Offset(left, y(v)), Offset(left + pw, y(v)), strokeWidth = 1.dp.toPx()) }
        if (budget > 0) {
            val by = y(budget)
            drawLine(budgetLine ?: muted, Offset(left, by), Offset(left + pw + 4.dp.toPx(), by), strokeWidth = (if (budgetLine != null) 3.dp else 1.5.dp).toPx(),
                pathEffect = PathEffect.dashPathEffect(floatArrayOf(14f, 9f)))
            // On the left, just above the line, so the right side is free for the month-end estimate.
            // Home reads as the design does: "₹1L budget", the amount first and bold.
            val tag = measurer.measure(if (revamp) " " + budgetWord.lowercase() else "$budgetWord ", if (revamp) bold else tagStyle, softWrap = false)
            val amt = measurer.measure(if (hide) "Your" else if (revamp) shortMoney(budget) else money(budget), bold, softWrap = false)
            val bw = tag.size.width + amt.size.width; val bh = maxOf(tag.size.height, amt.size.height).toFloat()
            val bo = placeLabel(bw.toFloat(), bh, listOf(
                Offset(left, by - bh - 2.dp.toPx()), Offset(left + pw - bw, by - bh - 2.dp.toPx()),
                Offset(left, by + 3.dp.toPx()), Offset(left + pw - bw, by + 3.dp.toPx())))
            if (revamp) { drawText(amt, topLeft = bo); drawText(tag, topLeft = Offset(bo.x + amt.size.width, bo.y)) }
            else { drawText(tag, topLeft = bo); drawText(amt, topLeft = Offset(bo.x + tag.size.width, bo.y)) }
            // The line itself is taken too, so no other label is written across it.
            if (revamp) taken.add(Rect(left, by - 1f, left + pw, by + 1f))
        }
        // The steady pace from ₹0 on day 1 to the month-end estimate, drawn first so your real spending sits on top:
        // above the dots is ahead of pace, below is behind.
        // Home: the dots carry on from today's dot, so they read as where you are heading.
        if (values.isNotEmpty() && shownExpected > 0 && today < days) drawLine(if (revamp) pace else dot.copy(alpha = 0.7f),
            if (revamp) Offset(x(today), y(end)) else Offset(x(1), y(0.0)), Offset(x(days), y(shownExpected)),
            strokeWidth = 2.dp.toPx(), cap = StrokeCap.Round, pathEffect = PathEffect.dashPathEffect(floatArrayOf(2f, 12f)))
        if (values.isNotEmpty()) {
            val path = Path()
            values.forEachIndexed { i, v -> if (i == 0) path.moveTo(x(1), y(v)) else path.lineTo(x(i + 1), y(v)) }
            // The line (and the soft glow under it) is shown from the left up to the drawing-in position.
            val reveal = x(1) + (x(values.size) - x(1)) * p + 4.dp.toPx()
            clipRect(left = 0f, top = 0f, right = if (p >= 1f) size.width else reveal, bottom = size.height) {
                val area = Path().apply { addPath(path); lineTo(x(values.size), y(0.0)); lineTo(x(1), y(0.0)); close() }
                drawPath(area, Brush.verticalGradient(listOf((if (revamp) pace else color).copy(alpha = if (revamp && pace != ink) 0.28f else 0.22f), color.copy(alpha = 0f)), startY = top, endY = y(0.0)))
                drawPath(path, color, style = Stroke((if (revamp) 3.dp else 2.5.dp).toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
            }
            // Home: the day the budget is crossed (already, or at this pace) gets a ring and its date.
            if (revamp && budget > 0) {
                val past = values.indexOfFirst { it >= budget }.takeIf { it >= 0 }?.let { it + 1 }
                val ahead = if (past == null && shownExpected > budget && today < days && shownExpected > end)
                    (today + ((budget - end) / (shownExpected - end) * (days - today)).toInt().coerceAtLeast(1)).coerceAtMost(days)
                        .takeIf { days - it >= 3 } else null   // in the last days it would sit on the month-end dot
                (past ?: ahead)?.let { d ->
                    val c = Offset(x(d), y(budget))
                    drawCircle(if (ZTheme.dark) ZColor.Paper else Color.White, 4.dp.toPx(), c); drawCircle(ink, 4.dp.toPx(), c, style = Stroke(2.dp.toPx()))
                    val lt = measurer.measure(dayLabel(d), bold, softWrap = false)
                    val lo = placeLabel(lt.size.width.toFloat(), lt.size.height.toFloat(), (if (past != null) listOf(Offset(c.x - lt.size.width - 8.dp.toPx(), c.y - lt.size.height - 4.dp.toPx())) else listOf(Offset(c.x + 8.dp.toPx(), c.y + 5.dp.toPx()))) + listOf(
                        Offset(c.x - lt.size.width / 2f, c.y - lt.size.height - 8.dp.toPx()), Offset(c.x - lt.size.width / 2f, c.y + 8.dp.toPx())))
                    drawText(lt, topLeft = lo)
                }
            }
            if (shownExpected > 0 && today < days) {
                drawCircle((if (revamp) pace else dot).copy(alpha = p), 3.5.dp.toPx(), Offset(x(days), y(shownExpected)), style = Stroke(2.dp.toPx()))
                val ye = y(shownExpected)
                // Beside its dot on the right (the budget label is on the left), kept inside the chart.
                val fl = measurer.measure(if (hide) "" else if (revamp) shortMoney(shownExpected) else "≈ " + money(shownExpected), bold.copy(color = (if (revamp) pace else color).copy(alpha = p)), softWrap = false)
                val fw = fl.size.width.toFloat(); val fh = fl.size.height.toFloat()
                // Home: under its dot, as in the design; above it when the line leaves no room there.
                val fo = placeLabel(fw, fh, (if (revamp) listOf(Offset(x(days) + 4.dp.toPx() - fw, ye + 12.dp.toPx()), Offset(x(days) + 4.dp.toPx() - fw, ye - fh - 8.dp.toPx()),
                    Offset(x(days) + 4.dp.toPx() - fw, minOf(ye, y(budget)) - fh - 8.dp.toPx())) else emptyList()) + listOf(
                    Offset(x(days) - fw - 6.dp.toPx(), ye - fh - 6.dp.toPx()),
                    Offset(x(days) + 8.dp.toPx(), ye - fh / 2),
                    Offset(x(days) + 8.dp.toPx(), ye - fh - 8.dp.toPx()),
                    Offset(x(days) - fw - 6.dp.toPx(), ye + 4.dp.toPx())))
                drawText(fl, topLeft = fo)
            }
            val s = scrub
            if (s == null) {
                // Stand-out days: a small dot on the line, with a ring so it reads as tappable.
                if (p >= 1f) peaks.forEach { pk ->
                    val c = Offset(x(pk.day), y(values.getOrElse(pk.day - 1) { 0.0 }))
                    drawCircle(dot.copy(alpha = 0.28f), 7.dp.toPx(), c)
                    drawCircle(dot, 3.dp.toPx(), c)
                }
                val c = Offset(x(today), y(end))
                if (revamp && live) drawLine((if (pace != ink) pace else muted).copy(alpha = 0.6f), Offset(c.x, c.y + 6.dp.toPx()), Offset(c.x, y(0.0)), strokeWidth = 1.dp.toPx(),
                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(6f, 6f)))
                if (live && pulse > 0f) drawCircle(dot.copy(alpha = 0.45f * (1f - pulse)), 4.dp.toPx() * (1f + 1.8f * pulse), c)
                // Home: the gold dot sits in a card-coloured ring with a soft gold halo.
                if (revamp) { drawCircle(dot.copy(alpha = 0.35f * p), 9.dp.toPx(), c); drawCircle(Color.White.copy(alpha = p), 6.dp.toPx(), c) }
                drawCircle(dot.copy(alpha = p), 4.dp.toPx(), c)
                peakOpen?.let { pk ->
                    val c2 = Offset(x(pk.day), y(values.getOrElse(pk.day - 1) { 0.0 }))
                    tip(measurer, dayLabel(pk.day) + " · +" + money(pk.amount) + if (pk.text.isNotBlank()) " · " + pk.text else "", c2.x, ink, size.width)
                }
            } else {
                val v = values.getOrElse(s - 1) { end }
                val c = Offset(x(s), y(v))
                drawLine(color.copy(alpha = 0.65f), Offset(c.x, top), Offset(c.x, y(0.0)), strokeWidth = 1.5.dp.toPx(),
                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(8f, 8f)))
                drawCircle(color.copy(alpha = 0.3f), 8.dp.toPx(), c)
                drawCircle(color, 4.5.dp.toPx(), c)
                // How that day compares with spending the budget evenly over the month.
                val pace = if (budget > 0 && !hide) v - budget * s / days else null
                val tail = when { pace == null -> ""; pace <= 0 -> " · " + String.format(underWord, money(-pace)); else -> " · " + String.format(overWord, money(pace)) }
                tip(measurer, dayLabel(s) + tail, c.x, ink, size.width)
            }
        }
        if (revamp) {
            // The first day, Today in bold, and the last day; a label that would touch another is left out, never drawn over it.
            val ticks = buildList { add(1 to false); if (live && today in 2 until days) add(today to true); add(days to false) }
            val used = mutableListOf<Pair<Float, Float>>()
            ticks.sortedByDescending { it.second }.forEach { (d, bold2) ->
                val t = measurer.measure(if (bold2) "Today" else tickLabel(d), if (bold2) tickStyle.copy(color = ink, fontWeight = FontWeight.SemiBold) else tickStyle, softWrap = false)
                val x0 = (x(d) - t.size.width / 2f).coerceIn(x(1), (x(days) - t.size.width).coerceAtLeast(x(1))); val x1 = x0 + t.size.width
                if (used.any { (a, b) -> x0 < b + 6.dp.toPx() && x1 > a - 6.dp.toPx() }) return@forEach
                used.add(x0 to x1)
                drawText(t, topLeft = Offset(x0, size.height - t.size.height))
            }
        } else listOf(1, 10, 20, days).distinct().forEach { d ->
            val t = measurer.measure(tickLabel(d), tickStyle)
            drawText(t, topLeft = Offset((x(d) - t.size.width / 2f).coerceIn(0f, (size.width - t.size.width).coerceAtLeast(0f)), size.height - t.size.height - 1.dp.toPx()))
        }
    }
}

// A small rounded note across the top of the chart, centred on [cx] and kept inside [width].
private fun androidx.compose.ui.graphics.drawscope.DrawScope.tip(
    measurer: androidx.compose.ui.text.TextMeasurer, text: String, cx: Float, ink: Color, width: Float,
) {
    // The bubble is the theme's ink, with text that reads on it (white on black, black on light grey).
    val onInk = if (ink.luminance() > 0.5f) Color(0xFF141414) else Color.White
    val t = measurer.measure(text, TextStyle(color = onInk, fontSize = 12.sp, fontWeight = FontWeight.SemiBold), maxLines = 1)
    val padX = 8.dp.toPx(); val padY = 4.dp.toPx()
    val w = t.size.width + 2 * padX; val h = t.size.height + 2 * padY
    val x0 = (cx - w / 2f).coerceIn(0f, (width - w).coerceAtLeast(0f))
    drawRoundRect(ink.copy(alpha = 0.92f), Offset(x0, 0f), Size(w, h), CornerRadius(10.dp.toPx()))
    drawText(t, topLeft = Offset(x0 + padX, padY))
}
