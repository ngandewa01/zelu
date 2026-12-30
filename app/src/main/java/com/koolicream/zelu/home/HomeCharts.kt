package com.koolicream.zelu

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.PathMeasure
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.layout
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.max
import kotlin.math.min

// Home's chart: Flickbook's pace line or Chit Board's day bars, on the bare page. Longer periods show one point or one bar a
// month. Press and slide to read any of them.

private const val MASK = "₹••••"
private const val MASK_SHORT = "₹••"
private fun amount(v: Double) = if (Privacy.hideBalance) MASK else money(v)

/** What the chart draws, whatever the theme: values, where each sits, the plan, and what the axis and the read-out say. */
private class Plot(val chart: HomeChart) {
    val day = chart as? DayChart
    val mon = chart as? MonthChart
    val count = day?.length ?: mon!!.points.size
    val firstKnown = day?.from ?: 0
    val lastKnown = day?.let { it.elapsed - 1 } ?: (mon!!.points.size - 1)
    val plan = day?.plan ?: mon!!.plan
    val sums: List<Double> = day?.let { d -> var c = 0.0; d.days.map { c += it; c } } ?: emptyList()

    fun spoken(i: Int) = day?.let { homeDay(it.dateAt(i)) + ", " + (if (Privacy.hideBalance) "amount hidden" else money(it.days[i]) + " spent") }
        ?: mon!!.points[i].let { it.name + ", " + (if (Privacy.hideBalance) "amount hidden" else money(it.total) + " spent") }
}

/** [playKey] changes when the chart should draw itself in again: another period or another theme, never a new payment. */
@Composable internal fun HomeChartView(chart: HomeChart, playKey: Any, modifier: Modifier = Modifier) {
    val plot = remember(chart) { Plot(chart) }
    val c = Look.colors; val chit = Look.skin == Skin.CHIT_BOARD; val still = noMotion()
    // One clock in milliseconds; each part starts at its own moment on it.
    val clock = remember(playKey) { Animatable(if (still) DONE else 0f) }
    LaunchedEffect(clock) { clock.animateTo(DONE, tween(if (still) 0 else DONE.toInt(), easing = LinearEasing)) }
    var held by remember(playKey) { mutableIntStateOf(-1) }
    val scope = rememberCoroutineScope()
    var letGo by remember { androidx.compose.runtime.mutableStateOf<Job?>(null) }
    val on by animateFloatAsState(if (held >= 0) 1f else 0f, tween(160), label = "read")
    // The last place read stays drawn while the read-out fades away.
    val last = remember(playKey) { intArrayOf(plot.lastKnown) }
    if (held >= 0) last[0] = held
    val at = last[0].coerceIn(plot.firstKnown, max(plot.firstKnown, plot.lastKnown))

    Column(modifier.fillMaxWidth()
        .semantics(mergeDescendants = true) {
            contentDescription = (if (plot.mon != null) "Spending per month" else if (chit) "Daily spending" else "Spending pace") + (if (plot.plan > 0) " against the plan" else "") + ". Swipe up or down to read each " + (if (plot.mon != null) "month." else "day.")
            val i = if (held >= 0) held else plot.lastKnown
            stateDescription = plot.spoken(i.coerceIn(0, plot.lastKnown))
            progressBarRangeInfo = ProgressBarRangeInfo(i.toFloat(), 0f..plot.lastKnown.coerceAtLeast(1).toFloat(), (plot.lastKnown - 1).coerceAtLeast(0))
            setProgress { v -> held = v.toInt().coerceIn(plot.firstKnown, max(plot.firstKnown, plot.lastKnown)); letGo?.cancel(); letGo = scope.launch { delay(2400); held = -1 }; true }
        }
        .pointerInput(plot) {
            awaitEachGesture {
                val down = awaitFirstDown(requireUnconsumed = false)
                fun read(x: Float) { held = (x / size.width * plot.count).toInt().coerceIn(plot.firstKnown, max(plot.firstKnown, plot.lastKnown)) }
                letGo?.cancel(); read(down.position.x)
                var stolen = false
                while (true) {
                    val e = awaitPointerEvent().changes.firstOrNull { it.id == down.id } ?: break
                    if (!e.pressed) break
                    if (e.isConsumed) { stolen = true; break }              // the page is scrolling
                    val dx = abs(e.position.x - down.position.x); val dy = abs(e.position.y - down.position.y)
                    if (dx > viewConfiguration.touchSlop && dx > dy) e.consume()   // a sideways slide belongs to the chart
                    read(e.position.x)
                }
                if (stolen) held = -1 else letGo = scope.launch { delay(900); held = -1 }
            }
        }) {
        val high = if (chit) 96.dp else 128.dp
        BoxWithConstraints(Modifier.fillMaxWidth().height(high)) {
            val maxV = scaleTop(plot, chit)
            val planY = high - (if (chit) 0.dp else 4.dp) - (high - (if (chit) 0.dp else 8.dp)) * (if (maxV > 0) (plot.plan / maxV).toFloat() else 0f)
            Canvas(Modifier.fillMaxSize()) { if (chit) bars(plot, maxV, clock.value, on, at) else pace(plot, maxV, clock.value, on, at) }
            // Chit Board's own month says its allowance on the axis; every other chart names the plan on its line.
            if (plot.plan > 0 && !(chit && plot.day != null)) Text((if (Privacy.hideBalance) MASK_SHORT else chartMoney(plot.plan)) + " plan", color = c.ink2, style = Look.text(12f, even = true), maxLines = 1, softWrap = false,
                modifier = Modifier.align(if (plot.mon != null) Alignment.TopEnd else Alignment.TopStart).layout { m, k ->
                    val p = m.measure(k); layout(p.width, 0) { p.place(0, (planY - 24.dp).roundToPx()) } })
        }
        Box(Modifier.fillMaxWidth().padding(top = 8.dp).heightIn(min = 24.dp), contentAlignment = Alignment.Center) {
            Box(Modifier.fillMaxWidth().alpha(1f - on)) { Axis(plot, chit) }
            if (on > 0f) Text(readOut(plot, at, chit), color = c.ink, style = Look.text(13f, even = true), maxLines = 1, softWrap = false, modifier = Modifier.alpha(on))
        }
    }
}

private const val DONE = 1400f
private fun part(clock: Float, from: Float, length: Float) = Look.easeOut.transform(((clock - from) / length).coerceIn(0f, 1f))

private fun scaleTop(p: Plot, chit: Boolean): Double {
    val d = p.day
    return if (d != null) { if (chit) max(d.days.drop(d.from).maxOrNull() ?: 0.0, d.allowance * 1.7) else max(d.plan, p.sums.maxOrNull() ?: 0.0) * 1.1 }
        else max(p.plan, p.mon!!.points.maxOf { it.total }) * 1.1
}

private fun DrawScope.pace(p: Plot, top: Double, clock: Float, on: Float, at: Int) {
    val c = Look.colors; val w = size.width; val h = size.height; val px = 1.dp.toPx()
    fun y(v: Double) = h - 4 * px - (if (top > 0) v / top else 0.0).toFloat() * (h - 8 * px)
    val n = p.count
    fun x(i: Int) = if (p.day != null) (i + 1f) / n * w else (i + 0.5f) * w / n
    fun v(i: Int) = p.day?.let { p.sums[i] } ?: p.mon!!.points[i].total
    if (p.plan > 0) drawLine(c.ink3, Offset(0f, y(p.plan)), Offset(w, y(p.plan)), px, pathEffect = PathEffect.dashPathEffect(floatArrayOf(2 * px, 4 * px)))
    if (p.day != null && p.day.from > 0) drawLine(c.ink3, Offset(0f, y(0.0)), Offset(w, y(0.0)), px, pathEffect = PathEffect.dashPathEffect(floatArrayOf(px, 4 * px)), alpha = 0.8f)
    val running = p.day?.running ?: p.mon!!.points.last().running
    // The running month isn't finished, so its point hangs on a dashed line.
    val solidTo = if (p.mon != null && running && n > 1) n - 2 else p.lastKnown
    val path = Path()
    if (p.day != null) { path.moveTo(if (p.firstKnown > 0) x(p.firstKnown - 1) else 0f, y(0.0)); for (i in p.firstKnown..p.lastKnown) path.lineTo(x(i), y(v(i))) }
    else for (i in 0..solidTo) if (i == 0) path.moveTo(x(0), y(v(0))) else path.lineTo(x(i), y(v(i)))
    val drawn = part(clock, 60f, 760f)
    val stroke = Stroke(3 * px, cap = StrokeCap.Round, join = StrokeJoin.Round)
    if (drawn >= 1f) drawPath(path, c.ink, style = stroke)
    else if (drawn > 0f) PathMeasure().let { m -> m.setPath(path, false); drawPath(Path().also { m.getSegment(0f, m.length * drawn, it, true) }, c.ink, style = stroke) }
    if (p.mon != null) {
        if (solidTo < n - 1) drawLine(c.ink3, Offset(x(n - 2), y(v(n - 2))), Offset(x(n - 1), y(v(n - 1))), 2 * px, StrokeCap.Round,
            PathEffect.dashPathEffect(floatArrayOf(3 * px, 5 * px)), alpha = part(clock, 760f, 260f))
        p.mon.points.forEachIndexed { i, q -> if (!q.running) {
            val a = part(clock, 520f + i * min(30f, 600f / n), 220f); val o = Offset(x(i), y(q.total))
            if (q.part) { drawCircle(c.page, 3.5f * px, o, a); drawCircle(c.ink, 3.5f * px, o, a, Stroke(2 * px)) } else drawCircle(c.ink, 3.5f * px, o, a)
        } }
    }
    if (on > 0f) drawLine(c.ink2, Offset(x(at), 0f), Offset(x(at), h), px, alpha = on)
    if (running) {
        val k = part(clock, 720f, 260f); val o = Offset(x(p.lastKnown), y(v(p.lastKnown))); val a = k * (1f - 0.55f * on); val s = 0.8f + 0.2f * k
        val ring = part(clock, 940f, 700f - 240f)
        if (ring > 0f && ring < 1f) drawCircle(c.accent, 8 * px * (1f + 1.6f * ring), o, 0.7f * (1f - ring), Stroke(2 * px))
        if (k > 0f) { drawCircle(c.dotRing, 10.5f * px * s, o, a * c.dotRing.alpha); drawCircle(c.page, 9 * px * s, o, a); drawCircle(c.accent, 7 * px * s, o, a) }
    }
    if (on > 0f) Offset(x(at), y(v(at))).let { o -> drawCircle(c.page, 7 * px, o, on); drawCircle(c.ink, 5 * px, o, on) }
}

private fun DrawScope.bars(p: Plot, top: Double, clock: Float, on: Float, at: Int) {
    val c = Look.colors; val w = size.width; val h = size.height; val px = 1.dp.toPx(); val n = p.count; val step = w / n
    val bw = if (p.day != null) max(4 * px, step * 0.58f) else min(28 * px, step * 0.56f)
    val r = if (p.day != null) bw / 2 else min(bw / 2, 8 * px)
    for (i in 0 until n) {
        val left = i * step + (step - bw) / 2
        if (p.day != null && (i < p.firstKnown || i > p.lastKnown)) { drawCircle(c.ink3, 1.8f * px, Offset(left + bw / 2, h - 2 * px), 0.55f); continue }
        val q = p.mon?.points?.get(i)
        val v = q?.total ?: p.day!!.days[i]
        val today = q?.running ?: (p.day!!.running && i == p.lastKnown)
        val limit = if (q != null) p.plan else p.day!!.allowance
        val over = limit > 0 && v > limit
        var rest = if (q?.part == true) 0.16f else if (over) 0.82f else 0.3f
        if (today) rest = 1f
        val full = max(4 * px, if (top > 0) (v / top).toFloat() * h else 0f)
        val bh = full * part(clock, i * (if (p.day != null) 10f else min(50f, 800f / n)), 520f)
        if (bh <= 0f) continue
        // Reading a bar keeps it bright and dims the others by how far away they are.
        val far = abs(i - at)
        val seen = if (p.day != null) (if (far == 0) 1f else if (far <= 2) 0.5f else if (far <= 5) 0.3f else 0.18f) else (if (far == 0) 1f else if (far == 1) 0.45f else 0.22f)
        val a = rest + (seen - rest) * on
        val o = Offset(left, h - bh); val s = Size(bw, bh); val round = CornerRadius(min(r, bh / 2))
        drawRoundRect(if (today) c.accent else c.ink, o, s, round, alpha = a)
        if (today && c.barRing.alpha > 0f) drawRoundRect(c.barRing, o, s, round, Stroke(1.5f * px), alpha = a)
    }
    val level = if (p.day != null) p.day.allowance else p.plan
    if (level > 0 && top > 0) (h - (level / top).toFloat() * h).let { y ->
        drawLine(c.ink2, Offset(0f, y), Offset(w, y), px, pathEffect = PathEffect.dashPathEffect(floatArrayOf(3 * px, 4 * px))) }
}

@Composable private fun Axis(p: Plot, chit: Boolean) {
    val c = Look.colors; val style = Look.text(12f, even = true)
    val d = p.day
    if (d != null) Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) {
        Text(dayMonth(d.start), color = c.ink3, style = style, maxLines = 1)
        if (chit && d.allowance > 0) Row(verticalAlignment = Alignment.CenterVertically) {
            // Four dashes that end where the mark ends.
            Canvas(Modifier.width(16.dp).height(1.dp)) { drawLine(c.ink2, Offset(0f, size.height / 2), Offset(size.width, size.height / 2), size.height, pathEffect = PathEffect.dashPathEffect(floatArrayOf(2.8.dp.toPx(), 1.6.dp.toPx()))) }
            Spacer(Modifier.width(4.dp))
            Text(amount(Math.round(d.allowance).toDouble()), color = c.ink3, style = style, maxLines = 1)
            Spacer(Modifier.width(4.dp))
            Text("a day", color = c.ink3, style = style, maxLines = 1)
        }
        Text(dayMonth(d.end), color = c.ink3, style = style, maxLines = 1)
    } else BoxWithConstraints(Modifier.fillMaxWidth().height(24.dp)) {
        val pts = p.mon!!.points; val step = maxWidth / pts.size
        // Names sit under their month; with many months only every second (or third…) is named, always the newest.
        val every = if (step >= 28.dp) 1 else max(2, ceil(24.dp / step).toInt())
        // A name that would touch the next one, such as two with a year in them, is left out.
        val measurer = rememberTextMeasurer(); val density = LocalDensity.current
        val named = remember(pts, every, maxWidth, style) {
            val kept = mutableSetOf<Int>(); var next = Dp.Infinity
            for (i in pts.indices.reversed()) if ((pts.size - 1 - i) % every == 0) {
                val w = with(density) { measurer.measure(pts[i].label, style, softWrap = false, maxLines = 1).size.width.toDp() }
                val left = (step * (i + 0.5f) - w / 2).coerceIn(0.dp, (maxWidth - w).coerceAtLeast(0.dp))
                if (left + w + 4.dp <= next) { kept += i; next = left }
            }
            kept
        }
        pts.forEachIndexed { i, q -> if (i in named) Text(q.label, color = c.ink3, style = style, maxLines = 1, softWrap = false,
            modifier = Modifier.align(Alignment.CenterStart).centredAt(step * (i + 0.5f), maxWidth)) }
    }
}

private fun Modifier.centredAt(x: Dp, width: Dp) = layout { m, k ->
    val p = m.measure(k.copy(minWidth = 0, maxWidth = androidx.compose.ui.unit.Constraints.Infinity))
    layout(0, p.height) { p.place((x.roundToPx() - p.width / 2).coerceIn(0, (width.roundToPx() - p.width).coerceAtLeast(0)), 0) }
}

private fun readOut(p: Plot, i: Int, chit: Boolean): AnnotatedString = buildAnnotatedString {
    fun strong(t: String) = withStyle(SpanStyle(fontWeight = FontWeight.SemiBold)) { append(t) }
    val d = p.day
    if (d != null) {
        append(homeDay(d.dateAt(i)) + "  "); strong(amount(d.days[i]))
        if (!chit) append("  that day, " + amount(d.upTo(i)) + " so far")
    } else p.mon!!.points[i].let { q ->
        append(q.name + "  "); strong(amount(q.total))
        if (q.running) append("  so far") else if (q.part) append("  part of the month")
    }
}
