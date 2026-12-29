package com.koolicream.zelu

import android.content.Context
import android.graphics.Bitmap
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.junit4.ComposeTestRule
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.graphics.toArgb
import androidx.test.core.app.ActivityScenario
import androidx.test.platform.app.InstrumentationRegistry
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

// Opens the app on made-up data, takes pictures, and writes down where every piece of text and every button sits.
internal class QaKit(val compose: ComposeTestRule, val tag: String) {
    val inst = InstrumentationRegistry.getInstrumentation()
    val app: Context = inst.targetContext.applicationContext
    val dir = File(app.getExternalFilesDir(null), "qa/$tag").apply { mkdirs() }
    var scenario: ActivityScenario<MainActivity>? = null
    val s: AppState get() = RowOpen.app!!
    private val log = File(dir, "log.txt")
    fun log(t: String) { log.appendText(t + "\n"); android.util.Log.i("ZQA", t) }
    val external = ArrayList<String>()

    /** Anything that would leave the app (settings, a share sheet, a permission box) is noted and stopped. */
    private val monitor = object : android.app.Instrumentation.ActivityMonitor() {
        override fun onStartActivity(i: android.content.Intent): android.app.Instrumentation.ActivityResult? {
            if (i.component?.packageName == app.packageName) return null
            external.add((i.action ?: "") + " " + (i.dataString ?: "") + " " + (i.component?.className ?: "") + " " + (i.getStringArrayExtra("android.content.pm.extra.REQUEST_PERMISSIONS_NAMES")?.joinToString() ?: ""))
            return android.app.Instrumentation.ActivityResult(android.app.Activity.RESULT_CANCELED, null)
        }
    }

    fun prefs(n: String) = app.getSharedPreferences(n, Context.MODE_PRIVATE)
    fun wipe() {
        scenario?.close(); scenario = null
        Storage.eraseAll(app)
        File(app.applicationInfo.dataDir, "shared_prefs").listFiles()?.forEach { prefs(it.name.removeSuffix(".xml")).edit().clear().commit() }
        Demo.load(app); MonthCycle.load(app); Privacy.load(app)
        ZTheme.dark = false
    }

    /** Made-up messages read by the app's own reader, the accounts step already answered. */
    fun seed(msgs: List<RawSms>, dark: Boolean = false, name: String = "Asha", extra: (Context) -> Unit = {}) {
        wipe()
        Ingest.rebuild(app, msgs)
        Storage.setDataVersion(app, Storage.PARSER_VERSION)
        Storage.confirmShownAccounts(app); Storage.setAccountsConfirmed(app)
        prefs("zelu_theme").edit().putBoolean("dark", dark).commit()
        prefs("zelu_profile").edit().putString("name", name).putBoolean("asked", true).commit()
        for (k in listOf("name", "month", "backup")) prefs("zelu_setup").edit().putBoolean(k, true).commit()
        extra(app)
    }

    fun launch(ready: () -> Boolean = { has("nav-ledger") }) {
        scenario?.close()
        try { inst.removeMonitor(monitor) } catch (_: Exception) { }
        inst.addMonitor(monitor)
        RowOpen.id = null
        scenario = ActivityScenario.launch(MainActivity::class.java)
        waitFor(25_000) { ready() }
        settle()
    }

    fun has(tag: String) = nodes().any { it.config.getOrNull(SemanticsProperties.TestTag) == tag }
    fun waitFor(ms: Long, c: () -> Boolean): Boolean { val end = System.currentTimeMillis() + ms; while (System.currentTimeMillis() < end) { try { if (c()) return true } catch (_: Throwable) { }; Thread.sleep(120) }; return false }
    fun settle(ms: Long = 450) { try { compose.waitForIdle() } catch (_: Throwable) { }; Thread.sleep(ms); try { compose.waitForIdle() } catch (_: Throwable) { } }

    fun roots(): List<SemanticsNode> = try { compose.onAllNodes(isRoot(), useUnmergedTree = true).fetchSemanticsNodes(false) } catch (_: Throwable) { emptyList() }
    fun nodes(): List<SemanticsNode> { val o = ArrayList<SemanticsNode>(); fun go(n: SemanticsNode) { o.add(n); n.children.forEach { go(it) } }; roots().forEach { go(it) }; return o }
    fun words(n: SemanticsNode): String { val o = ArrayList<String>(); fun go(x: SemanticsNode) { x.config.getOrNull(SemanticsProperties.ContentDescription)?.let { o.addAll(it) }; x.config.getOrNull(SemanticsProperties.Text)?.forEach { o.add(it.text) }; x.config.getOrNull(SemanticsProperties.EditableText)?.let { o.add(it.text) }; x.children.forEach { go(it) } }; go(n); return o.filter { it.isNotBlank() }.joinToString(" | ") }
    fun allText(): String = roots().joinToString(" || ") { words(it) }

    fun picture(name: String, w: Int = 0) {
        val b = inst.uiAutomation.takeScreenshot() ?: return
        val k = if (w == 0) 1f else w.toFloat() / b.width
        val c = Bitmap.createScaledBitmap(b.copy(Bitmap.Config.ARGB_8888, false), (b.width * k).toInt(), (b.height * k).toInt(), true)
        File(dir, "$name.webp").outputStream().use { c.compress(Bitmap.CompressFormat.WEBP_LOSSY, 72, it) }
    }

    /** Every node on screen: words, place, size, whether it can be pressed, and how its text was laid out. */
    fun dump(name: String) {
        val dm = app.resources.displayMetrics; val out = JSONArray()
        roots().forEachIndexed { ri, root ->
            fun go(n: SemanticsNode, depth: Int, scroll: Boolean) {
                val c = n.config; val o = JSONObject(); val p = n.positionOnScreen
                val txt = c.getOrNull(SemanticsProperties.Text)?.joinToString("") { it.text } ?: c.getOrNull(SemanticsProperties.EditableText)?.text
                val desc = c.getOrNull(SemanticsProperties.ContentDescription)?.joinToString()
                val click = c.contains(SemanticsActions.OnClick)
                val sc = scroll || c.contains(SemanticsActions.ScrollBy)
                if (txt != null || desc != null || click || c.contains(SemanticsProperties.TestTag)) {
                    o.put("r", ri).put("d", depth).put("b", JSONArray(listOf(p.x.toInt(), p.y.toInt(), n.size.width, n.size.height)))
                    val v = n.boundsInWindow; o.put("v", JSONArray(listOf(v.width.toInt(), v.height.toInt())))
                    if (txt != null) o.put("t", txt); if (desc != null) o.put("cd", desc)
                    if (click) o.put("c", 1); if (c.contains(SemanticsProperties.Disabled)) o.put("dis", 1); if (sc) o.put("sc", 1)
                    c.getOrNull(SemanticsProperties.Role)?.let { o.put("role", it.toString()) }
                    c.getOrNull(SemanticsProperties.TestTag)?.let { o.put("tag", it) }
                    if (click) o.put("w", words(n).take(120))
                    if (txt != null) c.getOrNull(SemanticsActions.GetTextLayoutResult)?.action?.let { act ->
                        val l = ArrayList<TextLayoutResult>()
                        try { compose.runOnUiThread { act(l) } } catch (_: Throwable) { }
                        l.firstOrNull()?.let { t ->
                            val st = t.layoutInput.style
                            o.put("fs", st.fontSize.value.toDouble()).put("fw", st.fontWeight?.weight ?: 400).put("col", String.format("%08X", st.color.toArgb()))
                            o.put("ln", t.lineCount).put("ov", t.hasVisualOverflow).put("el", (0 until t.lineCount).any { t.isLineEllipsized(it) }).put("ff", (st.fontFamily ?: "default").toString().take(60))
                        }
                    }
                    out.put(o)
                }
                n.children.forEach { go(it, depth + 1, sc) }
            }
            go(root, 0, false)
        }
        File(dir, "$name.json").writeText(JSONObject().put("name", name).put("w", dm.widthPixels).put("h", dm.heightPixels).put("den", dm.density.toDouble()).put("fs", app.resources.configuration.fontScale.toDouble()).put("nodes", out).toString())
    }

    /** A picture and a list, then the same further down the page, up to [pages] screens. */
    fun shot(name: String, pages: Int = 1) {
        try {
            picture(name); dump(name)
            for (i in 1 until pages) {
                val list = compose.onAllNodes(androidx.compose.ui.test.SemanticsMatcher("scrolls") { n ->
                    n.config.contains(SemanticsActions.ScrollBy) && (n.config.getOrNull(SemanticsProperties.VerticalScrollAxisRange)?.let { r -> r.maxValue() > 0f && r.value() < r.maxValue() - 1f } ?: false) })
                val k = list.fetchSemanticsNodes(false); if (k.isEmpty()) break
                val n = k.maxBy { it.size.height * it.size.width }
                compose.runOnUiThread { n.config[SemanticsActions.ScrollBy].action?.invoke(0f, n.size.height.coerceAtMost(app.resources.displayMetrics.heightPixels) * 0.72f) }
                settle(500); picture("${name}_p$i"); dump("${name}_p$i")
            }
        } catch (t: Throwable) { log("SHOT FAILED $name: $t") }
    }

    fun ui(f: () -> Unit) { inst.runOnMainSync(f); settle() }
    /** Presses the first thing that can be pressed whose words contain [w]. */
    fun tap(w: String, nth: Int = 0): Boolean {
        val n = nodes().filter { it.config.contains(SemanticsActions.OnClick) && words(it).contains(w, true) }.sortedBy { it.size.width * it.size.height }.getOrNull(nth) ?: run { log("NO BUTTON '$w'"); return false }
        compose.runOnUiThread { n.config[SemanticsActions.OnClick].action?.invoke() }; settle(); return true
    }
    fun type(w: String, value: String): Boolean {
        val n = nodes().filter { it.config.contains(SemanticsActions.SetText) && (w.isEmpty() || words(it).contains(w, true) || it.config.getOrNull(SemanticsProperties.TestTag) == w) }.firstOrNull() ?: run { log("NO FIELD '$w'"); return false }
        compose.runOnUiThread { n.config[SemanticsActions.SetText].action?.invoke(androidx.compose.ui.text.AnnotatedString(value)) }; settle(250); return true
    }
    fun back() { try { inst.uiAutomation.performGlobalAction(android.accessibilityservice.AccessibilityService.GLOBAL_ACTION_BACK) } catch (_: Throwable) { }; settle() }
    fun step(name: String, f: () -> Unit) { log("STEP $name"); try { f(); log("DONE $name") } catch (t: Throwable) { log("STEP FAILED $name: " + t.toString().take(400) + " @ " + t.stackTrace.take(6).joinToString(" < ") { it.fileName + ":" + it.lineNumber }) } }
}
