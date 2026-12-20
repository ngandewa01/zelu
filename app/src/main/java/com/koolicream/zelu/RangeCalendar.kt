package com.koolicream.zelu

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties

private val MONTH_FULL = listOf("January", "February", "March", "April", "May", "June", "July", "August", "September",
    "October", "November", "December")

private fun day(y: Int, m: Int, d: Int) = "%04d-%02d-%02d".format(y, m, d)
private fun daysIn(y: Int, m: Int) = java.util.Calendar.getInstance().apply { clear(); set(y, m - 1, 1) }.getActualMaximum(java.util.Calendar.DAY_OF_MONTH)
/** Monday = 0. */
private fun firstCol(y: Int, m: Int) = (java.util.Calendar.getInstance().apply { clear(); set(y, m - 1, 1) }.get(java.util.Calendar.DAY_OF_WEEK) + 5) % 7
private fun shortDay(d: String, thisYear: String) =
    "${d.substring(8).toInt()} ${MONTH_ABBR[d.substring(5, 7).toInt() - 1]}" + if (d.take(4) != thisYear) " ${d.take(4)}" else ""
private fun daysBetween(a: String, b: String): Int {
    fun ms(s: String) = java.util.Calendar.getInstance(java.util.TimeZone.getTimeZone("UTC")).apply {
        clear(); set(s.take(4).toInt(), s.substring(5, 7).toInt() - 1, s.substring(8).toInt()) }.timeInMillis
    return ((ms(b) - ms(a)) / 86_400_000L).toInt() + 1
}

/**
 * One calendar for a date range: months scroll, newest at the bottom. Tap the first day, then the last (picking
 * backwards swaps them); "Whole month" picks a month in one tap. The button exports straight away.
 */
@Composable internal fun RangeCalendar(today: String, earliest: String, initFrom: String, initTo: String,
                                       count: (String, String) -> Int, onDismiss: () -> Unit, onExport: (String, String) -> Unit) {
    val gap = rememberBarGap()
    val thisYear = today.take(4)
    // From the oldest payment (at most 5 years back, at least 12 months) to this month.
    val months = remember(today, earliest) {
        val end = today.take(7)
        val floor = Dates.shiftMonth(end, -59)
        var start = minOf(Dates.shiftMonth(end, -11), earliest.take(7).ifEmpty { end })
        if (start < floor) start = floor
        generateSequence(start) { Dates.shiftMonth(it, 1) }.takeWhile { it <= end }.toList()
    }
    var from by remember { mutableStateOf(initFrom.takeIf { it.isNotEmpty() && initTo.isNotEmpty() }) }
    var to by remember { mutableStateOf(initTo.takeIf { from != null }) }
    val list = rememberLazyListState(initialFirstVisibleItemIndex = months.lastIndex)
    val still = noMotion()
    var shown by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { shown = true }

    fun tap(d: String) {
        val f = from
        if (f == null || to != null) { from = d; to = null }
        else if (d < f) { from = d; to = f } else to = d
    }

    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
        BackHandler { onDismiss() }
        Box(Modifier.fillMaxSize().measureBarGap(gap).clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { onDismiss() },
            contentAlignment = Alignment.BottomCenter) {
            androidx.compose.animation.AnimatedVisibility(shown,
                enter = androidx.compose.animation.slideInVertically(tween(if (still) 0 else 320, easing = ZEaseOut)) { it }) {
                val shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)
                Column(Modifier.fillMaxWidth().fillMaxHeight(0.88f).lift(shape, 3).zCard(shape)
                    .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { }
                    .padding(bottom = gap.value)) {
                    // Top: the two days picked, Clear, and what to tap next.
                    Column(Modifier.padding(start = 20.dp, end = 12.dp, top = 8.dp)) {
                        Box(Modifier.align(Alignment.CenterHorizontally).width(36.dp).height(4.dp).background(ZColor.Line, zRound(2.dp)))
                        Spacer(Modifier.height(16.dp))
                        Row(Modifier.fillMaxWidth().heightIn(min = 56.dp), verticalAlignment = Alignment.CenterVertically) {
                            EndValue("From", from?.let { shortDay(it, thisYear) }, if (from == null) "Tap a day" else "", still, Modifier.weight(1f))
                            Text("→", color = ZColor.Muted, fontSize = 18.sp, modifier = Modifier.padding(horizontal = 8.dp))
                            EndValue("To", to?.let { shortDay(it, thisYear) }, if (from != null) "Tap a day" else "—", still, Modifier.weight(1f))
                            Box(Modifier.heightIn(min = 48.dp).graphicsLayer { alpha = if (from != null) 1f else 0f }.clip(zRound(24.dp))
                                .clickable(enabled = from != null) { from = null; to = null }.padding(horizontal = 12.dp), contentAlignment = Alignment.Center) {
                                Text("Clear", color = ZColor.Accent, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                            }
                        }
                        val f = from; val t = to
                        Text(when {
                            f == null -> "Tap the first day, or \"Whole month\"."
                            t == null -> "Now tap the last day."
                            else -> daysBetween(f, t).let { n -> "$n day${if (n == 1) "" else "s"} picked" }
                        }, color = ZColor.Muted, fontSize = 13.sp, modifier = Modifier.padding(top = 4.dp, bottom = 8.dp))
                    }
                    Box(Modifier.fillMaxWidth().height(1.dp).background(ZColor.Line))
                    Row(Modifier.fillMaxWidth().padding(horizontal = 20.dp)) {
                        listOf("M", "T", "W", "T", "F", "S", "S").forEach {
                            Text(it, color = ZColor.Muted, fontSize = 12.sp, textAlign = TextAlign.Center,
                                modifier = Modifier.weight(1f).padding(vertical = 8.dp).then(Unspoken))
                        }
                    }
                    Box(Modifier.fillMaxWidth().height(1.dp).background(ZColor.Line))
                    LazyColumn(Modifier.weight(1f).fillMaxWidth(), state = list) {
                        itemsIndexed(months, key = { _, m -> m }) { _, m ->
                            MonthBlock(m, today, from, to, onWhole = {
                                val y = m.take(4).toInt(); val mo = m.substring(5).toInt()
                                from = "$m-01"; to = minOf(day(y, mo, daysIn(y, mo)), today)
                            }, onDay = ::tap)
                        }
                    }
                    Box(Modifier.fillMaxWidth().height(1.dp).background(ZColor.Line))
                    Row(Modifier.fillMaxWidth().padding(start = 12.dp, end = 20.dp, top = 12.dp, bottom = 16.dp),
                        verticalAlignment = Alignment.CenterVertically) {
                        QuietButton(androidx.compose.ui.res.stringResource(R.string.cancel)) { onDismiss() }
                        Spacer(Modifier.width(8.dp))
                        val f = from; val t = to
                        val n = if (f != null && t != null) remember(f, t) { count(f, t) } else 0
                        PrimaryButton(when {
                            t == null -> "Pick both days"
                            n == 0 -> "No payments in these days"
                            else -> "Export ${java.text.NumberFormat.getIntegerInstance(java.util.Locale("en", "IN")).format(n)} payment${if (n == 1) "" else "s"}"
                        }, enabled = f != null && t != null && n > 0, modifier = Modifier.weight(1f)) {
                            if (f != null && t != null) onExport(f, t)
                        }
                    }
                }
            }
        }
    }
}

@Composable private fun EndValue(label: String, value: String?, empty: String, still: Boolean, modifier: Modifier) {
    Column(modifier) {
        Text(label, color = ZColor.Muted, fontSize = 12.sp)
        AnimatedContent(value, transitionSpec = {
            if (still) fadeIn(tween(0)) togetherWith fadeOut(tween(0))
            else (slideInVertically(tween(260, easing = ZEaseOut)) { it / 3 } + fadeIn(tween(260))) togetherWith fadeOut(tween(120))
        }, label = "end") { v ->
            if (v != null) Text(v, color = ZColor.Ink, fontSize = 20.sp, fontWeight = FontWeight.Bold, fontFamily = ZStyle.num, maxLines = 1)
            else Text(empty, color = ZColor.Muted, fontSize = 16.sp, fontWeight = FontWeight.Medium, maxLines = 1)
        }
    }
}

@Composable private fun MonthBlock(m: String, today: String, from: String?, to: String?, onWhole: () -> Unit, onDay: (String) -> Unit) {
    val y = m.take(4).toInt(); val mo = m.substring(5).toInt()
    val n = daysIn(y, mo); val lead = firstCol(y, mo)
    val whole = from == "$m-01" && to == minOf(day(y, mo, n), today)
    Column(Modifier.fillMaxWidth().padding(start = 20.dp, end = 20.dp, top = 16.dp)) {
        Row(Modifier.fillMaxWidth().heightIn(min = 48.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("${MONTH_FULL[mo - 1]} $y", color = ZColor.Ink, fontSize = 16.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
            Box(Modifier.heightIn(min = 40.dp).zPress().clip(zRound(20.dp))
                .background(if (whole) ZColor.Accent.copy(alpha = 0.14f) else ZColor.Paper)
                .clickable { onWhole() }.padding(horizontal = 14.dp),
                contentAlignment = Alignment.Center) {
                Text("Whole month", color = if (whole) ZColor.Accent else ZColor.Ink, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
            }
        }
        val cells = List(lead) { 0 } + (1..n).toList()
        cells.chunked(7).forEach { week ->
            Row(Modifier.fillMaxWidth()) {
                week.forEach { d -> Box(Modifier.weight(1f)) { if (d > 0) DayCell(day(y, mo, d), d, today, from, to, onDay) } }
                repeat(7 - week.size) { Spacer(Modifier.weight(1f)) }
            }
        }
    }
}

@Composable private fun DayCell(key: String, d: Int, today: String, from: String?, to: String?, onDay: (String) -> Unit) {
    val future = key > today
    val isStart = key == from
    val isEnd = to != null && key == to
    val inBand = from != null && to != null && key >= from && key <= to && from != to
    val still = noMotion()
    val band by animateFloatAsState(if (inBand) 1f else 0f, if (still) tween(0) else tween(220, easing = ZEaseOut), label = "band")
    val dot by animateFloatAsState(if (isStart || isEnd) 1f else 0f,
        if (still) tween(0) else spring(dampingRatio = 0.55f, stiffness = 600f), label = "dot")
    Box(Modifier.fillMaxWidth().height(48.dp)
        .semantics { contentDescription = key + (if (isStart) ", from" else "") + (if (isEnd) ", to" else "") }
        .clickable(enabled = !future) { onDay(key) }, contentAlignment = Alignment.Center) {
        // The light band joins the two days; it stops at the middle of the first and last day.
        if (band > 0f) Row(Modifier.fillMaxWidth().height(40.dp)) {
            Spacer(Modifier.weight(1f).fillMaxHeight().then(if (!isStart) Modifier.graphicsLayer { scaleX = band; transformOrigin = androidx.compose.ui.graphics.TransformOrigin(1f, 0.5f) }.background(ZColor.Accent.copy(alpha = 0.14f)) else Modifier))
            Spacer(Modifier.weight(1f).fillMaxHeight().then(if (!isEnd) Modifier.graphicsLayer { scaleX = band; transformOrigin = androidx.compose.ui.graphics.TransformOrigin(0f, 0.5f) }.background(ZColor.Accent.copy(alpha = 0.14f)) else Modifier))
        }
        if (dot > 0.01f) Box(Modifier.size(44.dp).graphicsLayer { scaleX = dot; scaleY = dot }.clip(CircleShape).background(ZColor.Accent))
        Text(d.toString(), color = when { isStart || isEnd -> ZColor.AccentInk; future -> ZColor.Muted.copy(alpha = 0.4f); else -> ZColor.Ink },
            fontSize = 15.sp, fontWeight = if (isStart || isEnd) FontWeight.Bold else FontWeight.Normal, fontFamily = ZStyle.num, modifier = Unspoken)
        if (key == today) Box(Modifier.padding(top = 30.dp).size(4.dp).clip(CircleShape)
            .background(if (isStart || isEnd) ZColor.AccentInk else ZColor.Accent))
    }
}
