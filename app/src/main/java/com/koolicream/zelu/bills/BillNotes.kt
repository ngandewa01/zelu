package com.koolicream.zelu

import android.content.Context

/**
 * Small things you said about a bill that had nowhere to be kept: the day you ticked it and the day you last answered "Not yet".
 * Kept beside the bills, never in them, so an older Zelu still reads its own files. The name starts with "zelu_", so backups carry it.
 */
internal object BillNotes {
    private fun p(c: Context) = c.getSharedPreferences("zelu_bill_notes", Context.MODE_PRIVATE)
    private fun days(c: Context, key: String): Map<String, String> = p(c).all.entries.filter { it.key.startsWith("$key|") && it.value is String }
        .associate { it.key.substringAfter('|') to it.value as String }

    /** Bill id to the day you ticked it as paid. Ticks from before this was kept have no day. */
    fun markedOn(c: Context): Map<String, String> = days(c, "marked")
    fun setMarked(c: Context, id: String, day: String?) = put(c, "marked|$id", day)

    /** Bill id to the day you last said "Not yet": it is asked again the next day. */
    fun askedOn(c: Context): Map<String, String> = days(c, "asked")
    fun setAsked(c: Context, id: String, day: String?) = put(c, "asked|$id", day)

    private fun put(c: Context, key: String, v: String?) = p(c).edit().apply { if (v == null) remove(key) else putString(key, v) }.apply()
}
