package com.koolicream.zelu

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.Easing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.layout.positionOnScreen
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import kotlinx.coroutines.launch
import kotlin.math.max

// The page that grows out of the row you tapped: a payment, a shop, a bill, an event. Shared by Insights, Payments and Bills.
//
//   var open by remember { mutableStateOf<Rect?>(null) }
//   Row(Modifier.growsFrom { open = it }) { ... }                         // the row hands over where it is on the screen
//   open?.let { from -> RowPage(from, onClosed = { open = null }) {
//       PageTitle("Birthday party", "18–19 Dec", Modifier.rises(0)) { PageTile(LineIcons.CAT_FOOD, 56.dp) }
//       Column(Modifier.rises(1)) { ... }                                 // parts settle in one after another
//   } }

private val EaseIn = CubicBezierEasing(0.55f, 0f, 1f, 0.45f)

/** How far a part that starts at [from] ms and runs for [length] ms is, at [clock] ms. */
internal fun stage(clock: Float, from: Float, length: Float, easing: Easing = Look.easeOut): Float = easing.transform(((clock - from) / length).coerceIn(0f, 1f))

/** The part of it that can be seen, on the screen: the page's own window may start lower than the app's, so window places don't compare. */
private fun LayoutCoordinates.boundsOnScreen(): Rect { val w = boundsInWindow(); return w.translate(positionOnScreen() - positionInWindow()) }

/** A row that opens a [RowPage]: like [pressable], and the click is given the row's place on the screen. */
internal fun Modifier.growsFrom(scale: Float = 0.985f, label: String? = null, onClick: (Rect) -> Unit): Modifier = composed {
    val at = remember { arrayOf(Rect.Zero) }
    onGloballyPositioned { at[0] = it.boundsOnScreen() }.pressable(scale, label = label) { onClick(at[0]) }
}

@Stable internal class RowPageScope(private val clock: () -> Float, /** Shrinks the page back into its row, then calls onClosed. */ val close: () -> Unit) {
    /** The page's parts rise in one after another; [step] is 0 for the first. */
    fun Modifier.rises(step: Int): Modifier = graphicsLayer { val k = stage(clock(), 140f + step * 40f, 340f); alpha = k; translationY = 8.dp.toPx() * (1f - k) }
}

/**
 * @param from the tapped row on the screen ([growsFrom] gives it); null grows from the middle of the screen
 * @param playKey change it when the page shows something else, so its parts settle in again and it starts at the top
 * @param onBack asked first by Back and by the round button: true when it was handled inside the page
 * @param actions what stands at the right of the round Back button
 */
@Composable internal fun RowPage(from: Rect?, onClosed: () -> Unit, playKey: Any = Unit, onBack: () -> Boolean = { false },
                                 actions: @Composable RowScope.() -> Unit = {}, content: @Composable RowPageScope.() -> Unit) {
    val still = rememberReduceMotion(); val scope = rememberCoroutineScope()
    val open = remember { Animatable(if (still) 1f else 0f) }
    var leaving by remember { mutableStateOf(false) }
    fun leave() { if (leaving) return; leaving = true; scope.launch { if (!still) open.animateTo(0f, tween(280, easing = EaseIn)); onClosed() } }
    fun back() { if (!onBack()) leave() }
    LaunchedEffect(Unit) { if (!still) open.animateTo(1f, tween(460, easing = Look.easeDrawer)) }
    // The window takes the whole phone, so what was open before stays dimmed behind the clock too. Before Android 11 it can't.
    val whole = android.os.Build.VERSION.SDK_INT >= 30
    Dialog({ back() }, DialogProperties(usePlatformDefaultWidth = whole, decorFitsSystemWindows = false)) {
        PageWindow()
        val view = LocalView.current
        SideEffect {
            if (whole) (view.parent as? DialogWindowProvider)?.window?.let { w ->
                if (w.attributes.fitInsetsTypes != 0) w.attributes = w.attributes.apply { fitInsetsTypes = 0; layoutInDisplayCutoutMode = android.view.WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS }
                w.setLayout(android.view.WindowManager.LayoutParams.MATCH_PARENT, android.view.WindowManager.LayoutParams.MATCH_PARENT); w.setElevation(0f)
                w.setBackgroundDrawable(android.graphics.drawable.ColorDrawable(android.graphics.Color.TRANSPARENT))
            }
        }
        RowPageBody(from, { open.value }, still, playKey, { back() }, { leave() }, { leaving = true; onClosed() }, actions, content)
    }
}

/** The page without its window, so it can also be drawn in a picture. */
@Composable internal fun RowPageBody(from: Rect?, open: () -> Float, still: Boolean, playKey: Any, onBack: () -> Unit, onLeave: () -> Unit, onDragged: () -> Unit,
                                     actions: @Composable RowScope.() -> Unit, content: @Composable RowPageScope.() -> Unit) {
    val c = Look.colors; val scope = rememberCoroutineScope()
    val clock = remember(playKey) { Animatable(if (still) DONE else 0f) }
    val scroll = rememberScrollState()
    LaunchedEffect(clock) { scroll.scrollTo(0); if (!still) clock.animateTo(DONE, tween(DONE.toInt(), easing = LinearEasing)) }
    val pull = remember { Animatable(0f) }; val flick = with(LocalDensity.current) { 500.dp.toPx() }
    val page = remember(onLeave, clock) { RowPageScope({ clock.value }, onLeave) }
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val high = constraints.maxHeight.toFloat()
        Box(Modifier.fillMaxSize().graphicsLayer { alpha = open() * (1f - (pull.value / high).coerceIn(0f, 1f)) }.background(SheetScrim.copy(alpha = 0.25f)))
        var top by remember { mutableFloatStateOf(0f) }
        Box(Modifier.fillMaxSize().onGloballyPositioned { top = it.positionOnScreen().y }
            .graphicsLayer { translationY = pull.value; clip = true; shape = GrownOut(from, top, open()) }.background(c.page).statusBarsPadding().clipToBounds()) {
            Column(Modifier.fillMaxSize().verticalScroll(scroll).navigationBarsPadding().padding(start = 16.dp, end = 16.dp, top = 80.dp, bottom = 24.dp)) { page.content() }
            // The Back button stays while the page scrolls under it; the little handle above it scrolls away.
            Box(Modifier.fillMaxWidth().offset { IntOffset(0, max(0, 16.dp.roundToPx() - scroll.value)) }
                .draggable(rememberDraggableState { d -> scope.launch { pull.snapTo(max(0f, pull.value + d)) } }, Orientation.Vertical, onDragStopped = { v ->
                    if (pull.value > high * 0.45f || (pull.value > 0f && v > flick)) { pull.animateTo(high, tween(240, easing = Look.easeDrawer)); onDragged() }
                    else pull.animateTo(0f, tween(300, easing = Look.easeDrawer)) })
                .background(c.page).padding(start = 16.dp, end = 16.dp, bottom = 8.dp)) {
                Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
                    RoundButton(LineIcons.LEFT, "Back", fill = c.key, onClick = onBack)
                    Spacer(Modifier.weight(1f)); actions()
                }
            }
            Box(Modifier.offset { IntOffset(0, 56.dp.roundToPx() + max(0, 16.dp.roundToPx() - scroll.value)) }) { PageFade { scroll.value } }
            Box(Modifier.align(Alignment.TopCenter).offset { IntOffset(0, 6.dp.roundToPx() - scroll.value) }.size(40.dp, 4.dp).background(c.line, CircleShape))
        }
    }
}

private const val DONE = 900f

/** The row's own box at 0, the whole page at 1. */
private class GrownOut(val from: Rect?, val top: Float, val open: Float) : Shape {
    override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline {
        val left = 1f - open
        if (left <= 0f) return Outline.Rectangle(Rect(0f, 0f, size.width, size.height))
        val up = (if (from == null) size.height * 0.45f else max(0f, from.top - top)) * left
        val down = (if (from == null) size.height * 0.45f else max(0f, top + size.height - from.bottom)) * left
        val side = with(density) { 8.dp.toPx() } * left; val r = with(density) { 20.dp.toPx() } * left
        return Outline.Rounded(RoundRect(side, up, size.width - side, max(up, size.height - down), CornerRadius(r)))
    }
}

/** The top of such a page: a 56 tile, the name, and a quiet line under it. */
@Composable internal fun PageTitle(name: String, line: String, modifier: Modifier = Modifier, tile: (@Composable () -> Unit)? = null) {
    val c = Look.colors
    Row(modifier.fillMaxWidth(), Arrangement.spacedBy(16.dp), Alignment.CenterVertically) {
        tile?.invoke()
        Column(Modifier.weight(1f)) {
            Text(name, color = c.ink, style = Look.text(21f, FontWeight.SemiBold, Look.fonts.title, line = 1.2.em), modifier = Modifier.semantics { heading() })
            Text(line, color = c.ink2, style = Look.text(14f), modifier = Modifier.padding(top = 2.dp))
        }
    }
}

/** A square tint tile with a line icon: 44 in a row, 56 at the top of a page. */
@Composable internal fun PageTile(icon: String, size: Dp = 44.dp) {
    val c = Look.colors; val big = size > 50.dp
    Box(Modifier.size(size).background(c.chip, RoundedCornerShape(if (big) 18.dp else 14.dp)), contentAlignment = Alignment.Center) { LineIcon(icon, c.ink, size = if (big) 26.dp else 20.dp) }
}
