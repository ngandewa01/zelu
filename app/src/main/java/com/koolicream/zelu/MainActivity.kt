package com.koolicream.zelu


import android.Manifest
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
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.sp
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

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

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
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
        val sysDark = (resources.configuration.uiMode and android.content.res.Configuration.UI_MODE_NIGHT_MASK) ==
            android.content.res.Configuration.UI_MODE_NIGHT_YES
        ZTheme.dark = if (sp.contains("dark")) sp.getBoolean("dark", false) else sysDark
        ZTheme.palette = paletteIndex(sp)
        Privacy.load(this)
        IncomeCats.load(this)
        Demo.load(this)
        setContent {
            val scheme = if (ZTheme.dark)
                androidx.compose.material3.darkColorScheme(primary = ZColor.Accent, onPrimary = ZColor.AccentInk,
                    background = ZColor.Paper,
                    surface = ZColor.Card, onSurface = ZColor.Ink, onBackground = ZColor.Ink, surfaceVariant = ZColor.Card,
                    onSurfaceVariant = ZColor.Muted, outline = ZColor.Line)
            else androidx.compose.material3.lightColorScheme(primary = ZColor.Accent, onPrimary = ZColor.AccentInk,
                background = ZColor.Paper, surface = ZColor.Card, onSurface = ZColor.Ink, onBackground = ZColor.Ink,
                surfaceVariant = ZColor.Card, onSurfaceVariant = ZColor.Muted, outline = ZColor.Line)
            val view = androidx.compose.ui.platform.LocalView.current
            androidx.compose.runtime.SideEffect {
                val c = androidx.core.view.WindowCompat.getInsetsController(window, view)
                c.isAppearanceLightStatusBars = !ZTheme.dark
                c.isAppearanceLightNavigationBars = !ZTheme.dark
            }
            // Android 13+: the next launch screen follows Zelu's own dark/light switch, not the phone's.
            androidx.compose.runtime.LaunchedEffect(ZTheme.dark) {
                if (android.os.Build.VERSION.SDK_INT >= 33) splashScreen.setSplashScreenTheme(
                    if (ZTheme.dark) R.style.Theme_Zelu_SplashDark else R.style.Theme_Zelu_SplashLight)
            }
            // Sample data runs the whole app on its own storage; switching it rebuilds the app from scratch.
            val demoOn = Demo.on
            val appContext = androidx.compose.runtime.remember(demoOn) { if (demoOn) DemoContext(this) else this }
            MaterialTheme(colorScheme = scheme) {
                if (locked) LockScreen { askUnlock() }
                else androidx.compose.runtime.CompositionLocalProvider(LocalContext provides appContext) {
                    androidx.compose.runtime.key(demoOn) { ZeluApp() }
                }
            }
        }
    }
}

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
        LaunchedEffect(Unit) { crashAsk = withContext(Dispatchers.IO) { CrashLog.isNew(context) } }
        val links = androidx.compose.runtime.remember(registry) {
            registry.filter { it.value.first == "duplicate" }.entries.groupBy({ it.value.second }, { it.key })
        }
        restoreLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri -> if (uri != null) restoreUri = uri }
        val permLauncher = rememberLauncherForActivityResult(
            ActivityResultContracts.RequestMultiplePermissions(),
        ) { res ->
            val askedSms = res.containsKey(Manifest.permission.READ_SMS)
            val smsOk = if (askedSms) res[Manifest.permission.READ_SMS] == true && res[Manifest.permission.RECEIVE_SMS] == true else onbSms
            onbSms = smsOk
            onbNotif = Notifier.enabled(context)
            // Long enough to watch the preview fill in before Zelu starts reading.
            // Messages granted moves on to the nudges; answering the nudges (either way) starts the reading.
            if (askedSms && smsOk) scope.launch { delay(700); stage = Stage.NOTIF }
            else if (askedSms) permDenied = true
            else scope.launch { delay(500); stage = Stage.BACKUP }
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
                if (e == androidx.lifecycle.Lifecycle.Event.ON_START) inForeground = true
                if (e == androidx.lifecycle.Lifecycle.Event.ON_STOP) inForeground = false
                if (e == androidx.lifecycle.Lifecycle.Event.ON_RESUME) {
                    checkNotif()
                    smsOk = hasPerm()
                    // Catch up on anything the phone held back while Zelu was closed.
                    if (stage == Stage.APP && hasPerm() && System.currentTimeMillis() - lastScan > 60_000L) rescan(quick = true)
                }
            }
            lifecycleOwner.lifecycle.addObserver(obs)
            onDispose { lifecycleOwner.lifecycle.removeObserver(obs) }
        }

        // Best-effort local reminder on open: nudge about bills due within 3 days.
        LaunchedEffect(stage, reminders) {
            if (stage != Stage.APP) return@LaunchedEffect
            // Daily 9 AM check runs in the background (DueReceiver); this just makes sure it's scheduled.
            DueReminders.schedule(context)
            DailySummary.schedule(context)
            WeeklySummary.schedule(context)
        }

        LaunchedEffect(Unit) {
            // Everything saved, balances and card limits included, shows at once; the inbox check below only adds
            // what is new.
            loadAll()
            // Coming back after Android closed the app in the background (or the theme changed): stay on the screen you were on.
            if (stage == Stage.APP || stage == Stage.ACCOUNTS) {
                smsOk = hasPerm()
                if (smsOk && System.currentTimeMillis() - lastScan > 60_000L) rescan(quick = true)
                return@LaunchedEffect
            }
            stage = Stage.SPLASH
            delay(2300)                                      // the start animation takes about 1.5 s, then it is held to be read
            if (hasPerm()) { stage = Stage.APP; rescan() } else if (rows.isNotEmpty()) { stage = Stage.APP; smsOk = false } else { stage = Stage.PRIVACY }
        }

        val accounts = remember(rows) {
            listOf("All") + rows.map { it.account }.filter { it.isNotBlank() }.distinct().sorted()
        }
        // The account filter lists bank accounts only; credit cards are reached via their card tile.
        val bankAccounts = remember(accounts, registry) { accounts.filter { !it.contains(" CC") && (registry[it]?.first ?: "accepted") == "accepted" } }
        val f = Analytics.Filter(period, month, customFrom, customTo, account, type, cat)
        val list = Analytics.filter(rows, f)
        // "Exclude EMI" gives spend-after-EMI: drop EMI rows from the spend views
        // (but not when you're explicitly looking at the EMI category).
        val q = query.trim().lowercase()
        val shown = (if (excludeEmi && cat != "EMI") list.filter { it.category != "EMI" } else list)
            .let { base ->
                if (q.isBlank()) base else base.filter { r ->
                    (r.counterparty ?: "").lowercase().contains(q) ||
                        r.category.lowercase().contains(q) ||
                        r.amount.toLong().toString().contains(q)
                }
            }
        val v = Filtered(accounts, bankAccounts, f, list, shown)

        // First time (or first time after this update): once messages are read, you confirm which accounts are yours.
        LaunchedEffect(stage, rows.size, acctConfirmed) {
            if (stage == Stage.APP && !acctConfirmed && rows.isNotEmpty()) stage = Stage.ACCOUNTS
            // The old "All set" page is gone: whoever was on it carries on to their accounts, or Home.
            if (stage == Stage.DONE) stage = if (acctConfirmed) Stage.APP else Stage.ACCOUNTS
        }
        // An older install saved on the screen that has gone: carry on from the privacy picture.
        LaunchedEffect(Unit) { if (stage == Stage.WELCOME) stage = Stage.PRIVACY }
        // The first read starts when Setting up opens, and starts again if Android closed the app while it ran.
        LaunchedEffect(stage) { if (stage == Stage.SCAN && !loading && hasPerm()) rescan() }
        // Working out the accounts reads every payment, so it is done off the main thread.
        val accountBook by androidx.compose.runtime.produceState<List<AccountBook.Acct>?>(null, rows, balances, limits, registry) {
            value = withContext(Dispatchers.IO) { Storage.accountBook(context) }
        }
        androidx.compose.runtime.CompositionLocalProvider(LocalAccountInfo provides
            AccountInfo(cardNetworks, links, manualLimits, { limitAskFor = it }, { refreshCardNetworks() })) {
        when {
            stage == Stage.ACCOUNTS -> {
                val book = accountBook
                if (book == null) Box(Modifier.fillMaxSize().background(ZColor.Paper))
                else {
                    undo?.let { u -> LaunchedEffect(u) { delay(6000); if (undo === u) undo = null } }
                    AccountsScreen(book, firstRun = !acctConfirmed, undoMsg = undo?.first, onUndo = { undoLast() },
                        onSave = { plan, msg -> saveAccountPlan(plan, msg) }, onDecline = { k, t -> declineAcct(k, t) },
                        onRestore = { k -> restoreAcct(k) }, onDone = { acctFocus = null; confirmAccounts() }, rows = rows, focus = acctFocus)
                }
            }
            stage != Stage.APP -> {
                OnboardFlow(stage, permDenied, scanDone, scanTotal,
                    smsGiven = onbSms, notifGiven = onbNotif,
                    onBack = { stage = when (stage) { Stage.BACKUP -> Stage.NOTIF; Stage.NOTIF -> Stage.PERM; else -> Stage.PRIVACY } },
                    onRestore = { restoreLauncher?.launch(arrayOf("*/*")) },
                    onNext = { stage = when (stage) { Stage.WELCOME -> Stage.PRIVACY; Stage.PRIVACY -> Stage.PERM; Stage.PERM -> Stage.NOTIF; Stage.NOTIF -> Stage.BACKUP; Stage.BACKUP -> Stage.SCAN; else -> stage } },
                    onSavePassword = { pw -> Backup.setPassword(context, pw); stage = Stage.SCAN },
                    onAllow = { sms, notif ->
                        val perms = mutableListOf<String>()
                        if (sms) { perms.add(Manifest.permission.READ_SMS); perms.add(Manifest.permission.RECEIVE_SMS) }
                        if (notif && Build.VERSION.SDK_INT >= 33) perms.add("android.permission.POST_NOTIFICATIONS")
                        // Before Android 13 notifications are on already, so there is nothing to ask.
                        if (perms.isNotEmpty()) permLauncher.launch(perms.toTypedArray()) else stage = Stage.BACKUP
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
    with(s) {
        HomeScreen(s, v, accountBook)
        MonthlyBudgetDialog(s)
        MenuDialog(s, v)
        CardLimitDialog(s)
        SendersDialog(s)
        CategoriesDialog(s)
        SplitDialog(s)
        SplitChoiceDialog(s)
        PeopleSplitDialog(s)
        EraseDialog(s)
        ReadAgainDialog(s)
        HelpDialog(s)
        ReportAddressDialog(s)
        PrivacyDialog(s)
        CrashDialog(s)
        ReportDialog(s)
        DataCheckDialog(s)
        MissedDialog(s)
        AddPaymentDialog(s)
        AddTransactionDialog(s)
        BackupPasswordDialog(s)
        RestoreDialog(s)
        if (rescanRangeOpen) RescanRangeDialog(onRun = { a, b -> rescanRangeOpen = false; rescanRange(a, b) }, onDismiss = { rescanRangeOpen = false })
        ThemeDialog(s)
        PaymentDialogs(s, v)
    }
}
