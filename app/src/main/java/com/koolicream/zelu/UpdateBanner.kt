package com.koolicream.zelu

import android.content.Context
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.google.android.play.core.appupdate.AppUpdateInfo
import com.google.android.play.core.appupdate.AppUpdateManagerFactory
import com.google.android.play.core.appupdate.AppUpdateOptions
import com.google.android.play.core.install.InstallStateUpdatedListener
import com.google.android.play.core.install.model.AppUpdateType
import com.google.android.play.core.install.model.InstallStatus
import com.google.android.play.core.install.model.UpdateAvailability

// A banner at the top of Home when Google Play has a newer Zelu. Update downloads it in the background (Play's
// "flexible" in-app update); when it is ready, Restart installs it. ✕ hides it until the next version comes out.
// Only copies installed from Play see it; anywhere else Play reports no update and nothing shows.
@Composable internal fun rememberUpdateNotice(): Notice? {
    val ctx = LocalContext.current
    // TEST BRANCH ONLY: with files/qa_fake_update present, Play's own test double stands in and plays a 12 s download.
    val fake = remember { java.io.File(ctx.filesDir, "qa_fake_update").exists() }
    val manager = remember { if (fake) com.google.android.play.core.appupdate.testing.FakeAppUpdateManager(ctx).apply { setUpdateAvailable(99999) } else AppUpdateManagerFactory.create(ctx) }
    androidx.compose.runtime.SideEffect { PerfProbe.mark("updateNotice.composed") }
    val prefs = remember { ctx.getSharedPreferences("zelu_hints", Context.MODE_PRIVATE) }
    var info by remember { mutableStateOf<AppUpdateInfo?>(null) }
    var stage by remember { mutableIntStateOf(0) }          // 0 offer, 1 downloading, 2 ready
    var progress by remember { mutableFloatStateOf(0f) }
    var hiddenFor by remember { mutableIntStateOf(prefs.getInt("update_hidden", -1)) }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.StartIntentSenderForResult()) { r ->
        if (r.resultCode != android.app.Activity.RESULT_OK) stage = 0
    }
    DisposableEffect(Unit) {
        val listener = InstallStateUpdatedListener { st ->
            PerfProbe.mark("updateNotice.state ${st.installStatus()} ${st.bytesDownloaded()}")
            when (st.installStatus()) {
                InstallStatus.DOWNLOADING -> { stage = 1; if (st.totalBytesToDownload() > 0) progress = st.bytesDownloaded().toFloat() / st.totalBytesToDownload() }
                InstallStatus.DOWNLOADED -> stage = 2
                InstallStatus.FAILED, InstallStatus.CANCELED -> stage = 0
                else -> {}
            }
        }
        manager.registerListener(listener)
        manager.appUpdateInfo.addOnSuccessListener { i ->
            if (i.installStatus() == InstallStatus.DOWNLOADED) { info = i; stage = 2 }
            else if (i.updateAvailability() == UpdateAvailability.UPDATE_AVAILABLE && i.isUpdateTypeAllowed(AppUpdateType.FLEXIBLE)) info = i
        }
        PerfProbe.mark("updateNotice.listen")
        onDispose { PerfProbe.mark("updateNotice.disposed(listener removed)"); manager.unregisterListener(listener) }
    }
    val i = info ?: return null
    if (stage == 0 && hiddenFor == i.availableVersionCode()) return null
    return when (stage) {
        1 -> Notice(LineIcons.DOWN, "Downloading update" + (if (progress > 0) ", ${(progress * 100).toInt()}%" else "…"), null, {})
        2 -> Notice(LineIcons.CHECK, "Update ready, restart to finish", "Restart", { manager.completeUpdate() })
        else -> Notice(LineIcons.DOWN, "New version of Zelu", "Update", {
            runCatching { manager.startUpdateFlowForResult(i, launcher, AppUpdateOptions.newBuilder(AppUpdateType.FLEXIBLE).build()); stage = 1 }
                .onFailure { PerfProbe.mark("updateNotice.startFailed $it") }
            PerfProbe.mark("updateNotice.updateTapped")
            (manager as? com.google.android.play.core.appupdate.testing.FakeAppUpdateManager)?.let { f -> QaFakeDownload.play(f) }
        }, "Later", { hiddenFor = i.availableVersionCode(); prefs.edit().putInt("update_hidden", hiddenFor).apply() })
    }
}

/** TEST BRANCH ONLY: the user says yes on Play's sheet, then a 50 MB download in 48 steps over 12 s, then ready. */
internal object QaFakeDownload {
    fun play(f: com.google.android.play.core.appupdate.testing.FakeAppUpdateManager) {
        val h = android.os.Handler(android.os.Looper.getMainLooper()); val total = 50_000_000L
        h.postDelayed({ runCatching { f.userAcceptsUpdate(); f.downloadStarts(); f.setTotalBytesToDownload(total) }.onFailure { PerfProbe.mark("fake.fail $it") } }, 400)
        for (i in 1..48) h.postDelayed({ runCatching { f.setBytesDownloaded(total * i / 48) } }, 400L + i * 250L)
        h.postDelayed({ runCatching { f.downloadCompletes() }.onFailure { PerfProbe.mark("fake.fail $it") } }, 400L + 49 * 250L)
    }
}
