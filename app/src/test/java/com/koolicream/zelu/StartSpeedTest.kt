package com.koolicream.zelu

import kotlinx.coroutines.CompletableDeferred
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

// The start reads the saved data once, reads the whole inbox only when the reader changed (or weekly), and carries on a whole read
// that was left halfway instead of starting over.
class StartSpeedTest {
    private val day = 86_400_000L

    @Test fun anAppUpdateAloneDoesNotReadTheWholeInbox() {
        val now = 1_000 * day
        // Read yesterday by this reader: a new app version with the same reader reads only what is new.
        assertFalse(WholeRead.due(now, now - day, Storage.PARSER_VERSION, Storage.PARSER_VERSION))
        // A new reader reads everything again, and so does a week gone by.
        assertTrue(WholeRead.due(now, now - day, Storage.PARSER_VERSION - 1, Storage.PARSER_VERSION))
        assertTrue(WholeRead.due(now, now - 7 * day - 1, Storage.PARSER_VERSION, Storage.PARSER_VERSION))
    }

    @Test fun aStartThatFindsNothingNewDoesNotLoadAgain() {
        val last = 500 * day
        assertFalse("nothing added, nothing newer", WholeRead.reloadAfter(false, 0, last - day, last))
        assertFalse("an empty inbox", WholeRead.reloadAfter(false, 0, 0L, last))
        assertTrue("a payment added", WholeRead.reloadAfter(false, 1, last - day, last))
        assertTrue("a message since the last read (saved as it came)", WholeRead.reloadAfter(false, 0, last + 1, last))
        assertTrue("a whole read replaces what is saved", WholeRead.reloadAfter(true, 0, last - day, last))
        assertTrue("never read before", WholeRead.reloadAfter(false, 0, 0L, 0L))
    }

    @Test fun theAccountListBegunByALoadServesOnlyWhatThatLoadRead() {
        val rows = listOf(Row("a", "2027-01-01", 100, Dir.DEBIT, "X", null, "raw", "AX-HDFCBK", "HDFC 1234", Kind.EXPENSE, "Food"))
        val bal = mapOf("HDFC 1234" to (10.0 to 1L)); val lim = emptyMap<String, Pair<Double, Long>>(); val reg = emptyMap<String, Pair<String, String>>()
        val load = AppState.BookLoad(rows, bal, lim, reg, CompletableDeferred(emptyList()))
        assertTrue(load.isFor(rows, bal, lim, reg))
        // A new list (a payment moved, the same payments read again) is worked out again.
        assertFalse(load.isFor(rows.toList(), bal, lim, reg))
        assertFalse(load.isFor(rows, bal.toMap(), lim, reg))
    }

    private fun sms(t: Long, body: String = "Rs $t debited") = RawSms("AX-HDFCBK", body, t)

    /** Reads [todo] up to [stop], as Ingest.rebuild does, and gives the mark kept there. */
    private fun markAt(prev: ReadMark?, inbox: List<RawSms>, todo: List<ReadItem>, stop: Int) =
        ReadResume.markAfter(prev, 103, 1_000L, inbox, todo.subList(0, stop))

    @Test fun aWholeReadLeftHalfwayCarriesOnWhereItStopped() {
        val inbox = (100 downTo 1).map { sms(it * 1000L) }
        val copies = listOf(sms(500L, "copy one"), sms(200L, "copy two"))
        val todo = ReadResume.plan(inbox, copies, null)
        assertEquals(102, todo.size)
        val mark = markAt(null, inbox, todo, 40)
        val rest = ReadResume.plan(inbox, copies, mark)
        assertEquals(todo.drop(40).map { it.msg }, rest.map { it.msg })
        // Stopped among the stored copies: only the copies past the mark are left.
        val mark2 = markAt(null, inbox, todo, 101)
        assertEquals(listOf(copies[1]), ReadResume.plan(inbox, copies, mark2).map { it.msg })
    }

    @Test fun messagesThatCameSinceAreReadFirstAndNothingTwice() {
        val inbox = (50 downTo 1).map { sms(it * 1000L) }
        val todo = ReadResume.plan(inbox, emptyList(), null)
        val mark = markAt(null, inbox, todo, 20)
        val later = listOf(sms(60_000L), sms(55_000L)) + inbox
        val rest = ReadResume.plan(later, emptyList(), mark)
        assertEquals(listOf(60_000L, 55_000L), rest.take(2).map { it.msg.date })
        assertTrue(rest.take(2).all { it.arrival })
        val all = todo.take(20).map { it.msg } + rest.map { it.msg }
        assertEquals("each message once", later.size, all.toSet().size)
        assertEquals(later.toSet(), all.toSet())
        // Stopped again after the new ones and a few more, then carried on: still each message once.
        val mark2 = ReadResume.markAfter(mark, 103, 1_000L, later, rest.subList(0, 5))
        val rest2 = ReadResume.plan(later, emptyList(), mark2)
        val all2 = todo.take(20).map { it.msg } + rest.take(5).map { it.msg } + rest2.map { it.msg }
        assertEquals(later.size, all2.size); assertEquals(later.toSet(), all2.toSet())
        assertEquals(25, mark2.done)
    }

    @Test fun messagesOfTheSameMomentAreNeitherSkippedNorReadTwice() {
        val inbox = listOf(sms(9000L), sms(8000L, "a"), sms(8000L, "b"), sms(8000L, "c"), sms(7000L))
        val todo = ReadResume.plan(inbox, emptyList(), null)
        val mark = markAt(null, inbox, todo, 3)          // read up to "b", both at 8000
        assertEquals(8000L, mark.at); assertEquals(2, mark.keysAt.size)
        assertEquals(listOf("c", "Rs 7000 debited"), ReadResume.plan(inbox, emptyList(), mark).map { it.msg.body })
    }

    @Test fun aMarkIsKeptOnlyForTheSameReaderAndAFewDays() {
        val m = ReadMark(103, 1_000L, 9L, 0, 5L, emptySet(), 10)
        assertEquals(m, ReadResume.usable(m, 103, 1_000L + day))
        assertEquals(null, ReadResume.usable(m, 104, 1_000L + day))
        assertEquals(null, ReadResume.usable(m, 103, 1_000L + 4 * day))
        assertTrue(ReadResume.newestFirst(listOf(sms(3), sms(3), sms(1))))
        assertFalse(ReadResume.newestFirst(listOf(sms(1), sms(3))))
    }
}
