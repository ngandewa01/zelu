package com.koolicream.zelu

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue

/**
 * Small things you said about a bill that had nowhere to be kept: the day you ticked it, the day you last answered "Not yet",
 * its reminder, the account it is paid from, a change to one Zelu found itself, and one you removed. Kept beside the bills,
 * never in them, so an older Zelu still reads its own files. Backup.kt carries it.
 */
internal object BillNotes {
    /** Goes up with every change, so a screen that reads it is worked out again. */
    var version by mutableIntStateOf(0)
        private set

    /** After a backup was put back: what was read before is out of date. */
    fun readAgain() { version++ }

    private fun p(c: Context) = c.getSharedPreferences("zelu_bill_notes", Context.MODE_PRIVATE)
    private fun all(c: Context, key: String): Map<String, String> = p(c).all.entries.filter { it.key.startsWith("$key|") && it.value is String }
        .associate { it.key.substringAfter('|') to it.value as String }

    /** Bill id to the day you ticked it as paid. Ticks from before this was kept have no day. */
    fun markedOn(c: Context): Map<String, String> = all(c, "marked")
    fun setMarked(c: Context, id: String, day: String?) = put(c, "marked|$id", day)

    /** Bill id to the day you last said "Not yet": it is asked again the next day. */
    fun askedOn(c: Context): Map<String, String> = all(c, "asked")
    fun setAsked(c: Context, id: String, day: String?) = put(c, "asked|$id", day)

    /** Everything else, by [billKey] or by bill id. */
    fun load(c: Context) = BillExtras(all(c, "remind").mapValues { it.value == "on" }, all(c, "nudged").keys, all(c, "from"),
        all(c, "edit").mapNotNull { (k, v) -> BillEdit.decode(v)?.let { k to it } }.toMap(), all(c, "gone").keys, all(c, "gone").values.toSet(), all(c, "emi").mapValues { it.value == "yes" })
    /** Whether a name's bill is an EMI, in your word; null goes back to what Zelu thinks. */
    fun setEmi(c: Context, name: String, yes: Boolean?) = put(c, "emi|" + name.trim().lowercase(), yes?.let { if (it) "yes" else "no" })
    fun setRemind(c: Context, key: String, on: Boolean) = put(c, "remind|$key", if (on) "on" else "off")
    /** "Remind me" on this one bill, by its id. */
    fun setNudged(c: Context, id: String, on: Boolean) = put(c, "nudged|$id", if (on) "1" else null)
    fun setFrom(c: Context, key: String, account: String?) = put(c, "from|$key", account)
    fun setEdit(c: Context, keyOrId: String, e: BillEdit?) = put(c, "edit|$keyOrId", e?.encode())
    fun setGone(c: Context, key: String, name: String?, gone: Boolean) = put(c, "gone|$key", if (gone) name ?: "" else null)

    private fun put(c: Context, key: String, v: String?) {
        if (p(c).getString(key, null) == v) return
        p(c).edit().apply { if (v == null) remove(key) else putString(key, v) }.apply()
        version++
    }
}
