package com.koolicream.zelu

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.DialogWindowProvider
import androidx.core.view.WindowCompat
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.staticCompositionLocalOf
import kotlinx.coroutines.launch
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.ui.unit.Dp
import androidx.compose.runtime.mutableStateOf

// The parts every screen of the new look shares: round buttons, the top bar, the bottom bar and the sheet.

/** Pressing shrinks a control a little (140 ms), as in the mock; nothing else moves. */
internal fun Modifier.pressable(scale: Float = 0.97f, enabled: Boolean = true, role: Role = Role.Button, label: String? = null, onClick: () -> Unit): Modifier = composed {
    val src = remember { MutableInteractionSource() }
    val down by src.collectIsPressedAsState()
    val k by animateFloatAsState(if (down) scale else 1f, tween(140, easing = Look.easeOut), label = "press")
    graphicsLayer { scaleX = k; scaleY = k }
        .clickable(interactionSource = src, indication = null, enabled = enabled, role = role, onClickLabel = label, onClick = onClick)
}

/** The one round button: 48, the card colour, a soft shadow. Disabled it fades and lies flat. */
@Composable internal fun RoundButton(icon: String, label: String, enabled: Boolean = true, fill: Color = Look.colors.card, onClick: () -> Unit) =
    RoundButton(label, enabled, fill, onClick) { LineIcon(icon, Look.colors.ink) }

@Composable internal fun RoundButton(label: String, enabled: Boolean = true, fill: Color = Look.colors.card, onClick: () -> Unit, content: @Composable () -> Unit) {
    val fade by animateFloatAsState(if (enabled) 1f else 0.35f, tween(200), label = "round")
    // Straight on the page, as on the Jan 1 page: 48 to press, nothing drawn behind it, and the drawn icon ends at the page's margin.
    Box(Modifier.offset(x = if (label.startsWith("Back")) (-12).dp else 12.dp).size(48.dp).pressable(0.94f, enabled, onClick = onClick).semantics { contentDescription = label }
        .alpha(fade), contentAlignment = Alignment.Center) { content() }
}

/** An arrow to the time before or after, straight on the page: 48 to press, no circle behind it. Disabled it fades. */
@Composable private fun StepArrow(icon: String, label: String, enabled: Boolean, onClick: () -> Unit) {
    val fade by animateFloatAsState(if (enabled) 1f else 0.35f, tween(200), label = "step")
    Box(Modifier.size(48.dp).pressable(0.94f, enabled, onClick = onClick).semantics { contentDescription = label }.alpha(fade), contentAlignment = Alignment.Center) { LineIcon(icon, Look.colors.ink) }
}

/** The two arrows beside a period, 96 wide. They stand [StepInset] further right than their place, so the drawn arrow ends at the page's margin. */
@Composable internal fun StepArrows(before: String, after: String, canBefore: Boolean, canAfter: Boolean, modifier: Modifier = Modifier, onStep: (Int) -> Unit) {
    Row(modifier.offset(x = StepInset)) {
        StepArrow(LineIcons.LEFT, before, canBefore) { onStep(-1) }
        StepArrow(LineIcons.RIGHT, after, canAfter) { onStep(1) }
    }
}
private val StepInset = 16.dp

/** Light or dark, kept for the next start. The page behind fades over; what is in front changes at once. */
internal fun chooseDark(ctx: android.content.Context, on: Boolean) = ThemeChange.run(null) {
    ZTheme.dark = on
    ctx.getSharedPreferences("zelu_theme", android.content.Context.MODE_PRIVATE).edit().putBoolean("dark", on).apply()
}

internal val TopBarHeight = 64.dp

/**
 * The bar at the top of every tab: "zelu" on Home, the tab's name on the others, then the eye and the menu
 * (light and dark are in the menu). It stays put while the page scrolls under it. A name that is too long for a narrow phone is drawn just as much
 * smaller as it needs to stay whole.
 */
/**
 * The size at which [text] fits [room] pixels on one line: [wish], or smaller. Measured again after each step, since Android draws small
 * letters relatively larger when the phone's letters are large: taken down by the share alone, a word would still be too wide.
 */
internal fun fitSize(measurer: TextMeasurer, text: String, style: TextStyle, wish: Float, room: Float): Float {
    if (room <= 0f || text.isEmpty()) return wish
    var size = wish
    repeat(5) {
        val wide = measurer.measure(text, style.copy(fontSize = size.sp), softWrap = false, maxLines = 1).size.width
        if (wide <= room) return size
        size *= room / wide * 0.995f
    }
    return size
}

@Composable internal fun ZeluTopBar(title: String?, onMenu: () -> Unit, modifier: Modifier = Modifier) {
    val c = Look.colors; val ctx = LocalContext.current; val hidden = Privacy.hideBalance
    val narrow = LocalConfiguration.current.screenWidthDp <= 370
    Column(modifier.fillMaxWidth()) {
        Row(Modifier.fillMaxWidth().background(c.page).statusBarsPadding().height(TopBarHeight).padding(start = 16.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            BoxWithConstraints(Modifier.weight(1f)) {
                if (title == null) Row(Modifier.semantics(mergeDescendants = true) { contentDescription = "Zelu"; heading() }) {
                    Text("zelu", color = c.ink, style = Look.text(if (narrow) 24f else 26f, FontWeight.SemiBold, Look.fonts.word, spacing = (-0.01f).em), maxLines = 1, softWrap = false, modifier = Modifier.alignByBaseline())
                    Spacer(Modifier.width(2.dp))
                    Box(Modifier.alignBy { it.measuredHeight }.size(7.dp).background(c.ink, CircleShape))
                } else {
                    val style = Look.text(26f, FontWeight.SemiBold, Look.fonts.title, spacing = (-0.01f).em)
                    val measurer = rememberTextMeasurer(); val density = LocalDensity.current
                    val room = with(density) { (maxWidth - 4.dp).toPx() }
                    val size = remember(title, room, style, density) { fitSize(measurer, title, style, 26f, room) }
                    Text(title, color = c.ink, style = style.copy(fontSize = size.sp), maxLines = 1, softWrap = false, overflow = TextOverflow.Clip, modifier = Modifier.semantics { heading() })
                }
            }
            // The eye and the menu stand on the page side by side, with nothing drawn behind either (Jan 1 page, 1).
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(48.dp).pressable(0.94f, onClick = { Privacy.setBalance(ctx, !hidden) }).semantics { contentDescription = if (hidden) "Show amounts" else "Hide amounts" }
                    .testTag("eye"), contentAlignment = Alignment.Center) { EyeIcon(hidden, c.ink) }
                Box(Modifier.size(48.dp).pressable(0.94f, onClick = onMenu).semantics { contentDescription = "Menu" }, contentAlignment = Alignment.Center) { LineIcon(LineIcons.MENU, c.ink) }
            }
        }
        Box(Modifier.fillMaxWidth().height(16.dp).background(Brush.verticalGradient(listOf(c.page, c.page.copy(alpha = 0f)))))
    }
}

/** The same fade under a page's Back button. It comes in as the page scrolls ([scrolled], in pixels), so nothing is washed out at rest. */
@Composable internal fun PageFade(scrolled: () -> Int) {
    val c = Look.colors
    Box(Modifier.fillMaxWidth().height(16.dp).graphicsLayer { alpha = (scrolled() / 16.dp.toPx()).coerceIn(0f, 1f) }.background(Brush.verticalGradient(listOf(c.page, c.page.copy(alpha = 0f)))))
}

private val TABS = listOf(Tab.LEDGER to "Home", Tab.PAYEES to "Payments", Tab.SPEND to "Insights", Tab.DUES to "Bills")

/** Sideways on a phone there is no height to spare: the bar stands at the right edge instead of over the page. */
@Composable internal fun sideways(): Boolean = LocalConfiguration.current.let { it.screenHeightDp < 480 && it.screenWidthDp > it.screenHeightDp }

/** The room the bar takes at the right edge when the phone is sideways. */
internal val SideBarRoom = 84.dp

/** The floating bar: four tabs round a black +, which turns into a cross while Add is open. [due]: bills late or due today. */
@Composable internal fun ZeluBottomBar(view: Tab, due: Int, adding: Boolean, modifier: Modifier = Modifier, onAdd: () -> Unit, onAddHold: () -> Unit, onPick: (Tab) -> Unit) {
    val c = Look.colors; val conf = LocalConfiguration.current; val density = LocalDensity.current; val measurer = rememberTextMeasurer()
    val side = sideways()
    // All four names in one size: 12, or as much smaller as the longest needs beside its neighbours when the phone's letters are large.
    val room = with(density) { (if (side) 64.dp else (minOf(conf.screenWidthDp.dp - 24.dp, 560.dp) - 80.dp) / 4 - 2.dp).toPx() }; val widest = Look.text(12f, FontWeight.SemiBold)
    val wish = 12f * minOf(1f, 1.3f / density.fontScale)
    val size = remember(room, widest, density) { TABS.minOf { (_, name) -> fitSize(measurer, name, widest, wish, room) } }
    val tab: @Composable (Tab, String, Modifier) -> Unit = { t, name, m -> BarTab(t, name, t == view, if (t == Tab.DUES) due else 0, size, m) { onPick(t) } }
    if (side) Column(modifier.windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Vertical)).padding(vertical = 6.dp, horizontal = 6.dp).width(72.dp).raised(RoundedCornerShape(36.dp), c.high, c.bar).padding(vertical = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally) {
        TABS.forEachIndexed { i, (t, name) -> if (i == 2) Box(Modifier.height(64.dp), contentAlignment = Alignment.Center) { PlusButton(adding, 56.dp, onAdd, onAddHold) }; tab(t, name, Modifier.fillMaxWidth().height(56.dp)) }
    }
    else Row(modifier.windowInsetsPadding(WindowInsets.navigationBars).padding(12.dp).widthIn(max = 560.dp).fillMaxWidth()
        .raised(RoundedCornerShape(36.dp), c.high, c.bar).height(72.dp).padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        TABS.forEachIndexed { i, (t, name) -> if (i == 2) Box(Modifier.width(72.dp), contentAlignment = Alignment.Center) { PlusButton(adding, 60.dp, onAdd, onAddHold) }; tab(t, name, Modifier.weight(1f).height(64.dp)) }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable private fun PlusButton(adding: Boolean, size: Dp, onAdd: () -> Unit, onAddHold: () -> Unit) {
    val c = Look.colors; val haptic = LocalHapticFeedback.current
    val src = remember { MutableInteractionSource() }
    val down by src.collectIsPressedAsState()
    val k by animateFloatAsState(if (down) 0.94f else 1f, tween(140, easing = Look.easeOut), label = "plus")
    val turn by animateFloatAsState(if (adding) 45f else 0f, tween(300, easing = Look.easeOut), label = "turn")
    Box(Modifier.size(size).graphicsLayer { scaleX = k; scaleY = k }
        .combinedClickable(src, null, role = Role.Button, onLongClickLabel = "Say a payment", onLongClick = {
            haptic.performHapticFeedback(androidx.compose.ui.hapticfeedback.HapticFeedbackType.LongPress); onAddHold() }, onClick = onAdd)
        .testTag("add-transaction").semantics { contentDescription = "Add payment" }
        .raised(CircleShape, c.mid, c.plus), contentAlignment = Alignment.Center) {
        LineIcon(LineIcons.PLUS, c.onPlus, Modifier.rotate(turn), 28.dp, 2.4f)
    }
}

@Composable private fun BarTab(tab: Tab, name: String, on: Boolean, due: Int, size: Float, modifier: Modifier, onPick: () -> Unit) {
    val c = Look.colors
    // The count's letters grow with the phone's up to 1.3 times, and its spot with them, so it stays whole inside the bar.
    val more = LocalDensity.current.fontScale.coerceIn(1f, 1.3f); val own = LocalDensity.current.fontScale
    Column(modifier.pressable(0.95f, role = Role.Tab, onClick = onPick).testTag("nav-" + tab.key)
        .semantics { contentDescription = if (due > 0) "$name, $due need you" else name; selected = on },
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
        Box(Modifier.size(24.dp)) {
            TabIcon(tab, on, if (on) c.ink else c.ink3, c.bar)
            if (due > 0) Box(Modifier.offset(13.dp, (-8).dp).wrapContentSize(Alignment.TopStart, unbounded = true).background(c.bar, RoundedCornerShape(13.dp)).padding(2.dp)
                .background(c.accent, RoundedCornerShape(11.dp)).height(18.dp * more).widthIn(min = 18.dp * more).padding(horizontal = 5.dp), contentAlignment = Alignment.Center) {
                Text(if (due > 99) "99+" else "$due", color = c.onAccent, style = Look.text(11f * more / own, FontWeight.SemiBold, even = true), maxLines = 1, softWrap = false,
                    modifier = Modifier.clearAndSetSemantics {})
            }
        }
        Spacer(Modifier.height(4.dp))
        Text(name, color = if (on) c.ink else c.ink3, style = Look.text(size, if (on) FontWeight.SemiBold else FontWeight.Medium), maxLines = 1, softWrap = false, modifier = Modifier.wrapContentWidth(unbounded = true).clearAndSetSemantics {})
    }
}

/** Keeps the phone's own clock and signs readable over an open sheet: light in dark, dark in light; [over] another sheet or an open
 * page the strip is dimmed twice, so light there too. */
@Composable internal fun ClockInk(over: Boolean) {
    val view = LocalView.current; val dark = ZTheme.dark || over
    SideEffect {
        generateSequence(view.parent) { it.parent }.filterIsInstance<DialogWindowProvider>().firstOrNull()?.window?.let { w ->
            WindowCompat.getInsetsController(w, view).run { isAppearanceLightStatusBars = !dark; isAppearanceLightNavigationBars = !ZTheme.dark } }
    }
}

/** Slides the sheet round this down, then does what it is given. Outside a sheet it just does it. */
internal val LocalSheetAway = staticCompositionLocalOf<(() -> Unit) -> Unit> { { it() } }

/** For a choice in a sheet: the sheet slides down, is closed, and then the choice happens. */
@Composable internal fun sheetGo(onDismiss: () -> Unit): (() -> Unit) -> Unit { val away = LocalSheetAway.current; return { f -> away { onDismiss(); f() } } }

/** A sheet from the bottom, with a title, an optional line under it and a round close button. Say [over] when it opens over another sheet or an open page. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable internal fun LookSheet(title: String, sub: String? = null, closeButton: Boolean = true, over: Boolean = false, onDismiss: () -> Unit, content: @Composable ColumnScope.() -> Unit) {
    val c = Look.colors
    val state = rememberModalBottomSheetState(skipPartiallyExpanded = true); val scope = rememberCoroutineScope(); var leaving by remember { mutableStateOf(false) }
    val away: (() -> Unit) -> Unit = { then -> if (!leaving) { leaving = true; scope.launch { state.hide(); then(); leaving = false } } }
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = state, containerColor = c.sheet, contentColor = c.ink,
        tonalElevation = 0.dp, scrimColor = SheetScrim, shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp), contentWindowInsets = { WindowInsets(0) },
        dragHandle = { ClockInk(over); Box(Modifier.height(24.dp), contentAlignment = Alignment.Center) { Box(Modifier.size(40.dp, 4.dp).background(c.line, CircleShape)) } }) {
        Column(Modifier.fillMaxWidth().belowClock().imePadding().verticalScroll(rememberScrollState()).navigationBarsPadding().padding(start = 16.dp, end = 16.dp, bottom = 24.dp)) {
            Row(Modifier.fillMaxWidth().padding(bottom = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(evenAmounts(title), color = c.ink, style = Look.text(21f, FontWeight.SemiBold, Look.fonts.title), modifier = Modifier.semantics { heading() })
                    if (sub != null) Text(sub, color = c.ink2, style = Look.text(13f), modifier = Modifier.padding(top = 4.dp))
                }
                if (closeButton) { Spacer(Modifier.width(12.dp)); RoundButton(LineIcons.CLOSE, "Close", fill = c.key) { away(onDismiss) } }
            }
            CompositionLocalProvider(LocalSheetAway provides away) { content() }
        }
    }
}

/** A full-width button: solid ink for the main one, words alone for the other. */
@Composable internal fun WideButton(text: String, solid: Boolean, modifier: Modifier = Modifier, enabled: Boolean = true, color: Color = Look.colors.ink, onClick: () -> Unit) {
    val c = Look.colors
    Box(modifier.fillMaxWidth().heightIn(min = 48.dp).pressable(enabled = enabled, onClick = onClick).alpha(if (enabled) 1f else 0.4f)
        .clip(RoundedCornerShape(24.dp)).background(if (solid) c.ink else Color.Transparent), contentAlignment = Alignment.Center) {
        Text(text, color = if (solid) c.page else color, style = Look.text(16f, FontWeight.SemiBold))
    }
}

/** A row that opens something, with a thin line under it. */
@Composable internal fun SheetRow(icon: String?, text: String, detail: String? = null, warn: Boolean = false, onClick: () -> Unit) {
    val c = Look.colors
    Column(Modifier.fillMaxWidth().pressable(0.985f, onClick = onClick)) {
        Row(Modifier.fillMaxWidth().heightIn(min = 55.dp).padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            if (icon != null) { LineIcon(icon, c.ink); Spacer(Modifier.width(12.dp)) }
            val low = detail != null && veryLarge()   // the detail then stands under the words, so neither is squeezed
            Column(Modifier.weight(1f)) {
                Text(text, color = c.ink, style = Look.text(15f, FontWeight.Medium))
                if (low) Text(evenAmounts(detail!!), color = if (warn) c.warn else c.ink3, style = Look.text(13f, if (warn) FontWeight.Medium else FontWeight.Normal))
            }
            if (detail != null && !low) Text(evenAmounts(detail), color = if (warn) c.warn else c.ink3, style = Look.text(13f, if (warn) FontWeight.Medium else FontWeight.Normal), modifier = Modifier.padding(horizontal = 12.dp))
            LineIcon(LineIcons.RIGHT, c.ink3, size = 16.dp)
        }
        Box(Modifier.fillMaxWidth().height(1.dp).background(c.line))
    }
}

/** True where the phone's letters are so large that hardly 200 of the mock's 360 fit across: things that stand side by side go under each other. */
@Composable internal fun veryLarge(): Boolean = LocalConfiguration.current.let { it.screenWidthDp / it.fontScale < 200f }
