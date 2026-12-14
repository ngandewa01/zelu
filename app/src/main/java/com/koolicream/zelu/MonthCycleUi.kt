package com.koolicream.zelu

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties

private val WEEKDAY = listOf("Sun", "Mon", "Tue", "Wed", "Thu", "Fri", "Sat")

// "Fri 27 Nov"
private fun dayLabel(d: String): String = WEEKDAY[Dates.parse(d).get(java.util.Calendar.DAY_OF_WEEK) - 1] + " " + dayMonth(d)

// Fixed date or a working day: two tabs in one rounded track, each with a short example so the choice is plain.
@Composable private fun Tabs(fixed: Boolean, onPick: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(ZColor.Card).padding(4.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        listOf(Triple(true, "Fixed date", "like the 1st or 25th"), Triple(false, "Working day", "like last working day")).forEach { (value, label, hint) ->
            val on = fixed == value
            Column(Modifier.weight(1f).clip(RoundedCornerShape(12.dp)).background(if (on) ZColor.Line else ZColor.Card)
                .clickable { onPick(value) }.padding(vertical = 8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Text(label, color = if (on) ZColor.Ink else ZColor.Muted, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                Text(hint, color = if (on) ZColor.InkSoft else ZColor.Muted, fontSize = 12.sp)
            }
        }
    }
}

// A sideways wheel: the highlight box stays in the middle and the labels scroll under it. Whatever sits in the box is
// chosen, with a small tick as each one passes. Tapping a label scrolls it into the box.
@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable private fun Wheel(labels: List<String>, selected: Int, itemWidth: androidx.compose.ui.unit.Dp, onSelect: (Int) -> Unit) {
    val state = androidx.compose.foundation.lazy.rememberLazyListState(initialFirstVisibleItemIndex = selected.coerceIn(0, labels.size - 1))
    val view = androidx.compose.ui.platform.LocalView.current
    val gap = 8.dp
    val stridePx = with(androidx.compose.ui.platform.LocalDensity.current) { (itemWidth + gap).toPx() }
    // True while the wheel moves itself to a picked label, so the labels it passes are not chosen on the way.
    var auto by remember { mutableStateOf(false) }
    val centred by androidx.compose.runtime.remember(labels.size) { androidx.compose.runtime.derivedStateOf {
        (state.firstVisibleItemIndex + if (state.firstVisibleItemScrollOffset > stridePx / 2) 1 else 0).coerceIn(0, labels.size - 1)
    } }
    androidx.compose.runtime.LaunchedEffect(centred) {
        if (!auto && centred != selected) { view.performHapticFeedback(android.view.HapticFeedbackConstants.CLOCK_TICK); onSelect(centred) }
    }
    androidx.compose.runtime.LaunchedEffect(selected) {
        if (selected != centred && !state.isScrollInProgress) { auto = true; try { state.animateScrollToItem(selected) } finally { auto = false } }
    }
    androidx.compose.foundation.layout.BoxWithConstraints(Modifier.fillMaxWidth().height(56.dp), contentAlignment = Alignment.Center) {
        val side = (maxWidth - itemWidth) / 2
        Box(Modifier.width(itemWidth).height(56.dp).clip(RoundedCornerShape(16.dp)).background(ZColor.Ink))
        androidx.compose.foundation.lazy.LazyRow(state = state, modifier = Modifier.fillMaxWidth(),
            contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = side),
            horizontalArrangement = Arrangement.spacedBy(gap),
            flingBehavior = androidx.compose.foundation.gestures.snapping.rememberSnapFlingBehavior(state)) {
            items(labels.size) { i ->
                val on = i == centred
                Box(Modifier.width(itemWidth).height(56.dp).clip(RoundedCornerShape(16.dp))
                    .clickable { if (i != selected) onSelect(i) }, contentAlignment = Alignment.Center) {
                    Text(labels[i], color = if (on) ZColor.Paper else ZColor.Muted, fontWeight = FontWeight.Bold,
                        fontSize = if (labels[i].length > 3) 16.sp else 22.sp, maxLines = 1)
                }
            }
        }
    }
}

// Working-day steps on the wheel: 1st to 8th of the new month, then 5th last to Last of the month.
private val WORK_STEPS: List<Pair<Boolean, Int>> = (1..8).map { false to it } + (5 downTo 1).map { true to it }
private fun workLabel(fromEnd: Boolean, n: Int) = if (fromEnd) (if (n == 1) "Last" else MonthCycle.ord(n) + " last") else MonthCycle.ord(n)

@Composable private fun QuickPick(label: String, on: Boolean, modifier: Modifier, onClick: () -> Unit) {
    Box(modifier.height(48.dp).clip(RoundedCornerShape(24.dp)).border(if (on) 2.dp else 1.dp, if (on) ZColor.Ink else ZColor.Line, RoundedCornerShape(24.dp))
        .clickable { onClick() }, contentAlignment = Alignment.Center) {
        Text(label, color = ZColor.Ink, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
    }
}

// The question: a fixed date (the 1st is the calendar month) or a working day. [rows] are the person's payments, used to
// suggest the rule from past salary messages; on first launch there are none yet, so no suggestion shows.
@Composable internal fun MonthCycleChooser(draft: MonthCycle.Rule, rows: List<Row>, onChange: (MonthCycle.Rule) -> Unit) {
    val suggestion = remember(rows) { MonthCycle.suggest(rows) }
    val salary = remember(rows) { MonthCycle.salaryDates(rows) }
    val fixed = !draft.payday || draft.fixed
    val day = if (draft.payday) draft.day else 1
    fun setDay(d: Int) = onChange(draft.copy(payday = d != 1, fixed = true, day = d))
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(16.dp)) {
        // What the salary messages say, and the rule that fits them.
        if (salary.size >= 2) {
            Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(ZColor.Card).padding(16.dp)) {
                Text("From your messages, salary arrived on " + salary.joinToString(", ") { dayLabel(it) } + ".",
                    color = ZColor.Ink, fontSize = 13.sp)
                if (suggestion != null) {
                    MutedText("That fits: " + MonthCycle.describe(suggestion).removePrefix("Payday, ") + ".", 13)
                    if (suggestion != draft) Text("Use this", color = ZColor.Accent, fontSize = 14.sp, fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(top = 4.dp).clip(RoundedCornerShape(8.dp)).clickable { onChange(suggestion) }
                            .padding(vertical = 4.dp))
                } else MutedText("These dates don't follow one rule. Pick the closest below.", 13)
            }
        }
        Tabs(fixed) { f ->
            if (f) setDay(if (draft.payday && draft.fixed) draft.day else 1)
            else onChange(draft.copy(payday = true, fixed = false))
        }
        if (fixed) {
            Wheel((1..31).map { "$it" }, day - 1, 56.dp) { setDay(it + 1) }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                QuickPick("1st", day == 1, Modifier.weight(1f)) { setDay(1) }
                QuickPick("25th", day == 25, Modifier.weight(1f)) { setDay(25) }
                QuickPick("Last day", day == 31, Modifier.weight(1f)) { setDay(31) }
            }
        } else {
            val at = WORK_STEPS.indexOf(draft.fromEnd to draft.n).let { if (it < 0) WORK_STEPS.size - 1 else it }
            Wheel(WORK_STEPS.map { (e, n) -> workLabel(e, n) }, at, 96.dp) { i ->
                val (e, n) = WORK_STEPS[i]; onChange(draft.copy(fromEnd = e, n = n))
            }
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text("Saturday is a working day", color = ZColor.Ink, fontSize = 15.sp, modifier = Modifier.weight(1f))
                androidx.compose.material3.Switch(checked = draft.sat, onCheckedChange = { onChange(draft.copy(sat = it)) },
                    colors = androidx.compose.material3.SwitchDefaults.colors(checkedTrackColor = ZColor.Accent,
                        checkedThumbColor = ZColor.AccentInk, uncheckedTrackColor = ZColor.Tile, uncheckedThumbColor = ZColor.Muted,
                        uncheckedBorderColor = ZColor.Line))
            }
        }
    }
}

// Where this month starts and ends under [r], a bar of its days with today marked, and when the next one starts.
@Composable internal fun MonthCyclePreview(r: MonthCycle.Rule) {
    val today = Dates.today()
    val month = MonthCycle.monthOfFor(r, today)
    val (from, to) = MonthCycle.rangeFor(r, month)
    val len = Dates.daysBetween(from, to) + 1
    val at = Dates.daysBetween(from, today) + 1
    val next = Dates.shiftDays(to, 1)
    val left = Dates.daysBetween(today, next)
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(ZColor.Card).padding(16.dp)) {
        Row(Modifier.fillMaxWidth()) {
            Column(Modifier.weight(1f)) {
                MutedText("This month starts", 13)
                Text(dayMonth(from), color = ZColor.Ink, fontSize = 24.sp, fontWeight = FontWeight.ExtraBold)
            }
            Column(horizontalAlignment = Alignment.End) {
                MutedText("and runs to", 13)
                Text(dayMonth(to), color = ZColor.Ink, fontSize = 24.sp, fontWeight = FontWeight.ExtraBold)
            }
        }
        Spacer(Modifier.height(24.dp))
        Row(Modifier.fillMaxWidth().height(28.dp), horizontalArrangement = Arrangement.spacedBy(3.dp), verticalAlignment = Alignment.Bottom) {
            (1..len).forEach { d ->
                Box(Modifier.weight(1f).height(if (d == at) 28.dp else 16.dp).clip(RoundedCornerShape(4.dp))
                    .background(when { d < at -> ZColor.Ink; d == at -> ZColor.Accent; else -> ZColor.Line }))
            }
        }
        Spacer(Modifier.height(8.dp))
        MutedText("Today is day $at of $len. Next month starts " + (if (r.payday && !r.fixed) dayLabel(next) else dayMonth(next)) +
            ", in $left " + (if (left == 1) "day" else "days") + ".", 14)
    }
}

// Menu > Settings > Month: the same question as on first launch, over the current screen.
@Composable internal fun MonthCycleSheet(rows: List<Row>, onClose: () -> Unit, onSaved: () -> Unit) {
    val context = LocalContext.current
    var draft by remember { mutableStateOf(MonthCycle.rule) }
    Dialog(onDismissRequest = onClose, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 24.dp).clip(RoundedCornerShape(22.dp))
            .background(ZColor.Paper).verticalScroll(rememberScrollState()).padding(18.dp)) {
            Text("When does your month begin?", color = ZColor.Ink, fontSize = 24.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(8.dp))
            MutedText("Pick the day you're paid. Every total runs from it. No fixed salary day? The 1st works.", 15)
            Spacer(Modifier.height(16.dp))
            MonthCycleChooser(draft, rows) { draft = it }
            Spacer(Modifier.height(14.dp))
            MonthCyclePreview(draft)
            Spacer(Modifier.height(16.dp))
            Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                Cta("Save") { MonthCycle.save(context, draft); onSaved() }
            }
            Text("Cancel", color = ZColor.Muted, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth().padding(top = 6.dp).clip(RoundedCornerShape(10.dp)).clickable { onClose() }
                    .padding(vertical = 10.dp))
        }
    }
}

// First launch: the same question as a step. Calendar month is already picked, so Continue alone keeps today's behaviour.
@Composable internal fun MonthAsk(onNext: () -> Unit) {
    val context = LocalContext.current
    var draft by remember { mutableStateOf(MonthCycle.rule) }
    Text("When does your month begin?", color = ZColor.Ink, fontSize = 27.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
    Text("Pick the day you're paid. Every total runs from it. No fixed salary day? The 1st works.",
        color = ZColor.Muted, fontSize = 15.sp, textAlign = TextAlign.Center)
    MonthCycleChooser(draft, emptyList()) { draft = it }
    MonthCyclePreview(draft)
    Cta(stringResource(R.string.continue_label)) {
        MonthCycle.save(context, draft)
        onNext()
    }
}
