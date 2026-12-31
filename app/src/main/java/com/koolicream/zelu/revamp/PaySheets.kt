@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)

package com.koolicream.zelu

// The Payments page's own pieces, from the design: the Filter sheet (type, category tiles with counts, an amount range,
// paid with, "Show 9 payments"), the Sort sheet that asks one payment at a time "What was this?", and the Search page.

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.RangeSlider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties

private val SortGold = Color(0xFFC8A04E)

/** The Payments filter. [max] null means no upper limit. Categories use "To sort" for payments with no category yet. */
data class PayFilter(val type: String = "All", val cats: Set<String> = emptySet(), val methods: Set<String> = emptySet(),
                              val min: Double = 0.0, val max: Double? = null, val day: String? = null) {
    val count: Int get() = (if (type != "All") 1 else 0) + cats.size + methods.size + (if (min > 0 || max != null) 1 else 0) + (if (day != null) 1 else 0)
    fun matches(r: Row, method: String): Boolean =
        (type == "All" || (type == "Spent" && r.direction == Dir.DEBIT) || (type == "Received" && r.direction == Dir.CREDIT)) &&
            (cats.isEmpty() || payCat(r) in cats) && (methods.isEmpty() || method in methods) &&
            r.amount >= min && (max == null || r.amount <= max) && (day == null || r.date == day)
}

/** The category a payment shows under in the filter: "To sort" when nothing sorted it, "From people" for money in. */
internal fun payCat(r: Row): String = when {
    r.kind == Kind.EXPENSE && r.category == "Unknown" -> "To sort"
    else -> catName(r.category)
}

/** A round number just above [v], for the top of the amount range. */
private fun niceTop(v: Double): Double {
    if (v <= 1000) return 1000.0
    val p = Math.pow(10.0, Math.floor(Math.log10(v)))
    return listOf(1.0, 2.0, 2.5, 5.0, 10.0).map { it * p }.first { it >= v }
}

/** The Filter sheet. [rows] are the period's payments; nothing changes until "Show N payments". */
@Composable internal fun PayFilterSheet(rows: List<Row>, method: (Row) -> String, start: PayFilter, onApply: (PayFilter) -> Unit, onDismiss: () -> Unit) {
    var t by remember { mutableStateOf(start) }
    // The top of the range: most payments fit under it; anything larger counts as "and over".
    val top = remember(rows) { niceTop(rows.map { it.amount }.sorted().let { if (it.isEmpty()) 0.0 else it[(it.size * 0.9).toInt().coerceAtMost(it.size - 1)] }) }
    val n = rows.count { t.matches(it, method(it)) }
    ZSheet(onDismiss) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp)) {
            Row(Modifier.fillMaxWidth().height(56.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("Filter", color = ZColor.Ink, fontSize = 20.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                Text("Reset", color = if (t.count > 0) ZColor.Ink else ZColor.Muted, fontSize = 14.sp, fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.clip(RoundedCornerShape(12.dp)).clickable(enabled = t.count > 0) { t = PayFilter() }.padding(horizontal = 12.dp, vertical = 14.dp))
                RvCircle(DIc.X, "Close", onDismiss)
            }
            Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState())) {
                // Type
                Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(ZColor.Paper).padding(4.dp)) {
                    listOf("All", "Spent", "Received").forEach { k ->
                        Box(Modifier.weight(1f).height(44.dp).clip(RoundedCornerShape(10.dp)).background(if (t.type == k) ZColor.Card else Color.Transparent)
                            .clickable(role = Role.RadioButton) { t = t.copy(type = k) }, contentAlignment = Alignment.Center) {
                            Text(k, color = if (t.type == k) ZColor.Ink else ZColor.Muted, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                        }
                    }
                }
                // Category tiles, with how many payments each would show; "To sort" first.
                val base = rows.filter { t.copy(cats = emptySet()).matches(it, method(it)) }
                val counts = base.groupingBy { payCat(it) }.eachCount()
                val keys = (counts.keys + t.cats).distinct().sortedWith(compareBy({ it != "To sort" }, { -(counts[it] ?: 0) }))
                FilterHead("Category", t.cats.size)
                keys.chunked(3).forEach { line ->
                    Row(Modifier.fillMaxWidth().padding(bottom = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        line.forEach { k ->
                            val on = k in t.cats; val m = counts[k] ?: 0
                            val tint = if (k == "To sort") SortGold else catColor(k)
                            Column(Modifier.weight(1f).clip(RoundedCornerShape(16.dp)).background(if (on) tint.copy(alpha = 0.14f) else ZColor.Paper)
                                .then(if (on) Modifier.border(2.dp, tint, RoundedCornerShape(16.dp)) else Modifier)
                                .clickable(role = Role.Checkbox) { t = t.copy(cats = if (on) t.cats - k else t.cats + k) }.padding(12.dp)) {
                                DuoIcon(if (k == "To sort") PhMore.Question else PhMore.forCategory(k) ?: PhMore.Receipt, 22.dp, tint)
                                Spacer(Modifier.height(8.dp))
                                Text(k, color = ZColor.Ink, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(if (m == 1) "1 payment" else "$m payments", color = ZColor.Muted, fontSize = 12.sp, maxLines = 1)
                            }
                        }
                        repeat(3 - line.size) { Spacer(Modifier.weight(1f)) }
                    }
                }
                // Amount range
                val hi = t.max ?: top
                FilterHead("Amount", 0, when {
                    t.min <= 0 && t.max == null -> "Any amount"
                    t.max == null -> "Over " + money(t.min)
                    t.min <= 0 -> "Under " + money(hi)
                    else -> money(t.min) + " – " + money(hi)
                })
                RangeSlider(value = t.min.toFloat().coerceIn(0f, top.toFloat())..hi.toFloat().coerceIn(0f, top.toFloat()), valueRange = 0f..top.toFloat(), steps = 29,
                    onValueChange = { r -> t = t.copy(min = r.start.toDouble(), max = if (r.endInclusive >= top.toFloat()) null else r.endInclusive.toDouble()) },
                    colors = SliderDefaults.colors(thumbColor = ZColor.Ink, activeTrackColor = ZColor.Ink, inactiveTrackColor = ZColor.Line,
                        activeTickColor = Color.Transparent, inactiveTickColor = Color.Transparent))
                // Paid with
                val methods = remember(rows) { rows.map(method).filter { it.isNotBlank() }.groupingBy { it }.eachCount().entries.sortedByDescending { it.value }.map { it.key } }
                if (methods.size > 1) {
                    FilterHead("Paid with", t.methods.size)
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        methods.take(3).forEach { k ->
                            val on = k in t.methods
                            val m = rows.count { t.copy(methods = setOf(k)).matches(it, method(it)) }
                            Row(Modifier.weight(1f).heightIn(min = 48.dp).clip(RoundedCornerShape(14.dp)).background(if (on) ZColor.Ink else ZColor.Paper)
                                .clickable(role = Role.Checkbox) { t = t.copy(methods = if (on) t.methods - k else t.methods + k) }.padding(horizontal = 12.dp),
                                verticalAlignment = Alignment.CenterVertically) {
                                Text(k, color = if (on) ZColor.Paper else ZColor.Ink, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, maxLines = 1,
                                    overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                                Text("$m", color = if (on) ZColor.Paper else ZColor.Muted, fontSize = 12.sp)
                            }
                        }
                    }
                }
                Spacer(Modifier.height(16.dp))
            }
            PrimaryButton(if (n == 0) "No payments match" else if (n == 1) "Show 1 payment" else "Show $n payments", n > 0, Modifier.padding(vertical = 16.dp)) { onApply(t) }
        }
    }
}

@Composable private fun FilterHead(t: String, on: Int, value: String? = null) =
    Row(Modifier.fillMaxWidth().padding(top = 24.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(t, color = ZColor.Muted, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
        if (on > 0) Text("$on", color = ZColor.Paper, fontSize = 11.sp, fontWeight = FontWeight.Bold,
            modifier = Modifier.clip(CircleShape).background(ZColor.Ink).padding(horizontal = 7.dp, vertical = 2.dp))
        if (value != null) Text(value, color = ZColor.Ink, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
    }

/**
 * Sort, one payment at a time: "1 of 3", "What was this?", the payment, category tiles, "Do the same for all N payments
 * to X", Skip and "Save as Food". A payment sorted along the way (by "do the same") is passed over.
 */
@Composable internal fun SortSheet(s: AppState, ids: List<String>, onClose: () -> Unit) {
    var i by remember { mutableIntStateOf(0) }
    var pick by remember { mutableStateOf<String?>(null) }
    var same by remember { mutableStateOf(true) }
    val byId = s.rows.associateBy { it.id }
    // Skip past ones already sorted.
    var cur = i
    while (cur < ids.size && byId[ids[cur]]?.let { it.kind == Kind.EXPENSE && it.category == "Unknown" } != true) cur++
    if (cur >= ids.size) { LaunchedEffect(Unit) { onClose() }; return }
    val x = byId.getValue(ids[cur])
    val payee = x.counterparty?.takeIf { it.isNotBlank() }
    val sameCount = if (payee == null) 1 else s.rows.count { it.counterparty == payee && it.kind == Kind.EXPENSE && it.category == "Unknown" }
    fun next() { pick = null; same = true; i = cur + 1 }
    ZSheet(onClose) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp).padding(bottom = 16.dp)) {
            Row(Modifier.fillMaxWidth().height(48.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(if (ids.size > 1) "${cur + 1} of ${ids.size}" else "Sort", color = ZColor.Muted, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                RvCircle(DIc.X, "Close", onClose)
            }
            Text("What was this?", color = ZColor.Ink, fontSize = 22.sp, fontWeight = FontWeight.Bold)
            Row(Modifier.fillMaxWidth().padding(vertical = 16.dp).clip(RoundedCornerShape(16.dp)).background(ZColor.Paper).padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                PhTile(pick?.let { PhMore.forCategory(it) } ?: PhMore.Question, pick?.let { catColor(it) } ?: SortGold, PhMove.POP, play = pick, tileSize = 44.dp, iconSize = 22.dp, corner = 12.dp)
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(payee ?: "Payment", color = ZColor.Ink, fontSize = 16.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(prettyDate(x.date) + " · " + TxnTime.label(x), color = ZColor.Muted, fontSize = 13.sp, maxLines = 1)
                }
                FitText(money(x.amount), ZColor.Ink, 16.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.widthIn(max = 110.dp))
            }
            val cats = remember { (Classifier.CATEGORIES.keys + CustomCats.names).filter { it != "Investment" && it != "EMI" }.distinct() }
            Column(Modifier.heightIn(max = 300.dp).verticalScroll(rememberScrollState())) {
                cats.chunked(4).forEach { line ->
                    Row(Modifier.fillMaxWidth().padding(bottom = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        line.forEach { c ->
                            val on = c == pick
                            Column(Modifier.weight(1f).clip(RoundedCornerShape(16.dp)).clickable(role = Role.RadioButton) { pick = c }.padding(vertical = 6.dp),
                                horizontalAlignment = Alignment.CenterHorizontally) {
                                Box(Modifier.size(52.dp).clip(RoundedCornerShape(16.dp)).background(catColor(c).copy(alpha = 0.14f))
                                    .then(if (on) Modifier.border(2.dp, ZColor.Ink, RoundedCornerShape(16.dp)) else Modifier), contentAlignment = Alignment.Center) {
                                    DuoIcon(PhMore.forCategory(c) ?: PhMore.Receipt, 22.dp, catColor(c))
                                }
                                Spacer(Modifier.height(6.dp))
                                Text(c, color = if (on) ZColor.Ink else ZColor.Muted, fontSize = 12.sp, fontWeight = if (on) FontWeight.SemiBold else FontWeight.Normal,
                                    maxLines = 1, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center)
                            }
                        }
                        repeat(4 - line.size) { Spacer(Modifier.weight(1f)) }
                    }
                }
            }
            if (payee != null) Row(Modifier.fillMaxWidth().heightIn(min = 48.dp).clip(RoundedCornerShape(12.dp)).clickable(role = Role.Checkbox) { same = !same },
                verticalAlignment = Alignment.CenterVertically) {
                Checkbox(same, { same = it }, colors = CheckboxDefaults.colors(checkedColor = ZColor.Ink, checkmarkColor = ZColor.Paper))
                Text(if (sameCount > 1) "Do the same for all $sameCount payments to $payee" else "Next time, sort $payee by itself",
                    color = ZColor.Ink, fontSize = 14.sp, modifier = Modifier.weight(1f))
            }
            Row(Modifier.fillMaxWidth().padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Box(Modifier.weight(1f).height(52.dp).clip(RoundedCornerShape(26.dp)).background(ZColor.Paper).clickable(role = Role.Button) { next() },
                    contentAlignment = Alignment.Center) { Text("Skip", color = ZColor.Ink, fontSize = 16.sp, fontWeight = FontWeight.SemiBold) }
                PrimaryButton(pick?.let { "Save as $it" } ?: "Pick a category", pick != null, Modifier.weight(2f)) {
                    val c = pick ?: return@PrimaryButton
                    s.decide(x.id, Kind.EXPENSE, c, payee, same && payee != null)
                    next()
                }
            }
        }
    }
}

/**
 * Does this payment match what was typed? Names, categories, notes, the account or card ("HDFC", "4821") and amounts typed
 * the way the app shows them: 2499, 2,499, ₹2,499 or 60.50.
 */
internal fun payMatches(r: Row, f: String, method: String): Boolean {
    val words = listOf(r.counterparty ?: "", rowTitle(r), catName(r.category), Notes.of(r) ?: "", r.account, AccountBook.displayName(r.account), method,
        if (r.source == "manual") r.raw else "")
    if (words.any { it.lowercase().contains(f) }) return true
    val num = f.replace(",", "").replace("₹", "").replace("rs.", "").replace("rs", "").trim()
    if (num.isEmpty() || !num.all { it.isDigit() || it == '.' } || num.count { it == '.' } > 1) return false
    val whole = r.amount.toLong().toString()
    val exact = String.format(java.util.Locale.US, "%.2f", r.amount)
    return if ('.' in num) exact.startsWith(num) || exact.removeSuffix("0").startsWith(num) else whole.startsWith(num)
}

/** Search: its own page, keyboard open, results as you type. Names, amounts like 375, categories or notes. */
@Composable internal fun PaySearchPage(s: AppState, rows: List<Row>, method: (Row) -> String, onClose: () -> Unit) {
    var q by remember { mutableStateOf(s.query) }
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { runCatching { focus.requestFocus() } }
    val f = q.trim().lowercase()
    val hits = remember(rows, f, Notes.byId) { if (f.isEmpty()) emptyList() else rows.filter { payMatches(it, f, method(it)) }.newestFirst().take(200) }
    Dialog(onClose, DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
        PageWindow()
        Column(Modifier.fillMaxSize().background(ZColor.Paper).statusBarsPadding().navigationBarsPadding().imePadding().padding(horizontal = 16.dp)) {
            Row(Modifier.fillMaxWidth().height(56.dp), verticalAlignment = Alignment.CenterVertically) {
                RoundIconButton(PhMore.CaretLeft, "Back", true, onClose)
                Text("Search", color = ZColor.Ink, fontSize = 18.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(start = 8.dp))
            }
            Row(Modifier.fillMaxWidth().padding(top = 8.dp).heightIn(min = 52.dp).clip(RoundedCornerShape(16.dp)).background(ZColor.Card).padding(horizontal = 16.dp),
                verticalAlignment = Alignment.CenterVertically) {
                DuoIcon(PaySearchIcon, 18.dp, ZColor.Ink)
                Spacer(Modifier.width(10.dp))
                BasicTextField(q, { q = it.take(40) }, singleLine = true, textStyle = TextStyle(color = ZColor.Ink, fontSize = 16.sp), cursorBrush = SolidColor(ZColor.Ink),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search), modifier = Modifier.weight(1f).focusRequester(focus),
                    decorationBox = { inner -> if (q.isEmpty()) Text("Swiggy, 2,499, groceries, a note", color = ZColor.Muted, fontSize = 16.sp); inner() })
                if (q.isNotEmpty()) RvCircle(DIc.X, "Clear search") { q = "" }
            }
            Text(if (f.isEmpty()) "Names, amounts like 2,499, notes or a card" else if (hits.isEmpty()) "Nothing found for \u201C${q.trim()}\u201D" else
                (if (hits.size == 1) "1 payment" else "${hits.size} payments"), color = ZColor.Muted, fontSize = 13.sp, modifier = Modifier.padding(4.dp, 10.dp))
            LazyColumn(Modifier.weight(1f), contentPadding = PaddingValues(bottom = 24.dp)) {
                items(hits.groupBy { it.date }.toList(), key = { it.first }) { (day, list) ->
                    Column {
                        Text(prettyDate(day), color = ZColor.Ink, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(4.dp, 12.dp, 4.dp, 8.dp))
                        RecentCard(list.map { r -> payToRecent(r, method(r)) }, { p -> s.detailRow = list.firstOrNull { it.id.hashCode().toLong() == p.id } }, quiet = false, compact = true)
                    }
                }
            }
        }
    }
}

/** One payment as a row of the time-rail card. The name is written as on the payment's own page ("Krishna Stores", or
 *  "Card payment" when the message names no one); the method is short ("HDFC", "UPI") so the category keeps its room. */
internal fun payToRecent(r: Row, method: String): RecentPay {
    val sec = TxnTime.secondsOf(r)
    val unsorted = r.kind == Kind.EXPENSE && r.category == "Unknown"
    val named = r.counterparty?.takeIf { it.isNotBlank() }
    return RecentPay(r.id.hashCode().toLong(), if (unsorted || named != null) rowTitle(r) else catName(r.category), catName(r.category), r.amount,
        TxnTime.label(r), if (sec < 0) -1 else sec / 60,
        unsorted = unsorted, received = r.direction == Dir.CREDIT, method = method.removeSuffix(" card"),
        off = r.id in Analytics.notCounted, brand = named ?: "", picked = Picking.has(r))
}

internal val PaySearchIcon by lazy { PhIcon(phVec("SrT2", "M192,112a80,80,0,1,1-80-80A80,80,0,0,1,192,112Z"),
    phVec("SrL2", "M229.66,218.34l-50.07-50.06a88.11,88.11,0,1,0-11.31,11.31l50.06,50.07a8,8,0,0,0,11.32-11.32ZM40,112a72,72,0,1,1,72,72A72.08,72.08,0,0,1,40,112Z")) }
