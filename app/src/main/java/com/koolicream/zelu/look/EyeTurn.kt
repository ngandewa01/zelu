package com.koolicream.zelu

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import kotlinx.coroutines.delay

private val turnIn = CubicBezierEasing(0.55f, 0f, 1f, 0.45f)

/** An amount as the eye is pressed: it turns over once, one amount after another down the page. [hidden]: which side shows now. */
internal class EyeTurn(val hidden: Boolean, val modifier: Modifier)

/** [order]: how far down the page this amount is, 0 for the first. */
@Composable internal fun rememberEyeTurn(order: Int): EyeTurn {
    val wanted = Privacy.hideBalance; val still = rememberReduceMotion()
    var hidden by remember { mutableStateOf(wanted) }
    val angle = remember { Animatable(0f) }
    LaunchedEffect(wanted) {
        if (wanted == hidden) { angle.snapTo(0f); return@LaunchedEffect }
        if (!still) { delay(order.coerceIn(0, 14) * 18L); angle.animateTo(90f, tween(110, easing = turnIn)) }
        hidden = wanted
        if (!still) { angle.snapTo(-90f); angle.animateTo(0f, tween(180, easing = Look.easeOut)) }
    }
    return EyeTurn(hidden, Modifier.graphicsLayer { rotationX = angle.value })
}
