package com.koolicream.zelu

import androidx.compose.material.icons.rounded.Close
import androidx.compose.foundation.background
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.material.icons.rounded.Celebration
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.Popup

/**
 * Picking several payments at once: hold a payment in Payments to start, tap others to add or take them away. The tray that
 * acts on them is PickTray (payments/PayPick.kt), in the bottom bar's place.
 */
object Picking {
    val picked = mutableStateMapOf<String, Row>()
    val active: Boolean get() = picked.isNotEmpty()
    fun toggle(r: Row) { if (picked.containsKey(r.id)) picked.remove(r.id) else picked[r.id] = r }
    fun has(r: Row) = picked.containsKey(r.id)
    fun clear() = picked.clear()
    /** The payments on the page in view: what "Select all" ticks. Set by the page, cleared when it closes. */
    var shown: List<Row> = emptyList()
    /** Kept for the old lists' windows, which no screen opens now. */
    var bar: (@Composable () -> Unit)? = null
    fun selectAll() { shown.forEach { picked[it.id] = it } }
}

/** Tells Picking which payments this page shows, so "Select all" ticks exactly those. */
@Composable internal fun OfferForPicking(rows: List<Row>) {
    SideEffect { Picking.shown = rows }
    DisposableEffect(Unit) { onDispose { Picking.shown = emptyList() } }
}

/** The tick box shown in place of a payment's icon while picking. */
@Composable internal fun PickBox(on: Boolean) {
    Box(Modifier.size(40.dp), contentAlignment = Alignment.Center) {
        Box(Modifier.size(24.dp).clip(zRound(7.dp))
            .background(if (on) ZColor.Accent else ZColor.Paper)
            .border(2.dp, if (on) ZColor.Accent else ZColor.Line, zRound(7.dp)),
            contentAlignment = Alignment.Center) {
            if (on) ZGlyph("✓", color = ZColor.AccentInk, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
        }
    }
}

/**
 * "Apply to similar messages?": the payments whose message reads like the one you just changed (same bank, words and
 * place), each with a tick box, all ticked to start. Only the ticked ones change. With "new messages too" on, later
 * messages like these follow the same choice.
 */
@Composable internal fun SimilarDialog(ask: AppState.SimilarAsk, onApply: (Set<String>, Boolean) -> Unit, onDismiss: () -> Unit) {
    val ticked = remember(ask) { mutableStateMapOf<String, Boolean>().apply { ask.others.forEach { put(it.id, true) } } }
    var future by remember(ask) { mutableStateOf(true) }
    val what = ask.title ?: ask.category?.let { if (it in CustomCats.names) customLabel(it) else it } ?: ""
    Dialog(onDismissRequest = onDismiss) {
        Column(Modifier.fillMaxWidth().zCard(zRound(20.dp)).padding(18.dp)) {
            Text(stringResource(R.string.similar_title, ask.others.size), color = ZColor.Ink, fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
            Spacer(Modifier.height(4.dp))
            MutedText(stringResource(R.string.similar_sub, what), 12)
            Spacer(Modifier.height(10.dp))
            Column(Modifier.heightIn(max = 340.dp).verticalScroll(rememberScrollState())) {
                ask.others.forEach { r ->
                    val on = ticked[r.id] == true
                    Row(Modifier.fillMaxWidth().clip(zRound(12.dp)).clickable { ticked[r.id] = !on }.padding(vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically) {
                        PickBox(on)
                        Column(Modifier.weight(1f)) {
                            Text(prettyDate(r.date) + " · " + (if (r.category.isNotBlank()) r.category else ""), color = ZColor.Ink, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
                            Text(r.raw, color = ZColor.Muted, fontSize = 12.sp, maxLines = 2, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
                        }
                        Spacer(Modifier.width(8.dp))
                        Text(money(r.amount), fontFamily = ZStyle.num, color = ZColor.Ink, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                    }
                }
            }
            Spacer(Modifier.height(8.dp))
            Row(Modifier.fillMaxWidth().clip(zRound(10.dp)).clickable { future = !future }.padding(vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Box(Modifier.size(20.dp).clip(zRound(6.dp)).background(if (future) ZColor.Accent else ZColor.Paper)
                    .border(2.dp, if (future) ZColor.Accent else ZColor.Line, zRound(6.dp)), contentAlignment = Alignment.Center) {
                    if (future) ZGlyph("✓", color = ZColor.AccentInk, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                }
                Text(stringResource(R.string.similar_future), color = ZColor.Ink, fontSize = 13.sp)
            }
            Spacer(Modifier.height(10.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End, verticalAlignment = Alignment.CenterVertically) {
                Text(stringResource(R.string.only_this_one), color = ZColor.Muted, fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.clip(zRound(10.dp)).clickable { onDismiss() }.padding(12.dp))
                Spacer(Modifier.width(6.dp))
                val n = ticked.count { it.value }
                Box(Modifier.clip(zRound(24.dp)).background(ZColor.Accent).clickable { onApply(ticked.filterValues { it }.keys, future) }
                    .padding(horizontal = 18.dp, vertical = 14.dp)) {
                    Text(stringResource(R.string.apply_to_n, n), color = ZColor.AccentInk, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                }
            }
        }
    }
}

/** A small box to type one text for all picked payments, with earlier words as one-tap chips. */
@Composable internal fun TextForAll(title: String, hint: String, chips: List<String>, onDismiss: () -> Unit, initial: String = "", groupWords: Boolean = false, onSave: (String) -> Unit) {
    var draft by remember { mutableStateOf(initial) }
    Dialog(onDismissRequest = onDismiss) {
        Column(Modifier.fillMaxWidth().rvCard(24.dp).padding(16.dp)) {
            Text(title, color = ZColor.Ink, fontSize = 20.sp, fontWeight = FontWeight.SemiBold)
            Spacer(Modifier.height(10.dp))
            androidx.compose.foundation.text.BasicTextField(
                value = draft, onValueChange = { draft = it.take(200) },
                textStyle = androidx.compose.ui.text.TextStyle(color = ZColor.Ink, fontSize = 15.sp),
                cursorBrush = androidx.compose.ui.graphics.SolidColor(ZColor.Ink),
                modifier = Modifier.fillMaxWidth().clip(zRound(14.dp)).background(ZColor.Tile).padding(14.dp),
                decorationBox = { inner -> if (draft.isEmpty()) Text(hint, color = ZColor.Muted, fontSize = 15.sp); inner() },
            )
            val shown = chips.filter { !it.equals(draft, ignoreCase = true) }
            if (shown.isNotEmpty()) {
                Spacer(Modifier.height(8.dp))
                ChipScroll { shown.forEach { c -> Chip(c, false) { draft = c } } }
            }
            if (groupWords) GroupWords { draft = it }
            Row(Modifier.fillMaxWidth().padding(top = 10.dp), horizontalArrangement = Arrangement.End, verticalAlignment = Alignment.CenterVertically) {
                Text(stringResource(R.string.cancel), color = ZColor.Muted, fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.clip(zRound(10.dp)).clickable { onDismiss() }.padding(10.dp))
                Spacer(Modifier.width(6.dp))
                Box(Modifier.clip(zRound(24.dp)).background(ZColor.Accent).clickable(enabled = draft.isNotBlank()) { onSave(draft) }
                    .padding(horizontal = 18.dp, vertical = 14.dp)) { Text(stringResource(R.string.save), color = ZColor.AccentInk, fontWeight = FontWeight.SemiBold) }
            }
        }
    }
}

/** Which event payments go in: the ones you have, most used first, or a new one by name. */
@Composable internal fun EventChooser(title: String, current: String? = null, onDismiss: () -> Unit, removeLabel: String? = null, onPick: (String) -> Unit) {
    var naming by remember { mutableStateOf(false) }
    if (naming) {
        TextForAll(stringResource(R.string.new_event), stringResource(R.string.new_event_hint), emptyList(), onDismiss = { naming = false }, groupWords = true) { naming = false; onPick(it.trim()) }
        return
    }
    Dialog(onDismissRequest = onDismiss) {
        Column(Modifier.fillMaxWidth().rvCard(24.dp).padding(16.dp)) {
            Text(title, color = ZColor.Ink, fontSize = 20.sp, fontWeight = FontWeight.SemiBold)
            Spacer(Modifier.height(8.dp))
            // Picked payments already in an event: taking them out comes first, in red. A blank name means no event.
            if (removeLabel != null) {
                Row(Modifier.fillMaxWidth().heightIn(min = 52.dp).clip(zRound(12.dp)).clickable { onPick("") }.padding(horizontal = 8.dp),
                    verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(30.dp).clip(zIconShape()).background(ZColor.WarnSoft), contentAlignment = Alignment.Center) {
                        androidx.compose.material3.Icon(androidx.compose.material.icons.Icons.Rounded.Close, null, tint = ZColor.Warn, modifier = Modifier.size(17.dp))
                    }
                    Spacer(Modifier.width(10.dp))
                    Text(removeLabel, color = ZColor.Warn, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                }
                Box(Modifier.fillMaxWidth().padding(vertical = 6.dp).height(1.dp).background(ZColor.Line))
                MutedText("Move to another event", 12)
                Spacer(Modifier.height(4.dp))
            }
            Column(Modifier.heightIn(max = 300.dp).verticalScroll(rememberScrollState())) {
                Events.names().filter { removeLabel == null || it.first != current }.forEach { (name, n) ->
                    Row(Modifier.fillMaxWidth().clip(zRound(12.dp)).background(if (name == current) ZColor.Tile else ZColor.Card)
                        .clickable { onPick(name) }.heightIn(min = 56.dp).padding(horizontal = 8.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                        val tint = eventLook(name).second
                        Box(Modifier.size(40.dp).clip(zRound(12.dp)).background(tint.copy(alpha = 0.14f)), contentAlignment = Alignment.Center) {
                            DuoIcon(eventPh(name), 20.dp, tint)
                        }
                        Spacer(Modifier.width(10.dp))
                        Text(name, color = ZColor.Ink, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                        MutedText(plural(n, "payment", "payments"), 12)
                    }
                }
            }
            Spacer(Modifier.height(6.dp))
            Spacer(Modifier.height(8.dp))
            RvSecondaryButton(stringResource(R.string.new_event), DIc.Plus) { naming = true }
        }
    }
}
