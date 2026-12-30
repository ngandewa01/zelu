package com.koolicream.zelu

// Revamp Home: "Today" timeline. Payments on a time rail, newest first, with "N h quiet" for long gaps.
// A gold dot marks a payment that still needs a category. Then the privacy line.
// Shown on Home (revamp/HomePage.kt).

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** One row. [time] is already formatted ("1:05 PM"); [minute] is minutes since midnight, for the quiet gaps.
 *  [unsorted] = no category yet ("What was this?"). [received] = money in, shown green with "+".
 *  [off] = switched off (kept out of every total): shown struck through and faded, so it can be found and switched back on. */
data class RecentPay(val id: Long, val name: String, val category: String, val amount: Double, val time: String, val minute: Int,
                     val unsorted: Boolean = false, val received: Boolean = false, val method: String = "",
                     val off: Boolean = false)

private val Gold = Color(0xFFC8A04E)
private val RecentIn by lazy { PhIcon(phVec("InT", "M168,192H64V88Z"), phVec("InL", "M197.66,58.34a8,8,0,0,0-11.32,0L116,128.69,69.66,82.34A8,8,0,0,0,56,88V192a8,8,0,0,0,8,8H168a8,8,0,0,0,5.66-13.66L127.31,140l70.35-70.34A8,8,0,0,0,197.66,58.34ZM72,184V107.31l38.34,38.34h0L148.69,184Z")) }
private val RailW = 2.dp; private val TimeW = 54.dp

@Composable
fun RecentSection(
    today: List<RecentPay>,
    onPayment: (RecentPay) -> Unit,
    onSeeAll: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier.fillMaxWidth()) {
        Row(Modifier.fillMaxWidth().padding(start = 4.dp, top = 32.dp, bottom = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("Today", color = ZColor.Ink, fontSize = 18.sp, letterSpacing = (-0.45).sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
            Box(Modifier.heightIn(min = 48.dp).clip(RoundedCornerShape(12.dp)).clickable(onClick = onSeeAll).buttonLabel("See all payments").padding(horizontal = 4.dp),
                contentAlignment = Alignment.Center) { Text("See all", color = ZColor.Ink, fontSize = 14.sp, fontWeight = FontWeight.SemiBold) }
        }
        RecentCard(today, onPayment)
    }
}

/** The white card with the time rail: shared by Home's Today and each day on Payments. */
@Composable internal fun RecentCard(today: List<RecentPay>, onPayment: (RecentPay) -> Unit) {
    val rail = ZColor.Ink.copy(alpha = 0.15f)
    Column(Modifier.fillMaxWidth()
        .shadow(if (ZTheme.dark) 0.dp else 3.dp, RoundedCornerShape(24.dp), ambientColor = Color(0x14141414), spotColor = Color(0x14141414))
        .clip(RoundedCornerShape(24.dp)).background(ZColor.Card).padding(horizontal = 12.dp, vertical = 4.dp)) {
        if (today.isEmpty()) Text("No payments yet today.", color = ZColor.Muted, fontSize = 14.sp, modifier = Modifier.padding(4.dp, 16.dp))
        today.forEachIndexed { i, p ->
            if (i > 0) {
                val m = today[i - 1].minute - p.minute
                if (m > 90) QuietGap(kotlin.math.round(m / 60f).toInt(), rail)
            }
            TimelineRow(p, i, first = i == 0, last = i == today.lastIndex, rail = rail) { onPayment(p) }
        }
    }
}

@Composable private fun QuietGap(hours: Int, rail: Color) {
    Row(Modifier.fillMaxWidth().height(24.dp), verticalAlignment = Alignment.CenterVertically) {
        Spacer(Modifier.width(TimeW + 12.dp))
        androidx.compose.foundation.Canvas(Modifier.width(RailW).fillMaxHeight()) {
            var y = 0f; val dash = 3.dp.toPx()
            while (y < size.height) { drawRect(rail, androidx.compose.ui.geometry.Offset(0f, y), androidx.compose.ui.geometry.Size(size.width, dash)); y += dash * 2 }
        }
        Spacer(Modifier.width(12.dp))
        Text("$hours h quiet", color = ZColor.Muted, fontSize = 12.sp)
    }
}

@Composable private fun TimelineRow(p: RecentPay, index: Int, first: Boolean, last: Boolean, rail: Color, onTap: () -> Unit) {
    val icon = when { p.unsorted -> PhMore.Question; p.received -> RecentIn; else -> PhMore.forCategory(p.category) ?: PhMore.Receipt }
    val card = ZColor.Card
    Row(Modifier.fillMaxWidth().heightIn(min = 60.dp).zPress().clickable(onClick = onTap), verticalAlignment = Alignment.CenterVertically) {
        // The design's widths: a 54 wide time, 10 between parts, so the name keeps its room.
        // Drawn smaller at large text rather than cut: a cut "11:4" is a wrong time, and a lost AM or PM is noon or midnight.
        FitText(p.time, ZColor.Muted, 11.5.sp, textAlign = androidx.compose.ui.text.style.TextAlign.End,
            style = androidx.compose.ui.text.TextStyle(fontFeatureSettings = "tnum"), modifier = Modifier.width(TimeW), minScale = 0.4f)
        Spacer(Modifier.width(10.dp - 4.dp))
        // rail with the dot; the line stops at the first and last dot
        androidx.compose.foundation.Canvas(Modifier.width(RailW + 8.dp).height(60.dp)) {
            val cx = size.width / 2; val cy = size.height / 2; val w = RailW.toPx()
            drawRect(rail, androidx.compose.ui.geometry.Offset(cx - w / 2, if (first) cy else 0f), androidx.compose.ui.geometry.Size(w, (if (last) cy else size.height) - (if (first) cy else 0f)))
            drawCircle(card, 9.dp.toPx(), androidx.compose.ui.geometry.Offset(cx, cy))
            drawCircle(if (p.unsorted) Gold else ZColor.Ink, 5.dp.toPx(), androidx.compose.ui.geometry.Offset(cx, cy))
        }
        Spacer(Modifier.width(10.dp - 4.dp))
        val tint = when { p.unsorted -> Gold; p.received -> (if (ZTheme.dark) Color(0xFF5BC48A) else Color(0xFF1E7A46)); else -> catColor(p.category) }
        PhTile(icon, tint, PhMove.RISE, play = p.id, delayMs = 300 + index * 50, tileSize = 44.dp, iconSize = 22.dp, corner = 12.dp)
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f)) {
            val strike = if (p.off) androidx.compose.ui.text.style.TextDecoration.LineThrough else null
            Text(p.name, color = if (p.off) ZColor.Muted else ZColor.Ink, fontSize = 16.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis,
                textDecoration = strike)
            Text(if (p.off) "Not counted" else if (p.unsorted) "What was this?" else if (p.method.isNotBlank()) p.category + " · " + p.method else p.category, color = ZColor.Muted, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        Spacer(Modifier.width(10.dp))
        // The amount has its own column: never wider than about a third of the row, drawn smaller rather than cut or
        // broken in two when it is very large, so the payee's name always keeps its room.
        FitText(if (Privacy.hideBalance) Privacy.MASK else (if (p.received) "+" else "") + money(p.amount), color = if (p.off) ZColor.Muted else if (p.received) (if (ZTheme.dark) Color(0xFF5BC48A) else Color(0xFF1E7A46)) else ZColor.Ink,
            fontSize = 16.sp, fontWeight = FontWeight.SemiBold, style = androidx.compose.ui.text.TextStyle(fontFeatureSettings = "tnum",
                textDecoration = if (p.off) androidx.compose.ui.text.style.TextDecoration.LineThrough else null),
            modifier = Modifier.widthIn(max = 110.dp))
    }
}

