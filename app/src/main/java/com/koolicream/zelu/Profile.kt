package com.koolicream.zelu

import android.content.Context

// The name the person gave on first launch. It is kept on this phone only and shown in place of the Zelu name.
object Profile {
    private const val PREFS = "zelu_profile"
    private const val KEY = "name"

    fun name(c: Context): String = try {
        c.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY, "").orEmpty().trim()
    } catch (_: Exception) { "" }

    private const val ASKED = "asked"

    // Asked on the home screen only when there is no name and the person has not answered the prompt yet.
    fun needsAsk(c: Context): Boolean = name(c).isBlank() && !asked(c)

    fun asked(c: Context): Boolean = try {
        c.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getBoolean(ASKED, false)
    } catch (_: Exception) { false }

    fun markAsked(c: Context) {
        try { c.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putBoolean(ASKED, true).apply() } catch (_: Exception) { }
    }

    fun save(c: Context, name: String) {
        try {
            c.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putString(KEY, name.trim().take(40)).apply()
        } catch (_: Exception) { }
    }
}
