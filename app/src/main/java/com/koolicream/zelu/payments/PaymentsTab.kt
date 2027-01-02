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
import androidx.compose.foundation.shape.CircleShape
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
    val twins = remember(s.rows, s.dupOk) { payTwins(s.rows, s.dupOk) }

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

    // Money from a person asks "What was this?" until you say what it was (approved page, Payments).
    val answered by produceState<Map<String, String>>(emptyMap(), s.rows, Storage.personInSeen.intValue) { value = withContext(Dispatchers.IO) { Storage.personIn(s.context) } }
    val asks: (PayItem) -> Boolean = remember(answered, people) { { i -> i.type == PayType.IN && i.id !in answered && fromPerson(i.row, people) } }
    var asking by remember { mutableStateOf<PayItem?>(null) }
    // While payments are picked a tap adds or takes away; a long press starts picking (old Zelu's Picking, in the new look).
    val open: (PayItem, androidx.compose.ui.geometry.Rect?) -> Unit = { i, at -> if (Picking.active) Picking.toggle(i.row) else if (asks(i)) asking = i else s.openPayment(i.row, at) }
    val hold: (PayItem) -> Unit = { i -> Picking.toggle(i.row) }
    // Leaving Payments ends picking; the tray is only for these rows.
    DisposableEffect(Unit) { onDispose { Picking.clear() } }
    Box(modifier.fillMaxSize().testTag("payments").semantics { paneTitle = "Payments" }) {
        CompositionLocalProvider(LocalPayAsk provides asks) {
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
                    // The "What were these for?" card is gone (approved page, 2): payments without a name say "What was this?" on their rows,
                    // and "To name" in the filter opens them one by one.
                    if (hand) SmsLine { askSms() }
                    // Old Zelu asked by itself when one payment came in two messages: the newest such pair, one quiet line, opens the
                    // payment with its "Same payment twice?" card. Answered there, the line goes (or shows the next pair).
                    else if (twins.isNotEmpty() && !pick.narrows && !Picking.active) TwinLine(twins.first(), twins.size - 1, today) { s.openPayment(it) }
                }
            }
            item(key = "strip") { Box(Modifier.padding(top = 14.dp, bottom = 0.dp).riseIn(1, arriving)) { Strip(strip, column, from, grown) { jump(strip[it], it) } } }
            stickyHeader(key = "tools") {
                Tools(inPeriod, pick, accounts, onField = { inField = it }, Modifier.riseIn(2, arriving).onSizeChanged { barHeight = it.height }) { filterOpen = true }
            }
            if (pick.query.isNotBlank()) item(key = "found") {
                val t = remember(shown) { payTotals(shown) }; val said = remember(pick.query) { payQuery(pick.query).said }
                Text(evenAmounts(buildAnnotatedString {
                    // How an amount in the search was read ("Over ₹500"), so a person can see it was understood.
                    if (said != null) { withStyle(SpanStyle(color = c.ink, fontWeight = FontWeight.SemiBold)) { append(said) }; append(": ") }
                    append(plural(t.count, "payment", "payments") + " in all months"); if (t.spent > 0) append(", " + paidTotal(t.spent) + " spent")
                    if (t.into > 0) { append(", "); withStyle(SpanStyle(color = c.moneyIn, fontWeight = FontWeight.SemiBold)) { append(paidTotal(t.into, plus = true)) }; append(" in") }
                }), color = c.ink2, style = Look.text(14f), modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 12.dp).semantics { liveRegion = LiveRegionMode.Polite })
            }
            if (shown.isEmpty()) item(key = "none") { NothingHere(pick) }
            else if (pick.largestFirst) itemsIndexed(shown, key = { _, i -> "s:" + i.id }) { n, i ->
                val shape = RoundedCornerShape(topStart = if (n == 0) 28.dp else 0.dp, topEnd = if (n == 0) 28.dp else 0.dp, bottomStart = if (n == shown.lastIndex) 28.dp else 0.dp, bottomEnd = if (n == shown.lastIndex) 28.dp else 0.dp)
                Box(Modifier.padding(start = 16.dp, end = 16.dp, top = if (n == 0) 24.dp else 0.dp).fillMaxWidth().background(c.card, shape)
                    .padding(start = 12.dp, end = 12.dp, top = if (n == 0) 8.dp else 0.dp, bottom = if (n == shown.lastIndex) 8.dp else 0.dp)) {
                    Leaving(i) { PayLine(i, accounts, up = n > 0, down = n < shown.lastIndex, date = payDayShort(i.date, today), picked = if (Picking.active) Picking.has(i.row) else null, onLong = { hold(i) }) { open(i, it) } }
                }
            }
            else itemsIndexed(days, key = { _, d -> "d:" + d.date }) { n, d ->
                DaySection(d, today, accounts, flash == d.date, Modifier.animateItem(fadeInSpec = null, placementSpec = tween(340, easing = Look.easeOut), fadeOutSpec = null).riseIn(if (arriving) 3 else 0, (arriving && n < 4) || d.date in fresh), hold) { i, at -> open(i, at) }
            }
            // Room for a short list to stand that high too.
            if (typing) item(key = "room") { Spacer(Modifier.fillParentMaxHeight(0.85f)) }
        }
        }
    }
    asking?.let { i -> PersonInSheet(i, payName(i, accounts), payDayShort(i.date, today).replace("Yest.", "Yesterday"), onPick = { what -> s.payPersonIn(i, what) }) { asking = null } }
    LaunchedEffect(flash) { if (flash != null) { delay(900); flash = null } }
    if (periodOpen) HomePeriodSheet(numbers, period, title = "Show payments for", onPick = { periodOpen = false; s.showOnHome(it) }) { periodOpen = false }
    if (filterOpen) PayFilters(source, pick, accounts, people, onName = { filterOpen = false; if (unnamed.isNotEmpty()) s.namePayments(unnamed.map { it.row }) else s.message = LookMessage("All payments named") }, onApply = { filterOpen = false; PayNav.pick = it }, onPeople = { filterOpen = false; s.openPeople() }) { filterOpen = false }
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
        StepArrows(v.prevLabel, v.nextLabel, v.canPrev, v.canNext, Modifier.offset(x = maxOf(maxWidth - 96.dp, end), y = ((with(density) { size.sp.toDp() } + 8.dp - 48.dp) / 2).coerceAtLeast(0.dp)).wrapContentSize(Alignment.TopStart, unbounded = true), onStep)
    }
}

// ---- the naming card ----


/** Without bank SMS: one line in the naming card's place. */
/** "Same payment twice?" over the list: the payee, amount and day of the newest pair, and how many more wait. */
@Composable private fun TwinLine(pair: Pair<Row, Row>, more: Int, today: String, onOpen: (Row) -> Unit) {
    val c = Look.colors; val r = pair.second
    val what = niceName(r.counterparty?.takeIf { it.isNotBlank() } ?: catName(r.category)) + ", " + paid(r.paise) + " " + payDayName(r.date, today).let { if (it == "Today" || it == "Yesterday") it.lowercase() else "on $it" } +
        (if (more > 0) ", and $more more" else "")
    Row(Modifier.padding(top = 24.dp).fillMaxWidth().raised(RoundedCornerShape(20.dp), c.low, c.card).pressable(0.985f, label = "Open the payment") { onOpen(r) }
        .semantics(mergeDescendants = true) { }.heightIn(min = 64.dp).padding(start = 16.dp, top = 10.dp, end = 12.dp, bottom = 10.dp).testTag("pay-twins"), verticalAlignment = Alignment.CenterVertically) {
        LineIcon(LineIcons.COPY, c.ink, size = 20.dp)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text("Same payment twice?", color = c.ink, style = Look.text(15f, FontWeight.SemiBold))
            Text(evenAmounts(what), color = c.ink2, style = Look.text(14f), maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 2.dp))
        }
        Spacer(Modifier.width(8.dp))
        LineIcon(LineIcons.RIGHT, c.ink2, size = 16.dp)
    }
}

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
    // Slim day bars on one card, as on the approved page (2): swipe to other days, and tap one to see it.
    BoxWithConstraints(Modifier.padding(horizontal = 16.dp).fillMaxWidth().raised(RoundedCornerShape(26.dp), c.low, c.card).padding(start = 8.dp, end = 8.dp, top = 16.dp, bottom = 10.dp)) {
        val w = (maxWidth / 7).coerceAtLeast(40.dp)
        val middle = with(density) { ((maxWidth - w) / 2).roundToPx() }
        val seen = remember { arrayOf<String?>(null) }
        LaunchedEffect(picked, playKey, cols.size) {
            if (picked !in cols.indices) return@LaunchedEffect
            if (seen[0] != playKey || still) { row.scrollToItem(picked, -middle); seen[0] = playKey } else row.animateScrollToItem(picked, -middle)
        }
        LaunchedEffect(Unit) { if (grow.value < 1f) { delay(140); grow.animateTo(1f, tween(480 + 12 * cols.size, easing = androidx.compose.animation.core.LinearEasing)) } }
        val span = 480f + 12 * cols.size
        // The days in view set the scale, on every frame of a swipe. When the amounts themselves change (a chip, a search), the old
        // scale runs over to the new one.
        val barPx = with(density) { 8.dp.toPx() }; val shownCols = rememberUpdatedState(cols)
        val inView = remember(row, barPx) { derivedStateOf {
            val l = row.layoutInfo; stripTop(l.visibleItemsInfo.mapNotNull { i -> shownCols.value.getOrNull(i.index)?.let { d ->
                val left = i.offset + (i.size - barPx) / 2; d.paise.toDouble() to ((minOf(left + barPx, l.viewportEndOffset.toFloat()) - maxOf(left, l.viewportStartOffset.toFloat())) / barPx).coerceIn(0f, 1f) } }) } }
        val before = remember(playKey) { doubleArrayOf(0.0, 0.0) }; val turn = remember(cols) { before[0] = before[1]; Animatable(if (before[0] <= 0.0 || still) 1f else 0f) }
        LaunchedEffect(turn) { turn.animateTo(1f, tween(480, easing = Look.easeOut)) }
        fun top(): Double { val now = inView.value; val k = turn.value; return (if (k >= 1f || now <= 0.0 || before[0] <= 0.0) now else before[0] * Math.pow(now / before[0], k.toDouble())).also { before[1] = it } }
        LazyRow(Modifier.fillMaxWidth().testTag("pay-strip").semantics { contentDescription = if (cols.any { it.from != it.to }) "Months" else "Days" }, row,
            flingBehavior = androidx.compose.foundation.gestures.snapping.rememberSnapFlingBehavior(row, androidx.compose.foundation.gestures.snapping.SnapPosition.Center)) {
            itemsIndexed(cols, key = { _, d -> d.from }) { i, d ->
                val on = i == picked
                val paise by animateFloatAsState(if (d.future) 0f else d.paise.toFloat(), tween(480, easing = Look.easeOut), label = "bar")
                val fill by animateColorAsState(if (on) c.ink else c.quiet, tween(200, easing = Look.easeOut), label = "fill")
                val disc by animateColorAsState(if (on) c.ink else Color.Transparent, tween(200, easing = Look.easeOut), label = "disc")
                val track = c.ink.copy(alpha = if (ZTheme.dark) 0.08f else 0.07f)
                Column(Modifier.width(w).pressable(0.94f, enabled = !d.future) { onPick(i) }.semantics(mergeDescendants = true) { selected = on; contentDescription = d.name + ", " + if (d.future) "still to come" else if (d.paise > 0) (if (Privacy.hideBalance) "amount hidden" else payMoney(d.paise)) else "nothing" },
                    horizontalAlignment = Alignment.CenterHorizontally) {
                    Canvas(Modifier.size(8.dp, 64.dp).alpha(if (d.future) 0.45f else 1f)) {
                        val r = CornerRadius(4.dp.toPx()); drawRoundRect(track, cornerRadius = r)
                        if (d.future) return@Canvas
                        val k = Look.easeOut.transform(((grow.value * span - 12 * i) / 480f).coerceIn(0f, 1f)); val t = top()
                        val h = (if (t > 0) (paise / t).toFloat().coerceIn(0f, 1f) * 64f else 0f).coerceAtLeast(8f).dp.toPx() * k; if (h <= 0f) return@Canvas
                        drawRoundRect(fill, Offset(0f, size.height - h), Size(size.width, h), r)
                    }
                    Text(d.top, color = if (on) c.ink else c.ink2, style = Look.text(12f, if (on) FontWeight.SemiBold else FontWeight.Normal, line = 1.2.em), maxLines = 1, softWrap = false, modifier = Modifier.padding(top = 10.dp, bottom = 2.dp).alpha(if (d.future) 0.45f else 1f).clearAndSetSemantics { })
                    Box(Modifier.size(34.dp).alpha(if (d.future) 0.45f else 1f).background(disc, CircleShape), contentAlignment = Alignment.Center) {
                        Text(d.bottom, color = if (on) c.page else c.ink, style = Look.text(15f, FontWeight.SemiBold, Look.fonts.figure, line = 1.em), maxLines = 1, softWrap = false, modifier = Modifier.clearAndSetSemantics { })
                    }
                }
            }
        }
    }
}

// ---- chips, search and filter ----

/** One line of words that says what you see, and the search beside it. A tap on the line opens every filter there is. */
@Composable private fun Tools(items: List<PayItem>, pick: PayPick, accounts: PayAccounts, onField: (Boolean) -> Unit, modifier: Modifier, onFilter: () -> Unit) {
    val c = Look.colors; val open = PayNav.searching
    val line = payLine(pick, accounts::short, ::catName); val any = pick.chip != null || pick.words > 0
    Column(modifier.fillMaxWidth().background(c.page).padding(start = 16.dp, end = 4.dp, top = 8.dp)) {
        Box(Modifier.fillMaxWidth().height(48.dp)) {
            val fade by animateFloatAsState(if (open) 0f else 1f, tween(160, easing = Look.easeOut), label = "tools")
            if (fade > 0f) Row(Modifier.fillMaxSize().alpha(fade), verticalAlignment = Alignment.CenterVertically) {
                Row(Modifier.weight(1f).fillMaxHeight().pressable(0.98f, label = "Filter, $line", onClick = onFilter).testTag("pay-filter-line"), Arrangement.spacedBy(6.dp), Alignment.CenterVertically) {
                    Text(line, color = c.ink, style = Look.text(16f, FontWeight.SemiBold), maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
                    LineIcon(LineIcons.DOWN, c.ink, size = 16.dp)
                }
                if (any) Box(Modifier.size(44.dp).pressable(0.92f, label = "Clear the filter") { PayNav.pick = PayPick(query = pick.query) }, contentAlignment = Alignment.Center) { LineIcon(LineIcons.CLOSE, c.ink, size = 18.dp) }
                IconTouch("Search payments") { PayNav.searching = true }
            }
            AnimatedSearch(open, pick, onField)
        }
    }
}



@Composable private fun IconTouch(label: String, onClick: () -> Unit) = Box(Modifier.size(44.dp).pressable(0.92f, onClick = onClick).semantics { contentDescription = label }, contentAlignment = Alignment.Center) { LineIcon(LineIcons.SEARCH, Look.colors.ink) }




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
                decorationBox = { field -> Box(contentAlignment = Alignment.CenterStart) { if (pick.query.isEmpty()) Text("Shop, note or over 500", color = c.ink3, style = Look.text(16f), maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis); field() } }) }
            Box(Modifier.height(48.dp).pressable { focus.clearFocus(); closeSearch() }.padding(horizontal = 16.dp), contentAlignment = Alignment.Center) { Text("Cancel", color = c.ink, style = Look.text(14f, FontWeight.SemiBold)) }
        }
    }
}

// ---- days ----

@Composable private fun DaySection(d: PayDay, today: String, accounts: PayAccounts, flash: Boolean, modifier: Modifier, onHold: (PayItem) -> Unit, onOpen: (PayItem, Rect?) -> Unit) {
    val c = Look.colors
    val ring = remember { Animatable(0f) }
    LaunchedEffect(flash) { if (flash) { ring.snapTo(1f); ring.animateTo(0f, tween(630, 270, Look.easeOut)) } }
    Column(modifier.padding(start = 16.dp, end = 16.dp, top = 24.dp)) {
        PayHeading(payDayName(d.date, today), d.spent, d.into)
        Column(Modifier.fillMaxWidth().drawBehind { if (ring.value > 0f) { val o = 2.dp.toPx(); drawRoundRect(c.ink.copy(alpha = ring.value), Offset(-o, -o), Size(size.width + 2 * o, size.height + 2 * o), CornerRadius(30.dp.toPx())) } }
            .raised(RoundedCornerShape(28.dp), c.low, c.card).padding(horizontal = 12.dp, vertical = 8.dp)) {
            d.items.forEachIndexed { n, i -> key(i.id) { Leaving(i) { PayLine(i, accounts, up = n > 0, down = n < d.items.lastIndex, picked = if (Picking.active) Picking.has(i.row) else null, onLong = { onHold(i) }) { at -> onOpen(i, at) } } } }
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
        Text("Try a shop, a category like Food, a note, or an amount like under 200.", color = c.ink2, style = Look.text(14f), textAlign = TextAlign.Center, modifier = Modifier.padding(top = 8.dp).widthIn(max = 230.dp))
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
