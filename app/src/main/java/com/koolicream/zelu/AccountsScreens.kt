package com.koolicream.zelu

import androidx.compose.ui.res.stringResource

import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.Savings
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.ColumnScope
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Calendar
import java.util.Locale
import androidx.compose.ui.semantics.heading

/** An account's name on these pages, said as on the others: "Union Loan 0455", "HDFC card 9065". */
private fun accountTitle(a: AccountBook.Acct): String = if (a.type == "loan") niceName(AccountBook.displayName(a.key)) else accountSaid(a.key)

// "Not mine" on something that has payments: show them and ask once more. Removing deletes the account AND those payments from Zelu.
@Composable internal fun RescanRangeDialog(onRun: (String, String) -> Unit, onDismiss: () -> Unit) {
    val context = LocalContext.current
    val today = Dates.today()
    var from by remember { mutableStateOf(Dates.shiftDays(today, -30)) }
    var to by remember { mutableStateOf(today) }
    fun pick(cur: String, set: (String) -> Unit) {
        pickDate(context, cur, set)
    }
    Dialog(onDismissRequest = onDismiss) {
        Column(Modifier.fillMaxWidth().zCard(zRound(20.dp)).padding(20.dp)) {
            Text(stringResource(R.string.rescan_between_dates), color = ZColor.Ink, fontSize = 20.sp, fontWeight = FontWeight.SemiBold)
            Spacer(Modifier.height(4.dp))
            MutedText(stringResource(R.string.reads_only_this_period_nothing), 12)
            Spacer(Modifier.height(12.dp))
            ChipScroll {
                val cur = Dates.todayMonth()
                val last = Dates.shiftMonth(cur, -1)
                Chip(stringResource(R.string.last_7_days), false) { from = Dates.shiftDays(today, -7); to = today }
                Chip(stringResource(R.string.last_30_days), false) { from = Dates.shiftDays(today, -30); to = today }
                Chip(stringResource(R.string.this_month), false) { from = "$cur-01"; to = today }
                Chip(stringResource(R.string.last_month), false) { from = "$last-01"; to = Dates.shiftDays("$cur-01", -1) }
                Chip(stringResource(R.string.last_3_months), false) { from = Dates.shiftDays(today, -90); to = today }
            }
            Spacer(Modifier.height(12.dp))
            Row(Modifier.fillMaxWidth().clip(zRound(12.dp)).border(1.dp, ZColor.Line, zRound(12.dp))
                .clickable { pick(from) { from = it } }.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) { MutedText(stringResource(R.string.start_date), 12); Text(prettyDate(from), color = ZColor.Ink, fontSize = 16.sp, fontWeight = FontWeight.SemiBold) }
                androidx.compose.material3.Icon(Icons.Rounded.CalendarMonth, null, tint = ZColor.Accent, modifier = Modifier.size(22.dp))
            }
            Spacer(Modifier.height(8.dp))
            Row(Modifier.fillMaxWidth().clip(zRound(12.dp)).border(1.dp, ZColor.Line, zRound(12.dp))
                .clickable { pick(to) { to = it } }.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) { MutedText(stringResource(R.string.end_date), 12); Text(prettyDate(to), color = ZColor.Ink, fontSize = 16.sp, fontWeight = FontWeight.SemiBold) }
                androidx.compose.material3.Icon(Icons.Rounded.CalendarMonth, null, tint = ZColor.Accent, modifier = Modifier.size(22.dp))
            }
            Spacer(Modifier.height(14.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End, verticalAlignment = Alignment.CenterVertically) {
                Text(stringResource(R.string.cancel), color = ZColor.Muted, fontWeight = FontWeight.SemiBold, modifier = Modifier.clip(zRound(24.dp)).clickable { onDismiss() }.padding(horizontal = 16.dp, vertical = 14.dp))
                Spacer(Modifier.width(8.dp))
                Box(Modifier.zFill(zRound(24.dp), ZColor.Accent)
                    .clickable { if (from <= to) onRun(from, to) else onRun(to, from) }.padding(horizontal = 22.dp, vertical = 14.dp)) {
                    Text(stringResource(R.string.rescan), color = ZColor.AccentInk, fontWeight = FontWeight.SemiBold)
                }
            }
        }
    }
}

// The income half of the Categories page: built-in ones stay, your own can be added and deleted.
@Composable internal fun ColumnScope.IncomeCategoriesBody() {
    val context = LocalContext.current
    var name by remember { mutableStateOf("") }
    var delCat by remember { mutableStateOf<String?>(null) }
    delCat?.let { c -> ZDialog("Delete $c?", null, stringResource(R.string.delete), { IncomeCats.remove(context, c); delCat = null }, stringResource(R.string.cancel), { delCat = null }, danger = true) }
    MutedText(stringResource(R.string.yours_can_be_deleted_built), 12)
    Spacer(Modifier.height(10.dp))
    Column {
        IncomeCats.all.forEach { c ->
            Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(40.dp).background(Look.colors.chip, RoundedCornerShape(12.dp)), contentAlignment = Alignment.Center) {
                    LineIcon(LineIcons.ofCategory(c).let { if (it == LineIcons.CAT_OTHER) LineIcons.MONEY_IN else it }, Look.colors.ink, size = 20.dp)
                }
                Spacer(Modifier.width(12.dp))
                Text(c, color = ZColor.Ink, fontSize = 15.sp, modifier = Modifier.weight(1f))
                if (c in IncomeCats.custom) Text(stringResource(R.string.delete), color = ZColor.Warn, fontSize = 13.sp, fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.clip(zRound(24.dp)).border(1.5.dp, ZColor.Warn, zRound(24.dp)).clickable { delCat = c }.padding(horizontal = 16.dp, vertical = 12.dp))
            }
        }
    }
    Spacer(Modifier.height(10.dp))
    Row(verticalAlignment = Alignment.CenterVertically) {
        OutlinedTextField(value = name, onValueChange = { name = it }, singleLine = true, modifier = Modifier.weight(1f),
            placeholder = { Text(stringResource(R.string.new_income_category)) })
        Spacer(Modifier.width(8.dp))
        Text(stringResource(R.string.add), color = ZColor.Accent, fontWeight = FontWeight.SemiBold, modifier = Modifier.clickable {
            if (IncomeCats.add(context, name)) name = "" else Toast.makeText(context, context.getString(R.string.type_a_new_name), Toast.LENGTH_SHORT).show()
        }.padding(12.dp))
    }
}

@Composable internal fun DeclineConfirmDialog(key: String, rows: List<Row>, onKeep: () -> Unit, onRemove: () -> Unit) {
    val mine = remember(rows, key) { rowsOfAccount(rows, key).newestFirst() }
    Dialog(onDismissRequest = onKeep) {
        Column(Modifier.fillMaxWidth().zCard(zRound(20.dp)).padding(20.dp).heightIn(max = 620.dp)) {
            Text(stringResource(R.string.remove) + AccountBook.displayName(key) + "?", color = ZColor.Ink, fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
            Spacer(Modifier.height(4.dp))
            val outN = mine.count { it.direction == Dir.DEBIT }; val inN = mine.size - outN
            Text(stringResource(R.string.remove_account_warning, outN, inN), color = ZColor.Warn, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
            Spacer(Modifier.height(10.dp))
            Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState())) {
                mine.take(10).forEach { r ->
                    Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(r.counterparty?.takeIf { it.isNotBlank() } ?: r.category, color = ZColor.Ink, fontSize = 14.sp,
                                maxLines = 1, overflow = TextOverflow.Ellipsis)
                            MutedText(prettyDate(r.date), 11)
                        }
                        Text(money(SplitMarks.wholeOf(r)?.let { it / 100.0 } ?: r.amount), fontFamily = ZStyle.num, color = ZColor.Ink, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                    }
                }
                if (mine.size > 10) MutedText(stringResource(R.string.and_more, mine.size - 10), 12)
            }
            Spacer(Modifier.height(12.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End, verticalAlignment = Alignment.CenterVertically) {
                Text(stringResource(R.string.remove_all), color = ZColor.Warn, fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.clip(zRound(24.dp)).border(1.5.dp, ZColor.Warn, zRound(24.dp)).clickable { onRemove() }.padding(horizontal = 20.dp, vertical = 14.dp))
                Spacer(Modifier.width(8.dp))
                Box(Modifier.clip(zRound(24.dp)).background(ZColor.Accent).clickable { onKeep() }
                    .padding(horizontal = 22.dp, vertical = 14.dp)) { Text(stringResource(R.string.keep_it), color = ZColor.AccentInk, fontWeight = FontWeight.SemiBold) }
            }
        }
    }
}

// One screen for first setup and for Menu: your accounts, what is joined into each, and one sheet to change any of them.
@Composable internal fun AccountsScreen(
    book: List<AccountBook.Acct>, firstRun: Boolean, undoMsg: String?, onUndo: () -> Unit,
    onSave: (AccountBook.Plan, String) -> Unit, onDecline: (String, String) -> Unit, onRestore: (String) -> Unit,
    onDone: () -> Unit, rows: List<Row>, focus: String? = null,
) {
    // Opened from a tile's "Change type": that account's choices are already open.
    var open by remember { mutableStateOf(focus?.let { f -> book.firstOrNull { it.key == f || it.parts.any { p -> p.key == f } }?.key }) }
    var showRemoved by remember { mutableStateOf(false) }
    var declineFor by remember { mutableStateOf<AccountBook.Acct?>(null) }
    val (known, unknown) = remember(book) { AccountBook.ordered(book) }
    val removed = remember(book) { book.filter { it.declined } }
    // The same balance as on Home and the account's page, with whose word it is; a card's figure is what is free of its limit.
    val ctx = LocalContext.current
    val sums by androidx.compose.runtime.produceState<Map<String, Pair<String, String>>>(emptyMap(), book, rows) {
        value = withContext(Dispatchers.Default) { accountSums(book, rows, Storage.loadBalances(ctx), Storage.typedBalanceTimes(ctx), Storage.loadLimits(ctx), Dates.today()) }
    }
    androidx.activity.compose.BackHandler(!firstRun) { if (open != null) open = null else onDone() }
    androidx.activity.compose.BackHandler(open != null) { open = null }
    // In first launch this step looks like the others: the page in Home's colour, the title centred,
    // and one full-width button in the text colour.
    val flPage = Look.colors.page; val flInk = Look.colors.ink
    Box(Modifier.fillMaxSize().then(if (firstRun) Modifier.background(flPage) else Modifier.zPage())) {
        Column(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.navigationBars)
            .windowInsetsPadding(androidx.compose.foundation.layout.WindowInsets.statusBars).padding(start = if (firstRun) 24.dp else 16.dp, end = if (firstRun) 24.dp else 16.dp, top = 4.dp, bottom = 16.dp)) {
            if (firstRun) Text(stringResource(R.string.linked_accounts), color = flInk, fontSize = 28.sp, fontWeight = FontWeight.Medium, fontFamily = ZStyle.text,
                textAlign = androidx.compose.ui.text.style.TextAlign.Center, modifier = Modifier.fillMaxWidth().padding(top = 24.dp))
            else Row(Modifier.fillMaxWidth().heightIn(min = 56.dp), verticalAlignment = Alignment.CenterVertically) {
                RoundButton(LineIcons.LEFT, stringResource(R.string.back), onClick = onDone)
                Text(stringResource(R.string.linked_accounts), color = Look.colors.ink, style = Look.text(21f, FontWeight.SemiBold, Look.fonts.title), modifier = Modifier.padding(start = 12.dp).semantics { heading() })
            }
            Spacer(Modifier.height(10.dp))
            Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
                @Composable fun card(a: AccountBook.Acct, faded: Boolean = false) {
                    // With large letters the sum goes under the name, so neither is squeezed.
                    val large = androidx.compose.ui.platform.LocalConfiguration.current.let { it.screenWidthDp / it.fontScale < 290 }
                    Column(Modifier.fillMaxWidth().padding(top = 10.dp).zCard(zRound(20.dp))
                        .clickable { open = a.key }.padding(14.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            AcctLogo(a.key)
                            Spacer(Modifier.width(12.dp))
                            Column(Modifier.weight(1f)) {
                                Text(accountTitle(a), color = if (faded) ZColor.Muted else ZColor.Ink, fontSize = 15.sp,
                                    fontWeight = FontWeight.SemiBold, maxLines = if (large) 2 else 1, overflow = TextOverflow.Ellipsis)
                                MutedText(acctLine(a.type, a.count), 12)
                                AccountBook.cardLink(book, a)?.let { Text(stringResource(R.string.looks_like_the_card_of, AccountBook.displayName(it.key)), color = ZColor.Accent, fontSize = 12.sp, fontWeight = FontWeight.SemiBold) }
                            }
                            if (!faded && !large) sums[a.key]?.let { (sum, what) -> AccountSum(sum, what, 15) }
                        }
                        if (!faded && large) sums[a.key]?.let { (sum, what) -> Row(Modifier.fillMaxWidth().padding(top = 8.dp), Arrangement.End) { AccountSum(sum, what, 15) } }
                        if (a.parts.isNotEmpty()) {
                            Spacer(Modifier.height(8.dp))
                            Text(stringResource(R.string.n_numbers, a.parts.size + 1), color = ZColor.Muted, fontSize = 12.sp, fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.padding(start = 50.dp))
                        }
                    }
                }
                known.forEach { card(it) }
                if (unknown.isNotEmpty()) {
                    Spacer(Modifier.height(18.dp))
                    Eyebrow(stringResource(R.string.bank_not_known))
                    unknown.forEach { card(it) }
                }
                if (removed.isNotEmpty()) {
                    Spacer(Modifier.height(14.dp))
                    Text((if (showRemoved) "Hide " else "Show ") + plural(removed.size, "account that is not mine", "accounts that are not mine"),
                        color = ZColor.Accent, fontSize = 13.sp, fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.clip(zRound(10.dp)).clickable { showRemoved = !showRemoved }.padding(vertical = 8.dp))
                    if (showRemoved) removed.forEach { card(it, faded = true) }
                }
                Spacer(Modifier.height(8.dp))
            }
            if (firstRun) Spacer(Modifier.height(8.dp))
            if (firstRun) Box(Modifier.fillMaxWidth().height(52.dp).clip(RoundedCornerShape(26.dp)).background(flInk).clickable { onDone() },
                contentAlignment = Alignment.Center) {
                Text(stringResource(R.string.continue_label), color = flPage, fontSize = 16.sp, fontWeight = FontWeight.SemiBold, fontFamily = ZStyle.text)
            }
        }
        undoMsg?.let { m ->
            Row(Modifier.align(Alignment.BottomCenter).windowInsetsPadding(WindowInsets.navigationBars).padding(start = 16.dp, end = 16.dp, bottom = 84.dp).fillMaxWidth()
                .clip(zRound(14.dp)).background(ZColor.Ink).padding(start = 16.dp, end = 6.dp, top = 4.dp, bottom = 4.dp),
                verticalAlignment = Alignment.CenterVertically) {
                Text(m, color = ZColor.Paper, fontSize = 13.sp, modifier = Modifier.weight(1f), maxLines = 2, overflow = TextOverflow.Ellipsis)
                Text(stringResource(R.string.undo), color = ZColor.Accent, fontSize = 13.sp, fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.clip(zRound(10.dp)).clickable { onUndo() }.padding(horizontal = 14.dp, vertical = 12.dp))
            }
        }
        book.firstOrNull { it.key == open }?.let { a ->
            AccountSheet(a, book, sum = sums[a.key], sample = rowsOfAccount(rows, a.key).maxByOrNull { it.date }, onClose = { open = null },
                onSave = { plan, msg -> open = null; onSave(plan, msg) },
                onDecline = { declineFor = a }, onRestore = { open = null; onRestore(a.key) })
        }
    }
    declineFor?.let { a ->
        DeclineConfirmDialog(a.key, rows, onKeep = { declineFor = null }, onRemove = { onDecline(a.key, a.type); declineFor = null; open = null })
    }
}

/** An account's figure and, under it, what the figure is. */
@Composable private fun AccountSum(sum: String, what: String, size: Int) {
    Column(Modifier.padding(start = 10.dp).semantics(mergeDescendants = true) { }, horizontalAlignment = Alignment.End) {
        Text(if (Privacy.hideBalance) Privacy.MASK else sum, color = ZColor.Ink, fontSize = size.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, softWrap = false)
        MutedText(what, 12)
    }
}

/** What Linked accounts says of each account: the sum, and in a word or two what it is ("Bank, 1 Dec", "Limit free"). */
internal fun accountSums(book: List<AccountBook.Acct>, rows: List<Row>, balances: Map<String, Pair<Double, Long>>, typedAt: Set<Long>, limits: Map<String, Pair<Double, Long>>, today: String): Map<String, Pair<String, String>> {
    val out = HashMap<String, Pair<String, String>>()
    for (a in book) {
        if (a.type == "card") { val free = limits[a.key]?.first; (free ?: limits[a.key + "#total"]?.first)?.let { out[a.key] = money(it) to (if (free != null) "Limit free" else "Limit") }; continue }
        val bal = balances[a.key] ?: continue; val typed = bal.second in typedAt
        val now = bankNow(a.key, bal, typed, rows, today) ?: continue
        out[a.key] = money(now.rupees) to when { now.about -> "about now"; typed -> "You, " + dayMonth(Dates.fmtMs(now.wordMs)); else -> "Bank, " + dayMonth(Dates.fmtMs(now.wordMs)) }
    }
    return out
}

// Everything you can do to one account: its type, and which other accounts are really the same one.
@Composable internal fun AccountSheet(
    a: AccountBook.Acct, book: List<AccountBook.Acct>, sum: Pair<String, String>? = null, sample: Row? = null, onClose: () -> Unit,
    onSave: (AccountBook.Plan, String) -> Unit, onDecline: () -> Unit, onRestore: () -> Unit,
) {
    val context = LocalContext.current
    class Opt(val key: String, val type: String, val stat: AccountBook.Stat, val auto: Boolean, val numberMatch: Boolean)
    val options = remember(a, book) {
        val parts = a.parts.map { Opt(it.key, AccountBook.guessType(it.key).let { g -> if (g == "savings") it.stat.looks ?: g else g }, it.stat, it.auto, AccountBook.numberMatch(a.key, it.key)) }
        val partKeys = parts.map { it.key }.toSet()
        parts + AccountBook.similar(book, a).filter { it.key !in partKeys }.map { Opt(it.key, it.type, it.own, false, AccountBook.numberMatch(a.key, it.key)) }
    }
    val suggested = remember(a, book) { AccountBook.cardLink(book, a) }
    val ticked = remember(a) { mutableStateMapOf<String, Boolean>().also { m -> a.parts.forEach { m[it.key] = true }; suggested?.let { m[it.key] = true } } }
    var type by remember(a) { mutableStateOf(a.type) }
    val info = LocalAccountInfo.current
    var net by remember(a) { mutableStateOf(info.networks[a.key]) }
    val netScope = androidx.compose.runtime.rememberCoroutineScope()
    var showMsg by remember(a) { mutableStateOf(false) }
    androidx.compose.runtime.key(a.key) {
        Box(Modifier.fillMaxSize().background(Color(0x99000000)).clickable(indication = null, interactionSource = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }) { onClose() },
            contentAlignment = Alignment.BottomCenter) {
            Column(Modifier.fillMaxWidth().heightIn(max = 640.dp).clip(RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp)).background(ZColor.Paper)
                .clickable(indication = null, interactionSource = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }) {}
                .windowInsetsPadding(WindowInsets.navigationBars).padding(horizontal = 18.dp, vertical = 16.dp)) {
                Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState())) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        AcctLogo(a.key, 42)
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Text(accountTitle(a), color = ZColor.Ink, fontSize = 18.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            MutedText(plural(a.count, if (a.type == "loan") "EMI" else "payment", if (a.type == "loan") "EMIs" else "payments"), 12)
                        }
                        if (sum != null && !a.declined) AccountSum(sum.first, sum.second, 16)
                    }
                    // People know an account by what its bank writes, not its number: the newest message is one tap away.
                    if (a.own.lastRaw.isNotBlank()) {
                        Spacer(Modifier.height(12.dp))
                        Row(Modifier.fillMaxWidth().zCard(zRound(20.dp)).clickable { showMsg = !showMsg }
                            .padding(horizontal = 12.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                            Text(stringResource(R.string.message_label), color = ZColor.InkSoft, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                            ZGlyph(if (showMsg) "▴" else "›", color = ZColor.Muted, fontSize = 16.sp, modifier = Unspoken)
                        }
                        if (showMsg) Text(a.own.lastRaw, color = ZColor.InkSoft, fontSize = 12.sp, modifier = Modifier.padding(top = 6.dp, start = 4.dp, end = 4.dp))
                    }
                    if (a.declined) {
                        Spacer(Modifier.height(14.dp))
                        MutedText(stringResource(R.string.not_your_account_so_not), 13)
                    } else {
                        if (a.type != "loan" && a.type != "debit") {
                            Spacer(Modifier.height(12.dp))
                            ChipScroll {
                                listOf("savings" to "Savings account", "card" to "Credit card", "loan" to "Loan", "fd" to "Fixed deposit", "rd" to "Recurring deposit", "other" to "Wallet or other").forEach { (ty, lab) ->
                                    PickChip(lab, type == ty) { type = ty }
                                }
                            }
                        }
                        if (a.type == "card" && type == "card") {
                            Spacer(Modifier.height(10.dp))
                            ChipScroll {
                                CardNet.names.forEach { n ->
                                    PickChip(n, net == n, lead = {
                                        CardNet.logo(n)?.let { androidx.compose.foundation.Image(painter = androidx.compose.ui.res.painterResource(it), contentDescription = null, modifier = Modifier.size(18.dp)) }
                                    }) {
                                        net = if (net == n) null else n
                                        val pick = net
                                        netScope.launch {
                                            withContext(Dispatchers.IO) { Storage.setCardNetwork(context, a.key, pick) }
                                            info.networksChanged()
                                        }
                                    }
                                }
                            }
                        }
                        if (options.isNotEmpty()) {
                            Spacer(Modifier.height(14.dp))
                            Eyebrow(stringResource(if (a.parts.isNotEmpty()) R.string.joined_label else R.string.could_be_same))
                        }
                        options.forEach { o ->
                            val on = ticked[o.key] == true
                            Row(Modifier.fillMaxWidth().checkRow(on) { ticked[o.key] = !on }.padding(vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                                AcctLogo(o.key, 36)
                                Spacer(Modifier.width(12.dp))
                                Column(Modifier.weight(1f)) {
                                    Text(AccountBook.displayName(o.key), color = ZColor.Ink, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    val extra = acctTypeLabel(o.type) + " · " + plural(o.stat.count, "payment", "payments")
                                    Text(extra, color = if (o.auto || o.numberMatch) ZColor.Income else ZColor.Muted, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
                                Box(Modifier.size(24.dp).clip(zRound(7.dp)).background(if (on) ZColor.Accent else Color.Transparent)
                                    .border(2.dp, if (on) ZColor.Accent else ZColor.Line, zRound(7.dp)), contentAlignment = Alignment.Center) {
                                    if (on) ZGlyph("✓", color = ZColor.AccentInk, fontWeight = FontWeight.SemiBold, fontSize = 14.sp, modifier = Unspoken)
                                }
                            }
                        }
                    }
                }
                Spacer(Modifier.height(12.dp))
                if (a.declined) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        SheetButton("Close", false, Modifier.weight(1f), onClose)
                        SheetButton("This is my account", true, Modifier.weight(1.4f), onRestore)
                    }
                } else {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        SheetButton("Cancel", false, Modifier.weight(1f), onClose)
                        SheetButton("Save", true, Modifier.weight(1f)) {
                            val set = ticked.filter { it.value }.keys
                            val plan = AccountBook.plan(book, Storage.accountRegistry(context), a.key, set, type)
                            val names = set.filter { it !in a.parts.map { p -> p.key } }
                            val msg = when {
                                names.isNotEmpty() -> "Joined " + names.joinToString(", ") { AccountBook.displayName(it) } + " into " + AccountBook.displayName(plan.main)
                                a.parts.any { it.key !in set } -> "Separated " + a.parts.filter { it.key !in set }.joinToString(", ") { AccountBook.displayName(it.key) }
                                else -> "Saved"
                            }
                            onSave(plan, msg)
                        }
                    }
                    Text(stringResource(R.string.not_my_account), color = ZColor.Warn, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth().clip(zRound(10.dp)).clickable { onDecline() }.padding(top = 14.dp, bottom = 4.dp))
                    // Report this account (missing, joined wrongly, wrong type): an email filled in for you.
                    Text(stringResource(R.string.report_account), color = ZColor.Muted, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth().clip(zRound(10.dp)).clickable {
                            val v = BuildConfig.VERSION_NAME
                            val mail = android.content.Intent(android.content.Intent.ACTION_SENDTO, android.net.Uri.parse("mailto:"))
                                .putExtra(android.content.Intent.EXTRA_EMAIL, arrayOf(Storage.reportEmail(context)))
                                .putExtra(android.content.Intent.EXTRA_SUBJECT, ReportMail.accountSubject(a.key, a.type, v))
                                .putExtra(android.content.Intent.EXTRA_TEXT, ReportMail.accountBody(a.key, a.type, a.count, v, BuildConfig.VERSION_CODE.toLong(), android.os.Build.VERSION.SDK_INT, sample))
                            runCatching { context.startActivity(mail) }
                        }.padding(top = 10.dp, bottom = 4.dp))
                }
            }
        }
    }
}
