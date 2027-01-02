@file:OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)

package com.koolicream.zelu

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** The payment page, the shop page and the naming sheet, over whichever tab is open. */
@Composable internal fun PaymentPages(s: AppState) {
    s.sortIds?.let { ids -> NamingSheet(s, ids) { s.sortIds = null } }
    s.detailRow?.let { r -> PaymentPage(s, r) { s.detailRow = null } }
    PayNav.shop?.let { shop -> ShopPage(s, shop) { PayNav.shop = null } }
}

/**
 * A page that grows out of the row that was pressed ([from], its place on screen) in 460 ms and closes back into it in 280.
 * Without a row it opens from the middle. [content] gets a function that closes it, then runs what comes after.
 */
@Composable internal fun GrowPage(from: Rect?, name: String, onGone: () -> Unit, content: @Composable BoxScope.(close: (() -> Unit) -> Unit) -> Unit) {
    val still = noMotion(); val scope = rememberCoroutineScope(); val c = Look.colors
    val k = remember { Animatable(if (still) 1f else 0f) }; var leaving by remember { mutableStateOf(false) }
    fun close(after: () -> Unit) { if (leaving) return; leaving = true; scope.launch { if (!still) k.animateTo(0f, tween(280, easing = payEaseIn)); onGone(); after() } }
    LaunchedEffect(Unit) { if (!still) k.animateTo(1f, tween(460, easing = Look.easeDrawer)) }
    // On Android 11 to 14 a window that sizes itself to its page is as tall as the phone without its bars, so a page ended above the
    // bottom of the screen. There (and later) the window is made full below, and the page takes the size of the window.
    val tall = android.os.Build.VERSION.SDK_INT >= 30
    Dialog({ close { } }, DialogProperties(usePlatformDefaultWidth = tall, decorFitsSystemWindows = false)) {
        PageWindow()
        BackHandler { close { } }
        // Once open, the window itself is painted, so nothing of the screen behind can show at an edge.
        val view = LocalView.current; val open by remember { derivedStateOf { k.value >= 1f } }
        SideEffect {
            (view.parent as? DialogWindowProvider)?.window?.let { w ->
                if (!tall) return@let
                if (w.attributes.fitInsetsTypes != 0) w.attributes = w.attributes.apply { fitInsetsTypes = 0; layoutInDisplayCutoutMode = android.view.WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS }
                // The keyboard lies over the page, and the page makes room for it itself.
                w.setSoftInputMode(android.view.WindowManager.LayoutParams.SOFT_INPUT_ADJUST_NOTHING)
                w.setLayout(android.view.WindowManager.LayoutParams.MATCH_PARENT, android.view.WindowManager.LayoutParams.MATCH_PARENT); w.setElevation(0f)
                w.setBackgroundDrawable(android.graphics.drawable.ColorDrawable(if (open && !leaving) c.page.toArgb() else android.graphics.Color.TRANSPARENT))
            }
        }
        // The page takes the whole phone, its own colour behind the clock too; its parts stay under the clock.
        Box(Modifier.fillMaxSize().drawBehind { drawRect(SheetScrim.copy(alpha = 0.25f * k.value)) }) {
            Box(Modifier.fillMaxSize().drawWithContent {
                if (k.value >= 1f) { drawContent(); return@drawWithContent }
                val out = 1f - k.value; val top = (from?.top ?: (size.height * 0.45f)).coerceIn(0f, size.height); val end = (from?.bottom ?: (size.height * 0.55f)).coerceIn(top, size.height)
                val hole = Path().apply { addRoundRect(RoundRect(Rect(8.dp.toPx() * out, top * out, size.width - 8.dp.toPx() * out, size.height - (size.height - end) * out), CornerRadius(20.dp.toPx() * out))) }
                clipPath(hole) { this@drawWithContent.drawContent() }
            }.background(c.page).statusBarsPadding().clipToBounds().semantics { paneTitle = name }) { content { after -> close(after) } }
        }
    }
}

/** How much of a page's top its handle and back button take. */
internal val PageTop = 72.dp

/** The handle and the round back button over the top of a page. The handle leaves as the page scrolls ([scrolled], in pixels); the button stays. */
@Composable internal fun PageBack(scrolled: () -> Int, onMore: (() -> Unit)? = null, onBack: () -> Unit) {
    val c = Look.colors
    Column(Modifier.offset { IntOffset(0, -scrolled().coerceIn(0, 16.dp.roundToPx())) }.fillMaxWidth()) {
        Column(Modifier.fillMaxWidth().background(c.page)) {
            Box(Modifier.fillMaxWidth().height(16.dp), contentAlignment = Alignment.Center) { Box(Modifier.size(40.dp, 4.dp).background(c.line, CircleShape)) }
            // A plain Back arrow and the three dots, no circles behind them (approved page, 14 and 17).
            Row(Modifier.fillMaxWidth().padding(start = 4.dp, end = 4.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(48.dp).pressable(0.94f, onClick = onBack).semantics { contentDescription = "Back" }, contentAlignment = Alignment.Center) { LineIcon(LineIcons.LEFT, c.ink) }
                Spacer(Modifier.weight(1f))
                if (onMore != null) Box(Modifier.size(48.dp).pressable(0.94f, onClick = onMore).semantics { contentDescription = "More" }.testTag("pay-more"), contentAlignment = Alignment.Center) { LineIcon(LineIcons.DOTS, c.ink, stroke = 3f) }
            }
        }
        PageFade(scrolled)
    }
}

// What the payment page has open over it.
private enum class Over { RENAME, CATEGORY, SPLIT_ASK, SPLIT, COLLECTED, DELETE, EVENT }

@Composable private fun PaymentPage(s: AppState, opened: Row, onGone: () -> Unit) {
    val c = Look.colors; val today = Dates.today()
    val all = rememberPayItems(s); val accounts = rememberPayAccounts(s); val people = rememberPeople(s)
    val base = opened.id.substringBefore('#')
    // Found again after every change, also when a split changed its id. One of the hidden rows (opened from an older list) is shown by itself.
    val i = remember(all, opened.id) { all.firstOrNull { it.id == opened.id || it.otherSide?.id == opened.id } ?: all.firstOrNull { it.baseId == base && it.row.kind != Kind.LENT } }
        ?: remember(s.rows, opened.id) { (s.rows.firstOrNull { it.id == opened.id } ?: opened).let { r -> payItems(listOf(r), PayFacts(setOf(r.id))).first() } }
    var over by remember { mutableStateOf<Over?>(null) }; var pickList by remember(opened.id) { mutableStateOf<String?>(null) }
    var noteOpen by remember(opened.id) { mutableStateOf(false) }; var splitCats by remember(opened.id) { mutableStateOf(false) }
    // Opened to be split (from People's New split, or an older list's Split): the split comes up at once.
    LaunchedEffect(opened.id) { when (PayNav.splitAsk.also { PayNav.splitAsk = null }) {
        "ask" -> over = if (i.ways > 1) Over.COLLECTED else if (i.partOf > 0) Over.SPLIT else if (canSplit(i)) Over.SPLIT_ASK else null
        "people" -> if (canSplit(i)) { splitCats = false; over = if (i.ways > 1) Over.COLLECTED else Over.SPLIT }
    } }
    val saved = Notes.byId[i.id] ?: Notes.byId[i.baseId] ?: ""
    var note by remember(opened.id, saved) { mutableStateOf(TextFieldValue(saved, TextRange(saved.length))) }
    val noteField = remember { FocusRequester() }; val noteSpot = remember { BringIntoViewRequester() }; val focus = LocalFocusManager.current
    val name = payName(i, accounts)
    val visits = remember(all, i) { sameShop(i, all) }; val real = visits.filter { it.tag != PayTag.DUPLICATE || it.id == i.id }
    val refunds = remember(s.rows, RefundFor.byId, i) { s.rows.filter { RefundFor.byId[it.id] == i.id || RefundFor.byId[it.id] == i.baseId } }
    val out = i.type == PayType.OUT; val into = i.type == PayType.IN; val off = out && i.out - i.refunded <= 0
    val scroll = rememberScrollState(); val scope = rememberCoroutineScope()
    val fx = remember(i.row.raw) { if (i.type == PayType.OUT && i.row.source != "manual") Parser.foreign(i.row.raw) else null }
    val event = Events.of(i.row)

    GrowPage(remember { PayNav.from }, "Payment", onGone = { PayNav.from = null; onGone() }) { shut ->
        // A note is kept however the page is closed.
        fun close(after: () -> Unit = {}) { if (note.text.trim() != saved) s.payNote(i, note.text.trim(), quiet = true); shut(after) }
        BackHandler { close() }
        // Closed from elsewhere, such as by another tab: the note is kept all the same.
        val leave = rememberUpdatedState { if (note.text.trim() != (Notes.byId[i.id] ?: Notes.byId[i.baseId] ?: "")) s.payNote(i, note.text.trim(), quiet = true) }
        DisposableEffect(opened.id) { onDispose { leave.value() } }
        // The note comes into view over the keyboard, and stays there while it is typed.
        val keys = keyboardOpen()
        LaunchedEffect(keys) { if (keys && noteOpen) { delay(320); noteSpot.bringIntoView() } }
        LaunchedEffect(opened.id) { scroll.scrollTo(0) }
        Box(Modifier.fillMaxSize().testTag("pay-page")) {
            key(opened.id) { Column(Modifier.fillMaxSize().imePadding().verticalScroll(scroll).padding(start = 32.dp, end = 32.dp, top = PageTop).navigationBarsPadding().padding(bottom = 24.dp)) {
                fun Modifier.rise(n: Int) = riseIn(n, wait = 140, step = 40, time = 340)
                Column(Modifier.fillMaxWidth().rise(0).padding(top = 16.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    PayTile(i, name, 64.dp, 20.dp, 22f, 24.dp)
                    Spacer(Modifier.height(8.dp))
                    NameButton(name, centered = true) { over = Over.RENAME }
                    Text(listOf(payDayName(i.date, today), TxnTime.label(i.row)).filter { it.isNotEmpty() }.joinToString(", "), color = c.ink2, style = Look.text(14f), modifier = Modifier.padding(top = 2.dp))
                    Spacer(Modifier.height(16.dp))
                    // Spent abroad: the rupees are Zelu's estimate until the statement, so the figure says "about".
                    // One part of a payment split into categories: the amount is the whole payment's, and its parts are listed under it.
                    BigAmount((if (fx?.estimated == true) "≈ " else "") + paid(if (i.partOf > 0) i.partOf else i.paise, into), off, into)
                    if (canSort(i) && i.partOf == 0L) Row(Modifier.padding(top = 16.dp).height(40.dp).pressable(0.96f) { over = Over.CATEGORY }.testTag("pay-category").semantics(mergeDescendants = true) { contentDescription = "Category: " + sortWord(i, accounts) + ". Change" }
                        .raised(RoundedCornerShape(20.dp), c.low, c.card).padding(horizontal = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                        LineIcon(LineIcons.ofCategory(i.category), c.ink, size = 16.dp); Spacer(Modifier.width(8.dp))
                        Text(sortWord(i, accounts), color = c.ink, style = Look.text(14f, FontWeight.SemiBold), modifier = Modifier.clearAndSetSemantics { }); Spacer(Modifier.width(8.dp))
                        LineIcon(LineIcons.DOWN, c.ink3, size = 16.dp)
                    }
                }
                val twin = remember(all, i) { if (i.tag == PayTag.DUPLICATE) duplicateChoices(i.row, s.rows).firstOrNull { it.date == i.date }?.let { TxnTime.label(it) } else null }
                payTagLine(i, twin)?.let { Text(it, color = c.ink2, style = Look.text(14f), textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth().rise(1).padding(top = 8.dp)) }
                if (i.ways > 1) SplitCard(s, i, Modifier.rise(1)) { over = Over.COLLECTED }
                if (i.partOf > 0) PartsCard(s, i, Modifier.rise(1)) { over = Over.SPLIT }
                if (i.unnamed) Column(Modifier.rise(2).padding(top = 24.dp)) { PayLabel("What was this?"); var on by remember { mutableStateOf<String?>(null) }; NamingGrid(on, onMore = { over = Over.CATEGORY }) { on = it; s.payCategory(i, it) } }
                // Old Zelu's questions, one card at a time (the same payment twice, a refund's payment, a payee written two ways, a loan's EMI).
                AskCard(s, i.row, today, Modifier.rise(2).padding(top = 16.dp))
                Acts(i, Modifier.rise(2), visits = real.size, onVisits = i.row.counterparty?.takeIf { i.type != PayType.MOVE && it.isNotBlank() }?.let { n -> { s.openShop(n, into, null) } }, onSplit = { over = if (i.ways > 1) Over.COLLECTED else if (i.partOf > 0) Over.SPLIT else Over.SPLIT_ASK }, onNote = {
                    // Note opens the box; pressed again with nothing in it, the box closes (a note already written stays, and is only focused).
                    if ((noteOpen || saved.isNotEmpty()) && note.text.isBlank()) { focus.clearFocus(); noteOpen = false; if (saved.isNotEmpty()) s.payNote(i, "", quiet = true) }
                    else { noteOpen = true; scope.launch { delay(60); runCatching { noteField.requestFocus() }; delay(250); noteSpot.bringIntoView() } } }) { s.payCount(i, !i.counts) }
                if (noteOpen || saved.isNotEmpty()) Column(Modifier.rise(4).padding(top = 24.dp).bringIntoViewRequester(noteSpot)) {
                    Text("Note", color = c.ink3, style = Look.text(13f, FontWeight.Medium), modifier = Modifier.padding(bottom = 12.dp))
                    InkField(note, { note = it }, "Add a note", c.card, Modifier.padding(bottom = 16.dp).focusRequester(noteField).testTag("pay-note")) { focus.clearFocus(); if (note.text.trim() != saved) s.payNote(i, note.text.trim()) }
                }
                // The shop's months and visits are behind Visits, so they aren't told twice here (approved page, 14).
                Column(Modifier.rise(4).fillMaxWidth().padding(top = 24.dp).lineTop(c.line)) {
                    payDetails(i, accounts, name).forEach { (k, v) -> DetailLine(k, v, when (k) { "Paid from", "Into" -> i.row.account; "From" -> i.from.takeIf { i.type == PayType.MOVE }; "To" -> i.to; else -> null }) }
                    if (fx != null) DetailLine("Charged abroad", Fx.label(fx))
                    // In an event: its line opens the choice again. Not in one: "Add to an event" waits in the three dots.
                    if (event != null) DetailLine("Event", event, onClick = { over = Over.EVENT })
                }
                if (i.row.source == "manual" || i.row.raw.isBlank()) Row(Modifier.rise(4).padding(top = 24.dp), verticalAlignment = Alignment.CenterVertically) { LineIcon(LineIcons.FILE, c.ink2, size = 16.dp); Spacer(Modifier.width(8.dp)); Text("Added by you", color = c.ink2, style = Look.text(14f)) }
                else Column(Modifier.rise(4).padding(top = 16.dp)) {
                    Row(Modifier.padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) { LineIcon(LineIcons.SMS, c.ink3, size = 16.dp); Spacer(Modifier.width(8.dp)); Text("Bank SMS", color = c.ink3, style = Look.text(13f, FontWeight.Medium)) }
                    Text(if (Privacy.hideBalance) withoutAmounts(i.row.raw.trim()) else i.row.raw.trim(), color = c.ink2, style = smsStyle(12.5f, 1.55f))
                    // Read wrong? An email with the message's personal parts hidden, as old Zelu sent it.
                    PayButton("Report this message", PayButtonLook.TEXT, Modifier.padding(top = 8.dp).offset(x = (-12).dp).testTag("pay-report")) { s.reportMessage(i.row) }
                }
            } }
            PageBack({ scroll.value }, onMore = { pickList = "menu" }) { close() }
        }
        // Link a refund, Mark as duplicate and Delete live in the three dots (approved page, 14). A pick that needs a payment lists them there.
        if (pickList != null) LookSheet(when (pickList) { "refund" -> "Which refund?"; "twin" -> "Duplicate of which?"; "purchase" -> "Refund for which payment?"; else -> name }, onDismiss = { pickList = null }) {
            val go = sheetGo { pickList = null }
            fun flip(k: String) { pickList = k }
            if (pickList == "menu") {
                if (out) {
                    SheetRow(LineIcons.UNDO, if (refunds.isEmpty()) "Link a refund" else "Unlink the refund") { if (refunds.isEmpty()) flip("refund") else go { s.payUnlink(refunds, fromRefund = false) } }
                    val dup = i.tag == PayTag.DUPLICATE
                    SheetRow(LineIcons.COPY, if (dup) "Count it again" else "Mark as duplicate") { if (dup) go { s.payNotDuplicate(i) } else flip("twin") }
                }
                if (into) { val linked = i.tag == PayTag.REFUND_LINKED
                    SheetRow(LineIcons.LINK, if (linked) "Unlink from the payment" else "This was a refund") { if (linked) go { s.payUnlink(listOf(i.row), fromRefund = true) } else flip("purchase") } }
                if (event == null && i.type != PayType.MOVE) SheetRow(LineIcons.CALENDAR, "Add to an event") { go { over = Over.EVENT } }
                SheetRow(LineIcons.BIN, "Delete", warn = true) { go { over = Over.DELETE } }
            }
            if (pickList == "refund") Choices(remember(all, i) { refundChoices(i.row.copy(paise = i.paise), s.rows, RefundFor.byId.keys) }, today, "No refunds in the 30 days after this payment.") { r -> go { s.payLink(i, r, fromRefund = false) } }
            if (pickList == "twin") Choices(remember(all, i) { duplicateChoices(i.row, s.rows) }, today, "No payment like this within 3 days.") { go { s.payDuplicate(i) } }
            if (pickList == "purchase") Choices(remember(all, i) { purchaseChoices(i.row, s.rows) }, today, "No payment of this size in the 30 days before.") { p -> go { all.firstOrNull { it.id == p.id }?.let { s.payLink(it, i.row, fromRefund = true) } } }
        }
        if (PayNav.shop == null) PayToast(s, Modifier.align(Alignment.BottomCenter).imePadding())
        when (over) {
            Over.RENAME -> RenameSheet(name, if (i.type == PayType.MOVE || i.row.counterparty.isNullOrBlank()) 1 else visits.size, onSave = { to, everywhere -> s.payRename(i, to, everywhere) }) { over = null }
            Over.CATEGORY -> CategorySheet(i, onPick = { s.payCategory(i, it) }) { over = null }
            // Split first asks how: with people, or into categories; then that split opens.
            Over.SPLIT_ASK -> LookSheet("Split", onDismiss = { over = null }) {
                val go = sheetGo { }
                SheetRow(LineIcons.PEOPLE, "With people") { go { splitCats = false; over = Over.SPLIT } }
                SheetRow(LineIcons.TAG, "By category") { go { splitCats = true; over = Over.SPLIT } }
            }
            Over.SPLIT -> { val whole = remember { wholeItem(i, s.rows) }; val cats = remember { catPartsOf(s.rows, i.baseId) }
                SplitPage(whole, name, remember { sharesOf(s, i) }, cats, remember { splitPeople(s, i) }, startCats = cats.isNotEmpty() || splitCats,
                    onSplit = { s.paySplit(whole, it); s.scope.launch { delay(120); over = Over.COLLECTED } },
                    onCats = { s.payCatSplit(whole, it) },
                    onRemove = if (i.ways > 1) ({ s.payUnsplit(whole) }) else if (cats.isNotEmpty()) ({ s.payCatUnsplit(whole) }) else null) { if (over == Over.SPLIT) over = null } }
            Over.COLLECTED -> { val whole = remember { wholeItem(i, s.rows) }
                CollectedPage(s, whole, name, onEdit = { s.scope.launch { delay(60); splitCats = false; over = Over.SPLIT } }, onRemove = { s.payUnsplit(whole) }) { if (over == Over.COLLECTED) over = null } }
            Over.DELETE -> ConfirmSheet("Delete this payment?", paid(i.paise, into) + (if (into) " from " else " to ") + name + " leaves Zelu. You can undo it right after.", "Keep payment", "Delete", over = true, onGo = {
                shut { s.scope.launch { delay(300); PayNav.leaving = i.baseId; delay(200); s.payDelete(i); delay(400); PayNav.leaving = null } }
            }) { over = null }
            Over.EVENT -> EventSheet(name, listOf(event), onPick = { s.payEvent(listOf(i.row), it) }) { over = null }
            null -> {}
        }
    }
}

/** The others' shares of a payment split with people, as saved. */
private fun sharesOf(s: AppState, i: PayItem): List<Pair<String, Long>> = s.rows.filter { it.id.contains('#') && it.id.substringBefore('#') == i.baseId && it.kind == Kind.LENT }.sortedBy { it.id }.map { (it.counterparty ?: "Someone") to it.paise }
/** Who to offer for a split: those you split with or lend to, most often first, then the people of your groups, then the people you paid by UPI. */
private fun splitPeople(s: AppState, i: PayItem): List<String> = (s.rows.filter { it.kind == Kind.LENT || it.kind == Kind.BORROWED }.mapNotNull { it.counterparty?.trim()?.takeIf { n -> n.isNotEmpty() } }.groupingBy { it }.eachCount().entries.sortedByDescending { it.value }.map { it.key } + s.groups.values.flatten().map { it.trim() }
    + upiPeople(s.rows) { BrandLogos.forName(it) != null })
    .filter { it.isNotEmpty() && !it.equals(i.row.counterparty, ignoreCase = true) }.distinctBy { it.lowercase() }

/** The plain facts under the shop: which account, and how. */
internal fun payDetails(i: PayItem, accounts: PayAccounts, name: String): List<Pair<String, String>> = buildList {
    val r = i.row; val account = r.account.takeIf { it.isNotBlank() }
    when (i.type) {
        PayType.MOVE -> { if (i.from.isNotBlank()) add("From" to accounts.full(i.from)); if (i.to.isNotBlank()) add("To" to accounts.full(i.to)) }
        PayType.IN -> { if (account != null) add("Into" to accounts.full(account)); if (!r.counterparty.isNullOrBlank()) add("From" to name) }
        PayType.OUT -> if (account != null) add((if (LoanAccounts.isLoan(account)) "Into" else "Paid from") to accounts.full(account)) else if (r.source == "manual") add("Paid from" to accounts.full("Cash"))
    }
    val upi = if (i.type == PayType.OUT && r.source != "manual") upiIdIn(r.raw) else null
    if (upi != null) add("UPI ID" to upi) else if (payMethod(r) != "UPI" && !r.account.contains(" CC") && r.source != "manual") payHow(r.raw)?.let { add("How" to it) }
}

@Composable private fun BigAmount(text: String, off: Boolean, into: Boolean) {
    val c = Look.colors; val screen = LocalConfiguration.current.screenWidthDp
    val line by animateFloatAsState(if (off) 1f else 0f, tween(360, easing = Look.easeOut), label = "strike")
    val ink by androidx.compose.animation.animateColorAsState(if (off) c.ink3 else if (into) c.moneyIn else c.ink, tween(260, easing = Look.easeOut), label = "amount")
    val measurer = rememberTextMeasurer(); val density = androidx.compose.ui.platform.LocalDensity.current
    val style = Look.text(54f, FontWeight.SemiBold, Look.fonts.figure, line = 1.em, spacing = (-0.025f).em); val wish = (screen * 0.15f).coerceIn(48f, 60f)
    val room = with(density) { (screen - 64).dp.toPx() }
    val size = remember(text, room, style, density) { fitSize(measurer, text, style, wish, room) }
    Text(text, color = ink, style = style.copy(fontSize = size.sp), maxLines = 1, softWrap = false, modifier = Modifier.lineBox(size.dp * density.fontScale).testTag("pay-amount").drawWithContent {
        drawContent()
        if (line > 0f) { val h = 3.dp.toPx(); drawRoundRect(ink, Offset(-2.dp.toPx(), this.size.height * 0.52f), Size((this.size.width + 4.dp.toPx()) * line, h), CornerRadius(h / 2)) }
    })
}

@Composable private fun SplitCard(s: AppState, i: PayItem, modifier: Modifier, onOpen: () -> Unit) {
    val c = Look.colors; val today = Dates.today()
    val book = remember(s.rows, s.repaid, s.repayLog, s.groups, s.groupOf) { peopleBook(s.rows, s.repaid, s.repayLog, s.groups, s.groupOf, today) }
    val got = remember(book, s.rows, i.baseId) { collectedOf(book, s.rows, i.baseId) } ?: return
    // One line for the split: how much has come back, with its bar. Who paid and Remind are one press away, on the collected view.
    Column(modifier.padding(top = 16.dp).fillMaxWidth().raised(RoundedCornerShape(24.dp), c.low, c.card).clip(RoundedCornerShape(24.dp)).pressable(0.985f, label = "Split " + i.ways + " ways. Open", onClick = onOpen)
        .padding(horizontal = 16.dp, vertical = 14.dp).testTag("pay-split")) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text("Split " + i.ways + " ways", color = c.ink, style = Look.text(15f, FontWeight.SemiBold), modifier = Modifier.weight(1f))
            Text(evenAmounts((if (Privacy.hideBalance) HOME_MASK else money(got.back)) + " of " + (if (Privacy.hideBalance) HOME_MASK else money(got.total))), color = c.ink2, style = Look.text(14f), maxLines = 1, softWrap = false)
            Spacer(Modifier.width(4.dp)); LineIcon(LineIcons.RIGHT, c.ink3, size = 16.dp)
        }
        Box(Modifier.padding(top = 10.dp).fillMaxWidth().height(6.dp).clip(RoundedCornerShape(3.dp)).background(c.chip)) {
            Box(Modifier.fillMaxHeight().fillMaxWidth(if (got.total > 0) (got.back / got.total).toFloat().coerceIn(0f, 1f) else 0f).clip(RoundedCornerShape(3.dp)).background(c.accent))
        }
    }
}

/** A payment split into categories: each part with its category and amount, the part this page stands for first in ink. */
@Composable private fun PartsCard(s: AppState, i: PayItem, modifier: Modifier, onEdit: () -> Unit) {
    val c = Look.colors; val parts = remember(s.rows, i) { catPartsOf(s.rows, i.baseId) }
    Column(modifier.padding(top = 16.dp).fillMaxWidth().raised(RoundedCornerShape(24.dp), c.low, c.card).padding(start = 16.dp, top = 4.dp, end = 16.dp, bottom = 12.dp).testTag("pay-parts")) {
        Row(Modifier.fillMaxWidth().heightIn(min = 44.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("Split into " + parts.size + " categories", color = c.ink, style = Look.text(15f, FontWeight.SemiBold), modifier = Modifier.weight(1f))
            PayButton("Edit", PayButtonLook.TEXT, Modifier.offset(x = 12.dp), onClick = onEdit)
        }
        parts.forEach { (k, p) -> val mine = k == i.category && p == i.paise
            Row(Modifier.fillMaxWidth().heightIn(min = 36.dp).semantics(mergeDescendants = true) { }, verticalAlignment = Alignment.CenterVertically) {
                LineIcon(LineIcons.ofCategory(k), if (mine) c.ink else c.ink2, size = 16.dp); Spacer(Modifier.width(8.dp))
                Text(catName(k), color = if (mine) c.ink else c.ink2, style = Look.text(14f, if (mine) FontWeight.SemiBold else FontWeight.Normal), modifier = Modifier.weight(1f))
                Text(paid(p), color = c.ink, style = Look.text(15f, FontWeight.SemiBold, even = true), maxLines = 1, softWrap = false)
            }
        }
    }
}

/** Split is on every spending payment, and on one already split. Only spending can be split: that is how the splits are kept. */
internal fun canSplit(i: PayItem) = i.type == PayType.OUT && (i.row.kind == Kind.EXPENSE || i.ways > 1 || i.partOf > 0)

/** The round buttons: Visits, Split, Note and Leave out, each with its word under it (approved page, 14). */
@Composable private fun Acts(i: PayItem, modifier: Modifier, visits: Int, onVisits: (() -> Unit)?, onSplit: () -> Unit, onNote: () -> Unit, onCount: () -> Unit) {
    val c = Look.colors; val left = i.type != PayType.MOVE && !i.counts && i.tag != PayTag.REFUND_LINKED && i.tag != PayTag.DUPLICATE
    val canCount = i.type != PayType.MOVE && i.row.kind != Kind.LENT && i.row.kind != Kind.BORROWED && i.row.kind != Kind.INVEST
    val acts = buildList {
        if (onVisits != null) add(Triple(LineIcons.STORE, plural(visits, "visit", "visits").let { if (visits <= 1) "Visits" else it }, onVisits))
        if (canSplit(i)) add(Triple(LineIcons.PEOPLE, "Split", onSplit)); add(Triple(LineIcons.NOTE, "Note", onNote))
        if (canCount) add(Triple(LineIcons.EYE_OFF, if (left) "Count it" else "Leave out", onCount))
    }
    @Composable fun act(icon: String, word: String, m: Modifier, go: () -> Unit) {
        val on = word == "Count it"
        Column(m.heightIn(min = 76.dp).pressable(0.94f, onClick = go), horizontalAlignment = Alignment.CenterHorizontally) {
            Box(Modifier.size(52.dp).raised(CircleShape, c.low, if (on) c.ink else c.card), contentAlignment = Alignment.Center) { LineIcon(icon, if (on) c.page else c.ink) }
            Spacer(Modifier.height(8.dp))
            WholeWords(word, c.ink2, Look.text(13f, FontWeight.SemiBold))
        }
    }
    Box(modifier.fillMaxWidth().padding(top = 24.dp), contentAlignment = Alignment.Center) {
        Row(if (acts.size == 2) Modifier.widthIn(max = 240.dp) else if (acts.size == 3) Modifier.widthIn(max = 320.dp) else Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            acts.forEach { (icon, word, go) -> act(icon, word, Modifier.weight(1f), go) }
            if (acts.size == 1) repeat(3) { Spacer(Modifier.weight(1f)) }
        }
    }
}

/** The shop behind a payment: which visit this was, this month's, all of it, and the last six months. */
@Composable private fun ShopFacts(i: PayItem, name: String, visits: List<PayItem>, today: String, people: Set<String>, modifier: Modifier, onOpen: (Rect?) -> Unit) {
    val c = Look.colors; val card = remember(i, visits, today, MonthCycle.rule) { shopCard(i, visits, today) }
    val unit = if (i.type == PayType.IN || isPerson(i, people)) "payment" else "visit"; val into = i.type == PayType.IN
    val place = remember { arrayOfNulls<androidx.compose.ui.layout.LayoutCoordinates>(1) }
    val still = noMotion(); val grow = remember { Animatable(if (still) 1f else 0f) }
    LaunchedEffect(Unit) { if (!still) grow.animateTo(1f, tween(720, 300, androidx.compose.animation.core.LinearEasing)) }
    val here = MonthCycle.monthOf(i.date)
    // As the mock shows it: the counts at 20, the money at 13 and a little lower.
    @Composable fun fact(big: String, small: String, money: Boolean = false) = Column { val s = if (money) 13f else 20f
        FitText(big, c.ink2, s.sp, if (money) Modifier.padding(top = 4.dp) else Modifier, fontWeight = FontWeight.SemiBold, style = Look.text(s, FontWeight.SemiBold, Look.fonts.figure, line = if (money) 1.3.em else 1.1.em, spacing = (-0.01f).em, even = money), minScale = 0.6f); Text(small, color = c.ink2, style = Look.text(13f, line = 1.3.em), modifier = Modifier.padding(top = 2.dp)) }
    Column(modifier.padding(top = 24.dp).fillMaxWidth().onGloballyPositioned { place[0] = it }.pressable(0.985f) { onOpen(place[0]?.takeIf { it.isAttached }?.boundsInWindow()) }.testTag("pay-shop")
        .raised(RoundedCornerShape(24.dp), c.low, c.card).padding(16.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) { Text(name, color = c.ink, style = Look.text(15f, FontWeight.SemiBold), maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f)); LineIcon(LineIcons.RIGHT, c.ink3, size = 16.dp) }
        Row(Modifier.fillMaxWidth().padding(top = 16.dp, bottom = 16.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Box(Modifier.weight(1f)) { fact(nth(card.nth), unit) }
            Box(Modifier.weight(1f)) { fact("${card.inMonth}", if (here == MonthCycle.monthOf(today)) "this month" else "in " + payMonth(here, today)) }
            Box(Modifier.weight(1f)) { fact(paidTotal(card.total, into), "in all", money = true) }
        }
        val measurer = rememberTextMeasurer(); val label = Look.text(12f).copy(color = c.ink3); val top = card.months.maxOf { it.paise }.coerceAtLeast(1)
        Canvas(Modifier.fillMaxWidth().height(74.dp)) {
            val step = size.width / card.months.size; val w = minOf(22.dp.toPx(), step * 0.56f); val floor = 56.dp.toPx()
            card.months.forEachIndexed { n, m ->
                val x = n * step + (step - w) / 2; val k = Look.easeOut.transform(((grow.value * 720 - 40 * n) / 520f).coerceIn(0f, 1f)); val me = m.month == here
                if (m.paise > 0) payBar(x, w, maxOf(3.dp.toPx(), floor * m.paise / top), floor, 5.dp.toPx(), if (me) c.accent else c.ink.copy(alpha = 0.75f), if (me) c.barRing else null, k)
                else payBar(x, w, 2.dp.toPx(), floor, 1.dp.toPx(), if (me) c.accent else c.ink.copy(alpha = 0.15f), if (me) c.barRing else null, k)
                val t = measurer.measure(MONTH_ABBR[m.month.substring(5, 7).toInt() - 1], label); drawText(t, topLeft = Offset(x + w / 2 - t.size.width / 2f, 71.dp.toPx() - t.firstBaseline))
            }
        }
    }
}

@Composable private fun DetailLine(what: String, value: String, bank: String? = null, onClick: (() -> Unit)? = null) {
    val c = Look.colors
    Row(Modifier.fillMaxWidth().heightIn(min = 52.dp).lineBottom(c.line).then(if (onClick != null) Modifier.pressable(0.985f, label = "Change $what", onClick = onClick).testTag("pay-event") else Modifier), verticalAlignment = Alignment.CenterVertically) {
        Text(what, color = c.ink2, style = Look.text(14f)); Spacer(Modifier.width(16.dp))
        // The bank's own mark in front of the account, as the slip on the Jan 1 page has it.
        Row(Modifier.weight(1f), Arrangement.End, Alignment.CenterVertically) {
            if (!bank.isNullOrBlank()) { BankDot(bank, 24.dp); Spacer(Modifier.width(9.dp)) }
            Text(value, color = c.ink, style = Look.text(15f, FontWeight.SemiBold), textAlign = TextAlign.End, modifier = Modifier.weight(1f, fill = false))
            if (onClick != null) { Spacer(Modifier.width(8.dp)); LineIcon(LineIcons.RIGHT, c.ink3, size = 16.dp) }
        }
    }
}

@Composable private fun PageAction(icon: String, title: String, detail: String?, danger: Boolean = false, onClick: () -> Unit) {
    val c = Look.colors; val ink = if (danger) c.warn else c.ink
    Row(Modifier.fillMaxWidth().heightIn(min = 64.dp).then(if (danger) Modifier else Modifier.lineBottom(c.line)).pressable(1f, onClick = onClick).padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(40.dp).background(if (danger) c.warn.copy(alpha = 0.12f) else c.chip, RoundedCornerShape(12.dp)), contentAlignment = Alignment.Center) { LineIcon(icon, ink, size = 20.dp) }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) { Text(title, color = ink, style = Look.text(15f, FontWeight.SemiBold)); if (detail != null) Text(detail, color = c.ink2, style = Look.text(13f), modifier = Modifier.padding(top = 2.dp)) }
        if (!danger) { Spacer(Modifier.width(12.dp)); LineIcon(LineIcons.RIGHT, c.ink3, size = 16.dp) }
    }
}

/** Up to four payments this one could be tied to. */
@Composable private fun Choices(list: List<Row>, today: String, none: String, onPick: (Row) -> Unit) {
    val c = Look.colors
    if (list.isEmpty()) { Text(none, color = c.ink2, style = Look.text(13f), modifier = Modifier.padding(start = 52.dp, top = 8.dp, bottom = 12.dp)); return }
    Column(Modifier.fillMaxWidth().riseIn(0, time = 260).padding(start = 52.dp, bottom = 8.dp)) {
        list.take(4).forEach { r -> val i = remember(r) { payItems(listOf(r), PayFacts(setOf(r.id))).first() }; val name = payName(i)
            Row(Modifier.fillMaxWidth().heightIn(min = 60.dp).dashedBottom(c.line).pressable(0.985f) { onPick(r) }, verticalAlignment = Alignment.CenterVertically) {
                PayTile(i, name, 40.dp, 12.dp, 15f, 16.dp); Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(name, color = c.ink, style = Look.text(15f, FontWeight.SemiBold, line = 1.3.em), maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(listOf(payDayName(r.date, today), TxnTime.label(r)).filter { it.isNotEmpty() }.joinToString(", "), color = c.ink2, style = Look.text(13f), maxLines = 1, modifier = Modifier.padding(top = 4.dp))
                }
                Spacer(Modifier.width(12.dp))
                Text(paid(r.paise, i.type == PayType.IN), color = if (i.type == PayType.IN) c.moneyIn else c.ink, style = Look.text(15f, FontWeight.SemiBold, even = true), maxLines = 1, softWrap = false)
            }
        }
    }
}
