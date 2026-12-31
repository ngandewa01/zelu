package com.koolicream.zelu

import android.content.Context

// A start reads only the messages that came since the last read. The whole inbox is read again on the first start after an install or an
// update (a new version may understand messages the old one didn't), after a restore, and once a week for older messages that came late,
// as from another phone. Kept in a file of its own that no backup carries, since it speaks of this phone only.
internal object WholeRead {
    private const val FILE = "zelu_reading"; private const val AT = "whole_at"; private const val BY = "whole_by"; private const val MISSED = "missed"
    const val WEEK = 7L * 86_400_000L

    /** [last]: when the whole inbox was last read, 0 for never; [by]: the version that read it, by when it was installed; [version]: this one. */
    fun due(now: Long, last: Long, by: Long, version: Long): Boolean = last <= 0L || by != version || now - last !in 0..WEEK

    private fun prefs(c: Context) = c.getSharedPreferences(FILE, Context.MODE_PRIVATE)
    fun due(c: Context): Boolean = due(System.currentTimeMillis(), prefs(c).getLong(AT, 0L), prefs(c).getLong(BY, 0L), version(c))
    /** When this version came on the phone. Compared as it is, never with the clock, which may have been set since. */
    fun version(c: Context): Long = try { c.packageManager.getPackageInfo(c.packageName, 0).lastUpdateTime } catch (_: Exception) { -1L }
    fun done(c: Context) = prefs(c).edit().putLong(AT, System.currentTimeMillis()).putLong(BY, version(c)).apply()
    /** The next start reads everything. */
    fun again(c: Context) { prefs(c).edit().remove(AT).commit() }

    /** How many messages couldn't be read, counted last time: a start that reads only what is new doesn't count them again. */
    fun missed(c: Context): Int = prefs(c).getInt(MISSED, 0)
    fun setMissed(c: Context, n: Int) = prefs(c).edit().putInt(MISSED, n).apply()
}
