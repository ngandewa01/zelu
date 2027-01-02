package com.koolicream.zelu

// 5. Bank messages: three status lamps, the read-history strip (the months read, the older inbox hatched while it is
// unread, and today close up with its payments and the read mark) over the reading meter, then the read keys, what needs
// a look, and Keep Zelu running.

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** The banks and wallets Zelu skipped, and the money messages it couldn't read, looked up when the page opens. */
internal object BankLook {
    var senders by mutableStateOf<List<Ingest.UnknownSender>?>(null)
    var unread by mutableStateOf<List<RawSms>?>(null)
}

@Composable internal fun ColumnScope.BankPage(s: AppState, ui: DeckUi) {
    val c = deck
    val ctx = LocalContext.current
    val tick = ui.tick
    LaunchedEffect(tick) {
        BankLook.senders = withContext(Dispatchers.IO) { Ingest.unrecognisedSenders(s.context) }
        BankLook.unread = withContext(Dispatchers.IO) { Ingest.unreadable(s.context) }.also { s.noteMissed(it.size) }
    }
    val senders = BankLook.senders.orEmpty(); val unread = BankLook.unread.orEmpty()
    val reading = ui.reading != null || s.loading
    val st = bankState(s, ui)
    val lastRead = remember(tick, reading) { Storage.lastRead(s.context) }
    val banks = remember(s.rows) { s.rows.filter { it.kind != Kind.IGNORE && it.source == "sms" }.map { it.account.substringBefore(' ').substringBefore('\u00A0') }.filter { it.isNotBlank() }.distinct().size }
    var blink by remember { mutableIntStateOf(0) }
    LaunchedEffect(Unit) { if (senders.isNotEmpty() || BankLook.senders == null) { delay(500); if (BankLook.senders.orEmpty().isNotEmpty()) blink = 1 } }
    DeckBody {
        DeckSec(first = true, top = 16.dp) {
            Row(Modifier.fillMaxWidth().padding(top = 8.dp, bottom = 16.dp).semantics { contentDescription = "Status lamps" }) {
                listOf(Triple(if (!reading && st.first == c.pos) c.pos else null, "Up to date", 0), Triple(if (reading) c.ink else null, "Reading", 0),
                    Triple(if (senders.isNotEmpty() && !reading) c.acc else null, "Needs a look", blink)).forEach { (col, t, b) ->
                    Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Lamp(col, 14.dp, blink = b)
                        T(t, dt(13f, FontWeight.Medium, 90, print = true), c.ink2, lines = 1)
                    }
                }
            }
            Column(Modifier.fillMaxWidth().well(RoundedCornerShape(16.dp)).padding(top = 8.dp)) {
                ReadStrip(s, ui, lastRead)
                VuMeter(ui.reading, Modifier.padding(top = 8.dp))
            }
            Row(Modifier.fillMaxWidth().padding(top = 12.dp).heightIn(min = 20.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                T(when (ui.reading) {
                    "older" -> "Going back through your inbox"; "check" -> "Checking for new payments"
                    else -> if (s.loading) "Reading every message again" else if (lastRead > 0) "Last read " + (if (Dates.fmtMs(lastRead) == Dates.today()) DayClock.fmt(DayClock.hourOf(lastRead)) else dayMonth(Dates.fmtMs(lastRead))) else "Not read yet"
                }, dt(13f), c.ink2, lines = 1)
                T(plural(paymentCount(s), "payment", "payments") + ", " + plural(banks, "bank", "banks"), dt(13f, FontWeight.SemiBold, tnum = true), c.ink2, lines = 1)
            }
        }
        DeckSec {
            InkPill("Check for new payments", { runCheck(s, ui) }, Modifier.padding(top = 8.dp).testTag("bank-check"), enabled = !reading)
            Tray(Modifier.padding(top = 12.dp)) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    PushKey({ runCheck(s, ui, "older") }, kind = KeyKind.TALL, enabled = !reading) {
                        TallKeyBody("Read older messages", if (s.olderSkippedFrom > 0L) "Goes back through your whole inbox, can take a minute" else "Whole inbox read")
                    }
                    PushKey({ runCheck(s, ui, "again") }, kind = KeyKind.TALL, enabled = !reading) { TallKeyBody("Read everything again", "Your edits stay") }
                }
            }
        }
        DeckSec {
            DeckRow("Banks Zelu doesn't know", if (senders.isEmpty()) "All senders known" else plural(senders.size, "new sender", "new senders") + " to review",
                Modifier.clip(RoundedCornerShape(12.dp)).press(0.985f) { if (senders.isNotEmpty()) ui.sheet = "sender" else ui.say("Every payment sender is known") },
                lead = { Counter("${senders.size}") }) { LineIcon(LineIcons.RIGHT, c.ink2, size = 20.dp) }
            DeckRow("Messages Zelu couldn't read", null,
                Modifier.drawTopLine(c.line).clip(RoundedCornerShape(12.dp)).press(0.985f) { ui.sheet = "unread" },
                lead = { Counter("${unread.size}") }) { LineIcon(LineIcons.RIGHT, c.ink2, size = 20.dp) }
            val removed = s.registry.count { it.value.first == "declined" } + Storage.hiddenAccounts(s.context).size
            if (removed > 0) DeckRow("Accounts you removed", "Zelu asks about them again", Modifier.drawTopLine(c.line), lead = { Counter("$removed") }) {
                TextKey("Bring back", {
                    s.scope.launch {
                        withContext(Dispatchers.IO) { Storage.forgetDeclined(s.context); Storage.hiddenAccounts(s.context).forEach { Storage.setAccountHidden(s.context, it, false) } }
                        s.registry = withContext(Dispatchers.IO) { Storage.accountRegistry(s.context) }
                        s.reload(); ui.refresh(); ui.say("Zelu will ask about them again")
                    }
                }, fill = c.chip)
            }
        }
        DeckSec {
            val pm = ctx.getSystemService(android.content.Context.POWER_SERVICE) as android.os.PowerManager
            var free by remember { mutableStateOf(pm.isIgnoringBatteryOptimizations(ctx.packageName)) }
            LaunchedEffect(tick) { free = pm.isIgnoringBatteryOptimizations(ctx.packageName) }
            DeckRow("Keep Zelu running", if (free) "New messages reach Zelu" else "Battery saver can stop new messages", lead = { Box(Modifier.padding(horizontal = 1.dp)) { Lamp(if (free) c.pos else c.warn) } }) {
                if (!free) TextKey("Allow", { Notifier.openBatterySettings(ctx) }, fill = c.chip)
            }
        }
    }
}

/**
 * The read-history strip: the last six months left of the gap, one bar per slice of days as tall as the payments in it,
 * the older inbox hatched while it is unread, and today on the right with its payments, the read mark and now.
 */
@Composable private fun ReadStrip(s: AppState, ui: DeckUi, lastRead: Long) {
    val c = deck
    val tm = rememberTextMeasurer()
    val today = Dates.today()
    val from = remember(today) { Dates.shiftDays(today, -182) }
    val scan = remember { Animatable(0f) }
    LaunchedEffect(ui.reading) {
        if (ui.reading == "check") { scan.snapTo(0f); scan.animateTo(1f, tween(1200, easing = androidx.compose.animation.core.CubicBezierEasing(.77f, 0f, .175f, 1f))) }
        else scan.snapTo(0f)
    }
    val bars = remember(s.rows, from, today) {
        val n = 32; val counts = IntArray(n)
        val span = 182
        s.rows.forEach { r -> if (r.kind != Kind.IGNORE && r.date >= from && r.date < today) {
            val d = ((Dates.parse(r.date).timeInMillis - Dates.parse(from).timeInMillis) / 86_400_000L).toInt()
            counts[(d * n / span).coerceIn(0, n - 1)]++ } }
        val mx = maxOf(counts.maxOrNull() ?: 0, 1)
        counts.map { if (it == 0) 0f else 6f + 30f * it / mx }
    }
    val olderFrom = s.olderSkippedFrom
    val unreadTo = if (olderFrom > 0L) {
        val d = ((olderFrom - Dates.parse(from).timeInMillis) / 86_400_000L).toFloat()
        (d / 182f * 160f).coerceIn(0f, 160f)
    } else 0f
    val ticks = s.rows.filter { it.date == today && it.kind != Kind.IGNORE && it.ms > 0 }.map { DayClock.hourOf(it.ms) }
    val readH = if (lastRead > 0 && Dates.fmtMs(lastRead) == today) DayClock.hourOf(lastRead) else -1f
    val now = DayClock.now()
    val label = dt(12f, FontWeight.Medium, 88, line = 1f, print = true)
    val bold = dt(12f, FontWeight.SemiBold, 88, line = 1f, print = true)
    Canvas(Modifier.fillMaxWidth().aspectRatio(296f / 92f).semantics {
        contentDescription = (if (unreadTo > 0f) "Messages read for recent months. Older ones are not read yet." else "Every message read.") + if (readH >= 0) " Last read at " + DayClock.fmt(readH) + "." else ""
    }) {
        val k = size.width / 296f
        val m0 = 12f; val m1 = 172f; val t0 = 188f; val t1 = 284f; val b = 60f
        fun X(x: Float) = x * k
        fun Y(y: Float) = y * k
        fun msX(h: Float) = t0 + h / 24f * (t1 - t0)
        fun text(t: String, x: Float, yy: Float, st: androidx.compose.ui.text.TextStyle, col: Color, centre: Boolean) {
            val lay = tm.measure(t, st); drawText(lay, col, Offset(X(x) - (if (centre) lay.size.width / 2f else 0f), Y(yy) - lay.size.height * 0.78f))
        }
        if (unreadTo > 0f) {
            clipRect(X(m0), Y(b - 40f), X(m0 + unreadTo), Y(b)) {
                var x = m0 - 40f
                while (x < m0 + unreadTo) { drawLine(c.ink.copy(alpha = 0.22f), Offset(X(x), Y(b)), Offset(X(x + 40f), Y(b - 40f)), 1.5f * k); x += 6f * 1.4142f }
            }
            if (ui.reading == "older") drawRoundRect(c.ink.copy(alpha = 0.14f), Offset(X(m0), Y(b - 40f)), Size(X(unreadTo), Y(40f)), CornerRadius(6f * k))
            text("Not read yet", m0, b - 46f, label, c.ink2, false)
        }
        bars.forEachIndexed { i, v -> val x = m0 + 2f + i * 5f; if (v > 0f && x >= m0 + unreadTo) drawLine(c.ink, Offset(X(x), Y(b)), Offset(X(x), Y(b - v)), 2f * k, StrokeCap.Round) }
        drawLine(c.line2, Offset(X(m0), Y(b + 0.5f)), Offset(X(m1), Y(b + 0.5f)), 1f * k)
        drawRoundRect(c.deck, Offset(X(t0), Y(b - 40f)), Size(X(t1 - t0), Y(40f)), CornerRadius(6f * k))
        drawRect(c.well.copy(alpha = 0.6f), Offset(X(msX(now)), Y(b - 40f)), Size(X(t1 - msX(now)), Y(40f)))
        ticks.forEach { t -> drawLine(c.ink, Offset(X(msX(t)), Y(b - 6f)), Offset(X(msX(t)), Y(b - 26f)), 2f * k, StrokeCap.Round) }
        if (readH >= 0) glyph(Glyph.READ, Offset(X(msX(readH)), Y(b - 50f)), 12f * k, c.ink)
        if (ui.reading == "check" && readH >= 0) { val x = msX(readH) + (msX(now) - msX(readH)) * scan.value; drawRect(c.ink.copy(alpha = 0.5f), Offset(X(x), Y(b - 40f)), Size(3f * k, Y(40f))) }
        drawLine(c.ink2, Offset(X(msX(now)), Y(b - 44f)), Offset(X(msX(now)), Y(b + 4f)), 2f * k, StrokeCap.Round)
        drawLine(c.line2, Offset(X(t0), Y(b + 0.5f)), Offset(X(t1), Y(b + 0.5f)), 1f * k)
        // a month's name at the start of every other month shown
        var d = from; var i = 0; var lastM = ""
        while (d < today && i < 200) {
            val mm = d.substring(0, 7)
            if (mm != lastM) {
                val x = if (lastM.isEmpty()) m0 else m0 + ((Dates.parse(d).timeInMillis - Dates.parse(from).timeInMillis) / 86_400_000f) / 182f * 160f
                if (mm.substring(5).toInt() % 2 == today.substring(5, 7).toInt() % 2 && x < m1 - 16f) text(MONTH_ABBR[mm.substring(5).toInt() - 1], x, b + 20f, label, c.ink2, false)
                lastM = mm
            }
            d = Dates.shiftDays(d, 7); i++
        }
        text("Today", (t0 + t1) / 2, b + 20f, bold, c.ink, true)
    }
}

/** The reading meter: 22 segments, all lit when idle; running while a read goes on. */
@Composable private fun VuMeter(reading: String?, modifier: Modifier) {
    val c = deck
    var level by remember { mutableFloatStateOf(1f) }
    var peak by remember { mutableStateOf(false) }
    LaunchedEffect(reading) {
        if (reading == null) { if (level < 1f) { level = 1f; peak = true }; return@LaunchedEffect }
        peak = false
        val t0 = System.currentTimeMillis()
        while (true) {
            val t = (System.currentTimeMillis() - t0) / 1000f
            level = if (reading == "older") (t / 30f).coerceAtMost(0.95f) else 0.35f + 0.6f * Math.abs(kotlin.math.sin(t * 3f)) * (0.7f + 0.3f * Math.random().toFloat())
            delay(70)
        }
    }
    Row(modifier.fillMaxWidth().drawTopLine(c.line).height(40.dp).padding(start = 12.dp, end = 12.dp, top = 8.dp, bottom = 12.dp), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        val n = Math.round(level * 22)
        for (i in 0 until 22) Box(Modifier.weight(1f).fillMaxHeight().clip(RoundedCornerShape(3.dp)).background(if (i < n) (if (peak && i == 21) c.pos else c.ink) else c.line))
    }
}

// ---- the sender and unread sheets ----

internal fun senderTitle(s: AppState): String = BankLook.senders?.firstOrNull()?.let { "New sender: " + it.address } ?: "New sender"

@Composable internal fun SenderSheet(s: AppState, ui: DeckUi) {
    val c = deck
    val u = BankLook.senders?.firstOrNull()
    if (u == null) { T("Every payment sender is known.", dt(14f, line = 1.45f), c.ink2); return }
    val sample = u.samples.firstOrNull()?.let { Redact.message(it).take(90) }
    T("Sent " + plural(u.count, "message", "messages") + " with amounts" + (if (sample != null) ", like \u201C$sample\u201D" else "") + ". What is it?", dt(14f, line = 1.45f), c.ink2)
    Tray {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf("bank" to "Bank", "wallet" to "Wallet", "other" to "Other").forEach { (ty, lab) ->
                PushKey({
                    s.scope.launch {
                        withContext(Dispatchers.IO) { Storage.trustSender(s.context, u.address, ty) }
                        BankLook.senders = BankLook.senders?.filter { it.address != u.address }
                        if (BankLook.senders.isNullOrEmpty()) ui.sheet = null
                        ui.say(u.address + " saved as " + (if (ty == "other") "something else" else "a $ty"))
                        runCheck(s, ui)
                    }
                }, Modifier.weight(1f)) { KeyText(lab) }
            }
        }
    }
}

@Composable internal fun UnreadSheet(s: AppState, ui: DeckUi) {
    val c = deck
    val list = BankLook.unread
    T("They mention money, but Zelu couldn't find an amount and an account.", dt(14f, line = 1.45f), c.ink2)
    Column(Modifier.fillMaxWidth().well(RoundedCornerShape(16.dp)).padding(horizontal = 16.dp, vertical = 4.dp)) {
        when {
            list == null -> T("Looking through your messages", dt(14f, line = 1.45f), c.ink2, Modifier.padding(vertical = 12.dp))
            list.isEmpty() -> T("All checked.", dt(14f, line = 1.45f), c.ink2, Modifier.padding(vertical = 12.dp))
            else -> list.take(20).forEachIndexed { i, m ->
                Column(Modifier.fillMaxWidth().then(if (i > 0) Modifier.drawTopLine(c.line) else Modifier).padding(vertical = 8.dp)) {
                    T(m.address + ", " + dayMonth(Dates.fmtMs(m.date)) + ", " + DayClock.fmt(DayClock.hourOf(m.date)), dt(13f), c.ink2)
                    T(Redact.message(m.body).take(160), dt(14f, FontWeight.Medium), modifier = Modifier.padding(top = 2.dp))
                    Row(Modifier.padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        PushKey({ ui.sheet = null; s.addFor = m }, kind = KeyKind.MINI) { T("Add as payment", dt(13f, FontWeight.SemiBold), lines = 1) }
                        TextKey("Not a payment", {
                            s.scope.launch(Dispatchers.IO) { Storage.markSmsHandled(s.context, Ingest.smsKey(m)) }
                            BankLook.unread = BankLook.unread?.filter { it !== m }
                            s.noteMissed(BankLook.unread?.size ?: 0)
                            ui.say("Skipped")
                            if (BankLook.unread.isNullOrEmpty()) s.scope.launch { delay(500); ui.sheet = null }
                        }, minH = 32.dp, padH = 8.dp)
                    }
                }
            }
        }
    }
}
