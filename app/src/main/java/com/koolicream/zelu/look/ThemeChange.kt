package com.koolicream.zelu

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.ClipOp
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.hypot

/**
 * A change of theme, shown as in the mock: light and dark spread as a circle from the switch, the other theme fades in over
 * the whole screen. The page is caught as a picture just before the change, and that picture then gives way to the new page.
 */
internal object ThemeChange {
    /** The strip under the page keeps the old page's colour until the change has reached it (Android 14 and older paint it themselves). */
    internal var strip by mutableStateOf<Pair<Color, Boolean>?>(null)
    /** The same for the strip behind the clock, only until the new page has been drawn. */
    internal var topStrip by mutableStateOf<Pair<Color, Boolean>?>(null)
    /** The two strips while the Add sheet covers the page: dimmed behind the clock, the sheet's own colour at the bottom. */
    internal var sheetStrips by mutableStateOf<Pair<Color, Color>?>(null)
    internal var stage: ((Offset?, () -> Unit) -> Unit)? = null
    /** [from]: the middle of the control pressed, for the circle; null fades. */
    fun run(from: Offset?, change: () -> Unit) { stage?.invoke(from, change) ?: change() }
}

/** The screen the change is shown on; put it on the outermost box. */
@Composable internal fun rememberThemeStage(): Modifier {
    val layer = rememberGraphicsLayer(); val scope = rememberCoroutineScope(); val still by rememberUpdatedState(rememberReduceMotion())
    var old by remember { mutableStateOf<ImageBitmap?>(null) }
    var from by remember { mutableStateOf<Offset?>(null) }
    val k = remember { Animatable(1f) }
    DisposableEffect(Unit) {
        val mine: (Offset?, () -> Unit) -> Unit = { at, change ->
            scope.launch {
                val picture = try { layer.toImageBitmap() } catch (e: Exception) { CrashLog.warn("ThemeChange", e); null }
                from = if (still) null else at
                k.snapTo(0f); old = picture
                if (picture != null) { ThemeChange.strip = ZColor.Paper to ZTheme.dark; ThemeChange.topStrip = ThemeChange.strip
                    launch { repeat(2) { withFrameNanos { } }; ThemeChange.topStrip = null; delay(200); ThemeChange.strip = null } }
                change()
                k.animateTo(1f, tween(if (from != null) 480 else 340, easing = Look.easeOut))
                old = null
            }
        }
        ThemeChange.stage = mine
        onDispose { if (ThemeChange.stage === mine) ThemeChange.stage = null; ThemeChange.strip = null; ThemeChange.topStrip = null }
    }
    return Modifier.drawWithContent {
        layer.record { this@drawWithContent.drawContent() }
        drawLayer(layer)
        old?.let { picture ->
            val at = from
            if (at == null) drawImage(picture, alpha = 1f - k.value)
            else {
                val far = hypot(maxOf(at.x, size.width - at.x), maxOf(at.y, size.height - at.y))
                clipPath(Path().apply { addOval(Rect(at, far * k.value)) }, ClipOp.Difference) { drawImage(picture) }
            }
        }
    }
}
