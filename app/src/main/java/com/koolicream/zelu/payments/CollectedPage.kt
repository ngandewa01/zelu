package com.koolicream.zelu

import android.content.Intent
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay

// The collected view of a payment split with people (approved split mock, phone 4): how much has come back, who has paid and who
// is pending, a Remind that opens the share sheet (Zelu sends nothing itself), and your own share. A press on someone still
// pending records what they paid back; it goes into the People page like any other repayment.

@Composable internal fun CollectedPage(s: AppState, whole: PayItem, name: String, onEdit: () -> Unit, onRemove: () -> Unit, onGone: () -> Unit) {
    val c = Look.colors; val ctx = LocalContext.current; val today = Dates.today(); val still = noMotion()
    val book = remember(s.rows, s.repaid, s.repayLog, s.groups, s.groupOf) { peopleBook(s.rows, s.repaid, s.repayLog, s.groups, s.groupOf, today) }
    val got = remember(book, s.rows, whole.baseId) { collectedOf(book, s.rows, whole.baseId) }
    var menu by remember { mutableStateOf(false) }; var settle by remember { mutableStateOf<SplitOwed?>(null) }
    // Reminders shared on this visit, and the toast at the top that says so (with Undo, which only takes the mark away).
    val sent = remember { mutableStateListOf<String>() }; var toast by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(toast) { if (toast != null) { delay(4000); toast = null } }
    val now = remember { System.currentTimeMillis() }
    val since = whole.row.ms.takeIf { it > 0 } ?: 0L; val sinceDay = dayMonth(whole.date)

    SpLayer("collected-page", onGone) { shut ->
        BackHandler { if (menu) menu = false else shut { } }
        // Just after a save the split may not be read back yet: wait for it, and close only when it really is gone.
        if (got == null) { LaunchedEffect(Unit) { delay(2000); shut { } }; return@SpLayer }
        val clock = remember { Animatable(if (still) 1f else 0f) }
        LaunchedEffect(got.back, got.total) { delay(if (still) 0 else 300); clock.animateTo(1f, tween(if (still) 0 else 600, easing = Look.easeOut)) }
        val part = if (got.total > 0) (got.back / got.total).toFloat().coerceIn(0f, 1f) else 0f
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).statusBarsPadding().padding(top = 56.dp).navigationBarsPadding().padding(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 48.dp)) {
            SpCard(Modifier.padding(bottom = 12.dp).testTag("collected-card")) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Bottom) {
                    Text("Collected", color = c.ink2, style = Look.text(13f), modifier = Modifier.weight(1f))
                    Text(if (got.waiting.isEmpty()) "All paid" else "${got.paidCount} of ${got.owed.size} paid", color = if (got.paidCount > 0) c.moneyIn else c.ink2,
                        style = Look.text(13f, FontWeight.SemiBold), modifier = Modifier.testTag("collected-count"))
                }
                val hidden = Privacy.hideBalance
                Text(buildAnnotatedString {
                    append(if (hidden) HOME_MASK else money(got.back))
                    withStyle(SpanStyle(fontSize = 15.sp, fontWeight = FontWeight.Medium, color = c.ink2, letterSpacing = 0.sp)) { append("  of " + (if (hidden) HOME_MASK else money(got.total))) }
                }, color = c.figure, style = Look.text(44f, FontWeight.Bold, Look.fonts.figure, line = 1.15.em, spacing = (-0.01f).em), maxLines = 1, modifier = Modifier.padding(top = 8.dp).testTag("collected-figure"))
                Box(Modifier.padding(vertical = 12.dp).fillMaxWidth().height(10.dp).clip(RoundedCornerShape(5.dp)).background(c.chip)) {
                    Box(Modifier.fillMaxHeight().fillMaxWidth(part * clock.value).clip(RoundedCornerShape(5.dp)).background(c.accent))
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.width((44 + 36 * (got.owed.size - 1).coerceAtLeast(0)).dp + 4.dp)) {
                        got.owed.forEachIndexed { n, o -> SpFace(o.name, n + 1, Modifier.offset(x = (36 * n).dp)) { Badge(o.paid) } }
                    }
                    waitingWords(got.waiting.map { niceName(it.name) })?.let { Text(it, color = c.ink2, style = Look.text(13f), maxLines = 1, modifier = Modifier.padding(start = 12.dp).testTag("collected-waiting")) }
                }
            }
            SpCard(Modifier.padding(bottom = 12.dp).testTag("collected-rows"), pad = 16.dp) {
                got.owed.forEachIndexed { n, o -> key(o.key) {
                    val who = niceName(o.name); val done = o.paid
                    SpRow(n == 0, { SpFace(o.name, n + 1) }, who, owedLine(o, now, since, sinceDay, today) { pMoney(it) }, if (done) c.moneyIn else c.ask, subBold = true,
                        modifier = if (done) Modifier else Modifier.pressable(0.985f, label = "$who paid you back") { settle = o }.testTag("collected-row-$n")) {
                        if (done) Text(pMoney(o.share), color = c.ink, style = Look.text(15f, FontWeight.SemiBold, even = true), maxLines = 1, softWrap = false)
                        else { val shared = o.key in sent
                            Box(Modifier.heightIn(min = 40.dp).clip(RoundedCornerShape(20.dp)).background(if (shared) c.chip else c.ink)
                                .pressable(0.96f, enabled = !shared, label = "Remind $who") {
                                    val text = splitRemindText(niceName(o.name), name, payDayName(whole.date, today).lowercase().let { if (it == "today" || it == "yesterday") it else dayMonth(whole.date) }, money(o.left))
                                    try { ctx.startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, text), null).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
                                    catch (e: Exception) { CrashLog.warn("Split.remind", e) }
                                    sent += o.key; toast = o.key
                                }.padding(horizontal = 16.dp).testTag("collected-remind-$n"), contentAlignment = Alignment.Center) {
                                Text(if (shared) "Shared" else "Remind", color = if (shared) c.ink2 else c.page, style = Look.text(14f, FontWeight.SemiBold), maxLines = 1)
                            }
                        }
                    }
                } }
            }
            SpCard(Modifier.padding(bottom = 12.dp).testTag("collected-yours"), pad = 16.dp) {
                SpRow(true, { SpFace("You", 0) }, "Your share", "Covered") {
                    Text(pMoney(got.yours), color = c.ink, style = Look.text(15f, FontWeight.SemiBold, even = true), maxLines = 1, softWrap = false)
                }
            }
        }
        SpTop(name, close = true, onBack = { shut { } }, onMore = { menu = true })
        // The toast comes down from the top, as the mock has it, under the clock.
        AnimatedVisibility(toast != null, Modifier.align(Alignment.TopCenter).statusBarsPadding().padding(top = 8.dp, start = 16.dp, end = 16.dp),
            enter = slideInVertically(tween(350, easing = Look.easeDrawer)) { -it * 2 }, exit = slideOutVertically(tween(250)) { -it * 2 }) {
            val key = toast ?: sent.lastOrNull() ?: ""
            val who = got.owed.firstOrNull { it.key == key }?.name?.let { niceName(it) } ?: ""
            Row(Modifier.fillMaxWidth().raised(RoundedCornerShape(16.dp), c.high, c.toast).padding(start = 16.dp, end = 4.dp).heightIn(min = 52.dp).semantics { liveRegion = LiveRegionMode.Polite }.testTag("collected-toast"),
                verticalAlignment = Alignment.CenterVertically) {
                Text("Reminder shared with $who", color = c.onToast, style = Look.text(14f, FontWeight.SemiBold), maxLines = 2, modifier = Modifier.weight(1f))
                Box(Modifier.heightIn(min = 48.dp).pressable { sent.remove(key); toast = null }.padding(horizontal = 16.dp), contentAlignment = Alignment.Center) {
                    Text("Undo", color = c.undo, style = Look.text(14f, FontWeight.Bold)) }
            }
        }
        if (menu) PMenu(listOf("Edit split" to { shut { onEdit() } }, "Remove split" to { shut { onRemove() } })) { menu = false }
    }
    settle?.let { o -> val person = book.person(o.key)
        if (person == null) settle = null
        else SettleSheet(SettleAsk(niceName(o.name) + " paid you", o.left, "Their share is then paid") { v, note -> s.settlePerson(person, v, true, note, split = whole.baseId) }) { settle = null }
    }
}

/** The small mark on a face: a tick on green once paid, a clock on amber while pending. */
@Composable private fun BoxScope.Badge(paid: Boolean) {
    val c = Look.colors
    Box(Modifier.align(Alignment.BottomEnd).offset(x = 4.dp, y = 4.dp).size(18.dp).border(2.dp, c.card, CircleShape).padding(2.dp).background(if (paid) c.moneyIn else c.accent, CircleShape)) {
        Canvas(Modifier.fillMaxSize().padding(2.dp)) {
            val w = size.width; val ink = if (paid) Color.White else c.onAccent
            if (paid) drawPath(Path().apply { moveTo(w * 0.2f, w * 0.52f); lineTo(w * 0.42f, w * 0.72f); lineTo(w * 0.8f, w * 0.3f) }, ink, style = Stroke(w * 0.16f, cap = StrokeCap.Round, join = StrokeJoin.Round))
            else { drawCircle(ink, w * 0.36f, style = Stroke(w * 0.12f)); drawLine(ink, center, Offset(center.x, w * 0.28f), w * 0.12f, StrokeCap.Round); drawLine(ink, center, Offset(w * 0.66f, w * 0.62f), w * 0.12f, StrokeCap.Round) }
        }
    }
}
