package com.koolicream.zelu

// The Rhythm Deck's parts: one small device whose faceplate holds knobs, levers, lamps and keys, built as the approved
// Settings mock draws them (design: zelu-settings-competition/mix). Colours come from the Jan 1 palette in Look.colors;
// the few tints the mock adds (key skirt, night band) are the palette's own greys.

import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.addOutline
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.PlatformTextStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.LineHeightStyle
import androidx.compose.ui.text.style.TextGeometricTransform
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.roundToInt
import kotlin.math.sin

/** The deck's colours: the mock's tokens, taken from the palette in use. */
internal class DeckColors(
    val dark: Boolean, val page: Color, val deck: Color, val well: Color, val key: Color, val skirt: Color, val chip: Color, val sheet: Color,
    val ink: Color, val ink2: Color, val line: Color, val line2: Color, val acc: Color, val am: Color, val pos: Color, val warn: Color,
    val stub: Color, val day: Color, val night: Color, val nedge: Color, val onInk: Color, val scrim: Color,
    val e1: List<Shade>, val e2: List<Shade>, val e4: List<Shade>, val cap: List<Shade>,
)

internal val deck: DeckColors
    get() {
        val c = Look.colors; val d = ZTheme.dark; val flick = Look.skin == Skin.FLICKBOOK
        val grey = if (flick) Color(0xFFD3D3CB) else androidx.compose.ui.graphics.lerp(c.chip, c.ink, 0.09f)
        val shadowInk = if (d) Color.Black else c.ink
        fun sh(y: Int, b: Int, a: Float) = Shade(y.toFloat(), b.toFloat(), shadowInk.copy(alpha = a))
        return DeckColors(
            dark = d, page = c.page, deck = c.card, well = if (d) c.page else c.chip, key = c.key, skirt = if (d) c.sheet else grey,
            chip = c.chip, sheet = c.sheet, ink = c.ink, ink2 = c.ink2, line = c.ink.copy(alpha = 0.11f), line2 = c.ink.copy(alpha = 0.22f),
            acc = c.accent, am = c.ask, pos = c.moneyIn, warn = c.warn, stub = c.warm,
            day = if (d) c.chip else c.card, night = if (d) c.card else grey, nedge = if (d) c.page else c.ink,
            onInk = if (d) c.page else c.card, scrim = if (d) Color.Black.copy(alpha = 0.55f) else c.ink.copy(alpha = 0.36f),
            e1 = if (d) listOf(sh(1, 2, .30f)) else listOf(sh(1, 2, .06f), sh(3, 8, .06f)),
            e2 = if (d) listOf(sh(1, 3, .35f)) else listOf(sh(2, 4, .08f), sh(6, 16, .08f)),
            e4 = if (d) listOf(sh(2, 6, .40f), sh(20, 48, .40f)) else listOf(sh(2, 6, .10f), sh(20, 48, .12f)),
            cap = if (d) listOf(sh(1, 1, .45f)) else listOf(sh(1, 1, .14f), sh(3, 5, .10f)),
        )
    }

// ---- letters ----

/**
 * Text as the mock sets it. [stretch] is the CSS font-stretch: the wide cuts stand in for 106 and up, and the rest is
 * made narrower or wider by that much. [print] is the printed-legend face (Anek Latin), whatever the theme.
 */
internal fun dt(size: Float, weight: FontWeight = FontWeight.Normal, stretch: Int = 100, line: Float = 1.35f, spacing: Float = 0f,
                print: Boolean = false, tnum: Boolean = false): TextStyle {
    val f = Look.fonts; val chit = Look.skin == Skin.CHIT_BOARD
    val (family, sx) = when {
        print -> Look.fontsOf(Skin.CHIT_BOARD).text to stretch / 100f
        stretch >= 118 -> f.word to stretch / (if (chit) 127f else 125f)
        stretch >= 106 -> f.title to stretch / (if (chit) 122f else 110f)
        else -> f.text to stretch / 100f
    }
    return TextStyle(fontFamily = family, fontSize = size.sp, fontWeight = weight, lineHeight = line.em, letterSpacing = spacing.em,
        fontFeatureSettings = if (tnum) "tnum" else null, textGeometricTransform = if (sx == 1f) null else TextGeometricTransform(scaleX = sx),
        platformStyle = PlatformTextStyle(includeFontPadding = false), lineHeightStyle = LineHeightStyle(LineHeightStyle.Alignment.Center, LineHeightStyle.Trim.None))
}

/** The big figures (.fig): 600, 112% wide, tight, even digits. */
internal fun figStyle(size: Float) = dt(size, FontWeight.SemiBold, 112, line = 1f, spacing = -0.025f, tnum = true)

@Composable internal fun T(text: String, style: TextStyle, color: Color = deck.ink, modifier: Modifier = Modifier, lines: Int = Int.MAX_VALUE,
                           align: androidx.compose.ui.text.style.TextAlign? = null) =
    Text(text, modifier, color = color, style = style, maxLines = lines, softWrap = lines != 1, overflow = if (lines == 1) TextOverflow.Ellipsis else TextOverflow.Clip, textAlign = align)

/** Amounts follow the eye: hidden behind dots while it is shut. */
internal fun deckMoney(v: Double): String = if (Privacy.hideBalance) Privacy.MASK else money(v)

// ---- surfaces ----

/** The mock's inset well: a recess a shade darker, with its top edge in shadow and a faint rim. */
internal fun Modifier.well(shape: Shape, c: DeckColors = deck, fill: Color? = null): Modifier = this.clip(shape).background(fill ?: c.well).drawBehind {
    val top = 3.dp.toPx()
    drawRect(Brush.verticalGradient(listOf((if (c.dark) Color.Black else c.ink).copy(alpha = if (c.dark) 0.40f else 0.10f), Color.Transparent), 0f, top), size = Size(size.width, top))
    val o = Path().apply { addOutline(shape.createOutline(size, layoutDirection, this@drawBehind)) }
    drawPath(o, c.ink.copy(alpha = 0.04f), style = Stroke(2.dp.toPx()))
}

/** A cap's soft drop shadow drawn under a shape in a Canvas, then the shape filled. */
internal fun DrawScope.capCircle(center: Offset, r: Float, fill: Color, shades: List<Shade>) {
    drawIntoCanvas { cv ->
        shades.forEach { s ->
            val p = Paint().apply { color = fill }
            p.asFrameworkPaint().setShadowLayer((s.blur * 0.866f).dp.toPx(), 0f, s.y.dp.toPx(), s.color.toArgb())
            cv.drawCircle(center, r, p)
        }
    }
    drawCircle(fill, r, center)
}

internal fun DrawScope.capRect(topLeft: Offset, sz: Size, radius: Float, fill: Color, shades: List<Shade>) {
    drawIntoCanvas { cv ->
        shades.forEach { s ->
            val p = Paint().apply { color = fill }
            p.asFrameworkPaint().setShadowLayer((s.blur * 0.866f).dp.toPx(), 0f, s.y.dp.toPx(), s.color.toArgb())
            cv.drawRoundRect(topLeft.x, topLeft.y, topLeft.x + sz.width, topLeft.y + sz.height, radius, radius, p)
        }
    }
    drawRoundRect(fill, topLeft, sz, CornerRadius(radius))
}

/** The device body: a white card, 28 round, level 2, with sections divided by engraved seams. */
@Composable internal fun DeckBody(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    val c = deck
    Column(modifier.fillMaxWidth().raised(RoundedCornerShape(28.dp), c.e2, c.deck).padding(horizontal = 16.dp), content = content)
}

/** One section of the deck. Every section after the first has a seam above it. */
@Composable internal fun DeckSec(first: Boolean = false, top: Dp = 8.dp, bottom: Dp = 16.dp, modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    val c = deck
    Column(modifier.fillMaxWidth().then(if (first) Modifier else Modifier.drawBehind { drawRect(c.line, size = Size(size.width, 1.dp.toPx())) })
        .padding(top = top, bottom = bottom), content = content)
}

/** Two halves side by side with a seam between them. */
@Composable internal fun Duo(left: @Composable ColumnScope.() -> Unit, right: @Composable ColumnScope.() -> Unit) {
    val c = deck
    Row(Modifier.fillMaxWidth().height(IntrinsicSize.Max)) {
        Column(Modifier.weight(1f).fillMaxHeight().padding(end = 16.dp), content = left)
        Box(Modifier.width(1.dp).fillMaxHeight().background(c.line))
        Column(Modifier.weight(1f).fillMaxHeight().padding(start = 16.dp), content = right)
    }
}

// ---- small pieces ----

internal enum class Glyph { TICK, DOT, RING, RINGDOT, DIAMOND, READ }

/** One glyph set for the display, the dial handles, the rows and the Bank strip (drawn in a 14 unit box). */
internal fun DrawScope.glyph(kind: Glyph, center: Offset, sizePx: Float, color: Color) {
    val k = sizePx / 14f
    fun p(x: Float, y: Float) = Offset(center.x + (x - 7f) * k, center.y + (y - 7f) * k)
    when (kind) {
        Glyph.TICK -> drawLine(color, p(7f, 1.5f), p(7f, 12.5f), 2f * k, StrokeCap.Round)
        Glyph.DOT -> drawCircle(color, 4.5f * k, center)
        Glyph.RING -> drawCircle(color, 4.4f * k, center, style = Stroke(2.2f * k))
        Glyph.RINGDOT -> { drawCircle(color, 4.6f * k, center, style = Stroke(1.8f * k)); drawCircle(color, 1.8f * k, center) }
        Glyph.DIAMOND -> drawPath(Path().apply { moveTo(p(7f, 1.8f).x, p(7f, 1.8f).y); lineTo(p(12.2f, 7f).x, p(12.2f, 7f).y); lineTo(p(7f, 12.2f).x, p(7f, 12.2f).y); lineTo(p(1.8f, 7f).x, p(1.8f, 7f).y); close() }, color)
        Glyph.READ -> drawPath(Path().apply {
            val a = p(2f, 3f); moveTo(a.x, a.y); p(12f, 3f).let { lineTo(it.x, it.y) }; p(12f, 9.5f).let { lineTo(it.x, it.y) }; p(6.5f, 9.5f).let { lineTo(it.x, it.y) }
            p(3.5f, 12f).let { lineTo(it.x, it.y) }; p(3.5f, 9.5f).let { lineTo(it.x, it.y) }; p(2f, 9.5f).let { lineTo(it.x, it.y) }; close() }, color)
    }
}

@Composable internal fun GlyphMark(kind: Glyph, color: Color, size: Dp = 14.dp, modifier: Modifier = Modifier) =
    Canvas(modifier.size(size)) { glyph(kind, center, this.size.minDimension, color) }

/** An LED lamp in its bezel: [color] null is off. */
@Composable internal fun Lamp(color: Color?, size: Dp = 10.dp, ring: Dp = 3.dp, modifier: Modifier = Modifier, blink: Int = 0) {
    val c = deck
    val fill by animateColorAsState(color ?: c.line2, tween(240, easing = Look.easeOut), label = "lamp")
    var dim by remember { mutableStateOf(false) }
    LaunchedEffect(blink) { if (blink > 0) repeat(2) { dim = true; kotlinx.coroutines.delay(450); dim = false; kotlinx.coroutines.delay(450) } }
    Canvas(modifier.size(size + ring * 2)) {
        val r = size.toPx() / 2; val o = center
        drawCircle(c.well, r + ring.toPx(), o)
        drawCircle(fill.copy(alpha = if (dim) 0.15f else fill.alpha), r, o)
        // the lamp's lower half a touch darker, like the mock's inset bottom shade
        drawArc(Color.Black.copy(alpha = if (dim) 0.03f else 0.18f), 20f, 140f, false, Offset(o.x - r, o.y - r), Size(r * 2, r * 2), style = Stroke(1.dp.toPx()))
    }
}

/** A lamp and its words (.ledl): 14 semibold. */
@Composable internal fun LampLine(color: Color?, text: String, size: Float = 14f, modifier: Modifier = Modifier) {
    Row(modifier.heightIn(min = 24.dp).padding(start = 0.dp), verticalAlignment = Alignment.CenterVertically) {
        Lamp(color)
        Spacer(Modifier.width(9.dp))
        T(text, dt(size, FontWeight.SemiBold), lines = 1)
    }
}

/** Pressing: the thing shrinks a little, at once on touch, as the mock's :active. */
@Composable internal fun Modifier.press(scale: Float = 0.96f, enabled: Boolean = true, role: Role = Role.Button, label: String? = null, onClick: () -> Unit): Modifier {
    val src = remember { MutableInteractionSource() }
    val down by src.collectIsPressedAsState()
    val k by animateFloatAsState(if (down) scale else 1f, tween(120, easing = Look.easeOut), label = "press")
    return this.graphicsLayer { scaleX = k; scaleY = k }
        .clickable(src, null, enabled = enabled, role = role, onClickLabel = null, onClick = onClick)
        .then(if (label != null) Modifier.semantics { contentDescription = label } else Modifier)
}

/** The printed legend you tap to open a module's page (.lg), with its small arrow. */
@Composable internal fun Legend(text: String, onClick: (() -> Unit)?, modifier: Modifier = Modifier, minH: Dp = 44.dp) {
    val c = deck
    Row(modifier.offset(x = (-8).dp).heightIn(min = minH).clip(RoundedCornerShape(10.dp))
        .then(if (onClick != null) Modifier.press(0.96f, onClick = onClick) else Modifier).padding(horizontal = 8.dp),
        verticalAlignment = Alignment.CenterVertically) {
        T(text, dt(15f, FontWeight.SemiBold, 95, spacing = 0.005f, print = true))
        if (onClick != null) { Spacer(Modifier.width(2.dp)); LineIcon(LineIcons.RIGHT, c.ink2, size = 16.dp, stroke = 2f) }
    }
}

/** A legend row: the label on the left, something read-only on the right (.lgrow). */
@Composable internal fun LegendRow(text: String, onClick: (() -> Unit)? = null, right: String? = null, minH: Dp = 44.dp) {
    Row(Modifier.fillMaxWidth().heightIn(min = minH), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
        Legend(text, onClick, minH = minH)
        if (right != null) T(right, dt(13f, FontWeight.SemiBold, tnum = true), deck.ink2, lines = 1)
    }
}

// ---- keys ----

internal enum class KeyKind { NORMAL, TALL, SQUARE, MINI }

/** A push key: a cap riding on its skirt, pressed down 3 on touch. */
@Composable internal fun PushKey(onClick: () -> Unit, modifier: Modifier = Modifier, kind: KeyKind = KeyKind.NORMAL, enabled: Boolean = true,
                                 label: String? = null, wide: Boolean = kind != KeyKind.MINI, content: @Composable () -> Unit) {
    val c = deck
    val src = remember { MutableInteractionSource() }
    val down by src.collectIsPressedAsState()
    val travel = if (kind == KeyKind.MINI) 2.dp else 3.dp
    val y by animateDpAsState(if (down && enabled) travel else 0.dp, tween(100, easing = Look.easeOut), label = "key")
    val outer = if (kind == KeyKind.MINI) 10.dp else 14.dp
    val inner = if (kind == KeyKind.MINI) 9.dp else 13.dp
    Box(modifier.then(if (!wide) Modifier else Modifier.fillMaxWidth())
        .graphicsLayer { alpha = if (enabled) 1f else 0.45f }
        .clip(RoundedCornerShape(outer)).background(c.skirt).padding(bottom = travel)
        .clickable(src, null, enabled = enabled, role = Role.Button, onClick = onClick)
        .then(if (label != null) Modifier.semantics { contentDescription = label } else Modifier)) {
        Box(Modifier.then(if (!wide) Modifier else Modifier.fillMaxWidth()).offset(y = y)
            .raised(RoundedCornerShape(inner), if (down) emptyList() else c.e1, c.key)
            .heightIn(min = when (kind) { KeyKind.MINI -> 30.dp; KeyKind.TALL -> 56.dp; KeyKind.SQUARE -> 88.dp; else -> 44.dp })
            .padding(when (kind) {
                KeyKind.MINI -> PaddingValues(horizontal = 8.dp)
                KeyKind.TALL -> PaddingValues(horizontal = 16.dp, vertical = 8.dp)
                KeyKind.SQUARE -> PaddingValues(start = 8.dp, end = 8.dp, top = 12.dp, bottom = 8.dp)
                else -> PaddingValues(horizontal = 12.dp)
            }),
            contentAlignment = if (kind == KeyKind.TALL || kind == KeyKind.SQUARE) Alignment.CenterStart else Alignment.Center) { content() }
    }
}

/** A key's plain words: 14 semibold, centred. */
@Composable internal fun KeyText(text: String, size: Float = 14f) = T(text, dt(size, FontWeight.SemiBold), lines = 1)

/** A tall key: an icon (optional), a title and a line under it. */
@Composable internal fun TallKeyBody(title: String, sub: String?, icon: String? = null, end: @Composable (() -> Unit)? = null) {
    val c = deck
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        if (icon != null) { LineIcon(icon, c.ink); Spacer(Modifier.width(8.dp)) }
        Column(Modifier.weight(1f)) {
            T(title, dt(15f, FontWeight.SemiBold))
            if (sub != null) T(sub, dt(13f), c.ink2, Modifier.padding(top = 2.dp))
        }
        end?.invoke()
    }
}

/** A tray: keys sitting in a recessed well. */
@Composable internal fun Tray(modifier: Modifier = Modifier, content: @Composable () -> Unit) =
    Box(modifier.fillMaxWidth().well(RoundedCornerShape(16.dp)).padding(8.dp)) { content() }

/** The ink pill: the one main action on a page. */
@Composable internal fun InkPill(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true, full: Boolean = true) {
    val c = deck
    Box(modifier.then(if (full) Modifier.fillMaxWidth() else Modifier).height(48.dp).graphicsLayer { alpha = if (enabled) 1f else 0.35f }
        .clip(RoundedCornerShape(24.dp)).background(c.ink).press(0.97f, enabled) { onClick() }.padding(horizontal = 24.dp), contentAlignment = Alignment.Center) {
        T(text, dt(15f, FontWeight.SemiBold), c.onInk, lines = 1)
    }
}

/** A text button (.tbtn): 44 tall, 14 semibold; danger in warn. */
@Composable internal fun TextKey(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, danger: Boolean = false, fill: Color? = null, minH: Dp = 44.dp, padH: Dp = 12.dp) {
    val c = deck
    Box(modifier.heightIn(min = minH).clip(RoundedCornerShape(22.dp)).then(if (fill != null) Modifier.background(fill) else Modifier)
        .press(0.96f) { onClick() }.padding(horizontal = padH), contentAlignment = Alignment.Center) {
        T(text, dt(14f, FontWeight.SemiBold), if (danger) c.warn else c.ink, lines = 1)
    }
}

/** A counter window (.cnt): a count in a small well. */
@Composable internal fun Counter(n: String, modifier: Modifier = Modifier) =
    Box(modifier.widthIn(min = 40.dp).height(32.dp).well(RoundedCornerShape(8.dp)).padding(horizontal = 8.dp), contentAlignment = Alignment.Center) {
        T(n, dt(15f, FontWeight.SemiBold, 108, tnum = true), lines = 1)
    }

// ---- switches ----

/**
 * The chunky lever (.tg). [row] is the Alerts page's lever, set beside its words; otherwise the lamp, the lever and its
 * printed name stand in a column, as on the faceplate.
 */
@Composable internal fun Lever(on: Boolean, name: String, label: String?, row: Boolean = false, lit: Boolean = true, onChange: (Boolean) -> Unit, modifier: Modifier = Modifier) {
    val c = deck
    val hw = if (row) 32.dp else 36.dp; val hh = if (row) 52.dp else 56.dp
    val lw = if (row) 24.dp else 28.dp; val lh = if (row) 22.dp else 24.dp
    val travel = if (row) 22.dp else 24.dp
    val y by animateDpAsState(if (on) 0.dp else travel, tween(220, easing = Look.easeOut), label = "lever")
    val lamp by animateColorAsState(if (on && lit) c.ink else c.line2, tween(180, easing = Look.easeOut), label = "leverLamp")
    val words by animateColorAsState(if (on) c.ink else c.ink2, tween(180), label = "leverWords")
    val housing = @Composable {
        Canvas(Modifier.size(hw, hh)) {
            val r = 10.dp.toPx()
            drawRoundRect(c.well, cornerRadius = CornerRadius(r))
            drawRoundRect(Brush.verticalGradient(listOf((if (c.dark) Color.Black else c.ink).copy(alpha = if (c.dark) 0.4f else 0.10f), Color.Transparent), 0f, 3.dp.toPx()), cornerRadius = CornerRadius(r))
            drawRect(c.line, Offset(size.width / 2 - 1.dp.toPx(), 10.dp.toPx()), Size(2.dp.toPx(), size.height - 20.dp.toPx()))
            val p = 4.dp.toPx(); val top = p + y.toPx()
            capRect(Offset(p, top), Size(lw.toPx(), lh.toPx()), 7.dp.toPx(), c.key, c.cap)
            val gx = 8.dp.toPx(); val gw = 1.5.dp.toPx()
            drawRect(c.line2, Offset(p + gx, top + 9.dp.toPx()), Size(lw.toPx() - gx * 2, gw))
            drawRect(c.line2, Offset(p + gx, top + 13.dp.toPx()), Size(lw.toPx() - gx * 2, gw))
        }
    }
    val tog = Modifier.toggleable(on, remember { MutableInteractionSource() }, null, role = Role.Switch) { onChange(it) }
        .semantics { contentDescription = name }
    if (row) Row(modifier.then(tog), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(8.dp).clip(CircleShape).background(lamp)); Spacer(Modifier.width(8.dp)); housing()
    } else Column(modifier.heightIn(min = 44.dp).press(0.96f, role = Role.Switch) { onChange(!on) }.semantics { contentDescription = name; stateDescription = if (on) "On" else "Off" }
        .padding(vertical = 4.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Box(Modifier.size(8.dp).clip(CircleShape).background(lamp))
        Spacer(Modifier.height(8.dp))
        housing()
        if (label != null) { Spacer(Modifier.height(8.dp)); T(label, dt(13f, FontWeight.SemiBold, 86, line = 1.1f, print = true), words, lines = 1, align = androidx.compose.ui.text.style.TextAlign.Center) }
    }
}

/** The slide toggle (.sw) for rows: 56 × 32, ink when on. */
@Composable internal fun SlideSwitch(on: Boolean, name: String, enabled: Boolean = true, onChange: (Boolean) -> Unit) {
    val c = deck
    val x by animateDpAsState(if (on) 24.dp else 0.dp, tween(220, easing = Look.easeOut), label = "sw")
    val bg by animateColorAsState(if (on) c.ink else c.well, tween(200, easing = Look.easeOut), label = "swbg")
    Canvas(Modifier.size(64.dp, 44.dp).graphicsLayer { alpha = if (enabled) 1f else 0.4f }
        .toggleable(on, remember { MutableInteractionSource() }, null, enabled, Role.Switch) { onChange(it) }
        .semantics { contentDescription = name }.padding(horizontal = 4.dp, vertical = 6.dp)) {
        val r = 9.dp.toPx()
        drawRoundRect(bg, cornerRadius = CornerRadius(r))
        if (!on) drawRoundRect(Brush.verticalGradient(listOf((if (c.dark) Color.Black else c.ink).copy(alpha = if (c.dark) 0.4f else 0.10f), Color.Transparent), 0f, 3.dp.toPx()), cornerRadius = CornerRadius(r))
        val p = 4.dp.toPx(); val s = 24.dp.toPx(); val left = p + x.toPx()
        capRect(Offset(left, p), Size(s, s), 6.dp.toPx(), c.key, c.cap)
        val gw = 1.5.dp.toPx()
        drawRect(c.line2, Offset(left + 9.dp.toPx(), p + 7.dp.toPx()), Size(gw, s - 14.dp.toPx()))
        drawRect(c.line2, Offset(left + 13.dp.toPx(), p + 7.dp.toPx()), Size(gw, s - 14.dp.toPx()))
    }
}

// ---- knobs ----

private fun polar(c: Float, r: Float, deg: Float) = Offset(c + r * cos(deg * PI.toFloat() / 180f), c + r * sin(deg * PI.toFloat() / 180f))

/**
 * The budget knob: a bezel with 25 ticks, the spent arc in ink (warn once over), the rest up to the budget in faint ink,
 * and a cap whose pointer shows the budget. Turning it follows the finger and keeps the point you grabbed.
 */
@Composable internal fun Knob(value: Double, spent: Double, size: Dp, scale: Double, min: Double, max: Double, step: Double, shownSpent: Float = 1f,
                              label: String, valueText: String, onChange: (Double) -> Unit, modifier: Modifier = Modifier) {
    val c = deck
    val v by rememberUpdatedState(value)
    val change by rememberUpdatedState(onChange)
    Canvas(modifier.size(size)
        .semantics {
            contentDescription = label; stateDescription = valueText
            progressBarRangeInfo = ProgressBarRangeInfo(value.toFloat(), min.toFloat()..max.toFloat(), ((max - min) / step).toInt() - 1)
            setProgress { t -> change(((t / step).roundToInt() * step).coerceIn(min, max)); true }
        }
        .pointerInput(Unit) {
            var prev = 0f; var acc = 0.0
            fun ang(o: Offset) = (atan2(o.y - this.size.height / 2f, o.x - this.size.width / 2f) * 180f / PI.toFloat())
            detectDragGestures(onDragStart = { o -> prev = ang(o); acc = v }) { ch, _ ->
                val a = ang(ch.position); var d = a - prev
                if (d > 180) d -= 360f; if (d < -180) d += 360f
                prev = a
                acc = (acc + d / 270.0 * scale).coerceIn(min, max)
                val next = ((acc / step).roundToInt() * step).coerceIn(min, max)
                if (next != v) change(next)
            }
        }) {
        val s = this.size.minDimension; val cc = s / 2
        val rA = cc * 0.72f; val w = max(5.dp.toPx(), cc * 0.1f); val rC = cc * 0.48f
        fun angOf(x: Double) = 135f + 270f * (x.coerceIn(0.0, scale) / scale).toFloat()
        drawCircle(c.well, cc - 0.5f, Offset(cc, cc))
        for (i in 0..24) {
            val a = 135f + 270f * i / 24f; val big = i % 6 == 0
            drawLine(c.line2, polar(cc, cc * (if (big) 0.84f else 0.87f), a), polar(cc, cc * 0.94f, a), (if (big) 2f else 1.5f).dp.toPx(), StrokeCap.Round)
        }
        val box = Offset(cc - rA, cc - rA); val bs = Size(rA * 2, rA * 2)
        drawArc(c.line, 135f, 270f, false, box, bs, style = Stroke(w, cap = StrokeCap.Round))
        val a = angOf(value); val sa = angOf(minOf(spent * shownSpent, spent))
        if (a > sa + 0.5f) drawArc(c.ink.copy(alpha = 0.22f), sa, a - sa, false, box, bs, style = Stroke(w, cap = StrokeCap.Round))
        if (sa > 135.5f) drawArc(if (spent > value) c.warn else c.ink, 135f, sa - 135f, false, box, bs, style = Stroke(w, cap = StrokeCap.Round))
        capCircle(Offset(cc, cc), rC, c.key, c.cap)
        drawCircle(c.line, rC * 0.78f, Offset(cc, cc), style = Stroke(1.dp.toPx()))
        rotate(a - 270f, Offset(cc, cc)) {
            drawLine(c.ink, Offset(cc, cc - rC + rC * 0.16f), Offset(cc, cc - rC * 0.42f), max(2.5.dp.toPx(), cc * 0.045f), StrokeCap.Round)
        }
    }
}

/**
 * The selector dial: a small knob whose pointer turns to the chosen line, with the choices printed beside it.
 * [small] is the faceplate's narrow version (no lamps, 36 rows); [amber] lights the chosen lamp in amber.
 */
@Composable internal fun SelectorDial(options: List<Pair<String, String?>>, selected: Int, size: Dp, label: String, small: Boolean = false, amber: Boolean = false,
                                      onSelect: (Int) -> Unit, modifier: Modifier = Modifier, tagPrefix: String? = null) {
    val c = deck
    val n = options.size
    val spread = when (n) { 2 -> 30f; 3 -> 36f; else -> 45f }
    val angs = List(n) { i -> if (n == 1) 0f else -spread + 2 * spread * i / (n - 1) }
    val turn by animateFloatAsState(angs[selected.coerceIn(0, n - 1)], tween(320, easing = Look.easeOut), label = "dial")
    Row(modifier, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(if (small) 8.dp else 12.dp)) {
        Canvas(Modifier.size(size).clip(CircleShape).clickable(role = Role.Button, onClickLabel = "Turn to the next choice") { onSelect((selected + 1) % n) }
            .semantics { contentDescription = "$label: turn to the next choice" }) {
            val cc = this.size.minDimension / 2
            drawCircle(c.well, cc - 0.5f, Offset(cc, cc))
            angs.forEachIndexed { i, a -> drawLine(if (i == selected) c.ink else c.line2, polar(cc, cc * 0.8f, a), polar(cc, cc * 0.95f, a), 2.dp.toPx(), StrokeCap.Round) }
            capCircle(Offset(cc, cc), cc * 0.66f, c.key, c.cap)
            rotate(turn, Offset(cc, cc)) { drawLine(c.ink, Offset(cc + cc * 0.18f, cc), Offset(cc + cc * 0.56f, cc), 2.5.dp.toPx(), StrokeCap.Round) }
        }
        Column(Modifier.weight(1f)) {
            options.forEachIndexed { i, (t, sub) ->
                val on = i == selected
                val col by animateColorAsState(if (on) c.ink else c.ink2, tween(160), label = "opt")
                Row(Modifier.fillMaxWidth().offset(x = (-8).dp).heightIn(min = if (small) 36.dp else 44.dp).clip(RoundedCornerShape(10.dp))
                    .selectable(on, role = Role.RadioButton) { onSelect(i) }
                    .then(if (tagPrefix != null) Modifier.testTag("$tagPrefix$i") else Modifier).padding(horizontal = 8.dp),
                    verticalAlignment = Alignment.CenterVertically) {
                    if (!small) {
                        val lampC by animateColorAsState(if (on) (if (amber) c.acc else c.ink) else c.line2, tween(180), label = "optLamp")
                        Box(Modifier.size(8.dp).clip(CircleShape).background(lampC)); Spacer(Modifier.width(8.dp))
                    }
                    Column(Modifier.weight(1f, fill = false)) {
                        T(t, if (small) dt(13f, if (on) FontWeight.SemiBold else FontWeight.Medium, 90) else dt(14f, if (on) FontWeight.SemiBold else FontWeight.Medium), col, lines = 1)
                        if (sub != null) T(sub, dt(13f), c.ink2, lines = 1)
                    }
                }
            }
        }
    }
}


/** A sliding selector with n positions (.slide): a cap in a 44 well, the printed names under it. */
@Composable internal fun SlideSelect(options: List<String>, selected: Int, label: String, onSelect: (Int) -> Unit, modifier: Modifier = Modifier) {
    val c = deck
    val n = options.size
    val pos by animateFloatAsState(selected.toFloat(), tween(300, easing = Look.easeDrawer), label = "slide")
    BoxWithConstraints(modifier.fillMaxWidth().semantics { contentDescription = label }) {
        val w = maxWidth
        val capW = (w - 8.dp) / n
        Box(Modifier.fillMaxWidth().height(44.dp).well(RoundedCornerShape(12.dp)))
        Canvas(Modifier.padding(start = 4.dp, top = 4.dp).size(capW, 36.dp).graphicsLayer { translationX = pos * capW.toPx() }) {
            capRect(Offset.Zero, size, 9.dp.toPx(), c.key, c.cap)
            val gw = 1.5.dp.toPx(); val mid = size.width / 2
            drawRect(c.line2, Offset(mid - 3.dp.toPx(), 12.dp.toPx()), Size(gw, size.height - 24.dp.toPx()))
            drawRect(c.line2, Offset(mid + 2.dp.toPx(), 12.dp.toPx()), Size(gw, size.height - 24.dp.toPx()))
        }
        Row(Modifier.fillMaxWidth()) {
            options.forEachIndexed { i, t ->
                val on = i == selected
                val col by animateColorAsState(if (on) c.ink else c.ink2, tween(160), label = "so")
                Box(Modifier.weight(1f).heightIn(min = 72.dp).selectable(on, role = Role.RadioButton) { onSelect(i) }.padding(top = 52.dp),
                    contentAlignment = Alignment.TopCenter) {
                    T(t, dt(13f, FontWeight.SemiBold, 90, line = 1.1f, print = true), col, align = androidx.compose.ui.text.style.TextAlign.Center)
                }
            }
        }
    }
}

/** Widens a block by [h] on each side, as the mock's negative side margins do. */
internal fun Modifier.bleed(h: Dp): Modifier = this.layout { m, cs ->
    val extra = h.roundToPx() * 2
    val p = m.measure(cs.copy(minWidth = (cs.minWidth + extra).coerceAtLeast(0), maxWidth = if (cs.hasBoundedWidth) cs.maxWidth + extra else cs.maxWidth))
    layout((p.width - extra).coerceAtLeast(0), p.height) { p.place(-h.roundToPx(), 0) }
}

/** "Wed 30 Dec" */
internal fun dayLong(d: String): String = listOf("Sun", "Mon", "Tue", "Wed", "Thu", "Fri", "Sat")[Dates.parse(d).get(java.util.Calendar.DAY_OF_WEEK) - 1] + " " + dayMonth(d)
