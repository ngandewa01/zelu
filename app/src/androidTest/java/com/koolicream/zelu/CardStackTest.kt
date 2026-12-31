package com.koolicream.zelu

import android.app.Application
import android.content.Context
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.click
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeLeft
import androidx.compose.ui.test.swipeRight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.SavedStateHandle
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

// The credit cards at the top of Bills, on a real screen with made-up cards of five banks: whichever card you go to, and however,
// it opens itself, and Paid, Reminder and the limit change that card and no other.
@RunWith(AndroidJUnit4::class)
class CardStackTest {
    @get:Rule val compose = createComposeRule()
    private val app: Context = InstrumentationRegistry.getInstrumentation().targetContext.applicationContext
    private val paid = ArrayList<String>()
    /** The last one has no bill, so its own page opens. */
    private val banks = listOf("HDFC", "ICICI", "Axis", "SBI", "Kotak")
    private val accounts = banks.mapIndexed { i, b -> "$b Credit Card 000${i + 1}" }
    private val cards = banks.mapIndexed { i, b ->
        val card = CreditCard(accounts[i], setOf(accounts[i]), "$b card", "000${i + 1}", "", 100.0 * i, 1, emptyList(), 0.0, null, null, false, null)
        card to if (i == banks.lastIndex) null else {
            val r = Reminder("bill-$b", Dates.shiftDays(Dates.today(), 5 + i), 1000.0 + i, null, "$b card", accounts[i], false, "", "sms")
            CardBill(BillFace(BillLine(r, BillPart.LATER), "$b card", null, null, false, null, remind = false, nudged = false), 0, false)
        }
    }
    private fun page(i: Int) = cards[i].second?.face?.id ?: (CARD_PAGE + cards[i].first.key)
    private fun limits() = cards.map { CardLimits.of(app, it.first) }

    private fun clean() = compose.runOnUiThread { BillsUi.open = null; BillsUi.card = null; BillsUi.fromCards = null; BillsUi.message = null; cards.forEach { CardLimits.set(app, it.first, null) } }

    @Before fun show() {
        clean(); lateinit var s: AppState; compose.runOnUiThread { s = AppState(app as Application, SavedStateHandle()) }
        compose.setContent { Column(Modifier.verticalScroll(rememberScrollState()).padding(16.dp)) { CardStack(s, CardsFace(cards), play = false) { paid += it.face.id } } }
        compose.waitForIdle()
    }
    @After fun leave() { clean() }

    private fun deck() = compose.onNodeWithTag("card-deck").performScrollTo()
    private fun next() { deck().performTouchInput { swipeLeft(right * 0.8f, right * 0.1f, durationMillis = 120) }; compose.waitForIdle() }
    private fun press(w: String) { compose.onNode(hasText(w) and hasClickAction()).performScrollTo().performClick(); compose.waitForIdle() }
    /** What opened, and nothing is open afterwards. */
    private fun opened(): String? { compose.waitForIdle(); var id: String? = null; compose.runOnUiThread { id = BillsUi.open?.id; BillsUi.open = null }; compose.waitForIdle(); return id }

    @Test fun aSwipedCardOpensItself() {
        for (i in cards.indices) { deck().performTouchInput { click(center) }; assertEquals("card ${i + 1}, tapped", page(i), opened()); next() }
        deck().performTouchInput { swipeRight(right * 0.2f, right * 0.9f, durationMillis = 120) }; compose.waitForIdle()
        deck().performTouchInput { click(center) }; assertEquals("one back", page(cards.lastIndex), opened())
    }

    @Test fun detailsOpensTheCardInFront() { for (i in cards.indices) { press("Details"); assertEquals("card ${i + 1}, Details", page(i), opened()); next() } }

    /** The edges that show above the front card belong to the cards behind it. */
    @Test fun aCardBehindOpensItselfFromItsEdge() {
        fun edge(down: Float) = deck().performTouchInput { click(Offset(centerX, down * density)) }
        edge(15f); assertEquals("the one behind", page(1), opened())
        edge(5f); assertEquals("two behind that one", page(3), opened())
        deck().performTouchInput { click(center) }; assertEquals("it stays in front", page(3), opened())
    }

    /** As a screen reader does it: the card's own actions, then a double tap. */
    @Test fun aCardOpensItselfWithTalkBack() {
        for (i in cards.indices) {
            deck().performSemanticsAction(SemanticsActions.OnClick); assertEquals("card ${i + 1}, by TalkBack", page(i), opened())
            val act = deck().fetchSemanticsNode().config[SemanticsActions.CustomActions].first { it.label == "Next card" }
            compose.runOnUiThread { act.action() }; compose.waitForIdle()
        }
    }

    /** A tap while the card is still sliding in is for the card that comes. */
    @Test fun aTapDuringTheSlideOpensTheCardThatComes() {
        compose.mainClock.autoAdvance = false
        deck().performTouchInput { swipeLeft(right * 0.8f, right * 0.1f, durationMillis = 120) }; compose.mainClock.advanceTimeBy(48)
        compose.onNodeWithTag("card-deck").performTouchInput { click(center) }; compose.mainClock.advanceTimeBy(1500); compose.mainClock.autoAdvance = true
        assertEquals(page(1), opened())
    }

    @Test fun paidIsForTheCardInFront() {
        for (i in 0 until cards.lastIndex) { press("Paid"); assertEquals(listOf(page(i)), paid.toList()); paid.clear(); next() }
    }

    @Test fun aReminderIsForTheCardInFront() {
        for (i in 0 until cards.lastIndex) {
            val before = cards.mapNotNull { it.second }.associate { it.face.key to BillNotes.load(app).remind[it.face.key] }
            try {
                press("Remind me"); val now = BillNotes.load(app).remind
                cards.mapNotNull { it.second }.forEachIndexed { j, b -> assertEquals("card ${j + 1} after card ${i + 1}", if (j == i) true else before[b.face.key], now[b.face.key]) }
            } finally { BillNotes.setRemind(app, cards[i].second!!.face.key, false) }
            next()
        }
    }

    @Test fun aLimitIsForTheCardInFront() {
        for (i in cards.indices) {
            assertNull(limits()[i]); press("Set limit"); press("Save limit")
            assertEquals("after card ${i + 1}", (0..i).toList(), limits().indices.filter { limits()[it] != null }); next()
        }
    }
}
