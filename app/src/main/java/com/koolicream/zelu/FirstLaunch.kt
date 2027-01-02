package com.koolicream.zelu

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.border
import kotlinx.coroutines.delay
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.res.imageResource
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.foundation.selection.toggleable
import androidx.compose.animation.togetherWith
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin

// First launch: the launch mark turns into a gold coin, and that same coin carries you through your name, the day your
// month starts, messages and reminders. Pages, letters and cards are Home's; the gold coin is the only colour, and the Zelu
// icon keeps its own colours.

private object Fl {
    val dark get() = ZTheme.dark
    // Home's own page, ink and cards, so nothing changes colour on the way in.
    val page get() = Look.colors.page
    val ink get() = Look.colors.ink
    val soft get() = Look.colors.ink2
    val card get() = Look.colors.card
    val income get() = Look.colors.moneyIn
}

private fun cl(t: Float) = t.coerceIn(0f, 1f)
private fun lerp(a: Float, b: Float, t: Float) = a + (b - a) * t
private fun out(t: Float) = 1f - (1f - t) * (1f - t) * (1f - t)
private fun io(t: Float) = if (t < .5f) 4f * t * t * t else 1f - (-2f * t + 2f).let { it * it * it } / 2f

// With Android's animations turned off, every scene jumps straight to its finished picture.
@Composable private fun motionOff(): Boolean {
    val cr = LocalContext.current.contentResolver
    return remember { android.provider.Settings.Global.getFloat(cr, android.provider.Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f }
}

// A clock for a scene: runs from 0 to total ms once.
@Composable private fun sceneClock(total: Float, key: Any = Unit): Float {
    val off = motionOff()
    val t = remember(key) { Animatable(0f) }
    LaunchedEffect(key) { if (off) t.snapTo(total) else t.animateTo(total, tween(total.toInt(), easing = LinearEasing)) }
    return t.value
}

/** Where the last screen left the coin, in window pixels, so the next screen picks up the same coin.
 *  edge: standing on its edge (the working-day wheel); otherwise facing you. */
internal object FlCoin {
    var x = Float.NaN; var y = 0f; var r = 0f; var edge = false
    fun set(x: Float, y: Float, r: Float, edge: Boolean = false) { this.x = x; this.y = y; this.r = r; this.edge = edge }
}

// ---- the coin ----------------------------------------------------------------------------------------------------

private val GOLD = listOf(Color(0xFFBE8C34), Color(0xFFF6DA92), Color(0xFFC9963F), Color(0xFFFFF1C2), Color(0xFFA8752A),
    Color(0xFFE9BE6A), Color(0xFFBE8C34))

private fun DrawScope.markPath(k: Float, cx: Float, cy: Float, p: FloatArray, dx: Float = 0f, dy: Float = 0f) = Path().apply {
    moveTo((p[0] - 36f) * k + cx + dx, (p[1] - 36f) * k + cy + dy)
    for (j in 2 until p.size step 2) lineTo((p[j] - 36f) * k + cx + dx, (p[j + 1] - 36f) * k + cy + dy)
}

/** The Zelu mark on its own brown tile, centred at c, side s. */
private fun DrawScope.zeluTile(c: Offset, s: Float, alpha: Float = 1f) {
    drawRoundRect(Brush.verticalGradient(listOf(Color(ZeluMark.TOP), Color(ZeluMark.BOTTOM)), c.y - s / 2, c.y + s / 2),
        Offset(c.x - s / 2, c.y - s / 2), Size(s, s), CornerRadius(s * .24f), alpha = alpha)
    val k = s / 72f
    ZeluMark.LINES.forEach { (col, p) ->
        drawPath(markPath(k, c.x, c.y, p), Color(col), alpha = alpha,
            style = Stroke(ZeluMark.STROKE * k, cap = StrokeCap.Round, join = StrokeJoin.Round))
    }
}

/** A minted gold face: brushed gold, lathe rings, milled rim, the Zelu mark raised out of it, light moving with the turn. */
private fun DrawScope.coinFace(c: Offset, r: Float, light: Float, turn: Float) {
    drawCircle(Brush.sweepGradient(GOLD, c), r, c)
    for (i in 1..9) drawCircle(Color(0x18FFF0C8), r * (.18f + i * .07f), c, style = Stroke(.8f))
    drawCircle(Color(0xFFD6A448), r * .93f, c, style = Stroke(r * .12f))
    for (i in 0 until 60) {
        val a = i / 60f * 2f * PI.toFloat()
        drawLine(if (i % 2 == 0) Color(0x66502E08) else Color(0x66FFECB4),
            Offset(c.x + cos(a) * r * .88f, c.y + sin(a) * r * .88f), Offset(c.x + cos(a) * r * .99f, c.y + sin(a) * r * .99f), max(.8f, r * .03f))
    }
    val k = r * .62f / 21f
    val st = Stroke(ZeluMark.STROKE * k, cap = StrokeCap.Round, join = StrokeJoin.Round)
    ZeluMark.LINES.forEach { (_, p) -> drawPath(markPath(k, c.x, c.y, p, r * .03f, r * .035f), Color(0xA6462806), style = st) }
    ZeluMark.LINES.forEach { (_, p) -> drawPath(markPath(k, c.x, c.y, p, -r * .025f, -r * .025f), Color(0xD9FFF6D6), style = st) }
    val sg = Brush.verticalGradient(listOf(Color(0xFFF0C870), Color(0xFFB07A28)), c.y - r * .5f, c.y + r * .5f)
    ZeluMark.LINES.forEach { (_, p) -> drawPath(markPath(k, c.x, c.y, p), sg, style = st) }
    val hx = sin(turn * 1.3f) * r
    drawCircle(Brush.linearGradient(listOf(Color.Transparent, Color(0x47FFFFF0), Color.Transparent),
        Offset(c.x + hx - r * .6f, c.y - r), Offset(c.x + hx + r * .6f, c.y + r)), r, c)
    if (light < 1f) drawCircle(Color.Black, r, c, alpha = (1f - light) * .45f)
    drawCircle(Color(0xB3462C0A), r - .5f, c, style = Stroke(1f))
}

/** The coin turning about its upright axis (spinV) or its flat axis (flip), with its milled edge showing as it turns. */
/** Pre-rendered 3D frames, loaded once by FirstLaunchFlow: coin_spin (72 frames of a turn about the upright axis, 9 x 8 tiles
 *  of 220 px, frame 0 face-on) and coin_rim (16 frames of the coin lying flat, turning by one ridge, 204 x 59 each). */
internal object CoinArt { var flip: androidx.compose.ui.graphics.ImageBitmap? = null; var spin: androidx.compose.ui.graphics.ImageBitmap? = null; var rim: androidx.compose.ui.graphics.ImageBitmap? = null }

private fun DrawScope.coin(c: Offset, r: Float, angle: Float, upright: Boolean = true, alpha: Float = 1f) {
    val sp = CoinArt.spin
    if (upright && sp != null) {
        val n = 72; val i = ((Math.round(angle / (2f * PI.toFloat()) * n) % n) + n) % n; val s = (r * 260f / 120f).toInt()
        drawImage(sp, androidx.compose.ui.unit.IntOffset((i % 9) * 220, (i / 9) * 220), androidx.compose.ui.unit.IntSize(220, 220),
            androidx.compose.ui.unit.IntOffset((c.x - s / 2f).toInt(), (c.y - s / 2f).toInt()), androidx.compose.ui.unit.IntSize(s, s),
            alpha = alpha, filterQuality = androidx.compose.ui.graphics.FilterQuality.High)
        return
    }
    val co = cos(angle); val si = sin(angle); val s = max(.03f, abs(co)); val edge = abs(si) * r * .26f
    drawContext.canvas.saveLayer(androidx.compose.ui.geometry.Rect(c.x - r * 1.4f, c.y - r * 1.4f, c.x + r * 1.4f, c.y + r * 1.4f),
        androidx.compose.ui.graphics.Paint().apply { this.alpha = alpha })
    if (!Fl.dark) drawOval(Color(0x2E1E1408), Offset(c.x - r * .8f, c.y + r + 4f), Size(r * 1.6f, 8f))
    val off = if (co >= 0) -edge / 2 else edge / 2
    if (upright) {
        drawOval(Color(0xFF7A5418), Offset(c.x - r * s + off * 2, c.y - r), Size(2 * r * s, 2 * r))
        drawRect(Brush.verticalGradient(listOf(Color(0xFF4A2E08), Color(0xFFFFF1C2), Color(0xFF3A2406)), c.y - r, c.y + r),
            Offset(c.x - abs(off), c.y - r), Size(abs(off) * 2 + .5f, 2 * r))
        scale(s, 1f, Offset(c.x - off, c.y)) { coinFace(Offset(c.x - off, c.y), r, .62f + .38f * s, angle) }
    } else {
        drawOval(Color(0xFF7A5418), Offset(c.x - r, c.y - r * s - off * 2), Size(2 * r, 2 * r * s))
        drawRect(Brush.horizontalGradient(listOf(Color(0xFF5A3A10), Color(0xFFF0CF80), Color(0xFF5A3A10)), c.x - r, c.x + r),
            Offset(c.x - r, c.y - abs(off)), Size(2 * r, abs(off) * 2 + .5f))
        scale(1f, s, Offset(c.x, c.y + off)) { coinFace(Offset(c.x, c.y + off), r, .62f + .38f * s, angle) }
    }
    drawContext.canvas.restore()
}

/** The splash coin, pre-rendered in 3D: 72 frames of one full flip about its flat axis, 9 x 8 tiles of 220 px
 *  (res/drawable-nodpi/coin_atlas.webp). The coin is 120/260 of a tile's width. angle uses coin()'s convention: PI is face-on. */
private fun DrawScope.coin3d(img: androidx.compose.ui.graphics.ImageBitmap, c: Offset, r: Float, angle: Float) {
    val n = 72; val i = ((Math.round((angle - PI.toFloat()) / (2f * PI.toFloat()) * n) % n) + n) % n
    val s = (r * 260f / 120f).toInt()
    drawImage(img, androidx.compose.ui.unit.IntOffset((i % 9) * 220, (i / 9) * 220), androidx.compose.ui.unit.IntSize(220, 220),
        androidx.compose.ui.unit.IntOffset((c.x - s / 2f).toInt(), (c.y - s / 2f).toInt()), androidx.compose.ui.unit.IntSize(s, s),
        filterQuality = androidx.compose.ui.graphics.FilterQuality.High)
}

@Composable private fun FlButton(text: String, alpha: Float = 1f, onClick: () -> Unit) {
    Box(Modifier.fillMaxWidth().height(52.dp).graphicsLayer { this.alpha = alpha }.clip(RoundedCornerShape(26.dp))
        .background(Fl.ink).clickable(enabled = alpha > .5f) { onClick() }, contentAlignment = Alignment.Center) {
        Text(text, color = Fl.page, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
    }
}

/** Secondary action: outlined pill, ink text, under the primary's weight. */
@Composable private fun FlSecondary(text: String, alpha: Float = 1f, onClick: () -> Unit) {
    Box(Modifier.padding(horizontal = 24.dp).heightIn(min = 48.dp).graphicsLayer { this.alpha = alpha }.clip(RoundedCornerShape(24.dp))
        .border(1.dp, Fl.ink.copy(alpha = if (Fl.dark) .20f else .14f), RoundedCornerShape(24.dp))
        .clickable(enabled = alpha > .5f) { onClick() }.padding(horizontal = 20.dp), contentAlignment = Alignment.Center) {
        Text(text, color = Fl.ink, fontSize = 15.sp, fontWeight = FontWeight.Medium, textAlign = TextAlign.Center)
    }
}

@Composable private fun FlLink(text: String, alpha: Float = 1f, onClick: () -> Unit) {
    Box(Modifier.heightIn(min = 48.dp).graphicsLayer { this.alpha = alpha }.clickable(enabled = alpha > .5f) { onClick() }.padding(horizontal = 8.dp),
        contentAlignment = Alignment.Center) { Text(text, color = Fl.soft, fontSize = 14.sp, maxLines = 1, softWrap = false) }
}

@Composable private fun FlQuiet(text: String, alpha: Float = 1f, onClick: () -> Unit) {
    Box(Modifier.fillMaxWidth().heightIn(min = 44.dp).graphicsLayer { this.alpha = alpha }.clickable(enabled = alpha > .5f) { onClick() },
        contentAlignment = Alignment.Center) { Text(text, color = Fl.soft, fontSize = 14.sp, maxLines = 1, softWrap = false) }
}

// ---- 1. launch: the logo on screen turns into the coin, is tossed and lands back as the icon -----------------------

@Composable internal fun FlIntro(onDone: () -> Unit) {
    // From Android 12 on the phone itself shows the round logo first: it stays where it is, the name comes in under it, and it turns into
    // the coin. Before that nothing was shown, so the mark draws itself in. Timeline (ms): the mark 0-1900, into the coin 1900-2350, one
    // real toss 2350-FLY_END, spring landing, then it flips back into the icon. A tap runs the rest at four times the speed.
    val shown = remember { android.os.Build.VERSION.SDK_INT >= 31 }
    val FLIP = 1900f; val TOSS = 2350f; val FLY = 1500f; val LAND = TOSS + FLY; val SETTLE = 420f; val TURN = 300f
    val total = LAND + SETTLE + TURN; val start = if (shown) FLIP - 800f else 0f
    val off = motionOff()
    val clock = remember { Animatable(start) }
    val scope = rememberCoroutineScope()
    val haptic = LocalHapticFeedback.current
    LaunchedEffect(Unit) {
        if (off) clock.snapTo(total) else clock.animateTo(total, tween((total - start).toInt(), easing = LinearEasing))
        onDone()
    }
    val ms = clock.value
    LaunchedEffect(ms >= LAND) { if (ms >= LAND && !off) haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove) }
    val gold = if (Fl.dark) Color(0xFFF2C27A) else Color(0xFFC98E3F)
    val measurer = rememberTextMeasurer()
    val coinImg = androidx.compose.ui.graphics.ImageBitmap.imageResource(R.drawable.coin_atlas)
    val window = androidx.compose.ui.platform.LocalView.current; var top by remember { mutableFloatStateOf(0f) }
    Canvas(Modifier.fillMaxSize().onGloballyPositioned { top = it.positionInWindow().y }.background(Fl.page).pointerInput(Unit) {
        detectTapGestures {
            val left = total - clock.value
            if (left > 0f) scope.launch { clock.animateTo(total, tween((left / 4f).toInt(), easing = LinearEasing)) }
        }
    }) {
        fun part(st: Float, l: Float) = androidx.compose.animation.core.FastOutSlowInEasing.transform(cl((ms - st) / l))
        val rest = Offset(size.width / 2, size.height / 2 - 30.dp.toPx())
        // The phone's logo: a circle 160 wide in the middle of the whole window, the mark on the icon's 240 wide grid.
        val first = if (shown) Offset(size.width / 2, window.height / 2f - top) else rest
        val mark = 92.dp.toPx(); val k = mark / 72f; val logo = if (shown) 80.dp.toPx() else mark / 2
        val home = Offset(size.width / 2, 108.dp.toPx())                // where the name screen's icon sits (Skip row 44, gap 32, half the icon 32)
        val small = 32.dp.toPx()
        if (ms < FLIP) {
            if (shown) roundLogo(first, logo)
            else {
                val tileIn = part(820f, 460f)
                if (tileIn > 0f) drawRoundRect(Brush.verticalGradient(listOf(Color(ZeluMark.TOP), Color(ZeluMark.BOTTOM)), rest.y - mark / 2, rest.y + mark / 2),
                    Offset(rest.x - mark / 2, rest.y - mark / 2), Size(mark, mark), CornerRadius(mark * .24f), alpha = tileIn)
                val from = listOf(Offset(-1.1f, .55f), Offset(1.15f, -.45f), Offset(.95f, 1f))
                ZeluMark.LINES.forEachIndexed { i, (col, p) ->
                    val a = part(60f + i * 200f, 760f); if (a <= 0f) return@forEachIndexed
                    drawPath(markPath(k, rest.x, rest.y, p, from[i].x * mark * (1 - a), from[i].y * mark * (1 - a)), Color(col),
                        alpha = min(1f, a * 2.2f), style = Stroke(ZeluMark.STROKE * k, cap = StrokeCap.Round, join = StrokeJoin.Round))
                }
            }
        } else if (ms < TOSS) {
            val t = io(cl((ms - FLIP) / (TOSS - FLIP))); val a = t * PI.toFloat(); val sy = max(.03f, abs(cos(a)))
            val at = Offset(first.x, lerp(first.y, rest.y, t)); val r = lerp(logo, mark / 2, t)
            if (a < PI / 2) scale(1f, sy, at) { if (shown) roundLogo(at, r) else zeluTile(at, mark) } else coin3d(coinImg, at, r, a)
        } else if (ms < LAND) {
            // One throw under gravity: up past the top of the screen, slowing, then down onto the icon's spot.
            // Rise h above the start, fall d from the top; g is chosen so the whole flight takes FLY ms.
            val h = rest.y + mark * 1.2f; val d = h + (home.y - rest.y)
            val tUp = FLY * kotlin.math.sqrt(h) / (kotlin.math.sqrt(h) + kotlin.math.sqrt(d))
            val g = 2f * h / (tUp * tUp); val v0 = g * tUp
            val t = ms - TOSS; val y = rest.y - (v0 * t - g * t * t / 2f)
            val u = t / FLY
            val r = lerp(mark / 2, small, cl((t - tUp) / (FLY - tUp)))
            val spin = PI.toFloat() + 8f * PI.toFloat() * (1f - (1f - u) * (1f - u))      // fast off the hand, slower as it falls
            coin3d(coinImg, Offset(rest.x, y), r, spin)
        } else {
            // Lands on a spring (a small bounce), then turns back into the icon.
            val t = (ms - LAND) / 1000f; val w = 22f; val z = .8f
            val bounce = if (ms < LAND + SETTLE) -small * .35f * exp(-z * w * t) * sin(w * kotlin.math.sqrt(1 - z * z) * t) else 0f
            val c = Offset(home.x, home.y + bounce)
            val turn = io(cl((ms - LAND - SETTLE) / TURN))
            val a = PI.toFloat() + turn * PI.toFloat(); val sy = max(.03f, abs(cos(a)))
            if (turn > .5f) scale(1f, sy, c) { zeluTile(c, small * 2) } else coin3d(coinImg, c, small, a)
        }
        val n = part(1150f, 460f) * (1f - cl((ms - FLIP + 50f) / 200f))
        if (n > 0f) {
            val word = TextStyle(fontFamily = Look.fonts.word, fontSize = 40.sp, fontWeight = FontWeight.SemiBold)
            val ze = measurer.measure("Ze", word.copy(color = Fl.ink)); val lu = measurer.measure("lu", word.copy(color = gold))
            val w = ze.size.width + lu.size.width; val ty = first.y + logo + 24.dp.toPx() + (1 - n) * 14.dp.toPx()
            drawText(ze, topLeft = Offset(first.x - w / 2, ty), alpha = n)
            drawText(lu, topLeft = Offset(first.x - w / 2 + ze.size.width, ty), alpha = n)
        }
    }
}

// ---- 2. name ---------------------------------------------------------------------------------------------------------

@Composable internal fun FlName(onNext: () -> Unit) {
    val context = LocalContext.current
    var name by remember { mutableStateOf(Profile.name(context)) }
    val go = { Profile.save(context, name.trim()); Profile.markAsked(context); onNext() }
    val focus = remember { FocusRequester() }
    val kb = androidx.compose.ui.platform.LocalSoftwareKeyboardController.current
    // keyboard opens with the screen: wait for the screen change to finish, focus the field, then ask for the keyboard
    LaunchedEffect(Unit) { delay(500); runCatching { focus.requestFocus() }; delay(50); kb?.show() }
    Column(Modifier.fillMaxSize().padding(horizontal = 24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.CenterEnd) {
            Box(Modifier.graphicsLayer { alpha = if (name.isBlank()) 1f else 0f }) { if (name.isBlank()) FlSkip { Profile.markAsked(context); onNext() } else Spacer(Modifier.height(44.dp)) }
        }
        Canvas(Modifier.padding(top = 32.dp).size(64.dp)) { zeluTile(center, size.width) }
        Spacer(Modifier.height(24.dp))
        Text(stringResource(R.string.fl_call_you), color = Fl.ink, fontSize = 34.sp, fontWeight = FontWeight.Medium,
            lineHeight = 37.sp, letterSpacing = (-.5).sp, textAlign = TextAlign.Center)
        Spacer(Modifier.height(16.dp))
        BasicTextField(name, { name = it.take(40) }, singleLine = true,
            textStyle = TextStyle(fontFamily = FlFont, color = Fl.ink, fontSize = 36.sp, fontWeight = FontWeight.Medium, textAlign = TextAlign.Center),
            cursorBrush = SolidColor(Color(0xFFC98E3F)),
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words, imeAction = ImeAction.Done),
            keyboardActions = KeyboardActions(onDone = { if (name.isNotBlank()) go() }),
            modifier = Modifier.fillMaxWidth().focusRequester(focus),
            decorationBox = { inner ->
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                        if (name.isEmpty()) Text(stringResource(R.string.your_name), color = if (Fl.dark) Color(0xFF8E8E93) else Color(0xFF8A8A8A),
                            fontSize = 36.sp, fontWeight = FontWeight.Medium)
                        inner()
                    }
                    Spacer(Modifier.height(8.dp))
                    Box(Modifier.fillMaxWidth(if (name.isEmpty()) .1f else 1f).height(1.5.dp).background(Color(0xFFC98E3F)))
                }
            })

        Spacer(Modifier.weight(1f))
        FlButton(stringResource(R.string.continue_label), if (name.isBlank()) 0f else 1f) { go() }
        Spacer(Modifier.height(24.dp))
    }
}

@Composable private fun FlSkip(onClick: () -> Unit) {
    Box(Modifier.heightIn(min = 44.dp).clickable { onClick() }.padding(horizontal = 8.dp), contentAlignment = Alignment.Center) {
        Text(stringResource(R.string.skip_label), color = Fl.soft, fontSize = 15.sp)
    }
}

// ---- 3. month: a gold crown for a date, or the coin on its edge for a working day ------------------------------------

private val WD = listOf(true to 3, true to 2, true to 1, false to 1, false to 2, false to 3)   // fromEnd to n

private fun flPretty(ymd: String): String = java.text.SimpleDateFormat("EEE d MMM", java.util.Locale.getDefault())
    .format(java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.US).parse(ymd)!!)

private fun flShort(ymd: String): String = java.text.SimpleDateFormat("d MMM", java.util.Locale.getDefault())
    .format(java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.US).parse(ymd)!!)

private fun wdLabel(i: Int) = listOf("3rd last", "2nd last", "Last", "1st", "2nd", "3rd")[i]

@Composable internal fun FlMonth(onNext: () -> Unit) {
    val context = LocalContext.current
    val start = MonthCycle.rule
    var wd by remember { mutableStateOf(false) }   // always opens on a date; the working day is one tap away
    var sat by remember { mutableStateOf(start.sat) }
    val day = remember { Animatable(if (start.payday && start.fixed) start.day.toFloat() else 1f) }
    val wdi = remember { Animatable(if (start.payday && !start.fixed) WD.indexOf(start.fromEnd to start.n).coerceAtLeast(0).toFloat() else 2f) }
    val enter = sceneClock(2400f)
    val exit = remember { Animatable(0f) }
    val morph = remember { Animatable(if (wd) 1f else 0f) }
    val off = motionOff()
    LaunchedEffect(wd) { if (off) morph.snapTo(if (wd) 1f else 0f) else morph.animateTo(if (wd) 1f else 0f, tween(1600, easing = LinearEasing)) }
    val d = day.value.roundToInt().coerceIn(1, 31)
    val w = wdi.value.roundToInt().coerceIn(0, 5)
    fun rule() = if (wd) MonthCycle.Rule(payday = true, fixed = false, fromEnd = WD[w].first, n = WD[w].second, sat = sat)
        else if (d == 1) MonthCycle.Rule() else MonthCycle.Rule(payday = true, fixed = true, day = d)
    // the budget month that holds today, under the rule being chosen, e.g. "25 Dec – 24 Jan"
    val span = remember(wd, d, w, sat) {
        val r = rule(); val (from, to) = MonthCycle.rangeFor(r, MonthCycle.monthOfFor(r, Dates.today()))
        "${flShort(from)} – ${flShort(to)}"
    }
    // the words follow the wheel in: they rise once the crown has grown, and fade while it changes shape
    val mv = morph.value; val changing = if (mv > 0f && mv < 1f) 1f - cl(minOf(mv, 1f - mv) * 8f) else 1f
    val textIn = out(cl((enter - 1900f) / 400f)) * changing
    var colTop by remember { mutableFloatStateOf(0f) }; var wheelTop by remember { mutableFloatStateOf(0f) }
    val dens = androidx.compose.ui.platform.LocalDensity.current.density
    val scope = rememberCoroutineScope()
    // On a short phone or with large letters the page scrolls above its buttons, which always stay in sight.
    Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally) {
        Column(Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()).onGloballyPositioned { colTop = it.positionInWindow().y }, horizontalAlignment = Alignment.CenterHorizontally) {
        Box(Modifier.fillMaxWidth().padding(horizontal = 24.dp), contentAlignment = Alignment.CenterEnd) { FlSkip { onNext() } }
        Spacer(Modifier.height(16.dp))
        Text(stringResource(if (wd) R.string.fl_month_wd else R.string.fl_month_day), color = Fl.ink, fontSize = 34.sp,
            fontWeight = FontWeight.Medium, lineHeight = 37.sp, letterSpacing = (-.5).sp, textAlign = TextAlign.Center,
            modifier = Modifier.padding(horizontal = 24.dp).graphicsLayer { alpha = textIn; translationY = (1 - textIn) * 10.dp.toPx() })
        Text(stringResource(R.string.fl_month_why), color = Fl.soft, fontSize = 15.sp, lineHeight = 21.sp, textAlign = TextAlign.Center,
            modifier = Modifier.padding(start = 24.dp, end = 24.dp, top = 8.dp).graphicsLayer { alpha = textIn })
        Spacer(Modifier.height(8.dp))
        Box(Modifier.fillMaxWidth().height(if (wd) 244.dp else 260.dp).onGloballyPositioned { wheelTop = it.positionInWindow().y }
            .semantics {
                // TalkBack: read the choice, swipe up or down to change it
                if (wd) { stateDescription = "${wdLabel(w)} working day"; progressBarRangeInfo = ProgressBarRangeInfo(w.toFloat(), 0f..5f, 4)
                    setProgress { v -> scope.launch { wdi.snapTo(v.roundToInt().coerceIn(0, 5).toFloat()) }; true } }
                else { stateDescription = "Day $d"; progressBarRangeInfo = ProgressBarRangeInfo(d.toFloat(), 1f..31f, 29)
                    setProgress { v -> scope.launch { day.snapTo(v.roundToInt().coerceIn(1, 31).toFloat()) }; true } }
            }) { MonthWheel(day, wdi, mv, wd, enter, 108f - (wheelTop - colTop) / dens, exit.value) }
        if (wd) Text(stringResource(R.string.fl_working_day), color = Fl.ink, fontSize = 34.sp, fontWeight = FontWeight.Medium,
            letterSpacing = (-.5).sp, modifier = Modifier.graphicsLayer { alpha = textIn })
        Spacer(Modifier.height(if (wd) 16.dp else 0.dp))
        Column(Modifier.graphicsLayer { alpha = textIn }, horizontalAlignment = Alignment.CenterHorizontally) {
            Text(stringResource(R.string.fl_this_month), color = Fl.soft, fontSize = 13.sp, lineHeight = 16.sp)
            Spacer(Modifier.height(4.dp))
            // the dates change as the crown turns: they roll in briefly, unless motion is off
            androidx.compose.animation.AnimatedContent(span, label = "span", transitionSpec = {
                if (off) androidx.compose.animation.EnterTransition.None togetherWith androidx.compose.animation.ExitTransition.None
                else (androidx.compose.animation.fadeIn(tween(140)) + androidx.compose.animation.slideInVertically(tween(140)) { it / 8 }) togetherWith
                    androidx.compose.animation.fadeOut(tween(90))
            }) { t ->
                Text(t, color = Fl.ink, fontSize = 28.sp, lineHeight = 34.sp, fontWeight = FontWeight.Medium, letterSpacing = (-.5).sp,
                    style = TextStyle(fontFamily = FlFont, fontFeatureSettings = "tnum"))
            }
            if (wd) { Spacer(Modifier.height(4.dp)); Text(stringResource(R.string.fl_weekends_move), color = Fl.soft, fontSize = 13.sp, lineHeight = 16.sp) }
        }
        if (wd) {
            Spacer(Modifier.height(8.dp))
            androidx.compose.foundation.layout.Row(Modifier.fillMaxWidth().heightIn(min = 48.dp).padding(horizontal = 24.dp).graphicsLayer { alpha = textIn }
                .toggleable(value = sat, enabled = textIn > .5f, role = androidx.compose.ui.semantics.Role.Switch) { sat = it },
                verticalAlignment = Alignment.CenterVertically) {
                Text(stringResource(R.string.fl_sat_working), color = Fl.ink, fontSize = 15.sp, modifier = Modifier.weight(1f))
                Switch(sat, null, colors = SwitchDefaults.colors(checkedTrackColor = Color(0xFFC98E3F), checkedThumbColor = Color.White,
                    uncheckedTrackColor = if (Fl.dark) Color(0xFF3A3A3C) else Color(0xFFD9D9D9), uncheckedBorderColor = Color.Transparent, uncheckedThumbColor = Color.White))
            }
        }
        }
        Spacer(Modifier.height(8.dp))
        FlSecondary(stringResource(if (wd) R.string.fl_use_date else R.string.fl_use_wd), textIn) { wd = !wd }
        Spacer(Modifier.height(12.dp))
        Box(Modifier.padding(horizontal = 24.dp)) { FlButton(stringResource(R.string.continue_label), textIn * (1f - exit.value)) {
            if (exit.value > 0f) return@FlButton
            MonthCycle.save(context, rule())
            // the crown shrinks back into the coin, which turns to face you; the next screen carries it on
            scope.launch { if (!wd && !off) exit.animateTo(1f, tween(900, easing = LinearEasing)); onNext() }
        } }
        Spacer(Modifier.height(24.dp))
    }
}

/** Drag 1:1, rubber-band past the ends, and on release carry the flick into a spring that settles on a whole step. */
private suspend fun settle(f: Animatable<Float, androidx.compose.animation.core.AnimationVector1D>, vStepsPerSec: Float, lo: Float, hi: Float) {
    val target = (f.value + vStepsPerSec * .18f).roundToInt().toFloat().coerceIn(lo, hi)
    f.animateTo(target, spring(dampingRatio = .85f, stiffness = 170f), initialVelocity = vStepsPerSec)
}

private fun rubber(v: Float, lo: Float, hi: Float) = when { v < lo -> lo - (lo - v) * .45f; v > hi -> hi + (v - hi) * .45f; else -> v }

// The crown, as in the approved mock: a big gold crown seen slightly from above (R 400, tilted 30°, rim 104 tall), its
// brushed top face with turning minute marks, the knurled rim with the days engraved in it. Sizes are in dp.
private const val CR = 400f; private val CSN = sin(30f * PI.toFloat() / 180f); private const val CRIM = 104f; private const val CFRONT = 96f
private val CSTEP = 13f * PI.toFloat() / 180f
private const val EK = .8f; private const val ESN = .36f; private const val ERIM = 120f; private const val EVIS = 118f; private const val EX0 = -100f; private const val EGAP = 46f

private fun stops(vararg p: Pair<Float, Long>) = p.map { it.first to Color(it.second) }.toTypedArray()
private val RIM_STOPS = stops(0f to 0xFF2A1A06, .2f to 0xFF6B4512, .33f to 0xFFA8752A, .37f to 0xFFF3D48A, .385f to 0xFFFFF1C8, .40f to 0xFFC99542,
    .47f to 0xFF8A5C1E, .58f to 0xFFA67430, .66f to 0xFFE2B866, .68f to 0xFF9A6A26, .82f to 0xFF5A3A10, 1f to 0xFF2A1A06)
private val FACE_STOPS = stops(0f to 0xFF5A3A10, .08f to 0xFFC08A3A, .13f to 0xFFFFE7A8, .18f to 0xFFB07A30, .3f to 0xFF6A4514, .5f to 0xFF4A300C,
    .58f to 0xFFA87430, .63f to 0xFFE8C070, .68f to 0xFF8A5C1E, .8f to 0xFF5A3A10, 1f to 0xFF5A3A10)
private val BEVEL = stops(0f to 0xFF6A4514, .3f to 0xFFFFF4D0, .45f to 0xFFB88838, .7f to 0xFFF0D088, 1f to 0xFF4A300C)

private fun mixRgb(a: IntArray, b: IntArray, t: Float) = Color((a[0] + (b[0] - a[0]) * t) / 255f, (a[1] + (b[1] - a[1]) * t) / 255f, (a[2] + (b[2] - a[2]) * t) / 255f)

/** Front half of the rim: top-face ellipse's lower arc, down the side, back along the lower ellipse. */
private fun rimPath(cx: Float, ty: Float, ry: Float, rm: Float) = Path().apply {
    arcTo(androidx.compose.ui.geometry.Rect(cx - CR, ty - ry, cx + CR, ty + ry), 0f, 180f, true)
    lineTo(cx - CR, ty + rm)
    arcTo(androidx.compose.ui.geometry.Rect(cx - CR, ty + rm - ry, cx + CR, ty + rm + ry), 180f, -180f, false)
    close()
}

/** Draws the crown with its top-face centre at (cx, ty). v is the day under the pointer. vert: no shadows, days or pointer. */
private fun DrawScope.crown(m: TextMeasurer, cx: Float, ty: Float, v: Float, rm: Float = CRIM, sn: Float = CSN, vert: Boolean = false, numK: Float = 1f, dark: Boolean = false) {
    val ry = CR * sn; val rot = -v * CSTEP; val tau = 2f * PI.toFloat()
    if (!vert) {
        // two shadows straight down, tinted Zelu brown: a soft one lower and wider, a contact one just under the rim.
        // In dark mode only the contact shadow, in black.
        val yb = ty + rm
        drawIntoCanvas { cv ->
            fun blurArc(dy: Float, rx: Float, h: Float, blur: Float, argb: Int) {
                val pt = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
                    color = argb; maskFilter = android.graphics.BlurMaskFilter(blur, android.graphics.BlurMaskFilter.Blur.NORMAL) }
                cv.nativeCanvas.drawArc(cx - rx, yb + dy - h, cx + rx, yb + dy + h, 0f, 180f, true, pt)
            }
            if (!dark) blurArc(14f, CR * .94f, ry + 18f, 18f, 0x383B2F25)
            blurArc(4f, CR * .99f, ry + 5f, 4f, if (dark) 0x99000000.toInt() else 0x473B2F25)
        }
    }
    val body = rimPath(cx, ty, ry, rm)
    drawPath(body, Brush.horizontalGradient(*RIM_STOPS, startX = cx - CR * .8f, endX = cx + CR * .8f))
    clipPath(body) {
        drawRect(Brush.verticalGradient(0f to Color(0x1AFFFFFF), .5f to Color.Transparent, 1f to Color(0x73000000), startY = ty + ry, endY = ty + ry + rm),
            Offset(cx - CR - 10f, ty - ry - 10f), Size(2 * CR + 20f, 2 * ry + rm + 20f))
        // knurling: each ridge a tiny prism, lit on the side facing the light
        val n = 260
        for (i in 0 until n) {
            val a = i * tau / n + rot; val c = cos(a); if (c <= .03f) continue
            val sa = sin(a); val x = cx + CR * sa; val yT = ty + ry * c; val w = max(.5f, (tau * CR / n) * c * .5f)
            val lit = cl(.55f - .6f * sa) * Math.pow(c.toDouble(), .6).toFloat()
            val lc = mixRgb(intArrayOf(120, 80, 30), intArrayOf(255, 225, 150), lit); val dc = mixRgb(intArrayOf(60, 38, 10), intArrayOf(90, 58, 18), c)
            for (y0 in floatArrayOf(yT, yT + rm - 18f)) {
                drawRect(lc, Offset(x - w, y0), Size(w, 18f)); drawRect(dc, Offset(x, y0), Size(w, 18f))
                if (lit > .8f) drawRect(Color(0xFFFFFAE6), Offset(x - w, y0 + 1f), Size(w, 3f), alpha = (lit - .8f) * 4f)
            }
        }
        // grooves between the knurl bands and the number band
        for (gy in floatArrayOf(18f, rm - 20f)) drawPath(Path().apply {
            arcTo(androidx.compose.ui.geometry.Rect(cx - CR, ty + gy - ry, cx + CR, ty + gy + ry), 0f, 180f, true)
            arcTo(androidx.compose.ui.geometry.Rect(cx - CR, ty + gy + 2f - ry, cx + CR, ty + gy + 2f + ry), 180f, -180f, false); close()
        }, Color(0x99000000))
        // engraved days
        if (!vert && numK > 0f) for (dd in 1..31) {
            val a = (dd - v) * CSTEP; if (abs(a) > 1.4f) continue
            val c = cos(a); val x = cx + CR * sin(a); val y = ty + ry * c + rm / 2
            val on = abs(dd - v) < .5f; val k = if (on) 1f else .35f + .5f * c
            val st = TextStyle(fontFamily = FlFont, fontSize = (52f * fontScale.coerceAtMost(1.3f) / (density * fontScale)).sp, fontWeight = FontWeight.SemiBold)
            val hi = m.measure("$dd", st.copy(color = Color(0xFFFFF0C8)))
            val lo = m.measure("$dd", st.copy(color = if (on) Color(0xFF281804) else Color(0xFF462E0E)))
            scale(c, 1f, Offset(x, y)) {
                drawText(hi, topLeft = Offset(x - hi.size.width / 2f, y - hi.size.height / 2f + 4f), alpha = .5f * k * numK)
                drawText(lo, topLeft = Offset(x - lo.size.width / 2f, y - lo.size.height / 2f + 2f), alpha = (if (on) 1f else .45f + .45f * c) * numK)
            }
        }
    }
    // bloom: the light's reflection glows on the metal
    clipPath(body) {
        listOf(floatArrayOf(cx - CR * .8f + CR * 1.6f * .385f, ty + ry + rm * .3f, 80f, .32f), floatArrayOf(cx - CR * .8f + CR * 1.6f * .665f, ty + ry + rm * .4f, 55f, .16f)).forEach { (hx, hy, r2, al) ->
            drawOval(Brush.radialGradient(listOf(Color(0xFFFFECB4).copy(alpha = al), Color.Transparent), Offset(hx, hy), r2),
                Offset(hx - r2 * .6f, hy - r2), Size(r2 * 1.2f, r2 * 2f), blendMode = androidx.compose.ui.graphics.BlendMode.Plus)
        }
    }
    // pointer: two thin dark lines either side of the chosen day
    if (!vert && numK > 0f) for (o in floatArrayOf(-52f, 50f))
        drawRect(Brush.verticalGradient(listOf(Color(0xFF4A2E08), Color(0xFF2A1A04)), ty + ry + 22f, ty + ry + rm - 22f), Offset(cx + o, ty + ry + 24f), Size(2f, rm - 48f), alpha = numK)
    // top face: radially brushed gold, a recessed dial with minute marks that turn, a bright bevel
    translate(cx, ty) {
        scale(1f, sn, Offset.Zero) {
            val circle = Path().apply { addOval(androidx.compose.ui.geometry.Rect(-CR, -CR, CR, CR)) }
            clipPath(circle) {
                rotate(-.6f * 180f / PI.toFloat(), Offset.Zero) { drawRect(Brush.sweepGradient(*FACE_STOPS, center = Offset.Zero), Offset(-CR, -CR), Size(2 * CR, 2 * CR)) }
                var k = .1f; while (k < .9f) { drawCircle(Color(0x38000000), CR * k, Offset.Zero, style = Stroke(1f)); k += .006f }
                drawCircle(Color(0x2E281804), CR * .86f, Offset.Zero)
                for (i in 0 until 120) {
                    val a = i * tau / 120 + rot; val big = i % 5 == 0; val r1 = CR * .85f; val r2 = CR * (if (big) .78f else .81f)
                    drawLine(Color(0xFF3C2408).copy(alpha = if (big) .9f else .5f), Offset(r1 * sin(a), r1 * cos(a)), Offset(r2 * sin(a), r2 * cos(a)), if (big) 3f else 1.4f)
                }
            }
            drawCircle(Brush.horizontalGradient(*BEVEL, startX = -CR, endX = CR), CR * .98f, Offset.Zero, style = Stroke(CR * .035f))
        }
    }
    drawArc(Color(0xCCFFF6D7), 0f, 180f, false, Offset(cx - CR + .5f, ty - ry + .2f), Size(2 * CR - 1f, 2 * ry - .4f), style = Stroke(2f))
    drawOval(Brush.radialGradient(listOf(Color(0xB3FFF5D2), Color.Transparent), Offset(cx - CR * .42f, ty + ry * .9f), 70f),
        Offset(cx - CR * .42f - 90f, ty + ry * .9f - 22f), Size(180f, 44f), blendMode = androidx.compose.ui.graphics.BlendMode.Plus)
    drawArc(Color(0xE6000000), 0f, 180f, false, Offset(cx - CR, ty + rm - ry), Size(2 * CR, 2 * ry), style = Stroke(1f))
}

private fun edgeX(cx: Float, dy: Float): Float { val rk = CR * EK; val t = min(1f, abs(dy) / rk); return cx + EK * (CR * ESN * kotlin.math.sqrt(1 - t * t) + ERIM) }

/** The month wheel: the gold crown for a date, or the same crown stood on its edge (the coin) for a working day.
 *  morph 0..1 turns one into the other: it shrinks to coin size, turns upright and slides left, then grows. */
@Composable private fun MonthWheel(day: Animatable<Float, androidx.compose.animation.core.AnimationVector1D>,
                                   wdi: Animatable<Float, androidx.compose.animation.core.AnimationVector1D>, morph: Float, wd: Boolean, enter: Float, iconY: Float, exit: Float = 0f) {
    val m = rememberTextMeasurer()
    val haptic = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    val ink = Fl.ink; val dark = Fl.dark
    var lastD by remember { mutableIntStateOf(day.value.roundToInt()) }
    var lastW by remember { mutableIntStateOf(wdi.value.roundToInt()) }
    var origin by remember { mutableStateOf(Offset.Zero) }
    Canvas(Modifier.fillMaxSize().onGloballyPositioned { origin = it.positionInWindow() }.graphicsLayer { compositingStrategy = androidx.compose.ui.graphics.CompositingStrategy.Offscreen }
        .pointerInput(wd) {
            val vt = VelocityTracker(); val u = density
            if (!wd) {
                var raw = 0f; val stepPx = CR * CSTEP * u
                detectHorizontalDragGestures(onDragStart = { raw = day.value; vt.resetTracking() },
                    onDragEnd = { scope.launch { settle(day, -vt.calculateVelocity().x / stepPx, 1f, 31f) } }) { ch, dx ->
                    vt.addPosition(ch.uptimeMillis, ch.position); raw -= dx / stepPx
                    scope.launch { day.snapTo(rubber(raw, 1f, 31f)) }
                    val r = rubber(raw, 1f, 31f).roundToInt().coerceIn(1, 31); if (r != lastD) { lastD = r; haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove) }
                }
            } else {
                var raw = 0f; val stepPx = EGAP * u
                detectVerticalDragGestures(onDragStart = { raw = wdi.value; vt.resetTracking() },
                    onDragEnd = { scope.launch { settle(wdi, -vt.calculateVelocity().y / stepPx, 0f, 5f) } }) { ch, dy ->
                    vt.addPosition(ch.uptimeMillis, ch.position); raw -= dy / stepPx
                    scope.launch { wdi.snapTo(rubber(raw, 0f, 5f)) }
                    val r = rubber(raw, 0f, 5f).roundToInt().coerceIn(0, 5); if (r != lastW) { lastW = r; haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove) }
                }
            }
        }) {
        val u = density
        scale(u, u, Offset.Zero) {
            val W = size.width / u; val H = size.height / u
            val ay = CFRONT + CRIM / 2                         // front of the rim, where the coin lands and the crown grows from
            val fo = CR * CSN + CRIM / 2
            val s0 = 48f / CR                                  // crown scale at which it matches the coin
            val vcy = H / 2; val axV = EX0 + EK * (CR * ESN + ERIM / 2)
            if (morph <= 0f && exit > 0f) {
                // leaving: the crown shrinks into the coin around the front of its rim, then the coin turns up to face you
                val A = io(cl(exit / .75f)); val U = io(cl((exit - .75f) / .25f)); val sc = lerp(1f, s0, A)
                if (U <= 0f) translate(W / 2, ay - sc * fo) { scale(sc, sc, Offset.Zero) { crown(m, 0f, 0f, day.value, numK = 1f - cl(A * 4f), dark = dark) } }
                val fa = 1f - cl((sc * CR - 48f) / 60f)
                if (fa > 0f) translate(W / 2, ay - sc * fo) { scale(1f, lerp(CSN, 1f, U), Offset.Zero) { coinFace(Offset.Zero, sc * CR, 1f, 0f) } }
                if (U <= 0f) drawRect(Brush.verticalGradient(listOf(Color.Black, Color.Transparent), 0f, H * .22f), Offset.Zero, Size(W, H * .22f),
                    blendMode = androidx.compose.ui.graphics.BlendMode.DstOut)
                FlCoin.set(origin.x + W / 2 * u, origin.y + (ay - s0 * fo) * u, 48f * u)
            } else if (morph <= 0f) {
                // entering: the coin drops in flipping, lands on its edge at the rim's front, and the crown grows from it
                // It starts as the icon left at the top by the launch (or name) screen: the icon turns into the coin there,
                // then the coin drops, flipping, so it is one object all the way.
                val fl = io(cl(enter / 400f)); val dr = cl((enter - 400f) / 600f); val gr = cl((enter - 1000f) / 950f); val gk = io(cl(gr / .75f))
                if (gr <= 0f) {
                    if (dr <= 0f) {
                        val a = fl * PI.toFloat(); val sy = max(.03f, abs(cos(a))); val c = Offset(W / 2, iconY)
                        if (a < PI / 2) scale(1f, sy, c) { zeluTile(c, 64f) } else coin(c, 32f, a, upright = false)
                    } else {
                        val a = PI.toFloat() + out(dr) * (PI.toFloat() * 3f + PI.toFloat() / 2f - .52f)
                        coin(Offset(W / 2, lerp(iconY, ay - (48f / CR) * fo, dr * dr * .6f + out(dr) * .4f)), lerp(32f, 48f, dr), a, upright = false)
                    }
                } else {
                    val sc = lerp(s0, 1f, gk)
                    translate(W / 2, ay - sc * fo) { scale(sc, sc, Offset.Zero) { crown(m, 0f, 0f, day.value, numK = cl((gk - .5f) * 2f), dark = dark) } }
                    val fa = 1f - cl((sc * CR - 48f) / 60f)
                    if (fa > 0f) translate(W / 2, ay - sc * fo) { scale(1f, CSN, Offset.Zero) { coinFace(Offset.Zero, sc * CR, 1f, 0f) } }.also { }
                }
                // its top face fades into the page, as in the mock
                drawRect(Brush.verticalGradient(listOf(Color.Black, Color.Transparent), 0f, H * .22f), Offset.Zero, Size(W, H * .22f),
                    blendMode = androidx.compose.ui.graphics.BlendMode.DstOut)
            } else {
                // shrink to the coin, turn upright and slide to the left edge, then grow as the coin on its edge
                val q = morph
                val A = io(cl(q / .38f)); val B = io(cl((q - .38f) / .22f)); val C = io(cl((q - .6f) / .4f))
                val sc = if (C > 0f) lerp(s0, EK, C) else lerp(1f, s0, A)
                val turn = B * PI.toFloat() / 2f
                val sn = lerp(CSN, ESN, B); val rm = lerp(CRIM, ERIM, B)
                val ax = lerp(W / 2, axV, B); val ayy = lerp(ay, vcy, B)
                val v = if (B > 0f) (wdi.value + 1f) * 1.4f else day.value
                translate(ax, ayy) { rotate(-turn * 180f / PI.toFloat(), Offset.Zero) { translate(0f, -sc * (CR * sn + rm / 2)) {
                    scale(sc, sc, Offset.Zero) { crown(m, 0f, 0f, v, rm, sn, vert = B > 0f || A > .2f, numK = 1f - cl(A * 5f), dark = dark) } } } }
                if (C <= 0f && B <= 0f) drawRect(Brush.verticalGradient(listOf(Color.Black, Color.Transparent), 0f, H * .22f), Offset.Zero, Size(W, H * .22f),
                    blendMode = androidx.compose.ui.graphics.BlendMode.DstOut)
                if (q >= 1f) FlCoin.set(origin.x + axV * u, origin.y + vcy * u, 150f * u, edge = true)
                if (C > 0f) {
                    // top and bottom of the standing coin fade into the page
                    drawRect(Brush.verticalGradient(listOf(Color.Black, Color.Transparent), 0f, 56f), Offset(-10f, 0f), Size(W + 20f, 56f),
                        blendMode = androidx.compose.ui.graphics.BlendMode.DstOut)
                    drawRect(Brush.verticalGradient(listOf(Color.Transparent, Color.Black), H - 56f, H), Offset(-10f, H - 56f), Size(W + 20f, 56f),
                        blendMode = androidx.compose.ui.graphics.BlendMode.DstOut)
                    // the options beside the rim, rolling with it, and a slim gold index
                    val lab = cl((q - .85f) / .15f); val v1 = wdi.value + 1f
                    for (dd in 1..6) {
                        val dy = (dd - v1) * EGAP; if (abs(dy) > EVIS * .95f) continue
                        val on = abs(dd - v1) < .5f; val t = abs(dy) / (EVIS * .95f)
                        val l = m.measure(wdLabel(dd - 1), TextStyle(fontFamily = FlFont, fontSize = ((if (on) 34f else 22f) * fontScale.coerceAtMost(1.6f) / (density * fontScale)).sp,
                            fontWeight = if (on) FontWeight.SemiBold else FontWeight.Medium, color = ink))
                        drawText(l, topLeft = Offset(edgeX(EX0, dy) + 24f, vcy + dy - l.size.height / 2f), alpha = lab * (if (on) 1f else max(0f, .7f - .65f * t)))
                    }
                    drawRect(Brush.verticalGradient(listOf(Color(0xFFFFE7A6), Color(0xFF9A6A24)), vcy - 3f, vcy + 3f), Offset(edgeX(EX0, 0f) + 8f, vcy - 1.5f), Size(12f, 3f), alpha = lab)
                }
            }
        }
    }
}

// ---- 4. messages: one coin swings across each bank SMS, which comes back as a clean payment --------------------------

private class FlRow(val from: String, val raw: String, val name: String, val sub: String, val amt: String, val letter: String)

private val SMS_ROWS = listOf(
    FlRow("HDFC Bank", "Rs.450 spent on card at SWIGGY on 27-12", "Swiggy", "HDFC Bank", "−₹450", "S"),
    FlRow("SBI", "INR 52,000 credited to a/c XX21 by NEFT", "Salary", "SBI", "+₹52,000", "S"),
    FlRow("ICICI Bank", "Rs.212 debited from a/c XX45 to UBER INDIA via UPI", "Uber", "ICICI Bank", "−₹212", "U"),
)

private fun DrawScope.text(m: TextMeasurer, s: String, x: Float, y: Float, size: Float, color: Color, weight: FontWeight = FontWeight.Normal,
                           right: Boolean = false, alpha: Float = 1f, maxW: Int = Int.MAX_VALUE, center: Boolean = false) {
    // These rows are a picture of fixed height, so their letters grow only as far as they stay apart.
    val l = m.measure(s, TextStyle(fontFamily = FlFont, fontSize = (size * fontScale.coerceAtMost(1.3f) / fontScale).sp, fontWeight = weight, color = color), maxLines = 1,
        overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis, constraints = androidx.compose.ui.unit.Constraints(maxWidth = maxW))
    drawText(l, topLeft = Offset(when { right -> x - l.size.width; center -> x - l.size.width / 2; else -> x }, y - l.size.height / 2), alpha = alpha)
}

@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable internal fun FlSms(refused: SmsRefusal?, smsGiven: Boolean, onAllow: () -> Unit, onSettings: () -> Unit, onNext: () -> Unit,
                               onDemo: () -> Unit, onRestore: () -> Unit) {
    val denied = refused == SmsRefusal.ONLY_SETTINGS
    // the coin the month screen left behind moves to its resting place past the left edge before the first message
    val from = remember { if (FlCoin.x.isNaN()) null else floatArrayOf(FlCoin.x, FlCoin.y, FlCoin.r, if (FlCoin.edge) 1f else 0f) }
    val IN = if (from != null) 800f else 0f
    val P = 1700f; val S0 = 300f + IN; val end = S0 + SMS_ROWS.size * P
    val ms = sceneClock(end + 600f)
    var origin by remember { mutableStateOf(Offset.Zero) }
    val m = rememberTextMeasurer()
    // The words and buttons are there at once; the coin plays above them.
    val head = out(cl(ms / 450f)); val tail = out(cl((ms - 150f) / 400f))
    Column(Modifier.fillMaxSize().padding(horizontal = 24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Column(Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()), horizontalAlignment = Alignment.CenterHorizontally) {
        Spacer(Modifier.height(if (androidx.compose.ui.platform.LocalConfiguration.current.fontScale > 1.15f) 40.dp else 80.dp))
        Text(stringResource(R.string.fl_sms_head), color = Fl.ink, fontSize = 31.sp, fontWeight = FontWeight.Medium, lineHeight = 36.sp,
            letterSpacing = (-.6).sp, maxLines = 2,
            textAlign = TextAlign.Center, modifier = Modifier.shrinks().graphicsLayer { alpha = head; translationY = (1 - head) * 12.dp.toPx() })
        Spacer(Modifier.height(24.dp))
        val ink = Fl.ink; val soft = Fl.soft; val bub = Fl.card; val inc = Fl.income; val chip = Look.colors.chip
        Canvas(Modifier.fillMaxWidth().height(208.dp).onGloballyPositioned { origin = it.positionInWindow() }) {
            val w = size.width; val rowH = 64.dp.toPx(); val gap = 72.dp.toPx(); val R = 32.dp.toPx(); val x0 = -24.dp.toPx() - R * 1.05f
            val y0 = rowH / 2; var drawn = false
            SMS_ROWS.forEachIndexed { i, d ->
                val t = ms - S0 - i * P; if (t < 0) return@forEachIndexed
                val inB = out(cl((t - 250f) / 300f)); val go = cl((t - 450f) / 550f); val back = cl((t - 1000f) / 550f); val k = io(cl((t - 1350f) / 350f))
                var down = 0f; for (j in i + 1 until SMS_ROWS.size) down += io(cl((ms - S0 - j * P) / 350f))
                val y = down * gap
                if (k <= 0f) {
                    val a = inB * (1 - cl((go - .55f) / .3f))
                    translate(top = -(1 - inB) * 16.dp.toPx()) {
                        drawRoundRect(bub, Offset(0f, y), Size(w, rowH), CornerRadius(18.dp.toPx()), alpha = a)
                        text(m, d.from, 16.dp.toPx(), y + 20.dp.toPx(), 12f, soft, FontWeight.Medium, alpha = a)
                        text(m, d.raw, 16.dp.toPx(), y + 44.dp.toPx(), 14f, ink, alpha = a, maxW = (w - 32.dp.toPx()).toInt())
                    }
                    if (go > 0f) clipRect(0f, y, lerp(-60f, w + 60f, io(go)), y + rowH) {
                        drawRoundRect(Color(0x66E9BE6A), Offset(0f, y), Size(w, rowH), CornerRadius(18.dp.toPx()))
                    }
                } else {
                    drawRoundRect(bub, Offset(0f, y), Size(w, rowH), CornerRadius(16.dp.toPx()), alpha = k)
                    text(m, d.name, 56.dp.toPx(), y + 23.dp.toPx(), 16f, ink, FontWeight.Medium, alpha = k)
                    text(m, d.sub, 56.dp.toPx(), y + 43.dp.toPx(), 13f, soft, alpha = k)
                    text(m, d.amt, w - 16.dp.toPx(), y + 32.dp.toPx(), 16f, if (d.amt.startsWith("+")) inc else ink, FontWeight.SemiBold, right = true, alpha = k)
                    val sc = lerp(.4f, 1f, k); val bc = Offset(28.dp.toPx(), y + rowH / 2)
                    scale(sc, sc, bc) {
                        // The grey square with a letter, as beside every payment on Home.
                        val side = 36.dp.toPx(); drawRoundRect(chip, Offset(bc.x - side / 2, bc.y - side / 2), Size(side, side), CornerRadius(12.dp.toPx()), alpha = k)
                        text(m, d.letter, bc.x, bc.y, 15f, ink, FontWeight.SemiBold, alpha = k, center = true)
                    }
                }
                val trail = { p: Float, from: Float, to: Float, spin: Float, n: Int ->
                    for (g in n downTo 0) { val pg = max(0f, p - g * .03f)
                        coin(Offset(lerp(from, to, pg), y0), R, spin * pg - g * .25f, alpha = if (g == 0) 1f else .12f * (n + 1 - g) / (n + 1)) }
                }
                if (go > 0f && go < 1f) { drawn = true; trail(io(go), x0, w + R + 44.dp.toPx(), 7f * PI.toFloat(), 4) }
                else if (go >= 1f && back < 1f) { drawn = true
                    val p = io(back); for (g in 3 downTo 0) { val pg = max(0f, p - g * .03f)
                        coin(Offset(lerp(w + R + 44.dp.toPx(), x0, pg), y0), R, (1 - pg) * 7f * PI.toFloat(), alpha = if (g == 0) 1f else .12f * (4 - g) / 4) } }
            }
            // between swings, and after the last, the coin rests just past the left edge; the next screen picks it up there
            if (!drawn) {
                if (from != null && ms < IN) {
                    val k = io(cl(ms / IN))
                    coin(Offset(lerp(from[0] - origin.x, x0, k), lerp(from[1] - origin.y, y0, k)), lerp(from[2], R, k),
                        if (from[3] > 0f) lerp(PI.toFloat() / 2f * .97f, 0f, k) else 0f)
                } else coin(Offset(x0, y0), R, 0f, alpha = if (from != null) 1f else out(cl(ms / 400f)))
                FlCoin.set(origin.x + x0, origin.y + y0, R)
            }
        }
        Spacer(Modifier.height(24.dp))
        Text(stringResource(R.string.fl_sms_trust), color = Fl.soft, fontSize = 15.sp, textAlign = TextAlign.Center, lineHeight = 22.sp,
            modifier = Modifier.padding(horizontal = 8.dp).graphicsLayer { alpha = tail })
        }
        Spacer(Modifier.height(8.dp))
        // Why nothing is read: with the button that settles it, never under the edge of the part that scrolls.
        if (refused != null && !smsGiven) Text(stringResource(if (denied) R.string.sms_is_needed_to_read else R.string.sms_no_once), color = ZColor.Warn, fontSize = 13.sp, textAlign = TextAlign.Center,
            modifier = Modifier.padding(bottom = 8.dp))
        FlButton(stringResource(when { smsGiven -> R.string.continue_label; denied -> R.string.open_settings; else -> R.string.allow_sms_access }), tail) {
            when { smsGiven -> onNext(); denied -> onSettings(); else -> onAllow() }
        }
        if (!smsGiven) androidx.compose.foundation.layout.FlowRow(Modifier.padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(4.dp, Alignment.CenterHorizontally)) {
            FlLink(stringResource(R.string.fl_add_myself), tail) { onNext() }
            FlLink(stringResource(R.string.fl_restore), tail) { onRestore() }
        }
        Spacer(Modifier.height(16.dp))
    }
}

// ---- 5. reminders: the same coin rolls to the middle and rings like a bell, once for each nudge -----------------------

@Composable internal fun FlNudge(notifGiven: Boolean, onAllow: () -> Unit, onNext: () -> Unit) {
    val rows = listOf(
        Triple(stringResource(R.string.nudge_bill), stringResource(R.string.nudge_bill_sub), "9:00"),
        Triple(stringResource(R.string.nudge_card), stringResource(R.string.nudge_card_sub), "9:00"),
        Triple(stringResource(R.string.nudge_safe), stringResource(R.string.nudge_safe_sub), "8:30"))
    val IN = 900f; val rings = floatArrayOf(1150f, 1850f, 2550f); val end = 3050f
    val ms = sceneClock(end + 500f)
    val head = out(cl(ms / 450f)); val tail = out(cl((ms - 150f) / 400f))
    val from = remember { if (FlCoin.x.isNaN()) null else floatArrayOf(FlCoin.x, FlCoin.y, FlCoin.r) }
    var origin by remember { mutableStateOf(Offset.Zero) }
    val rowBg = Fl.card
    Box(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize().padding(horizontal = 24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            // The top part scrolls on a short phone, so the button and "Not now" under it always stay on screen.
            Column(Modifier.weight(1f).verticalScroll(rememberScrollState()), horizontalAlignment = Alignment.CenterHorizontally) {
            Spacer(Modifier.height(80.dp))
            Text(stringResource(R.string.nudge_headline), color = Fl.ink, fontSize = 31.sp, fontWeight = FontWeight.Medium, lineHeight = 36.sp,
                letterSpacing = (-.6).sp, maxLines = 2, textAlign = TextAlign.Center,
                modifier = Modifier.shrinks().graphicsLayer { alpha = head; translationY = (1 - head) * 12.dp.toPx() })
            Spacer(Modifier.height(156.dp))   // the coin rings here
            val lines = if (androidx.compose.ui.platform.LocalConfiguration.current.fontScale > 1.15f) 2 else 1
            rows.forEachIndexed { i, (t1, t2, t3) ->
                val a = out(cl((ms - rings[i] - 120f) / 300f))
                androidx.compose.foundation.layout.Row(Modifier.padding(top = if (i > 0) 8.dp else 0.dp).fillMaxWidth().heightIn(min = 64.dp)
                    .graphicsLayer { alpha = a; translationY = -(1 - a) * 12.dp.toPx() }
                    .background(rowBg, RoundedCornerShape(16.dp)).padding(horizontal = 16.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Canvas(Modifier.size(36.dp)) { zeluTile(center, size.width) }
                    Spacer(Modifier.size(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text(t1, color = Fl.ink, fontSize = 15.sp, fontWeight = FontWeight.Medium, lineHeight = 20.sp, maxLines = lines,
                            overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
                        Text(t2, color = Fl.soft, fontSize = 13.sp, lineHeight = 18.sp, maxLines = lines)
                    }
                    Text(t3, color = Fl.soft, fontSize = 12.sp, modifier = Modifier.align(Alignment.Top).padding(top = 6.dp, start = 8.dp))
                }
            }
            Spacer(Modifier.height(24.dp))
            Text(stringResource(R.string.setup_nudge_s), color = Fl.soft, fontSize = 15.sp, lineHeight = 22.sp, textAlign = TextAlign.Center,
                modifier = Modifier.graphicsLayer { alpha = tail })
            Spacer(Modifier.height(16.dp))
            }
            FlButton(stringResource(if (notifGiven) R.string.continue_label else R.string.setup_nudge_on), tail) { if (notifGiven) onNext() else onAllow() }
            Spacer(Modifier.height(4.dp))
            FlQuiet(stringResource(R.string.not_now), tail) { onNext() }
            Spacer(Modifier.height(24.dp))
        }
        Canvas(Modifier.fillMaxSize().onGloballyPositioned { origin = it.positionInWindow() }) {
            val R = 40.dp.toPx(); val cx = size.width / 2; val cy = 230.dp.toPx()
            val k = out(cl(ms / IN))
            // it rolls out from where the messages screen left it, and stops upright
            val sx = from?.let { it[0] - origin.x } ?: (size.width + R); val sy = from?.let { it[1] - origin.y } ?: cy
            val x = lerp(sx, cx, k); val y = lerp(sy, cy, k); val r = lerp(from?.get(2) ?: R, R, k)
            var sw = 0f
            rings.forEach { t ->
                val u = (ms - t) / 600f
                if (u > 0f && u < 1f) {
                    sw += sin(u * PI.toFloat() * 3f) * (1 - u) * .32f
                    val rr = R + 8.dp.toPx() + u * 18.dp.toPx()
                    listOf(144f, -36f).forEach { st -> drawArc(Color(0xFFC9A253), st, 72f, false, Offset(cx - rr, cy - rr), Size(rr * 2, rr * 2),
                        alpha = (1 - u) * .5f, style = Stroke(1.5.dp.toPx(), cap = StrokeCap.Round)) }
                }
            }
            drawOval(Color.Black.copy(alpha = if (Fl.dark) .3f else .1f), Offset(x - r * .8f, y + r + 10.dp.toPx()), Size(r * 1.6f, 8.dp.toPx()))
            rotate(sw * 180f / PI.toFloat(), Offset(x, y - r)) { rotate(k * 360f, Offset(x, y)) { coin(Offset(x, y), r, 0f) } }
            if (k >= 1f) FlCoin.set(origin.x + cx, origin.y + cy, R)
        }
    }
}

// ---- 6. reading the messages: the coin tips back flat into the progress bar and rolls along it ----------------------

private val GOLD_EDGE = listOf(0f to Color(0xFF3A2406), .16f to Color(0xFF9C6B22), .38f to Color(0xFFF3D48C), .55f to Color(0xFFD2A550),
    .84f to Color(0xFF9C6B22), 1f to Color(0xFF3A2406))
private val TIP_GOLD = Color(0xFFC9A253)

/** The coin lying flat in the bar: only the front of its milled rim shows. A fixed highlight; the ridges roll under it. */
private fun DrawScope.barCoin(px: Float, top: Float, R2: Float, hgt: Float, turn: Float) {
    val L = px - R2; val Rt = px + R2; val B = top + hgt; val u = density
    CoinArt.rim?.let { img ->
        val p = 2f * PI.toFloat() / 128f; val i = (((turn % p) + p) % p / p * 16).toInt() % 16; val dw = 2 * R2; val dh = dw * 59f / 204f
        drawImage(img, androidx.compose.ui.unit.IntOffset(0, i * 59), androidx.compose.ui.unit.IntSize(204, 59),
            androidx.compose.ui.unit.IntOffset((px - dw / 2).toInt(), (top + hgt / 2 - dh / 2).toInt()), androidx.compose.ui.unit.IntSize(dw.toInt(), dh.toInt()),
            filterQuality = androidx.compose.ui.graphics.FilterQuality.High)
        return
    }
    drawOval(Brush.verticalGradient(listOf(Color(0x59000000), Color.Transparent), B - u, B + 2.5f * u), Offset(px - R2 * .85f, B - 2.5f * u), Size(R2 * 1.7f, 5f * u))
    val shape = Path().apply { addRoundRect(androidx.compose.ui.geometry.RoundRect(L, top, Rt, B, CornerRadius(5f * u, hgt / 2))) }
    clipPath(shape) {
        drawRect(Brush.horizontalGradient(*GOLD_EDGE.toTypedArray(), startX = L, endX = Rt), Offset(L, top), Size(2 * R2, hgt))
        for (k in 0 until 64) {
            val ang = turn + k * 2f * PI.toFloat() / 64f; val c3 = cos(ang); if (c3 <= .05f) continue
            val xx = px + R2 * sin(ang); val w = (.25f + .75f * c3) * u
            drawRect(Color(58, 36, 6, ((.2f + .45f * c3) * 255).toInt()), Offset(xx - w / 2, top), Size(w, hgt))
            drawRect(Color(255, 240, 200, (.25f * c3 * 255).toInt()), Offset(xx + w / 2, top), Size(.4f * c3 * u, hgt))
        }
        drawRect(Brush.horizontalGradient(0f to Color(0xBF1E1203), .18f to Color.Transparent, .82f to Color.Transparent, 1f to Color(0xBF1E1203), startX = L, endX = Rt),
            Offset(L, top), Size(2 * R2, hgt))
        drawRect(Brush.verticalGradient(0f to Color(0x8CFFF6D6), .22f to Color.Transparent, .72f to Color.Transparent, 1f to Color(0x661E1203), startY = top, endY = B),
            Offset(L, top), Size(2 * R2, hgt))
        val hx = L + 2 * R2 * .36f
        drawRect(Brush.radialGradient(0f to Color(0xBFFFFAE4), .45f to Color(0x40FFF0C8), 1f to Color.Transparent, center = Offset(hx, top + 2 * u), radius = R2 * .55f),
            Offset(L, top), Size(2 * R2, hgt))
        for (k in 0 until 64) {
            val ang = turn + k * 2f * PI.toFloat() / 64f; val c3 = cos(ang); if (c3 <= .05f) continue
            val xx = px + R2 * sin(ang); val d = abs(xx - hx) / (R2 * .45f); if (d > 1f) continue
            drawRect(Color(255, 252, 236, (.55f * (1 - d) * c3 * 255).toInt()), Offset(xx + .2f * u, top), Size((.6f + .5f * c3) * u, hgt))
        }
    }
}

private val INR = java.text.NumberFormat.getIntegerInstance(java.util.Locale("en", "IN"))

@Composable internal fun FlScan(done: Int, total: Int, found: Int) {
    val finished = total > 0 && done >= total
    val from = remember { if (FlCoin.x.isNaN()) null else floatArrayOf(FlCoin.x, FlCoin.y, FlCoin.r) }
    val IN = if (from != null) 900f else 0f
    val ms = sceneClock(IN + 400f)
    val off = motionOff()
    val p by androidx.compose.animation.core.animateFloatAsState(if (total > 0) done / total.toFloat() else 0f, tween(300), label = "p")
    val n by androidx.compose.animation.core.animateFloatAsState(found.toFloat(), tween(300), label = "n")
    var tip by remember { mutableIntStateOf(0) }
    LaunchedEffect(Unit) { while (true) { delay(3200); tip = (tip + 1) % 3 } }
    var root by remember { mutableStateOf(Offset.Zero) }; var bar by remember { mutableStateOf(Offset.Zero) }
    val ink = Fl.ink; val dark = Fl.dark
    Box(Modifier.fillMaxSize().onGloballyPositioned { root = it.positionInWindow() }) {
        Column(Modifier.fillMaxSize().padding(horizontal = 24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Spacer(Modifier.height(60.dp))
            Text(stringResource(if (finished) R.string.fl_scan_done else R.string.fl_scan_head), color = ink, fontSize = 26.sp, fontWeight = FontWeight.Medium,
                lineHeight = 32.sp, letterSpacing = (-.4).sp, textAlign = TextAlign.Center, maxLines = 2, modifier = Modifier.shrinks())
            Spacer(Modifier.height(8.dp))
            Text(INR.format(n.roundToInt()), color = ink, fontSize = 32.sp, fontWeight = FontWeight.SemiBold, lineHeight = 36.sp,
                style = TextStyle(fontFamily = FlFont, fontFeatureSettings = "tnum"))
            Text(stringResource(R.string.fl_scan_found), color = Fl.soft, fontSize = 13.sp, lineHeight = 18.sp)
            Spacer(Modifier.height(36.dp))
            Canvas(Modifier.padding(horizontal = 8.dp).fillMaxWidth().height(20.dp).onGloballyPositioned { bar = it.positionInWindow() }
                .semantics { progressBarRangeInfo = ProgressBarRangeInfo(p, 0f..1f) }) {
                val h = size.height; val w = size.width; val rad = CornerRadius(h / 2)
                val ch = Path().apply { addRoundRect(androidx.compose.ui.geometry.RoundRect(0f, 0f, w, h, rad)) }
                val R2 = 34.dp.toPx(); val px = R2 + 2.dp.toPx() + (w - 2 * R2 - 4.dp.toPx()) * p
                clipPath(ch) {
                    drawRect(if (dark) Color(0xFF151517) else Color(0xFFE4E4E7))
                    drawRect(if (dark) Color(0xFFF5F5F5) else Color(0xFF111111), Offset.Zero, Size(px, h))
                    drawRect(Brush.verticalGradient(0f to Color(0x59000000), .35f to Color(0x0D000000), .7f to Color.Transparent, 1f to Color(0x1F000000)))
                    drawRect(if (dark) Color(0x1AFFFFFF) else Color(0x1A000000), Offset.Zero, Size(w, 1f))
                    drawRect(if (dark) Color(0xE6000000) else Color(0xB3FFFFFF), Offset(0f, h - 1f), Size(w, 1f))
                }
                if (ms >= IN) barCoin(px, (h - 13.dp.toPx()) / 2, R2, 13.dp.toPx(), if (off) 0f else 3f * px / R2)
            }
            Spacer(Modifier.height(28.dp))
            Text(if (total == 0) stringResource(R.string.fl_scan_opening) else stringResource(R.string.fl_scan_msgs, INR.format(done), INR.format(total)), color = Fl.soft, fontSize = 13.sp,
                style = TextStyle(fontFamily = FlFont, fontFeatureSettings = "tnum"))
            Spacer(Modifier.height(28.dp))
            Box(Modifier.fillMaxWidth().height(316.dp).clip(RoundedCornerShape(24.dp)).background(Color(0x12808080))) {
                androidx.compose.animation.Crossfade(tip, animationSpec = tween(300), label = "tip") { t -> FlTip(t) }
            }
            Spacer(Modifier.height(16.dp))
            androidx.compose.foundation.layout.Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                for (i in 0..2) Box(Modifier.height(6.dp).size(width = if (i == tip) 18.dp else 6.dp, height = 6.dp).clip(RoundedCornerShape(3.dp))
                    .background(if (i == tip) ink else if (dark) Color(0xFF1C1C1E) else Color(0xFFEFEFEF)))
            }
        }
        // the coin left on the reminders (or messages) screen tips back flat and slides into the start of the bar
        if (from != null && ms < IN) Canvas(Modifier.fillMaxSize()) {
            val k = out(cl(ms / IN)); val R2 = 34.dp.toPx()
            val tx = bar.x - root.x + R2 + 2.dp.toPx(); val ty = bar.y - root.y + 10.dp.toPx()
            val c = Offset(lerp(from[0] - root.x, tx, k), lerp(from[1] - root.y, ty, k)); val r = lerp(from[2], R2, k)
            CoinArt.flip?.let { coin3d(it, c, r, PI.toFloat() - k * 1.32f) } ?: scale(1f, lerp(1f, .19f, k), c) { coinFace(c, r, lerp(1f, .8f, k), 0f) }
        }
    }
}

/** One of the three tips under the bar, with a small chart that draws itself in. */
@Composable private fun FlTip(t: Int) {
    val a = remember { Animatable(0f) }
    LaunchedEffect(Unit) { a.animateTo(1f, tween(900, easing = androidx.compose.animation.core.FastOutSlowInEasing)) }
    val ink = Fl.ink; val soft = Fl.soft; val dark = Fl.dark; val v = a.value
    val cardBg = Fl.card
    val s3 = if (dark) Color(0xFF6E6E73) else Color(0xFF9A9A9A); val s4 = if (dark) Color(0xFF3A3A3C) else Color(0xFFD4D4D4)
    val track = if (dark) Color(0xFF1C1C1E) else Color(0xFFEFEFEF)
    Column(Modifier.fillMaxSize().padding(start = 24.dp, end = 24.dp, top = 20.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Box(Modifier.fillMaxWidth().height(176.dp), contentAlignment = Alignment.Center) {
            Box(Modifier.fillMaxWidth().then(if (dark) Modifier else Modifier.shadow(6.dp, RoundedCornerShape(16.dp), ambientColor = Color(0x14000000), spotColor = Color(0x14000000)))
                .clip(RoundedCornerShape(16.dp)).background(cardBg).padding(16.dp)) {
                when (t) {
                    0 -> androidx.compose.foundation.layout.Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.size(110.dp), contentAlignment = Alignment.Center) {
                            Canvas(Modifier.fillMaxSize()) {
                                val st = 9.dp.toPx(); val o = Offset(st / 2, st / 2); val sz = Size(size.width - st, size.height - st)
                                drawArc(track, 0f, 360f, false, o, sz, style = Stroke(st))
                                drawArc(TIP_GOLD, -90f, 360f * .62f * v, false, o, sz, style = Stroke(st, cap = StrokeCap.Round))
                            }
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Text(stringResource(R.string.fl_tip_safe), color = soft, fontSize = 12.sp, fontWeight = FontWeight.Medium, lineHeight = 15.sp)
                                Text("₹" + INR.format((1240 * v).roundToInt()), color = ink, fontSize = 19.sp, fontWeight = FontWeight.SemiBold,
                                    style = TextStyle(fontFamily = FlFont, fontFeatureSettings = "tnum"))
                            }
                        }
                        Spacer(Modifier.size(16.dp))
                        Column {
                            Text(stringResource(R.string.fl_tip_left), color = soft, fontSize = 13.sp, fontWeight = FontWeight.Medium)
                            Text("₹18,600", color = ink, fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
                            Spacer(Modifier.height(14.dp))
                            Text(stringResource(R.string.fl_tip_payday), color = soft, fontSize = 13.sp, fontWeight = FontWeight.Medium)
                            Text("15", color = ink, fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
                        }
                    }
                    1 -> Column {
                        val today = remember { java.util.Calendar.getInstance() }
                        val letter = remember { java.text.SimpleDateFormat("EEEEE", java.util.Locale.getDefault()) }
                        val pulse = remember { Animatable(0f) }
                        LaunchedEffect(Unit) { while (true) { pulse.animateTo(1f, tween(800)); pulse.animateTo(0f, tween(800)) } }
                        androidx.compose.foundation.layout.Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            for (i in -1..5) {
                                val c = (today.clone() as java.util.Calendar).apply { add(java.util.Calendar.DAY_OF_MONTH, i) }
                                val due = i == 2; val now = i == 0
                                Column(Modifier.weight(1f).clip(RoundedCornerShape(10.dp))
                                    .background(when { due -> TIP_GOLD; now -> track; else -> Color.Transparent })
                                    .then(if (due) Modifier.border((4 * pulse.value).dp, TIP_GOLD.copy(alpha = .25f), RoundedCornerShape(10.dp)) else Modifier)
                                    .padding(vertical = 6.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                                    Text(letter.format(c.time), color = if (due) Color(0xFF5A4310) else soft, fontSize = 12.sp, lineHeight = 15.sp)
                                    Text(c.get(java.util.Calendar.DAY_OF_MONTH).toString(), color = if (due) Color(0xFF1A1204) else ink, fontSize = 15.sp,
                                        fontWeight = FontWeight.SemiBold, lineHeight = 20.sp)
                                }
                            }
                        }
                        Spacer(Modifier.height(12.dp))
                        Box(Modifier.fillMaxWidth().height(1.dp).background(Color(0x24808080)))
                        Spacer(Modifier.height(12.dp))
                        androidx.compose.foundation.layout.Row(verticalAlignment = Alignment.CenterVertically) {
                            Box(Modifier.size(36.dp).clip(RoundedCornerShape(10.dp)).background(Color(0xFF2F6FDE)), contentAlignment = Alignment.Center) {
                                Text("A", color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                            }
                            Spacer(Modifier.size(12.dp))
                            Column(Modifier.weight(1f)) {
                                Text(stringResource(R.string.fl_tip_bill), color = ink, fontSize = 15.sp, fontWeight = FontWeight.Medium)
                                val day = remember { java.text.SimpleDateFormat("EEE", java.util.Locale.getDefault())
                                    .format((today.clone() as java.util.Calendar).apply { add(java.util.Calendar.DAY_OF_MONTH, 2) }.time) }
                                Text(stringResource(R.string.fl_tip_due, day), color = Color(0xFFB45309), fontSize = 13.sp)
                            }
                            Text("₹599", color = ink, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                        }
                    }
                    else -> androidx.compose.foundation.layout.Row(verticalAlignment = Alignment.CenterVertically) {
                        val parts = listOf(Triple(R.string.fl_cat_food, 34, ink), Triple(R.string.fl_cat_shopping, 26, TIP_GOLD),
                            Triple(R.string.fl_cat_bills, 22, s3), Triple(R.string.fl_cat_travel, 18, s4))
                        Box(Modifier.size(104.dp), contentAlignment = Alignment.Center) {
                            Canvas(Modifier.fillMaxSize()) {
                                val st = 12.dp.toPx(); val o = Offset(st / 2, st / 2); val sz = Size(size.width - st, size.height - st)
                                var start = -90f
                                parts.forEach { (_, pc, col) -> val sweep = pc * 3.6f; drawArc(col, start, max(0f, sweep * v - 1.5f), false, o, sz, style = Stroke(st)); start += sweep }
                            }
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Text("₹42,800", color = ink, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                                Text(stringResource(R.string.fl_tip_month), color = soft, fontSize = 12.sp, lineHeight = 15.sp)
                            }
                        }
                        Spacer(Modifier.size(12.dp))
                        Column(Modifier.weight(1f)) {
                            parts.forEach { (name, pc, col) ->
                                androidx.compose.foundation.layout.Row(Modifier.height(26.dp), verticalAlignment = Alignment.CenterVertically) {
                                    Box(Modifier.size(8.dp).clip(RoundedCornerShape(2.dp)).background(col))
                                    Spacer(Modifier.size(6.dp))
                                    Text(stringResource(name), color = ink, fontSize = 13.sp, modifier = Modifier.weight(1f), maxLines = 1)
                                    Text("$pc%", color = soft, fontSize = 13.sp)
                                }
                            }
                        }
                    }
                }
            }
        }
        Spacer(Modifier.height(24.dp))
        val (tt, ts) = when (t) { 0 -> R.string.setup_tip1_title to R.string.setup_tip1_sub; 1 -> R.string.setup_tip2_title to R.string.setup_tip2_sub
            else -> R.string.setup_tip3_title to R.string.setup_tip3_sub }
        Text(stringResource(tt), color = ink, fontSize = 18.sp, fontWeight = FontWeight.SemiBold, lineHeight = 24.sp, textAlign = TextAlign.Center)
        Spacer(Modifier.height(4.dp))
        Text(stringResource(ts), color = soft, fontSize = 14.sp, lineHeight = 20.sp, textAlign = TextAlign.Center)
    }
}

/** The first-launch screens, one after another on a plain page. */
@Composable internal fun FirstLaunchFlow(stage: Stage, content: @Composable (Stage) -> Unit) {
    CoinArt.flip = androidx.compose.ui.graphics.ImageBitmap.imageResource(R.drawable.coin_atlas)
    CoinArt.spin = androidx.compose.ui.graphics.ImageBitmap.imageResource(R.drawable.coin_spin)
    CoinArt.rim = androidx.compose.ui.graphics.ImageBitmap.imageResource(R.drawable.coin_rim)
    val coinStages = setOf(Stage.MONTH, Stage.PERM, Stage.NOTIF, Stage.SCAN)
    androidx.compose.animation.AnimatedContent(stage, Modifier.fillMaxSize().background(Fl.page).systemBarsPadding().imePadding(), label = "firstLaunch",
        transitionSpec = {
            // the coin carries on from screen to screen, so these cut; the new screen's words fade in around it
            if (initialState in coinStages && targetState in coinStages && targetState != Stage.MONTH)
                androidx.compose.animation.EnterTransition.None togetherWith androidx.compose.animation.ExitTransition.None
            else androidx.compose.animation.fadeIn(tween(350)) togetherWith androidx.compose.animation.fadeOut(tween(350))
        }) { s ->
        androidx.compose.runtime.CompositionLocalProvider(androidx.compose.material3.LocalTextStyle provides androidx.compose.material3.LocalTextStyle.current.copy(fontFamily = FlFont, letterSpacing = 0.sp)) {
            Box(Modifier.fillMaxSize()) { content(s) }
        }
    }
}

/** The letters of the first-launch screens and the lock: the same as Home's. */
internal val FlFont get() = Look.fonts.text

internal val FIRST_LAUNCH = setOf(Stage.NAME, Stage.MONTH, Stage.PERM, Stage.NOTIF, Stage.SCAN)
