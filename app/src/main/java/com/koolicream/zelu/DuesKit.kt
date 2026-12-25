package com.koolicream.zelu

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathMeasure
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** The Dues page's one undo: "ICICI CC 8003 marked paid · Undo", shown above the tab bar by MainActivity. */
object DuesUndo {
    var shown by mutableStateOf<Pair<String, () -> Unit>?>(null)
    private var stamp = 0L
    fun show(text: String, undo: () -> Unit) { shown = text to undo; stamp = System.currentTimeMillis() }
    fun expired() = System.currentTimeMillis() - stamp > 4000
}

/** The dark pill with Undo. Lives in MainActivity's overlay box, above the nav bar. */
@Composable internal fun DuesUndoBar(modifier: Modifier = Modifier) {
    val s = DuesUndo.shown ?: return
    LaunchedEffect(s) { delay(4000); if (DuesUndo.shown === s) DuesUndo.shown = null }
    Row(modifier.heightIn(min = 48.dp).lift(zRound(24.dp), 3).clip(zRound(24.dp)).background(ZColor.Ink)
        .padding(start = 16.dp, end = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(s.first, color = ZColor.Paper, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, maxLines = 1,
            overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
        Text(androidx.compose.ui.res.stringResource(R.string.undo), color = ZColor.Paper.copy(alpha = 0.75f), fontSize = 14.sp,
            fontWeight = FontWeight.SemiBold, modifier = Modifier.clip(zRound(20.dp)).clickable { s.second(); DuesUndo.shown = null }
                .padding(horizontal = 12.dp, vertical = 14.dp))
    }
}

/** Three tabs in one white track; a dark pill slides under the chosen one. */
@Composable internal fun DuesSegment(labels: List<String>, selected: Int, onSelect: (Int) -> Unit) {
    val still = noMotion()
    BoxWithConstraints(Modifier.fillMaxWidth().zCard(zRound(24.dp)).padding(4.dp)) {
        val w = maxWidth / labels.size
        val x by animateDpAsState(w * selected, if (still) tween(0) else tween(280, easing = ZEaseOut), label = "seg")
        Box(Modifier.offset(x = x).width(w).height(40.dp).clip(zRound(20.dp)).background(ZColor.Ink))
        Row(Modifier.fillMaxWidth()) {
            labels.forEachIndexed { i, l ->
                Box(Modifier.weight(1f).height(40.dp).clip(zRound(20.dp)).clickable { onSelect(i) }.spoken(l), contentAlignment = Alignment.Center) {
                    Text(l, color = if (i == selected) ZColor.Paper else ZColor.Muted, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
                }
            }
        }
    }
}

/** The tinted top card: a label, one big number, and optional action, line and progress bar. */
@Composable internal fun DuesHero(label: String, amount: Double, sub: String? = null, subColor: Color = ZColor.InkSoft,
    bar: Float? = null, note: String? = null, action: (@Composable () -> Unit)? = null) {
    Column(Modifier.fillMaxWidth().padding(top = 16.dp).clip(zRound(24.dp))
        .background(lerp(ZColor.Card, ZColor.Accent, if (ZTheme.dark) 0.20f else 0.13f)).padding(horizontal = 16.dp, vertical = 24.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Top) {
            Column(Modifier.weight(1f)) {
                Text(label, color = ZColor.InkSoft, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                Spacer(Modifier.height(4.dp))
                FitText(money(amount), ZColor.Ink, 32f, FontWeight.Bold)
                if (note != null) Text(note, color = ZColor.InkSoft, fontSize = 13.sp)
            }
            if (action != null) { Spacer(Modifier.width(8.dp)); action() }
        }
        if (bar != null) {
            Spacer(Modifier.height(16.dp))
            Box(Modifier.fillMaxWidth().height(8.dp).clip(zRound(4.dp)).background(ZColor.Card.copy(alpha = 0.7f))) {
                Box(Modifier.fillMaxWidth(bar.coerceIn(0f, 1f)).fillMaxHeight().clip(zRound(4.dp)).background(ZColor.Income))
            }
        }
        if (sub != null) { Spacer(Modifier.height(if (bar != null) 8.dp else 4.dp)); Text(sub, color = subColor, fontSize = 13.sp) }
    }
}

/** The dark pill on the hero card ("Plan ₹21,248"), with a small dot when something waits behind it. */
@Composable internal fun HeroPill(text: String, dot: Boolean, onClick: () -> Unit) {
    Box {
        Box(Modifier.heightIn(min = 40.dp).lift(zRound(20.dp), 2).clip(zRound(20.dp)).background(ZColor.Ink).clickable { onClick() }
            .padding(horizontal = 16.dp), contentAlignment = Alignment.Center) {
            Text(text, color = ZColor.Paper, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
        }
        if (dot) Box(Modifier.align(Alignment.TopEnd).padding(top = 6.dp, end = 6.dp).size(8.dp).clip(CircleShape)
            .background(lerp(ZColor.Card, ZColor.Accent, 0.55f)))
    }
}

/** One shade of the theme colour per amount band: the bigger the day's dues, the darker its day. */
internal data class DueShade(val bg: Color, val fg: Color, val label: String)

internal fun dueShades(): List<DueShade> {
    val c = ZColor.Card; val a = ZColor.Accent
    return listOf(
        DueShade(lerp(c, a, 0.28f), ZColor.Ink, "under ₹1k"),
        DueShade(lerp(c, a, 0.50f), ZColor.Ink, "₹1k–10k"),
        DueShade(lerp(c, a, 0.85f), Color.White, "₹10k–50k"),
        DueShade(lerp(a, Color.Black, 0.35f), Color.White, "₹50k+"),
    )
}
internal fun shadeIndex(amount: Double) = when { amount < 1_000 -> 0; amount < 10_000 -> 1; amount < 50_000 -> 2; else -> 3 }

/** From today to the last due date: each day with a bill is filled with its shade and shows the amount. Tap a day to pick it. */
@Composable internal fun DueDayStrip(pending: List<Reminder>, today: String, selected: String, onSelect: (String) -> Unit) {
    val last = pending.maxOfOrNull { it.dueDate }?.takeIf { it >= today } ?: today
    val span = Dates.daysBetween(today, last).coerceIn(6, 120)
    val shades = dueShades()
    val scroll = rememberScrollState()
    Row(Modifier.fillMaxWidth().padding(top = 16.dp).horizontalScroll(scroll), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        for (i in 0..span) {
            val d = Dates.shiftDays(today, i)
            val due = pending.filter { it.dueDate == d }
            val sum = due.sumOf { it.amount }
            val sh = if (due.isNotEmpty()) shades[shadeIndex(sum)] else null
            val dayN = d.substring(8, 10).toInt()
            val top = when { i == 0 -> "Today"; dayN == 1 -> MONTH_ABBR[d.substring(5, 7).toInt() - 1]
                else -> listOf("Sun", "Mon", "Tue", "Wed", "Thu", "Fri", "Sat")[Dates.parse(d).get(java.util.Calendar.DAY_OF_WEEK) - 1] }
            val shape = zRound(16.dp)
            Column(Modifier.width(56.dp).heightIn(min = 80.dp).zCard(shape)
                .then(if (sh != null) Modifier.clip(shape).background(sh.bg) else Modifier)
                .then(if (d == selected) Modifier.border(2.dp, ZColor.Ink, shape) else Modifier)
                .clip(shape).clickable { onSelect(d) }.padding(vertical = 12.dp),
                horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
                val fg = sh?.fg ?: ZColor.Ink
                Text(top, color = if (sh != null) fg.copy(alpha = 0.8f) else ZColor.Muted, fontSize = 12.sp,
                    fontWeight = if (dayN == 1) FontWeight.Bold else FontWeight.SemiBold, maxLines = 1)
                Text(dayN.toString(), color = fg, fontSize = 17.sp, fontWeight = FontWeight.Bold)
                Text(if (due.isNotEmpty()) shortMoney(sum) else " ", color = fg, fontSize = 12.sp, fontWeight = FontWeight.Bold, maxLines = 1)
            }
        }
    }
    // The key lists only the shades in use.
    val used = pending.groupBy { it.dueDate }.values.map { shadeIndex(it.sumOf { r -> r.amount }) }.toSet().sorted()
    if (used.isNotEmpty()) Row(Modifier.padding(top = 8.dp, start = 4.dp), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
        used.forEach { i -> Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(8.dp).clip(CircleShape).background(shades[i].bg)); Spacer(Modifier.width(4.dp))
            Text(shades[i].label, color = ZColor.Muted, fontSize = 12.sp)
        } }
    }
}

/** One bill: a small shade square, name and details, the amount, and a round ✓. Ticking draws the check, pulses a ring,
 *  then hands over to [onTick] so the row leaves. */
@Composable internal fun DueRow(name: String, sub: String, amount: Double, shade: Color?, paid: Boolean,
    autopay: Boolean = false, onOpen: () -> Unit, onTick: () -> Unit) {
    val still = noMotion()
    val draw = remember { Animatable(if (paid) 1f else 0f) }
    var ticking by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val green = ZColor.Income
    val on = paid || ticking
    Row(Modifier.fillMaxWidth().padding(top = 8.dp).zCard(zRound(20.dp)).clickable { onOpen() }
        .padding(start = 16.dp, end = 8.dp, top = 16.dp, bottom = 16.dp), verticalAlignment = Alignment.CenterVertically) {
        if (shade != null) { Box(Modifier.align(Alignment.Top).padding(top = 4.dp).size(12.dp).clip(zRound(4.dp)).background(shade)); Spacer(Modifier.width(12.dp)) }
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(name, color = ZColor.Ink, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, maxLines = 2, overflow = TextOverflow.Ellipsis,
                    lineHeight = 19.sp, modifier = Modifier.weight(1f, fill = false))
                if (autopay) Text(androidx.compose.ui.res.stringResource(R.string.autopay_tag), color = ZColor.Muted, fontSize = 12.sp,
                    modifier = Modifier.padding(start = 8.dp))
            }
            if (sub.isNotBlank()) Text(sub, color = ZColor.Muted, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(top = 2.dp))
        }
        Spacer(Modifier.width(8.dp))
        Text(money(amount), fontFamily = ZStyle.num, color = if (ticking) ZColor.Muted else ZColor.Ink, fontSize = 15.sp, fontWeight = FontWeight.Bold, maxLines = 1)
        Spacer(Modifier.width(4.dp))
        val ring = remember { Animatable(0f) }
        val ringTint = green
        Box(Modifier.size(48.dp).clip(CircleShape).checkRow(paid) {
            if (paid) { onTick(); return@checkRow }
            if (ticking) return@checkRow
            ticking = true
            scope.launch {
                if (still) draw.snapTo(1f) else {
                    launch { ring.snapTo(0f); ring.animateTo(1f, tween(500, easing = ZEaseOut)) }
                    draw.animateTo(1f, tween(260, easing = ZEaseOut))
                    delay(240)
                }
                onTick(); ticking = false
            }
        }.spoken("Bill paid"), contentAlignment = Alignment.Center) {
            val bg = if (paid) lerp(ZColor.Card, green, 0.15f) else if (ticking) green else lerp(ZColor.Card, ZColor.Ink, 0.06f)
            val strokeOn = if (paid) green else Color.White
            val off = ZColor.Muted
            Canvas(Modifier.size(48.dp)) {
                val r = size.minDimension / 2
                if (ring.value in 0.01f..0.99f) drawCircle(ringTint.copy(alpha = 0.6f * (1 - ring.value)), radius = r * (0.8f + 0.25f * ring.value),
                    style = Stroke(2.dp.toPx()))
                drawCircle(bg, radius = r - 2.dp.toPx())
                val u = size.minDimension / 24f
                val p = Path().apply { moveTo(7.5f * u, 12.5f * u); lineTo(10.5f * u, 15.5f * u); lineTo(16.5f * u, 9f * u) }
                val st = Stroke(2.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
                if (!on) drawPath(p, off, style = st)
                else {
                    val m = PathMeasure(); m.setPath(p, false)
                    val seg = Path(); m.getSegment(0f, m.length * draw.value, seg, true)
                    drawPath(seg, strokeOn, style = st)
                }
            }
        }
    }
}
