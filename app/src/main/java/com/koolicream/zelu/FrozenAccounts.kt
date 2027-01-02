package com.koolicream.zelu

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue

/** The accounts and cards you froze, each with the moment. What that leaves out is worked out in rules/Frozen.kt. Backup.kt carries it. */
internal object FrozenAccounts {
    var version by mutableIntStateOf(0)
        private set
    fun readAgain() { version++ }
    private fun p(c: Context) = c.getSharedPreferences("zelu_frozen", Context.MODE_PRIVATE)
    fun all(c: Context): Map<String, FrozenAt> = p(c).all.mapNotNull { (k, v) -> (v as? String)?.let(FrozenAt::of)?.let { k to it } }.toMap()
    /** Freezes [label] now, or with [at] null thaws it. Gives back what stood there before, for Undo. */
    fun set(c: Context, label: String, at: FrozenAt?): FrozenAt? { val before = all(c)[label]
        p(c).edit().apply { if (at == null) remove(label) else putString(label, at.toString()) }.apply(); version++; return before }
}
