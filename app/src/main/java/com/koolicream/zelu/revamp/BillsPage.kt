package com.koolicream.zelu

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/* Revamp Bills tab (mock "#bills"): focus card, credit-card stack, loans, next 30 days, paid this month. */

private object PhB {
    val Plus by lazy { PhIcon(phVec("PlusT", "M216,56V200a16,16,0,0,1-16,16H56a16,16,0,0,1-16-16V56A16,16,0,0,1,56,40H200A16,16,0,0,1,216,56Z"), phVec("PlusL", "M224,128a8,8,0,0,1-8,8H136v80a8,8,0,0,1-16,0V136H40a8,8,0,0,1,0-16h80V40a8,8,0,0,1,16,0v80h80A8,8,0,0,1,224,128Z")) }
    val Check by lazy { PhIcon(phVec("CheckT", "M232,56V200a16,16,0,0,1-16,16H40a16,16,0,0,1-16-16V56A16,16,0,0,1,40,40H216A16,16,0,0,1,232,56Z"), phVec("CheckL", "M205.66,85.66l-96,96a8,8,0,0,1-11.32,0l-40-40a8,8,0,0,1,11.32-11.32L104,164.69l90.34-90.35a8,8,0,0,1,11.32,11.32Z")) }
    val Chat by lazy { PhIcon(phVec("ChatT", "M224,128A96,96,0,0,1,79.93,211.11h0L42.54,223.58a8,8,0,0,1-10.12-10.12l12.47-37.39h0A96,96,0,1,1,224,128Z"), phVec("ChatL", "M128,24A104,104,0,0,0,36.18,176.88L24.83,210.93a16,16,0,0,0,20.24,20.24l34.05-11.35A104,104,0,1,0,128,24Zm0,192a87.87,87.87,0,0,1-44.06-11.81,8,8,0,0,0-4-1.08,7.85,7.85,0,0,0-2.53.42L40,216,52.47,178.6a8,8,0,0,0-.66-6.54A88,88,0,1,1,128,216Zm40-104a8,8,0,0,1-8,8H96a8,8,0,0,1,0-16h64A8,8,0,0,1,168,112Zm0,32a8,8,0,0,1-8,8H96a8,8,0,0,1,0-16h64A8,8,0,0,1,168,144Z")) }
    val Repeat by lazy { PhIcon(phVec("RepeatT", "M224,64v64a64,64,0,0,1-64,64H32V128A64,64,0,0,1,96,64Z"), phVec("RepeatL", "M24,128A72.08,72.08,0,0,1,96,56H204.69L194.34,45.66a8,8,0,0,1,11.32-11.32l24,24a8,8,0,0,1,0,11.32l-24,24a8,8,0,0,1-11.32-11.32L204.69,72H96a56.06,56.06,0,0,0-56,56,8,8,0,0,1-16,0Zm200-8a8,8,0,0,0-8,8,56.06,56.06,0,0,1-56,56H51.31l10.35-10.34a8,8,0,0,0-11.32-11.32l-24,24a8,8,0,0,0,0,11.32l24,24a8,8,0,0,0,11.32-11.32L51.31,200H160a72.08,72.08,0,0,0,72-72A8,8,0,0,0,224,120Z")) }
}

private val MONTH_FULL = listOf("January", "February", "March", "April", "May", "June", "July", "August", "September", "October", "November", "December")
private fun isCardAcct(a: String) = a.contains(" CC ") || a.startsWith("CC ") || a.endsWith(" CC")

@Composable private fun Ic(icon: PhIcon, size: Int = 20, tint: Color = ZColor.Ink) = Box(Modifier.size(size.dp)) {
    Icon(icon.tone, null, tint = tint.copy(alpha = 0.2f), modifier = Modifier.size(size.dp)); Icon(icon.line, null, tint = tint, modifier = Modifier.size(size.dp))
}

/** "Due tomorrow", "Overdue · due 18 Dec" … */
private fun whenText(due: String, today: String, sms: Boolean): String {
    val k = Dates.daysBetween(today, due)
    return when { k < 0 -> (if (sms) "Overdue · due " else "Due ") + prettyDay(due); k == 0 -> "Due today"; k == 1 -> "Due tomorrow"; k == 2 -> "Due in 2 days"; else -> "Due " + prettyDay(due) }
}

/** The bill's mark: the bank's own logo when the app has it, else a Phosphor icon by kind. */
@Composable private fun BillMark(r: Reminder, size: Int = 44) {
    val name = r.counterparty.orEmpty()
    // A brand's own logo first (Netflix, JioHotstar, Airtel...), as Payments and the bill picker show it, then the bank's.
    payLogoFor(name)?.let { pay ->
        Box(Modifier.size(size.dp).clip(zRound(12.dp)).background(Color.White), contentAlignment = Alignment.Center) {
            androidx.compose.foundation.Image(painterResource(pay), null, Modifier.fillMaxSize(), contentScale = androidx.compose.ui.layout.ContentScale.Crop)
        }
        return
    }
    BrandLogos.forName(name)?.let { BrandTile(it, size.dp); return }
    val logo = bankLogoRes(r.counterparty ?: r.account) ?: bankLogoRes(r.account)
    Box(Modifier.size(size.dp).clip(zRound(12.dp)).background(if (logo != null) Color.White else ZColor.Tile), contentAlignment = Alignment.Center) {
        if (logo != null) androidx.compose.foundation.Image(painterResource(logo), null, Modifier.size((size * 0.6f).dp))
        else Ic(when (dueType(r)) { DueType.EMI -> PhMore.Bank; DueType.CARD -> PhMore.CreditCard; DueType.AUTOPAY -> PhMore.ArrowsClockwise; DueType.BILL -> PhMore.Receipt }, size / 2)
    }
}

@Composable private fun Pri(text: String, modifier: Modifier = Modifier, onClick: () -> Unit) =
    Box(modifier.heightIn(min = 48.dp).clip(zRound(24.dp)).background(ZColor.Ink).clickable { onClick() }.padding(horizontal = 20.dp), contentAlignment = Alignment.Center) {
        Text(text, color = ZColor.Paper, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
    }

@Composable private fun Sec(text: String, modifier: Modifier = Modifier, onClick: () -> Unit) =
    Box(modifier.heightIn(min = 48.dp).clip(zRound(24.dp)).border(1.dp, ZColor.Line, zRound(24.dp)).clickable { onClick() }.padding(horizontal = 20.dp), contentAlignment = Alignment.Center) {
        Text(text, color = ZColor.Ink, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
    }

@Composable private fun LinkBtn(text: String, onClick: () -> Unit) =
    Text(text, color = ZColor.Ink, fontSize = 13.sp, fontWeight = FontWeight.SemiBold,
        modifier = Modifier.heightIn(min = 48.dp).clip(zRound(24.dp)).clickable { onClick() }.padding(horizontal = 8.dp, vertical = 15.dp))

@Composable private fun SecHead(t: String) =
    Text(t, color = ZColor.Ink, fontSize = 17.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(top = 32.dp, bottom = 8.dp))

@Composable private fun Bar(frac: Float) =
    Box(Modifier.fillMaxWidth().height(6.dp).clip(zRound(3.dp)).background(ZColor.Line)) {
        Box(Modifier.fillMaxWidth(frac.coerceIn(0.03f, 1f)).fillMaxHeight().clip(zRound(3.dp)).background(ZColor.Accent))
    }

@Composable internal fun BillsPage(s: AppState) {
    val ctx = LocalContext.current
    val today = Dates.today()
    val rows = s.rows
    val sms = s.smsOk
    val state = s.reminderState
    // The same list the old Dues page shows: SMS bills + plan items + loan EMIs + spotted repeats.
    val all = remember(s.reminders, rows) { scheduledDues(ctx, s.reminders, rows, today).map { r -> shownAmount(r, rows).let { if (it != r.amount) r.copy(amount = it) else r } } }
    val autoSet = remember(all, rows) { autoSettledReminders(all, rows) }
    val letGo = Dates.shiftDays(today, -30)
    // Paid: ticked by you, or matched to a payment. A bill more than 30 days overdue only leaves the open list; it is
    // never counted or shown as paid ("marked by you") when nobody paid or marked it.
    fun paid(r: Reminder) = state[r.id] ?: (r.id in autoSet || r.done)
    fun settled(r: Reminder) = paid(r) || (state[r.id] == null && r.dueDate < letGo)
    fun bySms(r: Reminder) = state[r.id] == null && (r.id in autoSet || (r.done && r.source == "loan"))
    var mandates by remember { mutableStateOf<List<Mandate>>(emptyList()) }
    LaunchedEffect(s.reminders) { mandates = withContext(Dispatchers.IO) { Storage.loadMandates(ctx) } }
    fun autopay(r: Reminder) = r.recurring && mandates.any { (it.status == "active" || it.status == "scheduled") && (r.counterparty ?: "").equals(it.merchant, ignoreCase = true) }
    fun mark(r: Reminder) { s.markReminder(r.id, true); DuesUndo.show(dueName(r) + " marked paid") { s.markReminder(r.id, false) } }
    var adding by remember { mutableStateOf(false) }
    var payFor by remember { mutableStateOf<Reminder?>(null) }
    var picking by remember { mutableStateOf(false) }
    // The same SMS request Home, Payments and Insights make: once allowed, the messages are read straight away.
    val askSms = rememberSmsAsk(s)

    Column(Modifier.fillMaxWidth()) {
        Row(Modifier.fillMaxWidth().height(56.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("Bills", color = ZColor.Ink, fontSize = 28.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
            Box(Modifier.size(48.dp).clip(CircleShape).zCard(CircleShape).clickable { adding = true }.buttonLabel("Add bill"), contentAlignment = Alignment.Center) { Ic(PhB.Plus) }
        }
        PeriodPicker(s)
        // Bills work by month only: a range shows this month's bills.
        val shownMonth = if (Period.isRange(s.period)) Dates.todayMonth() else s.month

        val manual = all.filter { it.source == "manual" }
        if (!sms && (all.isEmpty() || (picking && all.size == manual.size))) {
            LaunchedEffect(Unit) { picking = true }
            BillPicker(s, manual.groupBy { dueName(it) }.map { (_, l) -> l.minBy { it.dueDate } },
                onSave = { n, a, d, r -> s.scope.launch {
                    withContext(Dispatchers.IO) { Storage.addManualReminder(s.context, n, a, d, r) }
                    s.reminders = withContext(Dispatchers.IO) { Storage.loadReminders(s.context) } } },
                onAskSms = { askSms() },
                onDone = { picking = false })
        }
        else if (all.isEmpty()) { EmptyBills { adding = true } }
        else if (shownMonth != Dates.todayMonth()) PastMonth(all.filter { it.dueDate.startsWith(shownMonth) }, ::paid, ::bySms, shownMonth)
        else {
            val open = all.filter { !settled(it) }.sortedBy { it.dueDate }
            val soon = open.filter { Dates.daysBetween(today, it.dueDate) <= 2 }
            val focus = soon.firstOrNull()
            Text(buildString { append(money(soon.sumOf { it.amount })); append(" due in the next 3 days · "); append(plural(soon.size, "bill", "bills")) },
                color = ZColor.Muted, fontSize = 14.sp, modifier = Modifier.padding(top = 16.dp))
            Spacer(Modifier.height(16.dp))
            if (focus != null) FocusCard(focus, today, sms, onPay = { payFor = focus }, onMark = { mark(focus) })
            else Column(Modifier.fillMaxWidth().zCard(zRound(24.dp)).padding(24.dp)) {
                Box(Modifier.size(40.dp).clip(CircleShape).background(ZColor.IncomeSoft), contentAlignment = Alignment.Center) { Ic(PhB.Check, 20, ZColor.Income) }
                Text("All caught up", color = ZColor.Ink, fontSize = 20.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(top = 16.dp))
                Text("Next: " + (open.firstOrNull()?.let { dueName(it) + ", " + prettyDay(it.dueDate) } ?: "nothing due"), color = ZColor.Muted, fontSize = 14.sp)
            }
            if (!sms) SmsNudge()

            CardsSection(s, open, today, sms, onMark = ::mark)
            LoansSection(rows, mandates)

            // Next 30 days: card bills sit with their card above.
            val next = open.filter { it != focus && dueType(it) != DueType.CARD && it.dueDate <= Dates.shiftDays(today, 30) }
            if (next.isNotEmpty()) {
                SecHead("Next 30 days")
                next.groupBy { it.dueDate }.forEach { (d, list) ->
                    val k = Dates.daysBetween(today, d)
                    Row(Modifier.fillMaxWidth().padding(top = 8.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.size(8.dp).clip(CircleShape).background(if (k <= 2) ZColor.Accent else ZColor.Line))
                        Text((if (k == 0) "Today, " else if (k == 1) "Tomorrow, " else "") + prettyDay(d), color = ZColor.Ink, fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(start = 8.dp).weight(1f))
                        Text(money(list.sumOf { it.amount }), color = ZColor.Muted, fontSize = 13.sp)
                    }
                    Column(Modifier.fillMaxWidth().zCard(zRound(20.dp))) {
                        list.forEach { r -> key(r.id) { BillRow(r, today, sms, autopay(r), onMark = { mark(r) }) } }
                    }
                }
                if (sms) Text("Swipe left to mark a bill paid yourself", color = ZColor.Muted, fontSize = 13.sp, modifier = Modifier.padding(top = 8.dp))
            }

            PaidFold(all.filter { paid(it) && it.dueDate.startsWith(shownMonth) }, sms, ::bySms)

            // Bills a month: what's due this month + the loans' EMIs.
            val month = all.filter { it.dueDate.startsWith(shownMonth) }
            val emis = month.filter { dueType(it) == DueType.EMI }.sumOf { it.amount }
            val bills = month.sumOf { it.amount } - emis
            if (month.isNotEmpty()) Column(Modifier.fillMaxWidth().padding(top = 24.dp).zCard(zRound(20.dp)).padding(16.dp)) {
                Text(money(bills + emis) + " a month in bills", color = ZColor.Ink, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                Text(money(bills) + " bills" + (if (emis > 0) " + " + money(emis) + " loan EMIs" else ""), color = ZColor.Muted, fontSize = 13.sp)
            }
        }
        Spacer(Modifier.height(24.dp))
    }
    if (adding) AddBillDialog({ n, a, d, r -> s.scope.launch {
        withContext(Dispatchers.IO) { Storage.addManualReminder(s.context, n, a, d, r) }
        s.reminders = withContext(Dispatchers.IO) { Storage.loadReminders(s.context) } } }) { adding = false }
    payFor?.let { r -> PayAppsSheet(r.amount, dueName(r)) { payFor = null } }
}

@Composable private fun key(k: Any, content: @Composable () -> Unit) = androidx.compose.runtime.key(k) { content() }

@Composable private fun EmptyBills(onAdd: () -> Unit) {
    Column(Modifier.fillMaxWidth().padding(top = 64.dp, start = 24.dp, end = 24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Box(Modifier.size(64.dp).clip(zRound(20.dp)).background(ZColor.Tile), contentAlignment = Alignment.Center) { Ic(PhB.Repeat, 32, ZColor.Accent) }
        Text("No bills yet", color = ZColor.Ink, fontSize = 20.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(top = 16.dp))
        Text("Add rent, phone, cards and subscriptions. Zelu will remind you before each one is due.", color = ZColor.Muted, fontSize = 14.sp,
            textAlign = androidx.compose.ui.text.style.TextAlign.Center, modifier = Modifier.padding(top = 8.dp, bottom = 24.dp))
        Pri("Add a bill", onClick = onAdd)
    }
}

@Composable private fun FocusCard(r: Reminder, today: String, sms: Boolean, onPay: () -> Unit, onMark: () -> Unit) {
    val k = Dates.daysBetween(today, r.dueDate)
    var notYet by remember(r.id) { mutableStateOf(false) }
    val ask = k < 0 && !sms && !notYet
    Column(Modifier.fillMaxWidth().zCard(zRound(24.dp)).padding(24.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            BillMark(r, 48)
            Spacer(Modifier.weight(1f))
            val late = k < 0
            Text(if (ask) "Due " + prettyDay(r.dueDate) else if (late) "Overdue · " + plural(-k, "day", "days") else whenText(r.dueDate, today, sms),
                color = if (late) ZColor.Warn else ZColor.Ink, fontSize = 13.sp, fontWeight = FontWeight.SemiBold,
                modifier = Modifier.clip(zRound(16.dp)).background(if (late) ZColor.WarnSoft else ZColor.OrangeSoft).padding(horizontal = 12.dp, vertical = 6.dp))
        }
        Text(if (ask) "Did you pay ${dueName(r)}?" else dueName(r), color = ZColor.Ink, fontSize = 17.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(top = 16.dp))
        Text(money(r.amount), color = ZColor.Ink, fontSize = 32.sp, fontWeight = FontWeight.Bold, fontFamily = ZStyle.num)
        Row(Modifier.fillMaxWidth().padding(top = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            if (ask) { Pri("Yes, it's paid", Modifier.weight(1f), onMark); Sec("Not yet", Modifier.weight(1f)) { notYet = true } }
            // Mark paid is offered with SMS on too: a bill paid in cash, or from an account Zelu doesn't see, sends no SMS.
            else { Pri("Pay " + money(r.amount), Modifier.weight(1f), onPay); Sec("Mark paid", Modifier.weight(1f), onMark) }
        }
        if (sms) Row(Modifier.padding(top = 16.dp), verticalAlignment = Alignment.CenterVertically) {
            Ic(PhB.Chat, 16, ZColor.Muted); Text("We'll tick it off when the bank SMS arrives", color = ZColor.Muted, fontSize = 13.sp, modifier = Modifier.padding(start = 8.dp))
        }
    }
}

@Composable private fun SmsNudge() {
    val ctx = LocalContext.current
    Row(Modifier.fillMaxWidth().padding(top = 16.dp).zCard(zRound(20.dp)).padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
        Ic(PhB.Chat, 24)
        Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
            Text("Bills won't tick off by themselves", color = ZColor.Ink, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
            Text("Allow SMS reading and Zelu marks a bill paid when the bank SMS arrives. Nothing leaves your phone.", color = ZColor.Muted, fontSize = 13.sp)
        }
        Sec("Allow") {
            runCatching { ctx.startActivity(android.content.Intent(android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                android.net.Uri.fromParts("package", ctx.packageName, null)).addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)) }
        }
    }
}

/** One bill in the timeline. Swipe left to mark paid (SMS on); a Mark paid link instead when SMS is off. */
@Composable private fun BillRow(r: Reminder, today: String, sms: Boolean, autopay: Boolean, onMark: () -> Unit) {
    val scope = rememberCoroutineScope()
    val x = remember { Animatable(0f) }
    val density = LocalDensity.current
    val arm = with(density) { 90.dp.toPx() }
    val k = Dates.daysBetween(today, r.dueDate)
    val emi = dueType(r) == DueType.EMI
    Box(Modifier.fillMaxWidth().clip(zRound(20.dp))) {
        // A fixed green dark enough for white text (4.5 to 1) in light and dark, as in the design.
        if (sms) Row(Modifier.matchParentSize().background(Color(0xFF2F9E58)).padding(end = 24.dp), horizontalArrangement = Arrangement.End, verticalAlignment = Alignment.CenterVertically) {
            Ic(PhB.Check, 18, Color.White); Text(" Paid", color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
        }
        Row(Modifier.fillMaxWidth().graphicsLayer { translationX = x.value }.background(ZColor.Card)
            .then(if (sms) Modifier.pointerInput(r.id) {
                detectHorizontalDragGestures(onDragEnd = { scope.launch {
                    if (x.value < -arm) { x.animateTo(-size.width * 1.1f, tween(200)); onMark() } else x.animateTo(0f, tween(200)) } }) { c, dx ->
                    c.consume(); scope.launch { x.snapTo((x.value + dx).coerceAtMost(0f)) } }
            } else Modifier).padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
            BillMark(r)
            Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
                Text(dueName(r), color = ZColor.Ink, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(whenText(r.dueDate, today, sms) + (r.minAmount?.let { " · min " + money(it) } ?: ""),
                    color = if (k < 0) ZColor.Warn else if (k <= 2) ZColor.AmberInk else ZColor.Muted, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            Column(horizontalAlignment = Alignment.End) {
                Text(money(r.amount), color = ZColor.Ink, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, fontFamily = ZStyle.num)
                val tag = when { emi && autopay -> "EMI · autopay"; emi -> "EMI"; autopay -> "Autopay"; else -> null }
                if (!sms && !autopay) Text("Mark paid", color = ZColor.Ink, fontSize = 13.sp, fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.clip(zRound(16.dp)).clickable { onMark() }.padding(horizontal = 8.dp, vertical = 12.dp))
                else if (tag != null) Text(tag, color = ZColor.Muted, fontSize = 12.sp)
            }
        }
    }
}

/** Credit cards only, as the wallet's stack: tap the back card and it slides out right, then drops to the front. */
@Composable private fun CardsSection(s: AppState, open: List<Reminder>, today: String, sms: Boolean, onMark: (Reminder) -> Unit) {
    val ctx = LocalContext.current
    val hidden = remember { Storage.hiddenAccounts(ctx) }
    val types = remember(s.rows) { Storage.accountRegistry(ctx).mapValues { it.value.second } }
    // A card with a bill shows even before Zelu has read a payment on it (its statement can come first).
    val dueCards = open.filter { dueType(it) == DueType.CARD && it.account.isNotBlank() }.map { it.account }
    val accts = remember(s.rows, types, dueCards) { (s.rows.map { it.account } + dueCards).distinct().filter { a ->
        a !in hidden && ((isCardAcct(a) && types[a].let { it == null || it == "" || it == "card" }) || types[a] == "card") }
        .distinctBy { it.takeLast(4) } }
    if (accts.isEmpty()) return
    data class CC(val w: WalletCard, val due: Reminder?)
    val cards0 = accts.map { a ->
        val due = open.firstOrNull { dueType(it) == DueType.CARD && it.account.takeLast(4) == a.takeLast(4) }
        val total = s.limits["$a#total"]?.first
        val avail = s.limits[a]?.let { it.first - Analytics.cardUsedSince(s.rows, a, it) }
        val bank = a.trim().split(" ").first()
        CC(WalletCard(a, niceName(bank), fullBankName(niceName(bank)), true, a.filter { it.isDigit() }.takeLast(4), s.cardNetworks[a] ?: "",
            if (due != null) "Bill due" else "Nothing due", due?.amount ?: 0.0, total, if (total != null && avail != null) total - avail else null, due?.amount, due?.dueDate), due)
    }
    // The card that needs paying soonest is in front (the stack's front card is the first in the list).
    val cards = cards0.sortedWith(compareBy<CC> { it.due == null }.thenBy { it.due?.dueDate ?: "" })
    SecHead("Credit cards")
    val scope = rememberCoroutineScope()
    val still = rememberReduceMotion()
    val density = LocalDensity.current
    val n = cards.size
    val order = remember(n) { mutableStateListOf<Int>().apply { addAll((0 until n).reversed()) } }
    val xs = remember(n) { List(n) { Animatable(0f) } }
    var lifted by remember { mutableIntStateOf(-1) }
    val shineKeys = remember(n) { mutableStateMapOf<Int, Int>() }
    val shineDelay = remember(n) { mutableStateMapOf<Int, Int>() }
    fun shine(i: Int, d: Int) { shineDelay[i] = d; shineKeys[i] = (shineKeys[i] ?: 0) + 1 }
    Box(Modifier.fillMaxWidth().height(((n - 1) * STEP + CARD_H).dp)) {
        order.forEachIndexed { p, i ->
            val front = p == n - 1
            val y by animateDpAsState((p * STEP).dp, tween(if (still) 0 else 500, easing = ZEaseOut), label = "by$i")
            Box(Modifier.zIndex(if (lifted == i) 50f else p.toFloat()).offset(y = y)
                .graphicsLayer { translationX = xs[i].value; rotationZ = xs[i].value / with(density) { 330.dp.toPx() } * 6f }
                .pointerInput(i, front) { detectTapGestures {
                    if (front) s.open(Page.Card(cards[i].w.account))
                    else scope.launch {
                        lifted = i; order.remove(i); order.add(i)
                        xs[i].animateTo(with(density) { 330.dp.toPx() }, tween(if (still) 0 else 280, easing = ZEaseOut))
                        shine(i, 200)
                        xs[i].animateTo(0f, tween(if (still) 0 else 500, easing = ZEaseOut))
                        lifted = -1
                    }
                } }) {
                WalletCardFace(cards[i].w, FINISHES[i % FINISHES.size], 0.3f, 0.2f, shineKeys[i] ?: 0, shineDelay[i] ?: 0, false, still)
            }
        }
    }
    // The front card's line.
    val c = cards[order.last()]
    Row(Modifier.fillMaxWidth().padding(top = 16.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(c.w.name + " · " + (c.due?.let { whenText(it.dueDate, today, sms) + (it.minAmount?.let { m -> " · min " + money(m) } ?: "") } ?: "Nothing due"),
            color = if (c.due != null) ZColor.AmberInk else ZColor.Muted, fontSize = 13.sp, modifier = Modifier.weight(1f))
        if (c.due != null) LinkBtn("Mark paid") { onMark(c.due) }
    }
    val lim = c.w.limit; val used = c.w.used
    if (lim != null && used != null && lim > 0) { Spacer(Modifier.height(8.dp)); Bar((used / lim).toFloat()) }
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(if (lim != null && used != null) money(used) + " of " + money(lim) + " used" else "Limit not known yet", color = ZColor.Muted, fontSize = 13.sp, modifier = Modifier.weight(1f))
        LinkBtn("Open card") { s.open(Page.Card(c.w.account)) }
    }
}

@Composable private fun LoansSection(rows: List<Row>, mandates: List<Mandate>) {
    val ctx = LocalContext.current
    val loans = remember(rows) {
        val closed = Storage.closedLoans(ctx); val not = LoanExtras.notLoans(ctx)
        findLoans(ctx, rows).filterKeys { it !in closed && it !in not }.entries.sortedByDescending { e -> e.value.maxOf { it.date } }
    }
    if (loans.isEmpty()) return
    val linked = remember(mandates) { LoanExtras.mandateLinks(ctx).values.toSet() }
    SecHead("Loans")
    loans.forEach { (name, rs) ->
        val debits = rs.filter { it.direction == Dir.DEBIT }.sortedByDescending { it.date }
        if (debits.isEmpty()) return@forEach
        val emi = debits.take(3).map { it.amount }.sorted().let { it[it.size / 2] }
        val last = debits.first().date
        val next = Dates.shiftMonth(last.take(7), 1) + last.substring(7)
        val t = LoanBook.get(ctx, name)
        val paid = t?.let { (LoanBook.monthsBetween(it.startMonth, Dates.todayMonth()) + 1).coerceIn(0, it.months) }
        Column(Modifier.fillMaxWidth().padding(bottom = 8.dp).zCard(zRound(20.dp)).padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                val logo = bankLogoRes(name)
                Box(Modifier.size(40.dp).clip(zRound(12.dp)).background(if (logo != null) Color.White else ZColor.Tile), contentAlignment = Alignment.Center) {
                    if (logo != null) androidx.compose.foundation.Image(painterResource(logo), null, Modifier.size(24.dp)) else Ic(PhMore.Bank)
                }
                Column(Modifier.weight(1f).padding(start = 12.dp)) {
                    Text(t?.type?.takeIf { it.isNotBlank() } ?: niceName(name), color = ZColor.Ink, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
                    Text(t?.lender ?: fullBankName(niceName(name)), color = ZColor.Muted, fontSize = 13.sp, maxLines = 1)
                }
            }
            Text("EMI next " + prettyDay(next), color = ZColor.Muted, fontSize = 13.sp, modifier = Modifier.padding(top = 16.dp))
            Text(money(emi), color = ZColor.Ink, fontSize = 20.sp, fontWeight = FontWeight.Bold, fontFamily = ZStyle.num)
            if (t != null && paid != null && t.months > 0) { Spacer(Modifier.height(8.dp)); Bar(paid.toFloat() / t.months) }
            Text((if (t != null && paid != null) "$paid of ${t.months} paid" else plural(debits.size, "EMI", "EMIs") + " seen") + (if (name in linked) " · autopay" else ""),
                color = ZColor.Muted, fontSize = 13.sp, modifier = Modifier.padding(top = 8.dp))
        }
    }
}

@Composable private fun PaidRow(r: Reminder, how: String) =
    Row(Modifier.fillMaxWidth().padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
        BillMark(r, 36)
        Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
            Text(dueName(r), color = ZColor.InkSoft, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text("Due " + prettyDay(r.dueDate) + " · " + how, color = ZColor.Muted, fontSize = 13.sp)
        }
        Text(money(r.amount), color = ZColor.InkSoft, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, fontFamily = ZStyle.num)
    }

@Composable private fun PaidFold(paid: List<Reminder>, sms: Boolean, bySms: (Reminder) -> Boolean) {
    if (paid.isEmpty()) return
    var open by remember { mutableStateOf(false) }
    val nSms = paid.count(bySms)
    Row(Modifier.fillMaxWidth().padding(top = 24.dp).heightIn(min = 48.dp).clip(zRound(12.dp)).clickable { open = !open }, verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(24.dp).clip(CircleShape).background(ZColor.IncomeSoft), contentAlignment = Alignment.Center) { Ic(PhB.Check, 14, ZColor.Income) }
        Text("${paid.size} paid · ${money(paid.sumOf { it.amount })}" + (if (sms && nSms > 0) " · $nSms from SMS" else ""),
            color = ZColor.Ink, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(start = 8.dp).weight(1f))
        Box(Modifier.graphicsLayer { rotationZ = if (open) 90f else 0f }) { Ic(PhMore.CaretRight, 16, ZColor.Muted) }
    }
    if (open) Column(Modifier.fillMaxWidth().zCard(zRound(20.dp))) {
        paid.sortedByDescending { it.dueDate }.forEach { PaidRow(it, if (bySms(it)) "from SMS" else "marked by you") }
    }
}

/** A past month: what was paid, read only. */
@Composable private fun PastMonth(list: List<Reminder>, settled: (Reminder) -> Boolean, bySms: (Reminder) -> Boolean, month: String) {
    val paid = list.filter(settled)
    val left = list.size - paid.size
    Column(Modifier.fillMaxWidth().padding(top = 16.dp).zCard(zRound(24.dp)).padding(24.dp)) {
        Text("Paid in " + MONTH_FULL[month.substring(5, 7).toInt() - 1], color = ZColor.Muted, fontSize = 13.sp)
        Text(money(paid.sumOf { it.amount }), color = ZColor.Ink, fontSize = 32.sp, fontWeight = FontWeight.Bold, fontFamily = ZStyle.num)
        Text(plural(paid.size, "bill", "bills") + if (left > 0) " · $left not marked paid" else if (paid.isNotEmpty()) " · all paid" else "", color = ZColor.Muted, fontSize = 13.sp)
    }
    if (paid.isNotEmpty()) Column(Modifier.fillMaxWidth().padding(top = 16.dp).zCard(zRound(20.dp))) {
        paid.sortedBy { it.dueDate }.forEach { PaidRow(it, if (bySms(it)) "from SMS" else "marked by you") }
    }
}

/** The wallet's cards: every credit card with payments or a bill, with its limit, what's used and its open bill. */
internal fun walletCards(ctx: android.content.Context, s: AppState, open: List<Reminder>, today: String): List<WalletCard> {
    val hidden = Storage.hiddenAccounts(ctx)
    val types = Storage.accountRegistry(ctx).mapValues { it.value.second }
    val dueCards = open.filter { dueType(it) == DueType.CARD && it.account.isNotBlank() }.map { it.account }
    val month = today.take(7)
    return (s.rows.map { it.account } + dueCards).distinct().filter { a ->
        a !in hidden && ((isCardAcct(a) && types[a].let { it == null || it == "" || it == "card" }) || types[a] == "card") }
        .distinctBy { it.takeLast(4) }.map { a ->
            val due = open.firstOrNull { dueType(it) == DueType.CARD && it.account.takeLast(4) == a.takeLast(4) }
            val total = s.limits["$a#total"]?.first
            val avail = s.limits[a]?.let { it.first - Analytics.cardUsedSince(s.rows, a, it) }
            val bank = a.trim().split(" ").first()
            val mine = s.rows.filter { it.account == a }
            val spent = mine.filter { it.kind == Kind.EXPENSE && it.date.startsWith(month) }
            WalletCard(a, niceName(bank), fullBankName(niceName(bank)), true, a.filter { it.isDigit() }.takeLast(4), s.cardNetworks[a] ?: "",
                if (due != null) "Bill due" else "Nothing due", due?.amount ?: 0.0, total, if (total != null && avail != null) total - avail else null,
                due?.amount, due?.dueDate, spent.sumOf { it.amount }, spent.size, mine.newestFirst().take(5))
        }.sortedWith(compareBy<WalletCard> { it.dueDate == null }.thenBy { it.dueDate ?: "" })
}

/** The card wallet page (Bills, tap a card): the design's wallet, opened on the card that was tapped. */
@Composable internal fun CardWalletPage(s: AppState, account: String, onRowClick: (Row) -> Unit, onBack: () -> Unit) {
    val ctx = LocalContext.current
    val today = Dates.today()
    val open = remember(s.reminders, s.rows, s.reminderState) {
        val all = scheduledDues(ctx, s.reminders, s.rows, today)
        val auto = autoSettledReminders(all, s.rows)
        all.filter { r -> !(s.reminderState[r.id] ?: (r.id in auto || r.done)) }.sortedBy { it.dueDate }
    }
    val cards = remember(open, s.rows, s.limits, s.cardNetworks) { walletCards(ctx, s, open, today) }
    if (cards.isEmpty()) { LaunchedEffect(Unit) { onBack() }; return }
    var settings by remember { mutableStateOf(cards.associate { it.account to WalletPrefs.get(ctx, it.account) }) }
    CardWalletScreen(cards, settings, onSettings = { a, w -> WalletPrefs.set(ctx, a, w); settings = settings + (a to w) },
        onRowClick = onRowClick, onBack = onBack, startAccount = cards.firstOrNull { it.account.takeLast(4) == account.takeLast(4) }?.account)
}

/** A card's switches in the wallet, kept on this phone. "Remind me before the due date" stops that card's bill alerts. */
internal object WalletPrefs {
    private fun sp(c: android.content.Context) = c.getSharedPreferences("zelu_cards", android.content.Context.MODE_PRIVATE)
    fun get(c: android.content.Context, a: String) = WalletSettings(remind = sp(c).getBoolean("remind|$a", true))
    fun set(c: android.content.Context, a: String, w: WalletSettings) { sp(c).edit().putBoolean("remind|$a", w.remind).apply() }
    fun remind(c: android.content.Context, a: String): Boolean = a.isBlank() || sp(c).getBoolean("remind|$a", true)
}
