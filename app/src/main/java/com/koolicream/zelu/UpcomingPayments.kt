package com.koolicream.zelu

import androidx.compose.foundation.layout.offset
import androidx.compose.ui.draw.drawBehind
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.widget.Toast
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.graphics.drawable.toBitmap
import org.json.JSONObject

@Composable private fun typeColor(t: DueType): Color = when (t) {
    DueType.EMI -> ZColor.Accent
    DueType.AUTOPAY -> Color(0xFFF08A24)
    DueType.CARD -> Color(0xFF1C9BD6)
    DueType.BILL -> ZColor.Income
}

// The EMI the bank usually takes from this lender: the middle of the last three EMI debits. A one-off payment to the
// same lender (a top-up or a part-payment) can't pass for the monthly EMI this way.
internal fun usualEmi(name: String, rows: List<Row>): Double? {
    val key = name.lowercase().take(8)
    if (key.isBlank()) return null
    val emis = rows.filter { it.direction == Dir.DEBIT && it.category == "EMI" && (it.counterparty ?: "").lowercase().startsWith(key) }
        .sortedByDescending { it.date }.take(3).map { it.amount }.sorted()
    return emis.getOrNull(emis.size / 2)
}

// The amount to show for a due: for an EMI, the usual monthly debit when the reminder's amount is far off it.
internal fun shownAmount(r: Reminder, rows: List<Row>): Double {
    if (dueType(r) != DueType.EMI) return r.amount
    val u = usualEmi(r.counterparty ?: "", rows) ?: return r.amount
    return if (r.amount > u * 2.5) u else r.amount
}

internal fun dueName(r: Reminder): String {
    // A card's statement names no payee: it goes by the card's bank, "ICICI card bill".
    val n = niceName(r.counterparty?.takeIf { it.isNotBlank() } ?: if (dueType(r) == DueType.CARD) (AccountBook.bankOf(r.account)?.let { return "$it card bill" } ?: "Card bill") else "Bill")
    // "Union Bank OF" (cut off in the SMS) reads as the bank's full name.
    return fullBankName(n)
        .replace(Regex("\\s*[•·]+\\s*\\d{4}\\s*bill$", RegexOption.IGNORE_CASE), " card bill")
}

private fun last4(a: String) = a.filter { it.isDigit() }.takeLast(4)

@Composable internal fun UpcomingPayments(reminders: List<Reminder>, rows: List<Row>, state: Map<String, Boolean>,
                                          onMark: (String, Boolean) -> Unit, onOpenDues: () -> Unit,
                                          pendingIn: List<Reminder>? = null, header: Boolean = true, onOpenRow: ((Reminder) -> Boolean)? = null) {
    val today = Dates.today()
    val autoPaid = remember(reminders, rows) { autoSettledReminders(reminders, rows) }
    val pending = pendingIn ?: reminders.filter { r -> !(state[r.id] ?: (r.done || r.id in autoPaid)) && r.dueDate.take(7) >= Dates.shiftMonth(Dates.todayMonth(), -1) }
    val end = Dates.shiftDays(today, 15)
    // Overdue first, oldest first; then the next 15 days in date order.
    val overdue = pending.filter { it.dueDate < today }.sortedBy { it.dueDate }
    val soon = pending.filter { it.dueDate in today..end }.sortedBy { it.dueDate }
    // On Dues the list also carries bills past the 15 days, so nothing is dropped; the timeline stays 15 days.
    val later = if (pendingIn != null) pending.filter { it.dueDate > end }.sortedBy { it.dueDate } else emptyList()
    // The card always shows, so the timeline is there even when nothing is due.
    var open by remember { mutableStateOf<Reminder?>(null) }
    var all by remember { mutableStateOf(false) }

    if (header) {
    Spacer(Modifier.height(6.dp))
    Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(stringResource(R.string.upcoming_payments), color = ZColor.Ink, fontSize = 20.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
        Text(stringResource(R.string.view_all) + " ›", color = ZColor.Accent, fontSize = 14.sp, fontWeight = FontWeight.SemiBold,
            modifier = Modifier.clip(zRound(10.dp)).clickable { onOpenDues() }.padding(6.dp))
    }
    }
    Spacer(Modifier.height(8.dp))
    Panel(soft = true) {
        Row(verticalAlignment = Alignment.Top) {
            Column(Modifier.weight(1f)) {
                Eyebrow(stringResource(R.string.next_15_days))
                Text(privateMoney(soon.sumOf { shownAmount(it, rows) }), color = ZColor.Ink, fontSize = 28.sp, fontWeight = FontWeight.SemiBold)
            }
            Column(horizontalAlignment = Alignment.End) {
                MutedText(plural(soon.size, "payment", "payments"), 13)
                if (overdue.isNotEmpty()) Text(stringResource(R.string.plus_overdue, overdue.size), color = ZColor.Ink, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
            }
        }
        // The 15 days as a line: a dot per due, coloured by kind; the biggest one is ringed and named.
        // The timeline always shows, even when only overdue items are left, so the card keeps its shape.
        // No dots to place: one quiet line instead of an empty timeline.
        if (soon.isEmpty()) { Spacer(Modifier.height(8.dp)); MutedText(stringResource(R.string.nothing_next_15), 12) }
        else run {
            val biggest = soon.maxByOrNull { shownAmount(it, rows) }
            Spacer(Modifier.height(10.dp))
            if (biggest != null) Text(shortMoney(shownAmount(biggest, rows)) + " " + typeWord(dueType(biggest)), color = ZColor.Ink, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
            else MutedText(stringResource(R.string.nothing_next_15), 11)
            val cols = soon.map { typeColor(dueType(it)) }; val line = ZColor.Line; val ring = ZColor.Card
            androidx.compose.foundation.Canvas(Modifier.fillMaxWidth().height(26.dp)) {
                val y = size.height / 2; val w = size.width - 16.dp.toPx(); val x0 = 8.dp.toPx()
                drawLine(line, androidx.compose.ui.geometry.Offset(x0, y), androidx.compose.ui.geometry.Offset(x0 + w, y), 3.dp.toPx())
                soon.forEachIndexed { i, r ->
                    val x = x0 + w * Dates.daysBetween(today, r.dueDate) / 15f
                    if (r === biggest) {
                        drawCircle(cols[i], 11.dp.toPx(), androidx.compose.ui.geometry.Offset(x, y))
                        drawCircle(ring, 8.dp.toPx(), androidx.compose.ui.geometry.Offset(x, y))
                        drawCircle(cols[i], 5.dp.toPx(), androidx.compose.ui.geometry.Offset(x, y))
                    } else drawCircle(cols[i], 5.dp.toPx(), androidx.compose.ui.geometry.Offset(x, y))
                }
            }
            Row(Modifier.fillMaxWidth()) {
                listOf(stringResource(R.string.today), "+5d", "+10d", "+15d").forEachIndexed { i, t ->
                    Text(t, color = ZColor.Muted, fontSize = 12.sp, modifier = Modifier.weight(1f),
                        textAlign = if (i == 3) androidx.compose.ui.text.style.TextAlign.End else if (i == 0) androidx.compose.ui.text.style.TextAlign.Start else androidx.compose.ui.text.style.TextAlign.Center)
                }
            }
            Spacer(Modifier.height(6.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                pending.map { dueType(it) }.distinct().sorted().forEach { t ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.size(8.dp).clip(CircleShape).background(typeColor(t))); Spacer(Modifier.width(5.dp)); MutedText(typeWord(t), 12)
                    }
                }
            }
        }
        val list = overdue + soon + later
        val shown = if (all) list else list.take(4)
        val railColor = ZColor.Line
        // The rows hang on one vertical line through their dots, dates on the left.
        @Composable fun railed(part: List<Reminder>) {
            if (part.isEmpty()) return
            Column(Modifier.fillMaxWidth().drawBehind {
                val x = 56.dp.toPx()
                drawLine(railColor, androidx.compose.ui.geometry.Offset(x, 22.dp.toPx()), androidx.compose.ui.geometry.Offset(x, size.height - 22.dp.toPx()), 2.dp.toPx())
            }) { part.forEach { r -> DueRow(r, rows, today) { if (onOpenRow?.invoke(r) != true) open = r } } }
        }
        val shownOver = shown.take(overdue.size)
        val shownRest = shown.drop(overdue.size)
        if (shownOver.isNotEmpty()) { GroupHead(stringResource(R.string.overdue).uppercase(), ZColor.Warn); railed(shownOver) }
        if (shownRest.isNotEmpty()) { GroupHead(stringResource(R.string.today_label, prettyDay(today)).uppercase(), ZColor.Accent); railed(shownRest) }
        if (list.size > 4) Text(if (all) stringResource(R.string.show_less) else stringResource(R.string.show_n_more_sum, list.size - 4, privateMoney(list.drop(4).sumOf { shownAmount(it, rows) })),
            color = ZColor.Ink, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, textAlign = androidx.compose.ui.text.style.TextAlign.Center,
            modifier = Modifier.fillMaxWidth().padding(top = 8.dp).clip(zRound(14.dp)).background(ZColor.Tile).clickable { all = !all }.padding(11.dp))
    }
    open?.let { r -> DueSheet(r, rows, today, onDismiss = { open = null }, onPaid = { onMark(r.id, true); open = null }, onOpenDues = { open = null; onOpenDues() }) }
}

@Composable private fun typeWord(t: DueType) = stringResource(when (t) {
    DueType.EMI -> R.string.type_emi; DueType.AUTOPAY -> R.string.type_autopay; DueType.CARD -> R.string.type_card_bill; DueType.BILL -> R.string.type_bill })

@Composable private fun GroupHead(t: String, c: Color) {
    Text(t, color = c, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(start = 62.dp, top = 14.dp, bottom = 2.dp))
}

@Composable private fun DueRow(r: Reminder, rows: List<Row>, today: String, onClick: () -> Unit) {
    val days = Dates.daysBetween(today, r.dueDate)
    val t = dueType(r)
    Row(Modifier.fillMaxWidth().clip(zRound(12.dp)).clickable { onClick() }.padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.width(40.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Text(r.dueDate.substring(8).trimStart('0'), color = ZColor.Ink, fontSize = 18.sp, fontWeight = FontWeight.SemiBold, lineHeight = 19.sp)
            MutedText(Dates.monthLong(r.dueDate.take(7)).take(3), 11)
        }
        Spacer(Modifier.width(8.dp))
        Box(Modifier.size(16.dp).clip(CircleShape).border(3.dp, typeColor(t), CircleShape))
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f)) {
            Text(dueName(r), color = ZColor.Ink, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            MutedText(typeWord(t) + (last4(r.account).takeIf { it.isNotEmpty() }?.let { " · •• $it" } ?: ""), 12, oneLine = true)
        }
        Spacer(Modifier.width(8.dp))
        Column(horizontalAlignment = Alignment.End) {
            val a = shownAmount(r, rows)
            if (a > 0) Text(privateMoney(a), color = ZColor.Ink, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
            else Text(stringResource(R.string.confirm_word), color = ZColor.Ink, fontSize = 12.sp, fontWeight = FontWeight.SemiBold,
                modifier = Modifier.clip(zRound(10.dp)).background(ZColor.WarnSoft).padding(horizontal = 8.dp, vertical = 3.dp))
            Text(when { days < 0 -> stringResource(R.string.days_overdue, -days); days == 0 -> stringResource(R.string.today); else -> stringResource(R.string.in_days, days) },
                color = if (days < 0) ZColor.Warn else ZColor.Accent, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable private fun DueSheet(r: Reminder, rows: List<Row>, today: String, onDismiss: () -> Unit, onPaid: () -> Unit, onOpenDues: () -> Unit, paid: Boolean = false) {
    val t = dueType(r)
    val amt = shownAmount(r, rows)
    val days = Dates.daysBetween(today, r.dueDate)
    var pay by remember { mutableStateOf(false) }
    var loan by remember { mutableStateOf(false) }
    val ctx = LocalContext.current
    ZSheet(onDismiss = onDismiss) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 18.dp).padding(bottom = 24.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(48.dp).clip(zRound(14.dp)).background(typeColor(t)), contentAlignment = Alignment.Center) {
                    Text(dueName(r).take(1).uppercase(), color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.SemiBold)
                }
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(dueName(r), color = ZColor.Ink, fontSize = 18.sp, fontWeight = FontWeight.SemiBold, maxLines = 2)
                    MutedText(typeWord(t) + if (r.recurring || t == DueType.EMI) " · " + stringResource(R.string.monthly) else "", 13)
                }
                val over = days < 0
                Text(if (over) stringResource(R.string.days_overdue, -days) else stringResource(R.string.due_on, prettyDay(r.dueDate)),
                    color = if (over) ZColor.Warn else ZColor.Accent, fontSize = 12.sp, fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.clip(zRound(12.dp)).background(if (over) ZColor.WarnSoft else ZColor.Tile).padding(horizontal = 10.dp, vertical = 4.dp))
            }
            Spacer(Modifier.height(14.dp))
            Text(privateMoney(amt), color = ZColor.Ink, fontSize = 32.sp, fontWeight = FontWeight.SemiBold)
            MutedText(when {
                t == DueType.CARD && r.minAmount != null -> stringResource(R.string.statement_min, money(r.minAmount))
                t == DueType.EMI -> stringResource(R.string.usual_emi)
                else -> stringResource(R.string.usual_amount)
            }, 13)
            Column(Modifier.fillMaxWidth().padding(top = 12.dp).clip(zRound(16.dp)).background(ZColor.Tile).padding(horizontal = 14.dp)) {
                SheetLine(stringResource(if (t == DueType.CARD || t == DueType.BILL) R.string.due_date else R.string.next_debit), prettyDate(r.dueDate))
                if (r.account.isNotBlank()) SheetLine(stringResource(if (t == DueType.CARD) R.string.card_word else R.string.from_word), r.account)
                if (t == DueType.EMI) {
                    val d = LoanBook.get(ctx, r.counterparty ?: "")
                    val left = d?.let { LoanBook.left(it) }
                    Row(Modifier.fillMaxWidth().clickable { loan = true }.padding(vertical = 10.dp)) {
                        MutedText(stringResource(R.string.left_to_repay), 14)
                        Spacer(Modifier.weight(1f))
                        Text(if (left != null) money(left) else stringResource(R.string.add_loan_details) + " ›", color = if (left != null) ZColor.Ink else ZColor.Accent,
                            fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                    }
                }
            }
            // A card bill paid in full costs nothing; carrying the rest costs about 3.5% a month.
            if (t == DueType.CARD && r.minAmount != null && amt > r.minAmount) {
                Column(Modifier.fillMaxWidth().padding(top = 12.dp).clip(zRound(16.dp)).border(1.5.dp, ZColor.Line, zRound(16.dp)).padding(14.dp)) {
                    Text("⚡ " + stringResource(R.string.save_on_this), color = ZColor.Ink, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                    Text(stringResource(R.string.save_on_this_sub, money(amt), money((amt - r.minAmount) * 0.035)), color = ZColor.Ink, fontSize = 13.sp)
                    Text(stringResource(R.string.pay), color = ZColor.AccentInk, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(top = 8.dp)
                        .zFill(zRound(24.dp), ZColor.Accent).clickable { pay = true }.padding(horizontal = 20.dp, vertical = 14.dp))
                }
            }
            Spacer(Modifier.height(14.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (t == DueType.EMI) SheetAct("›", stringResource(R.string.loan_details_short), Modifier.weight(1f)) { loan = true }
                else SheetAct("₹", stringResource(R.string.pay_bill), Modifier.weight(1f)) { pay = true }
                SheetAct(if (paid) "↺" else "✓", stringResource(if (paid) R.string.not_paid_yet else R.string.i_paid_it), Modifier.weight(1f)) { onPaid() }
                SheetAct("☰", stringResource(R.string.open_dues), Modifier.weight(1f)) { onOpenDues() }
            }
        }
    }
    if (pay) PayAppsSheet(amt, dueName(r)) { pay = false }
    if (loan) LoanForm(r.counterparty ?: "", r.account, r.amount, rows) { loan = false }
}

@Composable private fun SheetLine(k: String, v: String) {
    Row(Modifier.fillMaxWidth().padding(vertical = 10.dp)) {
        MutedText(k, 14); Spacer(Modifier.width(10.dp)); Spacer(Modifier.weight(1f))
        Text(v, color = ZColor.Ink, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable private fun SheetAct(icon: String, label: String, modifier: Modifier, onClick: () -> Unit) {
    Column(modifier.clip(zRound(14.dp)).background(ZColor.Tile).clickable { onClick() }.testTag("act-$label").padding(vertical = 10.dp),
        horizontalAlignment = Alignment.CenterHorizontally) {
        Text(icon, color = ZColor.Ink, fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
        Text(label, color = ZColor.Ink, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
    }
}

// Payment apps Zelu can open. Only the ones installed on this phone are shown; Android doesn't let us open an app's
// card-bill page with the amount filled in, so the amount is copied for pasting.
private val PAY_APPS = listOf(
    "com.google.android.apps.nbu.paisa.user" to "Google Pay", "com.phonepe.app" to "PhonePe", "com.dreamplug.androidapp" to "CRED",
    "net.one97.paytm" to "Paytm", "in.org.npci.upiapp" to "BHIM", "in.amazon.mShop.android.shopping" to "Amazon",
    "com.csam.icici.bank.imobile" to "iMobile", "com.snapwork.hdfc" to "HDFC", "com.sbi.lotusintouch" to "YONO SBI",
    "com.axis.mobile" to "Axis", "com.msf.kbank.mobile" to "Kotak", "com.unionbank.ecommerce.mobile.android" to "Vyom",
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable internal fun PayAppsSheet(amount: Double, name: String, onMark: (() -> Unit)? = null, onDismiss: () -> Unit) {
    val ctx = LocalContext.current
    val apps = remember {
        PAY_APPS.mapNotNull { (pkg, label) ->
            val launch = ctx.packageManager.getLaunchIntentForPackage(pkg) ?: return@mapNotNull null
            val icon = runCatching { ctx.packageManager.getApplicationIcon(pkg).toBitmap(96, 96).asImageBitmap() }.getOrNull()
            Triple(label, launch, icon)
        }
    }
    ZSheet(onDismiss = onDismiss) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 18.dp).padding(bottom = 24.dp)) {
            Text(stringResource(R.string.pay_with, money(amount)), color = ZColor.Ink, fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
            MutedText(name, 13)
            Spacer(Modifier.height(12.dp))
            if (apps.isEmpty()) {
                MutedText(stringResource(R.string.no_pay_apps), 13)
                // Nothing to open: the bill can still be marked paid here, once paid some other way.
                if (onMark != null) {
                    Spacer(Modifier.height(16.dp))
                    Box(Modifier.fillMaxWidth().heightIn(min = 48.dp).clip(zRound(24.dp)).background(ZColor.Ink).clickable { onMark(); onDismiss() },
                        contentAlignment = Alignment.Center) { Text("Mark paid", color = ZColor.Paper, fontSize = 15.sp, fontWeight = FontWeight.SemiBold) }
                }
            }
            apps.chunked(4).forEach { line ->
                Row(Modifier.fillMaxWidth().padding(bottom = 10.dp)) {
                    line.forEach { (label, launch, icon) ->
                        Column(Modifier.weight(1f).clip(zRound(12.dp)).clickable {
                            val cm = ctx.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                            cm.setPrimaryClip(ClipData.newPlainText("amount", Math.round(amount).toString()))
                            Toast.makeText(ctx, ctx.getString(R.string.amount_copied, money(amount)), Toast.LENGTH_SHORT).show()
                            runCatching { ctx.startActivity(launch.addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)) }
                            onDismiss()
                        }.padding(vertical = 6.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                            if (icon != null) Image(icon, null, Modifier.size(46.dp).clip(zRound(12.dp)))
                            else Box(Modifier.size(46.dp).zFill(zRound(12.dp), ZColor.Accent), contentAlignment = Alignment.Center) {
                                Text(label.take(1), color = ZColor.AccentInk, fontWeight = FontWeight.SemiBold)
                            }
                            Spacer(Modifier.height(4.dp))
                            Text(label, color = ZColor.Ink, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
                        }
                    }
                    repeat(4 - line.size) { Spacer(Modifier.weight(1f)) }
                }
            }
            MutedText(stringResource(R.string.pay_apps_note), 12)
            // Paid already, in cash or on another phone: mark it here.
            if (apps.isNotEmpty() && onMark != null) Box(Modifier.fillMaxWidth().padding(top = 16.dp).heightIn(min = 48.dp).clip(zRound(24.dp)).background(ZColor.Ink.copy(alpha = 0.08f))
                .clickable { onMark(); onDismiss() }, contentAlignment = Alignment.Center) { Text("Mark paid", color = ZColor.Ink, fontSize = 15.sp, fontWeight = FontWeight.SemiBold) }
        }
    }
}

// Loan details the user typed: amount, rate and tenure, so Zelu can work out what is left. Kept per lender.
internal object LoanBook {
    data class Terms(val lender: String, val last4: String, val type: String, val emi: Double, val startMonth: String, val amount: Double, val rate: Double, val months: Int)
    private fun prefs(c: Context) = c.getSharedPreferences("loan_terms", Context.MODE_PRIVATE)
    private fun key(name: String) = name.lowercase().trim().take(12)
    fun get(c: Context, lender: String): Terms? = prefs(c).getString(key(lender), null)?.let { s -> runCatching {
        val o = JSONObject(s)
        Terms(o.getString("lender"), o.optString("last4"), o.optString("type"), o.getDouble("emi"), o.getString("start"), o.getDouble("amount"), o.getDouble("rate"), o.getInt("months"))
    }.getOrNull() }
    fun put(c: Context, keyName: String, t: Terms) = prefs(c).edit().putString(key(keyName), JSONObject().put("lender", t.lender).put("last4", t.last4).put("type", t.type)
        .put("emi", t.emi).put("start", t.startMonth).put("amount", t.amount).put("rate", t.rate).put("months", t.months).toString()).apply()
    /** The EMI the bank would charge for this loan. */
    fun emiFor(amount: Double, rate: Double, months: Int): Double {
        if (months <= 0) return 0.0
        val r = rate / 1200
        return if (r == 0.0) amount / months else amount * r * Math.pow(1 + r, months.toDouble()) / (Math.pow(1 + r, months.toDouble()) - 1)
    }
    /** Principal still owed after the EMIs due so far (one a month from the start month). */
    fun left(t: Terms): Double {
        val paid = monthsBetween(t.startMonth, Dates.todayMonth()) + 1
        val r = t.rate / 1200; val n = t.months.toDouble(); val p = paid.coerceIn(0, t.months).toDouble()
        if (r == 0.0) return t.amount * (1 - p / n)
        return (t.amount * (Math.pow(1 + r, n) - Math.pow(1 + r, p)) / (Math.pow(1 + r, n) - 1)).coerceAtLeast(0.0)
    }
    fun monthsBetween(a: String, b: String): Int {
        val (y1, m1) = a.split("-").map { it.toInt() }; val (y2, m2) = b.split("-").map { it.toInt() }
        return (y2 - y1) * 12 + (m2 - m1)
    }
    fun endMonth(t: Terms) = Dates.shiftMonth(t.startMonth, t.months - 1)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable internal fun LoanForm(lenderName: String, account: String, fallbackEmi: Double, rows: List<Row>, onDismiss: () -> Unit) {
    val ctx = LocalContext.current
    val saved = remember { LoanBook.get(ctx, lenderName) }
    // Filled from the SMS where we can: the usual EMI, the account and the first month an EMI was seen.
    val firstSeen = remember(rows) {
        val key = lenderName.lowercase().take(8)
        rows.filter { it.category == "EMI" && (it.counterparty ?: "").lowercase().startsWith(key) }.minOfOrNull { it.date }?.take(7)
    }
    var lender by remember { mutableStateOf(saved?.lender ?: fullBankName(niceName(lenderName))) }
    var acct by remember { mutableStateOf(saved?.last4 ?: last4(account)) }
    var type by remember { mutableStateOf(saved?.type ?: "Personal loan") }
    var emi by remember { mutableStateOf((saved?.emi ?: usualEmi(lenderName, rows) ?: fallbackEmi).let { Math.round(it).toString() }) }
    var start by remember { mutableStateOf(saved?.startMonth ?: firstSeen ?: Dates.todayMonth()) }
    var amount by remember { mutableStateOf(saved?.amount?.let { Math.round(it).toString() } ?: "") }
    var rate by remember { mutableStateOf(saved?.rate?.toString() ?: "") }
    var months by remember { mutableStateOf(saved?.months?.toString() ?: "") }
    val types = listOf("Personal loan", "Home loan", "Car loan", "Education loan", "Gold loan", "Consumer loan", "Business loan")
    val fromSms = saved?.emi == null && (usualEmi(lenderName, rows) != null)
    val closeLabel = stringResource(R.string.close)
    ZSheet(onDismiss = onDismiss) {
        Column(Modifier.fillMaxWidth().heightIn(max = 680.dp).verticalScroll(rememberScrollState()).imePadding().padding(horizontal = 20.dp).padding(bottom = 24.dp)) {
            // The lender's tile and name, with a close button, like the other sheets.
            Row(verticalAlignment = Alignment.CenterVertically) {
                MerchantTile(lender.ifBlank { lenderName }, "EMI", 44.dp)
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(lender.ifBlank { stringResource(R.string.loan_details) }, color = ZColor.Ink, fontSize = 17.sp, fontWeight = FontWeight.SemiBold,
                        maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(stringResource(R.string.loan_filled_note), color = ZColor.Muted, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                Box(Modifier.size(40.dp).clip(CircleShape).background(ZColor.Paper).clickable { onDismiss() }.semantics { contentDescription = closeLabel },
                    contentAlignment = Alignment.Center) { ZGlyph("✕", color = ZColor.Muted, fontSize = 15.sp) }
            }
            // The EMI, large: filled from the usual monthly debit, still editable.
            Row(Modifier.fillMaxWidth().padding(top = 24.dp), horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
                Text("₹", color = ZColor.Muted, fontSize = 26.sp, fontWeight = FontWeight.Medium)
                Spacer(Modifier.width(4.dp))
                BasicTextField(emi, { emi = it.filter { c -> c.isDigit() }.take(9) }, singleLine = true,
                    textStyle = TextStyle(color = ZColor.Ink, fontSize = 40.sp, fontWeight = FontWeight.SemiBold, fontFamily = ZStyle.num),
                    cursorBrush = SolidColor(ZColor.Accent), keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier.width(androidx.compose.foundation.layout.IntrinsicSize.Min))
            }
            if (fromSms) SmsTag(stringResource(R.string.usual_emi_from_sms), Modifier.align(Alignment.CenterHorizontally).padding(top = 4.dp))
            LoanLabel(stringResource(R.string.loan_type))
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(types.size) { k ->
                    val o = types[k]
                    SheetChip(o.removeSuffix(" loan"), o == type) { type = o }
                }
            }
            LoanLabel(stringResource(R.string.first_emi), if (firstSeen != null && start == firstSeen) stringResource(R.string.first_seen_sms) else null)
            Row(Modifier.fillMaxWidth().height(56.dp).clip(zRound(16.dp)).background(ZColor.Paper), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(48.dp).clip(CircleShape).clickable { start = Dates.shiftMonth(start, -1) }, contentAlignment = Alignment.Center) {
                    ZGlyph("‹", color = ZColor.Ink, fontSize = 20.sp, fontWeight = FontWeight.SemiBold) }
                Text(Dates.monthLong(start) + " " + start.take(4), color = ZColor.Ink, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f),
                    textAlign = androidx.compose.ui.text.style.TextAlign.Center)
                Box(Modifier.size(48.dp).clip(CircleShape).clickable(enabled = start < Dates.todayMonth()) { start = Dates.shiftMonth(start, 1) }, contentAlignment = Alignment.Center) {
                    ZGlyph("›", color = if (start < Dates.todayMonth()) ZColor.Ink else ZColor.Line, fontSize = 20.sp, fontWeight = FontWeight.SemiBold) }
            }
            LoanLabel(stringResource(R.string.loan_word))
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                FilledField(amount, { amount = it.filter { c -> c.isDigit() }.take(10) }, stringResource(R.string.example_value, "5,00,000"), KeyboardType.Number,
                    Modifier.weight(1.4f), lead = "₹")
                FilledField(rate, { rate = it.filter { c -> c.isDigit() || c == '.' }.take(5) }, stringResource(R.string.example_value, "14"), KeyboardType.Decimal,
                    Modifier.weight(1f), trail = "%")
            }
            // Tenure: whole years as chips, since most loans are; Other opens a field for any number of months.
            LoanLabel(stringResource(R.string.tenure_word))
            val presets = listOf(12, 24, 36, 48, 60)
            var other by remember { mutableStateOf(months.toIntOrNull()?.let { it !in presets } ?: false) }
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(presets.size) { k ->
                    val n = presets[k]
                    SheetChip(stringResource(R.string.n_years_short, n / 12), !other && months == n.toString()) { months = n.toString(); other = false }
                }
                item { SheetChip(stringResource(R.string.other_word), other) { other = true; if (months.toIntOrNull() in presets) months = "" } }
            }
            if (other) {
                Spacer(Modifier.height(8.dp))
                FilledField(months, { months = it.filter { c -> c.isDigit() }.take(3) }, stringResource(R.string.example_value, "42"), KeyboardType.Number,
                    Modifier.fillMaxWidth(), trail = stringResource(R.string.months_word))
            }
            val a = amount.toDoubleOrNull(); val rt = rate.toDoubleOrNull(); val n = months.toIntOrNull(); val e = emi.toDoubleOrNull()
            val ready = a != null && a > 0 && rt != null && n != null && n > 0 && e != null && e > 0 && lender.isNotBlank()
            Spacer(Modifier.height(24.dp))
            if (ready) {
                val t = LoanBook.Terms(lender.trim(), acct, type, e!!, start, a!!, rt!!, n!!)
                val paid = (LoanBook.monthsBetween(start, Dates.todayMonth()) + 1).coerceIn(0, n)
                val endM = LoanBook.endMonth(t)
                Column(Modifier.fillMaxWidth().clip(zRound(20.dp)).background(ZColor.IncomeSoft).padding(16.dp)) {
                    Row(verticalAlignment = Alignment.Bottom) {
                        Text(money(LoanBook.left(t)), color = ZColor.Ink, fontSize = 22.sp, fontWeight = FontWeight.SemiBold, fontFamily = ZStyle.num, modifier = Modifier.weight(1f))
                        Text(stringResource(R.string.left_to_pay), color = ZColor.Muted, fontSize = 12.sp)
                    }
                    Box(Modifier.padding(vertical = 12.dp).fillMaxWidth().height(8.dp).clip(zRound(4.dp)).background(ZColor.Income.copy(alpha = 0.18f))) {
                        Box(Modifier.fillMaxWidth(paid.toFloat() / n).fillMaxHeight().clip(zRound(4.dp)).background(ZColor.Income))
                    }
                    Text(stringResource(R.string.emis_paid_last, paid, n, MONTH_ABBR[endM.substring(5, 7).toInt() - 1] + " " + endM.take(4)), color = ZColor.Muted, fontSize = 12.sp)
                    val calc = LoanBook.emiFor(a, rt, n)
                    if (Math.abs(calc - e) > e * 0.05) Text(stringResource(R.string.emi_works_out, money(calc), money(e)), color = ZColor.InkSoft, fontSize = 12.sp,
                        modifier = Modifier.padding(top = 4.dp))
                }
            } else {
                val miss = listOfNotNull(if (a == null || a <= 0) stringResource(R.string.loan_amount_word) else null,
                    if (rt == null) stringResource(R.string.rate_word) else null, if (n == null || n <= 0) stringResource(R.string.tenure_word).lowercase() else null)
                Text(stringResource(R.string.loan_add_missing, miss.joinToString(", ")), color = ZColor.Muted, fontSize = 13.sp,
                    textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                    modifier = Modifier.fillMaxWidth().clip(zRound(20.dp)).background(ZColor.Paper).padding(16.dp))
            }
            Spacer(Modifier.height(16.dp))
            Box(Modifier.fillMaxWidth().graphicsLayer { alpha = if (ready) 1f else 0.45f }.lift(zRound(26.dp), if (ready) 2 else 0).zFill(zRound(26.dp), ZColor.Accent)
                .clickable(enabled = ready) {
                    LoanBook.put(ctx, lenderName.ifBlank { lender.trim() }, LoanBook.Terms(lender.trim(), acct, type, e!!, start, a!!, rt!!, n!!))
                    Toast.makeText(ctx, ctx.getString(R.string.loan_saved), Toast.LENGTH_SHORT).show(); onDismiss()
                }.testTag("loan-save").padding(vertical = 15.dp), contentAlignment = Alignment.Center) {
                Text(stringResource(R.string.save), color = ZColor.AccentInk, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
            }
            // Rarely needed, and usually filled from SMS: the account's last 4 and the lender's name.
            var more by remember { mutableStateOf(false) }
            Text(stringResource(R.string.loan_more_link), color = ZColor.Muted, fontSize = 13.sp, fontWeight = FontWeight.SemiBold,
                modifier = Modifier.align(Alignment.CenterHorizontally).padding(top = 8.dp).clip(zRound(10.dp)).clickable { more = !more }.padding(horizontal = 12.dp, vertical = 8.dp))
            if (more) {
                LoanLabel(stringResource(R.string.lender))
                FilledField(lender, { lender = it.take(60) }, "", KeyboardType.Text, Modifier.fillMaxWidth())
                LoanLabel(stringResource(R.string.loan_last4))
                FilledField(acct, { acct = it.filter { c -> c.isDigit() }.take(4) }, stringResource(R.string.example_value, "0126"), KeyboardType.Number, Modifier.fillMaxWidth())
            }
        }
    }
}

@Composable private fun LoanLabel(t: String, tag: String? = null) {
    Row(Modifier.fillMaxWidth().padding(top = 24.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(t, color = ZColor.Muted, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
        if (tag != null) SmsTag(tag)
    }
}

@Composable private fun SmsTag(t: String, modifier: Modifier = Modifier) {
    Text("✓ $t", color = ZColor.Income, fontSize = 12.sp, fontWeight = FontWeight.SemiBold,
        modifier = modifier.clip(zRound(10.dp)).background(ZColor.IncomeSoft).padding(horizontal = 8.dp, vertical = 2.dp))
}

@Composable private fun SheetChip(t: String, on: Boolean, onClick: () -> Unit) {
    ZChip(t, on) { onClick() }
}

@Composable private fun FilledField(value: String, onChange: (String) -> Unit, hint: String, kb: KeyboardType, modifier: Modifier,
                                    lead: String? = null, trail: String? = null) {
    var focused by remember { mutableStateOf(false) }
    Row(modifier.height(56.dp).clip(zRound(16.dp)).background(ZColor.Paper)
        .border(if (focused) 1.5.dp else 0.dp, if (focused) ZColor.Accent else Color.Transparent, zRound(16.dp))
        .padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
        if (lead != null) { Text(lead, color = ZColor.Muted, fontSize = 16.sp); Spacer(Modifier.width(4.dp)) }
        BasicTextField(value, onChange, singleLine = true,
            textStyle = TextStyle(color = ZColor.Ink, fontSize = 16.sp, fontWeight = FontWeight.Medium, fontFamily = ZStyle.num),
            cursorBrush = SolidColor(ZColor.Accent), keyboardOptions = KeyboardOptions(keyboardType = kb),
            modifier = Modifier.weight(1f).onFocusChanged { focused = it.isFocused },
            decorationBox = { inner -> Box { if (value.isEmpty()) Text(hint, color = ZColor.Muted.copy(alpha = 0.55f), fontSize = 16.sp, maxLines = 1); inner() } })
        if (trail != null) { Spacer(Modifier.width(4.dp)); Text(trail, color = ZColor.Muted, fontSize = 13.sp) }
    }
}


/** Bank names as people write them: "Union Bank OF" (cut off in the SMS) → "Union Bank of India", "Hdfc" → "HDFC". */
internal fun fullBankName(n: String): String =
    n.replace(Regex("(?i)^union bank of?$"), "Union Bank of India").replace(Regex("(?i)^hdfc$"), "HDFC Bank").replace(Regex("(?i)\\bhdfc\\b"), "HDFC")
        .replace(Regex("(?i)\\bicici\\b"), "ICICI").replace(Regex("(?i)\\bsbi\\b"), "SBI")

/** Dues that have no bill SMS of their own: each live autopay's next debit, and each loan's next EMI (a month after
 *  the last one). One already in [reminders] for the same name within 5 days is not added twice. */
internal fun impliedDues(ctx: android.content.Context, reminders: List<Reminder>, mandates: List<Mandate>, rows: List<Row>, today: String): List<Reminder> {
    val out = mutableListOf<Reminder>()
    fun known(name: String, date: String) = (reminders + out).any { r ->
        val a = (r.counterparty ?: "").lowercase(); val b = name.lowercase()
        val w = b.split(Regex("[^a-z0-9]+")).firstOrNull { it.length >= 3 } ?: b
        (a.contains(w) || b.contains(a.take(6).ifBlank { "\u0000" })) && kotlin.math.abs(Dates.daysBetween(r.dueDate, date)) <= 5 }
    fun rollFrom(d0: String, notBefore: String): String {
        var d = d0; var g = 0
        while (d < notBefore && g++ < 60) {
            val ym = Dates.shiftMonth(d.take(7), 1)
            d = ym + "-" + minOf(d0.substring(8, 10).toInt(), Dates.daysInMonth(ym)).toString().padStart(2, '0')
        }
        return d
    }
    mandates.filter { it.status == "active" || it.status == "scheduled" }.forEach { md ->
        val d = rollFrom(md.nextDate ?: return@forEach, today)
        if (!known(md.merchant, d)) out += Reminder("auto-${md.key}-$d", d, md.amount ?: 0.0, null, md.merchant, md.account, true, "autopay", "mandate")
    }
    val closed = Storage.closedLoans(ctx); val notLoans = LoanExtras.notLoans(ctx)
    findLoans(ctx, rows).filterKeys { it !in closed && it !in notLoans }.forEach { (name, rs) ->
        val debits = rs.filter { it.direction == Dir.DEBIT }.sortedByDescending { it.date }
        if (debits.isEmpty()) return@forEach
        val last = debits.first().date
        val next0 = Dates.shiftMonth(last.take(7), 1) + "-" + minOf(last.substring(8, 10).toInt(), Dates.daysInMonth(Dates.shiftMonth(last.take(7), 1))).toString().padStart(2, '0')
        // A loan that stopped more than two months ago is likely closed; don't invent an EMI for it.
        if (Dates.daysBetween(next0, today) > 40) return@forEach
        val emi = debits.take(3).map { it.amount }.sorted().let { it[it.size / 2] }
        if (!known(name, next0)) out += Reminder("loan-$name-$next0", next0, emi, null, name, debits.first().account, true, "EMI loan", "loan")
    }
    return out
}

/** Dues › Bills, laid out like the reference: the next 15 days as a line (Today, +5d, +10d, +15d ticks) with a dot per
 *  unpaid bill and the biggest ringed and named; then every bill in date order on one rail, paid ones marked "paid".
 *  Tapping a bill opens its sheet (Pay, I paid it / Not paid yet). Older months fold at the end. */
@Composable internal fun BillsTimeline(items: List<Reminder>, older: List<Reminder>, rows: List<Row>, isPaid: (Reminder) -> Boolean,
                                       onMark: (String, Boolean) -> Unit, onOpenRow: (Reminder) -> Boolean) {
    val today = Dates.today()
    var open by remember { mutableStateOf<Reminder?>(null) }
    var all by remember { mutableStateOf(false) }
    var showOlder by remember { mutableStateOf(false) }
    val end = Dates.shiftDays(today, 15)
    val soon = items.filter { !isPaid(it) && it.dueDate in today..end }.sortedBy { it.dueDate }
    val overdue = items.filter { !isPaid(it) && it.dueDate < today }
    Panel(soft = true) {
        Row(verticalAlignment = Alignment.Top) {
            Column(Modifier.weight(1f)) {
                Eyebrow(stringResource(R.string.next_15_days))
                Text(privateMoney(soon.sumOf { shownAmount(it, rows) }), color = ZColor.Ink, fontSize = 28.sp, fontWeight = FontWeight.SemiBold)
            }
            Column(horizontalAlignment = Alignment.End) {
                MutedText(plural(soon.size, "payment", "payments"), 13)
                if (overdue.isNotEmpty()) Text(stringResource(R.string.plus_overdue, overdue.size), color = ZColor.Ink, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
            }
        }
        if (soon.isEmpty()) { Spacer(Modifier.height(4.dp)); MutedText(stringResource(R.string.nothing_next_15), 12) }
        val sorted = items.sortedBy { it.dueDate }
        GroupHead(stringResource(R.string.today_label, prettyDay(today)).uppercase(), ZColor.Accent)
        val shown = if (all) sorted else sorted.take(4)
        val railColor = ZColor.Line
        Column(Modifier.fillMaxWidth().drawBehind {
            val x = 56.dp.toPx()
            if (size.height > 44.dp.toPx()) drawLine(railColor, androidx.compose.ui.geometry.Offset(x, 22.dp.toPx()), androidx.compose.ui.geometry.Offset(x, size.height - 22.dp.toPx()), 2.dp.toPx())
        }) {
            if (all && showOlder) older.sortedBy { it.dueDate }.forEach { r -> TickRow(r, rows, today, isPaid(r)) { if (!onOpenRow(r)) open = r } }
            shown.forEach { r -> TickRow(r, rows, today, isPaid(r)) { if (!onOpenRow(r)) open = r } }
        }
        if (sorted.size > 4) Text(if (all) stringResource(R.string.show_less) else stringResource(R.string.show_n_more_sum, sorted.size - 4, privateMoney(sorted.drop(4).filter { !isPaid(it) }.sumOf { shownAmount(it, rows) })),
            color = ZColor.Ink, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, textAlign = androidx.compose.ui.text.style.TextAlign.Center,
            modifier = Modifier.fillMaxWidth().padding(top = 8.dp).clip(zRound(14.dp)).background(ZColor.Tile).clickable { all = !all }.padding(11.dp))
        if (all && older.isNotEmpty()) Text(stringResource(R.string.earlier_months) + " · " + older.size + if (showOlder) " ⌃" else " ⌄",
            color = ZColor.Accent, fontSize = 13.sp, fontWeight = FontWeight.SemiBold,
            modifier = Modifier.padding(top = 10.dp).clip(zRound(8.dp)).clickable { showOlder = !showOlder }.padding(6.dp))
    }
    open?.let { r -> val pd = isPaid(r)
        DueSheet(r, rows, today, onDismiss = { open = null }, onPaid = { onMark(r.id, !pd); open = null }, onOpenDues = { open = null }, paid = pd) }
}

@Composable private fun TickRow(r: Reminder, rows: List<Row>, today: String, paid: Boolean, onClick: () -> Unit) {
    val days = Dates.daysBetween(today, r.dueDate)
    val t = dueType(r)
    val c = if (paid) ZColor.Income else typeColor(t)
    Row(Modifier.fillMaxWidth().clip(zRound(12.dp)).clickable { onClick() }.padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.width(40.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Text(r.dueDate.substring(8).trimStart('0'), color = ZColor.Ink, fontSize = 18.sp, fontWeight = FontWeight.SemiBold, lineHeight = 19.sp)
            MutedText(Dates.monthLong(r.dueDate.take(7)).take(3), 11)
        }
        Spacer(Modifier.width(8.dp))
        Box(Modifier.size(16.dp).clip(CircleShape).background(if (paid) c else ZColor.Card).border(3.dp, c, CircleShape))
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f)) {
            Text(dueName(r), color = if (paid) ZColor.Muted else ZColor.Ink, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            MutedText(typeWord(t) + (last4(r.account).takeIf { it.isNotEmpty() }?.let { " · •• $it" } ?: ""), 12, oneLine = true)
        }
        Spacer(Modifier.width(8.dp))
        Column(horizontalAlignment = Alignment.End) {
            val a = shownAmount(r, rows)
            if (a > 0) Text(privateMoney(a), color = if (paid) ZColor.Muted else ZColor.Ink, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
            else Text(stringResource(R.string.confirm_word), color = ZColor.Ink, fontSize = 12.sp, fontWeight = FontWeight.SemiBold,
                modifier = Modifier.clip(zRound(10.dp)).background(ZColor.WarnSoft).padding(horizontal = 8.dp, vertical = 3.dp))
            if (paid) Text(stringResource(R.string.paid_2), color = ZColor.Income, fontSize = 12.sp, fontWeight = FontWeight.SemiBold,
                modifier = Modifier.padding(top = 3.dp).clip(zRound(10.dp)).background(ZColor.IncomeSoft).padding(horizontal = 10.dp, vertical = 3.dp))
            else Text(when { days < 0 -> stringResource(R.string.overdue_word); days == 0 -> stringResource(R.string.today); else -> stringResource(R.string.in_days, days) },
                color = when { days < 0 -> ZColor.Ink; else -> ZColor.Accent }, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
        }
    }
}
