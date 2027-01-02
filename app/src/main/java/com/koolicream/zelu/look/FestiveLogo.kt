package com.koolicream.zelu

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import kotlin.math.cos
import kotlin.math.sin

// The "zelu." at the top of Home, as old Zelu's top bar had it at the turn of the year: a small cap on the z at Christmas (20 to 26 Dec),
// and around New Year (27 Dec to 3 Jan) a short burst of sparks by the dot on the first open of the day, then two small still sparks.
// Drawn in the look's own colours (rust and paper for the cap, amber for the sparks), in light and dark. Nothing on other days.

@Composable internal fun ZeluWord(narrow: Boolean) {
    val c = Look.colors; val mode = NewYear.festive(Dates.today())
    var laid by remember { mutableStateOf<TextLayoutResult?>(null) }
    val cap = if (ZTheme.dark) Color(0xFFEE9A6C) else Color(0xFFA8400D); val band = if (ZTheme.dark) Color(0xFFF3F3EC) else Color(0xFFFFFFFF)
    Row(Modifier.semantics(mergeDescendants = true) { contentDescription = "Zelu"; heading() }.then(if (mode != 0) Modifier.testTag("festive-" + mode) else Modifier)) {
        Text("zelu", color = c.ink, style = Look.text(if (narrow) 24f else 26f, FontWeight.SemiBold, Look.fonts.word, spacing = (-0.01f).em), maxLines = 1, softWrap = false, onTextLayout = { laid = it },
            modifier = Modifier.alignByBaseline().then(if (mode == 1) Modifier.drawWithContent { drawContent(); laid?.let { santaCap(it, cap, band) } } else Modifier))
        Spacer(Modifier.width(2.dp))
        Box7(mode == 2)
    }
}

/** The dot of "zelu.", and at New Year its sparks. */
@Composable private fun RowScope.Box7(sparks: Boolean) {
    val c = Look.colors; val still = noMotion(); val ctx = LocalContext.current; val amber = c.accent
    val play = remember { sparks && !still && NewYear.fireworksToday(ctx, Dates.today()) }
    val t = remember { Animatable(if (play) 0f else 1f) }
    LaunchedEffect(play) { if (play) t.animateTo(1f, tween(1800, easing = LinearEasing)) }
    androidx.compose.foundation.layout.Box(Modifier.alignBy { it.measuredHeight }.size(7.dp).then(if (sparks) Modifier.drawBehind { sparks(t.value, amber) } else Modifier).background(c.ink, CircleShape))
}

/** A small cap sitting a little askew on the z: a soft point, a band, and a bobble, about the z's own width. */
private fun DrawScope.santaCap(l: TextLayoutResult, cap: Color, band: Color) {
    if (l.layoutInput.text.isEmpty()) return
    val z = l.getBoundingBox(0); val base = l.getLineBaseline(0)
    val em = l.layoutInput.style.fontSize.toPx(); val top = base - em * 0.5f   // the top of a small letter
    val w = z.width * 1.05f; val h = w * 0.82f; val left = z.left + (z.width - w) / 2 + w * 0.04f
    rotate(-14f, Offset(left + w / 2, top)) {
        val p = Path().apply { moveTo(left + w * 0.06f, top - h * 0.12f); cubicTo(left + w * 0.2f, top - h * 0.9f, left + w * 0.72f, top - h * 1.05f, left + w * 1.02f, top - h * 0.62f)
            lineTo(left + w * 0.92f, top - h * 0.14f); close() }
        drawPath(p, cap)
        drawRoundRect(band, Offset(left - w * 0.04f, top - h * 0.24f), Size(w * 1.04f, h * 0.26f), CornerRadius(h * 0.13f))
        drawRoundRect(cap.copy(alpha = 0.35f), Offset(left - w * 0.04f, top - h * 0.24f), Size(w * 1.04f, h * 0.26f), CornerRadius(h * 0.13f), style = androidx.compose.ui.graphics.drawscope.Stroke(0.6.dp.toPx()))
        drawCircle(band, h * 0.13f, Offset(left + w * 1.04f, top - h * 0.58f))
    }
}

/** At [t] 0 to 1 two bursts open up and fade by the dot; after that, two small still sparks stay above it. */
private fun DrawScope.sparks(t: Float, amber: Color) {
    val k = 1.dp.toPx(); val mid = Offset(size.width / 2, size.height / 2)
    if (t < 1f) listOf(Triple(Offset(13f, -16f), 0f, 11f), Triple(Offset(27f, -6f), 0.28f, 8f)).forEach { (at, wait, reach) ->
        val f = ((t - wait) / 0.7f).coerceIn(0f, 1f); if (f <= 0f || f >= 1f) return@forEach
        val o = mid + at * k; val r = reach * k * (0.35f + 0.65f * f)
        for (i in 0 until 8) { val a = i / 8f * 6.2832f; val dir = Offset(cos(a), sin(a))
            drawLine(amber.copy(alpha = 1f - f), o + dir * (r * 0.55f), o + dir * r, 1.4f * k, StrokeCap.Round) }
    }
    val rest = ((t - 0.75f) / 0.25f).coerceIn(0f, 1f); if (rest <= 0f) return
    star(mid + Offset(12f, -13f) * k, 3.4f * k, amber.copy(alpha = rest)); star(mid + Offset(19f, -4f) * k, 2.2f * k, amber.copy(alpha = rest * 0.8f))
}

/** A four-pointed spark. */
private fun DrawScope.star(o: Offset, r: Float, color: Color) {
    val p = Path().apply { moveTo(o.x, o.y - r); quadraticBezierTo(o.x, o.y, o.x + r, o.y); quadraticBezierTo(o.x, o.y, o.x, o.y + r)
        quadraticBezierTo(o.x, o.y, o.x - r, o.y); quadraticBezierTo(o.x, o.y, o.x, o.y - r); close() }
    drawPath(p, color)
}
