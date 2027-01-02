package com.koolicream.zelu

import android.content.Context
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.ActivityResultLauncher
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.google.android.play.core.appupdate.AppUpdateInfo
import com.google.android.play.core.appupdate.AppUpdateManager
import com.google.android.play.core.appupdate.AppUpdateManagerFactory
import com.google.android.play.core.appupdate.AppUpdateOptions
import com.google.android.play.core.install.InstallStateUpdatedListener
import com.google.android.play.core.install.model.AppUpdateType
import com.google.android.play.core.install.model.UpdateAvailability

// Google Play's "flexible" in-app update: Update downloads the new Zelu in the background while Zelu stays in use; once it is in,
// Restart installs it. Only copies installed from Play see it; anywhere else Play reports no update and nothing shows.
//
// One owner for the whole app (AppUpdates): Play's listener, the download's progress and the stage live as long as Zelu runs, so
// leaving a screen loses nothing. The offer ("New version of Zelu") is the one line above the bills; the download and Restart show
// in one quiet line at the top of every tab (UpdateLine).

/** Where an update stands, whichever screen is open. */
internal enum class UpdateStage { NONE, OFFER, DOWNLOADING, READY }
internal data class UpdateState(val stage: UpdateStage = UpdateStage.NONE, val version: Int = 0, val progress: Float = 0f)

/** How Play's answers move an update on. Apart from Play itself, so it can be checked without a phone. */
internal object UpdateFlow {
    // Play's install states (InstallStatus), as numbers.
    const val UNKNOWN = 0; const val PENDING = 1; const val DOWNLOADING = 2; const val INSTALLING = 3; const val INSTALLED = 4
    const val FAILED = 5; const val CANCELED = 6; const val DOWNLOADED = 11

    private fun share(bytes: Long, total: Long): Float? = if (total > 0) (bytes.toFloat() / total).coerceIn(0f, 1f) else null

    /** Play's answer when asked (after the start, on coming back to Zelu): a download running or done shows as that, and is never offered again. */
    fun onInfo(s: UpdateState, status: Int, available: Boolean, flexible: Boolean, version: Int, bytes: Long, total: Long): UpdateState = when (status) {
        DOWNLOADED -> UpdateState(UpdateStage.READY, version, 1f)
        PENDING, DOWNLOADING -> UpdateState(UpdateStage.DOWNLOADING, version, share(bytes, total) ?: if (s.stage == UpdateStage.DOWNLOADING) s.progress else 0f)
        INSTALLING -> s
        else -> if (available && flexible) UpdateState(UpdateStage.OFFER, version) else UpdateState()
    }

    /** Play's listener, while a download runs. */
    fun onState(s: UpdateState, status: Int, bytes: Long, total: Long): UpdateState = when (status) {
        PENDING, DOWNLOADING -> s.copy(stage = UpdateStage.DOWNLOADING, progress = share(bytes, total) ?: s.progress)
        DOWNLOADED -> s.copy(stage = UpdateStage.READY, progress = 1f)
        FAILED, CANCELED -> if (s.version > 0) UpdateState(UpdateStage.OFFER, s.version) else UpdateState()
        INSTALLED -> UpdateState()
        else -> s
    }

    /** Update pressed: it shows as downloading at once, so it can't be pressed twice. */
    fun onStart(s: UpdateState): UpdateState = if (s.stage == UpdateStage.OFFER) s.copy(stage = UpdateStage.DOWNLOADING, progress = 0f) else s
    /** No on Play's sheet, before anything came down: offered again. */
    fun onDeclined(s: UpdateState): UpdateState = if (s.stage == UpdateStage.DOWNLOADING && s.progress == 0f) UpdateState(UpdateStage.OFFER, s.version) else s
    fun canStart(s: UpdateState) = s.stage == UpdateStage.OFFER

    /** The words of the line at the top of the tabs, or null when there is no download to speak of. */
    fun line(s: UpdateState): String? = when (s.stage) {
        UpdateStage.DOWNLOADING -> "Downloading update" + if (s.progress > 0f) ", ${(s.progress * 100).toInt()}%" else "…"
        UpdateStage.READY -> "Update ready"
        else -> null
    }
}

/** The app's one keeper of the update (see the note at the top). */
internal object AppUpdates {
    var state by mutableStateOf(UpdateState())
        private set
    private var manager: AppUpdateManager? = null
    private var info: AppUpdateInfo? = null
    private val listener = InstallStateUpdatedListener { st -> PerfProbe.mark("updateNotice.state ${st.installStatus()} ${st.bytesDownloaded()}"); state = UpdateFlow.onState(state, st.installStatus(), st.bytesDownloaded(), st.totalBytesToDownload()) }
    private val main by lazy { android.os.Handler(android.os.Looper.getMainLooper()) }
    private val quietInstall = Runnable { if (state.stage == UpdateStage.READY) runCatching { manager?.completeUpdate() } }

    /** Once per run of Zelu, after Home is up: listens to Play and asks where an update stands. */
    fun attach(c: Context) {
        if (manager != null) return
        // TEST BRANCH ONLY: with files/qa_fake_update present, Play's own test double stands in ("dl": a download already running at
        // 42%, "ready": downloaded, anything else: an update offered, whose Update plays a 12 s download).
        val fake = java.io.File(c.filesDir, "qa_fake_update").takeIf { it.exists() }?.readText()?.trim()
        PerfProbe.mark("updateNotice.listen fake=$fake")
        if (fake == "dl") { qaHeld = true; manager = QaFakeDownload.make(c); state = UpdateState(UpdateStage.DOWNLOADING, 99999, 0.42f); return }
        if (fake == "ready") { qaHeld = true; manager = QaFakeDownload.make(c); state = UpdateState(UpdateStage.READY, 99999, 1f); return }
        manager = runCatching { (if (fake != null) QaFakeDownload.make(c) else AppUpdateManagerFactory.create(c.applicationContext ?: c)).also { it.registerListener(listener) } }.getOrNull()
        check()
    }

    /** Asks Play where the update stands: after the start, and on every return to Zelu (as from Play's own sheet). */
    private var qaHeld = false
    fun check() {
        if (qaHeld) return
        val m = manager ?: return
        runCatching {
            m.appUpdateInfo.addOnSuccessListener { i ->
                info = i
                state = UpdateFlow.onInfo(state, i.installStatus(), i.updateAvailability() == UpdateAvailability.UPDATE_AVAILABLE,
                    i.isUpdateTypeAllowed(AppUpdateType.FLEXIBLE), i.availableVersionCode(), i.bytesDownloaded(), i.totalBytesToDownload())
            }
        }
    }

    fun start(launcher: ActivityResultLauncher<IntentSenderRequest>) {
        val m = manager ?: return; val i = info ?: return
        if (!UpdateFlow.canStart(state)) return
        runCatching { m.startUpdateFlowForResult(i, launcher, AppUpdateOptions.newBuilder(AppUpdateType.FLEXIBLE).build()); state = UpdateFlow.onStart(state) }
            .onFailure { PerfProbe.mark("updateNotice.startFailed $it") }
        PerfProbe.mark("updateNotice.updateTapped")
        (m as? com.google.android.play.core.appupdate.testing.FakeAppUpdateManager)?.let { f -> QaFakeDownload.play(f) }
    }
    fun declined() { state = UpdateFlow.onDeclined(state) }
    /** Restart pressed: Play installs the new Zelu and opens it again. */
    fun restart() { if (state.stage == UpdateStage.READY) runCatching { manager?.completeUpdate() } }

    /** Zelu left with the update in: Play installs it quietly, unless Zelu comes back first (a picker or a share sheet is only a moment). */
    fun onBackground() { main.removeCallbacks(quietInstall); if (state.stage == UpdateStage.READY) main.postDelayed(quietInstall, 30_000L) }
    fun onForeground() { main.removeCallbacks(quietInstall) }
}

/** The offer, for the one line above the bills. Later hides it until the next version comes out. */
@Composable internal fun rememberUpdateNotice(): Notice? {
    val ctx = LocalContext.current
    val prefs = remember { ctx.getSharedPreferences("zelu_hints", Context.MODE_PRIVATE) }
    var hiddenFor by remember { mutableIntStateOf(prefs.getInt("update_hidden", -1)) }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.StartIntentSenderForResult()) { r ->
        if (r.resultCode != android.app.Activity.RESULT_OK) AppUpdates.declined()
    }
    val st = AppUpdates.state
    if (st.stage != UpdateStage.OFFER || hiddenFor == st.version) return null
    return Notice(LineIcons.DOWNLOAD, "New version of Zelu", "Update", { AppUpdates.start(launcher) },
        "Later", { hiddenFor = st.version; prefs.edit().putInt("update_hidden", hiddenFor).apply() })
}

/** The download, then Restart, in one quiet line at the top of every tab: the same line everywhere, only while there is one. */
@Composable internal fun UpdateLine(modifier: Modifier = Modifier) {
    val st = AppUpdates.state
    val words = UpdateFlow.line(st) ?: return
    val c = Look.colors
    val ready = st.stage == UpdateStage.READY
    val shown by animateFloatAsState(st.progress, tween(240, easing = Look.easeOut), label = "update")
    Row(modifier.fillMaxWidth().padding(bottom = 12.dp).testTag("update-line").raised(RoundedCornerShape(20.dp), c.low, c.card)
        .heightIn(min = 44.dp).padding(start = 16.dp, end = if (ready) 8.dp else 16.dp, top = 4.dp, bottom = 4.dp),
        Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
        LineIcon(if (ready) LineIcons.CHECK else LineIcons.DOWNLOAD, c.ink, size = 20.dp)
        Column(Modifier.weight(1f), Arrangement.spacedBy(6.dp)) {
            Text(words, color = c.ink2, style = Look.text(14f), maxLines = 1)
            if (!ready) Box(Modifier.fillMaxWidth().height(3.dp).clip(RoundedCornerShape(2.dp)).background(c.chip)) {
                Box(Modifier.fillMaxWidth(shown).height(3.dp).clip(RoundedCornerShape(2.dp)).background(c.ink))
            }
        }
        if (ready) SmallButton("Restart", Fill.TINT) { AppUpdates.restart() }
    }
}

/** TEST BRANCH ONLY: Play's FakeAppUpdateManager ("dl" and "ready" only hold the line still, for pictures), and the user saying yes on Play's sheet, then a 50 MB download in 48 steps over 12 s, then ready. */
internal object QaFakeDownload {
    fun make(c: Context): com.google.android.play.core.appupdate.testing.FakeAppUpdateManager =
        com.google.android.play.core.appupdate.testing.FakeAppUpdateManager(c.applicationContext ?: c).apply { setUpdateAvailable(99999) }
    fun play(f: com.google.android.play.core.appupdate.testing.FakeAppUpdateManager) {
        val h = android.os.Handler(android.os.Looper.getMainLooper()); val total = 50_000_000L
        h.postDelayed({ runCatching { f.userAcceptsUpdate(); f.downloadStarts(); f.setTotalBytesToDownload(total) }.onFailure { PerfProbe.mark("fake.fail $it") } }, 400)
        for (i in 1..48) h.postDelayed({ runCatching { f.setBytesDownloaded(total * i / 48) } }, 400L + i * 250L)
        h.postDelayed({ runCatching { f.downloadCompletes() }.onFailure { PerfProbe.mark("fake.fail $it") } }, 400L + 49 * 250L)
    }
}
