package com.koolicream.zelu

import android.os.SystemClock
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.animateFloat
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
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.getValue
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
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

/** A drop-down menu that grows out of the button that opened it: it springs from that corner (right edge for a ⋮ on the
 *  right, left edge otherwise; from below if it opens upward) and shrinks back into it when closed. Drop-in for DropdownMenu. */
@androidx.compose.runtime.Composable
fun ZMenu(expanded: Boolean, onDismissRequest: () -> Unit, modifier: Modifier = Modifier,
          content: @androidx.compose.runtime.Composable androidx.compose.foundation.layout.ColumnScope.() -> Unit) {
    val state = remember { androidx.compose.animation.core.MutableTransitionState(false) }
    state.targetState = expanded
    if (!state.currentState && !state.targetState) return
    val origin = remember { androidx.compose.runtime.mutableStateOf(androidx.compose.ui.graphics.TransformOrigin(1f, 0f)) }
    val gap = with(androidx.compose.ui.platform.LocalDensity.current) { 4.dp.roundToPx() }
    val provider = remember {
        object : androidx.compose.ui.window.PopupPositionProvider {
            override fun calculatePosition(anchorBounds: androidx.compose.ui.unit.IntRect, windowSize: androidx.compose.ui.unit.IntSize,
                                           layoutDirection: androidx.compose.ui.unit.LayoutDirection, popupContentSize: androidx.compose.ui.unit.IntSize): androidx.compose.ui.unit.IntOffset {
                val right = anchorBounds.center.x > windowSize.width / 2
                val x = if (right) anchorBounds.right - popupContentSize.width else anchorBounds.left
                var y = anchorBounds.bottom + gap; var up = false
                if (y + popupContentSize.height > windowSize.height && anchorBounds.top - popupContentSize.height - gap >= 0) { y = anchorBounds.top - popupContentSize.height - gap; up = true }
                origin.value = androidx.compose.ui.graphics.TransformOrigin(if (right) 1f else 0f, if (up) 1f else 0f)
                return androidx.compose.ui.unit.IntOffset(x.coerceIn(0, maxOf(0, windowSize.width - popupContentSize.width)), y.coerceAtLeast(0))
            }
        }
    }
    androidx.compose.ui.window.Popup(popupPositionProvider = provider, onDismissRequest = onDismissRequest,
        properties = androidx.compose.ui.window.PopupProperties(focusable = true)) {
        val tr = androidx.compose.animation.core.rememberTransition(state, "menu")
        val sc by tr.animateFloat({ if (targetState) spring(dampingRatio = 0.72f, stiffness = Spring.StiffnessMedium) else tween(130, easing = ZEaseOut) }, "s") { if (it) 1f else 0.3f }
        val al by tr.animateFloat({ tween(if (targetState) 140 else 110) }, "a") { if (it) 1f else 0f }
        val shape = androidx.compose.foundation.shape.RoundedCornerShape(14.dp)
        androidx.compose.foundation.layout.Column(modifier
            .graphicsLayer { scaleX = sc; scaleY = sc; alpha = al; transformOrigin = origin.value }
            .shadow(8.dp, shape).clip(shape)
            .background(ZColor.Card, shape)
            .width(IntrinsicSize.Max).widthIn(min = 160.dp)
            .verticalScroll(androidx.compose.foundation.rememberScrollState())
            .padding(vertical = 6.dp), content = content)
    }
}

