package com.koolicream.zelu

// The 24-hour clock Zelu keeps (from the Rhythm concept): noon at the top, midnight at the bottom, clockwise. The day
// shows as a light arc on a darker night band, with an hour mark every hour and four printed hours. The Settings
// display and the Alerts dial draw the same clock; Alerts adds a drag handle for each timed alert.

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlin.math.PI
import kotlin.math.acos
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.tan

internal object DayClock {
    /** The angle of hour [h] on the clock, noon at 0, in degrees clockwise. */
    fun angle(h: Float) = (h - 12f) * 15f
    fun at(cx: Float, cy: Float, r: Float, h: Float): Offset { val a = angle(h) * PI.toFloat() / 180f; return Offset(cx + r * sin(a), cy - r * cos(a)) }
    /** The hour a point lies at, snapped to 15 minutes. */
    fun hourAt(cx: Float, cy: Float, x: Float, y: Float): Float {
        val deg = Math.toDegrees(kotlin.math.atan2((x - cx).toDouble(), (cy - y).toDouble())).toFloat()
        var h = 12f + deg / 15f; h = ((h % 24f) + 24f) % 24f
        return (Math.round(h * 4f) / 4f) % 24f
    }

    /** "9 PM", "9:15 PM", as the mock writes a time. */
    fun fmt(h: Float): String {
        var hh = h.toInt(); var mm = Math.round((h - hh) * 60f)
        if (mm == 60) { hh = (hh + 1) % 24; mm = 0 }
        hh = ((hh % 24) + 24) % 24
        val ap = if (hh < 12) "AM" else "PM"; val h12 = if (hh % 12 == 0) 12 else hh % 12
        return if (mm != 0) "%d:%02d %s".format(h12, mm, ap) else "$h12 $ap"
    }
    /** "9:01", the clock reading without AM or PM. */
    fun clock(h: Float): String { var hh = h.toInt(); var mm = Math.round((h - hh) * 60f); if (mm == 60) { hh++; mm = 0 }; return "%d:%02d".format(if (hh % 12 == 0) 12 else hh % 12, mm) }

    fun hourOf(ms: Long): Float { val c = java.util.Calendar.getInstance(Dates.IST); c.timeInMillis = ms; return c.get(java.util.Calendar.HOUR_OF_DAY) + c.get(java.util.Calendar.MINUTE) / 60f }
    fun now(): Float = hourOf(System.currentTimeMillis())

    /**
     * Sunrise and sunset in India time for [date], worked out for the middle of India (17.4° N, 78.5° E), close enough
     * for a drawing of the day. The usual short formula: the sun's tilt, the equation of time, and the sun's hour angle
     * at the horizon with refraction.
     */
    fun sun(date: String): Pair<Float, Float> {
        val n = Dates.parse(date).get(java.util.Calendar.DAY_OF_YEAR)
        val b = Math.toRadians(360.0 / 365.0 * (n - 81))
        val decl = Math.toRadians(23.44 * sin(b))
        val eot = 9.87 * sin(2 * b) - 7.53 * cos(b) - 1.5 * sin(b)
        val lat = Math.toRadians(17.4)
        val cosH = (cos(Math.toRadians(90.833)) - sin(lat) * sin(decl)) / (cos(lat) * cos(decl))
        val hDeg = Math.toDegrees(acos(cosH.coerceIn(-1.0, 1.0)))
        val noon = 12.0 + (82.5 - 78.5) / 15.0 - eot / 60.0
        return (noon - hDeg / 15.0).toFloat() to (noon + hDeg / 15.0).toFloat()
    }
}

/** Something drawn inside the clock: a glyph at an hour, on a circle of [r] (in dp from the centre). */
internal class ClockMark(val h: Float, val r: Float, val glyph: Glyph, val size: Float, val shown: Float = 1f)

/** A drag handle on the Alerts dial. */
internal class ClockHandle(val key: String, val h: Float, val glyph: Glyph, val on: Boolean, val selected: Boolean, val dragging: Boolean)

/**
 * The clock, [w] × [h] with its centre at ([cx], [cy]) and the band's middle at [r] (all in dp). [needle] is the needle's
 * angle in degrees; [quiet] draws it thin and grey (the Alerts dial, where amber belongs to the Next lamp).
 */
@Composable internal fun ClockDrawing(w: Dp, h: Dp, cx: Float, cy: Float, r: Float, band: Float, sunrise: Float, sunset: Float, needle: Float, quiet: Boolean,
                                      ticks: List<Float>, tickShown: Float, marks: List<ClockMark>, handles: List<ClockHandle> = emptyList(), dim: Boolean = false,
                                      modifier: Modifier = Modifier) {
    val c = deck
    val tm = rememberTextMeasurer()
    val label = dt(12f, FontWeight.Medium, 88, line = 1f, print = true)
    Canvas(modifier.size(w, h)) {
        val u = density
        val X = cx * u; val Y = cy * u; val R = r * u; val B = band * u
        val o = Offset(X, Y)
        val fade = if (dim) 0.35f else 1f
        drawCircle(c.night.copy(alpha = fade), R, o, style = Stroke(B))
        // the day's arc, sunrise to sunset
        val a0 = DayClock.angle(sunrise) - 90f; val sweep = (sunset - sunrise) * 15f
        drawArc(c.day.copy(alpha = fade), a0, sweep, false, Offset(X - R, Y - R), androidx.compose.ui.geometry.Size(R * 2, R * 2), style = Stroke(B))
        drawCircle(c.line.copy(alpha = c.line.alpha * fade), R + B / 2, o, style = Stroke(1f * u))
        for (i in 0 until 24) {
            val major = i % 6 == 0
            drawLine(c.line2.copy(alpha = c.line2.alpha * fade), DayClock.at(X, Y, R + B / 2 + 3 * u, i.toFloat()), DayClock.at(X, Y, R + B / 2 + (if (major) 9 else 6) * u, i.toFloat()), (if (major) 1.6f else 1f) * u)
        }
        val lr = R + B / 2 + 19 * u
        listOf(6f to "6 AM", 12f to "Noon", 18f to "6 PM", 0f to "12 AM").forEach { (hh, t) ->
            val p = DayClock.at(X, Y, lr, hh)
            val lay = tm.measure(t, label)
            drawText(lay, c.ink2.copy(alpha = fade), Offset(p.x - lay.size.width / 2f, p.y - lay.size.height / 2f))
        }
        ticks.forEach { t ->
            drawLine(c.ink2.copy(alpha = tickShown * fade), DayClock.at(X, Y, R - B / 2 + 2 * u, t), DayClock.at(X, Y, R + B / 2 - 2 * u, t), 2f * u, StrokeCap.Round)
        }
        marks.forEach { m ->
            if (m.shown > 0f) {
                val p = DayClock.at(X, Y, m.r * u, m.h)
                glyph(m.glyph, p, m.size * u * (0.6f + 0.4f * m.shown), c.ink.copy(alpha = m.shown * fade))
            }
        }
        rotate(needle, o) {
            val y1 = Y - R + B / 2 + 4 * u; val y2 = Y - R - B / 2 - 8 * u
            if (!quiet) drawLine(c.nedge, Offset(X, y1), Offset(X, y2), 5f * u, StrokeCap.Round)
            drawLine(if (quiet) c.ink2 else c.acc, Offset(X, y1), Offset(X, y2), (if (quiet) 2f else 3f) * u, StrokeCap.Round)
            val nr = (if (quiet) 4f else 5.5f) * u
            drawCircle(if (quiet) c.ink2 else c.acc, nr, Offset(X, Y - R))
            drawCircle(c.nedge, nr, Offset(X, Y - R), style = Stroke(2.5f * u))
        }
        handles.forEach { hd ->
            val p = DayClock.at(X, Y, R, hd.h)
            val alpha = if (hd.on) 1f else 0.3f
            if (hd.selected && hd.on) drawCircle(c.ink.copy(alpha = 0.4f), 18f * u, p, style = Stroke(2f * u))
            val k = if (hd.dragging) 1.15f else 1f
            if (hd.on) capCircle(p, 14f * u * k, c.key, c.cap) else drawCircle(c.key.copy(alpha = alpha), 14f * u * k, p)
            glyph(hd.glyph, p, 14f * u * k, c.ink.copy(alpha = alpha))
        }
    }
}
