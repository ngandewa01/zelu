package com.koolicream.zelu

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch
import java.util.Calendar
import kotlin.math.roundToInt

// Revamp module: spend calendar (Week / Month / Year) with bills, built from the approved mock.
// Standalone: the page that hosts it passes data and callbacks. Not wired into any page yet.

data class CalDate(val y: Int, val m: Int, val d: Int)            // m is 0..11
data class CalPay(val name: String, val category: String, val amount: Double)
data class CalBill(val id: Long, val date: CalDate, val name: String, val category: String, val amount: Double, val paid: Boolean)

private val MONTHS = listOf("January", "February", "March", "April", "May", "June", "July", "August", "September", "October", "November", "December")
private val WEEKDAYS = listOf("Monday", "Tuesday", "Wednesday", "Thursday", "Friday", "Saturday", "Sunday")
private val Out = CubicBezierEasing(0.2f, 0f, 0f, 1f)

// Revamp palette: black #141414, gold #C8A04E and greys (name kept so the code below is unchanged).
private object Teal {
    val dark get() = ZTheme.dark
    val primary get() = if (dark) Color(0xFFEDEDED) else Color(0xFF141414)
    val on get() = if (dark) Color(0xFF141414) else Color.White
    val good get() = if (dark) Color(0xFFD6D6D6) else Color(0xFF141414)
    val text get() = if (dark) Color(0xFFCFCFCF) else Color(0xFF3A3A3A)
    val wash get() = if (dark) Color(0xFF2E2E2E) else Color(0xFFE4E4E4)
    val tint get() = if (dark) Color(0xFF242424) else Color(0xFFF0F0F0)
    val deep get() = if (dark) Color(0xFFF5F5F5) else Color(0xFF141414)
    val shadow get() = Color(0xFF141414)
    val amber get() = if (dark) Color(0xFFDDBB6E) else Color(0xFF8A6A1E)
    val amberLine get() = Color(0xFFC8A04E)
    val late get() = Color(0xFFD64545)
}

private fun daysIn(y: Int, m: Int) = Calendar.getInstance().run { clear(); set(y, m, 1); getActualMaximum(Calendar.DAY_OF_MONTH) }
private fun firstCol(y: Int, m: Int) = Calendar.getInstance().run { clear(); set(y, m, 1); (get(Calendar.DAY_OF_WEEK) + 5) % 7 }
private fun weekday(c: CalDate) = Calendar.getInstance().run { clear(); set(c.y, c.m, c.d); (get(Calendar.DAY_OF_WEEK) + 5) % 7 }
private fun shift(y: Int, m: Int, by: Int): Pair<Int, Int> { val t = y * 12 + m + by; return t / 12 to t % 12 }
private fun before(a: CalDate, b: CalDate) = (a.y * 400 + a.m * 32 + a.d) < (b.y * 400 + b.m * 32 + b.d)
private fun short(v: Double) = when { v >= 1e5 -> "₹%.1fL".format(v / 1e5); v >= 1e3 -> "₹%.1fK".format(v / 1e3); else -> money(v) }

private enum class BillState { PAID, DUE, LATE }
private fun stateOf(b: CalBill, today: CalDate) = when { b.paid -> BillState.PAID; before(b.date, today) -> BillState.LATE; else -> BillState.DUE }

private sealed class Pop { data class Day(val date: CalDate) : Pop(); object Bills : Pop() }

@Composable
fun SpendCalendarScreen(
    today: CalDate,
    spendOn: (CalDate) -> Double,
    paymentsOn: (CalDate) -> List<CalPay>,
    billsIn: (y: Int, m: Int) -> List<CalBill>,
    onMarkPaid: (CalBill) -> Unit,
    // Embedded in a page (Insights): no own scroll, tabs or header; the shared month drives it and its arrows change it.
    month: Pair<Int, Int>? = null,
    onMonth: ((Int, Int) -> Unit)? = null,
    embedded: Boolean = false,
    // No payments yet: plain days, no heat, no bills strip, today only outlined.
    blank: Boolean = false,
) {
    val still = rememberReduceMotion()
    var view by remember { mutableStateOf(1) }               // 0 week, 1 month, 2 year
    var ym by remember { mutableStateOf(month ?: (today.y to today.m)) }
    var sel by remember { mutableStateOf(today) }
    var pop by remember { mutableStateOf<Pop?>(null) }
    val origin = remember { mutableStateOf(Rect.Zero) }
    val tileRects = remember { HashMap<Int, Rect>() }
    var footRect by remember { mutableStateOf(Rect.Zero) }
    val morph = remember { Animatable(0f) }
    val scope = rememberScope()

    // Flip state: overlay page animating over the base page.
    var base by remember { mutableStateOf(ym) }
    var overlay by remember { mutableStateOf<Pair<Int, Int>?>(null) }
    var forward by remember { mutableStateOf(true) }
    val flip = remember { Animatable(0f) }
    // First-load clock in ms: card seats in, rings drop, days fade in one by one.
    val load = remember { Animatable(if (still) 2000f else 0f) }
    LaunchedEffect(Unit) { load.animateTo(2000f, tween(2000, easing = androidx.compose.animation.core.LinearEasing)) }
    val clock = { load.value }

    val dim = remember { Animatable(0f) }
    fun close() { scope.launch { launch { dim.animateTo(0f, tween(if (still) 0 else 250)) }; if (!still) morph.animateTo(0f, tween(280, easing = CubicBezierEasing(0.4f, 0f, 0.2f, 1f))); pop = null } }
    fun open(p: Pop, from: Rect) { origin.value = from; pop = p; scope.launch { launch { dim.animateTo(1f, tween(if (still) 0 else 250)) }; morph.snapTo(0f); morph.animateTo(1f, tween(if (still) 0 else 340, easing = Out)) } }
    fun go(by: Int) {
        if (overlay != null) return
        val next = shift(ym.first, ym.second, by)
        // No months after this one: there is nothing to show there yet.
        if (next.first * 12 + next.second > today.y * 12 + today.m) return
        sel = CalDate(next.first, next.second, 1)
        onMonth?.invoke(next.first, next.second)
        if (still) { ym = next; base = next; return }
        forward = by > 0
        scope.launch {
            if (forward) { overlay = ym; base = next; ym = next; flip.snapTo(0f); flip.animateTo(1f, tween(550, easing = CubicBezierEasing(0.45f, 0f, 0.75f, 1f))) }
            else { overlay = next; ym = next; flip.snapTo(1f); flip.animateTo(0f, tween(560, easing = Out)); base = next }
            overlay = null
        }
    }
    // A month picked above the calendar turns the page the same way as the calendar's own arrows.
    LaunchedEffect(month) {
        if (month == null || month == ym || overlay != null) return@LaunchedEffect
        sel = CalDate(month.first, month.second, 1)
        if (still) { ym = month; base = month; return@LaunchedEffect }
        forward = month.first * 12 + month.second > ym.first * 12 + ym.second
        if (forward) { overlay = ym; base = month; ym = month; flip.snapTo(0f); flip.animateTo(1f, tween(550, easing = CubicBezierEasing(0.45f, 0f, 0.75f, 1f))) }
        else { overlay = month; ym = month; flip.snapTo(1f); flip.animateTo(0f, tween(560, easing = Out)); base = month }
        overlay = null
    }
    BackHandler(enabled = pop != null) { close() }

    Box(if (embedded) Modifier.fillMaxWidth() else Modifier.fillMaxSize().background(ZColor.Paper)) {
        Column(if (embedded) Modifier.fillMaxWidth().padding(top = 0.dp) else Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(start = 16.dp, end = 16.dp, top = 20.dp, bottom = 120.dp)) {
            if (!embedded) Segmented(listOf("Week", "Month", "Year"), view) { view = it }
            if (view == 2) {
                YearView(ym.first, today, spendOn) { m -> ym = ym.first to m; base = ym; sel = CalDate(ym.first, m, 1); view = 1 }
            } else {
                if (!embedded) { BigDate(sel); MonthSummary(ym.first, ym.second, spendOn); Spacer(Modifier.height(26.dp)) }
                Box {
                    val page: @Composable (Pair<Int, Int>, Boolean) -> Unit = { p, live ->
                        MonthPage(p.first, p.second, today, sel, view == 0, spendOn, billsIn,
                            onPrev = { go(-1) }, onNext = { go(1) },
                            onDay = { d -> if (live) { sel = d; tileRects[d.d]?.let { open(Pop.Day(d), it) } } },
                            onBills = { if (live) open(Pop.Bills, footRect) },
                            clock = if (live) clock else ({ 2000f }), tileRects = if (live) tileRects else HashMap(), onFoot = { if (live) footRect = it },
                            selected = (pop as? Pop.Day)?.date, blank = blank, arrows = !embedded)
                    }
                    Box(Modifier.graphicsLayer {
                        val k = Out.transform((clock() / 550f).coerceIn(0f, 1f))
                        transformOrigin = TransformOrigin(0.5f, 0f); cameraDistance = 12f * density
                        rotationX = -18f * (1 - k); translationY = 8.dp.toPx() * (1 - k); alpha = k
                    }) { page(base, overlay == null) }
                    overlay?.let { o ->
                        Box(Modifier.graphicsLayer {
                            transformOrigin = TransformOrigin(0.5f, 0f); cameraDistance = 12f * density
                            rotationX = 90f * flip.value; alpha = if (forward) (1f - ((flip.value - 0.6f) / 0.4f)).coerceIn(0f, 1f) else 1f
                        }) { page(o, false) }
                    }
                    Rings(Modifier.align(Alignment.TopCenter).offset(y = (-12).dp), clock)
                }
            }
        }

        // Pop-up that grows out of the tapped tile and shrinks back into it. Inside Insights (embedded) the calendar is one
        // block of a scrolling page, so the pop-up goes in a window of its own over the whole screen: it opens beside the
        // tapped day wherever the page is scrolled, nothing on the page is drawn over it, the page behind is dimmed and a
        // tap outside closes it.
        pop?.let { p -> val ui: @Composable () -> Unit = {
            val dens = LocalDensity.current
            Box(Modifier.fillMaxSize().graphicsLayer { alpha = dim.value }.background(Color.Black.copy(alpha = 0.28f))
                .clickable(MutableInteractionSource(), null) { close() })
            BoxWithConstraints(Modifier.fillMaxSize()) {
                val o = origin.value
                var size by remember { mutableStateOf(Size.Zero) }
                val screenH = with(dens) { maxHeight.toPx() }
                val topPx = with(dens) {
                    if (p is Pop.Bills) 180.dp.toPx()
                    else if (!embedded) (o.bottom + 6.dp.toPx()).coerceAtMost(420.dp.toPx())
                    else {
                        // Under the day when it fits, else above it; never off the screen.
                        val below = o.bottom + 6.dp.toPx()
                        val h = if (size.height > 0) size.height else 300.dp.toPx()
                        if (below + h <= screenH - 24.dp.toPx()) below else (o.top - 6.dp.toPx() - h).coerceAtLeast(40.dp.toPx())
                    }
                }
                var at by remember { mutableStateOf(Offset.Zero) }
                val t = morph.value
                val tileBg = when (p) { is Pop.Day -> dayColor(p.date, today, spendOn, billsIn); else -> ZColor.Card }
                Column(Modifier.padding(horizontal = 16.dp).offset { IntOffset(0, topPx.roundToInt()) }.fillMaxWidth().heightIn(max = 460.dp)
                    .onGloballyPositioned { size = Size(it.size.width.toFloat(), it.size.height.toFloat()); at = it.boundsInRoot().topLeft }
                    .graphicsLayer {
                        transformOrigin = TransformOrigin(0f, 0f)
                        if (size.width > 0 && o.width > 0) {
                            scaleX = androidx.compose.ui.util.lerp(o.width / size.width, 1f, t)
                            scaleY = androidx.compose.ui.util.lerp(o.height / size.height, 1f, t)
                            translationX = androidx.compose.ui.util.lerp(o.left - at.x, 0f, t)
                            translationY = androidx.compose.ui.util.lerp(o.top - at.y, 0f, t)
                        }
                    }
                    .shadow(12.dp, RoundedCornerShape(20.dp), ambientColor = Teal.shadow.copy(alpha = 0.10f), spotColor = Teal.shadow.copy(alpha = 0.10f))
                    .background(lerp(tileBg, ZColor.Card, t), RoundedCornerShape(androidx.compose.ui.util.lerp(12f, 20f, t).dp))
                    .clickable(MutableInteractionSource(), null) {}
                    .verticalScroll(rememberScrollState()).padding(14.dp)
                    .graphicsLayer { alpha = ((t - 0.6f) / 0.4f).coerceIn(0f, 1f) }
                ) {
                    when (p) {
                        is Pop.Day -> DayCard(p.date, today, spendOn, paymentsOn, billsIn, onMarkPaid) { close() }
                        Pop.Bills -> BillsCard(ym.first, ym.second, today, billsIn, onMarkPaid) { close() }
                    }
                }
            }
        }
            if (embedded) androidx.compose.ui.window.Dialog({ close() }, androidx.compose.ui.window.DialogProperties(usePlatformDefaultWidth = false,
                decorFitsSystemWindows = false)) {
                // The pop-up draws its own 28% dimming; the window's own (much darker) dimming is switched off.
                val dv = androidx.compose.ui.platform.LocalView.current
                LaunchedEffect(dv) { (dv.parent as? androidx.compose.ui.window.DialogWindowProvider)?.window?.setDimAmount(0f) }
                ui()
            } else ui()
        }
    }
}

@Composable private fun rememberScope() = rememberCoroutineScope()

@Composable private fun Segmented(items: List<String>, at: Int, pick: (Int) -> Unit) {
    Row(Modifier.clip(RoundedCornerShape(12.dp)).background(ZColor.Line).padding(3.dp)) {
        items.forEachIndexed { i, s ->
            val on = i == at
            Box(Modifier.then(if (on) Modifier.shadow(1.dp, RoundedCornerShape(10.dp), ambientColor = Color.Black.copy(alpha = 0.08f), spotColor = Color.Black.copy(alpha = 0.08f)) else Modifier).clip(RoundedCornerShape(10.dp)).background(if (on) ZColor.Card else Color.Transparent).clickable { pick(i) }
                .padding(horizontal = 12.dp).height(32.dp), contentAlignment = Alignment.Center) {
                Text(s, fontSize = 13.sp, fontWeight = if (on) FontWeight.SemiBold else FontWeight.Medium, color = if (on) ZColor.Ink else ZColor.Muted)
            }
        }
    }
}

@Composable private fun BigDate(sel: CalDate) {
    Row(Modifier.fillMaxWidth().padding(top = 14.dp), verticalAlignment = Alignment.Bottom) {
        AnimatedContent(sel.d, transitionSpec = { (slideInVertically(tween(350, easing = Out)) { it / 3 } + fadeIn(tween(350))) togetherWith fadeOut(tween(120)) }, label = "day") {
            Text("$it", fontSize = 56.sp, fontWeight = FontWeight.Medium, letterSpacing = (-1.6).sp, color = ZColor.Ink, lineHeight = 56.sp)
        }
        Spacer(Modifier.weight(1f))
        Column(horizontalAlignment = Alignment.End) {
            Text(WEEKDAYS[weekday(sel)], fontWeight = FontWeight.SemiBold, color = ZColor.Ink)
            Text("${MONTHS[sel.m]} ${sel.y}", fontSize = 13.sp, color = ZColor.Muted)
        }
    }
}

@Composable private fun MonthSummary(y: Int, m: Int, spendOn: (CalDate) -> Double) {
    val tot = (1..daysIn(y, m)).sumOf { spendOn(CalDate(y, m, it)) }
    val (py, pm) = shift(y, m, -1)
    val prev = (1..daysIn(py, pm)).sumOf { spendOn(CalDate(py, pm, it)) }
    val diff = tot - prev
    Row(Modifier.padding(top = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(money(tot), fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = ZColor.Ink)
        Text(" in ${MONTHS[m].take(3)} · ", fontSize = 14.sp, color = ZColor.Muted)
        Text((if (diff > 0) "▲ " else "▼ ") + money(kotlin.math.abs(diff)), fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = if (diff > 0) Color(0xFFE5484D) else Teal.good)
        Text(" vs ${MONTHS[pm].take(3)}", fontSize = 14.sp, color = ZColor.Muted)
    }
}

private fun heat(v: Double, max: Double) = if (v <= 0 || max <= 0) 0 else (v / max).let { if (it > 0.6) 4 else if (it > 0.25) 3 else if (it > 0.06) 2 else 1 }

@Composable private fun heatColor(l: Int) = when (l) { 1 -> Teal.tint; 2 -> Teal.wash; 3 -> lerp(Teal.wash, Teal.primary, 0.38f); 4 -> Teal.primary; else -> Color.Transparent }

@Composable private fun dayColor(d: CalDate, today: CalDate, spendOn: (CalDate) -> Double, billsIn: (Int, Int) -> List<CalBill>): Color {
    if (d == today) return Teal.deep
    if (before(today, d)) return if (billsIn(d.y, d.m).any { it.date == d }) lerp(ZColor.Card, Color(0xFFE0A100), 0.10f) else ZColor.Card
    val max = (1..daysIn(d.y, d.m)).maxOf { spendOn(CalDate(d.y, d.m, it)) }
    return heatColor(heat(spendOn(d), max)).let { if (it == Color.Transparent) ZColor.Card else it }
}

@Composable
private fun MonthPage(
    y: Int, m: Int, today: CalDate, sel: CalDate, weekOnly: Boolean,
    spendOn: (CalDate) -> Double, billsIn: (Int, Int) -> List<CalBill>,
    onPrev: () -> Unit, onNext: () -> Unit, onDay: (CalDate) -> Unit, onBills: () -> Unit,
    clock: () -> Float, tileRects: HashMap<Int, Rect>, onFoot: (Rect) -> Unit, selected: CalDate?, blank: Boolean = false, arrows: Boolean = true,
) {
    val n = daysIn(y, m); val first = firstCol(y, m)
    val spend = (1..n).map { spendOn(CalDate(y, m, it)) }
    val max = spend.maxOrNull() ?: 0.0
    val bills = billsIn(y, m)
    val selRow = if (sel.y == y && sel.m == m) (first + sel.d - 1) / 7 else 0
    val shape = RoundedCornerShape(22.dp)
    val surf = ZColor.Card
    Box(Modifier.padding(bottom = 4.dp)) {
        Box(Modifier.matchParentSize().padding(horizontal = 8.dp).offset(y = 4.dp)
            .background(lerp(surf, Color.Black, 0.12f), RoundedCornerShape(bottomStart = 18.dp, bottomEnd = 18.dp)))
        Box(Modifier.shadow(6.dp, shape, ambientColor = Teal.shadow.copy(alpha = 0.10f), spotColor = Teal.shadow.copy(alpha = 0.08f)).clip(shape).background(surf)) {
        Column(Modifier.fillMaxWidth().animateContentSize(tween(if (rememberReduceMotion()) 0 else 450, easing = Out)).padding(12.dp)) {
            // Header: ‹ Nov   December   Jan ›
            Row(Modifier.fillMaxWidth().padding(top = 4.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                val (_, pm) = shift(y, m, -1); val (_, nm) = shift(y, m, 1)
                Row(Modifier.weight(1f)) { if (arrows) Row(Modifier.clickable(onClick = onPrev).height(40.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                    Caret(PhMore.CaretLeft); Text(MONTHS[pm].take(3), fontSize = 13.sp, color = ZColor.Muted) } }
                Text(MONTHS[m], fontSize = 28.sp, fontWeight = FontWeight.SemiBold, color = ZColor.Ink, letterSpacing = (-0.6).sp)
                val canNext = shift(y, m, 1).let { it.first * 12 + it.second <= today.y * 12 + today.m }
                Row(Modifier.weight(1f), horizontalArrangement = Arrangement.End) { if (canNext && arrows) Row(Modifier.clickable(onClick = onNext).height(40.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(MONTHS[nm].take(3), fontSize = 13.sp, color = ZColor.Muted); Caret(PhMore.CaretRight) } }
            }
            Row(Modifier.fillMaxWidth().padding(bottom = 12.dp)) {
                val big = LocalDensity.current.fontScale >= 1.5f
                (if (big) listOf("M", "T", "W", "T", "F", "S", "S") else listOf("Mon", "Tue", "Wed", "Thu", "Fri", "Sat", "Sun")).forEach {
                    Text(it, Modifier.weight(1f), textAlign = TextAlign.Center, fontSize = 12.sp, fontWeight = FontWeight.Medium, color = ZColor.Muted)
                }
            }
            for (row in 0 until (first + n + 6) / 7) {
                if (weekOnly && row != selRow) continue
                Row(Modifier.fillMaxWidth().padding(bottom = 12.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    for (col in 0 until 7) {
                        val d = row * 7 + col - first + 1
                        val dd = row * 7 + col - first + 1
                        Box(Modifier.weight(1f).height(44.dp).graphicsLayer {
                            val k = Out.transform(((clock() - 200f - 8f * dd) / 300f).coerceIn(0f, 1f))
                            alpha = k; translationY = -6.dp.toPx() * (1 - k)
                        }) {
                            if (d in 1..n) {
                                val date = CalDate(y, m, d)
                                DayTile(date, today, spend[d - 1], max, bills.filter { it.date == date }, selected == date,
                                    blank = blank, mod = Modifier.onGloballyPositioned { tileRects[d] = it.boundsInRoot() }) { onDay(date) }
                            }
                        }
                    }
                }
            }
            if (!blank) BillsFooter(bills, today, Modifier.onGloballyPositioned { onFoot(it.boundsInRoot()) }, onBills)
        }
        PageCurl(Modifier.align(Alignment.BottomEnd))
        }
    }
}

@Composable
private fun DayTile(date: CalDate, today: CalDate, spent: Double, max: Double, bills: List<CalBill>, selected: Boolean, blank: Boolean = false, mod: Modifier, onTap: () -> Unit) {
    if (blank) {
        val isToday = date == today
        Box(mod.fillMaxSize().clip(RoundedCornerShape(12.dp)).background(ZColor.Card)
            .then(if (isToday || selected) Modifier.border(if (selected) 2.dp else 1.5.dp, ZColor.Ink, RoundedCornerShape(12.dp)) else Modifier)
            .clickable(onClick = onTap).semantics { contentDescription = "${date.d} ${MONTHS[date.m]}" + if (isToday) ", today" else "" },
            contentAlignment = Alignment.Center) {
            Text("${date.d}", fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = if (before(today, date)) ZColor.Muted else ZColor.Ink)
        }
        return
    }
    val isToday = date == today
    val future = before(today, date)
    val states = bills.map { stateOf(it, today) }
    val late = BillState.LATE in states
    val due = future && bills.isNotEmpty()
    val lvl = if (future) 0 else heat(spent, max)
    // Today is a ring with a bold number; its fill shows its spending like any other day, so it can't pass for the biggest day.
    // As in the design: a coming or late bill shows only its icon on the day; future days have no box, only a grey number.
    val bg = heatColor(lvl)
    val fg = when { lvl == 4 -> Teal.on; lvl == 3 -> Teal.deep; lvl == 2 -> Teal.text; future -> ZColor.Muted; spent <= 0 -> ZColor.Muted; else -> ZColor.Ink }
    val outline = when { selected || isToday -> ZColor.Ink; else -> null }
    val label = "${date.d} ${MONTHS[date.m]}" + (if (future) "" else if (spent > 0) ", ${money(spent)} spent" else ", nothing spent") +
        if (bills.isNotEmpty()) ", ${bills.size} bill" + (if (bills.size > 1) "s" else "") else ""
    Box(mod.fillMaxSize()) {
        Box(Modifier.fillMaxSize().clip(RoundedCornerShape(12.dp)).background(bg)
            .then(if (outline != null) Modifier.border(2.dp, outline, RoundedCornerShape(12.dp)) else Modifier)
            .clickable(onClick = onTap).semantics { contentDescription = label + if (isToday) ", today" else "" }, contentAlignment = Alignment.Center) {
            Text("${date.d}", fontSize = 14.sp, fontWeight = if (isToday) FontWeight.Bold else if (lvl >= 3) FontWeight.SemiBold else FontWeight.Medium, color = fg)
        }
        if (bills.isNotEmpty()) {
            Box(Modifier.align(Alignment.TopEnd).offset(x = 6.dp, y = (-6).dp)) {
                BillMark(bills[0], 18.dp, 1.5.dp, 5.dp)
                if (bills.size > 1) Box(Modifier.offset(x = (-14).dp, y = (-4).dp).heightIn(min = 16.dp).widthIn(min = 16.dp)
                    .background(ZColor.Ink, RoundedCornerShape(8.dp)).border(1.dp, ZColor.Card, RoundedCornerShape(8.dp)).padding(horizontal = 3.dp), contentAlignment = Alignment.Center) {
                    Text("+${bills.size - 1}", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = ZColor.Paper, lineHeight = 13.sp)
                }
            }
        }
    }
}

private val BILL_TINTS = listOf(Color(0xFF2F7FD8), Color(0xFFD9822B), Color(0xFF2E9E6B), Color(0xFF8E5BD9), Color(0xFFD9488A), Color(0xFF3AA7B5))

// Brand logo when Zelu has one for the payee; otherwise the category's Phosphor icon.
@Composable private fun BillMark(b: CalBill, size: Dp, ring: Dp = 0.dp, radius: Dp = size * 0.3f) = PayeeMark(b.name, b.category, size, ring, radius)

@Composable private fun PayeeMark(name: String, category: String, size: Dp, ring: Dp = 0.dp, radius: Dp = size * 0.3f) {
    val shape = RoundedCornerShape(radius)
    val logo = payLogoFor(name)
    if (logo == null) BrandLogos.forName(name)?.let { b ->
        Box(Modifier.size(size).shadow(2.dp, shape, ambientColor = Teal.shadow.copy(alpha = 0.16f), spotColor = Teal.shadow.copy(alpha = 0.16f))
            .then(if (ring > 0.dp) Modifier.border(ring, ZColor.Card, shape) else Modifier)) { BrandTile(b, size, shape) }
        return
    }
    // A repeating bill with no logo and no real category: its own initial on a tint picked by name, so Gym and LIC differ.
    val generic = category == "Bills" || category == "Other" || category.isBlank()
    Box(Modifier.size(size).shadow(2.dp, shape, ambientColor = Teal.shadow.copy(alpha = 0.16f), spotColor = Teal.shadow.copy(alpha = 0.16f))
        .clip(shape).background(if (logo != null) Color.White else if (generic) lerp(ZColor.Card, BILL_TINTS[Math.floorMod(name.lowercase().hashCode(), BILL_TINTS.size)], 0.22f) else lerp(ZColor.Card, catColor(category), 0.15f))
        .then(if (ring > 0.dp) Modifier.border(ring, ZColor.Card, shape) else Modifier), contentAlignment = Alignment.Center) {
        if (logo != null) Image(painterResource(logo), null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
        else if (generic && name.isNotBlank()) Text(name.trim().take(1).uppercase(), fontSize = (size.value * 0.46f).sp, fontWeight = FontWeight.SemiBold, color = ZColor.Ink)
        else CatGlyph(category, size * 0.6f)
    }
}

@Composable private fun BillsFooter(bills: List<CalBill>, today: CalDate, mod: Modifier, onTap: () -> Unit) {
    val left = bills.count { stateOf(it, today) != BillState.PAID }
    Column(mod.fillMaxWidth().padding(top = 2.dp)) {
        Box(Modifier.fillMaxWidth().height(1.dp).background(ZColor.Line))
        Row(Modifier.fillMaxWidth().clickable(enabled = bills.isNotEmpty(), onClick = onTap).padding(start = 4.dp, end = 4.dp, top = 12.dp, bottom = 4.dp),
            verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(if (bills.isEmpty()) "No bills this month" else "${bills.size} bill${if (bills.size > 1) "s" else ""} this month",
                    fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = ZColor.Ink, maxLines = 2)
                Text(if (bills.isEmpty()) "Tap a day to see its payments" else "${money(bills.sumOf { it.amount })} in total · " + (if (left == 0) "all paid" else "$left to pay"),
                    fontSize = 13.sp, color = ZColor.Muted)
            }
            // Overlapping marks in a box exactly as wide as they are, so the group ends at the card's edge.
            val shownMarks = bills.take(3).size + if (bills.size > 3) 1 else 0
            Box(Modifier.width(28.dp + 22.dp * (shownMarks - 1).coerceAtLeast(0)).height(28.dp)) {
                bills.take(3).forEachIndexed { i, b -> Box(Modifier.offset(x = (22 * i).dp)) { BillMark(b, 28.dp, 2.dp, 8.dp) } }
                if (bills.size > 3) Box(Modifier.offset(x = 66.dp).size(28.dp).background(ZColor.Card, RoundedCornerShape(8.dp)), contentAlignment = Alignment.Center) {
                    Text("+${bills.size - 3}", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = ZColor.Muted)
                }
            }
        }
    }
}

@Composable private fun Rings(mod: Modifier, clock: () -> Float) {
    Canvas(mod.fillMaxWidth().padding(horizontal = 30.dp).height(26.dp)) {
        val n = 12; val step = (size.width - 8.dp.toPx()) / (n - 1); val w = 2.dp.toPx(); fun u(v: Float) = v.dp.toPx()
        for (i in 0 until n) {
            val k = Out.transform(((clock() - 25f * i) / 400f).coerceIn(0f, 1f))
            if (k <= 0f) continue
            val x = i * step + u(1.5f)
            drawContext.transform.translate(0f, -u(14f) * (1 - k))
            val front = Brush.horizontalGradient(listOf(Color(0xFF7D7D84), Color(0xFFF2F2F5), Color(0xFF8E8E95)), x - u(1f), x + u(6f))
            // back strand, behind the page edge
            drawLine(Color(0xFF6A6A71), Offset(x + u(5f), u(5.5f)), Offset(x + u(5f), u(12f)), w, StrokeCap.Round)
            // hole and contact shadow
            drawOval(Color.Black.copy(alpha = 0.28f), Offset(x - u(0.7f), u(19.2f)), Size(u(4.4f), u(2.8f)))
            // front strand: over the top and down into the hole
            val path = androidx.compose.ui.graphics.Path().apply {
                moveTo(x + u(5f), u(5.5f)); cubicTo(x + u(5f), u(2.3f), x, u(2.3f), x, u(5.5f)); lineTo(x, u(18f)); quadraticBezierTo(x, u(20.4f), x + u(1.5f), u(20.4f))
            }
            drawPath(path, Color.Black.copy(alpha = 0.12f), style = Stroke(w * 1.1f, cap = StrokeCap.Round))
            drawPath(path, front, style = Stroke(w, cap = StrokeCap.Round))
            drawContext.transform.translate(0f, u(14f) * (1 - k))
        }
    }
}

@Composable private fun PageCurl(mod: Modifier) {
    val card = ZColor.Card
    Canvas(mod.size(34.dp)) {
        drawPath(androidx.compose.ui.graphics.Path().apply { moveTo(size.width, 0f); lineTo(0f, size.height); lineTo(size.width, size.height); close() },
            Brush.linearGradient(listOf(lerp(card, Color.Black, 0.2f), card), Offset(size.width / 2, size.height / 2), Offset(size.width, size.height)))
    }
}

@Composable private fun PopHeader(title: String, right: String, onClose: () -> Unit) {
    Row(Modifier.fillMaxWidth().padding(bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(title, Modifier.weight(1f), fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = ZColor.Ink)
        Text(right, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = ZColor.Ink)
        // 32 drawn, 48 to tap.
        Box(Modifier.size(48.dp).clip(CircleShape).clickable(onClick = onClose).semantics { contentDescription = "Close" }, contentAlignment = Alignment.Center) {
            Box(Modifier.size(32.dp).clip(CircleShape).background(ZColor.Line), contentAlignment = Alignment.Center) { Text("✕", fontSize = 13.sp, color = ZColor.Muted) }
        }
    }
}

@Composable private fun BillRow(b: CalBill, today: CalDate, showDate: Boolean, onMarkPaid: (CalBill) -> Unit) {
    var paidHere by remember(b.id) { mutableStateOf(b.paid) }
    val st = if (paidHere) BillState.PAID else stateOf(b, today)
    val lateRed = if (Teal.dark) Color(0xFFF07070) else Teal.late
    val big = LocalDensity.current.fontScale >= 1.5f
    // At large text the amount and button go under the name, so words keep their room and never break mid-word.
    val action: @Composable () -> Unit = {
        if (st == BillState.PAID) Text("✓ Paid", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = Teal.good)
        else Box(Modifier.heightIn(min = 48.dp).clip(RoundedCornerShape(14.dp)).clickable { paidHere = true; onMarkPaid(b) }, contentAlignment = Alignment.Center) {
            Box(Modifier.heightIn(min = 28.dp).clip(RoundedCornerShape(14.dp)).background(Teal.wash).padding(horizontal = 10.dp, vertical = 4.dp), contentAlignment = Alignment.Center) {
                Text("Mark paid", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = Teal.text)
            }
        }
    }
    if (big) {
        Column(Modifier.fillMaxWidth().padding(vertical = 7.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                PayeeMark(b.name, b.category, 34.dp)
                Text(b.name, fontSize = 14.sp, color = ZColor.Ink, modifier = Modifier.padding(start = 10.dp).weight(1f))
            }
            Text(when (st) { BillState.PAID -> "Paid"; BillState.LATE -> "Overdue"; BillState.DUE -> "Due" } + if (showDate) " ${b.date.d} ${MONTHS[b.date.m].take(3)}" else "",
                fontSize = 12.sp, fontWeight = if (st == BillState.LATE) FontWeight.SemiBold else FontWeight.Normal,
                color = when (st) { BillState.PAID -> ZColor.Muted; BillState.LATE -> lateRed; BillState.DUE -> Teal.amber }, modifier = Modifier.padding(top = 4.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(money(b.amount), fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = ZColor.Ink, modifier = Modifier.weight(1f)); action()
            }
        }
        return
    }
    Row(Modifier.fillMaxWidth().padding(vertical = 7.dp), verticalAlignment = Alignment.CenterVertically) {
        PayeeMark(b.name, b.category, 34.dp)
        Column(Modifier.weight(1f).padding(horizontal = 10.dp)) {
            Text(b.name, fontSize = 14.sp, color = ZColor.Ink)
            Text(when (st) { BillState.PAID -> "Paid"; BillState.LATE -> "Overdue"; BillState.DUE -> "Due" } + if (showDate) " ${b.date.d} ${MONTHS[b.date.m].take(3)}" else "",
                fontSize = 12.sp, fontWeight = if (st == BillState.LATE) FontWeight.SemiBold else FontWeight.Normal,
                color = when (st) { BillState.PAID -> ZColor.Muted; BillState.LATE -> lateRed; BillState.DUE -> Teal.amber })
        }
        Column(horizontalAlignment = Alignment.End) {
            Text(money(b.amount), fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = ZColor.Ink)
            action()
        }
    }
}

@Composable private fun DayCard(d: CalDate, today: CalDate, spendOn: (CalDate) -> Double, paymentsOn: (CalDate) -> List<CalPay>,
                                billsIn: (Int, Int) -> List<CalBill>, onMarkPaid: (CalBill) -> Unit, onClose: () -> Unit) {
    val future = before(today, d)
    val bills = billsIn(d.y, d.m).filter { it.date == d }
    val pays = paymentsOn(d)
    PopHeader("${d.d} ${MONTHS[d.m].take(3)}", if (future) "Upcoming" else money(spendOn(d)), onClose)
    bills.forEachIndexed { i, b -> if (i > 0) Divider(); BillRow(b, today, false, onMarkPaid) }
    pays.forEachIndexed { i, t -> if (i > 0 || bills.isNotEmpty()) Divider()
        Row(Modifier.fillMaxWidth().padding(vertical = 7.dp), verticalAlignment = Alignment.CenterVertically) {
            PayeeMark(t.name, t.category, 34.dp)
            Column(Modifier.weight(1f).padding(horizontal = 10.dp)) {
                Text(t.name, fontSize = 14.sp, color = ZColor.Ink)
                Text(catName(t.category), fontSize = 12.sp, color = ZColor.Muted)
            }
            Text(money(-t.amount), fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = ZColor.Ink)
        }
    }
    if (bills.isEmpty() && pays.isEmpty()) Text(if (future) "Nothing due" else "No spending this day", fontSize = 14.sp, color = ZColor.Muted, modifier = Modifier.padding(vertical = 6.dp))
}

@Composable private fun BillsCard(y: Int, m: Int, today: CalDate, billsIn: (Int, Int) -> List<CalBill>, onMarkPaid: (CalBill) -> Unit, onClose: () -> Unit) {
    val bills = billsIn(y, m).sortedBy { it.date.d }
    PopHeader("${MONTHS[m]} bills", money(bills.sumOf { it.amount }), onClose)
    bills.forEachIndexed { i, b -> if (i > 0) Divider(); BillRow(b, today, true, onMarkPaid) }
}

@Composable private fun Divider() = Box(Modifier.fillMaxWidth().height(1.dp).background(ZColor.Line))

@Composable private fun YearView(y: Int, today: CalDate, spendOn: (CalDate) -> Double, openMonth: (Int) -> Unit) {
    val totals = (0..11).map { m -> (1..daysIn(y, m)).sumOf { spendOn(CalDate(y, m, it)) } }
    val year = totals.sum()
    Row(Modifier.fillMaxWidth().padding(top = 14.dp, bottom = 12.dp), verticalAlignment = Alignment.Bottom) {
        Text("$y", fontSize = 56.sp, fontWeight = FontWeight.Medium, letterSpacing = (-1.6).sp, color = ZColor.Ink, lineHeight = 56.sp)
        Spacer(Modifier.weight(1f))
        Column(horizontalAlignment = Alignment.End) {
            Text(money(year), fontWeight = FontWeight.SemiBold, color = ZColor.Ink)
            Text("spent this year", fontSize = 13.sp, color = ZColor.Muted)
        }
    }
    val past = (0..11).filter { it < today.m || y < today.y || (it == today.m && y == today.y) }
    val days = past.sumOf { m -> if (m == today.m && y == today.y) today.d else daysIn(y, m) }.coerceAtLeast(1)
    Row(Modifier.fillMaxWidth().padding(bottom = 12.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        listOf(money(year / past.size.coerceAtLeast(1)) to "a month", money(year / days) to "a day", MONTHS[totals.indices.maxByOrNull { totals[it] } ?: 0].take(3) to "busiest").forEach { (v, l) ->
            Column(Modifier.weight(1f).clip(RoundedCornerShape(16.dp)).background(ZColor.Card).padding(10.dp)) {
                Text(v, fontSize = 17.sp, fontWeight = FontWeight.SemiBold, color = ZColor.Ink, maxLines = 1)
                Text(l, fontSize = 11.sp, color = ZColor.Muted)
            }
        }
    }
    val still = rememberReduceMotion()
    for (r in 0 until 4) Row(Modifier.fillMaxWidth().padding(bottom = 10.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        for (c in 0 until 3) {
            val m = r * 3 + c
            val n = daysIn(y, m); val first = firstCol(y, m)
            val spend = (1..n).map { spendOn(CalDate(y, m, it)) }; val max = spend.maxOrNull() ?: 0.0
            val inA = remember { Animatable(if (still) 1f else 0f) }
            LaunchedEffect(Unit) { inA.animateTo(1f, tween(350, delayMillis = m * 30, easing = Out)) }
            Column(Modifier.weight(1f).graphicsLayer { alpha = inA.value; val k = 0.9f + 0.1f * inA.value; scaleX = k; scaleY = k }
                .clip(RoundedCornerShape(16.dp)).background(ZColor.Card)
                .then(if (m == today.m && y == today.y) Modifier.border(2.dp, ZColor.Ink, RoundedCornerShape(16.dp)) else Modifier)
                .clickable { openMonth(m) }.padding(10.dp)) {
                Row { Text(MONTHS[m].take(3), Modifier.weight(1f), fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = ZColor.Ink)
                    Text(short(totals[m]), fontSize = 11.sp, color = ZColor.Muted) }
                Spacer(Modifier.height(6.dp))
                for (row in 0 until 6) Row(Modifier.fillMaxWidth().padding(bottom = 2.dp), horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                    for (col in 0 until 7) {
                        val d = row * 7 + col - first + 1
                        val fut = d in 1..n && before(today, CalDate(y, m, d))
                        val l = if (d in 1..n && !fut) heat(spend[d - 1], max) else 0
                        Box(Modifier.weight(1f).aspectRatio(1f).clip(RoundedCornerShape(2.dp))
                            .then(if (fut) Modifier.border(1.dp, ZColor.Line, RoundedCornerShape(2.dp)) else Modifier)
                            .background(if (d !in 1..n || fut) Color.Transparent else when (l) { 0 -> ZColor.Line; 1 -> lerp(ZColor.Line, Teal.primary, 0.14f); 2 -> lerp(ZColor.Line, Teal.primary, 0.30f); 3 -> lerp(ZColor.Line, Teal.primary, 0.55f); else -> Teal.primary }))
                    }
                }
            }
        }
    }
}

@Composable private fun Caret(ic: PhIcon) = Box(Modifier.size(14.dp)) {
    Icon(ic.tone, null, Modifier.fillMaxSize(), tint = ZColor.Muted)
    Icon(ic.line, null, Modifier.fillMaxSize(), tint = ZColor.Muted)
}
