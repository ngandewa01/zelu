package com.koolicream.zelu

import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Test
import org.junit.runner.RunWith

// How long each frame takes while the cards are swiped. Runs on the build before the faces and on the new one, on the same phone.
@RunWith(AndroidJUnit4::class)
class QaSwipeTest {
    private val v = InstrumentationRegistry.getArguments().getString("v") ?: "swipe"
    private var n = 0
    private fun row(date: String, a: Double, acc: String) = Row("qw" + (n++), date, paiseOf(a), Dir.DEBIT, "Shop $n", null, "Paid by card", "sms", acc, Kind.EXPENSE, listOf("Shopping", "Food", "Health", "Travel")[n % 4], Dates.parse(date).timeInMillis + 40_000_000L)
    private fun st(acc: String, due: String, a: Double) = Reminder("$acc-$due", due, a, 100.0, null, acc, false, "Statement", "S")
    @Test fun swipe() {
        val k = QaKit(v); val cards = listOf("HDFC CC 1291", "ICICI CC 7003", "RBL CC 4402", "SBI CC 5544", "FEDERAL CC 2290")
        k.seed(emptyList()) { c -> Storage.saveRows(c, cards.flatMap { a -> listOf(row("2026-12-02", 1240.0, a), row("2026-12-09", 649.0, a), row("2026-12-11", 890.0, a)) }); Storage.saveReminders(c, cards.mapIndexed { i, a -> st(a, "2026-12-${22 + i}", 1000.0 * (i + 2)) }); Storage.confirmShownAccounts(c) }
        k.launch(); k.settle(900); k.nav(Tab.DUES); k.waitFor(8000) { k.has("card-deck") }; k.settle(2500)
        val times = java.util.Collections.synchronizedList(ArrayList<LongArray>()); val h = android.os.HandlerThread("frames").apply { start() }
        val see = android.view.Window.OnFrameMetricsAvailableListener { _, m, _ -> times.add(longArrayOf(m.getMetric(android.view.FrameMetrics.TOTAL_DURATION), m.getMetric(android.view.FrameMetrics.DRAW_DURATION), m.getMetric(android.view.FrameMetrics.SYNC_DURATION) + m.getMetric(android.view.FrameMetrics.COMMAND_ISSUE_DURATION) + m.getMetric(android.view.FrameMetrics.SWAP_BUFFERS_DURATION), m.getMetric(android.view.FrameMetrics.LAYOUT_MEASURE_DURATION) + m.getMetric(android.view.FrameMetrics.ANIMATION_DURATION))) }
        fun one(dx: Float) { val d = k.nodes().last { it.config.getOrNull(SemanticsProperties.TestTag) == "card-deck" }; val W = k.app.resources.displayMetrics.widthPixels
            val x = d.positionOnScreen.x + d.size.width * (if (dx < 0) .8f else .2f); val y = d.positionOnScreen.y + d.size.height * .6f; val t0 = android.os.SystemClock.uptimeMillis()
            fun send(a: Int, px: Float) { val e = android.view.MotionEvent.obtain(t0, android.os.SystemClock.uptimeMillis(), a, px, y, 0).apply { source = android.view.InputDevice.SOURCE_TOUCHSCREEN }; k.inst.uiAutomation.injectInputEvent(e, false); e.recycle() }
            send(0, x); for (i in 1..20) { Thread.sleep(16); send(2, x + dx * W * i / 20) }; send(1, x + dx * W); Thread.sleep(750) }
        fun round(name: String, count: Int) { times.clear(); repeat(count) { one(if (it % 6 == 5) .5f else -.5f) }; val l = times.toList(); if (l.isEmpty()) { k.log("FRAMES $name none"); return }
            fun p(i: Int, q: Double) = l.map { it[i] }.sorted()[(l.size * q).toInt().coerceAtMost(l.lastIndex)] / 1e6
            k.log("FRAMES $name n=${l.size} " + listOf("total", "draw", "gpu", "ui").mapIndexed { i, w -> w + " p50=%.1f p90=%.1f p95=%.1f p99=%.1f".format(p(i, .5), p(i, .9), p(i, .95), p(i, .99)) }.joinToString(" | ") + " over16=${l.count { it[0] > 16_700_000 }} over32=${l.count { it[0] > 33_300_000 }} over100=${l.count { it[0] > 100_000_000 }}") }
        k.onUi { k.act!!.window.addOnFrameMetricsAvailableListener(see, android.os.Handler(h.looper)) }
        round("$v first", 6); round("$v a", 24); round("$v b", 24); k.picture("end"); k.log("END")
    }
}
