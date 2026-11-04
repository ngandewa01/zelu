package com.koolicream.zelu

import androidx.compose.ui.res.stringResource

import androidx.compose.ui.draw.drawWithContent
import androidx.compose.material.icons.rounded.MoveToInbox
import androidx.compose.material.icons.rounded.Block
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.automirrored.rounded.CallSplit
import androidx.compose.material.icons.automirrored.rounded.Undo
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material.icons.rounded.SouthWest
import androidx.compose.material.icons.rounded.NorthEast
import androidx.compose.material.icons.automirrored.rounded.Label
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.material.icons.Icons
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

// Tabs and pickers: screen tabs, category and type picks, the pick list, and the date and time pickers.

// ---------- Trends ----------

// A screen tab: a bright icon on a round tile (same look as the category icons), then the name and an optional
// count (not shown: tabs carry only an icon and a name). The chosen tab takes a soft wash of its own icon colour with a matching outline.
@Composable internal fun IconTab(icon: androidx.compose.ui.graphics.vector.ImageVector, label: String, light: Long, dark: Long,
                                 selected: Boolean, count: Int = 0, compact: Boolean = false, modifier: Modifier = Modifier, onClick: () -> Unit) =
    IconTab(icon, label, Color(if (ZTheme.dark) dark else light), selected, count, compact, modifier, onClick)

@Composable internal fun IconTab(icon: androidx.compose.ui.graphics.vector.ImageVector, label: String, tint: Color,
                                 selected: Boolean, count: Int = 0, compact: Boolean = false, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val bg = if (selected) tint.copy(alpha = if (ZTheme.dark) 0.22f else 0.14f) else ZColor.Card
    val border = if (selected) tint else ZColor.Line
    val tileSize = if (compact) 24.dp else 28.dp
    val gap = if (compact) 6.dp else 7.dp
    val endPad = if (compact) 10.dp else 12.dp
    val fit = LocalTabFit.current
    // Outside a tab row (a scrolling list of choices) there is room for the whole name.
    if (fit == null) {
        Row(
            modifier.clip(RoundedCornerShape(22.dp)).background(bg)
                .border(if (selected) 1.5.dp else 1.dp, border, RoundedCornerShape(22.dp))
                .clickable { onClick() }.padding(start = 4.dp, end = endPad, top = 4.dp, bottom = 4.dp),
            horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(Modifier.size(tileSize).clip(CircleShape).background(ZColor.Tile), contentAlignment = Alignment.Center) {
                androidx.compose.material3.Icon(icon, null, tint = tint, modifier = Modifier.size(if (compact) 16.dp else 18.dp))
            }
            Spacer(Modifier.width(gap))
            Text(label, color = if (selected) ZColor.Ink else ZColor.Muted, fontSize = 13.sp,
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium, maxLines = 1, softWrap = false)
        }
        return
    }
    // In a tab row the name is measured before it is drawn (in bold, so choosing a tab never makes it longer), at
    // the tab's real width: the row then picks one text size, and drops the round icons if a name can't otherwise fit.
    androidx.compose.foundation.layout.BoxWithConstraints(
        modifier.clip(RoundedCornerShape(22.dp)).background(bg)
            .border(if (selected) 1.5.dp else 1.dp, border, RoundedCornerShape(22.dp))
            .clickable { onClick() },
    ) {
        val measurer = androidx.compose.ui.text.rememberTextMeasurer()
        val density = androidx.compose.ui.platform.LocalDensity.current
        val tabWidth = constraints.maxWidth
        val sizes = remember(label, tabWidth, density) {
            fun widthAt(sp: Float) = measurer.measure(androidx.compose.ui.text.AnnotatedString(label),
                style = androidx.compose.ui.text.TextStyle(fontSize = sp.sp, fontWeight = FontWeight.Bold),
                softWrap = false, maxLines = 1).size.width
            with(density) {
                val withIcon = tabWidth - (4.dp + tileSize + gap + endPad).roundToPx()
                val plain = tabWidth - (endPad * 2).roundToPx()
                TabFit.largestFitting(TabFit.WITH_ICON, withIcon, ::widthAt) to TabFit.largestFitting(TabFit.PLAIN, plain, ::widthAt)
            }
        }
        androidx.compose.runtime.SideEffect { fit.report(label, sizes.first, sizes.second) }
        val showIcon = fit.iconsOn
        Row(
            Modifier.fillMaxWidth().padding(start = if (showIcon) 4.dp else endPad, end = endPad, top = 4.dp, bottom = 4.dp)
                .heightIn(min = tileSize),
            horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically,
        ) {
            if (showIcon) {
                Box(Modifier.size(tileSize).clip(CircleShape).background(ZColor.Tile), contentAlignment = Alignment.Center) {
                    androidx.compose.material3.Icon(icon, null, tint = tint, modifier = Modifier.size(if (compact) 16.dp else 18.dp))
                }
                Spacer(Modifier.width(gap))
            }
            Text(label, color = if (selected) ZColor.Ink else ZColor.Muted, fontSize = fit.size.sp,
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium, maxLines = 1, softWrap = false,
                overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
        }
    }
}


// A category as an icon pill: its own icon and colour, the same as everywhere else in the app.
@Composable internal fun CatTab(cat: String, selected: Boolean, onClick: () -> Unit) {
    val icon = CatIcons.forCategory(cat)
    IconTab(icon ?: Icons.AutoMirrored.Rounded.Label, if (icon == null) customLabel(cat) else cat, catColor(cat), selected, onClick = onClick)
}

// What a payment is, other than a spending category: the same icons and colours as the Needs-you answers.
internal fun kindStyle(kind: String): Triple<androidx.compose.ui.graphics.vector.ImageVector, Long, Long> = when (kind) {
        "spending" -> Triple(Icons.Rounded.NorthEast, 0xFFFF6B1A, 0xFFFF8A3D)
        "income" -> Triple(Icons.Rounded.SouthWest, 0xFF22B455, 0xFF3DD171)
        "transfer" -> Triple(Icons.Rounded.SwapHoriz, 0xFF0D9488, 0xFF2DD4BF)
        "lent" -> Triple(Icons.AutoMirrored.Rounded.Send, 0xFF3B82F6, 0xFF60A5FA)
        "borrowed" -> Triple(Icons.Rounded.MoveToInbox, 0xFF8B5CF6, 0xFFA78BFA)
        "split" -> Triple(Icons.AutoMirrored.Rounded.CallSplit, 0xFFC026D3, 0xFFE879F9)
        "refund" -> Triple(Icons.AutoMirrored.Rounded.Undo, 0xFF16A34A, 0xFF4ADE80)
        "new" -> Triple(Icons.Rounded.Add, 0xFFA8845A, 0xFFC9B59C)
        else -> Triple(Icons.Rounded.Block, 0xFF64748B, 0xFF94A3B8)
}

@Composable internal fun KindTab(kind: String, label: String, selected: Boolean, onClick: () -> Unit) {
    val (icon, light, dark) = kindStyle(kind)
    IconTab(icon, label, light, dark, selected, onClick = onClick)
}

// A choice in a grid: round icon over a short name, three to a row, all the same size.
internal class Pick(val icon: androidx.compose.ui.graphics.vector.ImageVector, val label: String, val tint: Color, val selected: Boolean, val onClick: () -> Unit)

@Composable internal fun kindPick(kind: String, label: String, selected: Boolean, onClick: () -> Unit): Pick {
    val (icon, light, dark) = kindStyle(kind)
    return Pick(icon, label, Color(if (ZTheme.dark) dark else light), selected, onClick)
}

@Composable internal fun catPick(cat: String, selected: Boolean, onClick: () -> Unit): Pick {
    val icon = CatIcons.forCategory(cat)
    return Pick(icon ?: Icons.AutoMirrored.Rounded.Label, if (icon == null) customLabel(cat) else cat, catColor(cat), selected, onClick)
}

// One short list instead of many tabs: a search box, then rows of icon and name under small headings. It shows about five
// rows and scrolls; the chosen one carries a tick.
@Composable internal fun PickList(sections: List<Pair<String, List<Pick>>>) {
    var q by remember { mutableStateOf("") }
    val f = q.trim().lowercase()
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(ZColor.Tile).border(1.dp, ZColor.Line, RoundedCornerShape(18.dp))) {
        androidx.compose.foundation.text.BasicTextField(
            value = q, onValueChange = { q = it }, singleLine = true,
            textStyle = androidx.compose.ui.text.TextStyle(color = ZColor.Ink, fontSize = 15.sp),
            cursorBrush = androidx.compose.ui.graphics.SolidColor(ZColor.Accent),
            modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 12.dp),
            decorationBox = { inner ->
                if (q.isEmpty()) Text(stringResource(R.string.pick_search), color = ZColor.Muted, fontSize = 15.sp)
                inner()
            },
        )
        Box(Modifier.fillMaxWidth().height(1.dp).background(ZColor.Line))
        Column(Modifier.fillMaxWidth().heightIn(max = 280.dp).verticalScroll(rememberScrollState())) {
            var any = false
            sections.forEach { (title, items) ->
                val shown = items.filter { f.isEmpty() || it.label.lowercase().contains(f) }
                if (shown.isNotEmpty()) {
                    any = true
                    Text(title.uppercase(), color = ZColor.Muted, fontSize = 11.sp, fontWeight = FontWeight.Bold, letterSpacing = 0.8.sp,
                        modifier = Modifier.padding(start = 14.dp, top = 10.dp, bottom = 4.dp))
                    shown.forEach { p ->
                        Row(
                            Modifier.fillMaxWidth().background(if (p.selected) p.tint.copy(alpha = if (ZTheme.dark) 0.22f else 0.13f) else Color.Transparent)
                                .clickable { p.onClick() }.padding(horizontal = 14.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Box(Modifier.size(30.dp).clip(CircleShape).background(ZColor.Card), contentAlignment = Alignment.Center) {
                                androidx.compose.material3.Icon(p.icon, null, tint = p.tint, modifier = Modifier.size(17.dp))
                            }
                            Spacer(Modifier.width(12.dp))
                            Text(p.label, color = ZColor.Ink, fontSize = 15.sp, fontWeight = if (p.selected) FontWeight.Bold else FontWeight.Normal,
                                modifier = Modifier.weight(1f), maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
                            if (p.selected) Text("✓", color = p.tint, fontSize = 15.sp, fontWeight = FontWeight.ExtraBold)
                        }
                    }
                }
            }
            if (!any) Text(stringResource(R.string.pick_nothing), color = ZColor.Muted, fontSize = 14.sp, modifier = Modifier.padding(14.dp))
        }
    }
}

// A row of tabs that always stays one line: the tabs share the width equally (each passes Modifier.weight(1f)).
@Composable internal fun TabRowWrap(content: @Composable androidx.compose.foundation.layout.RowScope.() -> Unit) {
    // All tabs in the row use one text size: if any name needs to shrink to fit, they all shrink together.
    val fit = remember { TabFit() }
    androidx.compose.runtime.CompositionLocalProvider(LocalTabFit provides fit) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) { content() }
    }
}

// What every tab in one row can fit: the largest text size with its round icon (null when even the smallest is too
// big) and without it. The row keeps the icons only if every name fits with them, and uses the smallest size of the
// chosen layout for all its tabs, so the row stays even.
internal class TabFit {
    private val fits = androidx.compose.runtime.mutableStateMapOf<String, Pair<Float?, Float?>>()
    fun report(label: String, withIcon: Float?, plain: Float?) { if (fits[label] != (withIcon to plain)) fits[label] = withIcon to plain }
    val iconsOn: Boolean get() = fits.values.all { it.first != null }
    val size: Float get() = (if (iconsOn) fits.values.mapNotNull { it.first } else fits.values.map { it.second ?: MIN }).minOrNull() ?: MAX

    companion object {
        const val MAX = 13f
        const val MIN = 9f
        val WITH_ICON = listOf(13f, 12.5f, 12f, 11.5f, 11f)
        val PLAIN = listOf(13f, 12.5f, 12f, 11.5f, 11f, 10.5f, 10f, 9.5f, 9f)
        /** The largest of [sizes] whose text width ([widthAt], in pixels) fits in [room] pixels, or null. */
        fun largestFitting(sizes: List<Float>, room: Int, widthAt: (Float) -> Int): Float? = sizes.firstOrNull { widthAt(it) <= room }
    }
}
internal val LocalTabFit = androidx.compose.runtime.compositionLocalOf<TabFit?> { null }

// A round answer button: a bright icon in a circle with its word underneath (used for the Needs-you answers,
// so all five fit in one row).
@Composable internal fun ActionCircle(icon: androidx.compose.ui.graphics.vector.ImageVector, label: String, light: Long, dark: Long,
                                      selected: Boolean, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val tint = Color(if (ZTheme.dark) dark else light)
    Column(modifier.clip(RoundedCornerShape(14.dp)).clickable { onClick() }.padding(vertical = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally) {
        Box(Modifier.size(48.dp).clip(CircleShape).background(if (selected) tint.copy(alpha = if (ZTheme.dark) 0.22f else 0.14f) else ZColor.Tile)
            .border(if (selected) 1.5.dp else 1.dp, if (selected) tint else ZColor.Line, CircleShape), contentAlignment = Alignment.Center) {
            androidx.compose.material3.Icon(icon, null, tint = tint, modifier = Modifier.size(24.dp))
        }
        Spacer(Modifier.height(6.dp))
        FitText(label, if (selected) ZColor.Ink else ZColor.InkSoft, 12f, if (selected) FontWeight.Bold else FontWeight.Medium)
    }
}

// One line of text that shrinks a little until it fits, so a tab or button name is never cut off ("Acc…").
@Composable internal fun FitText(text: String, color: Color, size: Float, weight: FontWeight, modifier: Modifier = Modifier, minSize: Float = 9f) {
    var fs by remember(text, size) { mutableStateOf(size) }
    var ready by remember(text, size) { mutableStateOf(false) }
    Text(text, color = color, fontSize = fs.sp, fontWeight = weight, maxLines = 1, softWrap = false,
        modifier = modifier.drawWithContent { if (ready) drawContent() },
        onTextLayout = { r -> if (r.hasVisualOverflow && fs > minSize) fs -= 0.5f else ready = true },
        overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
}

// A date picker in Zelu's own colours (whatever theme you chose), opened on [current] (YYYY-MM-DD). Asking only records
// the request; DatePickHost, drawn once on the main screen, shows it, so it can be called from any click.
@Suppress("UNUSED_PARAMETER")
internal fun pickDate(context: android.content.Context, current: String, onPick: (String) -> Unit) {
    DatePick.request = current to onPick
}

/** The same for a time of day, in minutes after midnight (9:30 PM is 1290). */
internal fun pickTime(minutes: Int, onPick: (Int) -> Unit) { TimePick.request = minutes to onPick }

internal object TimePick {
    var request: Pair<Int, (Int) -> Unit>? by mutableStateOf(null)
}

@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable internal fun TimePickHost() {
    val req = TimePick.request ?: return
    val state = androidx.compose.material3.rememberTimePickerState(initialHour = req.first / 60, initialMinute = req.first % 60, is24Hour = false)
    val colors = androidx.compose.material3.TimePickerDefaults.colors(
        clockDialColor = ZColor.Tile, clockDialSelectedContentColor = ZColor.AccentInk, clockDialUnselectedContentColor = ZColor.Ink,
        selectorColor = ZColor.Accent, containerColor = ZColor.Card,
        periodSelectorBorderColor = ZColor.Line, periodSelectorSelectedContainerColor = ZColor.Accent,
        periodSelectorUnselectedContainerColor = ZColor.Card, periodSelectorSelectedContentColor = ZColor.AccentInk,
        periodSelectorUnselectedContentColor = ZColor.Ink,
        timeSelectorSelectedContainerColor = ZColor.Accent, timeSelectorUnselectedContainerColor = ZColor.Tile,
        timeSelectorSelectedContentColor = ZColor.AccentInk, timeSelectorUnselectedContentColor = ZColor.Ink,
    )
    androidx.compose.material3.AlertDialog(
        onDismissRequest = { TimePick.request = null },
        containerColor = ZColor.Card,
        confirmButton = { androidx.compose.material3.TextButton(onClick = {
            val onPick = req.second; TimePick.request = null; onPick(state.hour * 60 + state.minute)
        }) { Text(stringResource(R.string.ok_word), color = ZColor.Accent, fontWeight = FontWeight.Bold) } },
        dismissButton = { androidx.compose.material3.TextButton(onClick = { TimePick.request = null }) { Text(stringResource(R.string.cancel), color = ZColor.Muted) } },
        text = { androidx.compose.material3.TimePicker(state = state, colors = colors) },
    )
}

internal object DatePick {
    var request: Pair<String, (String) -> Unit>? by mutableStateOf(null)
}

@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable internal fun DatePickHost() {
    val req = DatePick.request ?: return
    val utc = java.util.TimeZone.getTimeZone("UTC")
    val start = remember(req) {
        val p = req.first.split("-")
        java.util.Calendar.getInstance(utc).apply {
            clear()
            try { set(p[0].toInt(), p[1].toInt() - 1, p[2].toInt()) }
            catch (_: NumberFormatException) { timeInMillis = System.currentTimeMillis() }
            catch (_: IndexOutOfBoundsException) { timeInMillis = System.currentTimeMillis() }
        }.timeInMillis
    }
    val state = androidx.compose.material3.rememberDatePickerState(initialSelectedDateMillis = start)
    val colors = androidx.compose.material3.DatePickerDefaults.colors(
        containerColor = ZColor.Card, titleContentColor = ZColor.Muted, headlineContentColor = ZColor.Ink,
        weekdayContentColor = ZColor.Muted, subheadContentColor = ZColor.Muted, navigationContentColor = ZColor.Ink,
        yearContentColor = ZColor.Ink, currentYearContentColor = ZColor.Accent,
        selectedYearContentColor = ZColor.AccentInk, selectedYearContainerColor = ZColor.Accent,
        dayContentColor = ZColor.Ink, selectedDayContentColor = ZColor.AccentInk, selectedDayContainerColor = ZColor.Accent,
        todayContentColor = ZColor.Accent, todayDateBorderColor = ZColor.Accent, dividerColor = ZColor.Line,
    )
    fun done() {
        val ms = state.selectedDateMillis
        val onPick = req.second
        DatePick.request = null
        if (ms != null) {
            val c = java.util.Calendar.getInstance(utc).apply { timeInMillis = ms }
            onPick("%04d-%02d-%02d".format(c.get(java.util.Calendar.YEAR), c.get(java.util.Calendar.MONTH) + 1, c.get(java.util.Calendar.DAY_OF_MONTH)))
        }
    }
    androidx.compose.material3.DatePickerDialog(
        onDismissRequest = { DatePick.request = null },
        confirmButton = { androidx.compose.material3.TextButton(onClick = { done() }) { Text(stringResource(R.string.ok_word), color = ZColor.Accent, fontWeight = FontWeight.Bold) } },
        dismissButton = { androidx.compose.material3.TextButton(onClick = { DatePick.request = null }) { Text(stringResource(R.string.cancel), color = ZColor.Muted) } },
        colors = colors,
    ) { androidx.compose.material3.DatePicker(state = state, colors = colors) }
}
