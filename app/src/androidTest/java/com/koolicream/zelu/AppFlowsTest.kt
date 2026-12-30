package com.koolicream.zelu

import android.content.Context
import android.view.KeyEvent
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeUp
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.After
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

// The main flows of the whole app, on the sample data (its own storage, so the phone's real payments are never touched):
// the app opens on Home with payments, the tabs open and come back, the open tab goes to its top, and a payment is added by
// hand and appears on Home.
@RunWith(AndroidJUnit4::class)
class AppFlowsTest {
    @get:Rule val compose = createEmptyComposeRule()

    private lateinit var app: Context
    private var scenario: ActivityScenario<MainActivity>? = null

    @Before fun sampleData() {
        app = InstrumentationRegistry.getInstrumentation().targetContext.applicationContext
        Demo.set(app, true)                       // a fresh sample: accounts confirmed, so the app opens on Home
        val demo = DemoContext(app)
        Ingest.rebuild(demo, Demo.messages())
        Storage.setDataVersion(demo, Storage.PARSER_VERSION)
        scenario = ActivityScenario.launch(MainActivity::class.java)
        waitFor("Home, past the start screen") { onHome() }
    }

    @After fun back() {
        scenario?.close()
        Demo.set(app, false)
    }

    private fun waitFor(what: String, timeoutMs: Long = 60_000, cond: () -> Boolean) =
        try { compose.waitUntil(timeoutMs) { cond() } }
        catch (e: Throwable) { throw AssertionError("Not seen: $what. On screen: " + words(), e) }

    /** What the screen says, for a failure's message. */
    private fun words(): String = try {
        compose.onAllNodes(SemanticsMatcher("has words") { SemanticsProperties.Text in it.config || SemanticsProperties.ContentDescription in it.config }, useUnmergedTree = true)
            .fetchSemanticsNodes(atLeastOneRootRequired = false).joinToString(" | ") { n ->
                (n.config.getOrNull(SemanticsProperties.Text)?.joinToString() ?: n.config.getOrNull(SemanticsProperties.ContentDescription)?.joinToString()).orEmpty() }.take(1500)
    } catch (e: Throwable) { "$e" }

    private fun onHome() = compose.onAllNodesWithTag("home").fetchSemanticsNodes().isNotEmpty()
    private fun tab(key: String) = compose.onNodeWithTag("nav-$key")
    private fun press(what: String) = compose.onNodeWithContentDescription(what).performClick()
    private fun adding() = compose.onAllNodesWithTag("add-amount").fetchSemanticsNodes().isNotEmpty()
    private fun openAdd() { compose.onNodeWithTag("add-transaction").performClick(); waitFor("the Add sheet") { adding() } }

    @Test fun opensOnHomeWithSamplePayments() {
        compose.onNodeWithTag("home-period").assertIsDisplayed()
        compose.onNodeWithTag("add-transaction").assertIsDisplayed()
        tab("ledger").assertIsDisplayed()
    }

    @Test fun tabsOpenAndHomeComesBack() {
        for (key in listOf("spend", "payees", "dues")) {
            tab(key).performClick()
            waitFor("the tab $key") { !onHome() }
        }
        tab("ledger").performClick()
        waitFor("Home") { onHome() }
    }

    // The tab you are on goes to the top of its page. It once closed the app: the move was started where nothing can animate.
    @Test fun pressingTheOpenTabAgainGoesToTheTop() {
        compose.onNodeWithTag("home").performTouchInput { swipeUp(startY = 1200f, endY = 200f) }
        compose.waitForIdle()
        tab("ledger").performClick()
        compose.waitForIdle()
        compose.onNodeWithTag("home-period").assertIsDisplayed()
        for (key in listOf("spend", "payees", "dues", "ledger")) repeat(3) {
            tab(key).performClick()
            compose.waitForIdle()
            tab(key).assertIsDisplayed()
        }
        waitFor("Home") { onHome() }
    }

    @Test fun aPaymentAddedByHandAppearsOnHome() {
        openAdd()
        for (k in "123") press("$k")
        compose.onNodeWithTag("add-note").performTextInput("Zelu Chai Test")
        press("Save payment")
        waitFor("the sheet closed after saving") { !adding() }
        waitFor("the new payment on Home") { compose.onAllNodesWithText("Zelu Chai Test", useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty() }
    }

    @Test fun anEmptyAmountIsNotSaved() {
        openAdd()
        press("Save payment")
        compose.waitForIdle()
        assertTrue("still open: nothing to save yet", adding())
    }

    @Test fun backClosesTheAddSheet() {
        openAdd()
        InstrumentationRegistry.getInstrumentation().sendKeyDownUpSync(KeyEvent.KEYCODE_BACK)
        waitFor("the sheet closed by Back") { !adding() }
        assertTrue(onHome())
    }
}
