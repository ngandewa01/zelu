package com.koolicream.zelu

import androidx.compose.ui.res.stringResource
import androidx.compose.material.icons.rounded.VpnKey
import androidx.compose.material.icons.rounded.ViewWeek
import androidx.compose.material.icons.rounded.Today
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material.icons.rounded.SupportAgent
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.Sms
import androidx.compose.material.icons.automirrored.rounded.ShowChart
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.Science
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Replay
import androidx.compose.material.icons.rounded.PrivacyTip
import androidx.compose.material.icons.rounded.NotificationsOff
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.MarkEmailUnread
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Fingerprint
import androidx.compose.material.icons.rounded.DeleteForever
import androidx.compose.material.icons.rounded.CloudDownload
import androidx.compose.material.icons.rounded.BugReport
import androidx.compose.material.icons.rounded.Backup
import androidx.compose.material.icons.rounded.Assessment
import androidx.compose.material.icons.rounded.Alarm
import androidx.compose.material.icons.rounded.AddBusiness
import androidx.compose.material.icons.rounded.AccessTime
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.material.icons.rounded.ChevronLeft
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AccountBalance
import androidx.compose.material.icons.rounded.AccountBalanceWallet
import androidx.compose.material.icons.rounded.BatteryChargingFull
import androidx.compose.material.icons.rounded.Category
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.CloudUpload
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.Email
import androidx.compose.material.icons.rounded.FileDownload
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Lightbulb
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.Receipt
import androidx.compose.material.icons.rounded.Restore
import androidx.compose.material.icons.rounded.Savings
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

// The menu page: search, suggestions and every setting, grouped by topic.

@Composable
internal fun MenuPage(s: AppState, v: Filtered) {
    with(s) {
        // Pickers open a window on the screen, so they take the screen's context, not the AppState's.
        val screen = androidx.compose.ui.platform.LocalContext.current
        var find by remember { mutableStateOf("") }
        var tick by remember { mutableStateOf(0) }                 // a setting changed here: read them all again
        var opened by remember { mutableStateOf(setOf<String>()) }  // sections showing their "More options"
        var startPick by remember { mutableStateOf(false) }
        var undo by remember { mutableStateOf<Pair<String, Boolean>?>(null) }
        var leadPick by remember { mutableStateOf(false) }  // switch just changed, and whether it is now on
        fun shut() { menuOpen = false; menuSection = null }
        fun openMissed() {
            shut(); unreadOpen = true; unreadList = null
            scope.launch { val l = withContext(Dispatchers.IO) { Ingest.unreadable(context) }; unreadList = l; noteMissed(l.size) }
        }

        // Keyed on tick: a setting changed on this page redraws it with the saved values read below.
        val ui = remember(tick) { context.getSharedPreferences("zelu_ui", android.content.Context.MODE_PRIVATE) }
        val startNow = ui.getString("start", "ledger") ?: "ledger"
        val missedNew = missedCount - missedSeen
        val hasPw = Backup.hasPassword(context)
        val lastRead = Storage.lastRead(context)
        val newest = Storage.newestBank(context)
        val stale = newest > 0 && System.currentTimeMillis() - newest > 7L * 86_400_000L
        val removed = registry.count { it.value.first == "declined" } + Storage.hiddenAccounts(context).size
        val spendOn = NotifyPrefs.spend(context)
        val dailyOn = NotifyPrefs.dailyOn(context)
        val weeklyOn = NotifyPrefs.weeklyOn(context)
        val duesOn = NotifyPrefs.duesOn(context)
        val recapOn = NotifyPrefs.recapOn(context)
        val lastBackup = Backup.lastAny(context)

        val all = buildList {
            if (missedNew > 0) add(Entry(ATTENTION, plural(missedNew, "new missed message", "new missed messages"),
                "Bank messages Zelu couldn't read. Add them or teach Zelu.", Icons.Rounded.Receipt, ZColor.Warn, button = "Review") { openMissed() })
            if (notifBlocked) add(Entry(ATTENTION, "Alerts are off", "Turn on notifications for payment and bill alerts",
                Icons.Rounded.NotificationsOff, ZColor.Warn, button = "Turn on") { shut(); fixNotif() })
            if (!hasPw && rows.isNotEmpty()) add(Entry(ATTENTION, "Set a backup password", "Backups wait until you set one",
                Icons.Rounded.VpnKey, ZColor.Warn, button = "Set") { shut(); backupAfterPw = false; backupPwOpen = true })
            if (Demo.on) add(Entry(ATTENTION, "Sample data is on", "Made-up payments. Tap to go back to yours", Icons.Rounded.Science, ZColor.Warn, button = "Turn off") {
                shut(); Demo.set(context, false)
                Toast.makeText(context, context.getString(R.string.back_to_your_own_payments), Toast.LENGTH_SHORT).show()
            })

            // One place for budgets: the month's total and each category's limit are on the same page.
            add(Entry(MONEY, "Budgets", "The month's total and a limit per category", Icons.Rounded.Speed, ZColor.Accent, "limit spending monthly category",
                value = if (monthlyBudget > 0) money(monthlyBudget) else "Not set") { shut(); budgetsOpen = true })
            add(Entry(MONEY, "Categories", "What counts as spending, and income categories", Icons.Rounded.Category, ZColor.Accent,
                "counted ignore income") { shut(); catsOpen = true })
            add(Entry(MONEY, "Savings plan", "What's left after SIPs, EMIs and goals", Icons.Rounded.Savings, ZColor.Income,
                "sip emi goal") { shut(); savingsOpen = true })
            add(Entry(MONEY, "Investments", "EPF, mutual funds, SIPs", Icons.AutoMirrored.Rounded.ShowChart, ZColor.Income,
                "epf nps mutual fund stocks") { shut(); view = Tab.INVEST; daySel = 0 })

            add(Entry(ACCOUNTS, "Linked accounts", "Join, split or fix an account",
                Icons.Rounded.AccountBalance, ZColor.Accent, "bank card loan merge join duplicate remove") { shut(); stage = Stage.ACCOUNTS })
            if (removed > 0) add(Entry(ACCOUNTS, "Bring back removed accounts", "removed hidden", Icons.Rounded.Restore,
                ZColor.Muted, "hidden restore declined", value = "$removed") {
                shut()
                scope.launch {
                    withContext(Dispatchers.IO) {
                        Storage.forgetDeclined(context)
                        Storage.hiddenAccounts(context).forEach { Storage.setAccountHidden(context, it, false) }
                    }
                    registry = withContext(Dispatchers.IO) { Storage.accountRegistry(context) }
                    reload()
                    Toast.makeText(context, context.getString(R.string.zelu_will_ask_about_them), Toast.LENGTH_LONG).show()
                }
            })

            add(Entry(MESSAGES, "Check for new payments",
                if (lastRead == 0L) "Look for anything new in your messages"
                else "Last checked " + agoText(lastRead) + (if (newest > 0) " · newest bank SMS " + agoText(newest) else ""),
                Icons.Rounded.Sync, if (stale) ZColor.Warn else ZColor.Accent, "rescan refresh sync update",
                value = if (lastRead > 0) agoText(lastRead) else null, warn = stale) { shut(); rescan(notify = true) })
            add(Entry(MESSAGES, "Missed messages",
                if (missedCount > 0) "$missedCount waiting · add by hand or teach Zelu" else "Money messages Zelu couldn't read",
                Icons.Rounded.MarkEmailUnread, ZColor.Warn, "unread sms add manually teach",
                value = if (missedCount > 0) "$missedCount" else null, warn = missedCount > 0) { openMissed() })
            add(Entry(MESSAGES, "Banks Zelu doesn't know", "A bank or wallet that was skipped? Tell Zelu here", Icons.Rounded.AddBusiness,
                ZColor.Muted, "unrecognised senders wallet sender") {
                shut(); sendersOpen = true; senderList = null
                scope.launch { senderList = withContext(Dispatchers.IO) { Ingest.unrecognisedSenders(context) } }
            })
            add(Entry(MESSAGES, "Read older messages", "Goes back through your whole inbox. Can take a minute.", Icons.Rounded.History,
                ZColor.Muted, "history old", more = true) { shut(); rescan(notify = true, depth = 100_000) })
            add(Entry(MESSAGES, "Read everything again", "Reads all messages afresh. Your edits stay.", Icons.Rounded.Replay, ZColor.Muted,
                "reset rebuild start again", more = true) { shut(); fullConfirm = true })

            add(Entry(ALERTS, "Payment alerts", "A note for every payment or balance message", Icons.Rounded.NotificationsActive, ZColor.Accent,
                "notification", on = spendOn) { NotifyPrefs.setSpend(context, !spendOn); tick++ })
            add(Entry(ALERTS, "Daily summary", "What you spent today", Icons.Rounded.Today, ZColor.Accent, "notification",
                on = dailyOn) { NotifyPrefs.setDailyOn(context, !dailyOn); tick++ })
            if (dailyOn) add(Entry(ALERTS, "Daily summary time", "", Icons.Rounded.Schedule,
                ZColor.Muted, "notification", value = NotifyPrefs.timeText(NotifyPrefs.dailyAt(context))) {
                val at = NotifyPrefs.dailyAt(context)
                pickTime(at) { NotifyPrefs.setDailyAt(context, it); tick++ }
            })
            add(Entry(ALERTS, "Weekly summary", "Sundays: the week against the one before", Icons.Rounded.ViewWeek, ZColor.Accent,
                "notification", on = weeklyOn) { NotifyPrefs.setWeeklyOn(context, !weeklyOn); tick++ })
            if (weeklyOn) add(Entry(ALERTS, "Weekly summary time", "Sundays",
                Icons.Rounded.AccessTime, ZColor.Muted, "notification", value = "Sun " + NotifyPrefs.timeText(NotifyPrefs.weeklyAt(context))) {
                val at = NotifyPrefs.weeklyAt(context)
                pickTime(at) { NotifyPrefs.setWeeklyAt(context, it); tick++ }
            })
            add(Entry(ALERTS, "Bill reminders", "Before a bill or card is due, around 9 AM", Icons.Rounded.Alarm, ZColor.Accent,
                "dues notification", on = duesOn) { NotifyPrefs.setDuesOn(context, !duesOn); tick++ })
            if (duesOn) add(Entry(ALERTS, "Remind me", "bill reminder days before", Icons.Rounded.Timer, ZColor.Muted, "dues days before",
                value = listOf("3 days before", "2 days before", "On the day", "A week before").getOrElse(NotifyPrefs.leadIndex(context)) { "" }) { leadPick = true })
            add(Entry(ALERTS, "Monthly recap", "A note in the first days of a new month", Icons.Rounded.Assessment, ZColor.Accent,
                "notification", on = recapOn) { NotifyPrefs.setRecapOn(context, !recapOn); tick++ })

            add(Entry(BACKUP, "Back up now", "Save everything to Downloads/Zelu, locked with a password",
                Icons.Rounded.CloudUpload, ZColor.Income, "save copy",
                value = if (lastBackup > 0) java.text.SimpleDateFormat("d MMM", java.util.Locale.US).format(java.util.Date(lastBackup)) else "Never",
                warn = lastBackup == 0L) {
                shut()
                if (hasPw) backupNow() else { backupAfterPw = true; backupPwOpen = true }
            })
            add(Entry(BACKUP, "Weekly backup",
                if (hasPw) "Saved to Downloads/Zelu every week; the newest 4 are kept" else "Needs a backup password first",
                Icons.Rounded.Backup, ZColor.Income, "automatic", on = autoBackup && hasPw) {
                // Without a password a weekly backup can't run: ask for one first instead of showing a switch that does nothing.
                if (!hasPw) { shut(); backupAfterPw = false; backupPwOpen = true }
                else { autoBackup = !autoBackup; Backup.setAutoOn(context, autoBackup) }
            })
            add(Entry(BACKUP, "Backup password", "needed to restore on a new phone",
                Icons.Rounded.VpnKey, if (hasPw) ZColor.Income else ZColor.Warn, value = if (hasPw) "Set" else "Not set", warn = !hasPw) { shut(); backupAfterPw = false; backupPwOpen = true })
            add(Entry(BACKUP, "Restore from a backup", "Load a backup file, for example on a new phone", Icons.Rounded.CloudDownload, ZColor.Muted,
                "import new phone") { shut(); restoreLauncher?.launch(arrayOf("*/*")) })
            add(Entry(BACKUP, "App lock", "Ask for your phone lock when opening Zelu", Icons.Rounded.Fingerprint, ZColor.Income,
                "pin fingerprint password security", on = lockOn) {
                val km = context.getSystemService(android.content.Context.KEYGUARD_SERVICE) as android.app.KeyguardManager
                if (!lockOn && !km.isDeviceSecure) {
                    Toast.makeText(context, context.getString(R.string.set_a_screen_lock_pin), Toast.LENGTH_LONG).show()
                } else {
                    lockOn = !lockOn
                    context.getSharedPreferences("zelu_security", android.content.Context.MODE_PRIVATE).edit().putBoolean("lock", lockOn).apply()
                }
            })
            add(Entry(BACKUP, "Export to Excel (CSV)", "What's on screen now, to Downloads/Zelu", Icons.Rounded.FileDownload, ZColor.Muted,
                "csv excel spreadsheet download") {
                shut()
                val shown = v.shown
                withStorage {
                    val ok = Exporter.exportCsv(context, shown, "zelu-${Dates.today()}.csv")
                    Toast.makeText(context, if (ok) "Saved to Downloads/Zelu" else "Couldn't save to Downloads", Toast.LENGTH_SHORT).show()
                }
            })
            add(Entry(BACKUP, "Erase everything", "Delete all Zelu data from this phone", Icons.Rounded.DeleteForever, ZColor.Warn,
                "delete wipe reset") { shut(); eraseOpen = true })

            add(Entry(LOOK, "Theme colours", "", Icons.Rounded.Palette, ZColor.Accent, "colour color palette", value = PALETTES[ZTheme.palette].name) {
                shut(); themeOpen = true
            })
            add(Entry(LOOK, "Dark theme", "", Icons.Rounded.DarkMode, ZColor.Accent, "night light", on = ZTheme.dark) {
                ZTheme.dark = !ZTheme.dark
                context.getSharedPreferences("zelu_theme", android.content.Context.MODE_PRIVATE).edit().putBoolean("dark", ZTheme.dark).apply()
            })
            add(Entry(LOOK, "Open Zelu on", "", Icons.Rounded.Home, ZColor.Muted, "start screen first page",
                value = START_PAGES.firstOrNull { it.first == startNow }?.second ?: "Home") { startPick = true })

            add(Entry(HELP, "How Zelu works", "Reading messages, dues, accounts, backup", Icons.Rounded.Lightbulb, ZColor.Accent,
                "guide faq") { shut(); helpOpen = true })
            add(Entry(HELP, "Report a problem", "Email " + Storage.reportEmail(context), Icons.Rounded.BugReport, ZColor.Accent,
                "bug feedback contact support") { shut(); reportOpen = true })
            add(Entry(HELP, "Privacy policy", "What Zelu reads and keeps", Icons.Rounded.PrivacyTip, ZColor.Income, "data") { shut(); privacyOpen = true })
            add(Entry(HELP, "Keep Zelu running", "Stop battery saver blocking new messages", Icons.Rounded.BatteryChargingFull, ZColor.Accent,
                "battery background stopped not working") { shut(); Notifier.openBatterySettings(context) })
            if (!Demo.on) add(Entry(HELP, "Show sample data", "Made-up payments for screenshots and demos. Yours stay safe",
                Icons.Rounded.Science, ZColor.Muted, "demo", more = true) {
                shut(); Demo.set(context, true)
                Toast.makeText(context, context.getString(R.string.showing_sample_data_menu_help), Toast.LENGTH_LONG).show()
            })
        }

        // Tapping a row: remember it for the shortcuts; a switch can be undone from the bar at the bottom.
        fun runEntry(e: Entry) {
            MenuUse.note(context, e.title)
            if (e.on != null) undo = e.title to !e.on
            e.act()
        }
        val fixes = all.filter { it.section == ATTENTION }
        val page = menuSection
        val tokens = MenuSearch.tokens(find)

        Box(Modifier.fillMaxSize().background(ZColor.Paper)) {
        Column(Modifier.fillMaxSize()) {
            Row(Modifier.fillMaxWidth().padding(start = 10.dp, end = 10.dp, top = 14.dp, bottom = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                if (page != null && tokens.isEmpty()) {
                    Box(Modifier.size(44.dp).clip(CircleShape).clickable { menuSection = null }.buttonLabel("Back to menu"), contentAlignment = Alignment.Center) {
                        Icon(Icons.Rounded.ChevronLeft, null, tint = ZColor.Ink)
                    }
                } else Spacer(Modifier.width(12.dp))
                Text(if (page != null && tokens.isEmpty()) page else "Menu", color = ZColor.Ink, fontSize = 24.sp,
                    fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                Box(Modifier.size(44.dp).clip(CircleShape).clickable { shut() }.buttonLabel("Close menu"), contentAlignment = Alignment.Center) {
                    Icon(Icons.Rounded.Close, null, tint = ZColor.Ink)
                }
            }
            OutlinedTextField(
                value = find, onValueChange = { find = it }, singleLine = true,
                placeholder = { Text(stringResource(R.string.search_or_ask_remind_me)) },
                leadingIcon = { Icon(Icons.Rounded.Search, null, tint = ZColor.Muted) },
                trailingIcon = if (find.isEmpty()) null else ({
                    Box(Modifier.size(40.dp).clip(CircleShape).clickable { find = "" }.buttonLabel("Clear search"), contentAlignment = Alignment.Center) {
                        Icon(Icons.Rounded.Close, null, tint = ZColor.Muted)
                    }
                }),
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp),
            )
            Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 16.dp)) {
                if (tokens.isNotEmpty()) {
                    // Rows matching every word first; if none do, the ones matching most of them.
                    val scored = all.map { e -> e to MenuSearch.score(tokens, e.section + " " + e.title + " " + e.sub + " " + e.words) }
                    val hits = scored.filter { it.second == tokens.size }.map { it.first }
                        .ifEmpty { scored.filter { it.second > 0 }.sortedByDescending { it.second }.map { it.first } }
                    Spacer(Modifier.height(8.dp))
                    if (hits.isEmpty()) MutedText(stringResource(R.string.nothing_found_try_another_word), 14)
                    else MenuGroup(null, hits, showSection = true, onRun = { runEntry(it) })
                } else if (page != null) {
                    // One topic's own short page; rarely used rows wait under "More options".
                    val inSection = all.filter { it.section == page }
                    val extra = inSection.filter { it.more }
                    val open = page in opened
                    Spacer(Modifier.height(4.dp))
                    MenuGroup(null, inSection.filter { !it.more || open }, moreOpen = if (extra.isEmpty()) null else open,
                        onMore = { opened = if (open) opened - page else opened + page }, onRun = { runEntry(it) })
                } else {
                    Spacer(Modifier.height(6.dp))
                    // What needs fixing, each with its own button; or one calm line saying all is well.
                    if (fixes.isNotEmpty()) {
                        Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(ZColor.Card)
                            .border(1.dp, ZColor.Warn.copy(alpha = 0.45f), RoundedCornerShape(18.dp)).padding(horizontal = 14.dp, vertical = 10.dp)) {
                            Text(stringResource(R.string.fix_in_one_tap, fixes.size), color = ZColor.Warn, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                            fixes.forEach { e ->
                                Row(Modifier.fillMaxWidth().padding(top = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                                    Text(e.title, color = ZColor.Ink, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                                    Spacer(Modifier.width(10.dp))
                                    SmallButton(e.button ?: "Fix", filled = true) { runEntry(e) }
                                }
                            }
                        }
                    } else {
                        val facts = listOfNotNull(
                            if (lastRead > 0) "Checked " + agoText(lastRead) else null,
                            if (lastBackup > 0) "Backed up " + agoText(lastBackup) else "No backup yet",
                            if (spendOn || duesOn) "Alerts on" else "Alerts off",
                        )
                        Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(ZColor.IncomeSoft).padding(horizontal = 14.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Rounded.CheckCircle, null, tint = ZColor.Income, modifier = Modifier.size(22.dp))
                            Spacer(Modifier.width(10.dp))
                            Column {
                                Text(stringResource(R.string.all_good), color = ZColor.Income, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                                Text(facts.joinToString(" · "), color = ZColor.InkSoft, fontSize = 12.sp)
                            }
                        }
                    }

                    // One suggestion at a time, worked out from your own data. "Not now" hides it for good.
                    val today = Dates.today()
                    val usual = (1..3).map { i ->
                        val m = Dates.shiftMonth(Dates.todayMonth(), -i)
                        rows.filter { it.kind == Kind.EXPENSE && it.date.startsWith(m) }.rupees()
                    }.filter { it > 0 }.let { if (it.isEmpty()) 0.0 else it.average() }
                    val suggestions = buildList {
                        if (monthlyBudget <= 0 && usual > 0) {
                            val pick = Math.ceil(usual / 1000.0) * 1000.0
                            add(Suggestion("budget", "Set a monthly budget of " + money(pick) + "?",
                                "You usually spend " + money(usual) + " a month. Home then shows what you can spend each day.",
                                "Set " + money(pick)) {
                                scope.launch {
                                    withContext(Dispatchers.IO) { Storage.saveMonthlyBudget(context, pick) }
                                    monthlyBudget = pick
                                }
                                Toast.makeText(context, context.getString(R.string.budget_set_to) + money(pick) + " a month", Toast.LENGTH_SHORT).show()
                            })
                        }
                        if (!duesOn && reminders.any { r -> !(reminderState[r.id] ?: r.done) && r.dueDate >= today }) {
                            add(Suggestion("dues", "Get reminded before bills are due?", "You have bills coming up. Zelu can remind you a few days before.",
                                "Turn on") { NotifyPrefs.setDuesOn(context, true); tick++ })
                        }
                        if (hasPw && !autoBackup) {
                            add(Suggestion("autobackup", "Back up every week by itself?", "A locked copy goes to Downloads/Zelu each week; the newest 4 are kept.",
                                "Turn on") { autoBackup = true; Backup.setAutoOn(context, true) })
                        }
                        val km = context.getSystemService(android.content.Context.KEYGUARD_SERVICE) as android.app.KeyguardManager
                        if (!lockOn && rows.size >= 20 && km.isDeviceSecure) {
                            add(Suggestion("lock", "Lock Zelu with your phone lock?", "Your balances show as soon as the app opens.",
                                "Turn on") {
                                lockOn = true
                                context.getSharedPreferences("zelu_security", android.content.Context.MODE_PRIVATE).edit().putBoolean("lock", true).apply()
                            })
                        }
                    }
                    suggestions.firstOrNull { !MenuUse.dismissed(context, it.id) }?.let { sg ->
                        Spacer(Modifier.height(10.dp))
                        Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(ZColor.OrangeSoft).padding(14.dp)) {
                            Text(stringResource(R.string.suggested_for_you), color = ZColor.Accent, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                            Spacer(Modifier.height(4.dp))
                            Text(sg.title, color = ZColor.Ink, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                            Spacer(Modifier.height(10.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                SmallButton(sg.button, filled = true) { MenuUse.dismiss(context, sg.id); sg.act(); tick++ }
                                SmallButton("Not now", filled = false) { MenuUse.dismiss(context, sg.id); tick++ }
                            }
                        }
                    }

                    // Four shortcuts: what you use most here. A backup that's overdue moves to the front.
                    val pool = all.filter { it.section != ATTENTION && !it.more && it.title !in setOf("Remind me", "Daily summary time", "Weekly summary time") }
                    val used = pool.map { it to MenuUse.count(context, it.title) }.filter { it.second > 0 }
                        .sortedByDescending { it.second }.map { it.first }
                    val defaults = listOf("Check for new payments", "Back up now", "Dark theme", "Theme colours")
                        .mapNotNull { t -> pool.firstOrNull { it.title == t } }
                    val backupDue = hasPw && (lastBackup == 0L || System.currentTimeMillis() - lastBackup > 7L * 86_400_000L)
                    val shortcuts = ((if (backupDue) pool.filter { it.title == "Back up now" } else emptyList()) + used + defaults)
                        .distinctBy { it.title }.take(4)
                    Text(stringResource(R.string.your_shortcuts), color = ZColor.Muted, fontSize = 12.sp, fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.padding(start = 6.dp, top = 16.dp, bottom = 8.dp))
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        shortcuts.forEach { e ->
                            val lit = e.on == true
                            // Same size for every tile: a bright icon on a round tile, and a one-line name.
                            val tint = menuTint(e)
                            Column(Modifier.weight(1f).height(88.dp).clip(RoundedCornerShape(16.dp))
                                .background(if (lit) tint.copy(alpha = if (ZTheme.dark) 0.22f else 0.14f) else ZColor.Card)
                                .border(if (lit) 1.5.dp else 1.dp, if (lit) tint else ZColor.Line, RoundedCornerShape(16.dp))
                                .clickable { runEntry(e) }.padding(vertical = 10.dp, horizontal = 4.dp),
                                horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
                                Box(Modifier.size(38.dp).clip(CircleShape).background(ZColor.Tile), contentAlignment = Alignment.Center) {
                                    Icon(e.icon, null, tint = tint, modifier = Modifier.size(21.dp))
                                }
                                Spacer(Modifier.height(6.dp))
                                FitText(shortName(e), ZColor.Ink, 12f, FontWeight.SemiBold)
                            }
                        }
                    }

                    // The seven topics, each with how it stands right now.
                    val alertsOn = listOf(spendOn, dailyOn, weeklyOn, duesOn, recapOn).count { it }
                    val topics = listOf(
                        Triple(MONEY, Icons.Rounded.AccountBalanceWallet, (if (monthlyBudget > 0) money(monthlyBudget) + " a month" else "No budget") to false),
                        Triple(ACCOUNTS, Icons.Rounded.AccountBalance, (if (v.accounts.isNotEmpty()) plural(v.accounts.size, "account", "accounts") else "") to false),
                        Triple(MESSAGES, Icons.Rounded.Sms, when {
                            missedCount > 0 -> "$missedCount to review" to true
                            stale -> "Check now" to true
                            else -> "Up to date" to false
                        }),
                        Triple(ALERTS, Icons.Rounded.Notifications, (if (notifBlocked) "Blocked" else "$alertsOn on") to notifBlocked),
                        Triple(BACKUP, Icons.Rounded.Security, when {
                            !hasPw -> "No password" to true
                            lastBackup == 0L -> "Not backed up" to true
                            System.currentTimeMillis() - lastBackup > 8L * 86_400_000L -> agoText(lastBackup) to true
                            else -> "Safe" to false
                        }),
                        Triple(LOOK, Icons.Rounded.Palette, (PALETTES[ZTheme.palette].name + if (ZTheme.dark) " · dark" else "") to false),
                        Triple(HELP, Icons.Rounded.SupportAgent, "" to false),
                    )
                    Spacer(Modifier.height(16.dp))
                    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(ZColor.Card).border(1.dp, ZColor.Line, RoundedCornerShape(18.dp))) {
                        topics.forEachIndexed { i, (name, icon, status) ->
                            if (i > 0) RowDivider()
                            Row(Modifier.fillMaxWidth().clickable { menuSection = name }.padding(horizontal = 14.dp, vertical = 12.dp),
                                verticalAlignment = Alignment.CenterVertically) {
                                Box(Modifier.size(38.dp).clip(CircleShape).background(ZColor.Tile), contentAlignment = Alignment.Center) {
                                    Icon(icon, null, tint = iconTint(icon), modifier = Modifier.size(21.dp))
                                }
                                Spacer(Modifier.width(14.dp))
                                Text(name, color = ZColor.Ink, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                                if (status.first.isNotEmpty()) Text(status.first, color = if (status.second) ZColor.Warn else ZColor.Muted, fontSize = 12.sp,
                                    fontWeight = if (status.second) FontWeight.SemiBold else FontWeight.Normal)
                                Icon(Icons.Rounded.ChevronRight, null, tint = ZColor.Muted, modifier = Modifier.size(20.dp))
                            }
                        }
                    }
                }
                val version = try { context.packageManager.getPackageInfo(context.packageName, 0).versionName } catch (_: android.content.pm.PackageManager.NameNotFoundException) { null }
                if (version != null) Text(stringResource(R.string.zelu_nothing_leaves_your_phone, version), color = ZColor.Muted, fontSize = 12.sp,
                    modifier = Modifier.align(Alignment.CenterHorizontally).padding(vertical = 18.dp))
            }
        }

            // A switch just changed: Undo instead of "Are you sure?".
            undo?.let { (title, nowOn) ->
                LaunchedEffect(undo) { kotlinx.coroutines.delay(4000); undo = null }
                SwitchUndoBar(title, nowOn, Modifier.align(Alignment.BottomCenter)) {
                    all.firstOrNull { it.title == title && it.on != null }?.act()
                    undo = null
                }
            }
        }

        if (leadPick) ChoiceDialog(stringResource(R.string.remind_me), NotifyPrefs.LEAD_PRESETS.map { it.first },
            NotifyPrefs.leadIndex(context), onPick = { i -> NotifyPrefs.setLeadIndex(context, i); leadPick = false; tick++ },
            onDismiss = { leadPick = false })

        if (startPick) ChoiceDialog(stringResource(R.string.open_zelu_on), START_PAGES.map { it.second },
            START_PAGES.indexOfFirst { it.first == startNow }, onPick = { i ->
                ui.edit().putString("start", START_PAGES[i].first).apply(); startPick = false; tick++
            }, onDismiss = { startPick = false })
    }
}
