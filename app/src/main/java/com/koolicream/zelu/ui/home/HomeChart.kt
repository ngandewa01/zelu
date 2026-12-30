package com.koolicream.zelu.ui.home

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.PathMeasure
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.koolicream.zelu.rules.Bucket
import com.koolicream.zelu.rules.DayView
import com.koolicream.zelu.rules.MonView
import com.koolicream.zelu.rules.dayLabel
import com.koolicream.zelu.rules.fmtD
import com.koolicream.zelu.ui.kit.EOut
import com.koolicream.zelu.ui.theme.LocalPal
import com.koolicream.zelu.ui.theme.Skin
import com.koolicream.zelu.ui.theme.ZPal
import com.koolicream.zelu.ui.theme.ZText
import com.koolicream.zelu.ui.theme.zStyle
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

// Home's chart, straight on the page: Flickbook draws the month's running total against the plan, Chit Board a bar
// for every day. Press and slide to read a day; the read-out takes the axis row's place.

/** Running totals of [d]. */
private fun cumul(d: List<Double>): List<Double> { var s = 0.0; return d.map { s += it; s } }

/** Press and slide on the chart: the index under the finger, -1 when resting. */
private fun Modifier.scrub(n: Int, onIndex: (Int) -> Unit): Modifier = pointerInput(n) {
    awaitEachGesture {
        val down = awaitFirstDown(requireUnconsumed = false)
        fun at(x: Float) = (x / size.width * n).toInt().coerceIn(0, n - 1)
        onIndex(at(down.position.x))
        var horizontal = false
        while (true) {
            val ev = awaitPointerEvent()
            val c = ev.changes.firstOrNull { it.id == down.id } ?: break
            if (!c.pressed) break
            val d = c.positionChange()
            if (!horizontal && kotlin.math.abs(d.x) > kotlin.math.abs(d.y)) horizontal = true
            if (horizontal) c.consume()
            onIndex(at(c.position.x))
        }
        onIndex(-1)
    }
}

@Composable
private fun rememberScrub(): Pair<Int, (Int) -> Unit> {
    var idx by remember { mutableIntStateOf(-1) }
    val scope = rememberCoroutineScope()
    val job = remember { arrayOfNulls<Job>(1) }
    return idx to { i: Int ->
        job[0]?.cancel()
        if (i >= 0) idx = i else job[0] = scope.launch { delay(900); idx = -1 }
    }
}

/** The draw-in: 0 → 1 once per [key] (a new month, period or theme). */
@Composable
private fun drawIn(key: Any, delayMs: Long = 160, dur: Int = 760): Float {
    val a = remember(key) { Animatable(0f) }
    LaunchedEffect(key) { delay(delayMs); a.animateTo(1f, tween(dur, easing = EOut)) }
    return a.value
}

private val tnum = "tnum"

@Composable
private fun readout(parts: List<Pair<String, Boolean>>): AnnotatedString = buildAnnotatedString {
    parts.forEachIndexed { k, (t, b) -> if (k > 0) append("  "); if (b) withStyle(SpanStyle(fontWeight = FontWeight(600))) { append(t) } else append(t) }
}

/** The axis row under a day chart: the two ends (and Chit Board's allowance), or the read-out while pressing. */
@Composable
private fun Axis(start: String, end: String, mid: String?, read: AnnotatedString?) {
    val p = LocalPal.current
    Box(Modifier.fillMaxWidth().padding(top = 8.dp).heightIn(min = 24.dp), contentAlignment = Alignment.Center) {
        val restA by animateFloatAsState(if (read == null) 1f else 0f, tween(160), label = "axis")
        Row(Modifier.fillMaxWidth().graphicsLayer { alpha = restA }, verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween) {
            ZText(start, zStyle(p.skin, 12f, p.ink3, tabular = true))
            if (mid != null) Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                Canvas(Modifier.width(16.dp).height(1.dp)) {
                    drawLine(p.ink2, Offset(0f, 0f), Offset(size.width, 0f), 1.dp.toPx(),
                        pathEffect = PathEffect.dashPathEffect(floatArrayOf(3.dp.toPx(), (4f / 3f).dp.toPx())))
                }
                ZText(mid, zStyle(p.skin, 12f, p.ink3, tabular = true))
            }
            ZText(end, zStyle(p.skin, 12f, p.ink3, tabular = true))
        }
        if (read != null) ZText(read, zStyle(p.skin, 13f, p.ink, tabular = true), maxLines = 1)
    }
}

/** One month by day. [sms] false draws the faint base line of a fresh, hand-kept Zelu. */
@Composable
fun DayChart(v: DayView, sms: Boolean, masked: Boolean, money: (Double) -> String, short: (Double) -> String, key: Any) {
    val p = LocalPal.current
    val (idx, setIdx) = rememberScrub()
    val n = v.len
    val prog = drawIn(key to p.skin)
    val last = v.elapsed - 1
    val i = if (idx < 0) -1 else idx.coerceIn(v.from, maxOf(v.from, last))
    val read = if (i < 0 || last < v.from) null else readout(buildList {
        add(dayLabel(v.date(i)) to false); add(money(v.days[i]) to true)
        if (p.skin == Skin.FLICK) add("that day, " + money(v.days.take(i + 1).sum()) + " so far" to false)
    })
    Column(Modifier.fillMaxWidth().padding(top = 24.dp)) {
        if (p.skin == Skin.CHIT) ChitDays(v, prog, i, Modifier.scrub(n, setIdx))
        else FlickDays(v, sms, prog, i, short, Modifier.scrub(n, setIdx))
        val allow = if (v.plan > 0) v.plan / n else 0.0
        Axis(fmtD(v.start), fmtD(v.end), if (p.skin == Skin.CHIT && allow > 0) money(Math.round(allow).toDouble()) + " a day" else null, read)
    }
}

@Composable
private fun FlickDays(v: DayView, sms: Boolean, prog: Float, sel: Int, short: (Double) -> String, modifier: Modifier) {
    val p = LocalPal.current
    val H = 128f
    val ser = cumul(v.days.take(v.elapsed))
    val lastV = ser.lastOrNull() ?: 0.0
    val top = (maxOf(v.plan, lastV) * 1.1).let { if (it <= 0) 1.0 else it }
    val density = LocalDensity.current
    var wPx by remember { androidx.compose.runtime.mutableFloatStateOf(0f) }
    val W = with(density) { wPx.toDp().value }
    fun X(i: Float) = (i + 1) / v.len * W
    fun Y(x: Double) = (H - 4 - x / top * (H - 8)).toFloat()
    Box(modifier.fillMaxWidth().height(H.dp).onSizeChanged { wPx = it.width.toFloat() }) {
        if (W > 0) {
            val py = Y(v.plan)
            Canvas(Modifier.fillMaxWidth().height(H.dp)) {
                val k = density.density
                if (v.plan > 0) drawLine(p.ink3, Offset(0f, py * k), Offset(size.width, py * k), 1f * k,
                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(2f * k, 4f * k)))
                if (!sms) drawLine(p.ink3.copy(alpha = p.ink3.alpha * .8f), Offset(0f, Y(0.0) * k), Offset(size.width, Y(0.0) * k), 1f * k,
                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(1f * k, 4f * k)))
                if (ser.size > v.from) {
                    val path = Path().apply {
                        moveTo((if (v.from > 0) X(v.from - 1f) else 0f) * k, Y(0.0) * k)
                        ser.forEachIndexed { i, s -> if (i >= v.from) lineTo(X(i.toFloat()) * k, Y(s) * k) }
                    }
                    val drawn = if (prog >= 1f) path else Path().also { seg ->
                        val pm = PathMeasure(); pm.setPath(path, false); pm.getSegment(0f, pm.length * prog, seg, true)
                    }
                    drawPath(drawn, p.ink, style = Stroke(3f * k, cap = StrokeCap.Round, join = StrokeJoin.Round))
                }
                if (sel >= 0) drawLine(p.ink2, Offset(X(sel.toFloat()) * k, 0f), Offset(X(sel.toFloat()) * k, size.height), 1f * k)
            }
            if (v.plan > 0) ZText(short(v.plan) + " plan", zStyle(p.skin, 12f, p.ink2), Modifier.offset(y = (py - 24).dp), maxLines = 1)
            if (v.current && ser.isNotEmpty()) {
                val dotA = if (prog > .95f) 1f else 0f
                val a by animateFloatAsState(dotA * if (sel >= 0) .45f else 1f, tween(200), label = "tdot")
                Dot(X(ser.size - 1f), Y(lastV), 14.dp, p.acc, ring = p.bg, ring2 = p.dotRing, alpha = a)
            }
            if (sel >= 0 && sel < ser.size) Dot(X(sel.toFloat()), Y(ser[sel]), 10.dp, p.ink, ring = p.bg, ring2 = null, alpha = 1f)
        }
    }
}

/** A round marker centred on (x, y) dp, with a 2dp ring in the page colour and an optional 1.5dp outer ring. */
@Composable
private fun Dot(x: Float, y: Float, size: Dp, color: Color, ring: Color, ring2: Color?, alpha: Float) {
    val r2 = if (ring2 != null && ring2.alpha > 0f) 3.5f else 2f
    val outer = size + (r2 * 2).dp
    Box(Modifier.offset((x - outer.value / 2).dp, (y - outer.value / 2).dp).size(outer).graphicsLayer { this.alpha = alpha }
        .drawBehind {
            val c = this.center; val k = density
            if (ring2 != null && ring2.alpha > 0f) drawCircle(ring2, size.toPx() / 2 + 3.5f * k, c)
            drawCircle(ring, size.toPx() / 2 + 2f * k, c)
            drawCircle(color, size.toPx() / 2, c)
        })
}

@Composable
private fun ChitDays(v: DayView, prog: Float, sel: Int, modifier: Modifier) {
    val p = LocalPal.current
    val H = 96f
    Canvas(modifier.fillMaxWidth().height(H.dp)) {
        val k = density; val W = size.width / k
        val n = v.len; val step = W / n; val bw = maxOf(4f, step * .58f)
        val allow = if (v.plan > 0) v.plan / n else 0.0
        val maxDay = v.days.take(v.elapsed).maxOrNull() ?: 0.0
        val max = maxOf(maxDay, allow * 1.7).let { if (it <= 0) 1.0 else it }
        for (i in 0 until n) {
            val x = i * step + (step - bw) / 2
            if (i < v.elapsed && i >= v.from) {
                val h = maxOf(4f, (v.days[i] / max * H).toFloat())
                val today = v.current && i == v.elapsed - 1
                val base = if (today) 1f else if (v.days[i] > allow && allow > 0) .82f else .3f
                val a = if (sel < 0) base else kotlin.math.abs(i - sel).let { d -> if (d == 0) 1f else if (d <= 2) .5f else if (d <= 5) .3f else .18f }
                val t = ((prog * (n + 8) - i * .5f) / 8f).coerceIn(0f, 1f)
                val hh = h * EOut.transform(t)
                val top = H - hh
                drawRoundRect(if (today) p.acc else p.ink.copy(alpha = p.ink.alpha * a), Offset(x * k, top * k), Size(bw * k, hh * k),
                    CornerRadius(bw / 2 * k))
                if (today && p.tdStroke != null) drawRoundRect(p.tdStroke, Offset(x * k, top * k), Size(bw * k, hh * k),
                    CornerRadius(bw / 2 * k), style = Stroke(1.5f * k))
            } else drawCircle(p.ink3.copy(alpha = p.ink3.alpha * .55f), 1.8f * k, Offset((x + bw / 2) * k, (H - 2) * k))
        }
        if (allow > 0) {
            val ay = (H - allow / max * H).toFloat()
            drawLine(p.ink2, Offset(0f, ay * k), Offset(size.width, ay * k), 1f * k, pathEffect = PathEffect.dashPathEffect(floatArrayOf(3f * k, 4f * k)))
        }
    }
}

/** Several months, one point or bar each. [plan] is the monthly plan (0: none). */
@Composable
fun MonChart(v: MonView, plan: Double, money: (Double) -> String, short: (Double) -> String, key: Any) {
    val p = LocalPal.current
    val (idx, setIdx) = rememberScrub()
    val b = v.buckets; val n = b.size
    val prog = drawIn(key to p.skin)
    val sel = if (idx < 0) -1 else idx.coerceIn(0, n - 1)
    val read = if (sel < 0) null else b[sel].let { B ->
        val note = if (B.current) "so far" else if (B.part) "part of the month" else ""
        readout(buildList { add(B.name to false); add(money(B.total) to true); if (note.isNotEmpty()) add(note to false) })
    }
    val density = LocalDensity.current
    var wPx by remember { androidx.compose.runtime.mutableFloatStateOf(0f) }
    val W = with(density) { wPx.toDp().value }
    val step = if (n > 0) W / n else 0f
    fun X(i: Int) = (i + .5f) * step
    val max = (maxOf(plan, b.maxOfOrNull { it.total } ?: 0.0) * 1.1).let { if (it <= 0) 1.0 else it }
    Column(Modifier.fillMaxWidth().padding(top = 24.dp)) {
        val H = if (p.skin == Skin.CHIT) 96f else 128f
        Box(Modifier.scrub(n, setIdx).fillMaxWidth().height(H.dp).onSizeChanged { wPx = it.width.toFloat() }) {
            if (W > 0) {
                if (p.skin == Skin.CHIT) {
                    val ay = (H - plan / max * H).toFloat()
                    Canvas(Modifier.fillMaxWidth().height(H.dp)) {
                        val k = density.density; val bw = minOf(28f, step * .56f)
                        b.forEachIndexed { i, B ->
                            val h = maxOf(4f, (B.total / max * H).toFloat())
                            val base = when { B.current -> 1f; B.part -> .16f; plan > 0 && B.total > plan -> .82f; else -> .3f }
                            val a = if (sel < 0) base else kotlin.math.abs(i - sel).let { d -> if (d == 0) 1f else if (d <= 1) .45f else .22f }
                            val t = ((prog * (n + 4) - i * .5f) / 4f).coerceIn(0f, 1f)
                            val hh = h * EOut.transform(t)
                            val r = minOf(bw / 2, 8f)
                            drawRoundRect(if (B.current) p.acc else p.ink.copy(alpha = p.ink.alpha * a), Offset((X(i) - bw / 2) * k, (H - hh) * k),
                                Size(bw * k, hh * k), CornerRadius(r * k))
                            if (B.current && p.tdStroke != null) drawRoundRect(p.tdStroke, Offset((X(i) - bw / 2) * k, (H - hh) * k),
                                Size(bw * k, hh * k), CornerRadius(r * k), style = Stroke(1.5f * k))
                        }
                        if (plan > 0) drawLine(p.ink2, Offset(0f, ay * k), Offset(size.width, ay * k), 1f * k,
                            pathEffect = PathEffect.dashPathEffect(floatArrayOf(3f * k, 4f * k)))
                    }
                    if (plan > 0) PlanLabel(short(plan), ay)
                } else {
                    fun Y(x: Double) = (H - 4 - x / max * (H - 8)).toFloat()
                    val py = Y(plan)
                    val lastFull = if (b.last().current && n > 1) n - 2 else n - 1
                    Canvas(Modifier.fillMaxWidth().height(H.dp)) {
                        val k = density.density
                        if (plan > 0) drawLine(p.ink3, Offset(0f, py * k), Offset(size.width, py * k), 1f * k,
                            pathEffect = PathEffect.dashPathEffect(floatArrayOf(2f * k, 4f * k)))
                        val path = Path().apply { for (i in 0..lastFull) if (i == 0) moveTo(X(i) * k, Y(b[i].total) * k) else lineTo(X(i) * k, Y(b[i].total) * k) }
                        val drawn = if (prog >= 1f) path else Path().also { seg ->
                            val pm = PathMeasure(); pm.setPath(path, false); pm.getSegment(0f, pm.length * prog, seg, true) }
                        drawPath(drawn, p.ink, style = Stroke(3f * k, cap = StrokeCap.Round, join = StrokeJoin.Round))
                        if (lastFull < n - 1 && prog >= 1f) drawLine(p.ink3, Offset(X(n - 2) * k, Y(b[n - 2].total) * k), Offset(X(n - 1) * k, Y(b[n - 1].total) * k),
                            2f * k, StrokeCap.Round, PathEffect.dashPathEffect(floatArrayOf(3f * k, 5f * k)))
                        b.forEachIndexed { i, B ->
                            if (B.current) return@forEachIndexed
                            val show = ((prog * 1.3f - i * .03f) > .7f)
                            if (!show) return@forEachIndexed
                            val c = Offset(X(i) * k, Y(B.total) * k)
                            if (B.part) { drawCircle(p.bg, 3.5f * k, c); drawCircle(p.ink, 3.5f * k, c, style = Stroke(2f * k)) }
                            else drawCircle(p.ink, 3.5f * k, c)
                        }
                        if (sel >= 0) drawLine(p.ink2, Offset(X(sel) * k, 0f), Offset(X(sel) * k, size.height), 1f * k)
                    }
                    if (plan > 0) PlanLabel(short(plan), py)
                    if (b.last().current) {
                        val a by animateFloatAsState((if (prog > .95f) 1f else 0f) * if (sel >= 0) .45f else 1f, tween(200), label = "mdot")
                        Dot(X(n - 1), Y(b.last().total), 14.dp, p.acc, p.bg, p.dotRing, a)
                    }
                    if (sel >= 0) Dot(X(sel), Y(b[sel].total), 10.dp, p.ink, p.bg, null, 1f)
                }
            }
        }
        // Month labels: every month, or every other when they would crowd (the newest always shown).
        Box(Modifier.fillMaxWidth().padding(top = 8.dp).heightIn(min = 24.dp), contentAlignment = Alignment.CenterStart) {
            val restA by animateFloatAsState(if (read == null) 1f else 0f, tween(160), label = "maxis")
            val every = if (step < 28) 2 else 1
            Box(Modifier.fillMaxWidth().height(24.dp).graphicsLayer { alpha = restA }) {
                b.forEachIndexed { i, B ->
                    if ((n - 1 - i) % every != 0) return@forEachIndexed
                    CenteredAt(X(i)) { ZText(B.label, zStyle(p.skin, 12f, p.ink3, tabular = true), maxLines = 1) }
                }
            }
            if (read != null) Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                ZText(read, zStyle(p.skin, 13f, p.ink, tabular = true), maxLines = 1)
            }
        }
    }
}

/** "₹60K plan" at the right end, 24 above the plan line. */
@Composable
private fun PlanLabel(text: String, py: Float) {
    val p = LocalPal.current
    Box(Modifier.fillMaxWidth().offset(y = (py - 24).dp), contentAlignment = Alignment.TopEnd) {
        ZText("$text plan", zStyle(p.skin, 12f, p.ink2), maxLines = 1)
    }
}

/** Places [content] centred horizontally on [x] dp and vertically in the parent. */
@Composable
private fun CenteredAt(x: Float, content: @Composable () -> Unit) {
    androidx.compose.ui.layout.Layout(content, Modifier.fillMaxWidth().height(24.dp)) { ms, c ->
        val pl = ms.first().measure(c.copy(minWidth = 0, minHeight = 0))
        layout(c.maxWidth, c.maxHeight) { pl.place((x * density - pl.width / 2f).toInt(), (c.maxHeight - pl.height) / 2) }
    }
}
