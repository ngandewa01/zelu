@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)

package com.koolicream.zelu

import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material.icons.rounded.Info
import androidx.compose.ui.res.stringResource

import androidx.compose.material.icons.rounded.Celebration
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
import androidx.compose.material.icons.rounded.PieChart
import androidx.compose.material.icons.rounded.NotificationsOff
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.MarkEmailUnread
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Fingerprint
import androidx.compose.material.icons.automirrored.rounded.FactCheck
import androidx.compose.material.icons.rounded.DeleteForever
import androidx.compose.material.icons.rounded.DateRange
import androidx.compose.material.icons.rounded.CloudDownload
import androidx.compose.material.icons.rounded.BugReport
import androidx.compose.material.icons.rounded.Backup
import androidx.compose.material.icons.rounded.Assessment
import androidx.compose.material.icons.rounded.Alarm
import androidx.compose.material.icons.rounded.AddBusiness
import androidx.compose.material.icons.rounded.AddAlert
import androidx.compose.material.icons.rounded.AccessTime
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.platform.LocalContext
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.material.icons.rounded.ChevronLeft
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.heightIn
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
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AccountBalance
import androidx.compose.material.icons.rounded.AccountBalanceWallet
import androidx.compose.material.icons.rounded.BarChart
import androidx.compose.material.icons.rounded.BatteryChargingFull
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.Category
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.CloudUpload
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.Email
import androidx.compose.material.icons.rounded.FileDownload
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material.icons.rounded.Lightbulb
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.Receipt
import androidx.compose.material.icons.rounded.Restore
import androidx.compose.material.icons.rounded.Savings
import androidx.compose.material.icons.rounded.MoneyOff
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.automirrored.rounded.TrendingUp
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.Warning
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.heading

// The menu fits on one screen: a search that forgives typos, what needs fixing (or "All good"), one suggestion made
// from your own data, four shortcuts learned from what you use, and seven topics with their status. A topic opens its
// own short page. Every row does its job directly; switches change in place and can be undone.
@Composable
internal fun MenuDialog(s: AppState, v: Filtered) {
    if (s.menuOpen) Dialog(onDismissRequest = { if (s.menuSection != null) s.menuSection = null else s.menuOpen = false },
        properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
        PageWindow()
        MenuPage(s, v)
    }
}

// One row of the menu. on is set for a switch; more rows stay under "More options" until opened or searched for.
// Rows that do their job right away (no screen opens), so they get no arrow.
private val ACTS_NOW = setOf("Back up now", "Check for new payments", "Read older messages", "Read everything again",
    "Export to Excel (CSV)", "Bring back removed accounts", "Version")
// The risky row: it leaves the list and sits alone, in red, at the bottom of its page.
private const val DANGER = "Erase everything"
// Titled groups inside the longer topic pages.
private val SUBGROUP = mapOf(
    "Back up now" to "Backup", "Weekly backup" to "Backup", "Backup password" to "Backup", "Restore from a backup" to "Backup",
    "App lock" to "Privacy", "Export to Excel (CSV)" to "Privacy",
    "Payment alerts" to "As it happens", "Daily summary" to "Summaries", "Daily summary time" to "Summaries",
    "Weekly summary" to "Summaries", "Weekly summary time" to "Summaries", "Monthly recap" to "Summaries",
    "Bill reminders" to "Bills", "Remind me" to "Bills",
)

private class Entry(
    val section: String, val title: String, val sub: String, val icon: ImageVector, val tint: Color,
    val words: String = "", val on: Boolean? = null, val more: Boolean = false, val button: String? = null,
    val value: String? = null, val warn: Boolean = false, val act: () -> Unit,
)

// What you use in the menu (for the shortcuts) and the suggestions you said no to. Kept on this phone.
private object MenuUse {
    private fun sp(c: android.content.Context) = c.getSharedPreferences("zelu_menu", android.content.Context.MODE_PRIVATE)
    fun note(c: android.content.Context, key: String) { val p = sp(c); p.edit().putInt("use.$key", p.getInt("use.$key", 0) + 1).apply() }
    fun count(c: android.content.Context, key: String) = sp(c).getInt("use.$key", 0)
    fun dismissed(c: android.content.Context, id: String) = sp(c).getBoolean("no.$id", false)
    fun dismiss(c: android.content.Context, id: String) = sp(c).edit().putBoolean("no.$id", true).apply()
}

// One suggestion made from your own data, with a button that does it.
private class Suggestion(val id: String, val title: String, val sub: String, val button: String, val act: () -> Unit)

private const val ATTENTION = "Needs attention"
private const val MONEY = "Money"
private const val ACCOUNTS = "Accounts"
private const val MESSAGES = "Bank messages"
private const val ALERTS = "Alerts"
private const val BACKUP = "Backup and privacy"
private const val LOOK = "Look"
private const val HELP = "Help"
private val START_PAGES = listOf("ledger" to "Home", "payees" to "Payments", "spend" to "Insights", "dues" to "Bills")

@Composable
private fun MenuPage(s: AppState, v: Filtered) {
    with(s) {
        // Pickers open a window on the screen, so they take the screen's context, not the AppState's.
        val screen = androidx.compose.ui.platform.LocalContext.current
        var find by remember { mutableStateOf("") }
        var versionTaps by remember { mutableStateOf(0) }
        var lastVersionTap by remember { mutableStateOf(0L) }
        val appVersion = remember { try { context.packageManager.getPackageInfo(context.packageName, 0).versionName } catch (_: Exception) { null } }
        var tick by remember { mutableStateOf(0) }                 // a setting changed here: read them all again
        var opened by remember { mutableStateOf(setOf<String>()) }  // sections showing their "More options"
        var startPick by remember { mutableStateOf(false) }
        var heroPick by remember { mutableStateOf(false) }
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
                Icons.Rounded.VpnKey, ZColor.Warn, button = "Set") { backupAfterPw = false; backupPwOpen = true })

            // One place for budgets: the month's total and each category's limit are on the same page.
            add(Entry(MONEY, "Budgets", "The month's total and a limit per category", Icons.Rounded.Speed, ZColor.Accent, "limit spending monthly category",
                value = if (monthlyBudget > 0) money(monthlyBudget) else "Not set") { shut(); budgetsOpen = true })
            // When a month starts: the calendar month, or the day the salary arrives.
            add(Entry(MONEY, "Month", "Calendar month, or from your payday", Icons.Rounded.CalendarMonth, ZColor.Accent,
                "month start salary payday cycle 25th last working day", value = MonthCycle.describe()) { monthCycleOpen = true })
            // EMI left out of spend: highlighted while it is off, so it is not forgotten.
            add(Entry(MONEY, LeaveOutEmis.TITLE, LeaveOutEmis.ABOUT, Icons.Rounded.MoneyOff, ZColor.Accent,
                "emi loan exclude spend spending", on = s.excludeEmi) { s.excludeEmi = !s.excludeEmi })
            add(Entry(MONEY, "Categories", "What counts as spending, and income categories", Icons.Rounded.Category, ZColor.Accent,
                "counted ignore income") { catsOpen = true })
            add(Entry(MONEY, "Events", "Trips, weddings, renovations as one total", Icons.Rounded.Celebration, ZColor.Accent,
                "trip wedding party holiday renovation") { shut(); eventsOpen = true })
            add(Entry(MONEY, "Savings plan", "What's left after SIPs, EMIs and goals", Icons.Rounded.Savings, ZColor.Income,
                "sip emi goal") { savingsOpen = true })
            add(Entry(MONEY, "Investments", "EPF, mutual funds, SIPs", Icons.AutoMirrored.Rounded.ShowChart, ZColor.Income,
                "epf nps mutual fund stocks") { shut(); view = Tab.INVEST; daySel = 0 })

            add(Entry(ACCOUNTS, "Linked accounts", "Join, split or fix an account",
                Icons.Rounded.AccountBalance, ZColor.Accent, "bank card loan merge join duplicate remove") { shut(); stage = Stage.ACCOUNTS })
            if (removed > 0) add(Entry(ACCOUNTS, "Bring back removed accounts", "Accounts you removed or hid", Icons.Rounded.Restore,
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
                // The time is already in the line under the title, so it isn't repeated beside it.
                value = if (stale) "Check now" else null, warn = stale) { shut(); rescan(notify = true) })
            add(Entry(MESSAGES, "Missed messages",
                if (missedCount > 0) "$missedCount waiting · add by hand or teach Zelu" else "Money messages Zelu couldn't read",
                Icons.Rounded.MarkEmailUnread, ZColor.Warn, "unread sms add manually teach",
                value = if (missedCount > 0) "$missedCount" else null, warn = missedCount > 0) { openMissed() })
            add(Entry(MESSAGES, "Banks Zelu doesn't know", "A bank or wallet that was skipped? Tell Zelu here", Icons.Rounded.AddBusiness,
                ZColor.Muted, "unrecognised senders wallet sender") {
                sendersOpen = true; senderList = null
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
            if (weeklyOn) add(Entry(ALERTS, "Weekly summary time", "",
                Icons.Rounded.AccessTime, ZColor.Muted, "notification", value = "Sun " + NotifyPrefs.timeText(NotifyPrefs.weeklyAt(context))) {
                val at = NotifyPrefs.weeklyAt(context)
                pickTime(at) { NotifyPrefs.setWeeklyAt(context, it); tick++ }
            })
            add(Entry(ALERTS, "Bill reminders", "Before a bill or card is due, around 9 AM", Icons.Rounded.Alarm, ZColor.Accent,
                "dues notification", on = duesOn) { NotifyPrefs.setDuesOn(context, !duesOn); tick++ })
            if (duesOn) add(Entry(ALERTS, "Remind me", "How early before a bill", Icons.Rounded.Timer, ZColor.Muted, "dues days before",
                value = NotifyPrefs.LEAD_PRESETS[NotifyPrefs.leadIndex(context)].first) { leadPick = true })
            add(Entry(ALERTS, "Monthly recap", "A note in the first days of a new month", Icons.Rounded.Assessment, ZColor.Accent,
                "notification", on = recapOn) { NotifyPrefs.setRecapOn(context, !recapOn); tick++ })

            add(Entry(BACKUP, "Back up now", "Save everything to Downloads/Zelu, locked with a password",
                Icons.Rounded.CloudUpload, ZColor.Income, "save copy",
                value = if (lastBackup > 0) prettyDate(Dates.fmtMs(lastBackup)) else "Never",
                warn = lastBackup == 0L) {
                shut()
                if (hasPw) backupNow() else { backupAfterPw = true; backupPwOpen = true }
            })
            add(Entry(BACKUP, "Weekly backup",
                if (hasPw) "Saved to Downloads/Zelu every week; the newest 4 are kept" else "Needs a backup password first",
                Icons.Rounded.Backup, ZColor.Income, "automatic", on = autoBackup && hasPw) {
                // Without a password a weekly backup can't run: ask for one first instead of showing a switch that does nothing.
                if (!hasPw) { backupAfterPw = false; backupPwOpen = true }
                else { autoBackup = !autoBackup; Backup.setAutoOn(context, autoBackup) }
            })
            add(Entry(BACKUP, "Backup password", "needed to restore on a new phone",
                Icons.Rounded.VpnKey, if (hasPw) ZColor.Income else ZColor.Warn, value = if (hasPw) "Set" else "Not set", warn = !hasPw) { backupAfterPw = false; backupPwOpen = true })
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
            add(Entry(BACKUP, "Export to Excel (CSV)", "Pick dates, save to Downloads/Zelu", Icons.Rounded.FileDownload, ZColor.Muted,
                "csv excel spreadsheet download") { shut(); exportOpen = true })
            add(Entry(BACKUP, "Erase everything", "Delete all Zelu data from this phone", Icons.Rounded.DeleteForever, ZColor.Warn,
                "delete wipe reset") { eraseOpen = true })

            add(Entry(LOOK, "Theme colours", "", Icons.Rounded.Palette, ZColor.Accent, "colour color palette", value = PALETTES[ZTheme.palette].name) {
                themeOpen = true
            })
            add(Entry(LOOK, "Dark theme", "", Icons.Rounded.DarkMode, ZColor.Accent, "night light", on = ZTheme.dark) {
                ZTheme.dark = !ZTheme.dark
                context.getSharedPreferences("zelu_theme", android.content.Context.MODE_PRIVATE).edit().putBoolean("dark", ZTheme.dark).apply()
            })
            add(Entry(LOOK, "Open Zelu on", "", Icons.Rounded.Home, ZColor.Muted, "start screen first page",
                value = START_PAGES.firstOrNull { it.first == startNow }?.second ?: "Home") { startPick = true })

            add(Entry(HELP, "How Zelu works", "Reading messages, dues, accounts, backup", Icons.Rounded.Lightbulb, ZColor.Accent,
                "guide faq") { helpOpen = true })
            add(Entry(HELP, "Report a problem", "Email " + Storage.reportEmail(context), Icons.Rounded.BugReport, ZColor.Accent,
                "bug feedback contact support") { reportOpen = true })
            add(Entry(HELP, "Privacy policy", "What Zelu reads and keeps", Icons.Rounded.PrivacyTip, ZColor.Income, "data") { privacyOpen = true })
            add(Entry(HELP, "Keep Zelu running", "Stop battery saver blocking new messages", Icons.Rounded.BatteryChargingFull, ZColor.Accent,
                "battery background stopped not working") { shut(); Notifier.openBatterySettings(context) })
            // The version, in the spot the sample-data switch used to be. Ten quick taps on it turn sample data on (for
            // Play's reviewers and screenshots); customers never see a switch for it.
            add(Entry(HELP, "Version", "", Icons.Rounded.Info, ZColor.Muted, "version about", more = true,
                value = appVersion ?: "") {
                val now = System.currentTimeMillis()
                versionTaps = if (now - lastVersionTap < 3000) versionTaps + 1 else 1
                lastVersionTap = now
                if (!Demo.on && versionTaps >= 10) {
                    versionTaps = 0; shut(); Demo.set(context, true)
                    Toast.makeText(context, context.getString(R.string.showing_sample_data_menu_help), Toast.LENGTH_LONG).show()
                } else if (!Demo.on && versionTaps >= 7) {
                    Toast.makeText(context, context.getString(R.string.sample_taps_left, 10 - versionTaps), Toast.LENGTH_SHORT).show()
                }
            })
        }

        // Tapping a row: remember it for the shortcuts; a switch can be undone from the bar at the bottom.
        fun runEntry(e: Entry) {
            MenuUse.note(context, e.title)
            if (e.on != null) undo = e.title to !e.on
            e.act()
        }
        val fixes = all.filter { it.section == ATTENTION }
        // "All good" can be closed. It comes back the next time something needs fixing.
        val goodCtx = LocalContext.current
        val goodPrefs = remember { goodCtx.getSharedPreferences("zelu_menu", android.content.Context.MODE_PRIVATE) }
        var goodHidden by remember { mutableStateOf(goodPrefs.getBoolean("good_hidden", false)) }
        LaunchedEffect(fixes.isNotEmpty()) {
            if (fixes.isNotEmpty() && goodHidden) { goodHidden = false; goodPrefs.edit().putBoolean("good_hidden", false).apply() }
        }
        val page = menuSection
        val tokens = MenuSearch.tokens(find)

        Box(Modifier.fillMaxSize().zPage().statusBarsPadding().padBarGap()) {
        Column(Modifier.fillMaxSize()) {
            Row(Modifier.fillMaxWidth().padding(start = 10.dp, end = 10.dp, top = 14.dp, bottom = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                if (page != null && tokens.isEmpty()) {
                    Box(Modifier.size(44.dp).clip(CircleShape).clickable { menuSection = null }.buttonLabel("Back to menu"), contentAlignment = Alignment.Center) {
                        Icon(Icons.Rounded.ChevronLeft, null, tint = ZColor.Ink)
                    }
                } else Spacer(Modifier.width(12.dp))
                Text(if (page != null && tokens.isEmpty()) page else "More settings", color = ZColor.Ink, fontSize = 20.sp,
                    fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f).semantics { heading() })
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
                shape = zRound(16.dp),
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
                    val inSection = all.filter { it.section == page && it.title != DANGER }
                    val extra = inSection.filter { it.more }
                    val open = page in opened
                    val groups = inSection.filter { !it.more || open }.groupBy { SUBGROUP[it.title] }.entries.toList()
                    Spacer(Modifier.height(4.dp))
                    groups.forEachIndexed { gi, (title, list) ->
                        if (title == null && gi > 0) Spacer(Modifier.height(16.dp))
                        MenuGroup(title, list, moreOpen = if (extra.isEmpty() || gi != groups.lastIndex) null else open,
                            onMore = { opened = if (open) opened - page else opened + page }, onRun = { runEntry(it) })
                    }
                    all.firstOrNull { it.section == page && it.title == DANGER }?.let { e ->
                        Text(e.title, color = ZColor.Warn, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                            modifier = Modifier.fillMaxWidth().padding(top = 24.dp).zCard(zRound(20.dp), outline = true).clip(zRound(20.dp))
                                .clickable { runEntry(e) }.padding(vertical = 14.dp))
                    }
                } else {
                    Spacer(Modifier.height(6.dp))
                    // What needs fixing, each with its own button; or one calm line saying all is well.
                    if (fixes.isNotEmpty()) {
                        Column(Modifier.fillMaxWidth().zCard(zRound(20.dp))
                            .border(1.dp, ZColor.Warn.copy(alpha = 0.45f), zRound(20.dp)).padding(horizontal = 14.dp, vertical = 10.dp)) {
                            Text(stringResource(R.string.fix_in_one_tap, fixes.size), color = ZColor.Warn, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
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
                        // "All good" only when nothing is left to do; with no backup yet the box says so instead.
                        val allGood = lastBackup > 0
                        if (!goodHidden) Row(Modifier.fillMaxWidth().clip(zRound(18.dp)).background(ZColor.IncomeSoft).padding(horizontal = 14.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Rounded.CheckCircle, null, tint = ZColor.Income, modifier = Modifier.size(22.dp))
                            Spacer(Modifier.width(10.dp))
                            Column(Modifier.weight(1f)) {
                                Text(if (allGood) stringResource(R.string.all_good) else "Almost there: back up when you can", color = ZColor.Income, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                                Text(facts.joinToString(" · "), color = ZColor.InkSoft, fontSize = 12.sp)
                            }
                            Box(Modifier.size(48.dp).clip(CircleShape).clickable(role = Role.Button) { goodHidden = true; goodPrefs.edit().putBoolean("good_hidden", true).apply() },
                                contentAlignment = Alignment.Center) {
                                Icon(Icons.Rounded.Close, stringResource(R.string.close), tint = ZColor.Income, modifier = Modifier.size(20.dp))
                            }
                        }
                        // Shown under the status while EMI is left out of spending.
                        if (s.excludeEmi) {
                            Spacer(Modifier.height(8.dp))
                            Row(Modifier.fillMaxWidth().zCard(zRound(20.dp), outline = true)
                                .padding(horizontal = 14.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Rounded.Savings, null, tint = ZColor.Accent, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(10.dp))
                                Text("EMI is left out of your spending", color = ZColor.InkSoft, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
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
                        Column(Modifier.fillMaxWidth().clip(zRound(18.dp)).background(ZColor.OrangeSoft).padding(14.dp)) {
                            Text(stringResource(R.string.suggested_for_you), color = ZColor.Accent, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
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
                            Column(Modifier.weight(1f).heightIn(min = 88.dp).zPress()
                                .then(if (lit) Modifier.clip(zRound(16.dp)).background(tint.copy(alpha = if (ZTheme.dark) 0.22f else 0.14f)).border(1.5.dp, tint, zRound(16.dp))
                                      else Modifier.zCard(zRound(20.dp), outline = true))
                                .clickable { runEntry(e) }.padding(vertical = 10.dp, horizontal = 4.dp),
                                horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
                                Box(Modifier.size(40.dp).clip(zRound(12.dp)).background(ZColor.Tile), contentAlignment = Alignment.Center) {
                                    Icon(e.icon, null, tint = ZColor.Ink, modifier = Modifier.size(20.dp))
                                }
                                Spacer(Modifier.height(6.dp))
                                Text(shortName(e), color = ZColor.Ink, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, textAlign = androidx.compose.ui.text.style.TextAlign.Center, lineHeight = 15.sp)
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
                    // In three titled groups: your money, the app, and support.
                    listOf(stringResource(R.string.menu_group_money) to topics.subList(0, 3), stringResource(R.string.menu_group_app) to topics.subList(3, 6),
                        stringResource(R.string.menu_group_support) to topics.subList(6, 7)).forEach { (head, part) ->
                    Text(head, color = ZColor.Muted, fontSize = 13.sp, fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.padding(start = 6.dp, top = 24.dp, bottom = 8.dp))
                    Column(Modifier.fillMaxWidth().zCard(zRound(20.dp), outline = true)) {
                        part.forEachIndexed { i, (name, icon, status) ->
                            if (i > 0) RowDivider()
                            Row(Modifier.fillMaxWidth().clickable { menuSection = name }.padding(horizontal = 14.dp, vertical = 12.dp),
                                verticalAlignment = Alignment.CenterVertically) {
                                Box(Modifier.size(40.dp).clip(zRound(12.dp)).background(ZColor.Tile), contentAlignment = Alignment.Center) {
                                    Icon(icon, null, tint = ZColor.Ink, modifier = Modifier.size(20.dp))
                                }
                                Spacer(Modifier.width(14.dp))
                                // A long status, or large text, goes under the name so the name never breaks mid-word.
                                val under = status.first.length > 12 || androidx.compose.ui.platform.LocalDensity.current.fontScale >= 1.3f
                                Column(Modifier.weight(1f)) {
                                    Text(name, color = ZColor.Ink, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                                    if (under && status.first.isNotEmpty()) Text(status.first, color = if (status.second) ZColor.Ink else ZColor.Muted, fontSize = 13.sp,
                                        fontWeight = if (status.second) FontWeight.SemiBold else FontWeight.Normal)
                                }
                                if (!under && status.first.isNotEmpty()) Text(status.first, color = if (status.second) ZColor.Ink else ZColor.Muted, fontSize = 12.sp,
                                    fontWeight = if (status.second) FontWeight.SemiBold else FontWeight.Normal, maxLines = 1)
                                Icon(Icons.Rounded.ChevronRight, null, tint = ZColor.Muted, modifier = Modifier.size(20.dp))
                            }
                        }
                    }
                    }
                }
                val version = try { context.packageManager.getPackageInfo(context.packageName, 0).versionName } catch (_: Exception) { null }
                if (version != null) Text(stringResource(R.string.zelu_footer), color = ZColor.Muted, fontSize = 12.sp,
                    modifier = Modifier.align(Alignment.CenterHorizontally).padding(vertical = 18.dp))
            }
        }

            // A switch just changed: Undo instead of "Are you sure?".
            // Only when the switch really changed: a switch that needed a password or a screen lock first stays as it was.
            undo?.takeIf { (t, v) -> all.firstOrNull { it.title == t }?.on == v }?.let { (title, nowOn) ->
                LaunchedEffect(undo) { kotlinx.coroutines.delay(4000); undo = null }
                // The same Undo bar as Home's: ink bar, light bold "Undo" with a full tap area.
                Row(Modifier.align(Alignment.BottomCenter).padding(16.dp).fillMaxWidth().clip(zRound(14.dp))
                    .background(ZColor.Ink).padding(start = 16.dp, end = 6.dp, top = 4.dp, bottom = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(title + if (nowOn) " turned on" else " turned off", color = ZColor.Paper, fontSize = 13.sp, modifier = Modifier.weight(1f), maxLines = 2)
                    Text(stringResource(R.string.undo), color = ZColor.Paper, fontSize = 13.sp, fontWeight = FontWeight.Bold,
                        modifier = Modifier.clip(zRound(10.dp)).clickable {
                            all.firstOrNull { it.title == title && it.on != null }?.act()
                            undo = null
                        }.padding(horizontal = 14.dp, vertical = 12.dp))
                }
            }
        }

        // Choices rise from the bottom, like every newer choice in the app.
        if (leadPick) ZSheet(onDismiss = { leadPick = false }) {
            val cur = NotifyPrefs.leadIndex(context)
            Column(Modifier.fillMaxWidth().padding(vertical = 10.dp)) {
                Text(stringResource(R.string.remind_me), color = ZColor.Ink, fontSize = 18.sp, fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.padding(horizontal = 20.dp, vertical = 10.dp))
                NotifyPrefs.LEAD_PRESETS.forEachIndexed { i, (label, _) ->
                    Row(Modifier.fillMaxWidth().choice(i == cur) { NotifyPrefs.setLeadIndex(context, i); leadPick = false; tick++ }
                        .padding(horizontal = 20.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text(label, color = ZColor.Ink, fontSize = 15.sp, fontWeight = if (i == cur) FontWeight.SemiBold else FontWeight.Normal,
                            modifier = Modifier.weight(1f))
                        if (i == cur) ZGlyph("✓", color = ZColor.Accent, fontWeight = FontWeight.SemiBold, modifier = Unspoken)
                    }
                }
            }
        }

        if (heroPick) ZSheet(onDismiss = { heroPick = false }) {
            Column(Modifier.fillMaxWidth().padding(bottom = 8.dp).padding(vertical = 10.dp)) {
                Text("Home chart", color = ZColor.Ink, fontSize = 18.sp, fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.padding(horizontal = 20.dp, vertical = 10.dp))
                HeroStyle.options.forEach { (key, label) ->
                    Row(Modifier.fillMaxWidth().choice(key == HeroStyle.key) {
                        HeroStyle.set(context, key); heroPick = false; tick++
                    }.padding(horizontal = 20.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text(label, color = ZColor.Ink, fontSize = 15.sp, fontWeight = if (key == HeroStyle.key) FontWeight.SemiBold else FontWeight.Normal,
                            modifier = Modifier.weight(1f))
                        if (key == HeroStyle.key) ZGlyph("✓", color = ZColor.Accent, fontWeight = FontWeight.SemiBold, modifier = Unspoken)
                    }
                }
            }
        }
        if (startPick) ZSheet(onDismiss = { startPick = false }) {
            Column(Modifier.fillMaxWidth().padding(bottom = 8.dp).padding(vertical = 10.dp)) {
                Text(stringResource(R.string.open_zelu_on), color = ZColor.Ink, fontSize = 18.sp, fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.padding(horizontal = 20.dp, vertical = 10.dp))
                START_PAGES.forEach { (key, label) ->
                    Row(Modifier.fillMaxWidth().choice(key == startNow) {
                        ui.edit().putString("start", key).apply(); startPick = false; tick++
                    }.padding(horizontal = 20.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text(label, color = ZColor.Ink, fontSize = 15.sp, fontWeight = if (key == startNow) FontWeight.SemiBold else FontWeight.Normal,
                            modifier = Modifier.weight(1f))
                        if (key == startNow) ZGlyph("✓", color = ZColor.Accent, fontWeight = FontWeight.SemiBold, modifier = Unspoken)
                    }
                }
            }
        }
    }
}

// A heading and its rows on one card. moreOpen is null when the group has nothing under "More options".
@Composable
private fun MenuGroup(title: String?, items: List<Entry>, showSection: Boolean = false, moreOpen: Boolean? = null, onMore: () -> Unit = {},
                      onRun: (Entry) -> Unit) {
    if (title != null) Text(title, color = if (title == ATTENTION) ZColor.Ink else ZColor.Muted, fontSize = 13.sp,
        fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(start = 6.dp, top = 24.dp, bottom = 8.dp))
    Column(Modifier.fillMaxWidth().zCard(zRound(20.dp), outline = true)) {
        items.forEachIndexed { i, e ->
            if (i > 0) RowDivider()
            EntryRow(e, showSection, onRun)
        }
        if (moreOpen != null) {
            RowDivider()
            Row(Modifier.fillMaxWidth().clickable { onMore() }.padding(horizontal = 16.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(if (moreOpen) "Fewer options" else "More options", color = ZColor.Accent, fontSize = 14.sp, fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.weight(1f))
                Icon(if (moreOpen) Icons.Rounded.KeyboardArrowUp else Icons.Rounded.KeyboardArrowDown, null, tint = ZColor.Accent)
            }
        }
    }
}

@Composable
private fun RowDivider() {
    Box(Modifier.padding(start = 62.dp).fillMaxWidth().height(if (ZStyle.apple) 0.5.dp else 1.dp).background(ZColor.Line))
}

@Composable
private fun EntryRow(e: Entry, showSection: Boolean, onRun: (Entry) -> Unit) {
    val on = e.on
    Row(
        Modifier.fillMaxWidth()
            .then(if (on != null) Modifier.toggleable(value = on, role = Role.Switch) { onRun(e) } else Modifier.clickable { onRun(e) })
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(40.dp).clip(zRound(12.dp)).background(ZColor.Tile), contentAlignment = Alignment.Center) {
            Icon(e.icon, null, tint = if (e.tint == ZColor.Warn) ZColor.Warn else ZColor.Ink, modifier = Modifier.size(20.dp))
        }
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            if (showSection) Text(e.section, color = ZColor.Muted, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
            Row(verticalAlignment = Alignment.CenterVertically) {
                // A row that needs you gets a red dot, not only bold text.
                if (e.warn) { Box(Modifier.size(8.dp).clip(zRound(4.dp)).background(ZColor.Warn)); Spacer(Modifier.width(6.dp)) }
                Text(e.title, color = if (e.title == DANGER) ZColor.Warn else ZColor.Ink, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
            }
            // What the row does, under its title.
            if (e.sub.isNotBlank()) Text(e.sub.replaceFirstChar { it.uppercase() }, color = ZColor.Muted, fontSize = 13.sp, lineHeight = 17.sp)
            // A long value ("3 days, 1 day and on the day") sits under the title so the title never gets squeezed.
            if (e.value != null && e.value.length > 10) Text(e.value, color = if (e.warn) ZColor.Warn else ZColor.Accent, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
        }
        Spacer(Modifier.width(8.dp))
        if (e.value != null && e.value.length <= 10) {
            Text(e.value, color = if (e.warn) ZColor.Warn else ZColor.Muted, fontSize = 13.sp,
                fontWeight = if (e.warn) FontWeight.SemiBold else FontWeight.Normal, maxLines = 1)
            Spacer(Modifier.width(6.dp))
        }
        if (on != null) ZSwitch(on, null)
        else if (e.title !in ACTS_NOW && e.title != DANGER) Icon(Icons.Rounded.ChevronRight, null, tint = ZColor.Muted, modifier = Modifier.size(20.dp))
    }
}

// Short names for the shortcut tiles.
private fun shortName(e: Entry): String = when (e.title) {
    "Check for new payments" -> "Check now"
    "Back up now" -> "Back up"
    "Dark theme" -> if (e.on == true) "Dark on" else "Dark"
    "Theme colours" -> "Colours"
    "Linked accounts" -> "Accounts"
    "Export spending (CSV)" -> "Export"
    "Missed messages" -> "Missed"
    "Banks Zelu doesn't know" -> "New bank"
    "Export to Excel (CSV)" -> "Export"
    "Read older messages" -> "Older"
    "Payment alerts" -> "Alerts"
    "Bring back removed accounts" -> "Restore"
    else -> e.title
}

@Composable
private fun SmallButton(label: String, filled: Boolean, onClick: () -> Unit) {
    Box(Modifier.clip(zRound(12.dp)).background(if (filled) ZColor.Ink else ZColor.Card)
        .border(1.dp, if (filled) ZColor.Ink else ZColor.Line, zRound(12.dp))
        .clickable { onClick() }.padding(horizontal = 12.dp, vertical = 7.dp)) {
        Text(label, color = if (filled) ZColor.Paper else ZColor.Ink, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
    }
}

// The menu's icons in the same bright colours as the rest of the app; a warning keeps its red.
private fun menuTint(e: Entry): Color = if (e.tint == ZColor.Warn) ZColor.Warn else iconTint(e.icon)

private fun iconTint(icon: androidx.compose.ui.graphics.vector.ImageVector): Color {
    val violet = 0xFF8B5CF6 to 0xFFA78BFA; val blue = 0xFF3B82F6 to 0xFF60A5FA; val teal = 0xFF0D9488 to 0xFF2DD4BF
    val yellow = 0xFFEAB308 to 0xFFFACC15; val green = 0xFF22B455 to 0xFF3DD171; val pink = 0xFFEC4899 to 0xFFF472B6
    val amber = 0xFFF59E0B to 0xFFFBBF24; val cyan = 0xFF06B6D4 to 0xFF22D3EE; val orange = 0xFFFF6B1A to 0xFFFF8A3D
    val sky = 0xFF0EA5E9 to 0xFF7DD3FC; val indigo = 0xFF6366F1 to 0xFF818CF8; val red = 0xFFE5484D to 0xFFFF6369
    val magenta = 0xFFC026D3 to 0xFFE879F9; val slate = 0xFF64748B to 0xFF94A3B8
    val (light, dark) = when (icon) {
        Icons.Rounded.AccountBalanceWallet, Icons.Rounded.Category -> violet
        Icons.Rounded.AccountBalance, Icons.Rounded.Restore, Icons.Rounded.Email, Icons.Rounded.Sync -> blue
        Icons.Rounded.Sms, Icons.AutoMirrored.Rounded.FactCheck, Icons.Rounded.FileDownload -> teal
        Icons.Rounded.Notifications, Icons.Rounded.NotificationsActive, Icons.Rounded.Alarm -> yellow
        Icons.Rounded.Security, Icons.Rounded.Savings, Icons.AutoMirrored.Rounded.ShowChart, Icons.Rounded.Fingerprint, Icons.Rounded.PrivacyTip -> green
        Icons.Rounded.Palette, Icons.Rounded.PieChart -> pink
        Icons.Rounded.Lightbulb, Icons.Rounded.SupportAgent, Icons.Rounded.VpnKey, Icons.Rounded.Speed -> amber
        Icons.Rounded.Today, Icons.Rounded.ViewWeek, Icons.Rounded.Assessment -> cyan
        Icons.Rounded.DateRange, Icons.Rounded.Home, Icons.Rounded.Timer, Icons.Rounded.History -> orange
        Icons.Rounded.CloudUpload, Icons.Rounded.Backup, Icons.Rounded.CloudDownload -> sky
        Icons.Rounded.DarkMode, Icons.Rounded.AddBusiness, Icons.Rounded.MarkEmailUnread -> indigo
        Icons.Rounded.DeleteForever, Icons.Rounded.BugReport, Icons.Rounded.NotificationsOff -> red
        Icons.Rounded.Science, Icons.Rounded.AddAlert, Icons.Rounded.Replay -> magenta
        else -> slate
    }
    return Color(if (ZTheme.dark) dark else light)
}
