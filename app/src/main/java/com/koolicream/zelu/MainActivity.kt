package com.koolicream.zelu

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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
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

    // A tapped notification while Zelu is open: go where it points (Dues, or that payment).
    override fun onNewIntent(intent: android.content.Intent) {
        super.onNewIntent(intent)
        DeepLink.read(intent)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        CatNames.uncategorised = getString(R.string.unknown_label)
        super.onCreate(savedInstanceState)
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
        // New installs start light (Aurora, dark off); a choice made in Look always wins.
        ZTheme.dark = sp.getBoolean("dark", false)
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
            MaterialTheme(colorScheme = scheme, typography = zTypography()) {
                if (locked) LockScreen { askUnlock() }
                else androidx.compose.runtime.CompositionLocalProvider(LocalContext provides appContext, androidx.compose.foundation.LocalIndication provides PressScale) {
                    androidx.compose.runtime.key(demoOn) {
                        // While sample data is on, a strip on top of every screen says so, with a way straight out.
                        if (demoOn) androidx.compose.foundation.layout.Column(Modifier.fillMaxSize()) {
                            SampleDataStrip { Demo.set(this@MainActivity, false) }
                            Box(Modifier.weight(1f)) { ZeluApp() }
                        } else ZeluApp()
                    }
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
            if (askedSms && smsOk) scope.launch { delay(400); stage = Stage.SCAN }
            else if (askedSms) permDenied = true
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
                    // Allowed in Android settings: carry on instead of leaving them on "Open settings".
                    if (stage == Stage.PERM && smsOk) { onbSms = true; stage = Stage.SCAN }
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
            // The animated start screen plays once, on a fresh install. After that Zelu opens straight to your money; the
            // phone's own launch screen covers the load.
            if (!hasPerm() && rows.isEmpty()) {
                stage = Stage.SPLASH
                delay(1500)                                  // the start animation takes about 1.5 s, then it is held to be read
            }
            if (hasPerm()) { stage = Stage.APP; rescan() } else if (rows.isNotEmpty()) { stage = Stage.APP; smsOk = false } else { stage = Stage.PERM }
        }

        val accounts = remember(rows) {
            listOf("All") + rows.map { it.account }.filter { it.isNotBlank() }.distinct().sorted()
        }
        // The account filter lists bank accounts only; credit cards are reached via their card tile.
        val bankAccounts = remember(accounts, registry) { accounts.filter { !it.contains(" CC") && (registry[it]?.first ?: "accepted") == "accepted" } }
        val f = Analytics.Filter(period, month, customFrom, customTo, account, type, cat)
        // Worked out once per change of payments or filters, not on every redraw: tab switches stay smooth.
        val list = remember(rows, f) { Analytics.filter(rows, f) }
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
        LaunchedEffect(Unit) { if (stage == Stage.WELCOME || stage == Stage.PRIVACY || stage == Stage.NAME || stage == Stage.MONTH) stage = Stage.PERM }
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
                if (book == null) Box(Modifier.fillMaxSize().zPage())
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
                    onBack = { },
                    onRestore = { restoreLauncher?.launch(arrayOf("*/*")) },
                    onDemo = { Demo.set(context, true) },
                    onNext = { stage = when (stage) { Stage.PERM, Stage.NOTIF, Stage.BACKUP -> Stage.SCAN; else -> Stage.PERM } },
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
        MenuDialog(s, v)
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
        SplitChoiceDialog(s)
        PeopleSplitDialog(s)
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
        var lastTab by remember { mutableStateOf(view) }
        // A new tab starts already faded and to the side in its very first frame (set here, not after it has drawn once),
        // so it never flashes in place before sliding.
        val tabDir = (Tab.entries.indexOf(view) - Tab.entries.indexOf(lastTab)).let { if (it > 0) 1f else if (it < 0) -1f else 0f }
        val pageAlpha = remember(view) { Animatable(if (tabDir == 0f) 1f else 0f) }
        val pageShift = remember(view) { Animatable(tabDir) }
        // After the first read, Home is not simply there: it rises into view.
        val intro = remember { Animatable(if (homeIntro) 0f else 1f) }
        LaunchedEffect(Unit) { if (homeIntro) { intro.animateTo(1f, tween(500, easing = ZEaseOut)); homeIntro = false } }
        // The payments marked on Home's Recent strip: nothing sorted them, a refund may belong to a purchase, or a message came twice.
        val attention = remember(rows, refundSuggestions, dupOk) { Analytics.attention(rows, refundSuggestions, Analytics.possibleDuplicates(rows, dupOk)) }
        LaunchedEffect(view) {                              // each tab opens where you left it, sliding in from the side of the tab tapped
            lastTab = view
            // One motion for the whole page: the cards don't also rise one by one, which made the change feel jumpy.
            launch { pageShift.animateTo(0f, tween(260, easing = ZEaseOut)) }
            pageAlpha.animateTo(1f, tween(200, easing = ZEaseOut))
        }
        Box(Modifier.fillMaxSize().zPage()) {
            // Page colour behind the status bar, drawn on top, so scrolled content never runs under the clock.
            Box(Modifier.fillMaxWidth().windowInsetsTopHeight(WindowInsets.statusBars).background(ZColor.Paper)
                .align(Alignment.TopCenter).zIndex(1f))
            Column(
                Modifier.fillMaxSize().verticalScroll(pageScroll)
                    .windowInsetsPadding(WindowInsets.navigationBars)
                    .padding(start = 18.dp, end = 18.dp, top = 46.dp, bottom = if (view == Tab.DUES || view == Tab.LEDGER) 170.dp else 110.dp),
            ) {
                val advActiveTop = type != "all" || cat != "All" || query.isNotBlank() || account != "All" || excludeEmi
                var calcOpen by remember { mutableStateOf(false) }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.weight(1f)) { BrandBar(Profile.name(screen)) }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        if (loading) CheckingPill()
                        // Filters live on the lists themselves (All transactions), so Home always shows everything.
                        TopIcon(stringResource(R.string.calculator), onClick = { calcOpen = true }) { CalcIcon() }
                        TopIcon(stringResource(R.string.menu), onClick = { menuOpen = true }, dot = missedCount > missedSeen, dotLabel = "new messages to check") { MenuIcon() }
                    }
                }
                if (calcOpen) CalculatorDialog { calcOpen = false }
                Spacer(Modifier.height(14.dp))

                // A new account showed up in your messages after you set things up.
                val pendingAccts = remember(accountBook, registry, acctConfirmed) {
                    if (!acctConfirmed) emptyList()
                    else accountBook.orEmpty().filter { !it.declined && it.key !in registry && it.count > 0 && (it.count >= 2 || it.balance != null || it.limit != null || it.type == "loan") }
                }
                pendingAccts.firstOrNull()?.let { c ->
                    Row(Modifier.fillMaxWidth().padding(bottom = 12.dp).zCard(zRound(20.dp)).border(1.dp, ZColor.Accent, zRound(20.dp))
                        .clickable { stage = Stage.ACCOUNTS }.padding(start = 14.dp, end = 10.dp, top = 10.dp, bottom = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(if (pendingAccts.size == 1) "New account found" else "${pendingAccts.size} new accounts found", color = ZColor.Ink, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                            Text(AccountBook.displayName(c.key) + " · " + plural(c.count, "payment", "payments"), color = ZColor.InkSoft, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                        Text(stringResource(R.string.review), color = ZColor.Accent, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(horizontal = 10.dp))
                    }
                }
                if (!smsOk) {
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
                if (view != Tab.DUES) Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp),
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
                if (controlsOpen) Dialog(onDismissRequest = { controlsOpen = false }) {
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


                Spacer(Modifier.height(8.dp))
                if (notifBlocked) Row(
                    Modifier.fillMaxWidth().padding(bottom = 12.dp).clip(zRound(16.dp)).background(ZColor.OrangeSoft)
                        .clickable { fixNotif() }.padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    androidx.compose.material3.Icon(Icons.Rounded.Warning, null, tint = ZColor.Accent, modifier = Modifier.size(20.dp))
                    Spacer(Modifier.width(10.dp))
                    Column(Modifier.weight(1f)) {
                        Text(stringResource(R.string.alerts_are_off), color = ZColor.Ink, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                        Text(stringResource(R.string.allow_notifications_to_get_instant), color = ZColor.InkSoft, fontSize = 12.sp)
                    }
                    Spacer(Modifier.width(8.dp))
                    Text(stringResource(R.string.turn_on), color = ZColor.Accent, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                }
                // Only the new page is drawn, fading in. A Column (not a Box) so the page's parts stack top to bottom.
                Column(Modifier.fillMaxWidth().graphicsLayer { alpha = pageAlpha.value * intro.value; translationY = (1f - intro.value) * 48.dp.toPx(); translationX = pageShift.value * 24.dp.toPx() }) {
                val pageView = view
                // A burst of spending around a flight or hotel: offer to group it as an event, once per trip.
                if (pageView == Tab.LEDGER) {
                    val hints = remember { context.getSharedPreferences("zelu_hints", android.content.Context.MODE_PRIVATE) }
                    var tripNo by remember { mutableStateOf(hints.getStringSet("trip_no", emptySet()) ?: emptySet()) }
                    val trip = remember(rows, Events.byId, tripNo, Events.ready) { if (!Events.ready) null else TripGuess.find(rows, Dates.today(), tripNo) { Events.of(it) != null } }
                    trip?.let { t ->
                        val span = if (t.from == t.to) prettyDate(t.from) else prettyDate(t.from) + " – " + prettyDate(t.to)
                        Row(Modifier.fillMaxWidth().padding(top = 10.dp).zCard(zRound(20.dp))
                            .border(1.dp, ZColor.Line, zRound(20.dp)).padding(14.dp)) {
                            Box(Modifier.size(34.dp).clip(androidx.compose.foundation.shape.CircleShape).background(ZColor.Tile), contentAlignment = Alignment.Center) {
                                androidx.compose.material3.Icon(androidx.compose.material.icons.Icons.Rounded.Flight, null, tint = ZColor.Accent, modifier = Modifier.size(18.dp))
                            }
                            Spacer(Modifier.width(10.dp))
                            Column(Modifier.weight(1f)) {
                                Text(stringResource(R.string.trip_guess_title, span), color = ZColor.Ink, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                                MutedText(stringResource(R.string.trip_guess_sub, t.rows.size, money(t.rows.sumOf { it.amount })), 12)
                                Row(Modifier.padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                                    Text(stringResource(R.string.trip_guess_make), color = ZColor.AccentInk, fontSize = 13.sp, fontWeight = FontWeight.SemiBold,
                                        modifier = Modifier.zFill(zRound(24.dp), ZColor.Accent).clickable {
                                            newEventPreset = (context.getString(R.string.trip_guess_name, MONTH_ABBR[t.from.substring(5, 7).toInt() - 1])) to t.rows
                                            newEventOpen = true
                                        }.padding(horizontal = 16.dp, vertical = 15.dp))
                                    Text(stringResource(R.string.no_label), color = ZColor.Muted, fontSize = 13.sp, fontWeight = FontWeight.SemiBold,
                                        modifier = Modifier.clip(zRound(10.dp)).clickable {
                                            tripNo = tripNo + t.key; hints.edit().putStringSet("trip_no", tripNo).apply()
                                        }.padding(horizontal = 12.dp, vertical = 8.dp))
                                }
                            }
                        }
                    }
                }
                // You owe someone (they paid for you) and a payment to them has just gone out: ask if it is the payback.
                // Yes settles what you owe and keeps the payment out of your spending, so it isn't counted twice.
                if (pageView == Tab.LEDGER) {
                    val hints = remember { context.getSharedPreferences("zelu_hints", android.content.Context.MODE_PRIVATE) }
                    var payNo by remember { mutableStateOf(hints.getStringSet("payback_no", emptySet()) ?: emptySet()) }
                    val ask = remember(rows, repaid, payNo) {
                        val owed = personBalances(rows, repaid).filter { it.borrowedLeft > 0.5 }
                        val since = Dates.shiftDays(Dates.today(), -10)
                        rows.asSequence().filter { r -> r.direction == Dir.DEBIT && r.date >= since && r.id !in payNo && r.source != "manual" &&
                            (r.kind == Kind.EXPENSE || r.kind == Kind.TRANSFER || r.kind == Kind.LENT) }
                            .sortedByDescending { it.ms }
                            .mapNotNull { r ->
                                val cp = (r.counterparty ?: "").lowercase()
                                owed.firstOrNull { p ->
                                    val first = p.name.trim().split(" ").first().lowercase()
                                    first.length >= 3 && cp.contains(first) && r.amount <= p.borrowedLeft + 1.0
                                }?.let { r to it }
                            }.firstOrNull()
                    }
                    ask?.let { (r, p) ->
                        Column(Modifier.fillMaxWidth().padding(top = 10.dp).zCard(zRound(20.dp))
                            .border(1.dp, ZColor.Line, zRound(20.dp)).padding(14.dp)) {
                            Text(stringResource(R.string.payback_title, niceName(p.name)), color = ZColor.Ink, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                            MutedText(stringResource(R.string.payback_sub, money(r.amount), niceName(r.counterparty ?: p.name), prettyDate(r.date), money(p.borrowedLeft)), 12)
                            Row(Modifier.padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                                Text(stringResource(R.string.payback_yes), color = ZColor.AccentInk, fontSize = 13.sp, fontWeight = FontWeight.SemiBold,
                                    modifier = Modifier.zFill(zRound(24.dp), ZColor.Accent).clickable {
                                        val key = "b:" + p.name.lowercase().trim()
                                        setRepayment(key, (repaid[key] ?: 0.0) + r.amount)
                                        decide(r.id, Kind.TRANSFER, "Repayment", r.counterparty, false)
                                        payNo = payNo + r.id; hints.edit().putStringSet("payback_no", payNo).apply()
                                    }.padding(horizontal = 16.dp, vertical = 15.dp))
                                Text(stringResource(R.string.payback_no), color = ZColor.Muted, fontSize = 13.sp, fontWeight = FontWeight.SemiBold,
                                    modifier = Modifier.clip(zRound(10.dp)).clickable {
                                        payNo = payNo + r.id; hints.edit().putStringSet("payback_no", payNo).apply()
                                    }.padding(horizontal = 12.dp, vertical = 8.dp))
                            }
                        }
                    }
                }
                // The first read stopped before the oldest messages: say from when, and offer the rest.
                if (pageView == Tab.LEDGER && olderSkippedFrom > 0L && !loading) Row(Modifier.fillMaxWidth().padding(top = 10.dp)
                    .zCard(zRound(20.dp), outline = true)
                    .padding(start = 12.dp, top = 4.dp, bottom = 4.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(stringResource(R.string.payments_from, prettyDate(Dates.fmtMs(olderSkippedFrom))), color = ZColor.InkSoft, fontSize = 13.sp,
                        modifier = Modifier.weight(1f))
                    Text(stringResource(R.string.read_older) + " ›", color = ZColor.Accent, fontSize = 13.sp, fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.clip(zRound(10.dp)).clickable { rescan(notify = true, depth = 100_000) }.padding(10.dp))
                    ZGlyph("✕", color = ZColor.Muted, fontSize = 14.sp, modifier = Modifier.clip(zRound(10.dp))
                        .clickable { dismissOlder() }.padding(10.dp))
                }
                when (pageView) {
                    Tab.LEDGER -> LedgerView(rows, shown, f, accounts, month, account, daySel,
                        { daySel = if (daySel == it) 0 else it },
                        { detailRow = it }, { title, r -> drill = title to r }, excludeEmi,
                        repaid, { lendPerson = it }, { borrowPerson = it }, fixed, { budgetsOpen = true }, balances, limits, reminders, { open(Page.Card(it)) }, { excludeEmi = !excludeEmi }, { budgetDlg = true }, { view = Tab.DUES }, reminderState, attention, budgets = budgets, onMarkReminder = s::markReminder, onOpenLoans = { open(Page.Loans) },
                        onChangeType = { a -> acctFocus = a; stage = Stage.ACCOUNTS },
                        onDeclineAccount = { a -> declineAcct(a, AccountBook.guessType(a)) },
                        onSetBudget = { amt, noEmi ->
                            scope.launch { withContext(Dispatchers.IO) { Storage.saveMonthlyBudget(context, amt) }; monthlyBudget = amt }
                            if (noEmi) excludeEmi = true
                        },
                        onOpenSpend = { view = Tab.SPEND }, monthlyBudget = monthlyBudget, onAdd = { addNew = true },
                        onOpenPeople = { duesTab = 2; view = Tab.DUES },
                        onOpenAccount = { open(Page.Account(it)) }, repayLog = repayLog)
                    Tab.SPEND -> {
                        // Last month, compared fairly: only up to today's date while this month is running, and without EMI
                        // when this month's view leaves it out. (Comparing part of this month with all of last month showed
                        // "▼10%" right above a same-days "▲112%".)
                        val prevByCat = remember(rows, period, month, account, excludeEmi, cat, MonthCycle.rule) { if (period == "month") {
                            val cutDay = if (month == Dates.todayMonth()) MonthCycle.dayIndex(month, Dates.today()) else 99
                            val prevM = Dates.shiftMonth(month, -1)
                            Analytics.categoryTotals(rows.filter { MonthCycle.dayIndex(prevM, it.date) <= cutDay }, prevM, account)
                                .let { m -> if (excludeEmi && cat != "EMI") m - "EMI" else m }
                        } else emptyMap() }
                        val isMonth = f.period == "month"
                        // Patterns are about everyday spending: EMI and rent land on one fixed day and would make that
                        // weekday look the heaviest, so they are left out (unless that is the filter).
                        val fixedCats = setOf("EMI", "Rent")
                        val flexShown = remember(shown, cat) { if (cat in fixedCats) shown else shown.filter { it.category !in fixedCats } }
                        // Every month's spending under the same filters, for the twelve-month strip.
                        val spendRows = remember(rows, account, excludeEmi, cat) {
                            rows.filter { (it.kind == Kind.EXPENSE || Analytics.isPairedRefund(it)) && (account == "All" || it.account == account) &&
                                !(excludeEmi && it.category == "EMI") && (cat == "All" || it.category == cat) }
                        }
                        // The same number as Home: spending less refunds linked to it.
                        val total = remember(shown) { Analytics.summarize(shown).spent }
                        // One page: the month and its strip, the categories, three patterns, and the days.
                        BucketsView(shown, prevByCat, budgets, { budgetsOpen = true },
                            monthlyBudget = monthlyBudget, onEditMonthly = { budgetDlg = true }, onSetBudget = { budgetFor = it }, onOpenCategory = { open(Page.Category(it)) },
                            showSummary = false, showCategories = true,
                            slot = {
                                if (isMonth) MonthCard(spendRows, month, total, if (cat == "All") monthlyBudget else budgets[cat] ?: 0.0, { month = it; daySel = 0 },
                                    fixedPayees = fixedPlan.map { it.payee }, tabRows = if (excludeEmi && cat != "EMI") rows.filter { it.category != "EMI" } else rows,
                                    onSetBudget = { v -> if (cat == "All") scope.launch { withContext(Dispatchers.IO) { Storage.saveMonthlyBudget(context, v) }; monthlyBudget = v } else setBudget(cat, v) })
                                else if (f.period == "week") DayBars(spendRows, Dates.shiftDays(Dates.today(), -6), Dates.today())
                                else if (f.period in setOf("3m", "6m", "year", "all")) PeriodCard(spendRows, f.period, total,
                                    { m -> period = "month"; month = m; daySel = 0 },
                                    { y -> if (y == Dates.todayMonth().take(4)) period = "year" else { customFrom = "$y-01-01"; customTo = "$y-12-31"; period = "custom" }; daySel = 0 })
                            },
                            prevLabel = sameDaysLabel(month),
                            footer = { EventsBlock(rows, shown, onNew = { newEventOpen = true }) { open(Page.Event(it)) } },
                        ) { title, rs -> drill = title to rs }
                        val wFrom: String; val wTo: String
                        if (isMonth) {
                            wFrom = MonthCycle.range(month).first
                            wTo = if (month == Dates.todayMonth()) Dates.today() else MonthCycle.range(month).second
                        } else {
                            val ds = shown.filter { it.kind == Kind.EXPENSE }.map { it.date }
                            wFrom = ds.minOrNull() ?: Dates.today(); wTo = (ds.maxOrNull() ?: Dates.today()).coerceAtMost(Dates.today())
                        }
                        // A month's patterns: by default the last 4 weeks up to today (or to that month's end), so each weekday
                        // counts four times and the cards are steady from the 1st; or this month only, with the switch.
                        val pFrom: String; val pTo: String; val pRows: List<Row>
                        if (isMonth && patternsLast4) {
                            pTo = wTo; pFrom = Dates.shiftDays(wTo, -27)
                            pRows = spendRows.filter { it.kind == Kind.EXPENSE && (cat in fixedCats || it.category !in fixedCats) }
                        } else { pFrom = wFrom; pTo = wTo; pRows = flexShown }
                        val pats = spendPatterns(pRows, pFrom, pTo)
                        // Which pattern is open, and which of its bars: the calendar below rings the days that bar's payments fall on.
                        var pOpen by remember { mutableStateOf<Int?>(null) }
                        var pPick by remember { mutableStateOf<Int?>(null) }
                        val mark = pOpen?.let { o -> pats.getOrNull(o)?.let { p ->
                            val c = (pPick ?: p.top).coerceIn(0, p.labels.lastIndex)
                            PatternMark(p.short + " · " + p.labels[c], p.rowsFor(c).map { it.date }.toSet())
                        } }
                        PatternsBlock(pats, { detailRow = it }, pOpen, pPick, { pOpen = it }, { pPick = it },
                            last4 = if (isMonth) patternsLast4 else null, onLast4 = { patternsLast4 = it }, onSeeAll = { t, r -> drill = t to r })
                        if (isMonth) {
                            // Your spending: the calendar, in vs out and vs usual behind one switch. The picked day's payments stay under it.
                            val calBlock: @Composable (Boolean, Boolean) -> Unit = { cal, list -> DailyCalendarBlock(rows, shown, f, month, account, daySel,
                                { daySel = if (daySel == it) 0 else it }, { detailRow = it }, showCal = cal, showList = list, excludeEmi = excludeEmi && cat != "EMI",
                                budget = if (cat == "All") monthlyBudget else budgets[cat] ?: 0.0,
                                mark = mark, onClearMark = { pOpen = null; pPick = null }, onMonth = { month = it; daySel = 0 }) }
                            // The days of the month: the calendar, and the picked day's payments under it (In vs out and Vs usual are tabs on the month card).
                            calBlock(true, false)
                            calBlock(false, true)
                        }
                    }
                    Tab.BUCKETS -> {
                        // While the month runs, the same days of last month: day 8 against 1–8 Oct, never all of October.
                        val prevByCat = remember(rows, period, month, account, MonthCycle.rule) { if (period == "month") {
                            val cutDay = if (month == Dates.todayMonth()) MonthCycle.dayIndex(month, Dates.today()) else 99
                            val prevM = Dates.shiftMonth(month, -1)
                            Analytics.categoryTotals(rows.filter { MonthCycle.dayIndex(prevM, it.date) <= cutDay }, prevM, account)
                        } else emptyMap() }
                        BucketsView(shown, prevByCat, budgets, { budgetsOpen = true },
                            monthlyBudget = monthlyBudget, onEditMonthly = { budgetDlg = true }, onSetBudget = { budgetFor = it }, onOpenCategory = { open(Page.Category(it)) },
                            prevLabel = sameDaysLabel(month)) { title, rows -> drill = title to rows }
                    }
                    Tab.PAYEES -> PayeesView(shown, { title, rows -> drill = title to rows },
                        remember(rows, fixed) { Analytics.fixedSet(rows, Dates.todayMonth(), fixed) }, rows,
                        periodLabel = rangeLabel,
                        onOpenPayee = { open(Page.Payee(it)) }, onMerge = { from, into -> renamePayee(from, into) })
                    Tab.INVEST -> InvestView(rows) { title, r -> drill = title to r }
                    Tab.DUES -> RemindersView(reminders, rows, reminderState, s::markReminder,
                        onMandatesChanged = { scope.launch { reminders = withContext(Dispatchers.IO) { Storage.loadReminders(context) } } },
                        onAdd = { n, a, d, r -> scope.launch {
                            withContext(Dispatchers.IO) { Storage.addManualReminder(context, n, a, d, r) }
                            reminders = withContext(Dispatchers.IO) { Storage.loadReminders(context) } } },
                        onRemove = { id -> scope.launch {
                            withContext(Dispatchers.IO) { Storage.removeManualReminder(context, id) }
                            reminders = withContext(Dispatchers.IO) { Storage.loadReminders(context) } } },
                        adding = addingBill, setAdding = { addingBill = it },
                        tab = duesTab, onTab = { duesTab = it },
                        people = { PeopleTab(rows, repaid, groups, groupOf, { lendPerson = it }, { borrowPerson = it }) { t, r -> drill = t to r } },
                        planPill = {
                            // The fixed plan lives behind this pill; a dot means Zelu has a payment to ask about on the plan page.
                            val hint = remember(rows, fixedPlan, notFixed) { FixedPlan.suggestions(rows, fixedPlan, notFixed, Dates.todayMonth()).isNotEmpty() }
                            HeroPill(if (fixedPlan.isEmpty()) stringResource(R.string.set_up_plan) else stringResource(R.string.plan_pill, money(FixedPlan.setAside(fixedPlan))),
                                dot = hint) { open(Page.Fixed) }
                        },
                        planBar = remember(fixedPlan, rows, fixedPaid) { if (fixedPlan.isEmpty()) null else monthProgress(fixedPlan, rows, Dates.todayMonth(), fixedPaid) })
                }
                }
            }
            // Dues: add a bill; Home: add a payment. A round + button that stays put while the page scrolls.
            if (view == Tab.DUES || view == Tab.LEDGER) Box(
                Modifier.align(Alignment.BottomEnd).windowInsetsPadding(WindowInsets.navigationBars).padding(end = 18.dp, bottom = 84.dp)
                    .size(56.dp).zFill(CircleShape, ZColor.Accent)
                    .clickable { if (view == Tab.DUES) addingBill = true else addNew = true }
                    .then(if (view == Tab.LEDGER) Modifier.testTag("add-transaction") else Modifier)
                    .buttonLabel(if (view == Tab.DUES) "Add bill" else "Add payment"),
                contentAlignment = Alignment.Center,
            ) { androidx.compose.material3.Icon(Icons.Rounded.Add, null, tint = ZColor.AccentInk, modifier = Modifier.size(28.dp)) }
            BottomNav(view, Modifier.align(Alignment.BottomCenter)) { view = it; daySel = 0; DuesUndo.shown = null }
            if (view == Tab.DUES) DuesUndoBar(Modifier.align(Alignment.BottomCenter).windowInsetsPadding(WindowInsets.navigationBars).padding(bottom = 96.dp, start = 16.dp, end = 16.dp))
            // Back closes the Undo pill first.
            androidx.activity.compose.BackHandler(DuesUndo.shown != null) { DuesUndo.shown = null }
            undo?.let { u ->
                LaunchedEffect(u) { delay(6000); if (undo === u) undo = null }
                Row(Modifier.align(Alignment.BottomCenter).windowInsetsPadding(WindowInsets.navigationBars).padding(start = 16.dp, end = 16.dp, bottom = 88.dp).fillMaxWidth()
                    .clip(zRound(14.dp)).background(ZColor.Ink).padding(start = 16.dp, end = 6.dp, top = 4.dp, bottom = 4.dp),
                    verticalAlignment = Alignment.CenterVertically) {
                    Text(u.first, color = ZColor.Paper, fontSize = 13.sp, modifier = Modifier.weight(1f), maxLines = 2, overflow = TextOverflow.Ellipsis)
                    Text(stringResource(R.string.undo), color = ZColor.Accent, fontSize = 13.sp, fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.clip(zRound(10.dp)).clickable { undoLast() }.padding(horizontal = 14.dp, vertical = 12.dp))
                }
            }
            // A page opened over Home; Back closes it.
            androidx.activity.compose.BackHandler(page != null) { back() }
            // Back is one step: another tab goes back to the start tab first; on the start tab it asks before leaving.
            val backCtx = LocalContext.current
            val backView = androidx.compose.ui.platform.LocalView.current
            val startTab = Tab.of(backCtx.getSharedPreferences("zelu_ui", android.content.Context.MODE_PRIVATE).getString("start", Tab.LEDGER.key))
            var leaveAsk by remember { mutableStateOf(false) }
            androidx.activity.compose.BackHandler(page == null && !Picking.active && view != startTab) { if (view == Tab.SPEND && daySel != 0) daySel = 0 else { view = startTab; daySel = 0 } }
            androidx.activity.compose.BackHandler(page == null && !Picking.active && view == startTab && !leaveAsk) { leaveAsk = true }
            if (leaveAsk) LeaveSheet(onStay = { leaveAsk = false }, onLeave = { leaveAsk = false; generateSequence(backView.context) { (it as? android.content.ContextWrapper)?.baseContext }.filterIsInstance<android.app.Activity>().firstOrNull()?.finish() })
            // Picking several payments: Back ends picking first; the bar moves them all to one category.
            androidx.activity.compose.BackHandler(Picking.active) { Picking.clear() }
            // Kept in Picking too, so a full-page list opened over this screen (its own window) shows the same bar.
            val bar: @Composable () -> Unit = {
                PickBar(onMove = { list, k, c, rem -> moveMany(list, k, c, rem) }, onNewCat = { cb -> newCatCallback = cb },
                    onNote = { list, n -> setNotes(list.map { it.id.substringBefore('#') }.distinct(), n) },
                    onRename = { list, n -> retitleAll(list.map { it.id }, n) },
                    onEvent = { list, n -> setEvent(list.map { it.id.substringBefore('#') }.distinct(), n) })
            }
            Picking.bar = bar
            bar()
            // Every date picker in the app, in the theme's colours.
            DatePickHost()
            TimePickHost()
            similarAsk?.let { a -> SimilarDialog(a, onApply = { picked, future -> applySimilar(a, picked, future) }, onDismiss = { similarAsk = null }) }
            when (val p = page) {
                is Page.Card -> {
                    val a = p.account
                    CardDetailScreen(
                        account = a, allRows = rows, limit = limits[a]?.let { it.first - Analytics.cardUsedSince(rows, a, it) }, reminders = reminders,
                        reminderState = reminderState, pref = cardPrefs[a],
                        onSavePref = { d, b -> setCardPref(a, d, b) },
                        onMarkPaid = { id -> markReminder(id, true) },
                        onRowClick = { detailRow = it }, onBack = { back() },
                    )
                }
                is Page.Account -> AccountPage(p.account, rows, balances[p.account], onBack = { back() }, onRowClick = { detailRow = it },
                    onRecategorize = { payee, id, kind, cat -> decide(id, kind, cat, payee, true) }, onNewCat = { cb -> newCatCallback = cb })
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
                        onDelete = { back(); deleteEvent(e) })
                }
                null -> {}
            }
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
        Text(stringResource(R.string.turn_off_sample), color = ZColor.Ink, fontSize = 12.sp, fontWeight = FontWeight.SemiBold,
            modifier = Modifier.zCard(zRound(12.dp)).clickable { onTurnOff() }
                .padding(horizontal = 10.dp, vertical = 5.dp))
    }
}
