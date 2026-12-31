package com.koolicream.zelu

import android.content.Context

/** "Leave EMIs out of budget": one setting, switched in the menu, in All settings and on a loan's own page. */
internal object LeaveOutEmis {
    const val TITLE = "Leave EMIs out of budget"
    const val ABOUT = "They don’t count in spending or your plan"
    private const val KEY = "exclude_emi"
    private fun prefs(c: Context) = c.getSharedPreferences("zelu_ui", Context.MODE_PRIVATE)

    fun on(c: Context): Boolean = prefs(c).getBoolean(KEY, false)
    fun set(c: Context, on: Boolean) = prefs(c).edit().putBoolean(KEY, on).apply()

    /** The payments that count, for what works without the app open: the widget and the summaries. */
    fun counted(c: Context, rows: List<Row>): List<Row> = counted(rows, on(c))
    fun counted(rows: List<Row>, leaveOut: Boolean): List<Row> = if (leaveOut) rows.filter { it.category != "EMI" } else rows
}
