package com.koolicream.zelu

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay

/** How a duotone icon's colour fill moves in: from the bottom up, dropping in, or popping in. */
internal enum class PhMove { RISE, DROP, POP }

/**
 * A Phosphor duotone icon on a soft tile of its colour. The outline stays still; the colour fill moves in
 * when it first shows and again each time [play] changes. Reduced motion: shown at once.
 */
@Composable internal fun PhTile(
    icon: PhIcon, color: Color, move: PhMove, play: Any?, delayMs: Int = 0,
    tileSize: Dp = 52.dp, iconSize: Dp = 24.dp, corner: Dp = 18.dp, tileColor: Color? = null, once: Boolean = false,
) {
    // [once]: the fill plays the first time this [play] shows in this run of the app, not again each time a list
    // scrolls it back into view.
    val seen = once && play != null && play in PhPlayed.keys
    val p = remember { Animatable(if (seen) 1f else 0f) }
    val still = rememberReduceMotion()
    LaunchedEffect(play) {
        if (still || (once && play != null && play in PhPlayed.keys)) { p.snapTo(1f); return@LaunchedEffect }
        p.snapTo(0f); delay(delayMs.toLong()); p.animateTo(1f, tween(500, easing = ZEaseOut))
        if (once && play != null) PhPlayed.keys.add(play)
    }
    Box(Modifier.size(tileSize).clip(RoundedCornerShape(corner)).background(tileColor ?: color.copy(alpha = 0.16f).compositeOver(ZColor.Card)),
        contentAlignment = Alignment.Center) {
        Box(Modifier.size(iconSize)) {
            val v = p.value
            Icon(icon.tone, null, tint = color, modifier = Modifier.fillMaxSize()
                .graphicsLayer {
                    when (move) {
                        PhMove.DROP -> { translationY = -(1 - v) * size.height * 0.25f; alpha = v }
                        PhMove.POP -> { scaleX = 0.4f + 0.6f * v; scaleY = 0.4f + 0.6f * v; alpha = v }
                        PhMove.RISE -> {}
                    }
                }
                .drawWithContent { if (move == PhMove.RISE) clipRect(top = size.height * (1 - v)) { this@drawWithContent.drawContent() } else drawContent() })
            Icon(icon.line, null, tint = ZColor.Ink, modifier = Modifier.fillMaxSize())
        }
    }
}

/** The [PhTile] fills that have already played, for [PhTile]'s once. */
internal object PhPlayed { val keys: MutableSet<Any> = java.util.Collections.synchronizedSet(HashSet()) }

private fun Color.compositeOver(bg: Color): Color {
    val a = alpha
    return Color(red * a + bg.red * (1 - a), green * a + bg.green * (1 - a), blue * a + bg.blue * (1 - a), 1f)
}

/** True when the phone asks for less motion (animator duration scale 0). */
@Composable internal fun rememberReduceMotion(): Boolean {
    val ctx = androidx.compose.ui.platform.LocalContext.current
    return remember { android.provider.Settings.Global.getFloat(ctx.contentResolver, android.provider.Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f }
}
