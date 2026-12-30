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
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em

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
@Composable internal fun PayRow(r: Row, time: String, topLine: Boolean, bottomLine: Boolean, what: String? = null, order: Int = 0, onClick: () -> Unit) {
    val c = Look.colors; val into = r.direction == Dir.CREDIT
    val name = niceName(r.counterparty?.takeIf { it.isNotBlank() } ?: catName(r.category))
    val what = what ?: if (r.kind == Kind.REFUND) "Refund" else if (into) "Received" else catName(r.category)
    val turn = rememberEyeTurn(order)
    val sum = if (turn.hidden) (if (into) "+" else "") + HOME_MASK else (if (into) "+" else "") + moneyExact(r.amount)
    // On a narrow phone a long name takes a second line instead of being cut.
    val lines = if (LocalConfiguration.current.screenWidthDp < 350) 2 else 1
    Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min).heightIn(min = 72.dp).pressable(0.985f, onClick = onClick)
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
            Text(name, color = c.ink, style = Look.text(16f, FontWeight.SemiBold, line = 1.3.em), maxLines = lines, overflow = TextOverflow.Ellipsis)
            Text(what, color = c.ink2, style = Look.text(14f), maxLines = lines, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 2.dp))
        }
        Spacer(Modifier.width(8.dp))
        Text(sum, color = if (into) c.moneyIn else c.ink, style = Look.text(16f, FontWeight.SemiBold, even = true), maxLines = 1, softWrap = false, modifier = turn.modifier.clearAndSetSemantics { })
    }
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

