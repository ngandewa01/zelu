package com.koolicream.zelu

import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.platform.testTag
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.ui.res.stringResource

import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.Insights
import androidx.compose.material.icons.rounded.DonutLarge
import android.Manifest
import android.content.Context
import android.os.Build
import android.os.Bundle
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricPrompt
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.material.icons.rounded.Flight
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Category
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.LightMode
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material.icons.rounded.Add
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.ui.zIndex
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsTopHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.safeDrawing

class MainActivity : FragmentActivity() {
    // App lock: asks for fingerprint, face or the phone's own PIN / pattern when opening, and again after the app
    // has been away for over 30 seconds. Off by default; switched on from the menu.
    private var locked by mutableStateOf(false)
    private var authShowing = false
    private var stoppedAt = 0L

    private fun securityPrefs() = getSharedPreferences("zelu_security", MODE_PRIVATE)
    private fun lockEnabled() = securityPrefs().getBoolean("lock", false)

    // With the lock on, the Recents screen shows a blank card instead of your balances. Android 13+ can blank just
    // that card; older phones need FLAG_SECURE, which also blocks screenshots.
    private val lockPrefListener = android.content.SharedPreferences.OnSharedPreferenceChangeListener { _, key ->
        if (key == "lock") applyRecentsPrivacy()
    }

    private fun applyRecentsPrivacy() {
        val hide = lockEnabled()
        if (Build.VERSION.SDK_INT >= 33) setRecentsScreenshotEnabled(!hide)
        else if (hide) window.addFlags(android.view.WindowManager.LayoutParams.FLAG_SECURE)
        else window.clearFlags(android.view.WindowManager.LayoutParams.FLAG_SECURE)
    }

    // Made once in onCreate, as the library asks. Android 9+ draws the prompt itself; older phones get the system's
    // PIN / pattern screen, so the library's own fingerprint dialog (which wants an AppCompat theme) is never used.
    private lateinit var prompt: BiometricPrompt
    private lateinit var credentialLauncher: androidx.activity.result.ActivityResultLauncher<android.content.Intent>

    private fun unlocked() { authShowing = false; locked = false; stoppedAt = 0L }

    private fun askUnlock() {
        if (authShowing) return
        val km = getSystemService(KEYGUARD_SERVICE) as android.app.KeyguardManager
        // No screen lock on the phone: there is nothing to check against, so the app opens (as before).
        if (!km.isDeviceSecure) { locked = false; return }
        if (Build.VERSION.SDK_INT < 28) {
            @Suppress("DEPRECATION")
            val i = km.createConfirmDeviceCredentialIntent("Unlock Zelu", "Confirm it's you")
            if (i == null) { locked = false; return }
            // A prompt that could not be shown leaves the app locked; the lock screen's Unlock button asks again.
            try { authShowing = true; credentialLauncher.launch(i) } catch (e: Exception) { authShowing = false; CrashLog.warn("App lock", e) }
            return
        }
        val info = BiometricPrompt.PromptInfo.Builder()
            .setTitle("Unlock Zelu")
            .setSubtitle("Confirm it's you")
            .setAllowedAuthenticators(BiometricManager.Authenticators.BIOMETRIC_WEAK or BiometricManager.Authenticators.DEVICE_CREDENTIAL)
            .build()
        try { authShowing = true; prompt.authenticate(info) } catch (e: Exception) { authShowing = false; CrashLog.warn("App lock", e) }
    }

    override fun onStart() {
        super.onStart()
        if (lockEnabled() && !locked && stoppedAt != 0L &&
            android.os.SystemClock.elapsedRealtime() - stoppedAt > 30_000L) locked = true
        if (locked) askUnlock()
    }

    override fun onStop() {
        super.onStop()
        // On older phones the PIN screen is a separate activity: leaving for it is not leaving the app.
        if (!authShowing) stoppedAt = android.os.SystemClock.elapsedRealtime()
        val app = applicationContext
        lifecycleScope.launch(Dispatchers.IO) {
            try { ZeluWidget.refresh(app) } catch (e: Exception) { CrashLog.warn("Widget", e) }
        }
    }

    override fun onDestroy() {
        securityPrefs().unregisterOnSharedPreferenceChangeListener(lockPrefListener)
        super.onDestroy()
    }

    // A tapped notification while Zelu is open: go where it points (Dues, or that payment).
    override fun onNewIntent(intent: android.content.Intent) {
        super.onNewIntent(intent)
        DeepLink.read(intent)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        PerfProbe.mark("activityOnCreate")
        CatNames.uncategorised = getString(R.string.unknown_label)
        super.onCreate(savedInstanceState)
        PerfProbe.watchFrames(this)
        // Android 15 draws every app behind the clock, but forgets it when it makes this screen again (the phone turning dark, another
        // text size): the page then ended below the clock, with the window's own colour there. So ask for it each time. From Android 10
        // on it is asked for too, so the page runs on behind the bottom bar to the edge of the screen on every phone.
        if (android.os.Build.VERSION.SDK_INT >= 29) androidx.core.view.WindowCompat.setDecorFitsSystemWindows(window, false)
        DeepLink.read(intent)
        ReviewPrompt.recordOpen(this)
        MonthCycle.load(this)
        prompt = BiometricPrompt(this, ContextCompat.getMainExecutor(this), object : BiometricPrompt.AuthenticationCallback() {
            override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) = unlocked()
            // Cancelled or failed for good: stay on the lock screen, whose Unlock button asks again.
            override fun onAuthenticationError(errorCode: Int, errString: CharSequence) { authShowing = false }
        })
        credentialLauncher = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { res ->
            if (res.resultCode == RESULT_OK) unlocked() else authShowing = false
        }
        locked = lockEnabled()
        applyRecentsPrivacy()
        securityPrefs().registerOnSharedPreferenceChangeListener(lockPrefListener)
        val sp = getSharedPreferences("zelu_theme", MODE_PRIVATE)
        // Until you choose, light and dark follow the phone; the switch in the menu always wins.
        ZTheme.dark = darkChosen(this)
        ZTheme.palette = paletteIndex(sp)
        Privacy.load(this)
        Demo.load(this)
        // The phone's launch logo gives way to the same logo drawn by Zelu (OpeningLogo), which stays until Home is ready.
        if (savedInstanceState == null || locked) Opening.done = locked
        if (android.os.Build.VERSION.SDK_INT >= 31) splashScreen.setOnExitAnimationListener { logo ->
            // Its own way out fades the logo and lets the window behind show through: this only uncovers the same picture.
            logo.animate().alpha(0f).setDuration(120).withEndAction { logo.remove(); barIcons() }.start()
        }
        PerfProbe.mark("beforeSetContent")
        setContent {
            androidx.compose.runtime.SideEffect { PerfProbe.mark("firstComposition") }
            androidx.compose.runtime.LaunchedEffect(Unit) { androidx.compose.runtime.withFrameNanos { }; PerfProbe.mark("firstFrame") }
            val scheme = if (ZTheme.dark)
                androidx.compose.material3.darkColorScheme(primary = ZColor.Accent, onPrimary = ZColor.AccentInk,
                    background = ZColor.Paper,
                    surface = ZColor.Card, onSurface = ZColor.Ink, onBackground = ZColor.Ink, surfaceVariant = ZColor.Card,
                    onSurfaceVariant = ZColor.Muted, outline = ZColor.Line)
            else androidx.compose.material3.lightColorScheme(primary = ZColor.Accent, onPrimary = ZColor.AccentInk,
                background = ZColor.Paper, surface = ZColor.Card, onSurface = ZColor.Ink, onBackground = ZColor.Ink,
                surfaceVariant = ZColor.Card, onSurfaceVariant = ZColor.Muted, outline = ZColor.Line)
            // Wherever the page doesn't reach for a moment, as beside a keyboard coming up, the window has the page's colour.
            val paper = ZColor.Paper
            DisposableEffect(paper) { window.setBackgroundDrawable(android.graphics.drawable.ColorDrawable(paper.toArgb())); onDispose { } }
            val strip = ThemeChange.strip; val topStrip = ThemeChange.topStrip; val sheetStrips = ThemeChange.sheetStrips
            androidx.compose.runtime.SideEffect {
                barIcons(topStrip?.second ?: ZTheme.dark, strip?.second ?: ZTheme.dark)
                // Android 9 and older paint the clock strip themselves (grey by default): give it the page colour.
                if (android.os.Build.VERSION.SDK_INT in 29..34) {
                    @Suppress("DEPRECATION") window.statusBarColor = android.graphics.Color.TRANSPARENT
                    @Suppress("DEPRECATION") window.navigationBarColor = android.graphics.Color.TRANSPARENT
                } else if (android.os.Build.VERSION.SDK_INT < 29) {
                    @Suppress("DEPRECATION") window.statusBarColor = (sheetStrips?.first ?: topStrip?.first ?: ZColor.Paper).toArgb()
                    @Suppress("DEPRECATION") window.navigationBarColor = (sheetStrips?.second ?: strip?.first ?: ZColor.Paper).toArgb()
                }
            }
            // Android 13+: the next launch screen follows Zelu's own dark/light switch, not the phone's.
            androidx.compose.runtime.LaunchedEffect(ZTheme.dark) {
                if (android.os.Build.VERSION.SDK_INT >= 33) splashScreen.setSplashScreenTheme(
                    if (ZTheme.dark) R.style.Theme_Zelu_SplashDark else R.style.Theme_Zelu_SplashLight)
            }
            // Sample data runs the whole app on its own storage; switching it rebuilds the app from scratch.
            val demoOn = Demo.on
            val appContext = androidx.compose.runtime.remember(demoOn) { if (demoOn) DemoContext(this) else this }
            MaterialTheme(colorScheme = scheme, typography = zTypography()) { Box(Modifier.fillMaxSize()) {
                if (locked) LockScreen { askUnlock() }
                else androidx.compose.runtime.CompositionLocalProvider(LocalContext provides appContext, androidx.compose.foundation.LocalIndication provides PressScale) {
                    androidx.compose.runtime.key(demoOn) {
                        // While sample data is on, a strip on top of every screen says so, with a way straight out.
                        if (demoOn) androidx.compose.foundation.layout.Column(Modifier.fillMaxSize()) {
                            SampleDataStrip { Demo.set(this@MainActivity, false) }
                            Box(Modifier.weight(1f)) { ZeluApp() }
                        } else ZeluApp()
                    }
                    OpeningLogo()
                }
            } }
        }
    }

    /** The clock and the buttons at the bottom, light on dark or dark on light. */
    private fun barIcons(top: Boolean = ThemeChange.topStrip?.second ?: ZTheme.dark, bottom: Boolean = ThemeChange.strip?.second ?: ZTheme.dark) {
        val c = androidx.core.view.WindowCompat.getInsetsController(window, window.decorView)
        c.isAppearanceLightStatusBars = !top; c.isAppearanceLightNavigationBars = !bottom
    }
}

/** Whether the first page is ready to be seen after a start. Home sets it once its figures are in, the first-launch screens at once. */
@Composable
fun ZeluApp() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    // One AppState for your data and one for sample data. It outlives the screen (a ViewModel), so where you are and what
    // was read survive the screen being rebuilt; its saved state survives Android closing the app in the background.
    val s: AppState = androidx.lifecycle.viewmodel.compose.viewModel(key = if (Demo.on) "zelu-demo" else "zelu")
    // The launchers belong to this screen: the AppState lets go of them when it goes.
    DisposableEffect(s) { onDispose { s.restoreLauncher = null; s.notifLauncher = null; s.storageLauncher = null } }
    with(s) {
        // Google's rating pop-up: only on Home, once the app has been used for a week and opened five times.
        LaunchedEffect(view, stage) { if (view == Tab.LEDGER && stage == Stage.APP) ReviewPrompt.maybeAsk(context) }
        LaunchedEffect(Unit) { crashAsk = withContext(Dispatchers.IO) { CrashLog.isNew(context) } }
        // From a notification: a bill alert opens Dues; a payment alert opens that payment once it is loaded.
        LaunchedEffect(DeepLink.open) {
            if (DeepLink.open == DeepLink.DUES) { duesTab = 0; view = Tab.DUES }
            DeepLink.open = null
        }
        LaunchedEffect(DeepLink.rowId, rows) {
            val id = DeepLink.rowId ?: return@LaunchedEffect
            rows.firstOrNull { it.id == id }?.let { detailRow = it; DeepLink.rowId = null }
        }
        val links = androidx.compose.runtime.remember(registry) {
            registry.filter { it.value.first == "duplicate" }.entries.groupBy({ it.value.second }, { it.key })
        }
        restoreLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri -> if (uri != null) restoreUri = uri }
        val smsQuestion = remember(context) { SmsQuestion(context) }
        val permLauncher = rememberLauncherForActivityResult(
            ActivityResultContracts.RequestMultiplePermissions(),
        ) { res ->
            val askedSms = res.containsKey(Manifest.permission.READ_SMS)
            val smsOk = if (askedSms) res[Manifest.permission.READ_SMS] == true && res[Manifest.permission.RECEIVE_SMS] == true else onbSms
            onbSms = smsOk
            onbNotif = Notifier.enabled(context)
            // Long enough to watch the preview fill in before Zelu starts reading.
            // Messages granted moves on to the nudges; answering the nudges (either way) starts the reading.
            // Messages granted: start reading at once; reminders are asked on the reading screen. A reminders answer
            // (either way) just updates that screen.
            // Messages allowed: the reminders step comes next (Android before 13 has them on already, so it is skipped).
            if (askedSms && smsOk) scope.launch { delay(400); stage = if (Notifier.enabled(context)) Stage.SCAN else Stage.NOTIF }
            else if (!askedSms && stage == Stage.NOTIF) stage = Stage.SCAN
            // One "Don't allow": the button asks once more. Settings come only when Android no longer shows the question.
            else if (askedSms) smsRefused = smsQuestion.refused()
        }

        storageLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { ok ->
            val save = afterStorage
            afterStorage = null
            if (ok) save?.invoke()
            else android.widget.Toast.makeText(context, context.getString(R.string.allow_storage_access_to_save), android.widget.Toast.LENGTH_LONG).show()
        }
        notifLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { ok ->
            checkNotif()
            if (!ok) Notifier.openSettings(context)
        }
        val lifecycleOwner = androidx.lifecycle.compose.LocalLifecycleOwner.current
        DisposableEffect(lifecycleOwner) {
            val obs = androidx.lifecycle.LifecycleEventObserver { _, e ->
                if (e == androidx.lifecycle.Lifecycle.Event.ON_START) { inForeground = true; AppUpdates.onForeground() }
                if (e == androidx.lifecycle.Lifecycle.Event.ON_STOP) { inForeground = false; AppUpdates.onBackground() }
                if (e == androidx.lifecycle.Lifecycle.Event.ON_RESUME) {
                    checkNotif()
                    smsOk = hasPerm()
                    // Allowed in Android settings: carry on instead of leaving them on "Open settings".
                    if (stage == Stage.PERM && smsOk) { onbSms = true; stage = if (Notifier.enabled(context)) Stage.SCAN else Stage.NOTIF }
                    // Back from Play's update sheet (or anywhere): where the update stands now.
                    AppUpdates.check()
                    // Catch up on anything the phone held back while Zelu was closed.
                    if (stage == Stage.APP && hasPerm() && System.currentTimeMillis() - lastScan > 60_000L) { if (PerfProbe.now() > 13_000L) PerfProbe.burst("resume"); rescan(quick = !WholeRead.due(context)) }
                }
            }
            lifecycleOwner.lifecycle.addObserver(obs)
            onDispose { lifecycleOwner.lifecycle.removeObserver(obs) }
        }

        // Anything but Home (the first questions, the accounts page) has nothing to wait for.
        LaunchedEffect(stage) { if (stage != Stage.SPLASH && stage != Stage.APP) Opening.done = true }

        // Best-effort local reminder on open: nudge about bills due within 3 days.
        LaunchedEffect(stage, reminders) {
            if (stage != Stage.APP) return@LaunchedEffect
            // Remember that setup is done, so the first-run questions never come back on the next open.
            context.getSharedPreferences("zelu_ui", android.content.Context.MODE_PRIVATE).edit().putBoolean("onboarded", true).apply()
            // Daily 9 AM check runs in the background (DueReceiver); this just makes sure it's scheduled.
            DueReminders.schedule(context)
            DailySummary.schedule(context)
            WeeklySummary.schedule(context)
        }

        LaunchedEffect(Unit) {
            // Everything saved, balances and card limits included, shows at once; the inbox check below only adds
            // what is new. The read began when the AppState was made, beside the first frame: this waits for it.
            PerfProbe.mark("loadAllStart"); startLoad(); PerfProbe.mark("loadAllEnd stage=$stage")
            // Coming back after Android closed the app in the background (or the theme changed): stay on the screen you were on.
            if (stage == Stage.APP || stage == Stage.ACCOUNTS) {
                smsOk = hasPerm()
                if (smsOk && System.currentTimeMillis() - lastScan > 60_000L) rescan(quick = !WholeRead.due(context))
                return@LaunchedEffect
            }
            // Setup was finished before (with or without SMS, maybe with only bills typed in): open straight to the app.
            // Checking only for payments brought the coin, name, month and SMS questions back every time.
            val ui = context.getSharedPreferences("zelu_ui", android.content.Context.MODE_PRIVATE)
            if (ui.getBoolean("onboarded", false) || reminders.isNotEmpty()) {
                smsOk = hasPerm(); stage = Stage.APP
                if (smsOk) rescan(quick = !WholeRead.due(context))
                return@LaunchedEffect
            }
            // The person is already answering the first-run questions (with animations off the start screen can finish
            // before loading does): leave them where they are instead of putting the start screen back.
            if (stage != Stage.SPLASH) return@LaunchedEffect
            // The animated start screen plays once, on a fresh install. After that Zelu opens straight to your money; the
            // phone's own launch screen covers the load.
            if (!hasPerm() && rows.isEmpty()) {
                // The launch coin moves on by itself once it has landed (or when tapped): see FlIntro.
                stage = Stage.SPLASH
                return@LaunchedEffect
            }
            if (hasPerm()) { stage = Stage.APP; rescan() } else if (rows.isNotEmpty()) { stage = Stage.APP; smsOk = false }
            else { stage = Stage.NAME }
        }

        val accounts = remember(rows) { PerfProbe.sec("ZeluApp.accounts n=${rows.size}") {
            listOf("All") + rows.map { it.account }.filter { it.isNotBlank() }.distinct().sorted()
        } }
        // The account filter lists bank accounts only; credit cards are reached via their card tile.
        val bankAccounts = remember(accounts, registry) { accounts.filter { !it.contains(" CC") && (registry[it]?.first ?: "accepted") == "accepted" } }
        val f = Analytics.Filter(period, month, customFrom, customTo, account, type, cat)
        // Worked out once per change of payments or filters, not on every redraw: tab switches stay smooth.
        val list = remember(rows, f) { PerfProbe.sec("ZeluApp.Analytics.filter") { Analytics.filter(rows, f) } }
        // "Exclude EMI" gives spend-after-EMI: drop EMI rows from the spend views
        // (but not when you're explicitly looking at the EMI category).
        val q = query.trim().lowercase()
        val shown = remember(list, excludeEmi, cat, q) { (if (excludeEmi && cat != "EMI") list.filter { it.category != "EMI" } else list)
            .let { base ->
                if (q.isBlank()) base else base.filter { r ->
                    (r.counterparty ?: "").lowercase().contains(q) ||
                        r.category.lowercase().contains(q) ||
                        r.amount.toLong().toString().contains(q)
                }
            } }
        val v = Filtered(accounts, bankAccounts, f, list, shown)

        // First time (or first time after this update): once messages are read, you confirm which accounts are yours.
        LaunchedEffect(stage, rows.size, acctConfirmed) {
            if (stage == Stage.APP && !acctConfirmed && rows.isNotEmpty()) stage = Stage.ACCOUNTS
            // The old "All set" page is gone: whoever was on it carries on to their accounts, or Home.
            if (stage == Stage.DONE) stage = if (acctConfirmed) Stage.APP else Stage.ACCOUNTS
        }
        // An older install saved on the screen that has gone: carry on from the privacy picture.
        LaunchedEffect(Unit) { if (stage == Stage.WELCOME || stage == Stage.PRIVACY) stage = Stage.NAME }
        // Back goes one step at a time through the first-launch questions.
        androidx.activity.compose.BackHandler(enabled = stage == Stage.MONTH || stage == Stage.PERM) {
            stage = if (stage == Stage.MONTH) Stage.NAME else Stage.MONTH
        }
        // The first read starts when Setting up opens, and starts again if Android closed the app while it ran.
        LaunchedEffect(stage) {
            // Without messages access there is nothing to read, so skip the reading screen and open the app.
            if (stage == Stage.SCAN && !hasPerm()) stage = Stage.APP
            else if (stage == Stage.SCAN && !loading) rescan()
        }
        // Working out the accounts reads every payment, so it is done off the main thread. After a load it was begun by the load,
        // from what that load read; anything changed since (a payment moved, an account joined) works it out again here.
        val accountBook by androidx.compose.runtime.produceState<List<AccountBook.Acct>?>(null, rows, balances, limits, registry) {
            val begun = bookLoad?.takeIf { it.isFor(rows, balances, limits, registry) }?.book
            value = begun?.await()?.also { PerfProbe.mark("accountBook.fromLoad") } ?: withContext(Dispatchers.IO) { PerfProbe.sec("Storage.accountBook") { Storage.accountBook(context) } }
        }
        // The update's keeper starts once Home is up, so asking Play never holds back the start.
        LaunchedEffect(Opening.done) { if (Opening.done) AppUpdates.attach(context) }
        androidx.compose.runtime.CompositionLocalProvider(LocalAccountInfo provides
            AccountInfo(cardNetworks, links, manualLimits, { limitAskFor = it }, { refreshCardNetworks() })) {
        when {
            stage == Stage.ACCOUNTS -> {
                val book = accountBook
                if (book == null) Box(Modifier.fillMaxSize().zPage())
                else {
                    undo?.let { u -> LaunchedEffect(u) { delay(6000); if (undo === u) undo = null } }
                    AccountsScreen(book, firstRun = !acctConfirmed, undoMsg = undo?.first, onUndo = { undoLast() },
                        onSave = { plan, msg -> saveAccountPlan(plan, msg) }, onDecline = { k, t -> declineAcct(k, t) },
                        onRestore = { k -> restoreAcct(k) }, onDone = { acctFocus = null; confirmAccounts() }, rows = rows, focus = acctFocus)
                }
            }
            stage != Stage.APP -> {
                OnboardFlow(stage, smsRefused, scanDone, scanTotal, scanFound,
                    smsGiven = onbSms, notifGiven = onbNotif,
                    onBack = { },
                    onRestore = { restoreLauncher?.launch(arrayOf("*/*")) },
                    onDemo = { Demo.set(context, true) },
                    onNext = { stage = when (stage) {
                        Stage.SPLASH, Stage.WELCOME, Stage.PRIVACY -> Stage.NAME
                        Stage.NAME -> Stage.MONTH
                        Stage.MONTH -> Stage.PERM
                        Stage.PERM -> if (onbSms && !Notifier.enabled(context)) Stage.NOTIF else Stage.SCAN
                        else -> Stage.SCAN } },
                    onSavePassword = { pw -> Backup.setPassword(context, pw); stage = Stage.SCAN },
                    onSettings = {
                        // After "don't ask again" only the app's settings page can give messages access.
                        try { context.startActivity(android.content.Intent(android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                            android.net.Uri.fromParts("package", context.packageName, null))) } catch (_: Exception) { }
                    },
                    onAllow = { sms, notif ->
                        val perms = mutableListOf<String>()
                        if (sms) { perms.add(Manifest.permission.READ_SMS); perms.add(Manifest.permission.RECEIVE_SMS) }
                        if (notif && Build.VERSION.SDK_INT >= 33) perms.add("android.permission.POST_NOTIFICATIONS")
                        // Before Android 13 notifications are on already, so there is nothing to ask.
                        if (sms) smsQuestion.asked()
                        if (perms.isNotEmpty()) permLauncher.launch(perms.toTypedArray())
                    })
                // The restore dialog also opens here, for a new install that has a backup.
                RestoreDialog(s)
            }
            else -> AppScreen(s, v, accountBook)
        }
        }
    }
}

// The app once set up: the home pages, and every dialog that can open over them.
@Composable
private fun AppScreen(s: AppState, v: Filtered, accountBook: List<AccountBook.Acct>?) {
    RowOpen.app = s
    with(s) {
        HomeScreen(s, v, accountBook)
        MonthlyBudgetDialog(s)
        NamePromptDialog(SetupAsk.open == "name")
        androidx.compose.runtime.LaunchedEffect(SetupAsk.open) {
            when (SetupAsk.open) { "month" -> { monthCycleOpen = true; SetupAsk.open = null }; "backup" -> { backupPwOpen = true; SetupAsk.open = null } }
        }
        if (monthCycleOpen) MonthCycleSheet(rows, onClose = { monthCycleOpen = false },
            onSaved = { monthCycleOpen = false; month = Dates.todayMonth(); daySel = 0 })
        CardLimitDialog(s)
        SendersDialog(s)
        CategoriesDialog(s)
        SplitDialog(s)
        // The older split dialogs are no more: anything that still asks for them opens the payment page's own split.
        s.splitChoice?.let { t -> androidx.compose.runtime.LaunchedEffect(t) { s.splitChoice = null; s.openSplit(t) } }
        s.peopleSplitFor?.let { t -> androidx.compose.runtime.LaunchedEffect(t) { s.peopleSplitFor = null; s.openSplit(t, people = true) } }
        PaidBackDialog(s)
        EraseDialog(s)
        if (exportOpen) ExportSheet(s)
        ReadAgainDialog(s)
        HelpDialog(s)
        if (eventsOpen) EventsListDialog(rows, onOpen = { eventsOpen = false; open(Page.Event(it)) }, onNew = { eventsOpen = false; newEventOpen = true },
            onDismiss = { eventsOpen = false })
        if (newEventOpen) NewEventDialog(rows, preset = newEventPreset?.second, presetName = newEventPreset?.first ?: "",
            onDismiss = { newEventOpen = false; newEventPreset = null }) { name, ids -> newEventOpen = false; newEventPreset = null; setEvent(ids, name); open(Page.Event(name)) }
        ReportAddressDialog(s)
        PrivacyDialog(s)
        CrashDialog(s)
        ReportDialog(s)
        DataCheckDialog(s)
        MissedDialog(s)
        AddPaymentDialog(s)
        AddTransactionDialog(s)
        if (voiceOpen) VoicePage(s)
        if (payeesOpen) PayeesPage(s, v)
        if (settingsOpen) SettingsPage(s, v)
        BackupPasswordDialog(s)
        RestoreDialog(s)
        if (rescanRangeOpen) RescanRangeDialog(onRun = { a, b -> rescanRangeOpen = false; rescanRange(a, b) }, onDismiss = { rescanRangeOpen = false })
        ThemeDialog(s)
        PaymentDialogs(s, v)
    }
}

@Composable
internal fun HomeScreen(s: AppState, v: Filtered, accountBook: List<AccountBook.Acct>?) {
    with(s) { with(v) {
        // Pickers open a window on the screen, so they take the screen's context, not the AppState's.
        val screen = androidx.compose.ui.platform.LocalContext.current
        // Each tab keeps its own scroll place, also after Android closes Zelu in the background.
        val tabScrolls = Tab.entries.associateWith { t -> androidx.compose.runtime.saveable.rememberSaveable(t.key, saver = androidx.compose.foundation.ScrollState.Saver) { androidx.compose.foundation.ScrollState(0) } }
        val pageScroll = tabScrolls.getValue(view)
        // Moves the page. AppState's own `scope`, which the name `scope` means in here, has no frame clock: animating in it closes the app.
        val frames = rememberCoroutineScope()
        var lastTab by remember { mutableStateOf(view) }
        // A new tab starts already faded and a little low in its very first frame (set here, not after it has drawn once),
        // so it never flashes in place before rising.
        val still = rememberReduceMotion()
        val pageAlpha = remember(view) { Animatable(if (view == lastTab) 1f else 0f) }
        val pageShift = remember(view) { Animatable(if (view == lastTab || still) 0f else 1f) }
        // After the first read, Home is not simply there: it rises into view.
        val intro = remember { Animatable(if (homeIntro) 0f else 1f) }
        LaunchedEffect(Unit) { if (homeIntro) { intro.animateTo(1f, tween(500, easing = ZEaseOut)); homeIntro = false } }
        // The payments marked on Home's Recent strip: nothing sorted them, a refund may belong to a purchase, or a message came twice.
        androidx.compose.runtime.SideEffect { PerfProbe.mark("homeScreenComposed") }
        LaunchedEffect(Unit) { androidx.compose.runtime.withFrameNanos { }; PerfProbe.mark("homeFirstFrame") }
        val attention = remember(rows, refundSuggestions, dupOk) { PerfProbe.sec("HomeScreen.attention n=${rows.size}") { Analytics.attention(rows, refundSuggestions, PerfProbe.sec("Analytics.possibleDuplicates") { Analytics.possibleDuplicates(rows, dupOk) }) } }
        LaunchedEffect(view) {                              // each tab opens where you left it, fading in as it rises 6dp
            lastTab = view
            // One motion for the whole page: the cards don't also rise one by one, which made the change feel jumpy.
            launch { pageShift.animateTo(0f, tween(220, easing = Look.easeOut)) }
            pageAlpha.animateTo(1f, tween(220, easing = Look.easeOut))
        }
        // Bills with their marks, read once for Home's safe line and the count on the Bills tab.
        val book = rememberBillBook(s)
        if (book != null) androidx.compose.runtime.SideEffect { PerfProbe.mark("billBookReady") }
        InsightsAhead(s, book); PaymentsAhead(s)
        // The logo lifts once Home's own figures are in (the saved data is read and drawn). The safe amount and the count on Bills fill in
        // a moment later: waiting for them held the logo, and every touch, for up to 1.5 s more.
        LaunchedEffect(Unit) {
            val ok = kotlinx.coroutines.withTimeoutOrNull(1500) { androidx.compose.runtime.snapshotFlow { loaded }.first { it } } != null
            androidx.compose.runtime.withFrameNanos { }
            if (!Opening.done) { PerfProbe.mark(if (!ok) "openingDone(timeout)" else "openingDone"); PerfProbe.mark("openingDone"); (context as? android.app.Activity ?: (screen as? android.app.Activity))?.reportFullyDrawn() }
            Opening.done = true
        }
        val due = book?.now?.needYou ?: 0
        var menuSheet by remember { mutableStateOf(false) }
        val side = sideways(); val beside = if (side) SideBarRoom else 0.dp
        Box(Modifier.fillMaxSize().then(rememberThemeStage()).zPage().windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal))) {
            // The top bar is drawn over the page, so what scrolls slides under it and under the clock.
            ZeluTopBar(when (view) { Tab.LEDGER -> null; Tab.PAYEES -> "Payments"; Tab.DUES -> "Bills"; else -> "Insights" }, onMenu = { menuSheet = true },
                Modifier.align(Alignment.TopCenter).zIndex(1f).padding(end = beside))
            if (menuSheet) MenuSheet(s) { menuSheet = false }
            Column(
                Modifier.fillMaxSize().padding(end = beside)
                    // Payments is a long list that scrolls by itself (a LazyColumn). A list like that inside a page that also
                    // scrolls crashes the app, so on Payments the page stays still and the list fills the rest of the screen.
                    .then(if (view == Tab.PAYEES) Modifier else Modifier.verticalScroll(pageScroll))
                    .then(if (view == Tab.PAYEES) Modifier else Modifier.windowInsetsPadding(WindowInsets.navigationBars))
                    .windowInsetsPadding(WindowInsets.statusBars)
                    .padding(horizontal = when (view) { Tab.LEDGER, Tab.PAYEES -> 0.dp; Tab.DUES, Tab.SPEND -> 16.dp; else -> 18.dp })
                    .padding(top = TopBarHeight + if (view == Tab.LEDGER || view == Tab.PAYEES) 0.dp else 8.dp, bottom = if (side) 24.dp else when (view) { Tab.PAYEES -> 0.dp; Tab.DUES, Tab.LEDGER, Tab.SPEND -> 136.dp; else -> 120.dp }),
            ) {
                val advActiveTop = type != "all" || cat != "All" || query.isNotBlank() || account != "All" || excludeEmi
                // Bills and Payments ask for messages access in their own cards.
                val ownHeader = view == Tab.DUES || view == Tab.PAYEES

                // Bills and Payments ask for SMS in their own card, so the old warning would ask a second time there.
                // Home asks in its own card too ("Add payments automatically"), in the design's look.
                // Insights asks inside its own start card, so it gets no second request (INS-52).
                if (!smsOk && !ownHeader && view != Tab.LEDGER && view != Tab.SPEND) {
                    Row(Modifier.fillMaxWidth().padding(bottom = 12.dp).zCard(zRound(20.dp)).border(1.dp, ZColor.Warn, zRound(20.dp))
                        .clickable {
                            try {
                                context.startScreen(android.content.Intent(android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                                    android.net.Uri.fromParts("package", context.packageName, null)).addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK))
                            } catch (e: Exception) { CrashLog.warn("MainActivity.HomeScreen", e) }
                        }.padding(start = 14.dp, end = 10.dp, top = 10.dp, bottom = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(stringResource(R.string.zelu_can_t_read_your), color = ZColor.Ink, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                            Text(stringResource(R.string.android_may_have_switched_off),
                                color = ZColor.InkSoft, fontSize = 12.sp)
                        }
                        Text(stringResource(R.string.fix), color = ZColor.Accent, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(horizontal = 10.dp))
                    }
                }
                // filter bar: arrows + summary pill + collapsible dropdowns
                val rangeLabel = when (period) {
                    "week" -> "Last 7 days"; "month" -> Dates.monthLabel(month)
                    "3m" -> "Last 3 months"; "6m" -> "Last 6 months"
                    "year" -> Dates.today().take(4); "all" -> "All time"
                    "custom" -> prettyDate(customFrom) + " – " + prettyDate(customTo); else -> ""
                }
                val advActive = type != "all" || cat != "All" || query.isNotBlank()
                val summary = rangeLabel
                // Dues always shows the next 30 days, so the month picker would only confuse there.
                if (view != Tab.DUES && view != Tab.LEDGER && view != Tab.PAYEES && view != Tab.SPEND) Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically) {
                    if (period == "month") NavButton("‹", "Previous month") { month = Dates.shiftMonth(month, -1); daySel = 0 }
                    Row(
                        Modifier.weight(1f).clip(zRound(22.dp))
                            .clickable { rangeOpen = true }
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                        horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically,
                    ) {
                        androidx.compose.material3.Icon(Icons.Rounded.CalendarMonth, null,
                            tint = Color(if (ZTheme.dark) 0xFF3DD171 else 0xFF22B455), modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(summary, color = ZColor.Ink, fontSize = 14.sp, fontWeight = FontWeight.SemiBold,
                                maxLines = 1, overflow = TextOverflow.Ellipsis)
                            // A payday month crosses two calendar months, so its dates show under its name.
                            if (period == "month" && MonthCycle.rule.payday) MonthCycle.range(month).let { (a, b) ->
                                Text(dayMonth(a) + " – " + dayMonth(b), color = ZColor.Muted, fontSize = 12.sp, maxLines = 1)
                            }
                        }
                        Spacer(Modifier.width(8.dp))
                        ZGlyph("▾", color = ZColor.Muted, fontSize = 12.sp)
                    }
                    if (period == "month") NavButton("›", "Next month") { month = Dates.shiftMonth(month, 1); daySel = 0 }
                }
                if (rangeOpen) Dialog(onDismissRequest = { rangeOpen = false }) {
                    Column(Modifier.fillMaxWidth().zCard(zRound(20.dp)).padding(vertical = 10.dp)) {
                        Text(stringResource(R.string.date_range), color = ZColor.Ink, fontSize = 18.sp, fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.padding(horizontal = 20.dp, vertical = 10.dp))
                        RANGE_OPTS.forEach { (k, label) ->
                            Row(
                                Modifier.fillMaxWidth().choice(k == period) { period = k; daySel = 0; if (k != "custom") rangeOpen = false }
                                    .padding(horizontal = 20.dp, vertical = 12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(label, color = ZColor.Ink, fontSize = 15.sp,
                                    fontWeight = if (k == period) FontWeight.SemiBold else FontWeight.Normal, modifier = Modifier.weight(1f))
                                if (k == period) ZGlyph("✓", color = ZColor.Accent, fontWeight = FontWeight.SemiBold, modifier = Unspoken)
                            }
                        }
                        if (period == "custom") {
                            Row(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                DateChip(customFrom) { pickDate(screen, customFrom) { customFrom = it } }
                                DateChip(customTo) { pickDate(screen, customTo) { customTo = it } }
                            }
                            Box(
                                Modifier.align(Alignment.End).padding(end = 20.dp, top = 4.dp).zFill(zRound(24.dp), ZColor.Accent)
                                    .clickable { rangeOpen = false }.padding(horizontal = 22.dp, vertical = 14.dp),
                            ) { Text(stringResource(R.string.done), color = ZColor.AccentInk, fontWeight = FontWeight.SemiBold) }
                        }
                    }
                }
                // Payments has its own Filter sheet (revamp/PaySheets.kt); this box serves the other lists.
                if (controlsOpen && view != Tab.PAYEES) Dialog(onDismissRequest = { controlsOpen = false }) {
                    Column(Modifier.fillMaxWidth().zCard(zRound(20.dp)).padding(18.dp)
                        .heightIn(max = 640.dp).verticalScroll(rememberScrollState())) {
                        Text(stringResource(R.string.filters), color = ZColor.Ink, fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
                        Spacer(Modifier.height(8.dp))
                        OutlinedTextField(
                            value = query, onValueChange = { query = it }, singleLine = true,
                            placeholder = { Text(stringResource(R.string.search_payee_or_amount)) },
                            modifier = Modifier.fillMaxWidth(),
                        )
                        Spacer(Modifier.height(12.dp))
                        MutedText(stringResource(R.string.account), 12)
                        Spacer(Modifier.height(6.dp))
                        AccountChips(bankAccounts, account) { account = it; daySel = 0 }
                        Spacer(Modifier.height(12.dp))
                        MutedText(stringResource(R.string.show), 12)
                        Spacer(Modifier.height(6.dp))
                        ChipScroll {
                            listOf("all" to "All", "expense" to "Spent", "income" to "Received", "ignore" to "Ignored").forEach { (k, l) ->
                                val ic = when (k) {
                                    "expense" -> Icons.Rounded.ArrowUpward to ZColor.Accent
                                    "income" -> Icons.Rounded.ArrowDownward to ZColor.Income
                                    "ignore" -> Icons.Rounded.VisibilityOff to ZColor.Muted
                                    else -> null
                                }
                                // "All" is drawn like the Category row's "All" (icon on a solid tile): an ink icon on an
                                // ink wash vanished on the chosen (ink) chip.
                                PickChip(l, type == k, { if (ic == null) CatDot("All", 20.dp) else IconDot(ic.first, ic.second, 20.dp) }) { type = k; daySel = 0 }
                            }
                        }
                        Spacer(Modifier.height(12.dp))
                        MutedText(stringResource(R.string.category), 12)
                        Spacer(Modifier.height(6.dp))
                        ChipScroll {
                            CAT_OPTS.forEach { (k, l) ->
                                PickChip(if (k == "All") "All" else l, cat == k, { CatDot(k, 20.dp) }) { cat = k; daySel = 0 }
                            }
                        }
                        Spacer(Modifier.height(16.dp))
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End, verticalAlignment = Alignment.CenterVertically) {
                            Text(stringResource(R.string.clear_all), color = ZColor.Muted, fontSize = 14.sp, fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.clip(zRound(12.dp)).clickable {
                                    query = ""; account = "All"; type = "all"; cat = "All"; daySel = 0
                                }.padding(horizontal = 14.dp, vertical = 10.dp))
                            Spacer(Modifier.width(8.dp))
                            Box(
                                Modifier.zFill(zRound(24.dp), ZColor.Accent)
                                    .clickable { controlsOpen = false }.padding(horizontal = 22.dp, vertical = 14.dp),
                            ) { Text(stringResource(R.string.done), color = ZColor.AccentInk, fontWeight = FontWeight.SemiBold) }
                        }
                    }
                }

                // A download of a new Zelu, then Restart: the same quiet line at the top of every tab.
                UpdateLine(if (view == Tab.LEDGER || view == Tab.PAYEES) Modifier.padding(start = 16.dp, end = 16.dp, top = 8.dp) else Modifier)
                // Only the new page is drawn, fading in. A Column (not a Box) so the page's parts stack top to bottom.
                Column(Modifier.fillMaxWidth().then(if (view == Tab.PAYEES) Modifier.weight(1f) else Modifier).graphicsLayer { alpha = pageAlpha.value * intro.value; translationY = (1f - intro.value) * 48.dp.toPx() + pageShift.value * 6.dp.toPx() }) {
                val pageView = view
                when (pageView) {
                    Tab.LEDGER -> HomePage(s, book)
                    Tab.SPEND -> InsightsTab(s, book)
                    Tab.BUCKETS -> {
                        // While the month runs, the same days of last month: day 8 against 1–8 Oct, never all of October.
                        val prevByCat = remember(rows, period, month, account, MonthCycle.rule) { if (period == "month") {
                            val cutDay = if (month == Dates.todayMonth()) MonthCycle.dayIndex(month, Dates.today()) else 99
                            val prevM = Dates.shiftMonth(month, -1)
                            Analytics.categoryTotals(rows.filter { MonthCycle.dayIndex(prevM, it.date) <= cutDay }, prevM, account)
                        } else emptyMap() }
                        BucketsView(shown, prevByCat, budgets, { budgetsOpen = true },
                            monthlyBudget = monthlyBudget, onEditMonthly = { budgetDlg = true }, onOpenCategory = { open(Page.Category(it)) },
                            prevLabel = sameDaysLabel(month)) { title, rows -> drill = title to rows }
                    }
                    Tab.PAYEES -> PaymentsTab(s, Modifier.weight(1f))
                    Tab.INVEST -> InvestView(rows) { title, r -> drill = title to r }
                    Tab.DUES -> BillsScreen(s, book, pageScroll, accountBook)
                }
                }
            }
            // Payments picked in the Payments list: the tray takes the bottom bar's place until picking ends (old Zelu's pick bar, new look).
            val picking = Picking.active; val still = noMotion()
            androidx.compose.animation.AnimatedVisibility(!picking, Modifier.align(if (side) Alignment.CenterEnd else Alignment.BottomCenter),
                enter = if (still) androidx.compose.animation.EnterTransition.None else androidx.compose.animation.fadeIn(androidx.compose.animation.core.tween(200, 80)) + androidx.compose.animation.slideInVertically(androidx.compose.animation.core.tween(280, 80, Look.easeOut)) { it / 3 },
                exit = if (still) androidx.compose.animation.ExitTransition.None else androidx.compose.animation.fadeOut(androidx.compose.animation.core.tween(120))) {
                ZeluBottomBar(view, due, addNew && !addLeaving, onAdd = { addNew = true }, onAddHold = { voiceOpen = true }) { if (it == view) frames.launch { pageScroll.animateScrollTo(0) }; view = it; daySel = 0; DuesUndo.shown = null }
            }
            androidx.compose.animation.AnimatedVisibility(picking, Modifier.align(Alignment.BottomCenter).zIndex(2.5f),
                enter = if (still) androidx.compose.animation.EnterTransition.None else androidx.compose.animation.fadeIn(androidx.compose.animation.core.tween(160)) + androidx.compose.animation.slideInVertically(androidx.compose.animation.core.tween(260, easing = Look.easeOut)) { it / 3 },
                exit = if (still) androidx.compose.animation.ExitTransition.None else androidx.compose.animation.fadeOut(androidx.compose.animation.core.tween(140)) + androidx.compose.animation.slideOutVertically(androidx.compose.animation.core.tween(200)) { it / 3 }) { PickTray(s) }
            // Back closes the Undo pill first.
            androidx.activity.compose.BackHandler(DuesUndo.shown != null) { DuesUndo.shown = null }
            val said = remember(undo, s.message) { s.message ?: undo?.let { LookMessage(it.first) { undoLast() } } }
            LookToast(said, Modifier.align(Alignment.BottomCenter).zIndex(3.5f)) { if (s.message != null) s.message = null else undo = null }
            // A page opened over Home; Back closes it.
            androidx.activity.compose.BackHandler(page != null) { back() }
            // Back is one step: another tab goes back to the start tab first; on the start tab it asks before leaving.
            val backCtx = LocalContext.current
            val backView = androidx.compose.ui.platform.LocalView.current
            val startTab = Tab.of(backCtx.getSharedPreferences("zelu_ui", android.content.Context.MODE_PRIVATE).getString("start", Tab.LEDGER.key))
            var leaveAsk by remember { mutableStateOf(false) }
            androidx.activity.compose.BackHandler(page == null && !Picking.active && view != startTab) { if (view == Tab.SPEND && daySel != 0) daySel = 0 else { view = startTab; daySel = 0 } }
            androidx.activity.compose.BackHandler(page == null && !Picking.active && view == startTab && !leaveAsk) { leaveAsk = true }
            // On Home, Back leaves a past month or a longer period first.
            androidx.activity.compose.BackHandler(page == null && !Picking.active && view == Tab.LEDGER && !s.homePeriod.isNow) { s.showOnHome(HomePeriod()) }
            if (leaveAsk) LeaveSheet(onStay = { leaveAsk = false }, onLeave = { leaveAsk = false; generateSequence(backView.context) { (it as? android.content.ContextWrapper)?.baseContext }.filterIsInstance<android.app.Activity>().firstOrNull()?.finish() })
            // A bill's page, the sheets and the message bar of Bills, over the bottom bar; Back closes them first.
            if (view == Tab.DUES) Box(Modifier.fillMaxSize().zIndex(2f)) { BillsLayer(s, book) }
            // Picking several payments: Back ends picking first.
            androidx.activity.compose.BackHandler(Picking.active) { Picking.clear() }
            // Every date picker in the app, in the theme's colours.
            DatePickHost()
            TimePickHost()
            similarAsk?.let { a -> SimilarDialog(a, onApply = { picked, future -> applySimilar(a, picked, future) }, onDismiss = { similarAsk = null }) }
            // A page covers the top bar and the bottom bar, so its own Back and name can be seen and pressed.
            if (page != null) Box(Modifier.fillMaxSize().zIndex(3f)) { when (val p = page) {
                // The design's card wallet, opened on the tapped card (the old card page is no longer used here).
                is Page.Card -> CardWalletPage(s, p.account, onRowClick = { detailRow = it }, onBack = { back() })
                is Page.Account -> androidx.compose.runtime.key(p.account) { AccountPage(s, p.account) { back() } }
                is Page.Income -> {
                    val name = p.name
                    val history = remember(rows, name) { rows.filter { (it.kind == Kind.INCOME || it.id in Analytics.notCounted) && it.direction == Dir.CREDIT && it.counterparty == name } }
                    if (history.isEmpty()) LaunchedEffect(name) { back() }
                    else PayeePage(
                        name = name, history = history, others = emptyList(),
                        onBack = { back() }, onRowClick = { detailRow = it },
                        onRecategorize = { payee, id, kind, cat -> decide(id, kind, cat, payee, true) },
                        onNewCat = { cb -> newCatCallback = cb },
                        onRename = { to -> back(); renamePayee(name, to) },
                        income = true,
                    )
                }
                is Page.Payee -> {
                    val name = p.name
                    fun nameOf(r: Row) = r.counterparty?.takeIf { it.isNotBlank() } ?: r.category
                    // Refunds from this payee are part of its story: shown as money back (+) and taken off its totals.
                    val history = remember(rows, name) { rows.filter { (it.kind == Kind.EXPENSE || it.kind == Kind.REFUND || it.id in Analytics.notCounted) && nameOf(it) == name } }
                    // A payee renamed or merged away, or all of whose payments moved elsewhere, has nothing left to show here.
                    if (history.isEmpty()) LaunchedEffect(name) { back() }
                    else PayeePage(
                        name = name, history = history,
                        others = remember(rows, name) { Analytics.byPayee(rows.filter { it.kind == Kind.EXPENSE }).map { it.name }
                            .filter { !it.equals(name, ignoreCase = true) }.take(12) },
                        onBack = { back() }, onRowClick = { detailRow = it },
                        onRecategorize = { payee, id, kind, cat -> decide(id, kind, cat, payee, true) },
                        onNewCat = { cb -> newCatCallback = cb },
                        onRename = { to -> back(); renamePayee(name, to) },
                    )
                }
                is Page.Category -> {
                    val c = p.name
                    CategoryPage(
                        // Only the period picked at the top: a year shows that year, a month keeps all months so the chart can compare.
                        category = c, history = remember(rows, c, f) { val (from, to) = Analytics.range(f)
                            rows.filter { (it.kind == Kind.EXPENSE || it.id in Analytics.notCounted) && it.category == c && (period == "month" || it.date in from..to) } },
                        budget = budgets[c] ?: 0.0, onSetBudget = { budgetFor = c },
                        onBack = { back() }, onRowClick = { detailRow = it },
                        onDelete = { to -> back(); deleteCategory(c, to) }, allOpen = period != "month", startMonth = if (period == "month") month else null,
                    )
                }
                Page.NewYear -> NewYearPage(rows, fixedPlan, monthlyBudget, onFinish = { items, b ->
                    items.forEach { saveFixedItem(it) }
                    if (b > 0 && b != monthlyBudget) scope.launch { withContext(Dispatchers.IO) { Storage.saveMonthlyBudget(context, b) }; monthlyBudget = b }
                    back(); open(Page.Fixed)
                }, onBack = { back() })
                Page.Loans -> LoansPage(rows, onBack = { back() }, onOpenRows = { title, r -> drill = title to r })
                Page.Fixed -> FixedPlanPage(fixedPlan, rows, marked = fixedPaid,
                    suggest = { FixedSuggestCard(rows, fixedPlan, notFixed, fixedPayees(rows), onSave = { saveFixedItem(it) }, onNotFixed = { markNotFixed(it) }) }, onToggle = { toggleFixedPaid(it, Dates.todayMonth()) },
                    payees = remember(rows) { fixedPayees(rows) },
                    onSave = { saveFixedItem(it) }, onDelete = { deleteFixedItem(it) }, onBack = { back() })
                is Page.Event -> {
                    val e = p.name
                    val history = remember(rows, Events.byId, e) { rows.filter { Events.of(it) == e } }
                    // An event with nothing left in it closes.
                    if (history.isEmpty()) LaunchedEffect(e) { back() }
                    else EventPage(e, history, Events.budgets[e] ?: 0.0, onSetBudget = { setEventBudget(e, it) },
                        onBack = { back() }, onRowClick = { detailRow = it },
                        onRename = { to -> back(); renameEvent(e, to) },
                        onDelete = { back(); deleteEvent(e) },
                        onRemove = { r -> setEvent(listOf(r.id), "") },
                        // Add payments: the New event list, named already, with this event's own payments left out.
                        onAdd = { newEventPreset = e to rows.filter { it.direction == Dir.DEBIT && it.kind != Kind.IGNORE && Events.of(it) != e }
                            .sortedByDescending { it.date }.take(150); newEventOpen = true })
                }
                null -> {}
            } }
            // People (Payments' filter, the line on Bills): its pages cover the bars, like a card's page.
            if (PeopleUi.open) Box(Modifier.fillMaxSize().zIndex(3.2f)) { PeopleLayer(s) }
            if (addNew) Box(Modifier.fillMaxSize().zIndex(4f)) { AddSheet(s) }
        }
    } }
}


@Composable
private fun SampleDataStrip(onTurnOff: () -> Unit) {
    val dark = ZTheme.dark
    Row(Modifier.fillMaxWidth().background(Color(if (dark) 0xFF4A3612 else 0xFFFFE7B8)).statusBarsPadding()
        .padding(horizontal = 14.dp, vertical = 7.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(stringResource(R.string.sample_strip), color = Color(if (dark) 0xFFFFDA9A else 0xFF6B4400), fontSize = 12.5.sp,
            fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
        Box(Modifier.heightIn(min = 48.dp).clickable(role = androidx.compose.ui.semantics.Role.Button) { onTurnOff() }, contentAlignment = Alignment.Center) {
            Text(stringResource(R.string.turn_off_sample), color = ZColor.Ink, fontSize = 12.sp, fontWeight = FontWeight.SemiBold,
                modifier = Modifier.zCard(zRound(12.dp)).padding(horizontal = 12.dp, vertical = 8.dp))
        }
    }
}

/** The year a custom range covers when it is exactly 1 Jan to 31 Dec of one year, else null. */
internal fun fullYear(f: Analytics.Filter): String? =
    if (f.period == "custom" && f.customFrom.endsWith("-01-01") && f.customTo == f.customFrom.take(4) + "-12-31") f.customFrom.take(4) else null
