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
import kotlinx.coroutines.async
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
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
    var repayLog by mutableStateOf<List<Storage.RepayEntry>>(emptyList())
    var budgets by mutableStateOf<Map<String, Double>>(emptyMap())
    var budgetsOpen by saved("budgetsOpen", false)
    var monthCycleOpen by saved("monthCycleOpen", false)
    var eventsOpen by mutableStateOf(false)      // Menu > Events: every event, and a way to start one
    var newEventOpen by mutableStateOf(false)    // name an event and tick its payments
    var newEventPreset by mutableStateOf<Pair<String, List<Row>>?>(null)   // a guessed trip: its name and payments
    var savingsOpen by saved("savingsOpen", false)
    var addingBill by mutableStateOf(false)
    var fixed by mutableStateOf<Map<String, Double>>(emptyMap())
    var fixedPlan by mutableStateOf<List<FixedItem>>(emptyList())
    var notFixed by mutableStateOf<Set<String>>(emptySet())
    var fixedPaid by mutableStateOf<Set<String>>(emptySet())
    var helpOpen by mutableStateOf(false)
    var reportOpen by mutableStateOf(false)
    var crashAsk by mutableStateOf(false)
    var emailOpen by mutableStateOf(false)
    var privacyOpen by mutableStateOf(false)
    var fullConfirm by mutableStateOf(false)
    var themeOpen by mutableStateOf(false)
    var lockOn by mutableStateOf(context.getSharedPreferences("zelu_security", android.content.Context.MODE_PRIVATE).getBoolean("lock", false))
    var undo by mutableStateOf<Pair<String, Map<String, String?>>?>(null)
    /** What the message bar at the bottom says now; a screen sets it, the bar clears it. */
    internal var message by mutableStateOf<LookMessage?>(null)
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
    internal var addLeaving by mutableStateOf(false)   // the Add sheet is on its way down: the + under it turns back already
    internal var justAdded by mutableStateOf<String?>(null)   // a payment saved a moment ago: its row on Home glows once
    var addNew by mutableStateOf(false)   // the "Add a transaction" form (cash and anything Zelu never saw a message for)
    internal var addDraft: AddDraft? = null   // what the Add sheet held when the longer form was opened from it
    var addFull by mutableStateOf(false)  // the longer form: paid by a friend, split with people (opened from the Add page)
    var settingsOpen by mutableStateOf(false)   // Settings, the Rhythm Deck (settings/)
    var settingsAt by mutableStateOf(0)         // the Settings page it opens on: a DeckPage ordinal, 0 for the faceplate
    var voiceOpen by mutableStateOf(false)   // Voice entry: say payments, check them, save
    var searchOpen by mutableStateOf(false)  // Payments' own Search page
    var payeesOpen by mutableStateOf(false)  // Payments' people button: who you paid
    var payFilter by mutableStateOf(PayFilter())   // Payments' Filter sheet
    var sortIds by mutableStateOf<List<String>?>(null)   // Payments' Sort sheet: the payments it asks about, one at a time
    var missedCount by mutableStateOf(0)
    var missedSeen by mutableStateOf(Storage.missedSeen(context))
    var eraseOpen by mutableStateOf(false)
    var exportOpen by mutableStateOf(false)
    var dupOk by mutableStateOf<Set<String>>(emptySet())
    var sendersOpen by mutableStateOf(false)
    var senderList by mutableStateOf<List<Ingest.UnknownSender>?>(null)
    var catsOpen by mutableStateOf(false)
    var catOff by mutableStateOf<Set<String>>(emptySet())
    var splitFor by mutableStateOf<Row?>(null)
    // Split: first the choice (with people or into categories), then the people split itself.
    var splitChoice by mutableStateOf<Row?>(null)
    var peopleSplitFor by mutableStateOf<Row?>(null)
    var paidBackFor by mutableStateOf<Row?>(null)
    var groups by mutableStateOf<Map<String, List<String>>>(emptyMap())
    var groupOf by mutableStateOf<Map<String, String>>(emptyMap())
    var duesTab by saved("duesTab", 0)
    /** Patterns on Spend: the last 4 weeks (steady from the 1st) or this month only. */
    var patternsLast4 by saved("patternsLast4", true)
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
    // Home's longer periods that the other tabs don't have (12 months, all time, your own dates): see home/HomePeriods.kt.
    var homeExtra by saved("homeExtra", "")
    var account by saved("account", "All")
    var daySel by saved("daySel", 0)
    var calOpen by mutableStateOf(false)
    // Spend page sub-tab: 0 Overview, 1 Categories, 2 Patterns.
    var askOpen by mutableStateOf(false) // category picker open for ask
    var loading by mutableStateOf(false)
    // First-run reading: how many messages are read so far, and how many there are. The Setting up screen shows them.
    var scanDone by mutableStateOf(0)
    var scanTotal by mutableStateOf(0)
    var scanFound by mutableStateOf(0)
    // False while the app is in the background, so a long first read can say it is finished with a notification.
    var inForeground = true
    // True from the end of the first read until Home has finished rising into view.
    var homeIntro by mutableStateOf(false)
    var type by saved("type", "all")
    var cat by saved("cat", "All")
    // Kept in the app's preferences, not the saved state: a full close of the app starts from the saved state being empty.
    private val uiPrefs = app.getSharedPreferences("zelu_ui", android.content.Context.MODE_PRIVATE)
    private val excludeEmiState = mutableStateOf(LeaveOutEmis.on(app))
    var excludeEmi: Boolean
        get() = excludeEmiState.value
        set(v) {
            excludeEmiState.value = v
            try { LeaveOutEmis.set(context, v); ZeluWidget.refresh(context) } catch (e: Exception) { CrashLog.warn("AppState.excludeEmi", e) }
        }
    var query by saved("query", "")
    init {
        // Home is never filtered: filters moved onto the lists, so one left on from before is cleared here.
        type = "all"; cat = "All"; query = ""; account = "All"
        runCatching { LoanExtras.loadEmiWord(context) }
    }
    var controlsOpen by saved("controlsOpen", false)
    var customFrom by saved("customFrom", Dates.shiftMonth(Dates.todayMonth(), -2) + "-01")
    var customTo by saved("customTo", Dates.today())
    var stage by saved("stage", Stage.SPLASH)

    // Pages opened over Home (a card, a payee, a category), newest last; Back closes the top one. Saved as their routes.
    private var pageRoutes by saved("pages", "")
    val page: Page? get() = pageRoutes.lines().lastOrNull { it.isNotEmpty() }?.let { Page.of(it) }
    fun open(p: Page) { Stagger.mark(); pageRoutes = (pageRoutes.lines().filter { it.isNotEmpty() } + p.route).joinToString("\n") }
    fun back(): Boolean {
        val open = pageRoutes.lines().filter { it.isNotEmpty() }
        if (open.isEmpty()) return false
        pageRoutes = open.dropLast(1).joinToString("\n")
        return true
    }

    // What account and card tiles anywhere on screen read (see LocalAccountInfo): card networks, labels joined into
    // each account, limits you typed, and which card is waiting for one.
    var cardNetworks by mutableStateOf<Map<String, String>>(emptyMap())
    var manualLimits by mutableStateOf<Set<String>>(emptySet())
    var limitAskFor by mutableStateOf<String?>(null)
    fun refreshCardNetworks() { scope.launch { cardNetworks = withContext(Dispatchers.IO) { Storage.cardNetworks(context) } } }
    /** Android's SMS question was answered with a no during the first launch, and whether it can be asked once more. */
    internal var smsRefused by mutableStateOf<SmsRefusal?>(null)
    var onbSms by mutableStateOf(false)
    var onbNotif by mutableStateOf(false)
    var detailRow by mutableStateOf<Row?>(null)
    // Linking by hand from a payment's ⋮ menu: the payment, and what to link ("refund", "purchase" or "dup").
    var linkFor by mutableStateOf<Pair<Row, String>?>(null)
    // An open payment list ("All payments"): kept as its title and payment ids too, so it reopens after Android
    // closes Zelu in the background.
    private val drillState = mutableStateOf<Pair<String, List<Row>>?>(null)
    var drill: Pair<String, List<Row>>?
        get() = drillState.value
        set(v) { drillState.value = v; handle["drillTitle"] = v?.first; handle["drillIds"] = v?.second?.map { it.id }?.let { ArrayList(it) } }
    private fun restoreDrill(r: List<Row>) {
        if (drillState.value != null || r.isEmpty()) return
        val title = handle.get<String>("drillTitle") ?: return
        val ids = handle.get<ArrayList<String>>("drillIds")?.toHashSet() ?: return
        drillState.value = title to r.filter { it.id in ids }
    }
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

    fun noteMissed(n: Int) { missedCount = n; missedSeen = n; WholeRead.setMissed(context, n); Storage.setMissedSeen(context, n) }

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
    /** Payments to a frozen account after it was frozen count as neither (approved page: "Past payments stay, and new ones don't count"). */
    private fun frozenOut(r: List<Row>): List<Row> { val w = withoutFrozen(r, FrozenAccounts.all(context), RefundFor.byId); FrozenRows.was = w.was; return w.rows }

    /** Freezes [label] now, or with [at] null thaws it, and counts again. Gives back what stood there before, for Undo. */
    internal fun setFrozen(label: String, at: FrozenAt?): FrozenAt? { val before = FrozenAccounts.set(context, label, at); scope.launch { refreshRows() }; return before }

    suspend fun refreshRows() {
        val (r, refunds) = withContext(Dispatchers.IO) { Storage.loadRowsAndRefunds(context) }
        refundSuggestions = refunds
        Analytics.notCounted = withContext(Dispatchers.IO) { Storage.notCounted(context) }
        notSamePairs = withContext(Dispatchers.IO) { Storage.notSame(context) }
        dupOk = withContext(Dispatchers.IO) { Storage.dupOk(context) }
        Notes.byId = withContext(Dispatchers.IO) { Storage.notes(context) }
        Events.byId = withContext(Dispatchers.IO) { Storage.events(context) }
        RefundFor.byId = withContext(Dispatchers.IO) { Storage.refundFor(context) }
        Events.ready = true
        Events.budgets = withContext(Dispatchers.IO) { Storage.eventBudgets(context) }
        rows = frozenOut(r)
        RefundFor.recompute(r)
        restoreDrill(r)
        SplitMarks.update(r)
    }

    fun reload() {
        scope.launch { loadAll() }
    }

    /** True once everything saved has been read and shown (Home's own figures are in): the opening logo lifts then. */
    var loaded by mutableStateOf(false)
        private set

    /** The account list being worked out from what the last load read, for the payments, balances, limits and accounts it read (see ZeluApp). */
    internal class BookLoad(val rows: List<Row>, val balances: Map<String, Pair<Double, Long>>, val limits: Map<String, Pair<Double, Long>>,
                            val registry: Map<String, Pair<String, String>>, val book: kotlinx.coroutines.Deferred<List<AccountBook.Acct>?>) {
        fun isFor(r: List<Row>, b: Map<String, Pair<Double, Long>>, l: Map<String, Pair<Double, Long>>, g: Map<String, Pair<String, String>>) =
            r === rows && b === balances && l === limits && g === registry
    }
    internal var bookLoad: BookLoad? = null
        private set

    /** Reads everything saved (payments, balances, card limits, bills, budgets, prefs) and shows it in one go. */
    suspend fun loadAll(reader: kotlinx.coroutines.CoroutineDispatcher = Dispatchers.IO) {
        run {
            // Read everything first, then show it in one go, so balances never trail behind the payments, and the payments list is set
            // once: everything worked out from it (Home's figures, the accounts, the bills) is worked out once per load.
            class Loaded(
                val rows: Pair<List<Row>, List<Pair<Row, Row>>>, val reminders: List<Reminder>, val reminderState: Map<String, Boolean>,
                val repaid: Map<String, Double>, val budgets: Map<String, Double>, val monthlyBudget: Double,
                val fixed: Map<String, Double>, val balances: Map<String, Pair<Double, Long>>,
                val limits: Map<String, Pair<Double, Long>>, val manual: Set<String>,
                val cardPrefs: Map<String, Pair<Int, Double>>, val customCats: Map<String, Pair<String, Long>>,
                val registry: Map<String, Pair<String, String>>,
                val cardNetworks: Map<String, String>, val repayLog: List<Storage.RepayEntry>, val dupOk: Set<String>, val catOff: Set<String>,
                val notCounted: Set<String>, val fixedPlan: List<FixedItem>, val notFixed: Set<String>, val fixedPaid: Set<String>,
                val notes: Map<String, String>, val events: Map<String, String>, val refundFor: Map<String, String>,
                val eventBudgets: Map<String, Double>, val notSame: Set<String>,
                val groups: Map<String, List<String>>, val groupOf: Map<String, String>,
            )
            PerfProbe.mark("loadAll.begin")
            val l = withContext(reader) { PerfProbe.sec("loadAll.read(io)") {
                IncomeCats.load(context)
                Loaded(
                    Storage.loadRowsAndRefunds(context), Storage.loadReminders(context), Storage.loadReminderState(context),
                    Storage.loadRepaid(context), Storage.loadBudgets(context), Storage.loadMonthlyBudget(context),
                    Storage.loadFixed(context), Storage.loadBalances(context), Storage.loadLimits(context),
                    Storage.manualLimitKeys(context), Storage.loadCardPrefs(context), Storage.loadCustomCats(context),
                    Storage.accountRegistry(context),
                    Storage.cardNetworks(context), Storage.loadRepayLog(context), Storage.dupOk(context), Storage.categoriesOff(context),
                    Storage.notCounted(context), Storage.loadFixedPlan(context), Storage.notFixed(context), Storage.fixedPaid(context),
                    Storage.notes(context), Storage.events(context), Storage.refundFor(context),
                    Storage.eventBudgets(context), Storage.notSame(context),
                    Storage.loadGroups(context), Storage.groupOfSplits(context),
                )
            } }
            PerfProbe.mark("loadAll.readDone rows=${l.rows.first.size}")
            // The account list reads the same payments (kept by Storage, so not read again) and works on beside the first frame.
            val book = scope.async(QuietRead.dispatcher) { try { PerfProbe.sec("Storage.accountBook(load)") { Storage.accountBook(context) } } catch (e: Exception) { CrashLog.warn("AppState.accountBook", e); null } }
            manualLimits = l.manual
            cardNetworks = l.cardNetworks
            repayLog = l.repayLog
            dupOk = l.dupOk
            catOff = l.catOff
            cardPrefs = l.cardPrefs
            CustomCats.map = l.customCats
            registry = l.registry
            reminders = l.reminders; reminderState = l.reminderState; repaid = l.repaid
            groups = l.groups; groupOf = l.groupOf
            budgets = l.budgets; monthlyBudget = l.monthlyBudget; fixed = l.fixed
            balances = l.balances; limits = l.limits
            refundSuggestions = l.rows.second
            fixedPlan = l.fixedPlan; notFixed = l.notFixed; fixedPaid = l.fixedPaid
            // Your notes, events and "not the same" answers: read on every load, not only after a change.
            Analytics.notCounted = l.notCounted
            Notes.byId = l.notes
            Events.byId = l.events
            RefundFor.byId = l.refundFor
            Events.budgets = l.eventBudgets
            notSamePairs = l.notSame
            rows = PerfProbe.sec("loadAll.frozenOut(main)") { frozenOut(l.rows.first) }
            PerfProbe.sec("loadAll.SplitMarks.update(main)") { SplitMarks.update(rows) }
            PerfProbe.sec("loadAll.RefundFor.recompute(main)") { RefundFor.recompute(rows) }
            PerfProbe.mark("loadAll.rowsSet")
            bookLoad = BookLoad(rows, balances, limits, registry, book)
            loaded = true
            dropPaidOffLoans()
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

    /** Loans whose last EMI month has gone by come off the plan, with a note (and Undo) saying what is freed. */
    private suspend fun dropPaidOffLoans() {
        val month = Dates.todayMonth()
        val done = fixedPlan.filter { it.ends.isNotBlank() && it.ends < month }
        if (done.isEmpty()) return
        val snap = withContext(Dispatchers.IO) { Storage.snapshot(context) }
        val next = fixedPlan - done.toSet()
        fixedPlan = next
        withContext(Dispatchers.IO) { Storage.saveFixedPlan(context, next) }
        undo = (if (done.size == 1) context.getString(R.string.loan_paid_off, done[0].name, money(done[0].amount))
            else context.getString(R.string.loans_paid_off, done.size, money(done.sumOf { it.amount }))) to snap
    }

    /** Adds or changes one item of the fixed plan (matched by id). */
    fun saveFixedItem(item: FixedItem) {
        val isNew = fixedPlan.none { it.id == item.id }
        val next = fixedPlan.filter { it.id != item.id } + item
        fixedPlan = next
        scope.launch {
            val snap = withContext(Dispatchers.IO) { Storage.snapshot(context) }
            withContext(Dispatchers.IO) { Storage.saveFixedPlan(context, next) }
            // Undo takes an item straight back out, whether you added it or Zelu offered it.
            if (isNew) undo = context.getString(R.string.fixed_added, item.name) to snap
        }
    }

    /** Your own tick on a fixed item for a month: paid in cash, from another account, or a payee Zelu can't see. */
    fun toggleFixedPaid(id: String, month: String) {
        val key = "$id|$month"
        val on = key !in fixedPaid
        fixedPaid = if (on) fixedPaid + key else fixedPaid - key
        scope.launch(Dispatchers.IO) { Storage.setFixedPaid(context, key, on) }
    }

    /** "Not fixed": this payee is not offered for the plan again. */
    fun markNotFixed(payee: String) {
        notFixed = notFixed + payee.lowercase().trim()
        scope.launch {
            val snap = withContext(Dispatchers.IO) { Storage.snapshot(context) }
            withContext(Dispatchers.IO) { Storage.setNotFixed(context, payee) }
            undo = context.getString(R.string.fixed_wont_ask, niceName(payee)) to snap
        }
    }

    fun deleteFixedItem(id: String) {
        val gone = fixedPlan.firstOrNull { it.id == id } ?: return
        val next = fixedPlan.filter { it.id != id }
        fixedPlan = next
        scope.launch {
            val snap = withContext(Dispatchers.IO) { Storage.snapshot(context) }
            withContext(Dispatchers.IO) { Storage.saveFixedPlan(context, next) }
            undo = context.getString(R.string.fixed_removed, gone.name) to snap
        }
    }

    fun setFixed(name: String, amount: Double) {
        scope.launch {
            withContext(Dispatchers.IO) { Storage.setFixed(context, name, amount) }
            fixed = withContext(Dispatchers.IO) { Storage.loadFixed(context) }
        }
    }

    // Two messages for one payment: hide the one that says less (it is the same payment), or keep both (they are two).
    fun hideDuplicate(a: Row, b: Row) {
        fun info(r: Row) = (if (!r.counterparty.isNullOrBlank()) 1 else 0) + (if (!r.ref.isNullOrBlank()) 1 else 0)
        val drop = if (info(b) > info(a)) a else b
        decide(drop.id, Kind.IGNORE, "Duplicate", null, false)
    }

    fun keepBothDuplicates(a: Row, b: Row) {
        scope.launch {
            withContext(Dispatchers.IO) { Storage.markDupOk(context, a.id + "|" + b.id) }
            dupOk = withContext(Dispatchers.IO) { Storage.dupOk(context) }
        }
    }

    fun answerRefund(refundId: String, yes: Boolean, purchaseId: String? = null) {
        scope.launch {
            val snap = withContext(Dispatchers.IO) { Storage.snapshot(context) }
            withContext(Dispatchers.IO) { Storage.setRefundLink(context, refundId, yes); Storage.setRefundFor(context, refundId, if (yes) purchaseId else null) }
            refreshRows()
            undo = (if (yes) "Refund matched to the spend" else "Refund kept separate") to snap
        }
    }

    fun setBudget(category: String, amount: Double) {
        scope.launch {
            withContext(Dispatchers.IO) { Storage.setBudget(context, category, amount) }
            budgets = withContext(Dispatchers.IO) { Storage.loadBudgets(context) }
        }
    }

    fun setCardPref(account: String, day: Int, budget: Double) {
        scope.launch {
            withContext(Dispatchers.IO) { Storage.setCardPref(context, account, day, budget) }
            cardPrefs = withContext(Dispatchers.IO) { Storage.loadCardPrefs(context) }
            monthlyBudget = withContext(Dispatchers.IO) { Storage.loadMonthlyBudget(context) }
        }
    }

    fun markReminder(id: String, done: Boolean?) {
        scope.launch {
            withContext(Dispatchers.IO) { Storage.setReminderDone(context, id, done) }
            // With your word taken back nothing is stored: the bill stays unpaid on screen while its list is read again.
            reminderState = withContext(Dispatchers.IO) { Storage.loadReminderState(context) }.let { if (done == null) it + (id to false) else it }
            reminders = withContext(Dispatchers.IO) { Storage.loadReminders(context) }
        }
    }

    fun loadGroups() {
        scope.launch {
            groups = withContext(Dispatchers.IO) { Storage.loadGroups(context) }
            groupOf = withContext(Dispatchers.IO) { Storage.groupOfSplits(context) }
        }
    }

    /** Saves a split with people: your share keeps the payment's category, each person's share is money lent to them. */
    fun savePeopleSplit(t: Row, yours: Double, shares: List<Pair<String, Double>>, group: String?) {
        scope.launch {
            val parts = listOf(yours to t.category) + shares.map { (who, amt) -> amt to Storage.PERSON_PART + who }
            withContext(Dispatchers.IO) {
                Storage.setSplit(context, t.id, parts.filter { it.first > 0.004 })
                Storage.setGroupOfSplit(context, t.id, group)
            }
            refreshRows()
            groupOf = withContext(Dispatchers.IO) { Storage.groupOfSplits(context) }
        }
    }

    /** Deletes a payment: it leaves every list and total. Undo brings it back. */
    fun deletePayment(r: Row) {
        scope.launch {
            val snap = withContext(Dispatchers.IO) { Storage.snapshot(context) }
            val base = r.id.substringBefore('#')
            withContext(Dispatchers.IO) {
                Storage.setSplit(context, base, null)
                Storage.setGroupOfSplit(context, base, null)
                Storage.setOverride(context, base, Kind.IGNORE, Storage.DELETED)
            }
            refreshRows()
            undo = context.getString(R.string.payment_deleted) to snap
        }
    }

    /** Takes a split apart again: the payment is one row, whole, with its category. */
    fun removeSplit(r: Row) {
        scope.launch {
            val snap = withContext(Dispatchers.IO) { Storage.snapshot(context) }
            val base = r.id.substringBefore('#')
            withContext(Dispatchers.IO) { Storage.setSplit(context, base, null); Storage.setGroupOfSplit(context, base, null) }
            refreshRows()
            groupOf = withContext(Dispatchers.IO) { Storage.groupOfSplits(context) }
            undo = context.getString(R.string.split_removed) to snap
        }
    }

    /** A refund you matched by hand: it nets against the purchase's category, the way an automatic match does. */
    fun linkRefund(refund: Row, purchase: Row) {
        scope.launch {
            val snap = withContext(Dispatchers.IO) { Storage.snapshot(context) }
            withContext(Dispatchers.IO) { Storage.setOverride(context, refund.id, Kind.REFUND, purchase.category); Storage.setRefundFor(context, refund.id, purchase.id) }
            refreshRows()
            undo = context.getString(R.string.refund_linked, purchase.category) to snap
        }
    }

    /** Unties a refund from its purchase: it is money in again, counted on its own. */
    fun unlinkRefund(refund: Row) {
        scope.launch {
            val snap = withContext(Dispatchers.IO) { Storage.snapshot(context) }
            withContext(Dispatchers.IO) {
                Storage.setRefundFor(context, refund.id, null); Storage.clearOverride(context, refund.id); Storage.setRefundLink(context, refund.id, false)
            }
            refreshRows()
            undo = "Refund unlinked" to snap
        }
    }

    /** Two messages for one payment, matched by hand: the other one is hidden as a duplicate. */
    fun linkDuplicate(keep: Row, drop: Row) {
        scope.launch {
            val snap = withContext(Dispatchers.IO) { Storage.snapshot(context) }
            withContext(Dispatchers.IO) { Storage.setOverride(context, drop.id, Kind.IGNORE, "Duplicate") }
            refreshRows()
            undo = context.getString(R.string.duplicate_hidden) to snap
        }
    }

    /** The payment page's switch: off leaves the payment out of every total, on counts it again as exactly what it was. */
    fun setCounted(r: Row, counted: Boolean) {
        scope.launch {
            val snap = withContext(Dispatchers.IO) { Storage.snapshot(context) }
            val base = r.id.substringBefore('#')
            withContext(Dispatchers.IO) {
                Storage.setNotCounted(context, r.id, !counted)
                // Switched off before this mark existed (it was turned into "Ignore"): count it again as spending or income.
                if (counted && r.kind == Kind.IGNORE && Storage.overrideOf(context, r.id)?.first == Kind.IGNORE.key)
                    Storage.setOverride(context, r.id, if (r.direction == Dir.DEBIT) Kind.EXPENSE else Kind.INCOME, r.category.takeIf { it != "Ignore" } ?: "Unknown")
            }
            refreshRows()
            undo = context.getString(if (counted) R.string.counted_again else R.string.not_counted_now) to snap
        }
    }

    fun saveGroup(name: String, members: List<String>) {
        scope.launch {
            withContext(Dispatchers.IO) { Storage.saveGroup(context, name, members) }
            groups = withContext(Dispatchers.IO) { Storage.loadGroups(context) }
        }
    }

    fun setRepayment(personKey: String, amount: Double) {
        scope.launch {
            withContext(Dispatchers.IO) { Storage.setRepaid(context, personKey, amount) }
            repaid = withContext(Dispatchers.IO) { Storage.loadRepaid(context) }
            repayLog = withContext(Dispatchers.IO) { Storage.loadRepayLog(context) }
        }
    }

    /**
     * Reads the inbox again. [quick] (coming back to the app) reads only what arrived since the last read, with two days'
     * overlap for messages the phone delivered late, and leaves the Missed count as it was.
     */
    // The first read stops at a number of messages. When it did, the oldest one read (ms), so Home can offer the rest.
    var olderSkippedFrom by mutableStateOf(context.getSharedPreferences("zelu_ui", android.content.Context.MODE_PRIVATE).getLong("older_from", 0L))
    fun dismissOlder() {
        olderSkippedFrom = 0L
        context.getSharedPreferences("zelu_ui", android.content.Context.MODE_PRIVATE).edit().putLong("older_from", -1L).apply()
    }

    fun rescan(full: Boolean = false, notify: Boolean = false, depth: Int = 5000, quick: Boolean = false) {
        scope.launch {
            PerfProbe.mark("rescan.begin quick=$quick full=$full")
            // A read of the whole inbox at a start waits until Home is up, so it doesn't hold back the first screen.
            if (!quick && stage == Stage.APP) kotlinx.coroutines.withTimeoutOrNull(4_000L) { androidx.compose.runtime.snapshotFlow { Opening.done }.first { it } }
            loading = true
            lastScan = System.currentTimeMillis()
            var added = 0
            var missed = 0
            var fresh = false
            var reload = true
            var whole: List<RawSms>? = null
            withContext(Dispatchers.IO) {
                fresh = full || Storage.dataVersion(context) < Storage.PARSER_VERSION
                val since = Storage.lastRead(context)
                val readAt = System.currentTimeMillis()
                val inbox = if (quick && !fresh && since > 0L)
                    SmsReader.readInboxBetween(context, since - 2L * 86_400_000L, System.currentTimeMillis()).take(depth)
                else SmsReader.readInbox(context, if (fresh) maxOf(depth, 20_000) else depth)
                PerfProbe.mark("rescan.inboxRead n=${inbox.size} fresh=$fresh")
                if (!quick) {
                    val limit = if (fresh) maxOf(depth, 20_000) else depth
                    val sp = context.getSharedPreferences("zelu_ui", android.content.Context.MODE_PRIVATE)
                    val from = if (inbox.size >= limit && depth < 100_000) (inbox.minOfOrNull { it.date } ?: 0L) else 0L
                    // A whole-inbox read clears it; a dismissed note stays dismissed.
                    if (sp.getLong("older_from", 0L) != -1L || depth >= 100_000) {
                        sp.edit().putLong("older_from", from).apply(); olderSkippedFrom = from
                    }
                }
                // Progress feeds the first-launch reading screen, also when that screen opens while a read is already running.
                val onProgress: (Int, Int, Int) -> Unit = { done, total, found -> if (stage == Stage.SCAN) { scanDone = done; scanTotal = total; scanFound = found } }
                if (stage == Stage.SCAN) { scanDone = 0; scanTotal = inbox.size; scanFound = 0 }
                added = PerfProbe.sec("rescan.ingest(io) n=${inbox.size} fresh=$fresh") { (if (fresh) Ingest.rebuild(context, inbox, onProgress) else Ingest.ingest(context, inbox, onProgress)).added }
                Storage.setDataVersion(context, Storage.PARSER_VERSION)
                if (!quick || fresh) WholeRead.done(context)
                // Nothing added and nothing new since the last read: what is shown is already what is saved (the usual start).
                reload = WholeRead.reloadAfter(fresh, added, inbox.maxOfOrNull { it.date } ?: 0L, since)
                // The time the read began, so a message that lands while it runs counts as new next time.
                Storage.setReadStamp(context, readAt, inbox.filter { Parser.isFinancialSender(it.address) }.maxOfOrNull { it.date } ?: 0L)
                if (!quick || fresh) whole = inbox
            }
            // Refresh everything (balances, card limits, fixed plan, prefs too), not just the rows. Shown before the
            // missed-message count below.
            PerfProbe.mark("rescan.ioDone added=$added reload=$reload")
            if (reload) loadAll() else PerfProbe.mark("rescan.noReload")
            loading = false
            PerfProbe.mark("rescan.loadAllDone")
            if (!quick || fresh || added > 0) {
                // A whole read already holds the newest messages: they are looked through again, not read from the inbox again.
                val inbox = whole
                missed = withContext(Dispatchers.IO) { PerfProbe.sec("rescan.unreadable(io) reuse=${inbox != null}") { Ingest.unreadable(context, inbox = inbox).size } }
                missedCount = missed; WholeRead.setMissed(context, missed)
            } else if (missedCount == 0) missedCount = WholeRead.missed(context)
            if (stage == Stage.SCAN) finishFirstRun()
            if (notify) Toast.makeText(context, if (full) "Read everything again" else if (added == 0) "Nothing new in your messages" else plural(added, "new payment", "new payments") + " found", Toast.LENGTH_LONG).show()
        }
    }

    // The first read ends here. The accounts Zelu found are taken as yours (Settings, Linked accounts, fixes any) and Home
    // opens. If the person left the app while it read, a notification says it is ready.
    private fun finishFirstRun() {
        scanDone = scanTotal
        scanFound = rows.size
        homeIntro = true
        scope.launch {
            if (inForeground) delay(1800) else if (Notifier.enabled(context)) Notifier.notifyReady(context, rows.size)
            confirmAccounts()
        }
    }

    fun rescanRange(fromDay: String, toDay: String) {
        scope.launch {
            loading = true
            var found = 0
            var added = 0
            var missed = 0
            withContext(Dispatchers.IO) {
                val from = Dates.parse(fromDay).timeInMillis
                val to = Dates.parse(toDay).timeInMillis + 86_400_000L - 1
                val inbox = SmsReader.readInboxBetween(context, from, to)
                found = inbox.count { Parser.isFinancialSender(it.address) }
                added = Ingest.ingest(context, inbox).added
                missed = Ingest.unreadable(context).size
            }
            missedCount = missed
            reload()
            loading = false
            Toast.makeText(context, plural(found, "bank message", "bank messages") + " in that period · " +
                (if (added == 0) "nothing new" else plural(added, "new payment", "new payments")), Toast.LENGTH_LONG).show()
        }
    }

    fun checkNotif() { notifBlocked = !Notifier.enabled(context) }

    fun fixNotif() {
        if (Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(context, "android.permission.POST_NOTIFICATIONS") != PackageManager.PERMISSION_GRANTED)
            notifLauncher?.launch("android.permission.POST_NOTIFICATIONS")
        else Notifier.openSettings(context)
    }

    // decisions
    fun decide(id: String, kind: Kind, category: String, payee: String?, rememberIt: Boolean) {
        val remember = rememberIt && !Classifier.onlyThisOne(payee, category)
        val shape = shapeOf(id)
        scope.launch {
            val snap = withContext(Dispatchers.IO) { Storage.snapshot(context) }
            withContext(Dispatchers.IO) {
                Storage.setOverride(context, id, kind, category)
                if (remember && !payee.isNullOrBlank()) Storage.setPayeeRule(context, payee, kind, category)
            }
            refreshRows()
            askOpen = false
            undo = (if (remember && !payee.isNullOrBlank()) "Moved $payee to $category" else "Moved to $category") to snap
            // No payee name: offer the messages of the same shape, ticked, so you choose which of them follow.
            if (remember && payee.isNullOrBlank()) askSimilar(id, shape, kind, category, null)
        }
    }

    /** Messages like this one (same bank, words and place) that could take the same choice. */
    class SimilarAsk(val shape: String, val kind: Kind?, val category: String?, val title: String?, val others: List<Row>)
    var similarAsk by mutableStateOf<SimilarAsk?>(null)

    private fun askSimilar(id: String, shape: String?, kind: Kind?, category: String?, title: String?) {
        if (shape == null) return
        val others = rows.filter { it.id != id && !it.id.contains('#') && MessageShape.key(it.raw, it.source) == shape }
        if (others.isEmpty()) {
            // Nothing else yet: remember it quietly for new messages like this one.
            scope.launch(Dispatchers.IO) {
                if (title != null) Storage.setTitle(context, shape, title) else if (kind != null && category != null) Storage.setShapeRule(context, shape, kind, category)
            }
            return
        }
        similarAsk = SimilarAsk(shape, kind, category, title, others)
    }

    /** Your answer to "Apply to similar messages?": the ticked ones follow; with future on, new ones will too. */
    fun applySimilar(ask: SimilarAsk, picked: Set<String>, future: Boolean) {
        similarAsk = null
        scope.launch {
            val snap = withContext(Dispatchers.IO) { Storage.snapshot(context) }
            withContext(Dispatchers.IO) {
                ask.others.forEach { r ->
                    val on = r.id in picked
                    if (ask.title != null) {
                        if (on) Storage.setTitle(context, r.id, ask.title) else if (future) Storage.keepNoTitle(context, r.id)
                    } else if (ask.kind != null && ask.category != null) {
                        // An unticked one keeps what it has, even once new messages like it follow your choice.
                        if (on) Storage.setOverride(context, r.id, ask.kind, ask.category) else if (future) Storage.setOverride(context, r.id, r.kind, r.category)
                    }
                }
                if (future) {
                    if (ask.title != null) Storage.setTitle(context, ask.shape, ask.title)
                    else if (ask.kind != null && ask.category != null) Storage.setShapeRule(context, ask.shape, ask.kind, ask.category)
                }
            }
            refreshRows()
            undo = context.getString(R.string.applied_to_n_similar, picked.size) to snap
        }
    }

    /** Several payments moved to one category at once; with remember, their payees (or message shapes) learn it too. */
    fun moveMany(list: List<Row>, kind: Kind, category: String, remember: Boolean) {
        if (list.isEmpty()) return
        scope.launch {
            val snap = withContext(Dispatchers.IO) { Storage.snapshot(context) }
            withContext(Dispatchers.IO) {
                list.forEach { r ->
                    Storage.setOverride(context, r.id, kind, category)
                    if (remember && kind != Kind.INCOME && kind != Kind.IGNORE) {
                        if (!r.counterparty.isNullOrBlank()) Storage.setPayeeRule(context, r.counterparty, kind, category)
                        else MessageShape.key(r.raw, r.source)?.let { Storage.setShapeRule(context, it, kind, category) }
                    }
                }
            }
            refreshRows()
            undo = context.getString(R.string.moved_n_payments, list.size, if (category in CustomCats.names) customLabel(category) else category) to snap
        }
    }

    /** Files a bill's payments under the category given for each, and new ones to [payee] under the first (sayEmi). */
    fun fileEmi(to: List<Pair<String, String>>, payee: String) {
        if (to.isEmpty()) return
        scope.launch {
            withContext(Dispatchers.IO) {
                to.forEach { (id, cat) -> Storage.setOverride(context, id, Kind.EXPENSE, cat) }
                Storage.setPayeeRule(context, payee, Kind.EXPENSE, to.first().second)
            }
            refreshRows()
        }
    }

    /** The message shape of a payment that has no payee name of its own, or null. */
    private fun shapeOf(id: String): String? = rows.firstOrNull { it.id == id }
        ?.takeIf { it.counterparty.isNullOrBlank() }?.let { MessageShape.key(it.raw, it.source) }

    /** Payee name pairs you said are different places; Zelu won't ask about them again. */
    var notSamePairs by mutableStateOf<Set<String>>(emptySet())
    /** The account whose type you asked to change from its tile; the accounts screen opens on it. */
    var acctFocus by mutableStateOf<String?>(null)
    fun setNote(id: String, note: String) {
        scope.launch {
            val snap = withContext(Dispatchers.IO) { Storage.snapshot(context) }
            withContext(Dispatchers.IO) { Storage.setNote(context, id, note) }
            refreshRows()
            undo = context.getString(if (note.isBlank()) R.string.note_removed else R.string.note_saved) to snap
        }
    }

    /** Puts payments in an event ("" takes them out), undone together. */
    fun setEvent(ids: List<String>, event: String) {
        scope.launch {
            val snap = withContext(Dispatchers.IO) { Storage.snapshot(context) }
            withContext(Dispatchers.IO) { ids.forEach { Storage.setEvent(context, it, event) } }
            refreshRows()
            undo = context.getString(if (event.isBlank()) R.string.event_removed else R.string.event_added, event) to snap
        }
    }

    /** Several events renamed at once (grouping "Goa trip" and "Ooty trip" as "Trip – Goa", "Trip – Ooty"), with one Undo. */
    fun renameEvents(pairs: List<Pair<String, String>>) {
        scope.launch {
            val snap = withContext(Dispatchers.IO) { Storage.snapshot(context) }
            withContext(Dispatchers.IO) {
                pairs.forEach { (from, to) ->
                    Events.byId.filterValues { it == from }.keys.forEach { Storage.setEvent(context, it, to) }
                    Events.budgets[from]?.let { Storage.setEventBudget(context, to, it); Storage.setEventBudget(context, from, 0.0) }
                }
            }
            refreshRows()
            undo = "${pairs.size} events grouped" to snap
        }
    }

    /** A new name for an event: every payment in it, and its budget, follow. */
    fun renameEvent(from: String, to: String) {
        val name = to.trim()
        if (name.isEmpty() || name == from) return
        scope.launch {
            val snap = withContext(Dispatchers.IO) { Storage.snapshot(context) }
            val ids = Events.byId.filterValues { it == from }.keys
            withContext(Dispatchers.IO) {
                ids.forEach { Storage.setEvent(context, it, name) }
                Events.budgets[from]?.let { Storage.setEventBudget(context, name, it); Storage.setEventBudget(context, from, 0.0) }
            }
            refreshRows()
            undo = context.getString(R.string.event_renamed, name) to snap
        }
    }

    /** Ends an event: its payments stay as they are, only the event goes. */
    fun deleteEvent(name: String) {
        scope.launch {
            val snap = withContext(Dispatchers.IO) { Storage.snapshot(context) }
            val ids = Events.byId.filterValues { it == name }.keys
            withContext(Dispatchers.IO) { ids.forEach { Storage.setEvent(context, it, "") }; Storage.setEventBudget(context, name, 0.0) }
            refreshRows()
            undo = context.getString(R.string.event_deleted, name) to snap
        }
    }

    fun setEventBudget(event: String, rupees: Double) {
        scope.launch {
            withContext(Dispatchers.IO) { Storage.setEventBudget(context, event, rupees) }
            Events.budgets = withContext(Dispatchers.IO) { Storage.eventBudgets(context) }
        }
    }

    /** Deletes one of your own categories. Its payments, and the payees that were filed under it, move to [moveTo]. */
    fun deleteCategory(name: String, moveTo: String) {
        scope.launch {
            val snap = withContext(Dispatchers.IO) { Storage.snapshot(context) }
            val inCat = rows.filter { it.category == name }
            val kind = when { moveTo == "Investment" -> Kind.INVEST; moveTo in IncomeCats.all -> Kind.INCOME; else -> Kind.EXPENSE }
            withContext(Dispatchers.IO) {
                inCat.forEach { Storage.setOverride(context, it.id, kind, moveTo) }
                inCat.mapNotNull { it.counterparty?.takeIf { c -> c.isNotBlank() } }.distinct()
                    .forEach { Storage.setPayeeRule(context, it, kind, moveTo) }
                Storage.setBudget(context, name, 0.0)
                Storage.removeCustomCat(context, name)
            }
            CustomCats.map = withContext(Dispatchers.IO) { Storage.loadCustomCats(context) }
            budgets = withContext(Dispatchers.IO) { Storage.loadBudgets(context) }
            refreshRows()
            undo = context.getString(R.string.category_deleted, customLabel(name)) to snap
        }
    }

    /** The same note on several payments at once, undone together. */
    fun setNotes(ids: List<String>, note: String) {
        scope.launch {
            val snap = withContext(Dispatchers.IO) { Storage.snapshot(context) }
            withContext(Dispatchers.IO) { ids.forEach { Storage.setNote(context, it, note) } }
            refreshRows()
            undo = context.getString(R.string.note_saved) to snap
        }
    }

    fun markNotSame(a: String, b: String) {
        val k = PayeeMatch.pairKey(a, b)
        notSamePairs = notSamePairs + k
        scope.launch(Dispatchers.IO) { Storage.setNotSame(context, k) }
    }

    fun renamePayee(from: String, to: String) {
        scope.launch {
            val snap = withContext(Dispatchers.IO) { Storage.snapshot(context) }
            withContext(Dispatchers.IO) { Storage.setAlias(context, from, to) }
            refreshRows()
            undo = (if (to.isBlank()) "Name reset" else "Renamed to ${to.trim()}") to snap
        }
    }

    fun retitle(id: String, title: String) {
        scope.launch {
            val snap = withContext(Dispatchers.IO) { Storage.snapshot(context) }
            val shape = shapeOf(id)
            withContext(Dispatchers.IO) { Storage.setTitle(context, id, title) }
            refreshRows()
            undo = "Title changed" to snap
            // A payment with no payee name: offer the same title to messages like it.
            if (title.isNotBlank()) askSimilar(id, shape, null, null, title.trim())
        }
    }

    /** One name for several payments at once (a loan's EMIs), undone together. */
    fun retitleAll(ids: List<String>, title: String) {
        if (ids.isEmpty()) return
        scope.launch {
            val snap = withContext(Dispatchers.IO) { Storage.snapshot(context) }
            withContext(Dispatchers.IO) { ids.forEach { Storage.setTitle(context, it, title) } }
            refreshRows()
            undo = "Title changed" to snap
        }
    }

    /** Takes back a payment just typed in, for the message bar's Undo. */
    fun forget(id: String) {
        scope.launch { withContext(Dispatchers.IO) { Storage.setOverride(context, id, Kind.IGNORE, Storage.DELETED) }; refreshRows() }
    }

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


    // Saved data is read as soon as this state is made, beside the first frame, not after it; the start waits for this read (startLoad).
    // Last in the class, so every value above is set before the read can use them.
    // It reads on a thread that gives way to drawing: the first frame isn't slowed, and the read uses what the frame leaves over.
    private val firstLoad = scope.launch { loadAll(QuietRead.dispatcher) }
    private var firstLoadTaken = false
    /** The start's load: the one begun when this state was made, or a new one when the screen is made again (Android closed it, the theme changed). */
    suspend fun startLoad() { if (!firstLoadTaken) { firstLoadTaken = true; firstLoad.join() } else loadAll() }
}

// A page opened over Home. [route] is how it is kept in the saved state.
sealed class Page(val route: String) {
    data class Card(val account: String) : Page("card:$account")
    /** A savings or current account: balance, its line over 3 months, this month in and out, its payments. */
    data class Account(val account: String) : Page("account:$account")
    data class Payee(val name: String) : Page("payee:$name")
    /** Money that keeps coming from one place (salary, rent, interest): its months, usual amount and usual day. */
    data class Income(val name: String) : Page("income:$name")
    data class Category(val name: String) : Page("category:$name")
    /** A wedding, a trip: its total, budget, split by category and payments. */
    data class Event(val name: String) : Page("event:$name")
    /** The fixed plan: monthly, quarterly and yearly money-outs, and what to set aside for them. */
    object Fixed : Page("fixed")
    /** Every loan: EMIs a month, each loan's progress and months, part-payments and calculators. */
    object Loans : Page("loans")
    /** The New Year steps: loans, insurance, household, savings and the everyday budget. */
    object NewYear : Page("newyear")

    companion object {
        fun of(route: String): Page? = when {
            route.startsWith("card:") -> Card(route.removePrefix("card:"))
            route.startsWith("account:") -> Account(route.removePrefix("account:"))
            route.startsWith("payee:") -> Payee(route.removePrefix("payee:"))
            route.startsWith("income:") -> Income(route.removePrefix("income:"))
            route.startsWith("category:") -> Category(route.removePrefix("category:"))
            route.startsWith("event:") -> Event(route.removePrefix("event:"))
            route == "fixed" -> Fixed
            route == "loans" -> Loans
            route == "newyear" -> NewYear
            else -> null
        }
    }
}

// The payments the filters pick out, worked out each time the screen is drawn.
class Filtered(val accounts: List<String>, val bankAccounts: List<String>, val f: Analytics.Filter, val list: List<Row>, val shown: List<Row>)

/** Threads for work that may go on beside the first frames (the start's read, the account list): they give way to drawing. */
internal object QuietRead {
    val dispatcher: kotlinx.coroutines.CoroutineDispatcher by lazy {
        java.util.concurrent.Executors.newFixedThreadPool(2) { r ->
            Thread({ android.os.Process.setThreadPriority(android.os.Process.THREAD_PRIORITY_BACKGROUND); r.run() }, "zelu-quiet").apply { isDaemon = true }
        }.asCoroutineDispatcher()
    }
}
