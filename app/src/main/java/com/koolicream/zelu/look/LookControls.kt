package com.koolicream.zelu

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalAccessibilityManager
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.sp
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.layout.layout
import androidx.compose.ui.unit.Constraints

// The mock's small controls: the message bar with Undo, the confirm sheet, a switch, a chip and a text field.

/** What the message bar says. [undo] null leaves out the Undo button. [offer]: one more thing to do about it, with its words, on a line of its own. */
internal class LookMessage(val text: String, val undo: (() -> Unit)? = null) { var offer: Pair<String, () -> Unit>? = null }

/** The bar above the bottom bar that says what just happened. It leaves by itself after 3.6 seconds, or 8 with an offer to read. */
@Composable internal fun LookToast(message: LookMessage?, modifier: Modifier = Modifier, bottom: androidx.compose.ui.unit.Dp = 104.dp, onGone: () -> Unit) {
    val c = Look.colors
    var last by remember { mutableStateOf(message) }
    if (message != null) last = message
    val patience = LocalAccessibilityManager.current
    LaunchedEffect(message) { if (message != null) { val ms = if (message.offer != null) 8000L else 3600L
        delay(patience?.calculateRecommendedTimeoutMillis(ms, containsIcons = false, containsText = true, containsControls = message.undo != null || message.offer != null) ?: ms); onGone() } }
    val rise = with(LocalDensity.current) { 16.dp.roundToPx() }
    AnimatedVisibility(message != null, modifier.fillMaxWidth().navigationBarsPadding().padding(start = 16.dp, end = if (sideways()) SideBarRoom + 12.dp else 16.dp, bottom = if (sideways()) 12.dp else bottom),
        enter = slideInVertically(tween(280, easing = Look.easeOut)) { rise } + fadeIn(tween(220, easing = Look.easeOut)), exit = slideOutVertically(tween(180)) { rise } + fadeOut(tween(180))) {
        val m = last ?: return@AnimatedVisibility
        Column(Modifier.fillMaxWidth().raised(RoundedCornerShape(16.dp), c.high, c.toast).semantics { liveRegion = LiveRegionMode.Polite }) {
        Row(Modifier.fillMaxWidth().heightIn(min = 52.dp).padding(start = 16.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(m.text, color = c.onToast, style = Look.text(14f, FontWeight.Medium), maxLines = 3, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f).padding(vertical = 8.dp))
            if (m.undo != null) Box(Modifier.height(48.dp).pressable { m.undo.invoke(); onGone() }.padding(horizontal = 16.dp), contentAlignment = Alignment.Center) {
                Text("Undo", color = c.undo, style = Look.text(14f, FontWeight.SemiBold))
            }
        }
        m.offer?.let { (words, run) -> Box(Modifier.fillMaxWidth().heightIn(min = 48.dp).pressable(0.985f) { onGone(); run() }.padding(start = 16.dp, end = 16.dp, bottom = 4.dp), contentAlignment = Alignment.CenterStart) {
            Text(evenAmounts(words), color = c.undo, style = Look.text(14f, FontWeight.SemiBold))
        } }
        }
    }
}

/** Asks before something is done: the safe answer is the solid button, the act is in words under it. */
@Composable internal fun ConfirmSheet(title: String, body: String, keep: String, go: String, danger: Boolean = true, over: Boolean = false, onGo: () -> Unit, onDismiss: () -> Unit) {
    val c = Look.colors
    LookSheet(title, closeButton = false, over = over, onDismiss = onDismiss) {
        Text(body, color = c.ink2, style = Look.text(15f), modifier = Modifier.padding(bottom = 24.dp))
        val away = sheetGo(onDismiss)
        WideButton(keep, solid = true) { away { } }
        WideButton(go, solid = false, Modifier.padding(top = 8.dp), color = if (danger) c.warn else c.ink) { away(onGo) }
    }
}

/** The switch alone, 48 by 28. Put it in a row that is itself pressed (Modifier.toggleable with Role.Switch). */
@Composable internal fun LookSwitch(on: Boolean, modifier: Modifier = Modifier) {
    val c = Look.colors
    val x by animateDpAsState(if (on) 23.dp else 3.dp, tween(260, easing = Look.easeDrawer), label = "switch")
    val track by animateColorAsState(if (on) c.ink else c.chip, tween(220, easing = Look.easeOut), label = "track")
    val edge by animateColorAsState(if (on) c.ink else c.ink3, tween(220, easing = Look.easeOut), label = "edge")
    Box(modifier.size(48.dp, 28.dp).background(track, CircleShape).border(1.dp, edge, CircleShape)) {
        Box(Modifier.offset(x, 3.dp).size(22.dp).raised(CircleShape, if (on) emptyList() else c.low, if (on) c.page else c.card))
    }
}

/** A row with a switch at its end; the whole row switches it. */
@Composable internal fun SwitchRow(icon: String?, title: String, detail: String?, on: Boolean, onChange: (Boolean) -> Unit) {
    val c = Look.colors
    Row(Modifier.fillMaxWidth().heightIn(min = 56.dp).toggleable(on, role = Role.Switch, onValueChange = onChange).padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        if (icon != null) { LineIcon(icon, c.ink); Spacer(Modifier.width(12.dp)) }
        Column(Modifier.weight(1f)) {
            Text(title, color = c.ink, style = Look.text(15f, FontWeight.Medium))
            if (detail != null) Text(detail, color = c.ink2, style = Look.text(13f), modifier = Modifier.padding(top = 2.dp))
        }
        Spacer(Modifier.width(12.dp))
        LookSwitch(on)
    }
}

/** A choice among a few: 44 high in a 48 touch area; the chosen one is solid ink. */
@Composable internal fun LookChip(text: String, on: Boolean, icon: String? = null, onClick: () -> Unit) {
    val c = Look.colors
    val fill by animateColorAsState(if (on) c.ink else c.key, tween(140), label = "chip")
    val ink = if (on) c.page else c.ink
    Box(Modifier.heightIn(min = 48.dp).pressable(onClick = onClick).semantics { selected = on }, contentAlignment = Alignment.Center) {
        Row(Modifier.height(44.dp).clip(RoundedCornerShape(22.dp)).background(fill).padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
            if (icon != null) { LineIcon(icon, ink, size = 18.dp); Spacer(Modifier.width(8.dp)) }
            Text(text, color = ink, style = Look.text(14f, FontWeight.SemiBold), maxLines = 1, softWrap = false)
        }
    }
}

/** A one-line text field with its name above it, as the mock's dates; with no name it is the mock's note field: the words lighter and
 * further in, the line around it one thickness. [wrong] outlines it in the warning colour. */
@Composable internal fun LookField(label: String?, value: String, modifier: Modifier = Modifier, hint: String = "", wrong: Boolean = false,
                                   keyboard: KeyboardOptions = KeyboardOptions.Default, onChange: (String) -> Unit) {
    val c = Look.colors; val src = remember { MutableInteractionSource() }; val focused by src.collectIsFocusedAsState()
    Column(modifier) {
        if (label != null) { Text(label, color = c.ink2, style = Look.text(13f, FontWeight.Medium)); Spacer(Modifier.height(4.dp)) }
        BasicTextField(value, onChange, singleLine = true, interactionSource = src, keyboardOptions = keyboard, textStyle = Look.text(16f, if (label == null) FontWeight.Normal else FontWeight.Medium).copy(color = c.ink), cursorBrush = SolidColor(c.ink),
            modifier = Modifier.fillMaxWidth().semantics { contentDescription = label ?: hint }, decorationBox = { field ->
                Box(Modifier.fillMaxWidth().height(48.dp).clip(RoundedCornerShape(12.dp)).background(c.key)
                    .border(if (wrong || focused && label != null) 2.dp else 1.5.dp, if (wrong) c.warn else if (focused) c.ink else c.line, RoundedCornerShape(12.dp)).padding(horizontal = if (label == null) 17.5.dp else 12.dp), contentAlignment = Alignment.CenterStart) {
                    if (value.isEmpty()) Text(hint, color = c.ink3, style = Look.text(16f), maxLines = 1)
                    field()
                }
            })
    }
}

/** Words on as many lines as they need. No word is broken in two: with large letters they are drawn just as much smaller as the longest one needs. */
@Composable internal fun WholeWords(text: String, color: Color, style: TextStyle, modifier: Modifier = Modifier, align: TextAlign = TextAlign.Center) {
    var scale by remember(text, style) { mutableStateOf(1f) }; var ready by remember(text, style) { mutableStateOf(false) }
    Text(text, color = color, style = style.copy(fontSize = style.fontSize * scale), textAlign = align, modifier = modifier.drawWithContent { if (ready) drawContent() }, onTextLayout = { r ->
        val broken = r.didOverflowWidth || (0 until r.lineCount - 1).any { n -> r.getLineEnd(n).let { it in 1 until text.length && !text[it - 1].isWhitespace() && !text[it].isWhitespace() } }
        if (broken && scale > 0.5f) scale *= 0.94f else ready = true
    })
}

/** One line that is wider than its room is drawn as much smaller as it needs, in its middle. */
internal fun Modifier.shrinks(): Modifier = layout { m, limits ->
    val p = m.measure(Constraints(maxHeight = limits.maxHeight)); val k = if (p.width <= limits.maxWidth) 1f else limits.maxWidth.toFloat() / p.width
    val wide = minOf(p.width, limits.maxWidth)
    layout(wide, p.height) { p.placeWithLayer((wide - p.width) / 2, 0) { scaleX = k; scaleY = k } }
}
