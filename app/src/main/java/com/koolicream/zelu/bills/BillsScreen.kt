package com.koolicream.zelu

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.gestures.animateScrollBy
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.background
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.PathMeasure
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import androidx.compose.ui.layout.findRootCoordinates

// Bills, exactly as in the approved mock (design/mock/final.html, the Chits layout): what is left to pay, a bar of the month's
// bills, a ticket for each one still open, and the paid ones under them. What opens over it is in BillPages.kt and AddBill.kt.

/** [scroll] is the page's own scroll, kept by MainActivity for each tab. */
@Composable internal fun BillsScreen(s: AppState, book: BillBook?, scroll: ScrollState, accounts: List<AccountBook.Acct>?) {
    val ctx = LocalContext.current; val today = Dates.today(); val off = BillsUi.off; val still = noMotion(); val scope = rememberCoroutineScope()
    val later by produceState<BillsFace?>(null, book, off, s.excludeEmi, Privacy.hideBalance, MonthCycle.rule) {
        val b = book ?: return@produceState
        value = withContext(Dispatchers.Default) { try { b.face(ctx, off, s.excludeEmi) } catch (e: Exception) { CrashLog.warn("BillsScreen", e); value } }
    }
    val fresh = book?.ready(off, s.excludeEmi) ?: later; val newest = rememberUpdatedState(fresh)
    // While a ticket is stamped and torn the list stays as it was, so the bill leaves only once its stub has fallen.
    var held by remember { mutableStateOf<BillsFace?>(null) }
    val tearing = remember { mutableStateMapOf<String, Pair<Tearing, String>>() }
    val m = held?.takeIf { it.off == off } ?: fresh ?: return
    val cards = rememberCards(s, book) ?: return   // drawn together, so the page doesn't jump when the cards arrive
    val places = remember { BillPlaces() }
    var lit by remember { mutableStateOf<String?>(null) }
    val play = remember { !BillsUi.played && !still }
    LaunchedEffect(Unit) { BillsUi.played = true; delay(1000); places.moving = !still }
    // Another month is another list: nothing glides from one to the other.
    val shownOff = remember { intArrayOf(m.off) }
    if (shownOff[0] != m.off) { shownOff[0] = m.off; places.at.clear(); places.moving = false }
    LaunchedEffect(m.off) { if (!play) { delay(400); places.moving = !still } }

    fun open(f: BillFace, from: Rect?) { BillsUi.open = OpenBill(f.id, f.kind, m.off, from) }
    fun tear(f: BillFace, stamp: String, then: () -> Unit) {
        if (still) { then(); return }
        held = held ?: m; tearing[f.id] = Tearing.STAMPED to stamp
        scope.launch {
            delay(if (stamp == "LATER") 380 else 520); tearing[f.id] = Tearing.TORN to stamp
            delay(if (stamp == "LATER") 420 else 380); 
            // It stays gone until the list has moved it, so it never comes back whole for a moment.
            withTimeoutOrNull(3000) { snapshotFlow { newest.value }.first { n -> n?.find(f.id)?.line?.let { it.paid || it.asked } ?: true } }
            places.forget(f.id); tearing.remove(f.id)
            if (tearing.isEmpty()) held = null
        }
        then()
    }
    fun act(f: BillFace, a: ChitAct) {
        if (f.id in tearing) return
        when (a) {
            ChitAct.PAID, ChitAct.YES_PAID, ChitAct.CARD_PAID -> tear(f, "PAID") { s.payBill(f, true) }
            ChitAct.NOT_YET -> tear(f, "LATER") { s.askBillTomorrow(f); scope.launch { if (!still) delay(800); s.sayAskTomorrow(f) } }
            ChitAct.REMIND -> s.nudgeBill(f)
            ChitAct.REMINDER_SET -> {}
            ChitAct.PAY -> BillsUi.pay = f
        }
    }
    val under = with(LocalDensity.current) { WindowInsets.statusBars.getTop(this) + 88.dp.toPx() }
    // A tap on the bar, a new bill or an Undo: scroll to it and light it up once it is on the page.
    LaunchedEffect(BillsUi.goTo, m) {
        val f = BillsUi.goTo?.let { m.find(it) } ?: return@LaunchedEffect
        if (held != null) return@LaunchedEffect
        // After Undo it is first where it was, among the paid ones: the page waits until it is back in its place, and moves once.
        val back = BillsUi.goBack == f.id
        if (back && f.line.paid) delay(1500)
        delay(60); BillsUi.goBack = null
        places.now[f.id]?.takeIf { it.isAttached }?.let { c -> val by = c.positionInRoot().y - under
            if (back && by >= 0 && by + c.size.height < c.findRootCoordinates().size.height * 0.8f) return@let   // in sight already
            if (still) scroll.scrollBy(by) else scroll.animateScrollBy(by, tween(420, easing = Look.easeOut)) }
        lit = f.id; BillsUi.goTo = null
    }

    androidx.compose.runtime.SideEffect { PerfProbe.mark("billsScreen.composed") }
    val askSms = rememberSmsAsk(s)
    val none = m.all.isEmpty() && m.off == 0 && (book?.data?.bills?.isEmpty() ?: true)
    val loans = rememberLoans(s, book)
    var all by remember { mutableStateOf(false) }
    Column(Modifier.fillMaxWidth().testTag("bills").onPlaced { places.root = it }) {
        Spacer(Modifier.height(8.dp))
        val oldest = book?.oldest ?: -1
        val step: (Int) -> Unit = { BillsUi.off = (m.off + it).coerceIn(oldest, 1) }
        // Everything paid: the amount, the bar and the tickets go, and only the month and one card stay.
        Box(Modifier.billRiseIn(0, play)) { if (m.off == 0 && m.sums.allPaid) MonthOnly(m.month, canBack = !none, canGo = !none, onStep = step) else Head(m, play, still, canBack = m.off > oldest && !none, canGo = m.off < 1 && !none, onStep = step) }
        BillsNotice(s, accounts, nudge = !s.smsOk && !none, onAllow = askSms, Modifier.billRiseIn(1, play))
        val slide = remember(m.off) { Animatable(if (play || still) 0f else 1f) }
        val side = remember { intArrayOf(m.off, 0) }; if (side[0] != m.off) { side[1] = if (m.off > side[0]) 1 else -1; side[0] = m.off }
        LaunchedEffect(m.off) { slide.animateTo(0f, tween(320, easing = Look.easeOut)) }
        Column(Modifier.fillMaxWidth().graphicsLayer { if (side[1] != 0) { translationX = slide.value * side[1] * 24.dp.toPx(); alpha = 1f - slide.value } }) {
            when {
                none -> NoBills(s, play, askSms)
                m.off != 0 -> OtherMonth(m, today, { f, from -> open(f, from) })
                else -> ThisMonth(s, m, today, play, places, lit, tearing, onLit = { lit = null }, onAll = { all = true }, { f, from -> open(f, from) }, { f, a -> act(f, a) })
            }
        }
        CardsAndLoans(s, cards, loans, today, play)
        if (m.off == 0) PeopleOnBills(s, Modifier.billRiseIn(6, play))
        if (m.off == 0 && m.paid.isNotEmpty()) Column(Modifier.billRiseIn(6, play)) {
            Text(partName(BillPart.PAID), color = Look.colors.ink, style = Look.text(22f, FontWeight.SemiBold, Look.fonts.title, line = (28f / 22f).em), modifier = Modifier.padding(top = 52.dp, bottom = 14.dp).semantics { heading() })
            PaidBox(m.paid, m.month, lit, onLit = { lit = null }) { f, from -> open(f, from) }
        }
    }
    if (all && m.off == 0) AllBillsSheet(ticketFaces(m), m.month, today, { partName(it.line.part) }, onOpen = { f -> open(f, null) }) { all = false }
}

/** The bills still to pay, most urgent first, as their tickets stand. */
private fun ticketFaces(m: BillsFace): List<BillFace> = listOf(BillPart.LATE, BillPart.TODAY, BillPart.WEEK, BillPart.LATER).flatMap { m.of(it) }

/** Opens a loan's page: its bill's, or its own when it has none. */
private fun openLoan(l: FoundLoan, from: Rect?) { val line = l.line
    BillsUi.open = if (line != null) OpenBill(line.bill.id, BillKind.LOAN, 0, from) else OpenBill(LOAN_PAGE + l.key, BillKind.LOAN, 0, from) }

/** A section title on Bills, the same for every part of the page. */
@Composable private fun BillsTitle(t: String) =
    Text(t, color = Look.colors.ink, style = Look.text(22f, FontWeight.SemiBold, Look.fonts.title, line = (28f / 22f).em), modifier = Modifier.padding(top = 52.dp, bottom = 14.dp).semantics { heading() })

/** The cards in their stack with the frozen ones under it, then the loans side by side: two parts, each under its own title. */
@Composable private fun CardsAndLoans(s: AppState, cards: CardsFace, loans: LoansFace?, today: String, play: Boolean) {
    val ctx = LocalContext.current; val frozen = remember(FrozenAccounts.version) { FrozenAccounts.all(ctx) }
    fun since(k: CreditCard) = frozen[k.key] ?: k.keys.firstNotNullOfOrNull { frozenSince(it, frozen) }
    val (ice, warm) = cards.cards.partition { since(it.first) != null }
    val shown = remember(cards, ice.size) { CardsFace(warm) }
    val ls = loans?.loans.orEmpty()
    if (cards.cards.isNotEmpty()) Column(Modifier.fillMaxWidth().billRiseIn(5, play).testTag("bills-cards")) {
        BillsTitle("Cards")
        val edge = Look.colors.line
        if (warm.isEmpty() && ice.isNotEmpty()) Box(Modifier.fillMaxWidth().height(84.dp).drawBehind {
            val px = 1.dp.toPx(); drawRoundRect(edge, Offset(px, px), Size(size.width - 2 * px, size.height - 2 * px), CornerRadius(26 * px), Stroke(1.5f * px, pathEffect = PathEffect.dashPathEffect(floatArrayOf(5 * px, 4 * px))))
        }, contentAlignment = Alignment.Center) { Text("All your cards are frozen", color = Look.colors.ink2, style = Look.text(14f)) }
        CardStack(shown, play)
        FrozenCards(ice.map { it.first }, today, { since(it) }) { k -> val label = frozen.keys.firstOrNull { it == k.key } ?: frozen.keys.firstOrNull { k.owns(it) } ?: k.key
            val before = s.setFrozen(label, null); BillsUi.say(k.name + " is back") { s.setFrozen(label, before) } }
    }
    if (ls.isNotEmpty()) Column(Modifier.fillMaxWidth().billRiseIn(5, play).testTag("bills-loans")) {
        BillsTitle("Loans")
        LoanCards(ls, s.excludeEmi, today, top = 0.dp) { l, from -> openLoan(l, from) }
        EmiAsks(s, ls, today)
    }
}

// ---- the top: what is left, and the month's arrows ----

@Composable private fun Head(m: BillsFace, play: Boolean, still: Boolean, canBack: Boolean, canGo: Boolean, onStep: (Int) -> Unit) {
    val c = Look.colors; val h = m.head; val hidden = Privacy.hideBalance
    val sum = remember { Animatable(if (play) 0f else h.sum.toFloat()) }
    val last = remember { intArrayOf(m.off) }; var counted by remember { mutableIntStateOf(m.off) }
    val drop = remember { Animatable(0f) }; val way = remember { intArrayOf(0) }
    LaunchedEffect(h.sum, m.off) {
        val turned = last[0] != m.off
        if (still) { sum.snapTo(h.sum.toFloat()); last[0] = m.off; counted = m.off; return@LaunchedEffect }
        if (turned) { way[0] = if (m.off > last[0]) 1 else -1; last[0] = m.off; sum.snapTo(0f); drop.snapTo(1f); launch { drop.animateTo(0f, tween(280, easing = Look.easeOut)) } }
        counted = m.off
        sum.animateTo(h.sum.toFloat(), tween(if (play && !turned && sum.value == 0f) 900 else 600, easing = Look.easeCount))
    }
    val unturned = !still && counted != m.off   // the frame before the count starts would show the new sum whole
    val screen = LocalConfiguration.current.screenWidthDp
    val final = billAmount(h.sum)
    Column(Modifier.fillMaxWidth()) {
        Text(h.label, color = c.ink2, style = Look.text(14f))
        BoxWithConstraints(Modifier.fillMaxWidth()) {
            val style = Look.text(52f, FontWeight.SemiBold, Look.fonts.figure, line = 1.em, spacing = (-0.025f).em)
            val measurer = rememberTextMeasurer(); val density = LocalDensity.current; val wish = (screen * 0.145f).coerceIn(44f, 56f)
            val wide = remember(final, style, density, wish) { with(density) { measurer.measure(final, style.copy(fontSize = wish.sp), softWrap = false, maxLines = 1).size.width.toDp() } }
            // On a narrow phone the gaps beside the arrows give way before the figure does.
            val tight = wide > maxWidth - 116.dp; val gap = if (tight) 5.dp else 12.dp
            val room = maxWidth - 96.dp - gap; val size = remember(final, room, style, density, wish) { fitSize(measurer, final, style, wish, with(density) { room.toPx() }) }
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(if (hidden) HOME_MASK else if (!still && sum.value != h.sum.toFloat()) money(sum.value.toDouble()) else final, color = c.figure, style = style.copy(fontSize = size.sp), maxLines = 1, softWrap = false,
                    modifier = Modifier.weight(1f).padding(top = 8.dp, end = gap).lineHigh(wish).graphicsLayer { translationY = drop.value * way[0] * 8.dp.toPx(); alpha = if (unturned) 0f else 1f - drop.value }
                        .clearAndSetSemantics { contentDescription = if (hidden) "Amount hidden" else final })
                StepArrows("Previous month", "Next month", canBack, canGo, onStep = onStep)
            }
        }
        if (h.sub.isNotEmpty()) Text(evenAmounts(h.sub), color = c.ink2, style = Look.text(15f), modifier = Modifier.padding(top = 8.dp))
    }
}

// ---- the month under way ----

private fun partName(p: BillPart) = when (p) {
    BillPart.LATE -> "Late"; BillPart.TODAY -> "Today"; BillPart.WEEK -> "This week"
    // Someone whose months start on the 1st has no payday to count to.
    BillPart.LATER -> if (MonthCycle.rule.payday) "Before payday" else "Coming up"
    BillPart.PAID -> "Paid"
}

@Composable private fun ThisMonth(s: AppState, m: BillsFace, today: String, play: Boolean, places: BillPlaces, lit: String?, tearing: Map<String, Pair<Tearing, String>>,
                                  onLit: () -> Unit, onAll: () -> Unit, onOpen: (BillFace, Rect?) -> Unit, onAct: (BillFace, ChitAct) -> Unit) {
    val left = ticketFaces(m)
    if (left.isNotEmpty()) Box(Modifier.billRiseIn(1, play)) { BillBar(m, today, play) { BillsUi.goTo = it.id } }
    val first = left.firstOrNull()
    // In the list a ticket glides to its new place; in the sideways row the row moves it (see TicketRow), and it is only noted where it is.
    val row = left.size >= ROW_FROM
    val ticket: @Composable (BillFace, Modifier) -> Unit = { f, mod -> key(f.id) {
        val t = tearing[f.id]; val days = Dates.daysBetween(today, f.bill.dueDate)
        BillTicket(f, chitText(f.line, today, f.title, f.from?.let(::payAccountName), f.auto, byHand = !s.smsOk, f.nudged, payable = f.payTo != null) { billAmount(it) }, first = f.id == first?.id,
            t?.first ?: Tearing.NONE, t?.second ?: "PAID", lit == f.id, (if (row) mod.noted(f.id, places) else mod.glides(f.id, places)).testTag("bill-ticket"), onLit, { onOpen(f, it) }, warm = days <= 0 && f.kind != BillKind.CARD) { onAct(f, it) }
    } }
    when {
        row -> Column(Modifier.billRiseIn(2, play)) { TicketRow(left, lit, { partName(it.line.part) }, onAll, ticket) }
        else -> { var place = 2
            for (p in listOf(BillPart.LATE, BillPart.TODAY, BillPart.WEEK, BillPart.LATER)) {
                val list = m.of(p); if (list.isEmpty()) continue
                Column(Modifier.billRiseIn(place++, play)) {
                    SectionHeading(partName(p), null) {}
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) { list.forEach { f -> ticket(f, Modifier) } }
                }
            }
        }
    }
    if (left.isEmpty() && m.all.isNotEmpty()) AllPaid(m, Modifier.padding(top = 16.dp).billRiseIn(2, play))
    Box(Modifier.billRiseIn(3, play)) { AddRow(if (left.size >= ROW_FROM) 20 else 16) }
}

/** The dashed row that adds a bill. */
@Composable private fun AddRow(top: Int) {
    val c = Look.colors
    Row(Modifier.fillMaxWidth().padding(top = top.dp).height(56.dp).pressable(0.98f) { BillsUi.add = BillDraft() }.testTag("bill-add").drawBehind {
        val px = 1.dp.toPx()
        drawRoundRect(c.ink.copy(alpha = 0.22f), Offset(px / 2, px / 2), Size(size.width - px, size.height - px), CornerRadius(19.5f * px),
            Stroke(px, pathEffect = PathEffect.dashPathEffect(floatArrayOf(4.5f * px, 3f * px))))
    }, Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally), Alignment.CenterVertically) {
        LineIcon(LineIcons.PLUS, c.ink)
        Text("Add a bill", color = c.ink, style = Look.text(15f, FontWeight.SemiBold))
    }
}

@Composable private fun AllPaid(m: BillsFace, modifier: Modifier) {
    val c = Look.colors; val still = noMotion(); val drawn = remember { Animatable(if (still) 1f else 0f) }
    LaunchedEffect(Unit) { drawn.animateTo(1f, tween(420, 160, Look.easeOut)) }
    Row(modifier.fillMaxWidth().raised(RoundedCornerShape(24.dp), c.low, c.card).padding(horizontal = 20.dp, vertical = 22.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(48.dp).background(c.accent, CircleShape).drawBehind {
            // The tick draws itself: only the first part of its line, then all of it.
            val whole = LineIcons.path(LineIcons.CHECK); val part = androidx.compose.ui.graphics.Path(); val pm = PathMeasure().apply { setPath(whole, false) }
            pm.getSegment(0f, pm.length * drawn.value, part, true)
            val k = 1.dp.toPx(); translateAll(12 * k, k) { drawPath(part, c.onAccent, style = Stroke(1.75f, cap = StrokeCap.Round, join = StrokeJoin.Round)) }
        })
        Column(Modifier.padding(start = 16.dp)) {
            Text("All paid this month", color = c.ink, style = Look.text(19f, FontWeight.SemiBold, Look.fonts.title, line = 1.3.em))
            Text("Next: " + (m.next?.let { billName(it.bill) + ", " + dayMonth(it.bill.dueDate) } ?: "nothing due"), color = c.ink2, style = Look.text(14f), modifier = Modifier.padding(top = 3.dp))
        }
    }
}
private fun androidx.compose.ui.graphics.drawscope.DrawScope.translateAll(by: Float, scale: Float, block: androidx.compose.ui.graphics.drawscope.DrawScope.() -> Unit) =
    drawContext.canvas.let { it.save(); it.translate(by, by); it.scale(scale, scale); block(); it.restore() }

// ---- the month before and the month to come ----

@Composable private fun OtherMonth(m: BillsFace, today: String, onOpen: (BillFace, Rect?) -> Unit) {
    val c = Look.colors
    if (m.all.isEmpty()) { Text("No bills", color = c.ink2, style = Look.text(14f), modifier = Modifier.padding(vertical = 12.dp)); return }
    m.all.groupBy { it.bill.dueDate }.forEach { (day, list) ->
        Row(Modifier.fillMaxWidth().padding(top = 24.dp, bottom = 8.dp).heightIn(min = 28.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(homeDay(day), color = c.ink, style = Look.text(18f, FontWeight.SemiBold, Look.fonts.title), modifier = Modifier.weight(1f).alignByBaseline().semantics { heading() })
            Text(billAmount(list.sumOf { it.bill.amount }), color = c.ink2, style = Look.text(14f, even = true), maxLines = 1, modifier = Modifier.alignByBaseline())
        }
        Column(Modifier.fillMaxWidth().raised(RoundedCornerShape(28.dp), c.low, c.card).padding(horizontal = 12.dp, vertical = 4.dp)) {
            list.forEachIndexed { i, f -> BillRow(f, today, divider = i > 0) { onOpen(f, it) } }
        }
    }
}

// ---- no bills yet ----

@Composable private fun NoBills(s: AppState, play: Boolean, askSms: () -> Unit) {
    val c = Look.colors
    Column(Modifier.fillMaxWidth().padding(top = 32.dp).billRiseIn(1, play)) {
        Text("What do you pay every month?", color = c.ink, style = Look.text(22f, FontWeight.SemiBold, Look.fonts.title), modifier = Modifier.semantics { heading() })
        Spacer(Modifier.height(16.dp))
        PickGrid(BILL_TOP_PICKS, onSheet = false) { BillsUi.add = BillDraft.of(it) }
        FullButton("See all, or add your own", Fill.TINT, Modifier.padding(top = 12.dp)) { BillsUi.add = BillDraft() }
        if (!s.smsOk) FullButton("Find them in bank SMS", Fill.NONE, Modifier.padding(top = 12.dp)) { askSms() }
    }
}

/** Four bills to a row, each its icon over its name; three or two with large letters, so that no name runs into the next. */
@Composable internal fun PickGrid(picks: List<BillPick>, onSheet: Boolean, onPick: (BillPick) -> Unit) {
    val c = Look.colors; val each = LocalConfiguration.current.let { val room = it.screenWidthDp / it.fontScale; if (room >= 300f) 4 else if (room >= 210f) 3 else 2 }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        picks.chunked(each).forEach { four ->
            Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(8.dp)) {
                four.forEach { p ->
                    Column(Modifier.weight(1f).pressable(0.95f) { onPick(p) }.padding(vertical = 12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                        IconTile(billLine(p.icon), fill = if (onSheet) c.key else c.card, shades = c.low)
                        Spacer(Modifier.height(8.dp))
                        WholeWords(p.name, c.ink, Look.text(13f, FontWeight.SemiBold, line = 1.2.em))
                    }
                }
                repeat(each - four.size) { Spacer(Modifier.weight(1f)) }
            }
        }
    }
}

/** Money with people, only while someone owes you or you owe: a "People" title and one short row that opens People. */
@Composable private fun PeopleOnBills(s: AppState, modifier: Modifier) {
    val c = Look.colors; val today = Dates.today()
    val sum = remember(s.rows, s.repaid, s.repayLog, s.groups, s.groupOf) { peopleSum(peopleBook(s.rows, s.repaid, s.repayLog, s.groups, s.groupOf, today)) } ?: return
    val hide = Privacy.hideBalance; fun m(v: Double) = if (hide) HOME_MASK else money(v)
    // "₹X owed to you · N people", and under it what you owe, if anything; or only what you owe and to how many.
    // Two short lines so nothing is cut on a narrow phone: the amount, then how many people (and what you owe, if anything).
    val lead = if (sum.toGet > 0.5) m(sum.toGet) + " owed to you" else "You owe " + m(sum.toGive)
    val rest = if (sum.toGet > 0.5) plural(sum.oweYou, "person", "people") + (if (sum.toGive > 0.5) " · you owe " + m(sum.toGive) else "") else plural(sum.youOwe, "person", "people")
    Column(modifier.fillMaxWidth()) {
        BillsTitle("People")
        Row(Modifier.fillMaxWidth().heightIn(min = 72.dp).raised(RoundedCornerShape(24.dp), c.low, c.card).pressable(0.985f, label = "Open People") { s.openPeople() }.testTag("bills-people")
            .semantics(mergeDescendants = true) { contentDescription = lead + ", " + rest.replace(" · ", ", ") }.padding(start = 20.dp, end = 18.dp, top = 12.dp, bottom = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            LineIcon(LineIcons.PEOPLE, c.ink)
            Spacer(Modifier.width(16.dp))
            Column(Modifier.weight(1f).clearAndSetSemantics { }) {
                Text(evenAmounts(lead), color = c.ink, style = Look.text(17f, FontWeight.SemiBold, line = 1.25.em), maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(evenAmounts(rest), color = c.ink2, style = Look.text(14f), maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 2.dp))
            }
            Spacer(Modifier.width(8.dp))
            LineIcon(LineIcons.RIGHT, c.ink2, size = 16.dp)
        }
    }
}
