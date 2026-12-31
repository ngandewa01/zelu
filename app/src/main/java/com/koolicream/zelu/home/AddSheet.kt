package com.koolicream.zelu

import androidx.activity.compose.BackHandler
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import androidx.compose.foundation.layout.widthIn

// Add a payment, as in the mock: it grows as a circle out of the +, with Spent, Received and Transfer, who paid, what for, a
// note, and a keypad that also adds sums.

private const val KEYS = "123<456+789−o0.s"          // o is 00, s is Save

/** What a payment typed by hand is kept under: cash, or the account of that kind used most, or none when there isn't one. */
internal fun accountFor(paidBy: String, rows: List<Row>, balances: Set<String>, cash: String): String = when (paidBy) {
    "Cash" -> cash
    else -> {
        val card = paidBy == "Card"
        fun fits(k: String) = k.isNotBlank() && k != cash && !k.equals("cash", true) && k != "manual" && AccountBook.guessType(k) == if (card) "card" else "savings"
        rows.asSequence().filter { it.kind == Kind.EXPENSE && fits(it.account) }.groupingBy { it.account }.eachCount().maxByOrNull { it.value }?.key
            ?: balances.filter { fits(it) }.minOrNull() ?: "manual"
    }
}

/** One key of the mock's keypad on [v]; "00" only after a digit. */
internal fun addKey(v: String, k: Char): String = when (k) {
    'o' -> if (v.isEmpty() || v.last() in AmountCalc.OPS || v.last() == '.') v else AmountCalc.key(AmountCalc.key(v, '0'), '0')
    else -> AmountCalc.key(v, k)
}

/** What was filled in on the Add sheet, for the longer form to go on with. */
internal class AddDraft(val isIn: Boolean, val amount: String, val account: String?, val category: String, val note: String)

/** A sum as you would type it: "250", or "99.50" with paise. */
internal fun typedSum(v: Double): String = if (v <= 0) "" else if (v % 1.0 == 0.0) v.toLong().toString() else String.format(java.util.Locale.US, "%.2f", v)

@Composable internal fun AddSheet(s: AppState) {
    val c = Look.colors; val ctx = LocalContext.current; val scope = rememberCoroutineScope(); val density = LocalDensity.current; val focus = LocalFocusManager.current
    val cash = stringResource(R.string.cash_label); val still = rememberReduceMotion()
    var type by remember { mutableIntStateOf(0) }                    // 0 Spent, 1 Received, 2 Transfer
    var sum by remember { mutableStateOf("") }
    var by by remember { mutableStateOf("Cash") }
    var cat by remember { mutableStateOf("Food") }
    var to by remember { mutableStateOf<String?>(null) }
    var note by remember { mutableStateOf("") }
    var discard by remember { mutableStateOf(false) }
    var saved by remember { mutableStateOf(false) }
    val open = remember { Animatable(0f) }; val shake = remember { Animatable(0f) }
    var drag by remember { mutableFloatStateOf(0f) }
    val total = AmountCalc.eval(sum).coerceAtLeast(0.0)

    LaunchedEffect(Unit) { open.animateTo(1f, tween(if (still) 200 else 460, easing = Look.easeOut)) }
    fun close(then: () -> Unit = {}) { s.addLeaving = true; scope.launch { focus.clearFocus(); open.animateTo(0f, tween(if (still) 200 else 300)); s.addNew = false; then() } }
    DisposableEffect(Unit) { s.addLeaving = false; onDispose { s.addLeaving = false } }
    fun ask() { if (total > 0 && !saved) discard = true else close() }
    fun wrong() { scope.launch { for (x in listOf(-6f, 6f, -3f, 0f)) shake.animateTo(x, tween(75)) } }
    fun save() {
        if (saved) return
        if (total <= 0) { wrong(); return }
        saved = true
        val account = accountFor(by, s.rows, s.balances.keys, cash); val said = note.trim(); val day = Dates.today()
        val (dir, kind, category) = when (type) {
            1 -> Triple(Dir.CREDIT, Kind.INCOME, cat); 2 -> Triple(Dir.DEBIT, Kind.TRANSFER, "Transfer")
            else -> Triple(Dir.DEBIT, if (cat == "Investment") Kind.INVEST else Kind.EXPENSE, cat)
        }
        val name = when { type == 2 -> to?.let(::accountSaid) ?: said.ifBlank { null }; said.isNotBlank() -> said; type == 1 -> "Money received"; else -> null }
        val row = Row("cash-" + java.util.UUID.randomUUID().toString().take(12), day, paiseOf(total), dir, name, null,
            said.ifBlank { ctx.getString(R.string.added_by_you_note) }, "manual", account, kind, category, System.currentTimeMillis())
        scope.launch {
            withContext(Dispatchers.IO) { Storage.addManualTxn(s.context, row, null) }
            s.loadAll()
            delay(220)                                          // the tick draws first
            close {
                s.justAdded = row.id
                if (type != 2) { s.view = Tab.LEDGER; if (!s.homePeriod.isNow) s.showOnHome(HomePeriod()) }
                val sumText = moneyExact(total)
                s.message = LookMessage(when (type) {
                    2 -> "Transfer of $sumText noted. It isn’t counted as spending"
                    1 -> "Added $sumText money in"
                    else -> "Added $sumText " + said.ifBlank { catName(cat) }.lowercase() + ", " + (if (by == "Cash") "cash" else by)
                }) { s.forget(row.id) }
            }
        }
    }
    BackHandler(!discard) { ask() }
    RoomForKeyboard()
    // Android 14 and older paint the strips behind the clock and under the page themselves: they follow the sheet.
    val covered by remember { derivedStateOf { open.value > 0.35f } }
    val dim = SheetScrim.compositeOver(ZColor.Paper); val sheet = c.sheet
    DisposableEffect(covered, dim, sheet) { ThemeChange.sheetStrips = if (covered) dim to sheet else null; onDispose { ThemeChange.sheetStrips = null } }

    val side = sideways()
    BoxWithConstraints(Modifier.fillMaxSize().semantics { paneTitle = "Add a payment" }) {
        val navBar = WindowInsets.navigationBars.getBottom(density)
        // From the handle to the foot of Save the sheet takes 688 with room to spare. On a shorter screen the keys, and then the gaps,
        // give way, so Save is there at once without scrolling.
        val short = with(density) { 688f + 110f * (fontScale - 1f).coerceAtLeast(0f) - (maxHeight - (navBar + WindowInsets.statusBars.getTop(density)).toDp()).value }.coerceAtLeast(0f)
        // Sideways the choices stand on the left and the keys on the right, so both are there at once.
        val key = if (side) ((maxHeight.value - 152f) / KEYS.chunked(4).size).coerceIn(40f, 56f).dp else (56f - short / 4).coerceIn(44f, 56f).dp; val gap = if (short > 48f) 8.dp else 16.dp
        val plus = with(density) { if (side) Offset(maxWidth.toPx() - 42.dp.toPx(), maxHeight.toPx() / 2) else Offset(maxWidth.toPx() / 2, maxHeight.toPx() - navBar - 48.dp.toPx()) }       // the middle of the +
        Box(Modifier.fillMaxSize().graphicsLayer { alpha = open.value }.background(SheetScrim).pointerInput(Unit) { awaitPointerEventScope { while (true) { val e = awaitPointerEvent(); if (e.changes.any { it.pressed && !it.previousPressed }) ask() } } }
            .clearAndSetSemantics { })
        Box(Modifier.fillMaxSize().drawWithContent {
            if (still) drawContent()
            else {
                val far = kotlin.math.hypot(maxOf(plus.x, size.width - plus.x), plus.y)
                clipPath(Path().apply { addOval(Rect(plus, far * open.value)) }) { this@drawWithContent.drawContent() }
            }
        }.graphicsLayer { if (still) alpha = open.value; translationY = drag.coerceAtLeast(0f) }.statusBarsPadding(), contentAlignment = Alignment.BottomCenter) {
            val pull = rememberDraggableState { drag += it }
            Column(Modifier.widthIn(max = if (side) 840.dp else 640.dp).fillMaxWidth().clip(RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)).background(c.sheet).pointerInput(Unit) { awaitPointerEventScope { while (true) awaitPointerEvent() } }
                .imePadding().verticalScroll(rememberScrollState()).navigationBarsPadding().padding(start = 16.dp, end = 16.dp, bottom = 24.dp)) {
                Box(Modifier.fillMaxWidth().height(24.dp).draggable(pull, Orientation.Vertical, onDragStopped = { v ->
                    if (drag > 160 * density.density || v > 1200) { if (total > 0) { drag = 0f; discard = true } else close() }
                    else { val back = Animatable(drag); back.animateTo(0f, tween(300, easing = Look.easeDrawer)) { drag = value } }
                }), contentAlignment = Alignment.Center) { Box(Modifier.size(40.dp, 4.dp).background(c.line, CircleShape)) }
                val form: @Composable () -> Unit = {
                    Row(Modifier.fillMaxWidth().padding(bottom = gap), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
                        Segments(listOf("Spent", "Received", "Transfer"), type, Modifier.weight(1f)) { if (it != type) { type = it; cat = if (it == 1) "Income" else "Food" } }
                        RoundButton(LineIcons.CLOSE, "Close", fill = c.key) { ask() }
                    }
                    Column(Modifier.fillMaxWidth().padding(vertical = gap - 8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                        Box(Modifier.height(20.dp), contentAlignment = Alignment.Center) {
                            if (sum.any { it in AmountCalc.OPS }) Text(sum.replace(Regex("[+−]"), " $0 ") + " =", color = c.ink2, style = Look.text(15f, even = true), maxLines = 1)
                        }
                        val shown = moneyExact(total)
                        Text(shown, color = c.ink, style = Look.text(if (shown.length > 9) 40f else 56f, FontWeight.SemiBold, Look.fonts.figure, line = 1.1.em, spacing = (-0.02).em), maxLines = 1, softWrap = false,
                            modifier = Modifier.offset(shake.value.dp).testTag("add-amount").semantics { liveRegion = LiveRegionMode.Polite })
                    }
                    Label("Paid by")
                    Chips(!side) { for ((k, i) in listOf("UPI" to LineIcons.UPI, "Cash" to LineIcons.CASH, "Card" to LineIcons.CARD)) LookChip(k, by == k, i) { by = k } }
                    if (type == 2) {
                        val accounts = remember(s.rows, s.balances) { (listOf(cash) + s.rows.map { it.account } + s.balances.keys).filter { it.isNotBlank() && it != "manual" }.distinct() }
                        Label("Moved to")
                        Chips(!side) { accounts.forEach { a -> LookChip(accountSaid(a).ifBlank { a }, to == a, if (a == cash) LineIcons.CASH else LineIcons.BANK) { to = if (to == a) null else a } } }
                    } else {
                        Label("What for")
                        val cats = remember(type) { if (type == 1) (listOf("Income") + IncomeCats.all).distinct()
                            else (spendCategories() + CustomCats.names).distinct() }
                        Chips(!side) { cats.forEach { k -> LookChip(catName(k), cat == k, LineIcons.ofCategory(k)) { cat = k } } }
                    }
                    NoteField(note, gap, onDone = { focus.clearFocus() }) { note = it.take(80) }
                }
                val keys: @Composable () -> Unit = {
                    KEYS.chunked(4).forEachIndexed { i, line ->
                        if (i > 0) Spacer(Modifier.height(8.dp))
                        Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(8.dp)) { line.forEach { k -> Key(k, saved, Modifier.weight(1f).height(key)) { if (k == 's') save() else sum = addKey(sum, k) } } }
                    }
                    // What the mock's sheet has no room for stays one tap away.
                    if (type != 2) Box(Modifier.fillMaxWidth().padding(top = 8.dp).heightIn(min = 48.dp).pressable { s.addDraft = AddDraft(type == 1, typedSum(total), accountFor(by, s.rows, s.balances.keys, cash).takeIf { it != "manual" }, cat, note.trim()); close { s.addFull = true } }, contentAlignment = Alignment.Center) {
                        Text("Another day or account, or split it", color = c.ink2, style = Look.text(14f, FontWeight.Medium), textAlign = TextAlign.Center)
                    }
                }
                if (side) Row(Modifier.fillMaxWidth().padding(end = 8.dp), Arrangement.spacedBy(24.dp)) { Column(Modifier.weight(1f)) { form() }; Column(Modifier.weight(1f)) { keys() } }
                else { form(); keys() }
            }
        }
    }
    if (discard) ConfirmSheet("Discard this payment?", moneyExact(total) + " hasn’t been saved yet.", keep = "Keep editing", go = "Discard", over = true, onGo = { discard = false; close() }) { discard = false }
}

@Composable private fun Label(text: String) = Text(text, color = Look.colors.ink3, style = Look.text(13f, FontWeight.Medium), modifier = Modifier.padding(vertical = 8.dp).semantics { heading() })

/** A row of chips that scrolls sideways, to the edges of the sheet when nothing stands beside it ([edges]). */
@Composable private fun Chips(edges: Boolean, content: @Composable () -> Unit) {
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val over = if (edges) 16.dp else 0.dp; val wide = maxWidth + over * 2
        Row(Modifier.wrapWide(wide).horizontalScroll(rememberScrollState()).padding(start = over, end = over, top = 2.dp, bottom = 6.dp), Arrangement.spacedBy(8.dp)) { content() }
    }
}

/** Wider than its place by the sheet's margins, and still centred on it. */
private fun Modifier.wrapWide(w: Dp) = layout { m, k ->
    val px = w.roundToPx(); val p = m.measure(k.copy(minWidth = px, maxWidth = px))
    layout(k.maxWidth, p.height) { p.place((k.maxWidth - px) / 2, 0) }
}

/** Two to four choices in one track, with the ink spot gliding to the chosen one. */
@Composable internal fun Segments(names: List<String>, at: Int, modifier: Modifier = Modifier, onPick: (Int) -> Unit) {
    val c = Look.colors
    BoxWithConstraints(modifier.height(48.dp).background(c.chip, CircleShape).padding(4.dp)) {
        val one = maxWidth / names.size
        // With large letters on a narrow phone the words are drawn smaller rather than into each other.
        val measurer = rememberTextMeasurer(); val style = Look.text(14f, FontWeight.SemiBold); val density = LocalDensity.current
        val size = remember(names, one, style, density) { val room = with(density) { (one - 8.dp).toPx() }; names.minOf { fitSize(measurer, it, style, 14f, room) } }
        val x by animateFloatAsState(at.toFloat(), tween(300, easing = Look.easeOut), label = "segment")
        Box(Modifier.offset(one * x).width(one).fillMaxHeight().background(c.ink, RoundedCornerShape(20.dp)))
        Row(Modifier.fillMaxSize()) {
            names.forEachIndexed { i, n ->
                val ink by animateColorAsState(if (i == at) c.page else c.ink2, tween(250), label = "word")
                Box(Modifier.weight(1f).fillMaxHeight().pressable(1f, role = Role.Tab) { onPick(i) }.semantics { selected = i == at }, contentAlignment = Alignment.Center) {
                    Text(n, color = ink, style = style.copy(fontSize = size.sp), maxLines = 1, softWrap = false)
                }
            }
        }
    }
}

@Composable private fun NoteField(value: String, below: Dp, onDone: () -> Unit, onChange: (String) -> Unit) {
    val c = Look.colors; val src = remember { MutableInteractionSource() }; val focused by src.collectIsFocusedAsState()
    BasicTextField(value, onChange, singleLine = true, interactionSource = src, textStyle = Look.text(16f).copy(color = c.ink), cursorBrush = SolidColor(c.ink),
        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences, imeAction = ImeAction.Done), keyboardActions = KeyboardActions(onDone = { onDone() }),
        modifier = Modifier.fillMaxWidth().padding(top = 4.dp, bottom = below).testTag("add-note").semantics { contentDescription = "Note" }, decorationBox = { field ->
            Box(Modifier.fillMaxWidth().height(48.dp).background(c.key, RoundedCornerShape(12.dp)).border(1.5.dp, if (focused) c.ink else c.line, RoundedCornerShape(12.dp)).padding(horizontal = 17.5.dp), contentAlignment = Alignment.CenterStart) {
                if (value.isEmpty()) Text("Note, like sabzi from the market", color = c.ink3, style = Look.text(16f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                field()
            }
        })
}

@Composable private fun Key(k: Char, saved: Boolean, modifier: Modifier, onPress: () -> Unit) {
    val c = Look.colors
    val fill = when (k) { 's' -> c.accent; '<', '+', '−' -> c.chip; else -> c.key }
    Box(modifier.pressable(0.95f, onClick = onPress).semantics { contentDescription = when (k) { '<' -> "Delete last digit"; '+' -> "Plus"; '−' -> "Minus"; 's' -> "Save payment"; 'o' -> "00"; else -> "$k" } }
        .background(fill, RoundedCornerShape(16.dp)), contentAlignment = Alignment.Center) {
        when {
            k == '<' -> LineIcon(LineIcons.BACKSPACE, c.ink)
            k == 's' && saved -> LineIcon(LineIcons.CHECK, c.onAccent, size = 26.dp, stroke = 2.6f)
            else -> Text(if (k == 's') "Save" else if (k == 'o') "00" else "$k", color = if (k == 's') c.onAccent else c.ink,
                style = when (k) { 's' -> Look.text(17f, FontWeight.SemiBold); '+', '−' -> Look.text(26f, FontWeight.Medium); else -> Look.text(23f, FontWeight.Medium) }, modifier = Modifier.clearAndSetSemantics { })
        }
    }
}
