package com.koolicream.zelu

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.DialogWindowProvider
import androidx.core.view.WindowCompat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

// Add a bill: pick one, then its amount on the keypad and one sentence, "Every month on the 29th, from Your bank". Edit is the same second step.

/** A bill being added, or [editing] one. Without a [name] the sheet starts with the bills to pick from. */
internal data class BillDraft(val name: String = "", val icon: String = "Bills", val typed: String = "", val every: String = "month", val day: Int? = null, val from: String? = null,
                              val picked: Boolean = false, val custom: Boolean = false, val editing: BillFace? = null) {
    companion object {
        fun of(p: BillPick) = BillDraft(p.name, p.icon, picked = true)
        fun edit(f: BillFace, s: AppState): BillDraft {
            val b = f.bill; val item = if (b.source == "plan") s.fixedPlan.firstOrNull { b.id.startsWith("plan-" + it.id.ifBlank { it.payee } + "-") } else null
            val every = when {
                item != null -> if (item.every <= 1) "month" else if (item.every == 12) "year" else "${item.every} months"
                b.raw.endsWith("every week") -> "week"; b.raw.endsWith("every year") -> "year"
                b.recurring || b.source == "repeat" || b.source == "loan" || b.source == "mandate" -> "month"
                else -> "once"
            }
            return BillDraft(f.name, billIcon(b), Math.round(b.amount).toString(), every, if (every == "week") weekDay(b.dueDate) else b.dueDate.substring(8, 10).toInt(), f.from, picked = true, editing = f)
        }
    }
}

/** Your own bank accounts, the most used first, then cash: what the sentence's last word goes through. */
private fun payAccounts(s: AppState): List<String> {
    val types = s.registry.mapValues { it.value.second }; val used = s.rows.filter { it.kind == Kind.EXPENSE }.groupingBy { it.account }.eachCount()
    val banks = (s.balances.keys + used.keys).filter { k -> k.isNotBlank() && k != "manual" && !k.equals("cash", true) && AccountBook.guessType(k) == "savings" && types[k].let { it.isNullOrBlank() || it == "savings" || it == "debit" } }
        .sortedByDescending { used[it] ?: 0 }.distinctBy { payAccountName(it) }
    return banks.ifEmpty { listOf(SOME_BANK) } + CASH
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable internal fun AddBillSheet(s: AppState, book: BillBook?, start: BillDraft, onDismiss: () -> Unit) {
    val c = Look.colors; val today = Dates.today(); val accounts = remember { payAccounts(s).let { l -> if (start.from != null && start.from !in l) listOf(start.from) + l else l } }
    var d by remember { mutableStateOf(start.copy(day = start.day ?: today.substring(8, 10).toInt(), from = start.from ?: accounts.first())) }
    // At most 94% of the screen, so the clock stays free above it.
    val most = with(LocalDensity.current) { LocalView.current.rootView.height.toDp() } * 0.94f
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true), containerColor = c.sheet, contentColor = c.ink, tonalElevation = 0.dp, scrimColor = SheetScrim,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp), contentWindowInsets = { WindowInsets(0) },
        dragHandle = { ClockOverSheet(); Box(Modifier.height(24.dp), contentAlignment = Alignment.Center) { Box(Modifier.size(40.dp, 4.dp).background(c.line, CircleShape)) } }) {
        // Back from the keypad goes to the list first, while nothing is typed.
        androidx.activity.compose.BackHandler(d.picked && d.editing == null && d.typed.isEmpty()) { d = d.copy(picked = false, custom = false) }
        // The sheet stands on the keyboard: it gives up as much height, so its top stays where it was, under the clock.
        val keys = with(LocalDensity.current) { WindowInsets.ime.getBottom(this).toDp() }
        Column(Modifier.fillMaxWidth().heightIn(max = (most - 24.dp - keys).coerceAtLeast(120.dp)).verticalScroll(rememberScrollState()).navigationBarsPadding().imePadding().padding(start = 16.dp, end = 16.dp, bottom = 24.dp).testTag("bill-sheet")) {
            if (!d.picked) PickStep(onDismiss) { d = it.copy(day = d.day, from = d.from, every = d.every) }
            else AmountStep(d, today, accounts, onBack = { if (d.editing != null) onDismiss() else d = d.copy(picked = false, custom = false) }, onChange = { d = it }) { saveBill(s, d, today, book); onDismiss() }
        }
    }
}

/** Keeps the phone's clock and signs readable over this sheet: light in dark, dark in light, as [LookSheet] does for the others. */
@Composable private fun ClockOverSheet() {
    val view = LocalView.current; val dark = ZTheme.dark
    SideEffect { generateSequence(view.parent) { it.parent }.filterIsInstance<DialogWindowProvider>().firstOrNull()?.window?.let { w ->
        WindowCompat.getInsetsController(w, view).run { isAppearanceLightStatusBars = !dark; isAppearanceLightNavigationBars = !dark } } }
}

@Composable private fun ColumnScope.PickStep(onDismiss: () -> Unit, onPick: (BillDraft) -> Unit) {
    val c = Look.colors; var q by remember { mutableStateOf("") }; val word = q.trim()
    Row(Modifier.fillMaxWidth().padding(bottom = 16.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
        Text("Add a bill", color = c.ink, style = Look.text(21f, FontWeight.SemiBold, Look.fonts.title), modifier = Modifier.weight(1f).semantics { heading() })
        RoundButton(LineIcons.CLOSE, "Close", fill = c.key, onClick = onDismiss)
    }
    LookField(null, q, Modifier.padding(top = 4.dp, bottom = 16.dp), hint = "Rent, gym, phone") { q = it.take(40) }
    val groups = BILL_PICKS.map { (g, l) -> g to l.filter { it.name.contains(word, ignoreCase = true) } }.filter { it.second.isNotEmpty() }
    groups.forEach { (g, l) ->
        Text(g, color = c.ink2, style = Look.text(14f, FontWeight.SemiBold), modifier = Modifier.padding(top = 16.dp, bottom = 4.dp).semantics { heading() })
        PickGrid(l, onSheet = true) { onPick(BillDraft.of(it)) }
    }
    if (groups.isEmpty()) Text("No bill called “$word”", color = c.ink2, style = Look.text(14f), modifier = Modifier.padding(vertical = 12.dp))
    FullButton(if (word.isEmpty()) "Add your own" else "Add “$word”", Fill.TINT, Modifier.padding(top = 24.dp), icon = LineIcons.PLUS) { onPick(BillDraft(word.replaceFirstChar { it.uppercase() }, picked = true, custom = true)) }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable private fun ColumnScope.AmountStep(d: BillDraft, today: String, accounts: List<String>, onBack: () -> Unit, onChange: (BillDraft) -> Unit, onSave: () -> Unit) {
    val c = Look.colors; var daysOpen by remember { mutableStateOf(false) }; val day = d.day ?: 1; val edit = d.editing != null
    Row(Modifier.fillMaxWidth().padding(bottom = 16.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
        RoundButton(LineIcons.LEFT, "Back", fill = c.key, onClick = onBack)
        Text((if (edit) "Edit " else "") + d.name.ifBlank { "New bill" }, color = c.ink, style = Look.text(21f, FontWeight.SemiBold, Look.fonts.title), maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f).semantics { heading() })
        IconTile(billLine(d.icon))
    }
    if (d.custom) LookField(null, d.name, Modifier.padding(top = 4.dp, bottom = 16.dp), hint = "Name") { onChange(d.copy(name = it.take(40))) }
    val sum = d.typed.toDoubleOrNull() ?: 0.0
    Box(Modifier.fillMaxWidth().padding(vertical = 8.dp), contentAlignment = Alignment.Center) {
        FitText(money(sum), if (sum > 0) c.ink else c.ink3, 56.sp, style = Look.text(56f, FontWeight.SemiBold, Look.fonts.figure, line = 1.1.em, spacing = (-0.02f).em), modifier = Modifier.testTag("bill-amount"))
    }
    // The sentence: each word on a pill changes with a tap.
    FlowRow(Modifier.fillMaxWidth().padding(top = 4.dp, bottom = 12.dp), Arrangement.spacedBy(5.dp, Alignment.CenterHorizontally), Arrangement.spacedBy(4.dp)) {
        @Composable fun Say(t: String, close: Boolean = false) = Box(Modifier.height(40.dp).layout { m, box -> val p = m.measure(box); val x = if (close) 5.dp.roundToPx() else 0; layout(p.width - x, p.height) { p.place(-x, 0) } }, contentAlignment = Alignment.Center) { Text(t, color = c.ink2, style = Look.text(17f)) }
        @Composable fun Pill(t: String, tag: String, onTap: () -> Unit) = Box(Modifier.pressable(0.95f, onClick = onTap).testTag(tag).raised(RoundedCornerShape(20.dp), c.low, c.key).height(40.dp).padding(horizontal = 12.dp), contentAlignment = Alignment.Center) {
            Text(t, color = c.ink, style = Look.text(17f, FontWeight.SemiBold), maxLines = 1, softWrap = false) }
        val can = when { d.editing == null || d.editing.bill.source == "manual" -> BILL_REPEATS; d.editing.bill.source == "plan" -> BILL_REPEATS.filter { it.first == "month" || it.first == "year" }; else -> BILL_REPEATS.filter { it.first != "week" } }
        Pill(can.firstOrNull { it.first == d.every }?.second ?: "Every ${d.every}", "bill-every") {
            val next = can[(can.indexOfFirst { it.first == d.every } + 1) % can.size].first; daysOpen = false
            onChange(d.copy(every = next, day = if (next == "week") weekDay(today) else if (d.every == "week") today.substring(8, 10).toInt() else day))
        }
        if (d.every == "week") { Say("on"); Pill(homeDay(nextDue(day, true, today)).substringBefore(' '), "bill-day") { onChange(d.copy(day = day % 7 + 1)) } }
        else { Say("on the"); Pill("$day" + ordinal(day), "bill-day") { daysOpen = !daysOpen } }
        Say(", from", close = true)
        Pill(d.from?.let(::payAccountName) ?: SOME_BANK, "bill-from") { onChange(d.copy(from = accounts[(accounts.indexOf(d.from) + 1) % accounts.size])) }
    }
    if (daysOpen && d.every != "week") Column(Modifier.padding(bottom = 12.dp).billRiseIn(0, !noMotion(), ms = 240), Arrangement.spacedBy(4.dp)) {
        (1..31).chunked(7).forEach { week -> Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(4.dp)) {
            week.forEach { n -> val on = n == day
                Box(Modifier.weight(1f).height(44.dp).pressable { daysOpen = false; onChange(d.copy(day = n)) }.semantics { selected = on }.clip(RoundedCornerShape(12.dp)).background(if (on) c.ink else c.key), contentAlignment = Alignment.Center) {
                    Text("$n", color = if (on) c.page else c.ink, style = Look.text(15f, FontWeight.SemiBold, even = true)) } }
            repeat(7 - week.size) { Spacer(Modifier.weight(1f)) }
        } }
    }
    Column(Modifier.padding(bottom = 16.dp), Arrangement.spacedBy(8.dp)) {
        listOf("1", "2", "3", "4", "5", "6", "7", "8", "9", "00", "0", "<").chunked(3).forEach { three -> Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(8.dp)) {
            three.forEach { k -> Box(Modifier.weight(1f).height(52.dp).pressable(0.95f) { onChange(d.copy(typed = typedAmount(d.typed, k))) }.semantics { contentDescription = if (k == "<") "Delete" else k }
                .clip(RoundedCornerShape(16.dp)).background(if (k == "<") c.chip else c.key), contentAlignment = Alignment.Center) {
                if (k == "<") LineIcon(LineIcons.BACKSPACE, c.ink) else Text(k, color = c.ink, style = Look.text(23f, FontWeight.Medium), modifier = Modifier.clearAndSetSemantics { }) } }
        } }
    }
    FullButton(if (edit) "Save" else "Add " + d.name.ifBlank { "bill" }, Fill.INK, enabled = sum > 0, onClick = onSave)
}

private fun saveBill(s: AppState, d: BillDraft, today: String, book: BillBook?) {
    val ctx = s.context; val sum = d.typed.toDoubleOrNull() ?: return; val day = d.day ?: 1; val name = d.name.trim().ifBlank { "New bill" }
    val f = d.editing
    if (f == null) {
        val due = nextDue(day, d.every == "week", today)
        s.scope.launch {
            val key = withContext(Dispatchers.IO) { Storage.addManualReminder(ctx, name, sum, due, d.every != "once", d.every) }
            BillNotes.setFrom(ctx, key, d.from); s.rereadBills()
            // One first due next month is on that month's list, so there is nothing to scroll to yet.
            if (MonthCycle.monthOf(due) == Dates.todayMonth()) BillsUi.goTo = key
            BillsUi.say("$name added, first due " + homeDay(due)) { s.scope.launch { withContext(Dispatchers.IO) { Storage.removeManualReminder(ctx, key) }; BillNotes.setFrom(ctx, key, null); s.rereadBills() } }
        }
        return
    }
    val b = f.bill; val month = b.dueDate.take(7); val old = BillDraft.edit(f, s)
    val due = if (d.every == "week") nextDue(day, true, today) else month + "-" + day.coerceIn(1, Dates.daysInMonth(month)).toString().padStart(2, '0')
    if (d.from != f.from) BillNotes.setFrom(ctx, f.key, d.from)
    s.scope.launch {
        when (b.source) {
            "manual" -> withContext(Dispatchers.IO) { Storage.updateManualReminder(ctx, b.id, sum, due, d.every, month) }
            "plan" -> s.fixedPlan.firstOrNull { b.id.startsWith("plan-" + it.id.ifBlank { it.payee } + "-") }?.let { i ->
                s.saveFixedItem(i.copy(amount = sum, day = day, every = when (d.every) { "month" -> 1; "year" -> 12; else -> i.every }, months = when (d.every) { "month" -> emptySet(); "year" -> i.months.ifEmpty { setOf(month.takeLast(2).toInt()) }; else -> i.months })) }
            else -> {
                val every = d.every.takeIf { it != old.every }
                // One Zelu works out itself keeps the change from this month on; one from a message is just that one bill.
                if (b.source == "repeat" || b.source == "mandate" || b.source == "loan") BillNotes.setEdit(ctx, f.key, BillEdit(sum, day, every, month))
                else BillNotes.setEdit(ctx, b.id.substringBefore('@'), BillEdit(sum, day, every))
            }
        }
        s.rereadBills()
        BillsUi.goTo = f.key; BillsUi.say("$name saved")
    }
}
