package com.koolicream.zelu

import android.content.Context

// A start reads only the messages that came since the last read. The whole inbox is read again when the message reader changes
// (a new Storage.PARSER_VERSION may understand messages the old one didn't), after a restore, and once a week for older messages that
// came late, as from another phone. An app update alone doesn't: most updates don't touch the reader, and reading up to 5,000 messages
// on the first start after each one kept the phone busy for seconds. Kept in a file of its own that no backup carries, since it
// speaks of this phone only.
internal object WholeRead {
    private const val FILE = "zelu_reading"; private const val AT = "whole_at"; private const val PARSER = "whole_parser"; private const val MISSED = "missed"
    const val WEEK = 7L * 86_400_000L

    /** [last]: when the whole inbox was last read, 0 for never; [by]: the reader version that read it; [parser]: this one. */
    fun due(now: Long, last: Long, by: Int, parser: Int): Boolean = last <= 0L || by < parser || now - last !in 0..WEEK

    private fun prefs(c: Context) = c.getSharedPreferences(FILE, Context.MODE_PRIVATE)
    // A read saved before the reader's version was kept counts as this version's: a changed reader rebuilds everything anyway.
    fun due(c: Context): Boolean = prefs(c).let { p -> due(System.currentTimeMillis(), p.getLong(AT, 0L), p.getInt(PARSER, Storage.PARSER_VERSION), Storage.PARSER_VERSION) }
    fun done(c: Context) = prefs(c).edit().putLong(AT, System.currentTimeMillis()).putInt(PARSER, Storage.PARSER_VERSION).apply()
    /** The next start reads everything. */
    fun again(c: Context) { prefs(c).edit().remove(AT).commit() }

    /** How many messages couldn't be read, counted last time: a start that reads only what is new doesn't count them again. */
    fun missed(c: Context): Int = prefs(c).getInt(MISSED, 0)
    fun setMissed(c: Context, n: Int) = prefs(c).edit().putInt(MISSED, n).apply()

    /**
     * After a read of the inbox: whether what is shown has to be read again from storage. Not when nothing was added and no message came
     * after the last read ([lastRead], 0 for never; [newest]: the newest message just read). A message that came since may have been
     * saved as it arrived (SmsReceiver), so it still reads again.
     */
    fun reloadAfter(fresh: Boolean, added: Int, newest: Long, lastRead: Long): Boolean = fresh || added > 0 || lastRead <= 0L || newest > lastRead
}
