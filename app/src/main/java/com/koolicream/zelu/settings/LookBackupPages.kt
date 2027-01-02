package com.koolicream.zelu

// 3. Look: the Home chart's theme on a selector knob over a small Home screen, the light/dark slide and where Zelu
// opens. 4. Backup and privacy: the key lock and the weekly slots it fills, the backup keys, the app lock, the CSV
// export and Erase under a flip cover.

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private val START_KEYS = listOf("ledger" to "Home", "payees" to "Payments", "spend" to "Insights", "dues" to "Bills")

// ============================ 3. Look ============================

@Composable internal fun ColumnScope.LookPage(s: AppState, ui: DeckUi) {
    val ctx = LocalContext.current
    val money = remember(ui.tick, s.rows, s.monthlyBudget) { MonthMoney.of(s) }
    val theme = ctx.getSharedPreferences("zelu_theme", android.content.Context.MODE_PRIVATE)
    var tick by remember { mutableIntStateOf(0) }
    val mode = remember(tick, ZTheme.dark) { if (!theme.contains("dark")) 2 else if (theme.getBoolean("dark", false)) 1 else 0 }
    val ui2 = remember(tick) { ctx.getSharedPreferences("zelu_ui", android.content.Context.MODE_PRIVATE) }
    val start = START_KEYS.indexOfFirst { it.first == (ui2.getString("start", "ledger") ?: "ledger") }.coerceAtLeast(0)
    DeckBody {
        DeckSec(first = true, top = 16.dp) {
            MiniHome(s, money, big = true, modifier = Modifier.fillMaxWidth())
            Spacer(Modifier.height(16.dp))
            SelectorDial(listOf("Flickbook" to "Pace line against your plan", "Chit Board" to "A bar for every day"), if (Look.skin == Skin.CHIT_BOARD) 1 else 0, 88.dp, "Home chart",
                amber = true, onSelect = { chooseSkin(ctx, it) }, tagPrefix = "look-theme-")
        }
        DeckSec {
            LegendRow("Mode")
            SlideSelect(listOf("Light", "Dark", "Like my phone"), mode, "Mode", onSelect = { i ->
                when (i) {
                    0 -> chooseDark(ctx, false)
                    1 -> chooseDark(ctx, true)
                    else -> ThemeChange.run(null) {
                        theme.edit().remove("dark").apply()
                        ZTheme.dark = darkChosen(ctx)
                    }
                }
                tick++
            }, modifier = Modifier.testTag("look-mode"))
        }
        DeckSec {
            LegendRow("Open Zelu on")
            SelectorDial(START_KEYS.map { it.second to null }, start, 72.dp, "Open Zelu on", onSelect = { i -> ui2.edit().putString("start", START_KEYS[i].first).apply(); tick++ })
        }
    }
}

// ============================ 4. Backup and privacy ============================

@Composable internal fun ColumnScope.BackupPage(s: AppState, ui: DeckUi) {
    val c = deck
    val ctx = LocalContext.current
    val tick = ui.tick
    val pw = remember(tick) { Backup.hasPassword(s.context) }
    val last = remember(tick) { Backup.lastAny(s.context) }
    val weekly = s.autoBackup
    val state = remember(tick, pw, last) { backupState(s) }
    DeckBody {
        DeckSec(first = true, top = 16.dp) {
            Column(Modifier.fillMaxWidth().well(RoundedCornerShape(16.dp))) {
                KeyLock(pw)
                BackupSlots(s, pw, weekly, last, Modifier.padding(horizontal = 12.dp).drawTopLine(c.line))
            }
            Row(Modifier.padding(top = 16.dp).heightIn(min = 24.dp), verticalAlignment = Alignment.CenterVertically) {
                Lamp(state.first); Spacer(Modifier.width(9.dp)); T(state.second, dt(16f, FontWeight.SemiBold), lines = 1)
            }
            T(when {
                !pw -> "Backups wait until you set one. You need it to restore on a new phone."
                last > 0 -> "Last at " + (if (Dates.fmtMs(last) == Dates.today()) DayClock.fmt(DayClock.hourOf(last)) else dayMonth(Dates.fmtMs(last))) + ". You need the password to restore on a new phone."
                else -> "You need the password to restore on a new phone."
            }, dt(14f, line = 1.45f), c.ink2, Modifier.padding(start = 25.dp, top = 8.dp, bottom = 16.dp))
            if (!pw) InkPill("Set password", { ui.sheet = "pw" }, Modifier.testTag("backup-setpw"))
            else PushKey({ ui.sheet = "pw" }) { KeyText("Change password") }
        }
        DeckSec {
            DeckRow("Weekly backup", if (weekly) nextBackupDay(s) else "Off") {
                SlideSwitch(weekly, "Weekly backup") { on -> s.autoBackup = on; Backup.setAutoOn(s.context, on); ui.refresh() }
            }
            Tray(Modifier.padding(top = 8.dp)) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    var busy by remember { mutableStateOf(false) }
                    PushKey({
                        busy = true
                        s.backupNow()
                        s.scope.launch { delay(1200); busy = false; ui.refresh(); if (Dates.fmtMs(Backup.lastAny(s.context)) == Dates.today()) ui.say("Backed up") }
                    }, Modifier.weight(1f), enabled = pw && !busy) { KeyText(if (busy) "Backing up" else "Back up now") }
                    PushKey({ s.restoreLauncher?.launch(arrayOf("*/*")) }, Modifier.weight(1f)) { KeyText("Restore") }
                }
            }
        }
        DeckSec {
            DeckRow("App lock", "Ask for the phone lock when Zelu opens") {
                SlideSwitch(s.lockOn, "App lock") { on ->
                    val km = ctx.getSystemService(android.content.Context.KEYGUARD_SERVICE) as android.app.KeyguardManager
                    if (on && !km.isDeviceSecure) ui.say("Set a screen lock on your phone first")
                    else {
                        s.lockOn = on
                        ctx.getSharedPreferences("zelu_security", android.content.Context.MODE_PRIVATE).edit().putBoolean("lock", on).apply()
                        ui.say(if (on) "Zelu asks for your phone lock from now on" else "App lock is off")
                    }
                }
            }
            PushKey({ exportAll(s, ui) }, Modifier.padding(top = 8.dp), KeyKind.TALL) {
                TallKeyBody("Export spending to Excel", "A CSV file of every payment", icon = "M6 3h8l4 4v14H6zM14 3v4h4M9 13h6M9 17h6")
            }
        }
        DeckSec {
            FlipCover(paymentCount(s), onErase = { ui.dialog = "erase" })
        }
    }
}

/** The weekday backups run on, plural: the day of the last weekly backup, or Sunday before the first. */
private fun nextBackupDay(s: AppState): String {
    val last = Backup.lastAuto(s.context)
    if (last <= 0) return DECK_DAYS[0]   // as the slots show: Sundays until the first weekly backup
    val c = java.util.Calendar.getInstance(Dates.IST); c.timeInMillis = last
    return DECK_DAYS[c.get(java.util.Calendar.DAY_OF_WEEK) - 1]
}

/** A row inside a deck section (.rowi): a name, a line under it, and a control on the right. */
@Composable internal fun DeckRow(name: String, sub: String?, modifier: Modifier = Modifier, lead: (@Composable () -> Unit)? = null, end: @Composable () -> Unit) {
    val c = deck
    Row(modifier.fillMaxWidth().heightIn(min = 56.dp).padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        lead?.invoke()
        Column(Modifier.weight(1f)) {
            T(name, dt(15f, FontWeight.SemiBold, line = 1.25f))
            if (sub != null) T(sub, dt(13f), c.ink2, Modifier.padding(top = 2.dp))
        }
        end()
    }
}

/** Every payment to a CSV file in Downloads/Zelu. */
private fun exportAll(s: AppState, ui: DeckUi) = s.withStorage {
    s.scope.launch {
        val rows = s.rows.filter { it.kind != Kind.IGNORE }
        val name = "zelu-spending-${Dates.today()}.csv"
        val ok = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { Exporter.saveCsv(s.context, rows, name) } != null
        ui.say(if (ok) "Saved $name to Downloads" else "Couldn't save the file to Downloads")
    }
}

/** The key lock: the amber key waits beside the lock until a password is set, then slides in and the cylinder turns. */
@Composable private fun KeyLock(set: Boolean) {
    val c = deck
    val slide by animateFloatAsState(if (set) -40f else 0f, tween(340, easing = Look.easeOut), label = "key")
    val turn by animateFloatAsState(if (set) 90f else 0f, tween(280, 300, Look.easeOut), label = "cyl")
    val slot by animateFloatAsState(if (set) 0f else 1f, tween(200), label = "slot")
    Canvas(Modifier.fillMaxWidth().height(112.dp).semantics { contentDescription = if (set) "Backup lock, set" else "Backup lock, waits for a password" }) {
        // viewBox 0 8 296 112, scaled to fit the height and centred
        val k = size.height / 112f
        val ox = (size.width - 296f * k) / 2f
        fun p(x: Float, y: Float) = Offset(ox + x * k, (y - 8f) * k)
        if (slot > 0f) drawRoundRect(c.line2.copy(alpha = c.line2.alpha * slot), p(136f, 40f), Size(124f * k, 48f * k), CornerRadius(24f * k),
            style = Stroke(1f * k, pathEffect = PathEffect.dashPathEffect(floatArrayOf(3f * k, 3f * k))))
        translate(slide * k, 0f) {
            drawRect(c.acc, p(150f, 61f), Size(52f * k, 6f * k)); drawRect(c.acc, p(156f, 67f), Size(6f * k, 5f * k)); drawRect(c.acc, p(168f, 67f), Size(6f * k, 4f * k))
            drawCircle(c.acc, 20f * k, p(222f, 64f)); drawCircle(c.well, 6f * k, p(229f, 64f))
        }
        drawCircle(c.deck, 44f * k, p(86f, 64f)); drawCircle(c.line2, 44f * k, p(86f, 64f), style = Stroke(1f * k))
        rotate(turn, p(86f, 64f)) {
            drawCircle(c.line, 34f * k, p(86f, 64f), style = Stroke(1f * k))
            drawPath(Path().apply {
                val o = p(86f, 48f)
                addOval(androidx.compose.ui.geometry.Rect(Offset(o.x, o.y + 7f * k), 7f * k))
                moveTo(o.x - 3.6f * k, o.y + 12f * k); lineTo(o.x - 6.4f * k, o.y + 28f * k); lineTo(o.x + 6.4f * k, o.y + 28f * k); lineTo(o.x + 3.6f * k, o.y + 12f * k); close()
            }, c.ink)
        }
    }
}

/**
 * The weekly slots: the four backup days before today, today, and the four after. A slot fills when a backup was made
 * that day; with no password the ones ahead are struck through in warn, since they can't happen yet.
 */
@Composable private fun BackupSlots(s: AppState, pw: Boolean, weekly: Boolean, last: Long, modifier: Modifier) {
    val c = deck
    val tm = rememberTextMeasurer()
    val today = Dates.today()
    val lastAuto = Backup.lastAuto(s.context)
    val dow = java.util.Calendar.getInstance(Dates.IST).apply { if (lastAuto > 0) timeInMillis = lastAuto }.get(java.util.Calendar.DAY_OF_WEEK).let { if (lastAuto > 0) it else java.util.Calendar.SUNDAY }
    val days = remember(today, dow) {
        fun dayNo(d: String) = Dates.parse(d).get(java.util.Calendar.DAY_OF_WEEK)
        val past = ArrayList<String>(); var d = Dates.shiftDays(today, -1)
        while (past.size < 4) { if (dayNo(d) == dow) past.add(0, d); d = Dates.shiftDays(d, -1) }
        val ahead = ArrayList<String>(); d = Dates.shiftDays(today, 1)
        while (ahead.size < 4) { if (dayNo(d) == dow) ahead.add(d); d = Dates.shiftDays(d, 1) }
        past to ahead
    }
    val backed = setOfNotNull(Backup.lastAuto(s.context).takeIf { it > 0 }?.let { Dates.fmtMs(it) }, Backup.lastManual(s.context).takeIf { it > 0 }?.let { Dates.fmtMs(it) })
    val small = dt(12f, FontWeight.Medium, 88, line = 1f, print = true)
    val bold = dt(12f, FontWeight.SemiBold, 88, line = 1f, print = true)
    Canvas(modifier.fillMaxWidth().aspectRatio(272f / 88f).semantics {
        contentDescription = if (!pw) "No backups yet. The days ahead wait for a password." else if (weekly) "Weekly backups, next ones ahead." else "Weekly backup is off."
    }) {
        val k = size.width / 272f
        val y = 22f; val h = 40f; val w = 24f
        fun text(t: String, x: Float, yy: Float, st: androidx.compose.ui.text.TextStyle, col: Color, centre: Boolean) {
            val lay = tm.measure(t, st)
            drawText(lay, col, Offset(x * k - (if (centre) lay.size.width / 2f else 0f), yy * k - lay.size.height * 0.75f))
        }
        val (past, ahead) = days
        val xs = listOf(4f, 34f, 64f, 94f) + listOf(154f, 184f, 214f, 244f)
        val all = past + ahead
        var lastMonth = ""
        all.forEachIndexed { i, d ->
            val m = MONTH_ABBR[d.substring(5, 7).toInt() - 1]
            if (m != lastMonth) { text(m, xs[i], 12f, small, c.ink2, false); lastMonth = m }
            val x = xs[i]
            val filled = d in backed
            if (i < 4) {
                if (filled) drawRoundRect(c.ink.copy(alpha = 0.6f), Offset(x * k, y * k), Size(w * k, h * k), CornerRadius(7f * k))
                else drawRoundRect(c.line2, Offset((x + 0.75f) * k, (y + 0.75f) * k), Size((w - 1.5f) * k, (h - 1.5f) * k), CornerRadius(7f * k),
                    style = Stroke(1.5f * k, pathEffect = PathEffect.dashPathEffect(floatArrayOf(3f * k, 3f * k))))
            } else if (!pw) {
                drawRoundRect(c.warn, Offset((x + 0.75f) * k, (y + 0.75f) * k), Size((w - 1.5f) * k, (h - 1.5f) * k), CornerRadius(7f * k),
                    style = Stroke(1.5f * k, pathEffect = PathEffect.dashPathEffect(floatArrayOf(3f * k, 3f * k))))
                drawLine(c.warn, Offset((x + 7f) * k, (y + 27f) * k), Offset((x + w - 7f) * k, (y + 13f) * k), 1.5f * k, StrokeCap.Round)
            } else {
                drawRoundRect(c.ink.copy(alpha = if (weekly) 0.6f else 0.2f), Offset((x + 0.75f) * k, (y + 0.75f) * k), Size((w - 1.5f) * k, (h - 1.5f) * k), CornerRadius(7f * k), style = Stroke(1.5f * k))
            }
            text(d.substring(8, 10).toInt().toString(), x + w / 2, 80f, small, c.ink2, true)
        }
        val tx = 124f
        if (today in backed) {
            drawRoundRect(c.ink, Offset(tx * k, y * k), Size(w * k, h * k), CornerRadius(7f * k))
            drawPath(Path().apply { moveTo((tx + 7f) * k, (y + 21f) * k); lineTo((tx + 11f) * k, (y + 25f) * k); lineTo((tx + 18f) * k, (y + 17f) * k) }, c.well,
                style = Stroke(2.2f * k, cap = StrokeCap.Round, join = StrokeJoin.Round))
        } else drawLine(c.ink2, Offset((tx + w / 2) * k, (y - 4f) * k), Offset((tx + w / 2) * k, (y + h + 4f) * k), 2f * k, StrokeCap.Round)
        text("Today", tx + w / 2, 80f, bold, c.ink, true)
    }
}

/** Erase, under a striped flip cover: lift the cover to reach the button. It closes again by itself after 8 seconds. */
@Composable private fun FlipCover(payments: Int, onErase: () -> Unit) {
    val c = deck
    var open by remember { mutableStateOf(false) }
    val a by animateFloatAsState(if (open) -104f else 0f, tween(380, easing = Look.easeDrawer), label = "cover")
    LaunchedEffect(open) { if (open) { delay(8000); open = false } }
    Box(Modifier.fillMaxWidth().padding(top = 8.dp).heightIn(min = 112.dp)) {
        Column(Modifier.matchParentSize().well(RoundedCornerShape(16.dp)).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterVertically)) {
            T("Deletes all Zelu data from this phone.", dt(14f, line = 1.45f), c.ink2)
            Row(Modifier.height(44.dp).clip(RoundedCornerShape(22.dp)).background(Color.Transparent)
                .warnBorder(c.warn).press(0.97f, enabled = open) { onErase() }.padding(horizontal = 16.dp).testTag("erase-button"),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                LineIcon("M4 7h16M9 7V4h6v3M6 7l1 13h10l1-13", c.warn, size = 18.dp)
                T("Erase everything", dt(14f, FontWeight.SemiBold), c.warn, lines = 1)
            }
        }
        if (a > -100f) Row(Modifier.matchParentSize().graphicsLayer { rotationX = a; transformOrigin = androidx.compose.ui.graphics.TransformOrigin(0.5f, 0f); cameraDistance = 700f * density }
            .raised(RoundedCornerShape(16.dp), c.cap, c.key).stripes(c.warn.copy(alpha = 0.09f))
            .press(0.99f, label = "Erase everything. Lift the cover to reach it") { open = true }.padding(horizontal = 16.dp).testTag("erase-cover"),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Column(Modifier.weight(1f)) {
                T("Erase everything", dt(15f, FontWeight.SemiBold), c.warn)
                T("Lift the cover to reach it", dt(13f), c.ink2, Modifier.padding(top = 2.dp))
            }
            Box(Modifier.size(44.dp).raised(CircleShape, c.e1, c.deck), contentAlignment = Alignment.Center) { LineIcon("M6 15l6-6 6 6", c.ink, size = 20.dp) }
        }
    }
}

private fun Modifier.warnBorder(col: Color) = this.border(1.5.dp, col, RoundedCornerShape(22.dp))

/** The cover's warning stripes: 10 wide, every 20, leaning like the mock's -45° gradient. */
private fun Modifier.stripes(col: Color) = this.drawBehind {
    val w = 10.dp.toPx() * 1.4142f; val period = w * 2; val hgt = size.height
    var x = -hgt
    while (x < size.width) {
        drawPath(Path().apply { moveTo(x + w, hgt); lineTo(x + w * 2, hgt); lineTo(x + w * 2 + hgt, 0f); lineTo(x + w + hgt, 0f); close() }, col)
        x += period
    }
}
