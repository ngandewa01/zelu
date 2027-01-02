package com.koolicream.zelu

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Matrix
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import kotlin.math.sin
import kotlin.math.cos
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.foundation.layout.widthIn

// The desk calendar: one month on rings, a shade of ink for what each day cost, a small mark on a day with a bill still to
// pay, and a foot that tells about the bills or the day you tapped. The month turns like a page.

internal enum class BillMarkState { PAID, LATE, DUE }
/** A bill as the calendar shows it. [icon] is a LineIcons path. */
internal class DeskBill(val bill: Reminder?, val key: String, val name: String, val icon: String, val amount: Double, val state: BillMarkState)
internal class DeskDay(val day: InsightsData.Day, val bills: List<DeskBill>, val event: String?) {
    val opens: Boolean get() = day.date != null && (day.spent > 0 || bills.isNotEmpty())
}
/** One page of the calendar. [prev] and [next] are the short names on the arrows, null when there is nothing there. */
internal class DeskPage(val title: String, val range: String, val prev: String?, val prevLabel: String, val next: String?, val nextLabel: String, val days: List<DeskDay>, /** False for your own dates. */ val wholeMonth: Boolean = true) {
    val billWords: String get() = plural(bills.size, "bill", "bills") + if (wholeMonth) " this month" else ""
    val bills: List<DeskBill> = days.flatMap { it.bills }
}

private val WEEK = listOf("Mon", "Tue", "Wed", "Thu", "Fri", "Sat", "Sun")
private val WEEK_LONG = listOf("Monday", "Tuesday", "Wednesday", "Thursday", "Friday", "Saturday", "Sunday")
private val SHADES = floatArrayOf(0f, .05f, .10f, .18f, .30f)

// The calendar is an object on the page, so it has two shadows and a metal of its own, in the mock's own values.
private val ObjectShadow = Color(0xFF141414)
private val DESK_LOW = listOf(Shade(2f, 6f, ObjectShadow.copy(alpha = .08f)), Shade(6f, 16f, ObjectShadow.copy(alpha = .06f)))
private val MARK_LOW = listOf(Shade(1f, 3f, ObjectShadow.copy(alpha = .18f)))
private val METAL = listOf(Color(0xFF7D7D84), Color(0xFFF2F2F5), Color(0xFF8E8E95)); private val METAL_BACK = Color(0xFF6A6A71)

private const val DROPPED = 1100f

/**
 * @param drop true the first time it is seen: the rings drop in, the card seats itself and the days follow
 * @param onTurn -1 for the month before, 1 for the one after. The page then turns to the next [page] it is given
 */
@Composable internal fun DeskCalendar(page: DeskPage, picked: String?, drop: Boolean, modifier: Modifier = Modifier, onPick: (DeskDay) -> Unit, onTurn: (Int) -> Unit, onBills: () -> Unit, onSeeDay: (DeskDay) -> Unit, onOpenBill: (DeskBill) -> Unit) {
    val c = Look.colors; val still = rememberReduceMotion(); val dark = ZTheme.dark
    val clock = remember { Animatable(if (still || !drop) DROPPED else 0f) }
    LaunchedEffect(Unit) { if (clock.value < DROPPED) clock.animateTo(DROPPED, tween(DROPPED.toInt(), easing = LinearEasing)) }
    // Turning: which way it was asked to go, and the page that was there. Only the calendar's own arrows turn it.
    val asked = remember { intArrayOf(0) }; val shown = remember { arrayOf(page) }
    var old by remember { mutableStateOf<DeskPage?>(null) }
    if (page !== shown[0]) { if (asked[0] != 0 && page.title != shown[0].title && !still) old = shown[0]; if (old == null) asked[0] = 0; shown[0] = page }
    val flip = remember(old) { Animatable(0f) }
    LaunchedEffect(old) {
        if (old == null) return@LaunchedEffect
        if (asked[0] > 0) flip.animateTo(1f, tween(550, easing = CubicBezierEasing(.45f, 0f, .75f, 1f))) else flip.animateTo(1f, tween(560, easing = CubicBezierEasing(.2f, 0f, 0f, 1f)))
        asked[0] = 0; old = null
    }
    val go: (Int) -> Unit = { by -> if (old == null) { asked[0] = by; onTurn(by) } }
    val forward = asked[0] > 0

    Box(modifier.fillMaxWidth().padding(bottom = 4.dp)) {
        // The page under this one shows its edge.
        Box(Modifier.matchParentSize().offset(y = 4.dp).padding(start = 8.dp, end = 8.dp, top = 12.dp).background(c.card.part(if (dark) .70f else .88f, Color.Black), RoundedCornerShape(bottomStart = 18.dp, bottomEnd = 18.dp)))
        Box(Modifier.fillMaxWidth().graphicsLayer {
            val k = stage(clock.value, 0f, 550f)
            transformOrigin = TransformOrigin(.5f, 0f); cameraDistance = 5.6f; rotationX = -18f * (1f - k); translationY = 8.dp.toPx() * (1f - k); alpha = k
        }.drawBehind { if (dark) { val u = 1.dp.toPx(); drawRoundRect(c.line, Offset(-u / 2, -u / 2), Size(size.width + u, size.height + u), CornerRadius(22.5f * u), Stroke(u)) } }) {
            val card = remember { floatArrayOf(0f) }
            Box(Modifier.fillMaxWidth().onSizeChanged { card[0] = it.height.toFloat() }.raised(RoundedCornerShape(22.dp), if (dark) emptyList() else DESK_LOW, c.card)) {
                val back = old != null && !forward
                // Going back, the page that was there stays until the earlier one, swinging down, has covered it.
                if (back) Box(Modifier.matchParentSize().wrapContentHeight(Alignment.Top, unbounded = true)) { MonthPage(old!!, null, null, Modifier.clearAndSetSemantics { }, {}, {}, {}, {}, {}) }
                MonthPage(page, picked, clock, if (back) Modifier.swings({ card[0] / 2 }) { 90f * (1f - flip.value) } else Modifier, onPick, go, onBills, onSeeDay, onOpenBill)
                old?.takeIf { forward }?.let { MonthPage(it, null, null, Modifier.graphicsLayer {
                    val t = flip.value; alpha = if (t < .6f) 1f else 1f - (t - .6f) / .4f
                }.swings({ card[0] / 2 }) { val t = flip.value; if (t < .6f) 100f * t else 60f + 75f * (t - .6f) }.clearAndSetSemantics { }, {}, {}, {}, {}, {}) }
                // The corner that asks to be turned.
                val fold = c.card.part(.8f, Color.Black)
                Canvas(Modifier.align(Alignment.BottomEnd).size(34.dp)) {
                    drawPath(Path().apply { moveTo(size.width, 0f); lineTo(0f, size.height); lineTo(size.width, size.height); close() },
                        Brush.linearGradient(listOf(fold, c.card), Offset(size.width / 2, size.height / 2), Offset(size.width, size.height)))
                }
            }
        }
        Rings(Modifier.offset(y = (-12).dp)) { clock.value }
    }
}

/** Swings a page [angle] degrees up about its top edge, seen from in front of the middle of the card ([eye] below the top), 1400 away. */
private fun Modifier.swings(eye: () -> Float, angle: () -> Float) = drawWithContent {
    val a = angle() * (Math.PI / 180); val q = (sin(a) / 1400.dp.toPx()).toFloat()
    if (a < 1e-4) drawContent() else if (a < 1.5706) {
        val m = Matrix(); m[1, 0] = -size.width / 2 * q; m[1, 1] = cos(a).toFloat() - eye() * q; m[1, 3] = -q
        withTransform({ transform(m) }) { this@drawWithContent.drawContent() }
    }
}

@Composable private fun MonthPage(p: DeskPage, picked: String?, clock: Animatable<Float, *>?, modifier: Modifier, onPick: (DeskDay) -> Unit, onTurn: (Int) -> Unit, onBills: () -> Unit, onSeeDay: (DeskDay) -> Unit, onOpenBill: (DeskBill) -> Unit) {
    val c = Look.colors; val large = LocalConfiguration.current.let { it.fontScale > 1.4f || it.screenWidthDp / it.fontScale < 270 }   // letters too large for the names beside the title
    Column(modifier.fillMaxWidth().background(c.card).padding(start = 12.dp, end = 12.dp, top = 20.dp, bottom = 12.dp)) {
        Box(Modifier.fillMaxWidth().heightIn(min = 44.dp), contentAlignment = Alignment.Center) {
            // A long title (your own dates) is drawn smaller, so it never reaches the arrows.
            FitText(p.title, c.ink, 28.sp, Modifier.padding(horizontal = if (large) 44.dp else if (p.wholeMonth) 54.dp else 72.dp).semantics { heading() }, FontWeight.SemiBold, Look.text(28f, FontWeight.SemiBold, Look.fonts.title, line = 1.1.em, spacing = (-0.02f).em), TextAlign.Center, 0.4f)
            if (p.prev != null) Box(Modifier.align(Alignment.CenterStart)) { Arrow(p.prev.takeUnless { large }, p.prevLabel, false) { onTurn(-1) } }
            if (p.next != null) Box(Modifier.align(Alignment.CenterEnd)) { Arrow(p.next.takeUnless { large }, p.nextLabel, true) { onTurn(1) } }
        }
        Text(p.range, color = c.ink3, style = Look.text(12f), textAlign = TextAlign.Center, maxLines = 1, modifier = Modifier.fillMaxWidth().padding(top = 4.dp, bottom = 12.dp))
        Row(Modifier.fillMaxWidth().padding(bottom = 12.dp).clearAndSetSemantics { }, Arrangement.spacedBy(6.dp)) {
            WEEK.forEach { Text(if (large) it.take(1) else it, color = c.ink2, style = Look.text(12f, FontWeight.Medium), textAlign = TextAlign.Center, maxLines = 1, softWrap = false, modifier = Modifier.weight(1f)) }
        }
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            p.days.chunked(7).forEachIndexed { w, week -> Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(6.dp)) {
                week.forEachIndexed { i, d ->
                    Box(Modifier.weight(1f).height(44.dp).graphicsLayer { if (clock != null) { val k = stage(clock.value, 200f + (w * 7 + i) * 8f, 300f); alpha = k; translationY = -6.dp.toPx() * (1f - k) } }) {
                        // A box that starts to answer taps is made anew: changed in place, Android left its number out (23 and 24, turning back to November).
                        if (d.day.date != null) key(d.opens) { DayBox(d, i, picked == d.day.date) { onPick(d) } }
                    }
                }
            } }
        }
        Foot(p, picked, onBills, onSeeDay, onOpenBill)
    }
}

@Composable private fun Arrow(name: String?, label: String, right: Boolean, onClick: () -> Unit) {
    val c = Look.colors
    Row(Modifier.heightIn(min = 44.dp).widthIn(min = 44.dp).pressable(onClick = onClick).semantics { contentDescription = label }.padding(horizontal = 4.dp), Arrangement.spacedBy(2.dp, if (right) Alignment.End else Alignment.Start), Alignment.CenterVertically) {
        if (!right) LineIcon(LineIcons.LEFT, c.ink2, size = if (name == null) 20.dp else 14.dp)
        if (name != null) Text(name, color = c.ink2, style = Look.text(13f), maxLines = 1, softWrap = false, modifier = Modifier.clearAndSetSemantics { })
        if (right) LineIcon(LineIcons.RIGHT, c.ink2, size = if (name == null) 20.dp else 14.dp)
    }
}

/** "Today", "Wednesday 23 Dec". */
internal fun dayName(x: InsightsData.Day): String = if (x.today) "Today" else WEEK_LONG[Dates.daysBetween(weekStart(x.date!!), x.date)] + " " + dayMonth(x.date)

private fun spokenDay(d: DeskDay, weekday: Int): String {
    val x = d.day; val hidden = Privacy.hideBalance
    return WEEK_LONG[weekday] + " " + dayMonth(x.date!!) + (if (x.spent > 0) ", " + (if (hidden) "amount hidden" else money(x.spent) + " spent") else if (x.future) "" else ", nothing spent") +
        d.bills.joinToString("") { ", " + it.name + if (it.state == BillMarkState.PAID) " paid" else " due" } + (d.event?.let { ", $it" } ?: "") + if (x.today) ", today" else ""
}

@Composable private fun DayBox(d: DeskDay, weekday: Int, on: Boolean, onClick: () -> Unit) {
    val c = Look.colors; val x = d.day; val shape = RoundedCornerShape(12.dp)
    val todo = d.bills.firstOrNull { it.state != BillMarkState.PAID }
    val spoken = spokenDay(d, weekday)
    Box(Modifier.fillMaxWidth().height(44.dp).then(if (d.opens) Modifier.pressable(0.92f, onClick = onClick) else Modifier).semantics { contentDescription = spoken; if (d.opens) selected = on }, contentAlignment = Alignment.Center) {
        Box(Modifier.matchParentSize().then(if (x.shade > 0) Modifier.background(c.ink.part(SHADES[x.shade], c.card), shape) else Modifier).then(if (x.today || on) Modifier.border(2.dp, c.ink, shape) else Modifier))
        Text(x.number, color = if (x.shade > 0) c.ink else if (x.future) c.ink3 else c.ink2, style = Look.text(14f, if (x.today) FontWeight.Bold else if (x.shade == 4) FontWeight.SemiBold else FontWeight.Medium, even = true), modifier = Modifier.clearAndSetSemantics { })
        // The mark casts its shadow from behind an edge of card colour, so it stands clear of the day under it.
        if (todo != null) Box(Modifier.align(Alignment.TopEnd).offset(7.5.dp, (-7.5).dp).size(21.dp), contentAlignment = Alignment.Center) {
            if (!ZTheme.dark) Box(Modifier.size(18.dp).raised(RoundedCornerShape(5.dp), MARK_LOW, c.card))
            Box(Modifier.size(21.dp).background(c.card, RoundedCornerShape(6.5.dp))); Box(Modifier.size(18.dp).background(if (ZTheme.dark) c.key else c.card, RoundedCornerShape(5.dp)))
            LineIcon(todo.icon, if (todo.state == BillMarkState.LATE) c.warn else c.ink, size = 11.dp, stroke = 2f)
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable private fun Foot(p: DeskPage, picked: String?, onBills: () -> Unit, onSeeDay: (DeskDay) -> Unit, onOpenBill: (DeskBill) -> Unit) {
    val c = Look.colors; val hidden = Privacy.hideBalance; val still = rememberReduceMotion()
    val day = p.days.firstOrNull { picked != null && it.day.date == picked }
    Box(Modifier.fillMaxWidth().padding(top = 2.dp).height(1.dp).background(c.line))
    if (day == null && p.bills.isEmpty()) return
    val rise = if (still) 0 else 200
    AnimatedContent(day, transitionSpec = { (fadeIn(tween(rise, easing = Look.easeOut)) + slideInVertically(tween(rise, easing = Look.easeOut)) { if (targetState == null) 0 else it / 15 }) togetherWith fadeOut(tween(0)) }, contentKey = { it?.day?.date }, label = "foot") { d ->
        if (d == null) {
            val left = p.bills.filter { it.state != BillMarkState.PAID }
            val words = if (left.isEmpty()) "All paid" else "${left.size} to pay, " + if (hidden) HOME_MASK else money(left.sumOf { it.amount })
            val icons = left.ifEmpty { p.bills }.map { it.icon }.distinct().take(3)
            Row(Modifier.fillMaxWidth().heightIn(min = 60.dp).pressable(0.985f, onClick = onBills).semantics(mergeDescendants = true) { contentDescription = p.billWords + ", $words. Open Bills" }
                .padding(start = 4.dp, end = 4.dp, top = 12.dp, bottom = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f).clearAndSetSemantics { }) {
                    Text(p.billWords, color = c.ink, style = Look.text(15f, FontWeight.SemiBold))
                    Row(Modifier.padding(top = 2.dp)) {
                        Text(if (left.isEmpty()) "All paid" else "${left.size} to pay, ", color = c.ink2, style = Look.text(13f), maxLines = 1, softWrap = false)
                        if (left.isNotEmpty()) EyeText(9, money(left.sumOf { it.amount }), c.ink2, Look.text(13f, even = true))
                    }
                }
                Spacer(Modifier.width(12.dp))
                Row(Modifier.padding(end = 6.dp), Arrangement.spacedBy((-10).dp)) { icons.forEach {
                    Box(Modifier.background(c.card, RoundedCornerShape(10.dp)).padding(2.dp).size(28.dp).background(c.chip, RoundedCornerShape(8.dp)), contentAlignment = Alignment.Center) { LineIcon(it, c.ink, size = 14.dp) } } }
            }
        } else Row(Modifier.fillMaxWidth().heightIn(min = 60.dp).semantics { liveRegion = LiveRegionMode.Polite }.padding(start = 4.dp, end = 4.dp, top = 12.dp, bottom = 4.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(dayName(d.day), color = c.ink, style = Look.text(15f, FontWeight.SemiBold))
                FlowRow(Modifier.padding(top = 2.dp), Arrangement.spacedBy(6.dp)) {
                    if (d.day.spent > 0) { EyeText(9, money(d.day.spent), c.ink, Look.text(13f, FontWeight.SemiBold, even = true)); Text(plural(d.day.payments, "payment", "payments"), color = c.ink2, style = Look.text(13f)) }
                    d.bills.forEach { b -> Text(evenAmounts(b.name + when (b.state) { BillMarkState.PAID -> " paid"; BillMarkState.LATE -> " not paid"; else -> " " + (if (hidden) HOME_MASK else money(b.amount)) + " due" }), color = c.ink2, style = Look.text(13f)) }
                    if (d.event != null) Text(d.event, color = c.ink2, style = Look.text(13f))
                }
            }
            if (d.day.spent > 0 || !d.day.future) FootButton("See payments") { onSeeDay(d) } else d.bills.firstOrNull()?.let { b -> FootButton("Open bill") { onOpenBill(b) } }
        }
    }
}

@Composable private fun FootButton(text: String, onClick: () -> Unit) {
    val c = Look.colors
    Row(Modifier.height(40.dp).pressable(onClick = onClick).clip(RoundedCornerShape(22.dp)).background(c.ink).padding(horizontal = 12.dp), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
        Text(text, color = c.page, style = Look.text(14f, FontWeight.SemiBold), maxLines = 1, softWrap = false); LineIcon(LineIcons.RIGHT, c.page, size = 16.dp)
    }
}

@Composable private fun Rings(modifier: Modifier, clock: () -> Float) {
    Canvas(modifier.fillMaxWidth().padding(horizontal = 30.dp).height(26.dp)) {
        val u = 1.dp.toPx(); val step = (size.width - 8 * u) / 11
        for (i in 0 until 12) {
            val k = stage(clock(), 25f * i, 400f); if (k <= 0f) continue
            translate(i * step, -14 * u * (1f - k)) {
                drawLine(METAL_BACK, Offset(6.5f * u, 5.5f * u), Offset(6.5f * u, 12 * u), 2 * u, StrokeCap.Round, alpha = k)
                drawOval(Color.Black, Offset(.3f * u, 19.2f * u), Size(4.4f * u, 2.8f * u), alpha = .28f * k)
                val wire = Path().apply { moveTo(6.5f * u, 5.5f * u); cubicTo(6.5f * u, 2.3f * u, 1.5f * u, 2.3f * u, 1.5f * u, 5.5f * u); lineTo(1.5f * u, 18 * u); quadraticBezierTo(1.5f * u, 20.4f * u, 3 * u, 20.4f * u) }
                drawPath(wire, Color.Black, alpha = .12f * k, style = Stroke(2.2f * u, cap = StrokeCap.Round))
                drawPath(wire, Brush.horizontalGradient(0f to METAL[0], .45f to METAL[1], 1f to METAL[2], startX = 1.5f * u, endX = 6.5f * u), alpha = k, style = Stroke(2 * u, cap = StrokeCap.Round))
            }
        }
    }
}

// ---- longer periods ----

/** One month of a longer period: its days in small squares, and a dot when something you named happened in it. */
internal class MonthLine(val month: String, val label: String, val spoken: String, val days: List<InsightsData.Day>, val event: Boolean)
private val ROW_SHADES = floatArrayOf(.05f, .14f, .28f, .46f, .72f); private val KEY_SHADES = floatArrayOf(.09f, .20f, .38f, .66f)

@Composable internal fun MonthLines(lines: List<MonthLine>, modifier: Modifier = Modifier, onOpen: (String) -> Unit) {
    val c = Look.colors
    Column(modifier.fillMaxWidth()) {
        lines.forEach { m ->
            Row(Modifier.fillMaxWidth().heightIn(min = 44.dp).pressable(0.985f) { onOpen(m.month) }.semantics { contentDescription = m.spoken }, Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
                Text(m.label, color = c.ink2, style = Look.text(13f, FontWeight.Medium), maxLines = 1, softWrap = false, modifier = Modifier.width(48.dp).clearAndSetSemantics { })
                Canvas(Modifier.weight(1f).height(14.dp)) {
                    val u = 1.dp.toPx(); val w = (size.width - 2 * u * (m.days.size - 1)) / m.days.size; val r = CornerRadius(2 * u)
                    m.days.forEachIndexed { i, d ->
                        val o = Offset(i * (w + 2 * u), 0f)
                        if (d.future) drawRoundRect(c.line, o + Offset(u / 2, u / 2), Size(w - u, size.height - u), r, Stroke(u))
                        else drawRoundRect(if (d.today) c.accent else c.ink.part(ROW_SHADES[d.shade], c.page), o, Size(w, size.height), r)
                    }
                }
                Box(Modifier.width(8.dp)) { if (m.event) Box(Modifier.size(6.dp).background(c.ink, RoundedCornerShape(3.dp))) }
            }
        }
        Row(Modifier.padding(top = 16.dp).clearAndSetSemantics { }, Arrangement.spacedBy(3.dp), Alignment.CenterVertically) {
            Text("Less", color = c.ink3, style = Look.text(12f), modifier = Modifier.padding(end = 4.dp))
            KEY_SHADES.forEach { Box(Modifier.size(12.dp).background(c.ink.part(it, c.page), RoundedCornerShape(3.dp))) }
            Text("More", color = c.ink3, style = Look.text(12f), modifier = Modifier.padding(start = 4.dp))
        }
    }
}

/**
 * 3, 6 or 12 months as small calendars, two to a row (approved page, Insights): each day a square shaded by what was spent,
 * a tap on a month opens it. Newest first, as the month lines.
 */
@Composable internal fun SmallCalendars(lines: List<MonthLine>, modifier: Modifier = Modifier, onOpen: (String) -> Unit) {
    val c = Look.colors
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        lines.chunked(2).forEach { pair ->
            Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(12.dp)) {
                pair.forEach { m ->
                    Column(Modifier.weight(1f).raised(RoundedCornerShape(20.dp), c.low, c.card).pressable(0.98f, label = m.spoken) { onOpen(m.month) }.padding(12.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(m.label, color = c.ink, style = Look.text(14f, FontWeight.SemiBold), modifier = Modifier.weight(1f).clearAndSetSemantics { })
                            if (m.event) Box(Modifier.size(6.dp).background(c.ink, RoundedCornerShape(3.dp)))
                        }
                        val lead = m.days.firstOrNull()?.date?.let { (Dates.parse(it).get(java.util.Calendar.DAY_OF_WEEK) + 5) % 7 } ?: 0   // Monday first
                        val cells = List(lead) { null } + m.days
                        Canvas(Modifier.padding(top = 8.dp).fillMaxWidth().aspectRatio(7f / ((cells.size + 6) / 7)).clearAndSetSemantics { }) {
                            val gap = 2.dp.toPx(); val w = (size.width - 6 * gap) / 7; val r = CornerRadius(2.dp.toPx())
                            cells.forEachIndexed { i, d -> if (d != null) {
                                val o = Offset((i % 7) * (w + gap), (i / 7) * (w + gap))
                                if (d.future) drawRoundRect(c.line, o + Offset(gap / 4, gap / 4), Size(w - gap / 2, w - gap / 2), r, Stroke(1.dp.toPx()))
                                else drawRoundRect(if (d.today) c.accent else c.ink.part(ROW_SHADES[d.shade], c.page), o, Size(w, w), r)
                            } }
                        }
                    }
                }
                if (pair.size == 1) Spacer(Modifier.weight(1f))
            }
        }
    }
}

/** All time: the years, newest first, each with its months as lines (approved page, Insights: years, then a month, then a day). */
@Composable internal fun YearLines(lines: List<MonthLine>, modifier: Modifier = Modifier, onOpen: (String) -> Unit) {
    val c = Look.colors
    Column(modifier.fillMaxWidth()) {
        lines.groupBy { it.month.take(4) }.forEach { (year, months) ->
            Text(year, color = c.ink, style = Look.text(16f, FontWeight.SemiBold), modifier = Modifier.padding(top = 16.dp, bottom = 4.dp).semantics { heading() })
            MonthLines(months, onOpen = onOpen)
        }
    }
}
