package com.koolicream.zelu

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsTopHeight
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.border
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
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
import androidx.compose.ui.unit.sp
import androidx.core.graphics.drawable.toBitmap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

// What opens over Bills: a bill's, a card's and a loan's own page, which grow out of the part you tapped, the sheets and the message bar.

/** Drawn by MainActivity over the bottom bar while Bills is open. */
@Composable internal fun BoxScope.BillsLayer(s: AppState, book: BillBook?) {
    BackHandler(BillsUi.off != 0 && BillsUi.open == null) { BillsUi.off = 0 }
    BillsUi.open?.let { o -> androidx.compose.runtime.key(o) { GrownPage(o.grewFrom, dark = o.id.startsWith(CARD_PAGE) || o.kind == BillKind.CARD, onClosed = { if (BillsUi.open === o) BillsUi.open = null }) { close -> PageOf(s, book, o, close) } } }
    BillsUi.add?.let { d -> AddBillSheet(s, book, d) { BillsUi.add = null } }
    BillsUi.pay?.let { f -> PaySheet(f, onMark = { s.payBill(f, true) }) { BillsUi.pay = null } }
    BillsUi.remove?.let { f -> ConfirmSheet("Remove " + f.name + "?", "Past payments stay in Payments.", "Keep bill", "Remove", over = true, onGo = { s.removeBill(f) }) { BillsUi.remove = null } }
    remember(book) { BillsUi.paying = book?.now?.all?.mapNotNullTo(HashSet()) { it.pay?.id } ?: emptySet() }
    // One message bar at a time: the newer one takes the place of the other.
    LaunchedEffect(BillsUi.message) { if (BillsUi.message != null) s.message = null }
    LaunchedEffect(s.message) { if (s.message != null) BillsUi.message = null }
    LookToast(BillsUi.message, Modifier.align(Alignment.BottomCenter)) { BillsUi.message = null }
}

/** A page that opens out of [from] to the whole screen under the clock, and closes back into it. */
@Composable private fun GrownPage(from: Rect?, dark: Boolean = false, onClosed: () -> Unit, content: @Composable (close: () -> Unit) -> Unit) {
    val c = Look.colors; val still = noMotion(); val scope = rememberCoroutineScope()
    val k = remember { Animatable(if (still) 1f else 0f) }
    var place by remember { mutableStateOf(Rect.Zero) }
    LaunchedEffect(Unit) { k.animateTo(1f, tween(460, easing = Look.easeDrawer)) }
    val close: () -> Unit = { scope.launch { if (!still) k.animateTo(0f, tween(280, easing = BillsEaseIn)); onClosed() } }
    BackHandler { close() }
    // Android 14 and older paint the strips behind the clock and under the page themselves: in the page's own colour, as on Android 15.
    val covered by remember { derivedStateOf { k.value > 0.35f } }; val paper = c.page
    val top = if (dark) c.hero else paper
    DisposableEffect(covered, paper, top) { ThemeChange.sheetStrips = if (covered) top to paper else null; onDispose { ThemeChange.sheetStrips = null } }
    // A card's page starts with its dark band, so the clock strip takes the band's colour and light icons while it is open.
    DisposableEffect(dark, covered, top) { val before = ThemeChange.topStrip; if (dark && covered) ThemeChange.topStrip = top to true; onDispose { if (dark && covered) ThemeChange.topStrip = before } }
    Box(Modifier.fillMaxSize().drawBehind { drawRect(SheetScrim.copy(alpha = 0.25f * k.value)) }.pointerInput(Unit) { detectTapGestures { } }) {
        Box(Modifier.fillMaxSize().onPlaced { place = it.boundsInRoot() }.testTag("bill-page").drawWithContent {
            val p = k.value
            if (p >= 1f) { drawContent(); return@drawWithContent }
            val px = 1.dp.toPx(); val r = from ?: Rect(0f, place.top + size.height * 0.45f, size.width, place.top + size.height * 0.55f)
            val top = ((r.top - place.top) * (1 - p)).coerceAtLeast(0f); val bottom = size.height - ((place.top + size.height - r.bottom) * (1 - p)).coerceAtLeast(0f); val side = 8 * px * (1 - p)
            clipPath(Path().apply { addRoundRect(RoundRect(Rect(side, top, size.width - side, maxOf(bottom, top + 1f)), CornerRadius(20 * px * (1 - p)))) }) { this@drawWithContent.drawContent() }
        }.background(c.page)) { Column(Modifier.fillMaxSize()) {
            Box(Modifier.fillMaxWidth().background(top).windowInsetsTopHeight(WindowInsets.statusBars))
            content(close)
        } }
    }
}

/** What a page's three dots offer; the page fills it in as it is drawn (approved page: Edit and Remove live there, not on the page). */
internal class PageMenu { val items = androidx.compose.runtime.mutableStateListOf<Triple<String, String, () -> Unit>>() }
internal val LocalPageMenu = androidx.compose.runtime.staticCompositionLocalOf { PageMenu() }
/** Puts [label] in the page's three dots while the page shows. [icon] is a LineIcons path. */
@Composable internal fun PageMenuItem(icon: String, label: String, run: () -> Unit) {
    val menu = LocalPageMenu.current; val item = remember(label) { Triple(icon, label, run) }
    DisposableEffect(menu, label) { menu.items += item; onDispose { menu.items -= item } }
}

/** The page's frame: a handle, a plain Back arrow and the three dots that stay while the rest scrolls, then the parts. */
@Composable private fun PageFrame(close: () -> Unit, dark: Boolean = false, content: @Composable () -> Unit) {
    val c = Look.colors; val menu = remember { PageMenu() }; var open by remember { mutableStateOf(false) }
    val ink = if (dark) c.onHero else c.ink
    Column(Modifier.fillMaxSize()) { Column(if (dark) Modifier.background(c.hero) else Modifier) {
        Box(Modifier.fillMaxWidth().height(16.dp), contentAlignment = Alignment.Center) { Box(Modifier.size(40.dp, 4.dp).background(if (dark) c.onHero.copy(alpha = 0.25f) else c.line, CircleShape)) }
        Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp).padding(bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(48.dp).pressable(0.94f, onClick = close).semantics { contentDescription = "Back" }, contentAlignment = Alignment.Center) { LineIcon(LineIcons.LEFT, ink) }
            Spacer(Modifier.weight(1f))
            if (menu.items.isNotEmpty()) Box(Modifier.size(48.dp).pressable(0.94f) { open = true }.semantics { contentDescription = "More" }.testTag("page-more"), contentAlignment = Alignment.Center) {
                LineIcon(LineIcons.DOTS, ink, stroke = 3f) }
        } }
        val scroll = rememberScrollState()
        Box(Modifier.weight(1f)) {
            Column(Modifier.fillMaxSize().verticalScroll(scroll).padding(start = 32.dp, end = 32.dp, top = 8.dp, bottom = 24.dp).navigationBarsPadding()) {
                androidx.compose.runtime.CompositionLocalProvider(LocalPageMenu provides menu) { content() } }
            if (!dark) PageFade { scroll.value }
        }
    }
    if (open) LookSheet("More", onDismiss = { open = false }) { val go = sheetGo { open = false }
        menu.items.toList().forEach { (icon, label, run) -> SheetRow(icon, label, warn = label.startsWith("Remove")) { go(run) } } }
}

@Composable private fun PageOf(s: AppState, book: BillBook?, o: OpenBill, close: () -> Unit) {
    val ctx = LocalContext.current; val today = Dates.today()
    val later by produceState<BillFace?>(null, book, s.excludeEmi, Privacy.hideBalance) {
        val b = book ?: return@produceState
        value = withContext(Dispatchers.Default) { try { b.face(ctx, o.off, s.excludeEmi).find(o.id) } catch (e: Exception) { CrashLog.warn("BillPages", e); null } } ?: value
    }
    val f = book?.ready(o.off, s.excludeEmi)?.find(o.id) ?: later
    PageFrame(close, dark = o.id.startsWith(CARD_PAGE) || o.kind == BillKind.CARD) {
        if (o.id.startsWith(CARD_PAGE)) { CardsFace.last?.find(o.id.removePrefix(CARD_PAGE))?.let { PlainCardPage(s, it) }; return@PageFrame }
        if (o.id.startsWith(LOAN_PAGE)) { val l = LoansFace.last?.find(o.id.removePrefix(LOAN_PAGE)); if (l != null) PlainLoanPage(s, l, today); return@PageFrame }
        val face = (if (o.kind == BillKind.CARD && o.off == 1) CardsFace.last?.bill(o.id) else null) ?: f ?: return@PageFrame; val d = book?.data ?: return@PageFrame
        when (o.kind) {
            BillKind.BILL -> BillPage(s, face, d, today)
            BillKind.CARD -> CardPage(s, face, today)
            BillKind.LOAN -> LoanPage(s, face, d)
        }
    }
}

private fun rise(place: Int, on: Boolean) = Modifier.billRiseIn(place, on, wait = 140, step = 40, ms = 340)

/** The middle of the page's top: icon, name, when, the amount and a word under it. */
@Composable private fun Hero(b: Reminder, name: String, whenText: String, warn: Boolean, paid: Boolean, under: String?, ink: Boolean = false, amount: String = billAmount(b.amount)) {
    val c = Look.colors; val screen = LocalConfiguration.current.screenWidthDp; val big = (screen * 0.15f).coerceIn(48f, 60f)
    Column(Modifier.fillMaxWidth().padding(top = 8.dp).then(rise(0, !noMotion())), horizontalAlignment = Alignment.CenterHorizontally) {
        if (ink) Box(Modifier.size(64.dp).background(c.hero, RoundedCornerShape(20.dp)), contentAlignment = Alignment.Center) { LineIcon(LineIcons.CARD, c.onHero) }
        else BillTile(b, size = 64.dp)
        Text(name, color = c.ink, style = Look.text(21f, FontWeight.SemiBold, Look.fonts.title, line = 1.2.em), textAlign = TextAlign.Center, modifier = Modifier.padding(top = 8.dp).semantics { heading() })
        Text(whenText, color = if (warn) c.warn else c.ink2, style = Look.text(14f, if (warn) FontWeight.SemiBold else FontWeight.Normal), textAlign = TextAlign.Center, modifier = Modifier.padding(top = 2.dp))
        FitText(amount, if (paid) c.ink3 else c.ink, big.sp, Modifier.padding(top = 16.dp).lineHigh(big), style = Look.text(big, FontWeight.SemiBold, Look.fonts.figure, line = 1.em, spacing = (-0.025f).em))
        if (under != null) Text(evenAmounts(under), color = c.ink2, style = Look.text(14f), textAlign = TextAlign.Center, modifier = Modifier.padding(top = 8.dp))
    }
}

internal class PageAct(val icon: String, val label: String, val on: Boolean? = null, val run: () -> Unit)

/** The round buttons under the amount. One with [PageAct.on] is a switch: solid while it is on. [rises]: they come in after the page's top. */
@Composable internal fun PageActs(acts: List<PageAct>, rises: Boolean = true) {
    val c = Look.colors
    // Two sit close together in the middle; three or four share the width.
    Box(Modifier.fillMaxWidth().padding(top = 24.dp).then(rise(2, rises && !noMotion())), contentAlignment = Alignment.Center) {
        Row((if (acts.size == 2) Modifier.widthIn(max = 240.dp) else Modifier).fillMaxWidth(), Arrangement.spacedBy(8.dp)) {
            acts.forEach { a -> key(a.icon) {   // made anew when a button and a switch trade places, so no word is left out
                Column(Modifier.weight(1f).heightIn(min = 76.dp).then(if (a.on == null) Modifier.pressable(0.94f, onClick = a.run)
                    else Modifier.toggleable(a.on, remember { androidx.compose.foundation.interaction.MutableInteractionSource() }, null, role = Role.Switch) { a.run() }), horizontalAlignment = Alignment.CenterHorizontally) {
                    Box(Modifier.size(52.dp).raised(CircleShape, c.low, if (a.on == true) c.ink else c.card), contentAlignment = Alignment.Center) { LineIcon(a.icon, if (a.on == true) c.page else c.ink) }
                    WholeWords(a.label, c.ink2, Look.text(13f, FontWeight.SemiBold), Modifier.padding(top = 8.dp))
                }
            } }
        }
    }
}

private fun billActs(s: AppState, f: BillFace): List<PageAct> = buildList {
    val now = BillsUi.off == 0; val paid = f.line.paid
    // Mark paid first, Pay only where Zelu knows the UPI ID it went to (approved page, 18); Edit and Remove are in the three dots.
    if (now) add(if (paid) PageAct(LineIcons.UNDO, "Not paid") { s.payBill(f, false) } else PageAct(LineIcons.CHECK, "Mark paid") { s.payBill(f, true) })
    if (!paid && now && f.payTo != null) add(PageAct(LineIcons.PAY, "Pay") { BillsUi.pay = f })
    add(PageAct(LineIcons.BELL, if (f.remind) "Reminder on" else "Reminder", f.remind) { s.toggleReminder(f) })
}

@Composable private fun BillPage(s: AppState, f: BillFace, d: BillData, today: String) {
    val b = f.bill; val late = !f.line.paid && b.dueDate < today
    Hero(b, f.name, pageWhen(f.line, today), late, f.line.paid, f.tag?.takeIf { it != "Autopay" && it != "Auto-debit" })
    PageActs(billActs(s, f))
    val months = lastSix(f.line); val history = remember(b, d) { billHistory(b, months, paymentsNamed(b, d), d.marks) }
    val seen = history.count { it > 0 }
    if (seen > 1) History(listOf("$seen of 6" to "months paid", billAmount(history.sum() / seen) to "usual", billAmount(history.sum()) to "in all"), months, history, b.amount)
    // Paid from, How, UPI ID, Repeats (approved page, 18). The UPI ID is what Pay goes to, so it shows where you can check it.
    PageFacts(from = f.from, rows = listOfNotNull(f.from?.let { "Paid from" to payAccountFull(it) }, f.how?.let { "How" to it }, f.payTo?.let { "UPI ID" to it.id },
        "Repeats" to repeatWords(b, seen), b.minAmount?.let { "Minimum due" to billAmount(it) }, if (b.source == "manual" && !s.smsOk) "Added" to "By you" else null))
    BankSms(billSms(f.line))
    PageMenuItem(LineIcons.PENCIL, "Edit bill") { BillsUi.add = BillDraft.edit(f, s) }
    if ((b.counterparty ?: "").trim().length >= 3) { val emi = dueType(b) == DueType.EMI
        PageMenuItem(LineIcons.BUILDING, if (emi) "Not a loan\u2019s EMI" else "This is a loan\u2019s EMI") { s.sayEmi(f, !emi) } }
    PageMenuItem(LineIcons.BIN, "Remove this bill") { BillsUi.remove = f }
}

@Composable private fun CardPage(s: AppState, f: BillFace, today: String) {
    val ctx = LocalContext.current; val b = f.bill
    val pair = CardsFace.last?.cards?.firstOrNull { it.first.owns(b.account) }
    val card by produceState<WalletCard?>(null, b.account, s.rows, s.limits) { value = withContext(Dispatchers.IO) { walletCards(ctx, s, listOf(b), today).firstOrNull { it.account.takeLast(4) == b.account.takeLast(4) } } }
    if (pair != null) CardTop(s, pair.first, pair.second, f, today) { card?.let { CardMeter(it.limit, it.used) }; BillLine(s, f, today) }
    else { Hero(b, f.name, if (f.line.paid) pageWhen(f.line, today) else "Bill due " + homeDay(b.dueDate), false, f.line.paid, null, ink = true); BillLine(s, f, today) }
    val w = card ?: return
    if (pair == null) CardMeter(w.limit, w.used)
    CardSpends(s, w.recent)
}

/**
 * The card's own top (approved page, 20): its face, then round buttons Mark paid, Reminder, Set limit and Freeze, and what was spent on it
 * this month against your limit. A frozen card shows only Unfreeze and what freezing means. The face is chosen from the three dots.
 */
@Composable private fun CardTop(s: AppState, card: CreditCard, bill: CardBill?, f: BillFace?, today: String, middle: @Composable () -> Unit = {}) {
    val ctx = LocalContext.current; val c = Look.colors; val still = noMotion()
    val looks = remember(card, CardFacesKept.version) { CardFacesKept.of(ctx, CardsFace.last?.cards?.map { it.first } ?: listOf(card)) }
    val face = looks[card.key] ?: looks.values.firstOrNull()
    var limitFor by remember { mutableStateOf(false) }; var faces by remember { mutableStateOf(false) }
    val own = remember(card, CardLimits.version) { CardLimits.of(ctx, card) }
    val frozen = remember(FrozenAccounts.version, card) { val all = FrozenAccounts.all(ctx); all[card.key] ?: card.keys.firstNotNullOfOrNull { frozenSince(it, all) } }
    val freeze: (Boolean) -> Unit = { on -> val label = card.key; val before = s.setFrozen(label, if (on) FrozenAt(today, System.currentTimeMillis()) else null)
        BillsUi.say(if (on) card.name + " is frozen in Zelu" else card.name + " is back") { s.setFrozen(label, before) } }
    CardBand {
        if (face != null) androidx.compose.foundation.layout.BoxWithConstraints(Modifier.fillMaxWidth().then(rise(0, !still)).aspectRatio(328f / 191f).testTag("card-face")) {
            val room = with(LocalDensity.current) { androidx.compose.ui.unit.IntSize(maxWidth.roundToPx(), maxHeight.roundToPx()) }
            Box(Modifier.fillMaxSize().graphicsLayer { alpha = if (frozen != null) 0.55f else 1f }) { CardFront(card, bill, face, room, today) }
        }
        if (frozen != null) {
            BandActs(listOf(PageAct(LineIcons.SUN, "Unfreeze") { freeze(false) }))
            Text("Frozen in Zelu. Past payments stay, and new ones don\u2019t count. Your bank card still works.", color = c.onHero.copy(alpha = 0.8f), style = Look.text(14f),
                textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth().padding(top = 12.dp))
        } else BandActs(buildList {
            add(PageAct(LineIcons.SNOW, "Freeze") { freeze(true) })
            add(PageAct(LineIcons.FILTER, if (own == null) "Set limit" else "Limit", own != null) { limitFor = true })
            if (f != null) add(PageAct(LineIcons.BELL, if (f.remind) "Reminder on" else "Remind", f.remind) { s.toggleReminder(f) })
        })
    }
    if (frozen == null) SpendHead(s, card, own, still) { limitFor = true }
    middle()
    if (frozen == null) CardCats(s, card)
    PageMenuItem(LineIcons.CARD, "Card face") { faces = true }
    if (limitFor) LimitSheet(card, own, onSave = { v -> val before = CardLimits.of(ctx, card); CardLimits.set(ctx, card, v)
        BillsUi.say(if (v == null) "Limit removed" else "Your limit is " + money(v)) { CardLimits.set(ctx, card, before) } }) { limitFor = false }
    if (faces) LookSheet("Card face", onDismiss = { faces = false }) { FacePicker(card) }
}

/** How much of the bank's limit is used. Only when the bank has said both: it is never guessed. */
@OptIn(ExperimentalLayoutApi::class)
@Composable private fun CardMeter(limit: Double?, used: Double?) {
    val c = Look.colors
    if (limit != null && limit > 0 && used != null) Column(Modifier.fillMaxWidth().padding(top = 24.dp).then(rise(3, !noMotion())).raised(RoundedCornerShape(24.dp), c.low, c.card).padding(16.dp)) {
        val part = (used / limit).coerceIn(0.0, 1.0).toFloat(); val still = noMotion(); val grown = remember { Animatable(if (still) 1f else 0f) }
        LaunchedEffect(Unit) { grown.animateTo(1f, tween(700, 260, Look.easeOut)) }
        // Side by side, or one under the other in large letters: a sum is never split.
        FlowRow(Modifier.fillMaxWidth(), Arrangement.SpaceBetween) {
            Text(buildAnnotatedString { withStyle(SpanStyle(color = c.ink2, fontSize = 14.sp)) { append(billAmount(used)) }; append(" used") }.let(::evenAmounts), color = c.ink, style = Look.text(17f, FontWeight.SemiBold), maxLines = 1, softWrap = false, modifier = Modifier.padding(end = 12.dp).alignByBaseline())
            Text(evenAmounts(billAmount((limit - used).coerceAtLeast(0.0)) + " available"), color = c.ink2, style = Look.text(14f), modifier = Modifier.alignByBaseline())
        }
        Box(Modifier.fillMaxWidth().padding(top = 12.dp).height(10.dp).clip(RoundedCornerShape(5.dp)).background(c.ink.copy(alpha = 0.12f))) {
            Box(Modifier.fillMaxHeight().fillMaxWidth(part * grown.value).background(c.ink, RoundedCornerShape(5.dp))) }
        Text(evenAmounts("${Math.round(part * 100)}% of " + billAmount(limit) + " limit"), color = c.ink2, style = Look.text(13f), modifier = Modifier.padding(top = 8.dp))
    }
}

/** The last payments on a card; each opens its own page. */
@Composable private fun CardSpends(s: AppState, recent: List<Row>) {
    val c = Look.colors
    // On a narrow phone or with large letters the name takes the room at the end, so it isn't broken.
    val tight = LocalConfiguration.current.let { it.screenWidthDp < 350 || it.fontScale > 1.1f }
    val all = recent.filter { it.direction == Dir.DEBIT }; var more by remember { mutableStateOf(false) }
    val spent = if (more) all else all.take(3)      // three, and See all for the rest (approved page, 20)
    if (spent.isNotEmpty()) Column(rise(5, !noMotion())) {
        SectionHeading("On this card", if (all.size > 3 && !more) "See all" else null) { more = true }
        Column(Modifier.fillMaxWidth().raised(RoundedCornerShape(28.dp), c.low, c.card).padding(horizontal = 12.dp, vertical = 4.dp)) {
            spent.forEachIndexed { i, r ->
                val name = niceName(r.counterparty?.takeIf { it.isNotBlank() } ?: catName(r.category))
                if (i > 0) Box(Modifier.fillMaxWidth().height(1.dp).background(c.line))
                Row(Modifier.fillMaxWidth().heightIn(min = 72.dp).growsFrom { s.openPayment(r, it) }.padding(top = 8.dp, bottom = 8.dp, end = if (tight) 8.dp else 48.dp), verticalAlignment = Alignment.CenterVertically) {
                    ShopMark(name, 44.dp, 14.dp, 15f)
                    Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
                        Text(name, color = c.ink, style = Look.text(16f, FontWeight.SemiBold, line = 1.3.em), maxLines = 2, overflow = TextOverflow.Ellipsis)
                        Text(dayMonth(r.date), color = c.ink2, style = Look.text(14f), modifier = Modifier.padding(top = 2.dp))
                    }
                    Text(billAmount(r.amount), color = c.ink, style = Look.text(16f, FontWeight.SemiBold, even = true), maxLines = 1, softWrap = false)
                }
            }
        }
    }
}

/** A card no bill message has come for: what it was used for this month, the bank's limit and its last payments. */
@Composable private fun PlainCardPage(s: AppState, card: CreditCard) {
    val today = Dates.today()
    CardTop(s, card, null, null, today) { CardMeter(card.limitTotal, card.limitLeft?.let { l -> card.limitTotal?.let { (it - l).coerceAtLeast(0.0) } }) }
    CardSpends(s, remember(card, s.rows) { s.rows.filter { card.owns(it.account) }.newestFirst().take(12) })
}

private val LENDER_IN_NAME = Regex("(?i)^(.+?)\\s+loan\\s+\\d+$")

@Composable private fun LoanPage(s: AppState, f: BillFace, d: BillData) {
    val b = f.bill; val out = s.excludeEmi; val found = LoansFace.last?.ofBill(b.id); val loan = found?.rows?.takeIf { it.isNotEmpty() } ?: d.loans[b.counterparty] ?: emiPayments(b, d.rows)
    val last = loan.filter { it.direction == Dir.DEBIT }.maxOfOrNull { it.date }
    val next = if (!f.line.paid) b.dueDate else last?.let { monthlyDateIn(it, Dates.shiftDays(it, 1), Dates.shiftDays(it, 62)) } ?: b.dueDate
    // One screen (approved page, 19): next EMI and its amount, Mark paid and Reminder, the EMIs paid as ticks, then whether they count.
    Hero(b, f.name, "Next EMI " + homeDay(next), false, false, null)
    PageActs(buildList {
        if (BillsUi.off == 0) add(if (f.line.paid) PageAct(LineIcons.UNDO, "Paid") { s.payBill(f, false) } else PageAct(LineIcons.CHECK, "Mark paid") { s.payBill(f, true) })
        add(PageAct(LineIcons.BELL, if (f.remind) "Reminder on" else "Reminder", f.remind) { s.toggleReminder(f) }) })
    val months = lastSix(f.line); val history = remember(b, d) { billHistory(b, months, paymentsNamed(b, d), d.marks, loan) }
    EmiTicks(months, history)
    Box(Modifier.fillMaxWidth().padding(top = 16.dp).then(rise(4, !noMotion())).testTag("loan-count")) {
        SwitchRow(null, "Count in my budget", if (out) "EMIs are left out for now" else "EMIs count in your budget", !out) { on -> s.excludeEmi = !on
            BillsUi.say(if (on) "EMIs count in your budget" else "EMIs left out of your budget") { s.excludeEmi = on } } }
    // The lender you typed in the loan's details, else the one its name tells: "HDFC Loan 7781" does, "Home loan" doesn't.
    val ctx = LocalContext.current
    val lender = remember(b) { b.counterparty?.let { LoanBook.get(ctx, it) }?.lender?.takeIf { it.isNotBlank() } ?: LENDER_IN_NAME.find(b.counterparty ?: "")?.let { fullBankName(niceName(it.groupValues[1])) } }
    PageFacts(from = f.from, rows = listOfNotNull(lender?.let { "Lender" to it }, f.from?.let { "Paid from" to payAccountFull(it) }, "How" to "Goes by itself", "Repeats" to repeatWords(b.copy(dueDate = last ?: b.dueDate))))
    // A loan's own number leaves no doubt; a lender known by its name alone may be something else.
    BankSms(billSms(f.line))
    if (!NUMBERED_LOAN.containsMatchIn(b.counterparty ?: "")) EmiRow(s, f)
    if (found != null && found.now == LoanNow.LATE) PaidOff(s, found)
}

@Composable private fun PaidOff(s: AppState, l: FoundLoan) = FullButton("This loan is paid off", Fill.TINT, Modifier.padding(top = 24.dp).then(rise(5, !noMotion())).testTag("loan-closed")) { s.closeLoan(l) }

/** The page of a loan that has no bill this month or next: known from its interest, from one EMI, or quiet for a while. */
@Composable private fun PlainLoanPage(s: AppState, l: FoundLoan, today: String) {
    val out = s.excludeEmi; val b = Reminder(LOAN_PAGE + l.key, l.due ?: today, l.emi ?: 0.0, null, l.payee, l.from ?: "", true, "EMI loan", "loan")
    val whenText = when (l.now) { LoanNow.UNKNOWN -> "EMI not in your SMS yet"; LoanNow.QUIET -> l.paidOn?.let { "Last EMI " + homeDay(it) } ?: "No EMI lately"; else -> loanWord(l, today) }
    Hero(b, l.name, whenText, l.now == LoanNow.LATE, false, if (out) OUT_OF_BUDGET else "Counted in budget", amount = if (l.emi == null) "₹ —" else billAmount(l.emi))
    PageActs(listOf(PageAct(LineIcons.EYE_OFF, if (out) "Count it" else "Leave out", out) { s.excludeEmi = !out; BillsUi.say(if (!out) "Left out of budget" else "Counted in budget") }))
    val months = MonthCycle.monthOf(today).let { m -> (5 downTo 0).map { Dates.shiftMonth(m, -it) } }
    val history = remember(l) { billHistory(b, months, emptyList(), emptyMap(), l.rows) }; val seen = history.count { it > 0 }
    if (seen > 1 && l.paidOn != null) History(listOf("$seen of 6" to "EMIs paid", dayMonth(l.paidOn) to "last paid", (if (Privacy.hideBalance) HOME_MASK else chartMoney(history.sum())) to "in 6 months"), months, history, 0.0)
    PageFacts(from = l.from, rows = listOfNotNull("Lender" to l.name, ("Loan" to l.sub).takeIf { l.sub != "EMI" }, l.from?.let { "Paid from" to payAccountFull(it) }, "EMIs seen" to l.seen.toString()))
    BankSms(l.rows.filter { it.direction == Dir.DEBIT && it.source != "manual" }.maxByOrNull { it.date }?.raw)
    if (l.now == LoanNow.QUIET || l.now == LoanNow.LATE) PaidOff(s, l)
    if (!l.numbered) FullButton("This is not a loan", Fill.NONE, Modifier.padding(top = 8.dp)) { s.notALoan(l) }
}

/** "4 EMIs paid since July, ₹1,12,000" over six months, each a tick when its EMI was paid (approved page, 19). */
@Composable private fun EmiTicks(months: List<String>, paid: List<Double>) {
    val c = Look.colors; val n = paid.count { it > 0 }; if (n == 0) return
    val first = months[paid.indexOfFirst { it > 0 }]
    Column(Modifier.fillMaxWidth().padding(top = 24.dp).then(rise(3, !noMotion())).raised(RoundedCornerShape(24.dp), c.low, c.card).padding(16.dp).testTag("loan-ticks")) {
        Text(evenAmounts(plural(n, "EMI", "EMIs") + " paid since " + Dates.monthLong(first).substringBefore(' ') + ", " + (if (Privacy.hideBalance) HOME_MASK else billAmount(paid.sum()))),
            color = c.ink, style = Look.text(15f, FontWeight.SemiBold))
        Row(Modifier.fillMaxWidth().padding(top = 12.dp), Arrangement.SpaceBetween) {
            months.forEachIndexed { i, m -> val on = paid[i] > 0
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Box(Modifier.size(32.dp).background(if (on) c.ink else Color.Transparent, CircleShape).then(if (on) Modifier else Modifier.border(1.5.dp, c.line, CircleShape)), contentAlignment = Alignment.Center) {
                        if (on) LineIcon(LineIcons.CHECK, c.page, size = 16.dp) }
                    Text(Dates.monthLong(m).take(3), color = c.ink2, style = Look.text(12f), modifier = Modifier.padding(top = 4.dp))
                }
            }
        }
    }
}

private val NUMBERED_LOAN = Regex("(?i)\\bloan\\s+\\d{3,}$")

/** Whether this bill is an EMI, for you to put right either way: "Leave EMIs out of budget" goes by it. */
@Composable private fun EmiRow(s: AppState, f: BillFace) {
    if ((f.bill.counterparty ?: "").trim().length < 3) return
    val on = dueType(f.bill) == DueType.EMI
    Box(Modifier.fillMaxWidth().padding(top = 16.dp).then(rise(5, !noMotion())).testTag("bill-emi")) {
        SwitchRow(null, "This is a loan’s EMI", if (s.excludeEmi) "EMIs are left out of your budget" else "EMIs count in your budget", on) { s.sayEmi(f, it) }
    }
}

/** The six months that end with the one the bill is in. */
private fun lastSix(l: BillLine): List<String> = MonthCycle.monthOf(if (l.paid && l.paidOn != null) maxOf(l.paidOn, l.bill.dueDate) else l.bill.dueDate).let { m -> (5 downTo 0).map { Dates.shiftMonth(m, -it) } }

/** Three figures over six bars; the last bar, in the accent, is this month's bill, paid or not. */
@Composable private fun History(facts: List<Pair<String, String>>, months: List<String>, paid: List<Double>, thisBill: Double) {
    val c = Look.colors; val still = noMotion()
    Column(Modifier.fillMaxWidth().padding(top = 24.dp).then(rise(3, !still)).raised(RoundedCornerShape(24.dp), c.low, c.card).padding(16.dp)) {
        // With large letters each fact takes a line of its own, so no figure is cut. A number is read out with its words.
        val figures = Look.text(20f, FontWeight.SemiBold, Look.fonts.figure, line = 1.1.em, spacing = (-0.01f).em, even = false); val sums = Look.text(13f, FontWeight.SemiBold, Look.fonts.figure, line = 1.3.em, spacing = (-0.01f).em)
        fun said(f: Pair<String, String>) = (if (f.first == HOME_MASK) "amount hidden" else f.first) + " " + f.second
        if (LocalConfiguration.current.fontScale > 1.25f) Column(Modifier.fillMaxWidth().padding(top = 4.dp, bottom = 16.dp), Arrangement.spacedBy(8.dp)) {
            facts.forEach { f -> Row(Modifier.fillMaxWidth().clearAndSetSemantics { contentDescription = said(f) }, Arrangement.spacedBy(12.dp)) {
                Text(f.second.replaceFirstChar { it.uppercase() }, color = c.ink2, style = Look.text(13f), modifier = Modifier.weight(1f).alignByBaseline())
                Text(f.first, color = c.ink2, style = (if (f.first.startsWith("₹")) sums else figures).copy(fontSize = 15.sp), maxLines = 1, softWrap = false, modifier = Modifier.alignByBaseline())
            } }
        } else Row(Modifier.fillMaxWidth().padding(top = 12.dp, bottom = 16.dp), Arrangement.spacedBy(12.dp)) {
            facts.forEach { f -> val (big, small) = f; Column(Modifier.weight(1f).clearAndSetSemantics { contentDescription = said(f) }) {
                // As in the mock: a count or a day is the big one, money beside it stays small.
                if (big.startsWith("₹")) FitText(big, c.ink2, 13.sp, Modifier.padding(top = 4.dp), style = sums, minScale = 0.6f)
                else FitText(big, c.ink2, 20.sp, style = figures, minScale = 0.6f)
                Text(small, color = c.ink2, style = Look.text(13f), modifier = Modifier.padding(top = 2.dp))
            } }
        }
        val bars = if (paid.last() > 0) paid else paid.dropLast(1) + thisBill; val top = bars.max().coerceAtLeast(1.0)
        Row(Modifier.fillMaxWidth().clearAndSetSemantics { }) {
            bars.forEachIndexed { i, v ->
                val grown = remember { Animatable(if (still) 1f else 0f) }
                LaunchedEffect(Unit) { grown.animateTo(1f, tween(480, 260 + i * 40, Look.easeOut)) }
                Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                    Box(Modifier.fillMaxWidth().height(56.dp).graphicsLayer { transformOrigin = TransformOrigin(0.5f, 1f); scaleY = grown.value }.drawBehind {
                        val px = 1.dp.toPx(); val wide = minOf(22 * px, size.width * 0.56f); val h = if (v > 0) maxOf(3 * px, (v / top).toFloat() * size.height) else 2 * px
                        val at = Offset((size.width - wide) / 2, size.height - h); val r = CornerRadius(minOf(5 * px, wide / 2)); val me = i == bars.lastIndex
                        drawRoundRect(if (me) c.accent else c.ink.copy(alpha = if (v > 0) 0.75f else 0.15f), at, Size(wide, h), r)
                        if (me) drawRoundRect(c.barRing, at, Size(wide, h), r, Stroke(1.5f * px))
                    })
                    Text(MONTH_ABBR[months[i].substring(5, 7).toInt() - 1], color = c.ink3, style = Look.text(12f, line = 18.sp), maxLines = 1)
                }
            }
        }
    }
}

/** Name on the left, answer on the right, a hairline under each. */
@Composable private fun PageFacts(rows: List<Pair<String, String>>, from: String? = null) {
    val c = Look.colors
    Column(Modifier.fillMaxWidth().padding(top = 24.dp).then(rise(4, !noMotion()))) {
        Box(Modifier.fillMaxWidth().height(1.dp).background(c.line))
        rows.forEach { (k, v) ->
            Row(Modifier.fillMaxWidth().heightIn(min = 52.dp).semantics(mergeDescendants = true) { }, Arrangement.spacedBy(16.dp), Alignment.CenterVertically) {
                Text(k, color = c.ink2, style = Look.text(14f))
                // The bank's own mark in front of the account it is paid from, as on the payment slip (approved page, 14).
                Row(Modifier.weight(1f), Arrangement.End, Alignment.CenterVertically) {
                    if (k == "Paid from" && from != null) { BankDot(from, 24.dp); Spacer(Modifier.width(9.dp)) }
                    Text(evenAmounts(v.replace("•• ", "••\u00A0")), color = c.ink, style = Look.text(15f, FontWeight.SemiBold), textAlign = TextAlign.End, modifier = Modifier.weight(1f, fill = false).padding(vertical = 4.dp))
                }
            }
            Box(Modifier.fillMaxWidth().height(1.dp).background(c.line))
        }
    }
}

/** The bank's own message, as the payment page shows it: nothing when there is none. */
@Composable private fun BankSms(raw: String?) {
    val c = Look.colors; val text = raw?.trim()?.takeIf { it.isNotEmpty() } ?: return
    Column(Modifier.fillMaxWidth().padding(top = 16.dp).then(rise(4, !noMotion())).testTag("bill-sms")) {
        Row(Modifier.padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) { LineIcon(LineIcons.SMS, c.ink3, size = 16.dp); Spacer(Modifier.width(8.dp)); Text("Bank SMS", color = c.ink3, style = Look.text(13f, FontWeight.Medium)) }
        Text(if (Privacy.hideBalance) withoutAmounts(text) else text, color = c.ink2, style = smsStyle(12.5f, 1.55f))
    }
}

/** The payment apps on this phone. The amount is copied, since those apps take none from Zelu. */
@Composable private fun PaySheet(f: BillFace, onMark: () -> Unit, onDismiss: () -> Unit) {
    val ctx = LocalContext.current; val c = Look.colors
    val apps by produceState<List<PayApp>?>(null) { value = withContext(Dispatchers.IO) { payAppsOn(ctx) } }
    val list = apps ?: return
    LookSheet("Pay " + billAmount(f.bill.amount), f.name, onDismiss = onDismiss) {
        if (list.isEmpty()) {
            Text("No payment apps found on this phone.", color = c.ink2, style = Look.text(15f), modifier = Modifier.padding(bottom = 16.dp))
            WideButton("Mark paid", solid = true) { onMark(); onDismiss() }
        }
        list.chunked(4).forEach { four -> Row(Modifier.fillMaxWidth().padding(bottom = 8.dp), Arrangement.spacedBy(8.dp)) {
            four.forEach { a -> Column(Modifier.weight(1f).pressable(0.95f) { openPayApp(ctx, a, f.bill.amount); onDismiss() }.padding(vertical = 8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                val icon = remember(a) { a.icon?.toBitmap(96, 96)?.asImageBitmap() }
                if (icon != null) Image(icon, null, Modifier.size(44.dp).clip(RoundedCornerShape(14.dp))) else IconTile(LineIcons.PHONE, fill = c.key)
                Text(a.name, color = c.ink, style = Look.text(13f, FontWeight.SemiBold), maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 8.dp))
            } }
            repeat(4 - four.size) { Spacer(Modifier.weight(1f)) }
        } }
        if (list.isNotEmpty()) Text("The amount is copied, to paste in the app.", color = c.ink2, style = Look.text(13f), modifier = Modifier.padding(top = 8.dp))
    }
}
