package com.koolicream.zelu

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.DashPathEffect
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.os.Build
import android.view.View
import android.widget.RemoteViews

// Home-screen widget: this month's spending against last month at the same point, a small chart of both, today's
// spend and the top category, the budget left and the next bill due. It follows the theme you picked in the app and
// updates whenever a new bank SMS arrives.
class ZeluWidget : AppWidgetProvider() {

    // Building the widget reads every payment, so it is done off the main thread.
    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) = inBackground {
        val views = build(context)
        for (id in ids) {
            try { manager.updateAppWidget(id, views) } catch (e: Exception) { CrashLog.warn("ZeluWidget.onUpdate", e) }
        }
    }

    companion object {
        fun refresh(context: Context) {
            if (context is DemoContext) return  // the widget shows your own data, never the sample
            try {
                val mgr = AppWidgetManager.getInstance(context)
                val ids = mgr.getAppWidgetIds(ComponentName(context, ZeluWidget::class.java))
                if (ids.isEmpty()) return
                val views = build(context)
                for (id in ids) mgr.updateAppWidget(id, views)
            } catch (e: Exception) { CrashLog.warn("ZeluWidget.refresh", e) }
        }

        private fun build(context: Context): RemoteViews {
            val theme = context.getSharedPreferences("zelu_theme", Context.MODE_PRIVATE)
            val set = if (theme.getBoolean("dark", false)) WidgetColors.DARK else WidgetColors.LIGHT

            // With the app lock on, the home screen shows no amounts, payees or bills: only that Zelu is locked.
            if (context.getSharedPreferences("zelu_security", Context.MODE_PRIVATE).getBoolean("lock", false)) {
                val v = RemoteViews(context.packageName, R.layout.widget_zelu)
                v.setInt(R.id.w_root, "setBackgroundColor", set.card.toInt())
                v.setImageViewBitmap(R.id.w_logo, ZeluMark.bitmap(60))
                v.setTextViewText(R.id.w_label, context.getString(R.string.zelu_is_locked))
                v.setTextColor(R.id.w_label, set.muted.toInt())
                for (id in listOf(R.id.w_delta, R.id.w_amount, R.id.w_chart, R.id.w_line1, R.id.w_line2)) v.setViewVisibility(id, View.GONE)
                openOnTap(context, v)
                return v
            }

            MonthCycle.load(context)   // the app may not be open, so the month rule is not loaded yet
            // Your month as the app counts it (from payday when you set one): the line and "vs last month" use the same days.
            val today = Dates.today()
            val month = MonthCycle.monthOf(today)
            val prevMonth = Dates.shiftMonth(month, -1)
            val day = MonthCycle.dayIndex(month, today)
            val rows = Storage.loadRows(context)
            // Same totals as the app's screens: expenses less refunds, transfers excluded.
            val cats = Analytics.categoryTotals(rows, month, "All")
            val spent = cats.values.sum()
            val todaySpent = Analytics.categoryTotalsBetween(rows, today, today, "All").values.sum()
            val budget = Storage.loadMonthlyBudget(context)

            // Running totals by day, this month and last, for the chart and the comparison.
            fun running(m: String): DoubleArray {
                val d = DoubleArray(MonthCycle.length(m) + 1)
                val (a, b) = MonthCycle.range(m)
                rows.filter { it.kind == Kind.EXPENSE && it.date.take(10) in a..b }.forEach { val i = MonthCycle.dayIndex(m, it.date); if (i in 1 until d.size) d[i] += it.amount }
                for (i in 1 until d.size) d[i] += d[i - 1]
                return d
            }
            val cur = running(month)
            val prev = running(prevMonth)
            val prevSameDay = prev[day.coerceAtMost(prev.size - 1)]

            val v = RemoteViews(context.packageName, R.layout.widget_zelu)
            v.setInt(R.id.w_root, "setBackgroundColor", set.card.toInt())
            v.setImageViewBitmap(R.id.w_logo, ZeluMark.bitmap(60))

            v.setTextViewText(R.id.w_label, Dates.monthLong(month))
            v.setTextColor(R.id.w_label, set.muted.toInt())
            val hide = Notifier.hidden(context)
            fun m(x: Double) = if (hide) Privacy.MASK else money(x)
            if (prevSameDay > 0 && cur[day.coerceAtMost(cur.size - 1)] > 0) {
                val pct = Math.round((cur[day.coerceAtMost(cur.size - 1)] - prevSameDay) / prevSameDay * 100).toInt()
                val prevName = Dates.monthLong(prevMonth).take(3)
                v.setTextViewText(R.id.w_delta, (if (pct > 0) "▲ $pct%" else "▼ ${-pct}%") + " vs $prevName")
                v.setTextColor(R.id.w_delta, (if (pct > 0) set.warn else set.income).toInt())
                v.setViewVisibility(R.id.w_delta, View.VISIBLE)
            } else v.setViewVisibility(R.id.w_delta, View.GONE)

            v.setTextViewText(R.id.w_amount, m(spent))
            v.setTextColor(R.id.w_amount, set.ink.toInt())
            v.setImageViewBitmap(R.id.w_chart, chart(cur, prev, day, budget, set))

            // Line 1: today, and the budget left or the top category.
            val top = cats.filter { it.value > 0 }.maxByOrNull { it.value }
            val second = when {
                budget > 0 && spent <= budget -> m(budget - spent) + " left of " + m(budget)
                budget > 0 -> m(spent - budget) + " over budget"
                top != null -> "Most on " + catName(top.key) + " " + m(top.value)
                else -> ""
            }
            v.setTextViewText(R.id.w_line1, listOf("Today " + m(todaySpent), second).filter { it.isNotBlank() }.joinToString("  ·  "))
            v.setTextColor(R.id.w_line1, set.ink.toInt())

            // Line 2: the next bill not yet paid.
            val next = nextDue(context, rows, today)
            if (next != null) {
                val name = next.counterparty?.takeIf { it.isNotBlank() } ?: next.account
                v.setTextViewText(R.id.w_line2, "Next due  " + name + "  " + m(next.amount) + "  ·  " + shortDate(next.dueDate))
                v.setTextColor(R.id.w_line2, (if (next.dueDate <= Dates.shiftDays(today, 3)) set.warn else set.muted).toInt())
                v.setViewVisibility(R.id.w_line2, View.VISIBLE)
            } else v.setViewVisibility(R.id.w_line2, View.GONE)

            openOnTap(context, v)
            return v
        }

        private fun openOnTap(context: Context, v: RemoteViews) {
            val launch = context.packageManager.getLaunchIntentForPackage(context.packageName) ?: return
            val flags = PendingIntent.FLAG_UPDATE_CURRENT or (if (Build.VERSION.SDK_INT >= 23) PendingIntent.FLAG_IMMUTABLE else 0)
            v.setOnClickPendingIntent(R.id.w_root, PendingIntent.getActivity(context, 3, launch, flags))
        }

        /** The earliest unpaid bill due today or later, judged the same way as the Dues screen. */
        private fun nextDue(context: Context, rows: List<Row>, today: String): Reminder? {
            val reminders = Storage.loadReminders(context)
            val state = Storage.loadReminderState(context)
            val auto = autoSettledReminders(reminders, rows)
            return reminders.filter { r -> r.dueDate >= today && !(state[r.id] ?: (r.id in auto)) && r.amount > 0 }
                .minByOrNull { it.dueDate }
        }

        private fun shortDate(ymd: String): String = try {
            val d = ymd.substring(8, 10).toInt()
            "$d " + Dates.monthLong(ymd.take(7)).take(3)
        } catch (_: Exception) { ymd }

        /** Running spend this month (solid, up to today) over last month (dashed), and the budget as a line. */
        private fun chart(cur: DoubleArray, prev: DoubleArray, day: Int, budget: Double, set: WidgetColors): Bitmap {
            val w = 720; val h = 150; val pad = 8f
            val b = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
            val c = Canvas(b)
            val days = (cur.size - 1).coerceAtLeast(28)
            val top = maxOf(cur.getOrElse(day) { 0.0 }, prev.last(), budget, 1.0) * 1.08
            fun x(d: Int) = pad + (w - 2 * pad) * (d - 1) / (days - 1).toFloat()
            fun y(v: Double) = (h - pad - (h - 2 * pad) * (v / top)).toFloat()

            // Base line.
            c.drawLine(pad, h - pad, w - pad, h - pad, Paint().apply { color = set.line.toInt(); strokeWidth = 3f })
            if (budget > 0) c.drawLine(pad, y(budget), w - pad, y(budget), Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = set.warn.toInt(); alpha = 140; strokeWidth = 3f; pathEffect = DashPathEffect(floatArrayOf(6f, 10f), 0f)
            })
            if (prev.size > 2) {
                val pp = Path().apply { moveTo(x(1), y(prev[1])); for (d in 2 until prev.size) lineTo(x(d.coerceAtMost(days)), y(prev[d])) }
                c.drawPath(pp, Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = set.muted.toInt(); alpha = 150; style = Paint.Style.STROKE; strokeWidth = 5f
                    pathEffect = DashPathEffect(floatArrayOf(14f, 12f), 0f); strokeCap = Paint.Cap.ROUND
                })
            }
            val last = day.coerceAtMost(cur.size - 1)
            if (last >= 1) {
                val line = Path().apply { moveTo(x(1), y(cur[1])); for (d in 2..last) lineTo(x(d), y(cur[d])) }
                val fill = Path(line).apply { lineTo(x(last), h - pad); lineTo(x(1), h - pad); close() }
                c.drawPath(fill, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = set.accent.toInt(); alpha = 45 })
                c.drawPath(line, Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = set.accent.toInt(); style = Paint.Style.STROKE; strokeWidth = 7f; strokeJoin = Paint.Join.ROUND; strokeCap = Paint.Cap.ROUND
                })
                c.drawCircle(x(last), y(cur[last]), 11f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = set.accent.toInt() })
                c.drawCircle(x(last), y(cur[last]), 5f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = set.card.toInt() })
            }
            return b
        }
    }
}

/** The widget's colours: the Flickbook theme's page card, ink, muted text, line, marigold, money in and warning. */
internal class WidgetColors(val card: Long, val ink: Long, val muted: Long, val line: Long, val accent: Long, val income: Long, val warn: Long) {
    companion object {
        val LIGHT = WidgetColors(0xFFFFFFFF, 0xFF1B1C19, 0xFF585B54, 0x1C1B1C19, 0xFFFFB01F, 0xFF1E7A46, 0xFFA8400D)
        val DARK = WidgetColors(0xFF1C1D1A, 0xFFE9E9E1, 0xFFA6A99F, 0x1CE9E9E1, 0xFFF2B544, 0xFF6CC795, 0xFFEE9A6C)
    }
}
