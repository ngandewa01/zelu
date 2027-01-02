package com.koolicream.zelu

import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.layout.MeasureScope
import androidx.compose.ui.layout.MeasureResult
import androidx.compose.ui.layout.MeasurePolicy
import androidx.compose.ui.layout.Measurable
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.IntrinsicMeasureScope
import androidx.compose.ui.layout.IntrinsicMeasurable
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import androidx.compose.ui.semantics.heading

// Small parts that Payments, the payment page and the shop page draw alike.

/** The mock's curve for things that leave: slow, then gone. */
internal val payEaseIn = androidx.compose.animation.core.CubicBezierEasing(0.55f, 0f, 1f, 0.45f)

private val hidden get() = Privacy.hideBalance
/** An amount as shown: hidden ones always have the same width of dots, so they never hint at their size. */
internal fun paid(paise: Long, plus: Boolean = false, hide: Boolean = hidden): String = (if (plus) "+" else "") + if (hide) HOME_MASK else payMoney(paise)
/** Totals are whole rupees. */
internal fun paidTotal(paise: Long, plus: Boolean = false, hide: Boolean = hidden): String = (if (plus) "+" else "") + if (hide) HOME_MASK else money(paise / 100.0)

/** An amount that turns over with the eye, in its place down the screen: the higher ones first. */
@Composable internal fun payTurn(): EyeTurn {
    val y = remember { FloatArray(1) }; val row = with(LocalDensity.current) { 56.dp.toPx() }
    val turn = rememberEyeTurn((y[0] / row).toInt())
    return EyeTurn(turn.hidden, Modifier.onGloballyPositioned { y[0] = it.positionInWindow().y }.then(turn.modifier))
}

/** Every payment as Payments shows it, worked out again only when something it rests on changes. The tab and both pages share it. */
private object PayMemo { var rows: List<Row>? = null; var facts: PayFacts? = null; var out: List<PayItem> = emptyList() }
/** Which payments you gave a name of their own: a move between your accounts keeps it instead of "Moved to ...". */
private object PayTitles { var rows: List<Row>? = null; var given by mutableStateOf<Set<String>>(emptySet()) }
private fun titlesGiven(c: android.content.Context): Set<String> = try {
    Storage.snapshot(c)["title_overrides.json"]?.let { t -> org.json.JSONObject(t).let { o -> o.keys().asSequence().filterNot { o.optString(it).startsWith("|") }.toSet() } } ?: emptySet()
} catch (e: Exception) { CrashLog.warn("titlesGiven", e); emptySet() }

@Composable internal fun rememberPayItems(s: AppState): List<PayItem> {
    val rows = s.rows; val context = LocalContext.current.applicationContext
    LaunchedEffect(rows) { if (PayTitles.rows !== rows) { PayTitles.rows = rows; PayTitles.given = withContext(Dispatchers.IO) { titlesGiven(context) } } }
    val facts = PayFacts(Analytics.notCounted, s.catOff, s.excludeEmi, RefundFor.byId, PayTitles.given)
    return remember(rows, facts) {
        if (PayMemo.rows !== rows || PayMemo.facts != facts) { PayMemo.out = payItems(rows, facts); PayMemo.rows = rows; PayMemo.facts = facts }
        PayMemo.out
    }
}
/** Works out Payments' list a moment after Home has settled, so opening the tab the first time doesn't stand still for it. */
@Composable internal fun PaymentsAhead(s: AppState) {
    val rows = s.rows; val context = LocalContext.current.applicationContext; val away = s.view != Tab.PAYEES
    LaunchedEffect(rows, away) {
        if (!away || rows.isEmpty() || PayMemo.rows === rows) return@LaunchedEffect
        kotlinx.coroutines.delay(400)
        if (PayTitles.rows !== rows) { val given = withContext(Dispatchers.IO) { titlesGiven(context) }; PayTitles.rows = rows; PayTitles.given = given }
        val facts = PayFacts(Analytics.notCounted, s.catOff, s.excludeEmi, RefundFor.byId, PayTitles.given)
        val out = withContext(Dispatchers.Default) { payItems(rows, facts) }
        PayMemo.out = out; PayMemo.rows = rows; PayMemo.facts = facts
    }
}

@Composable internal fun rememberPayAccounts(s: AppState): PayAccounts =
    remember(s.rows, s.registry) { PayAccounts(s.rows.mapTo(LinkedHashSet()) { it.account }) { k -> s.registry[k]?.second?.takeIf { it.isNotBlank() && s.registry[k]?.first == "accepted" } ?: AccountBook.guessType(k) } }
@Composable internal fun rememberPeople(s: AppState): Set<String> = remember(s.rows, s.groups) { knownPeople(s.rows, s.groups.values) }

/** Things rise into place one after the other, 8 up and fading in. */
internal fun Modifier.riseIn(order: Int, on: Boolean = true, wait: Int = 0, step: Int = 45, time: Int = 320): Modifier = composed {
    val still = noMotion()
    val k = remember { Animatable(if (on && !still) 0f else 1f) }
    LaunchedEffect(Unit) { if (k.value < 1f) k.animateTo(1f, tween(time, wait + order * step, Look.easeOut)) }
    graphicsLayer { alpha = k.value; translationY = (1f - k.value) * 8.dp.toPx() }
}

/** A button of the mock: solid ink, a quiet tint, or words alone. */
internal enum class PayButtonLook { INK, TINT, TEXT }
@Composable internal fun PayButton(text: String, look: PayButtonLook, modifier: Modifier = Modifier, enabled: Boolean = true, color: Color? = null, onClick: () -> Unit) {
    val c = Look.colors
    // With large letters a word that has no room is drawn a little smaller, never cut.
    Box(modifier.height(44.dp).pressable(enabled = enabled, onClick = onClick).alpha(if (enabled) 1f else 0.4f).clip(RoundedCornerShape(24.dp))
        .background(when (look) { PayButtonLook.INK -> c.ink; PayButtonLook.TINT -> c.chip; PayButtonLook.TEXT -> Color.Transparent }).padding(horizontal = if (look == PayButtonLook.TEXT) 12.dp else 16.dp), contentAlignment = Alignment.Center) {
        Text(text, color = color ?: if (look == PayButtonLook.INK) c.page else c.ink, style = Look.text(14f, FontWeight.SemiBold), maxLines = 1, softWrap = false, modifier = Modifier.shrinks())
    }
}

/** What stands for a payment: its letters, an arrow for money in, two arrows for a move, "?" for one to name. */
@Composable internal fun PayTile(i: PayItem, name: String, size: Dp, corner: Dp, letters: Float, icon: Dp) {
    val c = Look.colors
    if (!i.unnamed && i.type == PayType.OUT) { ShopMark(name, size, corner, letters); return }
    val fill = when { i.unnamed -> c.accent; i.type == PayType.IN -> c.ink; else -> c.chip }
    Box(Modifier.size(size).background(fill, RoundedCornerShape(corner)).clearAndSetSemantics { }, contentAlignment = Alignment.Center) {
        when {
            i.type == PayType.IN -> LineIcon(LineIcons.MONEY_IN, c.page, size = icon)
            i.type == PayType.MOVE -> LineIcon(LineIcons.SWAP, c.ink2, size = icon)
            else -> Text(if (i.unnamed) "?" else tileLetters(name), color = if (!i.unnamed) c.ink else if (ZTheme.dark) c.onAccent else c.ink2, style = Look.text(letters, FontWeight.SemiBold, Look.fonts.figure), maxLines = 1, softWrap = false)
        }
    }
}

@Composable internal fun PayTagPill(words: String, modifier: Modifier = Modifier) {
    val c = Look.colors
    Box(modifier.height(20.dp).background(c.chip, RoundedCornerShape(8.dp)).padding(horizontal = 8.dp), contentAlignment = Alignment.Center) {
        Text(words, color = c.ink2, style = Look.text(12f, FontWeight.Medium), maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis)
    }
}

/** Which money from a person still waits for "What was this?": the payments tab gives it, everywhere else none asks. */
internal val LocalPayAsk = androidx.compose.runtime.staticCompositionLocalOf<(PayItem) -> Boolean> { { false } }

/** One payment on the time line. [date] is the short day over the time when the list is by size. */
@Composable internal fun PayLine(i: PayItem, accounts: PayAccounts, up: Boolean, down: Boolean, date: String? = null, picked: Boolean? = null, onLong: (() -> Unit)? = null, onClick: (Rect?) -> Unit) {
    val c = Look.colors; val r = i.row
    val asks = LocalPayAsk.current(i)
    val time = TxnTime.label(r); val name = payName(i, accounts); val meta = if (asks) null else payMeta(i, accounts); val tag = payTagWords(i)
    val into = i.type == PayType.IN; val turn = payTurn(); val sum = paid(i.paise, into, turn.hidden)
    val quiet = i.type == PayType.MOVE || i.tag == PayTag.DUPLICATE || i.tag == PayTag.NOT_COUNTED || i.tag == PayTag.OUT_OF_BUDGET
    val place = remember { arrayOfNulls<LayoutCoordinates>(1) }
    // On a narrow phone a long name takes more lines, as on Home, and no word is broken in two: a long word gets a little smaller.
    val screen = LocalConfiguration.current.screenWidthDp; val narrow = screen < 350 || LocalConfiguration.current.fontScale > 1.45f; val lines = if (narrow) 3 else 1
    val sumStyle = Look.text(16f, FontWeight.SemiBold, even = true); val measurer = rememberTextMeasurer(); val density = LocalDensity.current
    val nameStyle = Look.text(16f, FontWeight.SemiBold, line = 1.3.em)
    fun longest(words: String, style: TextStyle) = if (words.isEmpty()) 0 else words.split(' ').maxOf { measurer.measure(it, style, softWrap = false, maxLines = 1).size.width }
    // Where the words would take three lines beside the amount, or one would have to shrink a lot, or it is a move with its two accounts to tell, the amount goes under them.
    val beside = with(density) { (screen - 212).dp.toPx() } - measurer.measure(sum, sumStyle, softWrap = false, maxLines = 1).size.width - 1f
    // On a wider phone a name that would be cut takes the whole width, on two lines if it must, and the amount moves down beside the quiet line, as on Home.
    val down2 = !narrow && measurer.measure(name, nameStyle, softWrap = false, maxLines = 1).size.width > beside
    fun fitted(words: String, style: TextStyle, room: Float): TextStyle { val wish = style.fontSize.value; val size = words.split(' ').filter { it.isNotEmpty() }.minOfOrNull { fitSize(measurer, it, style, wish, room) } ?: wish
        return if (size >= wish) style else style.copy(fontSize = size.coerceAtLeast(wish * 0.72f).sp) }
    fun rows(words: String, style: TextStyle) = measurer.measure(words, fitted(words, style, beside), constraints = Constraints(maxWidth = beside.toInt().coerceAtLeast(1))).lineCount
    val under = narrow && (i.type == PayType.MOVE || beside < 0.86f * maxOf(longest(name, nameStyle), longest(meta.orEmpty(), Look.text(14f))) || rows(name, nameStyle) > 2 || (meta == null && rows("What was this?", Look.text(14f, FontWeight.SemiBold)) > 1))
    fun whole(words: String, style: TextStyle) = if (!narrow || words.isEmpty()) style else fitted(words, style, if (under) with(density) { (screen - 204).dp.toPx() } - 1f else beside)
    val amount: @Composable () -> Unit = {
        Text(sum, color = if (quiet) c.ink3 else if (into) c.moneyIn else c.ink,
            style = sumStyle.copy(textDecoration = if (i.tag == PayTag.DUPLICATE) TextDecoration.LineThrough else null), maxLines = 1, softWrap = false, modifier = turn.modifier.clearAndSetSemantics { })
    }
    Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min).heightIn(min = 72.dp).onGloballyPositioned { place[0] = it }
        .then(if (onLong != null) Modifier.holdable(longLabel = if (picked == null) "Pick several" else "Pick", onLong = onLong) { onClick(place[0]?.takeIf { it.isAttached }?.boundsInWindow()) }
            else Modifier.pressable(0.985f) { onClick(place[0]?.takeIf { it.isAttached }?.boundsInWindow()) })
        .semantics(mergeDescendants = true) { if (picked != null) selected = picked; contentDescription = listOfNotNull(name, if (into) "money in" else meta ?: "not named yet", listOfNotNull(date, time).joinToString(" "), if (hidden) "amount hidden" else sum, tag).filter { it.isNotEmpty() }.joinToString(", ") },
        verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.width(64.dp).clearAndSetSemantics { }, horizontalAlignment = Alignment.End) {
            if (date != null) Text(date, color = c.ink, style = Look.text(sideSize(), FontWeight.SemiBold, line = 1.25.em, even = true), maxLines = 1, softWrap = false)
            Text(time, color = c.ink2, style = Look.text(sideSize(), line = if (date != null) 1.25.em else 1.4.em, even = true), textAlign = TextAlign.End, maxLines = 1, softWrap = false)
        }
        Spacer(Modifier.width(8.dp))
        Rail(if (!i.unnamed) Modifier else Modifier.drawWithContent {
            drawContent()
            val at = Offset(size.width / 2, size.height / 2)
            if (c.dotRing != Color.Transparent) drawCircle(c.dotRing, 6.5.dp.toPx(), at)
            drawCircle(c.accent, 5.dp.toPx(), at)
        }, up = up, down = down, dot = !i.unnamed)
        Spacer(Modifier.width(8.dp))
        // Picked (long press in Payments): the tile turns to ink with a tick.
        if (picked == true) PickMark(44.dp, 14.dp) else PayTile(i, name, 44.dp, 14.dp, 15f, 16.dp)
        Spacer(Modifier.width(8.dp))
        Column(Modifier.weight(1f).padding(vertical = 8.dp).clearAndSetSemantics { }) {
            Text(name, color = c.ink, style = whole(name, nameStyle), maxLines = if (down2) 2 else lines, overflow = TextOverflow.Ellipsis)
            Row(Modifier.padding(top = 2.dp), verticalAlignment = Alignment.CenterVertically) {
                // The tag stands beside the category, or under it where the two don't fit.
                SideOrUnder(Modifier.weight(1f), under = 4.dp) {
                    if (meta == null) { val ask = Look.text(14f, FontWeight.SemiBold)
                        // Beside an amount with paise it gets a little smaller, so its question mark is never cut.
                        val fit = if (narrow) 14f else fitSize(measurer, "What was this?", ask, 14f, beside).coerceAtLeast(12f)
                        Text("What was this?", color = c.ask, style = ask.copy(fontSize = fit.sp), maxLines = if (narrow) lines else 2) }
                    else if (meta.isNotEmpty()) Text(meta, color = c.ink2, style = if (i.type == PayType.MOVE) Look.text(14f) else whole(meta, Look.text(14f)), maxLines = if (i.type == PayType.MOVE) 1 else lines, overflow = TextOverflow.Ellipsis)
                    if (tag != null) PayTagPill(tag, Modifier.wrapContentWidth(Alignment.Start, unbounded = true))    // under the category it may reach below the amount
                }
                if (down2) { Spacer(Modifier.width(8.dp)); amount() }
            }
            if (under) Box(Modifier.padding(top = 4.dp)) { amount() }
        }
        if (!under && !down2) { Spacer(Modifier.width(8.dp)); amount() }
    }
}

/** The heading over a day or a month: its name, then what was spent, or came in when nothing was spent. */
@Composable internal fun PayHeading(title: String, spent: Long, into: Long, whole: Boolean = false) {
    val c = Look.colors
    val turn = payTurn()
    fun say(p: Long, plus: Boolean = false) = if (whole) paidTotal(p, plus, turn.hidden) else paid(p, plus, turn.hidden)
    Row(Modifier.fillMaxWidth().padding(bottom = 8.dp).heightIn(min = 28.dp)) {
        Text(title, color = c.ink, style = Look.text(18f, FontWeight.SemiBold, Look.fonts.title), maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f).alignByBaseline().semantics { heading() })
        Spacer(Modifier.width(12.dp))
        if (spent > 0) Text(say(spent), color = c.ink2, style = Look.text(14f, even = true), maxLines = 1, softWrap = false, modifier = Modifier.alignByBaseline().then(turn.modifier))
        else if (into > 0) Text(say(into, true), color = c.moneyIn, style = Look.text(14f, FontWeight.SemiBold, even = true), maxLines = 1, softWrap = false, modifier = Modifier.alignByBaseline().then(turn.modifier))
    }
}

/** Two choices with an ink spot that glides between them. */
@Composable internal fun PaySeg(options: List<String>, picked: Int, modifier: Modifier = Modifier, onPick: (Int) -> Unit) {
    val c = Look.colors
    BoxWithConstraints(modifier.fillMaxWidth().height(48.dp).clip(RoundedCornerShape(24.dp)).background(c.chip).padding(4.dp)) {
        val w = maxWidth / options.size
        val x by animateDpAsState(w * picked, tween(300, easing = Look.easeOut), label = "seg")
        Box(Modifier.offset(x).size(w, 40.dp).background(c.ink, RoundedCornerShape(20.dp)))
        Row {
            options.forEachIndexed { i, o ->
                Box(Modifier.width(w).height(40.dp).pressable(1f, role = Role.RadioButton) { onPick(i) }.semantics { selected = i == picked }, contentAlignment = Alignment.Center) {
                    Text(o, color = if (i == picked) c.page else c.ink2, style = Look.text(14f, FontWeight.SemiBold), maxLines = 1, softWrap = false, modifier = Modifier.padding(horizontal = 8.dp).shrinks())
                }
            }
        }
    }
}

/** A category to pick: its icon over its name. */
@Composable internal fun CategoryButton(label: String, icon: String, on: Boolean, height: Dp, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val c = Look.colors; val ink = if (on) c.page else c.ink
    Column(modifier.fillMaxWidth().heightIn(min = height).pressable(0.96f, onClick = onClick).semantics { selected = on }.background(if (on) c.ink else c.key, RoundedCornerShape(20.dp)).padding(horizontal = 4.dp, vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
        LineIcon(icon, ink)
        Spacer(Modifier.height(4.dp))
        // Two words may take two lines, so they stay as large as the rest; one long word shrinks a little.
        WholeWords(label, ink, Look.text(13f, FontWeight.SemiBold, line = 1.15.em))
    }
}

/** The six answers offered for a payment nothing could sort, as the mock draws them: the word shown, and the category it is saved as. */
internal val NAMING = listOf("Food" to "Food", "Groceries" to "Groceries", "Transport" to "Travel", "Shopping" to "Shopping", "Bills" to "Bills", "Health" to "Health")

/** The six answers and, across the foot, the way to every other category. [on]: the category chosen; [onMore] opens the full list. */
@Composable internal fun NamingGrid(on: String?, onMore: () -> Unit, onPick: (category: String) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        NAMING.chunked(3).forEach { line -> Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            line.forEach { (label, cat) -> CategoryButton(label, LineIcons.ofCategory(label), on == cat, 72.dp, Modifier.weight(1f)) { onPick(cat) } }
        } }
        val c = Look.colors; val other = on != null && NAMING.none { it.second == on }; val ink = if (other) c.page else c.ink
        Row(Modifier.fillMaxWidth().heightIn(min = 52.dp).pressable(0.98f, onClick = onMore).semantics { selected = other }.background(if (other) c.ink else c.key, RoundedCornerShape(20.dp)).padding(horizontal = 16.dp).testTag("naming-more"),
            Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally), Alignment.CenterVertically) {
            LineIcon(LineIcons.ofCategory(if (other) on!! else "Other"), ink, size = 20.dp)
            Text(if (other) catName(on!!) else "Something else", color = ink, style = Look.text(14f, FontWeight.SemiBold), maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

/** A rubber stamp that lands on a card, turned a little. */
@Composable internal fun Stamp(word: String, modifier: Modifier = Modifier) {
    val c = Look.colors; val still = noMotion()
    val k = remember { Animatable(if (still) 1f else 0f) }
    LaunchedEffect(Unit) { if (!still) k.animateTo(1f, tween(240, easing = Look.easeOut)) }
    Box(modifier.rotate(-12f).scale(1.4f - 0.4f * k.value).alpha(k.value).background(c.card, RoundedCornerShape(8.dp)).border(2.dp, c.ink, RoundedCornerShape(8.dp)).padding(horizontal = 14.dp, vertical = 6.dp).clearAndSetSemantics { }) {
        Text(word, color = c.ink, style = Look.text(20f, FontWeight.SemiBold, Look.fonts.word, spacing = 0.06.em), maxLines = 1, softWrap = false)
    }
}

/** Dashes across the width, 1.5 thick. */
internal fun Modifier.dashedTop(color: Color, thick: Dp = 1.5.dp): Modifier = drawBehind {
    val w = thick.toPx(); drawLine(color, Offset(0f, w / 2), Offset(size.width, w / 2), w, pathEffect = PathEffect.dashPathEffect(floatArrayOf(3 * w, 3 * w)))
}
internal fun Modifier.dashedBottom(color: Color): Modifier = drawBehind {
    val w = 1.dp.toPx(); drawLine(color, Offset(0f, size.height - w / 2), Offset(size.width, size.height - w / 2), w, pathEffect = PathEffect.dashPathEffect(floatArrayOf(3 * w, 3 * w)))
}
internal fun Modifier.lineTop(color: Color): Modifier = drawBehind { drawLine(color, Offset(0f, 0.5.dp.toPx()), Offset(size.width, 0.5.dp.toPx()), 1.dp.toPx()) }
internal fun Modifier.lineBottom(color: Color): Modifier = drawBehind { drawLine(color, Offset(0f, size.height - 0.5.dp.toPx()), Offset(size.width, size.height - 0.5.dp.toPx()), 1.dp.toPx()) }

/** A small label over a group: 13, quiet. */
@Composable internal fun PayLabel(text: String, modifier: Modifier = Modifier) = Text(text, color = Look.colors.ink3, style = Look.text(13f, FontWeight.Medium), modifier = modifier.padding(bottom = 8.dp))

/** Keeps a line of text exactly [h] high, as the mock's big figures are, though the letters' own box is taller. */
internal fun Modifier.lineBox(h: Dp): Modifier = height(h).wrapContentHeight(Alignment.CenterVertically, unbounded = true)

/** A name with a pencil in a small circle beside it. */
@Composable internal fun NameButton(name: String, detail: String? = null, centered: Boolean = false, onClick: () -> Unit) {
    val c = Look.colors
    Column(Modifier.offset(x = if (centered) 0.dp else (-8).dp).pressable(0.98f, label = "Rename", onClick = onClick).testTag("pay-name").heightIn(min = 48.dp).padding(horizontal = 8.dp, vertical = 4.dp),
        horizontalAlignment = if (centered) Alignment.CenterHorizontally else Alignment.Start, verticalArrangement = Arrangement.Center) {
        Row(Modifier.heightIn(min = 30.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(name, color = c.ink, style = Look.text(21f, FontWeight.SemiBold, Look.fonts.title, line = 1.2.em), textAlign = if (centered) TextAlign.Center else TextAlign.Start, modifier = Modifier.weight(1f, fill = false))
            Spacer(Modifier.width(8.dp))
            Box(Modifier.size(28.dp).background(c.chip, RoundedCornerShape(14.dp)), contentAlignment = Alignment.Center) { LineIcon(LineIcons.PENCIL, c.ink2, size = 14.dp) }
        }
        if (detail != null) Text(detail, color = c.ink2, style = Look.text(14f), modifier = Modifier.padding(top = 2.dp))
    }
}

/** The style of a bank message: typewriter letters. */
internal fun smsStyle(size: Float, line: Float): TextStyle = Look.text(size, line = line.em).copy(fontFamily = androidx.compose.ui.text.font.FontFamily.Monospace)

/** One rounded bar standing on [base], growing from nothing when [grow] is below 1. */
internal fun androidx.compose.ui.graphics.drawscope.DrawScope.payBar(x: Float, w: Float, h: Float, base: Float, radius: Float, fill: Color, ring: Color? = null, grow: Float = 1f, alpha: Float = 1f) {
    val tall = h * grow; if (tall <= 0f) return
    if (alpha < 1f) {
        drawContext.canvas.saveLayer(androidx.compose.ui.geometry.Rect(x - 4f * density, base - tall - 4f * density, x + w + 4f * density, base + 4f * density), androidx.compose.ui.graphics.Paint().also { it.alpha = alpha })
        payBar(x, w, h, base, radius, fill, ring, grow); drawContext.canvas.restore(); return
    }
    val r = CornerRadius(minOf(radius, tall / 2))
    if (ring != null && ring != Color.Transparent) { val o = 0.75.dp.toPx(); drawRoundRect(ring, Offset(x - o, base - tall - o), Size(w + 2 * o, tall + 2 * o), CornerRadius(r.x + o)) ; drawRoundRect(fill, Offset(x + o, base - tall + o), Size(w - 2 * o, (tall - 2 * o).coerceAtLeast(0f)), CornerRadius((r.x - o).coerceAtLeast(0f))) }
    else drawRoundRect(fill, Offset(x, base - tall), Size(w, tall), r)
}

/** Whether the keyboard is up, in the window this is called in. Before Android 11 that can't be told. */
@Composable internal fun keyboardOpen(): Boolean {
    val keys = WindowInsets.ime; val density = LocalDensity.current
    return remember(density) { androidx.compose.runtime.derivedStateOf { keys.getBottom(density) > 0 } }.value
}

/** While this is shown the keyboard lies over the screen instead of pushing it up under the clock. The screen keeps its field in view itself. */
@Composable internal fun KeyboardOver() {
    val context = LocalContext.current
    androidx.compose.runtime.DisposableEffect(context) {
        var c: android.content.Context? = context; while (c is android.content.ContextWrapper && c !is android.app.Activity) c = c.baseContext
        val w = (c as? android.app.Activity)?.window; val was = w?.attributes?.softInputMode
        val how = if (android.os.Build.VERSION.SDK_INT >= 30) android.view.WindowManager.LayoutParams.SOFT_INPUT_ADJUST_NOTHING else @Suppress("DEPRECATION") android.view.WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE
        w?.setSoftInputMode(how)
        onDispose { if (was != null) w.setSoftInputMode(was) }
    }
}

/** A line of 1.5, in whole dots and never more than that, as browsers draw it. */
@Composable internal fun fineLine(): Dp { val d = LocalDensity.current.density; return ((kotlin.math.floor(1.5f * d).coerceAtLeast(1f) - 0.05f) / d).dp }

/** Marked text in the accent, as in the mock. */
@Composable internal fun Marked(content: @Composable () -> Unit) {
    val c = Look.colors
    androidx.compose.runtime.CompositionLocalProvider(androidx.compose.foundation.text.selection.LocalTextSelectionColors provides androidx.compose.foundation.text.selection.TextSelectionColors(c.ink, c.accent.copy(alpha = 0.55f)), content = content)
}

/** Things side by side, or one under the other where they don't fit; the lower ones then start [pull] to the left, for words with room round them. A plain flow row tells the row around it the wrong height for its second line. */
@Composable internal fun SideOrUnder(modifier: Modifier = Modifier, gap: Dp = 8.dp, under: Dp = 8.dp, pull: Dp = 0.dp, content: @Composable () -> Unit) = Layout(content, modifier, remember(gap, under, pull) { SideOrUnderPolicy(gap, under, pull) })
private class SideOrUnderPolicy(private val gap: Dp, private val under: Dp, private val pull: Dp) : MeasurePolicy {
    override fun MeasureScope.measure(measurables: List<Measurable>, constraints: Constraints): MeasureResult {
        val g = gap.roundToPx(); val u = under.roundToPx(); val wide = measurables.sumOf { it.maxIntrinsicWidth(Constraints.Infinity) } + g * (measurables.size - 1)
        val all = measurables.map { it.measure(constraints.copy(minWidth = 0, minHeight = 0)) }; val side = wide <= constraints.maxWidth
        val high = if (side) all.maxOfOrNull { it.height } ?: 0 else all.sumOf { it.height } + u * (all.size - 1)
        return layout(constraints.maxWidth, high) { var at = 0; all.forEach { if (side) { it.place(at, (high - it.height) / 2); at += it.width + g } else { it.place(if (at == 0) 0 else -pull.roundToPx(), at); at += it.height + u } } }
    }
    override fun IntrinsicMeasureScope.minIntrinsicHeight(measurables: List<IntrinsicMeasurable>, width: Int): Int {
        val high = measurables.map { it.minIntrinsicHeight(width) }
        return if (measurables.sumOf { it.maxIntrinsicWidth(Constraints.Infinity) } + gap.roundToPx() * (measurables.size - 1) <= width) high.maxOrNull() ?: 0 else high.sum() + under.roundToPx() * (measurables.size - 1)
    }
    override fun IntrinsicMeasureScope.maxIntrinsicHeight(measurables: List<IntrinsicMeasurable>, width: Int) = minIntrinsicHeight(measurables, width)
}
