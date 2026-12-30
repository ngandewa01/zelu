package com.koolicream.zelu

// Revamp Home, top to bottom: month picker, spent so far with the pace line, Today, Next bill, Accounts, privacy line.
// Everything comes from AppState: rows, balances from SMS, reminders and the month picked.

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch

private object HomeIc {
    val Eye by lazy { PhIcon(phVec("EyeT", "M128,56C48,56,16,128,16,128s32,72,112,72,112-72,112-72S208,56,128,56Zm0,112a40,40,0,1,1,40-40A40,40,0,0,1,128,168Z"), phVec("EyeL", "M247.31,124.76c-.35-.79-8.82-19.58-27.65-38.41C194.57,61.26,162.88,48,128,48S61.43,61.26,36.34,86.35C17.51,105.18,9,124,8.69,124.76a8,8,0,0,0,0,6.5c.35.79,8.82,19.57,27.65,38.4C61.43,194.74,93.12,208,128,208s66.57-13.26,91.66-38.34c18.83-18.83,27.3-37.61,27.65-38.4A8,8,0,0,0,247.31,124.76ZM128,192c-30.78,0-57.67-11.19-79.93-33.25A133.47,133.47,0,0,1,25,128,133.33,133.33,0,0,1,48.07,97.25C70.33,75.19,97.22,64,128,64s57.67,11.19,79.93,33.25A133.46,133.46,0,0,1,231.05,128C223.84,141.46,192.43,192,128,192Zm0-112a48,48,0,1,0,48,48A48.05,48.05,0,0,0,128,80Zm0,80a32,32,0,1,1,32-32A32,32,0,0,1,128,160Z")) }
    val Dots by lazy { PhIcon(phVec("DotsT", "M176,32V224a16,16,0,0,1-16,16H96a16,16,0,0,1-16-16V32A16,16,0,0,1,96,16h64A16,16,0,0,1,176,32Z"), phVec("DotsL", "M140,128a12,12,0,1,1-12-12A12,12,0,0,1,140,128ZM128,72a12,12,0,1,0-12-12A12,12,0,0,0,128,72Zm0,112a12,12,0,1,0,12,12A12,12,0,0,0,128,184Z")) }
    val Info by lazy { PhIcon(phVec("InfoT", "M224,128a96,96,0,1,1-96-96A96,96,0,0,1,224,128Z"), phVec("InfoL", "M144,176a8,8,0,0,1-8,8,16,16,0,0,1-16-16V128a8,8,0,0,1,0-16,16,16,0,0,1,16,16v40A8,8,0,0,1,144,176Zm88-48A104,104,0,1,1,128,24,104.11,104.11,0,0,1,232,128Zm-16,0a88,88,0,1,0-88,88A88.1,88.1,0,0,0,216,128ZM124,96a12,12,0,1,0-12-12A12,12,0,0,0,124,96Z")) }
    val Lightning by lazy { PhIcon(phVec("LightningT", "M96,240l16-80L48,136,160,16,144,96l64,24Z"), phVec("LightningL", "M215.79,118.17a8,8,0,0,0-5-5.66L153.18,90.9l14.66-73.33a8,8,0,0,0-13.69-7l-112,120a8,8,0,0,0,3,13l57.63,21.61L88.16,238.43a8,8,0,0,0,13.69,7l112-120A8,8,0,0,0,215.79,118.17ZM109.37,214l10.47-52.38a8,8,0,0,0-5-9.06L62,132.71l84.62-90.66L136.16,94.43a8,8,0,0,0,5,9.06l52.8,19.8Z")) }
    val UpRight by lazy { PhIcon(phVec("UpRightT", "M192,64V168L88,64Z"), phVec("UpRightL", "M192,56H88a8,8,0,0,0-5.66,13.66L128.69,116,58.34,186.34a8,8,0,0,0,11.32,11.32L140,127.31l46.34,46.35A8,8,0,0,0,200,168V64A8,8,0,0,0,192,56Zm-8,92.69-38.34-38.34h0L107.31,72H184Z")) }
    val CaretDown by lazy { PhIcon(phVec("CaretDownT", "M208,96l-80,80L48,96Z"), phVec("CaretDownL", "M215.39,92.94A8,8,0,0,0,208,88H48a8,8,0,0,0-5.66,13.66l80,80a8,8,0,0,0,11.32,0l80-80A8,8,0,0,0,215.39,92.94ZM128,164.69,67.31,104H188.69Z")) }
    val Chat by lazy { PhIcon(phVec("ChatT", "M224,128A96,96,0,0,1,79.93,211.11h0L42.54,223.58a8,8,0,0,1-10.12-10.12l12.47-37.39h0A96,96,0,1,1,224,128Z"), phVec("ChatL", "M144,140a12,12,0,1,1-12-12A12,12,0,0,1,144,140Zm-56-12a12,12,0,1,0,12,12A12,12,0,0,0,88,128Zm88,0a12,12,0,1,0,12,12A12,12,0,0,0,176,128Zm56,0A104,104,0,0,1,79.12,219.82L45.07,231.17a16,16,0,0,1-20.24-20.24l11.35-34.05A104,104,0,1,1,232,128Zm-16,0A88,88,0,1,0,51.81,172.06a8,8,0,0,1,.66,6.54L40,216,77.4,203.53a7.85,7.85,0,0,1,2.53-.42,8,8,0,0,1,4,1.08A88,88,0,0,0,216,128Z")) }
    val X by lazy { PhIcon(phVec("XT", "M208,48V208H48V48Z"), phVec("XL", "M205.66,194.34a8,8,0,0,1-11.32,11.32L128,139.31,61.66,205.66a8,8,0,0,1-11.32-11.32L116.69,128,50.34,61.66A8,8,0,0,1,61.66,50.34L128,116.69l66.34-66.35a8,8,0,0,1,11.32,11.32L139.31,128Z")) }
    val Lock by lazy { PhIcon(phVec("LockT", "M216,96V208a8,8,0,0,1-8,8H48a8,8,0,0,1-8-8V96a8,8,0,0,1,8-8H208A8,8,0,0,1,216,96Z"), phVec("LockL", "M208,80H176V56a48,48,0,0,0-96,0V80H48A16,16,0,0,0,32,96V208a16,16,0,0,0,16,16H208a16,16,0,0,0,16-16V96A16,16,0,0,0,208,80ZM96,56a32,32,0,0,1,64,0V80H96ZM208,208H48V96H208V208Zm-68-56a12,12,0,1,1-12-12A12,12,0,0,1,140,152Z")) }
}

private val tnum = TextStyle(fontFeatureSettings = "tnum")
@Composable private fun gold() = Color(if (ZTheme.dark) 0xFFD4B06A else 0xFFC8A04E)

@Composable private fun Duo(ic: PhIcon, size: Dp, tint: Color, tone: Color = tint) = Box(Modifier.size(size)) {
    Icon(ic.tone, null, Modifier.fillMaxSize(), tint = tone.copy(alpha = 0.2f))
    Icon(ic.line, null, Modifier.fillMaxSize(), tint = tint)
}

private fun Modifier.homeCard(r: Dp = 24.dp) = this.shadow(3.dp, RoundedCornerShape(r), ambientColor = Color(0x14141414), spotColor = Color(0x14141414))
    .clip(RoundedCornerShape(r))

/** One bank account shown on Home. [balance] is the SMS balance moved on by payments since; null when no SMS said one. */
private class HomeAcct(val key: String, val balance: Double?, val updated: Long, val spent: Double)

@Composable internal fun RevampHome(s: AppState) = with(s) {
    val today = Dates.today()
    // Home follows the period picked at the top: a month shows its line and pace; 3 months, a year or a custom range
    // show what was spent in that range (the line and the pace are for one month only).
    val byMonth = period == "month"
    val live = byMonth && month == Dates.todayMonth()
    val (from, to) = Analytics.range(Analytics.Filter(period, month, customFrom, customTo, "All", "all", "All"))
    val inMonth = remember(rows, from, to) { rows.filter { it.date in from..to } }
    val spent = remember(inMonth) { Analytics.summarize(inMonth).spent }
    val ctx = LocalContext.current

    UpdateBanner()   // a newer version on Play, and what first launch left for later
    SetupCards()
    PeriodPicker(s)
    if (!live) BackToNow(s)
    val prefs = remember { ctx.getSharedPreferences("revamp_home", android.content.Context.MODE_PRIVATE) }
    var smsCardOff by remember { mutableStateOf(prefs.getBoolean("sms_card_off", false)) }
    fun hideSmsCard() { smsCardOff = true; prefs.edit().putBoolean("sms_card_off", true).apply() }
    val smsAsk = androidx.activity.compose.rememberLauncherForActivityResult(
        androidx.activity.result.contract.ActivityResultContracts.RequestMultiplePermissions()) { res ->
        if (res[android.Manifest.permission.READ_SMS] == true && res[android.Manifest.permission.RECEIVE_SMS] == true) { smsOk = true; rescan() }
    }
    val askSms = { smsAsk.launch(arrayOf(android.Manifest.permission.READ_SMS, android.Manifest.permission.RECEIVE_SMS)) }
    val byHand = remember(rows) { rows.any { it.account == "manual" || it.id.startsWith("cash-") } }

    // Spent so far, and the month as one line: spent (solid), heading (dotted), budget (dashed), today's dot in gold.
    Text(when {
        live -> "Spent so far"
        byMonth -> "Spent in " + Dates.monthLong(month).substringBefore(' ')
        period == "week" -> "Spent in the last 7 days"
        period == "3m" -> "Spent in the last 3 months"
        period == "6m" -> "Spent in the last 6 months"
        period == "year" -> "Spent in " + Dates.today().take(4)
        period == "all" -> "Spent, all time"
        else -> "Spent " + dayMonth(from) + " – " + dayMonth(to)
    }, color = ZColor.Ink, fontSize = 16.sp,
        modifier = Modifier.padding(top = 8.dp))
    Text(if (Privacy.hideBalance) Privacy.MASK else money(spent), color = ZColor.Ink, fontSize = 48.sp, fontWeight = FontWeight.SemiBold,
        letterSpacing = (-1.5).sp, style = tnum, maxLines = 1)
    if (!smsOk && spent <= 0) Text("Payments you add show here.", color = ZColor.Muted, fontSize = 14.sp)
    // Pace line, only against a budget you set: over it, or the day this pace crosses it.
    val dayPace = MonthCycle.dayIndex(month, today).coerceAtLeast(1)
    val hideAmt = Privacy.hideBalance
    val paceText = when {
        !byMonth || monthlyBudget <= 0 || spent <= 0 -> null
        hideAmt -> if (spent > monthlyBudget) "Over budget" else null
        spent > monthlyBudget -> money(spent - monthlyBudget) + " over budget"
        live && spent / dayPace * MonthCycle.length(month) > monthlyBudget -> {
            val d = kotlin.math.ceil(monthlyBudget / (spent / dayPace)).toInt().coerceIn(dayPace, MonthCycle.length(month))
            "On track to cross " + shortMoney(monthlyBudget) + " on " + dayMonth(MonthCycle.dateAt(month, d))
        }
        else -> null
    }
    if (paceText != null) Text(paceText, color = if (spent > monthlyBudget) ZColor.Warn else ZColor.Muted, fontSize = 14.sp,
        fontWeight = FontWeight.SemiBold, style = tnum, modifier = Modifier.padding(top = 4.dp))
    if (!smsOk && !byHand && !smsCardOff) SmsCard("Add payments automatically", askSms, onNotNow = { hideSmsCard() }, onClose = null)
    val dim = MonthCycle.length(month)
    val untilDay = if (live) MonthCycle.dayIndex(month, today) else dim
    val running = remember(inMonth, untilDay) {
        val per = DoubleArray(dim + 1)
        inMonth.filter { it.kind == Kind.EXPENSE }.forEach { per[MonthCycle.dayIndex(month, it.date).coerceIn(1, dim)] += it.amount }
        var acc = 0.0; (1..untilDay).map { acc += per[it]; acc }
    }
    // Open bills, as Bills shows them: a bill more than 30 days past its date is let go there, so Home lets go of it too.
    val openBills = remember(reminders, reminderState, rows) {
        val auto = autoSettledReminders(reminders, rows)
        val cut = Dates.shiftDays(today, -30)
        reminders.filter { !(reminderState[it.id] ?: (it.done || it.id in auto)) && it.dueDate >= cut }.sortedBy { it.dueDate }
    }
    val forecast by produceState(0.0, rows, month, spent, openBills) {
        value = if (!live || spent <= 0) 0.0 else kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) {
            val bills = openBills.filter { it.dueDate in from..to && it.minAmount == null }.sumOf { it.amount }
            Forecast.estimate(rows, month, today, java.util.Calendar.getInstance().get(java.util.Calendar.HOUR_OF_DAY), spent, bills,
                openBills.mapNotNull { it.counterparty })?.let { Forecast.round(it.estimate, Forecast.step(it)) } ?: 0.0
        }
    }
    if (spent > 0 && byMonth && !hideAmt) {
        Spacer(Modifier.height(16.dp))
        SpendLine(running, dim, untilDay, forecast, monthlyBudget, ZColor.Ink, ZColor.Ink, ZColor.Muted, ZColor.Line, month, live, emptyList(),
            { d -> dayMonth(MonthCycle.dateAt(month, d)) }, {}, { budgetDlg = true },
            tickLabel = { d -> dayMonth(MonthCycle.dateAt(month, d)) }, dot = gold())
    }

    // Today: the day's payments on a time rail.
    val todayRows = remember(rows, today) {
        rows.filter { it.date == today && (it.kind == Kind.EXPENSE || it.kind == Kind.INCOME || it.kind == Kind.REFUND) }.newestFirst()
    }
    if (!smsOk && todayRows.isEmpty()) {
        SectionTitle("Today", null, {})
        Column(Modifier.fillMaxWidth().homeCard().background(ZColor.Card).padding(16.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Text("Nothing added today.", color = ZColor.Muted, fontSize = 14.sp)
            Spacer(Modifier.height(12.dp))
            Row(Modifier.heightIn(min = 48.dp).clip(CircleShape).background(ZColor.Ink).clickable { addNew = true }.padding(horizontal = 20.dp),
                verticalAlignment = Alignment.CenterVertically) {
                Text("+  Add a payment", color = ZColor.Card, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
            }
        }
    } else RecentSection(todayRows.mapIndexed { i, r ->
        RecentPay(i.toLong(), r.counterparty?.takeIf { it.isNotBlank() } ?: catName(r.category), catName(r.category), r.amount, TxnTime.label(r),
            TxnTime.secondsOf(r).coerceAtLeast(0) / 60, unsorted = r.category == "Unknown", received = r.direction == Dir.CREDIT)
    }, onPayment = { p -> todayRows.getOrNull(p.id.toInt())?.let { detailRow = it } },
        onSeeAll = { view = Tab.PAYEES })

    // Next bill: the most urgent one still open.
    openBills.firstOrNull()?.let { b -> NextBill(b, rows, today) { view = Tab.DUES } }

    if (!smsOk && byHand && !smsCardOff) SmsCard("Fill in the rest automatically", askSms, onNotNow = null, onClose = { hideSmsCard() })

    AccountsBlock(s, inMonth, ctx)

    Row(Modifier.fillMaxWidth().padding(top = 32.dp), horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
        Duo(HomeIc.Lock, 16.dp, ZColor.Muted)
        Spacer(Modifier.width(8.dp))
        Text("Everything stays on this phone.", color = ZColor.Muted, fontSize = 13.sp)
    }
}

// PeriodPicker has no way back to this month, so Home keeps the chip.
@Composable private fun BackToNow(s: AppState) = with(s) {
    Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
        val now = Dates.todayMonth()
        Text("Back to " + Dates.monthLong(now).substringBefore(' '), color = ZColor.Ink, fontSize = 14.sp, fontWeight = FontWeight.SemiBold,
            modifier = Modifier.heightIn(min = 48.dp).padding(vertical = 4.dp).clip(CircleShape).background(ZColor.Card)
                .clickable { month = now; daySel = 0 }.padding(horizontal = 16.dp, vertical = 10.dp))
    }
}

@Composable private fun SmsCard(title: String, onAllow: () -> Unit, onNotNow: (() -> Unit)?, onClose: (() -> Unit)?) {
    Spacer(Modifier.height(24.dp))
    Column(Modifier.fillMaxWidth().homeCard().background(ZColor.Card).padding(16.dp)) {
        Row(verticalAlignment = Alignment.Top) {
            Box(Modifier.size(40.dp).clip(RoundedCornerShape(12.dp)).background(gold().copy(alpha = 0.15f)), contentAlignment = Alignment.Center) {
                Duo(HomeIc.Chat, 22.dp, ZColor.Ink, gold())
            }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(title, color = ZColor.Ink, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
                Text("Zelu can read bank SMS on this phone to add payments for you. Nothing leaves your phone.", color = ZColor.Muted, fontSize = 13.sp,
                    modifier = Modifier.padding(top = 4.dp))
            }
            if (onClose != null) Box(Modifier.size(48.dp).clip(CircleShape).clickable(onClick = onClose).buttonLabel("Not now"),
                contentAlignment = Alignment.Center) { Duo(HomeIc.X, 18.dp, ZColor.Muted) }
        }
        Row(Modifier.padding(top = 16.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.heightIn(min = 48.dp).clip(CircleShape).background(ZColor.Ink).clickable(onClick = onAllow).padding(horizontal = 20.dp),
                contentAlignment = Alignment.Center) { Text("Allow SMS", color = ZColor.Card, fontSize = 15.sp, fontWeight = FontWeight.SemiBold) }
            if (onNotNow != null) {
                Spacer(Modifier.width(8.dp))
                Box(Modifier.heightIn(min = 48.dp).clip(CircleShape).clickable(onClick = onNotNow).padding(horizontal = 16.dp),
                    contentAlignment = Alignment.Center) { Text("Not now", color = ZColor.Ink, fontSize = 15.sp, fontWeight = FontWeight.SemiBold) }
            }
        }
    }
}

@Composable private fun NextBill(b: Reminder, rows: List<Row>, today: String, onOpen: () -> Unit) {
    SectionTitle("Next bill", "All bills", onOpen)
    val days = Dates.daysBetween(today, b.dueDate)
    val name = b.counterparty?.takeIf { it.isNotBlank() } ?: b.account
    val cat = remember(name, rows) { rows.firstOrNull { it.counterparty == name }?.category }
    val icon = cat?.let { PhMore.forCategory(it) } ?: if (Regex("(?i)electric|power|bescom|tneb|msedcl").containsMatchIn(name)) HomeIc.Lightning else PhMore.Receipt
    val tint = cat?.let { catColor(it) } ?: gold()
    val whenText = when {
        days < 0 -> "Overdue · due " + dayMonth(b.dueDate); days == 0 -> "Due today"; days == 1 -> "Due tomorrow"
        else -> "Due in $days days · " + dayMonth(b.dueDate)
    }
    Row(Modifier.fillMaxWidth().homeCard().background(ZColor.Card).clickable(onClick = onOpen).padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
        PhTile(icon, tint, PhMove.POP, play = b.id, tileSize = 44.dp, iconSize = 22.dp, corner = 12.dp)
        Spacer(Modifier.width(16.dp))
        Column(Modifier.weight(1f)) {
            Text(name, color = ZColor.Ink, fontSize = 16.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(whenText, color = if (days < 0) ZColor.Warn else ZColor.Muted, fontSize = 13.sp, fontWeight = if (days < 0) FontWeight.SemiBold else FontWeight.Normal)
        }
        Spacer(Modifier.width(8.dp))
        Text(if (Privacy.hideBalance) Privacy.MASK else money(b.amount), color = ZColor.Ink, fontSize = 16.sp, fontWeight = FontWeight.SemiBold, style = tnum)
    }
}

@Composable private fun SectionTitle(title: String, link: String?, onLink: () -> Unit, extra: (@Composable () -> Unit)? = null) {
    Row(Modifier.fillMaxWidth().padding(start = 4.dp, top = 32.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(title, color = ZColor.Ink, fontSize = 18.sp, letterSpacing = (-0.45).sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
        extra?.invoke()
        if (link != null) Box(Modifier.heightIn(min = 48.dp).clip(RoundedCornerShape(12.dp)).clickable(onClick = onLink).padding(horizontal = 4.dp),
            contentAlignment = Alignment.Center) { Text(link, color = ZColor.Ink, fontSize = 14.sp, fontWeight = FontWeight.SemiBold) }
    }
}

// Bank accounts only: cards and loans live on Bills. Same accounts as old Home: balances from SMS plus accounts with spending,
// minus cards, debit cards, deposits, loans and the ones you hid.
@Composable private fun AccountsBlock(s: AppState, inMonth: List<Row>, ctx: android.content.Context) = with(s) {
    var hidden by remember { mutableStateOf(Storage.hiddenAccounts(ctx)) }
    val accts = remember(rows, balances, registry, hidden, inMonth) {
        val spentBy = inMonth.filter { it.kind == Kind.EXPENSE }.groupBy { it.account }.mapValues { e -> e.value.rupees() }
        (balances.keys + spentBy.keys).distinct().filter { a ->
            a.isNotBlank() && a != "manual" && a !in hidden && AccountBook.guessType(a) == "savings" &&
                registry[a]?.second.let { it == null || it == "" || it == "savings" || it == "debit" || it == "other" }
        }.map { a -> HomeAcct(a, balances[a]?.let { Analytics.estimateBalance(a, it, rows).balance }, balances[a]?.second ?: 0L, spentBy[a] ?: 0.0) }
            .sortedByDescending { it.balance ?: -1.0 }
    }
    val hide = Privacy.hideBalance
    var balFor by remember { mutableStateOf<String?>(null) }
    balFor?.let { k -> BalanceSheet(s, k, accts.map { it.key }) { balFor = null; hidden = Storage.hiddenAccounts(ctx) } }
    if (accts.isEmpty()) {
        // No bank account known yet (no SMS): the card from the design, where you type a balance once.
        SectionTitle("Accounts", null, {})
        AddBalanceCard { balFor = "" }
        return@with
    }
    SectionTitle("Accounts", null, {}) {
        Box(Modifier.size(48.dp).clip(CircleShape).clickable { Privacy.setBalance(ctx, !hide) }.buttonLabel(if (hide) "Show amounts" else "Hide amounts"),
            contentAlignment = Alignment.Center) { Duo(if (hide) PhMore.EyeSlash else HomeIc.Eye, 22.dp, ZColor.Ink) }
    }
    val total = accts.mapNotNull { it.balance }
    if (total.isNotEmpty()) {
        Text("In your accounts", color = ZColor.Muted, fontSize = 13.sp, modifier = Modifier.padding(start = 4.dp))
        Text(if (hide) Privacy.MASK else money(total.sum()), color = ZColor.Ink, fontSize = 28.sp, fontWeight = FontWeight.SemiBold, style = tnum,
            modifier = Modifier.padding(start = 4.dp, bottom = 8.dp))
    }
    if (total.isEmpty()) {
        AddBalanceCard { balFor = accts.first().key }
        return@with
    }
    // Swiped sideways; shaped like an ID card. The row runs to the screen edges so the next card peeks in.
    Row(Modifier.horizontalScroll(rememberScrollState()).padding(vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        accts.forEach { a -> AccountCard(a, hide, { open(Page.Account(a.key)) }) { Storage.setAccountHidden(ctx, a.key, true); hidden = Storage.hiddenAccounts(ctx) } }
    }
    Text("Cards and loans are in Bills", color = ZColor.Ink, fontSize = 14.sp, fontWeight = FontWeight.SemiBold,
        style = TextStyle(textDecoration = androidx.compose.ui.text.style.TextDecoration.Underline),
        modifier = Modifier.heightIn(min = 48.dp).clip(RoundedCornerShape(8.dp)).clickable { view = Tab.DUES }.padding(horizontal = 4.dp, vertical = 14.dp))
}

@Composable private fun AccountCard(a: HomeAcct, hide: Boolean, onOpen: () -> Unit, onHide: () -> Unit) {
    var menu by remember { mutableStateOf(false) }
    var info by remember { mutableStateOf(false) }
    val num = AccountBook.numberOf(a.key)
    val type = if (a.key.contains(" DC ")) "Debit" else "Savings"
    Column {
        Column(Modifier.width(256.dp).aspectRatio(1.586f).homeCard().background(ZColor.Card).clickable(onClick = onOpen)
            .padding(start = 18.dp, end = 12.dp, top = 12.dp, bottom = 16.dp), verticalArrangement = Arrangement.SpaceBetween) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(40.dp).clip(CircleShape).background(Color.White), contentAlignment = Alignment.Center) {
                    val logo = bankLogoRes(a.key)
                    if (logo != null) Image(painterResource(logo), null, Modifier.size(32.dp)) else BankMark(a.key)
                }
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(AccountBook.bankOf(a.key) ?: AccountBook.displayName(a.key), color = ZColor.Ink, fontSize = 16.sp, fontWeight = FontWeight.Bold,
                        maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(type + (num?.let { " •• $it" } ?: ""), color = ZColor.Muted, fontSize = 13.sp, style = tnum, maxLines = 1)
                }
                Box {
                    Box(Modifier.size(48.dp).clip(CircleShape).clickable { menu = true }.buttonLabel("More for this account"), contentAlignment = Alignment.Center) {
                        Box(Modifier.size(40.dp).clip(CircleShape).background(ZColor.Ink.copy(alpha = 0.06f)), contentAlignment = Alignment.Center) { Duo(HomeIc.Dots, 20.dp, ZColor.Ink) }
                    }
                    DropdownMenu(menu, { menu = false }) {
                        DropdownMenuItem({ Text("Open account") }, { menu = false; onOpen() })
                        DropdownMenuItem({ Text("Hide from Home") }, { menu = false; onHide() })
                    }
                }
            }
            Column {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Balance today", color = ZColor.Muted, fontSize = 13.sp)
                    if (a.balance != null) {
                        Spacer(Modifier.width(8.dp))
                        Text("Estimate", color = if (ZTheme.dark) Color(0xFFE9D29E) else Color(0xFF6E5420), fontSize = 12.sp, fontWeight = FontWeight.SemiBold,
                            maxLines = 1, softWrap = false,
                            modifier = Modifier.clip(RoundedCornerShape(8.dp)).background(gold().copy(alpha = 0.2f)).padding(horizontal = 8.dp, vertical = 2.dp))
                        Spacer(Modifier.weight(1f))
                        Box(Modifier.size(32.dp).clip(CircleShape).clickable { info = !info }.buttonLabel("Where this balance comes from"),
                            contentAlignment = Alignment.Center) { Duo(HomeIc.Info, 16.dp, ZColor.Muted) }
                    }
                }
                FitText(when { a.balance == null -> "—"; hide -> Privacy.MASK; else -> "≈ " + money(a.balance) }, ZColor.Ink,
                    26.sp, fontWeight = FontWeight.SemiBold, style = tnum, minScale = 0.45f)
                Row(Modifier.padding(top = 2.dp), verticalAlignment = Alignment.CenterVertically) {
                    Duo(HomeIc.UpRight, 14.dp, gold())
                    Spacer(Modifier.width(4.dp))
                    Text((if (hide) Privacy.MASK else money(a.spent)) + " spent this month", color = ZColor.Muted, fontSize = 13.sp, style = tnum, maxLines = 1,
                        overflow = TextOverflow.Ellipsis)
                }
            }
        }
        if (info && a.updated > 0) Text("Updated from SMS · " + dayMonth(Dates.fmtMs(a.updated)), color = ZColor.Muted, fontSize = 12.sp,
            modifier = Modifier.padding(start = 18.dp, top = 8.dp))
    }
}

@Composable private fun AddBalanceCard(onAdd: () -> Unit) =
    Row(Modifier.fillMaxWidth().homeCard().background(ZColor.Card).padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
        Duo(PhMore.Bank, 24.dp, ZColor.Ink, gold())
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text("Add your bank balance", color = ZColor.Ink, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
            Text("Type it in once. Zelu takes off what you add as payments.", color = ZColor.Muted, fontSize = 13.sp)
        }
        Spacer(Modifier.width(8.dp))
        Box(Modifier.heightIn(min = 48.dp).clip(CircleShape).background(ZColor.Ink).clickable(onClick = onAdd).padding(horizontal = 18.dp),
            contentAlignment = Alignment.Center) { Text("Add", color = ZColor.Card, fontSize = 15.sp, fontWeight = FontWeight.SemiBold) }
    }

/**
 * Type a bank balance: which account (a known one, or a name you type) and the amount on a keypad. Kept as the
 * account's balance today; payments after it are taken off, as with a balance read from SMS.
 */
@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable private fun BalanceSheet(s: AppState, start: String, known: List<String>, onDone: () -> Unit) {
    val ctx = LocalContext.current
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    var name by remember { mutableStateOf(start) }
    var amt by remember { mutableStateOf("") }
    ZSheet(onDone) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp).padding(bottom = 16.dp)) {
            Text("Bank balance", color = ZColor.Ink, fontSize = 20.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(vertical = 8.dp))
            if (known.isNotEmpty()) Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                known.forEach { k ->
                    Text(AccountBook.displayName(k).ifBlank { k }, color = if (k == name) ZColor.Paper else ZColor.Ink, fontSize = 14.sp, fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.heightIn(min = 40.dp).clip(CircleShape).background(if (k == name) ZColor.Ink else ZColor.Paper).clickable { name = k }.padding(horizontal = 14.dp, vertical = 10.dp))
                }
            }
            if (known.isEmpty() || name !in known) Row(Modifier.fillMaxWidth().padding(top = 8.dp).heightIn(min = 48.dp).clip(RoundedCornerShape(14.dp)).background(ZColor.Paper)
                .padding(horizontal = 14.dp), verticalAlignment = Alignment.CenterVertically) {
                androidx.compose.foundation.text.BasicTextField(name, { name = it.take(30) }, singleLine = true, textStyle = TextStyle(color = ZColor.Ink, fontSize = 15.sp),
                    cursorBrush = androidx.compose.ui.graphics.SolidColor(ZColor.Ink), modifier = Modifier.weight(1f),
                    decorationBox = { inner -> if (name.isEmpty()) Text("Bank name, like HDFC savings", color = ZColor.Muted, fontSize = 15.sp); inner() })
            }
            FitText("₹" + (if (amt.isEmpty()) "0" else amt), if (amt.isEmpty()) ZColor.Muted else ZColor.Ink, 44.sp, fontWeight = FontWeight.Bold,
                textAlign = androidx.compose.ui.text.style.TextAlign.Center, modifier = Modifier.fillMaxWidth().padding(vertical = 16.dp))
            listOf("123", "456", "789", ".0<").forEach { line ->
                Row(Modifier.fillMaxWidth().padding(bottom = 6.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    line.forEach { k ->
                        Box(Modifier.weight(1f).height(52.dp).clip(RoundedCornerShape(14.dp)).background(ZColor.Paper).clickable { amt = AmountCalc.key(amt, k) }
                            .buttonLabel(if (k == '<') "Delete" else "$k"), contentAlignment = Alignment.Center) {
                            Text(if (k == '<') "⌫" else "$k", color = ZColor.Ink, fontSize = 22.sp, fontWeight = FontWeight.SemiBold)
                        }
                    }
                }
            }
            val a = amt.toDoubleOrNull() ?: 0.0
            PrimaryButton("Save balance", a > 0 && name.isNotBlank(), Modifier.padding(top = 10.dp)) {
                val key = name.trim()
                scope.launch {
                    kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { Storage.saveTypedBalance(ctx, key, a) }
                    s.reload(); onDone()
                }
            }
        }
    }
}
