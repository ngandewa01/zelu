package com.koolicream.zelu.ui.home

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import com.koolicream.zelu.AccountBook
import com.koolicream.zelu.Dates
import com.koolicream.zelu.DueType
import com.koolicream.zelu.Kind
import com.koolicream.zelu.MonthCycle
import com.koolicream.zelu.Reminder
import com.koolicream.zelu.Row as Pay
import com.koolicream.zelu.TxnTime
import com.koolicream.zelu.autoSettledReminders
import com.koolicream.zelu.data.Mode
import com.koolicream.zelu.data.ZeluData
import com.koolicream.zelu.dueType
import com.koolicream.zelu.rowTitle
import com.koolicream.zelu.rules.HomeNumbers
import com.koolicream.zelu.rules.Period
import com.koolicream.zelu.rules.dayLabel
import com.koolicream.zelu.rules.fmtD
import com.koolicream.zelu.rules.safeToSpend
import com.koolicream.zelu.ui.kit.HeaderFade
import com.koolicream.zelu.ui.kit.Ic
import com.koolicream.zelu.ui.kit.Ico
import com.koolicream.zelu.ui.kit.RoundButton
import com.koolicream.zelu.ui.kit.TopBar
import com.koolicream.zelu.ui.kit.press
import com.koolicream.zelu.ui.theme.LocalPal
import com.koolicream.zelu.ui.theme.ZText
import com.koolicream.zelu.ui.theme.inrShort
import com.koolicream.zelu.ui.theme.inrText
import com.koolicream.zelu.ui.theme.masked as maskText
import com.koolicream.zelu.ui.theme.zStyle

private val PeriodSaver = listSaver<Period, String>({ listOf(it.kind, it.off.toString(), it.from, it.to) },
    { Period(it[0], it[1].toInt(), it[2], it[3]) })

/** Payments Home lists: everything but transfers between your own accounts and what you set aside. */
private fun listed(r: Pay) = r.kind != Kind.IGNORE && r.kind != Kind.TRANSFER

/** Money in, shown in green with a plus. */
private fun moneyIn(r: Pay) = r.kind == Kind.INCOME || r.kind == Kind.REFUND || r.kind == Kind.BORROWED

/** Open bills, by due date: not ticked off, and not paid by a payment Zelu matched. */
fun openBills(d: ZeluData): List<Reminder> {
    val settled = autoSettledReminders(d.reminders, d.rows)
    return d.reminders.filter { r -> !(d.reminderState[r.id] ?: r.done) && r.id !in settled }
}

/** The Bills tab's count: bills late (in the last 45 days) or due today. */
fun billsBadge(d: ZeluData): Int {
    val t = Dates.today(); val from = Dates.shiftDays(t, -45)
    return openBills(d).count { it.dueDate in from..t }
}

/** Home's own state, kept by the app so its sheets can sit above the bottom bar. */
class HomeUi {
    var per by mutableStateOf(Period())
    var perOpen by mutableStateOf(false)
    var safeOpen by mutableStateOf(false)
    val open get() = perOpen || safeOpen
}

@Composable
private fun homeNums(d: ZeluData, today: String) = remember(d.rows, d.plan, today) { HomeNumbers(d.rows, d.plan, d.excludeEmi, today) }

/** Safe to spend: what's left in the plan, minus bills due before payday (card bills and loans left out). */
@Composable
private fun homeSafe(d: ZeluData, nums: HomeNumbers, per: Period, today: String) = remember(d.reminders, d.reminderState, d.rows, nums, per) {
    val v = (nums.view(per) as? HomeNumbers.View.Day)?.v
    if (per.kind != "m" || per.off != 0 || v == null) null else {
        val bills = openBills(d).filter { r -> r.dueDate in today..v.end && dueType(r) != DueType.CARD && dueType(r) != DueType.EMI }
        safeToSpend(v, bills.map { it.amount })
    }
}

@Composable
fun HomeScreen(d: ZeluData, ui: HomeUi, onTab: (String) -> Unit, onMenu: () -> Unit, toast: (String) -> Unit) {
    val p = LocalPal.current
    val today = Dates.today()
    val sms = d.mode == Mode.SMS
    val nums = homeNums(d, today)
    var per by ui::per
    val masked = d.masked
    val money: (Double) -> String = { v -> if (masked) maskText() else inrText(v) }
    val short: (Double) -> String = { v -> if (masked) maskText(short = true) else inrShort(v) }
    val signed: (Double, Boolean) -> String = { v, plus -> if (masked) maskText(plus = plus) else (if (plus) "+" else "") + inrText(v) }

    val view = remember(nums, per) { nums.view(per) }
    val total = nums.total(view)
    val dayV = (view as? HomeNumbers.View.Day)?.v
    val viewingThis = per.kind == "m" && per.off == 0
    val pastMonth = (per.kind == "m" && per.off < 0) || per.kind == "lm"

    val safe = homeSafe(d, nums, per, today)

    Box(Modifier.fillMaxSize().background(p.bg)) {
        val scroll = rememberScrollState()
        Column(Modifier.fillMaxSize().verticalScroll(scroll).padding(start = 16.dp, end = 16.dp, top = 64.dp, bottom = 136.dp)) {
            // Period label (opens the period sheet), the big figure and the month arrows.
            Row(Modifier.padding(top = 16.dp).heightIn(min = 44.dp).press(1f) { ui.perOpen = true },
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                ZText(nums.label(per, view), zStyle(p.skin, 16f, p.ink2), maxLines = 1)
                Ic(Ico.chevD, p.ink2, 16.dp)
            }
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                BigFigure(total, masked, Modifier.weight(1f).padding(top = 8.dp))
                val locked = !sms
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    RoundButton({ per = nums.step(per, true) }, "Earlier", enabled = !locked && nums.canStep(per, true)) { Ic(Ico.chevL, p.ink) }
                    RoundButton({ per = nums.step(per, false) }, "Later", enabled = nums.canStep(per, false)) { Ic(Ico.chevR, p.ink) }
                }
            }
            if (safe != null) SafeLine(safe.rest, safe.perDay, money) { ui.safeOpen = true }

            when (view) {
                is HomeNumbers.View.Day -> DayChart(view.v, sms, masked, money, short, per)
                is HomeNumbers.View.Mon -> MonChart(view.v, d.plan, money, short, per)
            }

            // The mock keeps an empty line here when there is nothing to say (16 of space), so the rest sits where it does there.
            nums.paceLine(per, view, sms)?.let { PaceLine(it, money) } ?: Spacer(Modifier.height(16.dp))

            if (!pastMonth) {
                val month = nums.thisMonth
                val (a, b) = MonthCycle.range(month)
                val all = remember(d.rows, a, b) {
                    d.rows.filter { listed(it) && it.date in a..b }
                        .sortedWith(compareByDescending<Pay> { it.date }.thenByDescending { TxnTime.secondsOf(it) }.thenByDescending { it.ms })
                }
                val items = all.take(3).map {
                    RecentItem(it.id, it.date, TxnTime.label(it), TxnTime.secondsOf(it), rowTitle(it),
                        if (moneyIn(it)) "Received" else it.category, it.amount, moneyIn(it))
                }
                val none = all.isEmpty() && d.mode != Mode.SMS
                if (items.isNotEmpty() || none) RecentSection(items, all.size > 3, d.mode == Mode.HAND, none, today,
                    { day -> if (day == Dates.shiftDays(today, -1)) "Yesterday" else fmtD(day) }, signed,
                    onSeeAll = { onTab("payments") }, onRow = { toast("Payment pages come with the Payments screen") })
            }

            Wallet(bankCards(d, today), money) { c -> if (c.add) toast("Adding a bank comes in a later step") else toast("Bank pages come in a later step") }

            if (pastMonth && dayV != null) {
                val (a, b) = dayV.start to dayV.end
                val n = remember(d.rows, a, b) { d.rows.count { listed(it) && it.date in a..b } }
                ClosedMonth(dayV.name, n) { onTab("payments") }
            }
        }
        Column(Modifier.fillMaxWidth()) {
            TopBar(null, masked, d.dark, d::toggleMask, d::toggleDark, onMenu)
            HeaderFade()
        }
    }
}

/** Home's sheets, drawn by the app above the bottom bar. */
@Composable
fun HomeOverlays(d: ZeluData, ui: HomeUi, onTab: (String) -> Unit) {
    val today = Dates.today()
    val nums = homeNums(d, today)
    val masked = d.masked
    val money: (Double) -> String = { v -> if (masked) maskText() else inrText(v) }
    PeriodSheet(ui.perOpen, ui.per, nums, d.mode != Mode.SMS, { ui.perOpen = false }) { ui.per = it; ui.perOpen = false }
    homeSafe(d, nums, ui.per, today)?.let { s ->
            val bills = s.count
            val body = if (s.rest < 0)
                money(s.left) + " is left in your plan, and " + plural(bills, "bill", "bills") + " due before payday come to " + money(s.bills) +
                    ". Card bills are left out, since those spends are already counted."
            else money(s.left) + " left in your plan, minus " + money(s.bills) + " for " + plural(bills, "bill", "bills") +
                " due before payday, leaves " + money(maxOf(0.0, s.rest)) + " for " + plural(s.days, "day", "days") +
                ". Card bills are left out, since those spends are already counted."
            ConfirmSheet(ui.safeOpen, if (s.rest < 0) "Bills are more than what’s left" else money(s.perDay) + " a day until payday", body,
                "Got it", "Open Bills", false, { ui.safeOpen = false }, { ui.safeOpen = false }, { ui.safeOpen = false; onTab("bills") })
        }
}

private fun plural(n: Int, one: String, many: String) = "$n " + if (n == 1) one else many

/** The month's total, counting up when it changes. Shrinks only when a long period needs lakh digits. */
@Composable
private fun BigFigure(total: Double, masked: Boolean, modifier: Modifier) {
    val p = LocalPal.current
    val anim = remember { Animatable(0f) }
    LaunchedEffect(total) { anim.animateTo(total.toFloat(), tween(if (anim.value == 0f) 1000 else 700, easing = com.koolicream.zelu.ui.kit.EOut)) }
    val w = LocalConfiguration.current.screenWidthDp
    val text = if (masked) maskText() else inrText(anim.value.toDouble())
    val len = inrText(total).length
    val size = if (len > 7) maxOf(32f, minOf(46f, kotlin.math.floor((w - 32 - 112) / (len * .6f)))) else (w * .145f).coerceIn(44f, 56f)
    // CSS line-height 1: the line box is exactly the font size, whatever the font's own ascent and descent.
    Box(modifier.height(size.dp), contentAlignment = Alignment.CenterStart) {
        ZText(text, zStyle(p.skin, size, p.fig, 600, p.figW, lineHeight = size, letterEm = -.025f, tabular = true),
            Modifier.wrapContentHeight(unbounded = true), maxLines = 1)
    }
}

/** "₹404 a day safe till payday ›", or what's short when bills are more than what's left. */
@Composable
private fun SafeLine(rest: Double, perDay: Double, money: (Double) -> String, onClick: () -> Unit) {
    val p = LocalPal.current
    val neg = rest < 0
    Row(Modifier.padding(top = 4.dp).heightIn(min = 44.dp).offset(x = (-8).dp).clip(RoundedCornerShape(22.dp)).press(.98f, onClick = onClick)
        .padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        val t = buildAnnotatedString {
            withStyle(SpanStyle(color = if (neg) p.warn else p.ink, fontWeight = FontWeight(600))) { append(money(if (neg) -rest else perDay)) }
            append(if (neg) " short for bills before payday" else " a day safe till payday")
        }
        ZText(t, zStyle(p.skin, 15f, p.ink2, tabular = true), maxLines = 1)
        Ic(Ico.chevR, p.ink3, 16.dp)
    }
}

/** Bank cards from balances read in SMS or typed in; a dashed "Add a bank" card when SMS is off. */
private fun bankCards(d: ZeluData, today: String): List<BankCard> {
    val off = setOf("declined", "duplicate", "hidden")
    val ok = setOf("", "savings", "current", "salary", "debit", "other")
    val list = d.balances.filter { (k, _) ->
        AccountBook.guessType(k) == "savings" && d.registry[k]?.first !in off && (d.registry[k]?.second ?: "") in ok
    }.entries.sortedByDescending { it.value.first }.map { (k, v) ->
        val name = AccountBook.bankOf(k) ?: AccountBook.displayName(k)
        val type = when (d.registry[k]?.second) { "current" -> "Current"; "salary" -> "Salary"; else -> "Savings" }
        val sub = AccountBook.numberOf(k)?.let { "$type •• ${it.takeLast(4)}" } ?: type
        val typedAt = d.typed[k]
        val foot = if (typedAt != null && typedAt >= v.second) "Balance you entered, " + fmtD(dateOf(typedAt), today) else updated(v.second, today)
        BankCard(k, name, sub, initials(name), v.first, foot)
    }
    return if (d.mode == Mode.SMS) list
    else list + BankCard("add", "Add a bank", "Savings or current", "", null, "Balance from SMS, or enter it yourself", add = true)
}

private fun dateOf(ms: Long): String = java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.US).format(java.util.Date(ms))

private fun updated(ms: Long, today: String): String {
    val day = dateOf(ms)
    return "Updated " + when (day) {
        today -> java.text.SimpleDateFormat("h:mm a", java.util.Locale.US).format(java.util.Date(ms))
        Dates.shiftDays(today, -1) -> "yesterday"
        else -> dayLabel(day)
    }
}
