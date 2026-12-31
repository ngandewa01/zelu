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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.layout.IntrinsicMeasurable
import androidx.compose.ui.layout.IntrinsicMeasureScope
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.Measurable
import androidx.compose.ui.layout.MeasurePolicy
import androidx.compose.ui.layout.MeasureResult
import androidx.compose.ui.layout.MeasureScope
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.constrainHeight
import androidx.compose.ui.unit.constrainWidth
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp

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
@Composable internal fun PayRow(r: Row, time: String, topLine: Boolean, bottomLine: Boolean, what: String? = null, order: Int = 0, onClick: (androidx.compose.ui.geometry.Rect) -> Unit) {
    val c = Look.colors; val into = r.direction == Dir.CREDIT
    val name = niceName(r.counterparty?.takeIf { it.isNotBlank() } ?: catName(r.category))
    val what = what ?: if (r.kind == Kind.REFUND) "Refund" else if (into) "Received" else catName(r.category)
    val turn = rememberEyeTurn(order)
    val sum = if (turn.hidden) (if (into) "+" else "") + HOME_MASK else (if (into) "+" else "") + moneyExact(r.amount)
    Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min).heightIn(min = 72.dp).growsFrom(onClick = onClick)
        .semantics(mergeDescendants = true) { contentDescription = "$name, $what, ${time}, " + (if (Privacy.hideBalance) "amount hidden" else sum) }, verticalAlignment = Alignment.CenterVertically) {
        Text(time, color = c.ink2, style = Look.text(13f, even = true), textAlign = TextAlign.End, maxLines = 1, softWrap = false, modifier = Modifier.width(64.dp).clearAndSetSemantics { })
        Spacer(Modifier.width(8.dp))
        Rail(Modifier, up = topLine, down = bottomLine)
        Spacer(Modifier.width(8.dp))
        Box(Modifier.size(44.dp).background(if (into) c.ink else c.chip, RoundedCornerShape(14.dp)), contentAlignment = Alignment.Center) {
            if (into) LineIcon(LineIcons.MONEY_IN, c.page, size = 16.dp)
            else Text(tileLetters(name), color = c.ink, style = Look.text(15f, FontWeight.SemiBold, Look.fonts.figure), maxLines = 1, modifier = Modifier.clearAndSetSemantics { })
        }
        Spacer(Modifier.width(8.dp))
        Column(Modifier.weight(1f).padding(vertical = 8.dp).clearAndSetSemantics { }) {
            WholeName(name, c.ink, Look.text(16f, FontWeight.SemiBold, line = 1.3.em))
            WholeName(what, c.ink2, Look.text(14f), Modifier.padding(top = 2.dp))
        }
        Spacer(Modifier.width(8.dp))
        Text(sum, color = if (into) c.moneyIn else c.ink, style = Look.text(16f, FontWeight.SemiBold, even = true), maxLines = 1, softWrap = false, modifier = turn.modifier.clearAndSetSemantics { })
    }
}

/**
 * A name beside an amount of any length: on one line, a little smaller when it nearly fits, else on two. Only a name too long for
 * two lines is cut.
 */
@Composable internal fun WholeName(text: String, color: Color, style: TextStyle, modifier: Modifier = Modifier) {
    val measurer = rememberTextMeasurer(24); var laid by remember { mutableStateOf<TextLayoutResult?>(null) }
    val policy = remember(text, style, measurer) {
        fun at(size: Float, lines: Int, width: Int) = measurer.measure(text, style.copy(fontSize = size.sp), TextOverflow.Ellipsis, maxLines = lines, constraints = Constraints(maxWidth = width))
        fun whole(r: TextLayoutResult) = !r.hasVisualOverflow && (r.lineCount < 2 || r.getLineEnd(0).let { it >= text.length || text[it - 1].isWhitespace() || text[it].isWhitespace() || text[it - 1] == '-' })
        val base = style.fontSize.value
        fun fit(width: Int): TextLayoutResult {
            for (less in 0..2) at(base - less, 1, width).let { if (!it.hasVisualOverflow) return it }
            for (less in 0..3) at(base - less, 2, width).let { if (whole(it)) return it }
            return at(base - 2, 2, width)
        }
        object : MeasurePolicy {
            override fun MeasureScope.measure(measurables: List<Measurable>, constraints: Constraints): MeasureResult {
                val r = fit(constraints.maxWidth); laid = r
                return layout(constraints.constrainWidth(r.size.width), constraints.constrainHeight(r.size.height)) { }
            }
            override fun IntrinsicMeasureScope.minIntrinsicHeight(measurables: List<IntrinsicMeasurable>, width: Int) = fit(width).size.height
            override fun IntrinsicMeasureScope.maxIntrinsicHeight(measurables: List<IntrinsicMeasurable>, width: Int) = fit(width).size.height
            override fun IntrinsicMeasureScope.minIntrinsicWidth(measurables: List<IntrinsicMeasurable>, height: Int) = 0
            override fun IntrinsicMeasureScope.maxIntrinsicWidth(measurables: List<IntrinsicMeasurable>, height: Int) = at(base, 1, Constraints.Infinity).size.width
        }
    }
    Layout({ }, modifier.drawBehind { laid?.let { drawText(it, color) } }, policy)
}

/** Between two rows: a day's name, or how long nothing happened. */
@Composable internal fun GapRow(day: String?, words: String?) {
    val c = Look.colors
    Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min).heightIn(min = 24.dp), verticalAlignment = Alignment.CenterVertically) {
        if (day != null) Text(day, color = c.ink2, style = Look.text(13f, FontWeight.Medium), textAlign = TextAlign.End, maxLines = 1, softWrap = false, modifier = Modifier.width(64.dp))
        else Text(words.orEmpty(), color = c.ink3, style = Look.text(13f), maxLines = 1, softWrap = false, modifier = Modifier.width(64.dp))
        Spacer(Modifier.width(8.dp))
        Rail(Modifier, up = true, down = true, solid = false, dot = false)
    }
}

