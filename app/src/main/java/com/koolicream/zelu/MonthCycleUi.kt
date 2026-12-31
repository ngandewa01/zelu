package com.koolicream.zelu

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.navigationBarsPadding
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
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.asComposeRenderEffect
import androidx.compose.ui.graphics.graphicsLayer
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
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.foundation.selection.selectable
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.foundation.layout.heightIn

private val WEEKDAY = listOf("Sun", "Mon", "Tue", "Wed", "Thu", "Fri", "Sat")

// "Fri 27 Nov"
private fun dayLabel(d: String): String = WEEKDAY[Dates.parse(d).get(java.util.Calendar.DAY_OF_WEEK) - 1] + " " + dayMonth(d)

// Fixed date or a working day: two tabs in one rounded track, each with a short example so the choice is plain.
@Composable private fun Tabs(fixed: Boolean, onPick: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth().zCard(zRound(20.dp)).padding(4.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        listOf(Triple(true, "Fixed date", "like the 1st or 25th"), Triple(false, "Working day", "like last working day")).forEach { (value, label, hint) ->
            val on = fixed == value
            Column(Modifier.weight(1f).clip(zRound(12.dp)).background(if (on) ZColor.Line else ZColor.Card)
                .clickable { onPick(value) }.padding(vertical = 8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Text(label, color = if (on) ZColor.Ink else ZColor.Muted, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                Text(hint, color = if (on) ZColor.InkSoft else ZColor.Muted, fontSize = 12.sp,
                    textAlign = androidx.compose.ui.text.style.TextAlign.Center, modifier = Modifier.padding(horizontal = 8.dp))
            }
        }
    }
}

// A ruler picker: the chosen value is the big number (digits roll with a light blur, all digits the same width), and a
// ruler of ticks scrolls under a fixed pointer. A flick glides and snaps to a tick; every tick passed clicks. The ruler
// fades and bends away at both edges. Tapping a tick picks it.
@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable private fun Wheel(labels: List<String>, selected: Int, caption: (Int) -> String, onSelect: (Int) -> Unit) {
    val state = androidx.compose.foundation.lazy.rememberLazyListState(initialFirstVisibleItemIndex = selected.coerceIn(0, labels.size - 1))
    val view = androidx.compose.ui.platform.LocalView.current
    val stride = 18.dp
    val stridePx = with(androidx.compose.ui.platform.LocalDensity.current) { stride.toPx() }
    var auto by remember { mutableStateOf(false) }
    val centred by remember(labels.size) { androidx.compose.runtime.derivedStateOf {
        (state.firstVisibleItemIndex + if (state.firstVisibleItemScrollOffset > stridePx / 2) 1 else 0).coerceIn(0, labels.size - 1)
    } }
    // Every tick that passes the pointer clicks, also during a fling.
    androidx.compose.runtime.LaunchedEffect(centred) {
        if (centred != selected) { pickerTick(view); if (!auto) onSelect(centred) }
    }
    androidx.compose.runtime.LaunchedEffect(selected) {
        if (selected != centred && !state.isScrollInProgress) { auto = true; try { state.animateScrollToItem(selected) } finally { auto = false } }
    }
    val shown = if (state.isScrollInProgress) centred else selected
    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
        androidx.compose.animation.AnimatedContent(shown, transitionSpec = {
            val dir = if (targetState > initialState) 1 else -1
            (androidx.compose.animation.slideInVertically(androidx.compose.animation.core.tween(220, easing = ZEaseOut)) { it * dir / 2 } + androidx.compose.animation.fadeIn(androidx.compose.animation.core.tween(220)))
                .togetherWith(androidx.compose.animation.slideOutVertically(androidx.compose.animation.core.tween(220, easing = ZEaseOut)) { -it * dir / 2 } + androidx.compose.animation.fadeOut(androidx.compose.animation.core.tween(160)))
        }, label = "big") { i ->
            val running = transition.isRunning
            Text(labels[i], color = ZColor.Ink, fontSize = if (labels[i].length > 3) 44.sp else 64.sp, fontWeight = FontWeight.SemiBold,
                style = androidx.compose.ui.text.TextStyle(fontFeatureSettings = "tnum"), maxLines = 1,
                modifier = Modifier.graphicsLayer { if (android.os.Build.VERSION.SDK_INT >= 31 && running)
                    renderEffect = android.graphics.RenderEffect.createBlurEffect(6f, 6f, android.graphics.Shader.TileMode.DECAL).asComposeRenderEffect() })
        }
        Text(caption(shown), color = ZColor.Muted, fontSize = 13.sp)
        Spacer(Modifier.height(16.dp))
        androidx.compose.foundation.layout.BoxWithConstraints(Modifier.fillMaxWidth().height(64.dp)
            .graphicsLayer { compositingStrategy = androidx.compose.ui.graphics.CompositingStrategy.Offscreen }
            .drawWithContent {
                drawContent()
                drawRect(androidx.compose.ui.graphics.Brush.horizontalGradient(0f to Color.Transparent, 0.22f to Color.Black, 0.78f to Color.Black, 1f to Color.Transparent),
                    blendMode = androidx.compose.ui.graphics.BlendMode.DstIn)
            }, contentAlignment = Alignment.BottomCenter) {
            val side = maxWidth / 2 - stride / 2
            val halfPx = with(androidx.compose.ui.platform.LocalDensity.current) { (maxWidth / 2).toPx() }
            androidx.compose.foundation.lazy.LazyRow(state = state, modifier = Modifier.fillMaxWidth().height(64.dp),
                contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = side),
                flingBehavior = androidx.compose.foundation.gestures.snapping.rememberSnapFlingBehavior(state)) {
                items(labels.size) { i ->
                    val major = i == 0 || (i + 1) % 5 == 0 || labels[i].length > 3
                    Box(Modifier.width(stride).height(64.dp)
                        .clickable(interactionSource = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }, indication = null) { if (i != selected) onSelect(i) }
                        .graphicsLayer {
                            // Bend: ticks turn away and shrink as they near the edges.
                            val info = state.layoutInfo.visibleItemsInfo.firstOrNull { it.index == i }
                            val a = if (info == null) 0f else (((info.offset + info.size / 2f) - halfPx) / halfPx).coerceIn(-1f, 1f)
                            rotationY = a * 55f; scaleY = 1f - kotlin.math.abs(a) * 0.35f; cameraDistance = 12f * density
                        }, contentAlignment = Alignment.BottomCenter) {
                        Box(Modifier.padding(bottom = 22.dp).width(2.dp).height(if (major) 26.dp else 14.dp).clip(RoundedCornerShape(1.dp))
                            .background(if (major) ZColor.Muted else ZColor.Line))
                        if (major && labels[i].length <= 3) Text(labels[i], color = ZColor.Muted, fontSize = 12.sp, maxLines = 1, softWrap = false,
                            modifier = Modifier.wrapContentWidth(unbounded = true))
                    }
                }
            }
            // The fixed pointer.
            Box(Modifier.padding(bottom = 16.dp).width(3.dp).height(38.dp).clip(RoundedCornerShape(2.dp)).background(ZColor.Accent))
        }
    }
}

// Working-day steps on the wheel: 1st to 8th of the new month, then 5th last to Last of the month.
private val WORK_STEPS: List<Pair<Boolean, Int>> = (1..8).map { false to it } + (5 downTo 1).map { true to it }
private fun workLabel(fromEnd: Boolean, n: Int) = if (fromEnd) (if (n == 1) "Last" else MonthCycle.ord(n) + " last") else MonthCycle.ord(n)

@Composable private fun QuickPick(label: String, on: Boolean, modifier: Modifier, onClick: () -> Unit) {
    Box(modifier.height(48.dp).clip(zRound(24.dp)).border(if (on) 2.dp else 1.dp, if (on) ZColor.Ink else ZColor.Line, zRound(24.dp))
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
            Column(Modifier.fillMaxWidth().zCard(zRound(20.dp)).padding(16.dp)) {
                Text("From your messages, salary arrived on " + salary.joinToString(", ") { dayLabel(it) } + ".",
                    color = ZColor.Ink, fontSize = 13.sp)
                if (suggestion != null) {
                    MutedText("That fits: " + MonthCycle.describe(suggestion).removePrefix("Payday, ") + ".", 13)
                    if (suggestion != draft) Text("Use this", color = ZColor.Accent, fontSize = 14.sp, fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.padding(top = 4.dp).clip(zRound(8.dp)).clickable { onChange(suggestion) }
                            .padding(vertical = 4.dp))
                } else MutedText("These dates don't follow one rule. Pick the closest below.", 13)
            }
        }
        Tabs(fixed) { f ->
            if (f) setDay(if (draft.payday && draft.fixed) draft.day else 1)
            else onChange(draft.copy(payday = true, fixed = false))
        }
        if (fixed) {
            Wheel((1..31).map { "$it" }, day - 1, { "Starts on the " + MonthCycle.ord(it + 1) + " of every month" }) { setDay(it + 1) }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                QuickPick("1st", day == 1, Modifier.weight(1f)) { setDay(1) }
                QuickPick("25th", day == 25, Modifier.weight(1f)) { setDay(25) }
                QuickPick("Last day", day == 31, Modifier.weight(1f)) { setDay(31) }
            }
        } else {
            val at = WORK_STEPS.indexOf(draft.fromEnd to draft.n).let { if (it < 0) WORK_STEPS.size - 1 else it }
            Wheel(WORK_STEPS.map { (e, n) -> workLabel(e, n) }, at, { i -> if (WORK_STEPS[i].first) "working day before month end" else "working day of the new month" }) { i ->
                val (e, n) = WORK_STEPS[i]; onChange(draft.copy(fromEnd = e, n = n))
            }
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text("Saturday is a working day", color = ZColor.Ink, fontSize = 15.sp, modifier = Modifier.weight(1f))
                ZSwitch(draft.sat, { onChange(draft.copy(sat = it)) })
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
    Column(Modifier.fillMaxWidth().zCard(zRound(20.dp)).padding(16.dp)) {
        Row(Modifier.fillMaxWidth()) {
            Column(Modifier.weight(1f)) {
                MutedText("This month starts", 13)
                Text(dayMonth(from), color = ZColor.Ink, fontSize = 24.sp, fontWeight = FontWeight.SemiBold)
            }
            Column(horizontalAlignment = Alignment.End) {
                MutedText("and runs to", 13)
                Text(dayMonth(to), color = ZColor.Ink, fontSize = 24.sp, fontWeight = FontWeight.SemiBold)
            }
        }
        Spacer(Modifier.height(24.dp))
        Row(Modifier.fillMaxWidth().height(28.dp), horizontalArrangement = Arrangement.spacedBy(3.dp), verticalAlignment = Alignment.Bottom) {
            (1..len).forEach { d ->
                Box(Modifier.weight(1f).height(if (d == at) 28.dp else 16.dp).clip(zRound(4.dp))
                    .background(when { d < at -> ZColor.Ink; d == at -> ZColor.Accent; else -> ZColor.Line }))
            }
        }
        Spacer(Modifier.height(8.dp))
        MutedText("Today is day $at of $len. Next month starts " + (if (r.payday && !r.fixed) dayLabel(next) else dayMonth(next)) +
            ", in $left " + (if (left == 1) "day" else "days") + ".", 14)
    }
}

// Menu > Month starts on: a sheet in the menu's own style. A date, or a working day counted from either end of the month.
@Composable internal fun MonthCycleSheet(rows: List<Row>, onClose: () -> Unit, onSaved: () -> Unit) {
    val c = Look.colors; val context = LocalContext.current; val was = MonthCycle.rule
    var working by remember { mutableStateOf(was.payday && !was.fixed) }
    var day by remember { mutableIntStateOf(if (was.payday && was.fixed) was.day else 1) }
    var end by remember { mutableStateOf(if (was.payday && !was.fixed) was.fromEnd to was.n else true to 1) }
    var sat by remember { mutableStateOf(was.sat) }
    val rule = if (working) MonthCycle.Rule(payday = true, fixed = false, fromEnd = end.first, n = end.second, sat = sat) else if (day == 1) MonthCycle.Rule() else MonthCycle.Rule(payday = true, fixed = true, day = day)
    LookSheet("Month starts on", "Your plan and totals start again on this day", onDismiss = onClose) {
        val away = LocalSheetAway.current
        PaySeg(listOf("A date", "A working day"), if (working) 1 else 0, Modifier.padding(bottom = 16.dp)) { working = it == 1 }
        if (!working) Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            (1..31).chunked(7).forEach { week -> Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                week.forEach { d -> val on = d == day
                    Box(Modifier.weight(1f).height(48.dp).pressable(0.94f, role = androidx.compose.ui.semantics.Role.RadioButton) { day = d }.semantics(mergeDescendants = true) { selected = on; contentDescription = MonthCycle.ord(d) }
                        .background(if (on) c.ink else c.key, androidx.compose.foundation.shape.RoundedCornerShape(14.dp)), contentAlignment = Alignment.Center) {
                        FitText("$d", if (on) c.page else c.ink, 16.sp, fontWeight = FontWeight.SemiBold, style = Look.text(16f, FontWeight.SemiBold, even = true), minScale = 0.5f) } }
                repeat(7 - week.size) { Spacer(Modifier.weight(1f)) }
            } }
        } else {
            listOf(true to 1, true to 2, true to 3, false to 1, false to 2, false to 3).forEach { p ->
                val on = p == end; val name = (if (p.first) (if (p.second == 1) "Last" else MonthCycle.ord(p.second) + " last") else MonthCycle.ord(p.second)) + " working day"
                Row(Modifier.fillMaxWidth().heightIn(min = 52.dp).lineBottom(c.line).selectable(on, role = androidx.compose.ui.semantics.Role.RadioButton) { end = p }, verticalAlignment = Alignment.CenterVertically) {
                    Text(name, color = c.ink, style = Look.text(16f, if (on) FontWeight.SemiBold else FontWeight.Medium), modifier = Modifier.weight(1f))
                    Box(Modifier.size(24.dp), contentAlignment = Alignment.Center) { if (on) LineIcon(LineIcons.CHECK, c.ink, size = 20.dp, stroke = 2.4f) }
                }
            }
            SwitchRow(null, "Saturday is a working day", null, sat) { sat = it }
        }
        val span = remember(rule) { val (from, to) = MonthCycle.rangeFor(rule, MonthCycle.monthOfFor(rule, Dates.today())); dayMonth(from) + " to " + dayMonth(to) }
        Text(evenAmounts("This month is $span"), color = c.ink2, style = Look.text(14f), modifier = Modifier.padding(vertical = 16.dp).semantics { liveRegion = androidx.compose.ui.semantics.LiveRegionMode.Polite })
        WideButton(stringResource(R.string.save), solid = true) { away { MonthCycle.save(context, rule); onSaved() } }
    }
}

// First launch: the same question as a step. Calendar month is already picked, so Continue alone keeps today's behaviour.
@Composable internal fun MonthAsk(onNext: () -> Unit) {
    val context = LocalContext.current
    var draft by remember { mutableStateOf(MonthCycle.rule) }
    Text("When does your month begin?", color = ZColor.Ink, fontSize = 27.sp, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center)
    Text("Pick the day you're paid. Every total runs from it. No fixed salary day? The 1st works.",
        color = ZColor.Muted, fontSize = 15.sp, textAlign = TextAlign.Center)
    MonthCycleChooser(draft, emptyList()) { draft = it }
    MonthCyclePreview(draft)
    Cta(stringResource(R.string.continue_label)) {
        MonthCycle.save(context, draft)
        onNext()
    }
}
