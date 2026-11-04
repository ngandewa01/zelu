package com.koolicream.zelu

import android.widget.Toast
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

// The main screen's reading of the inbox: a full or quick read, the first read's end, and a chosen period.
// Part of AppState: these read and change its state and save through Storage.

/**
 * Reads the inbox again. [quick] (coming back to the app) reads only what arrived since the last read, with two days'
 * overlap for messages the phone delivered late, and leaves the Missed count as it was.
 */
fun AppState.rescan(full: Boolean = false, notify: Boolean = false, depth: Int = 5000, quick: Boolean = false) {
    scope.launch {
        loading = true
        lastScan = System.currentTimeMillis()
        var added = 0
        var missed = 0
        var fresh = false
        withContext(Dispatchers.IO) {
            fresh = AppLogic.readsEverything(full, Storage.dataVersion(context), Storage.PARSER_VERSION)
            val from = AppLogic.quickReadFrom(quick, fresh, Storage.lastRead(context))
            val inbox = if (from != null) SmsReader.readInboxBetween(context, from, System.currentTimeMillis()).take(depth)
            else SmsReader.readInbox(context, AppLogic.readDepth(fresh, depth))
            val firstRun = stage == Stage.SCAN
            val onProgress: ((Int, Int) -> Unit)? = if (firstRun) ({ done, total -> scanDone = done; scanTotal = total }) else null
            if (firstRun) { scanDone = 0; scanTotal = inbox.size }
            added = (if (fresh) Ingest.rebuild(context, inbox, onProgress) else Ingest.ingest(context, inbox, onProgress)).added
            Storage.setDataVersion(context, Storage.PARSER_VERSION)
            Storage.setReadStamp(context, System.currentTimeMillis(), inbox.filter { Parser.isFinancialSender(it.address) }.maxOfOrNull { it.date } ?: 0L)
        }
        // Refresh everything (balances, card limits, fixed plan, prefs too), not just the rows. Shown before the
        // missed-message count below, which reads the inbox a second time.
        loadAll()
        loading = false
        if (!quick || fresh || added > 0) {
            missed = withContext(Dispatchers.IO) { Ingest.unreadable(context).size }
            missedCount = missed
        }
        if (stage == Stage.SCAN) finishFirstRun()
        if (notify) Toast.makeText(context, AppLogic.readMessage(full, added), Toast.LENGTH_LONG).show()
    }
}

// The first read ends here. The accounts Zelu found are taken as yours (Settings, Linked accounts, fixes any) and Home
// opens. If the person left the app while it read, a notification says it is ready.
private fun AppState.finishFirstRun() {
    scanDone = scanTotal
    homeIntro = true
    scope.launch {
        if (inForeground) delay(700) else if (Notifier.enabled(context)) Notifier.notifyReady(context, rows.size)
        confirmAccounts()
    }
}

fun AppState.rescanRange(fromDay: String, toDay: String) {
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
