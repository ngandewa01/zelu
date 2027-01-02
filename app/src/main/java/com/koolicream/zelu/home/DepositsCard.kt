package com.koolicream.zelu

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp

// Fixed and recurring deposits on Home: the last card of the accounts row, and the small page it opens (the sums are in rules/Deposits.kt).

/** A safe with its dial: money kept for a while. */
internal const val SAFE = "M4 4h16v15H4zM12 8.5a3 3 0 1 1 0 6 3 3 0 0 1 0-6zM12 11.5h.01M6 19v2M18 19v2"

/** What the deposits card and page say, worked out once. */
internal class DepositsView(val list: List<Deposit>, today: String) {
    val worth = list.sumOf { it.worth }; val putIn = list.sumOf { it.putIn }
    val estimated = list.any { it.estimated }
    val fixed = list.count { !it.recurring }; val recurring = list.size - fixed
    /** "2 fixed, 1 recurring". */
    val kinds: String = listOfNotNull(if (fixed > 0) "$fixed fixed" else null, if (recurring > 0) "$recurring recurring" else null).joinToString(", ")
    val next: Deposit? = list.firstOrNull { (it.daysLeft(today) ?: -1) >= 0 }
}

/** The card's last line: the next deposit to mature and what it pays then; without a date, what the figure is. */
internal fun depositsFoot(v: DepositsView, today: String, money: (Long) -> String): String = v.next?.let { d ->
    "Next matures " + Deposits.whenWords(d.maturesOn!!, today) + (d.atMaturity?.let { ", " + money(it) } ?: "")
} ?: if (v.estimated) "Put in " + money(v.putIn) else "Put in so far"

/** The last card of Home's accounts row, as high as the bank cards, with their perforated edge and fine rings. */
@Composable internal fun DepositLeaf(v: DepositsView, today: String, footLines: Int, modifier: Modifier, onClick: (Rect) -> Unit) {
    val c = Look.colors; val shape = RoundedCornerShape(24.dp); val trace = c.ink.copy(alpha = 0.10f)
    val turn = rememberEyeTurn(8)
    val sum = if (turn.hidden) HOME_MASK else money(v.worth / 100.0)
    val foot = depositsFoot(v, today) { if (Privacy.hideBalance) HOME_MASK else money(it / 100.0) }
    val big = (LocalConfiguration.current.screenWidthDp * 0.076f).coerceIn(26f, 30f)
    Box(modifier.heightIn(min = 158.dp).growsFrom(0.98f, onClick = onClick).testTag("home-deposits").semantics(mergeDescendants = true) {
            contentDescription = "Deposits, " + v.kinds + ", " + (if (Privacy.hideBalance) "amount hidden" else (if (v.estimated) "worth about " else "") + sum) + ", $foot" }
        .raised(shape, c.mid, c.card)
        .drawBehind {
            val px = 1.dp.toPx()
            drawLine(trace, Offset(15 * px, 16 * px), Offset(15 * px, size.height - 16 * px), 2 * px, pathEffect = PathEffect.dashPathEffect(floatArrayOf(4 * px, 5 * px)))
            val centre = Offset(size.width - 60 * px, 60 * px)
            for (k in 0..11) { val r = 7.5f + 8 * k; val fade = (1f - (r - 42.4f) / 56.6f).coerceIn(0f, 1f); if (fade > 0f) drawCircle(trace, r * px, centre, 0.55f * fade, Stroke(px)) }
        }.padding(start = 32.dp, top = 16.dp, end = 16.dp, bottom = 16.dp)) {
        Column(Modifier.clearAndSetSemantics { }) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Top) {
                Column(Modifier.weight(1f)) {
                    Text("Deposits", color = c.ink, style = Look.text(16f, FontWeight.SemiBold), maxLines = 1)
                    Text(v.kinds, color = c.ink2, style = Look.text(13f), maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 2.dp))
                }
                Spacer(Modifier.width(8.dp))
                Box(Modifier.size(36.dp).background(c.chip, RoundedCornerShape(12.dp)), contentAlignment = Alignment.Center) { LineIcon(SAFE, c.ink, size = 20.dp) }
            }
            Spacer(Modifier.height(24.dp))
            Row {
                if (v.estimated) Text("about", color = c.ink2, style = Look.text(big * 0.46f, FontWeight.Medium), maxLines = 1, softWrap = false, modifier = Modifier.alignByBaseline().padding(end = 6.dp))
                FitText(sum, c.ink, big.sp, style = Look.text(big, FontWeight.SemiBold, Look.fonts.figure, spacing = (-0.01f).em), minScale = 0.5f, modifier = Modifier.alignByBaseline().weight(1f, fill = false).then(turn.modifier))
            }
            Text(evenAmounts(foot), color = c.ink2, style = Look.text(13f), minLines = footLines, maxLines = 2, modifier = Modifier.padding(top = 12.dp))
        }
    }
}

/** The page the card opens: the total, then each deposit with what it is worth, how far it has run and when it matures. */
@Composable internal fun RowPageScope.DepositsContent(s: AppState, v: DepositsView, today: String) {
    val c = Look.colors; val hide = Privacy.hideBalance
    fun sum(p: Long) = if (hide) HOME_MASK else money(p / 100.0)
    PageTitle("Deposits", v.kinds, Modifier.rises(0)) { PageTile(SAFE, 56.dp) }
    val facts = buildList {
        add((if (v.estimated) "Worth today" else "Put in") to sum(v.worth))
        if (v.estimated) add("Interest so far" to sum(v.worth - v.putIn))
        v.next?.let { add("Next matures" to shortDay(it.maturesOn!!)) }
        if (size < 3) add("Deposits" to "${v.list.size}")
    }
    ThreeFigures(facts, Modifier.rises(1).padding(top = 24.dp))
    v.list.forEachIndexed { n, d -> DepositCard(s, d, today, Modifier.rises(2 + minOf(n, 3)).padding(top = if (n == 0) 24.dp else 12.dp)) }
    Text(if (v.estimated) "Worth today counts the interest earned so far, from the rate or the maturity amount in your bank\u2019s messages." else "Zelu counts what you put in. The bank\u2019s messages don\u2019t say the rate yet.",
        color = c.ink3, style = Look.text(13f), modifier = Modifier.rises(6).padding(top = 16.dp, start = 4.dp, end = 4.dp))
}

private val MONTH3 = listOf("Jan", "Feb", "Mar", "Apr", "May", "Jun", "Jul", "Aug", "Sep", "Oct", "Nov", "Dec")
/** "12 Feb", with the year when it isn't this one. */
private fun shortDay(date: String): String {
    val c = Dates.parse(date); val y = c.get(java.util.Calendar.YEAR)
    return c.get(java.util.Calendar.DAY_OF_MONTH).toString() + " " + MONTH3[c.get(java.util.Calendar.MONTH)] + if (y.toString() != Dates.today().take(4)) " " + (y % 100).toString().padStart(2, '0').let { "’$it" } else ""
}

/** One deposit: its bank and number, what it is worth, a line from the day it began to the day it matures, and what it has had. */
@Composable private fun DepositCard(s: AppState, d: Deposit, today: String, modifier: Modifier) {
    val c = Look.colors; val hide = Privacy.hideBalance
    fun sum(p: Long) = if (hide) HOME_MASK else moneyExact(p / 100.0)
    val turn = rememberEyeTurn(3)
    Column(modifier.fillMaxWidth().raised(RoundedCornerShape(24.dp), c.low, c.card).padding(16.dp).testTag("deposit-card")) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (d.bank != null) AcctLogo(d.bank + " " + (d.digits ?: "0000"), 40)
            else Box(Modifier.size(40.dp).background(c.chip, RoundedCornerShape(12.dp)), contentAlignment = Alignment.Center) { LineIcon(SAFE, c.ink, size = 20.dp) }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(d.name, color = c.ink, style = Look.text(16f, FontWeight.SemiBold), maxLines = 1, overflow = TextOverflow.Ellipsis)
                val sub = listOfNotNull(d.digits?.let { "••\u00A0$it" }, d.rate?.let { pct(it) + " a year" }).joinToString(" · ")
                if (sub.isNotEmpty()) Text(sub, color = c.ink2, style = Look.text(13f), maxLines = 1, modifier = Modifier.padding(top = 2.dp))
            }
        }
        Row(Modifier.padding(top = 16.dp)) {
            if (d.estimated) Text("about", color = c.ink2, style = Look.text(12f, FontWeight.Medium), maxLines = 1, softWrap = false, modifier = Modifier.alignByBaseline().padding(end = 6.dp))
            Text(if (turn.hidden) HOME_MASK else moneyExact(d.worth / 100.0), color = c.ink, style = Look.text(26f, FontWeight.SemiBold, Look.fonts.figure, spacing = (-0.01f).em, even = true), maxLines = 1, softWrap = false,
                modifier = Modifier.alignByBaseline().then(turn.modifier))
        }
        // How far it has run: from the day it began to the day it matures, today marked by where the fill stops.
        val since = d.since; val end = d.maturesOn
        if (since != null && end != null) {
            val all = Dates.daysBetween(since, end).coerceAtLeast(1); val gone = (Dates.daysBetween(since, today).toFloat() / all).coerceIn(0f, 1f)
            Box(Modifier.padding(top = 16.dp).fillMaxWidth().height(6.dp).clip(RoundedCornerShape(3.dp)).background(c.chip).clearAndSetSemantics { }) {
                BoxWithConstraints(Modifier.fillMaxWidth()) { Box(Modifier.width(maxWidth * gone).height(6.dp).clip(RoundedCornerShape(3.dp)).background(c.ink)) }
            }
            Row(Modifier.fillMaxWidth().padding(top = 8.dp)) {
                Text(Deposits.longDay(since), color = c.ink2, style = Look.text(13f), modifier = Modifier.weight(1f), maxLines = 1)
                val left = d.daysLeft(today) ?: 0
                Text(if (left < 0) "Matured " + Deposits.longDay(end) else "Matures " + Deposits.whenWords(end, today), color = if (left in 0..14) c.ink else c.ink2,
                    style = Look.text(13f, if (left in 0..14) FontWeight.SemiBold else FontWeight.Normal), maxLines = 1)
            }
        }
        val line = buildList {
            if (d.recurring) { d.instalment?.let { add(sum(it) + " a month") }; if (d.paid > 0) add(plural(d.paid, "instalment", "instalments") + " paid") }
            add(sum(d.putIn) + " put in")
            d.atMaturity?.let { add(sum(it) + " at maturity") }
            if (end == null) add("maturity date not in your messages")
        }
        Text(evenAmounts(line.joinToString(" · ").replaceFirstChar { it.uppercase() }), color = c.ink2, style = Look.text(14f, line = 1.4.em), modifier = Modifier.padding(top = 12.dp))
        // The newest payment into it opens, to check what Zelu read.
        d.rows.firstOrNull()?.let { r ->
            Row(Modifier.padding(top = 8.dp).heightIn(min = 44.dp).growsFrom(0.98f, label = "Last payment into it") { at -> s.openPayment(r, at) }, verticalAlignment = Alignment.CenterVertically) {
                Text("Last paid in " + dayMonth(r.date), color = c.ink, style = Look.text(14f, FontWeight.SemiBold))
                Spacer(Modifier.width(4.dp)); LineIcon(LineIcons.RIGHT, c.ink3, size = 16.dp)
            }
        }
    }
}

private fun pct(r: Double): String = (if (r % 1.0 == 0.0) r.toInt().toString() else String.format(java.util.Locale.US, "%.2f", r).trimEnd('0').trimEnd('.')) + "%"

