package com.koolicream.zelu

// Revamp Home: "Today" timeline. Payments on a time rail, newest first, with "N h quiet" for long gaps.
// A gold dot marks a payment that still needs a category. Then the privacy line.
// Shown on Home (revamp/HomePage.kt).

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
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

/** One row. [time] is already formatted ("1:05 PM"); [minute] is minutes since midnight, for the quiet gaps, or -1 when
 *  the time is not known. [unsorted] = no category yet ("What was this?"). [received] = money in (income, a refund, money
 *  borrowed), shown green with "+". [off] = switched off (kept out of every total): shown struck through and faded, so it
 *  can be found and switched back on. [brand] is the name a shop logo is looked up by. [picked] = ticked while picking. */
data class RecentPay(val id: Long, val name: String, val category: String, val amount: Double, val time: String, val minute: Int,
                     val unsorted: Boolean = false, val received: Boolean = false, val method: String = "",
                     val off: Boolean = false, val brand: String = "", val picked: Boolean = false)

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

/** The white card with the time rail: shared by Home's Today and each day on Payments. Payments uses the design's
 *  [compact] sizes and has no "N h quiet" lines ([quiet] off); [onLong] picks several payments at once. */
@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable internal fun RecentCard(today: List<RecentPay>, onPayment: (RecentPay) -> Unit, onLong: ((RecentPay) -> Unit)? = null,
                                    quiet: Boolean = true, compact: Boolean = false) {
    val rail = ZColor.Ink.copy(alpha = 0.15f)
    Column(Modifier.fillMaxWidth()
        .shadow(if (ZTheme.dark) 0.dp else 3.dp, RoundedCornerShape(24.dp), ambientColor = Color(0x14141414), spotColor = Color(0x14141414))
        .clip(RoundedCornerShape(24.dp)).background(ZColor.Card).padding(horizontal = if (compact) 8.dp else 12.dp, vertical = 4.dp)) {
        if (today.isEmpty()) Text("No payments yet today.", color = ZColor.Muted, fontSize = 14.sp, modifier = Modifier.padding(4.dp, 16.dp))
        today.forEachIndexed { i, p ->
            // A gap only between two payments whose times are both known: an unknown time is not midnight.
            if (quiet && i > 0 && p.minute >= 0 && today[i - 1].minute >= 0) {
                val m = today[i - 1].minute - p.minute
                if (m > 90) QuietGap(kotlin.math.round(m / 60f).toInt(), rail)
            }
            TimelineRow(p, i, first = i == 0, last = i == today.lastIndex, rail = rail, compact = compact, onLong = onLong?.let { { it(p) } }) { onPayment(p) }
        }
    }
}

@Composable private fun QuietGap(hours: Int, rail: Color) {
    Row(Modifier.fillMaxWidth().heightIn(min = 24.dp).height(androidx.compose.foundation.layout.IntrinsicSize.Min), verticalAlignment = Alignment.CenterVertically) {
        Spacer(Modifier.width(TimeW + 12.dp))
        androidx.compose.foundation.Canvas(Modifier.width(RailW).fillMaxHeight()) {
            var y = 0f; val dash = 3.dp.toPx()
            while (y < size.height) { drawRect(rail, androidx.compose.ui.geometry.Offset(0f, y), androidx.compose.ui.geometry.Size(size.width, dash)); y += dash * 2 }
        }
        Spacer(Modifier.width(12.dp))
        Text("$hours h quiet", color = ZColor.Muted, fontSize = 12.sp)
    }
}

/** The icon a payment shows in a list and on its own page, with its colour. */
internal fun payIcon(unsorted: Boolean, received: Boolean, category: String): Pair<PhIcon, Color> = when {
    unsorted -> PhMore.Question to Gold
    received -> RecentIn to InGreen
    else -> (PhMore.forCategory(category) ?: PhMore.Receipt) to catColor(category)
}

/** Money in, green: the same green for "Money in" at the top and "+₹2,000" on a row. */
internal val InGreen: Color get() = if (ZTheme.dark) Color(0xFF5BC48A) else Color(0xFF1E7A46)

/** "What was this?": the design's gold, darkened so small text reads at 4.5 to 1 on the card. */
internal val AskGold: Color get() = ZColor.AmberInk

/**
 * A payment's picture, the same in the list and on its page: the shop's own logo when Zelu has one, otherwise the
 * category's two-tone icon (black outline, colour fill) on a wash of its colour. [circle] for the payment page.
 */
@Composable internal fun PayMark(brand: String, icon: PhIcon, tint: Color, size: androidx.compose.ui.unit.Dp, iconSize: androidx.compose.ui.unit.Dp,
                                 circle: Boolean = false, play: Any? = null, delayMs: Int = 0) {
    val shape = if (circle) CircleShape else RoundedCornerShape(12.dp)
    if (brand.isNotBlank()) {
        payLogoFor(brand)?.let { logo ->
            Box(Modifier.size(size).clip(shape).background(Color.White).border(1.dp, ZColor.Line.copy(alpha = 0.6f), shape)) {
                androidx.compose.foundation.Image(androidx.compose.ui.res.painterResource(logo), null, Modifier.fillMaxSize(),
                    contentScale = androidx.compose.ui.layout.ContentScale.Crop)
            }
            return
        }
        BrandLogos.forName(brand)?.let { BrandTile(it, size, shape); return }
    }
    PhTile(icon, tint, PhMove.RISE, play = play, delayMs = delayMs, tileSize = size, iconSize = iconSize, corner = if (circle) size / 2 else 12.dp, once = true)
}

@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable private fun TimelineRow(p: RecentPay, index: Int, first: Boolean, last: Boolean, rail: Color, compact: Boolean,
                                    onLong: (() -> Unit)?, onTap: () -> Unit) {
    val (icon, tint) = payIcon(p.unsorted, p.received, p.category)
    val big = if (compact) 14.sp else 16.sp
    // The row grows with its text, and the rail grows with the row, so the line never breaks apart at large text.
    Row(Modifier.fillMaxWidth().height(androidx.compose.foundation.layout.IntrinsicSize.Min).heightIn(min = if (compact) 64.dp else 60.dp).zPress()
        .then(if (onLong != null) Modifier.combinedClickable(onLongClick = onLong, onLongClickLabel = "Pick several", onClick = onTap) else Modifier.clickable(onClick = onTap)),
        verticalAlignment = Alignment.CenterVertically) {
        // The design's widths: a 54 wide time, lined up on the left. Drawn smaller at large text rather than cut:
        // a cut "11:4" is a wrong time, and a lost AM or PM is noon or midnight.
        FitText(p.time, ZColor.Muted, if (compact) 11.5.sp else 11.5.sp, textAlign = if (compact) androidx.compose.ui.text.style.TextAlign.Start else androidx.compose.ui.text.style.TextAlign.End,
            style = androidx.compose.ui.text.TextStyle(fontFeatureSettings = "tnum"), modifier = Modifier.width(TimeW), minScale = 0.4f)
        Spacer(Modifier.width(if (compact) 4.dp else 6.dp))
        // The rail with its dot. The line runs right up to the dot and stops at the first and last one.
        androidx.compose.foundation.Canvas(Modifier.width(RailW + 8.dp).fillMaxHeight()) {
            val cx = size.width / 2; val cy = size.height / 2; val w = RailW.toPx()
            val top = if (first) cy else 0f; val bottom = if (last) cy else size.height
            if (bottom > top) drawRect(rail, androidx.compose.ui.geometry.Offset(cx - w / 2, top), androidx.compose.ui.geometry.Size(w, bottom - top))
            if (!compact) drawCircle(ZColor.Card, 9.dp.toPx(), androidx.compose.ui.geometry.Offset(cx, cy))
            drawCircle(if (p.unsorted) Gold else ZColor.Ink, (if (compact) 4.dp else 5.dp).toPx(), androidx.compose.ui.geometry.Offset(cx, cy))
        }
        Spacer(Modifier.width(if (compact) 8.dp else 6.dp))
        if (p.picked || Picking.active && onLong != null) PickBox(p.picked)
        else PayMark(p.brand, icon, tint, 44.dp, 22.dp, play = p.id, delayMs = 200 + index.coerceAtMost(4) * 50)
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f)) {
            val strike = if (p.off) androidx.compose.ui.text.style.TextDecoration.LineThrough else null
            Text(p.name, color = if (p.off) ZColor.Muted else ZColor.Ink, fontSize = big, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis,
                textDecoration = strike)
            when {
                p.off -> Text("Not counted", color = ZColor.Muted, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                p.unsorted -> Text("What was this?", color = AskGold, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, softWrap = false)
                else -> {
                    // A payment with no name is called by its category, so the second line doesn't say it again.
                    val second = listOf(if (p.name == p.category) "" else p.category, p.method).filter { it.isNotBlank() }.joinToString(" · ")
                    if (second.isNotBlank()) Text(second, color = ZColor.Muted, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        }
        Spacer(Modifier.width(10.dp))
        // The amount has its own column: never wider than about a third of the row, drawn smaller rather than cut or
        // broken in two when it is very large, so the payee's name always keeps its room.
        FitText(if (Privacy.hideBalance) Privacy.MASK else (if (p.received) "+" else "") + money(p.amount), color = if (p.off) ZColor.Muted else if (p.received) InGreen else ZColor.Ink,
            fontSize = big, fontWeight = FontWeight.SemiBold, style = androidx.compose.ui.text.TextStyle(fontFeatureSettings = "tnum",
                textDecoration = if (p.off) androidx.compose.ui.text.style.TextDecoration.LineThrough else null),
            modifier = Modifier.widthIn(max = 110.dp))
    }
}
