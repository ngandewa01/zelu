package com.koolicream.zelu

import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext

/** Shows Android's SMS permission prompt; if Android won't show it any more, opens Zelu's settings page. */
@Composable internal fun rememberSmsAsk(s: AppState): () -> Unit {
    val ctx = LocalContext.current
    val ask = androidx.activity.compose.rememberLauncherForActivityResult(
        androidx.activity.result.contract.ActivityResultContracts.RequestMultiplePermissions()) { res ->
        if (res.isNotEmpty() && res.values.all { it }) { s.smsOk = true; s.rescan() }
        else runCatching { ctx.startActivity(android.content.Intent(android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
            android.net.Uri.fromParts("package", ctx.packageName, null)).addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)) }
    }
    return { ask.launch(arrayOf(android.Manifest.permission.READ_SMS, android.Manifest.permission.RECEIVE_SMS)) }
}
