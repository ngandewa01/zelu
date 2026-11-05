package com.koolicream.zelu

import androidx.lifecycle.SavedStateHandle
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

// The main screen's ViewModel with its real storage (database, decisions, undo), on the JVM: messages are read in,
// then the actions you take on the screen are checked against what is saved and shown.
@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class AppStateTest {
    private val app get() = RuntimeEnvironment.getApplication()
    private val day = 1773556200000L   // 15 March 2026, midday in India

    private val inbox = listOf(
        RawSms("AX-HDFCBK-S", "Rs.250.00 debited from A/c XX1234 on 10-03-26 to ZOMATO. UPI Ref No 629112345678.", day),
        RawSms("AX-HDFCBK-S", "Rs.1,200.00 debited from A/c XX1234 on 11-03-26 to UBER INDIA. UPI Ref No 629112345679.", day),
    )

    @Before fun setUp() {
        // The screen's work runs at once on the test thread, and the database each test opens is its own.
        Dispatchers.setMain(UnconfinedTestDispatcher())
        ZeluDb::class.java.getDeclaredField("real").apply { isAccessible = true }.set(null, null)
        Storage.eraseAll(app)
        Ingest.ingest(app, inbox)
    }

    @After fun tearDown() = Dispatchers.resetMain()

    private fun loaded(handle: SavedStateHandle = SavedStateHandle()) = AppState(app, handle).also { runBlocking { it.loadAll() } }

    // The actions save on a background thread and then show the result: wait (briefly) for it.
    private fun waitFor(what: String, ok: () -> Boolean) {
        val until = System.currentTimeMillis() + 5_000
        while (!ok()) {
            if (System.currentTimeMillis() > until) throw AssertionError("Timed out waiting for: $what")
            Thread.sleep(20)
        }
    }

    private fun AppState.payment(payee: String) = rows.first { it.counterparty == payee }

    @Test fun messagesReadInAreShown() {
        val s = loaded()
        assertEquals(setOf("Zomato", "Uber"), s.rows.mapNotNull { it.counterparty }.toSet())
        assertEquals(250.0, s.payment("Zomato").amount, 0.001)
    }

    @Test fun movingAPaymentSavesItAndUndoPutsItBack() {
        val s = loaded()
        val before = s.payment("Zomato").category
        val target = if (before == "Travel") "Shopping" else "Travel"
        s.decide(s.payment("Zomato").id, Kind.EXPENSE, target, null, false)
        waitFor("the move") { s.payment("Zomato").category == target }
        // Saved: a fresh screen reads it back the same.
        assertEquals(target, loaded().payment("Zomato").category)
        // The list changes a moment before Undo is offered, as on screen: press it once it is there.
        waitFor("Undo to be offered") { s.undo != null }
        assertNotNull(s.undo)
        s.undoLast()
        waitFor("the undo") { s.payment("Zomato").category == before }
        assertNull(s.undo)
    }

    @Test fun aDeletedPaymentLeavesTheListsAndUndoBringsItBack() {
        val s = loaded()
        val zomato = s.payment("Zomato")
        s.deletePayment(zomato)
        // Gone from every list and total: no longer a counted payment (it may stay listed as ignored).
        fun counted() = s.rows.any { it.id == zomato.id && it.kind != Kind.IGNORE }
        waitFor("the delete") { !counted() }
        assertEquals(Kind.IGNORE.key to Storage.DELETED, Storage.overrideOf(app, zomato.id))
        waitFor("Undo to be offered") { s.undo != null }
        s.undoLast()
        waitFor("the undo") { counted() }
    }

    @Test fun movingSeveralTeachesTheirPayees() {
        val s = loaded()
        s.moveMany(s.rows, Kind.EXPENSE, "Shopping", remember = true)
        waitFor("the move") { s.rows.all { it.category == "Shopping" } }
        // A new message from a payee you taught is filed the same way.
        Ingest.ingest(app, listOf(RawSms("AX-HDFCBK-S", "Rs.90.00 debited from A/c XX1234 on 12-03-26 to ZOMATO. UPI Ref No 629112345680.", day)))
        val again = loaded()
        assertEquals("Shopping", again.rows.first { it.ref == "629112345680" }.category)
    }

    @Test fun aSplitWithAPersonIsSavedAsTheirShare() {
        val s = loaded()
        val uber = s.payment("Uber")
        s.savePeopleSplit(uber, 400.0, listOf("Ravi" to 800.0), null)
        waitFor("the split") { s.rows.any { it.kind == Kind.LENT && it.counterparty == "Ravi" } }
        assertEquals(800.0, s.rows.first { it.kind == Kind.LENT }.amount, 0.001)
        assertEquals(listOf(400.0 to uber.category, 800.0 to Storage.PERSON_PART + "Ravi"), Storage.loadSplits(app)[uber.id])
    }

    @Test fun aFixedTickIsSaved() {
        val s = loaded()
        s.toggleFixedPaid("rent", "2026-03")
        assertTrue("rent|2026-03" in s.fixedPaid)
        waitFor("the save") { "rent|2026-03" in Storage.fixedPaid(app) }
        s.toggleFixedPaid("rent", "2026-03")
        waitFor("the second save") { "rent|2026-03" !in Storage.fixedPaid(app) }
    }

    @Test fun renamingAnEventMovesItsPayments() {
        val s = loaded()
        val ids = s.rows.map { it.id }
        s.setEvent(ids, "Goa")
        waitFor("the event") { ids.all { Events.byId[it] == "Goa" } }
        s.renameEvent("Goa", "  Goa 2026 ")
        waitFor("the rename") { ids.all { Events.byId[it] == "Goa 2026" } }
        assertEquals("Goa 2026", Storage.events(app)[ids.first()])
    }

    @Test fun openPagesSurviveTheScreenBeingRebuilt() {
        val handle = SavedStateHandle()
        val s = loaded(handle)
        assertNull(s.page)
        s.open(Page.Category("Food"))
        s.open(Page.Payee("Zomato"))
        // Android closed the app in the background: a new screen on the same saved state is where you left it.
        val back = AppState(app, handle)
        assertEquals(Page.Payee("Zomato"), back.page)
        assertTrue(back.back())
        assertEquals(Page.Category("Food"), back.page)
        assertTrue(back.back())
        assertNull(back.page)
        assertNotEquals(true, back.back())
    }
}
