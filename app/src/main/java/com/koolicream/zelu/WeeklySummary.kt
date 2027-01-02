package com.koolicream.zelu

import android.app.AlarmManager
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import java.util.Calendar

// Sunday note: the last 7 days against the 7 before, and where the money went. Quiet weeks post nothing.
object WeeklySummary {
    private const val CHANNEL = "zelu_weekly"
    private const val ID = 9300

    fun schedule(context: Context) {
        if (context is DemoContext) return  // sample data never changes the real reminders
        try {
            val am = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
            if (!NotifyPrefs.weeklyOn(context)) { am.cancel(pending(context)); return }
            // Fires daily; it only posts on the chosen day (Sunday unless changed).
            Alarms.setDaily(context, NotifyPrefs.weeklyAt(context), pending(context))
        } catch (e: Exception) {
            CrashLog.warn("Schedule weekly summary", e)
        }
    }

    private fun pending(context: Context): PendingIntent {
        val flags = PendingIntent.FLAG_UPDATE_CURRENT or
            (if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) PendingIntent.FLAG_IMMUTABLE else 0)
        return PendingIntent.getBroadcast(context, 7003, Intent(context, WeeklyReceiver::class.java), flags)
    }

    private fun weekTotals(rows: List<Row>, endDate: String): Map<String, Double> {
        // The seven days that end on endDate, both ends included.
        return Analytics.categoryTotalsBetween(rows, Dates.shiftDays(endDate, -6), endDate, "All")
    }

    fun notifyWeek(context: Context) {
        if (!NotifyPrefs.weeklyOn(context)) return
        if (Calendar.getInstance(Dates.IST).get(Calendar.DAY_OF_WEEK) != NotifyPrefs.weeklyDay(context)) return
        val today = Dates.today()
        val sp = context.getSharedPreferences("zelu_weekly", Context.MODE_PRIVATE)
        if (sp.getString("last", "") == today) return

        val rows = LeaveOutEmis.counted(context, Storage.loadRows(context))
        // The app may not be open, so the month rule (calendar or payday) is not loaded yet.
        MonthCycle.load(context)
        val thisWeek = weekTotals(rows, today)
        val spent = thisWeek.values.sum()
        if (spent <= 0) return
        val before = weekTotals(rows, Dates.shiftDays(today, -7)).values.sum()
        sp.edit().putString("last", today).apply()

        fun inr(v: Double) = money(v)
        val trend = if (before > 0) {
            val d = Math.round((spent - before) / before * 100).toInt()
            if (d > 0) "$d% more than the week before" else if (d < 0) "${-d}% less than the week before" else "Same as the week before"
        } else ""
        val top = thisWeek.entries.filter { it.value > 0 }.sortedByDescending { it.value }.take(3)
            .joinToString(" · ") { it.key + " " + inr(it.value) }
        val text = listOf(trend, top).filter { it.isNotBlank() }.joinToString("\n")

        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O)
            nm.createNotificationChannel(NotificationChannel(CHANNEL, "Weekly summary", NotificationManager.IMPORTANCE_DEFAULT))
        val flags = PendingIntent.FLAG_UPDATE_CURRENT or (if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) PendingIntent.FLAG_IMMUTABLE else 0)
        val launch = context.packageManager.getLaunchIntentForPackage(context.packageName)
        val b = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O)
            Notification.Builder(context, CHANNEL) else @Suppress("DEPRECATION") Notification.Builder(context)
        b.setSmallIcon(R.drawable.ic_stat_zelu).setColor(Notifier.BRAND_COLOR)
            .setContentTitle(inr(spent) + " spent this week")
            .setContentText(trend.ifBlank { top })
            .setStyle(Notification.BigTextStyle().bigText(text))
            .setAutoCancel(true)
        if (launch != null) {
            val open = PendingIntent.getActivity(context, 6, launch, flags)
            b.setContentIntent(open).addAction(Notification.Action.Builder(null, "Review", open).build())
        }
        try { nm.notify(ID, Notifier.hideOnLockScreen(context, b, CHANNEL).build()) } catch (e: Exception) { CrashLog.warn("WeeklySummary.inr", e) }
    }
}

class WeeklyReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) = inBackground {
        WeeklySummary.schedule(context)  // tomorrow's
        WeeklySummary.notifyWeek(context)
    }
}
