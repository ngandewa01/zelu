@file:OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class, androidx.compose.foundation.layout.ExperimentalLayoutApi::class)

package com.koolicream.zelu

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathMeasure
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay

// Picking several payments at once (old Zelu's Picking, in the new look): hold a payment in Payments to start, tap others to add or
// take them away. The bottom bar gives way to a tray in its place with the count and four actions; Back or Cancel ends picking.

/** Pressing shrinks a little, as [pressable]; a long press does [onLong] with a buzz. */
internal fun Modifier.holdable(scale: Float = 0.985f, longLabel: String, onLong: () -> Unit, onClick: () -> Unit): Modifier = composed {
    val src = remember { MutableInteractionSource() }; val down by src.collectIsPressedAsState(); val haptic = LocalHapticFeedback.current
    val k by animateFloatAsState(if (down) scale else 1f, tween(140, easing = Look.easeOut), label = "hold")
    graphicsLayer { scaleX = k; scaleY = k }.combinedClickable(src, null, role = Role.Button, onLongClickLabel = longLabel,
        onLongClick = { haptic.performHapticFeedback(HapticFeedbackType.LongPress); onLong() }, onClick = onClick)
}

/** A picked payment's tile: ink, with a tick that draws itself in 220 ms. */
@Composable internal fun PickMark(tile: Dp, corner: Dp) {
    val c = Look.colors; val still = noMotion(); val k = remember { Animatable(if (still) 1f else 0f) }
    LaunchedEffect(Unit) { if (k.value < 1f) k.animateTo(1f, tween(220, easing = Look.easeOut)) }
    val tick = remember { LineIcons.path(LineIcons.CHECK) }
    Box(Modifier.size(tile).graphicsLayer { val z = 0.86f + 0.14f * k.value; scaleX = z; scaleY = z }.background(c.ink, RoundedCornerShape(corner)).clearAndSetSemantics { }, contentAlignment = Alignment.Center) {
        Canvas(Modifier.size(22.dp)) {
            scale(size.width / 24f, androidx.compose.ui.geometry.Offset.Zero) {
                val m = PathMeasure(); m.setPath(tick, false)
                drawPath(Path().also { m.getSegment(0f, m.length * k.value, it, true) }, c.page, style = Stroke(2.6f, cap = StrokeCap.Round, join = StrokeJoin.Round))
            }
        }
    }
}

// What the tray has open over it.
private enum class PickSheet { CATEGORY, RENAME, NOTE, EVENT }

/** In the bottom bar's place while payments are picked: how many and how much, Cancel, then Category, Rename, Note and Event. */
@Composable internal fun PickTray(s: AppState, modifier: Modifier = Modifier) {
    val c = Look.colors; val picked = Picking.picked.values.toList()
    // Kept while a sheet slides away after the last action, so its words don't change under it.
    val kept = remember { arrayOf(picked) }; if (picked.isNotEmpty()) kept[0] = picked; val rows = kept[0]
    var open by remember { mutableStateOf<PickSheet?>(null) }
    val out = rows.filter { it.direction == Dir.DEBIT && it.kind != Kind.TRANSFER && it.kind != Kind.LENT }
    val net = rows.sumOf { if (it.direction == Dir.DEBIT) it.paise else -it.paise }
    val many = plural(rows.size, "payment", "payments")
    fun finish() { open = null; Picking.clear() }
    Column(modifier.windowInsetsPadding(WindowInsets.navigationBars).padding(12.dp).widthIn(max = 560.dp).fillMaxWidth()
        .raised(RoundedCornerShape(32.dp), c.high, c.bar).padding(start = 20.dp, end = 8.dp, top = 4.dp, bottom = 12.dp).testTag("pick-tray").semantics { paneTitle = "Picking payments" }) {
        Row(Modifier.fillMaxWidth().height(52.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(rows.size.toString() + " picked", color = c.ink, style = Look.text(16f, FontWeight.SemiBold), maxLines = 1, modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite })
            Spacer(Modifier.width(8.dp))
            val turn = payTurn()
            Text(paid(kotlin.math.abs(net), plus = net < 0, hide = turn.hidden), color = if (net < 0) c.moneyIn else c.ink2, style = Look.text(15f, even = true), maxLines = 1, softWrap = false, overflow = TextOverflow.Clip, modifier = Modifier.weight(1f).then(turn.modifier))
            PayButton("Cancel", PayButtonLook.TEXT, Modifier.testTag("pick-cancel")) { Picking.clear() }
        }
        Row(Modifier.fillMaxWidth().padding(end = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            TrayButton("Category", true, out.isNotEmpty(), Modifier.weight(1.3f).testTag("pick-category")) { open = PickSheet.CATEGORY }
            TrayButton("Rename", false, true, Modifier.weight(1f).testTag("pick-rename")) { open = PickSheet.RENAME }
            TrayButton("Note", false, true, Modifier.weight(1f).testTag("pick-note")) { open = PickSheet.NOTE }
            TrayButton("Event", false, true, Modifier.weight(1f).testTag("pick-event")) { open = PickSheet.EVENT }
        }
    }
    when (open) {
        PickSheet.CATEGORY -> CategorySheet(out.map { it.category }.distinct().singleOrNull(), plural(out.size, "payment", "payments"), onPick = { s.pickCategory(out, it); Picking.clear() }) { open = null }
        PickSheet.RENAME -> RenameSheet(rows.map { niceName(it.counterparty ?: "") }.distinct().singleOrNull() ?: "", 1, many, hint = "A name for all " + rows.size, onSave = { to, _ -> s.pickRename(rows, to) }) { finish() }
        PickSheet.NOTE -> NoteSheet(many, rows.map { Notes.of(it) ?: "" }.distinct().singleOrNull() ?: "", onSave = { s.pickNote(rows, it); Picking.clear() }) { open = null }
        PickSheet.EVENT -> EventSheet(many, rows.map { Events.of(it) }, onPick = { s.payEvent(rows, it); Picking.clear() }) { open = null }
        null -> {}
    }
}

/** One of the tray's four: the main one in ink, the others a quiet tint. A word that has no room is drawn a little smaller. */
@Composable private fun TrayButton(text: String, main: Boolean, enabled: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val c = Look.colors
    Box(modifier.height(44.dp).pressable(0.96f, enabled = enabled, onClick = onClick).alpha(if (enabled) 1f else 0.4f).background(if (main) c.ink else if (ZTheme.dark) c.key else c.chip, RoundedCornerShape(22.dp)).padding(horizontal = 6.dp), contentAlignment = Alignment.Center) {
        Text(text, color = if (main) c.page else c.ink, style = Look.text(14f, FontWeight.SemiBold), maxLines = 1, softWrap = false, modifier = Modifier.shrinks())
    }
}

/** One note for a payment or for every picked one. Earlier short notes are one tap away. Blank takes the note away. */
@Composable internal fun NoteSheet(sub: String, start: String, onSave: (String) -> Unit, onDismiss: () -> Unit) {
    val c = Look.colors; var v by remember { mutableStateOf(TextFieldValue(start, TextRange(start.length))) }
    val here = remember { FocusRequester() }; LaunchedEffect(Unit) { delay(160); runCatching { here.requestFocus() } }
    LookSheet("Note", sub, onDismiss = onDismiss) {
        val go = sheetGo(onDismiss); val text = v.text.trim()
        fun save() { if (text.isNotEmpty() || start.isNotEmpty()) go { onSave(text) } }
        InkField(v, { if (it.text.length <= 120) v = it }, "Add a note", c.key, Modifier.focusRequester(here).testTag("note-field"), onDone = { save() })
        val chips = remember { Notes.recent() }.filter { !it.equals(text, ignoreCase = true) }
        if (chips.isNotEmpty()) FlowRow(Modifier.padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) { chips.forEach { n -> LookChip(n, false) { v = TextFieldValue(n, TextRange(n.length)) } } }
        Spacer(Modifier.height(16.dp))
        WideButton(if (text.isEmpty() && start.isNotEmpty()) "Remove note" else "Save note", solid = true, Modifier.testTag("note-save"), enabled = text.isNotEmpty() || start.isNotEmpty()) { save() }
    }
}

/**
 * Which event a payment (or every picked one) goes in: the events you have, most used first, or a new one by name. [now] are the
 * event of each payment (null: none); taking them out is the last, quiet choice. A blank name passed to [onPick] means no event.
 */
@Composable internal fun EventSheet(sub: String, now: List<String?>, onPick: (String) -> Unit, onDismiss: () -> Unit) {
    val c = Look.colors; val names = remember(Events.byId) { Events.names() }
    var v by remember { mutableStateOf(TextFieldValue("")) }
    val here = remember { FocusRequester() }
    LaunchedEffect(Unit) { if (names.isEmpty()) { delay(160); runCatching { here.requestFocus() } } }
    // [one]: the event every one of them is in, if they share one.
    val inAny = now.filterNotNull().distinct(); val one = now.distinct().singleOrNull()
    LookSheet(if (inAny.isEmpty()) "Add to an event" else "Event", sub, onDismiss = onDismiss) {
        val go = sheetGo(onDismiss); val typed = v.text.trim().replace(Regex("\\s+"), " ")
        if (names.isNotEmpty()) Column(Modifier.fillMaxWidth().padding(bottom = 24.dp)) {
            names.forEach { (name, n) -> EventLine(name, n, name == one) { go { if (name != one) onPick(name) } } }
        }
        PayLabel("New event")
        InkField(v, { if (it.text.length <= 40) v = it }, "Like Goa trip or Wedding", c.key, Modifier.focusRequester(here).testTag("event-name"), onDone = { if (typed.isNotEmpty()) go { onPick(typed) } })
        Spacer(Modifier.height(16.dp))
        WideButton("Make event", solid = true, Modifier.testTag("event-make"), enabled = typed.isNotEmpty()) { go { onPick(typed) } }
        if (inAny.isNotEmpty()) WideButton("Take out of " + (one ?: if (inAny.size == 1) inAny[0] else "their events"), solid = false, Modifier.padding(top = 8.dp).testTag("event-remove"), color = c.warn) { go { onPick("") } }
    }
}

private val TRIP_WORDS = Regex("trip|travel|tour|holiday|vacation|yatra")

@Composable private fun EventLine(name: String, count: Int, on: Boolean, onClick: () -> Unit) {
    val c = Look.colors
    Row(Modifier.fillMaxWidth().heightIn(min = 64.dp).lineBottom(c.line).pressable(0.985f, role = Role.RadioButton, onClick = onClick).semantics(mergeDescendants = true) { selected = on; contentDescription = name + ", " + plural(count, "payment", "payments") }.padding(vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
        PageTile(if (TRIP_WORDS.containsMatchIn(name.lowercase())) LineIcons.CAT_TRANSPORT else LineIcons.CALENDAR)
        Column(Modifier.weight(1f).clearAndSetSemantics { }) {
            Text(name, color = c.ink, style = Look.text(16f, FontWeight.SemiBold), maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(plural(count, "payment", "payments"), color = c.ink2, style = Look.text(14f), modifier = Modifier.padding(top = 2.dp))
        }
        if (on) LineIcon(LineIcons.CHECK, c.ink, size = 20.dp, stroke = 2.4f)
    }
}
