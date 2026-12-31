@file:OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)

package com.koolicream.zelu

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.abs
import kotlin.math.roundToInt

// The sheets of a bank account's page: how the balance was worked out, the balance over time, and typing it yourself.

/** Saves a balance you typed, as of now, with Undo. A later one from the bank takes over by itself. */
internal fun AppState.typeBalance(account: String, amount: Double) {
    scope.launch {
        val was = withContext(Dispatchers.IO) { Storage.typedBalance(context, account).also { Storage.saveTypedBalance(context, account, amount) } }
        loadAll(); undo = null
        message = LookMessage("Balance saved") { scope.launch { withContext(Dispatchers.IO) { Storage.putTypedBalance(context, account, was) }; loadAll() } }
    }
}

/** A line of the sum. Where the amount leaves its words too little room, they stand above it. */
@Composable private fun SumLine(what: String, value: String, first: Boolean = false, color: Color = Look.colors.ink, total: Boolean = false) {
    val c = Look.colors
    if (!first) Box(Modifier.fillMaxWidth().height(1.dp).background(c.line))
    FlowRow(Modifier.fillMaxWidth().heightIn(min = 52.dp).padding(vertical = 8.dp), Arrangement.SpaceBetween, Arrangement.Center) {
        Text(what, color = if (total) c.ink else c.ink2, style = Look.text(15f, if (total) FontWeight.SemiBold else FontWeight.Normal), modifier = Modifier.align(Alignment.CenterVertically).padding(end = 16.dp))
        Text(value, color = color, style = if (total) Look.text(20f, FontWeight.SemiBold, Look.fonts.figure) else Look.text(15f, FontWeight.SemiBold, even = true), maxLines = 1, softWrap = false, modifier = Modifier.align(Alignment.CenterVertically))
    }
}

@Composable internal fun HowSheet(face: AccountFace, book: Passbook, today: String, onType: () -> Unit, onDismiss: () -> Unit) {
    val c = Look.colors; val w = book.word ?: return
    LookSheet("How Zelu got this", face.name + ", " + face.sub, over = true, onDismiss = onDismiss) {
        Column(Modifier.fillMaxWidth().background(c.key, RoundedCornerShape(20.dp)).padding(horizontal = 16.dp).testTag("how-sums")) {
            SumLine((if (w.typed) "You typed, " else "Your bank said, ") + homeDate(w.date, today), paid(w.paise), first = true)
            if (book.cameIn > 0) SumLine("Came in since", paid(book.cameIn, plus = true), color = c.moneyIn)
            if (book.wentOut > 0) SumLine("Went out since", "−" + paid(book.wentOut))
            if (book.state == BookNow.COUNTED) SumLine("Now, about", paid(book.now!!), total = true)
        }
        Text(when {
            book.state == BookNow.LOST -> "More went out than was there, so some money in never sent an SMS. Zelu stays with " + (if (w.typed) "your figure" else "your bank’s last figure") + " until there is a new one."
            w.typed -> "No bank SMS with a balance has come since, so Zelu counts from your figure."
            book.state == BookNow.COUNTED -> "If a payment never sent an SMS, this can be off. The next bank SMS with a balance sets it right."
            else -> "Nothing has moved since, so this is the bank’s own figure."
        }, color = c.ink2, style = Look.text(14f), modifier = Modifier.padding(vertical = 16.dp))
        if (book.entries.isNotEmpty()) Text("In the list, a plain balance is your bank’s own. One with “about” was worked out by Zelu.", color = c.ink2, style = Look.text(14f), modifier = Modifier.padding(bottom = 16.dp))
        w.entry?.row?.raw?.takeIf { it.isNotBlank() && !w.typed }?.let { raw ->
            PayLabel("The bank’s SMS")
            Text(if (Privacy.hideBalance) withoutAmounts(raw) else raw.trim(), color = c.ink2, style = smsStyle(12.5f, 1.55f), modifier = Modifier.fillMaxWidth().background(c.key, RoundedCornerShape(16.dp)).padding(horizontal = 16.dp, vertical = 12.dp))
            Spacer(Modifier.height(16.dp))
        }
        PayButton("Type the right balance", PayButtonLook.TINT, Modifier.fillMaxWidth(), onClick = onType)
    }
}

@Composable internal fun GapSheet(onDismiss: () -> Unit) = LookSheet("Money without an SMS", over = true, onDismiss = onDismiss) {
    val c = Look.colors
    Text("Your bank’s balance changed by more than the payments here add up to. It can be a bank charge, cash, or a payment whose SMS never came.", color = c.ink2, style = Look.text(15f))
    Text("Zelu can’t tell on which day it happened, so it leaves out the balances it isn’t sure of.", color = c.ink2, style = Look.text(15f), modifier = Modifier.padding(top = 12.dp))
}

// ---- the balance over time ----

@Composable internal fun LineSheet(book: Passbook, today: String, onHow: () -> Unit, onDismiss: () -> Unit) {
    val c = Look.colors; var span by rememberSaveable { mutableIntStateOf(0) }
    val days = remember(book, span, today, MonthCycle.rule) { book.days(MonthCycle.range(Dates.shiftMonth(MonthCycle.monthOf(today), -listOf(2, 5, 11)[span])).first) }
    LookSheet("Balance over time", "Slide along the line to read a day", over = true, onDismiss = onDismiss) {
        if (days.count { it.paise != null } > 1) BalanceLine(book, days, today) else Text("Not enough yet to draw a line.", color = c.ink2, style = Look.text(14f), modifier = Modifier.padding(vertical = 24.dp))
        PaySeg(listOf("3 months", "6 months", "1 year"), span, Modifier.padding(top = 16.dp)) { span = it }
        WideButton("How Zelu got this balance", solid = false, Modifier.padding(top = 12.dp), onClick = onHow)
    }
}

/** Solid where the bank has spoken, dotted where Zelu counts, and nothing where it can't tell. A finger along it reads a day. */
@Composable private fun BalanceLine(book: Passbook, days: List<BookDay>, today: String) {
    val c = Look.colors; val hidden = Privacy.hideBalance; var held by remember(days) { mutableIntStateOf(-1) }
    val told = days.mapNotNull { it.paise }; val low = told.min(); val high = told.max(); val flat = high - low < maxOf(100L, high) * 0.03f
    val a = if (flat) low - maxOf(100L, high) * 0.04f else low.toFloat(); val b = if (flat) high + maxOf(100L, high) * 0.04f else high.toFloat()
    val word = book.word; val wordAt = if (word == null) -1 else days.indexOfLast { it.date <= word.date }.takeIf { it >= 0 && days[it].date == word.date } ?: -1
    val loose = days.any { it.paise != null && !it.known }; val dp = LocalDensity.current
    fun say(d: BookDay) = homeDay(d.date) + "  " + (if (d.paise == null) "not known" else (if (d.known) "" else "about ") + paidTotal(d.paise, hide = hidden))
    Column(Modifier.fillMaxWidth().testTag("balance-line").semantics(mergeDescendants = true) { contentDescription = "Balance from " + homeDate(days.first().date, today) + " to today" + if (hidden) "" else ", between " + paidTotal(low) + " and " + paidTotal(high) }
        .pointerInput(days) {
            awaitEachGesture {
                val down = awaitFirstDown(requireUnconsumed = false); fun read(x: Float) { held = (x / (size.width - 10.dp.toPx()) * (days.size - 1)).roundToInt().coerceIn(0, days.lastIndex) }
                read(down.position.x)
                while (true) {
                    val e = awaitPointerEvent().changes.firstOrNull { it.id == down.id } ?: break
                    if (!e.pressed || e.isConsumed) break                       // let go, or the sheet is being moved
                    val dx = abs(e.position.x - down.position.x); if (dx > viewConfiguration.touchSlop && dx > abs(e.position.y - down.position.y)) e.consume()
                    read(e.position.x)
                }
                held = -1
            }
        }) {
        if (!flat) Text(paidShort(high, hidden) + " high", color = c.ink2, style = Look.text(12f, even = true), modifier = Modifier.clearAndSetSemantics { })
        Canvas(Modifier.fillMaxWidth().height(if (flat) 80.dp else 136.dp).padding(vertical = 6.dp)) {
            val px = 1.dp.toPx(); val right = size.width - 10 * px; val n = (days.size - 1).coerceAtLeast(1)
            fun x(i: Int) = i.toFloat() / n * right
            fun y(v: Long) = size.height - (v - a) / (b - a) * size.height
            if (!flat) for (h in listOf(0f, size.height)) drawLine(c.ink3, Offset(0f, h), Offset(size.width, h), px, pathEffect = PathEffect.dashPathEffect(floatArrayOf(2 * px, 5 * px)), alpha = 0.7f)
            drawPath(joined(days, { x(it) }, { y(it) }, true), c.ink, style = Stroke(3 * px, cap = StrokeCap.Round, join = StrokeJoin.Round))
            drawPath(joined(days, { x(it) }, { y(it) }, false), c.ink2, style = Stroke(2.5f * px, cap = StrokeCap.Round, join = StrokeJoin.Round, pathEffect = PathEffect.dashPathEffect(floatArrayOf(px, 6 * px))))
            if (wordAt >= 0 && loose) days[wordAt].paise?.let { v -> val o = Offset(x(wordAt), y(v)); drawCircle(c.sheet, 6 * px, o); drawCircle(c.ink, 4.75f * px, o, style = Stroke(2.5f * px)) }
            days.last().paise?.let { v -> val o = Offset(x(days.lastIndex), y(v)); val k = if (held >= 0) 0.45f else 1f; if (c.dotRing.alpha > 0f) drawCircle(c.dotRing, 7.5f * px, o, k); drawCircle(c.accent, 6 * px, o, k) }
            if (held in days.indices) { drawLine(c.ink3, Offset(x(held), 0f), Offset(x(held), size.height), 1.5f * px); days[held].paise?.let { v -> drawCircle(c.sheet, 7 * px, Offset(x(held), y(v))); drawCircle(c.ink, 5 * px, Offset(x(held), y(v))) } }
        }
        if (!flat) Text(paidShort(low, hidden) + " low", color = c.ink2, style = Look.text(12f, even = true), modifier = Modifier.clearAndSetSemantics { })
        Box(Modifier.fillMaxWidth().padding(top = 8.dp).heightIn(min = 24.dp), contentAlignment = Alignment.Center) {
            Row(Modifier.fillMaxWidth().alpha(if (held >= 0) 0f else 1f).clearAndSetSemantics { }, Arrangement.SpaceBetween) { Text(homeDate(days.first().date, today), color = c.ink3, style = Look.text(12f)); Text("Today", color = c.ink3, style = Look.text(12f)) }
            if (held in days.indices) Text(say(days[held]), color = c.ink, style = Look.text(13f, FontWeight.SemiBold, even = true), maxLines = 1, softWrap = false, modifier = Modifier.testTag("line-says").semantics { liveRegion = LiveRegionMode.Polite })
        }
        if (loose) FlowRow(Modifier.padding(top = 8.dp), Arrangement.spacedBy(16.dp), Arrangement.spacedBy(4.dp)) {
            if (wordAt >= 0) Key(if (word!!.typed) "Typed by you" else "Your bank’s last word") { m -> drawLine(c.ink, Offset(m, size.height / 2), Offset(15 * m, size.height / 2), 3 * m, StrokeCap.Round); drawCircle(c.ink, 4 * m, Offset(19 * m, size.height / 2), style = Stroke(2.5f * m)) }
            Key("Counted by Zelu") { m -> drawLine(c.ink2, Offset(m, size.height / 2), Offset(23 * m, size.height / 2), 2.5f * m, StrokeCap.Round, PathEffect.dashPathEffect(floatArrayOf(m, 6 * m))) }
        } else if (flat) Text("It hardly moved in this time", color = c.ink2, style = Look.text(13f), modifier = Modifier.padding(top = 8.dp))
        if (days.any { it.paise == null }) Text("The line breaks where money moved without an SMS.", color = c.ink2, style = Look.text(13f), modifier = Modifier.padding(top = 8.dp))
    }
}

/** The stretches of the line that are [firm], or those that aren't, each one drawn in one go. */
private fun joined(days: List<BookDay>, x: (Int) -> Float, y: (Long) -> Float, firm: Boolean): Path = Path().apply {
    var open = false
    for (i in 1 until days.size) { val p = days[i - 1]; val q = days[i]
        if (p.paise == null || q.paise == null || (p.known && q.known) != firm) { open = false; continue }
        if (!open) moveTo(x(i - 1), y(p.paise)); lineTo(x(i), y(q.paise)); open = true }
}

private fun paidShort(paise: Long, hide: Boolean) = if (hide) HOME_MASK else if (paise >= CRORE) "₹" + String.format(java.util.Locale.US, "%.2f", paise.toDouble() / CRORE).trimEnd('0').trimEnd('.') + "Cr" else chartMoney(paise / 100.0)
private const val CRORE = 1_000_000_000L

@Composable private fun Key(text: String, draw: androidx.compose.ui.graphics.drawscope.DrawScope.(Float) -> Unit) = Row(verticalAlignment = Alignment.CenterVertically) {
    Canvas(Modifier.size(24.dp, 12.dp)) { draw(1.dp.toPx()) }; Spacer(Modifier.width(6.dp)); Text(text, color = Look.colors.ink2, style = Look.text(13f), maxLines = 1, softWrap = false)
}

// ---- typing it ----

@Composable internal fun TypeSheet(face: AccountFace, onSave: (Double) -> Unit, onDismiss: () -> Unit) {
    val c = Look.colors; var typed by rememberSaveable { mutableStateOf("") }; val value = typed.toLongOrNull() ?: 0L
    LookSheet("What’s in it now?", face.name + ". Payments after this are counted on or off", over = true, onDismiss = onDismiss) {
        FitText(money(value.toDouble()), if (value == 0L) c.ink3 else c.ink, 44.sp, Modifier.fillMaxWidth().padding(vertical = 8.dp).testTag("typed-balance").semantics { liveRegion = LiveRegionMode.Polite }, style = Look.text(44f, FontWeight.SemiBold, Look.fonts.figure, line = 1.1.em, spacing = (-0.025f).em), textAlign = TextAlign.Center)
        listOf(listOf("1", "2", "3"), listOf("4", "5", "6"), listOf("7", "8", "9"), listOf("00", "0", "<")).forEach { line -> Row(Modifier.fillMaxWidth().padding(top = 8.dp), Arrangement.spacedBy(8.dp)) {
            line.forEach { k -> Box(Modifier.weight(1f).heightIn(min = 52.dp).pressable(0.95f) { typed = if (k == "<") typed.dropLast(1) else (typed + k).trimStart('0').let { if (it.length > 9) typed else it } }
                .semantics { contentDescription = if (k == "<") "Delete last digit" else k }.background(if (k == "<") c.chip else c.key, RoundedCornerShape(16.dp)), contentAlignment = Alignment.Center) {
                if (k == "<") LineIcon(LineIcons.BACKSPACE, c.ink) else Text(k, color = c.ink, style = Look.text(23f, FontWeight.Medium), modifier = Modifier.clearAndSetSemantics { }) } }
        } }
        WideButton("Save balance", solid = true, Modifier.padding(top = 16.dp), enabled = value > 0) { onSave(value.toDouble()) }
    }
}
