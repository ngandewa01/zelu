package com.koolicream.zelu

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import kotlin.math.max
import kotlin.math.min

// Parts of the pages that open from a row, and of an opened category: the white row card, three figures, a bar for each month.

/** The white card rows stand in. */
@Composable internal fun RowCard(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    val c = Look.colors
    Column(modifier.fillMaxWidth().raised(RoundedCornerShape(28.dp), c.low, c.card).padding(horizontal = 12.dp, vertical = 8.dp), content = content)
}

/**
 * Three figures side by side, without boxes. [even] gives each a third (a category, an event); otherwise the outer two take what
 * they need and the middle one the rest (a shop: Visits, Spent, Last), a size larger. A figure is drawn smaller rather than cut.
 */
@Composable internal fun ThreeFigures(facts: List<Pair<String, String>>, modifier: Modifier = Modifier, even: Boolean = true) {
    val c = Look.colors; val wide = LocalConfiguration.current.screenWidthDp
    val size = if (even) (wide * 0.052f).coerceIn(18f, 22f) else (wide * 0.056f).coerceIn(19f, 24f)
    Row(modifier.fillMaxWidth(), Arrangement.spacedBy(16.dp)) {
        facts.forEachIndexed { i, (name, value) ->
            Column((if (even || i == 1) Modifier.weight(1f) else Modifier).semantics(mergeDescendants = true) { }) {
                Text(name, color = c.ink2, style = Look.text(13f), maxLines = 1)
                FitText(value, c.ink, androidx.compose.ui.unit.TextUnit(size, androidx.compose.ui.unit.TextUnitType.Sp), fontWeight = FontWeight.SemiBold,
                    style = Look.text(size, FontWeight.SemiBold, Look.fonts.figure, spacing = (-0.01f).em, even = value.startsWith("₹")), minScale = 0.5f, modifier = Modifier.padding(top = 4.dp))
            }
        }
    }
}

/** One month's bar. [heading] is where a running month is going, drawn as a dashed outline; [spoken] is read out loud. */
internal class MonthBar(val label: String, val value: Double, val current: Boolean = false, val heading: Double = value, val spoken: String = "")

/**
 * A bar for each month, on the bare page: 120 high, this month in the accent. [top] is the value at the top of the chart and [air]
 * the space kept above it. Tapping a month calls [onPick]; with one [picked] the others step back. [usual] draws a dashed line.
 */
@Composable internal fun MonthBars(bars: List<MonthBar>, top: Double, caption: AnnotatedString, picked: Int?, playKey: Any, modifier: Modifier = Modifier, usual: Double = 0.0, air: Dp = 16.dp,
                                   /** A monthly limit, drawn dotted like Home's plan line and named on it ([limitWord], "₹8K limit"). */ limit: Double = 0.0, limitWord: String? = null, onPick: (Int) -> Unit) {
    val c = Look.colors; val still = rememberReduceMotion()
    val clock = remember(playKey) { Animatable(if (still) GROWN else 0f) }
    LaunchedEffect(clock) { if (!still) clock.animateTo(GROWN, tween(GROWN.toInt(), easing = LinearEasing)) }
    val pick by rememberUpdatedState(onPick)
    val seen = bars.mapIndexed { i, b -> animateFloatAsState(if (b.value <= 0.0) 0.18f else if (picked == i) 1f else if (picked != null) 0.22f else if (b.current) 1f else 0.82f, tween(180), label = "bar") }
    Column(modifier.fillMaxWidth()) {
        Text(evenAmounts(caption), color = c.ink2, style = Look.text(14f), modifier = Modifier.padding(bottom = 12.dp).heightIn(min = 20.dp))
        val measurer = rememberTextMeasurer(); val word = if (usual > 0) measurer.measure("Usual", Look.text(11f, FontWeight.Medium)) else null
        val limitText = if (limit > 0 && limitWord != null) measurer.measure(limitWord, Look.text(12f)) else null
        Box(Modifier.fillMaxWidth()) {
            Canvas(Modifier.fillMaxWidth().height(122.dp).then(if (limitText != null) Modifier.semantics { contentDescription = limitWord!! } else Modifier).pointerInput(bars.size) { detectTapGestures { pick((it.x / size.width * bars.size).toInt().coerceIn(0, bars.size - 1)) } }) {
                val px = 1.dp.toPx(); val h = 120 * px; val step = size.width / bars.size; val bw = min(28 * px, step * 0.62f)
                fun high(v: Double) = (v / top).toFloat() * (h - air.toPx())
                bars.forEachIndexed { i, b ->
                    val x = i * step + (step - bw) / 2
                    if (b.heading > b.value) high(b.heading).let { fh -> drawRoundRect(c.ink2, Offset(x, h - fh), Size(bw, fh), CornerRadius(min(6 * px, bw / 2)),
                        Stroke(1.5f * px, pathEffect = PathEffect.dashPathEffect(floatArrayOf(4 * px, 3 * px))), alpha = 0.9f) }
                    if (b.value <= 0.0) { drawRoundRect(c.ink, Offset(x, h - 2 * px), Size(bw, 2 * px), CornerRadius(px), alpha = seen[i].value); return@forEachIndexed }
                    val full = max(4 * px, high(b.value)); val now = full * stage(clock.value, i * 30f, 520f)
                    if (now <= 0f) return@forEachIndexed
                    val o = Offset(x, h - now); val s = Size(bw, now); val r = CornerRadius(min(6 * px, min(bw, now) / 2))
                    drawRoundRect(if (b.current) c.accent else c.ink, o, s, r, alpha = seen[i].value)
                    if (b.current && c.barRing.alpha > 0f) drawRoundRect(c.barRing, o, s, r, Stroke(1.5f * px), alpha = seen[i].value)
                }
                if (word != null) { val y = h - high(usual)
                    drawLine(c.ink2, Offset(0f, y), Offset(size.width, y), 1.5f * px, pathEffect = PathEffect.dashPathEffect(floatArrayOf(4 * px, 4 * px)))
                    // The mock's place, 6 above the line; a little higher when this month's bar would end in the middle of the letters.
                    val bar = h - high(bars.last().value); val foot = (y - 6 * px).let { if (bar > it - 9 * px && bar < it + 2.5f * px) bar - 2.5f * px else it }
                    val at = Offset(size.width - word.size.width, foot - word.firstBaseline)
                    // The outline of where this month is heading may pass behind the word: it stops there, so the word can be read. The bar itself stays whole.
                    val gap = foot - 9 * px; val low = min(gap + 11 * px, bar - px)
                    if (low > gap) drawRect(c.page, Offset(at.x - 3 * px, gap), Size(word.size.width + 3 * px, low - gap))
                    drawText(word, c.ink2, at) }
                // The limit, as Home draws its plan: a fine dotted line, its amount just over it at the left, on the page's colour so a bar under it can't hide it.
                if (limitText != null) { val y = h - high(limit)
                    drawLine(c.ink3, Offset(0f, y), Offset(size.width, y), px, pathEffect = PathEffect.dashPathEffect(floatArrayOf(2 * px, 4 * px)))
                    val at = Offset(0f, (y - 6 * px - limitText.size.height).coerceAtLeast(0f))
                    drawRoundRect(c.page, Offset(at.x - 2 * px, at.y - px), Size(limitText.size.width + 8 * px, limitText.size.height + 2 * px), CornerRadius(4 * px))
                    drawText(limitText, c.ink2, Offset(at.x + 2 * px, at.y)) }
            }
            // The same months for a screen reader, one touch area each.
            Row(Modifier.matchParentSize()) { bars.forEachIndexed { i, b -> Box(Modifier.weight(1f).height(122.dp).semantics { contentDescription = b.spoken; role = Role.Button; selected = picked == i; onClick { pick(i); true } }) } }
        }
        val every = if (bars.size > 7) 2 else 1
        Row(Modifier.fillMaxWidth().padding(top = 8.dp)) { bars.forEachIndexed { i, b ->
            Text(if ((bars.size - 1 - i) % every == 0) b.label else "", color = c.ink3, style = Look.text(12f), textAlign = TextAlign.Center, maxLines = 1, softWrap = false, modifier = Modifier.weight(1f).clearAndSetSemantics { }) } }
    }
}

private const val GROWN = 900f
