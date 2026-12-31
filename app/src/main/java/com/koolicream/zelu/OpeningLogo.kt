package com.koolicream.zelu

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp

/** True once Home, or whatever else opens first, has everything it shows. Until then the logo stands over it. */
internal object Opening { var done by mutableStateOf(false) }

/** The phone's own launch logo: the mark on its round ground, [r] wide each way. The mark sits on the icon's 240 wide grid. */
internal fun DrawScope.roundLogo(at: Offset, r: Float) {
    drawCircle(Color(ZeluMark.TOP), r, at)
    val k = r / 80f * 240f / 108f
    ZeluMark.LINES.forEach { (col, p) ->
        val line = Path().apply { for (i in p.indices step 2) { val x = at.x + (p[i] - 36f) * k; val y = at.y + (p[i + 1] - 36f) * k; if (i == 0) moveTo(x, y) else lineTo(x, y) } }
        drawPath(line, Color(col), style = Stroke(ZeluMark.STROKE * k, cap = StrokeCap.Round, join = StrokeJoin.Round))
    }
}

/** The same logo in the same place as the phone's launch screen, standing over Home while Home gets ready, so no empty page or dark
 *  moment comes between the two. It lets no touch through to what can't be seen yet. */
@Composable internal fun OpeningLogo() {
    val still = noMotion(); val seen = remember { Animatable(1f) }; var gone by remember { mutableStateOf(Opening.done) }
    LaunchedEffect(Opening.done) { if (Opening.done) { if (!still) seen.animateTo(0f, tween(160)); gone = true } else { seen.snapTo(1f); gone = false } }
    if (gone) return
    val window = LocalView.current; var top by remember { mutableFloatStateOf(0f) }
    Canvas(Modifier.fillMaxSize().onGloballyPositioned { top = it.positionInWindow().y }.graphicsLayer { alpha = seen.value }.background(Look.colors.page)
        .pointerInput(Unit) { awaitPointerEventScope { while (true) awaitPointerEvent().changes.forEach { it.consume() } } }) {
        roundLogo(Offset(size.width / 2, window.height / 2f - top), 80.dp.toPx())
    }
}
