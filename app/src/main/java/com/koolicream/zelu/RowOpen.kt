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
        Column(Modifier.fillMaxWidth().padding(top = 8.dp, bottom = 16.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Column(Modifier.fillMaxWidth().clip(zRound(12.dp)).clickable { RowOpen.id = null }.padding(top = 8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                MerchantTile(t.counterparty ?: t.category, t.category, 48.dp, kind = t.kind)
                Spacer(Modifier.height(8.dp))
                Text(rowTitle(t), color = ZColor.Ink, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, maxLines = 2, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center)
            }
            Spacer(Modifier.height(4.dp))
            MutedText(prettyDate(t.date) + (TxnTime.label(t).let { if (it.isNotEmpty()) " · $it" else "" }), 13)
            Text((if (moneyIn) "+" else "") + money(SplitMarks.wholeOf(t)?.let { it / 100.0 } ?: t.amount), fontFamily = ZStyle.num,
                color = if (t.kind == Kind.IGNORE) ZColor.Muted else if (moneyIn) ZColor.Income else ZColor.Ink, fontSize = 34.sp, fontWeight = FontWeight.SemiBold,
                textDecoration = if (t.kind == Kind.IGNORE) androidx.compose.ui.text.style.TextDecoration.LineThrough else null)
            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Chip2((if (t.category == "Unknown") stringResource(R.string.categorise_pill) else t.category) + " ▾", ZColor.Ink) { onDetails(t) }
                if (s != null && payee != null && visits >= 1) Chip2((if (visits == 1) stringResource(R.string.one_visit) else stringResource(R.string.n_visits, visits)) + " ›", ZColor.Accent) {
                    RowOpen.id = null
                    if (t.kind == Kind.INCOME) s.open(Page.Income(payee)) else if (t.kind == Kind.EXPENSE) s.open(Page.Payee(payee))
                    else s.drill = niceName(payee) to s.rows.filter { it.counterparty == payee && it.direction == t.direction }
                }
            }
            Spacer(Modifier.height(8.dp))
            if (t.account.isNotBlank()) Fact(stringResource(if (moneyIn) R.string.into_label else R.string.paid_from_label), t.account)
            if (s != null) Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(stringResource(R.string.counted_in_totals), color = ZColor.Muted, fontSize = 13.sp, modifier = Modifier.weight(1f))
                androidx.compose.material3.Switch(checked = t.kind != Kind.IGNORE, onCheckedChange = { s.setCounted(t, it) }, modifier = Modifier.scale(0.8f),
                    colors = androidx.compose.material3.SwitchDefaults.colors(checkedTrackColor = ZColor.Accent, checkedThumbColor = ZColor.Paper,
                        uncheckedTrackColor = ZColor.Tile, uncheckedThumbColor = ZColor.Muted, uncheckedBorderColor = ZColor.Line))
            }
            if (s != null) {
                if (writing) Column(Modifier.fillMaxWidth()) {
                    androidx.compose.material3.OutlinedTextField(draft, { draft = it }, Modifier.fillMaxWidth(), placeholder = { Text(stringResource(R.string.note_hint)) })
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                        Text(stringResource(R.string.save), color = ZColor.Accent, fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.clip(zRound(12.dp)).clickable { s.setNote(t.id.substringBefore('#'), draft.trim()); writing = false }.padding(12.dp))
                    }
                } else if (!note.isNullOrBlank()) Text("📝 $note", color = ZColor.Ink,
                    fontSize = 13.sp, modifier = Modifier.fillMaxWidth().clip(zRound(12.dp)).clickable { writing = true }.padding(vertical = 12.dp))
            }
            if (showMsg) Text(t.raw.ifBlank { "—" }, color = ZColor.InkSoft, fontSize = 13.sp,
                modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp).clip(zRound(12.dp)).background(ZColor.Tile).padding(12.dp))
            Spacer(Modifier.height(8.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                if (s != null && t.kind == Kind.EXPENSE && !t.id.contains('#'))
                    RoundAction(androidx.compose.material.icons.Icons.AutoMirrored.Rounded.CallSplit, stringResource(R.string.split)) { s.splitChoice = t }
                RoundAction(androidx.compose.material.icons.Icons.Rounded.Celebration, Events.of(t) ?: stringResource(R.string.event_word)) { eventPicking = true }
                if (s != null) RoundAction(androidx.compose.material.icons.Icons.Rounded.EditNote, stringResource(R.string.note_word)) { writing = true }
                if (t.raw.isNotBlank()) RoundAction(androidx.compose.material.icons.Icons.Rounded.Sms, stringResource(R.string.message_label)) { showMsg = !showMsg }
            }
            if (eventPicking && s != null) EventChooser(stringResource(R.string.add_to_event), Events.of(t), onDismiss = { eventPicking = false }) {
                eventPicking = false; s.setEvent(listOf(t.id.substringBefore('#')), it) }
            Text(stringResource(R.string.all_details) + " ›", color = ZColor.Accent, fontSize = 13.sp, fontWeight = FontWeight.SemiBold,
                modifier = Modifier.padding(top = 8.dp).clip(zRound(12.dp)).clickable { onDetails(t) }.padding(12.dp))
        }
    }
}

// A fact you can change (category, visits): soft tint. An action (Message, Split, Event): outlined, one step quieter.
@Composable private fun Chip2(text: String, color: androidx.compose.ui.graphics.Color, action: Boolean = false, onClick: () -> Unit) {
    Text(text, color = color, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center,
        modifier = Modifier.zPress().heightIn(min = 40.dp).clip(zRound(20.dp))
            .then(if (action) Modifier.border(1.dp, ZColor.Line, zRound(20.dp)) else Modifier.background(ZColor.Tile))
            .clickable { onClick() }.padding(horizontal = 16.dp, vertical = 10.dp))
}

@Composable private fun Fact(label: String, value: String) {
    Row(Modifier.fillMaxWidth().padding(vertical = 8.dp)) {
        Text(label, color = ZColor.Muted, fontSize = 13.sp, modifier = Modifier.weight(1f))
        Text(value, color = ZColor.Ink, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}
