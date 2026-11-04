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
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AccountBalance
import androidx.compose.material.icons.rounded.AccountBalanceWallet
import androidx.compose.material.icons.rounded.Category
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.CloudUpload
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.Email
import androidx.compose.material.icons.rounded.FileDownload
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material.icons.rounded.Lightbulb
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.Restore
import androidx.compose.material.icons.rounded.Savings
import androidx.compose.material3.Icon
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties

// The menu fits on one screen: a search that forgives typos, what needs fixing (or "All good"), one suggestion made
// from your own data, four shortcuts learned from what you use, and seven topics with their status. A topic opens its
// own short page. Every row does its job directly; switches change in place and can be undone.
@Composable
internal fun MenuDialog(s: AppState, v: Filtered) {
    if (s.menuOpen) Dialog(onDismissRequest = { if (s.menuSection != null) s.menuSection = null else s.menuOpen = false },
        properties = DialogProperties(usePlatformDefaultWidth = false)) {
        MenuPage(s, v)
    }
}

// One row of the menu. on is set for a switch; more rows stay under "More options" until opened or searched for.
internal class Entry(
    val section: String, val title: String, val sub: String, val icon: ImageVector, val tint: Color,
    val words: String = "", val on: Boolean? = null, val more: Boolean = false, val button: String? = null,
    val value: String? = null, val warn: Boolean = false, val act: () -> Unit,
)

// What you use in the menu (for the shortcuts) and the suggestions you said no to. Kept on this phone.
internal object MenuUse {
    private fun sp(c: android.content.Context) = c.getSharedPreferences("zelu_menu", android.content.Context.MODE_PRIVATE)
    fun note(c: android.content.Context, key: String) { val p = sp(c); p.edit().putInt("use.$key", p.getInt("use.$key", 0) + 1).apply() }
    fun count(c: android.content.Context, key: String) = sp(c).getInt("use.$key", 0)
    fun dismissed(c: android.content.Context, id: String) = sp(c).getBoolean("no.$id", false)
    fun dismiss(c: android.content.Context, id: String) = sp(c).edit().putBoolean("no.$id", true).apply()
}

// One suggestion made from your own data, with a button that does it.
internal class Suggestion(val id: String, val title: String, val sub: String, val button: String, val act: () -> Unit)

internal const val ATTENTION = "Needs attention"
internal const val MONEY = "Money"
internal const val ACCOUNTS = "Accounts"
internal const val MESSAGES = "Bank messages"
internal const val ALERTS = "Alerts"
internal const val BACKUP = "Backup and privacy"
internal const val LOOK = "Look"
internal const val HELP = "Help"
internal val START_PAGES = listOf("ledger" to "Home", "spend" to "Spend", "payees" to "Payees", "dues" to "Dues")

// A heading and its rows on one card. moreOpen is null when the group has nothing under "More options".
@Composable
internal fun MenuGroup(title: String?, items: List<Entry>, showSection: Boolean = false, moreOpen: Boolean? = null, onMore: () -> Unit = {},
                      onRun: (Entry) -> Unit) {
    if (title != null) Text(title.uppercase(), color = if (title == ATTENTION) ZColor.Warn else ZColor.Muted, fontSize = 12.sp,
        fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(start = 6.dp, top = 18.dp, bottom = 8.dp))
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(ZColor.Card).border(1.dp, ZColor.Line, RoundedCornerShape(18.dp))) {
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
internal fun RowDivider() {
    Box(Modifier.padding(start = 62.dp).fillMaxWidth().height(1.dp).background(ZColor.Line))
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
        Box(Modifier.size(38.dp).clip(CircleShape).background(ZColor.Tile), contentAlignment = Alignment.Center) {
            Icon(e.icon, null, tint = menuTint(e), modifier = Modifier.size(21.dp))
        }
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            if (showSection) Text(e.section.uppercase(), color = ZColor.Muted, fontSize = 10.sp, fontWeight = FontWeight.SemiBold)
            Text(e.title, color = ZColor.Ink, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
        }
        Spacer(Modifier.width(8.dp))
        if (e.value != null) {
            Text(e.value, color = if (e.warn) ZColor.Warn else ZColor.Muted, fontSize = 13.sp,
                fontWeight = if (e.warn) FontWeight.SemiBold else FontWeight.Normal, maxLines = 1)
            Spacer(Modifier.width(6.dp))
        }
        if (on != null) Switch(checked = on, onCheckedChange = null, colors = SwitchDefaults.colors(
            checkedThumbColor = ZColor.AccentInk, checkedTrackColor = ZColor.Accent, checkedBorderColor = ZColor.Accent,
            uncheckedThumbColor = ZColor.Muted, uncheckedTrackColor = ZColor.Paper, uncheckedBorderColor = ZColor.Line,
        ))
        else Icon(Icons.Rounded.ChevronRight, null, tint = ZColor.Muted, modifier = Modifier.size(20.dp))
    }
}

// Short names for the shortcut tiles.
internal fun shortName(e: Entry): String = when (e.title) {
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
internal fun SmallButton(label: String, filled: Boolean, onClick: () -> Unit) {
    Box(Modifier.clip(RoundedCornerShape(12.dp)).background(if (filled) ZColor.Ink else ZColor.Card)
        .border(1.dp, if (filled) ZColor.Ink else ZColor.Line, RoundedCornerShape(12.dp))
        .clickable { onClick() }.padding(horizontal = 12.dp, vertical = 7.dp)) {
        Text(label, color = if (filled) ZColor.Paper else ZColor.Ink, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
    }
}

// The menu's icons in the same bright colours as the rest of the app; a warning keeps its red.
internal fun menuTint(e: Entry): Color = if (e.tint == ZColor.Warn) ZColor.Warn else iconTint(e.icon)

internal fun iconTint(icon: androidx.compose.ui.graphics.vector.ImageVector): Color {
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

// A short list to pick one from (how early to remind, which page Zelu opens on): the current one is ticked.
@Composable
internal fun ChoiceDialog(title: String, options: List<String>, selected: Int, onPick: (Int) -> Unit, onDismiss: () -> Unit) {
    Dialog(onDismissRequest = onDismiss) {
        Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(ZColor.Card).padding(vertical = 10.dp)) {
            Text(title, color = ZColor.Ink, fontSize = 18.sp, fontWeight = FontWeight.Bold,
                modifier = Modifier.padding(horizontal = 20.dp, vertical = 10.dp))
            options.forEachIndexed { i, label ->
                Row(Modifier.fillMaxWidth().choice(i == selected) { onPick(i) }
                    .padding(horizontal = 20.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(label, color = ZColor.Ink, fontSize = 15.sp, fontWeight = if (i == selected) FontWeight.Bold else FontWeight.Normal,
                        modifier = Modifier.weight(1f))
                    if (i == selected) Text("✓", color = ZColor.Accent, fontWeight = FontWeight.Bold, modifier = Unspoken)
                }
            }
        }
    }
}

// After a switch on the menu page changes: what changed, and Undo (instead of asking "Are you sure?" first).
@Composable
internal fun SwitchUndoBar(title: String, nowOn: Boolean, modifier: Modifier, onUndo: () -> Unit) {
    Row(modifier.padding(16.dp).fillMaxWidth().clip(RoundedCornerShape(14.dp))
        .background(ZColor.Ink).padding(horizontal = 16.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(title + if (nowOn) " turned on" else " turned off", color = ZColor.Paper, fontSize = 13.sp, modifier = Modifier.weight(1f))
        Text(stringResource(R.string.undo), color = ZColor.AmberInk, fontSize = 13.sp, fontWeight = FontWeight.Bold,
            modifier = Modifier.clip(RoundedCornerShape(8.dp)).clickable { onUndo() }.padding(horizontal = 8.dp, vertical = 4.dp))
    }
}
