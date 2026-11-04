package com.koolicream.zelu

import androidx.compose.ui.res.stringResource
import androidx.compose.ui.platform.testTag
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.NorthEast
import androidx.compose.material.icons.rounded.SouthWest
import androidx.compose.material.icons.rounded.CreditCard
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.People
import androidx.compose.material.icons.rounded.Group
import androidx.compose.material.icons.automirrored.rounded.CallSplit
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

// Pieces of Home (LedgerView): its alerts, the Recent strip, loans and people.

// Heads up on Home: budgets nearly used or exceeded, and cards running low (this month only), most pressing first.
internal class HomeAlert(val title: String, val over: Boolean, val pct: Int, val go: () -> Unit)

internal fun homeAlerts(
    f: Analytics.Filter, allRows: List<Row>, accounts: List<String>, budgets: Map<String, Double>,
    limits: Map<String, Pair<Double, Long>>, onDrill: (String, List<Row>) -> Unit, onOpenCard: (String) -> Unit,
): List<HomeAlert> {
    if (f.period == "month" && f.month == Dates.todayMonth()) {
        // (over?, ratio, icon, title, detail, onClick)
        data class Alert(val over: Boolean, val ratio: Double, val icon: androidx.compose.ui.graphics.vector.ImageVector,
                         val title: String, val detail: String, val go: () -> Unit)
        val alerts = ArrayList<Alert>()
        val totals = Analytics.categoryTotals(allRows, f.month, "All")
        val dayNow = Dates.dayOfMonth(); val dimNow = Dates.daysInMonth(f.month)
        budgets.forEach { (c, b) ->
            val v = totals[c] ?: 0.0
            if (b > 0 && v < b * 0.8 && dayNow >= 5 && v / b > dayNow.toDouble() / dimNow + 0.2) {
                alerts.add(Alert(false, v / b, CatIcons.forCategory(c) ?: Icons.Rounded.Warning, c,
                    "Running ahead: " + (v / b * 100).toInt() + "% of the budget gone, " + (dayNow * 100 / dimNow) + "% of the month passed",
                ) { onDrill(c, allRows.filter { it.kind == Kind.EXPENSE && it.category == c && it.date.startsWith(f.month) }) })
            }
            if (b > 0 && v >= b * 0.8) {
                val over = v > b
                alerts.add(Alert(over, v / b, CatIcons.forCategory(c) ?: Icons.Rounded.Warning,
                    c,
                    if (over) money(v - b) + " over your " + money(b) + " budget"
                    else money(b - v) + " left of your " + money(b) + " budget",
                ) { onDrill(c, allRows.filter { it.kind == Kind.EXPENSE && it.category == c && it.date.startsWith(f.month) }) })
            }
        }
        accounts.filter { it.contains(" CC ") }.forEach { a ->
            val avail = limits[a]?.let { it.first - Analytics.cardUsedSince(allRows, a, it) }
            val total = limits["$a#total"]?.first
            if (avail != null && total != null && total > 0 && avail < total * 0.2) {
                val used = 1.0 - avail / total
                alerts.add(Alert(avail < total * 0.1, used, Icons.Rounded.CreditCard,
                    a + " is " + (used * 100).toInt() + "% used", money(avail) + " of " + money(total) + " left") { onOpenCard(a) })
            }
        }
        val shownAlerts = alerts.sortedByDescending { it.ratio }.take(3)
        return shownAlerts.map { a -> HomeAlert(a.title, a.over, (a.ratio * 100).toInt(), a.go) }
    }
    return emptyList()
}

// Recent payments as a strip of cards, newest first, with Add and See all.
@Composable internal fun RecentPanel(list: List<Row>, attention: Map<String, Attention>, onAdd: () -> Unit,
    onDrill: (String, List<Row>) -> Unit, onRowClick: (Row) -> Unit) {
    Panel {
        val recent = SplitMarks.forDisplay(list.filter { it.kind != Kind.INVEST }).newestFirst()
        // A payment that wants a look wears a small mark on its card (red: nothing sorted it; amber: a refund or a message
        // twice to check). Tapping the card opens the payment, where it is settled. The cards stay in date and time order.
        val strip = recent.take(10)
        Row(Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Eyebrow(stringResource(R.string.recent))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Row(Modifier.clip(RoundedCornerShape(20.dp)).background(ZColor.Ink).clickable { onAdd() }.testTag("add-transaction").padding(horizontal = 12.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically) {
                    androidx.compose.material3.Icon(Icons.Rounded.Add, null, tint = ZColor.Paper, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text(stringResource(R.string.add), color = ZColor.Paper, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                }
                Spacer(Modifier.width(12.dp))
                Text(stringResource(R.string.see_all), color = ZColor.Muted, fontSize = 12.sp, fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.clickable { onDrill("All transactions", recent) })
            }
        }
        Spacer(Modifier.height(8.dp))
        if (recent.isEmpty()) MutedText(stringResource(R.string.no_transactions_here))
        else Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            strip.forEach { t ->
                Column(
                    Modifier.width(150.dp).clip(RoundedCornerShape(14.dp)).background(ZColor.Paper)
                        .border(1.dp, ZColor.Line, RoundedCornerShape(14.dp))
                        .clickable { onRowClick(t) }.padding(12.dp),
                ) {
                    // Like a bank app's card: icon, which way the money went, name, amount and when.
                    val moneyIn = t.kind == Kind.INCOME || t.kind == Kind.REFUND || t.kind == Kind.BORROWED
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Top) {
                        val mark = attention[t.id]
                        MerchantTile(t.counterparty ?: "", if (mark == Attention.UNKNOWN) "" else t.category, 36.dp, t.kind)
                        Spacer(Modifier.weight(1f))
                        if (mark != null) {
                            Box(Modifier.size(22.dp).clip(CircleShape).background(if (mark == Attention.UNKNOWN) ZColor.WarnSoft else ZColor.AmberSoft)
                                .spoken(stringResource(when (mark) { Attention.UNKNOWN -> R.string.mark_unsorted; Attention.REFUND -> R.string.mark_refund; Attention.DUPLICATE -> R.string.mark_duplicate })),
                                contentAlignment = Alignment.Center) {
                                Text(when (mark) { Attention.UNKNOWN -> "!"; Attention.REFUND -> "?"; Attention.DUPLICATE -> "=" },
                                    color = if (mark == Attention.UNKNOWN) ZColor.Warn else ZColor.AmberInk, fontSize = 13.sp, fontWeight = FontWeight.ExtraBold, modifier = Unspoken)
                            }
                        } else androidx.compose.material3.Icon(if (moneyIn) Icons.Rounded.SouthWest else Icons.Rounded.NorthEast,
                            if (moneyIn) "Money in" else "Spent", tint = if (moneyIn) ZColor.Income else ZColor.Muted,
                            modifier = Modifier.size(18.dp))
                    }
                    Spacer(Modifier.height(8.dp))
                    Text(rowTitle(t), color = ZColor.Ink, fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text((if (moneyIn) "+" else "") + money(SplitMarks.wholeOf(t)?.let { it / 100.0 } ?: t.amount), color = if (moneyIn) ZColor.Income else ZColor.Ink,
                        fontSize = 16.sp, fontWeight = FontWeight.Bold)
                    val at = TxnTime.label(t)
                    // A split shows its mark here too: people for a split with people, a fork for categories.
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        if (t.id.contains('#')) {
                            val withPeople = t.id.substringBefore('#') in SplitMarks.people
                            androidx.compose.material3.Icon(if (withPeople) Icons.Rounded.Group else Icons.AutoMirrored.Rounded.CallSplit,
                                stringResource(if (withPeople) R.string.split_with_people else R.string.split_into_categories),
                                tint = ZColor.Muted, modifier = Modifier.size(13.dp))
                            Spacer(Modifier.width(4.dp))
                        }
                        MutedText(if (t.category == "Unknown" && t.kind == Kind.EXPENSE) stringResource(R.string.unknown_label) else (if (at.isNotEmpty()) "$at · " else "") + prettyDay(t.date), 11)
                    }
                }
            }
        }
    }
}

// Loans on Home: open ones as cards (the EMI is the big number), closed ones folded into a line each underneath.
@Composable internal fun LoansPanel(loanGroups: Map<String, List<Row>>, closedLoans: Map<String, String>,
    onDrill: (String, List<Row>) -> Unit, onSetClosed: (String, Boolean) -> Unit, tabs: @Composable () -> Unit) {
    Panel {
        tabs()
        Spacer(Modifier.height(10.dp))
        // Open loans as cards: the EMI is the one big number. Closed ones fold into a line each underneath.
        val byLatest = loanGroups.entries.sortedByDescending { e -> e.value.maxOf { it.date } }
        fun loanTitle(name: String): Pair<String, String> {
            val p = LoanLink.parts(name)
            return if (p == null) niceName(name) to "Loan" else (niceName(p.first) + " loan") to ("•• " + p.second)
        }
        val openLoans = byLatest.filter { it.key !in closedLoans }
        if (openLoans.isNotEmpty()) Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            openLoans.forEach { (name, rs) ->
                val last = rs.maxByOrNull { it.date }!!
                val logo = bankLogoRes(name)
                val (title, sub) = loanTitle(name)
                ClosableFrame(false, 16.dp, Modifier.width(260.dp), onToggle = {
                    onSetClosed(name, true)
                }) {
                    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(ZColor.Paper)
                        .border(1.dp, ZColor.Line, RoundedCornerShape(16.dp)).clickable { onDrill(name, rs.newestFirst()) }.padding(14.dp)) {
                        Row(Modifier.padding(end = 30.dp), verticalAlignment = Alignment.CenterVertically) {
                            Box(Modifier.size(38.dp).clip(RoundedCornerShape(11.dp)).background(Color.White).border(1.dp, ZColor.Line, RoundedCornerShape(11.dp)),
                                contentAlignment = Alignment.Center) {
                                if (logo != null) androidx.compose.foundation.Image(painter = androidx.compose.ui.res.painterResource(logo),
                                    contentDescription = null, modifier = Modifier.size(26.dp))
                                else BankMark(name)
                            }
                            Spacer(Modifier.width(10.dp))
                            Column(Modifier.weight(1f)) {
                                Text(title, color = ZColor.Ink, fontSize = 15.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(sub, color = ZColor.Muted, fontSize = 12.sp)
                            }
                        }
                        Spacer(Modifier.height(12.dp))
                        Text(stringResource(R.string.emi_every_month), color = ZColor.Muted, fontSize = 12.sp)
                        Text(privateMoney(last.amount), color = ZColor.Ink, fontSize = 24.sp, fontWeight = FontWeight.Bold)
                        Spacer(Modifier.height(6.dp))
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                            Text(stringResource(R.string.paid, rs.size), color = ZColor.Ink, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                            Text(" · " + privateMoney(rs.rupees()), color = ZColor.Muted, fontSize = 13.sp, modifier = Modifier.weight(1f))
                            Text(stringResource(R.string.last) + prettyDay(last.date), color = ZColor.Muted, fontSize = 12.sp)
                        }
                    }
                }
            }
        }
        byLatest.filter { it.key in closedLoans }.forEach { (name, rs) ->
            val ice = Color(0xFF6FA8D6)
            val (title, sub) = loanTitle(name)
            Spacer(Modifier.height(10.dp))
            Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).border(1.dp, ZColor.Line, RoundedCornerShape(12.dp))
                .clickable { onDrill(name, rs.newestFirst()) }.padding(horizontal = 12.dp, vertical = 9.dp),
                verticalAlignment = Alignment.CenterVertically) {
                Text("❄", color = ice, fontSize = 14.sp)
                Spacer(Modifier.width(8.dp))
                Text("$title $sub · closed · ${plural(rs.size, "EMI", "EMIs")}", color = ZColor.Muted, fontSize = 13.sp,
                    maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                Text(stringResource(R.string.reopen), color = ZColor.Accent, fontSize = 13.sp, fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.clip(RoundedCornerShape(8.dp)).clickable { onSetClosed(name, false) }
                        .padding(horizontal = 4.dp, vertical = 2.dp))
            }
        }
    }
}

// People: one line with what you are owed and what you owe; the people themselves are on Dues › People.
@Composable internal fun PeoplePanel(allRows: List<Row>, repaid: Map<String, Double>, onOpenPeople: () -> Unit) {
    val peopleBal = remember(allRows, repaid) { personBalances(allRows, repaid) }
    if (peopleBal.isNotEmpty()) {
        val get = peopleBal.sumOf { it.net.coerceAtLeast(0.0) }
        val pay = peopleBal.sumOf { (-it.net).coerceAtLeast(0.0) }
        Panel {
            Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).clickable { onOpenPeople() }, verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Eyebrow(stringResource(R.string.people_card))
                    Spacer(Modifier.height(4.dp))
                    Text(stringResource(R.string.people_card_sub, money(get), money(pay)), color = ZColor.Ink, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                }
                Text("›", color = ZColor.Accent, fontSize = 20.sp, fontWeight = FontWeight.Bold)
            }
        }
    }
}
