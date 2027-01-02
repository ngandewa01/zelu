package com.koolicream.zelu

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.IntrinsicSize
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em

// Insights as the approved mock draws it (design/mock/final.html, Map layout), from numbers it is given. What a tap does is
// in InsightsTab; nothing here knows the app's state.

private fun amount(v: Double) = if (Privacy.hideBalance) HOME_MASK else money(v)

/** What the screen can be asked for. */
internal class InsightsActions(
    val period: () -> Unit, val step: (Int) -> Unit, val turnPage: (Int) -> Unit, val openMonth: (String) -> Unit,
    val category: (String) -> Unit, val shop: (String, Rect) -> Unit, val nameThem: () -> Unit, val closeCategory: () -> Unit, val payments: (String) -> Unit,
    val pickDay: (DeskDay) -> Unit, val seeDay: (DeskDay) -> Unit, val bill: (DeskBill) -> Unit, val bills: () -> Unit,
    val event: (InsightsData.Event, Rect) -> Unit, val events: (Rect) -> Unit, val add: () -> Unit, val readSms: () -> Unit)

/** How the page arrives: DROP the very first time, FADE when the period changes, STAY when only the calendar's page turns. */
internal enum class Arrival { DROP, FADE, STAY }

private const val ARRIVED = 700f

@Composable internal fun InsightsBody(n: InsightsNumbers, map: TileMap, shops: TileMap?, trend: InsightsData.Trend?, zoom: MapZoom, arrival: Arrival, pickedDay: String?, trendPick: Int?, onTrend: (Int) -> Unit, a: InsightsActions, modifier: Modifier = Modifier, /** The period stood there already, while the rest was worked out. */ headStood: Boolean = false,
                                 /** Each category's monthly limit, from Settings > Budget: drawn on its month bars. */ limits: Map<String, Double> = emptyMap()) {
    val still = rememberReduceMotion()
    val clock = remember { Animatable(if (still || arrival == Arrival.STAY) ARRIVED else 0f) }
    val key = n.period to arrival
    var played by remember { mutableStateOf<Any?>(if (still || arrival == Arrival.STAY) key else null) }
    LaunchedEffect(key) { if (still) return@LaunchedEffect; if (arrival != Arrival.STAY) clock.snapTo(0f); played = key; clock.animateTo(ARRIVED, tween((ARRIVED - clock.value).toInt(), easing = LinearEasing)) }
    /** The parts rise one after another the first time; a new period comes in as one. */
    fun Modifier.arrives(step: Int) = graphicsLayer {
        val t = if (still) ARRIVED else if (played == key || arrival == Arrival.STAY) clock.value else 0f
        val k = if (arrival == Arrival.DROP) stage(t, step * 45f, 320f) else stage(t, 0f, 280f)
        alpha = k; translationY = (if (arrival == Arrival.DROP) 8 else 6).dp.toPx() * (1f - k)
    }
    val began = remember { key }; val first = key == began
    Column(modifier.fillMaxWidth().testTag("insights")) {
        PeriodRow(n.name, n.view, a.period, a.step, if (headStood && first) Modifier else Modifier.arrives(1))
        if (n.empty) { Empty(Modifier.arrives(2), !n.young && n.view.canPrev, a); return@Column }
        // The first time, the map comes one frame ahead of what stands under it, so it needn't wait for all of the page to be made.
        var under by remember { mutableStateOf(arrival != Arrival.DROP || still) }
        LaunchedEffect(Unit) { if (!under) { withFrameNanos { }; under = true } }
        val open = zoom.open?.let { k -> n.spending.cats.firstOrNull { it.name == k } }
        Box(Modifier.fillMaxWidth().arrives(2)) { if (open == null || shops == null) Spacer(Modifier.height(16.dp)) else Crumb(open.name, a.closeCategory) }
        val opened = open != null && shops != null
        var restOpen by remember { mutableStateOf(false) }
        if (restOpen) LookSheet("The other categories", onDismiss = { restOpen = false }) { val go = sheetGo { restOpen = false }
            n.spending.cats.drop(MapEntries.BOXES - 1).forEach { o -> SheetRow(null, catName(o.name), paidTotal((o.spent * 100).toLong())) { go { a.category(o.name) } } } }
        SpendMapView(if (opened) shops!! else map, zoom, listOf(n.period, if (opened) open!!.name else null), Modifier.arrives(2)) { e, at ->
            when {
                e.key == MapEntries.UNNAMED_KEY && !opened -> a.nameThem()
                e.key == MapEntries.MORE_KEY && opened -> a.payments(open!!.name)
                e.key == MapEntries.MORE_KEY -> restOpen = true
                opened -> a.shop(e.key, at)
                else -> a.category(e.key)
            }
        }
        // What stands under the map changes with it, and rises in when it does.
        val fresh = remember { booleanArrayOf(true) }
        val below = remember(open?.name) { Animatable(if (fresh[0] || still) 1f else 0f).also { fresh[0] = false } }
        LaunchedEffect(below) { if (below.value < 1f) below.animateTo(1f, tween(300, easing = Look.easeOut)) }
        Column(Modifier.arrives(3).graphicsLayer { alpha = below.value; translationY = 8.dp.toPx() * (1f - below.value) }) {
            if (open != null && shops != null) OpenCategory(open, n, trend, trendPick, onTrend, a, limits[open.name] ?: 0.0)
            else if (under) {
                if (n.spending.unnamed > 0.5) NotNamedLine(n.spending, a.nameThem)
                CalendarPart(n, arrival == Arrival.DROP, pickedDay, a)
                EventsPart(n, a)
                MovedPart(n, a)
                if (n.young) Row(Modifier.padding(top = 32.dp), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
                    LineIcon(LineIcons.CALENDAR, Look.colors.ink2, size = 18.dp)
                    Text("Days, small payments and changes show after two weeks of payments", color = Look.colors.ink2, style = Look.text(14f))
                }
            }
        }
    }
}

/** Which days the page is about, and the arrows to the ones before and after. */
@Composable internal fun PeriodRow(name: String, view: HomeView, onPeriod: () -> Unit, onStep: (Int) -> Unit, modifier: Modifier = Modifier) {
    Row(modifier.fillMaxWidth(), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
        Box(Modifier.weight(1f)) {
            Row(Modifier.heightIn(min = 44.dp).pressable(0.98f, onClick = onPeriod).testTag("insights-period").semantics(mergeDescendants = true) { contentDescription = name + ", " + view.range + ", change period" }, Arrangement.spacedBy(6.dp), Alignment.CenterVertically) {
                Text(name, color = Look.colors.ink, style = Look.text(17f, FontWeight.SemiBold), maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false).clearAndSetSemantics { })
                LineIcon(LineIcons.DOWN, Look.colors.ink, size = 16.dp)
            }
        }
        StepArrows(view.prevLabel, view.nextLabel, view.canPrev, view.canNext, onStep = onStep)
    }
}

/** A section's name, 40 below what came before; [aside] is a quiet word at its right, [link] opens something. */
@Composable private fun Heading(title: String, gap: Int = 12, aside: String? = null, link: String? = null, onLink: (Rect) -> Unit = {}) {
    val c = Look.colors
    Row(Modifier.fillMaxWidth().padding(top = 40.dp, bottom = gap.dp).heightIn(min = 32.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
        Text(title, color = c.ink, style = Look.text(18f, FontWeight.SemiBold, Look.fonts.title), maxLines = 1, modifier = Modifier.semantics { heading() })
        if (aside != null) Text(aside, color = c.ink2, style = Look.text(13f), textAlign = TextAlign.End, maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
        if (link != null) { Spacer(Modifier.weight(1f)); Row(Modifier.offset(x = 8.dp).heightIn(min = 48.dp).growsFrom(0.97f, onClick = onLink).padding(horizontal = 8.dp), Arrangement.spacedBy(4.dp), Alignment.CenterVertically) {
            Text(link, color = c.ink, style = Look.text(14f, FontWeight.SemiBold), maxLines = 1); LineIcon(LineIcons.RIGHT, c.ink, size = 16.dp) } }
    }
}

@Composable private fun CalendarPart(n: InsightsNumbers, drop: Boolean, picked: String?, a: InsightsActions) {
    if (n.desk != null) {
        Heading("Calendar", gap = 32)
        DeskCalendar(n.desk, picked, drop, Modifier, a.pickDay, a.turnPage, a.bills, a.seeDay, a.bill)
    } else { Heading("Calendar", aside = n.aside)
        when (n.period.kind) { "3", "6", "12" -> SmallCalendars(n.lines, onOpen = a.openMonth); "all" -> YearLines(n.lines, onOpen = a.openMonth); else -> MonthLines(n.lines, onOpen = a.openMonth) } }
}

@Composable private fun EventsPart(n: InsightsNumbers, a: InsightsActions) {
    val more = n.allEvents.size > n.events.size
    if (n.events.isEmpty() && !more) return
    Heading("Events", link = if (more) "All ${n.allEvents.size}" else null) { a.events(it) }
    if (n.events.isEmpty()) Text("None in " + n.name.replaceFirstChar { if (n.period.kind == "m" || n.period.kind == "cus") it else it.lowercaseChar() }, color = Look.colors.ink2, style = Look.text(14f))
    else EventRows(n.events, a.event)
}

@Composable internal fun EventRows(list: List<InsightsData.Event>, onOpen: (InsightsData.Event, Rect) -> Unit) = RowCard {
    list.forEachIndexed { i, e ->
        val line = e.dates + ", " + plural(e.payments, "payment", "payments")
        LineRow(i > 0, InsightsNumbers.eventIcon(e), e.name, line, e.name + ", " + line + ", " + (if (Privacy.hideBalance) "amount hidden" else money(e.spent)), { onOpen(e, it) }) {
            EyeText(10 + i, money(e.spent), Look.colors.ink, Look.text(16f, FontWeight.SemiBold, even = true))
        }
    }
}

@Composable private fun MovedPart(n: InsightsNumbers, a: InsightsActions) {
    val against = n.against ?: return; val up = n.spending.riser; val down = n.spending.faller
    if (up == null && down == null) return
    val c = Look.colors
    Heading("Moved most", aside = against.short)
    RowCard {
        listOfNotNull(up, down).forEachIndexed { i, o ->
            LineRow(i > 0, LineIcons.ofCategory(o.name), catName(o.name), null, catName(o.name) + ", " + (if (Privacy.hideBalance) "amount hidden" else money(o.spent) + ", " + money(o.changeShown)) + (if (o === up) " more " else " less ") + "than " + if (against.long == "Usual") "usual" else "in " + against.long,
                { a.category(o.name) }, { EyeText(12 + i, money(o.spent), c.ink2, Look.text(14f, even = true)) }) { Change(o.changeShown, o === up, if (o === up) c.warn else c.moneyIn, 12 + i) }
        }
    }
}

/** A row of the white card: icon tile, name over a quiet line, and what it comes to. */
@Composable internal fun LineRow(divided: Boolean, icon: String, name: String, line: String?, spoken: String, onClick: (Rect) -> Unit, amount: @Composable () -> Unit = {}, end: @Composable () -> Unit) {
    val c = Look.colors
    Row(Modifier.fillMaxWidth().drawBehind { if (divided) drawRect(c.line, size = Size(size.width, 1.dp.toPx())) }.heightIn(min = 64.dp).growsFrom(onClick = onClick).semantics(mergeDescendants = true) { contentDescription = spoken }.padding(vertical = 8.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
        PageTile(icon); val large = LocalDensity.current.fontScale > 1.15f
        Column(Modifier.weight(1f).clearAndSetSemantics { }) {
            Text(name, color = c.ink, style = Look.text(16f, FontWeight.SemiBold, line = 1.3.em), maxLines = if (large) 2 else 1, overflow = TextOverflow.Ellipsis)
            Box(Modifier.padding(top = 2.dp)) { if (line != null) Text(line, color = c.ink2, style = Look.text(14f), maxLines = if (large) 2 else 1, overflow = TextOverflow.Ellipsis) else amount() }
        }
        Box(Modifier.clearAndSetSemantics { }) { end() }
    }
}

// ---- a category open on the map ----

@Composable private fun Crumb(name: String, onBack: () -> Unit) {
    val c = Look.colors
    Row(Modifier.fillMaxWidth().padding(top = 16.dp, bottom = 8.dp).heightIn(min = 48.dp), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
        Box(Modifier.size(44.dp).pressable(0.94f, onClick = onBack).semantics { contentDescription = "Back to all categories" }.raised(RoundedCornerShape(22.dp), c.low, c.card), contentAlignment = Alignment.Center) { LineIcon(LineIcons.LEFT, c.ink) }
        Row(horizontalArrangement = Arrangement.spacedBy(2.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.heightIn(min = 48.dp).pressable(onClick = onBack).padding(horizontal = 8.dp), contentAlignment = Alignment.Center) { Text("All", color = c.ink, style = Look.text(15f, FontWeight.SemiBold)) }
            LineIcon(LineIcons.RIGHT, c.ink, size = 16.dp)
            Text(catName(name), color = c.ink, style = Look.text(15f, FontWeight.SemiBold), maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.semantics { heading() })
        }
    }
}

@Composable private fun ColumnScope.OpenCategory(o: InsightsData.Cat, n: InsightsNumbers, trend: InsightsData.Trend?, picked: Int?, onTrend: (Int) -> Unit, a: InsightsActions, limit: Double = 0.0) {
    val c = Look.colors
    ThreeFigures(listOf("Spent" to amount(o.spent), "Share" to InsightsData.percent(o.share), if (o.usual != null && n.against != null) n.against.long to amount(Math.round(o.usual / 10) * 10.0) else "Payments" to "${o.payments}"), Modifier.padding(top = 24.dp))
    if (trend != null) {
        val now = MonthCycle.todayMonth()
        fun full(b: InsightsData.Bar) = InsightsNumbers.monthName(b.month.month!!, now)
        val caption = buildAnnotatedString {
            fun strong(t: String) = withStyle(SpanStyle(color = c.ink, fontWeight = FontWeight.SemiBold)) { append(t) }
            val b = picked?.let { trend.bars.getOrNull(it) }; val cur = trend.current
            if (b != null) { append(full(b) + ": "); strong(amount(b.spent)); if (b.current) append(" so far") }
            else if (cur != null) { append("Heading for "); strong(amount(Math.round(cur.heading / 100) * 100.0)); append(" this month") }
            else { append("Most in " + full(trend.peak) + ", "); strong(amount(trend.peak.spent)) }
        }
        MonthBars(trend.bars.map { MonthBar(MONTH_ABBR[it.month.month!!.substring(5, 7).toInt() - 1], it.spent, it.current, it.heading, full(it) + ", " + if (Privacy.hideBalance) "amount hidden" else money(it.spent)) },
            maxOf(trend.top, limit * 1.06), caption, picked, listOf(o.name, n.period), Modifier.padding(top = 24.dp), trend.usual,
            limit = limit, limitWord = if (limit > 0) (if (Privacy.hideBalance) "₹••" else chartMoney(limit)) + " limit" else null, onPick = onTrend)
    }
    Box(Modifier.padding(top = 32.dp).fillMaxWidth().height(48.dp).pressable { a.payments(o.name) }.clip(RoundedCornerShape(24.dp)).background(c.chip), contentAlignment = Alignment.Center) {
        Text("See " + catName(o.name) + " payments", color = c.ink, style = Look.text(16f, FontWeight.SemiBold), maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(horizontal = 16.dp))
    }
}

// ---- nothing yet ----

/** @param later payments exist in other months, so only this one is empty */
@Composable private fun Empty(modifier: Modifier, later: Boolean, a: InsightsActions) {
    val c = Look.colors; val shape = RoundedCornerShape(12.dp)
    @Composable fun block(m: Modifier) = Box(m.clip(shape).striped(c.chip, 6f).border(1.dp, c.line, shape))
    Column(modifier.fillMaxWidth().padding(top = 24.dp)) {
        BoxWithConstraints(Modifier.fillMaxWidth().height(186.dp).clearAndSetSemantics { }) {
            val one = (maxWidth - 12.dp) / 4
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                block(Modifier.width(one * 2).fillMaxHeight())
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) { block(Modifier.size(one, 110.dp)); block(Modifier.size(one, 110.dp)) }
                    block(Modifier.size(one * 2 + 6.dp, 70.dp))
                }
            }
        }
        Text("Insights start with your payments", color = c.ink, style = Look.text(22f, FontWeight.SemiBold, Look.fonts.head), modifier = Modifier.padding(top = 24.dp, bottom = 12.dp).semantics { heading() })
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Box(Modifier.height(44.dp).pressable(onClick = a.add).clip(RoundedCornerShape(22.dp)).background(c.ink).padding(horizontal = 16.dp), contentAlignment = Alignment.Center) { Text("Add a payment", color = c.page, style = Look.text(14f, FontWeight.SemiBold), maxLines = 1) }
            if (!later) Box(Modifier.height(44.dp).pressable(onClick = a.readSms).padding(horizontal = 12.dp), contentAlignment = Alignment.Center) { Text("Read bank SMS", color = c.ink, style = Look.text(14f, FontWeight.SemiBold), maxLines = 1) }
        }
    }
}

// ---- the pages events open ----

@Composable internal fun RowPageScope.EventContent(e: InsightsData.Event, onRow: (Row, Rect) -> Unit) {
    PageTitle(e.name, e.dates, Modifier.rises(0)) { PageTile(InsightsNumbers.eventIcon(e), 56.dp) }
    ThreeFigures(listOf("Spent" to amount(e.spent), "Payments" to "${e.payments}", "Days" to "${e.days}"), Modifier.rises(1).padding(top = 24.dp))
    RowCard(Modifier.rises(2).padding(top = 24.dp)) { e.rows.forEachIndexed { i, r -> DatedPayRow(r, i > 0, i < e.rows.lastIndex) { onRow(r, it) } } }
}

@Composable internal fun RowPageScope.AllEventsContent(all: List<InsightsData.Event>, onOpen: (InsightsData.Event, Rect) -> Unit) {
    PageTitle("Events", plural(all.size, "event", "events"), Modifier.rises(0))
    Box(Modifier.rises(1).padding(top = 24.dp)) { EventRows(all, onOpen) }
}

/** The time line's row with its day over the time, for a list that isn't split by day. */
@Composable private fun DatedPayRow(r: Row, up: Boolean, down: Boolean, onClick: (Rect) -> Unit) {
    val c = Look.colors; val into = r.direction == Dir.CREDIT; val unknown = !into && r.category == InsightsData.UNNAMED
    val name = niceName(r.counterparty?.takeIf { it.isNotBlank() } ?: catName(r.category)); val what = if (r.kind == Kind.REFUND) "Refund" else if (into) "Received" else catName(r.category)
    val sum = (if (into) "+" else "") + if (Privacy.hideBalance) HOME_MASK else moneyExact(r.amount)
    val today = Dates.today(); val day = when (r.date) { today -> "Today"; Dates.shiftDays(today, -1) -> "Yest."; else -> dayMonth(r.date) }; val time = TxnTime.label(r)
    Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min).heightIn(min = 72.dp).growsFrom(onClick = onClick).semantics(mergeDescendants = true) { contentDescription = "$name, $what, $day $time, " + if (Privacy.hideBalance) "amount hidden" else sum }, Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
        Column(Modifier.width(64.dp).clearAndSetSemantics { }, horizontalAlignment = Alignment.End) {
            Text(day, color = c.ink, style = Look.text(13f, FontWeight.SemiBold, line = 1.25.em), maxLines = 1, softWrap = false)
            Text(time, color = c.ink2, style = Look.text(13f, line = 1.25.em, even = true), maxLines = 1, softWrap = false)
        }
        Rail(Modifier, up, down)
        if (into || unknown) Box(Modifier.size(44.dp).background(if (into) c.ink else c.accent, RoundedCornerShape(14.dp)), contentAlignment = Alignment.Center) {
            if (into) LineIcon(LineIcons.MONEY_IN, c.page, size = 16.dp)
            else Text("?", color = c.onAccent, style = Look.text(15f, FontWeight.SemiBold, Look.fonts.figure), maxLines = 1, modifier = Modifier.clearAndSetSemantics { })
        } else ShopMark(name, 44.dp, 14.dp, 15f)
        Column(Modifier.weight(1f).padding(vertical = 8.dp).clearAndSetSemantics { }) {
            Text(name, color = c.ink, style = Look.text(16f, FontWeight.SemiBold, line = 1.3.em), maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(what, color = c.ink2, style = Look.text(14f), maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 2.dp))
        }
        Text(sum, color = if (into) c.moneyIn else c.ink, style = Look.text(16f, FontWeight.SemiBold, even = true), maxLines = 1, softWrap = false, modifier = Modifier.clearAndSetSemantics { })
    }
}

/** Payments still without a name, as one line under the map (approved page, Insights). */
@Composable private fun NotNamedLine(sp: InsightsData.Spending, onName: () -> Unit) {
    val c = Look.colors
    Row(Modifier.fillMaxWidth().padding(top = 12.dp).heightIn(min = 48.dp).pressable(0.98f, label = "Name them", onClick = onName).testTag("insights-not-named"), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
        Text("Not named", color = c.ask, style = Look.text(15f, FontWeight.SemiBold))
        Text(evenAmounts(paidTotal((sp.unnamed * 100).toLong()) + " in " + plural(sp.unnamedPayments, "payment", "payments")), color = c.ink2, style = Look.text(15f), modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
        LineIcon(LineIcons.RIGHT, c.ink3, size = 16.dp)
    }
}
