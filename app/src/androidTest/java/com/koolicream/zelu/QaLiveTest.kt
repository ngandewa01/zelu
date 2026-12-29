package com.koolicream.zelu

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Test
import org.junit.runner.RunWith

// Small helpers for the checks that are driven from outside the app (messages arriving, a restart, the lock).
@RunWith(AndroidJUnit4::class)
class QaLiveTest {
    private val k = QaKit("live")
    @Test fun prep() { k.seed(QaData.rich()) { c -> Storage.saveMonthlyBudget(c, 60000.0) }
        Storage.addManualReminder(k.app, "Netflix", 199.0, Dates.shiftDays(Dates.today(), 1), true); Thread.sleep(3); Storage.addManualReminder(k.app, "Society", 2750.0, Dates.today(), true); k.log("PREP rows " + Storage.loadRows(k.app).size) }
    @Test fun dump() { val since = InstrumentationRegistry.getArguments().getString("from") ?: ""
        k.log("DUMP $since rows ${Storage.loadRows(k.app).size} newest " + Storage.loadRows(k.app).newestFirst().take(12).joinToString(" ; ") { "${it.date} ${it.direction} ${it.amount} ${it.counterparty} ${it.kind}/${it.category} ${it.account}" }) }
    @Test fun lockOn() { k.prefs("zelu_security").edit().putBoolean("lock", true).commit(); k.log("LOCK ON") }
    @Test fun lockOff() { k.prefs("zelu_security").edit().putBoolean("lock", false).commit(); k.log("LOCK OFF") }
    /** After an update: opens every tab the way a person does. */
    @Test fun after() { val k = QaKit("after"); k.step("launch") { k.launch(); k.shot("home", 2) }
        for ((n, w) in listOf("insights" to Tab.SPEND, "bills" to Tab.DUES, "payments" to Tab.PAYEES)) k.step(n) { k.nav(w); k.shot(n) }
        k.log("END") }
}
