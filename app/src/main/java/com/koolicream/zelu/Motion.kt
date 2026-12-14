package com.koolicream.zelu

import android.os.SystemClock
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.IndicationNodeFactory
import androidx.compose.foundation.interaction.InteractionSource
import androidx.compose.foundation.interaction.PressInteraction
import androidx.compose.material3.ripple
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.graphics.drawscope.ContentDrawScope
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.node.DelegatableNode
import androidx.compose.ui.node.DelegatingNode
import androidx.compose.ui.node.DrawModifierNode
import androidx.compose.ui.node.invalidateDraw
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** Zelu's motion: fast start, soft landing. Used for every UI move; linear is kept only for progress and loops. */
val ZEaseOut = CubicBezierEasing(0.2f, 0f, 0f, 1f)

/** Everything tappable shrinks a little while pressed and springs back on release, with the usual ripple on top.
 *  Small things (buttons, chips) go to 96%; wide rows move at most ~6dp a side, so a full-width row doesn't jump. */
object PressScale : IndicationNodeFactory {
    private val rippleFactory = ripple()
    override fun create(interactionSource: InteractionSource): DelegatableNode = Node(interactionSource, rippleFactory.create(interactionSource))
    override fun equals(other: Any?) = other === this
    override fun hashCode() = 7

    private class Node(val src: InteractionSource, rippleNode: DelegatableNode) : DelegatingNode(), DrawModifierNode {
        private val p = Animatable(0f)
        init { delegate(rippleNode) }
        override fun onAttach() {
            coroutineScope.launch {
                src.interactions.collect { i ->
                    val to = when (i) { is PressInteraction.Press -> 1f; is PressInteraction.Release, is PressInteraction.Cancel -> 0f; else -> return@collect }
                    launch {
                        p.animateTo(to, if (to == 1f) tween(90, easing = ZEaseOut) else spring(dampingRatio = 0.45f, stiffness = Spring.StiffnessMediumLow)) { invalidateDraw() }
                    }
                }
            }
        }
        override fun ContentDrawScope.draw() {
            val v = p.value
            if (v == 0f || size.width <= 0f) { drawContent(); return }
            val shrink = minOf(0.04f, 12.dp.toPx() / size.width)
            val s = 1f - shrink * v
            scale(s, s) { this@draw.drawContent() }
        }
    }
}

/** Rows that arrive together when a screen opens come in one after another (40 ms apart, first 12 only); rows that
 *  scroll in later just appear. [mark] is called when the page or tab changes. */
object Stagger {
    private var t0 = 0L
    private var n = 0
    fun mark() { t0 = SystemClock.uptimeMillis(); n = 0 }
    fun slot(): Int = if (SystemClock.uptimeMillis() - t0 < 500 && n < 12) n++ else -1
}

fun Modifier.staggerIn(): Modifier = composed {
    val slot = remember { Stagger.slot() }
    if (slot < 0) return@composed this
    val a = remember { Animatable(0f) }
    LaunchedEffect(Unit) { delay(slot * 40L); a.animateTo(1f, tween(260, easing = ZEaseOut)) }
    graphicsLayer { alpha = a.value; translationY = (1f - a.value) * 12.dp.toPx() }
}
