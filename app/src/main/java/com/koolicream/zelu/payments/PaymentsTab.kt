@file:OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class, ExperimentalLayoutApi::class)

package com.koolicream.zelu

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.PathMeasure
import androidx.compose.ui.graphics.PathOperation
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInParent
import androidx.compose.foundation.layout.offset

// Payments, exactly as in the approved mock (design/mock/final.html, layout Timeline): the shared period and its figure, the
// payments that still need a name, a bar for every day, the category chips with search and filter, then every payment by day.

/** A column of the strip: a day, or a month in a longer period. */
internal class StripColumn(val from: String, val to: String, val paise: Long, val future: Boolean, val top: String, val bottom: String, val name: String, val today: Boolean)

/** The strip for a period: its days, or its months when it is longer. */
internal fun stripColumns(chart: HomeChart, picked: List<PayItem>, moneyIn: Boolean, today: String): List<StripColumn> = when (chart) {
    is DayChart -> stripDays(chart.start, chart.end, picked, moneyIn, today).map { StripColumn(it.date, it.date, it.paise, it.future, weekday(it.date).take(1), it.date.takeLast(2).toInt().toString(), homeDay(it.date), it.date == today) }
    is MonthChart -> {
        val sums = HashMap<String, Long>(); for (i in picked) MonthCycle.monthOf(i.date).let { m -> sums[m] = (sums[m] ?: 0) + (if (moneyIn) i.into else i.out) }
        val months = Analytics.monthsUpTo(MonthCycle.monthOf(minOf(chart.to, today)), chart.points.size)
        months.map { m -> val v = (sums[m] ?: 0).coerceAtLeast(0); val (a, b) = MonthCycle.range(m)
            StripColumn(a, b, v, false, MONTH_ABBR[m.substring(5, 7).toInt() - 1], "’" + m.substring(2, 4), payMonth(m, today), false) }
    }
}

@Composable internal fun PaymentsTab(s: AppState, modifier: Modifier = Modifier) {
    val c = Look.colors; val today = Dates.today(); val scope = rememberCoroutineScope()
    val numbers = remember(s.rows, s.excludeEmi, s.monthlyBudget, s.smsOk, today, MonthCycle.rule) {
        HomeNumbers(spendByDay(spendRowsOf(s)), s.monthlyBudget, today, s.rows.minOfOrNull { it.date }, s.smsOk) }
    val period = s.homePeriod
    val v = remember(numbers, period) { numbers.view(period) }
    val (from, to) = remember(v) { when (val ch = v.chart) { is DayChart -> ch.start to ch.end; is MonthChart -> ch.from to ch.to } }
    val all = rememberPayItems(s); val accounts = rememberPayAccounts(s); val people = rememberPeople(s)
    val pick = PayNav.pick
    remember(s) { s.readLater() }
    val inPeriod = remember(all, from, to) { all.filter { it.date in from..to } }
    val totals = remember(inPeriod) { payTotals(inPeriod) }
    // A search looks through every month; everything else stays in the period on screen.
    val searched = pick.query.isNotBlank(); val source = if (searched) all else inPeriod; val notes = Notes.byId
    val words by produceState<Map<String, String>?>(null, all, notes, PayNav.searching) { value = if (PayNav.searching) withContext(Dispatchers.Default) { searchWords(all) { notes[it] } } else null }
    val shown = remember(source, pick, people, notes, words) { payPicked(source, pick, people, words) { id -> notes[id] } }
    val shownHere = remember(shown, searched, from, to) { if (searched) shown.filter { it.date in from..to } else shown }
    val days = remember(shown, pick.largestFirst) { if (pick.largestFirst) emptyList() else payDays(shown) }
    val moneyIn = pick.chip == MONEY_IN
    val strip = remember(v.chart, shownHere, moneyIn, today) { stripColumns(v.chart, shownHere, moneyIn, today) }
    val unnamed = remember(inPeriod) { inPeriod.filter { it.unnamed } }
    val nothingYet = all.isEmpty()

    var periodOpen by remember { mutableStateOf(false) }; var filterOpen by remember { mutableStateOf(false) }
    val askSms = rememberSmsAsk(s)
    val list = rememberLazyListState()
    var barHeight by remember { mutableIntStateOf(0) }
    var column by remember(from, to) { mutableIntStateOf(strip.indexOfLast { !it.future }) }
    var moving by remember { mutableStateOf(false) }
    // A day that is new to the list after a change fades up. Not by animateItem: its fade makes the whole list blink after every jump.
    val before = remember { arrayOf<Set<String>?>(null) }
    var fresh by remember(days) { val now = days.mapTo(HashSet()) { it.date }; val was = before[0]; before[0] = now; mutableStateOf<Set<String>>(if (was == null) emptySet() else now - was) }
    LaunchedEffect(days) { delay(500); fresh = emptySet() }
    // The figure counts up and the bars grow once, not each time they come back into view.
    val nothingMoves = noMotion(); val count = remember { PayCount() }; val grown = remember { Animatable(if (nothingMoves) 1f else 0f) }
    var flash by remember { mutableStateOf<String?>(null) }
    var arriving by remember { mutableStateOf(true) }
    LaunchedEffect(Unit) { delay(900); arriving = false }
    // The parts before the first day in the list; the days follow, one item each.
    val hand = !s.smsOk
    val lead = if (nothingYet) 1 else 4 + (if (pick.query.isNotBlank()) 1 else 0)

    val density = LocalDensity.current
    fun jump(col: StripColumn, i: Int) {
        column = i
        // By size there are no days to go to: back to newest first.
        val byDay = if (pick.largestFirst) { PayNav.pick = pick.copy(largestFirst = false); payDays(payPicked(source, pick.copy(largestFirst = false), people, words) { id -> notes[id] }) } else days
        val at = byDay.indexOfFirst { it.date in col.from..col.to }
        if (at < 0) { s.message = LookMessage("Nothing on " + col.name + if (pick.narrows) " with this filter" else ""); return }
        scope.launch {
            moving = true
            withFrameNanos { }
            val up = with(density) { 16.dp.roundToPx() } - barHeight
            if (kotlin.math.abs(list.firstVisibleItemIndex - (lead + at)) > 12) list.scrollToItem((lead + at - 6).coerceAtLeast(0))
            list.animateScrollToItem(lead + at, up)
            flash = byDay[at].date
            delay(120); moving = false
        }
    }
    // The bar of the first day in view lights up while the list scrolls. Back at the very top it is the last day again.
    LaunchedEffect(list, strip, days, lead) {
        snapshotFlow { if (list.firstVisibleItemIndex == 0 && list.firstVisibleItemScrollOffset == 0) TOP
            else list.layoutInfo.visibleItemsInfo.firstOrNull { it.key is String && (it.key as String).startsWith("d:") && it.offset + it.size > barHeight + 4 }?.key as String? }
            .distinctUntilChanged().collect { k -> if (k != null && !moving) (if (k == TOP) strip.indexOfLast { !it.future } else strip.indexOfFirst { k.drop(2) in it.from..it.to }).let { if (it >= 0) column = it } }
    }
    LaunchedEffect(PayNav.day, days) { PayNav.day?.let { d -> val i = strip.indexOfFirst { d in it.from..it.to }; PayNav.day = null; if (i >= 0) jump(strip[i], i) } }
    // Another period starts at the top.
    val periodSeen = remember { arrayOf(period) }
    LaunchedEffect(period) {
        if (periodSeen[0] == period) return@LaunchedEffect
        // On the way up the strip must not follow the days that pass: it stands on the last day.
        periodSeen[0] = period; moving = true; column = strip.indexOfLast { !it.future }
        try { list.scrollToItem(0); withFrameNanos { }; withFrameNanos { } } finally { moving = false }
    }
    // Taken up a moment after the screen is there, so it comes before the tabs' own Back also when the screen is made anew with the search open.
    var backCloses by remember { mutableStateOf(false) }; LaunchedEffect(PayNav.searching) { backCloses = PayNav.searching }
    if (backCloses) BackHandler { closeSearch() }
    // While you type, the search field stands under the top bar with what it finds right below it, clear of the keyboard.
    KeyboardOver()
    var inField by remember { mutableStateOf(false) }; val typing = PayNav.searching && inField
    LaunchedEffect(typing) { if (typing) { withFrameNanos { }; if (list.firstVisibleItemIndex < TOOLS) list.animateScrollToItem(TOOLS) } }
    LaunchedEffect(pick.query) { if (typing && list.firstVisibleItemIndex > TOOLS) list.scrollToItem(TOOLS) }

    Box(modifier.fillMaxSize().testTag("payments").semantics { paneTitle = "Payments" }) {
        LazyColumn(Modifier.fillMaxSize(), list, contentPadding = PaddingValues(bottom = (if (sideways()) 24.dp else 136.dp) + WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding())) {
            item(key = "head") {
                Column(Modifier.padding(horizontal = 16.dp).riseIn(0, arriving)) {
                    Spacer(Modifier.height(16.dp))
                    PayPeriodButton(v) { periodOpen = true }
                    PayFigure(totals.spent, v, count) { s.showOnHome(numbers.step(period, it)) }
                    @OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
                    androidx.compose.foundation.layout.FlowRow(Modifier.padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        val turn = payTurn()
                        Text(paidTotal(totals.into, plus = true, hide = turn.hidden), color = c.moneyIn, style = Look.text(15f, FontWeight.SemiBold, even = true), maxLines = 1, softWrap = false, modifier = turn.modifier)
                        Text("in, " + plural(totals.count, "payment", "payments"), color = c.ink2, style = Look.text(15f))
                    }
                    if (nothingYet) NoPayments(s.smsOk, onAdd = { s.addNew = true }, onSms = { askSms() })
                }
            }
            if (nothingYet) return@LazyColumn
            item(key = "naming") {
                Box(Modifier.padding(horizontal = 16.dp).riseIn(1, arriving)) {
                    if (hand) SmsLine { askSms() } else NamingCard(unnamed, busy = s.sortIds != null, stillUnnamed = { ids -> all.any { it.unnamed && it.id in ids } }, shown = !pick.unnamedOnly && PayNav.later != today, onLater = { s.nameLater() }, onAll = { s.message = LookMessage("All payments named") }, onName = { s.namePayments(unnamed.map { it.row }) }) { PayNav.pick = pick.copy(unnamedOnly = true) }
                }
            }
            item(key = "strip") { Box(Modifier.padding(top = 24.dp, bottom = 16.dp).riseIn(1, arriving)) { Strip(strip, column, from, grown) { jump(strip[it], it) } } }
            stickyHeader(key = "tools") {
                Tools(inPeriod, pick, accounts, onField = { inField = it }, Modifier.riseIn(2, arriving).onSizeChanged { barHeight = it.height }) { filterOpen = true }
            }
            if (pick.query.isNotBlank()) item(key = "found") {
                val t = remember(shown) { payTotals(shown) }
                Text(evenAmounts(buildAnnotatedString {
                    append(plural(t.count, "payment", "payments") + " in all months"); if (t.spent > 0) append(", " + paidTotal(t.spent) + " spent")
                    if (t.into > 0) { append(", "); withStyle(SpanStyle(color = c.moneyIn, fontWeight = FontWeight.SemiBold)) { append(paidTotal(t.into, plus = true)) }; append(" in") }
                }), color = c.ink2, style = Look.text(14f), modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 12.dp).semantics { liveRegion = LiveRegionMode.Polite })
            }
            if (shown.isEmpty()) item(key = "none") { NothingHere(pick) }
            else if (pick.largestFirst) itemsIndexed(shown, key = { _, i -> "s:" + i.id }) { n, i ->
                val shape = RoundedCornerShape(topStart = if (n == 0) 28.dp else 0.dp, topEnd = if (n == 0) 28.dp else 0.dp, bottomStart = if (n == shown.lastIndex) 28.dp else 0.dp, bottomEnd = if (n == shown.lastIndex) 28.dp else 0.dp)
                Box(Modifier.padding(start = 16.dp, end = 16.dp, top = if (n == 0) 24.dp else 0.dp).fillMaxWidth().background(c.card, shape)
                    .padding(start = 12.dp, end = 12.dp, top = if (n == 0) 8.dp else 0.dp, bottom = if (n == shown.lastIndex) 8.dp else 0.dp)) {
                    Leaving(i) { PayLine(i, accounts, up = n > 0, down = n < shown.lastIndex, date = payDayShort(i.date, today)) { s.openPayment(i.row, it) } }
                }
            }
            else itemsIndexed(days, key = { _, d -> "d:" + d.date }) { n, d ->
                DaySection(d, today, accounts, flash == d.date, Modifier.animateItem(fadeInSpec = null, placementSpec = tween(340, easing = Look.easeOut), fadeOutSpec = null).riseIn(if (arriving) 3 else 0, (arriving && n < 4) || d.date in fresh)) { i, at -> s.openPayment(i.row, at) }
            }
            // Room for a short list to stand that high too.
            if (typing) item(key = "room") { Spacer(Modifier.fillParentMaxHeight(0.85f)) }
        }
    }
    LaunchedEffect(flash) { if (flash != null) { delay(900); flash = null } }
    if (periodOpen) HomePeriodSheet(numbers, period, title = "Show payments for", onPick = { periodOpen = false; s.showOnHome(it) }) { periodOpen = false }
    if (filterOpen) PayFilters(source, pick, accounts, people, onApply = { filterOpen = false; PayNav.pick = it }) { filterOpen = false }
}

private const val TOP = "top"
/** The place of the row with the chips and the search field in the list. */
private const val TOOLS = 3

private fun closeSearch() { PayNav.searching = false; PayNav.pick = PayNav.pick.copy(query = "") }

/** The message bar again, on a page that covers the tab's own. */
@Composable internal fun PayToast(s: AppState, modifier: Modifier = Modifier) {
    val said = remember(s.undo, s.message) { s.message ?: s.undo?.let { LookMessage(it.first) { s.undoLast() } } }
    LookToast(said, modifier) { if (s.message != null) s.message = null else s.undo = null }
}

// ---- the head ----

@Composable private fun PayPeriodButton(v: HomeView, onClick: () -> Unit) {
    val c = Look.colors
    Row(Modifier.heightIn(min = 44.dp).pressable(0.98f, onClick = onClick).testTag("pay-period").semantics(mergeDescendants = true) { contentDescription = v.title + ", " + v.range + ", change period" }, verticalAlignment = Alignment.CenterVertically) {
        // A new title stands at once and only rises a little; the words are always the ones that go with the figure under them.
        val still = noMotion(); val was = remember { arrayOf(v.title) }
        val come = remember(v.title) { Animatable(if (still || was[0] == v.title) 1f else 0f) }
        LaunchedEffect(come) { was[0] = v.title; come.animateTo(1f, tween(240, easing = Look.easeOut)) }
        Text(v.title, color = c.ink2, style = Look.text(16f), maxLines = 1, overflow = TextOverflow.Ellipsis,
            modifier = Modifier.graphicsLayer { translationY = (1f - come.value) * size.height / 5 }.clearAndSetSemantics { })
        Spacer(Modifier.width(6.dp))
        LineIcon(LineIcons.DOWN, c.ink2, size = 16.dp)
    }
}

/** How far the count of the figure has come. Until [reached] is the total the running figure is drawn, from the very first frame, so the end never flashes up first. */
private class PayCount { val shown = Animatable(0f); var first = true; var reached by mutableStateOf<Double?>(null) }

/** What was spent, counting up to its value (900 ms the first time, 600 after), with the arrows for the period before and after. */
@Composable private fun PayFigure(paise: Long, v: HomeView, count: PayCount, onStep: (Int) -> Unit) {
    val c = Look.colors; val still = noMotion(); val turn = rememberEyeTurn(0); val hidden = turn.hidden
    val total = Math.round(paise / 100.0).toDouble()
    LaunchedEffect(total) {
        if (count.reached == total) return@LaunchedEffect
        if (still) count.shown.snapTo(total.toFloat()) else count.shown.animateTo(total.toFloat(), tween(if (count.first) 900 else 600, easing = Look.easeCount))
        count.first = false; count.reached = total
    }
    val screen = LocalConfiguration.current.screenWidthDp
    val final = if (hidden) HOME_MASK else money(total)
    val style = Look.text(52f, FontWeight.SemiBold, Look.fonts.figure, line = 1.em, spacing = (-0.025f).em)
    val measurer = rememberTextMeasurer(); val density = LocalDensity.current
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val wish = (screen * 0.145f).coerceIn(44f, 56f).let { if (final.length > 7) kotlin.math.floor((screen - 32 - 112) / (final.length * 0.6f)).coerceIn(32f, 46f) else it }
        // A wide figure is drawn a little smaller, so the arrows still end at the margin, as on Home.
        val room = with(density) { (maxWidth - 116.dp).toPx() }
        val size = remember(final, room, style, density, wish) {
            fitSize(measurer, final, style, wish, room)
        }
        val now = if (hidden) HOME_MASK else if (still || count.reached == total) final else money(count.shown.value.toDouble())
        Box(Modifier.fillMaxWidth().padding(top = 8.dp).height(with(density) { size.sp.toDp() }).heightIn(min = 40.dp), contentAlignment = Alignment.CenterStart) {
            Text(now, color = c.figure, style = style.copy(fontSize = size.sp), maxLines = 1, softWrap = false,
                modifier = Modifier.wrapContentSize(Alignment.CenterStart, unbounded = true).then(turn.modifier).testTag("pay-figure").clearAndSetSemantics { contentDescription = if (hidden) "Amount hidden" else final })
        }
        // The arrows stand at the margin.
        val end = with(density) { remember(final, size, style) { measurer.measure(final, style.copy(fontSize = size.sp), softWrap = false, maxLines = 1).size.width }.toDp() }
        Row(Modifier.offset(x = maxOf(maxWidth - 104.dp, end + 12.dp), y = ((with(density) { size.sp.toDp() } + 8.dp - 48.dp) / 2).coerceAtLeast(0.dp)).wrapContentSize(Alignment.TopStart, unbounded = true)) {
            RoundButton(LineIcons.LEFT, v.prevLabel, v.canPrev) { onStep(-1) }
            Spacer(Modifier.width(8.dp))
            RoundButton(LineIcons.RIGHT, v.nextLabel, v.canNext) { onStep(1) }
        }
    }
}

// ---- the naming card ----

/** The payments nothing could sort, as a chit with a stub: how many are left. When the last is named it is stamped and tears, once the naming sheet is gone ([busy] while it is open). */
@Composable private fun NamingCard(unnamed: List<PayItem>, busy: Boolean, stillUnnamed: (Set<String>) -> Boolean, shown: Boolean, onLater: () -> Unit, onAll: () -> Unit, onName: () -> Unit, onShow: () -> Unit) {
    val still = noMotion()
    // The card keeps its last ones while it is stamped and torn. Going to a period with none to name isn't naming them.
    var kept by remember { mutableStateOf(unnamed) }; var going by remember { mutableStateOf(false) }
    val tear = remember { Animatable(0f) }
    LaunchedEffect(unnamed, busy) {
        if (busy && unnamed.isEmpty()) return@LaunchedEffect
        if (unnamed.isEmpty() && kept.isNotEmpty() && shown && !stillUnnamed(kept.mapTo(HashSet()) { it.id })) {
            if (!still) { going = true; delay(380); tear.animateTo(1f, tween(380)) }
            onAll()
        }
        kept = unnamed; going = false; tear.snapTo(0f)
    }
    val list = unnamed.ifEmpty { kept.ifEmpty { return } }
    if (shown) Chit(list, going, tear.value, onName, onShow, onLater)
}

private const val STUB = 80; private const val BITE = 9f

@Composable private fun Chit(list: List<PayItem>, stamped: Boolean, tear: Float, onName: () -> Unit, onShow: () -> Unit, onLater: () -> Unit) {
    val c = Look.colors; val n = if (stamped) 0 else list.size
    val e = payEaseIn.transform(tear)
    val shade = if (ZTheme.dark) emptyList() else listOf(Shade(3f, 8f, c.ink.copy(alpha = 0.08f)))
    Box(Modifier.padding(top = 24.dp).fillMaxWidth().testTag("pay-naming")) {
        Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min).heightIn(min = 152.dp).then(if (tear == 0f) Modifier.raised(ChitShape, shade, c.card) else Modifier)) {
            Column(Modifier.weight(1f).fillMaxHeight().graphicsLayer { translationY = -12.dp.toPx() * e; alpha = 1f - e }.drawBehind { drawPath(chitPiece(size, left = true, density), c.card) }
                .padding(start = 16.dp, top = 16.dp, bottom = 16.dp, end = 12.dp)) {
                Text(if (n == 1) "What was this for?" else "What were these for?", color = c.ink, style = Look.text(17f, FontWeight.SemiBold, line = 1.25.em), modifier = Modifier.padding(top = 8.dp).semantics { heading() })
                val turn = payTurn()
                // "Later" stands on the quiet line, so the two buttons keep their place on a small phone. Its touch area is 48 high.
                val sum: @Composable (Modifier) -> Unit = { m -> Text(paidTotal(if (stamped) 0 else list.sumOf { it.paise }, hide = turn.hidden) + (if (n == 1) " in one payment" else " in $n payments"), color = c.ink2, style = Look.text(13f, even = true), modifier = m.then(turn.modifier)) }
                val later: @Composable () -> Unit = {
                    Box(Modifier.height(18.dp).wrapContentHeight(unbounded = true)) {
                        Box(Modifier.height(48.dp).pressable(enabled = !stamped, onClick = onLater).semantics { contentDescription = "Later, hide until tomorrow" }.padding(horizontal = 8.dp), contentAlignment = Alignment.Center) {
                            Text("Later", color = c.ink2, style = Look.text(14f, FontWeight.SemiBold), maxLines = 1, softWrap = false, modifier = Modifier.clearAndSetSemantics { })
                        }
                    }
                }
                if (veryLarge()) { sum(Modifier.padding(top = 4.dp)); Box(Modifier.offset(x = (-8).dp).padding(top = 12.dp)) { later() } }
                else Row(Modifier.fillMaxWidth().padding(top = 4.dp), verticalAlignment = Alignment.CenterVertically) { sum(Modifier.weight(1f)); later() }
                Spacer(Modifier.weight(1f))
                SideOrUnder(Modifier.padding(top = 12.dp), pull = 12.dp) {
                    PayButton("Name them", PayButtonLook.INK, onClick = onName)
                    PayButton("Show them", PayButtonLook.TEXT, onClick = onShow)
                }
            }
            Column(Modifier.width(STUB.dp).fillMaxHeight().graphicsLayer { transformOrigin = TransformOrigin(0f, 0f); translationX = 8.dp.toPx() * e; translationY = 48.dp.toPx() * e; rotationZ = 22f * e; alpha = 1f - e }.drawBehind {
                drawPath(chitPiece(size, left = false, density), c.accent)
                val w = 2.dp.toPx(); drawLine(c.onAccent.copy(alpha = 0.28f), Offset(0f, 16.dp.toPx()), Offset(0f, size.height - 16.dp.toPx()), w, pathEffect = PathEffect.dashPathEffect(floatArrayOf(3 * w, 3 * w)))
            }, horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
                Text("$n", color = c.onAccent, style = Look.text(30f, FontWeight.SemiBold, Look.fonts.figure, line = 1.em, spacing = (-0.01f).em), maxLines = 1)
                Spacer(Modifier.height(4.dp))
                Text("left", color = c.onAccent.copy(alpha = 0.85f), style = Look.text(13f, FontWeight.Medium), maxLines = 1)
            }
        }
        if (stamped) Stamp("SORTED", Modifier.align(Alignment.Center).offset(x = (-36).dp).alpha(1f - e))
    }
}

/** One part of the chit: round at its outer end, with a quarter bitten out of both corners where the two parts meet. */
private fun chitPiece(size: Size, left: Boolean, density: Float): Path {
    val r = 20 * density; val b = (BITE + 0.25f) * density
    val body = Path().apply { addRoundRect(androidx.compose.ui.geometry.RoundRect(Rect(Offset.Zero, size), topLeft = CornerRadius(if (left) r else 0f), bottomLeft = CornerRadius(if (left) r else 0f), topRight = CornerRadius(if (left) 0f else r), bottomRight = CornerRadius(if (left) 0f else r))) }
    val x = if (left) size.width else 0f
    val bites = Path().apply { addOval(Rect(Offset(x, 0f), b)); addOval(Rect(Offset(x, size.height), b)) }
    return Path().apply { op(body, bites, PathOperation.Difference) }
}
private object ChitShape : androidx.compose.ui.graphics.Shape {
    override fun createOutline(size: Size, layoutDirection: androidx.compose.ui.unit.LayoutDirection, density: androidx.compose.ui.unit.Density): androidx.compose.ui.graphics.Outline {
        val d = density.density; val w = STUB * d; val b = (BITE + 0.25f) * d
        val body = Path().apply { addRoundRect(androidx.compose.ui.geometry.RoundRect(Rect(Offset.Zero, size), CornerRadius(20 * d))) }
        val bites = Path().apply { addOval(Rect(Offset(size.width - w, 0f), b)); addOval(Rect(Offset(size.width - w, size.height), b)) }
        return androidx.compose.ui.graphics.Outline.Generic(Path().apply { op(body, bites, PathOperation.Difference) })
    }
}

/** Without bank SMS: one line in the naming card's place. */
@Composable private fun SmsLine(onAllow: () -> Unit) {
    val c = Look.colors
    Row(Modifier.padding(top = 24.dp).fillMaxWidth().raised(RoundedCornerShape(20.dp), c.low, c.card).padding(start = 16.dp, top = 8.dp, end = 8.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        LineIcon(LineIcons.SMS, c.ink)
        Spacer(Modifier.width(12.dp))
        Text("Zelu can fill this in from bank SMS", color = c.ink2, style = Look.text(14f), modifier = Modifier.weight(1f))
        Spacer(Modifier.width(12.dp))
        PayButton("Allow", PayButtonLook.TINT, onClick = onAllow)
    }
}

// ---- the day strip ----

@Composable private fun Strip(cols: List<StripColumn>, picked: Int, playKey: String, grow: Animatable<Float, androidx.compose.animation.core.AnimationVector1D>, onPick: (Int) -> Unit) {
    val c = Look.colors; val still = noMotion(); val density = LocalDensity.current
    // Coming into view, or for another period, it is drawn at the picked day from the first frame.
    val row = remember(playKey) { androidx.compose.foundation.lazy.LazyListState((picked - 3).coerceAtLeast(0)) }
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val w = ((maxWidth - 16.dp) / 7).coerceAtLeast(44.dp)
        val middle = with(density) { ((maxWidth - w) / 2 - 8.dp).roundToPx() }
        val seen = remember { arrayOf<String?>(null) }
        LaunchedEffect(picked, playKey, cols.size) {
            if (picked !in cols.indices) return@LaunchedEffect
            if (seen[0] != playKey || still) { row.scrollToItem(picked, -middle); seen[0] = playKey } else row.animateScrollToItem(picked, -middle)
        }
        LaunchedEffect(Unit) { if (grow.value < 1f) { delay(140); grow.animateTo(1f, tween(480 + 12 * cols.size, easing = androidx.compose.animation.core.LinearEasing)) } }
        val span = 480f + 12 * cols.size
        // The days in view set the scale, on every frame of a swipe. When the amounts themselves change (a chip, a search), the old
        // scale runs over to the new one.
        val barPx = with(density) { 26.dp.toPx() }; val shownCols = rememberUpdatedState(cols)
        val inView = remember(row, barPx) { derivedStateOf {
            val l = row.layoutInfo; stripTop(l.visibleItemsInfo.mapNotNull { i -> shownCols.value.getOrNull(i.index)?.let { d ->
                val left = i.offset + (i.size - barPx) / 2; d.paise.toDouble() to ((minOf(left + barPx, l.viewportEndOffset.toFloat()) - maxOf(left, l.viewportStartOffset.toFloat())) / barPx).coerceIn(0f, 1f) } }) } }
        val before = remember(playKey) { doubleArrayOf(0.0, 0.0) }; val turn = remember(cols) { before[0] = before[1]; Animatable(if (before[0] <= 0.0 || still) 1f else 0f) }
        LaunchedEffect(turn) { turn.animateTo(1f, tween(480, easing = Look.easeOut)) }
        fun top(): Double { val now = inView.value; val k = turn.value; return (if (k >= 1f || now <= 0.0 || before[0] <= 0.0) now else before[0] * Math.pow(now / before[0], k.toDouble())).also { before[1] = it } }
        LazyRow(Modifier.fillMaxWidth().testTag("pay-strip").semantics { contentDescription = if (cols.any { it.from != it.to }) "Months" else "Days" }, row, contentPadding = PaddingValues(horizontal = 8.dp),
            flingBehavior = androidx.compose.foundation.gestures.snapping.rememberSnapFlingBehavior(row, androidx.compose.foundation.gestures.snapping.SnapPosition.Center)) {
            itemsIndexed(cols, key = { _, d -> d.from }) { i, d ->
                val on = i == picked
                val paise by animateFloatAsState(if (d.future) 0f else d.paise.toFloat(), tween(480, easing = Look.easeOut), label = "bar")
                val fill by animateColorAsState(when { on -> c.accent; d.future -> Color.Transparent; else -> c.ink.copy(alpha = if (d.paise <= 0) 0.09f else 0.22f).compositeOver(c.page) }    /* solid, so that grey turns straight into the accent */, tween(200, easing = Look.easeOut), label = "fill")
                Column(Modifier.width(w).pressable(0.94f, enabled = !d.future) { onPick(i) }.semantics(mergeDescendants = true) { selected = on; contentDescription = d.name + ", " + if (d.future) "still to come" else if (d.paise > 0) (if (Privacy.hideBalance) "amount hidden" else payMoney(d.paise)) else "nothing" }
                    .padding(top = 4.dp, bottom = 12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    Canvas(Modifier.size(26.dp, 76.dp)) {
                        val k = Look.easeOut.transform(((grow.value * span - 12 * i) / 480f).coerceIn(0f, 1f)); val h = stripBar(paise.toDouble(), top()).dp.toPx() * k; if (h <= 0f) return@Canvas
                        val top = size.height - h; val r = minOf(13.dp.toPx(), h / 2)
                        if (on && c.barRing != Color.Transparent) { val o = 1.5.dp.toPx(); drawRoundRect(c.barRing, Offset(-o, top - o), Size(size.width + 2 * o, h + 2 * o), CornerRadius(r + o)) }
                        if (d.future) { val o = 1.5.dp.toPx(); drawRoundRect(c.ink.copy(alpha = 0.12f), Offset(o / 2, top + o / 2), Size(size.width - o, h - o), CornerRadius(r - o / 2), Stroke(o)) }
                        else drawRoundRect(fill, Offset(0f, top), Size(size.width, h), CornerRadius(r))
                    }
                    Spacer(Modifier.height(4.dp))
                    Text(d.top, color = if (on) c.ink else c.ink3, style = Look.text(13f, line = 1.1.em), maxLines = 1, softWrap = false, modifier = Modifier.alpha(if (d.future) 0.45f else 1f).clearAndSetSemantics { })
                    Spacer(Modifier.height(4.dp))
                    Box(Modifier.alpha(if (d.future) 0.45f else 1f).drawBehind { if (d.today) drawCircle(c.ink, 2.5.dp.toPx(), Offset(size.width / 2, size.height + 6.5.dp.toPx())) }) {
                        Text(d.bottom, color = if (on) c.ink else c.ink2, style = Look.text(16f, FontWeight.SemiBold, line = 1.1.em), maxLines = 1, softWrap = false, modifier = Modifier.clearAndSetSemantics { })
                    }
                }
            }
        }
    }
}

// ---- chips, search and filter ----

@Composable private fun Tools(items: List<PayItem>, pick: PayPick, accounts: PayAccounts, onField: (Boolean) -> Unit, modifier: Modifier, onFilter: () -> Unit) {
    val c = Look.colors; val open = PayNav.searching
    // The chosen filter slides to the middle of its row, so it always shows whole.
    val row = rememberScrollState(); val places = remember { HashMap<String?, Pair<Float, Int>>() }; var wide by remember { mutableIntStateOf(0) }
    LaunchedEffect(pick.chip, wide) { withFrameNanos { }; places[pick.chip]?.let { (x, w) -> row.animateScrollTo((x + w / 2f - wide / 2f).toInt().coerceIn(0, row.maxValue)) } }
    fun at(k: String?) = Modifier.onGloballyPositioned { places[k] = it.positionInParent().x to it.size.width }
    val chips = remember(items) { payChips(items) }.let { l -> if (pick.chip != null && pick.chip !in l) listOf(pick.chip) + l else l }
    Column(modifier.fillMaxWidth().background(c.page).padding(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 8.dp)) {
        Box(Modifier.fillMaxWidth().height(48.dp)) {
            val fade by animateFloatAsState(if (open) 0f else 1f, tween(160, easing = Look.easeOut), label = "tools")
            if (fade > 0f) Row(Modifier.fillMaxSize().alpha(fade), verticalAlignment = Alignment.CenterVertically) {
                Row(Modifier.weight(1f).graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }.drawWithContent {
                    drawContent(); val w = 20.dp.toPx()
                    drawRect(Brush.horizontalGradient(listOf(Color.Black, Color.Transparent), size.width - w, size.width), Offset(size.width - w, 0f), Size(w, size.height), blendMode = BlendMode.DstIn)
                }.onSizeChanged { wide = it.width }.horizontalScroll(row).testTag("pay-chips"), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    ToolChip("All", null, pick.chip == null, at(null)) { PayNav.pick = pick.copy(chip = null) }
                    chips.forEach { k -> ToolChip(if (k == MONEY_IN) k else catName(k), if (k == MONEY_IN) LineIcons.MONEY_IN else LineIcons.ofCategory(k), pick.chip == k, at(k)) { PayNav.pick = pick.copy(chip = if (pick.chip == k && k != MONEY_IN) null else k) } }
                    Spacer(Modifier.width(12.dp))
                }
                Spacer(Modifier.width(8.dp))
                IconTouch("Search payments") { PayNav.searching = true }
                Spacer(Modifier.width(4.dp))
                FilterTouch(pick.words, onFilter)
            }
            AnimatedSearch(open, pick, onField)
        }
        if (pick.words > 0) FlowRow(Modifier.padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            if (pick.unnamedOnly) Word("To name") { PayNav.pick = pick.copy(unnamedOnly = false) }
            if (pick.peopleOnly) Word("People") { PayNav.pick = pick.copy(peopleOnly = false) }
            pick.accounts.forEach { a -> Word(accounts.short(a)) { PayNav.pick = pick.copy(accounts = pick.accounts - a) } }
            if (pick.largestFirst) Word("Largest first") { PayNav.pick = pick.copy(largestFirst = false) }
            if (pick.words > 1) Box(Modifier.height(32.dp).pressable { PayNav.clear() }.padding(horizontal = 12.dp), contentAlignment = Alignment.Center) { Text("Clear", color = c.ink, style = Look.text(13f, FontWeight.SemiBold)) }
        }
    }
}

@Composable private fun ToolChip(text: String, icon: String?, on: Boolean, place: Modifier, onClick: () -> Unit) {
    val c = Look.colors; val fill by animateColorAsState(if (on) c.ink else c.key, tween(200), label = "chip"); val ink = if (on) c.page else c.ink
    Row(place.height(40.dp).pressable(0.96f, role = androidx.compose.ui.semantics.Role.RadioButton, onClick = onClick).semantics { selected = on }.background(fill, RoundedCornerShape(20.dp)).padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
        if (icon != null) { LineIcon(icon, ink, size = 16.dp); Spacer(Modifier.width(8.dp)) }
        // A long name of yours is shortened, so the chip after it still shows.
        Text(text, color = ink, style = Look.text(14f, FontWeight.SemiBold), maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = if (text.length > 14) Modifier.widthIn(max = 84.dp) else Modifier)
    }
}

@Composable private fun IconTouch(label: String, onClick: () -> Unit) = Box(Modifier.size(44.dp).pressable(0.92f, onClick = onClick).semantics { contentDescription = label }, contentAlignment = Alignment.Center) { LineIcon(LineIcons.SEARCH, Look.colors.ink) }

@Composable private fun FilterTouch(on: Int, onClick: () -> Unit) {
    val c = Look.colors
    Box(Modifier.size(44.dp).pressable(0.92f, onClick = onClick).semantics { contentDescription = "Filter" + if (on > 0) ", $on on" else "" }.drawWithContent {
        drawContent()
        if (on > 0) { val at = Offset(size.width - 13.dp.toPx(), 13.dp.toPx()); drawCircle(c.page, 6.dp.toPx(), at); drawCircle(c.ink, 4.dp.toPx(), at) }
    }, contentAlignment = Alignment.Center) { LineIcon(LineIcons.FILTER, c.ink) }
}

/** A filter that is on, taken off with a press. */
@Composable private fun Word(text: String, onOff: () -> Unit) {
    val c = Look.colors
    Row(Modifier.height(32.dp).pressable(0.95f, onClick = onOff).semantics(mergeDescendants = true) { contentDescription = "Remove $text" }.background(c.ink, RoundedCornerShape(16.dp)).padding(start = 12.dp, end = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(text, color = c.page, style = Look.text(13f, FontWeight.SemiBold), maxLines = 1, softWrap = false, modifier = Modifier.clearAndSetSemantics { })
        Spacer(Modifier.width(4.dp))
        LineIcon(LineIcons.CLOSE, c.page, size = 14.dp, stroke = 2.2f)
    }
}

/** The search field grows out of the search button and covers the row. */
@Composable private fun BoxScope.AnimatedSearch(open: Boolean, pick: PayPick, onField: (Boolean) -> Unit) {
    val c = Look.colors; val still = noMotion(); val focus = LocalFocusManager.current
    AnimatedVisibility(open, Modifier.align(Alignment.CenterEnd),
        enter = if (still) fadeIn(tween(100)) else expandHorizontally(tween(340, easing = Look.easeOut), Alignment.End) { it / 8 } + fadeIn(tween(100)),
        exit = if (still) fadeOut(tween(100)) else shrinkHorizontally(tween(260, easing = payEaseIn), Alignment.End) { it / 8 } + fadeOut(tween(120, 100, payEaseIn))) {
        val here = remember { FocusRequester() }
        LaunchedEffect(Unit) { if (PayNav.pick.query.isEmpty()) { delay(120); runCatching { here.requestFocus() } } }
        Row(Modifier.fillMaxWidth().height(48.dp).raised(RoundedCornerShape(24.dp), c.low, c.card).padding(start = 16.dp), verticalAlignment = Alignment.CenterVertically) {
            LineIcon(LineIcons.SEARCH, c.ink2, size = 20.dp)
            Spacer(Modifier.width(8.dp))
            Marked { BasicTextField(pick.query, { PayNav.pick = PayNav.pick.copy(query = it) }, Modifier.weight(1f).focusRequester(here).onFocusChanged { onField(it.isFocused) }.testTag("pay-search").semantics { contentDescription = "Search payments" }, singleLine = true,
                textStyle = Look.text(16f).copy(color = c.ink), cursorBrush = SolidColor(c.ink), keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search), keyboardActions = KeyboardActions(onSearch = { focus.clearFocus() }),
                decorationBox = { field -> Box(contentAlignment = Alignment.CenterStart) { if (pick.query.isEmpty()) Text("Shop, category or amount", color = c.ink3, style = Look.text(16f), maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis); field() } }) }
            Box(Modifier.height(48.dp).pressable { focus.clearFocus(); closeSearch() }.padding(horizontal = 16.dp), contentAlignment = Alignment.Center) { Text("Cancel", color = c.ink, style = Look.text(14f, FontWeight.SemiBold)) }
        }
    }
}

// ---- days ----

@Composable private fun DaySection(d: PayDay, today: String, accounts: PayAccounts, flash: Boolean, modifier: Modifier, onOpen: (PayItem, Rect?) -> Unit) {
    val c = Look.colors
    val ring = remember { Animatable(0f) }
    LaunchedEffect(flash) { if (flash) { ring.snapTo(1f); ring.animateTo(0f, tween(630, 270, Look.easeOut)) } }
    Column(modifier.padding(start = 16.dp, end = 16.dp, top = 24.dp)) {
        PayHeading(payDayName(d.date, today), d.spent, d.into)
        Column(Modifier.fillMaxWidth().drawBehind { if (ring.value > 0f) { val o = 2.dp.toPx(); drawRoundRect(c.ink.copy(alpha = ring.value), Offset(-o, -o), Size(size.width + 2 * o, size.height + 2 * o), CornerRadius(30.dp.toPx())) } }
            .raised(RoundedCornerShape(28.dp), c.low, c.card).padding(horizontal = 12.dp, vertical = 8.dp)) {
            d.items.forEachIndexed { n, i -> key(i.id) { Leaving(i) { PayLine(i, accounts, up = n > 0, down = n < d.items.lastIndex) { at -> onOpen(i, at) } } } }
        }
    }
}

/** A payment just deleted slides off to the left. */
@Composable private fun Leaving(i: PayItem, content: @Composable () -> Unit) {
    val k by animateFloatAsState(if (PayNav.leaving == i.baseId) 1f else 0f, tween(200, easing = payEaseIn), label = "leaving")
    Box(Modifier.graphicsLayer { translationX = -24.dp.toPx() * k; alpha = 1f - k }) { content() }
}

@Composable private fun NothingHere(pick: PayPick) {
    val c = Look.colors; val q = pick.query.trim()
    Column(Modifier.fillMaxWidth().riseIn(0).padding(start = 32.dp, end = 32.dp, top = 40.dp, bottom = 16.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Text(if (q.isNotEmpty()) "Nothing matches “$q”" else "No payments here", color = c.ink, style = Look.text(19f, FontWeight.SemiBold, Look.fonts.title), textAlign = TextAlign.Center)
        if (!pick.narrows) return@Column
        Text("Try a shop name, a category like Food, or an amount.", color = c.ink2, style = Look.text(14f), textAlign = TextAlign.Center, modifier = Modifier.padding(top = 8.dp).widthIn(max = 230.dp))
        PayButton("Clear search and filters", PayButtonLook.TINT, Modifier.padding(top = 20.dp)) { PayNav.clear() }
    }
}

/** Before the first payment: a receipt draws itself, and the two ways to begin. */
@Composable private fun NoPayments(smsOk: Boolean, onAdd: () -> Unit, onSms: () -> Unit) {
    val c = Look.colors; val still = noMotion()
    val pen = remember { Animatable(if (still) 1f else 0f) }
    LaunchedEffect(Unit) { if (!still) pen.animateTo(1f, tween(1420, easing = androidx.compose.animation.core.LinearEasing)) }
    val paper = remember { LineIcons.path("M30 10h60v76l-10-6-10 6-10-6-10 6-10-6-10 6z") }; val lines = remember { listOf("M42 30h36", "M42 44h36", "M42 58h20").map { LineIcons.path(it) } }
    Column(Modifier.fillMaxWidth().riseIn(0).padding(start = 16.dp, end = 16.dp, top = 32.dp, bottom = 16.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Canvas(Modifier.size(120.dp, 96.dp)) {
            fun at(from: Int) = Look.easeOut.transform(((pen.value * 1420 - from) / 900f).coerceIn(0f, 1f))
            scale(size.width / 120f, Offset.Zero) {
                val line = Stroke(2.5f, cap = StrokeCap.Round, join = StrokeJoin.Round); val m = PathMeasure()
                m.setPath(paper, false); Path().also { m.getSegment(0f, m.length * at(120), it, true) }.let { drawPath(it, c.ink, style = line) }
                lines.forEach { l -> m.setPath(l, false); if (at(520) > 0f) Path().also { m.getSegment(0f, m.length * at(520), it, true) }.let { drawPath(it, c.ink3, style = line) } }
            }
        }
        Text("No payments yet", color = c.ink, style = Look.text(19f, FontWeight.SemiBold, Look.fonts.title), modifier = Modifier.padding(top = 16.dp))
        Text(if (smsOk) "Add one with the + button." else "Add one with the + button, or let Zelu read your bank SMS.", color = c.ink2, style = Look.text(14f), textAlign = TextAlign.Center, modifier = Modifier.padding(top = 8.dp).widthIn(max = 230.dp))
        PayButton("Add a payment", PayButtonLook.INK, Modifier.padding(top = 28.dp), onClick = onAdd)
        if (!smsOk) PayButton("Read bank SMS", PayButtonLook.TEXT, Modifier.padding(top = 16.dp), onClick = onSms)
    }
}
