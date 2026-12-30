package com.koolicream.zelu.ui.home

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.snapping.rememberSnapFlingBehavior
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.layout
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import com.koolicream.zelu.rules.Pace
import com.koolicream.zelu.ui.kit.Ic
import com.koolicream.zelu.ui.kit.Ico
import com.koolicream.zelu.ui.kit.LinkButton
import com.koolicream.zelu.ui.kit.SectionHeader
import com.koolicream.zelu.ui.kit.press
import com.koolicream.zelu.ui.theme.LocalPal
import com.koolicream.zelu.ui.theme.Skin
import com.koolicream.zelu.ui.theme.ZText
import com.koolicream.zelu.ui.theme.cssShadow
import com.koolicream.zelu.ui.theme.zStyle

/** The line under the chart for a closed month or a longer period. "#123" parts are bold amounts, "=123" plain ones. */
@Composable
fun PaceLine(pace: Pace, money: (Double) -> String) {
    val p = LocalPal.current
    Row(Modifier.fillMaxWidth().padding(top = 16.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Ic(if (pace.warn) Ico.trend else Ico.steady, if (pace.warn) p.warn else p.ink2, 20.dp, modifier = Modifier.padding(top = 1.dp))
        val text = buildAnnotatedString {
            pace.parts.forEach { s ->
                when {
                    s.startsWith("#") -> withStyle(SpanStyle(color = p.ink, fontWeight = FontWeight(600))) { append(money(s.drop(1).toDouble())) }
                    s.startsWith("=") -> append(money(s.drop(1).toDouble()))
                    else -> append(s)
                }
            }
        }
        ZText(text, zStyle(p.skin, 14f, p.ink2, lineHeight = 14f * 1.45f, tabular = true), Modifier.weight(1f))
    }
}

/** One payment on Home's timeline. */
class RecentItem(val id: String, val date: String, val time: String, val secs: Int, val name: String, val meta: String,
                 val amount: Double, val income: Boolean)

/** A line between payments: a new day ("Yesterday", "26 Dec") or a quiet stretch ("2 h quiet"). */
private sealed class Gap { class Day(val label: String) : Gap(); class Quiet(val hours: Int) : Gap() }

/** Recent: up to three payments on a timeline card. [none] shows the empty row of a Zelu with nothing added yet. */
@Composable
fun RecentSection(items: List<RecentItem>, more: Boolean, hand: Boolean, none: Boolean, today: String,
                  dayName: (String) -> String, money: (Double, Boolean) -> String, onSeeAll: () -> Unit, onRow: (String) -> Unit) {
    val p = LocalPal.current
    SectionHeader("Recent", if (more && !none) "See all" else null, onSeeAll)
    if (hand && !none) ZText("Added by you", zStyle(p.skin, 13f, p.ink2), Modifier.padding(bottom = 12.dp).layout { m, c ->
        val pl = m.measure(c); layout(pl.width, pl.height - 8.dp.roundToPx()) { pl.place(0, -8.dp.roundToPx()) } })
    val shape = RoundedCornerShape(28.dp)
    Column(Modifier.fillMaxWidth().cssShadow(p.e1, shape).clip(shape).background(p.surf).padding(horizontal = 12.dp, vertical = 8.dp)) {
        if (none) {
            Row(Modifier.fillMaxWidth().heightIn(min = 64.dp), verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                ZText("Today", zStyle(p.skin, 13f, p.ink2, align = TextAlign.End, tabular = true), Modifier.width(64.dp), maxLines = 1)
                TimelineDot(Modifier.width(16.dp).height(64.dp), first = true, last = true, hollow = true)
                ZText("Payments you add show here", zStyle(p.skin, 14f, p.ink2), Modifier.weight(1f))
            }
            return@Column
        }
        items.forEachIndexed { k, it ->
            val gap: Gap? = when {
                k == 0 -> if (it.date != today) Gap.Day(dayName(it.date)) else null
                items[k - 1].date != it.date -> Gap.Day(dayName(it.date))
                items[k - 1].secs >= 0 && it.secs >= 0 && items[k - 1].secs - it.secs >= 7200 -> Gap.Quiet((items[k - 1].secs - it.secs) / 3600)
                else -> null
            }
            if (gap != null) GapRow(gap)
            Row(Modifier.fillMaxWidth().heightIn(min = 72.dp).height(IntrinsicSize.Min).press(.985f) { onRow(it.id) }.padding(vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                ZText(it.time, zStyle(p.skin, 13f, p.ink2, align = TextAlign.End, tabular = true), Modifier.width(64.dp), maxLines = 1)
                TimelineDot(Modifier.width(16.dp).fillMaxHeight(), first = k == 0 && gap == null, last = k == items.size - 1, hollow = false)
                Box(Modifier.size(44.dp).clip(RoundedCornerShape(14.dp)).background(if (it.income) p.ink else p.chip), contentAlignment = Alignment.Center) {
                    if (it.income) Ic(Ico.incoming, p.bg, 16.dp)
                    else ZText(initials(it.name), zStyle(p.skin, 15f, p.ink, 600, 110f), maxLines = 1)
                }
                Column(Modifier.weight(1f)) {
                    ZText(it.name, zStyle(p.skin, 16f, p.ink, 600, lineHeight = 20.8f), maxLines = 1, ellipsis = true)
                    ZText(it.meta, zStyle(p.skin, 14f, p.ink2), Modifier.padding(top = 2.dp), maxLines = 1, ellipsis = true)
                }
                ZText(money(it.amount, it.income), zStyle(p.skin, 16f, if (it.income) p.pos else p.ink, 600, tabular = true), maxLines = 1)
            }
        }
    }
}

/** The timeline's line and dot: the line runs past the row's top and bottom (8 each way) except at the ends. */
@Composable
private fun TimelineDot(modifier: Modifier, first: Boolean, last: Boolean, hollow: Boolean) {
    val p = LocalPal.current
    Canvas(modifier) {
        val k = density; val cx = size.width / 2; val cy = size.height / 2
        val top = if (first) cy else -8 * k; val bot = if (last) cy else size.height + 8 * k
        if (top < bot) drawLine(p.line, Offset(cx, top), Offset(cx, bot), 2 * k)
        if (hollow) { drawCircle(p.surf, 5 * k, Offset(cx, cy)); drawCircle(p.ink3, 4 * k, Offset(cx, cy), style = Stroke(2 * k)) }
        else drawCircle(p.ink, 5 * k, Offset(cx, cy))
    }
}

@Composable
private fun GapRow(g: Gap) {
    val p = LocalPal.current
    Row(Modifier.fillMaxWidth().heightIn(min = 24.dp).height(IntrinsicSize.Min), verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        when (g) {
            is Gap.Day -> ZText(g.label, zStyle(p.skin, 13f, p.ink2, 500, align = TextAlign.End, tabular = true), Modifier.width(64.dp), maxLines = 1)
            is Gap.Quiet -> ZText("${g.hours} h quiet", zStyle(p.skin, 13f, p.ink3), Modifier.width(64.dp), maxLines = 1)
        }
        Canvas(Modifier.width(16.dp).fillMaxHeight().heightIn(min = 24.dp)) {
            val k = density
            drawLine(p.line, Offset(size.width / 2, 0f), Offset(size.width / 2, size.height), 2 * k,
                pathEffect = PathEffect.dashPathEffect(floatArrayOf(3 * k, 3 * k)))
        }
    }
}

/** A past month on Home: its payments live in Payments. */
@Composable
fun ClosedMonth(name: String, count: Int, onOpen: () -> Unit) {
    val p = LocalPal.current
    SectionHeader(name)
    Row(Modifier.fillMaxWidth().padding(vertical = 16.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
        Ic(Ico.list, p.ink2)
        ZText("All $count payments from this month are in Payments.", zStyle(p.skin, 14f, p.ink2), Modifier.weight(1f))
    }
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
        LinkButton("Open Payments", chevron = true, modifier = Modifier.layout { m, c -> val pl = m.measure(c); layout(pl.width, pl.height) { pl.place(8.dp.roundToPx(), 0) } }, onClick = onOpen)
    }
}

/** The mock's initials(): first letters of the first two words, letters only. */
fun initials(n: String): String {
    val w = n.replace(Regex("[^A-Za-z ]"), " ").trim().split(Regex("\\s+")).filter { it.isNotEmpty() }
    return ((w.getOrNull(0)?.first() ?: '?').toString() + (w.getOrNull(1)?.first()?.toString() ?: "")).uppercase()
}

/** One card in the bank carousel. [add] is the dashed "Add a bank" card. */
class BankCard(val key: String, val name: String, val sub: String, val tile: String, val balance: Double?, val foot: String, val add: Boolean = false)

/** The bank cards: swipe sideways, the first one in the hero colours, dots under them. */
@Composable
fun Wallet(cards: List<BankCard>, money: (Double) -> String, onCard: (BankCard) -> Unit) {
    val p = LocalPal.current
    if (cards.isEmpty()) return
    Spacer(Modifier.height(24.dp))
    val screenW = LocalConfiguration.current.screenWidthDp
    val cardW = minOf((screenW - 32) * .84f, 320f)
    val state = rememberLazyListState()
    val on by remember { derivedStateOf {
        val i = state.firstVisibleItemIndex; val off = state.firstVisibleItemScrollOffset
        val wpx = state.layoutInfo.visibleItemsInfo.firstOrNull()?.size ?: 1
        (i + if (off > wpx / 2) 1 else 0).coerceIn(0, cards.size - 1)
    } }
    // Full bleed: the row reaches the screen edges, its first card lines up with the page's 16 margin.
    LazyRow(Modifier.padding(top = 12.dp).requiredWidth(screenW.dp), state = state, flingBehavior = rememberSnapFlingBehavior(state),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 12.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        itemsIndexed(cards, key = { _, c -> c.key }) { k, c -> Leaf(c, hero = k == 0 && !c.add, width = cardW, money = money) { onCard(c) } }
    }
    if (cards.size > 1) Row(Modifier.fillMaxWidth().height(24.dp), horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
        verticalAlignment = Alignment.CenterVertically) {
        cards.indices.forEach { k ->
            val act = k == on
            Box(Modifier.size(6.dp).graphicsLayer { val s = if (act) 1.34f else 1f; scaleX = s; scaleY = s }.clip(CircleShape)
                .background(if (act && p.skin == Skin.CHIT) p.ink else p.dot))
        }
    }
}

@Composable
private fun Leaf(c: BankCard, hero: Boolean, width: Float, money: (Double) -> String, onClick: () -> Unit) {
    val p = LocalPal.current
    val shape = RoundedCornerShape(24.dp)
    val ink = if (hero) p.w1i else p.ink
    val sub = if (hero) p.mix(p.w1i, .72f) else p.ink2
    val trk = if (hero) p.mix(p.w1i, .16f) else p.mix(p.ink, .10f)
    val bg = when { c.add -> p.mix(p.surf, .55f); hero -> p.w1; else -> p.surf }
    Box(Modifier.width(width.dp)
        .then(if (c.add) Modifier else Modifier.cssShadow(p.e2, shape))
        .clip(shape).background(bg)
        .drawWithContent {
            val k = density
            if (!c.add) {
                // fine rings in the top right, fading out from the middle (the passbook's security print)
                val cx = size.width + 40 * k - 100 * k; val cy = -40 * k + 100 * k
                var r = 7.5f
                while (r < 100f) {
                    val m = when { r <= 42.4f -> 1f; r >= 99f -> 0f; else -> 1f - (r - 42.4f) / (99f - 42.4f) }
                    if (m > 0f) drawCircle(trk.copy(alpha = trk.alpha * .55f * m), r * k, Offset(cx, cy), style = Stroke(1 * k))
                    r += 8f
                }
            }
            // the stub's perforation down the left edge
            drawLine(trk, Offset(15 * k, 16 * k), Offset(15 * k, size.height - 16 * k), 2 * k,
                pathEffect = PathEffect.dashPathEffect(floatArrayOf(4 * k, 5 * k)))
            if (c.add) drawRoundRect(p.mix(p.ink, .28f), Offset(.75f * k, .75f * k),
                androidx.compose.ui.geometry.Size(size.width - 1.5f * k, size.height - 1.5f * k),
                androidx.compose.ui.geometry.CornerRadius(23.25f * k), style = Stroke(1.5f * k,
                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(4.5f * k, 3f * k))))
            drawContent()
        }
        .press(.98f, onClick = onClick)
        .padding(start = 32.dp, top = 16.dp, end = 16.dp, bottom = 16.dp)) {
        Column {
            Row(verticalAlignment = Alignment.Top, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Column(Modifier.weight(1f)) {
                    ZText(c.name, zStyle(p.skin, 16f, ink, 600, lineHeight = 22.4f), maxLines = 1, ellipsis = true)
                    ZText(c.sub, zStyle(p.skin, 13f, sub), Modifier.padding(top = 2.dp), maxLines = 1)
                }
                Box(Modifier.size(36.dp).clip(RoundedCornerShape(12.dp)).background(trk), contentAlignment = Alignment.Center) {
                    if (c.add) Ic(Ico.plus, ink, 16.dp) else ZText(c.tile, zStyle(p.skin, 13f, ink, 600, 110f), maxLines = 1)
                }
            }
            val bal = if (c.balance == null) "₹ —" else money(c.balance)
            val sz = (LocalConfiguration.current.screenWidthDp * .076f).coerceIn(26f, 30f)
            ZText(bal, zStyle(p.skin, sz, if (c.add) p.ink3 else ink, 600, p.figW, letterEm = -.01f, tabular = true),
                Modifier.padding(top = 26.dp), maxLines = 1)
            ZText(c.foot, zStyle(p.skin, 13f, sub), Modifier.padding(top = 12.dp), maxLines = 1, ellipsis = true)
        }
    }
}
