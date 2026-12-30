package com.koolicream.zelu

import android.content.Intent
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** A date range offered on the export sheet: label, small line under it, and its first and last day ("" = from the start). */
internal class ExportRange(val label: String, val sub: String, val from: String, val to: String)

/** The ready-made ranges for [today] (yyyy-MM-dd). Pure, so it can be unit tested. Financial year runs April to March. */
internal fun exportRanges(today: String, earliest: String): List<ExportRange> {
    val y = today.take(4).toInt(); val m = today.substring(5, 7).toInt()
    val thisM = today.take(7)
    val lastM = Dates.shiftMonth(thisM, -1)
    fun end(month: String): String {
        val c = java.util.Calendar.getInstance().apply { clear(); set(month.take(4).toInt(), month.substring(5).toInt() - 1, 1) }
        return "$month-%02d".format(c.getActualMaximum(java.util.Calendar.DAY_OF_MONTH))
    }
    fun ab(month: String) = MONTH_ABBR[month.substring(5).toInt() - 1]
    val fy = if (m >= 4) y else y - 1
    val first3 = Dates.shiftMonth(thisM, -3)
    return listOf(
        // Your months as the app counts them: from payday when you set one.
        MonthCycle.monthOf(today).let { cm -> val (a, _) = MonthCycle.range(cm)
            ExportRange("This month", "${niceDay(a).substringBeforeLast(' ')} – ${niceDay(today).substringBeforeLast(' ')}", a, today) },
        MonthCycle.shiftedRange(today, -1).let { (a, b) -> ExportRange("Last month", "${niceDay(a).substringBeforeLast(' ')} – ${niceDay(b).substringBeforeLast(' ')}", a, b) },
        MonthCycle.shiftedRange(today, -3).first.let { a -> MonthCycle.shiftedRange(today, -1).second.let { b ->
            ExportRange("Last 3 months", "${niceDay(a).substringBeforeLast(' ')} – ${niceDay(b).substringBeforeLast(' ')}", a, b) } },
        ExportRange("This financial year", "Apr $fy – now", "$fy-04-01", today),
        ExportRange("Last financial year", "Apr ${fy - 1} – Mar $fy", "${fy - 1}-04-01", "$fy-03-31"),
        ExportRange("Everything", if (earliest.isNotEmpty()) "Since ${ab(earliest.take(7))} ${earliest.take(4)}" else "All payments", "", today),
    )
}

private fun niceDay(d: String): String =
    if (d.length < 10) d else "${d.substring(8).toInt()} ${MONTH_ABBR[d.substring(5, 7).toInt() - 1]} ${d.take(4)}"

private fun inr(n: Int) = java.text.NumberFormat.getIntegerInstance(java.util.Locale("en", "IN")).format(n)

@Composable internal fun ExportSheet(s: AppState) {
    val gap = rememberBarGap()
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val today = remember { Dates.today() }
    val all = s.rows
    val earliest = remember(all) { all.minOfOrNull { it.date } ?: "" }
    val ranges = remember(today, earliest) { exportRanges(today, earliest) }
    var sel by remember { mutableStateOf(0) }            // index in ranges, or -1 for Pick dates
    var from by remember { mutableStateOf(ranges[2].from) }
    var to by remember { mutableStateOf(today) }
    var ignored by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var saved by remember { mutableStateOf<Triple<String, String, Exporter.Saved>?>(null) }   // file name, summary, result
    val a = if (sel >= 0) ranges[sel].from else from
    val b = if (sel >= 0) ranges[sel].to else to
    val bad = sel < 0 && (from.isEmpty() || to.isEmpty() || from > to)
    val picked = remember(all, a, b, ignored, bad) {
        if (bad) emptyList() else all.filter { (a.isEmpty() || it.date >= a) && it.date <= b && (ignored || it.kind != Kind.IGNORE) }
    }
    val n = picked.size
    val shownFrom = if (a.isEmpty()) earliest.ifEmpty { b } else a
    val close = { s.exportOpen = false }
    var cal by remember { mutableStateOf(false) }
    fun rowsIn(f: String, t: String) = all.filter { (f.isEmpty() || it.date >= f) && it.date <= t && (ignored || it.kind != Kind.IGNORE) }
    fun exportNow(f: String, t: String, rows: List<Row>) {
        busy = true
        val start = f.ifEmpty { earliest.ifEmpty { t } }
        val name = "zelu_${start}_to_$t.csv"
        val sum = "${inr(rows.size)} payment${if (rows.size == 1) "" else "s"} · ${niceDay(start)} – ${niceDay(t)}"
        s.withStorage {
            scope.launch {
                val res = withContext(Dispatchers.IO) { Exporter.saveCsv(ctx, rows, name) }
                busy = false
                if (res != null) saved = Triple(name, sum, res)
                else Toast.makeText(ctx, "Couldn't save to Downloads", Toast.LENGTH_SHORT).show()
            }
        }
    }

    saved?.let { (name, sum, res) -> SavedDialog(name, sum, res, onDone = close); return }
    if (cal) {
        RangeCalendar(today, earliest, from, to, count = { f, t -> rowsIn(f, t).size }, onDismiss = { cal = false }) { f, t ->
            from = f; to = t; sel = -1; cal = false
            exportNow(f, t, rowsIn(f, t))
        }
        return
    }

    val still = noMotion()
    var shown by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { shown = true }
    Dialog(onDismissRequest = close, properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
        BackHandler { close() }
        Box(Modifier.fillMaxSize().measureBarGap(gap).clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { close() },
            contentAlignment = Alignment.BottomCenter) {
            androidx.compose.animation.AnimatedVisibility(shown,
                enter = androidx.compose.animation.slideInVertically(tween(if (still) 0 else 300, easing = ZEaseOut)) { it }) {
                val shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)
                Column(Modifier.fillMaxWidth().lift(shape, 3).zCard(shape)
                    .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { }
                    .padding(bottom = gap.value)) {
                    Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()).padding(start = 20.dp, end = 20.dp, top = 8.dp, bottom = 16.dp)) {
                        Box(Modifier.align(Alignment.CenterHorizontally).width(36.dp).height(4.dp).background(ZColor.Line, zRound(2.dp)))
                        Spacer(Modifier.height(16.dp))
                        Text("Export to Excel", color = ZColor.Ink, fontSize = 18.sp, fontWeight = FontWeight.Bold)
                        Label("Which payments")
                        // Two per row; "Pick dates" sits before "Everything", which takes a full row.
                        val cells = ranges.dropLast(1).mapIndexed { i, r -> Triple(i, r.label, r.sub) } +
                            Triple(-1, "Pick dates", "Any range")
                        // At large text each choice gets the full width, so "Last 3 months" keeps all its words.
                        val perRow = if (androidx.compose.ui.platform.LocalDensity.current.fontScale >= 1.3f) 1 else 2
                        cells.chunked(perRow).forEach { pair ->
                            Row(Modifier.fillMaxWidth().padding(bottom = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                pair.forEach { (i, l, sub) -> RangeCell(l, sub, sel == i, Modifier.weight(1f)) { sel = i; if (i < 0) cal = true } }
                            }
                        }
                        val last = ranges.lastIndex
                        RangeCell(ranges[last].label, ranges[last].sub, sel == last, Modifier.fillMaxWidth()) { sel = last }
                        if (sel < 0) {
                            Spacer(Modifier.height(8.dp))
                            Row(Modifier.fillMaxWidth().heightIn(min = 48.dp).clip(zRound(14.dp)).background(ZColor.Paper).clickable { cal = true }
                                .padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                                Text("${niceDay(from)} – ${niceDay(to)}", color = ZColor.Ink, fontSize = 14.sp, fontWeight = FontWeight.SemiBold,
                                    fontFamily = ZStyle.num, modifier = Modifier.weight(1f))
                                Text("Change", color = ZColor.Accent, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                            }
                        }
                        Label("Include")
                        Row(Modifier.fillMaxWidth().heightIn(min = 48.dp).clip(zRound(12.dp)).clickable { ignored = !ignored },
                            verticalAlignment = Alignment.CenterVertically) {
                            Text("Payments you ignored", color = ZColor.Ink, fontSize = 14.sp, modifier = Modifier.weight(1f))
                            ZSwitch(ignored, null)
                        }
                        Spacer(Modifier.height(16.dp))
                        Box(Modifier.fillMaxWidth().heightIn(min = 48.dp).background(ZColor.Tile, zRound(14.dp)).padding(horizontal = 16.dp, vertical = 12.dp),
                            contentAlignment = Alignment.CenterStart) {
                            Text(if (bad) "Pick both dates." else "${inr(n)} payment${if (n == 1) "" else "s"} · ${niceDay(shownFrom)} – ${niceDay(b)}",
                                color = ZColor.Ink, fontSize = 13.sp, fontFamily = ZStyle.num)
                        }
                    }
                    Row(Modifier.fillMaxWidth().background(ZColor.Line).height(1.dp)) {}
                    Row(Modifier.fillMaxWidth().padding(start = 12.dp, end = 20.dp, top = 12.dp, bottom = 16.dp),
                        verticalAlignment = Alignment.CenterVertically) {
                        QuietButton(androidx.compose.ui.res.stringResource(R.string.cancel)) { close() }
                        Spacer(Modifier.width(8.dp))
                        PrimaryButton(if (bad || n == 0) "Export" else "Export ${inr(n)} payment${if (n == 1) "" else "s"}", enabled = !bad && n > 0 && !busy,
                            modifier = Modifier.weight(1f)) {
                            exportNow(a, b, picked)
                        }
                    }
                }
            }
        }
    }
}

@Composable private fun Label(t: String) {
    Spacer(Modifier.height(20.dp))
    Text(t, color = ZColor.Muted, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
    Spacer(Modifier.height(8.dp))
}

@Composable private fun RangeCell(label: String, sub: String, on: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val shape = zRound(14.dp)
    Column(modifier.heightIn(min = 56.dp).clip(shape)
        .background(if (on) ZColor.Accent.copy(alpha = 0.12f) else ZColor.Paper)
        .border(2.dp, if (on) ZColor.Accent else androidx.compose.ui.graphics.Color.Transparent, shape)
        .clickable(onClickLabel = label) { onClick() }.padding(horizontal = 12.dp, vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
        Text(label, color = ZColor.Ink, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, textAlign = TextAlign.Center)
        Text(sub, color = ZColor.Muted, fontSize = 12.sp, maxLines = 1, fontFamily = ZStyle.num, textAlign = TextAlign.Center)
    }
}

@Composable private fun SavedDialog(name: String, sum: String, res: Exporter.Saved, onDone: () -> Unit) {
    val ctx = LocalContext.current
    fun go(i: Intent) = try { ctx.startScreen(i) } catch (_: Exception) {
        Toast.makeText(ctx, "No app found to open this file", Toast.LENGTH_SHORT).show()
    }
    Dialog(onDismissRequest = onDone) {
        Column(Modifier.fillMaxWidth().lift(zRound(28.dp), 3).zCard(zRound(28.dp)).padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally) {
            Box(Modifier.size(56.dp).clip(CircleShape).background(ZColor.Income), contentAlignment = Alignment.Center) {
                Icon(Icons.Rounded.Check, null, tint = ZColor.Card, modifier = Modifier.size(28.dp))
            }
            Spacer(Modifier.height(16.dp))
            Text("File saved", color = ZColor.Ink, fontSize = 18.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(4.dp))
            Text(sum, color = ZColor.Muted, fontSize = 14.sp, textAlign = TextAlign.Center, fontFamily = ZStyle.num)
            Spacer(Modifier.height(16.dp))
            Column(Modifier.fillMaxWidth().background(ZColor.Paper, zRound(14.dp)).padding(horizontal = 16.dp, vertical = 12.dp)) {
                Text("Saved in", color = ZColor.Muted, fontSize = 12.sp)
                Text("Downloads › Zelu", color = ZColor.Ink, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                Spacer(Modifier.height(8.dp))
                Text("File name", color = ZColor.Muted, fontSize = 12.sp)
                // One line, drawn smaller if it must, so ".csv" never breaks in two.
                FitText(name, ZColor.Ink, 14.sp, fontWeight = FontWeight.SemiBold, minScale = 0.5f)
            }
            Spacer(Modifier.height(16.dp))
            val uri = res.uri
            if (uri != null) {
                PrimaryButton("Share file", enabled = true, modifier = Modifier.fillMaxWidth()) {
                    go(Intent.createChooser(Intent(Intent.ACTION_SEND).setType("text/csv").putExtra(Intent.EXTRA_STREAM, uri)
                        .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION), "Share file"))
                }
                Spacer(Modifier.height(8.dp))
                Row(Modifier.fillMaxWidth()) {
                    QuietButton("Open file", Modifier.weight(1f), color = ZColor.Accent) {
                        go(Intent(Intent.ACTION_VIEW).setDataAndType(uri, "text/csv").addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION))
                    }
                    QuietButton("Done", Modifier.weight(1f), color = ZColor.Accent) { onDone() }
                }
            } else PrimaryButton("Done", enabled = true, modifier = Modifier.fillMaxWidth()) { onDone() }
        }
    }
}
