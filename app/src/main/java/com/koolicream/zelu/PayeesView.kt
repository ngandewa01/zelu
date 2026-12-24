package com.koolicream.zelu
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Search

import androidx.compose.ui.res.stringResource

import androidx.compose.material.icons.rounded.Apps
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material.icons.rounded.Payments
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.FiberNew
import androidx.compose.material.icons.rounded.Group
import androidx.compose.material.icons.rounded.Leaderboard
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.animation.core.tween
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog

@Composable internal fun PayeesView(
    list: List<Row>, onDrill: (String, List<Row>) -> Unit,
    fixedSet: Analytics.FixedSet,
    allRows: List<Row> = emptyList(),
    periodLabel: String = "",   // the picker's range, so Top payees says which window it covers
    onOpenPayee: (String) -> Unit = {},
    onMerge: (String, String) -> Unit = { _, _ -> },   // (from, into): the first name becomes the second
) {
    // Only payments with a name are payees: ones Zelu could not name would otherwise pile up under their category
    // ("Unknown · 136 visits") as if they were one shop.
    // Worked out once per list, not on every redraw: with "All time" there are thousands of payments.
    val named = remember(list) { list.filter { !it.counterparty.isNullOrBlank() } }
    val spend = remember(named) { named.filter { it.kind == Kind.EXPENSE } }
    val payees = remember(named) { Analytics.byPayee(named) }
    // Loan EMIs are large and fixed, so they would top every ranking: Top this month leaves them out and shows them as one line.
    val loanPayees = remember(payees) { payees.filter { p -> p.cats.isNotEmpty() && p.cats.all { it == "EMI" } } }
    val ranked = remember(payees, loanPayees) { val loans = loanPayees.map { it.name }.toHashSet(); payees.filter { it.name !in loans } }
    var query by remember { mutableStateOf("") }
    var sort by remember { mutableStateOf("amount") }
    var sortOpen by remember { mutableStateOf(false) }
    var limit by remember { mutableStateOf(10) }
    fun nameOf(r: Row) = r.counterparty?.takeIf { it.isNotBlank() } ?: r.category
    val lastDate = remember(spend) { spend.groupBy { nameOf(it) }.mapValues { e -> e.value.maxOf { it.date } } }
    // The month this view is about: the newest payment's month, so a month picked at the top is followed.
    val viewMonth = remember(spend) { spend.maxOfOrNull { it.date }?.take(7) ?: Dates.todayMonth() }

    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Bottom) {
        Text(stringResource(R.string.who_you_paid), color = ZColor.Ink, fontSize = 30.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
    }
    if (payees.isEmpty()) { Panel { MutedText(stringResource(R.string.no_payments_in_this_view)) }; return }

    // Who you pay month after month, and who is new this month: worked out first, so every row can carry a small tag.
    val regularsAll = remember(allRows, viewMonth) { PatternMath.regulars(allRows.filter { !it.counterparty.isNullOrBlank() }, viewMonth) }
    val regularNames = remember(regularsAll) { regularsAll.map { it.name }.toSet() }
    val perMonth = remember(regularsAll) { regularsAll.associate { it.name to it.perMonth } }
    val firstSeen = remember(allRows) {
        val m = HashMap<String, String>()
        allRows.filter { it.kind == Kind.EXPENSE }.forEach { r -> val n = nameOf(r); val cur = m[n]; if (cur == null || r.date < cur) m[n] = r.date }
        m
    }
    val freshAll = remember(payees, firstSeen, viewMonth) { payees.filter { firstSeen[it.name]?.startsWith(viewMonth) == true } }
    val freshNames = remember(freshAll) { freshAll.map { it.name }.toSet() }
    val topNames = remember(ranked) { ranked.take(5).map { it.name }.toSet() }
    val periodTotal = remember(payees) { payees.sumOf { it.amount }.coerceAtLeast(1.0) }

    @Composable fun payeeRow(p: Analytics.Payee, tags: Boolean = true, share: Boolean = false) {
        val c0 = p.cats.firstOrNull() ?: "Unknown"
        Row(Modifier.fillMaxWidth().clip(zRound(10.dp)).clickable { onOpenPayee(p.name) }.padding(vertical = 9.dp),
            verticalAlignment = Alignment.CenterVertically) {
            MerchantTile(p.name, c0, 36.dp)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                // The name has the whole line (two if needed); the tag sits on the small line under it.
                Text(niceName(p.name), color = ZColor.Ink, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, maxLines = 2, overflow = TextOverflow.Ellipsis, lineHeight = 19.sp)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    // "Regular" for someone paid month after month, "First time" for someone first paid this month. Same size for both.
                    val regular = p.name in regularNames
                    if (tags && (regular || p.name in freshNames)) Text(stringResource(if (regular) R.string.tag_regular else R.string.tag_first_time),
                        color = if (regular) ZColor.Accent else ZColor.Income, fontSize = 11.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, lineHeight = 14.sp,
                        modifier = Modifier.padding(end = 6.dp).clip(zRound(5.dp)).background(if (regular) ZColor.Tile else ZColor.IncomeSoft)
                            .padding(horizontal = 6.dp, vertical = 1.dp))
                    MutedText(plural(p.count, "visit", "visits") + " · " + p.cats.joinToString(", ") { customLabel(it) }, 11, oneLine = true)
                }
            }
            Spacer(Modifier.width(14.dp))
            Column(horizontalAlignment = Alignment.End) {
                Text(money(p.amount), fontFamily = ZStyle.num, color = ZColor.Ink, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
                val pm = perMonth[p.name]
                if (pm != null) MutedText(stringResource(R.string.a_month_amount, money(pm)), 11)
                else lastDate[p.name]?.let { MutedText(prettyDate(it) + if (share) " · " + Math.round(p.amount / periodTotal * 100) + "%" else "", 11) }
            }
        }
    }

    // Search first: typing turns the page into one list of matches.
    Spacer(Modifier.height(12.dp))
    OutlinedTextField(
        value = query, onValueChange = { query = it; limit = 10 }, singleLine = true, shape = zRound(22.dp),
        placeholder = { Text(stringResource(R.string.search_payee)) }, modifier = Modifier.fillMaxWidth(),
        leadingIcon = { androidx.compose.material3.Icon(androidx.compose.material.icons.Icons.Rounded.Search, null, tint = ZColor.Muted, modifier = Modifier.size(20.dp)) },
        trailingIcon = if (query.isEmpty()) null else ({
            androidx.compose.material3.Icon(androidx.compose.material.icons.Icons.Rounded.Close, stringResource(R.string.clear), tint = ZColor.Muted,
                modifier = Modifier.size(32.dp).clip(androidx.compose.foundation.shape.CircleShape).clickable { query = ""; limit = 10 }.padding(6.dp))
        }),
    )
    val q = query.trim().lowercase()
    if (q.isNotEmpty()) {
        val found = payees.filter { it.name.lowercase().contains(q) }
        Panel {
            if (found.isEmpty()) MutedText(stringResource(R.string.no_payee_matches))
            else { Eyebrow(plural(found.size, "payee", "payees")); found.forEach { payeeRow(it) } }
        }
        return
    }

    // Two names that look like one payee ("Indian Railways" and "Indian Railways Ticketing"): offer to join them.
    var dismissedDup by remember { mutableStateOf<String?>(null) }
    val dup = remember(payees) { likelySamePayee(payees) }
    if (dup != null && dup.first.name + "|" + dup.second.name != dismissedDup) {
        // The less-used name becomes the more-used one.
        val (from, into) = if (dup.first.count > dup.second.count) dup.second to dup.first else dup.first to dup.second
        Spacer(Modifier.height(12.dp))
        Row(Modifier.fillMaxWidth().clip(zRound(18.dp)).background(ZColor.Tile).padding(start = 14.dp, top = 10.dp, bottom = 10.dp, end = 6.dp),
            verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(stringResource(R.string.dup_payee_title), color = ZColor.Ink, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                Text(stringResource(R.string.dup_payee_body, niceName(from.name), niceName(into.name)), color = ZColor.Muted, fontSize = 12.sp, lineHeight = 15.sp)
            }
            ZGlyph("✕", color = ZColor.Muted, fontSize = 13.sp, fontWeight = FontWeight.SemiBold,
                modifier = Modifier.clip(androidx.compose.foundation.shape.CircleShape).clickable { dismissedDup = dup.first.name + "|" + dup.second.name }.padding(10.dp))
            Text(stringResource(R.string.merge_word), color = ZColor.AccentInk, fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold,
                modifier = Modifier.zFill(zRound(24.dp), ZColor.Accent).clickable { onMerge(from.name, into.name) }.padding(horizontal = 16.dp, vertical = 15.dp))
            Spacer(Modifier.width(4.dp))
        }
    }

    // Top 5: the everyday payees that took the most, as bars that grow in one after another; loans stay one line below.
    Panel {
        Eyebrow(stringResource(R.string.top_this_month) + if (periodLabel.isNotBlank()) " · $periodLabel" else "")
        Spacer(Modifier.height(8.dp))
        val top5 = ranked.take(5)
        val maxAmt = top5.firstOrNull()?.amount?.coerceAtLeast(1.0) ?: 1.0
        var grown by remember(top5) { mutableStateOf(false) }
        LaunchedEffect(top5) { grown = true }
        val still = noMotion()
        top5.forEachIndexed { i, p ->
            val frac by androidx.compose.animation.core.animateFloatAsState(
                if (grown || still) (p.amount / maxAmt).toFloat().coerceIn(0.02f, 1f) else 0f,
                tween(if (still) 0 else 520, delayMillis = if (still) 0 else i * 60, easing = ZEaseOut), label = "topBar")
            // The payee's logo beside its bar (the same one as in the list and on the payment page); the bar starts under the name.
            Row(Modifier.fillMaxWidth().clip(zRound(8.dp)).clickable { onOpenPayee(p.name) }.padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            MerchantTile(p.name, p.cats.firstOrNull() ?: "Unknown", 40.dp)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(niceName(p.name), color = ZColor.Ink, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                    Spacer(Modifier.width(8.dp))
                    Text(money(p.amount), fontFamily = ZStyle.num, color = ZColor.Ink, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
                }
                Spacer(Modifier.height(8.dp))
                Box(Modifier.fillMaxWidth().height(8.dp).clip(zRound(4.dp)).background(ZColor.Tile)) {
                    Box(Modifier.fillMaxWidth(frac).fillMaxHeight().clip(zRound(4.dp)).background(if (i == 0) ZColor.Accent else ZColor.Accent.copy(alpha = 0.55f)))
                }
            }
            }
        }
        if (loanPayees.isNotEmpty()) {
            val loanRows = spend.filter { r -> r.category == "EMI" && loanPayees.any { it.name == nameOf(r) } }
            Row(Modifier.fillMaxWidth().clip(zRound(8.dp)).clickable { onDrill("Loan EMIs", loanRows) }.padding(vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically) {
                Text(stringResource(R.string.loan_emis) + " · " + plural(loanPayees.size, "loan", "loans") + " ›", color = ZColor.Muted, fontSize = 13.sp, modifier = Modifier.weight(1f))
                Text(money(loanPayees.sumOf { it.amount }), fontFamily = ZStyle.num, color = ZColor.Muted, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
            }
        }
    }

    // Everyone, with quick filters and one sort menu.
    val sortLabels = mapOf("amount" to stringResource(R.string.amount_2), "count" to stringResource(R.string.most_paid),
        "recent" to stringResource(R.string.recent), "az" to stringResource(R.string.a_to_z))
    val sorted = remember(payees, sort, lastDate) { when (sort) {
        "count" -> payees.sortedByDescending { it.count }
        "recent" -> payees.sortedByDescending { lastDate[it.name] ?: "" }
        "az" -> payees.sortedBy { niceName(it.name).lowercase() }
        else -> payees
    } }
    // The chips come from these payees: regulars, and the three categories that most of them fall in.
    var chipF by remember { mutableStateOf<String?>(null) }
    val regularKey = "\u0001regulars"
    val chipCats = remember(payees) {
        payees.mapNotNull { it.cats.firstOrNull() }.filter { it != "Unknown" }.groupingBy { it }.eachCount().entries.sortedByDescending { it.value }.take(3).map { it.key }
    }
    val newKey = "\u0001new"
    val ordered = sorted.filter { p -> when (chipF) { null -> true; regularKey -> p.name in regularNames; newKey -> p.name in freshNames; else -> chipF in p.cats } }
    Spacer(Modifier.height(12.dp))
    Panel {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.weight(1f)) { Eyebrow(stringResource(R.string.everyone) + " · " + ordered.size) }
            Box {
                Text((sortLabels[sort] ?: "") + " ▾", color = ZColor.Accent, fontSize = 13.sp, fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.clip(zRound(10.dp)).clickable { sortOpen = true }.padding(horizontal = 8.dp, vertical = 4.dp))
                ZMenu(expanded = sortOpen, onDismissRequest = { sortOpen = false }) {
                    sortLabels.forEach { (k, label) ->
                        androidx.compose.material3.DropdownMenuItem(text = { Text(label) }, onClick = { sort = k; sortOpen = false; limit = 10 })
                    }
                }
            }
        }
        if (payees.size > 5) {
            Spacer(Modifier.height(8.dp))
            Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Chip(stringResource(R.string.chip_all_plain) + " " + payees.size, chipF == null) { chipF = null; limit = 10 }
                val nReg = payees.count { it.name in regularNames }
                if (nReg > 0) Chip(stringResource(R.string.regulars) + " " + nReg, chipF == regularKey) { chipF = if (chipF == regularKey) null else regularKey; limit = 10 }
                if (freshAll.isNotEmpty() && firstSeen.size > freshAll.size) Chip(stringResource(R.string.new_in_month, Dates.monthLong(viewMonth)) + " " + freshAll.size, chipF == newKey) { chipF = if (chipF == newKey) null else newKey; limit = 10 }
                chipCats.forEach { c -> Chip(customLabel(c) + " " + payees.count { c in it.cats }, chipF == c) { chipF = if (chipF == c) null else c; limit = 10 } }
            }
        }
        ordered.take(limit).forEach { payeeRow(it) }
        if (ordered.size > limit) {
            Spacer(Modifier.height(8.dp))
            OutlineMore(stringResource(R.string.show_10_more) + (ordered.size - limit) + " left)") { limit += 10 }
        }
        if (limit > 10) {
            Spacer(Modifier.height(8.dp))
            OutlineMore(stringResource(R.string.show_less)) { limit = 10 }
        }
    }
}

// Two payees where one name is the whole-word start of the other ("Indian Railways" / "Indian Railways Ticketing") are
// probably one. Loans are left alone (their numbers tell them apart), and the pair with the most money is offered first.
private val NOT_WORD = Regex("[^a-z0-9 ]")
private val SPACES = Regex("\\s+")

// Finds a pair where one name is the other plus more words ("Indian Railways" / "Indian Railways Ticketing"). Names are
// cleaned once and sorted, so each name only looks at the names that start with it, not at every other payee.
private fun likelySamePayee(payees: List<Analytics.Payee>): Pair<Analytics.Payee, Analytics.Payee>? {
    fun norm(s: String) = SPACES.replace(NOT_WORD.replace(s.lowercase(), " ").trim(), " ")
    val clean = payees.filter { "EMI" !in it.cats }.map { norm(it.name) to it }.sortedBy { it.first }
    val keys = clean.map { it.first }
    var best: Pair<Analytics.Payee, Analytics.Payee>? = null
    for ((na, a) in clean) {
        if (na.length < 5) continue
        val prefix = "$na "
        var i = keys.binarySearch(prefix).let { if (it < 0) -it - 1 else it }
        while (i < clean.size && keys[i].startsWith(prefix)) {
            val b = clean[i].second
            if (b !== a && (best == null || a.amount + b.amount > best.first.amount + best.second.amount)) best = a to b
            i++
        }
    }
    return best
}

// ---------- Investments ----------

@Composable internal fun InvestView(allRows: List<Row>, onDrill: (String, List<Row>) -> Unit) {
    val inv = Analytics.investments(allRows)
    Text(stringResource(R.string.investments), color = ZColor.Ink, fontSize = 30.sp, fontWeight = FontWeight.SemiBold)
    if (inv.isEmpty()) {
        Panel { MutedText(stringResource(R.string.pf_nps_and_fund_contributions)) }
        return
    }
    // What you put in is what left your account; a maturity or withdrawal coming back is shown apart, not added to it.
    val putIn = inv.filter { it.direction == Dir.DEBIT }
    val cameBack = inv.filter { it.direction == Dir.CREDIT }
    Panel {
        Eyebrow(stringResource(R.string.contributed))
        Spacer(Modifier.height(4.dp))
        Text(money(putIn.sumOf { it.amount }), fontFamily = ZStyle.num, color = ZColor.Income, fontSize = 30.sp, fontWeight = FontWeight.SemiBold)
        if (cameBack.isNotEmpty()) {
            Spacer(Modifier.height(4.dp))
            Text(stringResource(R.string.came_back_to_you, money(cameBack.sumOf { it.amount })), color = ZColor.Muted, fontSize = 13.sp,
                modifier = Modifier.clickable { onDrill("Came back to you", cameBack) })
        }
        Spacer(Modifier.height(4.dp))
        MutedText(stringResource(R.string.kept_out_of_spending_and), 11)
    }
    fun typeOf(r: Row) = r.counterparty?.takeIf { it.isNotBlank() } ?: "Investment"
    val byType = putIn.groupBy { typeOf(it) }
        .map { (name, rows) -> Triple(name, rows.sumOf { it.amount }, rows.size) }
        .sortedByDescending { it.second }
    val top = byType.firstOrNull()?.second ?: 1.0
    Panel {
        Eyebrow(stringResource(R.string.by_type))
        byType.forEachIndexed { i, (name, amt, cnt) ->
            Spacer(Modifier.height(if (i == 0) 8.dp else 14.dp))
            Column(Modifier.fillMaxWidth().clip(zRound(10.dp))
                .clickable { onDrill(name, putIn.filter { typeOf(it) == name }) }) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    MerchantTile(name, "Investment", 32.dp)
                    Spacer(Modifier.width(10.dp))
                    Column(Modifier.weight(1f)) {
                        Text(niceName(name), color = ZColor.Ink, fontSize = 14.sp, fontWeight = FontWeight.SemiBold,
                            maxLines = 1, overflow = TextOverflow.Ellipsis)
                        MutedText("$cnt ${if (cnt == 1) "contribution" else "contributions"}", 11)
                    }
                    Text(money(amt), fontFamily = ZStyle.num, color = ZColor.Ink, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                }
                Spacer(Modifier.height(7.dp))
                Meter((amt / top).toFloat(), catColor("Investment"))
            }
        }
    }
}

// ---------- Dues & Reminders ----------

// One style for every show more / show less button on this page: a full-width soft bar with the label centred.
@Composable internal fun MoreButton(label: String, onClick: () -> Unit) {
    Box(Modifier.fillMaxWidth().clip(zRound(12.dp)).background(ZColor.Tile).clickable { onClick() }.padding(vertical = 11.dp),
        contentAlignment = Alignment.Center) {
        Text(label, color = ZColor.Accent, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
    }
}

// The quiet "show more" on the payee list: an outline, so it reads as secondary to the rows above it.
@Composable private fun OutlineMore(label: String, onClick: () -> Unit) {
    Box(Modifier.fillMaxWidth().clip(zRound(12.dp)).border(1.dp, ZColor.Line, zRound(12.dp)).clickable { onClick() }.padding(vertical = 12.dp),
        contentAlignment = Alignment.Center) {
        Text(label, color = ZColor.Accent, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
    }
}
