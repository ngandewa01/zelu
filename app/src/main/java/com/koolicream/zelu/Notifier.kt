package com.koolicream.zelu

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.os.Build
import androidx.compose.ui.graphics.toArgb

// Posts a local "bills due soon" notification. Best-effort: if the notification
// permission isn't granted (Android 13+), notify() is a silent no-op.
object Notifier {
    private const val CHANNEL = "zelu_dues"
    private const val ID = 1001
    private const val READY_CHANNEL = "zelu_ready"
    private const val READY_ID = 1002

    /** Opens Zelu on a given place: "dues", or one payment by its id. The app reads these in MainActivity. */
    fun openIntent(context: Context, open: String? = null, rowId: String? = null): android.content.Intent? =
        context.packageManager.getLaunchIntentForPackage(context.packageName)?.apply {
            addFlags(android.content.Intent.FLAG_ACTIVITY_SINGLE_TOP or android.content.Intent.FLAG_ACTIVITY_CLEAR_TOP)
            open?.let { putExtra(DeepLink.EXTRA_OPEN, it) }
            rowId?.let { putExtra(DeepLink.EXTRA_ROW, it) }
        }

    fun notifyDueSoon(context: Context, count: Int, line: String) {
        if (context is DemoContext) return
        if (count <= 0) return
        try {
            val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                nm.createNotificationChannel(
                    NotificationChannel(CHANNEL, "Bill reminders", NotificationManager.IMPORTANCE_DEFAULT),
                )
            }
            val launch = openIntent(context, open = DeepLink.DUES)
            val flags = PendingIntent.FLAG_UPDATE_CURRENT or
                (if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) PendingIntent.FLAG_IMMUTABLE else 0)
            val pi = PendingIntent.getActivity(context, 3, launch, flags)
            val builder = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O)
                Notification.Builder(context, CHANNEL) else @Suppress("DEPRECATION") Notification.Builder(context)
            builder.setSmallIcon(R.drawable.ic_stat_zelu).setColor(accentInt(context))
                .setContentTitle(if (count == 1) "A bill is due soon" else "$count bills due soon")
                .setContentText(line)
                .setAutoCancel(true)
                .setContentIntent(pi)
            nm.notify(ID, hideOnLockScreen(context, builder, CHANNEL).build())
        } catch (e: Exception) {
            CrashLog.warn("Notifier.notifyDueSoon", e)
            // notifications are best-effort
        }
    }

    // The first read of the inbox can take a while: if the person left the app meanwhile, this says it is done.
    fun notifyReady(context: Context, payments: Int) {
        if (context is DemoContext) return
        try {
            val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                nm.createNotificationChannel(
                    NotificationChannel(READY_CHANNEL, context.getString(R.string.notif_ready_channel), NotificationManager.IMPORTANCE_DEFAULT),
                )
            }
            val launch = context.packageManager.getLaunchIntentForPackage(context.packageName)
            val flags = PendingIntent.FLAG_UPDATE_CURRENT or
                (if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) PendingIntent.FLAG_IMMUTABLE else 0)
            val pi = PendingIntent.getActivity(context, 0, launch, flags)
            val builder = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O)
                Notification.Builder(context, READY_CHANNEL) else @Suppress("DEPRECATION") Notification.Builder(context)
            builder.setSmallIcon(R.drawable.ic_stat_zelu).setColor(accentInt(context))
                .setContentTitle(context.getString(R.string.notif_ready_title))
                .setContentText(context.resources.getQuantityString(R.plurals.notif_ready_text, payments, payments))
                .setAutoCancel(true)
                .setContentIntent(pi)
            nm.notify(READY_ID, hideOnLockScreen(context, builder, READY_CHANNEL).build())
        } catch (e: Exception) {
            CrashLog.warn("Notifier.notifyReady", e)
        }
    }

    // With the app lock on, amounts, payees and accounts are not shown on the lock screen: it shows only that Zelu has
    // something new, and the full notification once the phone is unlocked.
    fun hideOnLockScreen(context: Context, b: Notification.Builder, channel: String): Notification.Builder {
        val locked = try { context.getSharedPreferences("zelu_security", Context.MODE_PRIVATE).getBoolean("lock", false) } catch (_: Exception) { false }
        if (!locked) return b
        val pub = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O)
            Notification.Builder(context, channel) else @Suppress("DEPRECATION") Notification.Builder(context)
        pub.setSmallIcon(R.drawable.ic_stat_zelu).setColor(accentInt(context))
            .setContentTitle(context.getString(R.string.app_name)).setContentText(context.getString(R.string.notif_locked_text))
        return b.setVisibility(Notification.VISIBILITY_PRIVATE).setPublicVersion(pub.build())
    }

    fun enabled(context: Context): Boolean = try {
        (context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager).areNotificationsEnabled()
    } catch (_: Exception) { true }

    fun openSettings(context: Context) {
        try {
            context.startActivity(Intent(android.provider.Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                .putExtra(android.provider.Settings.EXTRA_APP_PACKAGE, context.packageName)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        } catch (e: Exception) { CrashLog.warn("Notifier.openSettings", e) }
    }

    fun openBatterySettings(context: Context) {
        try {
            context.startActivity(Intent(android.provider.Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        } catch (e: Exception) { CrashLog.warn("Notifier.openBatterySettings", e) }
    }

    // A sample payment alert, so you can check alerts reach you without waiting for a real one.
    fun notifyTest(context: Context) {
        notifyTxn(context, Row(
            id = "test-" + System.currentTimeMillis(), date = "", paise = 45_000, direction = Dir.DEBIT,
            counterparty = "Swiggy (test)", ref = null, raw = "", source = "", account = "", kind = Kind.EXPENSE, category = "Food",
        ))
    }

    // The theme accent (as chosen in the app), for tinting the status-bar icon.
    // One colour for every Zelu notification (payments, bills, summaries, recap): the design's gold.
    const val BRAND_COLOR = 0xFFC8A04E.toInt()
    @Suppress("UNUSED_PARAMETER") private fun accentInt(context: Context): Int = BRAND_COLOR
    // "Hide amounts" covers alerts too: amounts and balances show as ₹ ••••.
    fun hidden(context: Context): Boolean = try { context.getSharedPreferences("zelu_security", Context.MODE_PRIVATE).getBoolean("hide_balance", false) } catch (_: Exception) { false }
    fun amt(context: Context, v: Double): String = if (hidden(context)) Privacy.MASK else money(v)

    // "HDFC 8352" -> "HDFC (8352)", "HDFC CC 9065" -> "HDFC CC (9065)"
    private fun prettyAcct(account: String): String = AccountBook.displayName(account.trim()).let { a ->
        val k = a.lastIndexOf(' ')
        if (k > 0 && a[k + 1].isDigit() && !a.startsWith("Account ending")) a.substring(0, k) + " (" + a.substring(k + 1) + ")" else a
    }

    // A rounded tile: the merchant's brand colour and mark, or the category colour with its emoji / initial.
    private fun tileBitmap(context: Context, r: Row): Bitmap {
        val size = (context.resources.displayMetrics.density * 64f).toInt().coerceAtLeast(96)
        val bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        val name = r.counterparty?.takeIf { it.isNotBlank() } ?: r.category
        val brand = brandFor(name)
        val bg = brand?.bg?.toArgb() ?: catColor(r.category).toArgb()
        val fg = brand?.fg?.toArgb() ?: 0xFFFFFFFF.toInt()
        val label = brand?.mark ?: CAT_ICON[r.category] ?: name.trim().take(1).uppercase().ifBlank { "Z" }
        val p = Paint(Paint.ANTI_ALIAS_FLAG)
        p.color = bg
        c.drawRoundRect(RectF(0f, 0f, size.toFloat(), size.toFloat()), size * 0.26f, size * 0.26f, p)
        p.color = fg
        p.textAlign = Paint.Align.CENTER
        p.typeface = Typeface.DEFAULT_BOLD
        p.textSize = size * 0.5f
        c.drawText(label, size / 2f, size / 2f - (p.descent() + p.ascent()) / 2f, p)
        return bmp
    }

    // "₹2,100 left of your ₹10,000 Groceries budget" for a spend in a category you have a budget for.
    private fun budgetLine(context: Context, r: Row): Pair<String, String>? {
        if (r.kind != Kind.EXPENSE || r.direction != Dir.DEBIT) return null
        val budget = Storage.loadBudgets(context)[r.category] ?: return null
        if (budget <= 0.0) return null
        // Your month, as the app counts it (from payday when you set one), with refunds taken off.
        runCatching { MonthCycle.load(context) }
        val month = MonthCycle.monthOf(r.date.ifBlank { Dates.today() })
        val (from, to) = MonthCycle.range(month)
        val inMonth = Storage.loadRows(context).filter { it.category == r.category && it.date.take(10) in from..to }
        val spent = inMonth.filter { it.kind == Kind.EXPENSE && it.direction == Dir.DEBIT }.rupees() -
            inMonth.filter { it.direction == Dir.CREDIT && Analytics.isPairedRefund(it) }.rupees()
        val left = budget - spent
        val short = if (left >= 0) amt(context, left) + " left" else amt(context, -left) + " over"
        val full = if (left >= 0) amt(context, left) + " left of your " + amt(context, budget) + " " + catName(r.category) + " limit"
        else amt(context, -left) + " over your " + amt(context, budget) + " " + catName(r.category) + " limit"
        return short to full
    }

    // Quiet "HDFC (8352) · ₹79,377.50 · Current balance". The account shows once, in the header.
    // One per account; a newer balance replaces the older.
    fun notifyBalance(context: Context, account: String, balance: Double) {
        if (context is DemoContext) return
        if (!NotifyPrefs.spend(context)) return
        try {
            val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                nm.createNotificationChannel(
                    NotificationChannel("zelu_balance", "Account balance", NotificationManager.IMPORTANCE_LOW),
                )
            }
            val launch = context.packageManager.getLaunchIntentForPackage(context.packageName)
            val flags = PendingIntent.FLAG_UPDATE_CURRENT or
                (if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) PendingIntent.FLAG_IMMUTABLE else 0)
            val pi = PendingIntent.getActivity(context, 2, launch, flags)
            val builder = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O)
                Notification.Builder(context, "zelu_balance") else @Suppress("DEPRECATION") Notification.Builder(context)
            val shown = prettyAcct(account)
            val logo = bankLogoRes(account)?.let { BitmapFactory.decodeResource(context.resources, it) }
            builder.setSmallIcon(R.drawable.ic_stat_zelu)
                .setColor(accentInt(context))
                .setSubText(shown)
                .setContentTitle(if (hidden(context)) Privacy.MASK else moneyPaise(balance))
                .setContentText("Current balance")
                .setAutoCancel(true)
                .setOnlyAlertOnce(true)
                .setContentIntent(pi)
            if (logo != null) builder.setLargeIcon(logo)
            nm.notify(60000 + (account.hashCode() and 0x7fffffff) % 1000, hideOnLockScreen(context, builder, "zelu_balance").build())
        } catch (e: Exception) {
            CrashLog.warn("Notifier.notifyBalance", e)
            // best-effort
        }
    }

    // One notification per new transaction: "₹450 spent at Swiggy" / "Food · ₹2,100 left" (+ account header).
    fun notifyTxn(context: Context, r: Row) {
        if (context is DemoContext) return
        if (!NotifyPrefs.spend(context)) return
        try {
            val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                nm.createNotificationChannel(
                    NotificationChannel("zelu_txn_hi", "Payments", NotificationManager.IMPORTANCE_HIGH),
                )
            }
            val launch = openIntent(context, rowId = r.id)
            val flags = PendingIntent.FLAG_UPDATE_CURRENT or
                (if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) PendingIntent.FLAG_IMMUTABLE else 0)
            // Each payment's alert opens that payment, so each gets its own request code.
            val pi = PendingIntent.getActivity(context, 100 + (r.id.hashCode() and 0xffff), launch, flags)
            val builder = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O)
                Notification.Builder(context, "zelu_txn_hi") else @Suppress("DEPRECATION") Notification.Builder(context).setPriority(Notification.PRIORITY_HIGH)
            val amt = amt(context, r.amount)
            val credit = r.direction == Dir.CREDIT
            val who = r.counterparty?.takeIf { it.isNotBlank() } ?: ""
            val unknown = r.category == "Unknown" && r.direction == Dir.DEBIT
            val nid = (r.id.hashCode() and 0x7fffffff) % 900000 + 2000
            if (unknown) {
                // One button that opens the payment, where the full category list is (two fixed guesses rarely fit).
                builder.addAction(Notification.Action.Builder(null, "Categorise", pi).build())
                val skip = Intent(context, CategorizeReceiver::class.java)
                    .putExtra("id", r.id).putExtra("payee", r.counterparty ?: "")
                    .putExtra("category", "Ignore").putExtra("kind", Kind.IGNORE.key).putExtra("nid", nid)
                builder.addAction(Notification.Action.Builder(null, "Not spending",
                    PendingIntent.getBroadcast(context, nid * 4 + 3, skip, flags)).build())
            }
            // Moving money to yourself or lending isn't spending. The shop comes first, so a short line still says where it went.
            val title = when {
                credit -> if (who.isNotEmpty()) "$who · $amt received" else "$amt received"
                r.kind == Kind.TRANSFER -> "$amt moved" + if (who.isNotEmpty()) " to $who" else " between your accounts"
                r.kind == Kind.LENT -> "$amt lent" + if (who.isNotEmpty()) " to $who" else ""
                who.isNotEmpty() -> "$who · $amt"
                else -> "$amt spent"
            }
            val bud = budgetLine(context, r)
            val line2 = when {
                unknown -> "Unknown payee. Tag it so Zelu remembers."
                bud != null -> r.category + " · " + bud.first
                else -> r.category
            }
            val acct = if (r.account.isNotBlank()) prettyAcct(r.account) else ""
            builder.setSmallIcon(R.drawable.ic_stat_zelu)
                .setColor(accentInt(context))
                .setLargeIcon(tileBitmap(context, r))
                .setContentTitle(title)
                .setContentText(line2)
                .setStyle(Notification.BigTextStyle().bigText(
                    (if (bud != null) r.category + " · " + bud.second else line2) + (if (acct.isNotEmpty()) "\n$acct" else "")))
                .setAutoCancel(true)
                .setContentIntent(pi)
            nm.notify(nid, hideOnLockScreen(context, builder, "zelu_txn_hi").build())
        } catch (e: Exception) {
            CrashLog.warn("Notifier.notifyTxn", e)
            // best-effort
        }
    }
}
