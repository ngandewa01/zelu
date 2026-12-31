package com.koolicream.zelu

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext

/** Times Android's SMS question, to tell a "Don't allow" from a question it no longer shows. */
internal class SmsQuestion(private val ctx: android.content.Context) {
    private var before = false; private var at = 0L; private var unclear = false
    private fun may(): Boolean = generateSequence(ctx) { (it as? android.content.ContextWrapper)?.baseContext }.filterIsInstance<android.app.Activity>().firstOrNull()
        ?.let { androidx.core.app.ActivityCompat.shouldShowRequestPermissionRationale(it, android.Manifest.permission.READ_SMS) } ?: false
    fun asked() { before = may(); at = android.os.SystemClock.elapsedRealtime() }
    private fun took() = android.os.SystemClock.elapsedRealtime() - at
    /** An answer that says neither yes nor "I may ask again": the box was closed, or never shown. */
    private fun <T> judged(judge: (after: Boolean, again: Boolean) -> T): T { val after = may(); return judge(after, unclear).also { unclear = !before && !after } }
    fun refused(): SmsRefusal = judged { after, again -> smsRefusal(before, after, took(), again) }
    fun wasShown(): Boolean = judged { after, again -> smsWasAsked(before, after, took(), again) }
}

/** Shows Android's SMS question. After a "Don't allow" nothing more happens; only when Android no longer asks does it open Zelu's settings page. */
@Composable internal fun rememberSmsAsk(s: AppState): () -> Unit {
    val ctx = LocalContext.current; val question = remember(ctx) { SmsQuestion(ctx) }
    val ask = androidx.activity.compose.rememberLauncherForActivityResult(
        androidx.activity.result.contract.ActivityResultContracts.RequestMultiplePermissions()) { res ->
        if (res.isNotEmpty() && res.values.all { it }) { s.smsOk = true; s.rescan() }
        else if (!question.wasShown()) runCatching { ctx.startActivity(android.content.Intent(android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
            android.net.Uri.fromParts("package", ctx.packageName, null)).addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)) }
    }
    return { question.asked(); ask.launch(arrayOf(android.Manifest.permission.READ_SMS, android.Manifest.permission.RECEIVE_SMS)) }
}
