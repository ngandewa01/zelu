package com.koolicream.zelu

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.ui.platform.LocalDensity

/** Everything paid to one shop, or got from one payer: how often, how much, month by month, and each payment. */
@Composable internal fun ShopPage(s: AppState, shop: ShopRef, onGone: () -> Unit) {
    val today = Dates.today(); val all = rememberPayItems(s); val accounts = rememberPayAccounts(s); val people = rememberPeople(s)
    val type = if (shop.into) PayType.IN else PayType.OUT; val key = shop.name.trim().lowercase()
    val list = remember(all, shop) { all.filter { it.type == type && it.row.counterparty?.trim()?.lowercase() == key } }
    val here = s.detailRow?.id
    var month by remember { mutableStateOf<String?>(null) }; var rename by remember { mutableStateOf(false) }
    GrowPage(remember { PayNav.from }, "Shop", onGone = { onGone() }) { close ->
        val i = list.firstOrNull { it.id == here } ?: list.firstOrNull()
        val scroller = rememberLazyListState()
        Box(Modifier.fillMaxSize().testTag("shop-page")) {
            // Its last payment was deleted or renamed: there is nothing left to show.
            if (i == null) { LaunchedEffect(Unit) { close { } }; return@Box }
            val name = payName(i, accounts); val real = remember(list) { list.filter { it.tag != PayTag.DUPLICATE }.ifEmpty { list } }
            val unit = if (shop.into || isPerson(i, people)) "payment" else "visit"
            val months = remember(real, today, MonthCycle.rule) { shopMonths(real, today) }
            val groups = remember(list, month, MonthCycle.rule) { list.groupBy { MonthCycle.monthOf(it.date) }.toList().filter { month == null || it.first == month } }
            val shift = remember { Animatable(1f) }; val still = noMotion()
            LaunchedEffect(month) { if (!still && shift.value == 1f && month != null) { shift.snapTo(0f); shift.animateTo(1f, tween(240, easing = Look.easeOut)) } }
            fun Modifier.rise(n: Int) = riseIn(n, wait = 140, step = 40, time = 340)
            LazyColumn(Modifier.fillMaxSize(), scroller, contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = PageTop + 8.dp, bottom = 24.dp + WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding())) {
                item("head") {
                    Row(Modifier.fillMaxWidth().rise(0).height(56.dp).wrapContentHeight(unbounded = true), verticalAlignment = Alignment.CenterVertically) {
                        PayTile(i, name, 56.dp, 18.dp, 19f, 24.dp); Spacer(Modifier.width(16.dp))
                        Box(Modifier.weight(1f)) { NameButton(name, if (shop.into) "Money in" else if (i.unnamed) "Not named yet" else payMeta(i, accounts)) { rename = true } }
                    }
                    Facts(listOf(unit.replaceFirstChar { it.uppercase() } + "s" to "${real.size}", (if (shop.into) "Received" else "Spent") to paidTotal(real.sumOf(::shopPart), shop.into), "Last" to payLast(real.first().date, today)), Modifier.rise(1))
                    Bars(months, month, today, shop.into, unit, Modifier.rise(2)) { month = if (it == month) null else it }
                    if (month != null) PayButton("Show all months", PayButtonLook.TEXT, Modifier.padding(top = 8.dp).offset(x = (-12).dp)) { month = null }
                }
                items(groups, key = { it.first }) { (m, visits) ->
                    val sum = visits.sumOf(::shopPart)
                    Column(Modifier.rise(3).graphicsLayer { alpha = shift.value; translationY = (1f - shift.value) * 6.dp.toPx() }.padding(top = 24.dp)) {
                        PayHeading(payMonth(m, today), if (shop.into) 0 else sum, if (shop.into) sum else 0, whole = true)
                        Column(Modifier.fillMaxWidth().raised(RoundedCornerShape(24.dp), Look.colors.low, Look.colors.card).padding(horizontal = 16.dp, vertical = 4.dp)) {
                            visits.forEachIndexed { n, q -> VisitLine(q, n > 0, q.id == here) {
                                // Under this page may be a payment's own page: it turns to the one picked. Otherwise that page opens after this one.
                                if (here != null) { s.detailRow = q.row; close { } } else close { s.openPayment(q.row) }
                            } }
                        }
                    }
                }
            }
            PageBack({ if (scroller.firstVisibleItemIndex > 0) Int.MAX_VALUE else scroller.firstVisibleItemScrollOffset }) { close { } }
            if (rename) RenameSheet(name, list.size, onSave = { to, everywhere -> s.payRename(i, to, everywhere); if (everywhere || list.size == 1) PayNav.shop = ShopRef(to, shop.into) }) { rename = false }
        }
        PayToast(s, Modifier.align(Alignment.BottomCenter))
    }
}

/** Three facts side by side with no boxes, a third of the width each and all in one size: as large as the widest of them allows, so none is cut. */
@Composable private fun Facts(list: List<Pair<String, String>>, modifier: Modifier) {
    val c = Look.colors; val wish = (LocalConfiguration.current.screenWidthDp * 0.056f).coerceIn(19f, 24f); val measurer = rememberTextMeasurer(); val density = LocalDensity.current
    BoxWithConstraints(modifier.fillMaxWidth().padding(top = 24.dp)) {
        val style = Look.text(wish, FontWeight.SemiBold, Look.fonts.figure, spacing = (-0.01f).em, even = false); val room = with(density) { ((maxWidth - 12.dp * (list.size - 1)) / list.size).toPx() }
        val size = remember(list, room, style, density) { list.minOf { fitSize(measurer, it.second, style, wish, room) } }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            list.forEach { (what, value) -> Column(Modifier.weight(1f).semantics(mergeDescendants = true) { }) {
                Text(what, color = c.ink2, style = Look.text(13f))
                Text(value, color = c.ink, style = style.copy(fontSize = size.sp), maxLines = 1, softWrap = false, modifier = Modifier.padding(top = 4.dp))
            } }
        }
    }
}

/** Up to twelve months as bars. A tap keeps one month and says what it came to. */
@Composable private fun Bars(months: List<ShopMonth>, picked: String?, today: String, into: Boolean, unit: String, modifier: Modifier, onPick: (String) -> Unit) {
    val c = Look.colors; val still = noMotion(); val now = MonthCycle.monthOf(today)
    val top = months.maxOfOrNull { it.paise }?.coerceAtLeast(1) ?: 1
    val grow = remember { Animatable(if (still) 1f else 0f) }
    LaunchedEffect(Unit) { if (!still) grow.animateTo(1f, tween(520 + 30 * 11, easing = LinearEasing)) }
    val fade by animateFloatAsState(if (picked == null) 0f else 1f, tween(180, easing = Look.easeOut), label = "dim")
    val say = months.firstOrNull { it.month == picked }?.let { payMonth(it.month, today) + ": " to paidTotal(it.paise, into) + ", " + plural(it.visits, unit, unit + "s") }
        ?: months.firstOrNull { it.paise == top }?.let { "Most in " + payMonth(it.month, today) + ", " to paidTotal(it.paise, into) }
    Column(modifier.fillMaxWidth().padding(top = 32.dp)) {
        Row(Modifier.padding(bottom = 12.dp).heightIn(min = 20.dp)) {
            if (say != null) { Text(evenAmounts(androidx.compose.ui.text.buildAnnotatedString {
                append(say.first); val cut = say.second.indexOf(", ").let { if (it < 0) say.second.length else it }
                pushStyle(androidx.compose.ui.text.SpanStyle(color = c.ink, fontWeight = FontWeight.SemiBold)); append(say.second.take(cut)); pop(); append(say.second.drop(cut)) }), color = c.ink2, style = Look.text(14f)) }
        }
        val measurer = rememberTextMeasurer(); val label = Look.text(12f).copy(color = c.ink3)
        Canvas(Modifier.fillMaxWidth().height(147.dp).testTag("shop-bars").semantics { contentDescription = (if (into) "Received" else "Spent") + " each month: " + months.joinToString(", ") { payMonth(it.month, today) + " " + paidTotal(it.paise) } }
            .pointerInput(months) { detectTapGestures { at -> if (months.isNotEmpty()) onPick(months[(at.x / (size.width.toFloat() / months.size)).toInt().coerceIn(months.indices)].month) } }) {
            val step = size.width / months.size; val w = minOf(28.dp.toPx(), step * 0.62f); val floor = 120.dp.toPx(); val every = if (months.size > 7) 2 else 1
            months.forEachIndexed { n, m ->
                val x = n * step + (step - w) / 2; val cur = m.month == now; val k = Look.easeOut.transform(((grow.value * 850 - 30 * n) / 520f).coerceIn(0f, 1f))
                // A month picked stands in full ink and the others at 22%, the bar and its ring as one.
                fun to(rest: Float) = rest + ((if (picked == m.month) 1f else 0.22f) - rest) * fade
                if (m.paise > 0) payBar(x, w, maxOf(4.dp.toPx(), 96.dp.toPx() * m.paise / top), floor, minOf(6.dp.toPx(), w / 2), if (cur) c.accent else c.ink, if (cur) c.barRing else null, k, alpha = to(if (cur) 1f else 0.82f))
                else payBar(x, w, 2.dp.toPx(), floor, 1.dp.toPx(), c.ink.copy(alpha = 0.18f))
                if ((months.size - 1 - n) % every == 0) { val t = measurer.measure(MONTH_ABBR[m.month.substring(5, 7).toInt() - 1], label); drawText(t, topLeft = Offset(x + w / 2 - t.size.width / 2f, 130.dp.toPx())) }
            }
        }
    }
}

@Composable private fun VisitLine(i: PayItem, line: Boolean, here: Boolean, onClick: () -> Unit) {
    val c = Look.colors; val into = i.type == PayType.IN
    Row(Modifier.fillMaxWidth().heightIn(min = 52.dp).drawBehind {
        if (here) { val o = 8.dp.toPx(); drawRoundRect(c.accent.copy(alpha = 0.18f), Offset(-o, 0f), Size(size.width + 2 * o, size.height), CornerRadius(12.dp.toPx())) }
        else if (line) drawLine(c.line, Offset(0f, 0f), Offset(size.width, 0f), 1.dp.toPx())
    }.pressable(1f, onClick = onClick), verticalAlignment = Alignment.CenterVertically) {
        // With months from payday to payday, a day can belong to the month before the one it stands under: then it says which.
        val elsewhere = i.date.take(7) != MonthCycle.monthOf(i.date)
        // With large letters the time goes under the day.
        val day = if (elsewhere) dayMonth(i.date) else weekday(i.date) + " " + i.date.substring(8, 10).toInt(); val large = LocalConfiguration.current.fontScale > 1.25f
        if (!large) Text(day, color = c.ink, style = Look.text(14f, FontWeight.SemiBold), maxLines = 1, softWrap = false, modifier = Modifier.width(76.dp))
        Row(Modifier.weight(1f).padding(vertical = if (large) 8.dp else 0.dp), verticalAlignment = Alignment.CenterVertically) {
            Column { if (large) Text(day, color = c.ink, style = Look.text(14f, FontWeight.SemiBold), maxLines = 1, softWrap = false)
                Text(TxnTime.label(i.row), color = c.ink2, style = Look.text(14f), maxLines = 1, softWrap = false) }
            payTagWords(i)?.let { Spacer(Modifier.width(8.dp)); PayTagPill(it) }
        }
        Spacer(Modifier.width(12.dp))
        Text(paid(i.paise, into), color = if (into) c.moneyIn else if (i.tag == PayTag.DUPLICATE) c.ink3 else c.ink, style = Look.text(15f, FontWeight.SemiBold, even = true), maxLines = 1, softWrap = false, textDecoration = if (i.tag == PayTag.DUPLICATE) TextDecoration.LineThrough else null)
    }
}
