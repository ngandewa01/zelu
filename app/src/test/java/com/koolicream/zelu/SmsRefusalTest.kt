package com.koolicream.zelu

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** One "Don't allow" is not the end: Zelu asks again as long as Android still shows its question. */
class SmsRefusalTest {
    @Test fun oneNoLeavesOneMoreQuestion() = assertEquals(SmsRefusal.ASK_AGAIN, smsRefusal(mayBefore = false, mayAfter = true, tookMs = 2400))
    @Test fun theSecondNoIsFinal() = assertEquals(SmsRefusal.ONLY_SETTINGS, smsRefusal(mayBefore = true, mayAfter = false, tookMs = 1900))
    @Test fun closingTheBoxWithoutAnAnswerIsNoRefusal() = assertEquals(SmsRefusal.ASK_AGAIN, smsRefusal(mayBefore = false, mayAfter = false, tookMs = 1500))
    @Test fun anAnswerNobodyCouldGiveMeansAndroidNoLongerAsks() = assertEquals(SmsRefusal.ONLY_SETTINGS, smsRefusal(mayBefore = false, mayAfter = false, tookMs = 90))
    @Test fun onASlowPhoneTheSecondUnclearAnswerLeadsToSettings() = assertEquals(SmsRefusal.ONLY_SETTINGS, smsRefusal(mayBefore = false, mayAfter = false, tookMs = 900, again = true))
    @Test fun settingsOpenOnlyWhenNothingWasShown() {
        assertTrue("just refused", smsWasAsked(mayBefore = false, mayAfter = true, tookMs = 2000))
        assertTrue("refused for good a moment ago", smsWasAsked(mayBefore = true, mayAfter = false, tookMs = 2000))
        assertFalse("asked again after that", smsWasAsked(mayBefore = false, mayAfter = false, tookMs = 80))
        assertFalse("the same on a slow phone, pressed twice", smsWasAsked(mayBefore = false, mayAfter = false, tookMs = 800, again = true))
    }
}
