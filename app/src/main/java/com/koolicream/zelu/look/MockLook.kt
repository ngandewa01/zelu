package com.koolicream.zelu

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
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
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

// Only on this picture branch: the changes suggested on "Zelu, all screens", never part of the app until the user agrees.
internal object MockLook { @Volatile var five = false
    /** 1: one line of words, 2: one search bar, 3: three plain words. */ @Volatile var filters = 1
    @Volatile var open: String? = null }

/** The yellow for words: warm on dark, a darker amber where the card is white (5.6 to 1). */
@Composable internal fun askInk(): Color = if (ZTheme.dark) Look.colors.accent else Color(0xFF8A5D00)

/** The bank's own mark from old Zelu, on white; its letters where Zelu has none. */
@Composable internal fun BankTile(key: String, letters: String, size: Dp, under: Color, ink: Color) {
    val logo = bankLogoRes(key)
    if (logo != null) Box(Modifier.size(size).background(Color.White, RoundedCornerShape(size / 3)), contentAlignment = Alignment.Center) { Image(painterResource(logo), null, Modifier.size(size * 0.66f)) }
    else Box(Modifier.size(size).background(under, RoundedCornerShape(size / 3)), contentAlignment = Alignment.Center) { Text(letters, color = ink, style = Look.text(13f, FontWeight.SemiBold, Look.fonts.figure), maxLines = 1) }
}

/** What a list shows, in one of three ways. [now]: what it shows; [on]: something is left out. [tabs]: the three plain words. */
@Composable internal fun MockTools(now: String, on: Boolean, tabs: List<Pair<String, Boolean>>, onTab: (Int) -> Unit, onSearch: () -> Unit, onClear: () -> Unit, onFilter: () -> Unit) {
    val c = Look.colors
    @Composable fun touch(icon: String, label: String, f: () -> Unit) = Box(Modifier.size(48.dp).pressable(0.92f, onClick = f).semantics { contentDescription = label }, contentAlignment = Alignment.Center) { LineIcon(icon, c.ink) }
    Row(Modifier.fillMaxWidth().height(48.dp), verticalAlignment = Alignment.CenterVertically) {
        when (MockLook.filters) {
            2 -> Row(Modifier.fillMaxWidth().height(48.dp).pressable(0.985f, onClick = onSearch).background(c.key, RoundedCornerShape(24.dp)).padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                LineIcon(LineIcons.SEARCH, c.ink2, size = 20.dp); Spacer(Modifier.width(10.dp))
                Text(if (on) now else "Search or filter", color = if (on) c.ink else c.ink2, style = Look.text(15f, if (on) FontWeight.SemiBold else FontWeight.Normal), maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                if (on) LineIcon(LineIcons.CLOSE, c.ink, size = 18.dp)
            }
            3 -> { val more = on && tabs.none { it.first == now }
                Row(Modifier.weight(1f), Arrangement.spacedBy(22.dp)) { (tabs.map { it.first to (it.second && !more) } + (if (more) listOf(now to true) else emptyList())).forEachIndexed { i, (w, sel) -> Column(Modifier.height(48.dp).pressable(0.96f) { if (i < tabs.size) onTab(i) else onClear() }, Arrangement.Center, Alignment.CenterHorizontally) {
                    Text(w, color = if (sel) c.ink else c.ink3, style = Look.text(16f, FontWeight.SemiBold), maxLines = 1); Spacer(Modifier.height(4.dp)); Box(Modifier.size(18.dp, 2.dp).background(if (sel) c.ink else Color.Transparent)) } } }
                if (more) touch(LineIcons.CLOSE, "Show all payments", onClear)
                Box(Modifier.offset(x = 12.dp)) { touch(LineIcons.SEARCH, "Search or filter", onFilter) } }
            else -> { Row(Modifier.weight(1f).height(48.dp).pressable(0.985f, onClick = onFilter).semantics { contentDescription = "Filter, now $now" }, verticalAlignment = Alignment.CenterVertically) {
                    Text(now, color = c.ink, style = Look.text(16f, FontWeight.SemiBold), maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false)); Spacer(Modifier.width(6.dp)); LineIcon(LineIcons.DOWN, c.ink2, size = 16.dp) }
                if (on) touch(LineIcons.CLOSE, "Show all payments", onClear)
                Box(Modifier.offset(x = 12.dp)) { touch(LineIcons.SEARCH, "Search payments", onSearch) } }
        }
    }
}

/** One row of the filter sheet: what it is at the left, what is chosen at the right. Pressed, it lists its choices as plain lines. */
@Composable internal fun MockPick(name: String, options: List<Pair<String, Boolean>>, first: Boolean = false, onPick: (Int) -> Unit) {
    val c = Look.colors; var open by remember { mutableStateOf(MockLook.open == name) }
    Column(Modifier.fillMaxWidth()) {
        if (!first) Box(Modifier.fillMaxWidth().height(1.dp).background(c.line))
        Row(Modifier.fillMaxWidth().heightIn(min = 60.dp).pressable(0.985f) { open = !open }, verticalAlignment = Alignment.CenterVertically) {
            Text(name, color = c.ink2, style = Look.text(16f), modifier = Modifier.weight(1f))
            Text(options.filter { it.second }.joinToString(", ") { it.first }, color = c.ink, style = Look.text(16f, FontWeight.SemiBold), maxLines = 1, overflow = TextOverflow.Ellipsis)
            Spacer(Modifier.width(8.dp)); LineIcon(LineIcons.DOWN, c.ink3, size = 16.dp)
        }
        if (open) options.forEachIndexed { i, (w, on) -> Row(Modifier.fillMaxWidth().height(48.dp).pressable(0.985f) { onPick(i) }.padding(start = 16.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(w, color = c.ink, style = Look.text(16f, if (on) FontWeight.SemiBold else FontWeight.Normal), modifier = Modifier.weight(1f)); if (on) LineIcon(LineIcons.CHECK, c.ink, size = 20.dp) } }
    }
}

/** The accounts on Home, each with a switch: off takes its card away, on brings it back. */
@Composable internal fun HomeAccountsSheet(all: List<BankCard>, off: Set<String>, onSwitch: (String, Boolean) -> Unit, onNotMine: (String) -> Unit, onDismiss: () -> Unit) {
    val c = Look.colors
    LookSheet("Accounts on Home", "Switch one off to take its card away. Switch it on to bring it back.", onDismiss = onDismiss) {
        all.forEachIndexed { i, b -> val on = b.key !in off
            if (i > 0) Box(Modifier.fillMaxWidth().height(1.dp).background(c.line))
            Row(Modifier.fillMaxWidth().heightIn(min = 72.dp).testTag("home-account").pressable(0.985f) { onSwitch(b.key, !on) }.padding(vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.alpha(if (on) 1f else 0.5f)) { BankTile(b.key, b.letters, 40.dp, c.chip, c.ink) }; Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(b.name, color = if (on) c.ink else c.ink2, style = Look.text(16f, FontWeight.SemiBold)); Text(if (on) b.sub else "Off Home. Its payments still count.", color = c.ink2, style = Look.text(13f), modifier = Modifier.padding(top = 2.dp))
                    if (!on) Box(Modifier.heightIn(min = 40.dp).pressable { onNotMine(b.key) }, contentAlignment = Alignment.CenterStart) { Text("Not my account, leave them out", color = c.ink, style = Look.text(14f, FontWeight.SemiBold)) }
                }
                Spacer(Modifier.width(12.dp)); LookSwitch(on)
            }
        }
    }
}

/** An eye that shuts: the upper lid comes down onto the lower one, and three lashes come out. */
@Composable internal fun LidEye(k: Float, tint: Color) = Canvas(Modifier.size(26.dp)) {
    val u = size.minDimension / 24f
    fun p(x: Float, y: Float) = androidx.compose.ui.geometry.Offset(x * u, y * u)
    val w = androidx.compose.ui.graphics.drawscope.Stroke(1.9f * u, cap = androidx.compose.ui.graphics.StrokeCap.Round, join = androidx.compose.ui.graphics.StrokeJoin.Round)
    val top = 2.6f + (19.4f - 2.6f) * k
    val eye = androidx.compose.ui.graphics.Path().apply { moveTo(2f * u, 11.5f * u); quadraticTo(12f * u, top * u, 22f * u, 11.5f * u); quadraticTo(12f * u, 20.4f * u, 2f * u, 11.5f * u); close() }
    if (k < 1f) drawContext.canvas.let { cv -> cv.save(); cv.clipPath(eye); drawCircle(tint, 3.7f * u, p(12f, 11.6f)); drawCircle(if (tint.red > 0.5f) Color(0xFF121311) else Color.White, 1.15f * u, p(13.2f, 10.4f)); cv.restore() }
    drawPath(eye, tint, style = w)
    if (k > 0f) for ((a, b) in listOf(p(6.2f, 14.6f) to p(4.7f, 17.3f), p(12f, 16.1f) to p(12f, 19.4f), p(17.8f, 14.6f) to p(19.3f, 17.3f))) drawLine(tint, a, a + (b - a) * k, 1.9f * u, androidx.compose.ui.graphics.StrokeCap.Round)
}
