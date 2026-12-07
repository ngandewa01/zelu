package com.koolicream.zelu

import android.content.Context

// The name the person gave on first launch. It is kept on this phone only and shown in place of the Zelu name.
object Profile {
    private const val PREFS = "zelu_profile"
    private const val KEY = "name"

    fun name(c: Context): String = try {
        c.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY, "").orEmpty().trim()
    } catch (_: Exception) { "" }

    fun save(c: Context, name: String) {
        try {
            c.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putString(KEY, name.trim().take(40)).apply()
        } catch (_: Exception) { }
    }
}
