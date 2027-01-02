package com.koolicream.zelu

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

// The in-app update, whichever screen is open: a running download is never offered again, and its progress and Restart are kept.
class UpdateFlowTest {
    private val none = UpdateState()

    @Test fun aNewVersionIsOffered() {
        val s = UpdateFlow.onInfo(none, UpdateFlow.UNKNOWN, available = true, flexible = true, version = 1410, bytes = 0, total = 0)
        assertEquals(UpdateStage.OFFER, s.stage); assertEquals(1410, s.version)
        assertNull("nothing on the tabs for an offer", UpdateFlow.line(s))
        assertEquals(none, UpdateFlow.onInfo(none, UpdateFlow.UNKNOWN, available = false, flexible = true, version = 0, bytes = 0, total = 0))
    }

    @Test fun aDownloadThatIsRunningShowsItsProgressNotTheOffer() {
        val s = UpdateFlow.onInfo(none, UpdateFlow.DOWNLOADING, available = true, flexible = true, version = 1410, bytes = 25, total = 100)
        assertEquals(UpdateStage.DOWNLOADING, s.stage)
        assertEquals("Downloading update, 25%", UpdateFlow.line(s))
        assertFalse(UpdateFlow.canStart(s))
        // Play's pending step keeps what came down so far.
        val p = UpdateFlow.onInfo(s, UpdateFlow.PENDING, available = true, flexible = true, version = 1410, bytes = 0, total = 0)
        assertEquals(0.25f, p.progress, 0.001f)
    }

    @Test fun aDownloadDoneShowsRestart() {
        val s = UpdateFlow.onInfo(none, UpdateFlow.DOWNLOADED, available = false, flexible = false, version = 1410, bytes = 100, total = 100)
        assertEquals(UpdateStage.READY, s.stage); assertEquals("Update ready", UpdateFlow.line(s))
    }

    @Test fun updateCanBePressedOnlyOnce() {
        val offer = UpdateState(UpdateStage.OFFER, 1410)
        val started = UpdateFlow.onStart(offer)
        assertEquals(UpdateStage.DOWNLOADING, started.stage)
        assertEquals("Downloading update…", UpdateFlow.line(started))
        assertEquals(started, UpdateFlow.onStart(started))
        assertFalse(UpdateFlow.canStart(started))
    }

    @Test fun noOnPlaysSheetOffersItAgain() {
        val started = UpdateFlow.onStart(UpdateState(UpdateStage.OFFER, 1410))
        assertEquals(UpdateState(UpdateStage.OFFER, 1410), UpdateFlow.onDeclined(started))
        // Once something came down, a late "no" changes nothing.
        val going = UpdateFlow.onState(started, UpdateFlow.DOWNLOADING, 10, 100)
        assertEquals(going, UpdateFlow.onDeclined(going))
    }

    @Test fun theListenerMovesTheDownloadOn() {
        var s = UpdateFlow.onStart(UpdateState(UpdateStage.OFFER, 1410))
        s = UpdateFlow.onState(s, UpdateFlow.PENDING, 0, 0); assertEquals(UpdateStage.DOWNLOADING, s.stage)
        s = UpdateFlow.onState(s, UpdateFlow.DOWNLOADING, 50, 100); assertEquals("Downloading update, 50%", UpdateFlow.line(s))
        s = UpdateFlow.onState(s, UpdateFlow.DOWNLOADED, 100, 100); assertEquals(UpdateStage.READY, s.stage)
        assertEquals(none, UpdateFlow.onState(s, UpdateFlow.INSTALLED, 0, 0))
        val failed = UpdateFlow.onState(UpdateState(UpdateStage.DOWNLOADING, 1410, 0.4f), UpdateFlow.FAILED, 0, 0)
        assertEquals(UpdateState(UpdateStage.OFFER, 1410), failed)
        assertTrue(UpdateFlow.canStart(failed))
    }
}
