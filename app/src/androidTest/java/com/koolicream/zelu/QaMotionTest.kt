package com.koolicream.zelu

import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Test
import org.junit.runner.RunWith

// Plays the app's movements one after another while the shell records the screen.
@RunWith(AndroidJUnit4::class)
class QaMotionTest {
    @Test fun ready() { QaHomeTest().let { val k = QaKit("motion"); it.seedFor(k) } }
    @Test fun play() {
        val k = QaKit("motion2")
        fun at(n: String) = k.log("AT $n ${System.currentTimeMillis()}")
        at("launch"); k.launch(); k.settle(3500)
        for (t in listOf(Tab.PAYEES, Tab.SPEND, Tab.DUES, Tab.LEDGER)) { at("tab $t"); k.nav(t) }
        at("month back"); k.tap("Previous month"); k.settle(1800); at("month on"); k.tap("Next month"); k.settle(1800)
        at("eye"); k.tap("Hide amounts"); k.settle(1000); k.tap("Show amounts"); k.settle(1000)
        at("dark"); k.tap("Dark theme"); k.settle(1500); at("light"); k.tap("Dark theme"); k.settle(1500)
        at("add"); k.tapTag("add-transaction"); k.settle(1500); at("add close"); k.tap("Close"); k.settle(1200)
        at("menu"); k.tap("Menu"); k.settle(1200); at("theme"); k.tapTagAny("theme-CHIT_BOARD"); k.settle(2500)
        k.log("END")
    }
}
