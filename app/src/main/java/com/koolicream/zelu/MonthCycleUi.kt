package com.koolicream.zelu

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties

private val WEEKDAY = listOf("Sun", "Mon", "Tue", "Wed", "Thu", "Fri", "Sat")

// "Fri 27 Nov"
private fun dayLabel(d: String): String = WEEKDAY[Dates.parse(d).get(java.util.Calendar.DAY_OF_WEEK) - 1] + " " + dayMonth(d)

// A choice drawn as a card with a radio dot: the one question is "calendar month or from my payday".
@Composable private fun ChoiceCard(
    on: Boolean, title: String, sub: String, tag: String? = null, onClick: () -> Unit,
    content: @Composable ColumnScope.() -> Unit = {},
) {
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(ZColor.Card)
        .border(if (on) 1.5.dp else 1.dp, if (on) ZColor.Accent else ZColor.Line, RoundedCornerShape(18.dp))
        .clickable { onClick() }.padding(14.dp)) {
        Row(verticalAlignment = Alignment.Top) {
            Box(Modifier.padding(top = 1.dp).size(22.dp).clip(CircleShape).background(if (on) ZColor.Accent else ZColor.Card)
                .border(1.5.dp, if (on) ZColor.Accent else ZColor.Line, CircleShape), contentAlignment = Alignment.Center) {
                if (on) Box(Modifier.size(9.dp).clip(CircleShape).background(ZColor.AccentInk))
            }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(title, color = ZColor.Ink, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                    if (tag != null) Text(tag, color = ZColor.Accent, fontSize = 11.sp, fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.padding(start = 6.dp).clip(RoundedCornerShape(10.dp)).background(ZColor.Tile)
                            .padding(horizontal = 8.dp, vertical = 1.dp))
                }
                MutedText(sub, 13)
            }
        }
        content()
    }
}

// Same date or a working day: two tabs in one rounded track.
@Composable private fun Tabs(fixed: Boolean, onPick: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(ZColor.Tile).padding(3.dp)) {
        listOf(true to "Same date", false to "Working day").forEach { (value, label) ->
            val on = fixed == value
            Box(Modifier.weight(1f).clip(RoundedCornerShape(11.dp)).background(if (on) ZColor.Card else ZColor.Tile)
                .clickable { onPick(value) }.padding(vertical = 8.dp), contentAlignment = Alignment.Center) {
                Text(label, color = if (on) ZColor.Ink else ZColor.Muted, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
            }
        }
    }
}

@Composable private fun GroupLabel(text: String) {
    Text(text, color = ZColor.Muted, fontSize = 13.sp, fontWeight = FontWeight.SemiBold,
        modifier = Modifier.padding(top = 12.dp, bottom = 6.dp))
}

// The question and, for a payday month, its details. [rows] are the person's payments, used to suggest the rule from
// past salary messages; on first launch there are none yet, so no suggestion shows.
@Composable internal fun MonthCycleChooser(draft: MonthCycle.Rule, rows: List<Row>, onChange: (MonthCycle.Rule) -> Unit) {
    val suggestion = remember(rows) { MonthCycle.suggest(rows) }
    val salary = remember(rows) { MonthCycle.salaryDates(rows) }
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        ChoiceCard(!draft.payday, "Calendar month", "1st to the last day of the month", "Most people",
            onClick = { onChange(draft.copy(payday = false)) })
        ChoiceCard(draft.payday, "From my payday", "Each month starts on the day your salary arrives",
            onClick = { if (!draft.payday) onChange((suggestion ?: draft).copy(payday = true)) }) {
            if (!draft.payday) return@ChoiceCard
            Spacer(Modifier.height(12.dp))
            Box(Modifier.fillMaxWidth().height(1.dp).background(ZColor.Line))
            Spacer(Modifier.height(12.dp))
            // What the salary messages say, and the rule that fits them.
            if (salary.size >= 2) {
                Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(ZColor.Tile).padding(12.dp)) {
                    Text("From your messages, salary arrived on " + salary.joinToString(", ") { dayLabel(it) } + ".",
                        color = ZColor.Ink, fontSize = 13.sp)
                    if (suggestion != null) {
                        MutedText("That fits: " + MonthCycle.describe(suggestion).removePrefix("Payday, ") + ".", 13)
                        if (suggestion != draft) Text("Use this", color = ZColor.Accent, fontSize = 14.sp, fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.padding(top = 4.dp).clip(RoundedCornerShape(8.dp)).clickable { onChange(suggestion) }
                                .padding(vertical = 4.dp))
                    } else MutedText("These dates don't follow one rule. Pick the closest below.", 13)
                }
                Spacer(Modifier.height(12.dp))
            }
            Tabs(draft.fixed) { onChange(draft.copy(fixed = it)) }
            if (draft.fixed) {
                GroupLabel("Salary date")
                (1..31).chunked(7).forEach { week ->
                    Row(Modifier.fillMaxWidth().padding(bottom = 4.dp), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        week.forEach { d ->
                            val on = draft.day == d
                            Box(Modifier.weight(1f).height(36.dp).clip(RoundedCornerShape(10.dp))
                                .background(if (on) ZColor.Accent else ZColor.Tile).clickable { onChange(draft.copy(day = d)) },
                                contentAlignment = Alignment.Center) {
                                Text("$d", color = if (on) ZColor.AccentInk else ZColor.Muted, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                            }
                        }
                        repeat(7 - week.size) { Spacer(Modifier.weight(1f)) }
                    }
                }
                MutedText("In shorter months, the last day of the month is used.", 12)
            } else {
                GroupLabel("End of month")
                ChipScroll {
                    (1..5).forEach { n ->
                        Chip(if (n == 1) "Last" else MonthCycle.ord(n) + " last", draft.fromEnd && draft.n == n) {
                            onChange(draft.copy(fromEnd = true, n = n))
                        }
                    }
                }
                GroupLabel("Start of month")
                ChipScroll {
                    listOf(1, 2, 3, 4, 8).forEach { n ->
                        Chip(MonthCycle.ord(n), !draft.fromEnd && draft.n == n) { onChange(draft.copy(fromEnd = false, n = n)) }
                    }
                }
                Row(Modifier.fillMaxWidth().padding(top = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("Saturday is a working day", color = ZColor.Ink, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                        MutedText("Off: Monday to Friday", 12)
                    }
                    androidx.compose.material3.Switch(checked = draft.sat, onCheckedChange = { onChange(draft.copy(sat = it)) },
                        modifier = Modifier.scale(0.8f),
                        colors = androidx.compose.material3.SwitchDefaults.colors(checkedTrackColor = ZColor.Accent,
                            checkedThumbColor = ZColor.AccentInk, uncheckedTrackColor = ZColor.Tile, uncheckedThumbColor = ZColor.Muted,
                            uncheckedBorderColor = ZColor.Line))
                }
            }
        }
    }
}

// Which days count as this month under [r], and the next paydays, so the choice is easy to check.
@Composable internal fun MonthCyclePreview(r: MonthCycle.Rule) {
    val today = Dates.today()
    val month = MonthCycle.monthOfFor(r, today)
    val (from, to) = MonthCycle.rangeFor(r, month)
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(ZColor.Card)
        .border(1.dp, ZColor.Line, RoundedCornerShape(14.dp)).padding(horizontal = 14.dp, vertical = 12.dp)) {
        MutedText("This month in Zelu", 12)
        Text(dayMonth(from) + " – " + dayMonth(to) + " · shown as " + Dates.monthLabel(month), color = ZColor.Ink,
            fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
        if (r.payday) {
            val y = today.take(4).toInt(); val m0 = today.substring(5, 7).toInt() - 1
            val next = (0..3).map { MonthCycle.payday(r, y, m0 + it) }.filter { it > today }.take(3)
            MutedText("Next paydays: " + next.joinToString(" · ") { dayLabel(it) }, 13)
        } else MutedText("Same as now. Nothing changes.", 13)
    }
}

// Menu > Settings > Month: the same question as on first launch, over the current screen.
@Composable internal fun MonthCycleSheet(rows: List<Row>, onClose: () -> Unit, onSaved: () -> Unit) {
    val context = LocalContext.current
    var draft by remember { mutableStateOf(MonthCycle.rule) }
    Dialog(onDismissRequest = onClose, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 24.dp).clip(RoundedCornerShape(22.dp))
            .background(ZColor.Paper).verticalScroll(rememberScrollState()).padding(18.dp)) {
            Text("How should Zelu count a month?", color = ZColor.Ink, fontSize = 22.sp, fontWeight = FontWeight.SemiBold)
            Spacer(Modifier.height(6.dp))
            MutedText("Most people use the calendar month. If you plan around your salary, each month can start on your payday.", 14)
            Spacer(Modifier.height(14.dp))
            MonthCycleChooser(draft, rows) { draft = it }
            Spacer(Modifier.height(14.dp))
            MonthCyclePreview(draft)
            Spacer(Modifier.height(16.dp))
            Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                Cta("Save") { MonthCycle.save(context, draft); onSaved() }
            }
            Text("Cancel", color = ZColor.Muted, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth().padding(top = 6.dp).clip(RoundedCornerShape(10.dp)).clickable { onClose() }
                    .padding(vertical = 10.dp))
        }
    }
}

// First launch: the same question as a step. Calendar month is already picked, so Continue alone keeps today's behaviour.
@Composable internal fun MonthAsk(onNext: () -> Unit) {
    val context = LocalContext.current
    var draft by remember { mutableStateOf(MonthCycle.rule) }
    Text("How should Zelu count a month?", color = ZColor.Ink, fontSize = 27.sp, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center)
    Text("Most people use the calendar month. If you plan around your salary, each month can start on your payday.",
        color = ZColor.Muted, fontSize = 15.sp, textAlign = TextAlign.Center)
    MonthCycleChooser(draft, emptyList()) { draft = it }
    MonthCyclePreview(draft)
    Cta(stringResource(R.string.continue_label)) {
        MonthCycle.save(context, draft)
        onNext()
    }
}
