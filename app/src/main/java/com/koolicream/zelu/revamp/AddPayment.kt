@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)

package com.koolicream.zelu

// The design's Add page (Spent, Received, Transfer; a big amount and a keypad that also adds up; account and date as two
// small buttons; a note; coloured category tiles), Voice entry (say it, check it, save), and the Payees page that the
// people button on Payments opens.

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

/** Every account and card Zelu knows, cash first. */
private fun accountsOf(s: AppState, cash: String): List<String> =
    listOf(cash) + (s.rows.map { it.account } + s.balances.keys).filter { it.isNotBlank() && it != cash }.distinct().sorted()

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

/** The most used categories of the last three months, for the four quick tiles. */
private fun quickCats(rows: List<Row>, income: Boolean): List<String> {
    val since = Dates.shiftDays(Dates.today(), -90)
    val used = rows.filter { it.date >= since }
        .filter { if (income) it.kind == Kind.INCOME else it.kind == Kind.EXPENSE }.map { it.category }
        .filter { it != "Unknown" && it != "Income" }.groupingBy { it }.eachCount().entries.sortedByDescending { it.value }.map { it.key }
    val base = if (income) IncomeCats.all else listOf("Food", "Groceries", "Travel", "Shopping", "Bills", "Health")
    return (used + base).distinct().take(4)
}

@Composable internal fun AddPaymentPage(s: AppState) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val cash = androidx.compose.ui.res.stringResource(R.string.cash_label)
    var t by remember { mutableIntStateOf(0) }            // 0 Spent, 1 Received, 2 Transfer
    var v by remember { mutableStateOf("") }
    var cat by remember { mutableStateOf<String?>(null) }
    var acct by remember { mutableStateOf(cash) }
    var to by remember { mutableStateOf<String?>(null) }
    var day by remember { mutableStateOf(Dates.today()) }
    var note by remember { mutableStateOf("") }
    var pop by remember { mutableStateOf<String?>(null) }   // "acc", "to", "all"
    var keys by remember { mutableStateOf(true) }
    val accounts = remember(s.rows, s.balances) { accountsOf(s, cash) }
    val n = AmountCalc.eval(v)
    val hasOp = v.any { it in AmountCalc.OPS }
    val ready = n > 0 && (if (t == 2) to != null && to != acct else cat != null)
    val label = when {
        n <= 0 -> "Save"
        t == 2 -> if (to == null) "Pick where it goes" else if (to == acct) "Pick a different account" else "Move " + money(n)
        cat == null -> "Pick a category"
        else -> "Save " + money(n)
    }
    fun close() { s.addNew = false }
    fun save() {
        if (!ready) return
        scope.launch {
            when (t) {
                2 -> keepManual(s, day, n, Dir.DEBIT, Kind.TRANSFER, "Transfer", to, acct, note.trim())
                1 -> keepManual(s, day, n, Dir.CREDIT, Kind.INCOME, cat ?: "Income", null, acct, note.trim())
                else -> keepManual(s, day, n, Dir.DEBIT, if (cat == "Investment") Kind.INVEST else Kind.EXPENSE, cat ?: "Unknown", null, acct, note.trim())
            }
            s.reload()
            Toast.makeText(ctx, ctx.getString(R.string.payment_saved), Toast.LENGTH_SHORT).show()
            close()
        }
    }
    Dialog({ close() }, DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
        PageWindow()
        Column(Modifier.fillMaxSize().background(ZColor.Paper).statusBarsPadding().navigationBarsPadding().imePadding().padding(horizontal = 16.dp)) {
            // Close, and Spent / Received / Transfer
            Row(Modifier.fillMaxWidth().height(64.dp), verticalAlignment = Alignment.CenterVertically) {
                RvCircle(DIc.X, "Close") { close() }
                Spacer(Modifier.width(8.dp))
                Row(Modifier.weight(1f).clip(RoundedCornerShape(14.dp)).background(ZColor.Card).padding(4.dp)) {
                    listOf("Spent", "Received", "Transfer").forEachIndexed { i, k ->
                        Box(Modifier.weight(1f).heightIn(min = 44.dp).clip(RoundedCornerShape(10.dp)).background(if (t == i) ZColor.Ink else Color.Transparent)
                            .clickable(role = Role.Tab) { t = i; cat = null }, contentAlignment = Alignment.Center) {
                            Text(k, color = if (t == i) ZColor.Paper else ZColor.Muted, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                        }
                    }
                }
                Spacer(Modifier.width(56.dp))
            }
            // The amount, and what it adds up to while a sum is typed.
            // The amount takes the room that is left above the keypad: 60sp where it fits, smaller on a short screen, never cut.
            BoxWithConstraints(Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.Center) {
            val room = maxHeight - (if (hasOp) 96.dp else 72.dp)
            val amountSp = (room.value / 1.3f).coerceIn(28f, 60f).sp
            Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
                FitText("₹" + (if (v.isEmpty()) "0" else v), if (v.isEmpty()) ZColor.Muted else if (t == 1 && !hasOp) InGreen else ZColor.Ink, amountSp,
                    fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center, style = TextStyle(fontFeatureSettings = "tnum"), minScale = 0.4f)
                if (hasOp) Text("= " + money(n), color = ZColor.Muted, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
                Spacer(Modifier.height(12.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (t != 2) PillBtn(if (acct == cash) PhMore.Wallet else PhMore.Bank, AccountBook.displayName(acct).ifBlank { acct }) { pop = "acc" }
                    PillBtn(PhMore.CalendarDot, dayLabel(day)) { pickDate(ctx, day) { if (it <= Dates.today()) day = it } }
                }
            }
            }
            Row(Modifier.fillMaxWidth().heightIn(min = 48.dp).clip(RoundedCornerShape(14.dp)).background(ZColor.Card).padding(horizontal = 14.dp),
                verticalAlignment = Alignment.CenterVertically) {
                DuoIcon(DIc.NotePencil, 18.dp, ZColor.Muted)
                Spacer(Modifier.width(10.dp))
                BasicTextField(note, { note = it.take(80) }, singleLine = true, textStyle = TextStyle(color = ZColor.Ink, fontSize = 15.sp), cursorBrush = SolidColor(ZColor.Ink),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done), modifier = Modifier.weight(1f),
                    decorationBox = { inner -> if (note.isEmpty()) Text("Add a note", color = ZColor.Muted, fontSize = 15.sp); inner() })
            }
            Spacer(Modifier.height(12.dp))
            if (t == 2) Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                BoxBtn("From", AccountBook.displayName(acct).ifBlank { acct }, Modifier.weight(1f)) { pop = "acc" }
                Box(Modifier.size(48.dp).clip(CircleShape).background(ZColor.Card).clickable(role = Role.Button) { to?.let { val a = acct; acct = it; to = a } }
                    .semantics { contentDescription = "Swap" }, contentAlignment = Alignment.Center) { DuoIcon(PhMore.ArrowsLeftRight, 18.dp, ZColor.Ink) }
                BoxBtn("To", to?.let { AccountBook.displayName(it).ifBlank { it } } ?: "Choose", Modifier.weight(1f)) { pop = "to" }
            } else {
                val quick = remember(s.rows, t) { quickCats(s.rows, t == 1) }
                val tiles = (quick + listOfNotNull(cat?.takeIf { it !in quick })).take(5)
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    tiles.forEach { c -> CatPick(c, c == cat, Modifier.weight(1f)) { cat = c } }
                    CatPick("All", false, Modifier.weight(1f), all = true) { pop = "all" }
                }
            }
            if (keys) {
                Spacer(Modifier.height(12.dp))
                listOf("789÷", "456×", "123−", ".0<+").forEach { line ->
                    Row(Modifier.fillMaxWidth().padding(bottom = 6.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        line.forEach { k ->
                            val op = k in AmountCalc.OPS
                            Box(Modifier.weight(1f).height(48.dp).clip(RoundedCornerShape(14.dp)).background(if (op) ZColor.Paper else ZColor.Card)
                                .then(if (op) Modifier.border(1.dp, ZColor.Line, RoundedCornerShape(14.dp)) else Modifier)
                                .clickable(role = Role.Button) { v = AmountCalc.key(v, k) }
                                .semantics { contentDescription = when (k) { '<' -> "Delete"; '+' -> "Plus"; '−' -> "Minus"; '×' -> "Times"; '÷' -> "Divided by"; else -> "$k" } },
                                contentAlignment = Alignment.Center) {
                                Text(if (k == '<') "⌫" else "$k", color = ZColor.Ink, fontSize = 22.sp, fontWeight = if (op) FontWeight.Normal else FontWeight.SemiBold)
                            }
                        }
                    }
                }
            }
            Row(Modifier.fillMaxWidth().padding(vertical = 12.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Box(Modifier.size(52.dp).clip(CircleShape).background(ZColor.Card).clickable(role = Role.Button) { keys = !keys }
                    .semantics { contentDescription = if (keys) "Hide keypad" else "Show keypad" }, contentAlignment = Alignment.Center) {
                    Text(if (keys) "▾" else "▴", color = ZColor.Ink, fontSize = 18.sp)
                }
                PrimaryButton(label, ready, Modifier.weight(1f)) { save() }
            }
            // The longer form keeps what the design has no room for: paid by a friend, split with people.
            if (t == 0) Text("Paid by a friend or split? Use the full form", color = ZColor.Muted, fontSize = 13.sp, textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).clickable { s.addNew = false; s.addFull = true }.padding(bottom = 8.dp, top = 4.dp))
        }
        when (pop) {
            "acc", "to" -> ZSheet({ pop = null }) {
                Text(if (pop == "to") "Move to" else if (t == 2) "Move from" else if (t == 1) "Paid into" else "Paid from", color = ZColor.Ink, fontSize = 20.sp,
                    fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(16.dp, 8.dp))
                Column(Modifier.heightIn(max = 420.dp).verticalScroll(rememberScrollState()).padding(bottom = 16.dp)) {
                    accounts.forEach { a ->
                        val cur = if (pop == "to") to else acct
                        Row(Modifier.fillMaxWidth().heightIn(min = 52.dp).clickable { if (pop == "to") to = a else acct = a; pop = null }.padding(horizontal = 16.dp),
                            verticalAlignment = Alignment.CenterVertically) {
                            DuoIcon(if (a == cash) PhMore.Wallet else PhMore.Bank, 20.dp, ZColor.Ink)
                            Spacer(Modifier.width(12.dp))
                            Text(AccountBook.displayName(a).ifBlank { a }, color = ZColor.Ink, fontSize = 15.sp, fontWeight = if (a == cur) FontWeight.SemiBold else FontWeight.Normal,
                                modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                            if (a == cur) DuoIcon(DIc.Check, 18.dp, ZColor.Ink)
                        }
                    }
                }
            }
            "all" -> {
                val list = if (t == 1) IncomeCats.all else (Classifier.CATEGORIES.keys + CustomCats.names).distinct()
                CategoryGridSheet("Choose a category", listOf("All" to list.map { c ->
                    Pick(CatIcons.forCategory(c) ?: CatIcons.forKey(""), c, if (t == 1) IncomeCats.color(c) ?: AddGreen else catColor(c), c == cat) { cat = c; pop = null }
                }), onDismiss = { pop = null })
            }
        }
    }
}

@Composable private fun PillBtn(ic: PhIcon, text: String, onClick: () -> Unit) =
    Row(Modifier.heightIn(min = 44.dp).clip(CircleShape).background(ZColor.Card).clickable(role = Role.Button, onClick = onClick).padding(horizontal = 14.dp),
        verticalAlignment = Alignment.CenterVertically) {
        DuoIcon(ic, 16.dp, ZColor.Ink)
        Spacer(Modifier.width(6.dp))
        Text(text, color = ZColor.Ink, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.widthIn(max = 150.dp))
        Text(" ▾", color = ZColor.Muted, fontSize = 12.sp)
    }

@Composable private fun BoxBtn(label: String, value: String, modifier: Modifier, onClick: () -> Unit) =
    Column(modifier.heightIn(min = 60.dp).clip(RoundedCornerShape(16.dp)).background(ZColor.Card).clickable(role = Role.Button, onClick = onClick).padding(12.dp)) {
        Text(label, color = ZColor.Muted, fontSize = 12.sp)
        Text(value, color = ZColor.Ink, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }

@Composable private fun CatPick(c: String, on: Boolean, modifier: Modifier, all: Boolean = false, onClick: () -> Unit) {
    val tint = if (all) ZColor.Ink else catColor(c)
    Column(modifier.clip(RoundedCornerShape(14.dp)).clickable(role = Role.RadioButton, onClick = onClick).padding(vertical = 4.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Box(Modifier.size(48.dp).clip(RoundedCornerShape(14.dp)).background(if (all) ZColor.Card else tint.copy(alpha = 0.14f))
            .then(if (on) Modifier.border(2.dp, ZColor.Ink, RoundedCornerShape(14.dp)) else Modifier), contentAlignment = Alignment.Center) {
            if (all) Text("⋯", color = ZColor.Ink, fontSize = 20.sp, fontWeight = FontWeight.Bold)
            else DuoIcon(PhMore.forCategory(c) ?: PhMore.Receipt, 22.dp, tint)
        }
        Spacer(Modifier.height(4.dp))
        Text(c, color = if (on) ZColor.Ink else ZColor.Muted, fontSize = 11.sp, fontWeight = if (on) FontWeight.SemiBold else FontWeight.Normal, maxLines = 1,
            overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center)
    }
}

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
    val listen = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { r ->
        r.data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)?.firstOrNull()?.let { take(it) }
    }
    fun speak() {
        val i = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
            .putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            .putExtra(RecognizerIntent.EXTRA_LANGUAGE, "en-IN")
            .putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE, true)
            .putExtra(RecognizerIntent.EXTRA_PROMPT, "Say the amount and what it was for")
        try { listen.launch(i) } catch (e: Exception) { noVoice = true; CrashLog.warn("VoicePage.speak", e) }
    }
    fun close() { s.voiceOpen = false }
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
                                Text(listOf(if (x.category == "Unknown") "To sort" else x.category, if (x.cash) "Cash" else cash, dayLabel(x.date)).distinct().joinToString(" · "),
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
                    if (noVoice) Text("This phone has no voice typing. Type it below instead.", color = ZColor.Muted, fontSize = 14.sp, modifier = Modifier.padding(top = 8.dp))
                }
                Column(Modifier.fillMaxWidth().padding(vertical = 16.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    Box(Modifier.size(80.dp).clip(CircleShape).background(ZColor.Ink).clickable(role = Role.Button) { speak() }
                        .semantics { contentDescription = "Start speaking" }, contentAlignment = Alignment.Center) { DuoIcon(Mic, 32.dp, ZColor.Paper) }
                    Text("Tap to speak", color = ZColor.Muted, fontSize = 13.sp, modifier = Modifier.padding(top = 8.dp))
                    Text("Zelu keeps only the words, on this phone.", color = ZColor.Muted, fontSize = 12.sp, modifier = Modifier.padding(top = 4.dp))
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
                RoundIconButton(PhMore.CaretLeft, "Back", true) { close() }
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
