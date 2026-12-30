package com.koolicream.zelu

import androidx.compose.ui.layout.layout
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Color
import androidx.compose.foundation.selection.selectable
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

// One shared period for Home, Payments, Insights and Bills. It is AppState's existing `period` ("month", "3m", "6m",
// "year") and `month` ("2026-12"); nothing new is stored. A range always ends with the running month.

internal val InGold = Color(0xFFC8A04E)
internal val RevInk get() = if (ZTheme.dark) Color(0xFFF2F2F2) else Color(0xFF141414)

/** The revamp pages' plain grey for small words (the app's older grey has a green cast). */
internal val RevMuted get() = if (ZTheme.dark) Color(0xFFA3A3A3) else Color(0xFF6B6B6B)

internal object Period {
    private val SHORT = listOf("Jan", "Feb", "Mar", "Apr", "May", "Jun", "Jul", "Aug", "Sep", "Oct", "Nov", "Dec")
    fun short(m: String) = SHORT[m.substring(5, 7).toInt() - 1]
    fun isRange(p: String) = p == "3m" || p == "6m" || p == "year"
    /** The months in the period, oldest first. */
    fun months(p: String, month: String): List<String> {
        val now = Dates.todayMonth()
        return when (p) {
            "3m" -> Analytics.monthsUpTo(now, 3)
            "6m" -> Analytics.monthsUpTo(now, 6)
            "year" -> Analytics.monthsUpTo(now, now.substring(5, 7).toInt())
            else -> listOf(month)
        }
    }
    /** "Jul – Dec" for a range, the month's long name for a month. */
    fun name(p: String, month: String): String = months(p, month).let { m ->
        if (isRange(p)) short(m.first()) + " – " + short(m.last()) else Dates.monthLong(month)
    }
    // A range says its months on top ("Jul – Dec 2026", with both years when it crosses New Year) and how long it is under them.
    fun title(p: String, month: String) = if (isRange(p)) months(p, month).let { m ->
        if (m.size == 1) Dates.monthLong(m.first()) + " " + m.first().take(4)
        else if (m.first().take(4) == m.last().take(4)) short(m.first()) + " – " + short(m.last()) + " " + m.last().take(4)
        else short(m.first()) + " " + m.first().take(4) + " – " + short(m.last()) + " " + m.last().take(4)
    } else Dates.monthLong(month) + " " + month.take(4)
    fun subtitle(p: String, month: String): String = if (isRange(p)) months(p, month).size.let { n -> if (n == 1) "1 month, up to today" else "$n months, up to today" }
    else MonthCycle.range(month).let { (a, b) ->
        val end = if (month == Dates.todayMonth()) Dates.today() else b
        if (short(a) == short(end)) "${a.substring(8).toInt()} – ${end.substring(8).toInt()} ${short(end)}"
        else "${a.substring(8).toInt()} ${short(a)} – ${end.substring(8).toInt()} ${short(end)}"
    }
}

private object PerIc {
    val CaretDown by lazy { PhIcon(phVec("PerCaretDownT", "M208,96l-80,80L48,96Z"), phVec("PerCaretDownL", "M215.39,92.94A8,8,0,0,0,208,88H48a8,8,0,0,0-5.66,13.66l80,80a8,8,0,0,0,11.32,0l80-80A8,8,0,0,0,215.39,92.94ZM128,164.69,67.31,104H188.69Z")) }
}

/** Spending (less refunds tied to a purchase) between two dates, as Home counts it. */
internal fun spendBetween(rows: List<Row>, from: String, to: String): Double =
    Analytics.summarize(rows.filter { it.date in from..to }).spent

internal fun monthSpend(rows: List<Row>, month: String) = MonthCycle.range(month).let { spendBetween(rows, it.first, it.second) }

/** The rows that count as spending, honouring "Exclude EMI". */
internal fun spendRowsOf(s: AppState) = s.rows.filter { (it.kind == Kind.EXPENSE || Analytics.isPairedRefund(it)) && !(s.excludeEmi && it.category == "EMI") }

/** ₹45.6K, ₹2.99L: the short form the charts use. */
internal fun kMoney(v: Double) = when {
    // Crores as Cr, never "₹123.46L"; anything that would round to "₹100.0K" is already ₹1.00L.
    v >= 1e7 -> "₹" + String.format(java.util.Locale.US, "%.2f", v / 1e7) + "Cr"
    v >= 99_950 -> "₹" + String.format(java.util.Locale.US, "%.2f", v / 1e5) + "L"
    v >= 1e3 -> "₹" + String.format(java.util.Locale.US, "%.1f", v / 1e3) + "K"
    else -> money(v)
}

@Composable internal fun RoundIconButton(icon: PhIcon, label: String, enabled: Boolean, bare: Boolean = false, onClick: () -> Unit) {
    Box(Modifier.size(48.dp).alpha(if (enabled) 1f else 0.35f)
        .then(if (ZTheme.dark) Modifier else Modifier.softShadow(CircleShape, Triple(1f, 3f, 0.08f)))
        .clip(CircleShape).background(if (bare && !ZTheme.dark) Color.Transparent else ZColor.Card)
        .clickable(enabled = enabled, role = Role.Button) { onClick() }.semantics { contentDescription = label }, contentAlignment = Alignment.Center) {
        Icon(icon.tone, null, tint = RevInk.copy(alpha = 0.2f), modifier = Modifier.size(20.dp)); Icon(icon.line, null, tint = RevInk, modifier = Modifier.size(20.dp))
    }
}

/** A small grey arrow with no circle behind it. */
@Composable private fun PlainArrow(icon: PhIcon, label: String, enabled: Boolean, onClick: () -> Unit) =
    Box(Modifier.size(44.dp).alpha(if (enabled) 1f else 0.35f).clip(CircleShape).clickable(enabled = enabled, role = Role.Button) { onClick() }
        .semantics { contentDescription = label }, contentAlignment = Alignment.Center) { DuoIcon(icon, 16.dp, RevMuted) }

/** Arrows step the month; the title opens the period sheet. [bare] on Home: see-through arrows near the screen's edges, with room for their shadow. */
@Composable internal fun PeriodPicker(s: AppState, compact: Boolean = false, bare: Boolean = false) {
    val p = if (Period.isRange(s.period)) s.period else "month"
    val now = Dates.todayMonth()
    val first = remember(s.rows) { s.rows.minOfOrNull { it.date }?.let { MonthCycle.monthOf(it) } ?: now }
    var open by remember { mutableStateOf(false) }
    // Payments' one-row header, as in the design: plain grey arrows and the month with dots under it, the page's buttons beside
    // it. The year shows only when it isn't this one.
    if (compact) {
        Row(Modifier.fillMaxWidth().offset(x = (-12).dp), verticalAlignment = Alignment.CenterVertically) {
            PlainArrow(PhMore.CaretLeft, if (p == "month") "Previous month" else "Previous month, not available for ranges", p == "month" && s.month > first) { s.month = Dates.shiftMonth(s.month, -1); s.daySel = 0 }
            val label = if (p == "month") Dates.monthLong(s.month) + (if (s.month.take(4) != now.take(4)) " " + s.month.take(4) else "") else Period.title(p, s.month)
            val ink = ZColor.Ink
            Box(Modifier.weight(1f, fill = false).heightIn(min = 44.dp).clickable(role = Role.Button) { open = true }
                .semantics { contentDescription = "Change period, " + Period.title(p, s.month) }, contentAlignment = Alignment.Center) {
                FitText(label, ink, 15.sp, fontWeight = FontWeight.Bold, minScale = 0.6f, modifier = Modifier.drawBehind {
                    val w = 2.dp.toPx(); val y = size.height - 0.5.dp.toPx(); var x = 0f
                    while (x + w <= size.width) { drawRect(ink, androidx.compose.ui.geometry.Offset(x, y), androidx.compose.ui.geometry.Size(w, 1.5.dp.toPx())); x += w * 2 }
                })
            }
            PlainArrow(PhMore.CaretRight, if (p == "month") "Next month" else "Next month, not available for ranges", p == "month" && s.month < now) { s.month = Dates.shiftMonth(s.month, 1); s.daySel = 0 }
        }
        if (open) PeriodSheet(s, p) { open = false }
        return
    }
    Row(if (bare) Modifier.layout { m, c -> val e = 12.dp.roundToPx(); val pl = m.measure(c.copy(minWidth = c.maxWidth + e * 2, maxWidth = c.maxWidth + e * 2)); layout(c.maxWidth, pl.height) { pl.place(-e, 0) } }
        else Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        RoundIconButton(PhMore.CaretLeft, if (p == "month") "Previous month" else "Previous month, not available for ranges", p == "month" && s.month > first, bare) { s.month = Dates.shiftMonth(s.month, -1); s.daySel = 0 }
        Column(Modifier.weight(1f).heightIn(min = 48.dp).clip(RoundedCornerShape(12.dp)).clickable(role = Role.Button) { open = true }
            .semantics { contentDescription = "Change period, " + Period.title(p, s.month) }, horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
            Text(Period.title(p, s.month), color = ZColor.Ink, fontSize = 18.sp, fontWeight = FontWeight.SemiBold, letterSpacing = (-0.36).sp)
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(Period.subtitle(p, s.month), color = RevMuted, fontSize = 13.sp)
                Spacer(Modifier.width(4.dp))
                Box(Modifier.size(14.dp)) {
                    Icon(PerIc.CaretDown.tone, null, tint = RevMuted.copy(alpha = 0.2f), modifier = Modifier.size(14.dp))
                    Icon(PerIc.CaretDown.line, null, tint = RevMuted, modifier = Modifier.size(14.dp))
                }
            }
        }
        RoundIconButton(PhMore.CaretRight, if (p == "month") "Next month" else "Next month, not available for ranges", p == "month" && s.month < now, bare) { s.month = Dates.shiftMonth(s.month, 1); s.daySel = 0 }
    }
    if (open) PeriodSheet(s, p) { open = false }
}

// The design's period sheet: a year switch, a Month / 3 months / 6 months / Year bar, and tiles with each month's spending,
// a small bar, red when the month is over your usual, and a "Now" tag on the running month. Any month of any year is one
// tap away (before, last March took nine presses of the arrow). A range always ends with the running month, so the range
// bars offer that one range, with its total.
@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable private fun PeriodSheet(s: AppState, p: String, close: () -> Unit) {
    val now = Dates.todayMonth()
    val first = remember(s.rows) { s.rows.minOfOrNull { it.date }?.let { MonthCycle.monthOf(it) } ?: now }
    val firstYear = first.take(4).toInt(); val nowYear = now.take(4).toInt()
    var year by remember { mutableIntStateOf((if (p == "month") s.month else now).take(4).toInt()) }
    var range by remember { mutableStateOf(p) }
    val spendRows = remember(s.rows, s.excludeEmi) { spendRowsOf(s) }
    // Your usual month: the average of the last twelve finished months that have any spending.
    val usual = remember(spendRows, now) {
        val v = Analytics.monthsUpTo(Dates.shiftMonth(now, -1), 12).map { monthSpend(spendRows, it) }.filter { it > 0 }
        if (v.isEmpty()) 0.0 else v.average()
    }
    ZSheet(close) {
        Column(Modifier.padding(horizontal = 16.dp).padding(bottom = 28.dp)) {
            Row(Modifier.fillMaxWidth().padding(bottom = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                RoundIconButton(PhMore.CaretLeft, "Previous year", range == "month" && year > firstYear) { year-- }
                Text(year.toString(), color = ZColor.Ink, fontSize = 22.sp, fontWeight = FontWeight.Bold,
                    textAlign = androidx.compose.ui.text.style.TextAlign.Center, modifier = Modifier.weight(1f))
                RoundIconButton(PhMore.CaretRight, "Next year", range == "month" && year < nowYear) { year++ }
            }
            // Range bar: one white pill on a soft track.
            Row(Modifier.fillMaxWidth().padding(bottom = 12.dp).clip(RoundedCornerShape(12.dp))
                .background(ZColor.Ink.copy(alpha = 0.05f)).padding(3.dp)) {
                listOf("month" to "Month", "3m" to "3 months", "6m" to "6 months", "year" to "Year").forEach { (k, v) ->
                    val on = k == range
                    Box(Modifier.weight(1f).heightIn(min = 40.dp).clip(RoundedCornerShape(10.dp))
                        .background(if (on) ZColor.Card else Color.Transparent)
                        .choice(on) { range = k; if (k != "month") year = nowYear }, contentAlignment = Alignment.Center) {
                        Text(v, color = if (on) ZColor.Ink else RevMuted, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
                    }
                }
            }
            class Tile(val label: String, val month: String, val amount: Double, val months: Int, val enabled: Boolean, val selected: Boolean, val isNow: Boolean)
            val tiles = remember(range, year, spendRows, s.month, p) {
                if (range == "month") (1..12).map { m ->
                    val key = "%04d-%02d".format(year, m)
                    Tile(Period.short(key), key, monthSpend(spendRows, key), 1, key in first..now, p == "month" && key == s.month, key == now)
                } else {
                    val ms = Period.months(range, now)
                    val label = if (range == "year") now.take(4) else Period.short(ms.first()) + " – " + Period.short(ms.last())
                    listOf(Tile(label, now, ms.sumOf { monthSpend(spendRows, it) }, ms.size, true, p == range, true))
                }
            }
            val cols = if (range == "month") 3 else 1
            val max = (tiles.maxOfOrNull { it.amount } ?: 0.0).coerceAtLeast(1.0)
            tiles.chunked(cols).forEach { line ->
                Row(Modifier.fillMaxWidth().padding(bottom = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    line.forEach { t ->
                        val over = usual > 0 && t.amount > usual * t.months * 1.1
                        val inRange = range != "month" || (p != "month" && t.month in Period.months(p, now))
                        Column(Modifier.weight(1f).heightIn(min = if (cols == 1) 88.dp else 76.dp).alpha(if (t.enabled) 1f else 0.35f)
                            .clip(RoundedCornerShape(16.dp))
                            .background(when { t.selected -> ZColor.Ink.copy(alpha = 0.10f); range != "month" && inRange -> InGold.copy(alpha = 0.14f)
                                else -> ZColor.Ink.copy(alpha = 0.04f) })
                            .selectable(selected = t.selected, enabled = t.enabled, role = Role.RadioButton) {
                                if (range == "month") { s.period = "month"; s.month = t.month } else { s.period = range; s.month = now }
                                s.daySel = 0; close()
                            }
                            .semantics { contentDescription = t.label + ", " + money(t.amount) + (if (over) ", over your usual" else "") + (if (t.selected) ", selected" else "") }
                            .padding(horizontal = 12.dp, vertical = 10.dp)) {
                            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                                Text(t.label, color = RevMuted, fontSize = 13.sp, fontWeight = FontWeight.Medium, modifier = Modifier.weight(1f), maxLines = 1)
                                if (t.isNow) Text("Now", color = ZColor.AmberInk, fontSize = 11.sp, fontWeight = FontWeight.SemiBold,
                                    modifier = Modifier.clip(RoundedCornerShape(8.dp)).background(InGold.copy(alpha = 0.18f)).padding(horizontal = 6.dp, vertical = 2.dp))
                            }
                            Text(kMoney(t.amount), color = ZColor.Ink, fontSize = if (cols == 1) 24.sp else 16.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
                                            Spacer(Modifier.height(8.dp))
                            Box(Modifier.fillMaxWidth().height(4.dp).clip(RoundedCornerShape(2.dp)).background(ZColor.Ink.copy(alpha = 0.08f))) {
                                Box(Modifier.fillMaxWidth((t.amount / max).toFloat().coerceIn(0f, 1f)).fillMaxHeight().clip(RoundedCornerShape(2.dp))
                                    .background(if (over) ZColor.Warn else ZColor.Ink.copy(alpha = 0.35f)))
                            }
                        }
                    }
                    repeat(cols - line.size) { Spacer(Modifier.weight(1f)) }
                }
            }
            if (usual > 0) Row(Modifier.padding(top = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(10.dp).clip(RoundedCornerShape(3.dp)).background(ZColor.Warn))
                Spacer(Modifier.width(6.dp))
                Text("Over your usual " + kMoney(usual) + " a month", color = RevMuted, fontSize = 12.sp)
            }
        }
    }
}
