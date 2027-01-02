@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)

package com.koolicream.zelu

// Voice entry (say it, check it, save), and the Payees page that the people button on Payments opens. Adding by hand is
// home/AddSheet.kt.

import android.content.Intent
import android.speech.RecognizerIntent
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private val AddGreen = Color(0xFF1E7A46)
private val Mic by lazy { PhIcon(phVec("MiT", "M168,64v64a40,40,0,0,1-40,40h0a40,40,0,0,1-40-40V64a40,40,0,0,1,40-40h0A40,40,0,0,1,168,64Z"),
    phVec("MiL", "M128,176a48.05,48.05,0,0,0,48-48V64a48,48,0,0,0-96,0v64A48.05,48.05,0,0,0,128,176ZM96,64a32,32,0,0,1,64,0v64a32,32,0,0,1-64,0Zm40,143.6V232a8,8,0,0,1-16,0V207.6A80.11,80.11,0,0,1,48,128a8,8,0,0,1,16,0,64,64,0,0,0,128,0,8,8,0,0,1,16,0A80.11,80.11,0,0,1,136,207.6Z")) }

/** The chosen day at the time of day it is now, so the row sorts and shows a time like any other. */
private fun msOn(day: String): Long = Dates.parse(day).apply {
    val now = java.util.GregorianCalendar(Dates.IST)
    set(java.util.Calendar.HOUR_OF_DAY, now.get(java.util.Calendar.HOUR_OF_DAY))
    set(java.util.Calendar.MINUTE, now.get(java.util.Calendar.MINUTE))
}.timeInMillis

/** Keeps one payment typed or said by hand, like a payment added from a missed message. */
private suspend fun keepManual(s: AppState, day: String, amount: Double, dir: Dir, kind: Kind, cat: String, name: String?, account: String, note: String) =
    withContext(Dispatchers.IO) {
        val id = "cash-" + java.util.UUID.randomUUID().toString().take(12)
        Storage.addManualTxn(s.context, Row(id, day, paiseOf(amount), dir, name, null, note.ifBlank { s.context.getString(R.string.added_by_you_note) },
            "manual", account, kind, cat, msOn(day)), null)
    }

private fun dayLabel(d: String): String = when (d) { Dates.today() -> "Today"; Dates.shiftDays(Dates.today(), -1) -> "Yesterday"; else -> prettyDate(d) }

/**
 * Voice entry, opened by holding +. "What did you spend?", examples to try, a mic button (the phone's own voice typing
 * listens), or type it. Then the entries to check, each with a bin, "Say more" and "Save all ₹130".
 */
@Composable internal fun VoicePage(s: AppState) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var heard by remember { mutableStateOf("") }
    var items by remember { mutableStateOf<List<VoiceEntry>>(emptyList()) }
    var review by remember { mutableStateOf(false) }
    var typed by remember { mutableStateOf("") }
    var noVoice by remember { mutableStateOf(false) }
    val cash = androidx.compose.ui.res.stringResource(R.string.cash_label)
    fun take(text: String) {
        if (text.isBlank()) return
        heard = text.trim(); items = items + VoiceParse.parse(text, Dates.today()); review = true
    }
    val voice = remember { VoiceListen(ctx.applicationContext) { take(it) } }
    androidx.compose.runtime.DisposableEffect(Unit) { onDispose { voice.close() } }
    noVoice = remember { !voice.available }
    val askMic = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { ok -> if (ok) voice.start() }
    fun speak() {
        if (voice.listening) { voice.stop(); return }
        if (androidx.core.content.ContextCompat.checkSelfPermission(ctx, android.Manifest.permission.RECORD_AUDIO) == android.content.pm.PackageManager.PERMISSION_GRANTED) voice.start()
        else askMic.launch(android.Manifest.permission.RECORD_AUDIO)
    }
    fun close() { voice.close(); s.voiceOpen = false }
    Dialog({ close() }, DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
        PageWindow()
        Column(Modifier.fillMaxSize().background(ZColor.Paper).statusBarsPadding().navigationBarsPadding().imePadding().padding(horizontal = 16.dp)) {
            Row(Modifier.fillMaxWidth().height(64.dp), verticalAlignment = Alignment.CenterVertically) {
                RvCircle(DIc.X, "Close") { close() }
                Text("Say it", color = ZColor.Ink, fontSize = 17.sp, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center, modifier = Modifier.weight(1f))
                Spacer(Modifier.width(48.dp))
            }
            if (review) {
                Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
                    Text(if (items.size == 1) "1 entry" else "${items.size} entries", color = ZColor.Ink, fontSize = 28.sp, fontWeight = FontWeight.Bold)
                    Text("\u201C$heard\u201D", color = ZColor.Muted, fontSize = 15.sp, modifier = Modifier.padding(top = 4.dp, bottom = 16.dp))
                    if (items.isEmpty()) Text("Nothing to save. Say an amount, like \u201Cchai 30\u201D.", color = ZColor.Muted, fontSize = 15.sp)
                    items.forEachIndexed { i, x ->
                        val tint = if (x.income) AddGreen else if (x.category == "Unknown") Color(0xFFC8A04E) else catColor(x.category)
                        Row(Modifier.fillMaxWidth().padding(bottom = 8.dp).clip(RoundedCornerShape(16.dp)).background(ZColor.Card).padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically) {
                            PhTile(if (x.category == "Unknown") PhMore.Question else PhMore.forCategory(x.category) ?: PhMore.Receipt, tint, PhMove.POP, play = i,
                                tileSize = 44.dp, iconSize = 22.dp, corner = 12.dp)
                            Spacer(Modifier.width(12.dp))
                            Column(Modifier.weight(1f)) {
                                Text(x.name, color = ZColor.Ink, fontSize = 16.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(listOf(if (x.category == "Unknown") "To sort" else catName(x.category), if (x.cash) "Cash" else cash, dayLabel(x.date)).distinct().joinToString(" · "),
                                    color = ZColor.Muted, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                            FitText((if (x.income) "+" else "") + money(x.amount), if (x.income) AddGreen else ZColor.Ink, 16.sp, fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.widthIn(max = 110.dp))
                            RvCircle(DIc.Trash, "Remove ${x.name}") { items = items.filterIndexed { k, _ -> k != i } }
                        }
                    }
                }
                Row(Modifier.fillMaxWidth().padding(vertical = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Row(Modifier.heightIn(min = 52.dp).clip(RoundedCornerShape(26.dp)).background(ZColor.Card).clickable(role = Role.Button) { review = false }.padding(horizontal = 16.dp),
                        verticalAlignment = Alignment.CenterVertically) {
                        DuoIcon(Mic, 18.dp, ZColor.Ink); Spacer(Modifier.width(6.dp)); Text("Say more", color = ZColor.Ink, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                    }
                    val total = items.sumOf { it.amount }
                    PrimaryButton(if (items.isEmpty()) "Save" else "Save " + (if (items.size > 1) "all " else "") + money(total), items.isNotEmpty(), Modifier.weight(1f)) {
                        val list = items
                        scope.launch {
                            // Cash when said; otherwise kept as cash too, the one account Zelu can't see messages for.
                            list.forEach { x ->
                                if (x.income) keepManual(s, x.date, x.amount, Dir.CREDIT, Kind.INCOME, x.category, x.name, cash, "Said: " + heard)
                                else keepManual(s, x.date, x.amount, Dir.DEBIT, Kind.EXPENSE, x.category, x.name, cash, "Said: " + heard)
                            }
                            s.reload()
                            Toast.makeText(ctx, if (list.size == 1) "Saved 1 payment" else "Saved ${list.size} payments", Toast.LENGTH_SHORT).show()
                            close()
                        }
                    }
                }
            } else {
                Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
                    Text("What did you spend?", color = ZColor.Ink, fontSize = 28.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 16.dp))
                    Text("Say one or more payments. You check them before saving.", color = ZColor.Muted, fontSize = 15.sp, modifier = Modifier.padding(top = 8.dp))
                    Text("Try saying", color = ZColor.Muted, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(top = 24.dp, bottom = 8.dp))
                    listOf("Kal auto 120 cash", "Chai 30, samosa 40, auto 60", "Got salary 52000").forEach { ex ->
                        Text(ex, color = ZColor.Ink, fontSize = 15.sp, modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp).clip(RoundedCornerShape(14.dp))
                            .background(ZColor.Card).clickable(role = Role.Button) { take(ex) }.padding(16.dp))
                    }
                    if (noVoice) Text("This phone has no voice service. Type it below instead.", color = ZColor.Muted, fontSize = 14.sp, modifier = Modifier.padding(top = 8.dp))
                }
                if (!noVoice) Column(Modifier.fillMaxWidth().padding(vertical = 16.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    // Zelu's own listening: a ring that grows with your voice, and the words as they are heard.
                    val ring by androidx.compose.animation.core.animateFloatAsState(if (voice.listening) 1f + voice.level * 0.35f else 1f, androidx.compose.animation.core.tween(120), label = "ring")
                    Box(Modifier.size(112.dp), contentAlignment = Alignment.Center) {
                        if (voice.listening) Box(Modifier.size(80.dp).graphicsLayer { scaleX = ring; scaleY = ring }.clip(CircleShape).background(Look.colors.accent.copy(alpha = 0.35f)))
                        Box(Modifier.size(80.dp).clip(CircleShape).background(if (voice.listening) Look.colors.accent else ZColor.Ink).clickable(role = Role.Button) { speak() }
                            .semantics { contentDescription = if (voice.listening) "Stop listening" else "Start speaking" }, contentAlignment = Alignment.Center) {
                            DuoIcon(Mic, 32.dp, if (voice.listening) Look.colors.onAccent else ZColor.Paper) }
                    }
                    val line = when { voice.listening && voice.words.isNotBlank() -> "\u201C" + voice.words + "\u201D"; voice.listening -> "Listening\u2026 tap to stop"; voice.trouble != null -> voice.trouble!!; else -> "Tap to speak" }
                    Text(line, color = if (voice.trouble != null && !voice.listening) ZColor.Ink else ZColor.Muted, fontSize = 14.sp, textAlign = TextAlign.Center, modifier = Modifier.padding(top = 4.dp, start = 16.dp, end = 16.dp))
                }
                Row(Modifier.fillMaxWidth().padding(bottom = 16.dp).heightIn(min = 52.dp).clip(RoundedCornerShape(26.dp)).background(ZColor.Card).padding(start = 16.dp, end = 4.dp),
                    verticalAlignment = Alignment.CenterVertically) {
                    BasicTextField(typed, { typed = it.take(200) }, singleLine = true, textStyle = TextStyle(color = ZColor.Ink, fontSize = 15.sp), cursorBrush = SolidColor(ZColor.Ink),
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send), keyboardActions = androidx.compose.foundation.text.KeyboardActions(onSend = { take(typed); typed = "" }),
                        modifier = Modifier.weight(1f), decorationBox = { inner -> if (typed.isEmpty()) Text("Or type it, like chai 30", color = ZColor.Muted, fontSize = 15.sp); inner() })
                    Box(Modifier.size(44.dp).clip(CircleShape).background(if (typed.isBlank()) Color.Transparent else ZColor.Ink).clickable(enabled = typed.isNotBlank(), role = Role.Button) { take(typed); typed = "" }
                        .semantics { contentDescription = "Add" }, contentAlignment = Alignment.Center) {
                        Text("→", color = if (typed.isBlank()) ZColor.Muted else ZColor.Paper, fontSize = 18.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}

/** Who you paid, opened by the people button on Payments. Uses the period picked there. */
@Composable internal fun PayeesPage(s: AppState, v: Filtered) {
    val fixedSet = remember(s.rows, s.fixed) { Analytics.fixedSet(s.rows, Dates.todayMonth(), s.fixed) }
    fun close() { s.payeesOpen = false }
    Dialog({ close() }, DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
        PageWindow()
        Column(Modifier.fillMaxSize().background(ZColor.Paper).statusBarsPadding().navigationBarsPadding().padding(horizontal = 16.dp)) {
            var tab by remember { mutableIntStateOf(0) }   // 0 who you paid, 1 money lent and borrowed
            Row(Modifier.fillMaxWidth().height(56.dp), verticalAlignment = Alignment.CenterVertically) {
                RoundButton(LineIcons.LEFT, "Back") { close() }
            }
            // Money you lent or borrowed has its page again: what each person owes you, and what you owe.
            Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(ZColor.Card).padding(4.dp)) {
                listOf("Who you paid", "Lent and borrowed").forEachIndexed { i, k ->
                    Box(Modifier.weight(1f).heightIn(min = 44.dp).clip(RoundedCornerShape(10.dp)).background(if (tab == i) ZColor.Ink else Color.Transparent)
                        .clickable(role = Role.Tab) { tab = i }.padding(horizontal = 6.dp), contentAlignment = Alignment.Center) {
                        FitText(k, if (tab == i) ZColor.Paper else ZColor.Muted, 14.sp, fontWeight = FontWeight.SemiBold, minScale = 0.6f)
                    }
                }
            }
            Spacer(Modifier.height(12.dp))
            Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(bottom = 24.dp)) {
                if (tab == 0) PayeesView(v.list, onDrill = { t, r -> s.drill = t to r }, fixedSet = fixedSet, allRows = s.rows,
                    onOpenPayee = { close(); s.open(Page.Payee(it)) }, onMerge = { a, b -> s.renamePayee(a, b) })
                else {
                    fun rowsOf(name: String, kind: Kind) = s.rows.filter { it.kind == kind && (it.counterparty ?: "Someone").trim().equals(name.trim(), ignoreCase = true) }
                    PeopleTab(s.rows, s.repaid, s.groups, s.groupOf,
                        onOpenLend = { n -> s.drill = niceName(n) to rowsOf(n, Kind.LENT) },
                        onOpenBorrow = { n -> s.drill = niceName(n) to rowsOf(n, Kind.BORROWED) },
                        onDrill = { t, r -> s.drill = t to r })
                }
            }
        }
    }
}
