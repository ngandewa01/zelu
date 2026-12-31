package com.koolicream.zelu

import android.content.Context
import android.graphics.Bitmap
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.ViewRootForTest
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.graphics.toArgb
import androidx.test.core.app.ActivityScenario
import androidx.test.platform.app.InstrumentationRegistry
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.ui.unit.dp

// Opens the app on made-up data, takes pictures, and writes down where every piece of text and every button sits.
internal class QaKit(val tag: String) {
    val inst = InstrumentationRegistry.getInstrumentation()
    val app: Context = inst.targetContext.applicationContext
    val dir = File(app.getExternalFilesDir(null), "qa/$tag").apply { mkdirs() }
    var scenario: ActivityScenario<MainActivity>? = null
    val s: AppState get() = RowOpen.app!!
    private val log = File(dir, "log.txt")
    fun log(t: String) { log.appendText(t + "\n"); android.util.Log.i("ZQA", t); if (t == "END") File(dir, "finished").writeText("1") }
    // The app runs exactly as it does for a person. If it closes itself, the shell starts the test again and it goes on after that step.
    private val doneF = File(dir, "steps.txt"); private val openF = File(dir, "open.txt")
    private val done: HashSet<String> = (if (doneF.exists()) doneF.readLines() else emptyList()).toHashSet()
    init { if (openF.exists() && openF.readText().isNotBlank()) { val n = openF.readText(); log("CRASHED $n"); val seed = n.startsWith("seed") || n.startsWith("launch")
        if (!seed) { done.add(n); doneF.appendText(n + "\n") } else if (File(dir, "seedfail").exists()) log("END") else File(dir, "seedfail").writeText("1"); openF.writeText("") } }
    var act: MainActivity? = null
    var png = false
    val external = ArrayList<String>()

    /** Anything that would leave the app (settings, a share sheet, a permission box) is noted and stopped. */
    private val monitor = object : android.app.Instrumentation.ActivityMonitor() {
        override fun onStartActivity(i: android.content.Intent): android.app.Instrumentation.ActivityResult? {
            if (i.component?.packageName?.startsWith(app.packageName) == true) return null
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

    private var over: ComposeView? = null
    /** Opens a tab (on the main thread). Payments closes the app when it is opened the normal way, so its page is drawn on its own over Home. */
    /** Only for the build in which the crash is stepped over, so the rest of the page can be pictured. */
    val real = InstrumentationRegistry.getArguments().getString("real") == "1"
    fun go(t: Tab) {
        if (real) { s.view = t; return }
        val a = act!!; val home = (a.findViewById<android.view.ViewGroup>(android.R.id.content)).getChildAt(0)
        if (t != Tab.PAYEES) { s.view = t; over?.let { (it.parent as? android.view.ViewGroup)?.removeView(it) }; over = null; home.visibility = android.view.View.VISIBLE; return }
        if (over != null) return
        s.view = Tab.LEDGER; home.visibility = android.view.View.INVISIBLE
        val st = s; val cv = ComposeView(a); over = cv
        a.addContentView(cv, android.view.ViewGroup.LayoutParams(-1, -1))
        cv.setContent {
            androidx.compose.material3.MaterialTheme(if (ZTheme.dark) androidx.compose.material3.darkColorScheme(background = ZColor.Paper, surface = ZColor.Card, onSurface = ZColor.Ink) else androidx.compose.material3.lightColorScheme(background = ZColor.Paper, surface = ZColor.Card, onSurface = ZColor.Ink), typography = zTypography()) {
                androidx.compose.runtime.CompositionLocalProvider(androidx.compose.foundation.LocalIndication provides PressScale) {
                    androidx.compose.foundation.layout.Box(androidx.compose.ui.Modifier.fillMaxSize().zPage().padding(start = 18.dp, end = 18.dp, top = 46.dp)) { PaymentsPage(st, onAdd = { st.addNew = true }) } } } }
    }

    fun launch(ready: () -> Boolean = { has("nav-ledger") }) {
        scenario?.close()
        try { inst.removeMonitor(monitor) } catch (_: Exception) { }
        inst.addMonitor(monitor)
        RowOpen.id = null
        over = null; if (CrashLog.isNew(app)) { log("LAST CRASH: " + (CrashLog.last(app) ?: "").take(600).replace("\n", " / ")); CrashLog.markSeen(app) }
        scenario = ActivityScenario.launch(MainActivity::class.java); scenario!!.onActivity { act = it }
        waitFor(if (skipIntro) 6_000 else 25_000) { ready() }
        settle()
        // With no messages access and nothing saved, the first questions come back on every start: answer them as a person would.
        if (skipIntro && !has("nav-ledger")) {
            log("INTRO SHOWN AGAIN " + allText().take(120).replace("\n", " ")); picture("intro_again_" + (++introN))
            for (i in 1..12) { if (has("nav-ledger")) break
                if (!tapQuiet("I'll add them myself")) if (!tapQuiet("Not now")) if (!tapQuiet("Skip")) tapQuiet("Continue"); settle(1500) }
            log("PAST INTRO " + has("nav-ledger"))
        }
    }
    var skipIntro = false; private var introN = 0
    private fun tapQuiet(w: String): Boolean { val n = nodes().filter { it.config.contains(SemanticsActions.OnClick) && words(it).contains(w, true) }.minByOrNull { it.size.width * it.size.height } ?: return false
        onUi { n.config[SemanticsActions.OnClick].action?.invoke() }; return true }

    fun has(tag: String) = nodes().any { it.config.getOrNull(SemanticsProperties.TestTag) == tag }
    fun waitFor(ms: Long, c: () -> Boolean): Boolean { val end = System.currentTimeMillis() + ms; while (System.currentTimeMillis() < end) { try { if (c()) return true } catch (_: Throwable) { }; Thread.sleep(120) }; return false }
    fun settle(ms: Long = 450) { Thread.sleep(ms + 150) }
    fun sh(c: String) { android.os.ParcelFileDescriptor.AutoCloseInputStream(inst.uiAutomation.executeShellCommand(c)).use { it.readBytes() } }
    fun sh2(c: String): String = android.os.ParcelFileDescriptor.AutoCloseInputStream(inst.uiAutomation.executeShellCommand(c)).use { it.readBytes().decodeToString() }
    fun press(x: Float, y: Float) { val d = android.os.SystemClock.uptimeMillis(); send(0, x, y, d); Thread.sleep(60); send(1, x, y, d) }
    /** A slow pull up or down with one finger, stopped before it lets go. */
    fun drag(x: Float, y1: Float, y2: Float) { val d = android.os.SystemClock.uptimeMillis(); send(0, x, y1, d); for (i in 1..20) { Thread.sleep(20); send(2, x, y1 + (y2 - y1) * i / 20, d) }; Thread.sleep(250); send(1, x, y2, d) }
    fun touchTag(t: String) { val n = nodes().lastOrNull { it.config.getOrNull(SemanticsProperties.TestTag) == t } ?: run { log("NO TAG '$t'"); return }; press(n.positionOnScreen.x + n.size.width / 2f, n.positionOnScreen.y + n.size.height / 2f); settle() }
    fun onUi(f: () -> Unit) { if (android.os.Looper.myLooper() == android.os.Looper.getMainLooper()) f() else inst.runOnMainSync(f) }

    private fun windows(): List<android.view.View> = if (android.os.Build.VERSION.SDK_INT >= 29) android.view.inspector.WindowInspector.getGlobalWindowViews() else {
        val g = Class.forName("android.view.WindowManagerGlobal"); val i = g.getMethod("getInstance").invoke(null)
        @Suppress("UNCHECKED_CAST") (g.getDeclaredField("mViews").apply { isAccessible = true }.get(i) as List<android.view.View>).toList() }
    fun roots(): List<SemanticsNode> { val o = ArrayList<SemanticsNode>()
        fun walk(v: android.view.View) { if (v.visibility != android.view.View.VISIBLE) return; if (v is ViewRootForTest) o.add(v.semanticsOwner.unmergedRootSemanticsNode); if (v is android.view.ViewGroup) for (i in 0 until v.childCount) walk(v.getChildAt(i)) }
        try { onUi { windows().forEach { walk(it) } } } catch (t: Throwable) { log("ROOTS $t") }; return o }
    fun nodes(): List<SemanticsNode> { val r = roots(); val o = ArrayList<SemanticsNode>(); fun go(n: SemanticsNode) { o.add(n); n.children.forEach { go(it) } }; onUi { try { r.forEach { go(it) } } catch (_: Throwable) { } }; return o }
    fun words(n: SemanticsNode): String { val o = ArrayList<String>(); fun go(x: SemanticsNode) { x.config.getOrNull(SemanticsProperties.ContentDescription)?.let { o.addAll(it) }; x.config.getOrNull(SemanticsProperties.Text)?.forEach { o.add(it.text) }; x.config.getOrNull(SemanticsProperties.EditableText)?.let { o.add(it.text) }; x.children.forEach { go(it) } }; go(n); return o.filter { it.isNotBlank() }.joinToString(" | ") }
    fun allText(): String = roots().joinToString(" || ") { words(it) }

    fun picture(name: String, w: Int = 0) {
        val b = inst.uiAutomation.takeScreenshot() ?: return
        val k = if (w == 0) 1f else w.toFloat() / b.width
        val c = Bitmap.createScaledBitmap(b.copy(Bitmap.Config.ARGB_8888, false), (b.width * k).toInt(), (b.height * k).toInt(), true)
        if (png) File(dir, "$name.png").outputStream().use { b.copy(Bitmap.Config.ARGB_8888, false).compress(Bitmap.CompressFormat.PNG, 100, it) }
        else File(dir, "$name.webp").outputStream().use { c.compress(if (android.os.Build.VERSION.SDK_INT >= 30) Bitmap.CompressFormat.WEBP_LOSSY else Bitmap.CompressFormat.WEBP, 72, it) }
    }

    /** Every node on screen: words, place, size, whether it can be pressed, and how its text was laid out. */
    fun dump(name: String) { val r = roots(); var e: Throwable? = null; onUi { try { dumpNow(name, r) } catch (t: Throwable) { e = t } }; e?.let { throw it } }
    private fun dumpNow(name: String, all: List<SemanticsNode>) {
        val dm = app.resources.displayMetrics; val out = JSONArray()
        all.forEachIndexed { ri, root ->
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
                        try { onUi { act(l) } } catch (_: Throwable) { }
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
                val top = roots().lastOrNull()?.let { r -> val o = ArrayList<SemanticsNode>(); fun go(n: SemanticsNode) { o.add(n); n.children.forEach { go(it) } }; onUi { try { go(r) } catch (_: Throwable) { } }; o } ?: arrayListOf()
                val k = top.filter { n ->
                    n.config.contains(SemanticsActions.ScrollBy) && (n.config.getOrNull(SemanticsProperties.VerticalScrollAxisRange)?.let { r -> r.maxValue() > 0f && r.value() < r.maxValue() - 1f } ?: false) }; if (k.isEmpty()) break
                val n = k.maxBy { it.size.height * it.size.width }
                onUi { n.config[SemanticsActions.ScrollBy].action?.invoke(0f, n.size.height.coerceAtMost(app.resources.displayMetrics.heightPixels) * 0.72f) }
                settle(500); picture("${name}_p$i"); dump("${name}_p$i")
            }
        } catch (t: Throwable) { log("SHOT FAILED $name: $t") }
    }

    fun ui(f: () -> Unit) { inst.runOnMainSync(f); settle() }
    /** Presses the first thing that can be pressed whose words contain [w]. */
    fun tap(w: String, nth: Int = 0): Boolean {
        val n = nodes().filter { it.config.contains(SemanticsActions.OnClick) && words(it).contains(w, true) }.sortedBy { it.size.width * it.size.height }.getOrNull(nth) ?: run { log("NO BUTTON '$w'"); return false }
        onUi { n.config[SemanticsActions.OnClick].action?.invoke() }; settle(); return true
    }
    /** The key or button said exactly so, in the thing in front: words alone also match the tabs behind a sheet ("2 need you"). */
    fun exact(w: String): SemanticsNode? = nodes().lastOrNull { n -> n.config.contains(SemanticsActions.OnClick) && n.size.width > 0 && n.config.getOrNull(SemanticsProperties.ContentDescription)?.any { it == w } == true }
    fun key(w: String): Boolean { val n = exact(w) ?: run { log("FAILED no key '$w'"); return false }; onUi { n.config[SemanticsActions.OnClick].action?.invoke() }; settle(120); return true }
    fun shownAmount(): String = nodes().lastOrNull { it.config.getOrNull(SemanticsProperties.TestTag) == "add-amount" }?.config?.getOrNull(SemanticsProperties.Text)?.joinToString("") { it.text } ?: "nothing"
    /** The amount on the Add sheet has to be [want]. */
    fun amountIs(want: String, where: String) { val got = shownAmount(); log((if (got == want) "AMOUNT ok " else "FAILED amount ") + "$where: $got, wanted $want") }
    /** Real touches on the keys [w], [down] ms each and [gap] ms from one to the next; [roll]: the next finger lands before the last one leaves. */
    /** Short phones: the sheet is longer than the screen, so pull it up with a finger, as a person does, until this button is whole. */
    fun sheetEnd(button: String) { val h = app.resources.displayMetrics.heightPixels; val foot = 24 * app.resources.displayMetrics.density
        for (i in 1..4) { val n = exact(button) ?: return; if (n.boundsInRoot.height >= n.size.height - 1 && n.positionOnScreen.y + n.size.height <= h - foot / 2) return
            val x = app.resources.displayMetrics.widthPixels * 0.5f; val y = h * 0.30f; val d = android.os.SystemClock.uptimeMillis(); send(0, x, y, d); for (s in 1..14) { Thread.sleep(16); send(2, x, y - h * 0.14f * s / 14, d) }; Thread.sleep(120); send(1, x, y - h * 0.14f, d); settle(500); log("PULLED up $i") } }
    fun touchKeys(w: List<String>, down: Long, gap: Long, roll: Boolean = false) {
        val at = w.map { k -> exact(k)!!.let { it.positionOnScreen.x + it.size.width / 2f to it.positionOnScreen.y + it.size.height / 2f } }
        fun one(p: Pair<Float, Float>) { val d = android.os.SystemClock.uptimeMillis(); send(0, p.first, p.second, d); Thread.sleep(down); send(1, p.first, p.second, d) }
        if (!roll) { at.forEach { one(it); Thread.sleep(gap - down) }; return }
        val props = Array(2) { i -> android.view.MotionEvent.PointerProperties().apply { id = i; toolType = android.view.MotionEvent.TOOL_TYPE_FINGER } }
        fun ev(d: Long, action: Int, ps: List<Pair<Int, Pair<Float, Float>>>) { val e = android.view.MotionEvent.obtain(d, android.os.SystemClock.uptimeMillis(), action, ps.size, Array(ps.size) { props[ps[it].first] }, Array(ps.size) { i -> android.view.MotionEvent.PointerCoords().apply { x = ps[i].second.first; y = ps[i].second.second; pressure = 1f; size = 1f } }, 0, 0, 1f, 1f, 0, 0, android.view.InputDevice.SOURCE_TOUCHSCREEN, 0); inst.uiAutomation.injectInputEvent(e, true); e.recycle() }
        for (two in at.chunked(2)) { if (two.size == 1 || two[0] == two[1]) { two.forEach { one(it); Thread.sleep(gap - down) }; continue } /* both thumbs can't rest on one key; a key held by two fingers counts once, as Android's own buttons do */; val d = android.os.SystemClock.uptimeMillis(); val x = 0 to two[0]; val y = 1 to two[1]
            ev(d, 0, listOf(x)); Thread.sleep(down / 2); ev(d, 5 or (1 shl 8), listOf(x, y)); Thread.sleep(down / 2); ev(d, 6, listOf(x, y)); Thread.sleep(down / 2); ev(d, 1, listOf(y)); Thread.sleep(gap - down) }
    }
    fun tapTag(t: String): Boolean { val n = nodes().firstOrNull { it.config.getOrNull(SemanticsProperties.TestTag) == t && it.config.contains(SemanticsActions.OnClick) } ?: run { log("NO TAG '$t'"); return false }
        onUi { n.config[SemanticsActions.OnClick].action?.invoke() }; settle(); return true }
    /** Presses something by its tag even when it is a choice (radio) and not a plain button. */
    fun tapTagAny(t: String) { nodes().firstOrNull { it.config.getOrNull(SemanticsProperties.TestTag) == t }?.let { n -> onUi { n.config.getOrNull(SemanticsActions.OnClick)?.action?.invoke() } } ?: log("NO TAG '$t'"); settle() }
    /** Swipes a sideways list to its last item. */
    fun toEnd(tag: String) { val n = nodes().firstOrNull { it.config.getOrNull(SemanticsProperties.TestTag) == tag } ?: run { log("NO TAG '$tag'"); return }
        repeat(8) { onUi { n.config.getOrNull(SemanticsActions.ScrollBy)?.action?.invoke(n.size.width.toFloat(), 0f) }; settle(250) } }
    /** Presses on the chart and slides along it, with a picture while held. */
    fun slideChart(name: String = "slide") { val n = nodes().firstOrNull { (it.config.getOrNull(SemanticsProperties.ContentDescription)?.joinToString() ?: "").let { d -> d.startsWith("Spending pace") || d.startsWith("Daily spending") } } ?: run { log("NO CHART"); return }
        val y = n.positionOnScreen.y + n.size.height / 2f; swipe(n.size.width * 0.3f, n.size.width * 0.62f, y, true) { picture(name) } }
    /** Presses one of the bottom tabs, as a person does. */
    fun nav(t: Tab, again: Boolean = false): Boolean { if (s.view == t && !again) { settle(500); return true }; val n = nodes().firstOrNull { it.config.getOrNull(SemanticsProperties.TestTag) == "nav-" + t.key && it.config.contains(SemanticsActions.OnClick) }
        ?: nodes().filter { it.config.contains(SemanticsActions.OnClick) && (it.config.getOrNull(SemanticsProperties.TestTag) ?: "").startsWith("nav-") }.sortedBy { it.positionOnScreen.x }.getOrNull(listOf(Tab.LEDGER, Tab.PAYEES, Tab.SPEND, Tab.DUES).indexOf(t)) ?: run { log("NO TAB $t"); return false }
        onUi { n.config[SemanticsActions.OnClick].action?.invoke() }; settle(1500); return true }
    fun type(w: String, value: String): Boolean {
        val n = nodes().filter { it.config.contains(SemanticsActions.SetText) && (w.isEmpty() || words(it).contains(w, true) || it.config.getOrNull(SemanticsProperties.TestTag) == w) }.firstOrNull() ?: run { log("NO FIELD '$w'"); return false }
        onUi { n.config[SemanticsActions.SetText].action?.invoke(androidx.compose.ui.text.AnnotatedString(value)) }; settle(250); return true
    }
    fun back() { try { inst.uiAutomation.performGlobalAction(android.accessibilityservice.AccessibilityService.GLOBAL_ACTION_BACK) } catch (_: Throwable) { }; settle() }
    fun step(name: String, f: () -> Unit) { if (name in done) return; log("STEP $name"); openF.writeText(name); val t0 = System.currentTimeMillis()
        try { f(); log("DONE $name ${System.currentTimeMillis() - t0} ms") } catch (t: Throwable) { log("STEP FAILED $name: " + t.toString().take(400) + " @ " + t.stackTrace.take(6).joinToString(" < ") { it.fileName + ":" + it.lineNumber }) }
        openF.writeText(""); if (!name.startsWith("seed") && !name.startsWith("launch")) { done.add(name); doneF.appendText(name + "\n") } }

    fun find(w: String): SemanticsNode? = nodes().filter { words(it).contains(w, true) && it.size.width > 0 }.let { l -> l.filter { it.config.contains(SemanticsActions.OnClick) }.ifEmpty { l } }.minByOrNull { it.size.width * it.size.height }
    private fun send(action: Int, x: Float, y: Float, down: Long) { val e = android.view.MotionEvent.obtain(down, android.os.SystemClock.uptimeMillis(), action, x, y, 0).apply { source = android.view.InputDevice.SOURCE_TOUCHSCREEN }; inst.uiAutomation.injectInputEvent(e, true); e.recycle() }
    /** A real touch in the middle of the smallest thing with these words, when it is on the screen. */
    fun touch(w: String): Boolean { val n = find(w) ?: return false; val x = n.positionOnScreen.x + n.size.width / 2f; val y = n.positionOnScreen.y + n.size.height / 2f
        if (y < 0 || y > app.resources.displayMetrics.heightPixels) return false
        val d = android.os.SystemClock.uptimeMillis(); send(0, x, y, d); Thread.sleep(60); send(1, x, y, d); settle(); return true }
    fun swipe(x1: Float, x2: Float, y: Float, hold: Boolean, whileHeld: () -> Unit = {}) { val d = android.os.SystemClock.uptimeMillis(); send(0, x1, y, d); for (i in 1..12) { Thread.sleep(16); send(2, x1 + (x2 - x1) * i / 12, y, d) }
        if (hold) { Thread.sleep(300); whileHeld(); for (i in 11 downTo 0) { Thread.sleep(16); send(2, x1 + (x2 - x1) * i / 12, y, d) } }; send(1, if (hold) x1 else x2, y, d) }
    fun swipeRow(w: String, part: Float, hold: Boolean, whileHeld: () -> Unit) { val n = find(w) ?: run { log("NO ROW '$w'"); return }; val W = app.resources.displayMetrics.widthPixels; swipe(W * 0.85f, W * (0.85f - part * 0.9f), n.positionOnScreen.y + n.size.height / 2f, hold, whileHeld) }
    fun swipeOn(w: String): Boolean { val n = find(w) ?: return false; val W = app.resources.displayMetrics.widthPixels; swipe(W * 0.85f, W * 0.12f, n.positionOnScreen.y + n.size.height / 2f, false); return true }
    private fun scrollers() = nodes().filter { n -> n.config.contains(SemanticsActions.ScrollBy) && (n.config.getOrNull(SemanticsProperties.VerticalScrollAxisRange)?.let { it.maxValue() > 0f } ?: false) }
    fun scroll(by: Float) { scrollers().maxByOrNull { it.size.height * it.size.width }?.let { n -> onUi { n.config[SemanticsActions.ScrollBy].action?.invoke(0f, by) } } }
    /** The keyboard's own Done in the field with this tag. */
    fun done(tag: String) { val n = nodes().firstOrNull { it.config.getOrNull(SemanticsProperties.TestTag) == tag } ?: run { log("NO FIELD '$tag'"); return }
        onUi { n.config.getOrNull(SemanticsActions.OnImeAction)?.action?.invoke() } }
    fun scrollHome() { scroll(900f); settle(400) }
    fun relaunchTop() { scroll(-200_000f); settle(350) }
    /** Scrolls down until something with one of these words sits in the middle part of the screen. */
    fun reveal(vararg w: String): Boolean { val H = app.resources.displayMetrics.heightPixels
        for (i in 0..14) { val n = w.firstNotNullOfOrNull { find(it) }
            if (n != null) { val y = n.positionOnScreen.y; if (y > H * 0.15f && y + n.size.height < H * 0.85f) return true; if (n.size.height > H * 0.6f && y > 0 && y < H * 0.4f) return true; scroll(y - H * 0.35f); settle(350); if (i > 5) return true } else { scroll(H * 0.5f); settle(300) } }
        log("NOT FOUND ${w.toList()}"); return false }
    fun burst(name: String, n: Int) { for (i in 0 until n) { picture("${name}_%02d".format(i), 540) } }
}
