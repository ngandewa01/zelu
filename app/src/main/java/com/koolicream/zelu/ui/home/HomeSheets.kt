package com.koolicream.zelu.ui.home

import android.app.DatePickerDialog
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.koolicream.zelu.Dates
import com.koolicream.zelu.rules.HomeNumbers
import com.koolicream.zelu.rules.Period
import com.koolicream.zelu.rules.fmtD
import com.koolicream.zelu.ui.kit.BtnKind
import com.koolicream.zelu.ui.kit.Ic
import com.koolicream.zelu.ui.kit.Ico
import com.koolicream.zelu.ui.kit.Sheet
import com.koolicream.zelu.ui.kit.SheetLabel
import com.koolicream.zelu.ui.kit.ZButton
import com.koolicream.zelu.ui.kit.press
import com.koolicream.zelu.ui.theme.LocalPal
import com.koolicream.zelu.ui.theme.Skin
import com.koolicream.zelu.ui.theme.ZText
import com.koolicream.zelu.ui.theme.palette
import com.koolicream.zelu.ui.theme.zStyle

private val PERS = listOf("m" to "This month", "lm" to "Last month", "3" to "Last 3 months", "6" to "Last 6 months",
    "12" to "Last 12 months", "all" to "All time", "cus" to "Custom dates")

/** "Show spending for": a plain list with each choice's dates on the right and a tick on the one picked. */
@Composable
fun PeriodSheet(open: Boolean, per: Period, nums: HomeNumbers, locked: Boolean, onClose: () -> Unit, onPick: (Period) -> Unit) {
    val p = LocalPal.current
    val sel0 = if (per.kind == "m" && per.off != 0) "lm" else per.kind
    var sel by remember(open) { mutableStateOf(sel0) }
    val today = Dates.today()
    var from by remember(open) { mutableStateOf(per.from.ifEmpty { Dates.shiftDays(today, -30) }) }
    var to by remember(open) { mutableStateOf(per.to.ifEmpty { today }) }
    Sheet(open, onClose, "Show spending for", "Months run payday to payday") {
        Column(Modifier.fillMaxWidth().drawBehind { drawLine(p.line, Offset(0f, 0f), Offset(size.width, 0f), density) }) {
            PERS.forEach { (k, name) ->
                val off = locked && k != "m"
                val on = k == sel
                Row(Modifier.fillMaxWidth().heightIn(min = 56.dp)
                    .drawBehind { drawLine(p.line, Offset(0f, size.height - density / 2), Offset(size.width, size.height - density / 2), density) }
                    .press(1f, enabled = !off) {
                        sel = k
                        if (k != "cus") onPick(Period(k))
                    },
                    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    ZText(name, zStyle(p.skin, 16f, if (off) p.ink3 else p.ink, if (on) 600 else 500), Modifier.weight(1f), maxLines = 1)
                    ZText(if (off) "Needs more history" else nums.rangeOf(k), zStyle(p.skin, 13f, p.ink3, tabular = true), maxLines = 1)
                    val a by animateFloatAsState(if (on) 1f else 0f, tween(200), label = "pk")
                    Box(Modifier.size(24.dp).graphicsLayer { alpha = a; val s = .6f + .4f * a; scaleX = s; scaleY = s }, contentAlignment = Alignment.Center) {
                        Ic(Ico.check, p.ink, 20.dp, 2.4f)
                    }
                }
            }
        }
        if (sel == "cus") {
            val err = when {
                from > to -> "The From date needs to come before the To date."
                to < nums.dataStart || from > today -> "Zelu has payments from " + fmtD(nums.dataStart) + " to " + fmtD(today) + "."
                else -> ""
            }
            Row(Modifier.fillMaxWidth().padding(top = 16.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                DateField("From", from, err.isNotEmpty(), nums.dataStart, today, Modifier.weight(1f)) { from = it }
                DateField("To", to, err.isNotEmpty(), nums.dataStart, today, Modifier.weight(1f)) { to = it }
            }
            ZText(err, zStyle(p.skin, 13f, p.warn), Modifier.padding(vertical = 8.dp).heightIn(min = 20.dp))
            ZButton("Apply", BtnKind.INK, full = true, enabled = err.isEmpty()) {
                onPick(Period("cus", 0, maxOf(from, nums.dataStart), minOf(to, today)))
            }
        }
    }
}

@Composable
private fun DateField(label: String, value: String, bad: Boolean, min: String, max: String, modifier: Modifier, onPick: (String) -> Unit) {
    val p = LocalPal.current
    val ctx = LocalContext.current
    Column(modifier, verticalArrangement = Arrangement.spacedBy(4.dp)) {
        ZText(label, zStyle(p.skin, 13f, p.ink2, 500))
        Box(Modifier.fillMaxWidth().height(48.dp).clip(RoundedCornerShape(12.dp)).background(p.key)
            .border(if (bad) 2.dp else 1.5.dp, if (bad) p.warn else p.line, RoundedCornerShape(12.dp))
            .press(1f) {
                val c = Dates.parse(value)
                DatePickerDialog(ctx, { _, y, m, d -> onPick(String.format(java.util.Locale.US, "%04d-%02d-%02d", y, m + 1, d)) },
                    c.get(java.util.Calendar.YEAR), c.get(java.util.Calendar.MONTH), c.get(java.util.Calendar.DAY_OF_MONTH)).apply {
                    datePicker.minDate = Dates.parse(min).timeInMillis; datePicker.maxDate = Dates.parse(max).timeInMillis
                }.show()
            }.padding(horizontal = 12.dp), contentAlignment = Alignment.CenterStart) {
            ZText(fmtD(value), zStyle(p.skin, 16f, p.ink, 500, tabular = true), maxLines = 1)
        }
    }
}

/** A short confirm sheet: title, one paragraph, a primary button and a text button under it. */
@Composable
fun ConfirmSheet(open: Boolean, title: String, body: String, keep: String, go: String, danger: Boolean,
                 onClose: () -> Unit, onKeep: () -> Unit, onGo: () -> Unit) {
    val p = LocalPal.current
    Sheet(open, onClose, title, closeButton = false) {
        Column(Modifier.padding(bottom = 8.dp)) {
            ZText(body, zStyle(p.skin, 15f, p.ink2), Modifier.padding(bottom = 24.dp))
            ZButton(keep, BtnKind.INK, full = true, onClick = onKeep)
            ZButton(go, BtnKind.TEXT, full = true, danger = danger, modifier = Modifier.padding(top = 8.dp), onClick = onGo)
        }
    }
}

/** The menu: the two themes with a small picture of each, then the settings rows. */
@Composable
fun MenuSheet(open: Boolean, skin: Skin, dark: Boolean, onClose: () -> Unit, onSkin: (Skin) -> Unit, onRow: (String) -> Unit) {
    val p = LocalPal.current
    Sheet(open, onClose, "Menu") {
        SheetLabel("Theme", first = true)
        Row(Modifier.fillMaxWidth().padding(bottom = 24.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            ThemeCard(Skin.FLICK, skin == Skin.FLICK, dark, "Flickbook", "Pace line against your plan", Modifier.weight(1f)) { onSkin(Skin.FLICK) }
            ThemeCard(Skin.CHIT, skin == Skin.CHIT, dark, "Chit Board", "A bar for every day", Modifier.weight(1f)) { onSkin(Skin.CHIT) }
        }
        listOf(Ico.tag to "Categories and names", Ico.sms to "Bank SMS and accounts", Ico.cal to "Payday and monthly plan", Ico.file to "Save a backup file")
            .forEach { (ic, t) ->
                Row(Modifier.fillMaxWidth().heightIn(min = 56.dp)
                    .drawBehind { drawLine(p.line, Offset(0f, size.height - density / 2), Offset(size.width, size.height - density / 2), density) }
                    .press(1f) { onRow(t) }, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Ic(ic, p.ink)
                    ZText(t, zStyle(p.skin, 15f, p.ink, 500), Modifier.weight(1f))
                    Ic(Ico.chevR, p.ink3, 16.dp)
                }
            }
    }
}

@Composable
private fun ThemeCard(s: Skin, on: Boolean, dark: Boolean, name: String, desc: String, modifier: Modifier, onClick: () -> Unit) {
    val p = LocalPal.current
    val shape = RoundedCornerShape(20.dp)
    Box(modifier.clip(shape).background(p.key).border(if (on) 2.dp else 1.5.dp, if (on) p.ink else p.line, shape).press(.98f, onClick = onClick)) {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Preview(s, dark)
            ZText(name, zStyle(s, 16f, p.ink, 600, 112f, lineHeight = 19.2f), maxLines = 1)
            ZText(desc, zStyle(p.skin, 12f, p.ink2, lineHeight = 12f * 1.35f))
        }
        val a by animateFloatAsState(if (on) 1f else 0f, tween(180), label = "tick")
        Box(Modifier.align(Alignment.TopEnd).padding(8.dp).size(24.dp).graphicsLayer { alpha = a; val k = .8f + .2f * a; scaleX = k; scaleY = k }
            .clip(CircleShape).background(p.ink), contentAlignment = Alignment.Center) { Ic(Ico.check, p.bg, 14.dp, 2.6f) }
    }
}

/** The theme's small picture, drawn from the mock's 140×64 sketches in that theme's own colours. */
@Composable
private fun Preview(s: Skin, dark: Boolean) {
    val q = palette(s, dark)
    Canvas(Modifier.fillMaxWidth().aspectRatio(140f / 64f).clip(RoundedCornerShape(12.dp))) {
        val k = size.width / 140f
        drawRect(q.bg)
        if (s == Skin.FLICK) {
            // the CSS fills the line's path too, so the pace curve reads as a filled shape, as in the mock
            val pts = listOf(12f to 54f, 30f to 50f, 46f to 47f, 60f to 44f, 74f to 38f, 88f to 30f, 100f to 24f)
            val path = Path().apply { pts.forEachIndexed { i, (x, y) -> if (i == 0) moveTo(x * k, y * k) else lineTo(x * k, y * k) } }
            drawPath(path, q.ink)
            drawPath(path, q.ink, style = Stroke(2.5f * k, cap = androidx.compose.ui.graphics.StrokeCap.Round, join = androidx.compose.ui.graphics.StrokeJoin.Round))
            drawLine(q.ink.copy(alpha = .45f), Offset(12 * k, 14 * k), Offset(128 * k, 14 * k), k, pathEffect = PathEffect.dashPathEffect(floatArrayOf(2 * k, 3 * k)))
            drawCircle(q.acc, 5 * k, Offset(100 * k, 24 * k))
        } else {
            listOf(18, 10, 24, 14, 8, 20, 30, 16, 34, 26).forEachIndexed { i, h ->
                val last = i == 9
                drawRoundRect(if (last) q.acc else q.ink.copy(alpha = if (h > 20) .85f else .35f), Offset((12 + i * 12) * k, (54 - h) * k),
                    Size(7 * k, h * k), CornerRadius(3.5f * k))
            }
        }
    }
}
