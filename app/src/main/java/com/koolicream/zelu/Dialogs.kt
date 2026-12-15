package com.koolicream.zelu
import androidx.compose.material.icons.rounded.AccountBalanceWallet
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.AccountBalance
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Search

import androidx.compose.material.icons.rounded.Celebration
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.imePadding
import androidx.compose.ui.res.stringResource

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.Flag
import androidx.compose.material.icons.rounded.Storefront
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.material.icons.rounded.CallSplit
import androidx.compose.material.icons.rounded.Category
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Savings
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.rounded.Group
import androidx.compose.material.icons.automirrored.rounded.CallSplit
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.OutlinedTextField
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog

// A list of payments (all of them, a search, what needs a category) as a page: Back closes it, and a long list only draws
// what is on screen. Quick chips narrow it in one tap; the funnel has the rest (type, category, account, sort). Payments sit
// under their day, with that day's spending, and the day heading stays at the top while you scroll through it.
@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable internal fun DrillDialog(
    title: String, rows: List<Row>, onRowClick: (Row) -> Unit, onDismiss: () -> Unit,
    onRecategorize: ((String?, String, Kind, String) -> Unit)? = null, onNewCat: ((((String) -> Unit)) -> Unit)? = null,
) {
    // The page lifts above the keyboard, so what you type stays in sight.
    Dialog(onDismissRequest = onDismiss, properties = androidx.compose.ui.window.DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
        Box(Modifier.fillMaxSize().background(ZColor.Paper).systemBarsPadding().imePadding()) {
            Picking.bar?.invoke()
            // Filters belong to this list: what kind of money, which category, and a search. They start clear each time.
            var kindF by remember { mutableStateOf("all") }
            var catF by remember { mutableStateOf<String?>(null) }
            var accF by remember { mutableStateOf<String?>(null) }
            var bigF by remember { mutableStateOf(false) }
            var uncatF by remember { mutableStateOf(false) }
            var highFirst by remember { mutableStateOf(false) }
            var q by remember { mutableStateOf("") }
            var filtering by remember { mutableStateOf(false) }
            var sorting by remember { mutableStateOf<Row?>(null) }
            val all = remember(rows) { SplitMarks.forDisplay(rows).newestFirst() }
            val sorted = all.filter { r ->
                (kindF == "all" || (kindF == "spent" && r.kind == Kind.EXPENSE) || (kindF == "in" && r.direction == Dir.CREDIT && r.kind != Kind.IGNORE) ||
                    (kindF == "ignored" && r.kind == Kind.IGNORE) || (kindF == "lent" && r.kind == Kind.LENT)) &&
                    (catF == null || r.category == catF) &&
                    (accF == null || r.account == accF) &&
                    (!bigF || r.amount >= 1000.0) &&
                    (!uncatF || (r.kind == Kind.EXPENSE && r.category == "Unknown")) &&
                    (q.isBlank() || listOf(r.counterparty ?: "", r.category, r.raw, Notes.of(r) ?: "").any { it.contains(q.trim(), ignoreCase = true) })
            }.let { l -> if (highFirst) l.sortedByDescending { it.paise } else l }
            val on = kindF != "all" || catF != null || accF != null || bigF || uncatF || highFirst
            OfferForPicking(sorted)
            // Quick chips come from this list itself: its busiest categories, what is lent, the big ones, what needs sorting.
            val topCats = remember(all) {
                all.filter { it.kind == Kind.EXPENSE && it.category != "Unknown" }.groupingBy { it.category }.eachCount().entries
                    .sortedByDescending { it.value }.take(4).map { it.key }
            }
            val lentSum = remember(all) { all.filter { it.kind == Kind.LENT }.rupees() }
            val anyBig = remember(all) { all.any { it.amount >= 1000.0 } }
            val unsortedN = remember(all) { all.count { it.kind == Kind.EXPENSE && it.category == "Unknown" } }
            fun clearChips() { kindF = "all"; catF = null; bigF = false; uncatF = false }
            val byDay = if (highFirst) null else sorted.groupBy { it.date }
            LazyColumn(Modifier.fillMaxSize(), contentPadding = androidx.compose.foundation.layout.PaddingValues(
                start = 18.dp, end = 18.dp, top = 28.dp, bottom = if (Picking.active) 150.dp else 32.dp)) {
                item {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        TopIcon(stringResource(R.string.back), onClick = onDismiss) { Text("‹", color = ZColor.Ink, fontSize = 22.sp, modifier = Unspoken) }
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Text(title, color = ZColor.Ink, fontSize = 20.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            MutedText("${sorted.size} ${if (sorted.size == 1) "entry" else "entries"} · ${money(sorted.rupees())}", 12)
                        }
                        TopIcon(stringResource(R.string.filters), onClick = { filtering = true }, dot = on, dotLabel = "some are on") { FunnelIcon() }
                    }
                    Spacer(Modifier.height(10.dp))
                    OutlinedTextField(value = q, onValueChange = { q = it }, singleLine = true, placeholder = { Text(stringResource(R.string.search_merchant_hint), fontSize = 14.sp) },
                        textStyle = androidx.compose.material3.LocalTextStyle.current.copy(fontSize = 14.sp),
                        leadingIcon = { androidx.compose.material3.Icon(androidx.compose.material.icons.Icons.Rounded.Search, null, tint = ZColor.Muted, modifier = Modifier.size(20.dp)) },
                        trailingIcon = if (q.isEmpty()) null else ({
                            androidx.compose.material3.Icon(androidx.compose.material.icons.Icons.Rounded.Close, stringResource(R.string.clear), tint = ZColor.Muted,
                                modifier = Modifier.size(32.dp).clip(androidx.compose.foundation.shape.CircleShape).clickable { q = "" }.padding(6.dp))
                        }),
                        modifier = Modifier.fillMaxWidth())
                    // One-tap narrowing: tap a chip to apply it, tap it again for everything.
                    if (all.size > 1) Row(Modifier.fillMaxWidth().padding(top = 10.dp).horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        @Composable fun chip(label: String, active: Boolean, warn: Boolean = false, set: () -> Unit) {
                            Text(label, color = if (active) ZColor.Paper else if (warn) ZColor.Warn else ZColor.Muted, fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold, maxLines = 1,
                                modifier = Modifier.clip(RoundedCornerShape(16.dp)).background(if (active) ZColor.Ink else if (warn) ZColor.WarnSoft else ZColor.Card)
                                    .clickable { val was = active; clearChips(); if (!was) set() }.padding(horizontal = 13.dp, vertical = 7.dp))
                        }
                        val plain = kindF == "all" && catF == null && !bigF && !uncatF
                        Text(stringResource(R.string.chip_all, all.size), color = if (plain) ZColor.Paper else ZColor.Muted, fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold, maxLines = 1,
                            modifier = Modifier.clip(RoundedCornerShape(16.dp)).background(if (plain) ZColor.Ink else ZColor.Card).clickable { clearChips() }.padding(horizontal = 13.dp, vertical = 7.dp))
                        if (unsortedN > 0) chip(stringResource(R.string.acct_uncategorised, unsortedN), uncatF, warn = true) { uncatF = true }
                        topCats.forEach { c -> chip(catName(c), catF == c && kindF == "all") { catF = c } }
                        if (lentSum > 0) chip(stringResource(R.string.chip_lent, "₹" + shortAmt(lentSum)), kindF == "lent") { kindF = "lent" }
                        if (anyBig) chip(stringResource(R.string.chip_over, "₹1,000"), bigF) { bigF = true }
                    }
                    // Picking several is only by long-press, so say so once.
                    if (sorted.size > 1) OnceHint("pick_long_press", stringResource(R.string.hint_long_press))
                    Spacer(Modifier.height(8.dp))
                }
                val sortIt: ((Row) -> Unit)? = if (onRecategorize != null && onNewCat != null) ({ r: Row -> sorting = r }) else null
                if (byDay == null) {
                    // By amount, the day headings give way to a plain ranking, each payment with its own date.
                    items(sorted, key = { it.id }) { TxnRow(it, false, onRowClick, onPickCategory = sortIt, lentTag = true) }
                } else byDay.forEach { (day, rs) ->
                    stickyHeader(key = "day$day") {
                        val spent = rs.filter { it.kind == Kind.EXPENSE }.rupees()
                        Row(Modifier.fillMaxWidth().background(ZColor.Paper).padding(top = 8.dp, bottom = 4.dp, start = 2.dp), verticalAlignment = Alignment.CenterVertically) {
                            Box(Modifier.weight(1f)) { Eyebrow(prettyDate(day)) }
                            if (spent > 0) MutedText(money(spent), 12)
                        }
                    }
                    items(rs, key = { it.id }) { TxnRow(it, false, onRowClick, onPickCategory = sortIt, showDate = false, lentTag = true) }
                }
            }
            sorting?.let { r -> if (onRecategorize != null && onNewCat != null) QuickCategoryDialog(r, onRecategorize, onNewCat) { sorting = null } }
            if (filtering) Dialog(onDismissRequest = { filtering = false }) {
                Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(ZColor.Card).padding(18.dp)) {
                    val cats = remember(all) { all.map { it.category }.distinct().sorted() }
                    val accts = remember(all) { all.map { it.account }.filter { it.isNotBlank() }.distinct().sorted() }
                    PickList(listOf(
                        stringResource(R.string.filter_type) to listOf(
                            kindPick("all", stringResource(R.string.filter_all), kindF == "all") { kindF = "all" },
                            kindPick("expense", stringResource(R.string.filter_spent), kindF == "spent") { kindF = "spent" },
                            kindPick("income", stringResource(R.string.filter_in), kindF == "in") { kindF = "in" },
                            kindPick("lent", stringResource(R.string.filter_lent), kindF == "lent") { kindF = "lent" },
                            kindPick("ignore", stringResource(R.string.filter_ignored), kindF == "ignored") { kindF = "ignored" },
                        ),
                        stringResource(R.string.filter_category) to (listOf(kindPick("all", stringResource(R.string.filter_all), catF == null) { catF = null }) +
                            cats.map { c -> catPick(c, catF == c) { catF = c } }),
                    ) + (if (accts.size > 1) listOf(stringResource(R.string.filter_account) to (listOf(kindPick("all", stringResource(R.string.filter_all), accF == null) { accF = null }) +
                        accts.map { a -> Pick(androidx.compose.material.icons.Icons.Rounded.AccountBalance, a, ZColor.Accent, accF == a) { accF = a } })) else emptyList()) +
                        listOf(stringResource(R.string.filter_sort) to listOf(
                            Pick(androidx.compose.material.icons.Icons.Rounded.CalendarMonth, stringResource(R.string.sort_newest), ZColor.Accent, !highFirst) { highFirst = false },
                            Pick(androidx.compose.material.icons.Icons.Rounded.AccountBalanceWallet, stringResource(R.string.sort_highest), ZColor.Accent, highFirst) { highFirst = true },
                        )))
                    Spacer(Modifier.height(12.dp))
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End, verticalAlignment = Alignment.CenterVertically) {
                        Text(stringResource(R.string.clear_all), color = ZColor.Muted, fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.clip(RoundedCornerShape(10.dp)).clickable { clearChips(); accF = null; highFirst = false }.padding(12.dp))
                        Spacer(Modifier.width(6.dp))
                        Box(Modifier.clip(RoundedCornerShape(20.dp)).background(ZColor.Ink).clickable { filtering = false }
                            .padding(horizontal = 22.dp, vertical = 10.dp)) {
                            Text(stringResource(R.string.done), color = ZColor.Paper, fontWeight = FontWeight.SemiBold)
                        }
                    }
                }
            }
        }
    }
}

// One category's monthly limit, opened from its row on Spend. Leave it empty or press Remove to have none.
@Composable internal fun CategoryBudgetDialog(category: String, current: Double, onSave: (Double) -> Unit, onDismiss: () -> Unit) {
    var text by remember { mutableStateOf(if (current > 0) fmtPlain(current) else "") }
    Dialog(onDismissRequest = onDismiss) {
        Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(ZColor.Card).padding(20.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                MerchantTile("", category, 36.dp)
                Spacer(Modifier.width(12.dp))
                Text(stringResource(R.string.category_budget_title, category), color = ZColor.Ink, fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
            }
            Spacer(Modifier.height(14.dp))
            OutlinedTextField(
                value = text, onValueChange = { v -> text = v.filter { it.isDigit() || it == '.' } },
                singleLine = true, placeholder = { Text(stringResource(R.string.per_month)) },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), modifier = Modifier.fillMaxWidth(),
            )
            Spacer(Modifier.height(14.dp))
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                if (current > 0) Text(stringResource(R.string.remove_budget), color = ZColor.Warn, fontSize = 14.sp, fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.clip(RoundedCornerShape(10.dp)).clickable { onSave(0.0) }.padding(horizontal = 10.dp, vertical = 8.dp))
                Spacer(Modifier.weight(1f))
                Box(Modifier.clip(RoundedCornerShape(20.dp)).background(ZColor.Ink)
                    .clickable { onSave(text.toDoubleOrNull() ?: 0.0) }.padding(horizontal = 22.dp, vertical = 10.dp)) {
                    Text(stringResource(R.string.save), color = ZColor.Paper, fontWeight = FontWeight.SemiBold)
                }
            }
        }
    }
}

@Composable internal fun BudgetsDialog(
    cats: List<String>, budgets: Map<String, Double>, fixed: Map<String, Double>,
    onSet: (String, Double) -> Unit, onFixed: (String, Double) -> Unit, onDismiss: () -> Unit,
    monthly: Double = 0.0, onMonthly: (() -> Unit)? = null,
) {
    val names = remember { mutableStateListOf<String>().apply { addAll(cats) } }
    val drafts = remember {
        mutableStateMapOf<String, String>().apply { cats.forEach { c -> (budgets[c] ?: fixed[c])?.let { put(c, fmtPlain(it)) } } }
    }
    val flags = remember { mutableStateMapOf<String, Boolean>().apply { fixed.keys.forEach { put(it, true) } } }
    var newName by remember { mutableStateOf("") }
    Dialog(onDismissRequest = onDismiss) {
        Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(ZColor.Card).padding(20.dp)) {
            Text(stringResource(R.string.budgets), color = ZColor.Ink, fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
            Spacer(Modifier.height(6.dp))
            MutedText(stringResource(R.string.a_monthly_limit_per_category), 12)
            Spacer(Modifier.height(12.dp))
            // The month's total limit sits on top, so every budget is in one place.
            if (onMonthly != null) {
                Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(ZColor.Tile).clickable { onMonthly() }
                    .padding(horizontal = 14.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(stringResource(R.string.monthly_total), color = ZColor.Ink, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                    Text((if (monthly > 0) money(monthly) else stringResource(R.string.not_set)) + "  ›", color = ZColor.Accent, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                }
                Spacer(Modifier.height(10.dp))
            }
            Column(Modifier.heightIn(max = 380.dp).verticalScroll(rememberScrollState())) {
                names.forEach { c ->
                    Row(Modifier.fillMaxWidth().padding(vertical = 5.dp), verticalAlignment = Alignment.CenterVertically) {
                        MerchantTile("", c, 30.dp)
                        Spacer(Modifier.width(8.dp))
                        Text(c, color = ZColor.Ink, fontSize = 14.sp, modifier = Modifier.weight(1f),
                            maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Chip(stringResource(R.string.fixed), flags[c] == true) { flags[c] = flags[c] != true }
                        Spacer(Modifier.width(6.dp))
                        OutlinedTextField(
                            value = drafts[c] ?: "",
                            onValueChange = { v -> drafts[c] = v.filter { it.isDigit() || it == '.' } },
                            singleLine = true, placeholder = { Text("—") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            modifier = Modifier.width(100.dp),
                        )
                    }
                }
                Row(Modifier.fillMaxWidth().padding(vertical = 5.dp), verticalAlignment = Alignment.CenterVertically) {
                    OutlinedTextField(
                        value = newName, onValueChange = { newName = it }, singleLine = true,
                        placeholder = { Text(stringResource(R.string.add_your_own_e_g)) }, modifier = Modifier.weight(1f),
                    )
                    Spacer(Modifier.width(8.dp))
                    Chip(stringResource(R.string.add), false, filled = true) {
                        val n = newName.trim()
                        if (n.isNotEmpty() && n !in names) { names.add(0, n); flags[n] = true; newName = "" }
                    }
                }
            }
            Spacer(Modifier.height(14.dp))
            Box(
                Modifier.align(Alignment.End).clip(RoundedCornerShape(20.dp)).background(ZColor.Ink)
                    .clickable {
                        names.forEach { c ->
                            val a = drafts[c]?.replace(",", "")?.toDoubleOrNull() ?: 0.0
                            if ((budgets[c] ?: 0.0) != a) onSet(c, a)
                            val fx = flags[c] == true && a > 0
                            if (fx && (fixed[c] ?: 0.0) != a) onFixed(c, a)
                            if (!fx && fixed.containsKey(c)) onFixed(c, 0.0)
                        }
                        onDismiss()
                    }.padding(horizontal = 22.dp, vertical = 10.dp),
            ) { Text(stringResource(R.string.done), color = ZColor.Paper, fontWeight = FontWeight.SemiBold) }
        }
    }
}

@Composable internal fun SavingsDialog(rows: List<Row>, onDismiss: () -> Unit) {
    val context = LocalContext.current
    val saved = remember { Storage.loadPlan(context) }
    var sip by remember { mutableStateOf(saved["sip"] ?: "") }
    var emi by remember { mutableStateOf(saved["emi"] ?: "") }
    var goal by remember { mutableStateOf(saved["goal"] ?: "") }
    var years by remember { mutableStateOf(saved["years"] ?: "5") }
    var ret by remember { mutableStateOf(saved["ret"] ?: "12") }
    var emiOpen by remember { mutableStateOf((saved["emi"] ?: "").isNotBlank()) }
    val months = (1..3).map { Dates.shiftMonth(Dates.todayMonth(), -it) }
    val mi = Analytics.monthlySpendIncome(rows, months, "All")
    val avgIn = mi.sumOf { it.third } / 3.0
    val avgSpent = mi.sumOf { it.second } / 3.0
    val left = avgIn - avgSpent
    fun num(t: String) = t.replace(",", "").toDoubleOrNull() ?: 0.0
    val sipN = num(sip); val emiN = num(emi); val goalN = num(goal)
    val yrs = num(years).coerceIn(1.0, 40.0); val rate = num(ret).coerceIn(0.0, 30.0)
    val free = left - sipN - emiN
    val n = (yrs * 12).toInt(); val r = rate / 1200.0
    val factor = sipFactor(n, r)
    val fv = sipN * factor
    val invested = sipN * n
    val needed = if (goalN > 0 && factor > 0) goalN / factor else 0.0
    val goalMonths = if (goalN > 0 && sipN > 0) (1..600).firstOrNull { sipN * sipFactor(it, r) >= goalN } else null
    fun save() {
        Storage.savePlan(context, mapOf("sip" to sip, "emi" to emi, "goal" to goal, "years" to years, "ret" to ret))
        onDismiss()
    }
    val sliderMax = (Math.ceil(maxOf(left, sipN, 10000.0) / 1000.0) * 1000.0).toFloat()
    @Composable fun field(label: String, v: String, set: (String) -> Unit) {
        OutlinedTextField(
            value = v, onValueChange = { x -> set(x.filter { it.isDigit() || it == '.' }) }, singleLine = true,
            label = { Text(label) }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            modifier = Modifier.fillMaxWidth(),
        )
    }
    // The page lifts above the keyboard, so what you type stays in sight.
    Dialog(onDismissRequest = { save() }, properties = androidx.compose.ui.window.DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
        Box(Modifier.fillMaxSize().background(ZColor.Paper).systemBarsPadding().imePadding()) {
            Column(
                Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.navigationBars)
                    .verticalScroll(rememberScrollState())
                    .padding(start = 18.dp, end = 18.dp, top = 40.dp, bottom = 28.dp),
            ) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text(stringResource(R.string.savings_plan), color = ZColor.Ink, fontSize = 24.sp, fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.weight(1f))
                    Box(Modifier.clip(RoundedCornerShape(20.dp)).background(ZColor.Ink).clickable { save() }
                        .padding(horizontal = 22.dp, vertical = 10.dp)) {
                        Text(stringResource(R.string.done), color = ZColor.Paper, fontWeight = FontWeight.SemiBold)
                    }
                }

                // 1. This month's picture
                Panel {
                    Eyebrow(stringResource(R.string.every_month))
                    Spacer(Modifier.height(8.dp))
                    Text(stringResource(R.string.you_earn) + inr(avgIn) + " and spend " + inr(avgSpent) + ".", color = ZColor.Ink,
                        fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
                    Spacer(Modifier.height(4.dp))
                    Text(if (left >= 0) inr(left) + " is left to save or invest." else "You overspend by " + inr(-left) + ".",
                        color = if (left >= 0) ZColor.Income else ZColor.Warn, fontSize = 20.sp, fontWeight = FontWeight.SemiBold)
                    if (avgIn > 0 && left >= 0) {
                        val sp = (avgSpent / avgIn).toFloat().coerceIn(0.001f, 0.999f)
                        Spacer(Modifier.height(12.dp))
                        Row(Modifier.fillMaxWidth().height(10.dp).clip(RoundedCornerShape(5.dp))) {
                            Box(Modifier.weight(sp).fillMaxHeight().background(ZColor.InkSoft))
                            Box(Modifier.weight(1f - sp).fillMaxHeight().background(ZColor.Income))
                        }
                        Spacer(Modifier.height(6.dp))
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            MutedText(stringResource(R.string.spent_2) + Math.round(sp * 100) + "%", 12)
                            MutedText(stringResource(R.string.left) + Math.round((1f - sp) * 100) + "%", 12)
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                    MutedText(stringResource(R.string.average_of_your_last_3), 12)
                }

                // 2. SIP
                Panel {
                    Eyebrow(stringResource(R.string.your_sip))
                    Spacer(Modifier.height(6.dp))
                    Text(inr(sipN) + " a month", color = ZColor.Ink, fontSize = 26.sp, fontWeight = FontWeight.SemiBold)
                    androidx.compose.material3.Slider(
                        value = sipN.toFloat().coerceIn(0f, sliderMax),
                        onValueChange = { sip = (Math.round(it / 1000f) * 1000).toString() },
                        valueRange = 0f..sliderMax, steps = (sliderMax / 1000f).toInt() - 1,
                        colors = androidx.compose.material3.SliderDefaults.colors(
                            thumbColor = ZColor.Accent, activeTrackColor = ZColor.Accent,
                            inactiveTrackColor = ZColor.Line, activeTickColor = Color.Transparent,
                            inactiveTickColor = Color.Transparent),
                    )
                    Text(stringResource(R.string.still_free_after_sip) + (if (emiN > 0) " and EMI" else "") + ": " + inr(free),
                        color = if (free >= 0) ZColor.Income else ZColor.Warn, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                    if (free < 0) MutedText(stringResource(R.string.that_is_more_than_you), 12)
                    Spacer(Modifier.height(12.dp))
                    if (!emiOpen) {
                        Text(stringResource(R.string.planning_a_loan_add_an), color = ZColor.Accent, fontSize = 14.sp, fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.clickable { emiOpen = true })
                    } else {
                        field("New EMI to plan for (₹ / month)", emi) { emi = it }
                        Spacer(Modifier.height(4.dp))
                        MutedText(stringResource(R.string.only_for_a_new_loan), 12)
                    }
                }

                // 3. What it becomes
                Panel {
                    Eyebrow(stringResource(R.string.what_it_becomes))
                    Spacer(Modifier.height(6.dp))
                    if (sipN > 0) {
                        Text(inr(fv), color = ZColor.Ink, fontSize = 32.sp, fontWeight = FontWeight.SemiBold)
                        MutedText(stringResource(R.string.in_label) + fmtPlain(yrs) + " years at " + fmtPlain(rate) + "% a year", 13)
                        Spacer(Modifier.height(12.dp))
                        val inv = (invested / fv).toFloat().coerceIn(0.001f, 0.999f)
                        Row(Modifier.fillMaxWidth().height(10.dp).clip(RoundedCornerShape(5.dp))) {
                            Box(Modifier.weight(inv).fillMaxHeight().background(ZColor.InkSoft))
                            Box(Modifier.weight(1f - inv).fillMaxHeight().background(ZColor.Accent))
                        }
                        Spacer(Modifier.height(8.dp))
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Box(Modifier.size(8.dp).clip(RoundedCornerShape(4.dp)).background(ZColor.InkSoft))
                                Spacer(Modifier.width(6.dp)); MutedText(stringResource(R.string.you_put_in) + inr(invested), 12)
                            }
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Box(Modifier.size(8.dp).clip(RoundedCornerShape(4.dp)).background(ZColor.Accent))
                                Spacer(Modifier.width(6.dp)); MutedText(stringResource(R.string.growth) + inr(fv - invested), 12)
                            }
                        }
                    } else MutedText(stringResource(R.string.move_the_sip_slider_to), 13)
                    Spacer(Modifier.height(14.dp))
                    MutedText(stringResource(R.string.years), 12); Spacer(Modifier.height(6.dp))
                    ChipScroll { listOf(3, 5, 10, 15).forEach { y -> Chip(stringResource(R.string.yr, y), num(years) == y.toDouble(), true) { years = y.toString() } } }
                    Spacer(Modifier.height(10.dp))
                    MutedText(stringResource(R.string.yearly_return), 12); Spacer(Modifier.height(6.dp))
                    ChipScroll { listOf(8, 10, 12, 15).forEach { p -> Chip("$p%", num(ret) == p.toDouble(), true) { ret = p.toString() } } }
                    Spacer(Modifier.height(10.dp))
                    MutedText(stringResource(R.string.returns_are_an_assumption_not), 11)
                }

                // 4. Goal
                Panel {
                    Eyebrow(stringResource(R.string.goal_optional))
                    Spacer(Modifier.height(8.dp))
                    field("Goal amount (₹), e.g. a down payment", goal) { goal = it }
                    if (goalN > 0) {
                        Spacer(Modifier.height(12.dp))
                        Text(stringResource(R.string.to_reach) + inr(goalN) + " in " + fmtPlain(yrs) + " years you need " + inr(needed) + " a month.",
                            color = ZColor.Ink, fontSize = 15.sp)
                        Spacer(Modifier.height(6.dp))
                        when {
                            sipN <= 0 -> MutedText(stringResource(R.string.set_a_sip_above_to), 13)
                            sipN >= needed - 0.5 -> Text(
                                "Your " + inr(sipN) + " SIP gets you there in " + (goalMonths?.let { yrMo(it) } ?: "time") + " ✓",
                                color = ZColor.Income, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                            else -> Text(
                                inr(needed - sipN) + " short each month. At your SIP it takes " +
                                    (goalMonths?.let { yrMo(it) } ?: "over 50 years") + ".",
                                color = ZColor.Warn, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                        }
                        if (needed > left - emiN) {
                            Spacer(Modifier.height(4.dp))
                            MutedText(stringResource(R.string.more_than_you_have_left), 12)
                        }
                    }
                }
            }
        }
    }
}

@Composable internal fun PersonCard(person: String, total: Double, bal: Double, color: Color, verb: String, onClick: () -> Unit) {
    val settled = bal <= 0.0
    Column(
        Modifier.width(150.dp).clip(RoundedCornerShape(16.dp)).background(ZColor.Paper)
            .border(1.dp, ZColor.Line, RoundedCornerShape(16.dp)).clickable { onClick() }.padding(12.dp),
    ) {
        Box(Modifier.size(34.dp).clip(RoundedCornerShape(17.dp)).background(color.copy(alpha = 0.18f)), contentAlignment = Alignment.Center) {
            Text(person.trim().take(1).uppercase(), color = color, fontWeight = FontWeight.SemiBold, fontSize = 15.sp)
        }
        Spacer(Modifier.height(8.dp))
        Text(niceName(person), color = ZColor.Ink, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
        MutedText(verb, 11)
        Spacer(Modifier.height(4.dp))
        Text(if (settled) "Settled ✓" else money(bal), color = if (settled) ZColor.Muted else color,
            fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
        if (!settled && bal < total) MutedText(stringResource(R.string.of, money(total)), 11)
    }
}

@Composable internal fun NewCategoryDialog(onCreate: (String, String, Long) -> Unit, onDismiss: () -> Unit) {
    val colors = listOf(0xFFE57373, 0xFFF4A261, 0xFFE9C46A, 0xFF81B29A, 0xFF4DB6AC, 0xFF64B5F6, 0xFF7986CB, 0xFFBA68C8, 0xFFA1887F, 0xFF90A4AE)
    var name by remember { mutableStateOf("") }
    var icon by remember { mutableStateOf("cart") }
    var color by remember { mutableStateOf(colors[5]) }
    Dialog(onDismissRequest = onDismiss) {
        Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(ZColor.Card).padding(20.dp)
            .heightIn(max = 640.dp).verticalScroll(rememberScrollState())) {
            Text(stringResource(R.string.new_category), color = ZColor.Ink, fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
            Spacer(Modifier.height(12.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    Modifier.size(44.dp).clip(RoundedCornerShape(12.dp)).background(Color(color).copy(alpha = 0.2f)),
                    contentAlignment = Alignment.Center,
                ) { androidx.compose.material3.Icon(CatIcons.forKey(icon), null, tint = Color(color), modifier = Modifier.size(24.dp)) }
                Spacer(Modifier.width(12.dp))
                OutlinedTextField(
                    value = name, onValueChange = { name = it }, singleLine = true,
                    placeholder = { Text(stringResource(R.string.category_name)) }, modifier = Modifier.weight(1f),
                )
            }
            Spacer(Modifier.height(12.dp))
            MutedText(stringResource(R.string.icon), 12)
            Spacer(Modifier.height(6.dp))
            // Icons in a card, grouped by theme. The card scrolls so Save stays in reach.
            Column(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(ZColor.Paper)
                    .heightIn(max = 300.dp).verticalScroll(rememberScrollState()).padding(horizontal = 10.dp, vertical = 8.dp),
            ) {
                CatIcons.sections().forEach { (section, keys) ->
                    MutedText(section, 12)
                    keys.chunked(6).forEach { rowKeys ->
                        Row(Modifier.fillMaxWidth().padding(vertical = 2.dp), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            rowKeys.forEach { k ->
                                val on = k == icon
                                Box(
                                    Modifier.weight(1f).aspectRatio(1f).clip(CircleShape)
                                        .background(if (on) Color(color).copy(alpha = 0.22f) else Color.Transparent)
                                        .choice(on) { icon = k }.spoken(k + " icon"),
                                    contentAlignment = Alignment.Center,
                                ) { androidx.compose.material3.Icon(CatIcons.forKey(k), null,
                                    tint = if (on) Color(color) else ZColor.InkSoft, modifier = Modifier.size(22.dp)) }
                            }
                            repeat(6 - rowKeys.size) { Spacer(Modifier.weight(1f)) }
                        }
                    }
                    Spacer(Modifier.height(6.dp))
                }
            }
            Spacer(Modifier.height(10.dp))
            MutedText(stringResource(R.string.colour), 12)
            Spacer(Modifier.height(6.dp))
            Row(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(ZColor.Paper)
                    .horizontalScroll(rememberScrollState()).padding(12.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                colors.forEach { c ->
                    Box(
                        Modifier.size(30.dp).clip(CircleShape).background(Color(c))
                            .border(if (c == color) 3.dp else 0.dp, ZColor.Ink, CircleShape)
                            .clickable { color = c },
                    )
                }
            }
            Spacer(Modifier.height(16.dp))
            Box(
                Modifier.align(Alignment.End).clip(RoundedCornerShape(20.dp)).background(ZColor.Ink)
                    .clickable { if (name.trim().isNotEmpty()) onCreate(name.trim(), "i:$icon", color) }
                    .padding(horizontal = 22.dp, vertical = 10.dp),
            ) { Text(stringResource(R.string.create), color = ZColor.Paper, fontWeight = FontWeight.SemiBold) }
        }
    }
}

@Composable internal fun LendRow(
    person: String, total: Double, bal: Double, color: Color, verb: String, onClick: () -> Unit,
) {
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).clickable { onClick() }.padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(niceName(person), color = ZColor.Ink, fontSize = 14.sp, fontWeight = FontWeight.SemiBold,
                maxLines = 1, overflow = TextOverflow.Ellipsis)
            MutedText(
                if (bal <= 0.0) "Settled · ${money(total)}"
                else if (bal < total) "${money(total - bal)} of ${money(total)} cleared"
                else verb,
                11,
            )
        }
        Text(money(bal), color = if (bal <= 0.0) ZColor.Muted else color, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
        Spacer(Modifier.width(6.dp))
        Text("›", color = ZColor.Muted, fontSize = 16.sp)
    }
}

@Composable internal fun LendingDialog(
    person: String, lentRows: List<Row>, repaidSoFar: Double,
    onRowClick: (Row) -> Unit, onSave: (Double) -> Unit, onDismiss: () -> Unit,
    youOwe: Boolean = false,
) {
    val total = lentRows.rupees()
    var text by remember { mutableStateOf(if (repaidSoFar > 0) fmtPlain(repaidSoFar) else "") }
    val entered = text.replace(",", "").toDoubleOrNull() ?: 0.0
    val balance = (total - entered).coerceAtLeast(0.0)
    val headWord = if (youOwe) "Borrowed" else "Lent"
    Dialog(onDismissRequest = onDismiss) {
        Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(ZColor.Card).padding(20.dp)) {
            Text(niceName(person), color = ZColor.Ink, fontSize = 18.sp, fontWeight = FontWeight.SemiBold,
                maxLines = 1, overflow = TextOverflow.Ellipsis)
            Spacer(Modifier.height(4.dp))
            MutedText("$headWord ${money(total)} in ${lentRows.size} ${if (lentRows.size == 1) "transfer" else "transfers"}", 12)
            Spacer(Modifier.height(14.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Fact(headWord, money(total))
                Fact(if (youOwe) "You repaid" else "Repaid", money(entered), ZColor.Income)
                Fact(stringResource(R.string.balance), money(balance), if (balance <= 0.0) ZColor.Muted else ZColor.Warn)
            }
            Spacer(Modifier.height(14.dp))
            Eyebrow(stringResource(R.string.repaid_so_far))
            Spacer(Modifier.height(6.dp))
            OutlinedTextField(
                value = text,
                onValueChange = { v -> text = v.filter { it.isDigit() || it == '.' } },
                singleLine = true,
                placeholder = { Text("0") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                modifier = Modifier.fillMaxWidth(),
            )
            Spacer(Modifier.height(10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Chip(stringResource(R.string.mark_fully_paid), false) { text = fmtPlain(total) }
                if (entered > 0) Chip(stringResource(R.string.clear), false) { text = "" }
            }
            if (lentRows.isNotEmpty()) {
                Spacer(Modifier.height(14.dp))
                Eyebrow(stringResource(R.string.transfers))
                Spacer(Modifier.height(4.dp))
                val sortedLent = remember(lentRows) { lentRows.newestFirst() }
                LazyColumn(Modifier.heightIn(max = 220.dp)) {
                    items(sortedLent) { TxnRow(it, false, onRowClick) }
                }
                MutedText(stringResource(R.string.not_a_loan_tap_the), 11)
            }
            Spacer(Modifier.height(16.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End, verticalAlignment = Alignment.CenterVertically) {
                Box(
                    Modifier.clip(RoundedCornerShape(20.dp)).clickable { onDismiss() }
                        .padding(horizontal = 16.dp, vertical = 10.dp),
                ) { Text(stringResource(R.string.cancel), color = ZColor.Muted, fontWeight = FontWeight.SemiBold) }
                Spacer(Modifier.width(8.dp))
                Box(
                    Modifier.clip(RoundedCornerShape(20.dp)).background(ZColor.Ink)
                        .clickable { onSave(entered); onDismiss() }.padding(horizontal = 22.dp, vertical = 10.dp),
                ) { Text(stringResource(R.string.save), color = ZColor.Paper, fontWeight = FontWeight.SemiBold) }
            }
        }
    }
}

@Composable internal fun TxnDetailDialog(t: Row, onReclassify: (Kind, String) -> Unit, onNewCat: (((String) -> Unit)) -> Unit,
    onReclassifyOnly: ((Kind, String) -> Unit)? = null,
    onRetitle: (String) -> Unit = {}, onSplit: (() -> Unit)? = null,
    refundOf: Row? = null, onRefundAnswer: (Boolean) -> Unit = {},
    copyOf: Row? = null, onSameCopy: () -> Unit = {}, onTwoPayments: () -> Unit = {},
    visits: Int = 0, onOpenPayee: (() -> Unit)? = null, income: Boolean = false,
    sameSuggest: String? = null, sameAlso: List<String> = emptyList(), samePickList: List<Pair<String, Int>> = emptyList(), closeCount: Int = 0,
    onSame: ((String) -> Unit)? = null, onNotSame: (String) -> Unit = {},
    onDelete: (() -> Unit)? = null, onRemoveSplit: (() -> Unit)? = null,
    onLink: ((String) -> Unit)? = null, splitParts: List<Row> = emptyList(),
    onCount: (Boolean) -> Unit = {},
    note: String? = null, onNote: (String) -> Unit = {},
    event: String? = null, onEvent: (String) -> Unit = {}, onOpenEvent: (String) -> Unit = {},
    onDismiss: () -> Unit) {
    val titleIdeas = remember(t.id) { Parser.suggestTitles(t.raw, t.counterparty) }
    val moneyIn = t.kind == Kind.INCOME || t.kind == Kind.REFUND || t.kind == Kind.BORROWED
    val unsorted = t.kind == Kind.EXPENSE && t.category == "Unknown"
    var samePicking by remember { mutableStateOf(false) }
    var eventPicking by remember { mutableStateOf(false) }
    // A page of its own, not a small box: it fills the screen and Back closes it.
    // The page lifts above the keyboard, so what you type stays in sight.
    Dialog(onDismissRequest = onDismiss, properties = androidx.compose.ui.window.DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
        Box(Modifier.fillMaxSize().background(ZColor.Paper).systemBarsPadding().imePadding()) {
            Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(start = 18.dp, end = 18.dp, top = 28.dp, bottom = if (Picking.active) 150.dp else 32.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    TopIcon(stringResource(R.string.back), onClick = onDismiss) { Text("‹", color = ZColor.Ink, fontSize = 22.sp, modifier = Unspoken) }
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text(stringResource(R.string.payment), color = ZColor.Ink, fontSize = 20.sp, fontWeight = FontWeight.SemiBold)
                        if (t.account.isNotBlank()) MutedText(t.account, 12)
                    }
                    // More: take a split apart, or delete the payment (undo is offered after either).
                    // Report: send us this message when Zelu read it wrong. The email is filled in for you; you press Send.
                    if (t.raw.isNotBlank()) {
                        val ctx = LocalContext.current
                        TopIcon(stringResource(R.string.report_this_message), onClick = {
                            val v = BuildConfig.VERSION_NAME
                            val mail = android.content.Intent(android.content.Intent.ACTION_SENDTO, android.net.Uri.parse("mailto:"))
                                .putExtra(android.content.Intent.EXTRA_EMAIL, arrayOf(Storage.reportEmail(ctx)))
                                .putExtra(android.content.Intent.EXTRA_SUBJECT, ReportMail.subject(t, v))
                                .putExtra(android.content.Intent.EXTRA_TEXT, ReportMail.body(t, v, BuildConfig.VERSION_CODE.toLong(), android.os.Build.VERSION.SDK_INT, ""))
                            runCatching { ctx.startActivity(mail) }.onFailure {
                                android.widget.Toast.makeText(ctx, ctx.getString(R.string.no_email_app), android.widget.Toast.LENGTH_SHORT).show()
                            }
                        }) {
                            androidx.compose.material3.Icon(Icons.Rounded.Flag, null, tint = ZColor.Warn, modifier = Modifier.size(20.dp))
                        }
                        Spacer(Modifier.width(8.dp))
                    }
                    if (onDelete != null || onRemoveSplit != null || onLink != null || onSame != null) Box {
                        var more by remember { mutableStateOf(false) }
                        TopIcon(stringResource(R.string.more_options), onClick = { more = true }) { Text("⋮", color = ZColor.Ink, fontSize = 20.sp, fontWeight = FontWeight.SemiBold, modifier = Unspoken) }
                        androidx.compose.material3.DropdownMenu(expanded = more, onDismissRequest = { more = false }) {
                            if (onRemoveSplit != null) androidx.compose.material3.DropdownMenuItem(text = { Text(stringResource(R.string.remove_split)) },
                                onClick = { more = false; onRemoveSplit() })
                            // Match by hand what Zelu did not: a refund and its purchase, or the same payment told twice.
                            if (onLink != null) {
                                androidx.compose.material3.DropdownMenuItem(text = { Text(stringResource(if (t.direction == Dir.DEBIT) R.string.link_refund else R.string.link_purchase)) },
                                    onClick = { more = false; onLink(if (t.direction == Dir.DEBIT) "refund" else "purchase") })
                                androidx.compose.material3.DropdownMenuItem(text = { Text(stringResource(R.string.link_duplicate)) },
                                    onClick = { more = false; onLink("dup") })
                            }
                            if (event != null) androidx.compose.material3.DropdownMenuItem(text = { Text(stringResource(R.string.remove_from_event, event)) },
                                onClick = { more = false; onEvent("") })
                            if (onSame != null && samePickList.isNotEmpty()) androidx.compose.material3.DropdownMenuItem(text = { Text(stringResource(R.string.same_as_another)) },
                                onClick = { more = false; samePicking = true })
                            if (onDelete != null) androidx.compose.material3.DropdownMenuItem(text = { Text(stringResource(R.string.delete_payment), color = ZColor.Warn) },
                                onClick = { more = false; onDelete() })
                        }
                    }
                }
                Spacer(Modifier.height(14.dp))
                var retitling by remember { mutableStateOf(false) }
                var newTitle by remember { mutableStateOf(t.counterparty ?: "") }
                var saved by remember { mutableStateOf<String?>(null) }
                var editing by remember { mutableStateOf(false) }
                Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(22.dp)).background(ZColor.Card).padding(horizontal = 16.dp, vertical = 18.dp),
                    horizontalAlignment = Alignment.CenterHorizontally) {
                    // Who, when and how much.
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center) {
                        MerchantTile(t.counterparty ?: t.category, if (unsorted) "" else t.category, 34.dp, kind = t.kind)
                        Spacer(Modifier.width(10.dp))
                        Text(rowTitle(t), color = ZColor.Ink, fontSize = 19.sp, fontWeight = FontWeight.SemiBold, maxLines = 2, overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false).clip(RoundedCornerShape(8.dp)).clickable { retitling = !retitling })
                        // The pencil says the name can be changed; tapping it (or the name) edits the title.
                        Spacer(Modifier.width(6.dp))
                        androidx.compose.material3.Icon(Icons.Rounded.Edit, stringResource(R.string.edit_title), tint = ZColor.Accent,
                            modifier = Modifier.size(28.dp).clip(CircleShape).clickable { retitling = !retitling }.padding(5.dp))
                    }
                    Spacer(Modifier.height(4.dp))
                    MutedText(prettyDate(t.date) + (TxnTime.label(t).let { if (it.isNotEmpty()) " · $it" else "" }), 13)
                    Spacer(Modifier.height(8.dp))
                    // A split with people shows the whole payment; your share is in the split card below.
                    Text((if (moneyIn) "+" else "") + money(SplitMarks.wholeOf(t)?.let { it / 100.0 } ?: t.amount),
                        color = if (t.kind == Kind.IGNORE) ZColor.Muted else if (moneyIn) ZColor.Income else ZColor.Ink, fontSize = 40.sp, fontWeight = FontWeight.SemiBold,
                        // Not counted: the amount is struck through.
                        textDecoration = if (t.kind == Kind.IGNORE) androidx.compose.ui.text.style.TextDecoration.LineThrough else null)
                    // Paid in another currency: shown as charged ("🌐 $25.00"), the rupee figure above being Zelu's estimate.
                    Parser.foreign(t.raw)?.let { fx ->
                        Spacer(Modifier.height(4.dp))
                        Text(Fx.label(fx) + " · " + stringResource(R.string.international_payment), color = ZColor.Accent, fontSize = 13.sp, fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.clip(RoundedCornerShape(10.dp)).background(ZColor.Accent.copy(alpha = 0.12f)).padding(horizontal = 10.dp, vertical = 4.dp))
                    }
                    // One switch, "Counted in totals". Off leaves the payment out of every
                    // total and keeps its type and category; on counts it again exactly as it was.
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(stringResource(R.string.counted_in_totals), color = ZColor.Muted, fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold)
                        Spacer(Modifier.width(8.dp))
                        androidx.compose.material3.Switch(
                            checked = t.kind != Kind.IGNORE, onCheckedChange = { next -> onCount(next) },
                            modifier = Modifier.scale(0.8f),
                            colors = androidx.compose.material3.SwitchDefaults.colors(
                                checkedTrackColor = ZColor.Accent, checkedThumbColor = ZColor.Paper,
                                uncheckedTrackColor = ZColor.Tile, uncheckedThumbColor = ZColor.Muted, uncheckedBorderColor = ZColor.Line),
                        )
                    }
                    saved?.let { Spacer(Modifier.height(4.dp)); Text("✓ $it", color = ZColor.Income, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center) }
                    if (retitling) {
                        Spacer(Modifier.height(8.dp))
                        OutlinedTextField(value = newTitle, onValueChange = { newTitle = it }, singleLine = true, modifier = Modifier.fillMaxWidth(),
                            placeholder = { Text(stringResource(R.string.who_was_this)) })
                        if (titleIdeas.isNotEmpty()) {
                            Spacer(Modifier.height(6.dp))
                            MutedText(stringResource(R.string.names_in_the_message), 11)
                            Spacer(Modifier.height(4.dp))
                            ChipScroll { titleIdeas.forEach { n -> Chip(n, newTitle.equals(n, ignoreCase = true)) { newTitle = n } } }
                        }
                        Spacer(Modifier.height(8.dp))
                        Box(Modifier.align(Alignment.End).clip(RoundedCornerShape(20.dp)).background(ZColor.Ink)
                            .clickable {
                                if (newTitle.isNotBlank()) { onRetitle(newTitle.trim()); retitling = false; saved = "Title saved: ${newTitle.trim()}" }
                            }.padding(horizontal = 20.dp, vertical = 9.dp)) {
                            Text(stringResource(R.string.save_title), color = ZColor.Paper, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                        }
                    }
                    Spacer(Modifier.height(14.dp))
                    // The category is one button (red when nothing sorted it), and how often this payee was paid is another.
                    val catLabel = if ((t.kind == Kind.EXPENSE || t.kind == Kind.IGNORE) && t.category in CustomCats.names) customLabel(t.category) else if (t.kind == Kind.IGNORE) t.category else subtitleFor(t)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        Row(Modifier.clip(RoundedCornerShape(26.dp)).background(ZColor.Tile).clickable { editing = !editing }
                            .padding(start = 6.dp, end = 14.dp, top = 6.dp, bottom = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                            if (unsorted) {
                                Box(Modifier.size(30.dp).clip(CircleShape).background(ZColor.WarnSoft), contentAlignment = Alignment.Center) {
                                    Text("!", color = ZColor.Warn, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, modifier = Unspoken)
                                }
                                Spacer(Modifier.width(8.dp))
                            } else {
                                // The category's own icon in its colour, as in the category menu.
                                val ic = CatIcons.forCategory(t.category) ?: when (t.kind) {
                                    Kind.TRANSFER -> CatIcons.forCategory("Transfer"); Kind.REFUND -> CatIcons.forCategory("Refund")
                                    Kind.LENT -> Icons.AutoMirrored.Rounded.Send; else -> null
                                }
                                if (ic != null) {
                                    Box(Modifier.size(30.dp).clip(CircleShape).background(ZColor.Paper), contentAlignment = Alignment.Center) {
                                        androidx.compose.material3.Icon(ic, null, tint = catColor(t.category), modifier = Modifier.size(18.dp))
                                    }
                                    Spacer(Modifier.width(8.dp))
                                } else Spacer(Modifier.width(10.dp))
                            }
                            Text(if (unsorted) stringResource(R.string.unknown_label) else catLabel, color = ZColor.Ink, fontSize = 16.sp, fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.padding(vertical = 5.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(if (editing) "▴" else "▾", color = ZColor.Muted, fontSize = 11.sp, modifier = Unspoken)
                        }
                        if (onOpenPayee != null && visits >= 1) Row(Modifier.clip(RoundedCornerShape(26.dp)).background(ZColor.Tile)
                            .clickable { onOpenPayee() }.padding(horizontal = 14.dp, vertical = 11.dp), verticalAlignment = Alignment.CenterVertically) {
                            Text((if (income) (if (visits == 1) stringResource(R.string.one_time) else stringResource(R.string.n_times, visits)) else if (visits == 1) stringResource(R.string.one_visit) else stringResource(R.string.n_visits, visits)) + " ›", color = ZColor.Accent, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
                        }
                    }
                    // The event it belongs to, beside its category: tap to see the whole event.
                    if (event != null) Row(Modifier.padding(top = 8.dp).clip(RoundedCornerShape(20.dp)).background(ZColor.Tile)
                        .clickable { onOpenEvent(event) }.padding(horizontal = 12.dp, vertical = 7.dp), verticalAlignment = Alignment.CenterVertically) {
                        androidx.compose.material3.Icon(Icons.Rounded.Celebration, null, tint = ZColor.Accent, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("$event ›", color = ZColor.Accent, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
                    }
                    if (editing) {
                        // Picking a category saves it, closes the picker and says so; the payment above shows the new label.
                        // Your choice, every time: when this payee has other payments, ask whether they move too.
                        val payee = t.counterparty?.takeIf { it.isNotBlank() }
                        var asking by remember(t.id) { mutableStateOf<Pair<Kind, String>?>(null) }
                        fun apply(kind: Kind, c: String, all: Boolean) {
                            if (all || onReclassifyOnly == null) onReclassify(kind, c) else onReclassifyOnly(kind, c)
                            editing = false; asking = null
                            saved = "Moved to ${if (c in CustomCats.names) customLabel(c) else c}" + (if (all && payee != null) ", and ${niceName(payee)}'s other payments too" else "")
                        }
                        fun pick(kind: Kind, c: String) {
                            val canAll = payee != null && onReclassifyOnly != null && visits > 1 && kind != Kind.INCOME && kind != Kind.IGNORE
                            if (canAll) asking = kind to c else apply(kind, c, false)
                        }
                        asking?.let { (k, c) ->
                            Dialog(onDismissRequest = { asking = null }) {
                                Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(ZColor.Card).padding(20.dp)) {
                                    Text(stringResource(R.string.move_all_q, visits - 1, niceName(payee!!), if (c in CustomCats.names) customLabel(c) else c),
                                        color = ZColor.Ink, fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
                                    Spacer(Modifier.height(16.dp))
                                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                        Box(Modifier.weight(1f).clip(RoundedCornerShape(14.dp)).background(ZColor.Tile).clickable { apply(k, c, false) }
                                            .padding(vertical = 12.dp), contentAlignment = Alignment.Center) {
                                            Text(stringResource(R.string.only_this_payment), color = ZColor.Ink, fontWeight = FontWeight.SemiBold)
                                        }
                                        Box(Modifier.weight(1f).clip(RoundedCornerShape(14.dp)).background(ZColor.Ink).clickable { apply(k, c, true) }
                                            .padding(vertical = 12.dp), contentAlignment = Alignment.Center) {
                                            Text(stringResource(R.string.all_of_them), color = ZColor.Paper, fontWeight = FontWeight.SemiBold)
                                        }
                                    }
                                }
                            }
                        }
                        Column(Modifier.fillMaxWidth()) {
                            Spacer(Modifier.height(12.dp))
                            PickList(buildList {
                                // Money out picks a spending category; money in picks what kind of income it was.
                                if (t.direction == Dir.DEBIT) add(stringResource(R.string.pick_spending) to (
                                    Classifier.CATEGORIES.keys.map { c -> catPick(c, t.category == c) { pick(if (c == "Investment") Kind.INVEST else Kind.EXPENSE, c) } } +
                                        CustomCats.names.map { c -> catPick(c, t.category == c) { pick(Kind.EXPENSE, c) } } +
                                        kindPick("new", stringResource(R.string.new_label), false) { onNewCat { c -> pick(Kind.EXPENSE, c) } }))
                                if (t.direction == Dir.CREDIT) add(stringResource(R.string.pick_money_in) to (IncomeCats.all.map { c -> catPick(c, t.category == c) { pick(Kind.INCOME, c) } } +
                                    kindPick("income", stringResource(R.string.other_income), t.kind == Kind.INCOME && t.category == "Income") { pick(Kind.INCOME, "Income") }))
                                // Only what fits the direction: money out can be a transfer or a loan you gave; money in can be
                                // a refund, a transfer or a loan you took. Leaving it out of every total is the switch below.
                                val out = t.direction == Dir.DEBIT
                                add(stringResource(if (out) R.string.pick_not_spending else R.string.pick_not_income) to buildList {
                                    // Money back for something you bought: it nets against that spend once matched.
                                    if (!out) add(kindPick("refund", stringResource(R.string.refund), t.kind == Kind.REFUND) { pick(Kind.REFUND, "Refund") })
                                    add(kindPick("transfer", stringResource(R.string.transfer), t.kind == Kind.TRANSFER && t.category != "Card bill") { pick(Kind.TRANSFER, "Transfer") })
                                    // Paying your card's bill: kept out of spending, since the card's own payments are counted already.
                                    if (t.direction == Dir.DEBIT) add(catPick("Card bill", t.kind == Kind.TRANSFER && t.category == "Card bill") { pick(Kind.TRANSFER, "Card bill") })
                                    if (out) add(kindPick("lent", stringResource(R.string.lent), t.kind == Kind.LENT) { pick(Kind.LENT, "Lent") })
                                    if (!out) add(kindPick("borrowed", stringResource(R.string.borrowed), t.kind == Kind.BORROWED) { pick(Kind.BORROWED, "Borrowed") })
                                })
                            })
                        }
                    }
                }
                // Your note: a reminder of what it was for. A dashed line until there is one, then a sticky note.
                run {
                    var writing by remember(t.id) { mutableStateOf(false) }
                    var draft by remember(t.id, note) { mutableStateOf(note ?: "") }
                    val noteBg = if (ZTheme.dark) Color(0xFF3A3320) else Color(0xFFFFF6D6)
                    val noteInk = if (ZTheme.dark) Color(0xFFF1D98C) else Color(0xFF6B5418)
                    Spacer(Modifier.height(10.dp))
                    when {
                        writing -> Column(Modifier.fillMaxWidth()) {
                            androidx.compose.foundation.text.BasicTextField(
                                value = draft, onValueChange = { draft = it.take(200) },
                                textStyle = androidx.compose.ui.text.TextStyle(color = noteInk, fontSize = 15.sp),
                                cursorBrush = androidx.compose.ui.graphics.SolidColor(noteInk),
                                modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(noteBg).padding(14.dp).heightIn(min = 44.dp),
                                decorationBox = { inner -> if (draft.isEmpty()) Text(stringResource(R.string.note_hint), color = noteInk.copy(alpha = 0.6f), fontSize = 15.sp); inner() },
                            )
                            val chips = Notes.recent().filter { !it.equals(draft, ignoreCase = true) }
                            if (chips.isNotEmpty()) {
                                Spacer(Modifier.height(8.dp))
                                ChipScroll { chips.forEach { c -> Chip(c, false) { draft = c } } }
                            }
                            Row(Modifier.fillMaxWidth().padding(top = 8.dp), horizontalArrangement = Arrangement.End, verticalAlignment = Alignment.CenterVertically) {
                                Text(stringResource(R.string.cancel), color = ZColor.Muted, fontWeight = FontWeight.SemiBold,
                                    modifier = Modifier.clip(RoundedCornerShape(10.dp)).clickable { writing = false; draft = note ?: "" }.padding(10.dp))
                                Spacer(Modifier.width(6.dp))
                                Box(Modifier.clip(RoundedCornerShape(16.dp)).background(ZColor.Ink).clickable { writing = false; onNote(draft) }
                                    .padding(horizontal = 18.dp, vertical = 8.dp)) { Text(stringResource(R.string.save), color = ZColor.Paper, fontWeight = FontWeight.SemiBold) }
                            }
                        }
                        !note.isNullOrBlank() -> Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(topStart = 4.dp, topEnd = 14.dp, bottomEnd = 14.dp, bottomStart = 14.dp))
                            .background(noteBg).clickable { writing = true }.padding(horizontal = 14.dp, vertical = 12.dp)) {
                            Text(note, color = noteInk, fontSize = 15.sp, lineHeight = 21.sp)
                            Text(stringResource(R.string.note_tap_to_change), color = noteInk.copy(alpha = 0.7f), fontSize = 11.sp)
                        }
                        else -> Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).border(1.5.dp, ZColor.Line, RoundedCornerShape(14.dp))
                            .clickable { writing = true }.padding(12.dp), contentAlignment = Alignment.Center) {
                            Text(stringResource(R.string.note_add), color = ZColor.Muted, fontSize = 13.sp)
                        }
                    }
                }
                if (eventPicking) EventChooser(stringResource(R.string.add_to_event), event, onDismiss = { eventPicking = false }) { eventPicking = false; onEvent(it) }
                if (samePicking && onSame != null) Dialog(onDismissRequest = { samePicking = false }) {
                    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(ZColor.Card).padding(18.dp)) {
                        Text(stringResource(R.string.same_as_title), color = ZColor.Ink, fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
                        Spacer(Modifier.height(10.dp))
                        fun pick(n: String, c: Int) = Pick(Icons.Rounded.Storefront, niceName(n) + "  ·  " + c, ZColor.Accent, false) { samePicking = false; onSame(n) }
                        PickList(buildList {
                            if (closeCount > 0) add(stringResource(R.string.close_names) to samePickList.take(closeCount).map { (n, c) -> pick(n, c) })
                            add(stringResource(R.string.everyone_label) to samePickList.drop(closeCount).map { (n, c) -> pick(n, c) })
                        })
                    }
                }
                // A payee name very close to another one: asked once whether they are the same place.
                if (onSame != null && sameSuggest != null) {
                    var hidden by remember(sameSuggest) { mutableStateOf(false) }
                    if (!hidden) Column(Modifier.fillMaxWidth().padding(top = 10.dp).clip(RoundedCornerShape(18.dp)).background(ZColor.Card)
                        .border(1.5.dp, ZColor.Accent, RoundedCornerShape(18.dp)).padding(14.dp)) {
                        Text(stringResource(R.string.same_as_q, niceName(sameSuggest)), color = ZColor.Ink, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                        if (sameAlso.isNotEmpty()) MutedText(stringResource(R.string.also_seen, sameAlso.joinToString(", ") { niceName(it) }), 12)
                        Spacer(Modifier.height(10.dp))
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Box(Modifier.weight(1f).clip(RoundedCornerShape(14.dp)).background(ZColor.Tile).clickable { hidden = true; onNotSame(sameSuggest) }
                                .padding(vertical = 10.dp), contentAlignment = Alignment.Center) {
                                Text(stringResource(R.string.no_different), color = ZColor.Ink, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                            }
                            Box(Modifier.weight(1f).clip(RoundedCornerShape(14.dp)).background(ZColor.Ink).clickable { onSame(sameSuggest) }
                                .padding(vertical = 10.dp), contentAlignment = Alignment.Center) {
                                Text(stringResource(R.string.yes_same), color = ZColor.Paper, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                            }
                        }
                    }
                }
                // The account is named at the top of the page, so it needs no row of its own here.
                // The split, on the payment itself: who owes what (or which categories), and a way to take it apart.
                if (splitParts.size > 1) Column(Modifier.fillMaxWidth().padding(top = 10.dp).clip(RoundedCornerShape(18.dp)).background(ZColor.Card)
                    .padding(horizontal = 14.dp, vertical = 12.dp)) {
                    val withPeople = splitParts.any { it.kind == Kind.LENT }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        androidx.compose.material3.Icon(if (withPeople) androidx.compose.material.icons.Icons.Rounded.Group else androidx.compose.material.icons.Icons.AutoMirrored.Rounded.CallSplit,
                            null, tint = ZColor.Accent, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(stringResource(if (withPeople) R.string.split_with_people else R.string.split_into_categories), color = ZColor.Ink, fontSize = 15.sp,
                            fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                        if (onRemoveSplit != null) Text(stringResource(R.string.remove_split), color = ZColor.Accent, fontSize = 13.sp, fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.clip(RoundedCornerShape(10.dp)).clickable { onRemoveSplit() }.padding(6.dp))
                    }
                    splitParts.forEach { p ->
                        Spacer(Modifier.height(8.dp))
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            val who = if (p.kind == Kind.LENT) niceName(p.counterparty ?: "") else if (withPeople) stringResource(R.string.you_label) else p.category
                            Text(who, color = ZColor.Ink, fontSize = 14.sp, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(if (p.kind == Kind.LENT) stringResource(R.string.owes_you) + " " else if (withPeople) p.category + " · " else "",
                                color = ZColor.Muted, fontSize = 12.sp, maxLines = 1)
                            Text(money(p.amount), color = if (p.kind == Kind.LENT) ZColor.Income else ZColor.Ink, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                        }
                    }
                }
                // A refund that may belong to a purchase: the purchase, and a yes or a no.
                if (refundOf != null) Column(Modifier.fillMaxWidth().padding(top = 10.dp).clip(RoundedCornerShape(18.dp)).background(ZColor.Card).padding(12.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        MerchantTile(refundOf.counterparty ?: refundOf.category, refundOf.category, 34.dp, kind = refundOf.kind)
                        Spacer(Modifier.width(10.dp))
                        Column(Modifier.weight(1f)) {
                            Text(rowTitle(refundOf), color = ZColor.Ink, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            MutedText(prettyDate(refundOf.date), 12)
                        }
                        Text(money(refundOf.amount), color = ZColor.Ink, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
                    }
                    Spacer(Modifier.height(10.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        SettleButton(stringResource(R.string.same_payment), true, Modifier.weight(1f)) { onRefundAnswer(true) }
                        SettleButton(stringResource(R.string.not_related), false, Modifier.weight(1f)) { onRefundAnswer(false) }
                    }
                }
                // The same message twice: the other one, and which it is.
                // Tap it to read the other message, so you can tell whether it is a copy.
                var showCopy by remember(copyOf?.id) { mutableStateOf(false) }
                if (copyOf != null) Column(Modifier.fillMaxWidth().padding(top = 10.dp).clip(RoundedCornerShape(18.dp)).background(ZColor.Card).padding(12.dp)) {
                    Row(Modifier.clip(RoundedCornerShape(12.dp)).clickable { showCopy = !showCopy }, verticalAlignment = Alignment.CenterVertically) {
                        MerchantTile(copyOf.counterparty ?: copyOf.category, copyOf.category, 34.dp, kind = copyOf.kind)
                        Spacer(Modifier.width(10.dp))
                        Column(Modifier.weight(1f)) {
                            Text(rowTitle(copyOf), color = ZColor.Ink, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            MutedText(prettyDate(copyOf.date) + (TxnTime.label(copyOf).let { if (it.isNotEmpty()) ", $it" else "" }), 12)
                        }
                        Text(money(copyOf.amount), color = ZColor.Ink, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
                        Text(if (showCopy) "  ▴" else "  ›", color = ZColor.Muted, fontSize = 18.sp, modifier = Unspoken)
                    }
                    if (showCopy) Column(Modifier.padding(top = 10.dp).fillMaxWidth()
                        .clip(RoundedCornerShape(topStart = 16.dp, topEnd = 16.dp, bottomEnd = 16.dp, bottomStart = 4.dp)).background(ZColor.Tile).padding(12.dp)) {
                        MutedText(copyOf.source, 12)
                        Spacer(Modifier.height(6.dp))
                        Text(copyOf.raw, color = ZColor.Ink, fontSize = 14.sp, lineHeight = 20.sp)
                    }
                    Spacer(Modifier.height(10.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        SettleButton(stringResource(R.string.dup_same), true, Modifier.weight(1f)) { onSameCopy() }
                        SettleButton(stringResource(R.string.dup_two), false, Modifier.weight(1f)) { onTwoPayments() }
                    }
                }
                // The message: one tap, and it shows the bubble as the bank sent it, with when it arrived.
                var showMsg by remember { mutableStateOf(false) }
                Column(Modifier.fillMaxWidth().padding(top = 10.dp).clip(RoundedCornerShape(18.dp)).background(ZColor.Card)) {
                    Row(Modifier.fillMaxWidth().clickable { showMsg = !showMsg }.padding(horizontal = 14.dp, vertical = 14.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text(stringResource(R.string.message_label), color = ZColor.Ink, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                        Text(if (showMsg) "▴" else "›", color = ZColor.Muted, fontSize = 18.sp, modifier = Unspoken)
                    }
                    if (showMsg) Column(Modifier.padding(start = 12.dp, end = 12.dp, bottom = 12.dp).fillMaxWidth()
                        .clip(RoundedCornerShape(topStart = 16.dp, topEnd = 16.dp, bottomEnd = 16.dp, bottomStart = 4.dp)).background(ZColor.Tile).padding(12.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(Parser.senderCore(t.source).uppercase(), color = ZColor.Muted, fontSize = 11.sp, fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.weight(1f), maxLines = 1)
                            Text(fullDate(t.date) + (TxnTime.label(t).let { if (it.isNotEmpty()) " · $it" else "" }), color = ZColor.Muted, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                        }
                        Spacer(Modifier.height(6.dp))
                        androidx.compose.foundation.text.selection.SelectionContainer {
                            Text(t.raw.ifBlank { "(no message text stored)" }, color = ZColor.Ink, fontSize = 14.sp, lineHeight = 20.sp)
                        }
                    }
                }
                // What can be done to it, as icons in one row.
                Row(Modifier.fillMaxWidth().padding(top = 10.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (onSplit != null) ActionTile(Icons.Rounded.CallSplit, stringResource(if (t.id.contains('#')) R.string.remove_split else R.string.split), Modifier.weight(1f)) { onSplit() }
                    // Events (a trip, a wedding) were hidden in the ⋯ menu: a tile of their own, showing the event once added.
                    ActionTile(Icons.Rounded.Celebration, event ?: stringResource(R.string.event_word), Modifier.weight(1f)) { eventPicking = true }
                }
            }
        }
    }
}

// "23 Oct 2026" from "2026-10-23".
private fun fullDate(iso: String): String = try {
    iso.substring(8, 10).toInt().toString() + " " + MONTH_ABBR[iso.substring(5, 7).toInt() - 1] + " " + iso.take(4)
} catch (_: Exception) { iso }

// One action on the payment page: an icon over a short word, on a tile.
@Composable private fun ActionTile(icon: androidx.compose.ui.graphics.vector.ImageVector, label: String, modifier: Modifier, onClick: () -> Unit) {
    Column(modifier.clip(RoundedCornerShape(16.dp)).background(ZColor.Card).clickable { onClick() }.padding(vertical = 12.dp),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(5.dp)) {
        androidx.compose.material3.Icon(icon, null, tint = ZColor.Accent, modifier = Modifier.size(20.dp))
        Text(label, color = ZColor.Ink, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(horizontal = 6.dp))
    }
}

// A yes or a no under a question on the payment page: the yes is filled, the no is outlined.
@Composable private fun SettleButton(label: String, primary: Boolean, modifier: Modifier, onClick: () -> Unit) {
    Box(modifier.clip(RoundedCornerShape(22.dp)).then(if (primary) Modifier.background(ZColor.Accent) else Modifier.border(1.dp, ZColor.Line, RoundedCornerShape(22.dp)))
        .clickable { onClick() }.padding(vertical = 10.dp), contentAlignment = Alignment.Center) {
        Text(label, color = if (primary) ZColor.AccentInk else ZColor.InkSoft, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
    }
}

// ---------- shared pieces ----------
