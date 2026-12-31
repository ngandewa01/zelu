package com.koolicream.zelu
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material.icons.rounded.AccountBalanceWallet
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.AccountBalance
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Search

import androidx.compose.material.icons.rounded.Celebration
import androidx.compose.material.icons.rounded.EditNote
import androidx.compose.material.icons.rounded.Sms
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
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.ui.text.withStyle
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
@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class, androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable internal fun DrillDialog(
    title: String, rows: List<Row>, onRowClick: (Row) -> Unit, onDismiss: () -> Unit,
    onRecategorize: ((String?, String, Kind, String) -> Unit)? = null, onNewCat: ((((String) -> Unit)) -> Unit)? = null,
) {
    // The page lifts above the keyboard, so what you type stays in sight.
    Dialog(onDismissRequest = onDismiss, properties = androidx.compose.ui.window.DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
        PageWindow()
        Box(Modifier.fillMaxSize().zPage().statusBarsPadding().padBarGap().imePadding()) {
            Picking.bar?.invoke()
            // Filters belong to this list: what kind of money, which category, and a search. They start clear each time.
            var kindF by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf("all") }
            var catF by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf<String?>(null) }
            var accF by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf<String?>(null) }
            var bigF by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(false) }
            var uncatF by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(false) }
            var highFirst by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(false) }
            var q by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf("") }
            // Search conditions picked from the suggestions, as "type|value|label": name, cat, note, gt, lt, eq.
            var conds by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(listOf<String>()) }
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
                    (q.isBlank() || listOf(r.counterparty ?: "", r.category, r.raw, Notes.of(r) ?: "").any { it.contains(q.trim(), ignoreCase = true) }) &&
                    conds.all { c -> searchCond(c, r) }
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
                        TopIcon(stringResource(R.string.back), onClick = onDismiss) { ZGlyph("‹", color = ZColor.Ink, fontSize = 22.sp, modifier = Unspoken) }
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
                    // As you type: turn the text into a condition (name, category, note, or an amount over, under or exactly).
                    val ideas = remember(q) { searchIdeas(q, all.map { it.category }.distinct()) }
                    if (ideas.isNotEmpty()) Column(Modifier.fillMaxWidth().padding(top = 6.dp).zCard(zRound(16.dp))) {
                        ideas.forEach { (icon, cond) ->
                            Row(Modifier.fillMaxWidth().heightIn(min = 48.dp).clickable { conds = conds + cond; q = "" }.padding(horizontal = 14.dp),
                                verticalAlignment = Alignment.CenterVertically) {
                                Text(icon, color = ZColor.Muted, fontSize = 14.sp, modifier = Modifier.width(28.dp))
                                Text(cond.substringAfterLast('|'), color = ZColor.Ink, fontSize = 15.sp)
                            }
                        }
                    }
                    if (conds.isNotEmpty()) androidx.compose.foundation.layout.FlowRow(Modifier.fillMaxWidth().padding(top = 10.dp),
                        horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        conds.forEach { c ->
                            Row(Modifier.clip(zRound(18.dp)).background(ZColor.Accent).clickable { conds = conds - c }.padding(start = 12.dp, end = 6.dp, top = 4.dp, bottom = 4.dp),
                                verticalAlignment = Alignment.CenterVertically) {
                                Text(c.substringAfterLast('|'), color = ZColor.AccentInk, fontSize = 13.5.sp, fontWeight = FontWeight.SemiBold)
                                Box(Modifier.padding(start = 6.dp).size(24.dp).clip(CircleShape).background(ZColor.AccentInk.copy(alpha = 0.2f)), contentAlignment = Alignment.Center) {
                                    androidx.compose.material3.Icon(androidx.compose.material.icons.Icons.Rounded.Close, "Remove " + c.substringAfterLast('|'),
                                        tint = ZColor.AccentInk, modifier = Modifier.size(14.dp))
                                }
                            }
                        }
                    }
                    // One-tap narrowing: tap a chip to apply it, tap it again for everything.
                    if (all.size > 1) Row(Modifier.fillMaxWidth().padding(top = 10.dp).horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        @Composable fun chip(label: String, active: Boolean, warn: Boolean = false, set: () -> Unit) {
                            Text(label, color = if (active) ZColor.Paper else if (warn) ZColor.Warn else ZColor.Muted, fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold, maxLines = 1,
                                modifier = Modifier.clip(zRound(16.dp)).background(if (active) ZColor.Ink else if (warn) ZColor.WarnSoft else ZColor.Card)
                                    .clickable { val was = active; clearChips(); if (!was) set() }.padding(horizontal = 13.dp, vertical = 7.dp))
                        }
                        val plain = kindF == "all" && catF == null && !bigF && !uncatF
                        Text(stringResource(R.string.chip_all, all.size), color = if (plain) ZColor.Paper else ZColor.Muted, fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold, maxLines = 1,
                            modifier = Modifier.clip(zRound(16.dp)).background(if (plain) ZColor.Ink else ZColor.Card).clickable { clearChips() }.padding(horizontal = 13.dp, vertical = 7.dp))
                        if (unsortedN > 0) chip(stringResource(R.string.acct_uncategorised, unsortedN), uncatF, warn = true) { uncatF = true }
                        topCats.forEach { c -> chip(catName(c), catF == c && kindF == "all") { catF = c } }
                        if (lentSum > 0) chip(stringResource(R.string.chip_lent, shortMoney(lentSum)), kindF == "lent") { kindF = "lent" }
                        if (anyBig) chip(stringResource(R.string.chip_over, "₹1,000"), bigF) { bigF = true }
                    }
                    // Picking several is only by long-press, so say so once.
                    if (sorted.size > 1) OnceHint("pick_long_press", stringResource(R.string.hint_long_press))
                    Spacer(Modifier.height(8.dp))
                }
                val sortIt: ((Row) -> Unit)? = if (onRecategorize != null && onNewCat != null) ({ r: Row -> sorting = r }) else null
                // Nothing to list: say why and what to do, not a blank page.
                if (sorted.isEmpty()) item {
                    Column(Modifier.fillMaxWidth().padding(top = 40.dp, start = 12.dp, end = 12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(if (all.isEmpty()) "No payments yet" else "Nothing matches", color = ZColor.Ink, fontSize = 17.sp, fontWeight = FontWeight.SemiBold,
                            textAlign = androidx.compose.ui.text.style.TextAlign.Center)
                        Spacer(Modifier.height(6.dp))
                        Text(if (all.isEmpty()) "Payments show here once Zelu reads a bank message, or when you add one with the + button."
                            else "Try fewer filters or a shorter search.", color = ZColor.Muted, fontSize = 14.sp,
                            textAlign = androidx.compose.ui.text.style.TextAlign.Center)
                        if (all.isNotEmpty() && (q.isNotEmpty() || conds.isNotEmpty())) {
                            Spacer(Modifier.height(14.dp))
                            RvSecondaryButton("Clear search and filters", DIc.X) { q = ""; conds = emptyList() }
                        }
                    }
                }
                if (byDay == null) {
                    // By amount, the day headings give way to a plain ranking, each payment with its own date.
                    items(sorted, key = { it.id }) { TxnRow(it, false, onRowClick, onPickCategory = sortIt, lentTag = true) }
                } else byDay.forEach { (day, rs) ->
                    stickyHeader(key = "day$day") {
                        val spent = rs.filter { it.kind == Kind.EXPENSE }.rupees()
                        Row(Modifier.fillMaxWidth().background(ZColor.Paper).padding(top = 8.dp, bottom = 4.dp, start = 2.dp), verticalAlignment = Alignment.CenterVertically) {
                            Box(Modifier.weight(1f)) { Eyebrow(dayHeading(day)) }
                            if (spent > 0) MutedText(money(spent), 12)
                        }
                    }
                    items(rs, key = { it.id }) { TxnRow(it, false, onRowClick, onPickCategory = sortIt, showDate = false, lentTag = true) }
                }
            }
            sorting?.let { r -> if (onRecategorize != null && onNewCat != null) QuickCategoryDialog(r, onRecategorize, onNewCat) { sorting = null } }
            if (filtering) Dialog(onDismissRequest = { filtering = false }) {
                Column(Modifier.fillMaxWidth().zCard(zRound(20.dp)).padding(18.dp)) {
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
                            modifier = Modifier.clip(zRound(10.dp)).clickable { clearChips(); accF = null; highFirst = false }.padding(12.dp))
                        Spacer(Modifier.width(6.dp))
                        Box(Modifier.clip(zRound(24.dp)).background(ZColor.Accent).clickable { filtering = false }
                            .padding(horizontal = 22.dp, vertical = 14.dp)) {
                            Text(stringResource(R.string.done), color = ZColor.AccentInk, fontWeight = FontWeight.SemiBold)
                        }
                    }
                }
            }
        }
    }
}

// One category's monthly limit, from the design: a sheet with the amount large, what you usually spend, three quick
// amounts, "Save limit" and "Remove limit". [usual] is the usual month's spending in this category (0 when not known).
@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable internal fun CategoryBudgetDialog(category: String, current: Double, onSave: (Double) -> Unit, onDismiss: () -> Unit, usual: Double = 0.0) {
    var amt by remember { mutableStateOf(if (current > 0) current.toLong().toString() else "") }
    ZSheet(onDismiss) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp).padding(bottom = 16.dp)) {
            Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                MerchantTile("", category, 36.dp)
                Spacer(Modifier.width(12.dp))
                Text(catName(category) + " limit", color = ZColor.Ink, fontSize = 18.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f),
                    maxLines = 2)
            }
            FitText("₹" + (amt.toLongOrNull()?.let { groupIndian(it) } ?: "0"), if (amt.isEmpty()) ZColor.Muted else ZColor.Ink, 44.sp,
                fontWeight = FontWeight.Bold, textAlign = androidx.compose.ui.text.style.TextAlign.Center, modifier = Modifier.fillMaxWidth().padding(top = 12.dp))
            Text(if (usual > 0) "You usually spend " + money(usual) + " a month here" else "a month", color = ZColor.Muted, fontSize = 13.sp,
                textAlign = androidx.compose.ui.text.style.TextAlign.Center, modifier = Modifier.fillMaxWidth().padding(bottom = 12.dp))
            if (usual > 0) {
                fun round500(v: Double) = (Math.round(v / 500.0) * 500).coerceAtLeast(500)
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(round500(usual * 0.9), round500(usual), round500(usual * 1.1)).distinct().forEach { q ->
                        Box(Modifier.weight(1f).heightIn(min = 44.dp).clip(zRound(22.dp)).background(if (amt == q.toString()) ZColor.Ink else ZColor.Paper)
                            .clickable { amt = q.toString() }, contentAlignment = Alignment.Center) {
                            Text(money(q.toDouble()), color = if (amt == q.toString()) ZColor.Paper else ZColor.Ink, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                        }
                    }
                }
                Spacer(Modifier.height(12.dp))
            }
            listOf("123", "456", "789", " 0<").forEach { line ->
                Row(Modifier.fillMaxWidth().padding(bottom = 6.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    line.forEach { k ->
                        Box(Modifier.weight(1f).height(50.dp).clip(zRound(14.dp)).then(if (k == ' ') Modifier else Modifier.background(ZColor.Paper).clickable {
                            amt = if (k == '<') amt.dropLast(1) else (amt + k).trimStart('0').take(8)
                        }.buttonLabel(if (k == '<') "Delete" else "$k")), contentAlignment = Alignment.Center) {
                            if (k != ' ') Text(if (k == '<') "⌫" else "$k", color = ZColor.Ink, fontSize = 22.sp, fontWeight = FontWeight.SemiBold)
                        }
                    }
                }
            }
            val a = amt.toDoubleOrNull() ?: 0.0
            PrimaryButton("Save limit", a > 0, Modifier.padding(top = 10.dp)) { onSave(a) }
            if (current > 0) Text("Remove limit", color = ZColor.Warn, fontSize = 15.sp, fontWeight = FontWeight.SemiBold,
                textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                modifier = Modifier.fillMaxWidth().padding(top = 8.dp).clip(zRound(24.dp)).clickable { onSave(0.0) }.padding(14.dp))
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
        Column(Modifier.fillMaxWidth().heightIn(max = popMax(640.dp)).zCard(zRound(20.dp)).padding(20.dp)) {
            Text(stringResource(R.string.budgets), color = ZColor.Ink, fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
            Spacer(Modifier.height(6.dp))
            MutedText(stringResource(R.string.a_monthly_limit_per_category), 12)
            Spacer(Modifier.height(12.dp))
            // The month's total limit sits on top, so every budget is in one place.
            if (onMonthly != null) {
                Row(Modifier.fillMaxWidth().clip(zRound(14.dp)).background(ZColor.Tile).clickable { onMonthly() }
                    .padding(horizontal = 14.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(stringResource(R.string.monthly_total), color = ZColor.Ink, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                    Text((if (monthly > 0) money(monthly) else stringResource(R.string.not_set)) + "  ›", color = ZColor.Accent, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                }
                Spacer(Modifier.height(10.dp))
            }
            // The list takes what room is left, so Done below it is never cut, even on a short phone.
            Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState())) {
                val big = androidx.compose.ui.platform.LocalDensity.current.fontScale >= 1.3f
                names.forEach { c ->
                    // At large text the name gets its own line, so categories stay told apart.
                    if (big) Row(Modifier.fillMaxWidth().padding(top = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                        MerchantTile("", c, 30.dp); Spacer(Modifier.width(8.dp))
                        Text(catName(c), color = ZColor.Ink, fontSize = 14.sp, modifier = Modifier.weight(1f))
                    }
                    Row(Modifier.fillMaxWidth().padding(vertical = 5.dp), verticalAlignment = Alignment.CenterVertically) {
                        if (!big) {
                            MerchantTile("", c, 30.dp)
                            Spacer(Modifier.width(8.dp))
                            Text(catName(c), color = ZColor.Ink, fontSize = 14.sp, modifier = Modifier.weight(1f),
                                maxLines = 1, overflow = TextOverflow.Ellipsis)
                        } else Spacer(Modifier.weight(1f))
                        Chip(stringResource(R.string.fixed), flags[c] == true) { flags[c] = flags[c] != true }
                        Spacer(Modifier.width(6.dp))
                        OutlinedTextField(
                            value = drafts[c] ?: "",
                            onValueChange = { v -> drafts[c] = moneyInput(v) },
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
                Modifier.align(Alignment.End).heightIn(min = 48.dp).clip(zRound(16.dp)).background(RvPrimary)
                    .clickable {
                        names.forEach { c ->
                            val a = drafts[c]?.replace(",", "")?.toDoubleOrNull() ?: 0.0
                            if ((budgets[c] ?: 0.0) != a) onSet(c, a)
                            val fx = flags[c] == true && a > 0
                            if (fx && (fixed[c] ?: 0.0) != a) onFixed(c, a)
                            if (!fx && fixed.containsKey(c)) onFixed(c, 0.0)
                        }
                        onDismiss()
                    }.padding(horizontal = 22.dp, vertical = 14.dp),
            ) { Text(stringResource(R.string.done), color = RvOnPrimary, fontWeight = FontWeight.SemiBold) }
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
    // Divide by the months that have any money in them, so a first month isn't spread over three.
    val seen = mi.count { it.second > 0 || it.third > 0 }.coerceAtLeast(1).toDouble()
    val avgIn = mi.sumOf { it.third } / seen
    val avgSpent = mi.sumOf { it.second } / seen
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
            value = v, onValueChange = { x -> set(moneyInput(x)) }, singleLine = true,
            label = { Text(label) }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            modifier = Modifier.fillMaxWidth(),
        )
    }
    // The page lifts above the keyboard, so what you type stays in sight.
    Dialog(onDismissRequest = { save() }, properties = androidx.compose.ui.window.DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
        PageWindow()
        Box(Modifier.fillMaxSize().zPage().statusBarsPadding().padBarGap().imePadding()) {
            Column(
                Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.navigationBars)
                    .verticalScroll(rememberScrollState())
                    .padding(start = 18.dp, end = 18.dp, top = 40.dp, bottom = 28.dp),
            ) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text(stringResource(R.string.savings_plan), color = ZColor.Ink, fontSize = 20.sp, fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.weight(1f))
                    Box(Modifier.clip(zRound(24.dp)).background(ZColor.Accent).clickable { save() }
                        .padding(horizontal = 22.dp, vertical = 14.dp)) {
                        Text(stringResource(R.string.done), color = ZColor.AccentInk, fontWeight = FontWeight.SemiBold)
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
                        Row(Modifier.fillMaxWidth().height(10.dp).clip(zRound(5.dp))) {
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
                        Row(Modifier.fillMaxWidth().height(10.dp).clip(zRound(5.dp))) {
                            Box(Modifier.weight(inv).fillMaxHeight().background(ZColor.InkSoft))
                            Box(Modifier.weight(1f - inv).fillMaxHeight().background(ZColor.Accent))
                        }
                        Spacer(Modifier.height(8.dp))
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Box(Modifier.size(8.dp).clip(zRound(4.dp)).background(ZColor.InkSoft))
                                Spacer(Modifier.width(6.dp)); MutedText(stringResource(R.string.you_put_in) + inr(invested), 12)
                            }
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Box(Modifier.size(8.dp).zFill(zRound(4.dp), ZColor.Accent))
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
        Modifier.width(150.dp).clip(zRound(16.dp)).background(ZColor.Paper)
            .border(1.dp, ZColor.Line, zRound(16.dp)).clickable { onClick() }.padding(12.dp),
    ) {
        Box(Modifier.size(34.dp).clip(zRound(17.dp)).background(color.copy(alpha = 0.18f)), contentAlignment = Alignment.Center) {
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
        Column(Modifier.fillMaxWidth().zCard(zRound(20.dp)).padding(20.dp)
            .heightIn(max = popMax(640.dp)).verticalScroll(rememberScrollState())) {
            Text(stringResource(R.string.new_category), color = ZColor.Ink, fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
            Spacer(Modifier.height(12.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    Modifier.size(44.dp).clip(zRound(12.dp)).background(Color(color).copy(alpha = 0.2f)),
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
                Modifier.fillMaxWidth().clip(zRound(16.dp)).background(ZColor.Paper)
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
                Modifier.fillMaxWidth().clip(zRound(16.dp)).background(ZColor.Paper)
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
                Modifier.align(Alignment.End).zFill(zRound(24.dp), ZColor.Accent)
                    .clickable { if (name.trim().isNotEmpty()) onCreate(name.trim(), "i:$icon", color) }
                    .padding(horizontal = 22.dp, vertical = 14.dp),
            ) { Text(stringResource(R.string.create), color = ZColor.AccentInk, fontWeight = FontWeight.SemiBold) }
        }
    }
}

@Composable internal fun LendRow(
    person: String, total: Double, bal: Double, color: Color, verb: String, onClick: () -> Unit,
) {
    Row(
        Modifier.fillMaxWidth().clip(zRound(10.dp)).clickable { onClick() }.padding(vertical = 4.dp),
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
        Text(money(bal), fontFamily = ZStyle.num, color = if (bal <= 0.0) ZColor.Muted else color, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
        Spacer(Modifier.width(6.dp))
        ZGlyph("›", color = ZColor.Muted, fontSize = 16.sp)
    }
}

@Composable internal fun LendingDialog(
    person: String, lentRows: List<Row>, repaidSoFar: Double,
    onRowClick: (Row) -> Unit, onSave: (Double) -> Unit, onDismiss: () -> Unit,
    youOwe: Boolean = false, payments: List<Row> = emptyList(), onLinkPayment: (Row) -> Unit = {},
) {
    var asking by remember { mutableStateOf<Double?>(null) }
    asking?.let { amt ->
        HowRepaidSheet(person, amt - repaidSoFar, youOwe, payments, onDismiss = { asking = null }) { picked ->
            onSave(amt); picked?.let(onLinkPayment); asking = null; onDismiss()
        }
        return
    }
    val total = lentRows.rupees()
    var text by remember { mutableStateOf(if (repaidSoFar > 0) fmtPlain(repaidSoFar) else "") }
    val entered = text.replace(",", "").toDoubleOrNull() ?: 0.0
    val balance = (total - entered).coerceAtLeast(0.0)
    val headWord = if (youOwe) "Borrowed" else "Lent"
    Dialog(onDismissRequest = onDismiss) {
        Column(Modifier.fillMaxWidth().zCard(zRound(20.dp)).padding(20.dp)) {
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
                onValueChange = { v -> text = moneyInput(v) },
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
                    Modifier.clip(zRound(20.dp)).clickable { onDismiss() }
                        .padding(horizontal = 16.dp, vertical = 10.dp),
                ) { Text(stringResource(R.string.cancel), color = ZColor.Muted, fontWeight = FontWeight.SemiBold) }
                Spacer(Modifier.width(8.dp))
                Box(
                    Modifier.zFill(zRound(24.dp), ZColor.Accent)
                        // More repaid than before: ask how it came back (a payment to link, or cash) before saving.
                        .clickable { if (entered > repaidSoFar + 0.5) asking = entered else { onSave(entered); onDismiss() } }.padding(horizontal = 22.dp, vertical = 14.dp),
                ) { Text(stringResource(R.string.save), color = ZColor.AccentInk, fontWeight = FontWeight.SemiBold) }
            }
        }
    }
}

@Composable internal fun TxnDetailDialog(t: Row, onReclassify: (Kind, String) -> Unit, onNewCat: (((String) -> Unit)) -> Unit,
    onReclassifyOnly: ((Kind, String) -> Unit)? = null,
    onRetitle: (String) -> Unit = {}, onSplit: (() -> Unit)? = null, onRenameAll: ((String) -> Unit)? = null,
    refundOf: Row? = null, onRefundAnswer: (Boolean) -> Unit = {},
    refunds: List<Row> = emptyList(), refundFor: Row? = null, onUnlinkRefund: () -> Unit = {}, onOpenRow: (Row) -> Unit = {},
    copyOf: Row? = null, onSameCopy: () -> Unit = {}, onTwoPayments: () -> Unit = {},
    visits: Int = 0, onOpenPayee: (() -> Unit)? = null, income: Boolean = false, visitsYear: Int = 0, totalYear: Double = 0.0,
    sameSuggest: String? = null, sameAlso: List<String> = emptyList(), samePickList: List<Pair<String, Int>> = emptyList(), closeCount: Int = 0,
    onSame: ((String) -> Unit)? = null, onNotSame: (String) -> Unit = {},
    onDelete: (() -> Unit)? = null, onRemoveSplit: (() -> Unit)? = null,
    onLink: ((String) -> Unit)? = null, splitParts: List<Row> = emptyList(),
    onCount: (Boolean) -> Unit = {},
    note: String? = null, onNote: (String) -> Unit = {},
    event: String? = null, onEvent: (String) -> Unit = {}, onOpenEvent: (String) -> Unit = {},
    onDismiss: () -> Unit) {
    val titleIdeas = remember(t.id) { Parser.suggestTitles(t.raw, t.counterparty).filter { !Parser.isBankWord(it, t.source) } }
    val moneyIn = t.kind == Kind.INCOME || t.kind == Kind.REFUND || t.kind == Kind.BORROWED
    val unsorted = t.kind == Kind.EXPENSE && t.category == "Unknown"
    var samePicking by remember { mutableStateOf(false) }
    var eventPicking by remember { mutableStateOf(false) }
    var retitling by remember { mutableStateOf(false) }
    var writing by remember(t.id) { mutableStateOf(false) }
    var editing by remember { mutableStateOf(false) }
    var newTitle by remember { mutableStateOf(t.counterparty ?: "") }
    var saved by remember { mutableStateOf<String?>(null) }
    // The Payment page from the revamp mock: who, how much and when on top; one card of facts (category, account,
    // event, note, counted); a link to this payee's payments; the bank's message; Split as the second action; Delete last.
    // It fills the screen and Back closes it; it lifts above the keyboard so a note being typed stays in sight.
    Dialog(onDismissRequest = onDismiss, properties = androidx.compose.ui.window.DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
        PageWindow()
        Box(Modifier.fillMaxSize().zPage().statusBarsPadding().padBarGap().imePadding()) {
            Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(start = 16.dp, end = 16.dp, top = 8.dp, bottom = if (Picking.active) 152.dp else 32.dp)) {
                val ctx = LocalContext.current
                // Report: send us this message when Zelu read it wrong. The email is filled in for you; you press Send.
                fun report() {
                    val v = BuildConfig.VERSION_NAME
                    val mail = android.content.Intent(android.content.Intent.ACTION_SENDTO, android.net.Uri.parse("mailto:"))
                        .putExtra(android.content.Intent.EXTRA_EMAIL, arrayOf(Storage.reportEmail(ctx)))
                        .putExtra(android.content.Intent.EXTRA_SUBJECT, ReportMail.subject(t, v))
                        .putExtra(android.content.Intent.EXTRA_TEXT, ReportMail.body(t, v, BuildConfig.VERSION_CODE.toLong(), android.os.Build.VERSION.SDK_INT, ""))
                    runCatching { ctx.startActivity(mail) }.onFailure {
                        android.widget.Toast.makeText(ctx, ctx.getString(R.string.no_email_app), android.widget.Toast.LENGTH_SHORT).show()
                    }
                }
                RvTopBar(stringResource(R.string.payment_word), onDismiss) {
                    // As in the design: only the pencil. (PAY-106: the ⋮ menu is gone; leaving an event is in the event picker,
                    // taking a split apart is on the split card.)
                    RvCircle(DIc.PencilSimple, stringResource(R.string.edit_title)) { retitling = true }
                }
                // Who, how much and when.
                Column(Modifier.fillMaxWidth().staggerIn().padding(top = 16.dp, bottom = 24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    // The same picture as in the list: the shop's logo, or the category's icon, in a 64dp circle.
                    val (pic, picTint) = payIcon(unsorted, moneyIn, t.category)
                    PayMark(t.counterparty?.takeIf { it.isNotBlank() } ?: "", pic, picTint, 64.dp, 30.dp, circle = true, play = "page" + t.id)
                    Spacer(Modifier.height(16.dp))
                    // A split with people shows the whole payment; your share is in the split card below. Paise as the SMS has them.
                    val back = refunds.sumOf { it.amount }
                    Text((if (moneyIn) "+" else "−") + moneyExact((SplitMarks.wholeOf(t)?.let { it / 100.0 } ?: t.amount) - back),
                        color = if (t.kind == Kind.IGNORE) ZColor.Muted else if (moneyIn) InGreen else ZColor.Ink, fontSize = 38.sp, fontWeight = FontWeight.SemiBold,
                        letterSpacing = (-1.2).sp,
                        style = androidx.compose.ui.text.TextStyle(fontFeatureSettings = "tnum"),
                        // Not counted: the amount is struck through.
                        textDecoration = if (t.kind == Kind.IGNORE) androidx.compose.ui.text.style.TextDecoration.LineThrough else null)
                    if (back > 0) Text(money(t.amount) + " paid", color = ZColor.Muted, fontSize = 14.sp,
                        textDecoration = androidx.compose.ui.text.style.TextDecoration.LineThrough)
                    // The name: tap it to rename, like the pencil.
                    val whenText = when (t.date) { Dates.today() -> "Today"; Dates.shiftDays(Dates.today(), -1) -> "Yesterday"; else -> prettyDate(t.date) }
                    Text(rowTitle(t) + " · " + whenText + (TxnTime.label(t).let { if (it.isNotEmpty()) ", $it" else "" }),
                        color = ZColor.Muted, fontSize = 13.sp, textAlign = TextAlign.Center, maxLines = 2, overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.clip(zRound(12.dp)).clickable(onClickLabel = stringResource(R.string.edit_title)) { retitling = true }
                            .heightIn(min = 48.dp).wrapContentHeight().padding(horizontal = 8.dp, vertical = 6.dp))
                    if (back > 0) {
                        Spacer(Modifier.height(8.dp))
                        Text("↩ " + money(back) + " refunded", color = ZColor.Income, fontSize = 13.sp, fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.clip(zRound(16.dp)).background(ZColor.IncomeSoft).padding(horizontal = 12.dp, vertical = 4.dp))
                    }
                    // Paid in another currency: shown as charged, the rupee figure above being Zelu's estimate.
                    Parser.foreign(t.raw)?.let { fx ->
                        Spacer(Modifier.height(8.dp))
                        Text(Fx.label(fx) + " · " + stringResource(R.string.international_payment), color = ZColor.Ink, fontSize = 13.sp, fontWeight = FontWeight.Medium,
                            modifier = Modifier.clip(zRound(16.dp)).background(ZColor.Tile).padding(horizontal = 12.dp, vertical = 4.dp))
                    }
                    saved?.let { Spacer(Modifier.height(8.dp)); Text("✓ $it", color = ZColor.Income, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center) }
                }
                if (retitling) RenameSheet(rowTitle(t), t.counterparty?.let { niceName(it) }, newTitle, { newTitle = it }, titleIdeas,
                    onDismiss = { retitling = false }) { all ->
                    val v = newTitle.trim()
                    if (v.isNotBlank()) {
                        if (all && onRenameAll != null) onRenameAll(v) else onRetitle(v)
                        retitling = false; saved = (if (all && onRenameAll != null) "All payments renamed to " else "Renamed to ") + v
                    }
                }
                // The facts, one card: category, account, event, note, counted.
                val catLabel = if ((t.kind == Kind.EXPENSE || t.kind == Kind.IGNORE) && t.category in CustomCats.names) customLabel(t.category) else if (t.kind == Kind.IGNORE) t.category else subtitleFor(t)
                Column(Modifier.fillMaxWidth().staggerIn().rvCard().padding(vertical = 4.dp)) {
                    RvLine(stringResource(R.string.category_label), onClick = { editing = true }) {
                        // Not sorted yet reads as a question in gold, as in the list, not as a fault in red.
                        Row(Modifier.clip(zRound(16.dp)).background(if (unsorted) ZColor.AmberSoft else ZColor.Tile).padding(horizontal = 12.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically) {
                            val ph = if (unsorted) PhMore.Question else PhMore.forCategory(t.category)
                            // The list's style: a black outline over the category's colour.
                            if (ph != null) { InkDuo(ph, 16.dp, if (unsorted) AskGold else catColor(t.category)); Spacer(Modifier.width(8.dp)) }
                            Text(if (unsorted) "What was this?" else catLabel, color = if (unsorted) AskGold else ZColor.Ink,
                                fontSize = 13.sp, fontWeight = FontWeight.SemiBold, maxLines = 2, overflow = TextOverflow.Ellipsis)
                        }
                    }
                    if (t.account.isNotBlank()) {
                        RvDivider()
                        RvLine(stringResource(if (moneyIn) R.string.into_label else R.string.paid_from_label)) {
                            // Wraps rather than cut, so the last four digits that tell cards apart always show.
                            Text(accountLabel(t.account), color = ZColor.Ink, fontSize = 15.sp, textAlign = TextAlign.End)
                        }
                    }
                    RvDivider()
                    RvLine(stringResource(R.string.trip_or_event), onClick = { eventPicking = true }) { RvValue(event ?: stringResource(R.string.none_word), strong = event != null) }
                    RvDivider()
                    RvLine(stringResource(R.string.note_word), onClick = { writing = true }) {
                        Text(if (note.isNullOrBlank()) stringResource(R.string.add_a_note) else note, color = if (note.isNullOrBlank()) ZColor.Muted else ZColor.Ink,
                            fontSize = 15.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
                // Your note, being written: a text box with recent notes to reuse.
                if (writing) {
                    var draft by remember(t.id, note) { mutableStateOf(note ?: "") }
                    Column(Modifier.fillMaxWidth().padding(top = 8.dp).rvCard().padding(16.dp)) {
                        androidx.compose.foundation.text.BasicTextField(
                            value = draft, onValueChange = { draft = it.take(200) },
                            textStyle = androidx.compose.ui.text.TextStyle(color = ZColor.Ink, fontSize = 15.sp),
                            cursorBrush = androidx.compose.ui.graphics.SolidColor(ZColor.Ink),
                            modifier = Modifier.fillMaxWidth().clip(zRound(12.dp)).background(ZColor.Tile).padding(16.dp).heightIn(min = 48.dp),
                            decorationBox = { inner -> if (draft.isEmpty()) Text(stringResource(R.string.note_hint), color = ZColor.Muted, fontSize = 15.sp); inner() },
                        )
                        val chips = Notes.recent().filter { !it.equals(draft, ignoreCase = true) }
                        if (chips.isNotEmpty()) {
                            Spacer(Modifier.height(8.dp))
                            ChipScroll { chips.forEach { c -> Chip(c, false) { draft = c } } }
                        }
                        Row(Modifier.fillMaxWidth().padding(top = 8.dp), horizontalArrangement = Arrangement.End, verticalAlignment = Alignment.CenterVertically) {
                            QuietButton(stringResource(R.string.cancel)) { writing = false; draft = note ?: "" }
                            Spacer(Modifier.width(8.dp))
                            RvPrimaryButton(stringResource(R.string.save), modifier = Modifier.width(120.dp)) { writing = false; onNote(draft) }
                        }
                    }
                }
                // This payee's payments, and the event it belongs to.
                if (onOpenPayee != null && visits >= 1) {
                    Spacer(Modifier.height(8.dp))
                    val who = niceName(t.counterparty ?: rowTitle(t))
                    // "14 this year · ₹6,920": the same words for a shop, a person, rent or an app.
                    RvLinkCard(stringResource(R.string.all_payments_to, who),
                        if (visitsYear > 0) "$visitsYear this year · " + (if (Privacy.hideBalance) Privacy.MASK else money(totalYear))
                        else if (visits == 1) "Once before this year" else "$visits before this year") { onOpenPayee() }
                }
                if (event != null) {
                    Spacer(Modifier.height(8.dp))
                    RvLinkCard(event, stringResource(R.string.see_event), DIc.Confetti) { onOpenEvent(event) }
                }
                // The bank's own message: three lines, tap for all of it.
                if (t.raw.isNotBlank()) {
                    var open by remember(t.id) { mutableStateOf(false) }
                    Spacer(Modifier.height(8.dp))
                    Column(Modifier.fillMaxWidth().rvCard().clickable { open = !open }.padding(16.dp)) {
                        // The design's card: an icon, "From SMS:" and the message in quotes; the sender and "Show all" go under it.
                        Row(verticalAlignment = Alignment.Top) {
                            DuoIcon(DIc.ChatText, 18.dp, ZColor.Muted)
                            Spacer(Modifier.width(10.dp))
                            Column(Modifier.weight(1f)) {
                                Text(androidx.compose.ui.text.buildAnnotatedString {
                                    withStyle(androidx.compose.ui.text.SpanStyle(fontWeight = FontWeight.SemiBold, color = ZColor.Ink)) { append("From SMS: ") }
                                    append("\u201C" + t.raw.trim() + "\u201D")
                                }, color = ZColor.InkSoft, fontSize = 13.sp, lineHeight = 19.sp, maxLines = if (open) Int.MAX_VALUE else 3, overflow = TextOverflow.Ellipsis)
                                Spacer(Modifier.height(6.dp))
                                Row {
                                    Text(Parser.senderCore(t.source), color = ZColor.Muted, fontSize = 12.sp, maxLines = 1, modifier = Modifier.weight(1f))
                                    Text(stringResource(if (open) R.string.show_less else R.string.show_all), color = ZColor.Muted, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                                }
                            }
                        }
                        if (open) {
                            val clip = androidx.compose.ui.platform.LocalClipboardManager.current
                            QuietButton(stringResource(R.string.copy_word), color = ZColor.Ink) { clip.setText(androidx.compose.ui.text.AnnotatedString(t.raw)) }
                        }
                    }
                }
                if (eventPicking) EventChooser(stringResource(R.string.add_to_event), event, onDismiss = { eventPicking = false },
                    removeLabel = event?.let { stringResource(R.string.remove_from_event, it) }) { eventPicking = false; onEvent(it) }
                if (samePicking && onSame != null) Dialog(onDismissRequest = { samePicking = false }) {
                    Column(Modifier.fillMaxWidth().rvCard().padding(16.dp)) {
                        Text(stringResource(R.string.same_as_title), color = ZColor.Ink, fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
                        Spacer(Modifier.height(8.dp))
                        fun pick(n: String, c: Int) = Pick(Icons.Rounded.Storefront, niceName(n) + "  ·  " + c, ZColor.Ink, false) { samePicking = false; onSame(n) }
                        PickList(buildList {
                            if (closeCount > 0) add(stringResource(R.string.close_names) to samePickList.take(closeCount).map { (n, c) -> pick(n, c) })
                            add(stringResource(R.string.everyone_label) to samePickList.drop(closeCount).map { (n, c) -> pick(n, c) })
                        })
                    }
                }
                // A payee name very close to another one: asked once whether they are the same place.
                if (onSame != null && sameSuggest != null) {
                    var hidden by remember(sameSuggest) { mutableStateOf(false) }
                    if (!hidden) Column(Modifier.fillMaxWidth().padding(top = 8.dp).rvCard().padding(16.dp)) {
                        Text(stringResource(R.string.same_as_q, niceName(sameSuggest)), color = ZColor.Ink, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                        if (sameAlso.isNotEmpty()) MutedText(stringResource(R.string.also_seen, sameAlso.joinToString(", ") { niceName(it) }), 12)
                        Spacer(Modifier.height(8.dp))
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            SettleButton(stringResource(R.string.no_different), false, Modifier.weight(1f)) { hidden = true; onNotSame(sameSuggest) }
                            SettleButton(stringResource(R.string.yes_same), true, Modifier.weight(1f)) { onSame(sameSuggest) }
                        }
                    }
                }
                // The split, on the payment itself: who owes what (or which categories), and a way to take it apart.
                if (splitParts.size > 1) Column(Modifier.fillMaxWidth().padding(top = 8.dp).rvCard().padding(horizontal = 16.dp, vertical = 8.dp)) {
                    val withPeople = splitParts.any { it.kind == Kind.LENT }
                    Row(Modifier.heightIn(min = 48.dp), verticalAlignment = Alignment.CenterVertically) {
                        DuoIcon(if (withPeople) DIc.UsersThree else DIc.ArrowsSplit, 18.dp, ZColor.Ink)
                        Spacer(Modifier.width(8.dp))
                        Text(stringResource(if (withPeople) R.string.split_with_people else R.string.split_into_categories), color = ZColor.Ink, fontSize = 15.sp,
                            fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                    }
                    splitParts.forEach { p ->
                        Row(Modifier.heightIn(min = 40.dp), verticalAlignment = Alignment.CenterVertically) {
                            val who = if (p.kind == Kind.LENT) niceName(p.counterparty ?: "") else if (withPeople) stringResource(R.string.you_label) else p.category
                            Text(who, color = ZColor.Ink, fontSize = 14.sp, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(if (p.kind == Kind.LENT) stringResource(R.string.owes_you) + " " else if (withPeople) p.category + " · " else "",
                                color = ZColor.Muted, fontSize = 12.sp, maxLines = 1)
                            Text(money(p.amount), fontFamily = ZStyle.num, color = if (p.kind == Kind.LENT) ZColor.Income else ZColor.Ink, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                        }
                    }
                }
                // A refund that may belong to a purchase: the purchase, and a yes or a no.
                if (refundOf != null) Column(Modifier.fillMaxWidth().padding(top = 8.dp).rvCard().padding(16.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        MerchantTile(refundOf.counterparty ?: refundOf.category, refundOf.category, 40.dp, kind = refundOf.kind)
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Text(rowTitle(refundOf), color = ZColor.Ink, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            MutedText(prettyDate(refundOf.date), 12)
                        }
                        Text(money(refundOf.amount), fontFamily = ZStyle.num, color = ZColor.Ink, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
                    }
                    Spacer(Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        SettleButton(stringResource(R.string.not_related), false, Modifier.weight(1f)) { onRefundAnswer(false) }
                        SettleButton(stringResource(R.string.same_payment), true, Modifier.weight(1f)) { onRefundAnswer(true) }
                    }
                }
                // A purchase's refunds, each one tappable, and what you spent after them.
                if (refunds.isNotEmpty()) Column(Modifier.fillMaxWidth().padding(top = 8.dp).rvCard().padding(16.dp)) {
                    Text("Refunds", color = ZColor.Muted, fontSize = 13.sp, fontWeight = FontWeight.Medium)
                    refunds.forEach { f ->
                        Row(Modifier.fillMaxWidth().heightIn(min = 56.dp).clip(zRound(12.dp)).clickable { onOpenRow(f) }, verticalAlignment = Alignment.CenterVertically) {
                            Box(Modifier.size(40.dp).clip(CircleShape).background(ZColor.IncomeSoft), contentAlignment = Alignment.Center) {
                                Text("↩", color = ZColor.Income, fontWeight = FontWeight.Bold)
                            }
                            Spacer(Modifier.width(12.dp))
                            Column(Modifier.weight(1f)) {
                                Text(rowTitle(f), color = ZColor.Ink, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                MutedText(prettyDate(f.date), 12)
                            }
                            Text("−" + money(f.amount), fontFamily = ZStyle.num, color = ZColor.Income, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                        }
                    }
                    Box(Modifier.fillMaxWidth().padding(vertical = 8.dp).height(1.dp).background(ZColor.Line))
                    Row(Modifier.fillMaxWidth()) {
                        Text("You spent", color = ZColor.Ink, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                        Text(money(t.amount - refunds.sumOf { it.amount }), fontFamily = ZStyle.num, color = ZColor.Ink, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                    }
                    if (onLink != null) QuietButton("+ Link another refund", Modifier.fillMaxWidth(), color = ZColor.Ink) { onLink("refund") }
                }
                // A refund tied to a purchase: which one, and a way to untie it.
                if (refundFor != null) Column(Modifier.fillMaxWidth().padding(top = 8.dp).rvCard().padding(16.dp)) {
                    Text("Refund for", color = ZColor.Muted, fontSize = 13.sp, fontWeight = FontWeight.Medium)
                    Row(Modifier.fillMaxWidth().heightIn(min = 56.dp).clip(zRound(12.dp)).clickable { onOpenRow(refundFor) }, verticalAlignment = Alignment.CenterVertically) {
                        MerchantTile(refundFor.counterparty ?: refundFor.category, refundFor.category, 40.dp, kind = refundFor.kind)
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Text(rowTitle(refundFor), color = ZColor.Ink, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            MutedText(prettyDate(refundFor.date) + " · " + refundFor.category, 12)
                        }
                        Text(money(refundFor.amount), fontFamily = ZStyle.num, color = ZColor.Ink, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                    }
                    QuietButton("Unlink", Modifier.fillMaxWidth()) { onUnlinkRefund() }
                }
                // The same message twice: the other one, and which it is. Tap it to read the other message.
                var showCopy by remember(copyOf?.id) { mutableStateOf(false) }
                if (copyOf != null) Column(Modifier.fillMaxWidth().padding(top = 8.dp).rvCard().padding(16.dp)) {
                    Row(Modifier.clip(zRound(12.dp)).clickable { showCopy = !showCopy }.heightIn(min = 48.dp), verticalAlignment = Alignment.CenterVertically) {
                        MerchantTile(copyOf.counterparty ?: copyOf.category, copyOf.category, 40.dp, kind = copyOf.kind)
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Text(rowTitle(copyOf), color = ZColor.Ink, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            MutedText(prettyDate(copyOf.date) + (TxnTime.label(copyOf).let { if (it.isNotEmpty()) ", $it" else "" }), 12)
                        }
                        Text(money(copyOf.amount), fontFamily = ZStyle.num, color = ZColor.Ink, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
                        Spacer(Modifier.width(8.dp))
                        DuoIcon(DIc.CaretRight, 14.dp, ZColor.Muted)
                    }
                    if (showCopy) Column(Modifier.padding(top = 8.dp).fillMaxWidth().clip(zRound(12.dp)).background(ZColor.Tile).padding(16.dp)) {
                        MutedText(copyOf.source, 12)
                        Spacer(Modifier.height(8.dp))
                        Text(copyOf.raw, color = ZColor.Ink, fontSize = 14.sp, lineHeight = 20.sp)
                    }
                    Spacer(Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        SettleButton(stringResource(R.string.dup_two), false, Modifier.weight(1f)) { onTwoPayments() }
                        SettleButton(stringResource(R.string.dup_same), true, Modifier.weight(1f)) { onSameCopy() }
                    }
                }
                // Split: the second action, grey. Delete: red text, last.
                if (onSplit != null) {
                    Spacer(Modifier.height(16.dp))
                    RvSecondaryButton(stringResource(if (t.id.contains('#')) R.string.remove_split else R.string.split_payment), DIc.ArrowsSplit) { onSplit() }
                }
                // The rarer actions, one quiet line instead of the old ⋮ menu and switch: leave it out of totals, link a refund or
                // a duplicate by hand, mark it the same as another, or report its message.
                var moreOpen by remember(t.id) { mutableStateOf(false) }
                Spacer(Modifier.height(8.dp))
                QuietButton("More actions", Modifier.fillMaxWidth(), color = ZColor.Ink) { moreOpen = true }
                if (onDelete != null) {
                    QuietButton(stringResource(R.string.delete_payment), Modifier.fillMaxWidth(), color = ZColor.Warn) { onDelete() }
                }
                if (moreOpen) Dialog(onDismissRequest = { moreOpen = false }) {
                    Column(Modifier.fillMaxWidth().rvCard(24.dp).padding(vertical = 8.dp)) {
                        Text("More actions", color = ZColor.Ink, fontSize = 18.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(horizontal = 20.dp, vertical = 12.dp))
                        @Composable fun act(label: String, sub: String? = null, onClick: () -> Unit) =
                            Column(Modifier.fillMaxWidth().heightIn(min = 52.dp).clickable(role = androidx.compose.ui.semantics.Role.Button) { moreOpen = false; onClick() }
                                .padding(horizontal = 20.dp, vertical = 10.dp), verticalArrangement = Arrangement.Center) {
                                Text(label, color = ZColor.Ink, fontSize = 15.sp, fontWeight = FontWeight.Medium)
                                if (sub != null) Text(sub, color = ZColor.Muted, fontSize = 13.sp)
                            }
                        val counted = t.kind != Kind.IGNORE
                        act(if (counted) "Leave out of totals" else "Count in totals again",
                            if (counted) "It stays in the list with its category" else "It counts in every total again") { onCount(!counted) }
                        if (onLink != null) {
                            act(stringResource(if (t.direction == Dir.DEBIT) R.string.link_refund else R.string.link_purchase)) { onLink(if (t.direction == Dir.DEBIT) "refund" else "purchase") }
                            act(stringResource(R.string.link_duplicate)) { onLink("dup") }
                        }
                        if (onSame != null && samePickList.isNotEmpty()) act(stringResource(R.string.same_as_another)) { samePicking = true }
                        if (t.raw.isNotBlank()) act(stringResource(R.string.report_this_message)) { report() }
                    }
                }
            }
        }
        if (editing) {
            // Picking a category saves it, closes the sheet and says so. The switch under the grid moves this payee's other
            // payments too; it starts on, as in the design, and you can switch it off for a one-off.
            val payee = t.counterparty?.takeIf { it.isNotBlank() }
            var all by remember(t.id) { mutableStateOf(true) }
            fun pick(kind: Kind, c: String) {
                val canAll = payee != null && onReclassifyOnly != null && visits > 1 && kind != Kind.INCOME && kind != Kind.IGNORE
                val every = canAll && all
                if (every || onReclassifyOnly == null) onReclassify(kind, c) else onReclassifyOnly(kind, c)
                editing = false
                saved = "Moved to ${if (c in CustomCats.names) customLabel(c) else c}" + (if (every) ", and ${niceName(payee!!)}'s other payments too" else "")
            }
            val out = t.direction == Dir.DEBIT
            CategoryGridSheet(stringResource(R.string.category_label), buildList {
                // Money out picks a spending category; money in picks what kind of income it was.
                if (out) add(stringResource(R.string.pick_spending) to (
                    Classifier.CATEGORIES.keys.map { c -> catPick(c, t.category == c) { pick(if (c == "Investment") Kind.INVEST else Kind.EXPENSE, c) } } +
                        CustomCats.names.map { c -> catPick(c, t.category == c) { pick(Kind.EXPENSE, c) } } +
                        kindPick("new", stringResource(R.string.new_label), false) { onNewCat { c -> pick(Kind.EXPENSE, c) } }))
                else add(stringResource(R.string.pick_money_in) to (IncomeCats.all.map { c -> catPick(c, t.category == c) { pick(Kind.INCOME, c) } } +
                    kindPick("income", stringResource(R.string.other_income), t.kind == Kind.INCOME && t.category == "Income") { pick(Kind.INCOME, "Income") }))
                // Only what fits the direction: money out can be a transfer or a loan you gave; money in can be a refund,
                // a transfer or a loan you took. Leaving it out of every total is the Counted switch.
                add(stringResource(if (out) R.string.pick_not_spending else R.string.pick_not_income) to buildList {
                    if (!out) add(kindPick("refund", stringResource(R.string.refund), t.kind == Kind.REFUND) { pick(Kind.REFUND, "Refund") })
                    add(kindPick("transfer", stringResource(R.string.transfer), t.kind == Kind.TRANSFER && t.category != "Card bill") { pick(Kind.TRANSFER, "Transfer") })
                    if (out) add(catPick("Card bill", t.kind == Kind.TRANSFER && t.category == "Card bill") { pick(Kind.TRANSFER, "Card bill") })
                    if (out) add(kindPick("lent", stringResource(R.string.lent), t.kind == Kind.LENT) { pick(Kind.LENT, "Lent") })
                    if (!out) add(kindPick("borrowed", stringResource(R.string.borrowed), t.kind == Kind.BORROWED) { pick(Kind.BORROWED, "Borrowed") })
                })
            }, onDismiss = { editing = false }, footer = if (payee != null && onReclassifyOnly != null && visits > 1 && out) ({
                val l = stringResource(R.string.use_for_every, niceName(payee))
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text(l, color = ZColor.Ink, fontSize = 15.sp, modifier = Modifier.weight(1f), maxLines = 2, overflow = TextOverflow.Ellipsis)
                    RvSwitch(all, l) { all = it }
                }
            }) else null)
        }
    }
}

// "23 Oct 2026" from "2026-10-23".
private fun fullDate(iso: String): String = try {
    iso.substring(8, 10).toInt().toString() + " " + MONTH_ABBR[iso.substring(5, 7).toInt() - 1] + " " + iso.take(4)
} catch (_: Exception) { iso }

// One action on a payment: a round tinted button with its word under it. Used on the Payment page and on a payment
// opened in a list, so both look alike.
@Composable internal fun RoundAction(icon: androidx.compose.ui.graphics.vector.ImageVector, label: String, onClick: () -> Unit) {
    Column(Modifier.width(76.dp).clip(zRound(16.dp)).zPress().clickable { onClick() }.padding(vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally) {
        Box(Modifier.size(52.dp).clip(CircleShape).background(ZColor.Tile), contentAlignment = Alignment.Center) {
            androidx.compose.material3.Icon(icon, null, tint = ZColor.Ink, modifier = Modifier.size(22.dp))
        }
        Spacer(Modifier.height(8.dp))
        Text(label, color = ZColor.Ink, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable private fun DetailDivider() {
    Box(Modifier.padding(start = 16.dp).fillMaxWidth().height(if (ZStyle.apple) 0.5.dp else 1.dp).background(ZColor.Line))
}

// One line of the Details list: a label on the left, its value or control on the right, 56dp tall.
@Composable private fun DetailLine(label: String, modifier: Modifier = Modifier, end: @Composable () -> Unit) {
    Row(modifier.fillMaxWidth().heightIn(min = 56.dp).padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(label, color = ZColor.Ink, fontSize = 15.sp, modifier = Modifier.weight(1f))
        end()
    }
}

// One action on the payment page: an icon over a short word, on a tile.
@Composable private fun ActionTile(icon: androidx.compose.ui.graphics.vector.ImageVector, label: String, modifier: Modifier, onClick: () -> Unit) {
    Column(modifier.zCard(zRound(20.dp)).clickable { onClick() }.padding(vertical = 12.dp),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(5.dp)) {
        androidx.compose.material3.Icon(icon, null, tint = ZColor.Accent, modifier = Modifier.size(20.dp))
        Text(label, color = ZColor.Ink, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(horizontal = 6.dp))
    }
}

// A yes or a no under a question on the payment page: the yes is filled, the no is outlined.
@Composable private fun SettleButton(label: String, primary: Boolean, modifier: Modifier, onClick: () -> Unit) {
    Box(modifier.heightIn(min = 48.dp).clip(zRound(16.dp)).background(if (primary) RvPrimary else ZColor.Tile)
        .clickable { onClick() }.padding(horizontal = 8.dp), contentAlignment = Alignment.Center) {
        Text(label, color = if (primary) RvOnPrimary else ZColor.Ink, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
    }
}

// ---------- shared pieces ----------

/** Edit a name: every payment to this payee (joins with a name you already have) or only this one. */
@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable private fun RenameSheet(current: String, payee: String?, value: String, onValue: (String) -> Unit, ideas: List<String>,
                                    onDismiss: () -> Unit, onSave: (Boolean) -> Unit) {
    var all by remember { mutableStateOf(payee != null) }
    // The payment page's own look: a soft grey field, black ticks, a black button with 16dp corners. No theme purple.
    ZSheet(onDismiss) {
        Column(Modifier.padding(horizontal = 16.dp).padding(bottom = 16.dp)) {
            Text(stringResource(R.string.edit_title), color = ZColor.Ink, fontSize = 22.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(12.dp))
            androidx.compose.foundation.text.BasicTextField(value, onValue, singleLine = true,
                textStyle = androidx.compose.ui.text.TextStyle(color = ZColor.Ink, fontSize = 16.sp), cursorBrush = androidx.compose.ui.graphics.SolidColor(ZColor.Ink),
                modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp).clip(zRound(14.dp)).background(ZColor.Tile).padding(horizontal = 16.dp).wrapContentHeight(),
                decorationBox = { inner -> if (value.isEmpty()) Text(current, color = ZColor.Muted, fontSize = 16.sp); inner() })
            if (ideas.isNotEmpty()) {
                Spacer(Modifier.height(8.dp))
                ChipScroll { ideas.forEach { n -> Chip(n, value.equals(n, ignoreCase = true)) { onValue(n) } } }
            }
            if (payee != null) {
                Spacer(Modifier.height(8.dp))
                RenameChoice(all, "Every payment to $payee", "Typing a name you already have joins the two") { all = true }
                RenameChoice(!all, "Only this payment", null) { all = false }
            }
            Spacer(Modifier.height(12.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                RvSecondaryButton(stringResource(R.string.cancel), modifier = Modifier.weight(1f)) { onDismiss() }
                RvPrimaryButton(stringResource(R.string.save), value.isNotBlank(), Modifier.weight(1f)) { onSave(all) }
            }
        }
    }
}

@Composable private fun RenameChoice(on: Boolean, title: String, sub: String?, onClick: () -> Unit) {
    Row(Modifier.fillMaxWidth().heightIn(min = 56.dp).clip(zRound(14.dp)).clickable(role = androidx.compose.ui.semantics.Role.RadioButton) { onClick() }
        .padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(22.dp).clip(androidx.compose.foundation.shape.CircleShape).background(if (on) ZColor.Ink else androidx.compose.ui.graphics.Color.Transparent)
            .border(2.dp, if (on) ZColor.Ink else ZColor.Line, androidx.compose.foundation.shape.CircleShape), contentAlignment = Alignment.Center) {
            if (on) DuoIcon(DIc.Check, 14.dp, ZColor.Card)
        }
        Spacer(Modifier.width(12.dp))
        Column {
            Text(title, color = ZColor.Ink, fontSize = 15.sp)
            if (sub != null) Text(sub, color = ZColor.Muted, fontSize = 13.sp)
        }
    }
}

/** Suggestions for the search text: (icon, "type|value|label"). A number offers over, under and exactly; ">" or "<" picks one. */
internal fun searchIdeas(q: String, cats: List<String>): List<Pair<String, String>> {
    val v = q.trim(); if (v.isEmpty()) return emptyList()
    Regex("""^([<>]?)\s*₹?\s*([\d,]+(?:\.\d+)?)$""").find(v)?.let { m ->
        val n = m.groupValues[2].replace(",", "").toDoubleOrNull() ?: return emptyList()
        val over = "›" to "gt|$n|Over ${money(n)}"; val under = "‹" to "lt|$n|Under ${money(n)}"
        return when (m.groupValues[1]) { ">" -> listOf(over); "<" -> listOf(under); else -> listOf(over, under, "=" to "eq|$n|Exactly ${money(n)}") }
    }
    val w = v.lowercase()
    return buildList {
        add("Aa" to "name|$w|Name contains \"$v\"")
        cats.firstOrNull { c -> c != "Unknown" && (customLabel(c).lowercase().startsWith(w) || c.lowercase().startsWith(w)) }?.let { add("▦" to "cat|$it|Category: ${customLabel(it)}") }
        add("✎" to "note|$w|Note contains \"$v\"")
    }
}

internal fun searchCond(c: String, r: Row): Boolean {
    val p = c.split('|'); if (p.size < 2) return true
    val v = p[1]
    return when (p[0]) {
        "name" -> rowTitle(r).contains(v, ignoreCase = true) || (r.counterparty ?: "").contains(v, ignoreCase = true)
        "cat" -> r.category == v
        "note" -> (Notes.of(r) ?: "").contains(v, ignoreCase = true)
        "gt" -> r.amount > (v.toDoubleOrNull() ?: 0.0)
        "lt" -> r.amount < (v.toDoubleOrNull() ?: Double.MAX_VALUE)
        "eq" -> kotlin.math.abs(r.amount - (v.toDoubleOrNull() ?: -1.0)) < 0.5
        else -> true
    }
}

/** How a repayment came back: a payment in the bank (picked, best match first) or cash. Spending is never changed by it. */
@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable private fun HowRepaidSheet(person: String, amount: Double, youOwe: Boolean, payments: List<Row>, onDismiss: () -> Unit, onDone: (Row?) -> Unit) {
    val who = niceName(person).substringBefore(' ')
    val ranked = remember(payments, amount, person) {
        val p = person.lowercase().filter { it.isLetter() }.take(5)
        payments.sortedWith(compareBy<Row> { if (p.length >= 3 && (it.counterparty ?: "").lowercase().filter { c -> c.isLetter() }.contains(p)) 0 else 1 }
            .thenBy { kotlin.math.abs(it.amount - amount) }.thenByDescending { it.date }).take(6)
    }
    var online by remember { mutableStateOf(ranked.isNotEmpty()) }
    var pick by remember { mutableStateOf(ranked.firstOrNull()) }
    ZSheet(onDismiss) {
        Column(Modifier.padding(horizontal = 16.dp).padding(bottom = 16.dp)) {
            Text(if (youOwe) "How did you pay $who back?" else "How did $who pay you back?", color = ZColor.Ink, fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
            MutedText(money(amount), 13)
            @Composable fun opt(on: Boolean, icon: String, title: String, sub: String, click: () -> Unit) {
                Row(Modifier.padding(top = 10.dp).fillMaxWidth().heightIn(min = 64.dp).clip(zRound(16.dp))
                    .background(if (on) ZColor.Accent.copy(alpha = 0.07f) else ZColor.Card)
                    .border(1.5.dp, if (on) ZColor.Accent else ZColor.Line, zRound(16.dp)).clickable { click() }.padding(horizontal = 10.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(40.dp).clip(zRound(12.dp)).background(ZColor.Tile), contentAlignment = Alignment.Center) { Text(icon, fontSize = 18.sp) }
                    Spacer(Modifier.width(12.dp))
                    Column { Text(title, color = ZColor.Ink, fontSize = 15.sp, fontWeight = FontWeight.SemiBold); MutedText(sub, 12) }
                }
            }
            if (ranked.isNotEmpty()) opt(online, "📲", "Paid online", "Link the payment") { online = true }
            if (online && ranked.isNotEmpty()) {
                MutedText("Pick the payment", 12)
                ranked.forEachIndexed { i, r ->
                    Row(Modifier.fillMaxWidth().heightIn(min = 56.dp).clip(zRound(14.dp))
                        .border(1.5.dp, if (pick?.id == r.id) ZColor.Accent else androidx.compose.ui.graphics.Color.Transparent, zRound(14.dp))
                        .clickable { pick = r }.padding(horizontal = 10.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(rowTitle(r) + if (i == 0) "  · Best match" else "", color = ZColor.Ink, fontSize = 14.5.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            MutedText(prettyDate(r.date) + " · " + AccountBook.displayName(r.account), 12)
                        }
                        Text((if (youOwe) "−" else "+") + money(r.amount), fontFamily = ZStyle.num, color = if (youOwe) ZColor.Ink else ZColor.Income, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                    }
                }
            }
            opt(!online, "💵", "Paid in cash", "Record it with today's date") { online = false }
            MutedText(if (online) "The linked payment shows as a repayment and stops counting as " + (if (youOwe) "spending." else "income.")
                else "Saved as a cash repayment. No bank payment is changed.", 12)
            Spacer(Modifier.height(12.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                QuietButton(stringResource(R.string.cancel), Modifier.weight(1f)) { onDismiss() }
                PrimaryButton("Settle", true, Modifier.weight(1f)) { onDone(if (online) pick else null) }
            }
        }
    }
}
