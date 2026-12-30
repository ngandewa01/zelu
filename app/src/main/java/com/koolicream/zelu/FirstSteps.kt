package com.koolicream.zelu

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

// What first launch no longer asks: month start, a backup password and a name. Each is a small card on Home that goes
// once it is done or closed. Tapping one opens the same page the Menu uses.
internal object SetupAsk {
    var open by mutableStateOf<String?>(null)
    private const val PREFS = "zelu_setup"
    fun closed(c: android.content.Context, k: String) = c.getSharedPreferences(PREFS, 0).getBoolean(k, false)
    fun close(c: android.content.Context, k: String) { c.getSharedPreferences(PREFS, 0).edit().putBoolean(k, true).apply() }
}

@Composable internal fun SetupCards() {
    val ctx = LocalContext.current
    if (Demo.on) return
    var tick by remember { mutableIntStateOf(0) }
    LaunchedEffect(SetupAsk.open) { tick++ }
    val items = remember(tick, MonthCycle.rule) { buildList {
        if (!MonthCycle.rule.payday && !SetupAsk.closed(ctx, "month")) add(Triple("month", R.string.setup_month_t, R.string.setup_month_s))
        if (!Backup.hasPassword(ctx) && !SetupAsk.closed(ctx, "backup")) add(Triple("backup", R.string.setup_backup_t, R.string.setup_backup_s))
        if (Profile.needsAsk(ctx)) add(Triple("name", R.string.setup_name_t, R.string.setup_name_s))
    } }
    // One setup card at a time, borderless like the rest of Home, so the money stays near the top.
    items.take(1).forEach { (k, t, s) ->
        Row(Modifier.fillMaxWidth().padding(bottom = 8.dp).zCard(zRound(20.dp)).clickable {
                if (k == "month") SetupAsk.close(ctx, k)
                SetupAsk.open = k
            }.padding(start = 16.dp, top = 4.dp, bottom = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f).padding(vertical = 8.dp)) {
                Text(stringResource(t), color = ZColor.Ink, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                Text(stringResource(s), color = ZColor.Muted, fontSize = 13.sp)
            }
            Text(stringResource(R.string.setup_set), color = ZColor.Ink, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
            Box(Modifier.size(48.dp).clip(zRound(24.dp)).clickable {
                    if (k == "name") Profile.markAsked(ctx) else SetupAsk.close(ctx, k); tick++
                }.spoken(stringResource(R.string.close)), contentAlignment = Alignment.Center) {
                ZGlyph("✕", color = ZColor.Muted, fontSize = 14.sp)
            }
        }
    }
}
