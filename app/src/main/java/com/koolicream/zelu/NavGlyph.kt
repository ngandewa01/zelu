package com.koolicream.zelu

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ReceiptLong
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.People
import androidx.compose.material.icons.outlined.PieChart
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.unit.dp

// Tab icons: a grey outline when not chosen. When chosen, the filled icon acts out what it is, once, in ~0.4 s with
// a soft stop: Home's roof settles as the walls rise, Spend's slice swings into the pie, Payees' second person steps
// in, Dues' bill prints down and its lines write in. With animations off it is simply filled.
private fun p(d: String) = PathParser().parsePathString(d).toPath()
private val HOME_BODY = p("M5.5 11.6 12 6.4l6.5 5.2V20h-4v-5.5h-5V20h-4z")
private val HOME_ROOF = p("M2.6 11.4 12 3.8l9.4 7.6")
private val PIE_BIG = p("M11 3.1A9 9 0 1 0 20.9 13H11z")
private val PIE_WEDGE = p("M13 3.1V11h7.9A9 9 0 0 0 13 3.1z")
private val PPL_BACK = p("M16.8 6.1a2.9 2.9 0 1 1 0 5.8a2.9 2.9 0 1 1 0-5.8zM16.5 13.6c2.9.1 4.6 2 5 5.9h-4.3c-.2-2.3-.9-4.4-.7-5.9z")
private val PPL_FRONT = p("M9 4.9a3.6 3.6 0 1 1 0 7.2a3.6 3.6 0 1 1 0-7.2zM2.5 19.5c.5-3.8 3.2-5.8 6.5-5.8s6 2 6.5 5.8z")
private val BILL = p("M6 3h12v18l-3-2-3 2-3-2-3 2z")

private fun seg(t: Float, a: Float) = ((t - a) / (1f - a)).coerceIn(0f, 1f)

@Composable internal fun NavGlyph(tab: Tab, on: Boolean, tint: Color) {
    val prog = remember { Animatable(if (on) 1f else 0f) }
    val still = noMotion()
    LaunchedEffect(on) {
        if (!on) prog.snapTo(0f)
        else if (still) prog.snapTo(1f)
        else { prog.snapTo(0f); prog.animateTo(1f, tween(380, easing = ZEaseOut)) }
    }
    if (!on) {
        val icon = when (tab) {
            Tab.LEDGER -> Icons.Outlined.Home; Tab.SPEND -> Icons.Outlined.PieChart
            Tab.PAYEES -> Icons.Outlined.People; else -> Icons.AutoMirrored.Outlined.ReceiptLong
        }
        Icon(icon, null, tint = tint, modifier = Modifier.size(24.dp)); return
    }
    val paper = ZColor.Card
    Canvas(Modifier.size(24.dp)) {
        val u = size.width / 24f
        scale(u, u, pivot = Offset.Zero) { parts(tab, prog.value, tint, paper) }
    }
}

private fun DrawScope.parts(tab: Tab, t: Float, c: Color, paper: Color) {
    when (tab) {
        Tab.LEDGER -> {
            scale(1f, 0.4f + 0.6f * t, pivot = Offset(12f, 20f)) { drawPath(HOME_BODY, c, alpha = 0.3f + 0.7f * t) }
            translate(top = -4f * (1 - t)) {
                drawPath(HOME_ROOF, c, alpha = t, style = Stroke(2.2f, cap = StrokeCap.Round, join = StrokeJoin.Round))
            }
        }
        Tab.SPEND -> {
            scale(0.82f + 0.18f * t, pivot = Offset(12f, 12f)) { drawPath(PIE_BIG, c) }
            rotate(-80f * (1 - t), pivot = Offset(12f, 12f)) { drawPath(PIE_WEDGE, c, alpha = t) }
        }
        Tab.PAYEES -> {
            val k = seg(t, 0.25f)
            translate(left = -5f * (1 - k)) { drawPath(PPL_BACK, c, alpha = k) }
            scale(0.82f + 0.18f * t, pivot = Offset(9f, 20f)) { drawPath(PPL_FRONT, c) }
        }
        else -> {
            translate(top = -3f * (1 - t)) { clipRect(0f, 0f, 24f, 3f + 19f * t) { drawPath(BILL, c) } }
            val l1 = seg(t, 0.35f); val l2 = seg(t, 0.5f)
            if (l1 > 0f) drawLine(paper, Offset(9f, 8f), Offset(9f + 6f * l1, 8f), 1.8f, StrokeCap.Round)
            if (l2 > 0f) drawLine(paper, Offset(9f, 12f), Offset(9f + 4f * l2, 12f), 1.8f, StrokeCap.Round)
        }
    }
}
