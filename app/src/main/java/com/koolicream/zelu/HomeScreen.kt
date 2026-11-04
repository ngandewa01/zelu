package com.koolicream.zelu

import androidx.compose.ui.res.stringResource

import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Category
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material.icons.rounded.Add
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.ui.zIndex
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsTopHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

// Home: the first page, with the month at a glance, accounts and cards, and what needs a look.

@Composable
internal fun HomeScreen(s: AppState, v: Filtered, accountBook: List<AccountBook.Acct>?) {
    with(s) { with(v) {
        // Pickers open a window on the screen, so they take the screen's context, not the AppState's.
        val screen = androidx.compose.ui.platform.LocalContext.current
        val pageScroll = rememberScrollState()
        val pageAlpha = remember { Animatable(1f) }
        // After the first read, Home is not simply there: it rises into view.
        val intro = remember { Animatable(if (homeIntro) 0f else 1f) }
        LaunchedEffect(Unit) { if (homeIntro) { intro.animateTo(1f, tween(900)); homeIntro = false } }
        // The payments marked on Home's Recent strip: nothing sorted them, a refund may belong to a purchase, or a message came twice.
        val attention = remember(rows, refundSuggestions, dupOk) { Analytics.attention(rows, refundSuggestions, Analytics.possibleDuplicates(rows, dupOk)) }
        LaunchedEffect(view) {                              // each tab opens at its top and fades in
            pageScroll.scrollTo(0)
            pageAlpha.snapTo(0.35f); pageAlpha.animateTo(1f, tween(180))
        }
        Box(Modifier.fillMaxSize().background(ZColor.Paper)) {
            // Page colour behind the status bar, drawn on top, so scrolled content never runs under the clock.
            Box(Modifier.fillMaxWidth().windowInsetsTopHeight(WindowInsets.statusBars).background(ZColor.Paper)
                .align(Alignment.TopCenter).zIndex(1f))
            Column(
                Modifier.fillMaxSize().verticalScroll(pageScroll)
                    .windowInsetsPadding(WindowInsets.navigationBars)
                    .padding(start = 18.dp, end = 18.dp, top = 46.dp, bottom = 110.dp),
            ) {
                val advActiveTop = type != "all" || cat != "All" || query.isNotBlank() || account != "All" || excludeEmi
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically) {
                    BrandBar()
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        // Filters live on the lists themselves (All transactions), so Home always shows everything.
                        TopIcon(stringResource(R.string.menu), onClick = { menuOpen = true }, dot = missedCount > missedSeen, dotLabel = "new messages to check") { MenuIcon() }
                    }
                }
                Spacer(Modifier.height(14.dp))

                // A new account showed up in your messages after you set things up.
                val pendingAccts = remember(accountBook, registry, acctConfirmed) {
                    if (!acctConfirmed) emptyList()
                    else accountBook.orEmpty().filter { !it.declined && it.key !in registry && it.count > 0 && (it.count >= 2 || it.balance != null || it.limit != null || it.type == "loan") }
                }
                pendingAccts.firstOrNull()?.let { c ->
                    Row(Modifier.fillMaxWidth().padding(bottom = 12.dp).clip(RoundedCornerShape(16.dp)).background(ZColor.Card).border(1.dp, ZColor.Accent, RoundedCornerShape(16.dp))
                        .clickable { stage = Stage.ACCOUNTS }.padding(start = 14.dp, end = 10.dp, top = 10.dp, bottom = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(if (pendingAccts.size == 1) "New account found" else "${pendingAccts.size} new accounts found", color = ZColor.Ink, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                            Text(AccountBook.displayName(c.key) + " · " + plural(c.count, "payment", "payments"), color = ZColor.InkSoft, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                        Text(stringResource(R.string.review), color = ZColor.Accent, fontSize = 14.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(horizontal = 10.dp))
                    }
                }
                if (!smsOk) {
                    Row(Modifier.fillMaxWidth().padding(bottom = 12.dp).clip(RoundedCornerShape(16.dp)).background(ZColor.Card).border(1.dp, ZColor.Warn, RoundedCornerShape(16.dp))
                        .clickable {
                            try {
                                context.startScreen(android.content.Intent(android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                                    android.net.Uri.fromParts("package", context.packageName, null)).addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK))
                            } catch (e: Exception) { CrashLog.warn("MainActivity.HomeScreen", e) }
                        }.padding(start = 14.dp, end = 10.dp, top = 10.dp, bottom = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(stringResource(R.string.zelu_can_t_read_your), color = ZColor.Ink, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                            Text(stringResource(R.string.android_may_have_switched_off),
                                color = ZColor.InkSoft, fontSize = 12.sp)
                        }
                        Text(stringResource(R.string.fix), color = ZColor.Accent, fontSize = 14.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(horizontal = 10.dp))
                    }
                }
                // filter bar: arrows + summary pill + collapsible dropdowns
                val rangeLabel = when (period) {
                    "week" -> "Last 7 days"; "month" -> Dates.monthLabel(month)
                    "3m" -> "Last 3 months"; "6m" -> "Last 6 months"
                    "year" -> Dates.today().take(4); "all" -> "All time"
                    "custom" -> "$customFrom → $customTo"; else -> ""
                }
                val advActive = type != "all" || cat != "All" || query.isNotBlank()
                val summary = rangeLabel
                // Dues always shows the next 30 days, so the month picker would only confuse there.
                if (view != Tab.DUES) Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically) {
                    if (period == "month") NavButton("‹", "Previous month") { month = Dates.shiftMonth(month, -1); daySel = 0 }
                    Row(
                        Modifier.weight(1f).clip(RoundedCornerShape(22.dp))
                            .clickable { rangeOpen = true }
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                        horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically,
                    ) {
                        androidx.compose.material3.Icon(Icons.Rounded.CalendarMonth, null,
                            tint = Color(if (ZTheme.dark) 0xFF3DD171 else 0xFF22B455), modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(summary, color = ZColor.Ink, fontSize = 14.sp, fontWeight = FontWeight.SemiBold,
                            maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Spacer(Modifier.width(8.dp))
                        Text("▾", color = ZColor.Muted, fontSize = 12.sp)
                    }
                    if (period == "month") NavButton("›", "Next month") { month = Dates.shiftMonth(month, 1); daySel = 0 }
                }
                if (rangeOpen) Dialog(onDismissRequest = { rangeOpen = false }) {
                    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(ZColor.Card).padding(vertical = 10.dp)) {
                        Text(stringResource(R.string.date_range), color = ZColor.Ink, fontSize = 18.sp, fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(horizontal = 20.dp, vertical = 10.dp))
                        RANGE_OPTS.forEach { (k, label) ->
                            Row(
                                Modifier.fillMaxWidth().choice(k == period) { period = k; daySel = 0; if (k != "custom") rangeOpen = false }
                                    .padding(horizontal = 20.dp, vertical = 12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(label, color = ZColor.Ink, fontSize = 15.sp,
                                    fontWeight = if (k == period) FontWeight.Bold else FontWeight.Normal, modifier = Modifier.weight(1f))
                                if (k == period) Text("✓", color = ZColor.Accent, fontWeight = FontWeight.Bold, modifier = Unspoken)
                            }
                        }
                        if (period == "custom") {
                            Row(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                DateChip(customFrom) { pickDate(screen, customFrom) { customFrom = it } }
                                DateChip(customTo) { pickDate(screen, customTo) { customTo = it } }
                            }
                            Box(
                                Modifier.align(Alignment.End).padding(end = 20.dp, top = 4.dp).clip(RoundedCornerShape(20.dp)).background(ZColor.Ink)
                                    .clickable { rangeOpen = false }.padding(horizontal = 22.dp, vertical = 10.dp),
                            ) { Text(stringResource(R.string.done), color = ZColor.Paper, fontWeight = FontWeight.SemiBold) }
                        }
                    }
                }
                if (controlsOpen) Dialog(onDismissRequest = { controlsOpen = false }) {
                    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(ZColor.Card).padding(18.dp)
                        .heightIn(max = 640.dp).verticalScroll(rememberScrollState())) {
                        Text(stringResource(R.string.filters), color = ZColor.Ink, fontSize = 18.sp, fontWeight = FontWeight.Bold)
                        Spacer(Modifier.height(8.dp))
                        OutlinedTextField(
                            value = query, onValueChange = { query = it }, singleLine = true,
                            placeholder = { Text(stringResource(R.string.search_payee_or_amount)) },
                            modifier = Modifier.fillMaxWidth(),
                        )
                        Spacer(Modifier.height(12.dp))
                        MutedText(stringResource(R.string.account), 12)
                        Spacer(Modifier.height(6.dp))
                        AccountChips(bankAccounts, account) { account = it; daySel = 0 }
                        Spacer(Modifier.height(12.dp))
                        MutedText(stringResource(R.string.show), 12)
                        Spacer(Modifier.height(6.dp))
                        ChipScroll {
                            listOf("all" to "All", "expense" to "Spent", "income" to "Received", "ignore" to "Ignored").forEach { (k, l) ->
                                val ic = when (k) {
                                    "expense" -> Icons.Rounded.ArrowUpward to ZColor.Accent
                                    "income" -> Icons.Rounded.ArrowDownward to ZColor.Income
                                    "ignore" -> Icons.Rounded.VisibilityOff to ZColor.Muted
                                    else -> null
                                }
                                // "All" is drawn like the Category row's "All" (icon on a solid tile): an ink icon on an
                                // ink wash vanished on the chosen (ink) chip.
                                PickChip(l, type == k, { if (ic == null) CatDot("All", 20.dp) else IconDot(ic.first, ic.second, 20.dp) }) { type = k; daySel = 0 }
                            }
                        }
                        Spacer(Modifier.height(12.dp))
                        MutedText(stringResource(R.string.category), 12)
                        Spacer(Modifier.height(6.dp))
                        ChipScroll {
                            CAT_OPTS.forEach { (k, l) ->
                                PickChip(if (k == "All") "All" else l, cat == k, { CatDot(k, 20.dp) }) { cat = k; daySel = 0 }
                            }
                        }
                        Spacer(Modifier.height(16.dp))
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End, verticalAlignment = Alignment.CenterVertically) {
                            Text(stringResource(R.string.clear_all), color = ZColor.Muted, fontSize = 14.sp, fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.clip(RoundedCornerShape(12.dp)).clickable {
                                    query = ""; account = "All"; type = "all"; cat = "All"; daySel = 0
                                }.padding(horizontal = 14.dp, vertical = 10.dp))
                            Spacer(Modifier.width(8.dp))
                            Box(
                                Modifier.clip(RoundedCornerShape(20.dp)).background(ZColor.Ink)
                                    .clickable { controlsOpen = false }.padding(horizontal = 22.dp, vertical = 10.dp),
                            ) { Text(stringResource(R.string.done), color = ZColor.Paper, fontWeight = FontWeight.SemiBold) }
                        }
                    }
                }

                if (loading) {
                    Spacer(Modifier.height(10.dp)); MutedText(stringResource(R.string.checking_for_new_payments))
                }

                Spacer(Modifier.height(8.dp))
                if (notifBlocked) Row(
                    Modifier.fillMaxWidth().padding(bottom = 12.dp).clip(RoundedCornerShape(16.dp)).background(ZColor.OrangeSoft)
                        .clickable { fixNotif() }.padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    androidx.compose.material3.Icon(Icons.Rounded.Warning, null, tint = ZColor.Accent, modifier = Modifier.size(20.dp))
                    Spacer(Modifier.width(10.dp))
                    Column(Modifier.weight(1f)) {
                        Text(stringResource(R.string.alerts_are_off), color = ZColor.Ink, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                        Text(stringResource(R.string.allow_notifications_to_get_instant), color = ZColor.InkSoft, fontSize = 12.sp)
                    }
                    Spacer(Modifier.width(8.dp))
                    Text(stringResource(R.string.turn_on), color = ZColor.Accent, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                }
                // Only the new page is drawn, fading in. A Column (not a Box) so the page's parts stack top to bottom.
                Column(Modifier.fillMaxWidth().graphicsLayer { alpha = pageAlpha.value * intro.value; translationY = (1f - intro.value) * 48.dp.toPx() }) {
                val pageView = view
                when (pageView) {
                    Tab.LEDGER -> LedgerView(rows, shown, f, accounts, month, account, daySel,
                        { daySel = if (daySel == it) 0 else it },
                        { detailRow = it }, { title, r -> drill = title to r }, excludeEmi,
                        repaid, { lendPerson = it }, { borrowPerson = it }, fixed, { budgetsOpen = true }, balances, limits, reminders, { open(Page.Card(it)) }, { excludeEmi = !excludeEmi }, { budgetDlg = true }, { view = Tab.DUES }, reminderState, attention, budgets = budgets,
                        onChangeType = { a -> acctFocus = a; stage = Stage.ACCOUNTS },
                        onDeclineAccount = { a -> declineAcct(a, AccountBook.guessType(a)) },
                        onSetBudget = { amt, noEmi ->
                            scope.launch { withContext(Dispatchers.IO) { Storage.saveMonthlyBudget(context, amt) }; monthlyBudget = amt }
                            if (noEmi) excludeEmi = true
                        },
                        onOpenSpend = { view = Tab.SPEND }, monthlyBudget = monthlyBudget, onAdd = { addNew = true },
                        onOpenPeople = { duesTab = 2; view = Tab.DUES })
                    Tab.SPEND -> {
                        // Last month, compared fairly: only up to today's date while this month is running, and without EMI
                        // when this month's view leaves it out. (Comparing part of this month with all of last month showed
                        // "▼10%" right above a same-days "▲112%".)
                        val prevByCat = if (period == "month") {
                            val cutDay = if (month == Dates.todayMonth()) Dates.dayOfMonth() else 99
                            Analytics.categoryTotals(rows.filter { (it.date.drop(8).toIntOrNull() ?: 99) <= cutDay }, Dates.shiftMonth(month, -1), account)
                                .let { m -> if (excludeEmi && cat != "EMI") m - "EMI" else m }
                        } else emptyMap()
                        val isMonth = f.period == "month"
                        // Patterns are about everyday spending: EMI and rent land on one fixed day and would make that
                        // weekday look the heaviest, so they are left out (unless that is the filter).
                        val fixedCats = setOf("EMI", "Rent")
                        val flexShown = if (cat in fixedCats) shown else shown.filter { it.category !in fixedCats }
                        // Every month's spending under the same filters, for the twelve-month strip.
                        val spendRows = remember(rows, account, excludeEmi, cat) {
                            rows.filter { it.kind == Kind.EXPENSE && (account == "All" || it.account == account) &&
                                !(excludeEmi && it.category == "EMI") && (cat == "All" || it.category == cat) }
                        }
                        val total = shown.filter { it.kind == Kind.EXPENSE }.rupees()
                        // One page: the month and its strip, the categories, three patterns, and the days.
                        BucketsView(shown, prevByCat, budgets, { budgetsOpen = true },
                            monthlyBudget = monthlyBudget, onEditMonthly = { budgetDlg = true }, onSetBudget = { budgetFor = it }, onOpenCategory = { open(Page.Category(it)) },
                            showSummary = false, showCategories = true,
                            slot = {
                                if (isMonth) MonthCard(spendRows, month, total, if (cat == "All") monthlyBudget else budgets[cat] ?: 0.0) { month = it; daySel = 0 }
                            },
                            prevLabel = Dates.monthLong(Dates.shiftMonth(month, -1)).let { prev ->
                                if (month == Dates.todayMonth()) "the same days of $prev" else prev },
                        ) { title, rs -> drill = title to rs }
                        EventsBlock(rows, shown) { open(Page.Event(it)) }
                        val wFrom: String; val wTo: String
                        if (isMonth) {
                            wFrom = "$month-01"
                            wTo = if (month == Dates.todayMonth()) Dates.today() else "$month-%02d".format(Dates.daysInMonth(month))
                        } else {
                            val ds = shown.filter { it.kind == Kind.EXPENSE }.map { it.date }
                            wFrom = ds.minOrNull() ?: Dates.today(); wTo = (ds.maxOrNull() ?: Dates.today()).coerceAtMost(Dates.today())
                        }
                        PatternsBlock(spendPatterns(flexShown, wFrom, wTo)) { detailRow = it }
                        if (isMonth) DailyCalendarBlock(rows, shown, f, month, account, daySel,
                            { daySel = if (daySel == it) 0 else it }, { detailRow = it }, excludeEmi = excludeEmi && cat != "EMI")
                    }
                    Tab.BUCKETS -> {
                        val prevByCat = if (period == "month")
                            Analytics.categoryTotals(rows, Dates.shiftMonth(month, -1), account) else emptyMap()
                        BucketsView(shown, prevByCat, budgets, { budgetsOpen = true },
                            monthlyBudget = monthlyBudget, onEditMonthly = { budgetDlg = true }, onSetBudget = { budgetFor = it }, onOpenCategory = { open(Page.Category(it)) }) { title, rows -> drill = title to rows }
                    }
                    Tab.PAYEES -> PayeesView(shown, { title, rows -> drill = title to rows },
                        remember(rows, fixed) { Analytics.fixedSet(rows, Dates.todayMonth(), fixed) }, rows,
                        onOpenPayee = { open(Page.Payee(it)) })
                    Tab.INVEST -> InvestView(rows) { title, r -> drill = title to r }
                    Tab.DUES -> RemindersView(reminders, rows, reminderState, s::markReminder,
                        onMandatesChanged = { scope.launch { reminders = withContext(Dispatchers.IO) { Storage.loadReminders(context) } } },
                        onAdd = { n, a, d, r -> scope.launch {
                            withContext(Dispatchers.IO) { Storage.addManualReminder(context, n, a, d, r) }
                            reminders = withContext(Dispatchers.IO) { Storage.loadReminders(context) } } },
                        onRemove = { id -> scope.launch {
                            withContext(Dispatchers.IO) { Storage.removeManualReminder(context, id) }
                            reminders = withContext(Dispatchers.IO) { Storage.loadReminders(context) } } },
                        adding = addingBill, setAdding = { addingBill = it },
                        tab = duesTab, onTab = { duesTab = it },
                        people = { PeopleTab(rows, repaid, groups, groupOf, { lendPerson = it }, { borrowPerson = it }) { t, r -> drill = t to r } },
                        fixedCard = {
                            FixedPlanCard(fixedPlan, rows, fixedPaid) { open(Page.Fixed) }
                            // Payments that look fixed: asked about one at a time, never added without a yes.
                            FixedSuggestCard(rows, fixedPlan, notFixed, fixedPayees(rows), onSave = { saveFixedItem(it) }, onNotFixed = { markNotFixed(it) })
                        })
                }
                }
            }
            // Dues: add a bill from a round + button that stays put while the list scrolls.
            if (view == Tab.DUES) Box(
                Modifier.align(Alignment.BottomEnd).windowInsetsPadding(WindowInsets.navigationBars).padding(end = 18.dp, bottom = 84.dp)
                    .size(56.dp).clip(CircleShape).background(ZColor.Accent).clickable { addingBill = true }.buttonLabel("Add bill"),
                contentAlignment = Alignment.Center,
            ) { androidx.compose.material3.Icon(Icons.Rounded.Add, null, tint = ZColor.AccentInk, modifier = Modifier.size(28.dp)) }
            BottomNav(view, Modifier.align(Alignment.BottomCenter)) { view = it; daySel = 0 }
            undo?.let { u ->
                LaunchedEffect(u) { delay(6000); if (undo === u) undo = null }
                Row(Modifier.align(Alignment.BottomCenter).padding(start = 16.dp, end = 16.dp, bottom = 88.dp).fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp)).background(ZColor.Ink).padding(start = 16.dp, end = 6.dp, top = 4.dp, bottom = 4.dp),
                    verticalAlignment = Alignment.CenterVertically) {
                    Text(u.first, color = ZColor.Paper, fontSize = 13.sp, modifier = Modifier.weight(1f), maxLines = 2, overflow = TextOverflow.Ellipsis)
                    Text(stringResource(R.string.undo), color = ZColor.Accent, fontSize = 13.sp, fontWeight = FontWeight.Bold,
                        modifier = Modifier.clip(RoundedCornerShape(10.dp)).clickable { undoLast() }.padding(horizontal = 14.dp, vertical = 12.dp))
                }
            }
            // A page opened over Home; Back closes it.
            androidx.activity.compose.BackHandler(page != null) { back() }
            // Picking several payments: Back ends picking first; the bar moves them all to one category.
            androidx.activity.compose.BackHandler(Picking.active) { Picking.clear() }
            // Kept in Picking too, so a full-page list opened over this screen (its own window) shows the same bar.
            val bar: @Composable () -> Unit = {
                PickBar(onMove = { list, k, c, rem -> moveMany(list, k, c, rem) }, onNewCat = { cb -> newCatCallback = cb },
                    onNote = { list, n -> setNotes(list.map { it.id.substringBefore('#') }.distinct(), n) },
                    onRename = { list, n -> retitleAll(list.map { it.id }, n) },
                    onEvent = { list, n -> setEvent(list.map { it.id.substringBefore('#') }.distinct(), n) })
            }
            Picking.bar = bar
            bar()
            // Every date picker in the app, in the theme's colours.
            DatePickHost()
            TimePickHost()
            similarAsk?.let { a -> SimilarDialog(a, onApply = { picked, future -> applySimilar(a, picked, future) }, onDismiss = { similarAsk = null }) }
            when (val p = page) {
                is Page.Card -> {
                    val a = p.account
                    CardDetailScreen(
                        account = a, allRows = rows, limit = limits[a]?.let { it.first - Analytics.cardUsedSince(rows, a, it) }, reminders = reminders,
                        reminderState = reminderState, pref = cardPrefs[a],
                        onSavePref = { d, b -> setCardPref(a, d, b) },
                        onMarkPaid = { id -> markReminder(id, true) },
                        onRowClick = { detailRow = it }, onBack = { back() },
                    )
                }
                is Page.Income -> {
                    val name = p.name
                    val history = remember(rows, name) { rows.filter { (it.kind == Kind.INCOME || it.id in Analytics.notCounted) && it.direction == Dir.CREDIT && it.counterparty == name } }
                    if (history.isEmpty()) LaunchedEffect(name) { back() }
                    else PayeePage(
                        name = name, history = history, others = emptyList(),
                        onBack = { back() }, onRowClick = { detailRow = it },
                        onRecategorize = { payee, id, kind, cat -> decide(id, kind, cat, payee, true) },
                        onNewCat = { cb -> newCatCallback = cb },
                        onRename = { to -> back(); renamePayee(name, to) },
                        income = true,
                    )
                }
                is Page.Payee -> {
                    val name = p.name
                    fun nameOf(r: Row) = r.counterparty?.takeIf { it.isNotBlank() } ?: r.category
                    val history = remember(rows, name) { rows.filter { (it.kind == Kind.EXPENSE || it.id in Analytics.notCounted) && nameOf(it) == name } }
                    // A payee renamed or merged away, or all of whose payments moved elsewhere, has nothing left to show here.
                    if (history.isEmpty()) LaunchedEffect(name) { back() }
                    else PayeePage(
                        name = name, history = history,
                        others = remember(rows, name) { Analytics.byPayee(rows.filter { it.kind == Kind.EXPENSE }).map { it.name }
                            .filter { !it.equals(name, ignoreCase = true) }.take(12) },
                        onBack = { back() }, onRowClick = { detailRow = it },
                        onRecategorize = { payee, id, kind, cat -> decide(id, kind, cat, payee, true) },
                        onNewCat = { cb -> newCatCallback = cb },
                        onRename = { to -> back(); renamePayee(name, to) },
                    )
                }
                is Page.Category -> {
                    val c = p.name
                    CategoryPage(
                        category = c, history = remember(rows, c) { rows.filter { (it.kind == Kind.EXPENSE || it.id in Analytics.notCounted) && it.category == c } },
                        budget = budgets[c] ?: 0.0, onSetBudget = { budgetFor = c },
                        onBack = { back() }, onRowClick = { detailRow = it },
                        onDelete = { to -> back(); deleteCategory(c, to) }, allOpen = period != "month",
                    )
                }
                Page.Fixed -> FixedPlanPage(fixedPlan, rows, marked = fixedPaid, onToggle = { toggleFixedPaid(it, Dates.todayMonth()) },
                    payees = remember(rows) { fixedPayees(rows) },
                    onSave = { saveFixedItem(it) }, onDelete = { deleteFixedItem(it) }, onBack = { back() })
                is Page.Event -> {
                    val e = p.name
                    val history = remember(rows, Events.byId, e) { rows.filter { Events.of(it) == e } }
                    // An event with nothing left in it closes.
                    if (history.isEmpty()) LaunchedEffect(e) { back() }
                    else EventPage(e, history, Events.budgets[e] ?: 0.0, onSetBudget = { setEventBudget(e, it) },
                        onBack = { back() }, onRowClick = { detailRow = it },
                        onRename = { to -> back(); renameEvent(e, to) },
                        onDelete = { back(); deleteEvent(e) })
                }
                null -> {}
            }
        }
    } }
}
