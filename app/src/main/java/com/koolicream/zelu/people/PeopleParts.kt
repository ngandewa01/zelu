@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)

package com.koolicream.zelu

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.slideInVertically
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import kotlinx.coroutines.launch

// The pieces the People pages are built from, drawn as the approved People mock draws them (zelu-round1/people-mock).

internal object PIc {
    const val IN = "M17 7L7 17M7 9v8h8"
    const val OUT = "M7 17L17 7M9 7h8v8"
    const val GROUP = "M12.2 8.5a3.2 3.2 0 1 1-6.4 0 3.2 3.2 0 0 1 6.4 0zM3.5 19c.6-3.2 2.8-5 5.5-5s4.9 1.8 5.5 5M19.1 9.5a2.6 2.6 0 1 1-5.2 0 2.6 2.6 0 0 1 5.2 0zM15.5 14.2c2.4-.3 4.4 1.2 5 4.3"
    const val SWAP_A = "M4 8.5h13M13.5 5l3.5 3.5-3.5 3.5"
    const val SWAP_B = "M20 15.5H7M10.5 12L7 15.5l3.5 3.5"
    const val CHECK = "M5 12.5l4.5 4.5L19 7.5"
    const val MSG = "M4.5 6.5a2 2 0 0 1 2-2h11a2 2 0 0 1 2 2v8a2 2 0 0 1-2 2H10l-4 3.5v-3.5h.5a2 2 0 0 1-2-2zM8.5 9.5h7M8.5 12.5h4.5"
    const val BKSP = "M9 5.5h10a1.5 1.5 0 0 1 1.5 1.5v10a1.5 1.5 0 0 1-1.5 1.5H9L3.5 12zM11.5 9.5l5 5M16.5 9.5l-5 5"
}

internal val PeopleEaseIn = CubicBezierEasing(0.55f, 0f, 1f, 0.45f)

/** The track under a bar: ink at 12 percent, 14 in dark. */
internal fun trackColor() = Look.colors.ink.copy(alpha = if (ZTheme.dark) 0.14f else 0.12f)

/** An amount, or the eye's mask while amounts are hidden. */
internal fun pMoney(v: Double, plus: Boolean = false) = if (Privacy.hideBalance) (if (plus) "+" else "") + HOME_MASK else (if (plus) "+" else "") + money(v)

/** The day on a line's left ("Today", "26 Dec"), and inside a sentence ("today", "26 Dec"). */
internal fun pDay(d: String?, today: String) = when (d) { null -> "Earlier"; today -> "Today"; else -> dayMonth(d) }
internal fun pMid(d: String?, today: String) = when (d) { null -> "earlier"; today -> "today"; else -> dayMonth(d) }

/** The big figure's size: smaller from ₹1 lakh and from ₹1 crore, so it never spills. */
internal fun bigFit(v: Double): Float { val a = kotlin.math.abs(v); return if (a >= 1e7) 36f else if (a >= 1e5) 44f else 52f }

/** The top bar: Back, a title or nothing, and what stands at the right. No circles behind the buttons. */
@Composable internal fun PTop(title: String?, backLabel: String, onBack: () -> Unit, end: @Composable RowScope.() -> Unit = {}) {
    val c = Look.colors
    Row(Modifier.fillMaxWidth().background(c.page).statusBarsPadding().height(64.dp).padding(start = 4.dp, end = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        PIconButton(LineIcons.LEFT, backLabel, onBack)
        if (title != null) Text(title, color = c.ink, style = Look.text(22f, FontWeight.SemiBold, Look.fonts.title, spacing = (-0.01f).em), maxLines = 1, overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f).padding(start = 4.dp).semantics { heading() })
        else Spacer(Modifier.weight(1f))
        end()
    }
}

@Composable internal fun PIconButton(icon: String, label: String, onClick: () -> Unit, tag: String? = null) {
    Box(Modifier.size(48.dp).clip(CircleShape).pressable(0.92f, onClick = onClick).semantics { contentDescription = label }.then(if (tag != null) Modifier.testTag(tag) else Modifier),
        contentAlignment = Alignment.Center) { LineIcon(icon, Look.colors.ink, stroke = if (icon == LineIcons.DOTS) 3f else 1.75f) }
}

/** A page: its top bar stays while the rest scrolls under it. */
@Composable internal fun PPage(tag: String, top: @Composable () -> Unit, content: @Composable ColumnScope.() -> Unit) {
    val scroll = rememberScrollState()
    Box(Modifier.fillMaxSize().testTag(tag)) {
        Column(Modifier.fillMaxSize().verticalScroll(scroll).statusBarsPadding().padding(top = 64.dp).navigationBarsPadding().padding(start = 16.dp, end = 16.dp, bottom = 48.dp), content = content)
        Box(Modifier.align(Alignment.TopCenter)) { top() }
    }
}

/** The People page's parts come in one after another, once: [clock] runs to 1000 ms. */
internal fun Modifier.rise(clock: Animatable<Float, *>?, step: Int): Modifier = if (clock == null) this else graphicsLayer {
    val wait = intArrayOf(0, 40, 80, 130, 170, 210, 250, 290)[step.coerceIn(0, 7)]
    val k = Look.easeOut.transform(((clock.value - wait) / 360f).coerceIn(0f, 1f)); alpha = k; translationY = 10.dp.toPx() * (1f - k)
}

@Composable internal fun PHeading(title: String, modifier: Modifier = Modifier) =
    Text(title, color = Look.colors.ink, style = Look.text(18f, FontWeight.SemiBold, Look.fonts.title), modifier = modifier.padding(top = 40.dp, bottom = 12.dp).semantics { heading() })

@Composable internal fun PCard(modifier: Modifier = Modifier, timeline: Boolean = false, content: @Composable ColumnScope.() -> Unit) {
    val c = Look.colors
    Column(modifier.fillMaxWidth().raised(RoundedCornerShape(20.dp), c.low, c.card).padding(horizontal = if (timeline) 12.dp else 16.dp, vertical = if (timeline) 8.dp else 4.dp), content = content)
}

@Composable internal fun LetterTile(name: String, size: Dp = 44.dp) {
    val c = Look.colors; val big = size > 50.dp
    Box(Modifier.size(size).background(c.chip, RoundedCornerShape(if (big) 20.dp else 14.dp)), contentAlignment = Alignment.Center) {
        Text(tileLetters(name), color = c.ink, style = Look.text(if (big) 20f else 15f, FontWeight.SemiBold, Look.fonts.figure), maxLines = 1, softWrap = false)
    }
}

/** A tile with a line icon: the tint chip, or ink for money that came to you. */
@Composable internal fun IconTile(icon: String, ink: Boolean = false, size: Dp = 44.dp) {
    val c = Look.colors; val big = size > 50.dp
    Box(Modifier.size(size).background(if (ink) c.ink else c.chip, RoundedCornerShape(if (big) 20.dp else 14.dp)), contentAlignment = Alignment.Center) {
        LineIcon(icon, if (ink) c.page else c.ink, size = if (big) 28.dp else 22.dp)
    }
}

/** A person's or a group's row: tile, name, a quiet line, the amount. */
@Composable internal fun PRow(tile: @Composable () -> Unit, name: String, sub: String, amount: String?, amountColor: Color, divider: Boolean, quietName: Boolean = false,
                              nudge: Boolean = false, quietAmount: Boolean = false, tag: String? = null, onClick: () -> Unit) {
    val c = Look.colors
    Box(Modifier.fillMaxWidth().pressable(0.985f, onClick = onClick).then(if (tag != null) Modifier.testTag(tag) else Modifier)) {
        if (divider) Box(Modifier.padding(start = 56.dp).fillMaxWidth().height(1.dp).background(c.line))
        Row(Modifier.fillMaxWidth().heightIn(min = 72.dp).padding(vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            tile(); Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(name, color = if (quietName) c.ink2 else c.ink, style = Look.text(16f, FontWeight.SemiBold), maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(evenAmounts(sub), color = if (nudge) c.ask else c.ink2, style = Look.text(14f, if (nudge) FontWeight.SemiBold else FontWeight.Normal), maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 2.dp))
            }
            if (amount != null) { Spacer(Modifier.width(12.dp))
                Text(amount, color = amountColor, style = Look.text(if (quietAmount) 14f else 16f, if (quietAmount) FontWeight.Medium else FontWeight.SemiBold, even = true), maxLines = 1, softWrap = false) }
        }
    }
}

/** A line on the time line, as Payments draws it; the day stands where Payments has the time. */
@Composable internal fun TRow(day: String, first: Boolean, last: Boolean, tile: @Composable () -> Unit, title: String, sub: String, amount: String, amountColor: Color, onClick: (() -> Unit)?) {
    val c = Look.colors
    Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min).heightIn(min = 72.dp).then(if (onClick != null) Modifier.pressable(0.985f, onClick = onClick) else Modifier.semantics(mergeDescendants = true) { }),
        verticalAlignment = Alignment.CenterVertically) {
        Text(day, color = c.ink2, style = Look.text(13f, even = true), textAlign = TextAlign.End, maxLines = 1, softWrap = false, modifier = Modifier.width(48.dp))
        Spacer(Modifier.width(8.dp))
        Box(Modifier.width(16.dp).fillMaxHeight().drawBehind {
            val x = size.width / 2; val mid = size.height / 2
            if (!(first && last)) drawLine(c.line, Offset(x, if (first) mid else 0f), Offset(x, if (last) mid else size.height), 2.dp.toPx())
            drawCircle(c.ink, 5.dp.toPx(), Offset(x, mid))
        })
        Spacer(Modifier.width(8.dp)); tile(); Spacer(Modifier.width(8.dp))
        Column(Modifier.weight(1f).padding(vertical = 8.dp)) {
            Text(title, color = c.ink, style = Look.text(16f, FontWeight.SemiBold, line = 1.3.em), maxLines = 2, overflow = TextOverflow.Ellipsis)
            Text(evenAmounts(sub), color = c.ink2, style = Look.text(14f), maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 2.dp))
        }
        Spacer(Modifier.width(8.dp))
        Text(amount, color = amountColor, style = Look.text(16f, FontWeight.SemiBold, even = true), maxLines = 1, softWrap = false)
    }
}

/** Which lines were there when the page first showed: a line added later drops in, with a short amber flash. */
internal class Seen { val ids = HashSet<String>(); var ready = false }

@Composable internal fun Appear(fresh: Boolean, content: @Composable () -> Unit) {
    val still = noMotion()
    val shown = remember { MutableTransitionState(!fresh || still) }; shown.targetState = true
    AnimatedVisibility(shown, enter = expandVertically(tween(380, easing = Look.easeOut)) + fadeIn(tween(420, easing = Look.easeOut)) + slideInVertically(tween(420, easing = Look.easeOut)) { -it / 6 }) {
        val glow = remember { Animatable(if (fresh && !still) 0f else 1f) }
        LaunchedEffect(Unit) { glow.animateTo(1f, tween(1400, easing = LinearEasing)) }
        val amber = Look.colors.accent
        Box(Modifier.drawBehind {
            val t = glow.value; if (t >= 1f) return@drawBehind
            val a = if (t < 0.15f) t / 0.15f * 0.22f else 0.22f * (1f - (t - 0.15f) / 0.85f)
            drawRoundRect(amber.copy(alpha = a), Offset(-8.dp.toPx(), 0f), Size(size.width + 16.dp.toPx(), size.height), CornerRadius(12.dp.toPx()))
        }) { content() }
    }
}

/** The big figure: counts up from nothing when the page first shows, and from the old amount when it changes. */
@Composable internal fun BigMoney(value: Double, color: Color, modifier: Modifier = Modifier, countFromZero: Boolean = true) {
    val still = noMotion(); val hidden = Privacy.hideBalance
    val shown = remember { Animatable(if (countFromZero && !still && !hidden) 0f else value.toFloat()) }
    LaunchedEffect(value, hidden) {
        if (still || hidden) shown.snapTo(value.toFloat())
        else shown.animateTo(value.toFloat(), tween(if (shown.value == 0f) 700 else 600, easing = Look.easeCount))
    }
    val size = bigFit(value)
    Text(if (hidden) HOME_MASK else money(shown.value.toDouble()), color = color, style = Look.text(size, FontWeight.SemiBold, Look.fonts.figure, line = 1.08.em, spacing = (-0.025f).em),
        maxLines = 1, softWrap = false, modifier = modifier.semantics { contentDescription = if (hidden) "Amount hidden" else money(value) })
}

/** The round buttons under a person's figure: [primary] is amber, the one action. */
internal class DockAct(val label: String, val primary: Boolean, val tag: String, val swap: Boolean = false, val icon: String = "", val run: () -> Unit)

@Composable internal fun Dock(acts: List<DockAct>, modifier: Modifier = Modifier) {
    val c = Look.colors
    Row(modifier.fillMaxWidth().padding(top = 24.dp), Arrangement.spacedBy(32.dp, Alignment.CenterHorizontally)) {
        acts.forEach { a ->
            val src = remember { MutableInteractionSource() }; val down by src.collectIsPressedAsState()
            val k by animateFloatAsState(if (down) 0.92f else 1f, tween(140, easing = Look.easeOut), label = "dock")
            val nudge by animateFloatAsState(if (down) 3f else 0f, tween(380, easing = Look.easeOut), label = "swap")
            Column(Modifier.width(80.dp).testTag(a.tag).clickable(interactionSource = src, indication = null, role = Role.Button, onClick = a.run), horizontalAlignment = Alignment.CenterHorizontally) {
                Box(Modifier.size(56.dp).graphicsLayer { scaleX = k; scaleY = k }.raised(CircleShape, if (a.primary) c.mid else c.low, if (a.primary) c.accent else c.card), contentAlignment = Alignment.Center) {
                    val ink = if (a.primary) c.onAccent else c.ink
                    if (a.swap) Canvas(Modifier.size(24.dp)) {
                        val u = size.minDimension / 24f
                        translate(nudge * u) { scale(u, Offset.Zero) { drawPath(LineIcons.path(PIc.SWAP_A), ink, style = Stroke(1.75f, cap = StrokeCap.Round, join = androidx.compose.ui.graphics.StrokeJoin.Round)) } }
                        translate(-nudge * u) { scale(u, Offset.Zero) { drawPath(LineIcons.path(PIc.SWAP_B), ink, style = Stroke(1.75f, cap = StrokeCap.Round, join = androidx.compose.ui.graphics.StrokeJoin.Round)) } }
                    } else LineIcon(a.icon, ink)
                }
                Text(a.label, color = if (a.primary) c.ink else c.ink2, style = Look.text(14f, FontWeight.Medium), textAlign = TextAlign.Center, modifier = Modifier.padding(top = 8.dp))
            }
        }
    }
}

/** "Repaid so far ₹1,200 of ₹3,600" with its bar, which grows from where it was. */
@Composable internal fun RepaidBox(back: Double, of: Double, modifier: Modifier = Modifier) {
    val c = Look.colors; val still = noMotion()
    val frac = if (of > 0) (back / of).toFloat().coerceIn(0f, 1f) else 0f
    val bar = remember { Animatable(if (still) frac else 0f) }
    LaunchedEffect(frac) { if (still) bar.snapTo(frac) else bar.animateTo(frac, tween(700, easing = Look.easeOut)) }
    Column(modifier.fillMaxWidth().padding(top = 32.dp).raised(RoundedCornerShape(20.dp), c.low, c.card).padding(16.dp).testTag("person-repaid")) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text("Repaid so far", color = c.ink2, style = Look.text(14f), modifier = Modifier.weight(1f))
            Text(androidx.compose.ui.text.buildAnnotatedString {
                append(pMoney(back) + " ")
                pushStyle(androidx.compose.ui.text.SpanStyle(color = c.ink2, fontWeight = FontWeight.Medium)); append("of " + pMoney(of)); pop()
            }, color = c.ink, style = Look.text(16f, FontWeight.SemiBold, even = true), maxLines = 1, softWrap = false)
        }
        Box(Modifier.padding(top = 12.dp).fillMaxWidth().height(8.dp).clip(RoundedCornerShape(4.dp)).background(trackColor()).semantics { contentDescription = "Repaid so far, " + Math.round(frac * 100) + " percent" }) {
            Box(Modifier.fillMaxHeight().fillMaxWidth(bar.value).clip(RoundedCornerShape(4.dp)).background(c.ink))
        }
    }
}

/** Bills' PAID stamp, saying SETTLED: it lands on the figure when the last of it is paid back. */
@Composable internal fun SettledStamp(land: Boolean, modifier: Modifier = Modifier) {
    val c = Look.colors; val still = noMotion()
    val k = remember { Animatable(if (land && !still) 0f else 1f) }
    LaunchedEffect(Unit) { k.animateTo(1f, tween(420, easing = Look.easeOut)) }
    Box(modifier.graphicsLayer { rotationZ = -12f; val s = 1.6f - 0.6f * k.value; scaleX = s; scaleY = s; alpha = (k.value / 0.6f).coerceAtMost(1f) }
        .background(c.page.copy(alpha = 0.7f), RoundedCornerShape(8.dp)).border(2.dp, c.ink, RoundedCornerShape(8.dp)).padding(horizontal = 12.dp, vertical = 4.dp).testTag("person-stamp")) {
        Text("SETTLED", color = c.ink, style = Look.text(20f, FontWeight.Bold, Look.fontsOf(Skin.CHIT_BOARD).text, spacing = 0.06f.em), maxLines = 1, softWrap = false)
    }
}

// ---- sheets ----

/** A sheet as the mock draws it: the handle, a title in one line, a plain close button, then what it holds. */
@Composable internal fun PSheet(title: String, close: Boolean = true, onDismiss: () -> Unit, content: @Composable ColumnScope.(away: (() -> Unit) -> Unit) -> Unit) {
    val c = Look.colors; val state = rememberModalBottomSheetState(skipPartiallyExpanded = true); val scope = rememberCoroutineScope()
    var leaving by remember { mutableStateOf(false) }
    val away: (() -> Unit) -> Unit = { then -> if (!leaving) { leaving = true; scope.launch { state.hide(); onDismiss(); then() } } }
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = state, containerColor = c.sheet, contentColor = c.ink, tonalElevation = 0.dp, scrimColor = SheetScrim,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp), contentWindowInsets = { WindowInsets(0) },
        dragHandle = { ClockInk(false); Box(Modifier.fillMaxWidth().height(24.dp), contentAlignment = Alignment.Center) { Box(Modifier.size(36.dp, 4.dp).background(c.quiet, RoundedCornerShape(2.dp))) } }) {
        Column(Modifier.fillMaxWidth().belowClock().imePadding().verticalScroll(rememberScrollState()).navigationBarsPadding().padding(start = 16.dp, end = 16.dp, bottom = 24.dp)) {
            Row(Modifier.fillMaxWidth().heightIn(min = 48.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(evenAmounts(title), color = c.ink, style = Look.text(18f, FontWeight.SemiBold, Look.fonts.title), modifier = Modifier.weight(1f).semantics { heading() })
                if (close) Box(Modifier.offset(x = 12.dp)) { PIconButton(LineIcons.CLOSE, "Close", { away { } }, tag = "sheet-close") }
            }
            content(away)
        }
    }
}

/** The full-width buttons of a sheet: amber for Save, ink for the main answer, words alone for the other. */
internal enum class PFill { AMBER, INK, TEXT }

@Composable internal fun PButton(text: String, fill: PFill, modifier: Modifier = Modifier, enabled: Boolean = true, tag: String? = null, onClick: () -> Unit) {
    val c = Look.colors
    Box(modifier.fillMaxWidth().height(52.dp).alpha(if (enabled) 1f else 0.4f).clip(RoundedCornerShape(26.dp)).pressable(0.97f, enabled = enabled, onClick = onClick)
        .background(when (fill) { PFill.AMBER -> c.accent; PFill.INK -> c.ink; PFill.TEXT -> Color.Transparent }).then(if (tag != null) Modifier.testTag(tag) else Modifier), contentAlignment = Alignment.Center) {
        Text(text, color = when (fill) { PFill.AMBER -> c.onAccent; PFill.INK -> c.page; PFill.TEXT -> c.ink }, style = Look.text(16f, FontWeight.SemiBold), maxLines = 1)
    }
}

/** What settling up is for: who pays whom, the most it can be, and what Full says once it is reached. */
internal class SettleAsk(val title: String, val max: Double, val done: String, val run: (Double, String) -> Unit)

/** Full or Part, the amount on its own keypad, a note, and Save. */
@Composable internal fun SettleSheet(ask: SettleAsk, onDismiss: () -> Unit) {
    val c = Look.colors; val scope = rememberCoroutineScope(); val still = noMotion()
    var full by remember { mutableStateOf(true) }; var digits by remember { mutableStateOf("") }; var note by remember { mutableStateOf("") }
    val shake = remember { Animatable(0f) }
    fun bump() { if (still) return; scope.launch { shake.snapTo(0f); for ((to, ms) in listOf(-8f to 64, 6f to 80, -3f to 80, 0f to 96)) shake.animateTo(to, tween(ms)) } }
    val typed = digits.toDoubleOrNull() ?: 0.0
    val v = if (full) ask.max else typed
    val atMax = kotlin.math.abs(v - ask.max) < 0.5
    val over = !full && typed > ask.max + 0.5
    PSheet(ask.title, onDismiss = onDismiss) { away ->
        // Full or Part, the chosen one on a raised key that slides.
        BoxWithConstraints(Modifier.padding(top = 8.dp).fillMaxWidth().height(52.dp).clip(RoundedCornerShape(26.dp)).background(c.chip).padding(4.dp)) {
            val x by animateDpAsState(if (full) 0.dp else maxWidth / 2, tween(if (still) 0 else 260, easing = Look.easeOut), label = "tab")
            Box(Modifier.offset(x = x).width(maxWidth / 2).fillMaxHeight().raised(RoundedCornerShape(22.dp), c.low, c.key))
            Row(Modifier.fillMaxSize()) {
                listOf(true to "Full", false to "Part").forEach { (f, label) ->
                    Box(Modifier.weight(1f).fillMaxHeight().pressable(0.98f, role = Role.RadioButton) { full = f; digits = "" }.semantics { selected = full == f }.testTag(if (f) "settle-full" else "settle-part"),
                        contentAlignment = Alignment.Center) { Text(label, color = if (full == f) c.ink else c.ink2, style = Look.text(14f, FontWeight.SemiBold)) }
                }
            }
        }
        Text(if (full && Privacy.hideBalance) HOME_MASK else money(v), color = if (v <= 0.0) c.ink2 else c.ink, style = Look.text(48f, FontWeight.SemiBold, Look.fonts.figure, line = 1.1.em, spacing = (-0.02f).em),
            textAlign = TextAlign.Center, maxLines = 1, softWrap = false, modifier = Modifier.fillMaxWidth().padding(top = 16.dp).graphicsLayer { translationX = shake.value.dp.toPx() }.testTag("settle-amount"))
        val help = when { over -> "More than the " + pMoney(ask.max) + " open"; atMax && v > 0 -> ask.done; v > 0 -> "Leaves " + pMoney(ask.max - v) + " open"; else -> "Type the amount" }
        Text(evenAmounts(help), color = if (over) c.warn else c.ink2, style = Look.text(14f, if (over) FontWeight.SemiBold else FontWeight.Normal), textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth().padding(top = 4.dp).heightIn(min = 20.dp).testTag("settle-help"))
        NoteBox(note, Modifier.padding(top = 16.dp)) { note = it.take(40) }
        Column(Modifier.padding(top = 16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf(listOf("1", "2", "3"), listOf("4", "5", "6"), listOf("7", "8", "9"), listOf("00", "0", "del")).forEach { line ->
                Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(8.dp)) { line.forEach { k ->
                    Box(Modifier.weight(1f).height(52.dp).clip(RoundedCornerShape(12.dp)).pressable(0.95f) {
                        if (full) { full = false; digits = "" }
                        if (k == "del") digits = digits.dropLast(1)
                        else { val next = (digits + k).trimStart('0'); if (next.length > 7) { bump(); return@pressable }; digits = next }
                        if ((digits.toDoubleOrNull() ?: 0.0) > ask.max + 0.5) bump()
                    }.background(c.key).semantics { contentDescription = if (k == "del") "Delete" else k }, contentAlignment = Alignment.Center) {
                        if (k == "del") LineIcon(PIc.BKSP, c.ink) else Text(k, color = c.ink, style = Look.text(22f, FontWeight.Medium, Look.fonts.title, even = true))
                    }
                } }
            }
        }
        PButton("Save", PFill.AMBER, Modifier.padding(top = 16.dp), enabled = v > 0 && !over, tag = "settle-save") {
            val amount = if (atMax) ask.max else v; val n = note.trim(); away { ask.run(amount, n) }
        }
    }
}

/** The note under the amount: "Note, like cash or UPI". */
@Composable internal fun NoteBox(value: String, modifier: Modifier = Modifier, onChange: (String) -> Unit) {
    val c = Look.colors; val src = remember { MutableInteractionSource() }; val focused by src.collectIsFocusedAsState()
    BasicTextField(value, onChange, singleLine = true, interactionSource = src, textStyle = Look.text(16f).copy(color = c.ink), cursorBrush = SolidColor(c.ink),
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done), modifier = modifier.fillMaxWidth().testTag("settle-note").semantics { contentDescription = "Note" },
        decorationBox = { field ->
            Box(Modifier.fillMaxWidth().height(48.dp).clip(RoundedCornerShape(12.dp)).background(c.key)
                .border(if (focused) 2.dp else 1.dp, if (focused) c.ink else c.line, RoundedCornerShape(12.dp)).padding(horizontal = 16.dp), contentAlignment = Alignment.CenterStart) {
                if (value.isEmpty()) Text("Note, like cash or UPI", color = c.ink2, style = Look.text(16f), maxLines = 1)
                field()
            }
        })
}

/** Asks before marking someone fully paid; keeping it open is the quiet answer. */
@Composable internal fun FullySheet(p: PersonBook, onYes: () -> Unit, onDismiss: () -> Unit) {
    val c = Look.colors; val name = niceName(p.name)
    PSheet("Mark $name fully paid?", close = false, onDismiss = onDismiss) { away ->
        Text(evenAmounts(pMoney(kotlin.math.abs(p.net)) + (if (p.owesYou) " counts as paid back to you, and " else " counts as paid by you, and ") + name + " moves to Settled."),
            color = c.ink2, style = Look.text(15f), modifier = Modifier.padding(top = 4.dp))
        Column(Modifier.padding(top = 24.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            PButton("Mark fully paid", PFill.INK, tag = "full-yes") { away(onYes) }
            PButton("Keep it open", PFill.TEXT) { away { } }
        }
    }
}

/** A name to type, for Rename. */
@Composable internal fun NameSheet(title: String, start: String, onSave: (String) -> Unit, onDismiss: () -> Unit) {
    var text by remember { mutableStateOf(start) }
    PSheet(title, onDismiss = onDismiss) { away ->
        LookField(null, text, Modifier.padding(top = 8.dp).testTag("people-name"), hint = start) { text = it.take(40) }
        PButton("Save", PFill.INK, Modifier.padding(top = 16.dp), enabled = text.isNotBlank() && text.trim() != start) { val t = text.trim(); away { onSave(t) } }
    }
}

/** The page's three dots: a small menu that opens from its button. */
@Composable internal fun PMenu(items: List<Pair<String, () -> Unit>>, onDismiss: () -> Unit) {
    val c = Look.colors; val still = noMotion()
    val k = remember { Animatable(if (still) 1f else 0f) }
    LaunchedEffect(Unit) { k.animateTo(1f, tween(200, easing = Look.easeOut)) }
    androidx.activity.compose.BackHandler { onDismiss() }
    Box(Modifier.fillMaxSize().pointerInput(Unit) { detectTapGestures { onDismiss() } }) {
        Column(Modifier.align(Alignment.TopEnd).statusBarsPadding().padding(top = 60.dp, end = 12.dp).widthIn(min = 200.dp)
            .graphicsLayer { transformOrigin = androidx.compose.ui.graphics.TransformOrigin(1f, 0f); alpha = k.value; val s = 0.95f + 0.05f * k.value; scaleX = s; scaleY = s }
            .raised(RoundedCornerShape(16.dp), c.high, c.sheet).padding(vertical = 8.dp).testTag("people-menu")) {
            items.forEach { (label, run) ->
                Box(Modifier.widthIn(min = 200.dp).heightIn(min = 48.dp).pressable(0.98f) { onDismiss(); run() }.padding(horizontal = 16.dp), contentAlignment = Alignment.CenterStart) {
                    Text(label, color = c.ink, style = Look.text(15f), maxLines = 1)
                }
            }
        }
    }
}

/** Keeps track of the first showing of a page's lines; call at the end of the page. */
@Composable internal fun SeenAfter(seen: Seen, ids: List<String>) { SideEffect { seen.ids.addAll(ids); seen.ready = true } }
