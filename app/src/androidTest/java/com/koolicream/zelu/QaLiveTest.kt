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
        for ((n, w) in listOf("insights" to Tab.SPEND, "bills" to Tab.DUES, "payments" to Tab.PAYEES)) k.step(n) { k.nav(w); k.settle(1200); k.shot(n) }
        fun ok(what: String, yes: Boolean) = k.log((if (yes) "CHECK ok " else "FAILED ") + what)
        k.step("passbook") { k.nav(Tab.LEDGER); k.settle(900); k.scrollHome(); k.touchTag("home-banks"); k.settle(1800); ok("the bank card opens its passbook", k.has("account-figure")); k.shot("passbook", 2); k.back(); k.settle(900); ok("and closes", !k.has("account-figure")) }
        k.step("card") { k.nav(Tab.DUES); k.settle(1800); ok("the cards are there", k.has("card-deck")); ok("with the limit you set", k.allText().contains("17,500")); k.tap("Details"); k.settle(1600); ok("Details opens the card's page", k.has("bill-page")); k.shot("card", 2); k.back(); k.settle(900) }
        k.log("END") }
}
