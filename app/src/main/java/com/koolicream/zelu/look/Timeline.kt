package com.koolicream.zelu

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.layout.IntrinsicMeasurable
import androidx.compose.ui.layout.IntrinsicMeasureScope
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.Measurable
import androidx.compose.ui.layout.MeasurePolicy
import androidx.compose.ui.layout.MeasureResult
import androidx.compose.ui.layout.MeasureScope
import androidx.compose.ui.layout.Placeable
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.composed

// The payment time line and the section heading, shared by Home and Payments.

/** A section's name, 40 below what came before, with an optional link on the right. */
@Composable internal fun SectionHeading(title: String, link: String?, gap: Int = 12, onLink: () -> Unit) {
    val c = Look.colors
    Row(Modifier.fillMaxWidth().padding(top = 40.dp).heightIn(min = 32.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(title, color = c.ink, style = Look.text(18f, FontWeight.SemiBold, Look.fonts.title), modifier = Modifier.weight(1f).semantics { heading() })
        if (link != null) Box(Modifier.offset(x = 8.dp).heightIn(min = 48.dp).pressable(onClick = onLink).padding(horizontal = 8.dp), contentAlignment = Alignment.Center) {
            Text(link, color = c.ink, style = Look.text(14f, FontWeight.SemiBold))
        }
    }
    Spacer(Modifier.height(gap.dp))
}

/** The time line's own column: a thin line that joins one row to the next. [solid] false draws the dashes of a gap. */
@Composable internal fun Rail(modifier: Modifier, up: Boolean, down: Boolean, solid: Boolean = true, dot: Boolean = true, hollow: Boolean = false) {
    val c = Look.colors
    Box(modifier.width(16.dp).fillMaxHeight().drawBehind {
        val x = size.width / 2; val mid = size.height / 2; val w = 2.dp.toPx()
        val dash = if (solid) null else PathEffect.dashPathEffect(floatArrayOf(3.dp.toPx(), 3.dp.toPx()))
        if (up || down) drawLine(c.line, Offset(x, if (up) 0f else mid), Offset(x, if (down) size.height else mid), w, pathEffect = dash)
        if (dot) { drawCircle(if (hollow) c.ink3 else c.ink, 5.dp.toPx(), Offset(x, mid)); if (hollow) drawCircle(c.card, 3.dp.toPx(), Offset(x, mid)) }
    })
}

/**
 * One payment on the time line: its time, the rail, a letter tile, the name over a quiet line, and the amount. Without [what]
 * the quiet line is the category, "Received" or "Refund".
 */
@Composable internal fun PayRow(r: Row, time: String, topLine: Boolean, bottomLine: Boolean, what: String? = null, order: Int = 0, glow: Boolean = false, onGlown: () -> Unit = {}, onClick: (androidx.compose.ui.geometry.Rect) -> Unit) {
    val c = Look.colors; val into = r.direction == Dir.CREDIT
    val name = niceName(r.counterparty?.takeIf { it.isNotBlank() } ?: catName(r.category))
    val what = what ?: if (r.kind == Kind.REFUND) "Refund" else if (into) "Received" else catName(r.category)
    val turn = rememberEyeTurn(order)
    val sum = if (turn.hidden) (if (into) "+" else "") + HOME_MASK else (if (into) "+" else "") + moneyExact(r.amount)
    Row(Modifier.fillMaxWidth().glows(glow, onGlown).height(IntrinsicSize.Min).heightIn(min = 72.dp).growsFrom(onClick = onClick)
        .semantics(mergeDescendants = true) { contentDescription = "$name, $what, ${time}, " + (if (Privacy.hideBalance) "amount hidden" else sum) }, verticalAlignment = Alignment.CenterVertically) {
        Text(time, color = c.ink2, style = Look.text(sideSize(), even = true), textAlign = TextAlign.End, maxLines = 1, softWrap = false, modifier = Modifier.width(64.dp).clearAndSetSemantics { })
        Spacer(Modifier.width(8.dp))
        Rail(Modifier, up = topLine, down = bottomLine)
        Spacer(Modifier.width(8.dp))
        Box(Modifier.size(44.dp).background(if (into) c.ink else c.chip, RoundedCornerShape(14.dp)), contentAlignment = Alignment.Center) {
            if (into) LineIcon(LineIcons.MONEY_IN, c.page, size = 16.dp)
            else Text(tileLetters(name), color = c.ink, style = Look.text(15f, FontWeight.SemiBold, Look.fonts.figure), maxLines = 1, modifier = Modifier.clearAndSetSemantics { })
        }
        Spacer(Modifier.width(8.dp))
        NameAndAmount(Modifier.weight(1f).padding(vertical = 8.dp).clearAndSetSemantics { }) {
            Text(name, color = c.ink, style = Look.text(16f, FontWeight.SemiBold, line = 1.3.em), maxLines = 2, overflow = TextOverflow.Ellipsis)
            Text(what, color = c.ink2, style = Look.text(14f), maxLines = 2, overflow = TextOverflow.Ellipsis)
            Text(sum, color = if (into) c.moneyIn else c.ink, style = Look.text(16f, FontWeight.SemiBold, even = true), maxLines = 1, softWrap = false, modifier = turn.modifier)
        }
    }
}

/** The accent sweeps in behind a row from the left and fades out again, 1.4 seconds in all, as the mock shows a payment just added. */
private fun Modifier.glows(on: Boolean, onDone: () -> Unit): Modifier = if (!on) this else composed {
    val k = remember { Animatable(0f) }; val c = Look.colors.accent; val done = rememberUpdatedState(onDone)
    LaunchedEffect(Unit) { k.animateTo(1f, tween(1400, easing = LinearEasing)); done.value() }
    drawBehind {
        val t = k.value; val wide = Look.easeOut.transform((t / 0.3f).coerceAtMost(1f)); val o = 6.dp.toPx(); val v = 4.dp.toPx()
        drawRoundRect(c.copy(alpha = 0.34f * (1f - ((t - 0.3f) / 0.7f).coerceAtLeast(0f))), androidx.compose.ui.geometry.Offset(-o, v),
            androidx.compose.ui.geometry.Size((size.width + 2 * o) * wide, size.height - 2 * v), androidx.compose.ui.geometry.CornerRadius(12.dp.toPx()))
    }
}

/**
 * A name over a quiet line, with an amount at the right. A name that would be cut beside a long amount takes the whole width, on
 * two lines if it must, and the amount moves down beside the quiet line, or under it where only the first letters of that line would fit
 * beside it. Nothing is cut in the middle: an amount or a single word wider than the row is drawn smaller. Children: the name, the quiet line, the amount.
 */
@Composable internal fun NameAndAmount(modifier: Modifier = Modifier, content: @Composable () -> Unit) = Layout(content, modifier, NameAndAmountPolicy)

private object NameAndAmountPolicy : MeasurePolicy {
    override fun MeasureScope.measure(measurables: List<Measurable>, constraints: Constraints): MeasureResult {
        val (name, line, amount) = measurables; val w = constraints.maxWidth; val gap = 8.dp.roundToPx(); val lead = 2.dp.roundToPx()
        val full = maxOf(w, amount.maxIntrinsicWidth(Constraints.Infinity)); val less = w.toFloat() / full
        val sum = amount.measure(Constraints(maxWidth = full)); val sumWide = (sum.width * less).toInt(); val beside = (w - sumWide - gap).coerceAtLeast(0)
        val under = name.maxIntrinsicWidth(Constraints.Infinity) > beside
        val word = if (under) maxOf(w, name.minIntrinsicWidth(Constraints.Infinity)) else beside; val nameLess = if (under) w.toFloat() / word else 1f
        val tight = cut(line.maxIntrinsicWidth(Constraints.Infinity), beside); val third = under && tight   // a line of its own for the amount
        val top = name.measure(Constraints(maxWidth = word)); val low = line.measure(Constraints(maxWidth = if (tight) w else beside))
        val h = top.height + lead + if (third) low.height + lead + sum.height else if (under) maxOf(low.height, sum.height) else low.height
        return layout(w, maxOf(h, sum.height)) {
            fun Placeable.right(y: Int) = if (less >= 1f) place(w - width, y) else placeWithLayer(w - width, y) { scaleX = less; scaleY = less; transformOrigin = TransformOrigin(1f, 0.5f) }
            if (nameLess >= 1f) top.place(0, 0) else top.placeWithLayer(0, 0) { scaleX = nameLess; scaleY = nameLess; transformOrigin = TransformOrigin(0f, 1f) }
            if (third) { low.place(0, top.height + lead); if (less >= 1f) sum.place(0, h - sum.height) else sum.placeWithLayer(0, h - sum.height) { scaleX = less; scaleY = less; transformOrigin = TransformOrigin(0f, 0.5f) } }
            else if (under) { val row = maxOf(low.height, sum.height); low.place(0, top.height + lead + (row - low.height) / 2); sum.right(top.height + lead + (row - sum.height) / 2) }
            else { low.place(0, top.height + lead); sum.right(((if (tight) top.height else h) - sum.height).coerceAtLeast(0) / 2) }
        }
    }
    /** True where the quiet line would be cut beside the amount: it then has the whole width, with the amount up beside the name or on a line of its own. */
    private fun cut(line: Int, beside: Int) = line > beside
    override fun IntrinsicMeasureScope.minIntrinsicHeight(measurables: List<IntrinsicMeasurable>, width: Int): Int {
        val (name, line, amount) = measurables; val beside = (width - amount.maxIntrinsicWidth(Constraints.Infinity) - 8.dp.roundToPx()).coerceAtLeast(0)
        val under = name.maxIntrinsicWidth(Constraints.Infinity) > beside; val sum = amount.minIntrinsicHeight(width); val low = line.minIntrinsicHeight(beside)
        return name.minIntrinsicHeight(if (under) maxOf(width, name.minIntrinsicWidth(Constraints.Infinity)) else beside) + 2.dp.roundToPx() + if (under && cut(line.maxIntrinsicWidth(Constraints.Infinity), beside)) line.minIntrinsicHeight(width) + 2.dp.roundToPx() + sum else if (under) maxOf(low, sum) else low
    }
    override fun IntrinsicMeasureScope.maxIntrinsicHeight(measurables: List<IntrinsicMeasurable>, width: Int) = minIntrinsicHeight(measurables, width)
}

/** The size of what stands in the 64 wide column at the left. It stops growing with the phone's letters where "11:42 AM" and "Yesterday" just fit. */
@Composable internal fun sideSize(): Float = 13f * minOf(1f, 1.05f / LocalDensity.current.fontScale)

/** Between two rows: a day's name, or how long nothing happened. */
@Composable internal fun GapRow(day: String?, words: String?) {
    val c = Look.colors
    Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min).heightIn(min = 24.dp), verticalAlignment = Alignment.CenterVertically) {
        if (day != null) Text(day, color = c.ink2, style = Look.text(sideSize(), FontWeight.Medium), textAlign = TextAlign.End, maxLines = 1, softWrap = false, modifier = Modifier.width(64.dp))
        else Text(words.orEmpty(), color = c.ink3, style = Look.text(sideSize()), maxLines = 1, softWrap = false, modifier = Modifier.width(64.dp))
        Spacer(Modifier.width(8.dp))
        Rail(Modifier, up = true, down = true, solid = false, dot = false)
    }
}

