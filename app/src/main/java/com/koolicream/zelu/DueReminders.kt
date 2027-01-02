package com.koolicream.zelu

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build

// Daily background check (9 AM IST unless moved on the Alerts dial): notifies 3 days before, 1 day before and on the
// due day of every unpaid bill / card due, with a "Mark paid" button.
object DueReminders {
    private const val CHANNEL = "zelu_dues"

    fun schedule(context: Context) {
        if (context is DemoContext) return  // sample data never changes the real reminders
        try {
            Alarms.setDaily(context, NotifyPrefs.duesAt(context), pending(context))
        } catch (e: Exception) {
            CrashLog.warn("Schedule due reminders", e)
        }
    }

    private fun pending(context: Context): PendingIntent {
        val flags = PendingIntent.FLAG_UPDATE_CURRENT or
            (if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) PendingIntent.FLAG_IMMUTABLE else 0)
        return PendingIntent.getBroadcast(context, 7001, Intent(context, DueReceiver::class.java), flags)
    }

    private fun daysLeft(due: String): Int {
        val a = Dates.parse(Dates.today()).timeInMillis
        val b = Dates.parse(due).timeInMillis
        return Math.round((b - a) / 86_400_000.0).toInt()
    }

    // After the due day: a reminder 1, 3 and 7 days late, then once a week, until the bill is paid or marked paid.
    private fun lateDay(d: Int): Boolean = d == -1 || d == -3 || (d <= -7 && (-d) % 7 == 0 && d >= -60)

    private fun prefs(c: Context) = c.getSharedPreferences("zelu_dues", Context.MODE_PRIVATE)

    /** After a restart or an update: if today's 9 AM check was missed (the phone was off), run it now. */
    fun catchUp(context: Context) {
        val now = java.util.Calendar.getInstance(Dates.IST)
        if (now.get(java.util.Calendar.HOUR_OF_DAY) * 60 + now.get(java.util.Calendar.MINUTE) < NotifyPrefs.duesAt(context)) return
        if (prefs(context).getString("last", "") == Dates.today()) return
        try { check(context) } catch (e: Exception) { CrashLog.warn("Due reminders catch-up", e) }
    }

    fun check(context: Context) {
        prefs(context).edit().putString("last", Dates.today()).apply()
        // Bill alerts off still leaves the bills you pressed "Remind me" on.
        val leads = if (NotifyPrefs.duesOn(context)) NotifyPrefs.leadDays(context) else emptyList()
        val rows = Storage.loadRows(context); val today = Dates.today()
        // The same list as the Bills screen: also your plan, loans and what repeats, never one you marked paid or removed.
        val book = loadBillData(context, Storage.loadReminders(context), rows, Storage.loadReminderState(context), today)
        // One Zelu only spotted repeating is not chased once its day has gone by.
        val due = billsBetween(book, Dates.shiftDays(today, -30), Dates.shiftDays(today, 7)).left.map { it.bill }.filter { r ->
            remindsToday(r, today, remindOn(r, goesByItself(r, book.mandates), book.extras, WalletPrefs.remind(context, r.account)), book.extras, leads) { d -> r.source != "repeat" && lateDay(d) } }
        if (due.isEmpty()) return
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            nm.createNotificationChannel(NotificationChannel(CHANNEL, "Bill reminders", NotificationManager.IMPORTANCE_DEFAULT))
        }
        val flags = PendingIntent.FLAG_UPDATE_CURRENT or
            (if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) PendingIntent.FLAG_IMMUTABLE else 0)
        val launch = Notifier.openIntent(context, open = DeepLink.DUES)
        for (r in due) {
            val d = daysLeft(r.dueDate)
            val nid = (r.id.hashCode() and 0x7fffffff) % 900000 + 5000
            val pay = PendingIntent.getBroadcast(context, nid,
                Intent(context, MarkPaidReceiver::class.java).putExtra("id", r.id).putExtra("nid", nid), flags)
            val open = PendingIntent.getActivity(context, 2, launch, flags)
            val b = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O)
                Notification.Builder(context, CHANNEL) else @Suppress("DEPRECATION") Notification.Builder(context)
            val who = billName(r)
            val amt = money(r.amount)
            val whenTxt = when { d < -1 -> "was due ${-d} days ago"; d == -1 -> "was due yesterday"; d == 0 -> "due today"; d == 1 -> "due tomorrow"; else -> "due in $d days" }
            b.setSmallIcon(R.drawable.ic_stat_zelu).setColor(Notifier.BRAND_COLOR)
                .setContentTitle("$who $amt $whenTxt")
                .setContentText(if (r.minAmount != null) "Minimum due " + money(r.minAmount) else "Tap to open Bills")
                .setAutoCancel(true)
                .setContentIntent(open)
                .addAction(Notification.Action.Builder(null, "Mark paid", pay).build())
            try { nm.notify(nid, Notifier.hideOnLockScreen(context, b, CHANNEL).build()) } catch (e: Exception) { CrashLog.warn("DueReminders.check", e) }
        }
    }
}

class DueReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) = inBackground {
        DueReminders.schedule(context)  // tomorrow's
        // Bills due are posted here, while the alarm still holds the phone awake, so they come on time. The slow rest
        // (the encrypted weekly backup, the monthly recap, the widget) is background work that may wait for a moment
        // the phone is not dozing.
        try { DueReminders.check(context) } catch (e: Exception) { CrashLog.warn("Due reminders", e) }
        try { DailyWork.enqueue(context) } catch (e: Exception) { CrashLog.warn("Queue daily work", e) }
    }
}

// The daily check's slow parts, run by WorkManager. It keeps the work through a restart and retries it, and never
// runs two at once.
class DailyWork(context: Context, params: androidx.work.WorkerParameters) : androidx.work.CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        val c = applicationContext
        var failed = false
        try { Recap.maybe(c) } catch (e: Exception) { CrashLog.warn("Recap", e); failed = true }
        try { Backup.maybeAuto(c) } catch (e: Exception) { CrashLog.warn("Weekly backup", e); failed = true }
        try { ZeluWidget.refresh(c) } catch (e: Exception) { CrashLog.warn("Widget", e) }
        // The recap and the backup each remember when they last ran, so a retry does only what did not finish.
        // Three tries, then tomorrow's check takes over.
        return if (failed && runAttemptCount < 3) Result.retry() else Result.success()
    }

    companion object {
        fun enqueue(context: Context) {
            androidx.work.WorkManager.getInstance(context).enqueueUniqueWork("zelu-daily", androidx.work.ExistingWorkPolicy.KEEP,
                androidx.work.OneTimeWorkRequestBuilder<DailyWork>().build())
        }
    }
}

class MarkPaidReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val id = intent.getStringExtra("id") ?: return
        val nid = intent.getIntExtra("nid", 0)
        inBackground {
            Storage.setReminderDone(context, id, true)
            (context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager).cancel(nid)
        }
    }
}

// Alarms are cleared on reboot and on an app update, and a changed clock or time zone moves when they should ring:
// put the daily checks back.
class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action in setOf(Intent.ACTION_BOOT_COMPLETED, Intent.ACTION_MY_PACKAGE_REPLACED,
                Intent.ACTION_TIME_CHANGED, Intent.ACTION_TIMEZONE_CHANGED)) {
            DueReminders.schedule(context)
            inBackground { DueReminders.catchUp(context) }
            DailySummary.schedule(context)
            WeeklySummary.schedule(context)
        }
    }
}
