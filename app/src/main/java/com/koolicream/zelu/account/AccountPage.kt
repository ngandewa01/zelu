@file:OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class, androidx.compose.foundation.layout.ExperimentalLayoutApi::class)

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
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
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
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.rotate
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
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.withContext

// A bank account's page, behind its card on Home: a passbook. The cover says the balance and where it comes from, a bar for each
// month shows how it moved, and every payment carries the balance it left. The sums are in rules/Passbook.kt.

/** Where the pressed bank card stood on screen: the page grows out of it. */
internal object AccountNav { var from: Rect? = null }

/** An account's name, the line under it, and its two letters, as Home's bank cards write them. */
internal class AccountFace(val name: String, val sub: String, val letters: String)
internal fun accountFace(key: String, cashName: String): AccountFace {
    if (key.equals(cashName, ignoreCase = true) || key.equals("cash", ignoreCase = true)) return AccountFace("Cash", "In hand", "₹")
    val name = (AccountBook.bankOf(key)?.let(::bankSaid) ?: AccountBook.displayName(key)).replace('\u00A0', ' ')
    return AccountFace(name, "Savings" + (AccountBook.lastDigits(key)?.let { " ••\u00A0$it" } ?: ""), tileLetters(name))
}

/** The name on a row: a move says which of your accounts is on its other side. */
internal fun bookName(e: BookEntry, accounts: PayAccounts, titled: Boolean): String {
    val r = e.row
    if (r.kind == Kind.TRANSFER && e.other != null && !titled && r.category != "Card bill") return (if (e.into) "Moved from " else "Moved to ") + accounts.short(e.other)
    return r.counterparty?.takeIf { it.isNotBlank() && it != r.account }?.let { niceName(it) } ?: when { r.kind == Kind.TRANSFER -> r.category.ifBlank { "Transfer" }; e.into -> "Money in"; else -> "Payment" }
}
/** The quiet line under it; null for one still to name. */
internal fun bookMeta(e: BookEntry): String? { val r = e.row; return when {
    e.twice -> "Duplicate, not counted"
    isUnnamed(r) -> null
    r.kind == Kind.TRANSFER -> if (r.category in setOf("", " ", "Transfer", "Self transfer")) "Between your accounts" else catName(r.category)
    r.kind == Kind.REFUND -> "Refund"; r.kind == Kind.BORROWED -> "Borrowed"; r.kind == Kind.LENT -> "Lent"
    e.into -> "Received"
    else -> catName(r.category)
} }

/** A line of the passbook. [month]: the page it stands on. */
private sealed class Line(val month: BookMonth, val key: String) {
    class Head(m: BookMonth) : Line(m, "h" + m.month)
    class Pay(m: BookMonth, val e: BookEntry, val newDay: Boolean) : Line(m, "p" + e.id)
    class Word(m: BookMonth, val w: LastWord) : Line(m, "word")
    class Gap(m: BookMonth, val unseen: Long, id: String) : Line(m, "g$id")
    class Empty(m: BookMonth, val now: Boolean) : Line(m, "e" + m.month)
    class Forward(m: BookMonth, val p: BookPoint) : Line(m, "f" + m.month)
}

/** The months as lines, newest first. [whole]: nothing is filtered out, so what the bank said and what is missing stand in their place. */
private fun bookLines(book: Passbook, months: List<BookMonth>, whole: Boolean, today: String): List<Line> {
    val out = ArrayList<Line>(); val w = book.word
    // The last balance has a line of its own when something was counted after it, or when it came alone and doesn't fit what stands before it.
    var word = w?.takeIf { book.since > 0 || it.unseen != 0L }
    for (m in months) {
        out += Line.Head(m); var day = ""
        fun put(x: LastWord) { out += Line.Word(m, x); if (whole && x.unseen != 0L) out += Line.Gap(m, x.unseen, "word"); word = null; day = "" }
        for (e in m.entries) {
            word?.let { if (e.at <= it.ms || e === it.entry) put(it) }
            out += Line.Pay(m, e, e.date != day); day = e.date
            if (whole && e.unseen != 0L) out += Line.Gap(m, e.unseen, e.id)
        }
        if (whole) word?.let { if (it.date >= m.from) put(it) }
        if (m.entries.isEmpty()) out += Line.Empty(m, m.month == MonthCycle.monthOf(today))
        if (whole) m.opened?.let { out += Line.Forward(m, it) }
    }
    return out
}

private const val TOOLS_AT = 2          // the place of the row with the chips in the list
private const val MONTHS_AT_ONCE = 3
private enum class Asked { HOW, LINE, TYPE, GAP }

@Composable internal fun AccountPage(s: AppState, account: String, onGone: () -> Unit) {
    val ctx = LocalContext.current; val today = Dates.today(); val cash = androidx.compose.ui.res.stringResource(R.string.cash_label)
    val face = remember(account, cash) { accountFace(account, cash) }; val accounts = rememberPayAccounts(s)
    val known = s.balances[account]
    val made by produceState<Passbook?>(null, s.rows, known, account, today) {
        value = withContext(Dispatchers.Default) { passbook(s.rows, account, known, known != null && known.second in Storage.typedBalanceTimes(ctx), today) } }
    GrowPage(remember { AccountNav.from.also { AccountNav.from = null } }, face.name, onGone = onGone) { close ->
        val book = made
        if (book != null) AccountBody(s, account, face, book, accounts, today) { close { } } else AccountHead(face, { 0 }, { 0f }, onBack = { close { } })
        PayToast(s, Modifier.align(Alignment.BottomCenter))
    }
}

@Composable private fun BoxScope.AccountBody(s: AppState, account: String, face: AccountFace, book: Passbook, accounts: PayAccounts, today: String, onBack: () -> Unit) {
    val still = noMotion(); val list = rememberLazyListState()
    var filter by rememberSaveable { mutableStateOf(BookFilter.ALL) }; var query by rememberSaveable { mutableStateOf("") }; var searching by rememberSaveable { mutableStateOf(false) }
    var limit by rememberSaveable { mutableIntStateOf(MONTHS_AT_ONCE) }; var asked by rememberSaveable { mutableStateOf<Asked?>(null) }
    val items = rememberPayItems(s); val titled = remember(items) { items.filter { it.titled }.flatMapTo(HashSet()) { listOfNotNull(it.id, it.otherSide?.id) } }
    val toName = remember(book) { book.entries.count { isUnnamed(it.row) } }
    val f = if (filter == BookFilter.TO_NAME && toName == 0) BookFilter.ALL else filter
    val whole = f == BookFilter.ALL && query.isBlank()
    val shown = remember(book, f, query, accounts, titled, Notes.byId) { if (whole) book.entries else bookPicked(book.entries, f, query) { e, q -> bookFinds(e, q, bookName(e, accounts, e.id in titled)) } }
    val months = remember(book, shown, whole, today, MonthCycle.rule) { bookMonths(book, today, if (whole) null else shown) }
    val lines = remember(months, limit, whole) { bookLines(book, months.take(limit), whole, today) }
    val bars = remember(book, today, MonthCycle.rule) { bookBars(book, today) }; val withBars = book.word != null && book.entries.isNotEmpty()
    val now = MonthCycle.monthOf(today); val oldest = months.lastOrNull()?.month ?: now
    var reading by remember { mutableStateOf(now) }
    var toolsHigh by remember { mutableIntStateOf(0) }
    val lead = TOOLS_AT + 1 + (if (whole) 0 else 1)

    // The bar of the month in view is marked while the list scrolls. A bar that was pressed keeps the mark until the list has got there.
    var goTo by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(list, lines, lead) {
        snapshotFlow { list.layoutInfo.visibleItemsInfo.firstOrNull { it.index >= lead && it.offset + it.size > toolsHigh + 4 }?.index }.distinctUntilChanged().collect { i ->
            if (goTo == null && whole) reading = if (list.firstVisibleItemIndex < TOOLS_AT || i == null) now else lines.getOrNull(i - lead)?.month?.month ?: reading }
    }
    LaunchedEffect(goTo, lines) {
        val m = goTo ?: return@LaunchedEffect
        val at = lines.indexOfFirst { it is Line.Head && it.month.month == m }.takeIf { it >= 0 && whole } ?: return@LaunchedEffect
        withFrameNanos { }
        try {
            if (still) list.scrollToItem(lead + at, -toolsHigh)
            else { if (kotlin.math.abs(list.firstVisibleItemIndex - (lead + at)) > 14) list.scrollToItem((lead + at - (if (lead + at > list.firstVisibleItemIndex) 8 else -8)).coerceIn(0, lead + lines.size)); list.animateScrollToItem(lead + at, -toolsHigh) }
        } finally { goTo = null }
    }
    fun closeSearch() { searching = false; query = "" }
    if (searching) BackHandler { closeSearch() }
    var inField by remember { mutableStateOf(false) }; val typing = searching && inField
    LaunchedEffect(typing) { if (typing) { withFrameNanos { }; if (list.firstVisibleItemIndex < TOOLS_AT) list.animateScrollToItem(TOOLS_AT) } }
    LaunchedEffect(query, f) { if (list.firstVisibleItemIndex > TOOLS_AT) list.scrollToItem(TOOLS_AT) }

    val foot = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding() + 24.dp
    LazyColumn(Modifier.fillMaxSize().padding(top = HEAD).testTag("account-page"), list, contentPadding = PaddingValues(bottom = foot)) {
        item("cover") { Cover(face, book, today, Modifier.padding(start = 16.dp, end = 16.dp, top = 20.dp).riseIn(0, wait = 140, step = 40, time = 340), onHow = { asked = Asked.HOW }) { asked = Asked.TYPE } }
        item("bars") { if (withBars) Bars(bars, reading, oldest, today, Modifier.padding(horizontal = 16.dp).riseIn(1, wait = 140, step = 40, time = 340), onLine = { asked = Asked.LINE }) { m ->
            filter = BookFilter.ALL; closeSearch(); reading = m
            limit = maxOf(limit, bookMonths(book, today).indexOfFirst { it.month == m } + 1); goTo = m
        } }
        stickyHeader("tools") {
            if (book.entries.isNotEmpty()) Tools(f, toName, searching, query, Modifier.riseIn(2, wait = 140, step = 40, time = 340).onSizeChanged { toolsHigh = it.height }, onField = { inField = it }, onSearch = { searching = it; if (!it) query = "" }, onQuery = { query = it; limit = MONTHS_AT_ONCE }) { filter = if (it == f) BookFilter.ALL else it; limit = MONTHS_AT_ONCE }
        }
        if (!whole) item("found") { Found(shown) }
        if (shown.isEmpty()) item("none") { NothingInBook(book.entries.isEmpty(), query) { filter = BookFilter.ALL; closeSearch() } }
        else {
            itemsIndexed(lines, key = { _, l -> l.key }, contentType = { _, l -> l::class }) { i, l ->
                val first = i == 0; val last = i == lines.lastIndex
                Leaf(first, last, opens = l is Line.Head && !first, closes = last || lines[i + 1] is Line.Head, Modifier.padding(horizontal = 16.dp).padding(top = if (first) 12.dp else 0.dp)) {
                    when (l) {
                        is Line.Head -> Head(l.month, today)
                        is Line.Pay -> PayBookLine(l.e, bookName(l.e, accounts, l.e.id in titled), l.newDay, l.month.month) { s.openPayment(l.e.row, it) }
                        is Line.Word -> WordLine(l.w, today) { asked = Asked.HOW }
                        is Line.Gap -> GapLine(l.unseen) { asked = Asked.GAP }
                        is Line.Empty -> Text("Nothing in or out" + if (l.now) " so far this month" else "", color = Look.colors.ink2, style = Look.text(14f), modifier = Modifier.padding(top = 12.dp, bottom = 12.dp))
                        is Line.Forward -> Forward(l.p)
                    }
                }
            }
            item("end") {
                Box(Modifier.fillMaxWidth().padding(top = 24.dp), contentAlignment = Alignment.Center) {
                    if (months.size > limit) PayButton("Show earlier months", PayButtonLook.TINT) { limit += MONTHS_AT_ONCE }
                    else Text("That’s everything Zelu has for this account", color = Look.colors.ink3, style = Look.text(13f), textAlign = TextAlign.Center)
                }
            }
        }
        if (typing) item("room") { Spacer(Modifier.fillParentMaxHeight(0.85f)) }
    }
    // The name takes its place in the bar once the cover has gone under it.
    val gone = with(LocalDensity.current) { 60.dp.toPx() }
    AccountHead(face, { if (list.firstVisibleItemIndex > 0) Int.MAX_VALUE else list.firstVisibleItemScrollOffset }, { if (list.firstVisibleItemIndex > 0 || list.firstVisibleItemScrollOffset > gone) 1f else 0f }, fade = { list.firstVisibleItemIndex < TOOLS_AT }, onBack)
    when (asked) {
        Asked.HOW -> HowSheet(face, book, today, onType = { asked = Asked.TYPE }) { asked = null }
        Asked.LINE -> LineSheet(book, today, onHow = { asked = Asked.HOW }) { asked = null }
        Asked.TYPE -> TypeSheet(face, onSave = { asked = null; s.typeBalance(account, it) }) { asked = null }
        Asked.GAP -> GapSheet { asked = null }
        null -> {}
    }
}

/** [q] in small letters: a name as this page writes it, a category, an amount, or anything Payments' own search finds. */
private fun bookFinds(e: BookEntry, q: String, name: String): Boolean =
    name.lowercase().contains(q) || bookMeta(e).orEmpty().lowercase().contains(q) || paySearch(PayItem(e.row, PayType.OUT, e.paise, 0, 0, null), q, Notes.byId[e.id] ?: Notes.byId[e.id.substringBefore('#')])

// ---- the head ----

private val HEAD = 56.dp

/** The handle, the round back button, the name and the eye. At rest it stands 16 lower and has no name: the cover says it. */
@Composable private fun AccountHead(face: AccountFace, scrolled: () -> Int, named: () -> Float, fade: () -> Boolean = { false }, onBack: () -> Unit) {
    val c = Look.colors; val ctx = LocalContext.current; val hidden = Privacy.hideBalance
    val name by animateFloatAsState(named(), tween(200, easing = Look.easeOut), label = "name")
    Column(Modifier.offset { androidx.compose.ui.unit.IntOffset(0, -scrolled().coerceIn(0, 16.dp.roundToPx())) }.fillMaxWidth()) {
        Column(Modifier.fillMaxWidth().background(c.page)) {
            Box(Modifier.fillMaxWidth().height(16.dp), contentAlignment = Alignment.Center) { Box(Modifier.size(40.dp, 4.dp).background(c.line, CircleShape)) }
            Row(Modifier.fillMaxWidth().height(HEAD).padding(start = 16.dp, end = 16.dp, bottom = 8.dp), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
                RoundButton(LineIcons.LEFT, "Back", onClick = onBack)
                Column(Modifier.weight(1f).graphicsLayer { alpha = name }.clearAndSetSemantics { }, horizontalAlignment = Alignment.CenterHorizontally) {
                    FitText(face.name, c.ink, 17.sp, fontWeight = FontWeight.SemiBold, style = Look.text(17f, FontWeight.SemiBold, Look.fonts.title, line = 1.2.em), minScale = 0.6f)
                    FitText(face.sub, c.ink2, 13.sp, style = Look.text(13f, line = 1.3.em), minScale = 0.6f)
                }
                RoundButton(if (hidden) "Show amounts" else "Hide amounts", onClick = { Privacy.setBalance(ctx, !hidden) }) { EyeIcon(hidden, c.ink) }
            }
        }
        if (fade()) PageFade(scrolled)
    }
}

// ---- the cover ----

/** Lines under the big figure with their amounts in full ink. */
@Composable internal fun strongAmounts(text: String, ink: Color): AnnotatedString = evenAmounts(buildAnnotatedString {
    append(text); Regex("[+−]?₹(?:[0-9][0-9,]*(?:\\.[0-9]+)?|•+)").findAll(text).forEach { addStyle(SpanStyle(color = ink, fontWeight = FontWeight.SemiBold), it.range.first, it.range.last + 1) }
})

@Composable private fun Cover(face: AccountFace, book: Passbook, today: String, modifier: Modifier, onHow: () -> Unit, onType: () -> Unit) {
    val c = Look.colors; val ink = c.onHero; val soft = c.onHero.copy(alpha = 0.74f); val trace = c.onHero.copy(alpha = 0.16f)
    val turn = rememberEyeTurn(0); val about = book.state == BookNow.COUNTED; val none = book.now == null
    val sum = if (none) "₹ —" else if (turn.hidden) HOME_MASK else money(book.now!! / 100.0)
    val wide = LocalConfiguration.current.screenWidthDp; val long = sum.length - 1 + (if (about) 3 else 0) > 9
    val big = if (long) (wide * 0.086f).coerceIn(26f, 36f) else (wide * 0.1f).coerceIn(30f, 42f)
    Box(modifier.fillMaxWidth().raised(RoundedCornerShape(28.dp), c.mid, c.hero).drawBehind {
        val px = 1.dp.toPx()
        drawLine(trace, Offset(15 * px, 16 * px), Offset(15 * px, size.height - 16 * px), 2 * px, pathEffect = PathEffect.dashPathEffect(floatArrayOf(4 * px, 5 * px)))
        val centre = Offset(size.width - 60 * px, 60 * px)
        for (k in 0..11) { val r = 7.5f + 8 * k; val fade = (1f - (r - 42.4f) / 56.6f).coerceIn(0f, 1f); if (fade > 0f) drawCircle(trace, r * px, centre, 0.55f * fade, Stroke(px)) }
    }.padding(start = 32.dp, top = 16.dp, end = 16.dp, bottom = 12.dp)) {
        Column {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Top) {
                Column(Modifier.weight(1f).semantics(mergeDescendants = true) { heading() }) {
                    Text(face.name, color = ink, style = Look.text(17f, FontWeight.SemiBold))
                    Text(face.sub, color = soft, style = Look.text(13f), modifier = Modifier.padding(top = 2.dp))
                }
                Spacer(Modifier.width(12.dp))
                Box(Modifier.size(36.dp).background(trace, RoundedCornerShape(12.dp)).clearAndSetSemantics { }, contentAlignment = Alignment.Center) { Text(face.letters, color = ink, style = Look.text(13f, FontWeight.SemiBold, Look.fonts.figure), maxLines = 1) }
            }
            Row(Modifier.padding(top = 24.dp).testTag("account-figure").clearAndSetSemantics { contentDescription = if (none) "Balance not known" else if (Privacy.hideBalance) "Balance hidden" else (if (about) "about " else "") + sum }) {
                if (about) Text("about", color = soft, style = Look.text(big * 0.42f, FontWeight.Medium), maxLines = 1, softWrap = false, modifier = Modifier.alignByBaseline().padding(end = 6.dp))
                FitText(sum, if (none) soft else ink, big.sp, Modifier.alignByBaseline().weight(1f, fill = false).then(turn.modifier), style = Look.text(big, FontWeight.SemiBold, Look.fonts.figure, line = 1.1.em, spacing = (-0.025f).em), minScale = 0.5f)
            }
            val words = bookSource(book, today) { paid(it) }
            if (book.word == null) {
                Text(words, color = soft, style = Look.text(14f), modifier = Modifier.padding(top = 8.dp))
                Box(Modifier.padding(top = 12.dp, bottom = 8.dp).fillMaxWidth().heightIn(min = 44.dp).pressable(onClick = onType).clip(RoundedCornerShape(24.dp)).background(ink).padding(horizontal = 16.dp, vertical = 8.dp), contentAlignment = Alignment.Center) {
                    Text("Type the balance", color = c.hero, style = Look.text(14f, FontWeight.SemiBold)) }
            } else Row(Modifier.offset(x = (-8).dp).heightIn(min = 48.dp).pressable(0.98f, label = "How Zelu got this", onClick = onHow).testTag("account-source").padding(horizontal = 8.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(strongAmounts(words, ink), color = soft, style = Look.text(14f, line = 1.35.em), modifier = Modifier.weight(1f, fill = false))
                Spacer(Modifier.width(6.dp))
                LineIcon(INFO, soft, size = 16.dp)
            }
        }
    }
}
internal const val INFO = "M12 3a9 9 0 1 0 0 18 9 9 0 0 0 0-18zM12 11v5M12 8h.01"

// ---- a bar for each month ----

@Composable private fun Bars(bars: List<BookBar>, picked: String, oldest: String, today: String, modifier: Modifier, onLine: () -> Unit, onPick: (String) -> Unit) {
    val c = Look.colors; val still = noMotion(); val now = MonthCycle.monthOf(today); val turn = payTurn()
    val grow = remember { Animatable(if (still) 1f else 0f) }; LaunchedEffect(Unit) { delay(180); grow.animateTo(1f, tween(420, easing = Look.easeOut)) }
    val top = (bars.maxOfOrNull { it.point?.paise ?: 0L } ?: 0L).coerceAtLeast(1)
    val on = bars.firstOrNull { it.month == picked }
    fun said(b: BookBar, hide: Boolean) = b.point.let { p -> if (p == null) "not known" else (if (p.sure) "" else "about ") + paidTotal(p.paise, hide = hide) }
    Column(modifier.fillMaxWidth().padding(top = 24.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(strongAmounts((if (picked == now) "Now" else "End of " + payMonth(picked, today)) + (if (on?.point == null) ", not known" else " " + said(on, turn.hidden)), c.ink), color = c.ink2, style = Look.text(14f), modifier = Modifier.weight(1f).then(turn.modifier).testTag("account-month"))
            Row(Modifier.offset(x = 8.dp).heightIn(min = 48.dp).pressable(onClick = onLine).padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("See the line", color = c.ink, style = Look.text(14f, FontWeight.SemiBold), maxLines = 1, softWrap = false); Spacer(Modifier.width(4.dp)); LineIcon(LineIcons.RIGHT, c.ink, size = 16.dp) }
        }
        Row(Modifier.fillMaxWidth().testTag("account-bars"), Arrangement.spacedBy(2.dp)) {
            bars.forEach { b -> val mark = b.month == picked
                val fill by animateColorAsState(if (mark) c.accent else c.ink.copy(alpha = 0.24f), tween(200), label = "bar")
                Column(Modifier.weight(1f).height(88.dp).pressable(0.95f, enabled = b.month >= oldest) { onPick(b.month) }.semantics(mergeDescendants = true) { selected = mark; contentDescription = payMonth(b.month, today) + ", " + if (Privacy.hideBalance && b.point != null) "amount hidden" else said(b, false) },
                    horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Bottom) {
                    val p = b.point
                    if (p == null) Box(Modifier.fillMaxWidth(0.72f).widthIn(max = 18.dp).height(4.dp).then(if (mark) Modifier.background(c.accent, RoundedCornerShape(2.dp)) else Modifier).border(1.dp, c.ink3.copy(alpha = 0.5f), RoundedCornerShape(2.dp)))
                    else { val high = (56f * p.paise / top).coerceAtLeast(6f) * grow.value
                        Box(Modifier.fillMaxWidth(0.72f).widthIn(max = 18.dp).height(high.coerceAtLeast(1f).dp).background(fill, RoundedCornerShape(6.dp)).then(if (mark && c.barRing.alpha > 0f) Modifier.border(1.5.dp, c.barRing, RoundedCornerShape(6.dp)) else Modifier)) }
                    Text(MONTH_ABBR[b.month.substring(5, 7).toInt() - 1].take(1), color = if (mark) c.ink else c.ink3, style = Look.text(12f, if (mark) FontWeight.SemiBold else FontWeight.Normal), maxLines = 1, softWrap = false, modifier = Modifier.padding(top = 6.dp).clearAndSetSemantics { })
                } }
        }
    }
}

// ---- filters and search ----

@Composable private fun Tools(on: BookFilter, toName: Int, open: Boolean, query: String, modifier: Modifier, onField: (Boolean) -> Unit, onSearch: (Boolean) -> Unit, onQuery: (String) -> Unit, onPick: (BookFilter) -> Unit) {
    val c = Look.colors
    Box(modifier.fillMaxWidth().background(c.page).padding(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 8.dp)) {
        Box(Modifier.fillMaxWidth().height(48.dp)) {
            val fade by animateFloatAsState(if (open) 0f else 1f, tween(160, easing = Look.easeOut), label = "tools")
            if (fade > 0f) Row(Modifier.fillMaxSize().alpha(fade), verticalAlignment = Alignment.CenterVertically) {
                Row(Modifier.weight(1f).graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }.drawWithContent {
                    drawContent(); val w = 20.dp.toPx()
                    drawRect(Brush.horizontalGradient(listOf(Color.Black, Color.Transparent), size.width - w, size.width), Offset(size.width - w, 0f), Size(w, size.height), blendMode = BlendMode.DstIn)
                }.horizontalScroll(rememberScrollState()).testTag("account-chips"), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
                    BookChip("All", null, on == BookFilter.ALL) { onPick(BookFilter.ALL) }; BookChip("Out", null, on == BookFilter.OUT) { onPick(BookFilter.OUT) }; BookChip("In", null, on == BookFilter.IN) { onPick(BookFilter.IN) }
                    if (toName > 0) BookChip("To name", toName, on == BookFilter.TO_NAME) { onPick(BookFilter.TO_NAME) }
                    Spacer(Modifier.width(12.dp))
                }
                Spacer(Modifier.width(4.dp))
                Box(Modifier.size(48.dp).pressable(0.92f) { onSearch(true) }.semantics { contentDescription = "Search payments" }, contentAlignment = Alignment.Center) { LineIcon(LineIcons.SEARCH, c.ink) }
            }
            SearchOver(open, query, onField, onQuery) { onSearch(false) }
        }
    }
}

@Composable private fun BookChip(text: String, count: Int?, on: Boolean, onClick: () -> Unit) {
    val c = Look.colors; val fill by animateColorAsState(if (on) c.ink else c.key, tween(200), label = "chip")
    Row(Modifier.height(44.dp).pressable(0.96f, role = Role.RadioButton, onClick = onClick).semantics { selected = on }.background(fill, RoundedCornerShape(22.dp)).padding(horizontal = 14.dp), verticalAlignment = Alignment.CenterVertically) {
        if (count != null) { Box(Modifier.heightIn(min = 20.dp).widthIn(min = 20.dp).background(c.accent, RoundedCornerShape(10.dp)).padding(horizontal = 5.dp), contentAlignment = Alignment.Center) { Text("$count", color = c.onAccent, style = Look.text(12f, FontWeight.SemiBold, even = true), maxLines = 1) }; Spacer(Modifier.width(8.dp)) }
        Text(text, color = if (on) c.page else c.ink, style = Look.text(14f, FontWeight.SemiBold), maxLines = 1, softWrap = false)
    }
}

/** The search field grows out of its button and covers the row, as on Payments. */
@Composable private fun BoxScope.SearchOver(open: Boolean, query: String, onField: (Boolean) -> Unit, onQuery: (String) -> Unit, onCancel: () -> Unit) {
    val c = Look.colors; val still = noMotion(); val focus = LocalFocusManager.current
    AnimatedVisibility(open, Modifier.align(Alignment.CenterEnd),
        enter = if (still) fadeIn(tween(100)) else expandHorizontally(tween(340, easing = Look.easeOut), Alignment.End) { it / 8 } + fadeIn(tween(100)),
        exit = if (still) fadeOut(tween(100)) else shrinkHorizontally(tween(260, easing = payEaseIn), Alignment.End) { it / 8 } + fadeOut(tween(120, 100, payEaseIn))) {
        val here = remember { FocusRequester() }
        LaunchedEffect(Unit) { if (query.isEmpty()) { delay(120); runCatching { here.requestFocus() } } }
        Row(Modifier.fillMaxWidth().height(48.dp).raised(RoundedCornerShape(24.dp), c.low, c.card).padding(start = 16.dp), verticalAlignment = Alignment.CenterVertically) {
            LineIcon(LineIcons.SEARCH, c.ink2, size = 20.dp); Spacer(Modifier.width(8.dp))
            Marked { BasicTextField(query, onQuery, Modifier.weight(1f).focusRequester(here).onFocusChanged { onField(it.isFocused) }.testTag("account-search").semantics { contentDescription = "Search payments" }, singleLine = true,
                textStyle = Look.text(16f).copy(color = c.ink), cursorBrush = SolidColor(c.ink), keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search), keyboardActions = KeyboardActions(onSearch = { focus.clearFocus() }),
                decorationBox = { field -> Box(contentAlignment = Alignment.CenterStart) { if (query.isEmpty()) Text("Name, category or amount", color = c.ink3, style = Look.text(16f), maxLines = 1, overflow = TextOverflow.Ellipsis); field() } }) }
            Box(Modifier.height(48.dp).pressable { focus.clearFocus(); onCancel() }.padding(horizontal = 16.dp), contentAlignment = Alignment.Center) { Text("Cancel", color = c.ink, style = Look.text(14f, FontWeight.SemiBold)) }
        }
    }
}

/** "+₹540 in, ₹18 out": what came in stands out. */
@Composable private fun flowWords(into: Long, out: Long, hide: Boolean, lead: String = ""): AnnotatedString { val c = Look.colors; return evenAmounts(buildAnnotatedString {
    append(lead); if (into > 0) { withStyle(SpanStyle(color = c.moneyIn, fontWeight = FontWeight.SemiBold)) { append(paid(into, plus = true, hide = hide)) }; append(" in") }
    if (into > 0 && out > 0) append(", "); if (out > 0) append(paid(out, hide = hide) + " out")
}) }

@Composable private fun Found(shown: List<BookEntry>) {
    val c = Look.colors; if (shown.isEmpty()) return
    val into = remember(shown) { shown.sumOf { maxOf(it.flow, 0L) } }; val out = remember(shown) { shown.sumOf { maxOf(-it.flow, 0L) } }
    Text(flowWords(into, out, Privacy.hideBalance, plural(shown.size, "payment", "payments") + if (into + out > 0) ", " else ""), color = c.ink2, style = Look.text(14f), modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 8.dp).testTag("account-found").semantics { liveRegion = LiveRegionMode.Polite })
}

@Composable private fun NothingInBook(empty: Boolean, query: String, onClear: () -> Unit) {
    val c = Look.colors
    Column(Modifier.padding(start = 16.dp, end = 16.dp, top = 24.dp).fillMaxWidth().drawBehind { val w = 1.5.dp.toPx(); drawRoundRect(c.ink.copy(alpha = 0.22f), Offset(w / 2, w / 2), Size(size.width - w, size.height - w), CornerRadius(27.dp.toPx()), Stroke(w, pathEffect = PathEffect.dashPathEffect(floatArrayOf(3 * w, 3 * w)))) }
        .padding(horizontal = 16.dp, vertical = 24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Text(if (empty) "Nothing here yet" else if (query.isNotBlank()) "Nothing matches “${query.trim()}”" else "No payments here", color = c.ink, style = Look.text(17f, FontWeight.SemiBold), textAlign = TextAlign.Center)
        Text(if (empty) "Payments show up as your bank’s SMS arrive, or when you add one with this account." else "Try a name, a category like Food, or an amount.", color = c.ink2, style = Look.text(14f), textAlign = TextAlign.Center, modifier = Modifier.padding(top = 4.dp).widthIn(max = 280.dp))
        if (!empty) { Spacer(Modifier.height(16.dp)); PayButton("Clear", PayButtonLook.TINT, onClick = onClear) }
    }
}

// ---- the passbook ----

/** A strip of the one long sheet: round at its two ends, a perforated edge at the left, and a dashed fold where a month begins. */
@Composable private fun Leaf(first: Boolean, last: Boolean, opens: Boolean, closes: Boolean, modifier: Modifier, content: @Composable ColumnScope.() -> Unit) {
    val c = Look.colors
    Column(modifier.fillMaxWidth().drawBehind {
        val far = 48.dp.toPx(); val r = 28.dp.toPx(); val top = if (first) 0f else -far; val end = if (last) size.height else size.height + far
        // Each strip draws its own part of the sheet's soft shadow, never over its neighbours.
        clipRect(-far, if (first) -far else 0f, size.width + far, if (last) size.height + far else size.height) {
            drawIntoCanvas { k -> for (s in c.low) k.drawRoundRect(0f, top, size.width, end, r, r, Paint().apply { color = c.card; asFrameworkPaint().setShadowLayer((s.blur * 0.866f).dp.toPx(), 0f, s.y.dp.toPx(), s.color.toArgb()) }) }
            drawRoundRect(c.card, Offset(0f, top), Size(size.width, end - top), CornerRadius(r))
        }
        val px = 1.dp.toPx(); val from = if (first || opens) 16 * px else 0f; val to = if (last || closes) size.height - 16 * px else size.height
        if (to > from) drawLine(c.line, Offset(15 * px, from), Offset(15 * px, to), 2 * px, pathEffect = PathEffect.dashPathEffect(floatArrayOf(4 * px, 5 * px)))
        if (opens) { val w = 2 * px; drawLine(c.page, Offset(0f, w / 2), Offset(size.width, w / 2), w, pathEffect = PathEffect.dashPathEffect(floatArrayOf(3 * w, 3 * w))) }
    }.padding(start = 32.dp, end = 16.dp, top = if (first || opens) 16.dp else 0.dp, bottom = if (closes) 12.dp else 0.dp), content = content)
}

@Composable private fun Head(m: BookMonth, today: String) {
    val c = Look.colors; val turn = payTurn()
    Column(Modifier.fillMaxWidth().testTag("month-" + m.month)) {
        FlowRow(Modifier.fillMaxWidth().padding(bottom = 12.dp), Arrangement.SpaceBetween) {
            Text(payMonth(m.month, today), color = c.ink, style = Look.text(20f, FontWeight.SemiBold, Look.fonts.title), modifier = Modifier.padding(end = 12.dp).semantics { heading() })
            if (m.into + m.out > 0) Text(flowWords(m.into, m.out, turn.hidden), color = c.ink2, style = Look.text(13.5f), modifier = Modifier.align(Alignment.CenterVertically).then(turn.modifier))
        }
        Box(Modifier.fillMaxWidth().height(2.dp).background(c.ink))
    }
}

@Composable private fun PayBookLine(e: BookEntry, name: String, newDay: Boolean, month: String, onClick: (Rect) -> Unit) {
    val c = Look.colors; val d = LocalDensity.current; val turn = payTurn(); val meta = bookMeta(e); val hide = turn.hidden
    val sum = paid(e.paise, e.into, hide); val left = e.after?.takeIf { !e.twice }?.let { (if (e.bankSaid) "" else "about ") + paid(it, hide = hide) }
    val nameStyle = Look.text(15.5f, FontWeight.SemiBold, line = 1.3.em); val sumStyle = Look.text(15.5f, FontWeight.SemiBold, line = 1.3.em, even = true); val leftStyle = Look.text(13f, even = true).let { if (e.bankSaid) it else it.copy(fontStyle = FontStyle.Italic) }
    val dayWide = 34.dp * d.fontScale.coerceAtMost(1.3f)
    // With large letters, or where a word of the name wouldn't fit beside it, the amount goes under the name.
    val measurer = rememberTextMeasurer(); val screen = LocalConfiguration.current.screenWidthDp
    val under = d.fontScale > 1.15f || remember(name, sum, left, screen, d, nameStyle) {
        fun w(t: String, st: TextStyle) = measurer.measure(t, st, softWrap = false, maxLines = 1).size.width
        val beside = with(d) { (screen - 80).dp.toPx() - dayWide.toPx() - 24.dp.toPx() } - maxOf(w(sum, sumStyle), left?.let { w(it, leftStyle) } ?: 0)
        name.split(' ').maxOf { w(it, nameStyle) } + (if (meta == null) with(d) { 24.dp.toPx() } else 0f) > beside }
    val figures: @Composable (Alignment.Horizontal) -> Unit = { side -> Column(turn.modifier, horizontalAlignment = side) {
        Text(sum, color = if (e.twice) c.ink3 else if (e.into) c.moneyIn else c.ink, style = sumStyle, textDecoration = if (e.twice) TextDecoration.LineThrough else null, maxLines = 1, softWrap = false)
        if (left != null) Text(left, color = if (e.bankSaid) c.ink2 else c.ink3, style = leftStyle, maxLines = 1, softWrap = false, modifier = Modifier.padding(top = 2.dp))
    } }
    val elsewhere = e.date.take(7) != month; val say = weekday(e.date) + " " + dayMonth(e.date)
    Column(Modifier.fillMaxWidth().growsFrom(1f, onClick = onClick).testTag("book-row").semantics(mergeDescendants = true) {
        contentDescription = listOfNotNull(name, meta ?: "not named yet", say, if (Privacy.hideBalance) "amounts hidden" else sum + (if (e.into) " in" else " out"), if (Privacy.hideBalance || e.twice) null else e.after?.let { "balance after it " + (if (e.bankSaid) "" else "about ") + paid(it) }).joinToString(", ") }) {
        Row(Modifier.fillMaxWidth().heightIn(min = 60.dp).padding(vertical = 10.dp).clearAndSetSemantics { }) {
            Column(Modifier.width(dayWide)) { if (newDay) {
                FitText(e.date.substring(8, 10).toInt().toString(), c.ink, 18.sp, style = Look.text(18f, FontWeight.SemiBold, line = 1.15.em, even = true), minScale = 0.6f)
                FitText(if (elsewhere) MONTH_ABBR[e.date.substring(5, 7).toInt() - 1] else weekday(e.date), c.ink3, 12.sp, style = Look.text(12f, line = 1.2.em), minScale = 0.6f) } }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Row { if (meta == null) { Box(Modifier.padding(top = 1.dp).size(18.dp).background(c.accent, RoundedCornerShape(6.dp)), contentAlignment = Alignment.Center) { Text("?", color = c.onAccent, style = Look.text(12f, FontWeight.SemiBold, line = 1.em).copy(fontSize = with(d) { 12.dp.toSp() })) }; Spacer(Modifier.width(6.dp)) }
                    Text(name, color = c.ink, style = nameStyle) }
                Text(meta ?: "What was this?", color = if (meta == null) c.ink else c.ink2, style = Look.text(13f, if (meta == null) FontWeight.SemiBold else FontWeight.Normal), modifier = Modifier.padding(top = 2.dp))
                if (under) Box(Modifier.padding(top = 4.dp)) { figures(Alignment.Start) }
            }
            if (!under) { Spacer(Modifier.width(12.dp)); figures(Alignment.End) }
        }
        Box(Modifier.fillMaxWidth().height(1.dp).background(c.line))
    }
}

/** The bank's last word, or yours, in its place between the payments: above it Zelu has counted. */
@Composable private fun WordLine(w: LastWord, today: String, onClick: () -> Unit) {
    val c = Look.colors; val turn = payTurn(); val stamp = if (w.typed) "YOU TYPED" else "BANK SAID"
    Row(Modifier.out(12.dp).pressable(0.985f, onClick = onClick).testTag("bank-said").semantics(mergeDescendants = true) { }.background(c.chip, RoundedCornerShape(12.dp)).padding(12.dp)) {
        FlowRow(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Arrangement.spacedBy(8.dp)) {
            Box(Modifier.align(Alignment.CenterVertically).rotate(-4f).border(1.5.dp, c.ink, RoundedCornerShape(6.dp)).padding(horizontal = 8.dp, vertical = 2.dp)) { Text(stamp, color = c.ink, style = Look.text(12f, FontWeight.SemiBold, Look.fonts.word, spacing = 0.06.em), maxLines = 1, softWrap = false) }
            Text(strongAmounts(paid(w.paise, hide = turn.hidden) + " on " + homeDate(w.date, today), c.ink), color = c.ink2, style = Look.text(14f), modifier = Modifier.align(Alignment.CenterVertically).then(turn.modifier))
        }
    }
}

/** Money that moved without a message: the bank's figure went another way than these payments. */
@Composable private fun GapLine(unseen: Long, onClick: () -> Unit) {
    val c = Look.colors; val turn = payTurn()
    Row(Modifier.padding(vertical = 8.dp).out(12.dp).pressable(0.985f, onClick = onClick).testTag("book-gap").semantics(mergeDescendants = true) { }.heightIn(min = 48.dp).drawBehind { val w = 1.5.dp.toPx(); drawRoundRect(c.ink.copy(alpha = 0.28f), Offset(w / 2, w / 2), Size(size.width - w, size.height - w), CornerRadius(12.dp.toPx()), Stroke(w, pathEffect = PathEffect.dashPathEffect(floatArrayOf(3 * w, 3 * w)))) }
        .padding(horizontal = 12.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(strongAmounts(bookGapWords(unseen) { paid(it, hide = turn.hidden) }, c.ink), color = c.ink2, style = Look.text(13.5f), modifier = Modifier.weight(1f).then(turn.modifier))
        Spacer(Modifier.width(8.dp)); LineIcon(INFO, c.ink3, size = 16.dp)
    }
}

@Composable private fun Forward(p: BookPoint) {
    val c = Look.colors; val turn = payTurn()
    FlowRow(Modifier.fillMaxWidth().padding(top = 12.dp, bottom = 4.dp), Arrangement.SpaceBetween) {
        Text("Brought forward", color = c.ink2, style = Look.text(13.5f), modifier = Modifier.padding(end = 12.dp))
        Text((if (p.sure) "" else "about ") + paid(p.paise, hide = turn.hidden), color = c.ink, style = Look.text(13.5f, FontWeight.SemiBold, even = true), maxLines = 1, softWrap = false, modifier = turn.modifier)
    }
}

/** Reaches [by] past both sides of the column it stands in. */
private fun Modifier.out(by: Dp): Modifier = layout { m, k ->
    val more = by.roundToPx(); val p = m.measure(k.copy(minWidth = k.maxWidth + 2 * more, maxWidth = k.maxWidth + 2 * more)); layout(k.maxWidth, p.height) { p.place(-more, 0) } }
