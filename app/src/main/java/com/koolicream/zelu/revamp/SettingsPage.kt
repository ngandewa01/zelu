package com.koolicream.zelu

// Settings, as in the design: a back button, your name with when your month starts, then one white card of plain rows.
// Each row opens the screen that already does that job. "More settings" keeps the old menu's other parts within reach
// (alerts, help, reading messages again and the rest), so nothing is lost.

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics

@Composable internal fun SettingsPage(s: AppState) {
    val ctx = LocalContext.current
    fun close() { s.settingsOpen = false }
    var calc by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf(false) }
    fun go(f: () -> Unit) { close(); f() }
    val rows: List<Triple<String, String, () -> Unit>> = listOf(
        Triple(LineIcons.CARD, "Accounts and cards") { go { s.stage = Stage.ACCOUNTS } },
        Triple(LineIcons.CALENDAR, "Month starts on") { go { s.monthCycleOpen = true } },
        Triple(LineIcons.TREND, "Budget and limits") { go { s.budgetsOpen = true } },
        Triple(LineIcons.TAG, "Categories") { go { s.catsOpen = true } },
        Triple(LineIcons.PENCIL, "Theme") { go { s.themeOpen = true } },
        Triple(LineIcons.SMS, "Read SMS") { go { s.menuSection = "Bank messages"; s.menuOpen = true } },
        Triple(LineIcons.FILE, "Backup and export") { go { s.menuSection = "Backup and privacy"; s.menuOpen = true } },
        Triple(LineIcons.SHIELD, "Privacy") { go { s.privacyOpen = true } },
    )
    Dialog({ close() }, DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
        PageWindow()
        if (calc) CalculatorDialog { calc = false }
        Column(Modifier.fillMaxSize().zPage().statusBarsPadding().padBarGap().padding(horizontal = 16.dp)) {
            Row(Modifier.fillMaxWidth().heightIn(min = 64.dp), verticalAlignment = Alignment.CenterVertically) {
                RoundButton(LineIcons.LEFT, "Back") { close() }
                Text("Settings", color = Look.colors.ink, style = Look.text(21f, FontWeight.SemiBold, Look.fonts.title), modifier = Modifier.padding(start = 12.dp).semantics { heading() })
            }
            Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(top = 8.dp, bottom = 24.dp)) {
                val name = Profile.name(ctx)
                Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(ZColor.Card).padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(44.dp).clip(CircleShape).background(ZColor.Tile), contentAlignment = Alignment.Center) {
                        if (name.isNotBlank()) Text(name.take(1).uppercase(), color = ZColor.Ink, fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
                        else LineIcon(LineIcons.PERSON, Look.colors.ink)
                    }
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text(name.ifBlank { "You" }, color = ZColor.Ink, fontSize = 16.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(MonthCycle.describe(), color = ZColor.Muted, fontSize = 13.sp, maxLines = 2)
                    }
                }
                Spacer(Modifier.height(12.dp))
                Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(ZColor.Card)) {
                    rows.forEachIndexed { i, (ic, label, act) ->
                        if (i > 0) HorizontalDivider(color = ZColor.Line, thickness = 1.dp, modifier = Modifier.padding(start = 52.dp, end = 16.dp))
                        SetRow(ic, label, onClick = act)
                    }
                }
                Spacer(Modifier.height(12.dp))
                Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(ZColor.Card)) {
                    SetRow(LineIcons.PLUS, "Calculator") { calc = true }
                    HorizontalDivider(color = ZColor.Line, thickness = 1.dp, modifier = Modifier.padding(start = 52.dp, end = 16.dp))
                    SetRow(LineIcons.LIST, "More settings", dot = s.missedCount > s.missedSeen) { go { s.menuSection = null; s.menuOpen = true } }
                }
                Text("Everything stays on this phone.", color = ZColor.Muted, fontSize = 13.sp, modifier = Modifier.fillMaxWidth().padding(top = 24.dp),
                    textAlign = androidx.compose.ui.text.style.TextAlign.Center)
            }
        }
    }
}

@Composable private fun SetRow(ic: String, label: String, dot: Boolean = false, onClick: () -> Unit) =
    Row(Modifier.fillMaxWidth().heightIn(min = 56.dp).clickable(role = Role.Button, onClick = onClick).padding(horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically) {
        LineIcon(ic, Look.colors.ink)
        Spacer(Modifier.width(12.dp))
        Text(label, color = Look.colors.ink, style = Look.text(15f, FontWeight.Medium), modifier = Modifier.weight(1f).padding(vertical = 8.dp))
        if (dot) Box(Modifier.padding(end = 8.dp).size(8.dp).clip(CircleShape).background(ZColor.Warn))
        LineIcon(LineIcons.RIGHT, Look.colors.ink3, size = 16.dp)
    }
