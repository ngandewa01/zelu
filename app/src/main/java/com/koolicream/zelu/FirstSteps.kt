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

@Composable internal fun rememberSetupNotice(): Notice? {
    val ctx = LocalContext.current
    if (Demo.on) return null
    var tick by remember { mutableIntStateOf(0) }
    LaunchedEffect(SetupAsk.open) { tick++ }
    // One at a time, so the money stays near the top.
    val (k, text) = remember(tick, MonthCycle.rule) { when {
        !MonthCycle.rule.payday && !SetupAsk.closed(ctx, "month") -> "month" to "When does your month start, on payday or the 1st?"
        !Backup.hasPassword(ctx) && !SetupAsk.closed(ctx, "backup") -> "backup" to "Protect your data with a backup password"
        Profile.needsAsk(ctx) -> "name" to "What should Zelu call you?"
        else -> null
    } } ?: return null
    return Notice(when (k) { "month" -> LineIcons.CALENDAR; "backup" -> LineIcons.LOCK; else -> LineIcons.PERSON }, text, "Set", { if (k == "month") SetupAsk.close(ctx, k); SetupAsk.open = k },
        "Not now", { if (k == "name") Profile.markAsked(ctx) else SetupAsk.close(ctx, k); tick++ })
}
