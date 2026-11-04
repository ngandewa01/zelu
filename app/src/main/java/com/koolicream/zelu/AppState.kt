package com.koolicream.zelu

import android.Manifest
import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.viewModelScope
import kotlin.properties.ReadWriteProperty
import kotlin.reflect.KProperty
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.widget.Toast
import androidx.activity.result.ActivityResultLauncher
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.ContextCompat
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

// Everything the main screen keeps between taps: what was read from storage, which page and dialog are open, the
// filters, and the actions that change them. One holder, so the screen's parts (home, menu, dialogs) are separate
// functions that read it rather than one long function.
@Stable
class AppState(app: Application, private val handle: SavedStateHandle) : AndroidViewModel(app) {
    // Sample data runs on its own storage; the screen keeps a separate AppState for it (see ZeluApp). Never the
    // activity: this outlives it.
    val context: Context = if (Demo.on) DemoContext(app) else app
    val scope: CoroutineScope get() = viewModelScope

    // A value kept in the saved state, so it survives Android closing the app in the background, and observed by the
    // screen like any other state.
    private fun <T> saved(key: String, initial: T): ReadWriteProperty<Any?, T> {
        val state = mutableStateOf(handle.get<T>(key) ?: initial)
        return object : ReadWriteProperty<Any?, T> {
            override fun getValue(thisRef: Any?, property: KProperty<*>): T = state.value
            override fun setValue(thisRef: Any?, property: KProperty<*>, value: T) { state.value = value; handle[key] = value }
        }
    }

    var rows by mutableStateOf<List<Row>>(emptyList())
    // Refunds that look like they belong to an earlier spend, waiting for a Yes/No: (refund, spend).
    var refundSuggestions by mutableStateOf<List<Pair<Row, Row>>>(emptyList())
    var reminders by mutableStateOf<List<Reminder>>(emptyList())
    var reminderState by mutableStateOf<Map<String, Boolean>>(emptyMap())
    var repaid by mutableStateOf<Map<String, Double>>(emptyMap())
    var budgets by mutableStateOf<Map<String, Double>>(emptyMap())
    var budgetsOpen by saved("budgetsOpen", false)
    var savingsOpen by saved("savingsOpen", false)
    var addingBill by mutableStateOf(false)
    var fixed by mutableStateOf<Map<String, Double>>(emptyMap())
    var fixedPlan by mutableStateOf<List<FixedItem>>(emptyList())
    var notFixed by mutableStateOf<Set<String>>(emptySet())
    var fixedPaid by mutableStateOf<Set<String>>(emptySet())
    var menuOpen by mutableStateOf(false)
    var menuSection by mutableStateOf<String?>(null)   // the menu topic page open, if any
    var helpOpen by mutableStateOf(false)
    var reportOpen by mutableStateOf(false)
    var crashAsk by mutableStateOf(false)
    var emailOpen by mutableStateOf(false)
    var privacyOpen by mutableStateOf(false)
    var fullConfirm by mutableStateOf(false)
    var themeOpen by mutableStateOf(false)
    var lockOn by mutableStateOf(context.getSharedPreferences("zelu_security", android.content.Context.MODE_PRIVATE).getBoolean("lock", false))
    var undo by mutableStateOf<Pair<String, Map<String, String?>>?>(null)
    var unreadOpen by mutableStateOf(false)
    var checkOpen by mutableStateOf(false)
    // Read from the database by loadAll (not here, on the main thread, as the screen opens).
    var registry by mutableStateOf<Map<String, Pair<String, String>>>(emptyMap())
    var acctConfirmed by mutableStateOf(Storage.accountsConfirmed(context))
    var rescanRangeOpen by mutableStateOf(false)
    var check by mutableStateOf<Ingest.Check?>(null)
    var autoBackup by mutableStateOf(Backup.autoOn(context))
    var unreadList by mutableStateOf<List<RawSms>?>(null)
    var addFor by mutableStateOf<RawSms?>(null)
    var addNew by mutableStateOf(false)   // the "Add a transaction" form (cash and anything Zelu never saw a message for)
    var missedCount by mutableStateOf(0)
    var missedSeen by mutableStateOf(Storage.missedSeen(context))
    var eraseOpen by mutableStateOf(false)
    var dupOk by mutableStateOf<Set<String>>(emptySet())
    var sendersOpen by mutableStateOf(false)
    var senderList by mutableStateOf<List<Ingest.UnknownSender>?>(null)
    var catsOpen by mutableStateOf(false)
    var catOff by mutableStateOf<Set<String>>(emptySet())
    var splitFor by mutableStateOf<Row?>(null)
    // Split: first the choice (with people or into categories), then the people split itself.
    var splitChoice by mutableStateOf<Row?>(null)
    var peopleSplitFor by mutableStateOf<Row?>(null)
    var groups by mutableStateOf<Map<String, List<String>>>(emptyMap())
    var groupOf by mutableStateOf<Map<String, String>>(emptyMap())
    var duesTab by saved("duesTab", 0)
    var smsOk by mutableStateOf(true)
    var lastScan by saved("lastScan", 0L)
    var restoreUri by mutableStateOf<android.net.Uri?>(null)
    var backupPwOpen by mutableStateOf(false)
    var backupAfterPw by mutableStateOf(false)
    var rangeOpen by mutableStateOf(false)
    var newCatCallback by mutableStateOf<((String) -> Unit)?>(null)
    var balances by mutableStateOf<Map<String, Pair<Double, Long>>>(emptyMap())
    var limits by mutableStateOf<Map<String, Pair<Double, Long>>>(emptyMap())
    var cardPrefs by mutableStateOf<Map<String, Pair<Int, Double>>>(emptyMap())
    var monthlyBudget by mutableStateOf(0.0)
    var budgetDlg by mutableStateOf(false)
    // The category whose own budget is being set, from its row on the Spend page.
    var budgetFor by mutableStateOf<String?>(null)
    var lendPerson by saved<String?>("lendPerson", null)
    var borrowPerson by saved<String?>("borrowPerson", null)
    var view by saved("view", Tab.of(context.getSharedPreferences("zelu_ui", android.content.Context.MODE_PRIVATE).getString("start", Tab.LEDGER.key)))
    var period by saved("period", "month")
    var month by saved("month", Dates.todayMonth())
    var account by saved("account", "All")
    var daySel by saved("daySel", 0)
    var calOpen by mutableStateOf(false)
    // Spend page sub-tab: 0 Overview, 1 Categories, 2 Patterns.
    var askOpen by mutableStateOf(false) // category picker open for ask
    var loading by mutableStateOf(false)
    // First-run reading: how many messages are read so far, and how many there are. The Setting up screen shows them.
    var scanDone by mutableStateOf(0)
    var scanTotal by mutableStateOf(0)
    // False while the app is in the background, so a long first read can say it is finished with a notification.
    var inForeground = true
    // True from the end of the first read until Home has finished rising into view.
    var homeIntro by mutableStateOf(false)
    var type by saved("type", "all")
    var cat by saved("cat", "All")
    var excludeEmi by saved("excludeEmi", false)
    var query by saved("query", "")
    init {
        // Home is never filtered: filters moved onto the lists, so one left on from before is cleared here.
        type = "all"; cat = "All"; query = ""; account = "All"
    }
    var controlsOpen by saved("controlsOpen", false)
    var customFrom by saved("customFrom", Dates.shiftMonth(Dates.todayMonth(), -2) + "-01")
    var customTo by saved("customTo", Dates.today())
    var stage by saved("stage", Stage.SPLASH)

    // Pages opened over Home (a card, a payee, a category), newest last; Back closes the top one. Saved as their routes.
    private var pageRoutes by saved("pages", "")
    val page: Page? get() = PageStack.top(pageRoutes)
    fun open(p: Page) { pageRoutes = PageStack.push(pageRoutes, p) }
    fun back(): Boolean {
        pageRoutes = PageStack.pop(pageRoutes) ?: return false
        return true
    }

    // What account and card tiles anywhere on screen read (see LocalAccountInfo): card networks, labels joined into
    // each account, limits you typed, and which card is waiting for one.
    var cardNetworks by mutableStateOf<Map<String, String>>(emptyMap())
    var manualLimits by mutableStateOf<Set<String>>(emptySet())
    var limitAskFor by mutableStateOf<String?>(null)
    fun refreshCardNetworks() { scope.launch { cardNetworks = withContext(Dispatchers.IO) { Storage.cardNetworks(context) } } }
    var permDenied by mutableStateOf(false)
    var onbSms by mutableStateOf(false)
    var onbNotif by mutableStateOf(false)
    var detailRow by mutableStateOf<Row?>(null)
    // Linking by hand from a payment's ⋮ menu: the payment, and what to link ("refund", "purchase" or "dup").
    var linkFor by mutableStateOf<Pair<Row, String>?>(null)
    var drill by mutableStateOf<Pair<String, List<Row>>?>(null)
    var notifBlocked by mutableStateOf(false)

    // Registered by the screen each time it is drawn (Android ties them to the activity).
    var notifLauncher: ActivityResultLauncher<String>? = null
    var restoreLauncher: ActivityResultLauncher<Array<String>>? = null
    var storageLauncher: ActivityResultLauncher<String>? = null
    // What to save once storage access is given (Android 7-9 only; see Exporter.needsPermission).
    var afterStorage: (() -> Unit)? = null

    /** Runs [save] now, or first asks for storage access on Android 7-9 and runs it once given. */
    fun withStorage(save: () -> Unit) {
        val launcher = storageLauncher
        if (!Exporter.needsPermission(context) || launcher == null) { save(); return }
        afterStorage = save
        launcher.launch(Manifest.permission.WRITE_EXTERNAL_STORAGE)
    }

    fun noteMissed(n: Int) { missedCount = n; missedSeen = n; Storage.setMissedSeen(context, n) }

    fun backupNow() = withStorage {
        scope.launch {
            val body = withContext(Dispatchers.IO) { Backup.exportEncrypted(context) }
            val ok = body != null && withContext(Dispatchers.IO) {
                Exporter.exportText(context, "zelu-backup-${Dates.today()}.json", "application/json", body)
            }
            if (ok) { Backup.markManual(context); withContext(Dispatchers.IO) { Exporter.pruneBackups(context) } }
            Toast.makeText(context, if (ok) "Backup saved to Downloads/Zelu" else "Couldn't save the backup to Downloads", Toast.LENGTH_LONG).show()
        }
    }

    fun hasPerm() = context is DemoContext || ContextCompat.checkSelfPermission(context, Manifest.permission.READ_SMS) ==
        PackageManager.PERMISSION_GRANTED

    /** Reads the payments again (and the refund questions that go with them) after something changed. */
    suspend fun refreshRows() {
        val (r, refunds) = withContext(Dispatchers.IO) { Storage.loadRowsAndRefunds(context) }
        refundSuggestions = refunds
        Analytics.notCounted = withContext(Dispatchers.IO) { Storage.notCounted(context) }
        notSamePairs = withContext(Dispatchers.IO) { Storage.notSame(context) }
        Notes.byId = withContext(Dispatchers.IO) { Storage.notes(context) }
        Events.byId = withContext(Dispatchers.IO) { Storage.events(context) }
        Events.budgets = withContext(Dispatchers.IO) { Storage.eventBudgets(context) }
        rows = r
        SplitMarks.update(r)
    }

    fun reload() {
        scope.launch { loadAll() }
    }

    /** Reads everything saved (payments, balances, card limits, bills, budgets, prefs) and shows it in one go. */
    suspend fun loadAll() {
        run {
            // Read everything first, then show it in one go, so balances never trail behind the payments.
            class Loaded(
                val rows: Pair<List<Row>, List<Pair<Row, Row>>>, val reminders: List<Reminder>, val reminderState: Map<String, Boolean>,
                val repaid: Map<String, Double>, val budgets: Map<String, Double>, val monthlyBudget: Double,
                val fixed: Map<String, Double>, val balances: Map<String, Pair<Double, Long>>,
                val limits: Map<String, Pair<Double, Long>>, val manual: Set<String>,
                val cardPrefs: Map<String, Pair<Int, Double>>, val customCats: Map<String, Pair<String, Long>>,
                val registry: Map<String, Pair<String, String>>,
            )
            val l = withContext(Dispatchers.IO) {
                IncomeCats.load(context)
                Loaded(
                    Storage.loadRowsAndRefunds(context), Storage.loadReminders(context), Storage.loadReminderState(context),
                    Storage.loadRepaid(context), Storage.loadBudgets(context), Storage.loadMonthlyBudget(context),
                    Storage.loadFixed(context), Storage.loadBalances(context), Storage.loadLimits(context),
                    Storage.manualLimitKeys(context), Storage.loadCardPrefs(context), Storage.loadCustomCats(context),
                    Storage.accountRegistry(context),
                )
            }
            manualLimits = l.manual
            cardNetworks = withContext(Dispatchers.IO) { Storage.cardNetworks(context) }
            dupOk = withContext(Dispatchers.IO) { Storage.dupOk(context) }
            catOff = withContext(Dispatchers.IO) { Storage.categoriesOff(context) }
            cardPrefs = l.cardPrefs
            CustomCats.map = l.customCats
            registry = l.registry
            reminders = l.reminders; reminderState = l.reminderState; repaid = l.repaid; loadGroups()
            budgets = l.budgets; monthlyBudget = l.monthlyBudget; fixed = l.fixed
            balances = l.balances; limits = l.limits
            refundSuggestions = l.rows.second
            rows = l.rows.first
            SplitMarks.update(rows)
            scope.launch { Analytics.notCounted = withContext(Dispatchers.IO) { Storage.notCounted(context) }; rows = rows.toList() }
            // Your notes, events and "not the same" answers: read on every load, not only after a change. Read here, after
            // the payments are shown, and not in a job of their own: a late read could undo a tick made just after loading.
            fixedPlan = withContext(Dispatchers.IO) { Storage.loadFixedPlan(context) }
            notFixed = withContext(Dispatchers.IO) { Storage.notFixed(context) }
            fixedPaid = withContext(Dispatchers.IO) { Storage.fixedPaid(context) }
            Notes.byId = withContext(Dispatchers.IO) { Storage.notes(context) }
            Events.byId = withContext(Dispatchers.IO) { Storage.events(context) }
            Events.budgets = withContext(Dispatchers.IO) { Storage.eventBudgets(context) }
            notSamePairs = withContext(Dispatchers.IO) { Storage.notSame(context) }
        }
    }

    // Continue / Done on the Your accounts screen: what is shown and not removed is yours, so Zelu stops asking about it.
    fun confirmAccounts() {
        scope.launch {
            withContext(Dispatchers.IO) { Storage.confirmShownAccounts(context); Storage.setAccountsConfirmed(context) }
            acctConfirmed = true
            undo = null
            registry = withContext(Dispatchers.IO) { Storage.accountRegistry(context) }
            stage = Stage.APP
        }
    }

    fun checkNotif() { notifBlocked = !Notifier.enabled(context) }

    fun fixNotif() {
        if (Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(context, "android.permission.POST_NOTIFICATIONS") != PackageManager.PERMISSION_GRANTED)
            notifLauncher?.launch("android.permission.POST_NOTIFICATIONS")
        else Notifier.openSettings(context)
    }

    /** Messages like this one (same bank, words and place) that could take the same choice. */
    class SimilarAsk(val shape: String, val kind: Kind?, val category: String?, val title: String?, val others: List<Row>)
    var similarAsk by mutableStateOf<SimilarAsk?>(null)

    /** Payee name pairs you said are different places; Zelu won't ask about them again. */
    var notSamePairs by mutableStateOf<Set<String>>(emptySet())
    /** The account whose type you asked to change from its tile; the accounts screen opens on it. */
    var acctFocus by mutableStateOf<String?>(null)

    fun undoLast() {
        val u = undo ?: return
        undo = null
        scope.launch {
            withContext(Dispatchers.IO) { Storage.restoreSnapshot(context, u.second) }
            registry = withContext(Dispatchers.IO) { Storage.accountRegistry(context) }
            refreshRows()
            balances = withContext(Dispatchers.IO) { Storage.loadBalances(context) }
            limits = withContext(Dispatchers.IO) { Storage.loadLimits(context) }
            fixedPlan = withContext(Dispatchers.IO) { Storage.loadFixedPlan(context) }
            notFixed = withContext(Dispatchers.IO) { Storage.notFixed(context) }
            fixedPaid = withContext(Dispatchers.IO) { Storage.fixedPaid(context) }
        }
    }

    fun relink(msg: String, change: () -> Unit) {
        scope.launch {
            val snap = withContext(Dispatchers.IO) { Storage.snapshot(context) }
            withContext(Dispatchers.IO) { change() }
            registry = withContext(Dispatchers.IO) { Storage.accountRegistry(context) }
            refreshRows()
            balances = withContext(Dispatchers.IO) { Storage.loadBalances(context) }
            limits = withContext(Dispatchers.IO) { Storage.loadLimits(context) }
            undo = msg to snap
        }
    }

    fun saveAccountPlan(plan: AccountBook.Plan, msg: String) = relink(msg) { Storage.applyAccountPlan(context, plan) }
    fun declineAcct(key: String, type: String) = relink("Removed " + AccountBook.displayName(key)) { Storage.declineAccount(context, key, type) }
    fun restoreAcct(key: String) = relink("Brought back " + AccountBook.displayName(key)) { Storage.restoreAccount(context, key) }

}

// The payments the filters pick out, worked out each time the screen is drawn.
class Filtered(val accounts: List<String>, val bankAccounts: List<String>, val f: Analytics.Filter, val list: List<Row>, val shown: List<Row>)
