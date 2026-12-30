package com.koolicream.zelu

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.zIndex
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlin.math.sqrt

// The spending map on the screen: tiles in shades of ink, the ring on what grew most, and a tile opening into its shops.

/** [part] of this colour over [under], as the mock mixes them. */
internal fun Color.part(part: Float, under: Color): Color = copy(alpha = part).compositeOver(under)

private val RAMP = floatArrayOf(1f, .78f, .60f, .40f, .27f, .17f)

/** The mock's diagonal stripes: [band] of the tint, [band] of nothing, from the top left corner. */
internal fun Modifier.striped(color: Color, band: Float): Modifier = drawBehind {
    val b = band.dp.toPx(); val turn = sqrt(2f); val far = (size.width + size.height) / turn
    var t = b / 2
    // Each band is the line x + y = t * sqrt(2).
    while (t < far + b) { val k = t * turn; drawLine(color, Offset(k + b, -b), Offset(k - size.height - b, size.height + b), b); t += 2 * b }
}

/** Which category is open on the map, and the motion between the two. */
@Stable internal class MapZoom(open: String?) {
    var open by mutableStateOf(open); private set
    /** The tile that is growing over the map right now. */
    var growing by mutableStateOf<String?>(null); private set
    val grow = Animatable(0f); val gone = Animatable(0f); val leave = Animatable(0f)

    /** Opens [key] once its tile has grown. [ready] makes what will show then, and is waited for. */
    suspend fun into(key: String, still: Boolean, ready: suspend () -> Unit = {}) {
        if (growing != null || open == key) return
        if (!still) coroutineScope {
            grow.snapTo(0f); gone.snapTo(0f); growing = key
            launch { gone.animateTo(160f, tween(160, easing = LinearEasing)) }
            grow.animateTo(1f, tween(340, easing = Look.easeDrawer))
        }
        ready(); open = key; growing = null; gone.snapTo(0f); grow.snapTo(0f)
    }

    suspend fun out(still: Boolean) {
        if (open == null || growing != null) return
        if (!still) leave.animateTo(1f, tween(160, easing = CubicBezierEasing(0.55f, 0f, 1f, 0.45f)))
        open = null; leave.snapTo(0f)
    }

    fun close() { open = null; growing = null }
}

/** @param playKey change it when the tiles should settle in again */
@Composable internal fun SpendMapView(map: TileMap, zoom: MapZoom, playKey: Any, modifier: Modifier = Modifier, onTile: (MapEntry, Rect) -> Unit) {
    val still = rememberReduceMotion()
    val clock = remember { Animatable(if (still) SETTLED else 0f) }
    // The tiles wait at the start in the very frame new ones come, so they never flash in place first.
    var played by remember { mutableStateOf<Any?>(if (still) playKey else null) }
    LaunchedEffect(playKey) { if (still) return@LaunchedEffect; clock.snapTo(0f); played = playKey; clock.animateTo(SETTLED, tween(SETTLED.toInt(), easing = LinearEasing)) }
    BoxWithConstraints(modifier.fillMaxWidth().height(map.height.dp).graphicsLayer { val k = zoom.leave.value; alpha = 1f - k; scaleX = 1f - .03f * k; scaleY = scaleX }) {
        val down = remember(map) { map.faces.sortedBy { it.box.y + it.box.h }.withIndex().associate { it.value.entry.key to it.index } }
        map.faces.forEachIndexed { i, f -> key(f.entry.key) { Tile(f, down[f.entry.key] ?: i, maxWidth.value, map.height, zoom, { if (still || played == playKey) clock.value - i * 30f else 0f }) { onTile(f.entry, it) } } }
    }
}

private const val SETTLED = 1200f

@Composable private fun Tile(f: TileFace, order: Int, mapWidth: Float, mapHeight: Float, zoom: MapZoom, clock: () -> Float, onClick: (Rect) -> Unit) {
    val c = Look.colors; val e = f.entry; val b = f.box; val hidden = Privacy.hideBalance
    val mine = zoom.growing == e.key
    val shape = RoundedCornerShape(14.dp)
    val fill = if (e.un) Modifier.background(c.page).striped(c.chip, 5f).border(1.dp, c.line, shape) else Modifier.background(c.ink.part(RAMP[e.rank.coerceIn(0, 5)], c.page))
    val ink = if (e.un) c.ink2 else if (e.rank <= 2) c.page else c.ink
    val spoken = e.name + ", " + (if (hidden) "amount hidden" else money(e.value)) + (if (e.line.isNotEmpty()) ", " + e.line else "") + (e.rise?.let { if (hidden) ", went up most" else ", up " + money(it) } ?: "")
    // The tapped tile grows over the whole map; the box itself changes, so its corners stay round all the way.
    val g = if (mine) zoom.grow.value else 0f
    fun way(from: Float, to: Float) = (from + (to - from) * g).dp
    Box(Modifier.zIndex(if (mine) 1f else 0f).offset(way(b.x, 0f), way(b.y, 0f)).size(way(b.w, mapWidth), way(b.h, mapHeight))
        .graphicsLayer {
            val k = clock(); alpha = stage(k, 0f, 300f) * (if (!mine && zoom.growing != null) 1f - (zoom.gone.value / 160f) else 1f)
            val s = .94f + .06f * stage(k, 0f, 380f); scaleX = s; scaleY = s
        }
        .growsFrom(0.97f, onClick = onClick).semantics { contentDescription = spoken }.clip(shape).then(fill)
        .then(if (e.rise != null) Modifier.border(3.dp, c.accent, shape) else Modifier)) {
        Box(Modifier.size(b.w.dp, b.h.dp).padding(start = f.size.pad.dp, end = if (f.size == TileSize.SMALL) TileMaker.RIGHT.dp else f.size.pad.dp).padding(vertical = if (f.tight) TileMaker.TIGHT_PAD.dp else f.size.pad.dp).graphicsLayer { alpha = if (mine) 1f - (zoom.gone.value / 120f).coerceIn(0f, 1f) else 1f }.clearAndSetSemantics { }) {
            Column {
                f.lines.forEachIndexed { i, l -> Text(l, color = ink, style = TileMaker.nameText(f.size.name1), maxLines = 1, softWrap = false, overflow = if (i == f.lines.lastIndex) TextOverflow.Ellipsis else TextOverflow.Clip) }
                if (f.pill == Pill.UNDER) RisePill(e.rise!!, order, Modifier.padding(top = 4.dp))
            }
            Column(Modifier.align(Alignment.BottomStart)) {
                val big = f.size == TileSize.BIG
                EyeText(order, if (big) money(e.value) else chartMoney(e.value), ink, TileMaker.figureText(f.amount, f.tight), dots = if (big) HOME_MASK else "₹••")
                if (f.withLine) Text(e.line, color = ink.copy(alpha = .8f * ink.alpha), style = if (f.tight) Look.text(12f, line = 1.2.em) else Look.text(12f), maxLines = 1, softWrap = false, modifier = Modifier.padding(top = if (f.tight) 1.dp else 2.dp))
            }
        }
        if (f.pill == Pill.CORNER) RisePill(e.rise!!, order, Modifier.align(Alignment.TopEnd).padding(8.dp).graphicsLayer { alpha = if (mine) 1f - (zoom.gone.value / 120f).coerceIn(0f, 1f) else 1f })
    }
}

@Composable private fun RisePill(rise: Double, order: Int, modifier: Modifier) {
    val c = Look.colors
    Box(modifier.background(c.accent, RoundedCornerShape(10.dp)).padding(horizontal = 6.dp, vertical = 2.dp)) { Change(rise, up = true, color = c.onAccent, order = order) }
}

/** How much a category went up or down: a small arrow and the amount. */
@Composable internal fun Change(amount: Double, up: Boolean, color: Color, order: Int, modifier: Modifier = Modifier) {
    Row(modifier.semantics(mergeDescendants = true) { contentDescription = (if (up) "up " else "down ") + if (Privacy.hideBalance) "amount hidden" else money(amount) }, verticalAlignment = Alignment.CenterVertically) {
        Canvas(Modifier.size(9.dp)) {
            val u = size.width / 10; val p = Path()
            if (up) { p.moveTo(5 * u, 1.5f * u); p.lineTo(9 * u, 7.5f * u); p.lineTo(u, 7.5f * u) } else { p.moveTo(5 * u, 8.5f * u); p.lineTo(9 * u, 2.5f * u); p.lineTo(u, 2.5f * u) }
            p.close(); drawPath(p, color)
        }
        Spacer(Modifier.width(3.dp))
        EyeText(order, money(amount), color, Look.text(13f, FontWeight.SemiBold), Modifier.clearAndSetSemantics { })
    }
}

/** An amount that turns over to [dots] when the eye is pressed. [order]: its place down the page, 0 for the first. */
@Composable internal fun EyeText(order: Int, amount: String, color: Color, style: TextStyle, modifier: Modifier = Modifier, dots: String = HOME_MASK) {
    val turn = rememberEyeTurn(order)
    Text(if (turn.hidden) dots else amount, color = color, style = style, maxLines = 1, softWrap = false, modifier = modifier.then(turn.modifier))
}
