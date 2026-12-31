package com.koolicream.zelu

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Small rules behind the testers' other faults. */
class SmallFixesTest {
    @Test fun aFingerOnTheBillsBarFindsTheNearestPiece() {
        val w = listOf(100f, 6f, 40f)                       // pieces at 0..100, 103..109, 112..152
        assertEquals(0, pieceAt(-5f, w, 3f)); assertEquals(0, pieceAt(99f, w, 3f)); assertEquals(1, pieceAt(103f, w, 3f))
        assertEquals(1, pieceAt(109f, w, 3f)); assertEquals(2, pieceAt(112f, w, 3f)); assertEquals(2, pieceAt(900f, w, 3f))
        assertEquals("no bills", -1, pieceAt(10f, emptyList(), 3f))
    }

    @Test fun theLongerAddFormGetsTheSumAsTyped() {
        assertEquals("", typedSum(0.0)); assertEquals("250", typedSum(250.0)); assertEquals("99.50", typedSum(99.5)); assertEquals("1234567", typedSum(1234567.0))
    }

    @Test fun everyIconOfThePickerHasALineIcon() {
        val left = CatIcons.picker.keys.filter { ownIcon(it).isBlank() }
        assertTrue("without one: $left", left.isEmpty())
        assertTrue("too many share the plain tag", CatIcons.picker.keys.count { ownIcon(it) == LineIcons.TAG } < 12)
    }

    @Test fun theWholeInboxIsReadAgainWhenItHasTo() {
        val day = 86_400_000L; val now = 1_000 * day
        assertTrue("never read", WholeRead.due(now, 0L, now - 90 * day))
        assertTrue("updated since", WholeRead.due(now, now - day, now - 1000L))
        assertTrue("a week ago", WholeRead.due(now, now - 8 * day, now - 90 * day))
        assertTrue("the clock was set back", WholeRead.due(now, now + day, now - 90 * day))
        assertEquals(false, WholeRead.due(now, now - 6 * day, now - 90 * day))
    }
}
