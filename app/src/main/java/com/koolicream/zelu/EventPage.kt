package com.koolicream.zelu

import androidx.compose.material.icons.rounded.Edit
import androidx.compose.ui.window.Dialog
import androidx.compose.material.icons.rounded.Celebration
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.ui.res.stringResource

// Events (a wedding, a trip): their page and the block that lists them.

/** One event (a wedding): what it cost, against its budget, by category, and every payment in it. */
@Composable internal fun EventPage(name: String, history: List<Row>, budget: Double, onSetBudget: (Double) -> Unit,
    onBack: () -> Unit, onRowClick: (Row) -> Unit, onRename: (String) -> Unit = {}, onDelete: () -> Unit = {}) {
    OfferForPicking(history)
    // Money out counts; a refund back into the event takes it down.
    val spent = history.filter { it.kind != Kind.IGNORE }.sumOf { if (it.direction == Dir.DEBIT) it.amount else -it.amount }.coerceAtLeast(0.0)
    val byCat = remember(history) { history.filter { it.direction == Dir.DEBIT && it.kind != Kind.IGNORE }
        .groupBy { it.category.ifBlank { "Unknown" } }
        .mapValues { (_, v) -> v.sumOf { it.amount } }.entries.sortedByDescending { it.value } }
    val list = remember(history) { SplitMarks.forDisplay(history).newestFirst() }
    val span = remember(history) { history.map { it.date }.let { ds -> monthName(ds.min().take(7)).let { a -> monthName(ds.max().take(7)).let { b -> if (a == b) a else "$a – $b" } } } }
    var settingBudget by remember { mutableStateOf(false) }
    var renaming by remember { mutableStateOf(false) }
    var deleting by remember { mutableStateOf(false) }
    Box(Modifier.fillMaxSize().background(ZColor.Paper)) {
        LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(start = 18.dp, end = 18.dp, top = 46.dp, bottom = if (Picking.active) 150.dp else 40.dp)) {
            item {
                PageBar(name, span + " · " + stringResource(R.string.n_payments_short, history.size), onBack) {
                    Text(if (budget > 0) stringResource(R.string.budget_amount, money(budget)) else stringResource(R.string.set_budget_action),
                        color = ZColor.Accent, fontSize = 13.sp, fontWeight = FontWeight.Bold, maxLines = 1,
                        modifier = Modifier.clip(RoundedCornerShape(20.dp)).border(1.5.dp, ZColor.Accent, RoundedCornerShape(20.dp))
                            .clickable { settingBudget = true }.padding(horizontal = 13.dp, vertical = 7.dp))
                }
                Spacer(Modifier.height(14.dp))
                Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(22.dp)).background(ZColor.Card).padding(16.dp)) {
                    // The whole name (the bar above may cut it), and the pencil to change it.
                    Row(Modifier.clip(RoundedCornerShape(10.dp)).clickable { renaming = true }.padding(vertical = 2.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text(name, color = ZColor.Ink, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f, fill = false))
                        Spacer(Modifier.width(6.dp))
                        androidx.compose.material3.Icon(androidx.compose.material.icons.Icons.Rounded.Edit, stringResource(R.string.rename_word),
                            tint = ZColor.Accent, modifier = Modifier.size(16.dp))
                    }
                    Spacer(Modifier.height(4.dp))
                    Text(money(spent), color = ZColor.Ink, fontSize = 30.sp, fontWeight = FontWeight.Bold)
                    if (budget > 0) {
                        MutedText(if (spent <= budget) stringResource(R.string.event_budget_left, money(budget), money(budget - spent))
                            else stringResource(R.string.event_budget_over, money(budget), money(spent - budget)), 13)
                        Spacer(Modifier.height(10.dp))
                        Box(Modifier.fillMaxWidth().height(8.dp).clip(RoundedCornerShape(4.dp)).background(ZColor.Tile)) {
                            Box(Modifier.fillMaxWidth((spent / budget).toFloat().coerceIn(0f, 1f)).height(8.dp).clip(RoundedCornerShape(4.dp))
                                .background(if (spent <= budget) ZColor.Accent else ZColor.Warn))
                        }
                    }
                }
                if (byCat.isNotEmpty()) {
                    Spacer(Modifier.height(12.dp))
                    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(22.dp)).background(ZColor.Card).padding(16.dp)) {
                        Eyebrow(stringResource(R.string.by_category))
                        Spacer(Modifier.height(8.dp))
                        Row(Modifier.fillMaxWidth().height(12.dp).clip(RoundedCornerShape(6.dp))) {
                            byCat.forEach { (c, v) -> Box(Modifier.weight(v.toFloat().coerceAtLeast(0.01f)).height(12.dp).background(catColor(c))) }
                        }
                        Spacer(Modifier.height(8.dp))
                        byCat.forEach { (c, v) ->
                            Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                                Box(Modifier.size(10.dp).clip(RoundedCornerShape(3.dp)).background(catColor(c)))
                                Spacer(Modifier.width(8.dp))
                                Text(if (c in CustomCats.names) customLabel(c) else c, color = ZColor.Ink, fontSize = 13.sp, modifier = Modifier.weight(1f))
                                Text(money(v), color = ZColor.Ink, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
                Spacer(Modifier.height(14.dp))
                Eyebrow(stringResource(R.string.payments_label))
                Spacer(Modifier.height(4.dp))
            }
            items(list, key = { it.id }) { r -> TxnRow(r, false, onRowClick) }
            item {
                Spacer(Modifier.height(18.dp))
                Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).border(1.5.dp, ZColor.Line, RoundedCornerShape(16.dp))
                    .clickable { deleting = true }.padding(14.dp), contentAlignment = Alignment.Center) {
                    Text(stringResource(R.string.delete_event), color = ZColor.Warn, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                }
            }
        }
    }
    if (settingBudget) BudgetBox(budget) { settingBudget = false; if (it != null) onSetBudget(it) }
    if (renaming) TextForAll(stringResource(R.string.rename_event), stringResource(R.string.new_event_hint), emptyList(),
        onDismiss = { renaming = false }, initial = name) { renaming = false; onRename(it) }
    if (deleting) androidx.compose.material3.AlertDialog(onDismissRequest = { deleting = false },
        title = { Text(stringResource(R.string.delete_event_q, name)) },
        text = { Text(stringResource(R.string.delete_event_sub)) },
        confirmButton = { androidx.compose.material3.TextButton(onClick = { deleting = false; onDelete() }) { Text(stringResource(R.string.delete_word), color = ZColor.Warn) } },
        dismissButton = { androidx.compose.material3.TextButton(onClick = { deleting = false }) { Text(stringResource(R.string.cancel)) } })
}

/** Your events on Spend, each with what it cost: one tap opens it. Nothing shows until you make one. */
@Composable internal fun EventsBlock(rows: List<Row>, shown: List<Row>, onOpen: (String) -> Unit) {
    // Only events with a payment in the period you chose (this month, a year, all time); each shows its whole cost.
    val inPeriod = remember(shown, Events.byId) { shown.mapNotNull { Events.of(it) }.toSet() }
    val byEvent = remember(rows, Events.byId, inPeriod) { rows.mapNotNull { r -> Events.of(r)?.takeIf { it in inPeriod }?.let { it to r } }.groupBy({ it.first }, { it.second }) }
    if (byEvent.isEmpty()) return
    Spacer(Modifier.height(18.dp))
    Eyebrow(stringResource(R.string.events_title))
    Spacer(Modifier.height(6.dp))
    byEvent.entries.sortedByDescending { e -> e.value.maxOf { it.date } }.forEach { (name, rs) ->
        val spent = rs.filter { it.kind != Kind.IGNORE }.sumOf { if (it.direction == Dir.DEBIT) it.amount else -it.amount }.coerceAtLeast(0.0)
        Row(Modifier.fillMaxWidth().padding(vertical = 4.dp).clip(RoundedCornerShape(16.dp)).background(ZColor.Card).clickable { onOpen(name) }
            .padding(horizontal = 14.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(34.dp).clip(androidx.compose.foundation.shape.CircleShape).background(ZColor.Tile), contentAlignment = Alignment.Center) {
                androidx.compose.material3.Icon(androidx.compose.material.icons.Icons.Rounded.Celebration, null, tint = ZColor.Accent, modifier = Modifier.size(18.dp))
            }
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f)) {
                Text(name, color = ZColor.Ink, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, maxLines = 2, overflow = TextOverflow.Ellipsis)
                MutedText(stringResource(R.string.n_payments_short, rs.size), 12)
            }
            Text(money(spent), color = ZColor.Ink, fontSize = 15.sp, fontWeight = FontWeight.Bold)
        }
    }
}

/** Type a budget in rupees; empty or 0 removes it. */
@Composable private fun BudgetBox(current: Double, onDone: (Double?) -> Unit) {
    var draft by remember { mutableStateOf(if (current > 0) current.toLong().toString() else "") }
    androidx.compose.ui.window.Dialog(onDismissRequest = { onDone(null) }) {
        Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(ZColor.Card).padding(18.dp)) {
            androidx.compose.foundation.text.BasicTextField(
                value = draft, onValueChange = { v -> draft = v.filter { it.isDigit() }.take(9) },
                textStyle = androidx.compose.ui.text.TextStyle(color = ZColor.Ink, fontSize = 18.sp),
                keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(keyboardType = androidx.compose.ui.text.input.KeyboardType.Number),
                cursorBrush = androidx.compose.ui.graphics.SolidColor(ZColor.Ink),
                modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(ZColor.Tile).padding(14.dp),
                decorationBox = { inner -> if (draft.isEmpty()) Text(stringResource(R.string.event_budget_hint), color = ZColor.Muted, fontSize = 18.sp); inner() },
            )
            Row(Modifier.fillMaxWidth().padding(top = 10.dp), horizontalArrangement = Arrangement.End, verticalAlignment = Alignment.CenterVertically) {
                Text(stringResource(R.string.cancel), color = ZColor.Muted, fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.clip(RoundedCornerShape(10.dp)).clickable { onDone(null) }.padding(10.dp))
                Spacer(Modifier.width(6.dp))
                Box(Modifier.clip(RoundedCornerShape(16.dp)).background(ZColor.Ink).clickable { onDone(draft.toDoubleOrNull() ?: 0.0) }
                    .padding(horizontal = 18.dp, vertical = 8.dp)) { Text(stringResource(R.string.save), color = ZColor.Paper, fontWeight = FontWeight.SemiBold) }
            }
        }
    }
}
