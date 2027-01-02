@file:OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
package com.koolicream.zelu

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch

// The split screen (approved split mock, phones 1 to 3): who it is split with, the payment, Equally / Amounts / Shares with the
// coloured share bar, and By category. Saving a split with people opens the collected view (phone 4, CollectedPage.kt).

/** A person's colour in the share bar and on their face: you in ink, then amber, green, rust and grey, then round again. */
@Composable internal fun splitColor(n: Int): Color { val c = Look.colors; return listOf(c.ink, c.accent, c.moneyIn, c.warn, c.quiet)[n % 5] }
/** The letters on a coloured face: page on ink, dark ink on the others (the mock's #1b1c19). */
@Composable internal fun splitOnColor(n: Int): Color { val c = Look.colors; return if (n % 5 == 0) c.page else c.onAccent }

/** The mock's card: white, round 20, one soft shade. */
@Composable internal fun SpCard(modifier: Modifier = Modifier, pad: Dp = 16.dp, content: @Composable ColumnScope.() -> Unit) {
    val c = Look.colors
    Column(modifier.fillMaxWidth().raised(RoundedCornerShape(20.dp), c.low, c.card).padding(pad), content = content)
}

/** A round face with a letter, a 3 dp ring of the card's colour so faces side by side read apart. */
@Composable internal fun SpFace(name: String, n: Int, modifier: Modifier = Modifier, badge: (@Composable BoxScope.() -> Unit)? = null) {
    val c = Look.colors
    Box(modifier.size(44.dp)) {
        Box(Modifier.fillMaxSize().border(3.dp, c.card, CircleShape).padding(3.dp).background(splitColor(n), CircleShape), contentAlignment = Alignment.Center) {
            Text(if (n == 0) "Y" else name.trim().take(1).uppercase(), color = splitOnColor(n), style = Look.text(15f, FontWeight.Bold), maxLines = 1)
        }
        badge?.invoke(this)
    }
}

/** The top of the split pages: Back (or a cross), the title, the three dots. */
@Composable internal fun SpTop(title: String, close: Boolean, onBack: () -> Unit, onMore: (() -> Unit)?) {
    val c = Look.colors
    Row(Modifier.fillMaxWidth().background(c.page).statusBarsPadding().height(56.dp).padding(start = 4.dp, end = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        PIconButton(if (close) LineIcons.CLOSE else LineIcons.LEFT, if (close) "Close" else "Back", onBack, tag = "split-back")
        Text(title, color = c.ink, style = Look.text(18f, FontWeight.SemiBold), maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f).semantics { heading() })
        if (onMore != null) PIconButton(LineIcons.DOTS, "More", onMore, tag = "split-more")
    }
}

/** A page that slides in from the right over the payment page, and out again before [onGone]. */
@Composable internal fun SpLayer(tag: String, onGone: () -> Unit, content: @Composable BoxScope.(shut: (() -> Unit) -> Unit) -> Unit) {
    val still = noMotion(); val k = remember { Animatable(if (still) 1f else 0f) }; val scope = rememberCoroutineScope(); var leaving by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { k.animateTo(1f, tween(340, easing = Look.easeDrawer)) }
    val shut: (() -> Unit) -> Unit = { then -> if (!leaving) { leaving = true; scope.launch { if (!still) k.animateTo(0f, tween(240, easing = PeopleEaseIn)); onGone(); then() } } }
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val w = constraints.maxWidth.toFloat()
        Box(Modifier.fillMaxSize().graphicsLayer { alpha = k.value }.background(SheetScrim.copy(alpha = 0.18f)))
        Box(Modifier.fillMaxSize().graphicsLayer { translationX = (1f - k.value) * w }.background(Look.colors.page).pointerInput(Unit) { detectTapGestures { } }.testTag(tag)) { content(shut) }
    }
}

/** The payment as the split pages show it: its mark, name, day and who paid, the whole amount. */
@Composable internal fun SpPayCard(i: PayItem, name: String, today: String) {
    val c = Look.colors
    SpCard(Modifier.padding(bottom = 12.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            PayTile(i, name, 44.dp, 14.dp, 15f, 22.dp)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(name, color = c.ink, style = Look.text(16f, FontWeight.SemiBold), maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(payDayName(i.date, today) + ", paid by you", color = c.ink2, style = Look.text(13f), maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            Spacer(Modifier.width(12.dp))
            Text(paid(i.paise), color = c.ink, style = Look.text(20f, FontWeight.Bold, even = true), maxLines = 1, softWrap = false)
        }
    }
}

/** The grey pill of tabs with a white one sliding under the word in use. */
@Composable internal fun SpTabs(words: List<String>, on: Int, tags: List<String>, onPick: (Int) -> Unit) {
    val c = Look.colors; val still = noMotion()
    val at by animateFloatAsState(on.toFloat(), if (still) tween(0) else tween(300, easing = Look.easeOut), label = "tab")
    var w by remember { mutableIntStateOf(0) }; val d = LocalDensity.current
    Box(Modifier.fillMaxWidth().padding(bottom = 12.dp).background(c.chip, RoundedCornerShape(22.dp)).padding(4.dp).onSizeChanged { w = it.width }) {
        val each = if (w == 0) 0.dp else with(d) { (w / words.size).toDp() }
        Box(Modifier.offset(x = each * at).width(each).height(40.dp).raised(RoundedCornerShape(18.dp), c.low, c.card))
        Row(Modifier.fillMaxWidth().selectableGroup()) {
            words.forEachIndexed { n, t ->
                Box(Modifier.weight(1f).heightIn(min = 40.dp).clip(RoundedCornerShape(18.dp)).pressable(1f, role = Role.Tab) { onPick(n) }.semantics { selected = n == on }.testTag(tags[n]), contentAlignment = Alignment.Center) {
                    Text(t, color = if (n == on) c.ink else c.ink2, style = Look.text(14f, FontWeight.SemiBold), maxLines = 1, softWrap = false)
                }
            }
        }
    }
}

/** The share bar: one rounded piece per part, 3 dp apart, and a dashed gap for what is still to assign. */
@Composable internal fun SpBar(parts: List<Pair<Long, Color>>, gap: Long, modifier: Modifier = Modifier) {
    val c = Look.colors; val still = noMotion()
    val total = (parts.sumOf { it.first.coerceAtLeast(0) } + gap.coerceAtLeast(0)).coerceAtLeast(1)
    val shown = parts.map { animateFloatAsState(it.first.coerceAtLeast(0) / total.toFloat(), if (still) tween(0) else tween(350, easing = Look.easeOut), label = "part").value }
    val gapShown by animateFloatAsState(gap.coerceAtLeast(0) / total.toFloat(), if (still) tween(0) else tween(350, easing = Look.easeOut), label = "gap")
    Canvas(modifier.fillMaxWidth().height(10.dp).clearAndSetSemantics { }) {
        val space = 3.dp.toPx(); val r = CornerRadius(5.dp.toPx())
        val pieces = shown.indices.filter { shown[it] > 0.0005f }.map { shown[it] to parts[it].second } + (if (gapShown > 0.0005f) listOf(gapShown to Color.Unspecified) else emptyList())
        val room = size.width - space * (pieces.size - 1).coerceAtLeast(0)
        var x = 0f
        pieces.forEach { (f, col) ->
            val pw = room * f / pieces.sumOf { it.first.toDouble() }.toFloat()
            if (col == Color.Unspecified) {
                val sw = 1.5.dp.toPx()
                drawRoundRect(c.ink2.copy(alpha = 0.6f), Offset(x + sw / 2, sw / 2), Size((pw - sw).coerceAtLeast(0f), size.height - sw), r,
                    style = Stroke(sw, pathEffect = PathEffect.dashPathEffect(floatArrayOf(4.dp.toPx(), 3.dp.toPx()))))
            } else drawRoundRect(col, Offset(x, 0f), Size(pw, size.height), r)
            x += pw + space
        }
    }
}

/** The label and its figure over the bar: "Left to assign ₹300" in amber, "All assigned ₹0" in green, over in rust. */
@Composable internal fun SpSum(label: String, figure: String, color: Color, tag: String) {
    val c = Look.colors
    Row(Modifier.fillMaxWidth().padding(bottom = 10.dp).semantics(mergeDescendants = true) { liveRegion = LiveRegionMode.Polite }, verticalAlignment = Alignment.Bottom) {
        Text(label, color = c.ink2, style = Look.text(13f), modifier = Modifier.weight(1f))
        Text(figure, color = color, style = Look.text(18f, FontWeight.Bold, even = true), maxLines = 1, softWrap = false, modifier = Modifier.testTag(tag))
    }
}

/** A row in the people or categories card: a tile, a name with a quiet line, and what stands at the right. */
@Composable internal fun SpRow(first: Boolean, tile: @Composable () -> Unit, name: String, sub: String, subColor: Color? = null, subBold: Boolean = false, modifier: Modifier = Modifier, end: @Composable RowScope.() -> Unit) {
    val c = Look.colors
    Row(modifier.fillMaxWidth().heightIn(min = 64.dp).then(if (first) Modifier else Modifier.lineTop(c.line)).padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        tile(); Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(name, color = c.ink, style = Look.text(15f, FontWeight.SemiBold), maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(evenAmounts(sub), color = subColor ?: c.ink2, style = Look.text(13f, if (subBold) FontWeight.SemiBold else FontWeight.Normal), maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        Spacer(Modifier.width(12.dp))
        end()
    }
}

/** The grey amount box: ₹ and whole rupees typed at the right, an ink ring while it has the cursor. */
@Composable private fun SpAmount(v: String, who: String, tag: String, onChange: (String) -> Unit) {
    val c = Look.colors; val src = remember { MutableInteractionSource() }; val on by src.collectIsFocusedAsState()
    var field by remember { mutableStateOf(TextFieldValue(v, TextRange(v.length))) }
    if (field.text != v) field = TextFieldValue(v, TextRange(v.length))
    BasicTextField(field, { t -> if (t.text.isEmpty() || Regex("""\d{0,8}(\.\d{0,2})?""").matches(t.text)) { field = t; onChange(t.text) } },
        Modifier.width(96.dp).semantics { contentDescription = "$who’s amount" }.testTag(tag), singleLine = true, interactionSource = src,
        textStyle = Look.text(15f, FontWeight.SemiBold, even = true).copy(color = c.ink, textAlign = TextAlign.End), cursorBrush = SolidColor(c.ink),
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal, imeAction = ImeAction.Done), decorationBox = { inner ->
            Row(Modifier.heightIn(min = 44.dp).background(c.chip, RoundedCornerShape(14.dp)).border(2.dp, if (on) c.ink else Color.Transparent, RoundedCornerShape(14.dp)).padding(horizontal = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("₹", color = c.ink, style = Look.text(15f, FontWeight.SemiBold)); Spacer(Modifier.width(2.dp))
                Box(Modifier.weight(1f), contentAlignment = Alignment.CenterEnd) { if (field.text.isEmpty()) Text("0", color = c.ink3, style = Look.text(15f, FontWeight.SemiBold, even = true)); inner() }
            }
        })
}

/** − count +, the two grey keys 40 by 44. */
@Composable private fun SpStepper(count: Int, who: String, tag: String, onChange: (Int) -> Unit) {
    val c = Look.colors
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        @Composable fun key(word: String, label: String, t: String, go: () -> Unit) = Box(Modifier.size(40.dp, 44.dp).clip(RoundedCornerShape(14.dp)).background(c.chip).pressable(0.92f, label = label, onClick = go).testTag(t), contentAlignment = Alignment.Center) {
            Text(word, color = c.ink, style = Look.text(18f, FontWeight.Bold)) }
        key("−", "Fewer shares for $who", "$tag-less") { onChange((count - 1).coerceAtLeast(0)) }
        Text(count.toString(), color = c.ink, style = Look.text(15f, FontWeight.Bold, even = true), textAlign = TextAlign.Center, modifier = Modifier.widthIn(min = 24.dp).testTag("$tag-n"))
        key("+", "More shares for $who", "$tag-more") { onChange((count + 1).coerceAtMost(99)) }
    }
}

/** The amber Save at the foot, over a fade into the page so the last row never hides under it. */
@Composable internal fun BoxScope.SpFoot(words: String, enabled: Boolean, tag: String, onClick: () -> Unit) {
    val c = Look.colors
    Box(Modifier.align(Alignment.BottomCenter).fillMaxWidth().background(Brush.verticalGradient(0f to c.page.copy(alpha = 0f), 0.3f to c.page)).imePadding().navigationBarsPadding().padding(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 20.dp)) {
        PButton(words, PFill.AMBER, enabled = enabled, tag = tag, onClick = onClick)
    }
}

/** A part of a split into categories, while it is being made. */
private class SpCat(val cat: String, val text: String)

/**
 * The split screen for [whole] (the whole payment). [others]: the others' shares as saved; [cats]: the category parts as saved.
 * [people]: names to offer when adding someone. [onSplit] saves a split with people (the others' shares; yours is the rest),
 * [onCats] a split into categories, [onRemove] takes a saved split away.
 */
@Composable internal fun SplitPage(whole: PayItem, name: String, others: List<Pair<String, Long>>, cats: List<Pair<String, Long>>, people: List<String>, startCats: Boolean,
                                   onSplit: (List<Pair<String, Long>>) -> Unit, onCats: (List<Pair<String, Long>>) -> Unit, onRemove: (() -> Unit)?, onGone: () -> Unit) {
    val c = Look.colors; val today = Dates.today(); val total = whole.paise
    var byCat by remember { mutableStateOf(startCats) }
    // People: you first (""), then the others. Each mode keeps its own numbers, so a switch back finds them as they were.
    val names = remember { mutableStateListOf("").apply { addAll(others.map { it.first }) } }
    var mode by remember { mutableStateOf(modeOf(total, others.map { it.second })) }
    val amounts = remember { mutableStateListOf<String>().apply { add(rupeesText(yourShare(total, others.map { it.second }) ?: total)); addAll(others.map { rupeesText(it.second) }) } }
    val shares = remember { mutableStateListOf<Int>().apply { repeat(names.size) { add(1) } } }
    val parts = remember { mutableStateListOf<SpCat>().apply {
        if (cats.isNotEmpty()) cats.forEach { add(SpCat(it.first, rupeesText(it.second))) }
        else add(SpCat(whole.category.takeIf { it.isNotBlank() && it != "Unknown" } ?: "Other", rupeesText(total)))
    } }
    var adding by remember { mutableStateOf(false) }; var menu by remember { mutableStateOf(false) }
    var removing by remember { mutableStateOf<Int?>(null) }; var picking by remember { mutableStateOf<Int?>(null) }

    fun addPerson(n: String) {
        val t = n.trim().replace(Regex("\\s+"), " ")
        if (t.isEmpty() || t.equals("You", true) || names.any { it.equals(t, ignoreCase = true) }) return
        names += t; amounts += ""; shares += 1
    }
    fun removePerson(n: Int) { if (n <= 0 || n >= names.size) return; names.removeAt(n); amounts.removeAt(n); shares.removeAt(n) }

    val peopleParts: List<Long> = when (mode) {
        SplitMode.EQUAL -> equalParts(total, names.size)
        SplitMode.AMOUNTS -> amounts.map { paiseOfText(it) }
        SplitMode.SHARES -> shareParts(total, shares) ?: List(names.size) { 0L }
    }
    val catAmounts = parts.map { paiseOfText(it.text) }

    SpLayer("split-page", onGone) { shut ->
        BackHandler { if (menu) menu = false else shut { } }
        Column(Modifier.fillMaxSize().imePadding().verticalScroll(rememberScrollState()).statusBarsPadding().padding(top = 56.dp).navigationBarsPadding().padding(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 96.dp)) {
            if (!byCat) {
                SpCard(Modifier.padding(bottom = 12.dp).testTag("split-with")) {
                    Row(Modifier.fillMaxWidth().padding(bottom = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text("Split with", color = c.ink, style = Look.text(15f, FontWeight.SemiBold), modifier = Modifier.weight(1f).semantics { heading() })
                        Text(if (names.size == 1) "Just you" else "${names.size} people", color = c.ink2, style = Look.text(13f))
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        names.forEachIndexed { n, who -> key(who) {
                            SpFace(who, n, Modifier.offset(x = (-8 * n).dp).then(if (n == 0) Modifier.semantics { contentDescription = "You" }
                                else Modifier.clip(CircleShape).pressable(0.94f, label = who) { removing = n }.testTag("split-face-$n")))
                        } }
                        Box(Modifier.offset(x = (-8 * names.size).dp).size(44.dp).border(3.dp, c.card, CircleShape).padding(3.dp).clip(CircleShape).background(c.chip)
                            .pressable(0.94f, label = "Add a person") { adding = true }.testTag("split-add"), contentAlignment = Alignment.Center) { LineIcon(LineIcons.PLUS, c.ink, size = 22.dp) }
                    }
                }
                SpPayCard(whole, name, today)
                SpTabs(listOf("Equally", "Amounts", "Shares"), mode.ordinal, listOf("split-tab-eq", "split-tab-amt", "split-tab-sh")) { k ->
                    val to = SplitMode.entries[k]
                    // Amounts starts from what was shown, so a switch from Equally only needs the one change; amounts that already add up stay.
                    if (to == SplitMode.AMOUNTS && mode != SplitMode.AMOUNTS && !canSaveSplit(total, amounts.map { paiseOfText(it) }))
                        peopleParts.forEachIndexed { n, p -> amounts[n] = rupeesText(p) }
                    mode = to
                }
                val left = leftToAssign(total, peopleParts)
                SpCard(Modifier.padding(bottom = 12.dp)) {
                    when (mode) {
                        SplitMode.EQUAL -> SpSum("Each person pays", paid(peopleParts.getOrNull(1) ?: total), c.ink, "split-fig")
                        SplitMode.SHARES -> SpSum("Total shares", shares.sum().let { if (it == 1) "1 share" else "$it shares" }, c.ink, "split-fig")
                        SplitMode.AMOUNTS -> SpSum(when { left < 0 -> "More than the bill"; left == 0L -> "All assigned"; else -> "Left to assign" }, paid(kotlin.math.abs(left)),
                            when { left < 0 -> c.warn; left == 0L -> c.moneyIn; else -> c.ask }, "split-fig")
                    }
                    SpBar(peopleParts.mapIndexed { n, p -> p to splitColor(n) }, left.coerceAtLeast(0))
                    FlowRow(Modifier.padding(top = 10.dp), horizontalArrangement = Arrangement.spacedBy(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        names.forEachIndexed { n, who -> Row(verticalAlignment = Alignment.CenterVertically) {
                            Box(Modifier.size(8.dp).background(splitColor(n), CircleShape)); Spacer(Modifier.width(4.dp))
                            Text(if (n == 0) "You" else who, color = c.ink2, style = Look.text(12f), maxLines = 1)
                        } }
                    }
                }
                SpCard(Modifier.padding(bottom = 12.dp).testTag("split-rows"), pad = 16.dp) {
                    names.forEachIndexed { n, who -> key(who) {
                        val p = peopleParts.getOrElse(n) { 0L }
                        val sub = when { n == 0 -> "Paid the bill"; mode == SplitMode.SHARES -> shares[n].let { s -> "$s share" + (if (s == 1) "" else "s") + ", " + paid(p) }
                            else -> (if (total > 0) Math.round(p * 100.0 / total) else 0).toString() + "% of the bill" }
                        SpRow(n == 0, { SpFace(who, n) }, if (n == 0) "You" else who, sub) {
                            when (mode) {
                                SplitMode.EQUAL -> { if (n == 0) { Text("Covered", color = c.ink2, style = Look.text(12f, FontWeight.SemiBold), modifier = Modifier.background(c.chip, RoundedCornerShape(10.dp)).padding(horizontal = 8.dp, vertical = 3.dp)); Spacer(Modifier.width(8.dp)) }
                                    Text(paid(p), color = c.ink, style = Look.text(15f, FontWeight.SemiBold, even = true), maxLines = 1, softWrap = false, modifier = Modifier.testTag("split-part-$n")) }
                                SplitMode.AMOUNTS -> SpAmount(amounts[n], if (n == 0) "Your" else who, "split-amt-$n") { amounts[n] = it }
                                SplitMode.SHARES -> SpStepper(shares[n], if (n == 0) "you" else who, "split-sh-$n") { shares[n] = it }
                            }
                        }
                    } }
                }
            } else {
                SpPayCard(whole, name, today)
                SpTabs(listOf("With people", "By category"), 1, listOf("split-tab-people", "split-tab-cats")) { if (it == 0) byCat = false }
                val left = total - catAmounts.sum()
                SpCard(Modifier.padding(bottom = 12.dp)) {
                    SpSum(when { left < 0 -> "More than the bill"; left == 0L -> "All assigned"; else -> "Left to assign" }, paid(kotlin.math.abs(left)),
                        when { left < 0 -> c.warn; left == 0L -> c.moneyIn; else -> c.ask }, "split-cat-left")
                    SpBar(catAmounts.mapIndexed { n, p -> p to splitColor(n) }, left.coerceAtLeast(0))
                }
                SpCard(Modifier.padding(bottom = 12.dp).testTag("split-cats")) {
                    parts.forEachIndexed { n, x ->
                        val p = catAmounts[n]
                        SpRow(n == 0, {
                            Box(Modifier.size(40.dp).clip(RoundedCornerShape(12.dp)).background(splitColor(n)).pressable(0.94f, label = "Change the category " + catName(x.cat)) { picking = n }, contentAlignment = Alignment.Center) {
                                Text(catName(x.cat).take(1).uppercase(), color = splitOnColor(n), style = Look.text(15f, FontWeight.Bold), maxLines = 1) }
                        }, catName(x.cat), (if (total > 0) Math.round(p * 100.0 / total) else 0).toString() + "%") {
                            SpAmount(x.text, catName(x.cat), "split-cat-$n") { t -> parts[n] = SpCat(x.cat, t) }
                        }
                    }
                }
                Row(Modifier.fillMaxWidth().padding(bottom = 12.dp).heightIn(min = 56.dp).raised(RoundedCornerShape(20.dp), c.low, c.card).clip(RoundedCornerShape(20.dp))
                    .pressable(0.985f) { picking = -1 }.padding(horizontal = 16.dp).testTag("split-add-cat"), verticalAlignment = Alignment.CenterVertically) {
                    LineIcon(LineIcons.PLUS, c.ink); Spacer(Modifier.width(12.dp)); Text("Add a category", color = c.ink, style = Look.text(14f, FontWeight.SemiBold))
                }
            }
        }
        SpTop("Split", close = false, onBack = { shut { } }, onMore = { menu = true })
        if (!byCat) SpFoot("Save split", canSaveSplit(total, peopleParts), "split-save") {
            val list = names.drop(1).mapIndexed { n, who -> who to peopleParts[n + 1] }.filter { it.second > 0 }
            shut { onSplit(list) }
        } else { val ready = catSplitReady(total, parts.map { it.cat }.zip(catAmounts))
            SpFoot("Save", ready != null, "split-cats-save") { if (ready != null) shut { onCats(ready) } } }
        if (menu) PMenu(buildList {
            if (!byCat) add("Split by category" to { byCat = true })
            if (onRemove != null) add("Remove split" to { shut { onRemove() } })
        }) { menu = false }
    }
    removing?.let { n -> val who = names.getOrNull(n)
        if (who == null) removing = null else PSheet(who, onDismiss = { removing = null }) { away ->
            PButton("Take $who out of the split", PFill.INK, tag = "split-remove-person") { away { removePerson(n) } }
        } }
    if (adding) AddPersonSheet(people.filter { p -> names.none { it.equals(p, ignoreCase = true) } }.take(10), onAdd = { addPerson(it) }) { adding = false }
    picking?.let { n ->
        CategorySheet(parts.getOrNull(n)?.cat, if (n < 0) "Add a category" else name, onPick = { k ->
            if (n < 0) { if (parts.none { it.cat == k }) parts += SpCat(k, "") } else parts.getOrNull(n)?.let { parts[n] = SpCat(k, it.text) }
        }) { picking = null }
    }
}

/** Add a person: the people you split with before, or a new name. Each one added stays on; the sheet closes with its cross. */
@Composable private fun AddPersonSheet(offer: List<String>, onAdd: (String) -> Unit, onDismiss: () -> Unit) {
    val c = Look.colors; var v by remember { mutableStateOf(TextFieldValue()) }; val added = remember { mutableStateListOf<String>() }
    PSheet("Add a person", onDismiss = onDismiss) { away ->
        val left = offer.filter { it !in added }
        if (left.isNotEmpty()) FlowRow(Modifier.padding(bottom = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            left.forEach { p -> Row(Modifier.heightIn(min = 44.dp).clip(RoundedCornerShape(22.dp)).background(c.card).pressable(0.96f, label = "Add $p") { onAdd(p); added += p }.padding(start = 6.dp, end = 14.dp).testTag("split-offer-$p"),
                verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(32.dp).background(c.chip, CircleShape), contentAlignment = Alignment.Center) { Text(p.trim().take(1).uppercase(), color = c.ink, style = Look.text(13f, FontWeight.Bold)) }
                Spacer(Modifier.width(8.dp)); Text(p, color = c.ink, style = Look.text(14f, FontWeight.SemiBold), maxLines = 1)
            } }
        }
        fun add() { if (v.text.isNotBlank()) { onAdd(v.text); added += v.text.trim(); v = TextFieldValue() } }
        InkField(v, { if (it.text.length <= 40) v = it }, "Name", c.card, Modifier.padding(bottom = 16.dp).testTag("split-name")) { add() }
        PButton(if (v.text.isBlank() && added.isNotEmpty()) "Done" else "Add", PFill.INK, enabled = v.text.isNotBlank() || added.isNotEmpty(), tag = "split-name-add") { if (v.text.isBlank()) away { } else add() }
    }
}

/** Rupees as typed in a box: whole rupees when there are no paise, nothing for zero. */
internal fun rupeesText(p: Long): String = when { p <= 0 -> ""; p % 100 == 0L -> (p / 100).toString(); else -> String.format(java.util.Locale.US, "%.2f", p / 100.0) }
/** What a box holds, in paise. */
internal fun paiseOfText(t: String): Long = t.toDoubleOrNull()?.takeIf { it >= 0 }?.let { paiseOf(it) } ?: 0L
