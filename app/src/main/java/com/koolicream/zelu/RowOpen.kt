package com.koolicream.zelu

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.material.icons.automirrored.rounded.CallSplit
import androidx.compose.material.icons.rounded.Celebration
import androidx.compose.material.icons.rounded.EditNote
import androidx.compose.material.icons.rounded.Sms
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** Which payment is open in place in a list (one at a time), and the app state its buttons act on. */
internal object RowOpen {
    var id by mutableStateOf<String?>(null)
    var app: AppState? = null
    fun toggle(t: Row) { id = if (id == t.id) null else t.id }
}

// A payment opened right in its list: who, when and how much large, then category and visits, the account, the
// "Counted in totals" switch, a note, and Message / Split / Event. "All details" opens the full Payment page.
@Composable internal fun RowOpenPanel(t: Row, onDetails: (Row) -> Unit) {
    AnimatedVisibility(RowOpen.id == t.id, enter = expandVertically(tween(280, easing = ZEaseOut)) + fadeIn(tween(200)),
        exit = shrinkVertically(tween(220, easing = ZEaseOut)) + fadeOut(tween(120))) {
        val s = RowOpen.app
        // The category pill opens the category list right here, like the visits pill opens its page.
        var sorting by remember(t.id) { mutableStateOf(false) }
        if (sorting && s != null) QuickCategoryDialog(t, { payee, id, kind, cat -> s.decide(id, kind, cat, payee, true) },
            { cb -> s.newCatCallback = cb }) { sorting = false }
        val moneyIn = t.kind == Kind.INCOME || t.kind == Kind.REFUND || t.kind == Kind.BORROWED
        var showMsg by remember(t.id) { mutableStateOf(false) }
        var eventPicking by remember(t.id) { mutableStateOf(false) }
        var writing by remember(t.id) { mutableStateOf(false) }
        val note = Notes.of(t)
        var draft by remember(t.id, note) { mutableStateOf(note ?: "") }
        val payee = t.counterparty?.takeIf { it.isNotBlank() }
        val visits = if (s == null || payee == null) 0 else s.rows.count { it.counterparty == payee && it.kind == t.kind }
        // Back closes the note being typed first, then the opened payment: one step each.
        androidx.activity.compose.BackHandler { if (writing) writing = false else RowOpen.id = null }
        // An opened payment is a raised card on the page (light from above, ink-tinted); in dark mode the lighter card does it.
        Column(Modifier.fillMaxWidth().padding(vertical = 8.dp)
            .shadow(if (ZTheme.dark) 1.dp else 6.dp, zRound(20.dp), ambientColor = SHADOW_INK, spotColor = SHADOW_INK)
            .clip(zRound(20.dp)).background(ZColor.Card).padding(16.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Column(Modifier.fillMaxWidth().clip(zRound(12.dp)).clickable { RowOpen.id = null }.padding(top = 8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                MerchantTile(t.counterparty ?: t.category, t.category, 56.dp, kind = t.kind)
                Spacer(Modifier.height(8.dp))
                Text(rowTitle(t), color = ZColor.Ink, fontSize = 16.sp, fontWeight = FontWeight.SemiBold, maxLines = 2, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center)
            }
            val a = SplitMarks.wholeOf(t)?.let { it / 100.0 } ?: t.amount
            val ink = if (t.kind == Kind.IGNORE) ZColor.Muted else if (moneyIn) ZColor.Income else ZColor.Ink
            Text(androidx.compose.ui.text.buildAnnotatedString {
                append((if (moneyIn) "+" else "") + money(kotlin.math.floor(kotlin.math.abs(a))))
                // Paise only when there are some: ₹25, but ₹349.50.
                val paise = (Math.round(kotlin.math.abs(a) * 100) % 100).toInt()
                if (paise != 0) withStyle(androidx.compose.ui.text.SpanStyle(color = ZColor.Muted, fontWeight = FontWeight.Medium)) {
                    append(String.format(java.util.Locale.US, ".%02d", paise))
                }
            }, fontFamily = ZStyle.num, color = ink, fontSize = 34.sp, fontWeight = FontWeight.SemiBold,
                textDecoration = if (t.kind == Kind.IGNORE) androidx.compose.ui.text.style.TextDecoration.LineThrough else null)
            Spacer(Modifier.height(12.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Chip2((if (t.category == "Unknown") stringResource(R.string.categorise_pill) else t.category) + " ▾", ZColor.Ink) { if (s != null) sorting = true else onDetails(t) }
                if (s != null && payee != null && visits >= 1) Chip2((if (visits == 1) stringResource(R.string.one_visit) else stringResource(R.string.n_visits, visits)) + " ›", ZColor.Accent) {
                    RowOpen.id = null
                    // From a list shown in a window (All payments), close it first, or the page opens behind it.
                    if (t.kind == Kind.INCOME || t.kind == Kind.EXPENSE) s.drill = null
                    if (t.kind == Kind.INCOME) s.open(Page.Income(payee)) else if (t.kind == Kind.EXPENSE) s.open(Page.Payee(payee))
                    else s.drill = niceName(payee) to s.rows.filter { it.counterparty == payee && it.direction == t.direction }
                }
            }
            Spacer(Modifier.height(16.dp))
            // What can be done to it: one row of compact pills. Message pops the bank's text out of its pill.
            var shutAt by remember { mutableStateOf(0L) }
            Box(Modifier.fillMaxWidth()) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (s != null && t.kind == Kind.EXPENSE && !t.id.contains('#'))
                        Pill(androidx.compose.material.icons.Icons.AutoMirrored.Rounded.CallSplit, stringResource(R.string.split), Modifier.weight(1f)) { s.splitChoice = t }
                    Pill(androidx.compose.material.icons.Icons.Rounded.Celebration, Events.of(t) ?: stringResource(R.string.event_word), Modifier.weight(1f)) { eventPicking = true }
                    if (s != null) Pill(androidx.compose.material.icons.Icons.Rounded.EditNote, stringResource(R.string.note_word), Modifier.weight(1f)) { writing = true }
                    if (t.raw.isNotBlank()) Pill(androidx.compose.material.icons.Icons.Rounded.Sms, stringResource(R.string.message_label), Modifier.weight(1f), on = showMsg) {
                        if (System.currentTimeMillis() - shutAt > 300) showMsg = !showMsg
                    }
                }
                if (showMsg) BankMessagePop(t) { showMsg = false; shutAt = System.currentTimeMillis() }
            }
            if (s != null) {
                if (writing) Column(Modifier.fillMaxWidth().padding(top = 16.dp)) {
                    androidx.compose.material3.OutlinedTextField(draft, { draft = it }, Modifier.fillMaxWidth(), placeholder = { Text(stringResource(R.string.note_hint)) })
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                        Text(stringResource(R.string.save), color = ZColor.Accent, fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.clip(zRound(12.dp)).clickable { s.setNote(t.id.substringBefore('#'), draft.trim()); writing = false }.padding(12.dp))
                    }
                } else if (!note.isNullOrBlank()) Text(note, color = ZColor.Ink, fontSize = 14.sp,
                    modifier = Modifier.padding(top = 16.dp).fillMaxWidth().clip(zRound(12.dp)).background(ZColor.Tile).clickable { writing = true }.padding(12.dp))
            }
            Spacer(Modifier.height(8.dp))
            if (t.account.isNotBlank()) Fact(stringResource(if (moneyIn) R.string.into_label else R.string.paid_from_label), t.account)
            Fact(stringResource(R.string.date_label), prettyDate(t.date) + (TxnTime.label(t).let { if (it.isNotEmpty()) ", $it" else "" }))
            if (s != null) Column(Modifier.fillMaxWidth()) {
                Box(Modifier.fillMaxWidth().height(1.dp).background(ZColor.Line))
                Row(Modifier.fillMaxWidth().heightIn(min = 48.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(stringResource(R.string.counted_in_totals), color = ZColor.Muted, fontSize = 14.sp, modifier = Modifier.weight(1f))
                    androidx.compose.material3.Switch(checked = t.kind != Kind.IGNORE, onCheckedChange = { s.setCounted(t, it) }, modifier = Modifier.scale(0.8f),
                        colors = androidx.compose.material3.SwitchDefaults.colors(checkedTrackColor = ZColor.Accent, checkedThumbColor = ZColor.Paper,
                            uncheckedTrackColor = ZColor.Tile, uncheckedThumbColor = ZColor.Muted, uncheckedBorderColor = ZColor.Line))
                }
            }
            if (eventPicking && s != null) EventChooser(stringResource(R.string.add_to_event), Events.of(t), onDismiss = { eventPicking = false }) {
                eventPicking = false; s.setEvent(listOf(t.id.substringBefore('#')), it) }
            Text(stringResource(R.string.all_details) + " ›", color = ZColor.Accent, fontSize = 14.sp, fontWeight = FontWeight.SemiBold,
                modifier = Modifier.clip(zRound(12.dp)).clickable { onDetails(t) }.padding(horizontal = 12.dp, vertical = 8.dp))
        }
    }
}

private val SHADOW_INK = androidx.compose.ui.graphics.Color(0xFF18123C)

// An action in the opened card: icon and word in a soft pill, 48dp tall; dark while what it opened is showing.
@Composable private fun Pill(icon: androidx.compose.ui.graphics.vector.ImageVector, label: String, modifier: Modifier, on: Boolean = false, onClick: () -> Unit) {
    // Icon above the word, so the word gets the whole width and fits even with large phone text.
    Column(modifier.heightIn(min = 56.dp).clip(zRound(12.dp)).background(if (on) ZColor.Ink else ZColor.Tile).zPress().clickable { onClick() }
        .padding(horizontal = 4.dp, vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
        androidx.compose.material3.Icon(icon, null, tint = if (on) ZColor.Card else ZColor.Accent, modifier = Modifier.size(20.dp))
        Spacer(Modifier.height(4.dp))
        FitText(label, if (on) ZColor.Card else ZColor.Ink, 12f, FontWeight.SemiBold)
    }
}

private val SMS_AMT = Regex("""(?i)(?:rs\.?|inr|₹)\s*:?\s*([\d,]+(?:\.\d{1,2})?)""")

/**
 * The bank's message, popped out of the Message button just below it: sender and time on one quiet line, then the
 * text exactly as sent, with the figure Zelu read marked. Tap outside or Back closes it; the text can be selected.
 */
@Composable internal fun BankMessagePop(t: Row, onDismiss: () -> Unit) {
    val gap = with(androidx.compose.ui.platform.LocalDensity.current) { 8.dp.roundToPx() }
    val place = remember(gap) {
        object : androidx.compose.ui.window.PopupPositionProvider {
            override fun calculatePosition(anchorBounds: androidx.compose.ui.unit.IntRect, windowSize: androidx.compose.ui.unit.IntSize,
                                           layoutDirection: androidx.compose.ui.unit.LayoutDirection, popupContentSize: androidx.compose.ui.unit.IntSize) =
                androidx.compose.ui.unit.IntOffset(0, (anchorBounds.bottom + gap).coerceAtMost(windowSize.height - popupContentSize.height).coerceAtLeast(0))
        }
    }
    val shown = remember { androidx.compose.animation.core.MutableTransitionState(false) }.apply { targetState = true }
    val clip = androidx.compose.ui.platform.LocalClipboardManager.current
    val ms = SplitMarks.wholeOf(t)?.let { it / 100.0 } ?: t.amount
    val text = remember(t.raw, ms) {
        androidx.compose.ui.text.buildAnnotatedString {
            append(t.raw)
            SMS_AMT.findAll(t.raw).firstOrNull { kotlin.math.abs((it.groupValues[1].replace(",", "").toDoubleOrNull() ?: -1.0) - ms) < 0.005 }?.let { m ->
                val g = m.groups[1]!!.range
                addStyle(androidx.compose.ui.text.SpanStyle(color = ZColor.Accent, fontWeight = FontWeight.SemiBold), g.first, g.last + 1)
            }
        }
    }
    androidx.compose.ui.window.Popup(popupPositionProvider = place, onDismissRequest = onDismiss,
        properties = androidx.compose.ui.window.PopupProperties(focusable = true)) {
        AnimatedVisibility(shown, enter = fadeIn(tween(160)) + androidx.compose.animation.scaleIn(tween(200, easing = ZEaseOut), initialScale = 0.95f,
            transformOrigin = androidx.compose.ui.graphics.TransformOrigin(0.85f, 0f)), exit = fadeOut(tween(120))) {
            Column(Modifier.fillMaxWidth().padding(horizontal = 24.dp)
                .shadow(if (ZTheme.dark) 2.dp else 12.dp, zRound(16.dp), ambientColor = SHADOW_INK, spotColor = SHADOW_INK)
                .clip(zRound(16.dp)).background(ZColor.Card).border(1.dp, ZColor.Line, zRound(16.dp)).padding(16.dp)) {
                Text(androidx.compose.ui.text.buildAnnotatedString {
                    withStyle(androidx.compose.ui.text.SpanStyle(color = ZColor.Ink, fontWeight = FontWeight.SemiBold)) { append(Parser.senderCore(t.source)) }
                    append(" · " + prettyDate(t.date) + (TxnTime.label(t).let { if (it.isNotEmpty()) ", $it" else "" }))
                }, color = ZColor.Muted, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Spacer(Modifier.height(8.dp))
                androidx.compose.foundation.text.selection.SelectionContainer {
                    Text(text, color = ZColor.Ink, fontSize = 15.sp, lineHeight = 23.sp)
                }
                Text(stringResource(R.string.copy_text), color = ZColor.Muted, fontSize = 13.sp, fontWeight = FontWeight.Medium,
                    modifier = Modifier.align(Alignment.End).clip(zRound(8.dp)).clickable { clip.setText(androidx.compose.ui.text.AnnotatedString(t.raw)); onDismiss() }
                        .padding(horizontal = 8.dp, vertical = 12.dp))
            }
        }
    }
}

// A fact you can change (category, visits): soft tint. An action (Message, Split, Event): outlined, one step quieter.
@Composable private fun Chip2(text: String, color: androidx.compose.ui.graphics.Color, action: Boolean = false, onClick: () -> Unit) {
    Text(text, color = color, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center,
        modifier = Modifier.zPress().heightIn(min = 32.dp).clip(zRound(16.dp))
            .then(if (action) Modifier.border(1.dp, ZColor.Line, zRound(16.dp)) else Modifier.background(ZColor.Tile))
            .clickable { onClick() }.padding(horizontal = 12.dp, vertical = 6.dp))
}

@Composable private fun Fact(label: String, value: String) {
    Box(Modifier.fillMaxWidth().height(1.dp).background(ZColor.Line))
    Row(Modifier.fillMaxWidth().heightIn(min = 48.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(label, color = ZColor.Muted, fontSize = 14.sp, modifier = Modifier.weight(1f))
        Text(value, color = ZColor.Ink, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}
