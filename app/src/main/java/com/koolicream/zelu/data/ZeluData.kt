package com.koolicream.zelu.data

import android.Manifest
import android.app.Application
import android.content.Context
import android.content.pm.PackageManager
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.ContextCompat
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.koolicream.zelu.Analytics
import com.koolicream.zelu.CustomCats
import com.koolicream.zelu.DailySummary
import com.koolicream.zelu.Demo
import com.koolicream.zelu.DemoContext
import com.koolicream.zelu.DueReminders
import com.koolicream.zelu.IncomeCats
import com.koolicream.zelu.Ingest
import com.koolicream.zelu.Parser
import com.koolicream.zelu.Reminder
import com.koolicream.zelu.Row
import com.koolicream.zelu.SmsReader
import com.koolicream.zelu.Storage
import com.koolicream.zelu.WeeklySummary
import com.koolicream.zelu.ui.theme.Skin
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Where Zelu's payments come from: bank SMS, nothing yet, or only what you added by hand. */
enum class Mode { SMS, NEW, HAND }

/**
 * What every screen reads: the payments, bills and balances on this phone, and the look you picked. Outlives the
 * screen (a ViewModel), so turning the phone or switching the theme doesn't read everything again.
 */
class ZeluData(app: Application) : AndroidViewModel(app) {
    val context: Context = if (Demo.on) DemoContext(app) else app
    private val look = app.getSharedPreferences("zelu_theme", Context.MODE_PRIVATE)
    private val ui = app.getSharedPreferences("zelu_ui", Context.MODE_PRIVATE)

    var skin by mutableStateOf(if (look.getString("skin", "flick") == "chit") Skin.CHIT else Skin.FLICK)
        private set
    var dark by mutableStateOf(look.getBoolean("dark", false))
        private set
    /** Amounts hidden by the eye button. The same switch the widget and alerts follow. */
    val masked: Boolean get() = com.koolicream.zelu.Privacy.hideBalance

    var loaded by mutableStateOf(false)
        private set
    var reading by mutableStateOf(false)
        private set
    var smsOk by mutableStateOf(false)
    var rows by mutableStateOf<List<Row>>(emptyList())
        private set
    var reminders by mutableStateOf<List<Reminder>>(emptyList())
        private set
    var reminderState by mutableStateOf<Map<String, Boolean>>(emptyMap())
        private set
    var balances by mutableStateOf<Map<String, Pair<Double, Long>>>(emptyMap())
        private set
    var typed by mutableStateOf<Map<String, Long>>(emptyMap())
        private set
    var registry by mutableStateOf<Map<String, Pair<String, String>>>(emptyMap())
        private set
    var plan by mutableStateOf(0.0)
        private set
    val excludeEmi: Boolean get() = ui.getBoolean("exclude_emi", false)
    private var lastScan = 0L

    val mode: Mode get() = when {
        smsOk -> Mode.SMS
        rows.isEmpty() -> Mode.NEW
        else -> Mode.HAND
    }

    fun pickSkin(s: Skin) { skin = s; look.edit().putString("skin", s.key).apply() }
    fun toggleDark() { dark = !dark; look.edit().putBoolean("dark", dark).apply() }
    fun toggleMask() { com.koolicream.zelu.Privacy.setBalance(context, !masked) }

    fun hasPerm(): Boolean = context is DemoContext ||
        ContextCompat.checkSelfPermission(context, Manifest.permission.READ_SMS) == PackageManager.PERMISSION_GRANTED

    /** Everything saved on this phone, read in one go so balances never trail the payments. */
    suspend fun loadAll() {
        class L(val rows: List<Row>, val rem: List<Reminder>, val st: Map<String, Boolean>, val bal: Map<String, Pair<Double, Long>>,
                val typed: Map<String, Long>, val reg: Map<String, Pair<String, String>>, val plan: Double,
                val cats: Map<String, Pair<String, Long>>, val notCounted: Set<String>)
        val l = withContext(Dispatchers.IO) {
            IncomeCats.load(context)
            L(Storage.loadRowsAndRefunds(context).first, Storage.loadReminders(context), Storage.loadReminderState(context),
                Storage.loadBalances(context), Storage.typedBalances(context), Storage.accountRegistry(context),
                Storage.loadMonthlyBudget(context), Storage.loadCustomCats(context), Storage.notCounted(context))
        }
        CustomCats.map = l.cats
        Analytics.notCounted = l.notCounted
        reminders = l.rem; reminderState = l.st; balances = l.bal; typed = l.typed; registry = l.reg; plan = l.plan
        rows = l.rows
        loaded = true
    }

    /** Opening the app: show what's saved, then read anything new in the inbox. */
    fun start() {
        viewModelScope.launch {
            smsOk = hasPerm()
            loadAll()
            if (smsOk) rescan(quick = lastScan > 0L)
            schedule()
        }
    }

    /** Back in the app after a while: catch up on messages the phone held back. */
    fun resume() {
        val was = smsOk
        smsOk = hasPerm()
        if (smsOk && (!was || System.currentTimeMillis() - lastScan > 60_000L)) rescan(quick = was)
    }

    fun schedule() {
        DueReminders.schedule(context); DailySummary.schedule(context); WeeklySummary.schedule(context)
    }

    fun rescan(quick: Boolean = false, depth: Int = 5000) {
        if (reading) return
        viewModelScope.launch {
            reading = true
            try {
                lastScan = System.currentTimeMillis()
                withContext(Dispatchers.IO) {
                    val fresh = Storage.dataVersion(context) < Storage.PARSER_VERSION
                    val since = Storage.lastRead(context)
                    val inbox = if (quick && !fresh && since > 0L)
                        SmsReader.readInboxBetween(context, since - 2L * 86_400_000L, System.currentTimeMillis()).take(depth)
                    else SmsReader.readInbox(context, if (fresh) maxOf(depth, 20_000) else depth)
                    if (fresh) Ingest.rebuild(context, inbox) else Ingest.ingest(context, inbox)
                    Storage.setDataVersion(context, Storage.PARSER_VERSION)
                    Storage.setReadStamp(context, System.currentTimeMillis(),
                        inbox.filter { Parser.isFinancialSender(it.address) }.maxOfOrNull { it.date } ?: 0L)
                }
                loadAll()
            } finally { reading = false }
        }
    }

    /** First open: SMS and notifications were asked together; this is called with the answer. */
    fun afterPermission() {
        ui.edit().putBoolean("onboarded", true).apply()
        smsOk = hasPerm()
        if (smsOk) rescan()
    }

    val asked: Boolean get() = ui.getBoolean("onboarded", false)
}
