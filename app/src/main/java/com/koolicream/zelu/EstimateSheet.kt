package com.koolicream.zelu

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

// The month-end estimate, opened from the pace line: the rounded estimate and its likely range, where the budget sits,
// how far off it usually is, and the parts it is made of. ⓘ opens how each part is worked out.
@OptIn(ExperimentalLayoutApi::class)
@Composable internal fun EstimateSheet(r: Forecast.Result, shown: Double, step: Double, budget: Double, spent: Double, bills: Double,
                                       spentDays: Int, month: String, onDismiss: () -> Unit, onBudget: () -> Unit, onHow: () -> Unit) {
    val low = Forecast.round(r.low, step); val high = Forecast.round(r.high, step)
    val (from, to) = MonthCycle.range(month)
    AlertDialog(onDismissRequest = onDismiss, containerColor = ZColor.Card, shape = zRound(20.dp), tonalElevation = 0.dp,
        title = { Column {
            Text(stringResource(R.string.est_head, prettyDate(from), prettyDate(to)), color = ZColor.Muted, fontSize = 13.sp)
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("≈ " + money(shown), fontFamily = ZStyle.num, color = ZColor.Ink, fontSize = 32.sp, fontWeight = FontWeight.SemiBold,
                    maxLines = 1, softWrap = false, modifier = Modifier.weight(1f))
                Spacer(Modifier.width(8.dp))
                Box(Modifier.size(32.dp).clip(CircleShape).clickable(onClick = onHow).spoken(stringResource(R.string.estimate_how_title)),
                    contentAlignment = Alignment.Center) {
                    Box(Modifier.size(24.dp).border(1.5.dp, ZColor.Accent, CircleShape), contentAlignment = Alignment.Center) {
                        Text("i", color = ZColor.Accent, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, fontStyle = FontStyle.Italic, modifier = Unspoken)
                    }
                }
            }
        } },
        text = { Column(Modifier.verticalScroll(rememberScrollState())) {
            Text(stringResource(if (r.rough) R.string.est_range_rough else R.string.est_range, money(low), money(high)), color = ZColor.Muted, fontSize = 13.sp)
            if (budget > 0) RangeStrip(budget, low, high, shown)
            val over = shown - budget
            val within = r.within
            if (budget > 0 || within != null) FlowRow(Modifier.padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (budget > 0) Tag(stringResource(if (over > 0) R.string.est_over else R.string.est_under, money(Forecast.round(abs(over), step))),
                    if (over > 0) ZColor.Warn else ZColor.Income, if (over > 0) ZColor.WarnSoft else ZColor.IncomeSoft)
                if (within != null) Tag(stringResource(R.string.est_tested, r.misses.size, within), ZColor.Income, ZColor.IncomeSoft)
            }
            if (r.rough) { Spacer(Modifier.height(8.dp)); MutedText(stringResource(R.string.est_rough_note, r.historyDays), 12) }

            // One bar split into the parts below, in their colours.
            val comeColor = ZColor.InkSoft.copy(alpha = 0.55f)
            val parts = listOf(spent to ZColor.Ink, bills + r.comeTotal to comeColor, r.everyday to ZColor.Accent).filter { it.first > 0 }
            Row(Modifier.padding(top = 16.dp, bottom = 8.dp).fillMaxWidth().height(8.dp).clip(zRound(4.dp)), horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                parts.forEach { (v, c) -> Box(Modifier.weight(v.toFloat()).fillMaxHeight().background(c)) }
            }

            Part(ZColor.Ink, stringResource(R.string.est_spent), stringResource(R.string.est_days, spentDays), money(spent))
            if (bills > 0) Part(comeColor, stringResource(R.string.estimate_bills), null, "+ " + money(bills))
            if (r.come.isNotEmpty()) {
                var open by remember { mutableStateOf(false) }
                Part(comeColor, stringResource(R.string.est_come),
                    if (r.come.size == 1) stringResource(R.string.est_come_one) else stringResource(R.string.est_come_n, r.come.size),
                    "+ " + money(r.comeTotal), open) { open = !open }
                if (open) Inset { r.come.forEach { c ->
                    InsetRow(niceName(c.name), stringResource(R.string.est_usually, MonthCycle.ord(c.date.substring(8, 10).toInt())), money(c.amount))
                } }
            }
            var openDays by remember { mutableStateOf(false) }
            val left = r.days.sumOf { it.count }
            Part(ZColor.Accent, stringResource(R.string.est_everyday), stringResource(R.string.est_everyday_sub, left), "+ " + money(r.everyday), openDays, ZColor.Accent) { openDays = !openDays }
            if (openDays) Inset {
                val names = java.text.DateFormatSymbols.getInstance().shortWeekdays
                if (r.todayPart >= 1) InsetRow(stringResource(R.string.est_today), stringResource(R.string.est_today_sub), money(r.todayPart))
                r.days.forEach { d -> InsetRow(names[d.weekday], stringResource(R.string.est_weekday_sub, d.count, money(d.usual)), money(d.count * d.usual)) }
            }
            Box(Modifier.fillMaxWidth().padding(vertical = 4.dp).height(1.dp).background(ZColor.Line))
            Row(Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
                Text(stringResource(R.string.estimate_total), color = ZColor.Ink, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                Text("≈ " + money(shown), fontFamily = ZStyle.num, color = ZColor.Ink, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
            }
            // Big one-offs aren't in the estimate: how often a month had one, and where the month would end if one came.
            if (r.oneOffMonths > 0) Row(Modifier.padding(vertical = 8.dp).fillMaxWidth().clip(zRound(12.dp)).background(ZColor.Tile)
                .padding(horizontal = 12.dp, vertical = 10.dp)) {
                Box(Modifier.size(22.dp).clip(CircleShape).background(ZColor.AmberSoft), contentAlignment = Alignment.Center) {
                    Text("!", color = ZColor.AmberInk, fontSize = 13.sp, fontWeight = FontWeight.Bold, modifier = Unspoken)
                }
                Spacer(Modifier.width(10.dp))
                Column(Modifier.weight(1f)) {
                    Text(stringResource(R.string.est_risk_title), color = ZColor.Ink, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                    Text(stringResource(R.string.est_risk_body, r.oneOffMonths, r.oneOffOf, money(Forecast.round(r.oneOffTypical, 1000.0)),
                        money(Forecast.round(shown + r.oneOffTypical, step))), color = ZColor.Ink, fontSize = 13.sp, lineHeight = 18.sp)
                    // "See them": the payments themselves, newest first. Tap one to change its category.
                    var seeBig by remember { mutableStateOf(false) }
                    if (r.oneOffRows.isNotEmpty()) Text(stringResource(R.string.est_risk_see) + if (seeBig) "  ▴" else "  ▾", color = ZColor.Accent,
                        fontSize = 13.sp, fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.padding(top = 4.dp).clip(zRound(8.dp)).clickable { seeBig = !seeBig }.padding(vertical = 6.dp))
                    val app = RowOpen.app
                    var sorting by remember { mutableStateOf<Row?>(null) }
                    if (seeBig) r.oneOffRows.forEach { t ->
                        val unknown = t.category == "Unknown"
                        Row(Modifier.fillMaxWidth().clip(zRound(8.dp)).then(if (app != null) Modifier.clickable { sorting = t } else Modifier)
                            .padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text(rowTitle(t), color = ZColor.Ink, fontSize = 13.sp, maxLines = 1)
                                Text(prettyDate(t.date) + " · " + (if (unknown) stringResource(R.string.unknown_label) else t.category),
                                    color = if (unknown) ZColor.Warn else ZColor.Muted, fontSize = 12.sp, maxLines = 1)
                            }
                            Text(money(t.amount), fontFamily = ZStyle.num, color = ZColor.Ink, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                        }
                    }
                    sorting?.let { t -> if (app != null) QuickCategoryDialog(t, { payee, id, kind, cat -> app.decide(id, kind, cat, payee, true) },
                        { cb -> app.newCatCallback = cb }) { sorting = null } }
                }
            }
            Spacer(Modifier.height(4.dp))
            MutedText(stringResource(R.string.est_note), 12)
        } },
        confirmButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.ok_word), color = ZColor.Accent, fontWeight = FontWeight.SemiBold) } },
        dismissButton = { TextButton(onClick = onBudget) {
            Text(stringResource(if (budget > 0) R.string.estimate_change_budget else R.string.set_budget_action), color = ZColor.Muted) } })
}

private fun abs(v: Double) = kotlin.math.abs(v)

// Where the budget sits against the likely range: a thin track, the range as a soft band, the estimate as a tick and
// the budget as a red tick.
@Composable private fun RangeStrip(budget: Double, low: Double, high: Double, shown: Double) {
    val lo = minOf(budget, low) * 0.97; val hi = maxOf(budget, high) * 1.03
    val accent = ZColor.Accent; val line = ZColor.Line; val warn = ZColor.Warn
    Canvas(Modifier.padding(top = 8.dp).fillMaxWidth().height(24.dp).then(Unspoken)) {
        fun x(v: Double) = ((v - lo) / (hi - lo)).toFloat().coerceIn(0f, 1f) * size.width
        val mid = size.height / 2
        drawRoundRect(line, Offset(0f, mid - 1.dp.toPx()), Size(size.width, 2.dp.toPx()), CornerRadius(1.dp.toPx()))
        drawRoundRect(accent.copy(alpha = 0.25f), Offset(x(low), mid - 4.dp.toPx()), Size(x(high) - x(low), 8.dp.toPx()), CornerRadius(4.dp.toPx()))
        drawRect(accent, Offset(x(shown) - 1.dp.toPx(), mid - 8.dp.toPx()), Size(2.dp.toPx(), 16.dp.toPx()))
        drawRect(warn, Offset(x(budget) - 1.dp.toPx(), mid - 10.dp.toPx()), Size(2.dp.toPx(), 20.dp.toPx()))
    }
    Row(Modifier.fillMaxWidth()) {
        Text(stringResource(R.string.est_band_budget, money(budget)), color = ZColor.Muted, fontSize = 11.sp, modifier = Modifier.weight(1f))
        if (high - shown > (shown - low) * 1.2) Text(stringResource(R.string.est_band_lean), color = ZColor.Muted, fontSize = 11.sp)
    }
}

@Composable private fun Tag(text: String, ink: Color, fill: Color) {
    Text(text, color = ink, fontSize = 12.sp, fontWeight = FontWeight.SemiBold,
        modifier = Modifier.clip(zRound(12.dp)).background(fill).padding(horizontal = 10.dp, vertical = 4.dp))
}

// One part of the estimate: a dot in its bar colour, a name, a muted note and the amount. Tappable parts fold open.
@Composable private fun Part(dot: Color, name: String, sub: String?, value: String, open: Boolean? = null, valueColor: Color = ZColor.Ink, onClick: (() -> Unit)? = null) {
    Row(Modifier.fillMaxWidth().clip(zRound(8.dp)).then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier).padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(8.dp).clip(CircleShape).background(dot))
        Spacer(Modifier.width(8.dp))
        // The name and its note wrap under each other when the row is narrow; the amount always shows in full.
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(name, color = ZColor.Ink, fontSize = 14.sp, maxLines = 1)
                if (open != null) { Spacer(Modifier.width(4.dp)); Text(if (open) "▴" else "▾", color = ZColor.Muted, fontSize = 11.sp, modifier = Unspoken) }
            }
            if (sub != null) Text(sub, color = ZColor.Muted, fontSize = 12.sp, maxLines = 1)
        }
        Spacer(Modifier.width(8.dp))
        Text(value, fontFamily = ZStyle.num, color = valueColor, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
    }
}

@Composable private fun Inset(content: @Composable () -> Unit) {
    Column(Modifier.fillMaxWidth().padding(bottom = 8.dp).clip(zRound(12.dp)).background(ZColor.Tile).padding(horizontal = 12.dp, vertical = 6.dp)) { content() }
}

@Composable private fun InsetRow(name: String, sub: String, value: String) {
    Row(Modifier.fillMaxWidth().padding(vertical = 3.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(name, color = ZColor.Ink, fontSize = 13.sp, maxLines = 1)
        Spacer(Modifier.width(6.dp))
        Text(sub, color = ZColor.Muted, fontSize = 13.sp, maxLines = 1, modifier = Modifier.weight(1f))
        Text(value, fontFamily = ZStyle.num, color = ZColor.Ink, fontSize = 13.sp)
    }
}

// How the estimate is worked out: the steps in plain words, the normal day and one weekday's nudge, and how far off
// the estimate was on each past month it was replayed on.
@Composable internal fun EstimateHowSheet(r: Forecast.Result, onDismiss: () -> Unit) {
    AlertDialog(onDismissRequest = onDismiss, containerColor = ZColor.Card, shape = zRound(20.dp), tonalElevation = 0.dp,
        title = { Text(stringResource(R.string.estimate_how_title), color = ZColor.Ink, fontWeight = FontWeight.SemiBold) },
        text = { Column(Modifier.verticalScroll(rememberScrollState())) {
            listOf(R.string.est_how_1, R.string.est_how_2, R.string.est_how_3, R.string.est_how_4, R.string.est_how_5, R.string.est_how_6).forEachIndexed { i, res ->
                Row(Modifier.padding(vertical = 3.dp)) {
                    Text("${i + 1}.", color = ZColor.Ink, fontSize = 13.sp, modifier = Modifier.width(20.dp))
                    Text(stringResource(res), color = ZColor.Ink, fontSize = 13.sp, lineHeight = 18.sp)
                }
            }
            Spacer(Modifier.height(8.dp))
            Inset {
                InsetRow(stringResource(R.string.est_how_normal), "", money(r.normalDay))
                val names = java.text.DateFormatSymbols.getInstance().weekdays
                r.days.firstOrNull()?.let { d ->
                    val pct = Math.round(((r.weekdayLift[d.weekday] ?: 1.0) - 1) * 100).toInt()
                    InsetRow(names[d.weekday], if (pct >= 0) stringResource(R.string.est_how_lift_up, pct) else stringResource(R.string.est_how_lift_down, -pct), money(d.usual))
                }
            }
            if (r.checks.isNotEmpty()) {
                Spacer(Modifier.height(8.dp))
                MutedText(stringResource(R.string.est_how_chart, r.days.sumOf { it.count }), 12)
                // Each month is a button: tap it to see the guess, what really happened and the biggest payments.
                var sel by remember { mutableStateOf(r.checks.indices.maxBy { r.checks[it].miss }) }
                val top = maxOf(r.checks.maxOf { it.miss }, 0.05)
                Row(Modifier.padding(top = 8.dp).fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    r.checks.forEachIndexed { i, c ->
                        val on = i == sel
                        val label = Dates.monthLabel(c.month).take(3)
                        Column(Modifier.weight(1f).clip(zRound(6.dp)).clickable { sel = i }.spoken(label + ", " + Math.round(c.miss * 100) + "%"),
                            horizontalAlignment = Alignment.CenterHorizontally) {
                            Box(Modifier.fillMaxWidth().height(64.dp), contentAlignment = Alignment.BottomCenter) {
                                Box(Modifier.fillMaxWidth().fillMaxHeight((c.miss / top).toFloat().coerceIn(0.04f, 1f)).clip(zRound(4.dp))
                                    .background(ZColor.Income.copy(alpha = if (on) 1f else 0.5f)))
                            }
                            Text(label + "\n" + Math.round(c.miss * 100) + "%", color = if (on) ZColor.Ink else ZColor.Muted, fontSize = 11.sp, lineHeight = 14.sp,
                                fontWeight = if (on) FontWeight.SemiBold else FontWeight.Normal,
                                textAlign = androidx.compose.ui.text.style.TextAlign.Center, modifier = Modifier.padding(top = 4.dp))
                        }
                    }
                }
                val c = r.checks[sel.coerceIn(0, r.checks.size - 1)]
                Spacer(Modifier.height(8.dp))
                Inset {
                    Text(stringResource(R.string.est_check_head, Dates.monthLabel(c.month).take(3), c.days), color = ZColor.Ink, fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(vertical = 3.dp))
                    InsetRow(stringResource(R.string.est_check_guess), "", money(c.guess))
                    InsetRow(stringResource(R.string.est_check_actual), "", money(c.actual))
                    InsetRow(stringResource(R.string.est_check_off), "", stringResource(R.string.est_check_off_val, money(abs(c.actual - c.guess)), Math.round(c.miss * 100).toInt()))
                    if (c.top.isNotEmpty()) {
                        Box(Modifier.fillMaxWidth().padding(vertical = 4.dp).height(1.dp).background(ZColor.Line))
                        MutedText(stringResource(R.string.est_check_top), 12)
                        c.top.forEach { t ->
                            val unknown = t.kind == Kind.EXPENSE && t.category == "Unknown"
                            Row(Modifier.fillMaxWidth().padding(vertical = 3.dp), verticalAlignment = Alignment.CenterVertically) {
                                Text(rowTitle(t), color = ZColor.Ink, fontSize = 13.sp, maxLines = 1, modifier = Modifier.weight(1f, fill = false))
                                Spacer(Modifier.width(6.dp))
                                Text(if (unknown) stringResource(R.string.unknown_label) else t.category, color = if (unknown) ZColor.Warn else ZColor.Muted,
                                    fontSize = 13.sp, maxLines = 1, modifier = Modifier.weight(1f))
                                Text(money(t.amount), fontFamily = ZStyle.num, color = ZColor.Ink, fontSize = 13.sp)
                            }
                        }
                        val s = RowOpen.app
                        c.top.firstOrNull { it.kind == Kind.EXPENSE && it.category == "Unknown" }?.let { u ->
                            if (s != null) {
                                var sorting by remember(u.id) { mutableStateOf(false) }
                                Text(stringResource(R.string.est_categorise, rowTitle(u)), color = ZColor.Accent, fontSize = 13.sp, fontWeight = FontWeight.SemiBold,
                                    modifier = Modifier.padding(top = 4.dp).clip(zRound(8.dp)).clickable { sorting = true }.padding(vertical = 6.dp))
                                if (sorting) QuickCategoryDialog(u, { payee, id, kind, cat -> s.decide(id, kind, cat, payee, true) },
                                    { cb -> s.newCatCallback = cb }) { sorting = false }
                            }
                        }
                    }
                }
                Spacer(Modifier.height(4.dp))
                MutedText(stringResource(R.string.est_how_chart_note), 12)
            }
        } },
        confirmButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.estimate_how_ok), color = ZColor.Accent, fontWeight = FontWeight.SemiBold) } })
}
