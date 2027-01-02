package com.koolicream.zelu

// 2. Alerts: the big day dial. Each timed alert (bill reminder, daily and weekly summary) has a handle on it; drag one
// round the dial to move its time, in 15-minute steps. Under the dial, a lever for each of the five alerts, and the
// amber Next lamp on the one that comes next.

import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import kotlin.math.hypot

private val TIMED = listOf("bill", "daily", "weekly")
private fun glyphOf(k: String) = when (k) { "pay" -> Glyph.TICK; "bill" -> Glyph.DOT; "daily" -> Glyph.RING; "weekly" -> Glyph.RINGDOT; else -> Glyph.DIAMOND }
private fun nameOf(k: String) = when (k) { "pay" -> "Every payment"; "bill" -> "Bill reminders"; "daily" -> "Daily summary"; "weekly" -> "Weekly summary"; else -> "Monthly recap" }

@Composable internal fun ColumnScope.AlertsPage(s: AppState, ui: DeckUi) {
    val c = deck
    val ctx = s.context
    val a = remember(ui.tick) { AlertsNow.read(ctx) }
    // Hours being dragged, shown at once and saved when the finger lifts.
    var live by remember(ui.tick) { mutableStateOf(mapOf("bill" to a.billH, "daily" to a.dailyH, "weekly" to a.weeklyH)) }
    var dragging by remember { mutableStateOf<String?>(null) }
    val onOf = mapOf("bill" to a.bill, "daily" to a.daily, "weekly" to a.weekly)
    val notifOff = s.notifBlocked
    val now by produceState(DayClock.now()) { while (true) { delay(30_000); value = DayClock.now() } }
    val today = Dates.today()
    val sun = remember(today) { DayClock.sun(today) }
    val dayNo = java.util.Calendar.getInstance(Dates.IST).get(java.util.Calendar.DAY_OF_WEEK)
    val next = nextAlert(AlertsNow(a.pay, a.bill, live.getValue("bill"), a.lead, a.daily, live.getValue("daily"), a.weekly, live.getValue("weekly"), a.weeklyDay, a.recap), now, dayNo)
    fun commit(k: String, h: Float) {
        val m = Math.round(h * 60f) % (24 * 60)
        when (k) { "bill" -> NotifyPrefs.setDuesAt(ctx, m); "daily" -> NotifyPrefs.setDailyAt(ctx, m); "weekly" -> NotifyPrefs.setWeeklyAt(ctx, m) }
        ui.refresh()
    }
    val sel = ui.selAlert.takeIf { it in TIMED } ?: "daily"

    DeckBody {
        DeckSec(first = true, top = 16.dp) {
            Box(Modifier.fillMaxWidth().well(RoundedCornerShape(16.dp)).padding(12.dp), contentAlignment = Alignment.TopCenter) {
                val handles = TIMED.map { k -> ClockHandle(k, live.getValue(k), glyphOf(k), onOf.getValue(k), k == sel, dragging == k) }
                Box(Modifier.size(272.dp)
                    .pointerInput(notifOff, onOf) {
                        val u = density
                        fun hit(o: Offset): String? = TIMED.filter { onOf.getValue(it) }.minByOrNull { k -> val p = DayClock.at(136f * u, 136f * u, 94f * u, live.getValue(k)); hypot(p.x - o.x, p.y - o.y) }
                            ?.takeIf { k -> val p = DayClock.at(136f * u, 136f * u, 94f * u, live.getValue(k)); hypot(p.x - o.x, p.y - o.y) < 26f * u }
                        detectTapGestures { o -> hit(o)?.let { ui.selAlert = it } }
                    }
                    .pointerInput(notifOff, onOf) {
                        if (notifOff) return@pointerInput
                        val u = density
                        fun hit(o: Offset): String? = TIMED.filter { onOf.getValue(it) }.minByOrNull { k -> val p = DayClock.at(136f * u, 136f * u, 94f * u, live.getValue(k)); hypot(p.x - o.x, p.y - o.y) }
                            ?.takeIf { k -> val p = DayClock.at(136f * u, 136f * u, 94f * u, live.getValue(k)); hypot(p.x - o.x, p.y - o.y) < 30f * u }
                        detectDragGestures(onDragStart = { o -> hit(o)?.let { dragging = it; ui.selAlert = it } },
                            onDragEnd = { dragging?.let { commit(it, live.getValue(it)) }; dragging = null },
                            onDragCancel = { dragging?.let { commit(it, live.getValue(it)) }; dragging = null }) { ch, _ ->
                            val k = dragging ?: return@detectDragGestures
                            val h = DayClock.hourAt(136f * u, 136f * u, ch.position.x, ch.position.y)
                            if (h != live[k]) live = live + (k to h)
                        }
                    }.testTag("alert-dial")) {
                    ClockDrawing(272.dp, 272.dp, 136f, 136f, 94f, 14f, sun.first, sun.second, DayClock.angle(now), true, emptyList(), 1f, emptyList(), handles, dim = notifOff)
                    // each handle, for TalkBack: a slider of its time
                    TIMED.forEach { k ->
                        val p = DayClock.at(136f, 136f, 94f, live.getValue(k))
                        if (onOf.getValue(k)) Box(Modifier.offset((p.x - 22f).dp, (p.y - 22f).dp).size(44.dp).semantics {
                            contentDescription = nameOf(k) + " time"; stateDescription = DayClock.fmt(live.getValue(k))
                            progressBarRangeInfo = ProgressBarRangeInfo(live.getValue(k), 0f..23.75f, 94)
                            setProgress { t -> val h = (Math.round(t * 4f) / 4f).coerceIn(0f, 23.75f); live = live + (k to h); commit(k, h); true }
                        })
                    }
                    val sa = live.getValue(sel)
                    Column(Modifier.align(Alignment.Center).width(176.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                        T(nameOf(sel).let { if (sel == "bill") "Bill reminder" else it }, dt(13f, FontWeight.SemiBold, 90, line = 18f / 13f, print = true), c.ink2, lines = 1, align = TextAlign.Center)
                        T(if (onOf.getValue(sel)) DayClock.fmt(sa) else "Off", dt(36f, FontWeight.SemiBold, 100, line = 44f / 36f, spacing = -0.02f, tnum = true), lines = 1, align = TextAlign.Center)
                        T(if (!onOf.getValue(sel)) "Switch it on to change" else if (notifOff) "Off on phone" else "Drag to change", dt(13f, line = 18f / 13f), c.ink2, lines = 1, align = TextAlign.Center)
                    }
                }
            }
        }
        DeckSec(top = 0.dp, bottom = 0.dp) {
            listOf("pay", "bill", "daily", "weekly", "monthly").forEachIndexed { i, k ->
                val on = when (k) { "pay" -> a.pay; "bill" -> a.bill; "daily" -> a.daily; "weekly" -> a.weekly; else -> a.recap }
                Row(Modifier.fillMaxWidth().then(if (i > 0) Modifier.drawTopLine(c.line) else Modifier).heightIn(min = 80.dp).padding(vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Lever(on, nameOf(k), null, row = true, onChange = { setAlert(s, ui, k, it) }, modifier = Modifier.testTag("alert-$k"))
                    Column(Modifier.weight(1f)) {
                        val nameRow = @Composable {
                            Row(Modifier.heightIn(min = 28.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                GlyphMark(glyphOf(k), if (on) c.ink else c.ink2, 14.dp)
                                T(nameOf(k), dt(16f, FontWeight.SemiBold, line = 1.25f), if (on) c.ink else c.ink2, lines = 1)
                            }
                        }
                        if (k in TIMED) Box(Modifier.clip(RoundedCornerShape(8.dp)).press(0.97f, label = nameOf(k) + ", show on the dial") { ui.selAlert = k }) { nameRow() } else nameRow()
                        Row(Modifier.padding(top = 2.dp).heightIn(min = 32.dp), verticalAlignment = Alignment.CenterVertically) {
                            when (k) {
                                "pay" -> T("As it happens", dt(13f), c.ink2)
                                "bill" -> {
                                    PushKey({ NotifyPrefs.setLeadIndex(ctx, (a.lead + 1) % NotifyPrefs.LEAD_PRESETS.size); ui.selAlert = "bill"; ui.refresh() }, Modifier.padding(end = 4.dp), KeyKind.MINI,
                                        label = "How early, ${leadShort(a.lead)}. Change") { T(leadShort(a.lead), dt(13f, FontWeight.SemiBold), lines = 1) }
                                    T("around " + DayClock.fmt(live.getValue("bill")), dt(13f), c.ink2, lines = 1)
                                }
                                "daily" -> T("What you spent today, " + DayClock.fmt(live.getValue("daily")), dt(13f), c.ink2, lines = 1)
                                "weekly" -> {
                                    PushKey({ NotifyPrefs.setWeeklyDay(ctx, a.weeklyDay % 7 + 1); ui.selAlert = "weekly"; ui.refresh() }, Modifier.padding(end = 4.dp), KeyKind.MINI,
                                        label = "Day, ${DECK_DAYS[a.weeklyDay - 1]}. Change") { T(DECK_DAYS[a.weeklyDay - 1], dt(13f, FontWeight.SemiBold), lines = 1) }
                                    T(DayClock.fmt(live.getValue("weekly")), dt(13f), c.ink2, lines = 1)
                                }
                                else -> T("First days of a new month", dt(13f), c.ink2)
                            }
                        }
                        if (next != null && next.key == k && !notifOff) Row(Modifier.padding(top = 2.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Lamp(c.acc, 8.dp, 2.dp)
                            T(if (next.tomorrow) "Next, tomorrow" else "Next", dt(12f, FontWeight.SemiBold), c.am, lines = 1)
                        }
                    }
                }
            }
        }
    }
    Row(Modifier.fillMaxWidth().padding(start = 4.dp, end = 4.dp, top = 24.dp).heightIn(min = 44.dp), verticalAlignment = Alignment.CenterVertically) {
        Lamp(if (notifOff) c.warn else c.pos)
        Spacer(Modifier.width(9.dp))
        T(if (notifOff) "Phone notifications are off" else "Phone notifications are on", dt(13f, FontWeight.Medium), c.ink2, Modifier.weight(1f))
        if (notifOff) PushKey({ s.fixNotif() }, wide = false) { KeyText("Turn on") }
    }
}
