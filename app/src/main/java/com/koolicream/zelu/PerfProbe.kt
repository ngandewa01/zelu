package com.koolicream.zelu

import android.os.Build
import android.os.Looper
import android.os.Process
import android.os.SystemClock
import android.util.Log

// TEST BRANCH ONLY (test/rebuild-perf-qa): timing marks and a main-thread sampler for the start-up measurements.
// Logs under the tag ZPERF; every time is milliseconds since the process was started.
internal object PerfProbe {
    private val t0: Long = if (Build.VERSION.SDK_INT >= 24) Process.getStartUptimeMillis() else SystemClock.uptimeMillis()
    private val marks = java.util.concurrent.ConcurrentHashMap<String, Long>()
    private val mainThread: Thread = Looper.getMainLooper().thread
    fun now(): Long = SystemClock.uptimeMillis() - t0
    private fun onMain() = Thread.currentThread() === mainThread

    /** The first time [name] happens (later ones are logged with a count). */
    private val counts = java.util.concurrent.ConcurrentHashMap<String, Int>()
    fun mark(name: String) {
        val t = now(); val n = counts.merge(name, 1, Int::plus) ?: 1
        if (n == 1) marks[name] = t
        Log.i("ZPERF", "MARK $name${if (n > 1) "#$n" else ""} @$t ${if (onMain()) "main" else Thread.currentThread().name}")
    }

    /** Times [block]; logs it when it took 2 ms or more, with the thread it ran on. */
    inline fun <T> sec(name: String, block: () -> T): T {
        android.os.Trace.beginSection(name.take(120))
        val a = SystemClock.elapsedRealtimeNanos()
        try { return block() } finally {
            android.os.Trace.endSection()
            val ms = (SystemClock.elapsedRealtimeNanos() - a) / 1e6
            if (ms >= 2.0) logSec(name, ms)
        }
    }
    fun logSec(name: String, ms: Double) { Log.i("ZPERF", "SEC $name ${"%.1f".format(ms)}ms @${now()} ${if (onMain()) "main" else Thread.currentThread().name}") }

    // ---- the sampler: the main thread's stack every 5 ms for the first 12 s ----
    private class Sample(val t: Long, val label: String, val kind: String)
    @Volatile private var started = false

    fun start() {
        if (started) return; started = true
        run("start", 12_000L) { report(it) }
    }
    @Volatile var frameUntil = 12_000L
    /** Samples the main thread for [ms] from now (after a return to the app), and reports it under [tag]. */
    fun burst(tag: String, ms: Long = 6_000L) {
        val from = now(); frameUntil = from + ms; mark("burst:$tag")
        run(tag, from + ms) { list -> reportBurst(tag, from, list) }
    }
    private fun run(tag: String, end: Long, done: (List<Sample>) -> Unit) {
        Thread({
            val list = ArrayList<Sample>(3000); val step = 5L
            while (now() < end) {
                val st = try { mainThread.stackTrace } catch (_: Throwable) { emptyArray() }
                list.add(Sample(now(), label(st), kind(st)))
                try { Thread.sleep(step) } catch (_: InterruptedException) { break }
            }
            done(list)
        }, "zperf-$tag").apply { priority = Thread.MAX_PRIORITY; isDaemon = true }.start()
    }
    private fun reportBurst(tag: String, from: Long, list: List<Sample>) {
        val busy = list.count { it.kind != "idle" }
        Log.i("ZPERF", "BURST $tag from=$from samples=${list.size} busy=${busy * 5}ms")
        list.filter { it.kind != "idle" }.groupingBy { it.kind }.eachCount().entries.sortedByDescending { it.value }.forEach { Log.i("ZPERF", "  KIND $tag ${it.key} ${it.value * 5}ms") }
        list.filter { it.kind != "idle" }.groupingBy { it.label }.eachCount().entries.sortedByDescending { it.value }.take(25).forEach { Log.i("ZPERF", "  TOP $tag ${it.value * 5}ms ${it.key}") }
        val line = StringBuilder(); var a = from
        while (a < from + 6000) { val inB = list.filter { it.t >= a && it.t < a + 250 }; if (inB.isNotEmpty()) line.append("${a - from}:${inB.count { it.kind != "idle" } * 100 / inB.size}% "); a += 250 }
        Log.i("ZPERF", "BUSY250 $tag $line")
    }

    private fun idle(st: Array<StackTraceElement>) = st.isEmpty() || st[0].methodName == "nativePollOnce"
    private fun label(st: Array<StackTraceElement>): String {
        if (idle(st)) return "IDLE"
        val z = st.firstOrNull { it.className.startsWith("com.koolicream.zelu") && !it.className.contains("PerfProbe") }
        val top = st[0].let { it.className.substringAfterLast('.') + "." + it.methodName }
        return if (z == null) "lib:$top" else z.className.removePrefix("com.koolicream.zelu.").replace(Regex("\\$\\d+"), "") + "." + z.methodName.substringBefore('-') + ":" + z.lineNumber
    }
    private fun kind(st: Array<StackTraceElement>): String {
        if (idle(st)) return "idle"
        val s = st.take(60).joinToString("|") { it.className + "." + it.methodName }
        return when {
            s.contains("SharedPreferencesImpl") -> "prefs"
            s.contains("SQLite") || s.contains("androidx.room") -> "sqlite"
            s.contains("BitmapFactory") || s.contains("ImageDecoder") || s.contains("imageResource") || s.contains("loadImageBitmap") -> "bitmap"
            s.contains("java.util.regex") || s.contains("kotlin.text.Regex") -> "regex"
            s.contains("PathParser") -> "path-parse"
            s.contains("TextMeasurer") || s.contains("ParagraphIntrinsics") || s.contains("MultiParagraph") || s.contains("StaticLayout") || s.contains("TextLayout") -> "text"
            s.contains("Typeface") || s.contains("FontFamily") || s.contains("ResourcesCompat.getFont") -> "font"
            s.contains("DexFile") || s.contains("ClassLoader") || s.contains("Class.forName") -> "classload"
            s.contains("GcRoot") || s.contains("Runtime.gc") -> "gc"
            s.contains("Recomposer") || s.contains("ComposerImpl") || s.contains("CompositionImpl") -> when {
                s.contains("com.koolicream.zelu") -> "compose:zelu"
                else -> "compose:lib"
            }
            s.contains("MeasureAndLayoutDelegate") || s.contains("LayoutNode.remeasure") || s.contains("measure") -> "layout"
            s.contains("dispatchDraw") || s.contains(".draw") || s.contains("RenderNode") -> "draw"
            s.contains("Choreographer") -> "frame-other"
            else -> "other"
        }
    }

    private fun report(samples: List<Sample>) {
        val ff = marks["firstFrame"] ?: marks["homeFirstFrame"] ?: 0L
        val done = marks["openingDone"] ?: (ff + 1500)
        val phases = listOf("start..firstFrame" to (0L to ff), "firstFrame..homeDone" to (ff to done), "homeDone..+3s" to (done to done + 3000), "+3s..12s" to (done + 3000 to 12_000L))
        Log.i("ZPERF", "SAMPLES ${samples.size} firstFrame=$ff homeDone=$done marks=${marks.toSortedMap()}")
        for ((name, r) in phases) {
            val inP = samples.filter { it.t >= r.first && it.t < r.second }
            if (inP.isEmpty()) continue
            val busy = inP.count { it.kind != "idle" }
            Log.i("ZPERF", "PHASE $name ${r.first}-${r.second}ms samples=${inP.size} busy=${busy * 5}ms (${busy * 100 / inP.size}%)")
            inP.filter { it.kind != "idle" }.groupingBy { it.kind }.eachCount().entries.sortedByDescending { it.value }
                .forEach { Log.i("ZPERF", "  KIND $name ${it.key} ${it.value * 5}ms") }
            inP.filter { it.kind != "idle" }.groupingBy { it.label }.eachCount().entries.sortedByDescending { it.value }.take(25)
                .forEach { Log.i("ZPERF", "  TOP $name ${it.value * 5}ms ${it.key}") }
        }
        // Busy time per 250 ms, to see where the main thread stands still.
        val line = StringBuilder()
        for (b in 0 until 48) { val a = b * 250L; val inB = samples.filter { it.t >= a && it.t < a + 250 }; if (inB.isEmpty()) continue
            line.append("${a}:${inB.count { it.kind != "idle" } * 100 / inB.size}% ") }
        Log.i("ZPERF", "BUSY250 $line")
    }

    // ---- frames: every frame of the first 12 s that took 32 ms or more ----
    fun watchFrames(a: android.app.Activity) {
        if (Build.VERSION.SDK_INT < 26) return
        val ht = android.os.HandlerThread("zperf-frames").apply { start() }
        var n = 0; var slow = 0; var sum = 0L
        a.window.addOnFrameMetricsAvailableListener({ _, m, _ ->
            val start = m.getMetric(android.view.FrameMetrics.INTENDED_VSYNC_TIMESTAMP) / 1_000_000L - t0
            if (start > frameUntil) return@addOnFrameMetricsAvailableListener
            val total = m.getMetric(android.view.FrameMetrics.TOTAL_DURATION) / 1_000_000L
            n++; if (total >= 32) { slow++; sum += total
                Log.i("ZPERF", "FRAME @$start total=${total}ms input+anim=${(m.getMetric(android.view.FrameMetrics.INPUT_HANDLING_DURATION) + m.getMetric(android.view.FrameMetrics.ANIMATION_DURATION)) / 1_000_000}ms " +
                    "layout=${m.getMetric(android.view.FrameMetrics.LAYOUT_MEASURE_DURATION) / 1_000_000}ms draw=${m.getMetric(android.view.FrameMetrics.DRAW_DURATION) / 1_000_000}ms " +
                    "delay=${m.getMetric(android.view.FrameMetrics.UNKNOWN_DELAY_DURATION) / 1_000_000}ms first=${m.getMetric(android.view.FrameMetrics.FIRST_DRAW_FRAME)} (frames $n, slow $slow, slow sum ${sum}ms)") }
        }, android.os.Handler(ht.looper))
    }
}
