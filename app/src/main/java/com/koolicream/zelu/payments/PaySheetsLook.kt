@file:OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)

package com.koolicream.zelu

import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.draw.scale
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathMeasure
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import kotlinx.coroutines.delay
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.fillMaxHeight

// The sheets of Payments and the payment page: filter, naming, rename, category and split.

/** Order, account and people. Nothing changes until "Show N payments". */
/** Everything Payments can be filtered by, opened from its one line (approved page, 9 and 10). [onName]: "To name" opens the naming sheet. */
@Composable internal fun PayFilters(items: List<PayItem>, start: PayPick, accounts: PayAccounts, people: Set<String>, onName: () -> Unit, onApply: (PayPick) -> Unit, onPeople: () -> Unit, onDismiss: () -> Unit) {
    val c = Look.colors
    var d by remember { mutableStateOf(start) }
    val n = remember(items, d) { payTotals(payPicked(items, d, people) { id -> Notes.byId[id] }).count }
    val used = remember(items, start) { (items.flatMap { listOfNotNull(it.row.account, it.otherSide?.account) } + start.accounts).filter { it.isNotBlank() }.groupingBy { it }.eachCount().entries.sortedByDescending { it.value }.map { it.key } }
    val chips = remember(items) { payChips(items) }.let { l -> if (start.chip != null && start.chip !in l) listOf(start.chip) + l else l }
    val toName = remember(items) { items.count { it.unnamed } }
    LookSheet("Filter", onDismiss = onDismiss) {
        val away = LocalSheetAway.current
        PayLabel("Show")
        FlowRow(Modifier.padding(bottom = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            SheetChip("All payments", d.chip == null) { d = d.copy(chip = null) }
            chips.forEach { k -> SheetChip(if (k == MONEY_IN) k else catName(k), d.chip == k, if (k == MONEY_IN) LineIcons.MONEY_IN else LineIcons.ofCategory(k)) { d = d.copy(chip = if (d.chip == k) null else k) } }
            if (toName > 0) SheetChip("To name, $toName", false, LineIcons.PENCIL) { away { onName() } }
            // Who owes you and whom you owe: opens the People page.
            SheetChip("People", false, LineIcons.PEOPLE, tag = "pay-people") { away { onPeople() } }
        }
        PayLabel("Order")
        PaySeg(listOf("Newest first", "Largest first"), if (d.largestFirst) 1 else 0, Modifier.padding(bottom = 16.dp)) { d = d.copy(largestFirst = it == 1) }
        if (used.isNotEmpty()) {
            PayLabel("Paid from")
            FlowRow(Modifier.padding(bottom = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                used.forEach { a -> SheetChip(accounts.short(a), a in d.accounts) { d = d.copy(accounts = if (a in d.accounts) d.accounts - a else d.accounts + a) } }
            }
        }
        Row(Modifier.fillMaxWidth().padding(bottom = 8.dp).heightIn(min = 64.dp).toggleable(d.peopleOnly, role = Role.Switch) { d = d.copy(peopleOnly = it) }.padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(40.dp).background(c.chip, RoundedCornerShape(12.dp)), contentAlignment = Alignment.Center) { LineIcon(LineIcons.PEOPLE, c.ink, size = 20.dp) }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text("Only people", color = c.ink, style = Look.text(15f, FontWeight.SemiBold))
                Text("Money sent to or got from a person", color = c.ink2, style = Look.text(13f), modifier = Modifier.padding(top = 2.dp))
            }
            Spacer(Modifier.width(12.dp))
            LookSwitch(d.peopleOnly)
        }
        val any = d.chip != null || d.largestFirst || d.peopleOnly || d.accounts.isNotEmpty()
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            PayButton("Clear all", PayButtonLook.TEXT, enabled = any) { d = d.copy(chip = null, unnamedOnly = false, largestFirst = false, peopleOnly = false, accounts = emptySet()) }
            PayButton("Show " + plural(n, "payment", "payments"), PayButtonLook.INK, Modifier.weight(1f).height(48.dp).testTag("pay-show")) { away { onApply(d) } }
        }
    }
}

@Composable private fun SheetChip(text: String, on: Boolean, icon: String? = null, tag: String? = null, onClick: () -> Unit) {
    val c = Look.colors; val ink = if (on) c.page else c.ink
    Row(Modifier.height(44.dp).pressable(0.96f, onClick = onClick).then(if (tag != null) Modifier.testTag(tag) else Modifier).semantics { selected = on }.background(if (on) c.ink else c.key, RoundedCornerShape(22.dp)).padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
        if (icon != null) { LineIcon(icon, ink, size = 16.dp); Spacer(Modifier.width(8.dp)) }
        Text(text, color = ink, style = Look.text(14f, FontWeight.SemiBold), maxLines = 1, softWrap = false)
    }
}

// ---- naming ----

/** Names the payments nothing could sort, one by one. A choice also names the others to the same place, so those are passed over. */
@Composable internal fun NamingSheet(s: AppState, ids: List<String>, onDismiss: () -> Unit) {
    val c = Look.colors; val still = noMotion(); val today = Dates.today()
    val all = rememberPayItems(s)
    val list = remember(ids) { all.filter { it.id in ids }.let { l -> ids.mapNotNull { id -> l.firstOrNull { it.id == id } } } }
    // Each answer can be taken back: how everything stood before the last one, and before the first.
    var last by remember(ids) { mutableStateOf<Named?>(null) }; var before by remember(ids) { mutableStateOf<Map<String, String?>?>(null) }
    val named = remember(ids) { mutableStateListOf<String>() }; val skipped = remember(ids) { mutableStateListOf<String>() }
    fun left() = list.filter { i -> i.id !in named }
    /** The next one not looked at yet. When the rest were skipped the sheet ends by itself, without saying all are named. */
    fun next() = left().firstOrNull { it.id !in skipped }.also { n ->
        if (n == null && skipped.isNotEmpty() && left().isNotEmpty()) { val rest = left().size
            if (named.isNotEmpty()) s.message = LookMessage(named.size.toString() + " named, $rest left without a name", before?.let { b -> { s.putBack(b) } })
            onDismiss() }
    }
    var now by remember(ids) { mutableStateOf(list.firstOrNull()) }
    var picked by remember(ids) { mutableStateOf<String?>(null) }; var more by remember(ids) { mutableStateOf(false) }
    val fly = remember { Animatable(0f) }; val first = remember(ids) { list.firstOrNull()?.id }
    // Each card after the first comes in as it takes its place. It has its own effect: the one below ends as soon as nothing is picked.
    val enter = remember(now?.id) { Animatable(if (still || now?.id == first) 1f else 0f) }
    LaunchedEffect(enter) { enter.animateTo(1f, tween(300, easing = Look.easeOut)) }
    LaunchedEffect(picked) {
        val cat = picked ?: return@LaunchedEffect; val i = now ?: return@LaunchedEffect
        val was = withContext(Dispatchers.IO) { Storage.snapshot(s.context) }; if (before == null) before = was
        s.payCategory(i, cat, quiet = true)
        if (!still) { delay(320); fly.animateTo(1f, tween(320, easing = payEaseIn)); delay(40) }
        val name = i.row.counterparty?.trim()?.lowercase()
        val done = list.filter { it.id !in named && (it.id == i.id || (!name.isNullOrEmpty() && it.row.counterparty?.trim()?.lowercase() == name)) }.map { it.id }
        named += done; last = Named(i, answerWord(cat), done, was)
        fly.snapTo(0f); next().let { if (it != null || left().isEmpty()) now = it }; picked = null
    }
    val i = now
    val sub = if (i == null) "All done" else (list.indexOf(i) + 1).toString() + " of " + list.size + ", " + paidTotal(left().sumOf { it.paise }) + " left to name"
    LookSheet("What were these?", sub, onDismiss = onDismiss) {
        Row(Modifier.fillMaxWidth().padding(bottom = 16.dp), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            list.forEach { x -> val k by animateFloatAsState(if (x.id in named) 1f else 0f, tween(300, easing = Look.easeOut), label = "pip")
                Box(Modifier.weight(1f).height(4.dp).clip(CircleShape).background(c.line)) { Box(Modifier.fillMaxWidth(k).height(4.dp).background(c.ink)) } }
        }
        val away = LocalSheetAway.current
        fun undo() { val l = last ?: return; if (picked != null) return; last = null; s.putBack(l.was); named.removeAll(l.ids); now = l.item; if (named.isEmpty()) before = null }
        if (i == null) { AllNamed(list.size, { away(onDismiss) }, { undo() }); return@LookSheet }
        Box(Modifier.fillMaxWidth().padding(bottom = 16.dp).testTag("naming-card")) {
            Column(Modifier.fillMaxWidth().heightIn(min = 184.dp).graphicsLayer {
                translationX = size.width * 1.1f * fly.value; rotationZ = 8f * fly.value; alpha = (1f - fly.value) * enter.value; translationY = (1f - enter.value) * 8.dp.toPx(); val k = 0.98f + 0.02f * enter.value; scaleX = k; scaleY = k
            }.background(c.key, RoundedCornerShape(24.dp)).padding(16.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(40.dp).background(c.chip, RoundedCornerShape(12.dp)), contentAlignment = Alignment.Center) { Text("?", color = c.ink, style = Look.text(15f, FontWeight.SemiBold, Look.fonts.figure)) }
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text(payName(i), color = c.ink, style = Look.text(18f, FontWeight.SemiBold))
                        Text(listOf(homeDay(i.date) + (if (i.date.take(4) != today.take(4)) " " + i.date.take(4) else ""), TxnTime.label(i.row), payMethod(i.row)).filter { it.isNotEmpty() }.joinToString(", "), color = c.ink2, style = Look.text(13f))
                    }
                    PayButton("Skip", PayButtonLook.TEXT, enabled = picked == null) { if (picked == null) { skipped += i.id; next()?.let { now = it } } }
                }
                Text(paid(i.paise), color = c.ink, style = Look.text(40f, FontWeight.SemiBold, Look.fonts.figure, spacing = (-0.02f).em), maxLines = 1, modifier = Modifier.padding(top = 8.dp))
                Spacer(Modifier.weight(1f))
                val words = if (i.row.source == "manual") "Added by you" else i.row.raw.trim()
                if (words.isNotEmpty()) Text(if (Privacy.hideBalance) withoutAmounts(words) else words, color = c.ink2, style = smsStyle(12f, 1.5f), maxLines = 6, overflow = TextOverflow.Ellipsis, modifier = Modifier.fillMaxWidth().dashedTop(c.line).padding(top = 8.dp))
            }
            picked?.let { Stamp(answerWord(it).uppercase().let { w -> if (w.length > 13) "SORTED" else w }, Modifier.align(Alignment.Center).offset(x = 40.dp, y = (-10).dp).graphicsLayer { alpha = 1f - fly.value }) }
        }
        NamingGrid(picked, onMore = { if (picked == null) more = true }) { if (picked == null) picked = it }
        last?.let { l -> Row(Modifier.fillMaxWidth().padding(top = 8.dp).heightIn(min = 48.dp).semantics { liveRegion = LiveRegionMode.Polite }, verticalAlignment = Alignment.CenterVertically) {
            Text(payName(l.item) + " filed as " + l.label, color = c.ink2, style = Look.text(14f), maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
            PayButton("Undo", PayButtonLook.TEXT, enabled = picked == null) { undo() }
        } }
    }
    if (more && i != null) CategorySheet(i, onPick = { if (picked == null) picked = it }) { more = false }
}

/** An answer's word, as its button says it. */
private fun answerWord(cat: String) = NAMING.firstOrNull { it.second == cat }?.first ?: catName(cat)

/** The last answer given in the naming sheet: the payments it filed, and how everything stood before it. */
private class Named(val item: PayItem, val label: String, val ids: List<String>, val was: Map<String, String?>)

@Composable private fun AllNamed(n: Int, onDone: () -> Unit, onUndo: () -> Unit) {
    val c = Look.colors; val still = noMotion()
    val pen = remember { Animatable(if (still) 1f else 0f) }
    LaunchedEffect(Unit) { if (!still) pen.animateTo(1f, tween(500, 150, Look.easeOut)) }
    val tick = remember { PathMeasure().apply { setPath(LineIcons.path(LineIcons.CHECK), false) } }
    Column(Modifier.fillMaxWidth().heightIn(min = 280.dp).riseIn(0), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterVertically)) {
        Box(Modifier.padding(bottom = 8.dp).size(72.dp).background(c.accent, CircleShape), contentAlignment = Alignment.Center) {
            Canvas(Modifier.size(36.dp)) { scale(size.width / 24f, Offset.Zero) { drawPath(Path().also { tick.getSegment(0f, tick.length * pen.value, it, true) }, c.onAccent, style = Stroke(2.6f, cap = StrokeCap.Round, join = StrokeJoin.Round)) } }
        }
        Text(if (n == 1) "1 named" else "All $n named", color = c.ink, style = Look.text(22f, FontWeight.SemiBold, Look.fonts.title))
        Text("Zelu will name these shops by itself next time.", color = c.ink2, style = Look.text(14f), textAlign = TextAlign.Center)
        WideButton("Back to Home", solid = true, Modifier.padding(top = 8.dp), onClick = onDone)
        WideButton("Undo the last one", solid = false, onClick = onUndo)
    }
}

// ---- rename ----

@Composable internal fun RenameSheet(shown: String, same: Int, sub: String? = null, hint: String = "", onSave: (String, Boolean) -> Unit, onDismiss: () -> Unit) {
    val c = Look.colors; val name = shown
    var v by remember { mutableStateOf(TextFieldValue(name, TextRange(0, name.length))) }
    var everywhere by remember { mutableStateOf(same > 1) }; var wrong by remember { mutableStateOf(false) }
    val here = remember { FocusRequester() }
    LaunchedEffect(Unit) { delay(160); runCatching { here.requestFocus() } }
    fun save() { val t = v.text.trim().replace(Regex("\\s+"), " "); if (t.isEmpty()) wrong = true else { onSave(t, everywhere && same > 1); onDismiss() } }
    LookSheet("Rename", sub, onDismiss = onDismiss) {
        InkField(v, { if (it.text.length <= 40) { v = it; wrong = false } }, hint, c.key, Modifier.focusRequester(here).testTag("rename"), size = 17f, onDone = { save() })
        Spacer(Modifier.height(16.dp))
        if (same > 1) Column(Modifier.fillMaxWidth().padding(bottom = 12.dp).lineTop(c.line)) {
            PickLine("All $same payments to $name", everywhere) { everywhere = true }
            PickLine("Only this payment", !everywhere) { everywhere = false }
        }
        Text(if (wrong) "Type a name." else "", color = c.warn, style = Look.text(13f), modifier = Modifier.padding(bottom = 8.dp).heightIn(min = 20.dp).semantics { liveRegion = LiveRegionMode.Polite })
        WideButton("Save name", solid = true) { save() }
    }
}

@Composable private fun PickLine(text: String, on: Boolean, onClick: () -> Unit) {
    val c = Look.colors; val k by animateFloatAsState(if (on) 1f else 0f, tween(200, easing = Look.easeOut), label = "pick")
    Row(Modifier.fillMaxWidth().heightIn(min = 56.dp).lineBottom(c.line).pressable(1f, role = Role.RadioButton, onClick = onClick).semantics { selected = on }, verticalAlignment = Alignment.CenterVertically) {
        Text(text, color = c.ink, style = Look.text(16f, if (on) FontWeight.SemiBold else FontWeight.Medium), modifier = Modifier.weight(1f))
        Spacer(Modifier.width(12.dp))
        Box(Modifier.size(24.dp).scale(0.6f + 0.4f * k).graphicsLayer { alpha = k }, contentAlignment = Alignment.Center) { LineIcon(LineIcons.CHECK, c.ink, size = 20.dp, stroke = 2.4f) }
    }
}

/** The mock's plain text field: 48 high, a thin outline that turns to ink while typing. */
@Composable internal fun InkField(v: TextFieldValue, onChange: (TextFieldValue) -> Unit, hint: String, fill: androidx.compose.ui.graphics.Color, modifier: Modifier = Modifier, size: Float = 16f, onDone: () -> Unit) {
    val c = Look.colors; val src = remember { MutableInteractionSource() }; val on by src.collectIsFocusedAsState()
    Marked { BasicTextField(v, onChange, modifier.fillMaxWidth().semantics { contentDescription = hint.ifEmpty { "Name" } }, singleLine = true, interactionSource = src, textStyle = Look.text(size).copy(color = c.ink), cursorBrush = SolidColor(c.ink),
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done), keyboardActions = KeyboardActions(onDone = { onDone() }), decorationBox = { field ->
            Box(Modifier.fillMaxWidth().height(48.dp).background(fill, RoundedCornerShape(12.dp)).border(fineLine(), if (on) c.ink else c.line, RoundedCornerShape(12.dp)).padding(horizontal = 16.dp), contentAlignment = Alignment.CenterStart) {
                if (v.text.isEmpty()) Text(hint, color = c.ink3, style = Look.text(size), maxLines = 1)
                field()
            }
        }) }
}

// ---- category ----

/** Every category payments can have: the app's own, then yours. Four to a row, the one in use in ink. */
@Composable internal fun CategorySheet(i: PayItem, onPick: (String) -> Unit, onDismiss: () -> Unit) = CategorySheet(i.category, payName(i), onPick, onDismiss)

/** The same grid for one payment or for several picked at once: [now] is the category they share, if any; [sub] says what they are. */
@Composable internal fun CategorySheet(now: String?, sub: String, onPick: (String) -> Unit, onDismiss: () -> Unit) {
    val all = remember(CustomCats.map) { (spendCategories() + "Transfer" + "Card bill" + CustomCats.names + (now ?: "")).filter { it.isNotBlank() && it != "Unknown" }.distinct() }
    // Four to a row, fewer with large letters, so that no name is cut. 76 high, less when all the rows would not fit under the clock.
    val each = LocalConfiguration.current.fontScale.let { if (it > 1.6f) 2 else if (it > 1.2f) 3 else 4 }
    val rows = (all.size + each - 1) / each
    val high = ((LocalConfiguration.current.screenHeightDp - 172 - 8 * (rows - 1)) / rows).coerceIn(58, 76).dp
    LookSheet("Category", sub, onDismiss = onDismiss) {
        val go = sheetGo(onDismiss)
        Column(Modifier.padding(bottom = 8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            all.chunked(each).forEach { line -> Row(Modifier.height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                line.forEach { k -> CategoryButton(catName(k), LineIcons.ofCategory(k), k == now, high, Modifier.weight(1f).fillMaxHeight()) { go { if (k != now) onPick(k) } } }
                repeat(each - line.size) { Spacer(Modifier.weight(1f)) }
            } }
        }
    }
}

// ---- split ----

private class Share(val name: String, val text: String)

/**
 * Splits a payment: with people first (equally in whole rupees, or by the amounts typed; yours is what is left), or into categories
 * (old Zelu's split; the first part takes what the others leave). [i] is the whole payment. [now]: the others' shares as saved;
 * [cats]: the parts as saved when it is split into categories. Saving one kind takes the place of the other.
 */
@Composable internal fun SplitSheet(i: PayItem, now: List<Pair<String, Long>>, people: List<String>, cats: List<Pair<String, Long>>, offer: List<String>, startCats: Boolean,
                                    onSave: (List<Pair<String, Long>>) -> Unit, onRemove: (() -> Unit)?, onSaveCats: (List<Pair<String, Long>>) -> Unit, onRemoveCats: (() -> Unit)?, onDismiss: () -> Unit) {
    var intoCats by remember { mutableStateOf(startCats) }
    LookSheet("Split " + paid(i.paise), payName(i), onDismiss = onDismiss) {
        SplitTabs(intoCats) { intoCats = it }
        if (intoCats) CatSplit(i, cats, offer, now.map { it.first }, onSaveCats, onRemoveCats, onDismiss)
        else PeopleSplit(i, now, people, cats.isNotEmpty(), onSave, onRemove, onDismiss)
    }
}

/** With people or into categories: two words with a line under the one in use. */
@Composable private fun SplitTabs(intoCats: Boolean, onPick: (Boolean) -> Unit) {
    val c = Look.colors
    Row(Modifier.fillMaxWidth().padding(bottom = 16.dp).lineBottom(c.line)) {
        listOf(false to "With people", true to "Into categories").forEach { (k, word) ->
            val on = k == intoCats
            val line by animateFloatAsState(if (on) 1f else 0f, tween(220, easing = Look.easeOut), label = "tab")
            Box(Modifier.weight(1f).height(48.dp).pressable(1f, role = Role.Tab) { onPick(k) }.semantics { selected = on }.testTag(if (k) "split-tab-cats" else "split-tab-people")
                .drawBehind { if (line > 0f) { val h = 2.dp.toPx(); val w = size.width * (0.4f + 0.6f * line); drawRoundRect(c.ink, Offset((size.width - w) / 2, size.height - h), Size(w, h), CornerRadius(h / 2), alpha = line) } },
                contentAlignment = Alignment.Center) {
                Text(word, color = if (on) c.ink else c.ink3, style = Look.text(15f, FontWeight.SemiBold), maxLines = 1, softWrap = false, modifier = Modifier.shrinks())
            }
        }
    }
}

@Composable private fun ColumnScope.PeopleSplit(i: PayItem, now: List<Pair<String, Long>>, people: List<String>, hasCats: Boolean, onSave: (List<Pair<String, Long>>) -> Unit, onRemove: (() -> Unit)?, onDismiss: () -> Unit) {
    val c = Look.colors
    val list = remember { mutableStateListOf<Share>().apply { now.forEach { add(Share(it.first, shareWords(it.second))) } } }
    var byAmount by remember { mutableStateOf(now.isNotEmpty() && equalShares(i.paise, now.size).second != now.map { it.second }) }
    var typing by remember { mutableStateOf(false) }; var other by remember { mutableStateOf(TextFieldValue()) }
    val equal = equalShares(i.paise, list.size)
    val shares = if (byAmount) list.map { paiseOf(it.text.toDoubleOrNull() ?: 0.0) } else equal.second
    val mine = yourShare(i.paise, shares); val bad = mine == null
    fun add(n: String) { if (n.isNotBlank() && list.none { it.name.equals(n.trim(), ignoreCase = true) }) list += Share(n.trim(), "") }
    PaySeg(listOf("Equally", "By amount"), if (byAmount) 1 else 0, Modifier.padding(bottom = 16.dp)) { k ->
        if (k == 1 && !byAmount) list.forEachIndexed { n, x -> list[n] = Share(x.name, shareWords(equal.second[n])) }
        byAmount = k == 1
    }
    Column(Modifier.fillMaxWidth().padding(bottom = 16.dp).background(if (ZTheme.dark) c.key else c.card, RoundedCornerShape(20.dp)).padding(horizontal = 12.dp)) {
        ShareRow("You", true, { Text(paid(mine ?: 0), color = if (bad) c.warn else c.ink, style = Look.text(16f, FontWeight.SemiBold, even = true), maxLines = 1, softWrap = false) }, null)
        list.forEachIndexed { n, x -> key(x.name) {
            ShareRow(x.name, false, {
                if (byAmount) AmountBox(x.text, x.name) { t -> list[n] = Share(x.name, t) }
                else Text(paid(shares[n]), color = c.ink, style = Look.text(16f, FontWeight.SemiBold, even = true), maxLines = 1, softWrap = false)
            }) { list.removeAt(n) }
        } }
    }
    val rest = people.filter { p -> list.none { it.name.equals(p, ignoreCase = true) } }.take(12)
    // While a new name is typed only its field stands here, so the sheet stays clear of the clock with the keyboard up.
    val alone = typing && keyboardOpen()
    PayLabel("Add people")
    if (!alone) FlowRow(Modifier.padding(bottom = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        rest.forEach { p -> SheetChip(p, false, LineIcons.PLUS) { add(p) } }
        SheetChip("New name", typing, LineIcons.PLUS) { typing = !typing }
    }
    if (typing) {
        val here = remember { FocusRequester() }; LaunchedEffect(Unit) { runCatching { here.requestFocus() } }
        InkField(other, { if (it.text.length <= 40) other = it }, "New name", c.key, Modifier.padding(bottom = 16.dp).focusRequester(here).testTag("split-name")) { add(other.text); other = TextFieldValue(); typing = false }
    }
    if (alone) return
    Text(when { bad -> "The shares add up to more than " + paid(i.paise) + "."; list.isEmpty() -> "Add the people you shared this with."
        else -> "Your " + paid(mine!!) + " counts in totals. The other " + paid(shares.sum()) + " is owed to you." + if (hasCats) " This takes the place of the split into categories." else "" },
        color = if (bad) c.warn else c.ink2, style = Look.text(14f), modifier = Modifier.padding(bottom = 12.dp).semantics { liveRegion = LiveRegionMode.Polite })
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
        if (onRemove != null) PayButton("Remove split", PayButtonLook.TEXT, color = c.warn) { onRemove(); onDismiss() }
        PayButton("Save split", PayButtonLook.INK, Modifier.weight(1f).height(48.dp), enabled = !bad && list.isNotEmpty() && shares.any { it > 0 }) { onSave(list.mapIndexed { n, x -> x.name to shares[n] }.filter { it.second > 0 }); onDismiss() }
    }
}

private fun shareWords(p: Long) = if (p % 100 == 0L) (p / 100).toString() else String.format(java.util.Locale.US, "%.2f", p / 100.0)

/** A part of a split into categories: its category and the amount typed. */
private class CatPart(val cat: String, val text: String, val id: Int)

/** Into categories: the first part takes what the others leave, so the parts always add up to the payment. */
@Composable private fun ColumnScope.CatSplit(i: PayItem, cats: List<Pair<String, Long>>, offer: List<String>, withPeople: List<String>, onSave: (List<Pair<String, Long>>) -> Unit, onRemove: (() -> Unit)?, onDismiss: () -> Unit) {
    val c = Look.colors
    var main by remember { mutableStateOf(cats.firstOrNull()?.first ?: i.category.takeIf { it.isNotBlank() && it != "Unknown" } ?: "Other") }
    var made by remember { mutableIntStateOf(cats.size) }
    val parts = remember { mutableStateListOf<CatPart>().apply { cats.drop(1).forEachIndexed { n, (k, p) -> add(CatPart(k, shareWords(p), n)) } } }
    // Which part's category is being picked: -1 the first, -2 a new part, or the place of one of the others.
    var choosing by remember { mutableStateOf<Int?>(null) }; var focusOn by remember { mutableStateOf<Int?>(null) }
    val amounts = parts.map { paiseOf(it.text.toDoubleOrNull() ?: 0.0) }
    val rest = catRest(i.paise, amounts); val bad = rest == null
    val ready = catParts(i.paise, main, parts.map { it.cat }.zip(amounts))
    fun add(k: String) { parts += CatPart(k, "", made++); focusOn = parts.last().id }
    Column(Modifier.fillMaxWidth().padding(bottom = 16.dp).background(if (ZTheme.dark) c.key else c.card, RoundedCornerShape(20.dp)).padding(horizontal = 12.dp).testTag("split-cats")) {
        CatRow(main, first = true, onCategory = { choosing = -1 }, amount = {
            Text(paid(rest ?: 0), color = if (bad) c.warn else c.ink, style = Look.text(16f, FontWeight.SemiBold, even = true), maxLines = 1, softWrap = false, modifier = Modifier.testTag("split-rest")) }, onRemove = null)
        parts.forEachIndexed { n, x -> key(x.id) {
            val here = remember { FocusRequester() }
            LaunchedEffect(focusOn) { if (focusOn == x.id) { kotlinx.coroutines.delay(120); runCatching { here.requestFocus() }; focusOn = null } }
            CatRow(x.cat, first = false, onCategory = { choosing = n }, amount = {
                AmountBox(x.text, catName(x.cat), Modifier.focusRequester(here).testTag("split-part-$n")) { t -> parts[n] = CatPart(x.cat, t, x.id) } }) { parts.removeAt(n) }
        } }
    }
    val pick = choosing
    if (pick != null) {
        val now = when (pick) { -1 -> main; -2 -> null; else -> parts.getOrNull(pick)?.cat }
        PayLabel(if (pick == -2) "Add a category" else "Category for " + (if (pick == -1) "the first part" else "part " + (pick + 2)))
        val all = remember(CustomCats.map) { (spendCategories() + CustomCats.names + listOfNotNull(now)).filter { it.isNotBlank() && it != "Unknown" }.distinct() }
        val each = LocalConfiguration.current.fontScale.let { if (it > 1.6f) 2 else if (it > 1.2f) 3 else 4 }
        Column(Modifier.padding(bottom = 8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            all.chunked(each).forEach { line -> Row(Modifier.height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                line.forEach { k -> CategoryButton(catName(k), LineIcons.ofCategory(k), k == now, 64.dp, Modifier.weight(1f).fillMaxHeight()) {
                    when (pick) { -1 -> main = k; -2 -> add(k); else -> parts.getOrNull(pick)?.let { parts[pick] = CatPart(k, it.text, it.id) } }
                    choosing = null
                } }
                repeat(each - line.size) { Spacer(Modifier.weight(1f)) }
            } }
        }
        PayButton("Cancel", PayButtonLook.TEXT, Modifier.padding(bottom = 8.dp).offset(x = (-12).dp)) { choosing = null }
        return
    }
    val chips = offer.filter { k -> k != main && parts.none { it.cat == k } }.take(5)
    PayLabel("Add a category")
    FlowRow(Modifier.padding(bottom = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        chips.forEach { k -> SheetChip(catName(k), false, LineIcons.ofCategory(k), tag = "split-add-$k") { add(k) } }
        SheetChip("Other", false, LineIcons.PLUS, tag = "split-add-more") { choosing = -2 }
    }
    Text(when { bad -> "The parts add up to more than " + paid(i.paise) + "."; parts.isEmpty() -> "Add the other categories this was spent on."
        else -> "Each part counts in its own category." + if (withPeople.isNotEmpty()) " This takes the place of the split with " + withPeople.joinToString(", ") + "." else "" },
        color = if (bad) c.warn else c.ink2, style = Look.text(14f), modifier = Modifier.padding(bottom = 12.dp).semantics { liveRegion = LiveRegionMode.Polite })
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
        if (onRemove != null) PayButton("Remove split", PayButtonLook.TEXT, color = c.warn) { onRemove(); onDismiss() }
        PayButton("Save split", PayButtonLook.INK, Modifier.weight(1f).height(48.dp).testTag("split-cats-save"), enabled = ready != null) { ready?.let(onSave); onDismiss() }
    }
}

/** A part's line: the category's mark and name (pressed to change it), its amount, and the cross that takes it out. */
@Composable private fun CatRow(cat: String, first: Boolean, onCategory: () -> Unit, amount: @Composable () -> Unit, onRemove: (() -> Unit)?) {
    val c = Look.colors
    Row(Modifier.fillMaxWidth().heightIn(min = 60.dp).then(if (first) Modifier else Modifier.lineTop(c.line)), verticalAlignment = Alignment.CenterVertically) {
        Row(Modifier.weight(1f).heightIn(min = 48.dp).pressable(0.98f, label = "Change the category " + catName(cat), onClick = onCategory), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(40.dp).background(if (first) c.ink else c.chip, RoundedCornerShape(12.dp)), contentAlignment = Alignment.Center) { LineIcon(LineIcons.ofCategory(cat), if (first) c.page else c.ink, size = 20.dp) }
            Spacer(Modifier.width(12.dp))
            Text(catName(cat), color = c.ink, style = Look.text(15f, FontWeight.SemiBold), maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
            Spacer(Modifier.width(4.dp))
            LineIcon(LineIcons.DOWN, c.ink3, size = 16.dp)
        }
        Spacer(Modifier.width(12.dp))
        amount()
        Spacer(Modifier.width(12.dp))
        if (onRemove == null) Spacer(Modifier.width(40.dp)) else Box(Modifier.size(40.dp).pressable(onClick = onRemove).semantics { contentDescription = "Remove " + catName(cat) }, contentAlignment = Alignment.Center) { LineIcon(LineIcons.CLOSE, c.ink3, size = 16.dp) }
    }
}

@Composable private fun ShareRow(name: String, you: Boolean, amount: @Composable () -> Unit, onRemove: (() -> Unit)?) {
    val c = Look.colors
    Row(Modifier.fillMaxWidth().heightIn(min = 60.dp).then(if (you) Modifier else Modifier.lineTop(c.line)), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(40.dp).background(if (you) c.ink else c.chip, RoundedCornerShape(12.dp)), contentAlignment = Alignment.Center) {
            Text(if (you) "You" else tileLetters(name), color = if (you) c.page else c.ink, style = Look.text(if (you) 12f else 13f, FontWeight.SemiBold, Look.fonts.figure), maxLines = 1, softWrap = false) }
        Spacer(Modifier.width(12.dp))
        Text(name, color = c.ink, style = Look.text(15f, FontWeight.SemiBold), maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
        Spacer(Modifier.width(12.dp))
        amount()
        Spacer(Modifier.width(12.dp))
        if (onRemove == null) Spacer(Modifier.width(40.dp)) else Box(Modifier.size(40.dp).pressable(onClick = onRemove).semantics { contentDescription = "Remove $name" }, contentAlignment = Alignment.Center) { LineIcon(LineIcons.CLOSE, c.ink3, size = 16.dp) }
    }
}

@Composable private fun AmountBox(v: String, who: String, modifier: Modifier = Modifier, onChange: (String) -> Unit) {
    val c = Look.colors; val src = remember { MutableInteractionSource() }; val on by src.collectIsFocusedAsState()
    BasicTextField(v, { t -> if (t.isEmpty() || Regex("""\d{0,8}(\.\d{0,2})?""").matches(t)) onChange(t) }, modifier.width(96.dp).semantics { contentDescription = "$who’s share" }, singleLine = true, interactionSource = src,
        textStyle = Look.text(16f, FontWeight.SemiBold).copy(color = c.ink, textAlign = TextAlign.End), cursorBrush = SolidColor(c.ink), keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal, imeAction = ImeAction.Done), decorationBox = { field ->
            Row(Modifier.height(44.dp).background(c.page, RoundedCornerShape(12.dp)).border(if (on) 2.dp else fineLine(), if (on) c.ink else c.line, RoundedCornerShape(12.dp)).padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("₹", color = c.ink, style = Look.text(15f, FontWeight.SemiBold)); Spacer(Modifier.width(2.dp)); Box(Modifier.weight(1f), contentAlignment = Alignment.CenterEnd) { field() }
            }
        })
}

/** "What was this?" for money from a person (approved page, Payments): income, your own money paid back, or neither. */
@Composable internal fun PersonInSheet(i: PayItem, name: String, day: String, onPick: (String) -> Unit, onDismiss: () -> Unit) {
    val c = Look.colors; val go = sheetGo(onDismiss)
    LookSheet(paidTotal(i.paise) + " from " + name, day + ", " + TxnTime.label(i.row), onDismiss = onDismiss) {
        listOf(Triple("inc", "Income", "Counts as money in."), Triple("back", "Paid back to you", "Your own money coming back, so it isn\u2019t income."),
            Triple("oth", "Something else", "Stays in the list, and counts as neither.")).forEachIndexed { n, (key, title, sub) ->
            Column(Modifier.fillMaxWidth().padding(top = if (n == 0) 0.dp else 8.dp).raised(RoundedCornerShape(20.dp), c.low, c.card)
                .pressable(0.985f, label = title) { go { onPick(key) } }.padding(horizontal = 16.dp, vertical = 14.dp)) {
                Text(title, color = c.ink, style = Look.text(16f, FontWeight.SemiBold))
                Text(sub, color = c.ink2, style = Look.text(13f), modifier = Modifier.padding(top = 2.dp))
            }
        }
    }
}
