package com.koolicream.zelu

// Revamp Payments: the shared period (state.period / state.month, same as Home, Insights and Bills),
// Spent / Money in / count, "N to sort", then the period's payments grouped by day on a time rail.

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

private val PayGold = Color(0xFFC8A04E)
private val Tnum = TextStyle(fontFeatureSettings = "tnum")

private val PaySearch by lazy { PhIcon(phVec("SrT", "M192,112a80,80,0,1,1-80-80A80,80,0,0,1,192,112Z"),
    phVec("SrL", "M229.66,218.34l-50.07-50.06a88.11,88.11,0,1,0-11.31,11.31l50.06,50.07a8,8,0,0,0,11.32-11.32ZM40,112a72,72,0,1,1,72,72A72.08,72.08,0,0,1,40,112Z")) }
private val PaySliders by lazy { PhIcon(phVec("SlT", "M128,80a24,24,0,1,1-24-24A24,24,0,0,1,128,80Zm40,72a24,24,0,1,0,24,24A24,24,0,0,0,168,152Z"),
    phVec("SlL", "M40,88H73a32,32,0,0,0,62,0h81a8,8,0,0,0,0-16H135a32,32,0,0,0-62,0H40a8,8,0,0,0,0,16Zm64-24A16,16,0,1,1,88,80,16,16,0,0,1,104,64ZM216,168H199a32,32,0,0,0-62,0H40a8,8,0,0,0,0,16h97a32,32,0,0,0,62,0h17a8,8,0,0,0,0-16Zm-48,24a16,16,0,1,1,16-16A16,16,0,0,1,168,192Z")) }
private val PayLock by lazy { PhIcon(phVec("LkT", "M216,96V208a8,8,0,0,1-8,8H48a8,8,0,0,1-8-8V96a8,8,0,0,1,8-8H208A8,8,0,0,1,216,96Z"),
    phVec("LkL", "M208,80H176V56a48,48,0,0,0-96,0V80H48A16,16,0,0,0,32,96V208a16,16,0,0,0,16,16H208a16,16,0,0,0,16-16V96A16,16,0,0,0,208,80ZM96,56a32,32,0,0,1,64,0V80H96ZM208,208H48V96H208V208Z")) }

/** How it was paid, from the row's own account and message: "UPI", "HDFC card", "Cash". */
internal fun methodOf(r: Row): String {
    val a = r.account.trim()
    return when {
        a.contains(" CC") -> a.split(" ").first() + " card"
        Regex("\\bUPI\\b", RegexOption.IGNORE_CASE).containsMatchIn(r.raw) -> "UPI"
        a.equals("cash", ignoreCase = true) -> "Cash"
        a.isNotEmpty() -> a.split(" ").first()
        r.source == "manual" -> "Cash"
        else -> ""
    }
}


private fun dayName(d: String): String {
    val today = Dates.today()
    return when (d) { today -> "Today"; Dates.shiftDays(today, -1) -> "Yesterday"; else -> prettyDate(d) }
}

@Composable
internal fun PaymentsPage(state: AppState, onAdd: () -> Unit, modifier: Modifier = Modifier) {
    val askSms = rememberSmsAsk(state)
    // The shared period, then the page's own filter (the Filter sheet) on top.
    val f = Analytics.Filter(state.period, state.month, state.customFrom, state.customTo, state.account, state.type, state.cat)
    // Every payment of the period. A payment you switched off stays listed, struck through, so it can be switched back on;
    // only Zelu's own hidden rows (duplicates and such) are left out.
    val inPeriod = remember(state.rows, f, Analytics.notCounted) { Analytics.filter(state.rows, f).filter { r -> r.kind != Kind.IGNORE || r.id in Analytics.notCounted }
        .newestFirst() }
    val pf = state.payFilter
    val list = remember(inPeriod, pf) { if (pf.count == 0) inPeriod else inPeriod.filter { pf.matches(it, methodOf(it)) } }
    val unsortedIds = list.filter { it.kind == Kind.EXPENSE && it.category == "Unknown" }.map { it.id }
    // The same totals as Home: a refund matched to its purchase comes off the spending; switched-off payments count nowhere.
    val sum = remember(list, Analytics.notCounted) { Analytics.summarize(list.filter { it.id !in Analytics.notCounted }) }
    // "Payments" beside "Spent" counts what you paid for: not money in, refunds or moves between your own accounts.
    val paidCount = list.count { it.kind == Kind.EXPENSE && it.id !in Analytics.notCounted }
    val days = remember(list) { list.groupBy { it.date }.toList() }
    val filterOpen = state.controlsOpen
    val hide = Privacy.hideBalance
    // Hold a payment to pick several, then move them to one category from the bar at the bottom.
    OfferForPicking(list)

    LazyColumn(modifier.fillMaxSize().background(ZColor.Paper).semantics { paneTitle = "Payments" },
        contentPadding = PaddingValues(top = 8.dp, bottom = if (Picking.active) 152.dp else 120.dp)) {
        // The design's one row: the month with its arrows, then search, filter and people.
        item {
            Row(Modifier.fillMaxWidth().padding(bottom = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.weight(1f)) { PeriodPicker(state, compact = true) }
                RoundTone(PaySearch, "Search") { state.searchOpen = true }
                Spacer(Modifier.width(8.dp))
                RoundTone(PaySliders, if (pf.count > 0) "Filter, ${pf.count} on" else "Filter", count = pf.count) { state.controlsOpen = true }
                Spacer(Modifier.width(8.dp))
                RoundTone(DIc.UsersThree, "Money with people") { state.payeesOpen = true }
            }
        }
        if (inPeriod.isEmpty()) {
            if (!state.smsOk) item { SmsNudgeCard { askSms() } }
            item { EmptyPayments(state, onAdd) }
            item { PrivacyLine() }
            return@LazyColumn
        }
        if (!state.smsOk) item { SmsNudgeCard { askSms() } }
        item {
            // Each total is drawn smaller when it doesn't fit, never cut: a cut "+₹12,34,56" reads as a smaller amount.
            Row(Modifier.fillMaxWidth().padding(4.dp, 8.dp, 4.dp, 16.dp), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                Stat("Spent", if (hide) Privacy.MASK else money(sum.spent.coerceAtLeast(0.0)), ZColor.Ink, Modifier.weight(1f))
                Stat("Money in", if (hide) Privacy.MASK else "+" + money(sum.income), InGreen, Modifier.weight(1f))
                Stat("Payments", groupIndian(paidCount.toLong()), ZColor.Ink, Modifier.weight(0.7f))
            }
        }
        // The filters that are on, each with ×, and Clear all.
        if (pf.count > 0) item { FilterChips(pf) { state.payFilter = it } }
        if (unsortedIds.isNotEmpty() && pf.count == 0) item {
            Row(Modifier.fillMaxWidth().padding(bottom = 8.dp).clip(RoundedCornerShape(20.dp)).background(lerp(ZColor.Card, PayGold, 0.15f))
                .clickable(role = Role.Button) { state.sortIds = unsortedIds }.padding(horizontal = 14.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                PhTile(PhMore.Question, PayGold, PhMove.RISE, play = "sort" + unsortedIds.size, tileSize = 44.dp, iconSize = 22.dp, corner = 12.dp, once = true)
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text("${unsortedIds.size} to sort", color = ZColor.Ink, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                    Text(if (unsortedIds.size == 1) "Tell Zelu what this was" else "Tell Zelu what these were", color = ZColor.Muted, fontSize = 13.sp)
                }
                Spacer(Modifier.width(12.dp))
                Text("Sort", color = ZColor.Ink, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
            }
        }
        if (list.isEmpty()) item {
            // Filtered to nothing: say so, and offer the way back (not the first-use card, as if there were no payments).
            Column(Modifier.fillMaxWidth().padding(top = 24.dp).clip(RoundedCornerShape(20.dp)).background(ZColor.Card).padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally) {
                Text("No payments match", color = ZColor.Ink, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center)
                Spacer(Modifier.height(4.dp))
                Text("Try removing a filter.", color = ZColor.Muted, fontSize = 13.sp, textAlign = TextAlign.Center)
                Spacer(Modifier.height(16.dp))
                Box(Modifier.heightIn(min = 48.dp).clip(CircleShape).background(ZColor.Ink.copy(alpha = 0.08f)).clickable(role = Role.Button) { state.payFilter = PayFilter() }
                    .padding(horizontal = 20.dp), contentAlignment = Alignment.Center) {
                    Text("Clear filters", color = ZColor.Ink, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                }
            }
        }
        items(days, key = { it.first }) { (day, rows) ->
            Column {
                Row(Modifier.fillMaxWidth().padding(4.dp, 20.dp, 4.dp, 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    // Drawn smaller rather than broken in the middle of the word at large text.
                    FitText(dayName(day), ZColor.Ink, 16.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f), minScale = 0.7f)
                    val sp = Analytics.summarize(rows.filter { it.id !in Analytics.notCounted }).spent
                    if (sp > 0) Text("Spent " + (if (hide) Privacy.MASK else money(sp)), color = ZColor.Muted, fontSize = 13.sp, style = Tnum, maxLines = 1)
                }
                RecentCard(rows.map { r -> payToRecent(r, methodOf(r)) }, onPayment = { p ->
                    val r = rows.firstOrNull { it.id.hashCode().toLong() == p.id } ?: return@RecentCard
                    when {
                        // While picking, a tap ticks or unticks.
                        Picking.active -> Picking.toggle(r)
                        // A payment with no category opens the Sort question; any other opens its page.
                        r.kind == Kind.EXPENSE && r.category == "Unknown" && r.id !in Analytics.notCounted -> state.sortIds = listOf(r.id)
                        else -> state.detailRow = r
                    }
                }, onLong = { p -> rows.firstOrNull { it.id.hashCode().toLong() == p.id }?.let { Picking.toggle(it) } }, quiet = false, compact = true)
            }
        }
        item { PrivacyLine() }
    }
    state.sortIds?.let { ids -> SortSheet(state, ids) { state.sortIds = null } }
    if (filterOpen) PayFilterSheet(inPeriod, ::methodOf, pf, onApply = { state.payFilter = it; state.controlsOpen = false }) { state.controlsOpen = false }
    if (state.searchOpen) PaySearchPage(state, state.rows.filter { it.kind != Kind.IGNORE || it.id in Analytics.notCounted }, ::methodOf) { state.searchOpen = false }
}

/** The filters that are on, as chips with ×, then Clear all. */
@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable private fun FilterChips(pf: PayFilter, set: (PayFilter) -> Unit) {
    val chips = buildList<Pair<String, PayFilter>> {
        pf.day?.let { add(prettyDate(it) to pf.copy(day = null)) }
        if (pf.type != "All") add(pf.type to pf.copy(type = "All"))
        pf.cats.forEach { add(it to pf.copy(cats = pf.cats - it)) }
        pf.methods.forEach { add(it to pf.copy(methods = pf.methods - it)) }
        if (pf.min > 0 || pf.max != null) add(when {
            pf.max == null -> "Over " + money(pf.min)
            pf.min <= 0 -> "Under " + money(pf.max)
            else -> money(pf.min) + "–" + money(pf.max)
        } to pf.copy(min = 0.0, max = null))
    }
    androidx.compose.foundation.layout.FlowRow(Modifier.fillMaxWidth().padding(bottom = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)) {
        chips.forEach { (label, without) ->
            Box(Modifier.heightIn(min = 40.dp).clip(CircleShape).background(ZColor.Ink).clickable(role = Role.Button) { set(without) }
                .semantics { contentDescription = "Remove filter $label" }.padding(horizontal = 14.dp), contentAlignment = Alignment.Center) {
                Text("$label  ×", color = ZColor.Paper, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
            }
        }
        Box(Modifier.heightIn(min = 40.dp).clip(CircleShape).clickable(role = Role.Button) { set(PayFilter()) }.padding(horizontal = 12.dp),
            contentAlignment = Alignment.Center) { Text("Clear all", color = ZColor.Ink, fontSize = 13.sp, fontWeight = FontWeight.SemiBold) }
    }
}

@Composable private fun Stat(label: String, value: String, color: Color, modifier: Modifier) =
    Column(modifier) {
        FitText(label, ZColor.Muted, 12.sp, minScale = 0.7f)
        FitText(value, color, 20.sp, fontWeight = FontWeight.SemiBold, style = Tnum, minScale = 0.45f)
    }

/** A round header button with a duotone icon. When filters are on ([count]) it turns black with the number in a gold badge. */
@Composable private fun RoundTone(ic: PhIcon, label: String, count: Int = 0, onClick: () -> Unit) {
    val on = count > 0
    Box(Modifier.size(48.dp), contentAlignment = Alignment.Center) {
        Box(Modifier.size(44.dp).clip(CircleShape).background(if (on) ZColor.Ink else ZColor.Card).clickable(role = Role.Button, onClick = onClick)
            .semantics { contentDescription = label }, contentAlignment = Alignment.Center) {
            val fg = if (on) ZColor.Card else ZColor.Ink
            Box(Modifier.size(20.dp)) {
                Icon(ic.tone, null, Modifier.fillMaxSize(), tint = fg.copy(alpha = 0.2f)); Icon(ic.line, null, Modifier.fillMaxSize(), tint = fg)
            }
        }
        if (on) Box(Modifier.align(Alignment.TopEnd).size(20.dp).clip(CircleShape).background(ZColor.Paper).padding(1.dp).clip(CircleShape).background(PayGold),
            contentAlignment = Alignment.Center) {
            Text("$count", color = Color(0xFF141414), fontSize = 11.sp, fontWeight = FontWeight.Bold)
        }
    }
}

@Composable private fun PrivacyLine() =
    Row(Modifier.fillMaxWidth().padding(top = 24.dp), horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(16.dp)) {
            Icon(PayLock.tone, null, Modifier.fillMaxSize(), tint = ZColor.Muted.copy(alpha = 0.2f)); Icon(PayLock.line, null, Modifier.fillMaxSize(), tint = ZColor.Muted)
        }
        Spacer(Modifier.width(8.dp))
        Text("Everything stays on this phone.", color = ZColor.Muted, fontSize = 13.sp)
    }

/** No payments in the period: one line that names the month, and what to do. A month that is over makes no promise. */
@Composable private fun EmptyPayments(s: AppState, onAdd: () -> Unit) {
    val current = !Period.isRange(s.period) && s.month == Dates.todayMonth() || Period.isRange(s.period)
    val month = Dates.monthLong(s.month)
    Column(Modifier.fillMaxWidth().padding(top = 40.dp).clip(RoundedCornerShape(20.dp)).background(ZColor.Card).padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally) {
        Box(Modifier.size(32.dp)) {
            Icon(PhMore.Receipt.tone, null, Modifier.fillMaxSize(), tint = PayGold.copy(alpha = 0.3f))
            Icon(PhMore.Receipt.line, null, Modifier.fillMaxSize(), tint = ZColor.Ink)
        }
        Spacer(Modifier.height(12.dp))
        Text(if (Period.isRange(s.period)) "No payments yet" else if (current) "No payments in $month yet" else "No payments in $month",
            color = ZColor.Ink, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center)
        Spacer(Modifier.height(4.dp))
        Text(when {
            !current -> "Nothing was paid or added this month."
            s.smsOk -> "They show up here as your bank SMS come in."
            else -> "Payments you add show here."
        }, color = ZColor.Muted, fontSize = 13.sp, textAlign = TextAlign.Center)
        if (current) {
            Spacer(Modifier.height(16.dp))
            Box(Modifier.heightIn(min = 48.dp).clip(RoundedCornerShape(16.dp)).background(ZColor.Ink).clickable(role = Role.Button, onClick = onAdd).padding(horizontal = 20.dp),
                contentAlignment = Alignment.Center) { Text("Add a payment", color = ZColor.Card, fontSize = 15.sp, fontWeight = FontWeight.SemiBold) }
        }
    }
}

/** No SMS permission: a message icon, a thin gold edge, the promise, and a quiet Allow. */
@Composable private fun SmsNudgeCard(onAllow: () -> Unit) {
    Row(Modifier.fillMaxWidth().padding(bottom = 8.dp).clip(RoundedCornerShape(20.dp)).background(ZColor.Card)
        .border(1.dp, PayGold.copy(alpha = 0.6f), RoundedCornerShape(20.dp)).padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
        DuoIcon(DIc.ChatText, 28.dp, AskGold)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text("Only payments you added", color = ZColor.Ink, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
            Text("Allow SMS reading and Zelu adds the rest. Nothing leaves your phone.", color = ZColor.Muted, fontSize = 13.sp)
        }
        Spacer(Modifier.width(8.dp))
        Box(Modifier.heightIn(min = 48.dp).clip(CircleShape).background(ZColor.Ink.copy(alpha = 0.08f)).clickable(role = Role.Button, onClick = onAllow)
            .padding(horizontal = 16.dp), contentAlignment = Alignment.Center) {
            Text("Allow", color = ZColor.Ink, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
        }
    }
}
