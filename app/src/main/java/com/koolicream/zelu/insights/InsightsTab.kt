package com.koolicream.zelu

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFontFamilyResolver
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

// The Insights tab: gathers the payments and bills, works the numbers out off the main thread, and says what each tap does.
// What it looks like is in InsightsBody, SpendMapView and DeskCalendar.

private class Shown(val n: InsightsNumbers, val numbers: HomeNumbers, val spend: List<Row>, val map: TileMap, val arrival: Arrival, val from: List<Any?>)

/** What was on the screen last, so coming back to the tab shows it at once, and at its scroll place. */
private object InsightsLast { var shown: Shown? = null; var seen = false }

/** What the page is worked out from: the same [from], the same page. */
private class Source(val from: List<Any?>, val width: Float, val maker: () -> TileMaker) {
    /** The sums and the map's measured tiles. Not for the main thread. */
    fun work(book: BillBook?, rows: List<Row>, spend: List<Row>, p: HomePeriod, sms: Boolean, today: String, numbers: HomeNumbers, arrival: Arrival): Shown {
        val eventOf = Events.byId
        val n = InsightsNumbers.of(InsightsInput(rows, spend, p, numbers, book?.data, today, { eventOf[it.id] ?: eventOf[it.id.substringBefore('#')] }, sms, book?.now))
        return Shown(n, numbers, spend, maker().make(MapEntries.all(n.spending), width), arrival, from)
    }
}

@Composable private fun source(s: AppState, book: BillBook?, today: String): Source {
    val width = LocalConfiguration.current.screenWidthDp - 32f
    val fonts = LocalFontFamilyResolver.current; val density = LocalDensity.current; val direction = LocalLayoutDirection.current
    // Measuring keeps notes of its own that two threads can't share, so each piece of work gets a new one.
    return Source(listOf(s.rows, s.excludeEmi, s.smsOk, s.homePeriod, today, MonthCycle.rule, Events.byId, book?.data, width, density.density, density.fontScale, Look.skin), width) {
        TileMaker(TextMeasurer(fonts, density, direction, 0), density, TileMaker::nameText, TileMaker::figureText) }
}

/** Works Insights out a moment after Home stands, while another tab is open, so the tab has its map at once. Draws nothing. */
@Composable internal fun InsightsAhead(s: AppState, book: BillBook?) {
    val today = Dates.today(); val src = source(s, book, today); val away = s.view != Tab.SPEND
    LaunchedEffect(src.from, away) {
        if (!away || book == null || InsightsLast.shown?.from == src.from) return@LaunchedEffect
        delay(600)
        val rows = s.rows; val sms = s.smsOk; val p = s.homePeriod; val spend = spendRowsOf(s)
        InsightsLast.shown = withContext(Dispatchers.Default) {
            src.work(book, rows, spend, p, sms, today, HomeNumbers(spendByDay(spend), 0.0, today, rows.minOfOrNull { it.date }, sms), Arrival.STAY) }
    }
}

// ---- where the taps lead ----

/** The payments of one category, in the shared period. */
private fun AppState.seePaymentsOf(category: String) = if (category == InsightsData.UNNAMED) showPayments(toName = true) else showPayments(category = category)
/** The page of one bill, over Bills; for a bill only listed, the Bills tab. */
private fun AppState.openBill(b: Reminder?, monthsBack: Int) {
    BillsUi.off = -monthsBack
    if (b != null) BillsUi.open = OpenBill(b.id, if (b.source == "loan" || isSpottedEmi(b)) BillKind.LOAN else if (dueType(b) == DueType.CARD) BillKind.CARD else BillKind.BILL, -monthsBack, null)
    view = Tab.DUES
}

@OptIn(ExperimentalFoundationApi::class)
@Composable internal fun InsightsTab(s: AppState, book: BillBook?) {
    val ctx = LocalContext.current; val scope = rememberCoroutineScope(); val still = rememberReduceMotion()
    val today = Dates.today(); val p = s.homePeriod; val askSms = rememberSmsAsk(s); val density = LocalDensity.current
    val bills = book?.data; val src = source(s, book, today); val from = src.from
    // Worked out ahead or shown before, it is there at once; the very first time it still makes its entrance.
    var shown by remember { mutableStateOf(InsightsLast.shown?.takeIf { it.from == from }?.let { if (InsightsLast.seen) it else Shown(it.n, it.numbers, it.spend, it.map, Arrival.DROP, it.from) }) }
    LaunchedEffect(Unit) { if (shown != null) InsightsLast.seen = true }
    var head by remember { mutableStateOf<HomeNumbers?>(null) }
    val zoom = remember { MapZoom(null) }
    var openCat by rememberSaveable { mutableStateOf<String?>(null) }
    var shops by remember { mutableStateOf<Pair<String, TileMap>?>(null) }
    var picked by rememberSaveable { mutableStateOf<String?>(null) }
    var dayOpen by rememberSaveable { mutableStateOf<String?>(null) }
    var trendPick by rememberSaveable { mutableStateOf<Int?>(null) }
    // The calendar's own arrows turn its page and leave everything else in place; any other change of period comes in as new.
    val turned = remember { booleanArrayOf(false) }

    suspend fun shopsOf(n: InsightsNumbers, name: String): Pair<String, TileMap>? {
        val cat = n.spending.cats.firstOrNull { it.name == name } ?: return null
        val rows = s.rows; val groups = s.groups.values
        return withContext(Dispatchers.Default) { name to src.maker().make(MapEntries.shops(cat, knownPeople(rows, groups)), src.width) }
    }
    LaunchedEffect(from) {
        if (shown?.from == from && (openCat == null || shops != null)) return@LaunchedEffect
        val rows = s.rows; val sms = s.smsOk; val spend = spendRowsOf(s)
        val before = shown
        // The period stands there at once; the map and the rest join when they are worked out.
        val numbers = withContext(Dispatchers.Default) { HomeNumbers(spendByDay(spend), 0.0, today, rows.minOfOrNull { it.date }, sms) }
        if (before == null) head = numbers
        // The bills are nearly always there first. When they take long, the rest doesn't wait for them; they join a moment later.
        if (bills == null) delay(400)
        val made = withContext(Dispatchers.Default) {
            val arrival = if (!InsightsLast.seen) Arrival.DROP else if (before?.n?.period == p) before.arrival else if (turned[0]) Arrival.STAY else Arrival.FADE
            src.work(book, rows, spend, p, sms, today, numbers, arrival)
        }
        val same = before == null || before.n.period == p
        val open = openCat.takeIf { same }?.let { shopsOf(made.n, it) }
        // All of it in one go, so no frame mixes two periods.
        if (!same) { picked = null; dayOpen = null; trendPick = null }
        shops = open; openCat = open?.first
        if (open == null) zoom.close() else if (zoom.open == null) zoom.into(open.first, still = true)
        shown = made; turned[0] = false; InsightsLast.seen = true
        InsightsLast.shown = Shown(made.n, made.numbers, made.spend, made.map, Arrival.STAY, from)
    }

    var periodOpen by remember { mutableStateOf(false) }
    // The event page: "*" is the list of all of them.
    var eventPage by rememberSaveable { mutableStateOf<String?>(null) }
    var viaAll by rememberSaveable { mutableStateOf(false) }
    var grewFrom by remember { mutableStateOf<Rect?>(null) }
    val top = remember { BringIntoViewRequester() }; val above = with(density) { 160.dp.toPx() }
    fun toTop() = scope.launch { top.bringIntoView(Rect(0f, -above, 1f, 1f)) }
    val sh = shown
    if (sh == null) {
        val h = head; val view = remember(h, p) { h?.view(p) }
        if (h == null || view == null) Box(Modifier.fillMaxWidth().heightIn(min = 48.dp)) else {
            PeriodRow(InsightsNumbers.nameOf(view.title), view, { periodOpen = true }, { by -> s.showOnHome(h.step(s.homePeriod, by)) })
            if (periodOpen) HomePeriodSheet(h, p, onPick = { periodOpen = false; s.showOnHome(it) }) { periodOpen = false }
        }
        return
    }
    val n = sh.n
    fun closeCategory() { scope.launch { zoom.out(still); openCat = null; shops = null; trendPick = null } }
    // Bills shows this month and the one before; further back its list opens on this month.
    val back = if (n.period.kind == "m" && n.period.off == 1) 1 else 0
    val actions = InsightsActions(
        period = { periodOpen = true },
        step = { by -> s.showOnHome(sh.numbers.step(s.homePeriod, by)) },
        turnPage = { by -> turned[0] = true; s.showOnHome(sh.numbers.step(s.homePeriod, by)) },
        openMonth = { m -> val now = sh.numbers.now; s.showOnHome(HomePeriod("m", (now.take(4).toInt() - m.take(4).toInt()) * 12 + now.substring(5, 7).toInt() - m.substring(5, 7).toInt())); toTop() },
        category = { name -> scope.launch {
            top.bringIntoView(Rect(0f, -above, 1f, 1f)); trendPick = null
            val made = async { shopsOf(n, name) }
            zoom.into(name, still) { shops = made.await(); openCat = name }
        } },
        shop = { name, at -> s.openShop(name, from = at) },
        nameThem = { s.namePayments(sh.spend.filter { it.date in n.span && it.kind == Kind.EXPENSE && it.category == InsightsData.UNNAMED }) },
        closeCategory = { closeCategory() }, payments = { s.seePaymentsOf(it) },
        pickDay = { d -> picked = d.day.date; dayOpen = d.day.date },
        seeDay = { d -> d.day.date?.let { s.showPayments(day = it) } }, bill = { s.openBill(it.bill, back) }, bills = { s.openBill(null, back) },
        event = { e, at -> viaAll = false; grewFrom = at; eventPage = e.name }, events = { at -> viaAll = false; grewFrom = at; eventPage = "*" },
        add = { s.addNew = true }, readSms = askSms)

    val open = zoom.open
    val trend = remember(sh, open) { open?.let { InsightsData.trend(sh.spend, it, n.sixMonths, today) } }
    InsightsBody(n, sh.map, shops?.takeIf { it.first == open }?.second, trend, zoom, sh.arrival, picked, trendPick, { i -> trendPick = if (trendPick == i) null else i }, actions, Modifier.bringIntoViewRequester(top), headStood = head != null, limits = s.budgets)

    // Back undoes the tapped day, then leaves the open category. Added a moment later than the tab's own Back, so it is asked first.
    var ready by remember { mutableStateOf(false) }; LaunchedEffect(Unit) { ready = true }
    if (ready) { BackHandler(open != null && s.page == null) { closeCategory() }; BackHandler(picked != null && open == null && s.page == null) { picked = null } }

    if (periodOpen) HomePeriodSheet(sh.numbers, p, onPick = { periodOpen = false; s.showOnHome(it); toTop() }) { periodOpen = false }
    dayOpen?.let { date ->
        val d = n.desk?.days?.firstOrNull { it.day.date == date && it.opens }
        if (d == null) LaunchedEffect(date) { dayOpen = null }
        else DaySheet(d, remember(sh, date) { InsightsData.onDay(sh.spend, date) }, { s.openPayment(it) }, { s.openBill(it.bill, back) }) { dayOpen = null }
    }
    eventPage?.let { name ->
        val e = n.allEvents.firstOrNull { it.name == name }
        if (name != "*" && e == null) LaunchedEffect(name) { eventPage = null }
        else RowPage(grewFrom, onClosed = { eventPage = null }, playKey = name, onBack = { if (viaAll && name != "*") { viaAll = false; eventPage = "*"; true } else false }) {
            if (e == null) AllEventsContent(n.allEvents) { x, _ -> viaAll = true; eventPage = x.name } else EventContent(e) { r, at -> s.openPayment(r, at) }
        }
    }
}
