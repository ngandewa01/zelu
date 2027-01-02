package com.koolicream.zelu

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

// Settings > Backup and privacy > Export to Excel: which days go in the CSV file, then one key that saves it to Downloads.

/** The ready-made ranges for [today]: your month as Zelu counts it, the one before, the year so far, and everything since [earliest]. */
internal fun exportChoices(today: String, earliest: String): List<ExportRange> {
    fun said(d: String) = dayMonth(d) + if (d.take(4) != today.take(4)) " " + d.take(4) else ""
    fun span(a: String, b: String) = said(a) + " – " + said(b)
    val (m0, _) = MonthCycle.range(MonthCycle.monthOf(today)); val (l0, l1) = MonthCycle.shiftedRange(today, -1)
    val year = today.take(4) + "-01-01"; val first = minOf(earliest.ifEmpty { today }, today)
    return listOf(ExportRange("This month", span(m0, today), m0, today), ExportRange("Last month", span(l0, l1), l0, l1),
        ExportRange("This year", span(year, today), year, today), ExportRange("All", "Since " + said(first), first, today))
}

/** The payments that go in the file: those from [from] to [to], both days counted, less Zelu's own hidden rows. */
internal fun exportRows(rows: List<Row>, from: String, to: String): List<Row> = if (from > to) emptyList() else rows.filter { it.date in from..to && it.kind != Kind.IGNORE }

@Composable internal fun ExportRangeSheet(s: AppState, ui: DeckUi) {
    val c = deck; val ctx = LocalContext.current; val today = remember { Dates.today() }
    val earliest = remember(s.rows) { s.rows.minOfOrNull { it.date } ?: today }
    val ranges = remember(today, earliest) { exportChoices(today, earliest) }
    var pick by remember(ui.sheet) { mutableIntStateOf(0) }
    var from by remember(ui.sheet) { mutableStateOf(maxOf(earliest, Dates.shiftDays(today, -29))) }
    var to by remember(ui.sheet) { mutableStateOf(today) }
    var busy by remember(ui.sheet) { mutableStateOf(false) }
    val custom = pick == ranges.size
    val a = if (custom) from else ranges[pick].from; val b = if (custom) to else ranges[pick].to
    val rows = remember(s.rows, a, b) { exportRows(s.rows, a, b) }
    SelectorDial(ranges.map { it.label to it.sub } + ("Custom range" to if (custom) null else "Pick the days"), pick, 64.dp, "Which payments", onSelect = { pick = it }, tagPrefix = "export-range-")
    if (custom) Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(12.dp)) {
        DayKey("From", from, Modifier.weight(1f)) { pickDate(ctx, from) { from = it } }
        DayKey("To", to, Modifier.weight(1f)) { pickDate(ctx, to) { to = it } }
    }
    T(if (a > b) "The first day is after the last" else if (rows.isEmpty()) "No payments on these days" else plural(rows.size, "payment", "payments") + " go in the file",
        dt(14f), if (a > b) c.warn else c.ink2, Modifier.semantics { liveRegion = LiveRegionMode.Polite }.testTag("export-count"))
    InkPill(if (busy) "Saving…" else "Save to Downloads", {
        if (busy) return@InkPill
        busy = true; val name = "zelu-$a-to-$b.csv"; val list = rows
        s.withStorage { s.scope.launch {
            val ok = withContext(Dispatchers.IO) { Exporter.saveCsv(s.context, list, name) } != null
            busy = false; ui.sheet = null; ui.say(if (ok) "Saved $name to Downloads" else "Couldn't save the file to Downloads")
        } }
    }, enabled = rows.isNotEmpty() && !busy, modifier = Modifier.testTag("export-save"))
}

/** A day to press and change: its label over it, in a small well. */
@Composable private fun DayKey(label: String, day: String, modifier: Modifier, onClick: () -> Unit) {
    val c = deck
    Column(modifier) {
        T(label, dt(13f, FontWeight.SemiBold), c.ink2, Modifier.padding(bottom = 8.dp))
        Row(Modifier.fillMaxWidth().heightIn(min = 48.dp).well(RoundedCornerShape(12.dp), c, fill = c.deck).press(0.97f, label = "Change $label") { onClick() }
            .semantics { contentDescription = "$label, " + dayMonth(day) + " " + day.take(4) }.padding(horizontal = 16.dp).testTag("export-" + label.lowercase()), verticalAlignment = Alignment.CenterVertically) {
            T(dayMonth(day) + " " + day.take(4), dt(16f, tnum = true), c.ink, lines = 1)
        }
    }
}
