package com.koolicream.zelu

import android.content.Context
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.changedToDownIgnoreConsumed
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.math.sign
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

// The credit cards at the top of Bills: a stack you swipe through, and under it what the front card was used for this month,
// against a limit of your own. Which cards there are and what each says is worked out in rules/CreditCards.kt.

/** The limits you set yourself, by card. Never the bank's: that one is only read. Backup.kt carries it. */
internal object CardLimits {
    var version by mutableIntStateOf(0)
        private set
    fun readAgain() { version++ }
    private fun p(c: Context) = c.getSharedPreferences("zelu_card_limits", Context.MODE_PRIVATE)
    fun of(c: Context, card: CreditCard): Double? = (listOf(card.key) + card.keys).firstNotNullOfOrNull { p(c).getString(it, null)?.toDoubleOrNull() }?.takeIf { it > 0 }
    fun set(c: Context, card: CreditCard, limit: Double?) {
        p(c).edit().apply { card.keys.forEach { remove(it) }; if (limit != null && limit > 0) putString(card.key, limit.toString()) }.apply()
        version++
    }
}

/** The face of each card: the one it was given, or the one you picked. Backup.kt carries it. */
internal object CardFacesKept {
    var version by mutableIntStateOf(0)
        private set
    fun readAgain() { version++ }
    private fun p(c: Context) = c.getSharedPreferences("zelu_card_faces", Context.MODE_PRIVATE)
    private fun saved(c: Context) = p(c).all.mapNotNull { (k, v) -> (v as? String)?.let { k to it } }.toMap()
    fun of(c: Context, cards: List<CreditCard>): Map<String, CardFace> = facesFor(cards, saved(c)).mapValues { it.value.face }
    /** Writes down the faces new cards were given, so that they stay whatever card comes next. */
    @Synchronized fun keep(c: Context, cards: List<CreditCard>) { val had = saved(c)
        facesFor(cards, had).filter { (k, v) -> had[k] != v.toString() }.takeIf { it.isNotEmpty() }?.let { new -> p(c).edit().apply { new.forEach { (k, v) -> putString(k, v.toString()) } }.apply() } }
    @Synchronized fun pick(c: Context, card: CreditCard, face: CardFace) {
        p(c).edit().apply { card.keys.forEach { remove(it) }; putString(card.key, KeptFace(face, true, faceBankOf(card).id).toString()) }.apply(); version++
    }
}

/** The cards as they are drawn, each with its bill. */
internal class CardsFace(val cards: List<Pair<CreditCard, CardBill?>>) {
    fun find(key: String): CreditCard? = cards.firstOrNull { it.first.key == key }?.first
    /** The bill as the stack knows it: Bills' own list never calls next month's paid. */
    fun bill(id: String): BillFace? = cards.firstNotNullOfOrNull { (_, b) -> b?.face?.takeIf { it.id == id } }
    companion object { /** Kept while Zelu is open, so Bills opens with its cards in place. */ var last by mutableStateOf<CardsFace?>(null) }
}

/** The cards, read off the main thread; null only until they are known for the first time. */
@Composable internal fun rememberCards(s: AppState, book: BillBook?): CardsFace? {
    val ctx = LocalContext.current; val rule = MonthCycle.rule
    val face by produceState(CardsFace.last, book, s.rows, s.limits, s.registry, s.cardNetworks, s.manualLimits, s.excludeEmi, rule) {
        val b = book ?: return@produceState
        value = withContext(Dispatchers.IO) { try {
            val (from, to) = MonthCycle.range(Dates.todayMonth())
            val types = s.registry.filterValues { it.first == "accepted" }.mapValues { it.value.second }
            val out = Storage.hiddenAccounts(ctx) + s.registry.filterValues { it.first != "accepted" }.keys
            val cards = creditCards(s.rows, spendRowsOf(s), s.reminders + b.data.bills, s.limits, s.manualLimits, types, out, s.cardNetworks, from, to)
            val now = b.face(ctx, 0, s.excludeEmi); val next = b.face(ctx, 1, s.excludeEmi)
            CardsFace(inOrder(cards.map { it to billOf(it, now, next, b.data.bills, b.data.marks, b.auto, to, b.data.markedOn) })).also { f -> CardFacesKept.keep(ctx, f.cards.map { it.first }); CardsFace.last = f }
        } catch (e: Exception) { CrashLog.warn("CardStack", e); value ?: CardsFace(emptyList()) } }
    }
    return face
}

/** The page of a card without a bill opens under this id and the card's key. */
internal const val CARD_PAGE = "card:"

/** Opens the page of this card: its bill's, or its own when it has none. Everything that opens a card goes through here with the card itself. */
private fun openCard(card: CreditCard, bill: CardBill?, from: Rect?) { BillsUi.card = card.key
    BillsUi.open = if (bill != null) OpenBill(bill.face.id, BillKind.CARD, bill.off, from) else OpenBill(CARD_PAGE + card.key, BillKind.CARD, 0, from) }

@Composable internal fun CardStack(s: AppState, face: CardsFace, play: Boolean, onPaid: (CardBill) -> Unit) {
    val list = face.cards; if (list.isEmpty()) return
    val ctx = LocalContext.current; val c = Look.colors; val today = Dates.today(); val still = noMotion()
    // The card in front stays there while the others change places around it, and when you come back to Bills.
    val at = list.indexOfFirst { it.first.key == BillsUi.card }.coerceAtLeast(0)
    val (card, bill) = list[at]
    var limitFor by remember { mutableStateOf<CreditCard?>(null) }
    val own = remember(card, CardLimits.version) { CardLimits.of(ctx, card) }
    // Each card keeps its face, whatever its place in the stack.
    val looks = remember(face, CardFacesKept.version) { CardFacesKept.of(ctx, list.map { it.first }) }
    Column(Modifier.fillMaxWidth().padding(bottom = 32.dp).testTag("cards")) {
        Text(if (list.size == 1) "Credit card" else "Credit cards", color = c.ink, style = Look.text(18f, FontWeight.SemiBold, Look.fonts.title), modifier = Modifier.padding(bottom = 12.dp).semantics { heading() })
        Box(Modifier.billRiseIn(0, play)) { Deck(list, at, looks, today, still, onFront = { BillsUi.card = list[it].first.key }, onOpen = { i, from -> openCard(list[i].first, list[i].second, from) }) }
        Row(Modifier.fillMaxWidth().padding(top = 16.dp).billRiseIn(1, play), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(card.fullName.replace("•• ", "••\u00A0"), color = c.ink, style = Look.text(17f, FontWeight.SemiBold, line = 1.25.em))
                Text(evenAmounts(cardBillWords(bill, today, ::billAmount)), color = c.ink2, style = Look.text(14f), modifier = Modifier.padding(top = 2.dp))
            }
            if (list.size > 1) { Spacer(Modifier.width(12.dp)); Dots(list.size, at) }
        }
        val acts = buildList {
            if (bill != null && !bill.paid) add(PageAct(LineIcons.CHECK, "Paid") { BillsUi.card = card.key; BillsUi.fromCards = bill.face.id; onPaid(bill) })
            if (bill != null && !bill.paid) add(PageAct(LineIcons.BELL, if (bill.face.remind) "Reminder" else "Remind me", bill.face.remind) { s.toggleReminder(bill.face) })
            add(PageAct(LineIcons.FILTER, if (own == null) "Set limit" else "Limit") { limitFor = card })
            add(PageAct(LineIcons.CARD, "Details") { openCard(card, bill, null) })
        }
        // Four words side by side: past this size they would break in the middle.
        val d = LocalDensity.current
        CompositionLocalProvider(LocalDensity provides Density(d.density, minOf(d.fontScale, 1.1f))) { Box(Modifier.billRiseIn(2, play)) { PageActs(acts, rises = false) } }
        SpentPanel(card, own, still, Modifier.padding(top = 20.dp).billRiseIn(3, play)) { limitFor = card }
    }
    limitFor?.let { l -> LimitSheet(l, CardLimits.of(ctx, l), onSave = { v ->
        val before = CardLimits.of(ctx, l); CardLimits.set(ctx, l, v)
        BillsUi.say(if (v == null) "Limit removed" else "Your limit is " + money(v)) { CardLimits.set(ctx, l, before) }
    }) { limitFor = null } }
}

// ---- the stack ----

private const val PEEK = 10          // how far each card behind stands out at the top
private const val TILT = 9f          // a card's slant once it is off the screen
private class Gone(val key: String, val side: Float)

/**
 * The cards on top of each other. The front one follows the finger, tilting; let go past a quarter of the way, or with a flick, and
 * it slides off, tucks in behind the others, and the next comes forward. Swiping left goes on, swiping right goes back.
 *
 * [onOpen] is told which card was touched: the front one, one whose edge shows behind it, or the one just coming forward. It is
 * never given as `::open`: two references to a local function count as equal whatever they hold, so Compose kept the first, and
 * every card opened the one that had been on top.
 */
@Composable private fun Deck(list: List<Pair<CreditCard, CardBill?>>, front: Int, looks: Map<String, CardFace>, today: String, still: Boolean, onFront: (Int) -> Unit, onOpen: (Int, Rect?) -> Unit) = BoxWithConstraints(Modifier.fillMaxWidth()) {
    val n = list.size; val layers = minOf(n - 1, 2); val high = (maxWidth / 1.72f).coerceIn(172.dp, 236.dp)
    val density = LocalDensity.current; val scope = rememberCoroutineScope()
    val wide = constraints.maxWidth.toFloat(); val far = wide * 1.12f; val flick = with(density) { 700.dp.toPx() }
    val x = remember { Animatable(0f) }; val back = remember { Animatable(0f) }; var gone by remember { mutableStateOf<Gone?>(null) }
    val tuck = remember { arrayOf<Job?>(null) }
    // What is still to do when a card has slid off. A finger that is back sooner does it at once, so quick swipes all count.
    val due = remember { arrayOf<(suspend () -> Unit)?>(null) }
    // Where the finger has brought the card. Kept apart from the slide, which may still be stopping when the finger is back:
    // counted from there, a quick swipe back could end up as another one on.
    val pull = remember { floatArrayOf(0f) }; val slide = remember { arrayOf<Job?>(null) }
    var place by remember { mutableStateOf<LayoutCoordinates?>(null) }
    // Where the finger came down, for the edges of the cards behind, and the card that is sliding in.
    val touch = remember { floatArrayOf(Float.NaN) }; val coming = remember { intArrayOf(0) }
    fun touched(): Int {
        val y = touch[0]; touch[0] = Float.NaN; val peek = with(density) { PEEK.dp.toPx() }
        due[0]?.let { bring -> due[0] = null; slide[0]?.cancel(); gone = null; scope.launch { bring() }; return coming[0] }
        return if (y.isNaN() || y < 0f || y >= layers * peek) front else Math.floorMod(front + layers - (y / peek).toInt(), n)
    }
    fun turn(side: Float) {   // side -1: off to the left, the next card comes; 1: to the right, the one before
        val to = Math.floorMod(front + if (side < 0) 1 else -1, n); val left = list[front].first.key
        coming[0] = to; due[0] = { onFront(to); pull[0] = 0f; x.snapTo(0f) }
        slide[0] = scope.launch {
            if (!still) { x.animateTo(side * far, tween(210, easing = Look.easeOut)); gone = Gone(left, side); back.snapTo(1f) }
            due[0]?.let { due[0] = null; it() }
            if (!still) { tuck[0]?.cancel(); tuck[0] = scope.launch { back.animateTo(0f, tween(420, easing = Look.easeOut)); gone = null } }
        }
    }
    val (card, bill) = list[front]
    val said = card.name + (card.last4?.let { ", ending in $it" } ?: "") + ". " + (bill?.takeIf { !it.paid }?.let { "Bill " + (if (Privacy.hideBalance) "amount hidden" else billAmount(it.face.bill.amount)) + ", " + cardDueWords(it.face.bill.dueDate, today) } ?: cardBillWords(bill, today) { if (Privacy.hideBalance) "hidden amount" else money(it) })
    Box(Modifier.fillMaxWidth().height(high + (PEEK * layers).dp).onPlaced { place = it }.testTag("card-deck")
        .pointerInput(Unit) { awaitPointerEventScope { while (true) awaitPointerEvent(PointerEventPass.Initial).changes.firstOrNull { it.changedToDownIgnoreConsumed() }?.let { touch[0] = it.position.y } } }
        .draggable(rememberDraggableState { d -> pull[0] = (pull[0] + d).coerceIn(-far, far); scope.launch { x.snapTo(pull[0]) } }, Orientation.Horizontal, enabled = n > 1, onDragStarted = { touch[0] = Float.NaN
            val open = due[0]; if (open == null) pull[0] = x.value else { due[0] = null; slide[0]?.cancel(); gone = null; open() }
        }, onDragStopped = { v ->
            val at = pull[0]; val side = if (abs(v) > flick) sign(v) else sign(at)
            if (side != 0f && side == sign(at) && (abs(v) > flick || abs(at) > wide * 0.26f)) turn(side)
            else scope.launch { if (still) x.snapTo(0f) else x.animateTo(0f, tween(260, easing = Look.easeOut)) }
        })
        .pressable(0.985f, label = "Open card") { onOpen(touched(), place?.takeIf { it.isAttached }?.boundsInRoot()) }
        .semantics { contentDescription = said
            if (n > 1) { stateDescription = "Card ${front + 1} of $n"
                customActions = listOf(CustomAccessibilityAction("Next card") { onFront(Math.floorMod(front + 1, n)); true }, CustomAccessibilityAction("Previous card") { onFront(Math.floorMod(front - 1, n)); true }) } }) {
        // Only a change of direction draws the stack anew, not every step of the finger.
        val way by remember { derivedStateOf { if (x.value > 0f) -1 else 1 } }
        list.forEachIndexed { i, (card, bill) ->
            val k = Math.floorMod((i - front) * way, n); val off = gone?.takeIf { it.key == card.key }
            // Four deep is all that can ever be seen.
            if (k > 3 && off == null) return@forEachIndexed
            key(card.key) {
                Box(Modifier.zIndex(if (k == 0) 10f else 5f - k).fillMaxWidth().height(high).graphicsLayer {
                    val gonePart = abs(x.value) / far; val depth = if (k == 0) 0f else k - gonePart; val b = if (off != null && k != 0) back.value else 0f
                    transformOrigin = TransformOrigin(0.5f, 0f)
                    translationY = (layers - minOf(depth, layers + 0.5f)) * PEEK.dp.toPx(); scaleX = 1f - 0.055f * depth; scaleY = scaleX
                    alpha = (layers + 1 - depth).coerceIn(0f, 1f)
                    if (k == 0) { translationX = x.value; if (!still) rotationZ = x.value / far * TILT; transformOrigin = TransformOrigin(0.5f, 0.9f) }
                    else if (off != null) { translationX = off.side * far * b; rotationZ = off.side * TILT * b }
                }.clearAndSetSemantics { }) { CardFront(card, bill, looks[card.key] ?: PLAIN_FACES.faces[0], IntSize(wide.toInt(), with(density) { high.roundToPx() }), today) }
            }
        }
    }
}

/** One card: its bank, its last digits, and its bill, on the face of its bank. The number is never whole, since no message tells it. */
@Composable internal fun CardFront(card: CreditCard, bill: CardBill?, face: CardFace, room: IntSize, today: String) {
    val c = Look.colors; val ink = Color(face.ink); val d = LocalDensity.current; val art = rememberFaceArt(face, ZTheme.dark, room)
    val due = dueLook(bill, today); val edge = if (face.pale) Color(0xFF141416).copy(alpha = 0.14f) else Color.White.copy(alpha = 0.16f)
    // A card keeps a card's shape, so its words grow with the phone's text size only so far; the page around it follows the setting.
    CompositionLocalProvider(LocalDensity provides Density(d.density, minOf(d.fontScale, 1.25f))) {
        Column(Modifier.fillMaxSize().raised(RoundedCornerShape(20.dp), c.mid, Color(face.ground[0])).drawBehind {
            if (art != null) drawImage(art, dstSize = IntSize(size.width.roundToInt(), size.height.roundToInt())) else drawRect(Brush.linearGradient(face.ground.map { Color(it) }))
        }.border(1.dp, edge, RoundedCornerShape(20.dp)).padding(20.dp)) {
            Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(12.dp)) {
                Text(card.name, color = ink, style = Look.text(18f, FontWeight.SemiBold, Look.fonts.title, line = 1.25.em), maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f).alignByBaseline())
                if (card.network.isNotBlank()) Text(card.network, color = ink, style = Look.text(14f, FontWeight.Medium), maxLines = 1, softWrap = false, modifier = Modifier.alignByBaseline())
            }
            Box(Modifier.weight(1f), contentAlignment = Alignment.CenterStart) { Chip(face.gold) }
            // As high with a bill as without one, so the chip is in one place on every card.
            Row(Modifier.fillMaxWidth().heightIn(min = with(LocalDensity.current) { 54.sp.toDp() } + 5.dp), Arrangement.spacedBy(12.dp), Alignment.Bottom) {
                Column(Modifier.weight(1f)) {
                    DueLabel(when { bill == null -> "No bill yet"; bill.paid -> "Bill paid"; else -> cardDueWords(bill.face.bill.dueDate, today) }, due, face)
                    if (bill != null && !bill.paid) FitText(billAmount(bill.face.bill.amount), ink, 30.sp, Modifier.padding(top = 5.dp).lineHigh(30f), style = Look.text(30f, FontWeight.SemiBold, Look.fonts.figure, line = 1.em, spacing = (-0.02f).em))
                }
                if (card.last4 != null) Text("•• " + card.last4, color = ink, style = Look.text(16f, FontWeight.SemiBold, Look.fonts.figure), maxLines = 1, softWrap = false)
            }
        }
    }
}

private val DUE_YELLOW = Color(0xFFFFB01F)
private val DUE_YELLOW_WORDS = Color(0xFFFFC24D)
private val DUE_DARK = Color(0xFF1B1C19)
private val LATE_RED = Color(0xFFA8200D)

/** When the bill is due. Close or late it stands on a label of its own, the same on every face, so a face's colours never say anything about the bill. */
@Composable private fun DueLabel(words: String, due: DueLook, face: CardFace) {
    val high = with(LocalDensity.current) { 24.sp.toDp() }
    if (due != DueLook.SOON && due != DueLook.LATE) { Box(Modifier.height(high), contentAlignment = Alignment.CenterStart) { Text(words, color = Color(face.ink), style = Look.text(14f, FontWeight.Medium), maxLines = 1, overflow = TextOverflow.Ellipsis) }; return }
    val late = due == DueLook.LATE
    val (paper, word) = if (late) (if (face.pale) LATE_RED to Color.White else Color.White to LATE_RED) else if (face.pale) DUE_DARK to DUE_YELLOW_WORDS else DUE_YELLOW to DUE_DARK
    Row(Modifier.offset(x = (-3).dp).height(high).background(paper, CircleShape).padding(start = if (late) 5.dp else 10.dp, end = 10.dp), verticalAlignment = Alignment.CenterVertically) {
        if (late) Box(Modifier.padding(end = 6.dp).size(with(LocalDensity.current) { 15.sp.toDp() }).background(word, CircleShape), contentAlignment = Alignment.Center) {
            Text("!", color = paper, style = Look.text(11f, FontWeight.Bold, line = 1.em), maxLines = 1, softWrap = false) }
        Text(words, color = word, style = Look.text(14f, FontWeight.SemiBold), maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

/** The chip, gold or silver. */
@Composable private fun Chip(gold: Boolean) {
    val metal = remember(gold) { if (gold) listOf(Color(0xFFF3D48A), Color(0xFFB98A36)) else listOf(Color(0xFFF1F3F5), Color(0xFFA3AAB1)) }; val line = Color(if (gold) 0xFF6E4D16 else 0xFF5B636B).copy(alpha = 0.6f)
    Box(Modifier.size(34.dp, 25.dp).drawBehind {
        val u = 1.dp.toPx(); drawRoundRect(Brush.linearGradient(metal), cornerRadius = CornerRadius(6 * u))
        for (x in listOf(11.5f, 22.5f)) drawLine(line, Offset(x * u, 0f), Offset(x * u, size.height), u)
        drawLine(line, Offset(0f, size.height / 2), Offset(11.5f * u, size.height / 2), u); drawLine(line, Offset(22.5f * u, size.height / 2), Offset(size.width, size.height / 2), u)
    })
}

/** The faces a card can wear, on its own page. A press puts one on at once. */
@Composable internal fun FacePicker(card: CreditCard, modifier: Modifier = Modifier) {
    val ctx = LocalContext.current; val c = Look.colors; val all = CardsFace.last?.cards?.map { it.first } ?: listOf(card)
    val now = remember(all, card, CardFacesKept.version) { CardFacesKept.of(ctx, all)[card.key] }
    Column(modifier.fillMaxWidth().raised(RoundedCornerShape(24.dp), c.low, c.card).padding(16.dp).testTag("card-faces")) {
        Text("Face for this card", color = c.ink, style = Look.text(15f, FontWeight.SemiBold), modifier = Modifier.semantics { heading() })
        BoxWithConstraints(Modifier.fillMaxWidth().padding(top = 12.dp)) {
            val inRow = if (maxWidth < 76.dp * 3 * LocalDensity.current.fontScale) 2 else 3; val wide = (maxWidth - 12.dp * (inRow - 1)) / inRow
            Column(Modifier.selectableGroup(), Arrangement.spacedBy(12.dp)) {
                faceChoices(card, now).chunked(inRow).forEach { row -> Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(12.dp)) {
                    row.forEach { f -> FaceChoice(f, f.id == now?.id, wide) { CardFacesKept.pick(ctx, card, f) } } } }
            }
        }
    }
}

@Composable private fun FaceChoice(f: CardFace, on: Boolean, wide: Dp, onPick: () -> Unit) {
    val c = Look.colors; val high = wide / 1.72f; val d = LocalDensity.current
    val art = rememberFaceArt(f, ZTheme.dark, with(d) { IntSize((wide - 8.dp).roundToPx(), (high - 8.dp).roundToPx()) })
    Column(Modifier.width(wide).selectable(on, remember { MutableInteractionSource() }, null, role = Role.RadioButton, onClick = onPick)) {
        // The ring stands clear of the face, so it shows on every colour.
        Box(Modifier.size(wide, high).then(if (on) Modifier.border(2.5.dp, c.ink, RoundedCornerShape(14.dp)) else Modifier).padding(4.dp).clip(RoundedCornerShape(10.dp)).drawBehind {
            if (art != null) drawImage(art, dstSize = IntSize(size.width.roundToInt(), size.height.roundToInt())) else drawRect(Brush.linearGradient(f.ground.map { Color(it) }))
        }.border(1.dp, if (f.pale) Color(0xFF141416).copy(alpha = 0.18f) else Color.White.copy(alpha = 0.16f), RoundedCornerShape(10.dp)))
        Text(f.name, color = if (on) c.ink else c.ink2, style = Look.text(13f, if (on) FontWeight.SemiBold else FontWeight.Normal, line = 1.3.em), modifier = Modifier.padding(start = 4.dp, top = 6.dp))
    }
}

/** Which card is in front; the one in view is longer. Too many for dots, and it is said in figures. */
@Composable internal fun Dots(n: Int, at: Int) { val c = Look.colors
    if (n > 7) { Text("${at + 1} of $n", color = c.ink2, style = Look.text(14f, FontWeight.Medium), maxLines = 1, softWrap = false); return }
    Row(Modifier.clearAndSetSemantics { }, Arrangement.spacedBy(6.dp), Alignment.CenterVertically) {
        repeat(n) { i -> val w by animateDpAsState(if (i == at) 20.dp else 6.dp, tween(260, easing = Look.easeOut), label = "dot")
            Box(Modifier.size(w, 6.dp).background(if (i == at) c.ink else c.ink.copy(alpha = 0.22f), CircleShape)) }
    }
}

// ---- this month on the card ----

private val SHADES = listOf(1f, 0.66f, 0.44f, 0.28f, 0.16f)
private const val SHOWN = 4

@Composable private fun SpentPanel(card: CreditCard, own: Double?, still: Boolean, modifier: Modifier, onLimit: () -> Unit) {
    val c = Look.colors; val month = Dates.monthLong(Dates.todayMonth()).substringBefore(' ')
    val ends = MonthCycle.range(Dates.todayMonth()).second; val again = homeDay(Dates.shiftDays(ends, 1))
    var all by remember(card.key) { mutableStateOf(false) }
    Column(modifier.fillMaxWidth().raised(RoundedCornerShape(28.dp), c.low, c.card).padding(horizontal = 16.dp).padding(top = 20.dp, bottom = 8.dp).testTag("card-spent")) {
        Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(12.dp), Alignment.Bottom) {
            Column(Modifier.weight(1f)) {
                Text("Spent in $month", color = c.ink2, style = Look.text(14f))
                FitText(counted(card.spent, still), c.ink, 28.sp, Modifier.padding(top = 4.dp).lineHigh(30f), style = Look.text(28f, FontWeight.SemiBold, Look.fonts.figure, line = 1.em, spacing = (-0.02f).em))
            }
            if (own != null) Column(Modifier.pressable(0.96f, label = "Change your limit", onClick = onLimit), horizontalAlignment = Alignment.End) {
                Text("Your limit", color = c.ink2, style = Look.text(14f), maxLines = 1, softWrap = false)
                Text(billAmount(own), color = c.ink, style = Look.text(17f, FontWeight.SemiBold, even = true), maxLines = 1, softWrap = false, modifier = Modifier.padding(top = 4.dp))
            }
        }
        if (own != null) {
            val v = LimitView(own, card.spent); val part by animateFloatAsState(v.part, tween(if (still) 0 else 520, easing = Look.easeOut), label = "limit")
            Box(Modifier.fillMaxWidth().padding(top = 16.dp).height(10.dp).background(c.ink.copy(alpha = 0.12f), RoundedCornerShape(5.dp))) {
                if (part > 0f) Box(Modifier.fillMaxHeight().fillMaxWidth(part).background(if (v.over) c.warn else c.ink, RoundedCornerShape(5.dp))) }
            Text(evenAmounts(if (v.over) billAmount(-v.left) + " over your limit, starts again $again" else billAmount(v.left) + " left, starts again $again"), color = if (v.over) c.warn else c.ink2,
                style = Look.text(14f, if (v.over) FontWeight.SemiBold else FontWeight.Normal), modifier = Modifier.padding(top = 8.dp))
        }
        if (card.cats.isEmpty()) Text("Nothing spent on this card in $month.", color = c.ink2, style = Look.text(14f), modifier = Modifier.padding(top = 16.dp, bottom = 12.dp))
        else {
            val few = if (card.cats.size <= SHOWN + 1) card.cats else card.cats.take(SHOWN); val rest = card.cats.drop(few.size)
            Row(Modifier.fillMaxWidth().padding(top = 24.dp, bottom = 8.dp).clearAndSetSemantics { }, Arrangement.spacedBy(3.dp)) {
                (few.map { it.share } + listOfNotNull(rest.sumOf { it.share }.takeIf { rest.isNotEmpty() })).forEachIndexed { i, share ->
                    val w by animateFloatAsState(share.toFloat().coerceAtLeast(0.02f), tween(if (still) 0 else 520, easing = Look.easeOut), label = "part")
                    Box(Modifier.weight(w).height(10.dp).background(c.ink.copy(alpha = SHADES[i.coerceAtMost(4)]), RoundedCornerShape(4.dp)))
                }
            }
            (if (all) card.cats else few).forEachIndexed { i, x -> CatRow(LineIcons.ofCategory(x.name), catName(x.name), SHADES[i.coerceAtMost(4)], x.spent, x.share) }
            if (rest.isNotEmpty()) {
                if (!all) Box(Modifier.pressable(0.985f, label = "Show them") { all = true }) { CatRow(LineIcons.DOWN, plural(rest.size, "more", "more"), SHADES[4], rest.sumOf { it.spent }, rest.sumOf { it.share }) }
                else Box(Modifier.fillMaxWidth().heightIn(min = 48.dp).pressable(0.985f) { all = false }, contentAlignment = Alignment.CenterStart) { Text("Show less", color = c.ink, style = Look.text(14f, FontWeight.SemiBold)) }
            }
        }
        Box(Modifier.fillMaxWidth().padding(top = 8.dp).height(1.dp).background(c.line))
        val (what, note) = bankLimitWords(card, ::billAmount)
        Row(Modifier.fillMaxWidth().heightIn(min = 64.dp).padding(vertical = 10.dp).semantics(mergeDescendants = true) { }, Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("Bank’s credit limit", color = c.ink, style = Look.text(15f, FontWeight.Medium))
                Text(evenAmounts(note), color = c.ink2, style = Look.text(13f), modifier = Modifier.padding(top = 2.dp))
            }
            Text(evenAmounts(what), color = if (card.limitTotal == null && card.limitLeft == null) c.ink2 else c.ink, style = Look.text(15f, FontWeight.SemiBold), textAlign = TextAlign.End)
        }
    }
}

/** A sum that runs up or down to its new value when another card comes forward. */
@Composable private fun counted(v: Double, still: Boolean): String {
    if (Privacy.hideBalance) return HOME_MASK
    val a = remember { Animatable(v.toFloat()) }
    LaunchedEffect(v) { if (still) a.snapTo(v.toFloat()) else a.animateTo(v.toFloat(), tween(520, easing = Look.easeCount)) }
    return if (a.value == v.toFloat() || !a.isRunning && still) money(v) else money(a.value.toDouble())
}

@Composable private fun CatRow(icon: String, name: String, shade: Float, spent: Double, share: Double) { val c = Look.colors
    val pct = InsightsData.percent(share)
    Row(Modifier.fillMaxWidth().heightIn(min = 48.dp).semantics(mergeDescendants = true) { contentDescription = "$name, " + (if (Privacy.hideBalance) "amount hidden" else money(spent)) + ", $pct" }, verticalAlignment = Alignment.CenterVertically) {
        LineIcon(icon, c.ink, size = 20.dp)
        Box(Modifier.padding(start = 12.dp).size(8.dp).background(c.ink.copy(alpha = shade), CircleShape))
        Text(name, color = c.ink, style = Look.text(15f, FontWeight.Medium), maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f).padding(horizontal = 10.dp).clearAndSetSemantics { })
        Text(billAmount(spent), color = c.ink, style = Look.text(15f, FontWeight.SemiBold, even = true), maxLines = 1, softWrap = false, modifier = Modifier.clearAndSetSemantics { })
        // In very large letters the name needs the room; the percentage is still read out.
        if (LocalDensity.current.fontScale <= 1.25f) Text(pct, color = c.ink2, style = Look.text(13f), textAlign = TextAlign.End, maxLines = 1, softWrap = false, modifier = Modifier.padding(start = 8.dp).widthIn(min = 36.dp).clearAndSetSemantics { })
    }
}

// ---- your own limit ----

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable private fun LimitSheet(card: CreditCard, set: Double?, onSave: (Double?) -> Unit, onDismiss: () -> Unit) =
    LookSheet("Your monthly limit", card.fullName, onDismiss = onDismiss) { LimitBody(card, set, onSave, onDismiss) }

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable internal fun LimitBody(card: CreditCard, set: Double?, onSave: (Double?) -> Unit, onDismiss: () -> Unit) {
    val c = Look.colors; val stops = remember(card.key) { limitStops(card.usual, set) }
    fun near(v: Double) = stops.indices.minByOrNull { abs(stops[it] - v) } ?: 0
    var at by remember(card.key) { mutableFloatStateOf(near(set ?: firstLimit(card.usual)).toFloat()) }
    val limit = stops[at.roundToInt().coerceIn(0, stops.lastIndex)]
    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
        Text(money(limit), color = c.ink, style = Look.text(44f, FontWeight.SemiBold, Look.fonts.figure, line = 1.1.em, spacing = (-0.025f).em), maxLines = 1, softWrap = false, modifier = Modifier.padding(top = 8.dp).testTag("limit-sum"))
        Text(evenAmounts(if (card.usual > 0) billAmount(card.usual) + " in a usual month" else billAmount(card.spent) + " spent this month"), color = c.ink2, style = Look.text(14f), modifier = Modifier.padding(top = 4.dp))
        Slider(at, { at = it }, Modifier.fillMaxWidth().padding(top = 20.dp).testTag("limit-slider").semantics { contentDescription = "Your monthly limit"; stateDescription = money(limit) }, valueRange = 0f..stops.lastIndex.toFloat(), steps = stops.size - 2,
            thumb = { Box(Modifier.size(28.dp).raised(CircleShape, c.mid, c.ink)) },
            track = { t -> val part = if (t.valueRange.endInclusive > 0) t.value / t.valueRange.endInclusive else 0f
                Box(Modifier.fillMaxWidth().height(8.dp).background(c.ink.copy(alpha = 0.14f), CircleShape)) { Box(Modifier.fillMaxHeight().fillMaxWidth(part).background(c.ink, CircleShape)) } })
        // Four in a row, or two and two where they don't fit: never one alone.
        BoxWithConstraints(Modifier.fillMaxWidth().padding(top = 12.dp)) { val quick = quickLimits(card.usual)
            FlowRow(Modifier.fillMaxWidth(), Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally), maxItemsInEachRow = if (maxWidth < 316.dp * LocalDensity.current.fontScale) 2 else 4) {
                quick.forEach { q -> LookChip(chartMoney(q), limit == q) { at = near(q).toFloat() } }
            }
        }
        Text("Zelu shows how much of it is left. It is not the bank’s limit, and the card still works past it.", color = c.ink2, style = Look.text(13f), textAlign = TextAlign.Center, modifier = Modifier.padding(top = 16.dp, bottom = 20.dp))
        WideButton("Save limit", solid = true) { onSave(limit); onDismiss() }
        if (set != null) WideButton("Remove limit", solid = false, Modifier.padding(top = 8.dp)) { onSave(null); onDismiss() }
    }
}
