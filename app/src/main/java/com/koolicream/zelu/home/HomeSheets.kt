package com.koolicream.zelu

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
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
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.runtime.produceState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import androidx.compose.ui.text.style.TextAlign

// The sheets that open from Home and from the menu button: the period, safe to spend, and the menu with the theme choice.

private fun amount(v: Double) = if (Privacy.hideBalance) HOME_MASK else money(v)

@Composable internal fun HomePeriodSheet(n: HomeNumbers, now: HomePeriod, title: String = "Show spending for", onPick: (HomePeriod) -> Unit, onDismiss: () -> Unit) {
    val c = Look.colors; val ctx = LocalContext.current; val today = Dates.today()
    var custom by remember { mutableStateOf(now.kind == "cus") }
    var from by remember { mutableStateOf(if (now.kind == "cus") now.from else maxOf(n.earliest, Dates.shiftDays(today, -29))) }
    var to by remember { mutableStateOf(if (now.kind == "cus") now.to else today) }
    val choices = listOf("This month" to HomePeriod(), "Last month" to HomePeriod("m", 1), "Last 3 months" to HomePeriod("3"), "Last 6 months" to HomePeriod("6"),
        "Last 12 months" to HomePeriod("12"), "All time" to HomePeriod("all"))
    LookSheet(title, if (MonthCycle.rule.payday) "Months run payday to payday" else "Months run from the 1st", onDismiss = onDismiss) {
        val away = LocalSheetAway.current; var picked by remember { mutableStateOf(now) }
        Box(Modifier.fillMaxWidth().height(1.dp).background(c.line))
        choices.forEach { (name, p) ->
            val off = n.onlyThisMonth && !p.isNow
            PeriodRow(name, if (off) "Needs more history" else remember(n, p) { n.rangeOf(p) }, !custom && picked == p, !off) { custom = false; picked = p; away { onPick(p) } }
        }
        PeriodRow("Custom dates", if (n.onlyThisMonth) "Needs more history" else if (now.kind == "cus") remember(n, now) { n.rangeOf(now) } else "Pick dates", custom, !n.onlyThisMonth) { custom = true }
        AnimatedVisibility(custom, enter = fadeIn() + expandVertically(), exit = fadeOut() + shrinkVertically()) {
            Column {
                Row(Modifier.fillMaxWidth().padding(top = 16.dp), Arrangement.spacedBy(12.dp)) {
                    DateBox("From", from, Modifier.weight(1f)) { pickDate(ctx, from) { from = it } }
                    DateBox("To", to, Modifier.weight(1f)) { pickDate(ctx, to) { to = it } }
                }
                val wrong = n.customError(from, to)
                Text(wrong.orEmpty(), color = c.warn, style = Look.text(13f), modifier = Modifier.padding(vertical = 8.dp).heightIn(min = 20.dp).semantics { liveRegion = LiveRegionMode.Polite })
                WideButton("Apply", solid = true, enabled = wrong == null) { away { onPick(n.custom(from, to)) } }
            }
        }
    }
}

@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable private fun PeriodRow(name: String, range: String, on: Boolean, enabled: Boolean, onClick: () -> Unit) {
    val c = Look.colors
    Column(Modifier.fillMaxWidth().selectable(on, enabled = enabled, role = Role.RadioButton, onClick = onClick)) {
        Row(Modifier.fillMaxWidth().heightIn(min = 55.dp), verticalAlignment = Alignment.CenterVertically) {
            FlowRow(Modifier.weight(1f).padding(vertical = 4.dp), Arrangement.SpaceBetween) {
                Text(name, color = if (enabled) c.ink else c.ink3, style = Look.text(16f, if (on) FontWeight.SemiBold else FontWeight.Medium), modifier = Modifier.align(Alignment.CenterVertically).padding(end = 12.dp))
                Text(range, color = c.ink3, style = Look.text(13f, even = true), modifier = Modifier.align(Alignment.CenterVertically))
            }
            Spacer(Modifier.width(12.dp))
            Box(Modifier.size(24.dp), contentAlignment = Alignment.Center) { if (on) LineIcon(LineIcons.CHECK, c.ink, size = 20.dp, stroke = 2.4f) }
        }
        Box(Modifier.fillMaxWidth().height(1.dp).background(c.line))
    }
}

@Composable private fun DateBox(label: String, date: String, modifier: Modifier, onClick: () -> Unit) {
    val c = Look.colors
    Column(modifier) {
        Text(label, color = c.ink2, style = Look.text(13f, FontWeight.Medium))
        Spacer(Modifier.height(4.dp))
        Box(Modifier.fillMaxWidth().height(48.dp).pressable(onClick = onClick).semantics { contentDescription = "$label, " + prettyDate(date) }
            .clip(RoundedCornerShape(12.dp)).background(c.key).border(1.5.dp, c.line, RoundedCornerShape(12.dp)).padding(horizontal = 12.dp), contentAlignment = Alignment.CenterStart) {
            Text(dayMonth(date) + " " + date.take(4), color = c.ink, style = Look.text(16f, FontWeight.Medium, even = true), maxLines = 1)
        }
    }
}

/** Where the safe-to-spend figure comes from, in words, with the way to the bills behind it. */
@Composable internal fun SafeSheet(safe: SafeToSpend, plan: Double, onBills: () -> Unit, onDismiss: () -> Unit) {
    val c = Look.colors; val end = if (MonthCycle.rule.payday) "payday" else "month end"
    val bills = plural(safe.billCount, "bill", "bills"); val days = plural(safe.days, "day", "days")
    val cards = (if (safe.ticked > 0) " That includes " + amount(safe.ticked) + " you marked paid, since it isn’t in your spending yet." else "") +
        " Card bills are left out, since those spends are already counted."
    val title = when {
        safe.left < 0 -> "This month’s plan is used up"
        safe.short -> "Bills are more than what’s left"
        else -> amount(safe.perDay.toDouble()) + " a day until $end"
    }
    val body = when {
        safe.left < 0 -> "You’ve spent " + amount(-safe.left) + " more than your " + amount(plan) + " plan" + (if (safe.billCount > 0) ", and $bills due before $end come to " + amount(safe.bills) else "") + "." + cards
        safe.short -> amount(safe.left) + " is left in your plan, and $bills due before $end come to " + amount(safe.bills) + "." + cards
        safe.billCount == 0 -> amount(safe.left) + " left in your plan for $days, with no bills due before $end." + cards
        else -> amount(safe.left) + " left in your plan, minus " + amount(safe.bills) + " for $bills due before $end, leaves " + amount(safe.rest) + " for $days." + cards
    }
    LookSheet(title, closeButton = false, onDismiss = onDismiss) {
        Text(evenAmounts(body), color = c.ink2, style = Look.text(15f), modifier = Modifier.padding(bottom = 24.dp))
        val away = LocalSheetAway.current
        WideButton("Got it", solid = true) { away(onDismiss) }
        WideButton("Open Bills", solid = false, Modifier.padding(top = 8.dp)) { away(onBills) }
    }
}

/** The menu: the two themes, then the ways into everything else. */
@Composable internal fun MenuSheet(s: AppState, onDismiss: () -> Unit) {
    val c = Look.colors; val ctx = LocalContext.current
    var inside by remember { mutableStateOf<String?>(null) }
    val askSms = rememberSmsAsk(s)
    when (inside) {
        "sms" -> LookSheet("Bank SMS and accounts", onDismiss = onDismiss) {
            val go = sheetGo(onDismiss)
            if (!s.smsOk) SheetRow(LineIcons.SMS, "Let Zelu read bank SMS") { go { askSms() } }
            else SheetRow(LineIcons.SMS, "Bank messages") { go { s.settingsAt = DeckPage.BANK.ordinal; s.settingsOpen = true } }
            SheetRow(LineIcons.LIST, "Accounts and cards") { go { s.stage = Stage.ACCOUNTS } }
        }
        "plan" -> LookSheet("Payday and monthly plan", onDismiss = onDismiss) {
            val go = sheetGo(onDismiss)
            SheetRow(LineIcons.CALENDAR, "Month starts on", MonthCycle.describe().removePrefix("Payday, ").replaceFirstChar { it.uppercase() }) { go { s.monthCycleOpen = true } }
            SheetRow(LineIcons.TREND, "Monthly plan", if (s.monthlyBudget > 0) amount(s.monthlyBudget) else "Not set") { go { s.budgetDlg = true } }
        }
        else -> LookSheet("Menu", onDismiss = onDismiss) {
            val go = sheetGo(onDismiss)
            Text("Theme", color = c.ink3, style = Look.text(13f, FontWeight.Medium), modifier = Modifier.padding(bottom = 8.dp))
            // The tick moves to the choice, the sheet slides down, and then the page takes the new look.
            var picked by remember { mutableStateOf(Look.skin) }
            Row(Modifier.fillMaxWidth().padding(bottom = 24.dp).height(IntrinsicSize.Min), Arrangement.spacedBy(12.dp)) {
                Skin.entries.forEach { k -> ThemeCard(k, k == picked, Modifier.weight(1f).fillMaxHeight()) {
                    picked = k
                    PALETTES.indexOfFirst { it.name == k.label }.takeIf { it >= 0 }?.let { i ->
                        go { if (k != Look.skin) ThemeChange.run(null) { ZTheme.palette = i; savePalette(ctx.getSharedPreferences("zelu_theme", android.content.Context.MODE_PRIVATE), i) } } }
                } }
            }
            Box(Modifier.testTag("dark-theme")) { SwitchRow(LineIcons.CRESCENT, "Dark theme", null, ZTheme.dark) { chooseDark(ctx, it) } }
            Box(Modifier.fillMaxWidth().height(1.dp).background(c.line))
            SheetRow(LineIcons.TAG, "Categories and names") { go { s.catsOpen = true } }
            SheetRow(LineIcons.SMS, "Bank SMS and accounts") { inside = "sms" }
            SheetRow(LineIcons.CALENDAR, "Payday and monthly plan") { inside = "plan" }
            Box(Modifier.testTag("leave-emis")) { SwitchRow(LineIcons.EYE_OFF, LeaveOutEmis.TITLE, LeaveOutEmis.ABOUT, s.excludeEmi) { s.excludeEmi = it } }
            Box(Modifier.fillMaxWidth().height(1.dp).background(c.line))
            // Everything is kept on this phone only, so the row says when nothing is kept anywhere else.
            val saved by produceState(true) { value = withContext(Dispatchers.IO) { Backup.lastAny(s.context) > 0 } }
            SheetRow(LineIcons.FILE, "Save a backup file", if (saved) null else "Never saved", warn = !saved) { go { s.settingsAt = DeckPage.BACKUP.ordinal; s.settingsOpen = true } }
            SheetRow(LineIcons.MENU, "All settings") { go { s.settingsAt = 0; s.settingsOpen = true } }
        }
    }
}

@Composable private fun ThemeCard(skin: Skin, on: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val c = Look.colors; val own = zeluColors(skin, ZTheme.dark); val fonts = Look.fontsOf(skin)
    Box(modifier.clip(RoundedCornerShape(20.dp)).background(c.key).border(if (on) 2.dp else 1.5.dp, if (on) c.ink else c.line, RoundedCornerShape(20.dp))
        .selectable(on, role = Role.RadioButton, onClick = onClick).testTag("theme-" + skin.name).padding(12.dp)) {
        Column {
            Canvas(Modifier.fillMaxWidth().aspectRatio(140f / 64f).clip(RoundedCornerShape(12.dp)).background(own.page)) {
                scale(size.width / 140f, Offset.Zero) {
                    if (skin == Skin.FLICKBOOK) {
                        drawLine(own.ink, Offset(12f, 14f), Offset(128f, 14f), 1f, pathEffect = PathEffect.dashPathEffect(floatArrayOf(2f, 3f)), alpha = 0.45f)
                        val p = Path().apply { moveTo(12f, 54f); listOf(30f to 50f, 46f to 47f, 60f to 44f, 74f to 38f, 88f to 30f, 100f to 24f).forEach { lineTo(it.first, it.second) } }
                        drawPath(p, own.ink, style = Stroke(2.5f, cap = StrokeCap.Round, join = StrokeJoin.Round))
                        drawCircle(own.accent, 5f, Offset(100f, 24f))
                    } else listOf(18, 10, 24, 14, 8, 20, 30, 16, 34, 26).forEachIndexed { i, h ->
                        drawRoundRect(if (i == 9) own.accent else own.ink, Offset(12f + i * 12, 54f - h), Size(7f, h.toFloat()), CornerRadius(3.5f), alpha = if (i == 9) 1f else if (h > 20) 0.85f else 0.35f)
                    }
                }
            }
            WholeWords(skin.label, c.ink, Look.text(16f, FontWeight.SemiBold, fonts.figure, line = 1.2.em), Modifier.padding(top = 8.dp), TextAlign.Start)
            Text(skin.about, color = c.ink2, style = Look.text(12f, line = 1.35.em), modifier = Modifier.padding(top = 8.dp))
        }
        if (on) Box(Modifier.align(Alignment.TopEnd).offset(4.dp, (-4).dp).size(24.dp).background(c.ink, CircleShape), contentAlignment = Alignment.Center) { LineIcon(LineIcons.CHECK, c.page, size = 14.dp, stroke = 2.6f) }
    }
}
