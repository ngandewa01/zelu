package com.koolicream.zelu

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.GenericShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.PathOperation
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.disabled
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextGeometricTransform
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.layout.IntrinsicMeasurable
import androidx.compose.ui.layout.IntrinsicMeasureScope
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.Measurable
import androidx.compose.ui.layout.MeasurePolicy
import androidx.compose.ui.layout.MeasureResult
import androidx.compose.ui.layout.MeasureScope
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.constrainHeight
import androidx.compose.ui.unit.constrainWidth
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import kotlin.math.roundToInt
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.awaitHorizontalTouchSlopOrCancellation
import androidx.compose.foundation.gestures.horizontalDrag
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.platform.testTag

// The pieces the Bills screen is made of: the ticket with its stub and stamp, the bar of bills, a bill's row and the paid card.

/** The mock's fourth curve, for what leaves: slow at first, then gone. */
internal val BillsEaseIn = CubicBezierEasing(0.55f, 0f, 1f, 0.45f)

/** The icon of a bill, by the name [billIcon] gives it. */
internal fun billLine(name: String): String = when (name) {
    "card" -> LineIcons.CARD; "bank" -> LineIcons.BANK; "gym" -> LineIcons.GYM; "user" -> LineIcons.PERSON; "build" -> LineIcons.BUILDING; "home" -> LineIcons.HOUSE
    "flame" -> LineIcons.FLAME; "drop" -> LineIcons.DROP; "water" -> LineIcons.WATER; "wifi" -> LineIcons.WIFI; "tv" -> LineIcons.TV; "play" -> LineIcons.PLAY
    "music" -> LineIcons.MUSIC; "cloud" -> LineIcons.CLOUD; "news" -> LineIcons.NEWS; "school" -> LineIcons.SCHOOL; "pill" -> LineIcons.PILL; "trend" -> LineIcons.TREND
    "phone" -> LineIcons.PHONE; "shield" -> LineIcons.SHIELD
    else -> LineIcons.CAT_BILLS
}

// ---- motion ----

/** Each part of the page rises 8 and fades in after the one above it, the first time Bills is opened. */
internal fun Modifier.billRiseIn(place: Int, on: Boolean, wait: Int = 0, step: Int = 45, ms: Int = 320): Modifier = if (!on) this else composed {
    val k = remember { Animatable(0f) }
    LaunchedEffect(Unit) { k.animateTo(1f, tween(ms, wait + place * step, Look.easeOut)) }
    graphicsLayer { alpha = k.value; translationY = (1f - k.value) * 8.dp.toPx() }
}

/** Where every bill on the page was last, so that it glides to its new place, and where it is now, to scroll to it. */
internal class BillPlaces {
    var root: LayoutCoordinates? = null
    var moving = false
    val at = HashMap<String, Offset>()
    val now = HashMap<String, LayoutCoordinates>()
    fun forget(id: String) { at.remove(id) }
}

private class Glide { var from = Offset.Zero; val k = mutableFloatStateOf(0f); val seen = mutableFloatStateOf(1f); var job: Job? = null; var first = true }

/** Moves smoothly from where this bill was a moment ago; one that wasn't on the page fades up in its place. */
internal fun Modifier.glides(id: String, places: BillPlaces): Modifier = composed {
    val g = remember(id) { Glide() }; val scope = rememberCoroutineScope()
    layout { m, limits ->
        val p = m.measure(limits)
        layout(p.width, p.height) {
            val me = coordinates; val root = places.root
            if (me != null && root != null && root.isAttached) {
                val here = root.localPositionOf(me, Offset.Zero); val old = places.at.put(id, here)
                places.now[id] = me
                if (places.moving) {
                    if (old == null && g.first) { g.seen.floatValue = 0f; scope.launch { animate(0f, 1f, 0f, tween(360, 120, Look.easeOut)) { v, _ -> g.seen.floatValue = v } } }
                    else if (old != null && (old - here).getDistance() > 1f) {
                        g.from = old - here + g.from * g.k.floatValue; g.k.floatValue = 1f
                        g.job?.cancel(); g.job = scope.launch { animate(1f, 0f, 0f, tween(380, 0, Look.easeOut)) { v, _ -> g.k.floatValue = v } }
                    }
                }
                g.first = false
            }
            p.placeWithLayer(0, 0) {
                val s = g.seen.floatValue
                translationX = g.from.x * g.k.floatValue; translationY = g.from.y * g.k.floatValue + (1f - s) * 10.dp.toPx()
                alpha = s; scaleX = 0.98f + 0.02f * s; scaleY = scaleX
            }
        }
    }
}

/** Only notes where this bill is, to scroll to it: for a ticket in the sideways row, which its row moves. */
internal fun Modifier.noted(id: String, places: BillPlaces): Modifier = onPlaced { places.now[id] = it }

/** Lights a bill up in the accent for a moment: after a tap on the bar, and where a new one landed. */
internal fun Modifier.lit(on: Boolean, shape: Shape, onDone: () -> Unit): Modifier = if (!on) this else composed {
    val a = remember { Animatable(0.22f) }; val c = Look.colors.accent
    LaunchedEffect(Unit) { a.animateTo(0f, tween(910, 490, Look.easeOut)); onDone() }
    clip(shape).drawWithContent { drawContent(); drawRect(c.copy(alpha = a.value)) }
}

// ---- the ticket ----

internal val BILL_STUB = 96.dp
private const val NOTCH = 9.25f

/** The ticket: round corners, and a half-round bite at the top and bottom where the stub tears off at [cut]. */
private fun ticketPath(size: Size, cut: Float, px: Float): Path {
    val card = Path().apply { addRoundRect(RoundRect(Rect(Offset.Zero, size), CornerRadius(20f * px))) }
    val bites = Path().apply { for (y in listOf(0f, size.height)) addOval(Rect(Offset(cut, y), NOTCH * px)) }
    return Path.combine(PathOperation.Difference, card, bites)
}
/** The ticket's outline for a screen of density [px]; [part] -1 is all of it, 0 the main part, 1 the stub. */
private class TicketShape(private val part: Int) : Shape {
    override fun createOutline(size: Size, layoutDirection: androidx.compose.ui.unit.LayoutDirection, density: androidx.compose.ui.unit.Density): androidx.compose.ui.graphics.Outline {
        val px = density.density; val stub = BILL_STUB.value * px
        val path = when (part) {
            0 -> ticketPath(Size(size.width + stub, size.height), size.width, px).let { cutTo(it, Rect(Offset.Zero, size)) }
            1 -> ticketPath(Size(size.width * 3, size.height), size.width * 2, px).let { cutTo(it, Rect(size.width * 2, 0f, size.width * 3, size.height)) }.apply { translate(Offset(-size.width * 2, 0f)) }
            else -> ticketPath(size, size.width - stub, px)
        }
        return androidx.compose.ui.graphics.Outline.Generic(path)
    }
    private fun cutTo(p: Path, r: Rect) = Path.combine(PathOperation.Intersect, p, Path().apply { addRect(r) })
}
private val WHOLE = TicketShape(-1); private val MAIN = TicketShape(0); private val STUB_SHAPE = TicketShape(1)

internal enum class Tearing { NONE, STAMPED, TORN }

/** [warm]: late or due today without being the first, so its stub stands out in the softer colour. */
@Composable internal fun BillTicket(f: BillFace, text: ChitText, first: Boolean, tearing: Tearing, stamp: String, lit: Boolean, modifier: Modifier, onLit: () -> Unit, onOpen: (Rect?) -> Unit, warm: Boolean = false, onAct: (ChitAct) -> Unit) {
    val c = Look.colors
    val torn = tearing == Tearing.TORN
    var bounds by remember { mutableStateOf<LayoutCoordinates?>(null) }
    // The stamp's knock, then the stub falls off and the rest lifts away.
    val dip = remember { Animatable(0f) }; val fall = remember { Animatable(0f) }; val stubGone = remember { Animatable(1f) }; val lift = remember { Animatable(0f) }; val mainGone = remember { Animatable(1f) }
    LaunchedEffect(tearing) {
        if (tearing == Tearing.STAMPED) { dip.animateTo(1f, tween(90, 100, Look.easeOut)); dip.animateTo(0f, tween(110, 0, Look.easeOut)) }
        if (torn) { launch { fall.animateTo(1f, tween(380, 0, BillsEaseIn)) }; launch { stubGone.animateTo(0f, tween(300, 80, BillsEaseIn)) }
            launch { lift.animateTo(1f, tween(320, 60, BillsEaseIn)) }; launch { mainGone.animateTo(0f, tween(260, 60, BillsEaseIn)) } }
        if (tearing == Tearing.NONE) { fall.snapTo(0f); stubGone.snapTo(1f); lift.snapTo(0f); mainGone.snapTo(1f) }
    }
    val hot = first
    val shades = if (ZTheme.dark) emptyList() else c.low
    Box(modifier.fillMaxWidth().onPlaced { bounds = it }.graphicsLayer { translationY = dip.value * 2.dp.toPx(); scaleX = 1f - 0.01f * dip.value; scaleY = scaleX }) {
        Row(Modifier.fillMaxWidth().then(if (torn) Modifier else Modifier.raised(WHOLE, shades, c.card)).heightIn(min = 148.dp).height(IntrinsicSize.Min)) {
            Column(Modifier.weight(1f).fillMaxHeight().graphicsLayer { translationY = -12.dp.toPx() * lift.value; alpha = mainGone.value }
                .then(if (torn) Modifier.clip(MAIN).background(c.card) else Modifier).lit(lit, MAIN, onLit)
                .pressable(1f, label = "Open " + f.name) { onOpen(bounds?.takeIf { it.isAttached }?.boundsInRoot()) }
                .padding(start = 16.dp, top = 24.dp, end = 8.dp, bottom = 16.dp)) {
                // Read out with the bill's name, before its buttons: how much, and when.
                Text(text.title, color = c.ink, style = Look.text(17f, FontWeight.SemiBold, line = 1.25.em), modifier = Modifier.semantics { contentDescription = text.title + ", " + (if (text.stub == HOME_MASK) "amount hidden" else text.stub) + (if (text.bigStub) " " else ", ") + text.stubLabel })
                Text(evenAmounts(text.sub), color = if (text.warn) c.warn else c.ink2, style = Look.text(13f, if (text.warn) FontWeight.SemiBold else FontWeight.Normal), modifier = Modifier.padding(top = 4.dp, end = 4.dp))
                Spacer(Modifier.weight(1f).heightIn(min = 12.dp))
                Box(Modifier.padding(end = 4.dp)) { TicketActs(text.acts, first, onAct) }
            }
            Stub(text, hot, Modifier.width(BILL_STUB).fillMaxHeight().graphicsLayer { transformOrigin = TransformOrigin(0f, 0f); translationX = 8.dp.toPx() * fall.value; translationY = 48.dp.toPx() * fall.value; rotationZ = 22f * fall.value; alpha = stubGone.value }
                .perforated(if (hot) c.onAccent.copy(alpha = 0.28f) else if (warm) c.ink.copy(alpha = 0.22f) else c.line).clip(STUB_SHAPE).background(if (hot) c.accent else if (warm) c.warm else c.card))
        }
        if (tearing != Tearing.NONE) BillStamp(stamp, Modifier.matchParentSize().graphicsLayer { alpha = mainGone.value })
    }
}

@Composable private fun TicketActs(acts: List<ChitAct>, first: Boolean, onAct: (ChitAct) -> Unit) =
    Wrapped(8.dp) {
        // A button that stops or starts to answer taps is made anew: changed in place, Android can leave its word out.
        acts.forEachIndexed { i, a -> key(a) { SmallButton(a.label, if (i > 0) Fill.NONE else if (first && a != ChitAct.REMINDER_SET) Fill.INK else Fill.TINT, enabled = a != ChitAct.REMINDER_SET) { onAct(a) } } }
    }

/** Side by side, or one under the other where they don't fit. It tells its real height beforehand, so a ticket grows instead of cutting its buttons (a FlowRow doesn't). */
@Composable private fun Wrapped(gap: Dp, content: @Composable () -> Unit) = Layout(content, measurePolicy = remember(gap) { object : MeasurePolicy {
    /** Each one's left edge and row. */
    private fun places(widths: List<Int>, room: Int, g: Int): List<Pair<Int, Int>> { var x = 0; var row = 0
        return widths.map { w -> if (x > 0 && x + w > room) { x = 0; row++ }; (x to row).also { x += w + g } } }
    override fun MeasureScope.measure(measurables: List<Measurable>, constraints: Constraints): MeasureResult {
        val g = gap.roundToPx(); val ps = measurables.map { it.measure(constraints.copy(minWidth = 0, minHeight = 0)) }; val at = places(ps.map { it.width }, constraints.maxWidth, g); val tall = ps.maxOfOrNull { it.height } ?: 0
        val rows = (at.lastOrNull()?.second ?: -1) + 1
        return layout(constraints.constrainWidth(ps.indices.maxOfOrNull { at[it].first + ps[it].width } ?: 0), constraints.constrainHeight(rows * tall + (rows - 1).coerceAtLeast(0) * g)) { ps.forEachIndexed { i, p -> p.placeRelative(at[i].first, at[i].second * (tall + g)) } }
    }
    private fun IntrinsicMeasureScope.tall(ms: List<IntrinsicMeasurable>, width: Int): Int {
        val g = gap.roundToPx(); val rows = (places(ms.map { it.maxIntrinsicWidth(Constraints.Infinity) }, width, g).lastOrNull()?.second ?: -1) + 1
        return rows * (ms.maxOfOrNull { it.maxIntrinsicHeight(width) } ?: 0) + (rows - 1).coerceAtLeast(0) * g
    }
    override fun IntrinsicMeasureScope.minIntrinsicHeight(measurables: List<IntrinsicMeasurable>, width: Int): Int = tall(measurables, width)
    override fun IntrinsicMeasureScope.maxIntrinsicHeight(measurables: List<IntrinsicMeasurable>, width: Int): Int = tall(measurables, width)
} })

internal enum class Fill { INK, TINT, NONE }

/** The mock's 44 high button: solid ink, tinted, or words alone. */
@Composable internal fun SmallButton(text: String, fill: Fill, modifier: Modifier = Modifier, enabled: Boolean = true, onClick: () -> Unit) {
    val c = Look.colors
    Box(modifier.height(44.dp).then(if (enabled) Modifier.pressable(onClick = onClick) else Modifier.semantics { disabled() }.alpha(0.7f)).clip(RoundedCornerShape(22.dp))
        .background(when (fill) { Fill.INK -> c.ink; Fill.TINT -> c.chip; Fill.NONE -> Color.Transparent }).padding(horizontal = if (fill == Fill.NONE) 12.dp else 16.dp), contentAlignment = Alignment.Center) {
        Text(text, color = if (fill == Fill.INK) c.page else c.ink, style = Look.text(14f, FontWeight.SemiBold), maxLines = 1, softWrap = false)
    }
}

/** The same across the page, 48 high, with an icon in front if it has one. */
@Composable internal fun FullButton(text: String, fill: Fill, modifier: Modifier = Modifier, icon: String? = null, enabled: Boolean = true, onClick: () -> Unit) {
    val c = Look.colors; val ink = if (fill == Fill.INK) c.page else c.ink
    Row(modifier.fillMaxWidth().height(48.dp).pressable(enabled = enabled, onClick = onClick).alpha(if (enabled) 1f else 0.4f).clip(RoundedCornerShape(24.dp))
        .background(when (fill) { Fill.INK -> c.ink; Fill.TINT -> c.chip; Fill.NONE -> Color.Transparent }).padding(horizontal = 16.dp), Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally), Alignment.CenterVertically) {
        if (icon != null) LineIcon(icon, ink, size = 16.dp)
        Text(text, color = ink, style = Look.text(16f, FontWeight.SemiBold), maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

/** Where the stub tears off: dashes of 6 with gaps of 4, the row of them centred between the two bites, half on each side of the edge. */
private fun Modifier.perforated(color: Color) = drawWithContent {
    drawContent()
    val px = 1.dp.toPx(); val top = 16 * px; val long = size.height - 2 * top
    val n = Math.round((long / px + 4) / 10f).coerceAtLeast(2); val gap = (long - n * 6 * px) / (n - 1)
    for (i in 0 until n) drawRect(color, Offset(-px, top + i * (6 * px + gap)), Size(2 * px, 6 * px))
}

/** One line of text takes exactly [sp] of height, as the mock's "line-height: 1" does; Compose alone never goes under the letters' own height. */
internal fun Modifier.lineHigh(sp: Float) = layout { m, k ->
    val p = m.measure(k.copy(minHeight = 0)); val h = sp.sp.roundToPx()
    layout(p.width, h) { p.place(0, (h - p.height) / 2) }
}

@Composable private fun Stub(t: ChitText, hot: Boolean, modifier: Modifier) {
    val c = Look.colors; val ink = if (hot) c.onAccent else c.ink
    Column(modifier.clearAndSetSemantics { }.padding(horizontal = 4.dp), Arrangement.spacedBy(4.dp, Alignment.CenterVertically), Alignment.CenterHorizontally) {
        if (t.bigStub) Text(t.stub, color = ink, style = Look.text(30f, FontWeight.SemiBold, Look.fonts.figure, line = 1.em, spacing = (-0.01f).em), maxLines = 1, modifier = Modifier.lineHigh(30f))
        // The mock sets it at 105 percent width, a cut the bundled letters don't have.
        else FitText(t.stub, ink, 17.sp, Modifier.lineHigh(17f), style = Look.text(17f, FontWeight.SemiBold, line = 1.em, spacing = (-0.01f).em, even = true).copy(textGeometricTransform = TextGeometricTransform(scaleX = 1.05f)), minScale = 0.5f)
        WholeWords(t.stubLabel, ink.copy(alpha = 0.85f), Look.text(13f, FontWeight.Medium))
    }
}

/** PAID or LATER, slapped on at a slant. */
@Composable private fun BillStamp(text: String, modifier: Modifier) {
    val c = Look.colors; val k = remember { Animatable(0f) }
    LaunchedEffect(Unit) { k.animateTo(1f, tween(240, 0, Look.easeOut)) }
    Box(modifier.clearAndSetSemantics { }) {
        // Its middle sits at 40 percent of the ticket's width.
        Box(Modifier.align(Alignment.Center).layout { m, limits -> val p = m.measure(limits); layout(p.width, p.height) { p.place(-(limits.maxWidth * 0.1f).toInt(), 0) } }
            .graphicsLayer { rotationZ = -12f; scaleX = 1.4f - 0.4f * k.value; scaleY = scaleX; alpha = k.value }
            .background(c.card, RoundedCornerShape(8.dp)).border(2.dp, c.ink, RoundedCornerShape(8.dp)).padding(horizontal = 14.dp, vertical = 6.dp)) {
            Text(text, color = c.ink, style = Look.text(20f, FontWeight.SemiBold, Look.fonts.word, spacing = 0.06f.em), maxLines = 1, softWrap = false)
        }
    }
}

// ---- the bar ----

/** The widths of the bar's pieces: each grows with [weights], none under [least]; with too many bills for that, all are alike. */
internal fun barWidths(weights: List<Float>, room: Float, gap: Float, least: Float): List<Float> {
    val n = weights.size; if (n == 0) return emptyList()
    val free = room - gap * (n - 1)
    if (free <= least * n) return List(n) { (free / n).coerceAtLeast(1f) }
    val out = FloatArray(n); val small = HashSet<Int>()
    while (true) {
        val left = free - least * small.size; val sum = weights.filterIndexed { i, _ -> i !in small }.sum()
        val now = weights.indices.filter { it !in small && weights[it] / sum * left < least }
        if (now.isEmpty()) { weights.indices.forEach { out[it] = if (it in small) least else weights[it] / sum * left }; return out.toList() }
        small += now
    }
}

/** Which piece lies at or nearest to [x]. */
internal fun pieceAt(x: Float, widths: List<Float>, gap: Float): Int { var end = 0f; widths.forEachIndexed { i, w -> end += w + gap; if (x < end - gap / 2) return i }; return widths.lastIndex }

/**
 * One piece for every bill of the month, paid ones dark. The pieces are too thin for a finger, so the whole bar is the button: a tap goes
 * to the bill nearest to it, and a finger that slides along it is told each bill's name.
 */
@Composable internal fun BillBar(m: BillsFace, today: String, play: Boolean, onPick: (BillFace) -> Unit) {
    val c = Look.colors; val all = m.all; val pick = rememberUpdatedState(onPick)
    var finger by remember(all.size) { mutableStateOf<Float?>(null) }; var wide by remember { mutableIntStateOf(0) }
    val px = LocalDensity.current.density
    val gap = (if (all.size > 30) 1 else 3) * px
    val widths = remember(all, wide, px) { barWidths(all.map { barWeight(it.bill.amount) }, wide.toFloat(), gap, 6 * px) }
    val paid = all.count { it.line.paid }; val next = all.firstOrNull { !it.line.paid }
    val on = finger?.let { pieceAt(it, widths, gap) }
    val tick = androidx.compose.ui.platform.LocalHapticFeedback.current
    LaunchedEffect(on) { if (on != null) tick.performHapticFeedback(androidx.compose.ui.hapticfeedback.HapticFeedbackType.TextHandleMove) }
    Box(Modifier.fillMaxWidth().testTag("bill-bar").clearAndSetSemantics {
        contentDescription = "This month’s bills, $paid of ${all.size} paid"; role = androidx.compose.ui.semantics.Role.Button
        if (next != null) onClick("Go to " + next.name) { pick.value(next); true }
    }.pointerInput(all, widths) {
        awaitEachGesture {
            val down = awaitFirstDown(); fun go(x: Float) { all.getOrNull(pieceAt(x, widths, gap))?.let { pick.value(it) } }
            val slid = awaitHorizontalTouchSlopOrCancellation(down.id) { change, _ -> change.consume() }
            if (slid != null) { finger = slid.position.x
                try { if (horizontalDrag(down.id) { finger = it.position.x; it.consume() }) finger?.let(::go) } finally { finger = null } }
            else currentEvent.changes.firstOrNull { it.id == down.id }?.let { if (!it.pressed && !it.isConsumed) { it.consume(); go(it.position.x) } }
        }
    }.padding(top = 24.dp)) {
        androidx.compose.ui.layout.Layout(content = {
            all.forEachIndexed { i, f ->
                val l = f.line; val late = !l.paid && f.bill.dueDate < today; val soon = !late && l.urgent(today); val quiet = !l.paid && !late && !soon
                val fill = when { l.paid -> c.ink; late -> c.warn; soon -> c.accent; else -> c.ink.copy(alpha = 0.12f) }
                val grown = remember { Animatable(if (play) 0f else 1f) }
                LaunchedEffect(Unit) { if (play) grown.animateTo(1f, tween(520, 120 + i * 30, Look.easeOut)) }
                Box(Modifier.height(32.dp).graphicsLayer { transformOrigin = TransformOrigin(0f, 0.5f); scaleX = grown.value; alpha = if (on == null || on == i) 1f else 0.45f }.drawBehind {
                    val box = Size(size.width, 14 * px)
                    drawRoundRect(fill, Offset(0f, 9 * px), box, CornerRadius(4 * px))
                    if (soon) drawRoundRect(c.barRing, Offset(0.75f * px, 9.75f * px), Size(box.width - 1.5f * px, 12.5f * px), CornerRadius(3.25f * px), Stroke(1.5f * px))
                    // Bills to come: a thin grey outline, since the pale piece alone hardly shows.
                    if (quiet) drawRoundRect(c.ink3, Offset(0.5f * px, 9.5f * px), Size(box.width - px, 13 * px), CornerRadius(3.5f * px), Stroke(px))
                })
            }
        }, modifier = Modifier.onSizeChanged { wide = it.width }) { parts, limits ->
            val each = barWidths(all.map { barWeight(it.bill.amount) }, limits.maxWidth.toFloat(), gap, 6 * px)
            var x = 0f; val at = each.map { w -> x.also { x += w + gap } }
            val put = parts.mapIndexed { i, p -> val a = Math.round(at[i]); p.measure(androidx.compose.ui.unit.Constraints.fixed((Math.round(at[i] + each[i]) - a).coerceAtLeast(1), 32.dp.roundToPx())) }
            layout(limits.maxWidth, 32.dp.roundToPx()) { put.forEachIndexed { i, p -> p.place(Math.round(at[i]), 0) } }
        }
        if (on != null) all.getOrNull(on)?.let { f ->
            Text(evenAmounts(f.name + ", " + billAmount(f.bill.amount)), color = c.page, style = Look.text(13f, FontWeight.SemiBold), maxLines = 1, overflow = TextOverflow.Ellipsis,
                modifier = Modifier.layout { t, k -> val p = t.measure(k.copy(minWidth = 0)); layout(k.maxWidth, 0) { p.place(((finger ?: 0f) - p.width / 2f).toInt().coerceIn(0, (k.maxWidth - p.width).coerceAtLeast(0)), -p.height) } }
                    .background(c.ink, RoundedCornerShape(12.dp)).padding(horizontal = 12.dp, vertical = 6.dp))
        }
    }
}

// ---- paid cards and rows ----

@Composable internal fun PaidCard(f: BillFace, modifier: Modifier, onOpen: (Rect?) -> Unit) {
    val c = Look.colors; var at by remember { mutableStateOf<LayoutCoordinates?>(null) }
    val line = paidLine(f.line, f.outOfBudget); val stampText = Look.text(11f, FontWeight.SemiBold, Look.fonts.word, spacing = 0.06f.em)
    Box(modifier.onPlaced { at = it }.pressable(0.98f) { onOpen(at?.takeIf { it.isAttached }?.boundsInRoot()) }.semantics(mergeDescendants = true) { contentDescription = f.name + ", " + billAmount(f.bill.amount) + ", paid, " + line }
        .raised(RoundedCornerShape(20.dp), c.low, c.card).heightIn(min = 96.dp)) {
        Column(Modifier.fillMaxHeight().padding(horizontal = 16.dp, vertical = 12.dp).clearAndSetSemantics { }) {
            Text(f.name, color = c.ink, style = Look.text(14f, FontWeight.SemiBold), maxLines = 1, overflow = TextOverflow.Ellipsis)
            FitText(billAmount(f.bill.amount), c.ink2, 17.sp, Modifier.padding(top = 2.dp), style = Look.text(17f, FontWeight.SemiBold, even = true))
            Spacer(Modifier.weight(1f).heightIn(min = 2.dp))
            Text(line, color = c.ink3, style = Look.text(12f), maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.clearOfStamp(line, Look.text(12f), stampText))
        }
        Box(Modifier.align(Alignment.BottomEnd).padding(end = 10.dp, bottom = 12.dp).graphicsLayer { rotationZ = -12f }.border(1.dp, c.ink3, RoundedCornerShape(6.dp)).padding(horizontal = 7.5.dp, vertical = 2.5.dp).clearAndSetSemantics { }) {
            Text("PAID", color = c.ink3, style = stampText, maxLines = 1, softWrap = false)
        }
    }
}

/**
 * Room under a paid card's last words ([line]) when they run as far as the PAID stamp, so the stamp stands below them and covers
 * none ("11 Dec, out of budget"). A short date keeps its place beside the stamp. The stamp is 10 from the right and 12 from the
 * bottom, turned by 12 degrees.
 */
@Composable private fun Modifier.clearOfStamp(line: String, style: TextStyle, stamp: TextStyle): Modifier {
    val m = rememberTextMeasurer()
    return layout { measurable, limits ->
        val p = measurable.measure(limits)
        val said = m.measure(line, style, overflow = TextOverflow.Ellipsis, maxLines = 2, constraints = Constraints(maxWidth = limits.maxWidth), layoutDirection = layoutDirection, density = this)
        val paid = m.measure("PAID", stamp, softWrap = false, maxLines = 1, layoutDirection = layoutDirection, density = this).size
        val w = paid.width + 15.dp.toPx(); val h = paid.height + 5.dp.toPx()
        val left = limits.maxWidth + 6.dp.toPx() - w - 4.dp.toPx()                        // the words end 16 from the card's edge, the stamp 10
        val top = h / 2 + (h * 0.978f + w * 0.208f) / 2 + 2.dp.toPx()                     // how far the turned stamp reaches above the words' foot
        val up = if (limits.hasBoundedWidth) (0 until said.lineCount).filter { said.getLineRight(it) > left }.maxOfOrNull { top - (said.size.height - said.getLineBottom(it)) } ?: 0f else 0f
        layout(p.width, p.height + up.coerceAtLeast(0f).roundToInt()) { p.place(0, 0) }
    }
}

/**
 * The line under a bill's name and its tag. The tag gives way first, as in the mock, but only while its word can still be
 * read; else it is left out. An estimate always says so: there the words before it go ([subFirst] false).
 */
@Composable private fun RowUnder(sub: String, warn: Boolean, tag: String?, subFirst: Boolean) = BoxWithConstraints(Modifier.padding(top = 2.dp)) {
    val c = Look.colors; val words = Look.text(14f, if (warn) FontWeight.SemiBold else FontWeight.Normal); val small = Look.text(12f, FontWeight.Medium, line = 20.sp)
    val measurer = rememberTextMeasurer(); val room = constraints.maxWidth; val px = LocalDensity.current
    val (withSub, withTag) = remember(sub, tag, room, words, small, px) {
        fun wide(s: CharSequence, style: TextStyle) = measurer.measure(evenAmounts(s), style, softWrap = false, maxLines = 1).size.width
        if (tag == null) true to false
        else {
            val left = room - wide(sub, words) - with(px) { 24.dp.roundToPx() }   // the gap and the tag's own sides
            val least = if (tag.length <= READABLE + 1) wide(tag, small) else wide(tag.take(READABLE).trimEnd() + "…", small)
            if (left >= (if (subFirst) least else wide(tag, small))) true to true else subFirst to !subFirst
        }
    }
    Row(verticalAlignment = Alignment.CenterVertically) {
        if (withSub) Text(evenAmounts(sub), color = if (warn) c.warn else c.ink2, style = words, maxLines = 1, overflow = TextOverflow.Ellipsis)
        if (withSub && withTag) Spacer(Modifier.width(8.dp))
        if (withTag) Text(tag!!, color = c.ink2, style = small, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false).background(c.chip, RoundedCornerShape(8.dp)).padding(horizontal = 8.dp))
    }
}
private const val READABLE = 4   // "Subs…", as the mock cuts Prime Video's

/** A bill as a row in another month's list: its icon (a tick once paid), a quiet line, the amount. */
@Composable internal fun BillRow(f: BillFace, today: String, divider: Boolean, onOpen: (Rect?) -> Unit) {
    val c = Look.colors; val paid = f.line.paid; val b = f.bill; var at by remember { mutableStateOf<LayoutCoordinates?>(null) }
    val late = !paid && b.dueDate < today
    val sub = when {
        paid -> (f.line.paidOn?.let { "Paid " + dayMonth(it) } ?: "Paid") + if (f.how == "Auto-debit") ", auto-debit" else ""
        late -> "Not marked paid"
        f.kind == BillKind.CARD && b.minAmount != null -> "Minimum " + billAmount(b.minAmount)
        else -> f.from?.let(::payAccountName) ?: repeatWords(b)
    }
    Column(Modifier.fillMaxWidth().onPlaced { at = it }) {
        if (divider) Box(Modifier.fillMaxWidth().height(1.dp).background(c.line))
        Row(Modifier.fillMaxWidth().heightIn(min = 72.dp).pressable(0.985f) { onOpen(at?.takeIf { it.isAttached }?.boundsInRoot()) }.padding(top = 8.dp, bottom = 8.dp, end = 48.dp)
            .semantics(mergeDescendants = true) { contentDescription = f.name + ", " + billAmount(b.amount) + ", " + pageWhen(f.line, today) }, verticalAlignment = Alignment.CenterVertically) {
            BillTile(b, done = paid)
            Column(Modifier.weight(1f).padding(horizontal = 12.dp).clearAndSetSemantics { }) {
                Text(f.name, color = c.ink, style = Look.text(16f, FontWeight.SemiBold, line = 1.3.em), maxLines = 1, overflow = TextOverflow.Ellipsis)
                RowUnder(sub, late, f.tag, subFirst = !f.line.estimate)
            }
            Text(billAmount(b.amount), color = if (paid) c.ink3 else c.ink, style = Look.text(16f, FontWeight.SemiBold, even = true), maxLines = 1, softWrap = false, modifier = Modifier.clearAndSetSemantics { })
        }
    }
}

@Composable internal fun BillTile(b: Reminder, done: Boolean = false, size: Dp = 44.dp) {
    // Who the bill is to, with old Zelu's mark where it has one (Airtel, Jio, a lending bank), else the bill's own icon.
    val who = b.counterparty?.takeIf { it.isNotBlank() }
    val mark = remember(who, b.account, b.emi) { if (done) null else who?.let { payLogoFor(it) } ?: if (b.emi == true) who?.let { bankLogoRes(it) } ?: bankLogoRes(b.account) else null }
    if (mark != null) LogoTile(mark, size, if (size > 60.dp) 20.dp else 14.dp) else IconTile(if (done) LineIcons.CHECK else billLine(billIcon(b)), done, size)
}

@Composable internal fun IconTile(icon: String, solid: Boolean = false, size: Dp = 44.dp, fill: Color = Look.colors.chip, shades: List<Shade> = emptyList()) {
    val c = Look.colors; val shape = RoundedCornerShape(if (size > 60.dp) 20.dp else 14.dp)
    Box(Modifier.size(size).raised(shape, shades, if (solid) c.ink else fill), contentAlignment = Alignment.Center) { LineIcon(icon, if (solid) c.page else c.ink, size = if (size > 60.dp) 24.dp else 22.dp) }
}
