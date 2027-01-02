package com.koolicream.zelu

// The card's page as approved on Jan 2: the card and its small round actions in a dark band at the top, then on the page what was
// spent this month with its month bars, the bill in one line, and where the money went. Each fact shows once.

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp

/** The page's parts sit 32dp in from each side; the band reaches both edges and up to the bar above it. */
internal fun Modifier.bleed(side: Dp = 32.dp, top: Dp = 8.dp): Modifier = layout { m, c ->
    val s = side.roundToPx(); val t = top.roundToPx()
    val p = m.measure(c.copy(minWidth = c.maxWidth + 2 * s, maxWidth = c.maxWidth + 2 * s))
    layout(c.maxWidth, (p.height - t).coerceAtLeast(0)) { p.place(-s, -t) }
}

/** The dark band: the card's face and its actions, the same in light and dark. */
@Composable internal fun CardBand(content: @Composable ColumnScope.() -> Unit) = Column(
    Modifier.fillMaxWidth().bleed().background(Look.colors.hero, RoundedCornerShape(bottomStart = 30.dp, bottomEnd = 30.dp))
        .padding(start = 32.dp, end = 32.dp, top = 16.dp, bottom = 20.dp), content = content)

/** Small round actions under the card, on the band. One with [PageAct.on] set reads as on. */
@Composable internal fun BandActs(acts: List<PageAct>) {
    val c = Look.colors
    Row(Modifier.fillMaxWidth().padding(top = 20.dp), Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally)) {
        acts.forEach { a -> key(a.icon) {
            Column(Modifier.width(76.dp).heightIn(min = 72.dp).pressable(0.94f, role = if (a.on == null) androidx.compose.ui.semantics.Role.Button else androidx.compose.ui.semantics.Role.Switch,
                label = a.label, onClick = a.run), horizontalAlignment = Alignment.CenterHorizontally) {
                Box(Modifier.size(48.dp).background(if (a.on == true) c.onHero else c.onHero.copy(alpha = 0.13f), CircleShape), contentAlignment = Alignment.Center) {
                    LineIcon(a.icon, if (a.on == true) c.hero else c.onHero, size = 22.dp) }
                Text(a.label, color = c.onHero.copy(alpha = 0.8f), style = Look.text(12f, FontWeight.Medium), maxLines = 1, softWrap = false, modifier = Modifier.padding(top = 6.dp))
            }
        } }
    }
}

/** What a card's payments add up to in each of the last [n] months, the one under way last. */
private fun monthTotals(s: AppState, card: CreditCard, n: Int): List<Double> {
    val own = spendRowsOf(s).filter { card.owns(it.account) }; val now = Dates.todayMonth()
    return (n - 1 downTo 0).map { k -> val (a, b) = MonthCycle.range(Dates.shiftMonth(now, -k)); own.sumOf { if (it.date in a..b) InsightsData.counted(it) else 0.0 } }
}

/** Spent this month, how it compares with last month, and small bars for the months before. */
@Composable internal fun SpendHead(s: AppState, card: CreditCard, own: Double?, still: Boolean, onLimit: () -> Unit) {
    val c = Look.colors; val month = Dates.monthLong(Dates.todayMonth()).substringBefore(' ')
    val bars = remember(card, s.rows, s.excludeEmi) { monthTotals(s, card, 7).toMutableList().also { it[it.lastIndex] = card.spent } }
    val last = bars[bars.lastIndex - 1]; val prevName = Dates.monthLong(Dates.shiftMonth(Dates.todayMonth(), -1)).substringBefore(' ')
    val vs = when {
        Privacy.hideBalance -> null
        card.spent < 0.5 && last > 0.5 -> billAmount(last) + " in $prevName"
        last < 0.5 -> null
        else -> { val d = (card.spent - last) / last; val p = Math.round(kotlin.math.abs(d) * 100)
            when { p == 0L -> "The same as $prevName"
                p > 200 -> money(card.spent - last) + " more than $prevName"
                else -> "$p% " + (if (d < 0) "less" else "more") + " than $prevName" } }
    }
    Column(Modifier.fillMaxWidth().padding(top = 24.dp).testTag("card-spent")) {
        Text("Spent in $month", color = c.ink2, style = Look.text(14f))
        Row(Modifier.fillMaxWidth().padding(top = 2.dp), Arrangement.spacedBy(12.dp), Alignment.Bottom) {
            Column(Modifier.weight(1f)) {
                FitText(if (Privacy.hideBalance) HOME_MASK else money(card.spent), c.ink, 34.sp, Modifier.lineHigh(36f), style = Look.text(34f, FontWeight.SemiBold, Look.fonts.figure, line = 1.em, spacing = (-0.02f).em))
                if (vs != null) Text(evenAmounts(vs), color = if (card.spent > 0.5 && card.spent < last) c.moneyIn else c.ink2, style = Look.text(13f, if (card.spent > 0.5 && card.spent < last) FontWeight.SemiBold else FontWeight.Normal), modifier = Modifier.padding(top = 4.dp))
            }
            val top = bars.maxOrNull()?.takeIf { it > 0.5 }
            if (top != null) Row(Modifier.height(56.dp).clearAndSetSemantics { }, Arrangement.spacedBy(5.dp), Alignment.Bottom) {
                bars.forEachIndexed { i, v -> val now = i == bars.lastIndex
                    val h by animateFloatAsState((v / top).toFloat().coerceIn(if (now) 0.05f else 0.06f, 1f), tween(if (still) 0 else 520, easing = Look.easeOut), label = "bar")
                    Box(Modifier.width(9.dp).fillMaxHeight(h).background(if (now) c.accent else c.chip, RoundedCornerShape(topStart = 3.dp, topEnd = 3.dp, bottomStart = 1.dp, bottomEnd = 1.dp)))
                }
            }
        }
        if (own != null) {
            val ends = MonthCycle.range(Dates.todayMonth()).second; val again = homeDay(Dates.shiftDays(ends, 1))
            val v = LimitView(own, card.spent); val part by animateFloatAsState(v.part, tween(if (still) 0 else 520, easing = Look.easeOut), label = "limit")
            Column(Modifier.fillMaxWidth().padding(top = 16.dp).pressable(0.985f, label = "Change your limit", onClick = onLimit)) {
                Row(Modifier.fillMaxWidth()) {
                    Text(evenAmounts(if (v.over) billAmount(-v.left) + " over your limit" else billAmount(v.left) + " left of your " + billAmount(own)), color = if (v.over) c.warn else c.ink2,
                        style = Look.text(13f, if (v.over) FontWeight.SemiBold else FontWeight.Normal), modifier = Modifier.weight(1f))
                    Text("Starts again $again", color = c.ink3, style = Look.text(13f), maxLines = 1, softWrap = false)
                }
                Box(Modifier.fillMaxWidth().padding(top = 6.dp).height(8.dp).background(c.chip, RoundedCornerShape(4.dp))) {
                    if (part > 0f) Box(Modifier.fillMaxHeight().fillMaxWidth(part).background(if (v.over) c.warn else c.ink, RoundedCornerShape(4.dp))) }
            }
        }
        if (card.cats.isEmpty()) Text("Nothing spent on this card in $month yet.", color = c.ink2, style = Look.text(14f),
            modifier = Modifier.fillMaxWidth().padding(top = 18.dp).raised(RoundedCornerShape(20.dp), c.low, c.card).padding(16.dp))
    }
}

/** The bill in one line, with the one thing to do about it. */
@Composable internal fun BillLine(s: AppState, f: BillFace, today: String) {
    val c = Look.colors; val b = f.bill; val paid = f.line.paid; val late = !paid && b.dueDate < today
    Row(Modifier.fillMaxWidth().padding(top = 18.dp).raised(RoundedCornerShape(20.dp), c.low, c.card).padding(start = 16.dp, end = 12.dp, top = 12.dp, bottom = 12.dp),
        Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(evenAmounts(if (paid) pageWhen(f.line, today) else billAmount(b.amount) + " due " + homeDay(b.dueDate)), color = if (late) c.warn else c.ink, style = Look.text(15f, FontWeight.SemiBold))
            val sub = listOfNotNull(b.minAmount?.takeIf { !paid }?.let { "Minimum " + billAmount(it) }, f.from?.let { "from " + payAccountFull(it) }).joinToString(", ").replaceFirstChar { it.uppercase() }
            if (sub.isNotBlank()) Text(evenAmounts(sub), color = c.ink2, style = Look.text(13f), maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 2.dp))
        }
        if (BillsUi.off == 0) Box(Modifier.heightIn(min = 40.dp).background(if (paid) c.chip else c.ink, RoundedCornerShape(20.dp)).pressable(0.95f) { s.payBill(f, !paid) }.padding(horizontal = 16.dp),
            contentAlignment = Alignment.Center) { Text(if (paid) "Paid" else "Mark paid", color = if (paid) c.ink else c.page, style = Look.text(14f, FontWeight.SemiBold), maxLines = 1, softWrap = false) }
    }
}

/** Where the card's money went this month: each category with its payments, amount and share. */
@Composable internal fun CardCats(s: AppState, card: CreditCard) {
    if (card.cats.isEmpty()) return
    val c = Look.colors; val (a, b) = remember { MonthCycle.range(Dates.todayMonth()) }
    val counts = remember(card, s.rows, s.excludeEmi) { spendRowsOf(s).filter { card.owns(it.account) && it.date in a..b && InsightsData.counted(it) > 0 }.groupingBy { it.category }.eachCount() }
    var all by androidx.compose.runtime.remember(card.key) { androidx.compose.runtime.mutableStateOf(false) }
    val shown = if (all || card.cats.size <= 5) card.cats else card.cats.take(4)
    SectionHeading("Categories", if (!all && card.cats.size > 5) "See all" else null) { all = true }
    shown.forEach { x -> val n = counts[x.name] ?: 0; val name = catName(x.name)
        Row(Modifier.fillMaxWidth().padding(bottom = 8.dp).raised(RoundedCornerShape(18.dp), c.low, c.card).padding(horizontal = 12.dp, vertical = 10.dp)
            .semantics(mergeDescendants = true) { contentDescription = "$name, " + plural(n, "payment", "payments") + ", " + (if (Privacy.hideBalance) "amount hidden" else money(x.spent)) + ", " + InsightsData.percent(x.share) },
            Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
            IconTile(LineIcons.ofCategory(x.name), size = 40.dp)
            Column(Modifier.weight(1f).clearAndSetSemantics { }) {
                Text(name, color = c.ink, style = Look.text(15f, FontWeight.SemiBold), maxLines = 1, overflow = TextOverflow.Ellipsis)
                if (n > 0) Text(plural(n, "payment", "payments"), color = c.ink2, style = Look.text(12f), modifier = Modifier.padding(top = 1.dp))
            }
            Column(Modifier.clearAndSetSemantics { }, horizontalAlignment = Alignment.End) {
                Text(billAmount(x.spent), color = c.ink, style = Look.text(15f, FontWeight.SemiBold, even = true), maxLines = 1, softWrap = false)
                Text(InsightsData.percent(x.share), color = c.ink3, style = Look.text(12f), textAlign = TextAlign.End, modifier = Modifier.padding(top = 1.dp))
            }
        }
    }
}
